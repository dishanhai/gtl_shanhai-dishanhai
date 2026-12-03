// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.api.pack.TextAssetBinary
import com.dishanhai.gt_shanhai.client.culture.SkeletonOpeningPlayback.Cue
import com.dishanhai.gt_shanhai.client.culture.SkeletonOpeningPlayback.Phase
import com.dishanhai.gt_shanhai.client.culture.SkeletonOpeningPlayback.Target
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.SceneNotice as Event
import com.google.gson.JsonParser
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.stableId
import com.dishanhai.gt_shanhai.common.easteregg.EasterEggManager
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.joml.Vector3f
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.random.Random

class SkeletonOpeningPlaybackTest {
    private val assets = Path.of("src/main/resources/assets/gt_shanhai")
    private fun json(path: String) = Files.newBufferedReader(assets.resolve(path)).use {
        JsonParser.parseReader(it).asJsonObject
    }
    private val script = requireNotNull(SkeletonOpeningScript.compiled())
    private val scene = SkeletonOpeningPlayback(script, Random(114))
    private val cues = mutableListOf<Cue>()
    private fun update(elapsed: Long) = scene.update(elapsed) { cues += it }
    private fun click(target: Target, elapsed: Long) = scene.click(target, elapsed) { cues += it }

    @Test
    fun `beats and controls start on actual elapsed time`() {
        assertEquals(listOf(500L, 1500L, 2500L, 3500L),
            listOf(script.gearAt, script.riseAt, script.danceAt, script.buttonAt))
        update(script.titleAt - 1)
        assertTrue(cues.isEmpty())
        update(script.titleAt)
        update(500)
        update(1_500)
        update(2_500)
        update(2_500)
        assertEquals(listOf(Cue.HIT, Cue.LOOT, Cue.RISE, Cue.MUSIC), cues)
        assertFalse(scene.available(Target.WORK, 3_499))
        assertTrue(scene.available(Target.WORK, 3_500))
        script.voiceAt.forEach(::update)
        assertEquals(listOf(Cue.VOICE_1, Cue.VOICE_2, Cue.VOICE_3, Cue.VOICE_4), cues.takeLast(4))
        assertNotEquals(scene.slogan(100), scene.slogan(3_000))
    }

    @Test
    fun `escape on frame zero cuts all future ad cues and closes from correction`() {
        scene.skip(0) { cues += it }
        assertEquals(Phase.SIGNAL, scene.phase)
        update(script.correctionAt)
        assertEquals(Phase.CORRECTION, scene.phase)
        assertFalse(scene.available(Target.WORK, 9_000))
        scene.skip(2_000) { cues += it }
        assertEquals(Phase.CLOSED, scene.phase)
        update(99_000)
        assertEquals(listOf(Cue.SIGNAL), cues)
        assertNull(scene.notice())
    }

    @Test
    fun `work, chair, equipment and ten clicks are scene-only state`() {
        repeat(9) { click(Target.SKELETON, 3_500 + it * 80L) }
        assertEquals(Event.WAGES, scene.notice()?.event)
        click(Target.SKELETON, 4_220)
        assertEquals(Event.STARE, scene.notice()?.event)
        assertTrue(scene.staring(4_300))
        assertFalse(scene.staring(5_800))
        click(Target.RIGHT_GEAR, 5_800)
        assertEquals(Target.RIGHT_GEAR, scene.inspected)
        click(Target.RIGHT_GEAR, 5_801)
        assertNull(scene.inspected)
        click(Target.CHAIR, 6_600)
        assertEquals(Event.CHAIR, scene.notice()?.event)
        update(8_050)
        assertEquals(Event.DISMISSAL, scene.notice()?.event)
        click(Target.WORK, 8_100)
        click(Target.WORK, 8_101)
        assertEquals(Event.JACKPOT, scene.notice()?.event)
        assertEquals(1, cues.count { it == Cue.WIN })
        update(10_380)
        assertEquals(Event.WITHDRAWAL, scene.notice()?.event)
        update(11_300)
        assertEquals(Phase.SIGNAL, scene.phase)
        assertEquals(Cue.SIGNAL, cues.last())
        assertNull(scene.notice())
    }

    @Test
    fun `music epoch follows the actual cue and all dancers stay on its score`() {
        update(2_650)
        assertEquals(Cue.MUSIC, cues.last())
        assertEquals(0f, scene.beat(2_650))
        assertEquals(24f, scene.beat(12_650), .0001f)
        assertEquals(32f, scene.beat(15_983), .001f)
        for (dancer in -1..1) {
            assertEquals(SkeletonDance.Action.STARE, SkeletonDance.pose(25f, dancer, 0, false, false).action)
            assertEquals(SkeletonDance.Action.FALL, SkeletonDance.pose(53f, dancer, 0, false, false).action)
            assertEquals(SkeletonDance.Action.RECOVER, SkeletonDance.pose(56f, dancer, 0, false, false).action)
            assertEquals(SkeletonDance.Action.REST, SkeletonDance.pose(60f, dancer, 35_000, false, false).action)
        }
        assertEquals(SkeletonDance.Action.FORGOT, SkeletonDance.pose(27f, 1, 0, false, false).action)
        assertEquals(SkeletonDance.Action.CATCH_UP, SkeletonDance.pose(30f, -1, 0, false, false).action)
        assertEquals(SkeletonDance.Action.SOLO, SkeletonDance.pose(40f, 0, 0, false, false).action)
        assertNotEquals(SkeletonDance.pose(1.45f, -1, 0, false, false).head,
            SkeletonDance.pose(1.45f, 1, 0, false, false).head)
    }

    @Test
    fun `event rules arbitrate one notice with separate limits and cooldowns`() {
        val events = SkeletonOpeningEvents(Random(0), script)
        assertTrue(events.show(Event.FALSE_GEAR, 1_000))
        assertFalse(events.show(Event.FALSE_GEAR, 5_000))
        assertTrue(events.show(Event.CHAIR, 5_001))
        assertFalse(events.show(Event.COMPLAINT, 5_002))
        assertTrue(events.show(Event.FALSE_GEAR, 13_000))
        assertFalse(events.show(Event.FALSE_GEAR, 37_000))
    }

    @Test
    fun `impression rewards get reclaimed and stamp gets its own interruption`() {
        click(Target.STAMP, 500)
        assertEquals(0L, scene.stampAge(500))
        assertFalse(scene.available(Target.STAMP, 1_200))
        assertTrue(scene.available(Target.STAMP, 1_441))
        click(Target.CLAIM_LEFT, 4_000)
        assertTrue(scene.claimed(4_100))
        assertTrue(Cue.COIN in cues)
        update(5_150)
        assertEquals(Event.RECLAIM, scene.notice()?.event)
        assertFalse(scene.claimed(5_150))
        scene.skip(5_160) { cues += it }
        assertEquals(-1L, scene.lootAge(5_161))
        assertNull(scene.notice())
    }

    @Test
    fun `work control tracks the actual metal circle and animated compression`() {
        assertTrue(SkeletonOpeningScreen.workHit(320.0, 289.0, 1f, 1f))
        assertTrue(SkeletonOpeningScreen.workHit(362.9, 289.0, 1f, 1f))
        assertFalse(SkeletonOpeningScreen.workHit(362.0, 249.0, 1f, 1f))
        assertFalse(SkeletonOpeningScreen.workHit(320.0, 330.0, 1f, .885f))
    }

    @Test
    fun `logo counts 114 distinct consecutive presses and restarts after a gap or another target`() {
        assertEquals(114, script.logoClicks)
        val logo = SkeletonOpeningClicks()
        repeat(113) { assertFalse(logo.press(it * 50L, it + 1L, script)) }
        assertFalse(logo.press(5_629, 113, script))
        assertTrue(logo.press(5_650, 114, script))
        repeat(113) { assertFalse(logo.press(6_000 + it * 50L, it + 115L, script)) }
        assertFalse(logo.press(12_000, 229, script))
        repeat(112) { assertFalse(logo.press(12_050 + it * 50L, it + 230L, script)) }
        assertFalse(logo.press(23_500, 342, script))
    }

    @Test
    fun `catalog copy and each compressed sound are present in the three locales`() {
        val locales = listOf("zh_cn", "zh_tw", "en_us")
        val lines = script.left + script.right + script.slogans + script.correction + script.tooltip
        for (locale in locales) {
            val required = lines + (1..4).map { "voice_$it" } +
                Event.entries.map { "event_${it.name.lowercase(java.util.Locale.ROOT)}" } + listOf("subtitle", "claim")
            required.forEach { assertFalse(EasterEggManager.text(stableId("gt_shanhai.culture.skeleton.$it"), locale).isNullOrBlank(), "$locale $it") }
        }
        val sounds = json("sounds.json").entrySet().filter { it.key.startsWith("culture.scene_01.") }
        assertEquals(20, sounds.size)
        sounds.forEach { (_, rows) ->
            val source = rows.asJsonObject.getAsJsonArray("sounds")[0]
            val file = (if (source.isJsonPrimitive) source else source.asJsonObject["name"]).asString.substringAfter(':')
            val path = assets.resolve("sounds/$file.ogg")
            assertTrue(Files.size(path) > 1_000, "$path")
            Files.newInputStream(path).use { assertEquals("OggS", String(it.readNBytes(4), Charsets.US_ASCII)) }
        }
    }

    @Test
    fun `packed Blockbench model has the full runtime rig`() {
        Files.newInputStream(assets.resolve("models/culture/skeleton_opening.bin")).use {
            SkeletonOpeningMesh.read(it)
        }
        val dungeon = javax.imageio.ImageIO.read(assets.resolve("textures/gui/culture/skeleton/dungeon.png").toFile())
        assertEquals(960, dungeon.width)
        assertEquals(540, dungeon.height)
    }

    @Test
    fun `leg solve keeps a fixed planted ankle through knee bends`() {
        val foot = Vector3f(4.25f, 1.46f, .52f)
        val knee = Vector3f()
        for (hipHeight in listOf(23f, 21.2f, 19.3f, 14.5f)) {
            val hip = Vector3f(4f, hipHeight, 0f)
            SkeletonDance.knee(hip, foot, 11.2f, 10.65f, knee, Vector3f(), Vector3f())
            assertEquals(11.2f, hip.distance(knee), .001f)
            assertEquals(10.65f, foot.distance(knee), .001f)
            assertTrue(knee.z > foot.z)
        }
    }

    @Test
    fun `release archive exposes the SVG derived texture atlases`() {
        val archive = requireNotNull(javaClass.getResourceAsStream("/assets/gt_shanhai/text_binary/catalog.bin"))
            .use { TextAssetBinary.read(it, TextAssetBinary.CATALOG) }
        val bounds = mapOf("marketing_title" to (1000 to 420), "marketing_trim" to (1024 to 544))
        bounds.forEach { (name, size) ->
            val png = requireNotNull(archive["textures/gui/culture/skeleton/$name.png"])
            val image = javax.imageio.ImageIO.read(ByteArrayInputStream(png))
            assertEquals(size, image.width to image.height)
            assertTrue(image.colorModel.hasAlpha())
            assertTrue((0 until image.height step 5).any { (image.getRGB(image.width / 4, it) ushr 24) > 100 })
        }
    }
}
