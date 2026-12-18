// Author: dishanhai
package com.dishanhai.gt_shanhai.client.loading

import com.dishanhai.gt_shanhai.client.loading.SponsorCredits.Credit

/** The roster is a public snapshot. A name is a search term, never an account identifier. */
internal object SponsorWallModel {
    enum class Tab(val key: String) { STARS("stars"), LIST("list"), HISTORY("history"), ABOUT("about") }

    data class Row(val credit: Credit, val order: Int? = null) {
        val date get() = order?.let { credit.records()[it] }
        val thanksKey get() = when (order) {
            null -> "thanks"
            0 -> "first"
            else -> "again"
        }
    }

    fun rows(credits: List<Credit>, query: String, history: Boolean): List<Row> {
        val term = query.trim()
        val matches = credits.filter { it.name().contains(term, ignoreCase = true) }
        if (!history) return matches.map { Row(it) }
        // Keep duplicate dates, including multiple orders placed on the same day.
        return matches.flatMap { credit -> credit.records().indices.map { Row(credit, it) } }
            .sortedByDescending { it.date }
    }

    data class Page(val count: Int, val capacity: Int, val requested: Int) {
        init { require(capacity > 0 && count >= 0) }
        val last = (count - 1).coerceAtLeast(0) / capacity
        val index = requested.coerceIn(0, last)
        val start = index * capacity
        val end = minOf(count, start + capacity)
    }

    data class Grid(val width: Int, val height: Int, val stars: Boolean) {
        val columns = if (stars) (width / 132).coerceIn(1, 5) else 1
        val rows = (height / if (stars) 46 else 23).coerceAtLeast(1)
        val capacity = columns * rows

        fun cell(index: Int): Cell {
            val col = index % columns
            val row = index / columns
            val w = width / columns
            val h = height / rows
            val inset = if (stars) (w / 14).coerceAtMost(14) else 2
            val jitter = if (stars && columns > 1) (col * 7 + row * 5) % 13 - 6 else 0
            val boxH = minOf(if (stars) 36 else 21, h - 2).coerceAtLeast(1)
            return Cell(col * w + inset, row * h + (h - boxH) / 2 + jitter.coerceIn(-(h - boxH) / 2, (h - boxH) / 2),
                (w - inset * 2).coerceAtLeast(1), boxH)
        }
    }

    data class Cell(val x: Int, val y: Int, val width: Int, val height: Int)
}
