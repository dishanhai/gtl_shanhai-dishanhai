package com.dishanhai.gt_shanhai.common.culture

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggCultureCodec
import com.dishanhai.gt_shanhai.common.easteregg.EasterEggManager
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.UUID

class WorldviewTransmissionTest {
    private val reader = UUID(0, 1)
    private val other = UUID(0, 2)
    private val overworld = ResourceLocation("minecraft", "overworld")

    @Test
    fun readsBuiltinTransmissionsOnlyAfterTheirVerifiedSignalAndPreservesUnlocks() {
        val signals = mapOf(
            "blue_star" to ("stellar_certification" to "passed"),
            "worldline_echoes" to ("stellar_research" to "invested"),
            "hope_remains" to ("stellar_certification" to "all_passed"),
            "starfire_continues" to ("stellar_research" to "tree_complete")
        )
        val registry = registry()
        val binary = checkNotNull(EasterEggManager.snapshot)
        var history = CultureHistory()
        for ((key, signal) in signals) {
            val event = ResourceLocation("gt_shanhai", "worldview/$key")
            val archive = ResourceLocation("gt_shanhai", "archives/worldview/$key")
            val (type, target) = signal
            val definition = checkNotNull(binary.catalog().definitions()[EasterEggManager.parameter(archive.toString())])
            assertTrue(listOf("zh_cn", "zh_tw", "en_us").all { EasterEggManager.text(definition.content(), it)?.isNotBlank() == true })
            assertFalse(history.hasArchive(reader, archive))
            assertFalse(registry.candidates(type, "failed").any { pool -> pool.tiers.flatten().any { it.id == event } })
            val pool = registry.candidates(type, target).single { it.tiers.flatten().any { entry -> entry.id == event } }
            val context = CultureContext(reader, overworld, null, 100, 0, 1, history, emptyMap<String, Any>())
            val entry = checkNotNull(CultureSelection.choose(pool, context, 1.0) { 0.0 })
            assertEquals(event, entry.id)
            assertEquals("archive_only", entry.presentation.type)
            assertEquals(setOf(archive), entry.archives)
            assertTrue(entry.achievements.isEmpty())
            assertNotNull(history.complete(entry, reader, null, 100))
            history = CultureHistory.load(history.save(CompoundTag()))
            assertTrue(history.hasArchive(reader, archive))
            assertFalse(history.hasArchive(other, archive))
            assertNull(history.complete(entry, reader, null, 101))
        }
    }

    @Test
    fun recoversFromExistingVerifiedReceiptsWithoutRequiringNewProgress() {
        val registry = registry()
        val existing = CultureHistory()
        existing.admit(reader, "stellar_research|tree_complete", 50, 0)
        existing.admit(other, "stellar_certification|failed", 65, 0)
        val restored = CultureHistory.load(existing.save(CompoundTag()))
        val archive = ResourceLocation("gt_shanhai", "archives/worldview/starfire_continues")
        assertFalse(restored.hasArchive(reader, archive))
        CultureEvents.restoreWorldviewTransmissions(registry, restored, reader)
        CultureEvents.restoreWorldviewTransmissions(registry, restored, reader)
        CultureEvents.restoreWorldviewTransmissions(registry, restored, other)
        assertEquals(setOf(archive), restored.awards(reader).archives)
        assertTrue(restored.awards(other).archives.isEmpty())
        val discovery = restored.discoveries(reader).values.single()
        assertEquals(50L, discovery.first)
        assertEquals(1L, discovery.count)
    }

    @Test
    fun committedOfflineResearchCanUnlockWithoutAnActivePlayerConnection() {
        val registry = registry()
        val history = CultureHistory()
        val archive = ResourceLocation("gt_shanhai", "archives/worldview/starfire_continues")
        assertFalse(CultureEvents.completeWorldviewReceipt(registry, history, reader, "stellar_research", "failed", 70))
        assertTrue(CultureEvents.completeWorldviewReceipt(registry, history, reader, "stellar_research", "tree_complete", 71))
        assertFalse(CultureEvents.completeWorldviewReceipt(registry, history, reader, "stellar_research", "tree_complete", 72))
        val restored = CultureHistory.load(history.save(CompoundTag()))
        assertEquals(setOf(archive), restored.awards(reader).archives)
        assertTrue(restored.awards(other).archives.isEmpty())
    }

    private fun registry(): CultureRegistry {
        val binary = checkNotNull(EasterEggManager.snapshot)
        val strings = binary.strings()
        return CultureRegistry(binary.cultureEvents().mapNotNull { row ->
            val path = strings.get(row.path())
            if (path.startsWith("worldview/")) CultureReload.parse(
                ResourceLocation("gt_shanhai", "culture/events/$path"), EasterEggCultureCodec.decode(row, strings)
            ) else null
        })
    }
}
