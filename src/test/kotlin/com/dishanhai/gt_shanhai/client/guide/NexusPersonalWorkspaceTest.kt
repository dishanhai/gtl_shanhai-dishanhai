// Author: dishanhai
package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.client.guide.NexusPersonalWorkspace.Entries
import com.dishanhai.gt_shanhai.client.guide.NexusPersonalWorkspace.Position
import com.dishanhai.gt_shanhai.client.guide.NexusPersonalWorkspace.Scope
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Path
import java.util.UUID

class NexusPersonalWorkspaceTest {
    @Test
    fun scopesSeparateAccountsWorldsAndRemoteEndpoints() {
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()
        val world = Path.of("saves", "first")
        assertEquals(Scope.world(first, world), Scope.world(first, Path.of("saves", ".", "first")))
        assertNotEquals(Scope.world(first, world), Scope.world(first, Path.of("saves", "second")))
        assertNotEquals(Scope.world(first, world), Scope.world(second, world))
        val server = Scope.server(first, "example.org")
        assertEquals(server, Scope.server(first, "EXAMPLE.org:25565"))
        assertNotEquals(server, Scope.server(first, "example.org:25566"))
        assertNotEquals(server, Scope.server(second, "example.org"))
        assertNotEquals(server, Scope.world(first, Path.of("example.org")))
        assertFalse(server.key.contains("example.org"))
    }

    @Test
    fun legacyOffsetsKeepLocaleLayoutAndSemanticReadingPosition() {
        val target = "gt_shanhai:star_lifter#structure"
        assertEquals(Position(target, "zh_cn", "STANDARD", 127.5),
            NexusPersonalWorkspace.legacyPosition("zh_cn|$target=127.5"))
        assertEquals(Position(target, "en_us", "SPLIT", 63.0, "id:structure", 42, 16, -2.5),
            NexusPersonalWorkspace.legacyPosition("SPLIT|en_us|$target=63.0|id:structure|42|16|-2.5"))
        assertEquals("COMPARISON", NexusPersonalWorkspace.legacyPosition("COMPARISON|en_us|$target=3.0")?.view)
        assertNull(NexusPersonalWorkspace.legacyPosition("en_us|$target=Infinity"))
    }

    @Test
    fun migrationPreservesCurrentPositionAndCanBeRetriedWithoutDuplicates() {
        val one = "gt_shanhai:star_lifter"
        val two = "gt_shanhai:guixu"
        val old = Position(one, "zh_cn", "STANDARD", 30.0)
        val latest = old.copy(pixels = 55.0, progress = 0.6f)
        val localized = old.copy(locale = "en_us")
        val current = Entries(recent = listOf(one), favorites = listOf(one), positions = listOf(latest), last = one)
        val legacy = Entries(recent = listOf(two, one), favorites = listOf(two, one), positions = listOf(old, localized), last = two)
        val imported = current.withLegacy(legacy)
        assertTrue(imported.legacyImported)
        assertEquals(listOf(one, two), imported.recent)
        assertEquals(listOf(two, one), imported.favorites)
        assertEquals(listOf(latest, localized), imported.positions)
        assertEquals(one, imported.last)
        assertEquals(imported, imported.withLegacy(legacy))
    }

    @Test
    fun historyRemainsBoundedAndSeparatesStableSectionDestinations() {
        val first = "gt_shanhai:star_lifter#structure"
        val second = "gt_shanhai:star_lifter#engineering"
        val history = Entries().withVisit(first).withVisit(second).withVisit(first)
        assertEquals(listOf(first, second), history.recent)
        val many = (1..130).fold(history) { entries, index -> entries.withVisit("gt_shanhai:archive_$index") }
        assertEquals(128, many.recent.size)
        assertEquals("gt_shanhai:archive_130", many.recent.first())
        assertFalse(first in many.recent)
    }
}
