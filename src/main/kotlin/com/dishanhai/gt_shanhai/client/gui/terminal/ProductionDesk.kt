package com.dishanhai.gt_shanhai.client.gui.terminal

import com.dishanhai.gt_shanhai.client.gui.millennium.skyTitle
import com.dishanhai.gt_shanhai.client.gui.millennium.compactCwu
import com.dishanhai.gt_shanhai.client.gui.millennium.gradeNumber
import com.dishanhai.gt_shanhai.client.gui.millennium.millenniumModeName
import com.dishanhai.gt_shanhai.client.gui.millennium.millenniumWorkLabel
import com.dishanhai.gt_shanhai.client.gui.millennium.materialName
import com.dishanhai.gt_shanhai.client.gui.millennium.techText
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes
import com.dishanhai.gt_shanhai.common.recipe.MillenniumFusionRecipes
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability
import com.gregtechceu.gtceu.api.recipe.GTRecipe
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient
import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaFirmament
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumSky
import com.mojang.blaze3d.systems.RenderSystem
import com.dishanhai.gt_shanhai.common.machine.StellarControl
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTelemetry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.client.event.ScreenEvent
import org.lwjgl.glfw.GLFW.*
import org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT
import java.math.BigInteger
import java.util.Locale

private const val PREFIX = "gt_shanhai.production."
internal fun planText(id: String, vararg values: Any) = Component.translatable(PREFIX + id, *values)
private fun literal(value: Any) = Component.literal(value.toString())
internal fun count(value: Long): Component = when (value) {
    in Long.MIN_VALUE..-1L -> planText("unknown")
    else -> literal(String.format(Locale.ROOT, "%,d", value))
}
private fun limitText(value: Long) = if (value == Long.MAX_VALUE) planText("unlimited") else count(value)
// Keep the first overflowing digit visible so Return cannot accidentally save a shorter number.
internal fun planDigit(current: String, digit: Char): String = when {
    digit !in '0'..'9' || current.length >= 20 -> current
    current == "0" -> digit.toString()
    else -> current + digit
}
private fun item(id: String): Component = ResourceLocation.tryParse(id)?.let { key ->
    BuiltInRegistries.ITEM.getOptional(key).map { it.description }.orElse(literal(id))
} ?: literal(id)

internal fun MillenniumFuel.gateText() =
    planText(if (wireless()) "fuelPlan" else "fuelAuto", gradeNumber(tier()), gradeNumber(grade()))

// Only the planner uses current technology. ActiveCWU and CurrentCwu belong to separate paid ticks.
internal fun CompoundTag.planCwu(fuel: MillenniumFuel?): Component {
    if (fuel == null && !getBoolean("Compute")) return planText("reason.locked")
    val field = when {
        fuel == null && contains("CalculationCWU", Tag.TAG_LONG.toInt()) -> "CalculationCWU"
        fuel != null && !fuel.rod() && contains("PlasmaCWU", Tag.TAG_LONG.toInt()) -> "PlasmaCWU"
        else -> "GenerationCWU"
    }
    if (!contains(field, Tag.TAG_LONG.toInt())) return planText("unknown")
    val base = getLong(field)
    if (base <= 0) return planText("unknown")
    return compactCwu(fuel?.cwu(base) ?: base)
}

internal fun CompoundTag.fuelStock(): Component {
    if (!contains("Fuel", Tag.TAG_LONG.toInt()) || getLong("Fuel") < 0) return planText("unknown")
    val amount = count(getLong("Fuel"))
    return if (getBoolean("FuelRod")) planText("rodCount", amount) else amount.copy().append(" mB")
}

// Current and rated power can come from different batches at a queue boundary.
internal fun CompoundTag.stellarPower(key: String): BigInteger? {
    val text = getString(key + "WirelessEU")
    if (text.isNotEmpty() && text != "0") {
        if (text.length > 64 || text.any { it !in '0'..'9' }) return null
        val value = text.toBigInteger()
        if (value.signum() > 0) return value
    }
    val wired = key + "EU"
    return if (contains(wired, Tag.TAG_LONG.toInt())) getLong(wired).takeIf { it >= 0 }?.toBigInteger() else null
}

internal fun powerText(value: BigInteger?) = if (value == null) planText("unknown")
    else literal(MillenniumFuel.format(value)).append(" EU/t")

// Keep synthesis and computation reachable without stepping through every supported fuel.
private val stellarUtilityGroups = listOf(
    listOf("compute_helium", "compute_oxygen").map { "gt_shanhai:millennium_generation/$it" },
    listOf("deuterium", "tritium", "research_hatch").map { "gt_shanhai:millennium_synthesis/$it" }
)

internal fun stellarPlanGroups(fusion: List<String>, allowed: (MillenniumFuel) -> Boolean): List<List<String>> {
    val fuels = MillenniumFuel.ALL.filter(allowed).groupBy { it.tier() }.values.map { tier ->
        tier.map { it.id().toString() }
    }
    return fuels + stellarUtilityGroups + listOf(fusion).filter { it.isNotEmpty() }
}

internal fun nextStellarRecipe(id: String, changeGroup: Boolean, groups: List<List<String>>): String {
    val index = groups.indexOfFirst { id in it }
    if (index < 0) return groups.first().first()
    if (changeGroup) return groups[(index + 1) % groups.size].first()
    val group = groups[index]
    return group[(group.indexOf(id) + 1) % group.size]
}

internal fun planRecipe(id: String): Component {
    if (id.isEmpty()) return planText("auto")
    val location = ResourceLocation.tryParse(id)
    MillenniumFuel.find(location)?.let {
        return planText("generation", it.materialName())
    }
    if (location != null && MillenniumFusionRecipes.isFusion(location)) {
        val recipe = Minecraft.getInstance().level?.recipeManager?.byKey(location)?.orElse(null) as? GTRecipe
        val product = recipe?.getOutputContents(FluidRecipeCapability.CAP)?.firstOrNull()?.content as? FluidIngredient
        return product?.stacks?.firstOrNull()?.displayName ?: literal(id)
    }
    val short = id.substringAfterLast('/')
    val key = if (id.startsWith("gt_shanhai:asteria_mining/")) "gt_shanhai.asteria.ui." +
        when (short) { "auriferous_asteroid" -> "gold"; "platinum_core" -> "platinum"; else -> short }
    else PREFIX + short
    return if (id.startsWith("gt_shanhai:") && net.minecraft.client.resources.language.I18n.exists(key))
        Component.translatable(key) else literal(id)
}

internal fun ListTag.consumerIndex(address: String): Int {
    if (address.isEmpty()) return -1
    return indices.firstOrNull { getCompound(it).getString("Address") == address } ?: -1
}

/** A live address can keep its identity while another editor changes its allocation. */
internal class ProductionReceiver(row: CompoundTag) {
    val address = row.getString("Address")
    private val reserve = row.getLong("Reserve")
    private val limit = row.getLong("Limit")

    fun matches(row: CompoundTag) = address == row.getString("Address") &&
        reserve == row.getLong("Reserve") && limit == row.getLong("Limit")

    fun load(draft: CompoundTag) {
        draft.putLong("Reserve", reserve)
        draft.putLong("Limit", limit)
    }
}

internal class ProductionReview(val command: CompoundTag, val detail: Component, val revision: Long, val rules: Long) {
    var stale = false
        private set

    // A receiver can disappear from the live list without changing the saved rule revision.
    fun check(view: CompoundTag) {
        if (stale) return
        stale = view.getLong("Revision") != revision || view.getLong("Rules") != rules ||
            command.getString("Action") == "dispatch" &&
            view.getList("Consumers", Tag.TAG_COMPOUND.toInt()).consumerIndex(command.getString("Address")) < 0
    }
}

/** An activation belongs to the layer where it started, through its physical release. */
internal class ProductionInput {
    private val actions = intArrayOf(GLFW_KEY_ESCAPE, GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE, GLFW_KEY_P)
    private val down = mutableSetOf<Int>()
    var pressed = ""

    fun resume(visible: Boolean, held: (Int) -> Boolean) {
        down.removeIf { !held(it) }
        if (visible) for (key in actions) if (held(key)) down.add(key)
    }

    fun repeat(key: Int, visible: Boolean): Boolean {
        if (key !in actions) return false
        return if (visible) !down.add(key) else key in down
    }

    fun keyUp(key: Int) { down.remove(key) }

    fun drag(target: String?) {
        if (pressed != target) pressed = ""
    }
}

internal class ProductionDesk(private val host: ModularUIGuiContainer, private val star: Boolean) {
    private val control = host.modularUI.mainGroup.widgets.filterIsInstance<StellarControl>().singleOrNull()
    private val mining = host.modularUI.mainGroup.widgets.filterIsInstance<AsteriaTelemetry>().singleOrNull()
    private val client = Minecraft.getInstance()
    private val type = TerminalTypography.forMillennium()
    private val style = if (star) StellarStyle.STAR else StellarStyle.MINE
    private var keyboardFocus = false
    private var choice: Int? = null
    private var elapsed = 0L
    private var lastFrame = 0L
    private var usingSky = false
    private var motion = ProductionMotion()
    private val tabs = if (star) listOf("compose", "queue", "dispatch", "history") else listOf("mine", "diagnose", "products")
    private var tab = tabs.first()
    private var page = 0
    private var pages = 1
    private var focus = ""
    private val input = ProductionInput()
    private var resumeKeys = false
    private var editing = ""
    private var digits = ""
    private var pending = -1
    private var pendingReceiver: String? = null
    private var reply = ""
    private var draft = CompoundTag()
    private var loaded = false
    private var receiver: ProductionReceiver? = null
    private val history = ArrayDeque<Pair<BigInteger?, Long>>()
    private var sample = Long.MIN_VALUE
    private var skip = false
    private var review: ProductionReview? = null
    private data class Hit(val id: String, val box: Box, val label: Component, val action: () -> Unit)
    private val hits = mutableListOf<Hit>()
    var visible = false
        private set

    private val scale get() = ProductionLayout.scale(host.width, host.height)
    private val x get() = (host.width - scale * ProductionLayout.WIDTH) / 2
    private val y get() = (host.height - scale * ProductionLayout.HEIGHT) / 2
    private fun hit(mx: Double, my: Double) = hits.lastOrNull { it.box.contains((mx - x) / scale, (my - y) / scale) }

    fun open() {
        if (control == null || visible) return
        loaded = false
        visible = true
        if (star) resumeInput()
        lastFrame = 0L
        motion = ProductionMotion()
        keyboardFocus = false
        pending = -1
        pendingReceiver = null
        reply = ""
        review = null
        history.clear()
        sample = Long.MIN_VALUE
        receiver = null
        navigate(tabs.first())
        control.watch(true)
        client.narrator.sayNow(planText("title"))
    }

    private fun resumeInput() {
        input.resume(visible) { glfwGetKey(client.window.window, it) != GLFW_RELEASE }
        resumeKeys = false
    }

    fun blur() {
        input.pressed = ""
        resumeKeys = star
    }

    private fun navigate(next: String) {
        tab = next
        if (pending < 0) reply = ""
        page = 0
        editing = ""
        input.pressed = ""
        focus = ""
        hits.clear()
    }

    private fun back() {
        when {
            review != null -> { review = null; focus = ""; hits.clear() }
            editing.isNotEmpty() -> { editing = ""; reply = "" }
            else -> {
                visible = false
                // Millennium returns to a different renderer. Its next desk must open on a fresh sky.
                if (star && usingSky) AsteriaFirmament.hide()
                control?.watch(false)
                hits.clear()
            }
        }
    }

    fun intercept(event: ScreenEvent, ready: Boolean): Boolean {
        if (!event.isCancelable) return false
        if (star) {
            if (resumeKeys && ready && event is ScreenEvent.Render.Pre) resumeInput()
            if (event is ScreenEvent.KeyReleased.Pre) input.keyUp(event.keyCode)
            if (event is ScreenEvent.KeyPressed.Pre && input.repeat(event.keyCode, visible)) return true
        }
        if (!visible) return false
        if (!ready) { blur(); return true }
        when (event) {
            is ScreenEvent.MouseButtonPressed.Pre -> if (event.button == 0) {
                keyboardFocus = false
                input.pressed = hit(event.mouseX, event.mouseY)?.id.orEmpty()
            }
            is ScreenEvent.MouseDragged.Pre -> if (star && event.mouseButton == 0) {
                input.drag(hit(event.mouseX, event.mouseY)?.id)
            }
            is ScreenEvent.MouseButtonReleased.Pre -> {
                val target = hit(event.mouseX, event.mouseY)
                val previous = input.pressed
                input.pressed = ""
                if (event.button == 0 && target != null && target.id == previous) activate(target)
            }
            is ScreenEvent.KeyPressed.Pre -> key(event.keyCode, event.modifiers)
            is ScreenEvent.CharacterTyped.Pre -> {
                val c = event.codePoint.toChar()
                if (editing.isNotEmpty() && c in '0'..'9') {
                    digits = planDigit(digits,c)
                    reply = if (digits.toLongOrNull() == null) "invalid" else ""
                }
            }
            is ScreenEvent.MouseScrolled.Pre -> if (review == null && editing.isEmpty())
                changePage(if (event.scrollDelta < 0) 1 else -1)
            is ScreenEvent.KeyReleased.Pre -> return false
        }
        return true
    }

    private fun activate(hit: Hit) {
        if (editing.isNotEmpty()) {
            if (commitNumber()) hits.clear()
            return
        }
        focus = hit.id
        if (pending < 0) reply = ""
        // A second event before repaint must not run callbacks built for the previous draft.
        if (star) {
            hits.clear()
            input.pressed = ""
        }
        hit.action()
    }

    private fun commitNumber(): Boolean {
        if (digits.isNotEmpty()) {
            val amount = digits.toLongOrNull()
            if (amount == null || amount == 0L && editing in listOf("Min", "Max", "Target", "Count")) {
                reply = "invalid"; return false
            }
            draft.putLong(editing, amount)
        }
        editing = ""
        reply = ""
        if (star) input.pressed = ""
        return true
    }

    private fun changePage(delta: Int) {
        page = (page + delta).coerceIn(0, pages - 1)
        hits.clear()
        focus = ""
        input.pressed = ""
    }

    private fun key(code: Int, mods: Int) {
        keyboardFocus = true
        if (code == GLFW_KEY_ESCAPE) {
            if (star && input.pressed.isNotEmpty()) input.pressed = "" else back()
            return
        }
        if (editing.isNotEmpty()) {
            when (code) {
                GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER -> if (commitNumber() && star) hits.clear()
                GLFW_KEY_BACKSPACE -> {
                    digits = digits.dropLast(1)
                    reply = if (digits.isEmpty() || digits.toLongOrNull() != null) "" else "invalid"
                }
                GLFW_KEY_DELETE -> {
                    digits = if (editing == "Cwu" || editing == "Max" || editing == "Limit") Long.MAX_VALUE.toString() else ""
                    reply = ""
                }
                GLFW_KEY_V -> if (mods and GLFW_MOD_CONTROL != 0) {
                    val pasted = client.keyboardHandler.clipboard.trim().toLongOrNull()?.takeIf { it >= 0 }
                    digits = pasted?.toString().orEmpty()
                    reply = if (pasted == null) "invalid" else ""
                }
                GLFW_KEY_TAB -> if (commitNumber()) {
                    step(mods and GLFW_MOD_SHIFT != 0)
                    if (star) hits.clear()
                }
            }
            return
        }
        when (code) {
            GLFW_KEY_TAB, GLFW_KEY_UP, GLFW_KEY_DOWN -> step(code == GLFW_KEY_UP || mods and GLFW_MOD_SHIFT != 0)
            GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE -> hits.find { it.id == focus }?.let(::activate)
            GLFW_KEY_PAGE_UP, GLFW_KEY_PAGE_DOWN -> if (review == null) changePage(if (code == GLFW_KEY_PAGE_UP) -1 else 1)
        }
    }

    private fun step(reverse: Boolean) {
        if (hits.isEmpty()) return
        val at = hits.indexOfFirst { it.id == focus }
        val next = hits[Math.floorMod(if (reverse) maxOf(0,at) - 1 else at + 1, hits.size)]
        focus = next.id
        client.narrator.sayNow(next.label)
    }

    private fun allowedFuel(view: CompoundTag, fuel: MillenniumFuel): Boolean {
        if (view.contains("RegisteredFuels", Tag.TAG_COMPOUND.toInt()))
            return view.getCompound("RegisteredFuels").getBoolean(fuel.job())
        // Earlier protocol 55 servers already synchronize their recipe manager.
        val recipe = client.level?.recipeManager?.byKey(fuel.id())?.orElse(null) as? GTRecipe ?: return false
        return MillenniumFuel.standardRecipe(recipe) == fuel
    }

    private fun planGroups(view: CompoundTag, fusion: List<String> = emptyList()) =
        stellarPlanGroups(fusion) { allowedFuel(view, it) }

    private fun initDraft(view: CompoundTag) {
        draft = CompoundTag()
        draft.putString("Strategy", view.getString("Strategy"))
        draft.putString("Recipe", if (star) planGroups(view).first().first() else view.getString("Recipe"))
        draft.putLong("Count", 1)
        if (!star) {
            draft.putString("Policy", view.getString("Policy"))
            draft.putString("Product", view.getString("Product"))
            for (key in listOf("Min", "Max", "Cwu", "Target")) draft.putLong(key, view.getLong(key))
        }
        skip = false
        loaded = true
    }

    private fun review(view: CompoundTag, action: String, detail: Component, fill: CompoundTag.() -> Unit = {}) {
        val command = CompoundTag()
        command.putString("Action", action)
        command.fill()
        review = ProductionReview(command, detail, view.getLong("Revision"), view.getLong("Rules"))
        hits.clear()
        focus = "cancel"
        client.narrator.sayNow(detail)
    }

    private fun checkReview(request: ProductionReview, view: CompoundTag) {
        if (!star || request.stale) return
        request.check(view)
        if (request.stale) {
            input.pressed = ""
            hits.clear()
            focus = "cancel"
            client.narrator.sayNow(techText("receipt.stale"))
        }
    }

    private fun send(request: ProductionReview) {
        val view = control?.state()
        if (view != null) checkReview(request, view)
        if (request.stale) return
        if (view != null && control.submit(request.command, request.revision, request.rules)) {
            pending = view.getInt("Ack") + 1
            pendingReceiver = request.command.getString("Address").takeIf { star && it.isNotEmpty() }
            reply = "pending"
        } else reply = "rejected"
        review = null
        focus = ""
        hits.clear()
    }

    private val strategies = listOf("standard", "eco", "overdrive")
    private val policies = listOf("max", "fixed", "elastic", "target")
    private fun cycle(field: String, choices: List<String>) {
        if (choices.isNotEmpty()) draft.putString(field, choices[(choices.indexOf(draft.getString(field)) + 1) % choices.size])
    }

    private data class Row(val id: String, val title: Component, val value: Component,
                           val primary: Boolean = false, val run: (() -> Unit)? = null, val numeric: Boolean = false)

    private inner class Form(val view: CompoundTag) {
        val rows = mutableListOf<Row>()
        val editable = view.getBoolean("Edit") && pending < 0
        fun line(name: String, value: Component) { rows += Row(name, planText(name), value) }
        fun field(name: String, value: Component, run: () -> Unit) {
            rows += Row(name, planText(name), value, run = run)
        }
        fun number(name: String) {
            val value = if (editing == name) literal("$digits▏")
                else if (name in listOf("Max", "Cwu", "Limit")) limitText(draft.getLong(name))
                else count(draft.getLong(name))
            rows += Row(name, planText(name), value, numeric = true, run = { editing = name; digits = ""; reply = "" })
        }
        fun action(name: String, value: Component = planText("next"), enabled: Boolean = true,
                   fill: CompoundTag.() -> Unit = {}) {
            rows += Row(name, planText(name), value, true, if (editable && enabled) ({
                review(view, name, planText(name).append("   ·   ").append(value), fill)
            }) else null)
        }
        fun read(key: String, unit: String = "") = if (!view.contains(key) || view.getLong(key) < 0) planText("unknown")
            else count(view.getLong(key)).copy().append(unit)
        fun status() = line("state", planText("reason." + view.getString("Reason")))

        fun compose() {
            val selected = MillenniumFuel.find(ResourceLocation.tryParse(draft.getString("Recipe")))
            if (selected != null && !allowedFuel(view, selected)) {
                draft.putString("Recipe", planGroups(view).first().first())
                draft.putLong("Stock", 0)
            }
            val id = draft.getString("Recipe")
            val location = ResourceLocation.tryParse(id)
            val fuel = MillenniumFuel.find(location)
            val synthesis = id.startsWith("gt_shanhai:millennium_synthesis/")
            val strategy = if (fuel != null) draft.getString("Strategy") else "standard"
            val grade = view.getInt("Grade")
            val unlocked = when {
                fuel == null -> synthesis || view.getBoolean("Compute")
                grade < fuel.grade() -> false
                strategy == "eco" -> grade >= 2
                strategy == "overdrive" -> grade >= 4
                else -> strategy == "standard"
            }
            fun choose(group: Boolean) {
                val fusion = if (!synthesis) emptyList() else client.level?.recipeManager?.getAllRecipesFor(DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS)
                    .orEmpty().filter { MillenniumFusionRecipes.isBatch(it) }
                    .map { it.id.toString() }.filter { it.length <= 256 }.sorted()
                val next = nextStellarRecipe(id, group, planGroups(view, fusion))
                draft.putString("Recipe", next)
                draft.putLong("Stock", 0)
                val label = planRecipe(next).copy()
                MillenniumFuel.find(ResourceLocation.tryParse(next))?.let { label.append(" · ").append(it.gateText()) }
                client.narrator.sayNow(label)
            }
            val stage = literal(gradeNumber(grade)).append(" · ").append(planText(view.getString("Strategy")))
            if (fuel != null) {
                // Keep the two selectors in place and the per-batch figures in the seventh, full-width field.
                rows += Row("recipe", planText("grade").append("  ").append(stage), planRecipe(id), run = { choose(false) })
                rows += Row("jobGroup", millenniumWorkLabel("compute_output").append(" · ").append(view.planCwu(fuel)),
                    fuel.gateText(), run = { choose(true) })
                field("strategyPick", planText(strategy)) { cycle("Strategy", strategies) }
                line("research", planText("researchWeight", fuel.researchWeight(), fuel.researchPoints(strategy)))
                val power = fuel.rate(strategy)
                val ticks = fuel.duration(strategy)
                val amount = when {
                    fuel.rod() -> count(fuel.amount().toLong())
                    view.contains("FuelMask") && view.contains("FuelProfile") ->
                        count(fuel.amount(view.getInt("FuelMask"), view.getString("FuelProfile")).toLong())
                    else -> planText("unknown")
                }
                val batchLabel = when {
                    fuel.rod() -> "rodBatch"
                    fuel.wireless() -> "wirelessBatch"
                    else -> "fuelBatch"
                }
                line(batchLabel, planText(if (fuel.rod()) "rodFigures" else "fuelFigures",
                    amount, MillenniumFuel.format(power), count(ticks.toLong()), MillenniumFuel.format(power * ticks.toBigInteger())))
            } else {
                line("grade", stage)
                field("recipe", planRecipe(id)) { choose(false) }
                val group = when {
                    !synthesis -> planText("compute")
                    location != null && MillenniumFusionRecipes.isFusion(location) -> planText("fusion")
                    else -> millenniumModeName(1)
                }
                field("jobGroup", group) { choose(true) }
                if (!synthesis) {
                    rows += Row("ratedCwu", millenniumWorkLabel("compute_output"), view.planCwu(null))
                    line("compute", planText("computeCost"))
                }
            }
            number("Count")
            if (synthesis) number("Stock")
            field("shortage", planText(if (skip) "skip" else "wait")) { skip = !skip }
            val size = view.getList("Queue", 10).size
            val full = size >= MillenniumControllerMachine.QUEUE_LIMIT
            val canAdd = !full && unlocked && (size == 0 || grade >= 3)
            val summary = planRecipe(id).copy().append(" × ").append(count(draft.getLong("Count")))
            if (fuel != null) summary.append(" · ").append(planText(strategy))
            action("add", if (canAdd) summary else planText(if (full) "full" else "locked"), canAdd) {
                putString("Recipe", id); putString("Strategy", strategy); putBoolean("Skip", skip)
                putLong("Count", draft.getLong("Count")); putLong("Stock", draft.getLong("Stock"))
            }
            if (fuel != null) action("strategy", planText(strategy), unlocked && strategy != view.getString("Strategy")) {
                putString("Strategy", strategy)
            }
        }

        fun queue() {
            val running = view.getBoolean("Running")
            val list = view.getList("Queue", Tag.TAG_COMPOUND.toInt())
            status()
            line("remaining", read("Remaining"))
            val loop = view.getBoolean("Loop")
            action("loop", planText(if (loop) "disable" else "enable"), loop || view.getInt("Grade") >= 3) {
                putBoolean("Loop", !loop)
            }
            if (!running) action("start", planText("fromStart"), !list.isEmpty())
            if (running || view.getBoolean("Finished")) action("stop", planText("manual"))
            if (!running && !list.isEmpty()) action("clear", planText("clearSteps"))
            for (i in 0 until list.size) {
                val step = list.getCompound(i)
                val title = literal(if (running && view.getInt("Index") == i) "▶ " else "").append("${i + 1}  ").append(planRecipe(step.getString("Recipe")))
                val id = step.getString("Recipe")
                val detail = (if (MillenniumFuel.find(ResourceLocation.tryParse(id)) != null) planText(step.getString("Strategy")) else planText("Count"))
                    .append(" × ").append(count(step.getLong("Count")))
                    .append("  ·  ").append(planText(if (step.getBoolean("Skip")) "skip" else "wait"))
                if (step.getLong("Stock") > 0) detail.append("  ·  ").append(count(step.getLong("Stock")))
                rows += Row("remove$i", title, detail, run = if (editable && !running) ({
                    review(view, "remove", planText("remove").append("  ").append(title)) { putInt("Index", i) }
                }) else null)
            }
        }

        fun dispatch() {
            line("capacity", read("Capacity", " CWU/t"))
            line("shared", read("Shared", " CWU/t"))
            val list = view.getList("Consumers", Tag.TAG_COMPOUND.toInt())
            val selected = receiver
            val index = list.consumerIndex(selected?.address.orEmpty())
            val changedReceiver = selected != null && (index < 0 || !selected.matches(list.getCompound(index)))
            if (changedReceiver) {
                // A missing address or edited rule retires the old input and its pointer capture.
                receiver = null
                editing = ""
                digits = ""
                focus = ""
                input.pressed = ""
                if (pending < 0) {
                    reply = "invalid"
                    client.narrator.sayNow(techText("receipt.stale"))
                }
            }
            if (!view.contains("Consumers",Tag.TAG_LIST.toInt())) {
                line("consumer",planText("unknown"))
                return
            }
            if (list.isEmpty()) { line("consumer", planText("noDevice")); return }
            fun select(position: Int) {
                input.pressed = ""
                receiver = ProductionReceiver(list.getCompound(position)).also { it.load(draft) }
            }
            val i = index.coerceAtLeast(0)
            if (receiver == null) select(i)
            val row = list.getCompound(i)
            val address = row.getString("Address")
            if (list.size == 1) line("consumer", literal(address))
            else field("consumer", literal(address)) { select((i + 1) % list.size) }
            line("usage", readNumber(row, "Spent").append(" CWU/t  ·  ").append(planText(if (row.getBoolean("Recent")) "recent" else "quiet")))
            number("Reserve")
            number("Limit")
            val reserve = draft.getLong("Reserve")
            val limit = draft.getLong("Limit")
            val changed = reserve != row.getLong("Reserve") || limit != row.getLong("Limit")
            action("dispatch", count(reserve).copy().append(" / ").append(limitText(limit)).append(" CWU/t"), changed && reserve <= limit) {
                putString("Address", address); putLong("Reserve", reserve); putLong("Limit", limit)
            }
            action("release", planText("shared"), row.getLong("Reserve") > 0 || row.getLong("Limit") != Long.MAX_VALUE) {
                putString("Action", "dispatch"); putString("Address", address); putLong("Reserve", 0); putLong("Limit", Long.MAX_VALUE)
            }
        }
        private fun readNumber(data: CompoundTag, id: String) = count(data.getLong(id)).copy()
        fun output() {
            status()
            line("fuel", view.fuelStock())
            line("jobsLeft", read("JobsLeft"))
            val current = view.stellarPower("Current")
            val active = view.stellarPower("Active")
            val credited = view.getString("CurrentWirelessEU").any { it in '1'..'9' }
            val rated = view.getString("ActiveWirelessEU").any { it in '1'..'9' }
            val mixed = credited != rated && current?.signum() == 1 && active?.signum() == 1
            val output = powerText(current)
            val rating = powerText(active)
            if (mixed) (if (credited) output else rating).append(" · ").append(planText("wirelessGrid"))
            line(if (!mixed && (credited || rated)) "wirelessPower" else "power", output.append("  /  ").append(rating))
            line("compute", read("CurrentCwu", " CWU/t"))
            rows += Row("ratedCwu", millenniumWorkLabel("compute_output"), read("ActiveCWU", " CWU/t"))
        }

        fun mine() {
            val recipe = draft.getString("Recipe")
            val policy = draft.getString("Policy")
            val catalog = mining?.received()?.recipes().orEmpty()
            val job = catalog.find { it.id().toString() == recipe }
            field("recipe", planRecipe(recipe)) {
                cycle("Recipe", listOf("") + catalog.map { it.id().toString() }.filter { it.length <= 256 })
                draft.putString("Product","")
            }
            field("policy", planText(policy)) { cycle("Policy", policies) }
            if (policy == "elastic") number("Min")
            number("Max")
            number("Cwu")
            val target = policy == "target"
            val products = job?.outputs()?.filter { it.kind() == "item" && it.id().toString().length <= 256 }.orEmpty()
            var product = ""
            var excess = 0L
            if (target) {
                val ids = products.map { it.id().toString() }
                if (draft.getString("Product") !in ids) draft.putString("Product", ids.firstOrNull().orEmpty())
                product = draft.getString("Product")
                field("product", if (product.isEmpty()) planText("choose") else item(product)) { cycle("Product", ids) }
                if (draft.getLong("Target") == 0L) draft.putLong("Target", 1L)
                number("Target")
                val factor = view.getLong("OutputMultiplier").coerceAtLeast(1L) + if (view.getBoolean("OutputHalf")) 0.5 else 0.0
                val unit = products.filter { it.id().toString() == product }.fold(0L) { total, output ->
                    val value = (output.amount() * factor).toLong()
                    if (total > Long.MAX_VALUE - value) Long.MAX_VALUE else total + value
                }
                excess = if (unit > 0) (unit - draft.getLong("Target") % unit) % unit else 0
                line("excess", if (unit > 0) count(excess) else planText("unknown"))
            }
            val max = draft.getLong("Max")
            val min = when (policy) { "elastic" -> draft.getLong("Min"); "fixed" -> max; else -> 1L }
            val valid = max >= min && (!target || product.isNotEmpty()) && (policy != "fixed" || max != Long.MAX_VALUE)
            val amount = if (target) draft.getLong("Target") else 0L
            val summary = planRecipe(recipe).copy().append(" · ").append(planText(policy))
            if (target) summary.append("  ").append(item(product)).append(" × ").append(count(amount)).append(" + ").append(count(excess))
            action("apply", if (valid) summary else planText("invalid"), valid) {
                putString("Recipe", recipe); putString("Product", product); putString("Policy", policy)
                putLong("Min", min); putLong("Max", max); putLong("Cwu", draft.getLong("Cwu")); putLong("Target", amount)
            }
            action("reset", planText("manualMine"))
        }

        fun diagnose() {
            status()
            line("recipe", planRecipe(view.getString("Sample")))
            for (key in listOf("Capacity","Power","Inputs","Outputs","Fit")) line(key, read(key))
            if (view.getLong("SurveyTotal") > 0) line("deposit", read("SurveyRemaining").copy().append(" / ").append(read("SurveyTotal")))
            if (view.getString("Policy") == "target") line("delivered", read("Done").copy().append(" / ").append(read("Target")))
        }

        fun products() {
            line("energy", read("Energy"," EU"))
            line("units", planText(if (view.getBoolean("Incomplete")) "incomplete" else "perUnit"))
            val products = view.getList("Products", 10)
            for (i in 0 until products.size) {
                val row = products.getCompound(i)
                val value = row.getLong("Count")
                val rate = if (value > 0 && row.contains("Energy")) String.format(Locale.ROOT, "%,.2f", row.getLong("Energy").toDouble() / value) else "—"
                rows += Row("item$i", item(row.getString("Id")), count(value).copy().append("    ·    $rate EU"))
            }
        }

        fun build() = when (tab) {
            "compose" -> compose()
            "queue" -> queue()
            "dispatch" -> dispatch()
            "history" -> output()
            "mine" -> mine()
            "diagnose" -> diagnose()
            else -> products()
        }
    }

    fun draw(g: GuiGraphics, mx: Int, my: Int, reduced: Boolean, contrast: Boolean) {
        val view = control?.state()
        if (view != null) {
            review?.let { checkReview(it, view) }
            if (pending >= 0 && view.getInt("Ack") >= pending) {
                reply = if (view.getBoolean("Accepted")) "accepted" else "rejected"
                if (reply == "accepted" && !star) loaded = false
                val dispatched = pendingReceiver
                if (dispatched != null && reply == "accepted") {
                    val consumers = view.getList("Consumers", Tag.TAG_COMPOUND.toInt())
                    val index = consumers.consumerIndex(dispatched)
                    receiver = if (index < 0) null else ProductionReceiver(consumers.getCompound(index)).also { it.load(draft) }
                }
                pendingReceiver = null
                pending = -1
                client.narrator.sayNow(planText(reply))
            }
            if (!loaded) initDraft(view)
            if (star && sample != view.getLong("Tick")) {
                sample = view.getLong("Tick")
                if (history.size >= 60) history.removeFirst()
                history.addLast(view.stellarPower("Current") to view.getLong("CurrentCwu"))
            }
        }
        hits.clear()
        val preferences = UiPreferences.configured()
        val high = contrast || preferences.highContrast()
        val still = reduced || preferences.reducedMotion()
        val now = net.minecraft.Util.getMillis()
        drawSky(g,still,high,now)
        val screen = if (review != null) "review" else if (page == 0) tab else "$tab/$page"
        motion.frame(ProductionLayout.tab(tabs.indexOf(tab)),screen,sample,now,still || high)
        motion.touch.beginConfigured(now * 1_000_000L,still || high)
        // Render.Post truncates to whole GUI units. A graph column can be narrower than three
        // units on small windows, so use the same fractional coordinates as native click events.
        val window = client.window
        val pointerX = client.mouseHandler.xpos() * window.guiScaledWidth / window.screenWidth.coerceAtLeast(1)
        val pointerY = client.mouseHandler.ypos() * window.guiScaledHeight / window.screenHeight.coerceAtLeast(1)
        val canvas = ProductionCanvas(g,type,style,scale,(pointerX-x)/scale,(pointerY-y)/scale,
            high,input.pressed,if (keyboardFocus) focus else "",editing,motion)
        g.pose().pushPose()
        try {
            g.pose().translate(x, y, 370f)
            g.pose().scale(scale, scale, 1f)
            paint(canvas,view,high)
            if (star && input.pressed.isNotEmpty() && hits.none { it.id == input.pressed }) input.pressed = ""
            g.flush()
        } finally { g.pose().popPose() }
        // Native tooltips use unscaled screen coordinates and their own depth.
        canvas.tooltip()?.let { hint ->
            if (star) {
                val width = (host.width - 24).coerceIn(1, 300)
                g.renderTooltip(client.font, client.font.split(hint, width), DefaultTooltipPositioner.INSTANCE, mx, my)
            } else g.renderTooltip(client.font,hint,mx,my)
        }
    }

    private fun drawSky(g: GuiGraphics, reduced: Boolean, high: Boolean, now: Long) {
        if (!reduced && lastFrame != 0L && client.isWindowActive)
            elapsed = (elapsed + (now-lastFrame).coerceIn(0,100)) % 120000
        lastFrame = now
        g.flush()
        RenderSystem.depthMask(true)
        RenderSystem.clear(GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX)
        g.fill(0,0,host.width,host.height,style.base)
        val scene = sky()
        if (high || scene == 2) {
            AsteriaFirmament.hide()
            return
        }
        val cx = (x+73*scale)/host.width.coerceAtLeast(1)
        val cy = 1f-(y+260*scale)/host.height.coerceAtLeast(1)
        usingSky = true
        AsteriaFirmament.draw(g,scene+1,elapsed/1000f,reduced,cx,cy)
    }

    // Follow the page by default. A manual choice stays fixed while browsing this menu.
    private fun sky(): Int = choice ?: when {
        star && MillenniumSky.theme() == 2 -> 2
        star && MillenniumSky.theme() in 8..11 -> MillenniumSky.theme()
        tab == "compose" -> 8
        tab == "mine" -> 9
        tab == "history" || tab == "dispatch" -> 10
        tab == "queue" -> 9
        tab == "products" -> 8
        else -> 11
    }

    private fun nextSky(): Int = when (sky()) {
        11 -> 2
        2 -> 8
        else -> sky()+1
    }

    private fun changeSky() {
        choice = nextSky()
        client.narrator.sayNow(skyTitle(sky()))
    }

    fun dispose() {
        if (usingSky) AsteriaFirmament.release()
        usingSky = false
    }

    private fun paint(c: ProductionCanvas, view: CompoundTag?, high: Boolean) {
        val question = review
        val state = when {
            view == null -> "sync"
            !view.getBoolean("Edit") -> "read"
            question?.stale == true -> "invalid"
            reply.isNotEmpty() -> reply
            else -> "edit"
        }
        val name = Component.translatable(if (star) "block.gt_shanhai.millennium_stars" else "block.gt_shanhai.asteria")
        c.shell(planText(if (question == null) tab else "confirm"),name,state)
        fun button(b: Box, id: String, label: Component, icon: String? = null, primary: Boolean = false,
                   enabled: Boolean = true, action: () -> Unit) {
            c.button(b,id,label,primary,enabled,icon)
            if (enabled) hits += Hit(id,b,label,action)
        }
        c.rail()
        tabs.forEachIndexed { i,id ->
            val box = ProductionLayout.tab(i)
            c.tab(box,id,tab == id,question == null)
            if (question == null) hits += Hit(id,box,planText(id)) { navigate(id) }
        }
        if (question != null) {
            val command = question.command
            val key = command.getString("Action")
            val note = when (key) {
                "apply", "reset" -> "miningNote"
                "dispatch", "release" -> "ruleNote"
                else -> "planNote"
            }
            val parameters = when (key) {
                "dispatch", "release" -> literal(command.getString("Address"))
                "apply" -> planText("limits",count(command.getLong("Min")),limitText(command.getLong("Max")),
                    limitText(command.getLong("Cwu")))
                "add" -> planText(if (command.getBoolean("Skip")) "skip" else "wait").also {
                    if (command.getString("Recipe").contains(":millennium_synthesis/"))
                        it.append(" · ").append(planText("Stock")).append("  ").append(count(command.getLong("Stock")))
                    if (MillenniumFuel.find(ResourceLocation.tryParse(command.getString("Recipe")))?.wireless() == true)
                        it.append(" · ").append(planText("wirelessOwner"))
                }
                else -> null
            }
            c.review(question.detail,planText(note),parameters)
            button(ProductionLayout.reviewButton(false,star,key),"cancel",planText("cancel"),"millennium/cancel") { back() }
            button(ProductionLayout.reviewButton(true,star,key),"confirm",planText("confirm"),"millennium/yes",true,
                view?.getBoolean("Edit") == true && pending < 0 && !question.stale) { send(question) }
            c.footer(if (question.stale) techText("receipt.stale") else null)
            return
        }
        if (!high) {
            val skyLabel = Component.translatable("gt_shanhai.millennium.ui.shell.sky_tip",
                skyTitle(sky()),skyTitle(nextSky()),Component.empty())
            button(Box(465,13,28,26),"sky",skyLabel,"millennium/orbit") { changeSky() }
        }
        button(ProductionLayout.back,"back",planText("close"),"millennium/back") { back() }
        if (view != null) {
            val form = Form(view)
            form.build()
            val controls = form.rows.filter { it.primary }
            val data = form.rows.filterNot { it.primary }
            val capacity = ProductionLayout.capacity(controls.isNotEmpty())
            pages = maxOf(1,(data.size+capacity-1)/capacity)
            page = minOf(page,pages-1)
            if (pages > 1) {
                button(ProductionLayout.previous,"prev",literal("‹   ${page+1}"),enabled=page>0) { changePage(-1) }
                button(ProductionLayout.next,"next",literal("$pages   ›"),enabled=page+1<pages) { changePage(1) }
            }
            val formPage = tab == "compose" || tab == "mine"
            val rows = if (formPage) {
                // Keep the group selector under the pointer when its next group has different fields.
                val second = if (star) "jobGroup" else "policy"
                data.sortedBy { when (it.id) { "recipe" -> 0; second -> 1; "Count" -> 2; "shortage" -> 3; else -> 4 } }
            } else data.drop(page*capacity).take(capacity)
            rows.forEachIndexed { i,row ->
                val enabled = row.run != null && form.editable
                val box = if (formPage) ProductionLayout.field(i,rows.size)
                    else ProductionLayout.line(i,rows.size,controls.isNotEmpty(),tab == "history")
                if (formPage) c.field(box,row.id,row.title,row.value,enabled,row.numeric)
                else c.line(box,row.id,row.title,row.value,enabled,i)
                if (enabled) hits += Hit(row.id,box,row.title.copy().append("  ").append(row.value),row.run!!)
            }
            if (formPage) c.summary(controls.first().value,controls.first().run != null || !form.editable)
            if (tab == "history") c.graph(history)
            controls.forEachIndexed { i,row ->
                val b = ProductionLayout.action(i,controls.size)
                val label = if (row.id == "loop") row.title.copy().append(" · ").append(row.value) else row.title
                val main = when (row.id) {
                    "add", "apply", "start", "dispatch" -> true
                    "stop" -> !star || view.getBoolean("Running")
                    else -> false
                }
                val detail = row.title.copy().append("  ").append(row.value)
                // The dispatch tab and its submit button share a translation, not a hit target.
                val id = if (row.id == "dispatch") "applyDispatch" else row.id
                c.button(b,id,label,main,row.run!=null,if (main) "asteria/next" else null,detail)
                if (row.run != null) hits += Hit(id,b,detail,row.run)
            }
        }
        c.footer(when {
            editing.isNotEmpty() -> planText("typing")
            tab == "dispatch" && reply == "invalid" -> techText("receipt.stale")
            else -> planText("hint.$tab")
        })
    }
}
