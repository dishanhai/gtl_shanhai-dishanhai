package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea

/** Desktop atlas. Every visible control is picked from its painted rectangle. */
internal class MillenniumAtlas(
    top: WorkbenchArea, foot: WorkbenchArea, legend: WorkbenchArea, rail: Int, roomy: Boolean,
) {
    private val space = if (roomy) 10 else 5
    private val icon = if (roomy) 32 else 23
    val brand = top.copy(x = top.x + space, width = rail)
    private val tab = (top.width / 8).coerceIn(76, 142)
    val star = top.copy(x = brand.right + space, width = tab)
    val line = star.moved(tab + space, 0)
    val back = top.copy(x = top.right - space - icon * 2, width = icon * 2)
    val immerse = back.copy(x = back.x - icon - space, width = icon)
    val rules = immerse.moved(-icon, 0)
    val search = rules.moved(-icon, 0)
    val data = top.copy(x = line.right + space, width = search.x - line.right - space * 2)
    val input = top.copy(x = data.x, width = search.right - data.x).inset(3)

    val current = foot.copy(x = brand.x, width = rail + space)
    val options = foot.copy(x = foot.right - space - icon, width = icon)
    private val operation = (foot.width / 8).coerceIn(72, 118)
    val structure = foot.copy(x = options.x - operation, width = operation)
    val compare = structure.moved(-operation, 0)
    val links = compare.copy(x = compare.x - operation * 3 / 4, width = operation * 3 / 4)
    val hints = foot.copy(x = current.right + space, width = links.x - current.right - 2 * space)
    val next = hints.copy(x = hints.x + (hints.width - minOf(hints.width, 160)) / 2, width = minOf(hints.width, 160))

    private val key = legend.height - 2
    val fit = legend.copy(x = legend.right - key - space, width = key, y = legend.y + 1, height = key)
    val plus = fit.moved(-key, 0)
    val percent = plus.copy(x = plus.x - 35, width = 35)
    val minus = plus.copy(x = percent.x - key)
    val camera = legend.copy(x = minus.x - 1, width = fit.right - minus.x + 2)
    val states = legend.copy(width = camera.x - legend.x - space)

    val topTargets get() = listOf(brand, star, line, data, search, rules, immerse, back)
    val footTargets get() = listOf(current, hints, links, compare, structure, options)
    val legendTargets get() = listOf(states, minus, percent, plus, fit)
}
