package com.dishanhai.gt_shanhai.common.culture

import com.google.gson.JsonParser
import io.netty.buffer.Unpooled
import io.netty.handler.codec.DecoderException
import net.minecraft.SharedConstants
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtIo
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.PathPackResources
import net.minecraft.server.packs.resources.MultiPackResourceManager
import net.minecraft.server.packs.resources.PreparableReloadListener
import net.minecraft.util.profiling.InactiveProfiler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.math.BigInteger
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor

class CultureRuntimeTest {
    private val first = UUID(0, 1)
    private val second = UUID(0, 2)
    private val overworld = ResourceLocation.parse("minecraft:overworld")
    private val atOrigin = CultureHistory.Device(overworld, 0)

    @Test
    fun parsesDefaultsAndRejectsInvalidDefinitions() {
        val event = parse("signal")
        assertEquals(ResourceLocation.parse("test:signal"), event.id)
        assertEquals(0.1, event.probability)
        assertEquals(CultureScope.PLAYER, event.scope)
        assertEquals(CultureScope.WORLD, parse("unique", """"rarity":"unique",""").scope)
        for (invalid in listOf(
            """"schema_version":2,""", """"weight":0,""", """"probability":1.2,""",
            """"id":"missing_namespace",""", """"scope":"unknown",""",
            """"cooldown_ticks":20.5,""", """"once":"true",""",
            """"conditions":[{"type":"unknown"}],""", """"conditions":[{"type":"date","value":"02-30"}],""",
            """"actions":[{"type":"perform_command","id":"test:archive"}],"""
        )) {
            assertThrows(IllegalArgumentException::class.java, { parse("invalid", invalid) }, invalid)
        }
    }

    @Test
    fun forgeResourceReloadUsesOverridesAndSkipsInvalidAndDuplicateEntries(@TempDir directory: Path) {
        val base = Files.createDirectory(directory.resolve("base"))
        val override = Files.createDirectory(directory.resolve("override"))
        fun resource(pack: Path, path: String, json: String) {
            val file = pack.resolve("data/test/culture/events/$path.json")
            Files.createDirectories(file.parent)
            Files.writeString(file, json)
        }
        val valid = """{
            "department":"engineering",
            "trigger":{"type":"verified","target":"machine"},
            "presentation":{"title":"test.title","content":"test.content"}
        }"""
        resource(base, "event", valid)
        resource(override, "event", valid.replace("test.title", "test.modified"))
        resource(override, "malformed", "{ malformed")
        resource(override, "wrong_probability", valid.replace("{", """{"probability":5,"""))
        resource(override, "z_duplicate", valid.replaceFirst("{", """{"id":"test:event","""))
        val listener = CultureReload()
        val barrier = object : PreparableReloadListener.PreparationBarrier {
            override fun <T : Any?> wait(value: T): CompletableFuture<T> = CompletableFuture.completedFuture(value)
        }
        val sameThread = Executor(Runnable::run)
        fun reload(vararg packs: PathPackResources) {
            MultiPackResourceManager(PackType.SERVER_DATA, packs.toList()).use {
                val profiler = InactiveProfiler.INSTANCE
                listener.reload(barrier, it, profiler, profiler, sameThread, sameThread).join()
            }
        }
        try {
            reload(PathPackResources("test-base", base, false), PathPackResources("test-override", override, false))
            val definitions = CultureReload.current.byId.filterKeys { it.namespace == "test" }
            assertEquals(setOf(ResourceLocation.parse("test:event")), definitions.keys)
            assertEquals("test.modified", definitions.values.single().presentation.title)
        } finally {
            reload()
        }
        assertTrue(CultureReload.current.byId.keys.none { it.namespace == "test" })
    }

    @Test
    fun poolUsesOneRollPerTierAndWeightsTheEligibleAlternatives() {
        val weightedFirst = parse("first", """"weight":4,""")
        val weightedSecond = parse("second")
        val tier = CultureRegistry(listOf(weightedFirst, weightedSecond)).candidates("verified", "machine").single()
        val history = CultureHistory()
        val context = context(history)
        var samples = listOf(0.79, 0.09).iterator()
        assertEquals(weightedFirst, CultureSelection.choose(tier, context, 1.0, samples::next))
        samples = listOf(0.81, 0.09).iterator()
        assertEquals(weightedSecond, CultureSelection.choose(tier, context, 1.0, samples::next))
        samples = listOf(0.0, 0.10).iterator()
        assertNull(CultureSelection.choose(tier, context, 1.0, samples::next))
        assertFalse(samples.hasNext())
        val rare = parse("rare", """"rarity":"rare",""")
        val mixed = CultureRegistry(listOf(weightedFirst, rare)).candidates("verified", "machine").single()
        samples = listOf(0.001, 0.05).iterator()
        assertEquals(weightedFirst, CultureSelection.choose(mixed, context, 1.0, samples::next))
        assertTrue(CultureRegistry(listOf(rare)).candidates("verified", "other").isEmpty())
    }

    @Test
    fun persistedDebounceAndExactAttributesGateAChain() {
        var history = CultureHistory()
        val signal = "verified|machine"
        assertEquals(1L, history.admit(first, signal, 20, 20))
        assertNull(history.admit(first, signal, 21, 20))
        history = CultureHistory.load(history.save(CompoundTag()))
        assertNull(history.admit(first, signal, 39, 20))
        assertEquals(2L, history.admit(first, signal, 40, 20))
        assertEquals(1L, history.admit(second, signal, 40, 20))

        val stageOne = parse("one", """"once":true,""")
        val stageTwo = parse("two", """
            "probability":1,"conditions":[
              {"type":"event_triggered","id":"test:one"},
              {"type":"interaction_count","operator":"==","value":2},
              {"type":"dimension","value":"minecraft:overworld"},
              {"type":"attribute","key":"spent","operator":">","value":9223372036854775807}
            ],""")
        val stage = CultureRegistry(listOf(stageTwo)).candidates("verified", "machine").single()
        val attributes = mapOf("spent" to BigInteger("9223372036854775808"))
        assertNull(CultureSelection.choose(stage, context(history, count = 2, attrs = attributes), 1.0) { 0.0 })
        assertNotNull(history.complete(stageOne, first, null, 40))
        history = CultureHistory.load(history.save(CompoundTag()))
        assertEquals(stageTwo, CultureSelection.choose(stage, context(history, count = 2, attrs = attributes), 1.0) { 0.0 })
        assertNull(CultureSelection.choose(stage, context(history, player = second, count = 2, attrs = attributes), 1.0) { 0.0 })
    }

    @Test
    fun scopesCooldownsAndAwardsAreConsistentThroughReload(@TempDir directory: Path) {
        SharedConstants.tryDetectVersion()
        val world = parse("world", """"scope":"world","once":true,"actions":[
            {"type":"unlock_archive","id":"test:archive"},{"type":"unlock_achievement","id":"test:award"}],""")
        val device = parse("device", """"scope":"device","once":true,""")
        val repeatable = parse("repeating", """"cooldown_ticks":50,"group":"test","group_cooldown_ticks":80,""")
        val sameGroup = parse("other", """"group":"test","group_cooldown_ticks":80,""")
        var history = CultureHistory()
        assertEquals(setOf(ResourceLocation.parse("test:archive")), history.complete(world, first, null, 100)?.awards?.archives)
        assertNotNull(history.complete(device, first, atOrigin, 100))
        assertNotNull(history.complete(repeatable, first, null, 100))
        val save = directory.resolve("progress.dat").toFile()
        history.save(save)
        assertFalse(history.isDirty)
        history = CultureHistory.load(NbtIo.readCompressed(save).getCompound("data"))
        assertNull(history.complete(world, second, null, 1000))
        assertTrue(history.discoveries(second).isEmpty())
        assertTrue(history.hasAchievement(first, ResourceLocation.parse("test:award")))
        assertFalse(history.hasAchievement(second, ResourceLocation.parse("test:award")))
        assertNull(history.complete(device, second, atOrigin, 1000))
        assertNotNull(history.complete(device, second, atOrigin.copy(dimension = ResourceLocation.parse("minecraft:the_nether")), 1000))
        assertNull(history.complete(sameGroup, first, null, 179))
        assertNotNull(history.complete(repeatable, first, null, 180))
        assertEquals(2L, history.discoveries(first).getValue(repeatable.id).count)
        assertEquals(100L, history.discoveries(first).getValue(repeatable.id).first)
        assertEquals(180L, history.discoveries(first).getValue(repeatable.id).last)
    }

    @Test
    fun unsupportedAndMalformedSavesAreReadOnly() {
        val future = CultureHistory().save(CompoundTag()).apply { putInt("version", 2) }
        val malformed = CompoundTag().apply { putInt("version", 1) }
        for (tag in listOf(future, malformed)) {
            val history = CultureHistory.load(tag)
            assertFalse(history.writable)
            assertNull(history.admit(first, "verified|machine", 100, 20))
            assertNull(history.complete(parse("new"), first, null, 100))
        }
    }

    @Test
    fun stellarReceiptRestoresExactCollectionsWithoutRerollingOrAdvancingSignals() {
        val generic = legacy("generic", """{"type":"unlock_achievement","id":"test:adviser"}""", """"pool":"achievement",""")
        val ascension = legacy("ascension", """{"type":"unlock_archive","id":"test:ascension"}""",
            """"conditions":[{"type":"attribute","key":"tier","value":"ascension"},
                {"type":"dimension","value":"minecraft:overworld"}],""")
        val singularity = legacy("singularity", """{"type":"unlock_archive","id":"test:singularity"}""",
            """"conditions":[{"type":"attribute","key":"tier","value":"singularity"}],""")
        val decorative = legacy("story", "", """"pool":"story",""")
        val registry = CultureRegistry(listOf(generic, ascension, singularity, decorative))
        val attributes = mapOf("tier" to "ascension")
        val existing = CultureHistory()
        val signal = "stellar_legacy|fumo"
        assertEquals(1L, existing.admit(first, signal, 120, 20))
        assertNotNull(existing.complete(generic, first, null, 120))
        val restored = CultureHistory.load(existing.save(CompoundTag()))

        assertTrue(CultureEvents.restoreStellarLegacy(registry, restored, first, "fumo", overworld, 120, attributes))
        assertEquals(1L, restored.signalCount(first, signal))
        assertEquals(setOf(ResourceLocation.parse("test:ascension")), restored.awards(first).archives)
        assertEquals(setOf(ResourceLocation.parse("test:adviser")), restored.awards(first).achievements)
        assertEquals(setOf(generic.id, ascension.id), restored.discoveries(first).keys)
        assertEquals(1L, restored.discoveries(first).getValue(ascension.id).count)
        assertEquals(120L, restored.discoveries(first).getValue(ascension.id).first)
        assertTrue(restored.discoveries(second).isEmpty())

        val reloaded = CultureHistory.load(restored.save(CompoundTag()))
        assertFalse(CultureEvents.restoreStellarLegacy(registry, reloaded, first, "fumo", overworld, 120, attributes))
        assertEquals(restored.discoveries(first), reloaded.discoveries(first))
        assertFalse(reloaded.isDirty)
    }

    @Test
    fun stellarReceiptSkipsPoolsWithPossibleAlternateWinners() {
        val award = """{"type":"unlock_archive","id":"test:unverified"}"""
        val certain = legacy("certain", award)
        val competitors = listOf(
            legacy("weighted_tie", award),
            legacy("random_priority", award, """"priority":1,""").copy(probability = 0.05),
            legacy("past_date", award, """"priority":1,"conditions":[{"type":"date","value":"12-01"}],"""),
            legacy("past_weather", award,
                """"priority":1,"conditions":[{"type":"attribute","key":"weather","value":"rain"}],"""),
            legacy("past_signal_count", award,
                """"priority":1,"conditions":[{"type":"interaction_count","value":3}],""")
        )
        val history = CultureHistory()
        for (competitor in competitors) {
            val registry = CultureRegistry(listOf(certain, competitor))
            assertFalse(CultureEvents.restoreStellarLegacy(registry, history, first, "fumo", overworld, 120, emptyMap<String, Any>()),
                competitor.id.toString())
        }
        assertFalse(history.isDirty)
        assertTrue(history.discoveries(first).isEmpty())
        assertTrue(history.awards(first).archives.isEmpty())
    }

    @Test
    fun stellarReceiptKeepsAnAlreadyDiscoveredAlternativeInItsPool() {
        val alternate = legacy("alternate", "")
        val certain = legacy("certain", """{"type":"unlock_archive","id":"test:replacement"}""", """"priority":1,""")
        val history = CultureHistory()
        assertNotNull(history.complete(alternate, first, null, 120))
        val loaded = CultureHistory.load(history.save(CompoundTag()))
        val registry = CultureRegistry(listOf(alternate, certain))
        assertFalse(CultureEvents.restoreStellarLegacy(registry, loaded, first, "fumo", overworld, 120, emptyMap<String, Any>()))
        assertEquals(setOf(alternate.id), loaded.discoveries(first).keys)
        assertTrue(loaded.awards(first).archives.isEmpty())
    }

    @Test
    fun installedAscensionReceiptsRestoreTheirOwnConclusiveRecords() {
        val root = Path.of("src/main/eastereggs/server")
        val entries = Files.walk(root).use { files ->
            files.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".json") }.map { path ->
                val relative = root.relativize(path).joinToString("/")
                CultureReload.parse(ResourceLocation.parse("gt_shanhai:culture/events/$relative"),
                    JsonParser.parseString(Files.readString(path)))
            }.filter { it.trigger == "stellar_legacy" }.toList()
        }
        val registry = CultureRegistry(entries)
        val history = CultureHistory()
        assertTrue(CultureEvents.restoreStellarLegacy(registry, history, first, "fumo", overworld, 120,
            mapOf("tier" to "ascension")))
        assertTrue(CultureEvents.restoreStellarLegacy(registry, history, second, "villager", overworld, 120,
            mapOf("tier" to "ascension")))
        assertEquals(setOf(ResourceLocation.parse("gt_shanhai:archives/fumo_ascension")), history.awards(first).archives)
        assertEquals(setOf(ResourceLocation.parse("gt_shanhai:archives/villager_ascension")), history.awards(second).archives)
        assertEquals(setOf(ResourceLocation.parse("gt_shanhai:achievements/fumo_adviser"),
            ResourceLocation.parse("gt_shanhai:achievements/fumo_ascension")), history.awards(first).achievements)
        assertEquals(setOf(ResourceLocation.parse("gt_shanhai:achievements/villager_share"),
            ResourceLocation.parse("gt_shanhai:achievements/villager_ascension")), history.awards(second).achievements)
    }

    @Test
    fun wireRoundTripAndQueueBound() {
        val buffer = FriendlyByteBuf(Unpooled.buffer())
        try {
            val award = ResourceLocation.parse("test:award")
            val notice = parse("preview").notice(null, true)
            val snapshot = CultureNetwork.Update(true, listOf(notice), setOf(award), setOf(award))
            snapshot.write(buffer)
            assertEquals(snapshot, CultureNetwork.Update.read(buffer))
            buffer.clear()
            buffer.writeBoolean(true)
            buffer.writeVarInt(CultureNetwork.HISTORY_LIMIT + 1)
            assertThrows(DecoderException::class.java) { CultureNetwork.Update.read(buffer) }
        } finally {
            buffer.release()
        }
    }

    private fun parse(name: String, fields: String = "") = CultureReload.parse(
        ResourceLocation.parse("test:culture/events/$name.json"),
        JsonParser.parseString("""{
            $fields
            "department":"engineering",
            "trigger":{"type":"verified","target":"machine"},
            "presentation":{"title":"test.title","content":"test.content"}
        }""")
    )

    private fun legacy(name: String, actions: String, fields: String = "") =
        parse(name, """"once":true,"probability":1,"actions":[$actions],$fields""")
            .copy(trigger = "stellar_legacy", target = "fumo")

    private fun context(history: CultureHistory, player: UUID = first, count: Long = 1,
                        attrs: Map<String, *> = emptyMap<String, Any>()) =
        CultureContext(player, overworld, null, 100, 100, count, history, attrs)
}
