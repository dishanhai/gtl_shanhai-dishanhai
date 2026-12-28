package com.dishanhai.gt_shanhai.common.culture

import java.time.LocalDate
import java.time.ZoneId

internal const val SHOW_MS = 26_000L
internal const val TURN_START_MS = 10_400L
internal const val TURN_MS = 3_200L
internal const val MIDPOINT_MS = TURN_START_MS + TURN_MS / 2

/** The lead-in is still New Year's Eve. Only DAY authorizes the new greeting. */
enum class NewYearWindow { CLOSED, EVE, LEAD_IN, DAY }

internal class NewYearSchedule(zone: ZoneId) {
    private val first = LocalDate.of(2027, 1, 1)
    private val start = first.minusDays(1).atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
    private val midnight = first.atStartOfDay(zone).toInstant().toEpochMilli()
    private val end = first.plusDays(4).atStartOfDay(zone).toInstant().toEpochMilli()

    fun at(now: Long): NewYearWindow = when {
        now < start || now >= end -> NewYearWindow.CLOSED
        now >= midnight -> NewYearWindow.DAY
        now >= midnight - MIDPOINT_MS -> NewYearWindow.LEAD_IN
        else -> NewYearWindow.EVE
    }

    fun remaining(now: Long): Long = when (at(now)) {
        NewYearWindow.CLOSED -> 0
        NewYearWindow.DAY -> end - now
        else -> midnight - now
    }
}
