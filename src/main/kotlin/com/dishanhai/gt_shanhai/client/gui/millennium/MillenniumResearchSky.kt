package com.dishanhai.gt_shanhai.client.gui.millennium

import kotlin.random.Random

/** Local to the client, including across menu reopenings. Never writes the terminal preference. */
internal object MillenniumResearchSky {
    private val themes = listOf(0, 1, 3) // 2 is the explicit off setting
    private var last = -1

    fun next(random: Random = Random.Default): Int =
        themes.filterNot { it == last }.random(random).also { last = it }
}
