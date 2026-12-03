// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.client.culture.StarHarvesterOpening.id
import com.dishanhai.sh_better_ui.client.gui.layout.AlignmentGeometry.Rect
import com.mojang.math.Axis
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries
import kotlin.math.sin

/** Display stacks come from the same item registry and render path as the inventory. */
internal class SkeletonOpeningGear {
    private data class Equipment(val stack: ItemStack, val quality: Int)
    private val colors = intArrayOf(0xffffbb52.toInt(), 0xffa3fc4f.toInt(), 0xfff67fff.toInt(), 0xfffc663c.toInt())
    private val items = listOf(
        listOf("star_lifter_extractor", "star_lifter_armor", "star_lifter_magnet", "star_lifter_beam"),
        listOf("guixu_event_horizon_matrix", "guixu_horizon_inversion_matrix",
            "guixu_nyarlathotep_link_module", "guixu_hyperdimensional_link_module"),
    ).map { row -> row.mapIndexed { index, name ->
        Equipment(ForgeRegistries.ITEMS.getValue(id(name))?.defaultInstance ?: ItemStack.EMPTY, colors[index])
    } }
    private val slots = listOf(17, 448).map { x -> List(4) { index -> Rect(x + 27.0 + index * 31, 188.0, 26.0, 23.0) } }
    private fun slot(side: Int, x: Double, y: Double) = slots[side].indexOfFirst { it.contains(x, y) }
    private fun equipment(side: Int, index: Int) = items[side][index.coerceAtLeast(0)]

    fun name(side: Int, x: Double, y: Double) = equipment(side, slot(side, x, y)).stack.hoverName
    fun quality(side: Int, x: Double, y: Double) = equipment(side, slot(side, x, y)).quality

    fun render(g: GuiGraphics, side: Int, offset: Int, time: Float, pointerX: Double,
               pointerY: Double, hovered: Boolean, low: Boolean) {
        val x = if (side == 0) 17 else 448
        val selected = if (hovered) slot(side, pointerX, pointerY) else -1
        val model = equipment(side, selected)
        val moving = !low && !hovered
        val parallax = if (moving) ((pointerX - x - 87) / 54.0).coerceIn(-3.0, 3.0).toFloat() else 0f
        val phase = time * 2.8f + side * .9f
        drawItem(g, model.stack, x + 87f + offset + parallax, 144f + if (moving) sin(phase) * 4f else 0f,
            if (hovered) 3.55f else 3.2f, if (moving) sin(phase * .77f) * 29f else 0f)
        val shuffle = (time / 1.75f).toInt() * 127 + 114 + side * 373
        val flicker = ((shuffle xor (shuffle ushr 5)) and 3)
        slots[side].forEachIndexed { index, rect ->
            val xx = rect.x().toInt() + offset
            val y = rect.y().toInt()
            val color = items[side][index].quality
            val highlighted = selected == index || moving && flicker == index
            g.fillGradient(xx, y, xx + 26, y + 23, if (highlighted) 0xff681e35.toInt() else 0xff371627.toInt(),
                0xff180914.toInt())
            g.renderOutline(xx, y, 26, 23, if (highlighted) color else (color and 0x00ffffff) or 0x81000000.toInt())
            drawItem(g, items[side][index].stack, xx + 13f, y + 11.5f, 1f, 0f)
        }
    }

    fun drop(g: GuiGraphics, slot: Int, x: Float, y: Float, size: Float, angle: Float) =
        drawItem(g, items[slot % 2][slot % 4].stack, x, y, size, angle)

    private fun drawItem(g: GuiGraphics, stack: ItemStack, x: Float, y: Float, size: Float, angle: Float) {
        val pose = g.pose()
        pose.pushPose()
        pose.translate(x, y, GUI_ITEM_DEPTH)
        pose.scale(size, size, 1f)
        if (angle != 0f) pose.mulPose(Axis.YP.rotationDegrees(angle))
        // GuiGraphics adds this depth before applying the baked GUI model transform.
        pose.translate(0f, 0f, -GUI_ITEM_DEPTH)
        g.renderItem(stack, -8, -8)
        pose.popPose()
    }

    companion object {
        private const val GUI_ITEM_DEPTH = 150f
    }
}
