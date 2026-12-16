package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks
import net.minecraft.world.item.ItemStack

private val shellIcons by lazy {
    DShanhaiBlocks.MILLENNIUM_SHELL.values.associate { it.get().descriptionId to ItemStack(it.get()) }
}
internal fun upgradeIcon(key: String): ItemStack? = shellIcons[key]

/** Keep the task, warning and controls in place while only the bill and milestones scroll. */
internal class MillenniumUpgradeLayout(frame: WorkbenchArea, rows: Int) {
    val spacious = frame.width >= 585 && frame.height >= 334
    private val w = minOf(636, frame.width - 4)
    private val h = minOf(if (spacious) 366 else 302, frame.height - 2)
    val dialog = WorkbenchArea(frame.x + (frame.width - w) / 2, frame.y + (frame.height - h) / 2, w, h)
    val inner = dialog.inset(if (spacious) 14 else 7)
    val stacked = inner.width < 402
    val head = inner.copy(height = if (spacious) 24 else 19)
    private val detailWidth = (head.width * 35 / 100).coerceAtMost(190)
    val stellar = head.copy(x = head.x + (head.width - detailWidth) / 2, width = detailWidth)
    val heading = head.copy(width = stellar.x - head.x - 4)
    val shield = head.copy(x = stellar.right + 4, width = head.right - stellar.right - 4)
    val footer = inner.copy(y = inner.bottom - if (spacious) 27 else 21, height = if (spacious) 27 else 21)
    val task = inner.copy(y = head.bottom + 5, height = if (spacious) 53 else 40)
    val gap = if (spacious) 15 else 8
    val view = inner.copy(y = task.bottom + 4, height = footer.y - task.bottom - 9)
    val step = if (spacious) 25 else 18
    val railWidth = if (stacked) view.width else view.width * 36 / 100
    val listWidth = if (stacked) view.width else view.width - railWidth - gap
    val pitch = if (spacious) 31 else 21
    val railHeight = 20 + pitch * 6
    val listHeight = if (rows == 0) railHeight else 20 + rows * step
    private val billHeight = listHeight + if (rows == 0) 0 else step + 2
    val contentHeight = if (stacked) billHeight + gap + railHeight else maxOf(railHeight, billHeight)
    fun rail(offset: Int) = WorkbenchArea(view.x, view.y - offset + if (stacked) billHeight + gap else 0,
        railWidth, railHeight)
    fun list(offset: Int) = WorkbenchArea(if (stacked) view.x else view.right - listWidth,
        view.y - offset, listWidth, listHeight)
}
