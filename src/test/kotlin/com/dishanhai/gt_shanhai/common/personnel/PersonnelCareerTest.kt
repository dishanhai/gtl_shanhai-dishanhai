// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import net.minecraft.nbt.CompoundTag
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class PersonnelCareerTest {
    @Test
    fun `journal receipts and award privacy survive a save and reload`() {
        val registry = PersonnelRegistry()
        val employee = profile()
        val colleague = profile()
        registry.profiles[employee.playerId] = employee
        registry.profiles[colleague.playerId] = colleague
        val creative = research(employee, "creative-site", role = "creative")!!
        assertTrue(PersonnelHonors.apply(employee, creative).isEmpty())
        val paid = research(employee, "operator-site", role = "direct")!!
        assertEquals(listOf("first_answer"), PersonnelHonors.apply(employee, paid))
        assertTrue(PersonnelHonors.handle(employee, "honor_feature", "first_answer"))
        assertTrue(PersonnelHonors.handle(employee, "honor_favorite", "first_answer"))

        val reloaded = PersonnelRegistry.load(registry.save(CompoundTag()))
        val restored = reloaded.profiles.getValue(employee.playerId)
        val award = PersonnelHonors.snapshot(restored).getCompound(0)
        assertTrue(award.getBoolean("representative"))
        assertTrue(award.getBoolean("favorite"))
        assertEquals(paid.getString("id"), award.getString("evidenceId"))
        assertEquals(listOf("creative", "direct"), restored.journal.read(1, 11).map { it.getString("role") })
        assertNull(research(restored, "operator-site", role = "direct"))
        assertTrue(reloaded.profiles.getValue(colleague.playerId).honors.isEmpty)
        assertNotNull(research(reloaded.profiles.getValue(colleague.playerId), "operator-site", role = "direct"))
    }

    @Test
    fun `date windows are wall clock half open across leap days and DST`() {
        val now = instant("2024-12-31T12:00:00Z")
        val zone = ZoneId.of("America/New_York")
        val leap = PersonnelReports.period("month:2024-02", now, zone, 0)!!
        assertEquals(instant("2024-02-01T05:00:00Z"), leap.from)
        assertEquals(instant("2024-03-01T05:00:00Z"), leap.to)
        val spring = PersonnelReports.period("custom:2024-03-10:2024-03-10", now, zone, 0)!!
        assertEquals(23 * 3_600_000L, spring.to - spring.from)
        val year = PersonnelReports.period("annual:2024", now, zone, 0)!!
        assertEquals(instant("2025-01-01T05:00:00Z"), year.completeAt)
        assertTrue(year.to < year.completeAt)
        assertNull(PersonnelReports.period("custom:2024-02-30:2024-03-01", now, zone, 0))
        assertNull(PersonnelReports.period("custom:2024-03-15:2024-03-14", now, zone, 0))
        assertNull(PersonnelReports.period("custom:2024-03-15:+999999998-12-31", now, zone, 0))
        assertNull(PersonnelReports.period("annual:2025", now, zone, 0))
    }

    @Test
    fun `snapshots preserve exact amounts per subject while omitting private receipt`() {
        val profile = profile()
        val now = instant("2024-06-15T00:00:00Z")
        val period = PersonnelReports.period("annual:2024", now, ZoneId.of("UTC"), 0)!!
        val value = Long.MAX_VALUE.toString()
        for ((receipt, amount) in listOf("one" to value, "two" to value, "excluded" to "5")) {
            val at = if (receipt == "excluded") period.from - 1 else period.from
            profile.journal.append("research_completed", "orbital", "starlifter", receipt, at, 1, amount = amount)
        }
        profile.journal.append("research_completed", "solar", "starlifter", "extreme", period.from, 1,
            role = "owner", amount = "9".repeat(4096))
        profile.journal.append("official_milestone", "archive", "forge", "unknown_date", now, -1,
            evidence = "historical", occurredAt = 0)
        profile.journal.append("research_completed", "orbital", "starlifter", "end", period.to, 1, amount = "5")

        val snapshot = PersonnelReports.summarize(period, profile.journal.read(period.from, period.to), now, true, now, 1)
        val research = snapshot.getCompound("amounts").getCompound("research_completed")
        assertEquals("18446744073709551614", research.getString("orbital"))
        assertEquals(4096, research.getString("solar").length)
        assertEquals("3", snapshot.getCompound("counts").getString("research_completed"))
        val roles = snapshot.getCompound("roleCounts").getCompound("research_completed")
        assertEquals("2", roles.getString("direct"))
        assertEquals("1", roles.getString("owner"))
        assertEquals(1, snapshot.getInt("recordedDays"))
        assertTrue(snapshot.getBoolean("partial"))
        assertFalse(snapshot.getBoolean("sealed"))
        assertFalse(snapshot.getList("events", 10).getCompound(0).contains("receipt"))
    }

    @Test
    fun `report filters distinguish world clock version and project`() {
        val profile = profile()
        val now = instant("2025-01-01T00:00:00Z")
        profile.journal.append("structure_certified", "site_check", "starlifter", "one", now - 1, 10,
            gameVersion = "4.9.5", project = "stellar_one")
        profile.journal.append("structure_certified", "site_check", "starlifter", "two", now, 20,
            gameVersion = "4.9.6", project = "stellar_two")
        for (selector in listOf("world_phase:0:20", "engineering:stellar_one", "version:4.9.5")) {
            val period = PersonnelReports.period(selector, now, ZoneId.of("UTC"), 0)!!
            val matching = profile.journal.read(period.from, period.to, period.subject)
            val report = PersonnelReports.summarize(period, matching, 0, false, now, 2)
            assertEquals(1, report.getList("events", 10).size, selector)
            assertEquals("stellar_one", report.getList("events", 10).getCompound(0).getString("project"), selector)
        }
    }

    @Test
    fun `period summaries count all retained events within the configured zone`() {
        val profile = profile()
        val zone = ZoneId.of("America/New_York")
        val now = instant("2024-12-31T12:00:00Z")
        val beforeMidnight = instant("2024-03-01T04:59:59Z")
        for (index in 0..129) {
            profile.journal.append("item_crafted", "minecraft:furnace", "forge", "craft/$index", beforeMidnight, index.toLong())
        }
        profile.journal.append("item_crafted", "minecraft:furnace", "forge", "next_day", beforeMidnight + 1_000L, 130)
        val annual = PersonnelReports.period("annual:2024", now, zone, 0)!!
        val report = PersonnelReports.summarize(annual, profile.journal.read(annual.from, annual.to), 0, false, now, 1)
        val periods = report.getList("periodBreakdown", 10)
        assertEquals(112, report.getList("events", 10).size)
        assertEquals(2, periods.size)
        assertEquals("2024-02", periods.getCompound(0).getString("period"))
        assertEquals(130, periods.getCompound(0).getInt("eventCount"))
        assertEquals(1, periods.getCompound(0).getInt("recordedDays"))
        assertEquals("2024-03", periods.getCompound(1).getString("period"))
        assertEquals(1, periods.getCompound(1).getInt("eventCount"))

        val monthly = PersonnelReports.period("month:2024-02", now, zone, 0)!!
        val month = PersonnelReports.summarize(monthly, profile.journal.read(monthly.from, monthly.to), 0, false, now, 1)
        assertEquals("2024-02-29", month.getList("periodBreakdown", 10).getCompound(0).getString("period"))
    }

    @Test
    fun `saved report queries reach older pages and preserve ownership after reload`() {
        val employee = profile()
        val now = instant("2025-01-01T03:00:00Z")
        val registry = PersonnelRegistry()
        registry.profiles[employee.playerId] = employee
        for (index in 1..34) {
            val selector = if (index == 1) "annual:2024" else "engineering:stellar_$index"
            val period = PersonnelReports.period(selector, now, ZoneId.of("America/New_York"), 0)!!
            val report = PersonnelReports.summarize(period, emptyList(), 0, false, now + index, index.toLong())
            employee.reports.put(report.getString("id"), report)
        }
        val restored = PersonnelRegistry.load(registry.save(CompoundTag())).profiles.getValue(employee.playerId)
        val first = PersonnelReports.archivePage(restored, "", 0)
        assertEquals(2, first.getInt("pageCount"))
        assertEquals(32, first.getList("rows", 10).size)
        assertEquals("engineering:stellar_34", first.getList("rows", 10).getCompound(0).getString("selector"))
        val last = PersonnelReports.archivePage(restored, "", Int.MAX_VALUE)
        assertEquals(1, last.getInt("page"))
        assertEquals(2, last.getList("rows", 10).size)
        val match = PersonnelReports.archivePage(restored, "ANNUAL 2024-07-15", 0)
        val archivedId = last.getList("rows", 10).getCompound(1).getString("id")
        assertEquals(1, match.getInt("total"))
        assertEquals(archivedId, match.getList("rows", 10).getCompound(0).getString("id"))
        assertEquals(1, PersonnelReports.archivePage(restored, archivedId, 0).getInt("total"))
        assertEquals(0, PersonnelReports.archivePage(profile(), archivedId, 0).getInt("total"))

        val epoch = PersonnelReports.period("annual:1970", now, ZoneId.of("UTC"), 0)!!
        val epochArchive = PersonnelReports.summarize(epoch, emptyList(), 0, false, now, 1)
        restored.reports.put(epochArchive.getString("id"), epochArchive)
        assertEquals(1, PersonnelReports.archivePage(restored, "1970-06-01", 0).getInt("total"))
    }

    @Test
    fun `a private remembrance can have a valid calendar date independently of its creation time`() {
        val employee = profile()
        val memory = CompoundTag().apply {
            putLong("at", 99L)
            putString("text", "private note")
        }
        employee.career.put("memories", CompoundTag().apply { put("remembrance", memory) })
        assertFalse(PersonnelCareerService.setMemorialDate(profile(), "remembrance", "2024-02-29"))
        assertFalse(PersonnelCareerService.setMemorialDate(employee, "remembrance", "2023-02-29"))
        assertFalse(memory.contains("memorialDate"))
        assertTrue(PersonnelCareerService.setMemorialDate(employee, "remembrance", "2024-02-29"))
        val restored = PersonnelProfile.load(employee.save(UUID.randomUUID()))!!
        val saved = restored.career.getCompound("memories").getCompound("remembrance")
        assertEquals("2024-02-29", saved.getString("memorialDate"))
        assertEquals(99L, saved.getLong("at"))
        assertEquals("private note", saved.getString("text"))
        assertTrue(restored.journal.recent(1).isEmpty())
        assertTrue(PersonnelCareerService.setMemorialDate(restored, "remembrance", ""))
        assertFalse(saved.contains("memorialDate"))
    }

    private fun profile() = PersonnelProfile(UUID.randomUUID(), "Employee", 1L, "existing_world", false)
    private fun instant(value: String) = Instant.parse(value).toEpochMilli()
    private fun research(profile: PersonnelProfile, receipt: String, role: String) = profile.journal.append(
        "research_completed", "stellar_structure", "starlifter", receipt, 10, 1, role = role)
}
