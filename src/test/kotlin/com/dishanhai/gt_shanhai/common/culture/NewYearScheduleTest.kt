package com.dishanhai.gt_shanhai.common.culture

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class NewYearScheduleTest {
    private val utc = NewYearSchedule(ZoneOffset.UTC)

    private fun expect(timestamp: String, window: NewYearWindow, remainingMs: Long) {
        val now = Instant.parse(timestamp).toEpochMilli()
        assertEquals(window, utc.at(now), timestamp)
        assertEquals(remainingMs, utc.remaining(now), timestamp)
    }

    @Test
    fun leadInKeepsTheEveDeadlineUntilServerMidnight() {
        expect("2026-12-31T20:59:59.999Z", NewYearWindow.CLOSED, 0)
        expect("2026-12-31T21:00:00Z", NewYearWindow.EVE, 10_800_000)
        expect("2026-12-31T23:59:47.999Z", NewYearWindow.EVE, 12_001)
        expect("2026-12-31T23:59:48Z", NewYearWindow.LEAD_IN, 12_000)
        expect("2026-12-31T23:59:59.999Z", NewYearWindow.LEAD_IN, 1)
        expect("2027-01-01T00:00:00Z", NewYearWindow.DAY, 345_600_000)
    }

    @Test
    fun allOfJanuaryFourthIsIncludedAndTheEventDoesNotRecur() {
        expect("2026-01-01T00:00:00Z", NewYearWindow.CLOSED, 0)
        expect("2027-01-04T00:00:00Z", NewYearWindow.DAY, 86_400_000)
        expect("2027-01-04T23:59:59.999Z", NewYearWindow.DAY, 1)
        expect("2027-01-05T00:00:00Z", NewYearWindow.CLOSED, 0)
        expect("2027-12-31T21:00:00Z", NewYearWindow.CLOSED, 0)
        expect("2028-01-01T00:00:00Z", NewYearWindow.CLOSED, 0)
    }

    @Test
    fun theSameInstantUsesEachServersTimeZone() {
        val now = Instant.parse("2026-12-31T16:00:00Z").toEpochMilli()
        val bangkok = NewYearSchedule(ZoneId.of("Asia/Bangkok"))
        val shanghai = NewYearSchedule(ZoneId.of("Asia/Shanghai"))
        assertEquals(NewYearWindow.CLOSED, utc.at(now))
        assertEquals(NewYearWindow.EVE, bangkok.at(now))
        assertEquals(3_600_000L, bangkok.remaining(now))
        assertEquals(NewYearWindow.DAY, shanghai.at(now))
        assertEquals(345_600_000L, shanghai.remaining(now))
    }
}
