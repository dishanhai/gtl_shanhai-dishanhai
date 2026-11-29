package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command.*
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.Minecraft
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraft.nbt.NbtOps
import net.minecraft.core.GlobalPos
import java.util.Locale

internal class StellarEvolutionPages(private val sync: StarLifterTerminalSync, private val host: Host) {
    interface Host {
        fun panel(g: GuiGraphics, x: Int, y: Int, width: Int, height: Int)
        fun line(g: GuiGraphics, text: Component, x: Int, y: Int, width: Int, color: Int)
        fun button(x: Int, y: Int, width: Int, height: Int, text: Component, color: Int,
                   selected: Boolean, enabled: Boolean, action: Runnable)
        fun tooltip(x: Int, y: Int, width: Int, height: Int, text: Component)
        fun openEngineering()
        fun openResearchWorkspace()
        fun replayResearchWorkspace()
        fun focusStructure(position: CompoundTag)
        fun resetCamera()
        fun playSubmit()
    }

    val canvas = StellarResearchCanvas()
    private var roleIndex = 0
    var locating = false
        private set
    private var legacyPosition = 0
    private var legacyStart = -1L
    private var starIndex = 0
    private var observedStage = -1
    private var promotionTarget = -1
    private var promotionStart = -1L

    fun research(g: GuiGraphics, sx: Int, sy: Int, shift: Int, growth: Int, mx: Int, my: Int) {
        val state = sync.group("evolution")
        val research = sync.group("evolutionResearch")
        val pending = sync.pendingResearch()
        canvas.initialize(sync.group("evolutionGraph"), state.getString("nextTechnology"))
        canvas.refresh(state, research)
        canvas.drawPreview(g, sx, sy, shift, 114 + growth, mx, my, pending)
        host.button(120, 47, 33, 12, StellarResearchCanvas.label("expand"), CYAN, false, true, host::openResearchWorkspace)
        host.button(157, 47, 57, 12, canvas.branch(), MUTED, false, true, canvas::cycleBranch)
        host.button(217, 47, 51, 12, label("engineering.title"), GOLD, false, true, host::openEngineering)
        val node = canvas.selection() ?: return
        val tech = node.technology
        host.line(g, StellarResearchCanvas.name(node.id), 158, 61, 109, CYAN)
        val response = sync.response(EVOLUTION_RESEARCH)
        val status = when {
            pending == node.id -> label("tree.pending")
            response != null && !response.pending() && !response.successful() ->
                Component.translatable(StarLifterTerminal.TEXT + response.message())
            else -> label("tree.${node.status}")
        }
        host.line(g, status, 158, 70, 109, if (node.maximum > 0) CYAN else MUTED)
        host.line(g, label("tree.cost", node.cost, node.missing), 158, 79, 109, GOLD)
        if (mx in 156..268 && my in 60..86) {
            val dependencies = Component.empty()
            for (id in tech.prerequisites()) {
                if (dependencies.siblings.isNotEmpty()) dependencies.append(", ")
                dependencies.append(StellarResearchCanvas.name(id))
            }
            host.tooltip(156, 60, 113, 27, label("tree.detail", StellarResearchCanvas.name(node.id),
                StellarEvolutionCommands.stageName(tech.stage()), tech.tier(), node.level, label("tree.effect.${tech.effect()}"),
                tech.bonus(), node.cost, node.missing, dependencies))
        }
        val manage = state.getBoolean("canManage")
        submit(157, 89, 31, label("tree.one"), EVOLUTION_RESEARCH, manage && node.maximum > 0, node.id, 1)
        submit(190, 89, 32, label("tree.batch", minOf(10, node.maximum)), EVOLUTION_RESEARCH,
            manage && node.maximum > 1, node.id, 10)
        submit(224, 89, 44, label("tree.max", node.maximum), EVOLUTION_RESEARCH,
            manage && node.maximum > 0, node.id, Int.MAX_VALUE)
        if (node.queue > 0) {
            submit(157, 102, 53, label("tree.priority", node.priority), EVOLUTION_QUEUE,
                manage && node.priority > 1, node.id, node.queue, priority = true)
            submit(212, 102, 56, label("tree.remove", node.queue), EVOLUTION_QUEUE, manage, node.id, 0)
        } else {
            submit(157, 102, 54, label("tree.queue"), EVOLUTION_QUEUE, manage && node.status != "complete", node.id, 1)
            submit(213, 102, 55, label("tree.queue_batch"), EVOLUTION_QUEUE, manage && tech.growth() > 0, node.id, 10)
        }
        if (growth >= 15) {
            host.line(g, label("tree.balance", state.getString("research")), 158, 117, 109, MUTED)
            tech.prerequisites().firstOrNull()?.let { parent ->
                host.button(157, 128, 111, 12, StellarResearchCanvas.name(parent), VIOLET, false, true) { canvas.focus(parent) }
            }
        }
    }

    fun upgradeRole(): CompoundTag = sync.group("evolutionEngineering").getList("roles", Tag.TAG_COMPOUND.toInt())
        .getCompound(roleIndex)

    fun engineering(g: GuiGraphics, growth: Int, mx: Int, my: Int) {
        val detail = sync.group("evolutionEngineering")
        host.panel(g, 154, 46, 117, 68 + growth)
        if (!detail.contains("roles")) return
        val role = upgradeRole()
        host.line(g, label("engineering.target", StellarEvolutionCommands.stageName(detail.getInt("stage")),
            detail.getInt("tier"), detail.getInt("coverage")), 158, 48, 109, CYAN)
        host.button(157, 58, 110, 12, label("engineering.role.${role.getString("role")}"), GOLD, false, true) {
            roleIndex = (roleIndex + 1) % StellarStructureTiers.Role.entries.size
            if (locating) host.resetCamera()
            locating = false
        }
        val count = role.getIntArray("counts")
        if (count.size == 4) host.line(g, label("engineering.counts", count[0], count[1], count[2], count[3]), 159, 71, 109, BRIGHT)
        host.line(g, label("engineering.deficit", role.getInt("coverage"), role.getInt("missing")), 159, 80, 109,
            if (role.getInt("missing") == 0) CYAN else ALERT)
        host.line(g, label("engineering.cost", detail.getString("cost")), 159, 89, 109, GOLD)
        val manage = sync.group("evolution").getBoolean("canManage")
        submit(157, 101, 53, label("promote"), EVOLUTION_PROMOTE, manage && detail.getBoolean("promote"))
        submit(212, 101, 56, label("engineering.upgrade"), EVOLUTION_UPGRADE,
            manage && role.getBoolean("upgrade"), amount = role.getInt("from"), pos = role.getLong("pos"))
        if (role.contains("pos")) {
            host.button(8, 46, 76, 11, Component.translatable(StarLifterTerminal.TEXT + "diagnostic.locate"), ALERT, locating, true) {
                locating = !locating
                if (locating) host.focusStructure(role) else host.resetCamera()
            }
            val from = role.getInt("from")
            if (from in 1..3) {
                val sample = when (role.getString("role").lowercase(Locale.ROOT)) {
                    "controller", "compute" -> DShanhaiBlocks.STAR_LIFTER_TERMINAL.get()
                    "parallel" -> DShanhaiBlocks.STAR_LIFTER_MANIFOLD.get()
                    "network" -> DShanhaiBlocks.STAR_LIFTER_INTERFACE.get()
                    "transfer" -> DShanhaiBlocks.STAR_LIFTER_SHELL.getValue(StarLifterGeometry.Surface.CONDUIT).get()
                    "energy" -> DShanhaiBlocks.STAR_LIFTER_SHELL.getValue(StarLifterGeometry.Surface.SOCKET).get()
                    "extraction" -> DShanhaiBlocks.STAR_LIFTER_SHELL.getValue(StarLifterGeometry.Surface.EXTRACTOR).get()
                    else -> DShanhaiBlocks.STAR_LIFTER_INNER_LATCH.get()
                }
                val before = StellarMaterialTier.of(from)
                val after = StellarMaterialTier.of(from + 1)
                g.renderItem(before.model(sample), 88, 45)
                g.renderItem(after.model(sample), 120, 45)
                host.line(g, Component.literal("→"), 108, 49, 10, CYAN)
                host.tooltip(88, 45, 48, 16, Component.translatable(StarLifterTerminal.TEXT + "material.compare",
                    before.title(), after.title()))
            }
        }
        val energy = detail.getInt("energy") / 10.0
        val research = detail.getInt("research") / 10.0
        if (mx in 154..270 && my in 70..99) {
            val material = if (role.contains("material")) Component.translatable(role.getString("material")) else Component.literal("—")
            host.tooltip(154, 70, 117, 30, label("engineering.projection", detail.getLong("parallel"),
                energy, research, detail.getString("missingPoints"), material, role.getInt("available"), role.getInt("missing")))
        }
        if (growth >= 24) {
            host.line(g, label("engineering.parallel", detail.getLong("parallel")), 159, 116, 109, CYAN)
            host.line(g, label("engineering.factors", energy, research), 159, 125, 109, MUTED)
        }
    }

    fun legacy(g: GuiGraphics, growth: Int, mx: Int, my: Int, now: Long, reduced: Boolean) {
        val data = sync.group("evolutionLegacy")
        host.panel(g, 5, 46, 266, 68 + growth)
        if (!data.getBoolean("Claimed")) return
        val tier = data.getString("Tier").lowercase(Locale.ROOT)
        val phase = if (legacyStart >= 0 && !reduced) (now - legacyStart) / 560 else 5
        if (phase < 5) {
            val stage = (phase * 3 + (now - legacyStart) % 560 / 188).toInt().coerceIn(0, 14)
            host.line(g, legacyText("signal.$phase"), 10, 51, 198, GOLD)
            val center = 138
            for (step in 0..14) {
                val left = 12 + step * 17
                val color = if (step <= stage) GOLD else 0xff384461.toInt()
                g.fill(left, 76, left + 14, 81, color)
            }
            val radius = 10 + ((now - legacyStart) % 560 / 22).toInt()
            g.renderOutline(center - radius, 77 - radius / 2, radius * 2, radius, 0x55fff1c7)
            host.line(g, StellarEvolutionCommands.stageName(stage).let(Component::literal), 10, 86, 240, BRIGHT)
            host.button(217, 49, 49, 12, legacyText("archive.skip"), GOLD, false, true) { skipLegacy() }
            return
        }
        legacyStart = -1L
        val source = data.getString("Source").substringAfter(':')
        val variant = when (tier) {
            "ordinary", "advanced" -> data.getInt("Dialogue").toString()
            "ascension" -> "omega"
            else -> "high"
        }
        val dialogue = legacyText("dialogue.$source.$variant")
        val unlocked = data.getList("Technology", Tag.TAG_STRING.toInt())
        host.line(g, legacyText("tier.$tier"), 10, 50, 148, GOLD)
        host.button(216, 48, 50, 12, legacyText("archive.replay"), GOLD, false, true, host::replayResearchWorkspace)
        host.line(g, legacyText("source.$source"), 10, 61, 146, BRIGHT)
        host.line(g, dialogue, 10, 71, 146, MUTED)
        host.line(g, legacyText("archive.stage", StellarEvolutionCommands.stageName(data.getInt("PreviousStage")),
            StellarEvolutionCommands.stageName(data.getInt("Stage"))), 10, 81, 145, CYAN)
        host.line(g, legacyText("archive.time", data.getLong("GameTime"), data.getString("Points")), 10, 91, 145, MUTED)
        val caps = legacyText("archive.capacity", formatted(data.getLong("PreviousCap")), formatted(data.getLong("Cap")))
        host.line(g, caps, 10, 101, 145, GOLD)
        host.line(g, legacyText("archive.technologies", unlocked.size), 161, 61, 105, CYAN)
        val rows = (42 + growth) / 10
        legacyPosition = legacyPosition.coerceIn(0, (unlocked.size - rows).coerceAtLeast(0))
        for (i in 0 until minOf(rows, unlocked.size - legacyPosition)) {
            host.line(g, StellarResearchCanvas.name(unlocked.getString(legacyPosition + i)), 161, 72 + i * 10, 104, BRIGHT)
        }
        if (mx in 10..153 && my in 60..79) {
            val sourcePosition = GlobalPos.CODEC.parse(NbtOps.INSTANCE, data.get("SourcePosition")).result().orElse(null)
            val text = Component.empty().append(dialogue)
            if (sourcePosition != null) text.append("\n${sourcePosition.dimension().location()} ${sourcePosition.pos().toShortString()}")
            host.tooltip(10, 60, 144, 20, text)
        } else if (mx in 10..153 && my in 101..112) {
            host.tooltip(10, 101, 144, 12, caps)
        }
    }

    fun scrollLegacy(x: Double, y: Double, delta: Double): Boolean {
        if (x < 156 || x >= 271 || y < 60 || y >= 178) return false
        legacyPosition = (legacyPosition - delta.toInt()).coerceAtLeast(0)
        return true
    }

    fun skipLegacy(): Boolean {
        val playing = legacyStart >= 0
        legacyStart = -1
        return playing
    }

    fun startLegacy(now: Long) {
        legacyStart = now
    }

    fun observeStage(stage: Int, operating: Int, now: Long) {
        if (observedStage >= 0 && stage > observedStage && operating == stage) {
            promotionTarget = stage
            promotionStart = now
        }
        observedStage = stage
    }

    fun promotion(g: GuiGraphics, now: Long, reduced: Boolean) {
        if (reduced || promotionStart < 0) return
        val elapsed = now - promotionStart
        if (elapsed >= 1450) return
        val step = (elapsed / 360).toInt()
        val color = if (promotionTarget == 14) GOLD else CYAN
        g.fill(7, 47, 269, 71, 0xea0b1123.toInt())
        val reveal = (elapsed * 259 / 1450).toInt()
        g.fill(8, 69, 8 + reveal, 70, color)
        host.line(g, label("promotion.$step", StellarEvolutionCommands.stageName(promotionTarget)), 11, 54, 245, color)
    }

    fun skipPromotion(now: Long): Boolean {
        if (promotionStart < 0 || now - promotionStart >= 1450) return false
        promotionStart = -1
        return true
    }

    fun network(g: GuiGraphics, growth: Int, mx: Int, my: Int) {
        val status = sync.group("evolution")
        val data = sync.group("evolutionNetwork")
        host.panel(g, 5, 46, 266, 68 + growth)
        val stars = data.getList("stars", Tag.TAG_COMPOUND.toInt())
        if (stars.isEmpty()) return
        starIndex = starIndex.coerceIn(0, stars.size - 1)
        val star = stars.getCompound(starIndex)
        val id = star.getUUID("id").toString()
        val type = star.getString("type")
        host.button(9, 49, 146, 11, label("network.selected", starIndex + 1, stars.size, label("network.type.$type")),
            if (star.getBoolean("available")) CYAN else ALERT, false, true) { starIndex = (starIndex + 1) % stars.size }
        host.button(158, 49, 109, 11, label("network.connections", stars.size, data.getInt("connections")),
            CYAN, false, true) { Minecraft.getInstance().keyboardHandler.clipboard = id }
        val details = listOf("original", "remaining", "extracted", "accessible")
        for ((index, key) in details.withIndex()) {
            val amount = star.getString(key)
            val top = 62 + index * 10
            val text = label("network.$key", abbreviated(amount))
            host.button(9, top, 146, 9, text, if (index == 3) GOLD else MUTED, false, true) {
                Minecraft.getInstance().keyboardHandler.clipboard = amount
            }
            if (mx in 9..154 && my in top until top + 9) {
                host.tooltip(9, top, 146, 9, label("network.$key", amount))
            }
        }
        val layers = star.getList("layers", Tag.TAG_COMPOUND.toInt())
        for (index in 0 until layers.size) {
            val layer = layers.getCompound(index)
            val left = 161 + index * 26
            val original = layer.getString("original").toBigInteger()
            val remaining = layer.getString("remaining").toBigInteger()
            val filled = if (original.signum() > 0) (remaining * java.math.BigInteger.valueOf(23) / original).toInt() else 0
            g.fill(left, 65, left + 23, 72, 0xff263147.toInt())
            g.fill(left, 65, left + filled, 72, if (index < status.getInt("operatingTier")) CYAN else VIOLET)
            if (mx in left until left + 23 && my in 64..72) {
                host.tooltip(left, 64, 23, 9, label("network.layer", index + 1, remaining, original))
            }
        }
        host.line(g, label("network.batches", data.getLong("batches")), 160, 76, 106, BRIGHT)
        host.line(g, label("network.buffer", data.getInt("outputKeys"), abbreviated(data.getString("outputUnits"))), 160, 86, 106, GOLD)
        host.line(g, label("network.energy", abbreviated(data.getString("energy"))), 160, 96, 106, MUTED)
        host.line(g, label("network.parallel", status.getLong("parallel"), status.getLong("theoretical")), 160, 106, 106, CYAN)
        val priority = StellarStarPriority.parse(data.getString("priority")) ?: StellarStarPriority.BALANCED
        val next = StellarStarPriority.entries[(priority.ordinal + 1) % StellarStarPriority.entries.size]
        submit(9, 101, 146, label("network.priority.${priority.id()}"), EVOLUTION_PRIORITY, status.getBoolean("canManage"), next.id())
        if (mx in 158..266 && my in 49..59) host.tooltip(158, 49, 109, 11, Component.literal(id))
        if (mx in 159..266 && my in 86..95) {
            host.tooltip(159, 86, 108, 10, label("network.buffer", data.getInt("outputKeys"), data.getString("outputUnits")))
        }
        if (growth >= 16) {
            val recipes = data.getList("recipes", Tag.TAG_STRING.toInt()).map(Tag::getAsString)
            val recipe = data.getString("recipe")
            val title = label("network.recipe", recipe)
            if (recipes.size > 1) {
                submit(9, 115, 258, title, EVOLUTION_RECIPE, status.getBoolean("canManage"),
                    recipes[(recipes.indexOf(recipe) + 1) % recipes.size])
            } else {
                host.line(g, title, 10, 116, 255, MUTED)
            }
        }
    }

    private fun abbreviated(value: String): String = if (value.length <= 11) value
        else "${value.first()}.${value.substring(1, 4)}e${value.length - 1}"
    private fun formatted(number: Long): String = String.format(Locale.ROOT, "%,d", number)
    private fun legacyText(key: String, vararg args: Any) = Component.translatable(StellarLegacy.TEXT + key, *args)

    private fun submit(x: Int, y: Int, width: Int, text: Component, command: StarLifterTerminalSync.Command,
                       available: Boolean, id: String = "", amount: Int = 0, pos: Long = 0, priority: Boolean = false) {
        val pending = sync.response(command)?.pending() ?: false
        host.button(x, y, width, 11, text, if (available) CYAN else MUTED, false, available && !pending) {
            if (sync.submit(command, priority, id, amount, pos)) host.playSubmit()
        }
    }

    private fun label(key: String, vararg args: Any) = Component.translatable(StarLifterTerminal.TEXT + "evolution." + key, *args)

    private companion object {
        const val BRIGHT = 0xfff0efff.toInt()
        const val MUTED = 0xffadb5d6.toInt()
        const val GOLD = 0xfff5d798.toInt()
        const val CYAN = 0xff8de3ec.toInt()
        const val VIOLET = 0xffc7adff.toInt()
        const val ALERT = 0xffffad92.toInt()
    }
}
