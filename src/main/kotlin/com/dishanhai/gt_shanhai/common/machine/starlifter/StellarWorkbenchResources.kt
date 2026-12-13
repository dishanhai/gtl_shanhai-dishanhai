package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarWorkbench.Companion.work
import com.dishanhai.gt_shanhai.integration.jei.AdaptiveRecipeUI
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability
import com.gregtechceu.gtceu.api.capability.recipe.IO
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability
import com.gregtechceu.gtceu.api.recipe.GTRecipe
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient
import com.lowdragmc.lowdraglib.gui.util.DrawerHelper
import com.lowdragmc.lowdraglib.side.fluid.FluidStack
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.crafting.Ingredient
import java.math.BigInteger
import java.text.NumberFormat
import java.util.Locale

/** Only visible cells are drawn or interactive, including when the output has hundreds of entries. */
internal class StellarWorkbenchResources(private val glass: StellarSceneGlass) {
    private data class Entry(val item: Array<ItemStack>?, val fluid: Array<FluidStack>?, val amount: Long) {
        fun name(variant: Int): Component = item?.get(variant)?.hoverName ?: fluid!![variant].displayName
        fun variant(tick: Long) = Math.floorMod(tick / 20, (item?.size ?: fluid!!.size).toLong()).toInt()
        fun matches(query: String): Boolean = query.isEmpty() || when {
            item != null -> item.any { it.hoverName.string.lowercase(Locale.ROOT).contains(query) }
            else -> fluid!!.any { it.displayName.string.lowercase(Locale.ROOT).contains(query) }
        }
    }
    private data class Visible(val entry: Entry, val variant: Int, val cell: WorkbenchArea)
    private data class Pane(val offset: Int, val body: WorkbenchArea, val maxOffset: Int)
    private data class Press(val cell: Visible, val button: Int, val reference: Boolean)

    var items = true
    var list = false
    var sorted = false
    private var current: GTRecipe? = null
    private var query = ""
    private var renderedItems = true
    private var renderedSort = false
    private var renderedList = false
    private var inputs = emptyList<Entry>()
    private var outputs = emptyList<Entry>()
    private var input = Pane(0, WorkbenchArea(0, 0, 0, 0), 0)
    private var output = input
    private val visible = ArrayList<Visible>()
    private var pressed: Press? = null
    val isPressed get() = pressed != null
    private val number = NumberFormat.getIntegerInstance()
    private val compact = NumberFormat.getCompactNumberInstance(Locale.ROOT, NumberFormat.Style.SHORT).apply {
        maximumFractionDigits = 1
    }
    private val compactInteger = NumberFormat.getCompactNumberInstance(Locale.ROOT, NumberFormat.Style.SHORT)
    private val counts = object : LinkedHashMap<Pair<Long, Int>, String>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Long, Int>, String>?) = size > 128
    }

    fun clearVisible() {
        visible.clear()
    }

    fun draw(g: GuiGraphics, area: WorkbenchArea, recipe: GTRecipe?, term: String, mx: Int, my: Int): List<Component>? {
        val search = term.trim().lowercase(Locale.ROOT)
        if (recipe !== current || search != query || renderedItems != items || renderedSort != sorted) {
            current = recipe
            query = search
            renderedItems = items
            renderedSort = sorted
            inputs = collect(recipe, IO.IN, search)
            outputs = collect(recipe, IO.OUT, search)
            input = input.copy(offset = 0)
            output = output.copy(offset = 0)
        }
        if (renderedList != list) {
            renderedList = list
            input = input.copy(offset = 0)
            output = output.copy(offset = 0)
        }
        if (area.height < 14 || area.width < 56) return null
        if (area.width / 3 >= 76 && inputs.isNotEmpty()) {
            val preferred = if (list) 124 else 36 + inputs.size.coerceAtMost(4) * 35
            val left = preferred.coerceIn(76, area.width / 3)
            input = pane(g, WorkbenchArea(area.x, area.y, left, area.height), inputs, input.offset, "input", mx, my)
            output = pane(g, WorkbenchArea(area.x + left + 5, area.y, area.width - left - 5, area.height), outputs, output.offset, "output", mx, my)
        } else {
            val extent = if (inputs.isEmpty()) 0 else (area.height / 3).coerceAtMost(79)
            if (extent >= 27) input = pane(g, WorkbenchArea(area.x, area.y, area.width, extent), inputs, input.offset, "input", mx, my)
            else input = Pane(0, WorkbenchArea(area.x, area.y, 0, 0), 0)
            val y = if (extent >= 27) extent + 5 else 0
            output = pane(g, WorkbenchArea(area.x, area.y + y, area.width, area.height - y), outputs, output.offset, "output", mx, my)
        }
        val hovered = hit(mx.toDouble(), my.toDouble()) ?: return null
        val exact = number.format(hovered.entry.amount)
        return buildList {
            val item = hovered.entry.item?.get(hovered.variant)
            if (item != null) addAll(Screen.getTooltipFromItem(Minecraft.getInstance(), item))
            else add(hovered.entry.name(hovered.variant))
            add(work(if (hovered.entry.item != null) "resource.exact_item" else "resource.exact_fluid", exact))
        }
    }

    private fun collect(recipe: GTRecipe?, io: IO, search: String): List<Entry> {
        if (recipe == null) return emptyList()
        val capability = if (items) ItemRecipeCapability.CAP else FluidRecipeCapability.CAP
        val entries = AdaptiveRecipeUI.combinedContents(recipe, io, capability).mapNotNull { content ->
            when (val value = content.content) {
                is SizedIngredient -> value.items.takeIf { it.isNotEmpty() }?.let { Entry(it, null, value.amount.toLong()) }
                is Ingredient -> value.items.takeIf { it.isNotEmpty() }?.let { Entry(it, null, it[0].count.toLong()) }
                is FluidIngredient -> value.getStacks().filterNotNull().takeIf { it.isNotEmpty() }
                    ?.let { Entry(null, it.toTypedArray(), value.amount) }
                else -> null
            }
        }.filter { it.matches(search) }
        return if (sorted) entries.sortedByDescending { it.amount } else entries
    }

    private fun pane(g: GuiGraphics, area: WorkbenchArea, entries: List<Entry>, offset: Int, title: String, mx: Int, my: Int): Pane {
        val m = Minecraft.getInstance()
        val font = m.font
        glass.panel(g, area.x, area.y, area.width, area.height, StellarSceneGlass.Material.DENSE, 0f)
        val heading = work("resource.$title")
        g.drawString(font, font.plainSubstrByWidth(heading.string, (area.width - 8).coerceAtLeast(0)),
            area.x + 4, area.y + 4, StellarTerminalPresentation.CYAN, false)
        val body = WorkbenchArea(area.x + 3, area.y + 15, area.width - 7, (area.height - 17).coerceAtLeast(0))
        val cellHeight = if (list) 21 else 22
        val columns = if (list) 1 else (body.width / 22).coerceAtLeast(1)
        val cellWidth = if (list) body.width else body.width / columns
        val rows = (entries.size + columns - 1) / columns
        val maximum = (rows * cellHeight - body.height).coerceAtLeast(0)
        val at = offset.coerceIn(0, maximum)
        if (body.height <= 0 || cellWidth < 17 || entries.isEmpty()) return Pane(at, body, maximum)
        val firstRow = at / cellHeight
        val afterLast = minOf(rows, (at + body.height + cellHeight - 1) / cellHeight)
        val tick = if (StarLifterTerminalView.reducedMotion()) 0L else m.level?.gameTime ?: 0L
        g.enableScissor(body.x, body.y, body.right, body.bottom)
        try {
            for (index in firstRow * columns..<minOf(entries.size, afterLast * columns)) {
                val entry = entries[index]
                val x = body.x + index % columns * cellWidth
                val y = body.y + index / columns * cellHeight - at
                val cell = WorkbenchArea(x, y, cellWidth - 1, cellHeight - 1)
                val variant = entry.variant(tick)
                val start = maxOf(y, body.y)
                val target = Visible(entry, variant, cell.copy(y = start, height = minOf(cell.bottom, body.bottom) - start))
                val held = pressed?.cell == target && target.cell.contains(mx.toDouble(), my.toDouble())
                val ink = StellarTerminalPresentation.INK
                g.fill(cell.x, cell.y, cell.right, cell.bottom, if (held) 0xc0254758.toInt() else 0x92090e18.toInt())
                val stack = entry.item?.get(variant)
                if (stack != null) g.renderItem(stack, x + 2, y + 2)
                else entry.fluid?.get(variant)?.let { DrawerHelper.drawFluidForGui(g, it, it.amount, x + 2, y + 2, 16, 16) }
                if (list) {
                    g.drawString(font, font.plainSubstrByWidth(entry.name(variant).string, (cell.width - 25).coerceAtLeast(0)), x + 21, y + 2, ink, false)
                    val amount = countLabel(entry.amount, cell.width - 25, font)
                    if (amount.isNotEmpty()) g.drawString(font, amount, x + 21, y + 11, StellarTerminalPresentation.MUTED, false)
                } else if (entry.amount != 1L) {
                    val label = countLabel(entry.amount, cell.width - 2, font)
                    if (label.isNotEmpty()) g.drawString(font, label, cell.right - font.width(label) - 1, cell.bottom - 8, ink, true)
                }
                visible += target
            }
        } finally { g.disableScissor() }
        if (maximum > 0) {
            val thumb = (body.height * body.height / (rows * cellHeight)).coerceAtLeast(3).coerceAtMost(body.height)
            val y = body.y + (body.height - thumb) * at / maximum
            g.fill(body.right + 1, y, body.right + 3, y + thumb, StellarTerminalPresentation.RULE)
        }
        return Pane(at, body, maximum)
    }

    private fun hit(x: Double, y: Double) = visible.firstOrNull { it.cell.contains(x, y) }

    private fun countLabel(amount: Long, width: Int, font: Font): String = counts.getOrPut(amount to width) {
        val candidates = sequence {
            yield(number.format(amount))
            yield(compact.format(amount))
            yield(compactInteger.format(amount))
            yield(StellarTerminalPresentation.compact(BigInteger.valueOf(amount)))
            val digits = amount.toString()
            yield("${digits.first()}e${digits.length - 1}")
        }
        candidates.firstOrNull { font.width(it) <= width }.orEmpty()
    }

    fun press(x: Double, y: Double, button: Int): Boolean {
        if (button !in 0..1) return false
        if (pressed != null) return true
        val cell = hit(x, y) ?: return false
        pressed = Press(cell, button, button == 0 && Screen.hasShiftDown())
        return true
    }

    fun release(x: Double, y: Double, button: Int, terminal: StarLifterTerminalView, recipe: GTRecipe?, available: Boolean): Boolean {
        val press = pressed?.takeIf { it.button == button } ?: return false
        cancelPress()
        if (available && recipe === current && hit(x, y) == press.cell) {
            val (entry, variant) = press.cell
            if (press.reference) terminal.openResearchReference("process")
            else terminal.openWorkbenchIngredient(entry.item?.get(variant), entry.fluid?.get(variant), button == 0)
        }
        return true
    }

    fun cancelPress() { pressed = null }

    fun scroll(x: Double, y: Double, step: Int): Boolean {
        if (visible.isEmpty()) return false
        val pane = when {
            input.body.contains(x, y) -> input
            output.body.contains(x, y) -> output
            else -> return false
        }
        val offset = (pane.offset - step).coerceIn(0, pane.maxOffset)
        if (offset != pane.offset) {
            cancelPress()
            if (pane === input) input = input.copy(offset = offset) else output = output.copy(offset = offset)
        }
        return true
    }
}
