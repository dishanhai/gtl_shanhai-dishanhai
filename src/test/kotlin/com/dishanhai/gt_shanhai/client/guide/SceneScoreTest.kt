package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.client.guide.UniverseAmbience.Bed
import com.dishanhai.gt_shanhai.client.guide.UniverseAmbience.Scene
import com.google.gson.GsonBuilder
import com.google.gson.JsonParser
import net.minecraft.client.resources.sounds.SoundEventRegistration
import net.minecraft.client.resources.sounds.SoundEventRegistrationSerializer
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.client.sounds.AudioStream
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraftforge.client.event.sound.SoundEngineLoadEvent
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer
import java.util.concurrent.CancellationException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat

/** Exercise the production selector and voices; only the external SoundManager is substituted. */
class SceneScoreTest {
    private val mixer = UniverseAmbience
    private val launched = mutableListOf<Bed>()
    private val handles = mutableSetOf<Bed>()
    private val muted = mutableSetOf<SoundSource>()
    private val missing = mutableSetOf<String>()
    private var attachImmediately = true

    private val output = object : UniverseAmbience.Output {
        override fun enabled(source: SoundSource) = source !in muted
        override fun registered(cue: SoundEvent) = cue.location.path !in missing
        override fun allocated(bed: Bed) = bed in handles
        override fun play(bed: Bed) {
            assertTrue(handles.add(bed))
            launched.add(bed)
            if (attachImmediately) assertTrue(bed.attach(true))
        }
        override fun stop(bed: Bed) {
            handles.remove(bed)
        }
    }

    private fun step(scene: Scene?, ticks: Int = 1, solo: Boolean = false, pitch: Float = 1f, room: Scene? = null) {
        repeat(ticks) {
            mixer.update(output, room, roomBus = true)
            mixer.update(output, scene, pitch = pitch, solo = solo)
            handles.forEach { it.tick() }
        }
    }

    @AfterEach fun close() {
        muted += SoundSource.MUSIC
        muted += SoundSource.AMBIENT
        step(null)
        assertTrue(handles.isEmpty())
    }

    @Test fun oneStableLoopAndNoReplayAcrossARapidExitAndReentry() {
        step(Scene.CHAOS, 200)
        val first = launched.single()
        assertEquals(.14f, first.gainNow(), 1e-6f)
        assertEquals("gt_shanhai:universe_score.chaos_terminal", first.location.toString())
        assertTrue(first.isLooping && first.isRelative && first.canStartSilent())
        assertEquals(SoundInstance.Attenuation.NONE, first.attenuation)
        assertTrue(mixer.hasScore())
        step(null, 8)
        val partial = first.gainNow()
        assertTrue(partial > 0 && partial < .14f)
        step(Scene.CHAOS)
        assertSame(first, launched.single())
        assertTrue(first.gainNow() > partial && first.gainNow() < .14f)
        step(null, 25)
        assertTrue(first.isStopped)
        assertFalse(mixer.hasScore())
        assertTrue(handles.isEmpty())
    }

    @Test fun delayedAttachmentHoldsPreviousScoreThenUsesComplementaryGains() {
        step(Scene.TERMINAL, 30)
        val a = launched.single()
        attachImmediately = false
        step(Scene.RESEARCH, 8)
        val b = launched.last()
        assertEquals(.15f, a.gainNow(), 1e-6f)
        assertEquals(0f, b.gainNow())
        assertEquals(0, b.age)
        assertTrue(b.attach(true))
        repeat(ScoreVoice.FADE_TICKS) {
            step(Scene.RESEARCH)
            val out = a.gainNow() / .15f
            val incoming = b.gainNow() / .14f
            assertEquals(1f, out * out + incoming * incoming, 1e-5f)
        }
        assertTrue(a.isStopped)
        assertEquals(2, launched.size)
    }

    @Test fun backAndForthReversesBothEnvelopesWithoutAnExtraDecoder() {
        step(Scene.TERMINAL, 30)
        step(Scene.ARCHIVE, 9)
        val (a, b) = launched
        val before = a.gainNow() to b.gainNow()
        step(Scene.TERMINAL)
        assertTrue(a.gainNow() > before.first && b.gainNow() < before.second)
        step(Scene.ARCHIVE)
        assertEquals(before, a.gainNow() to b.gainNow())
        step(Scene.TERMINAL, 60)
        assertEquals(2, launched.size)
        assertEquals(setOf(a), handles)
    }

    @Test fun thirdRequestAtEveryCrossfadeOffsetNeverStealsAnAudibleHandle() {
        for (offset in 1 until ScoreVoice.FADE_TICKS) {
            step(Scene.ARCHIVE, 30)
            step(Scene.RESEARCH, offset)
            repeat(42) {
                step(Scene.CHAOS)
                val power = handles.sumOf { bed ->
                    val normal = (bed.gainNow() / bed.scene.volume()).toDouble()
                    normal * normal
                }
                assertTrue(handles.size <= 2)
                assertEquals(1.0, power, 1e-5, "offset=$offset tick=$it")
            }
            assertEquals(Scene.CHAOS, handles.single().scene)
            step(null, 30)
        }
    }

    @Test fun closingMidTransitionReleasesBothWithoutOpeningAnotherStream() {
        step(Scene.CHAOS, 30)
        step(Scene.RESEARCH, 12)
        val stillAudible = handles.toList()
        step(null)
        assertTrue(stillAudible.all { it.ready() && it.gainNow() > 0f })
        step(null, 30)
        assertTrue(handles.isEmpty())
        assertEquals(2, launched.size)
    }

    @Test fun closingBeforeAttachInvalidatesTheCallbackImmediately() {
        attachImmediately = false
        step(Scene.CHAOS)
        step(null)
        assertFalse(launched.single().attach(true))
        assertTrue(handles.isEmpty())
    }

    @Test fun staleLoadsCannotCutTheOldTrackOrRunForever() {
        step(Scene.ARCHIVE, 30)
        val a = launched.single()
        attachImmediately = false
        step(Scene.CHAOS, 3)
        val b = launched.last()
        step(Scene.TERMINAL, 5)
        assertFalse(b.attach(true))
        assertEquals(.14f, a.gainNow(), 1e-6f)
        assertEquals(2, handles.size)
        step(Scene.TERMINAL, 40)
        assertTrue(a.isStopped)
        assertFalse(mixer.hasScore())
        val stalled = launched.last()
        step(Scene.TERMINAL, 20)
        assertFalse(stalled.canPlaySound())
        assertFalse(stalled.attach(true))
        assertEquals(1, handles.size)
    }

    @Test fun musicAndRoomCanBeMutedAndReenabledIndependently() {
        step(Scene.OBSERVATORY, 30, room = Scene.OBSERVATORY_ROOM)
        val (room, music) = launched
        assertEquals(SoundSource.AMBIENT, room.source)
        assertEquals(SoundSource.MUSIC, music.source)
        muted += SoundSource.MUSIC
        step(Scene.OBSERVATORY, 30, room = Scene.OBSERVATORY_ROOM)
        assertEquals(setOf(room), handles)
        assertTrue(music.isStopped)
        muted.clear()
        muted += SoundSource.AMBIENT
        step(Scene.OBSERVATORY, 30, room = Scene.OBSERVATORY_ROOM)
        assertEquals(Scene.OBSERVATORY, handles.single().scene)
        assertTrue(room.isStopped)
        assertEquals(3, launched.size)
    }

    @Test fun firstSolutionTemporarilyTakesTheMusicBusAndResumesTheSameStream() {
        step(Scene.CHAOS, 30)
        val bed = launched.single()
        step(Scene.CHAOS, 6, solo = true)
        assertEquals(0f, bed.gainNow())
        step(Scene.CHAOS, 634, solo = true)
        assertEquals(670, bed.age)
        assertTrue(bed.ready())
        step(Scene.CHAOS, 12)
        assertEquals(.14f, bed.gainNow(), 1e-6f)
        assertSame(bed, launched.single())
        step(null, 25)
        step(Scene.CHAOS, 50, solo = true)
        assertTrue(handles.isEmpty())
    }

    @Test fun observatoryTracksSwitchNear92SecondsOfSourceAudioAtBothPitchExtremes() {
        for (speed in listOf(.81f, 1f, 1.17f)) {
            val start = launched.size
            var applied = speed.toDouble()
            var elapsed = 0.0
            repeat(2400) {
                if (launched.size < start + 2) {
                    step(Scene.OBSERVATORY, pitch = speed)
                    if (launched.size == start + 1) {
                        elapsed += applied
                        applied += (speed - applied) * .075
                    }
                }
            }
            assertEquals(start + 2, launched.size)
            assertEquals(92.0, elapsed / 20, .061)
            assertEquals("universe_ambience.observatory_score_b", launched.last().location.path)
            step(null, 30)
        }
    }

    @Test fun alternatingObservatoryScoresHaveTheSamePitchThroughoutTheHandoff() {
        step(Scene.OBSERVATORY, 40, pitch = .81f)
        val a = launched.single()
        assertEquals(.81f, a.appliedPitch)
        a.age = 1840
        attachImmediately = false
        step(Scene.OBSERVATORY, 5, pitch = 1.17f)
        val b = launched.last()
        assertTrue(b.attach(true))
        repeat(ScoreVoice.FADE_TICKS - 1) {
            step(Scene.OBSERVATORY, pitch = if (it < 10) 1.17f else .81f)
            assertEquals(a.appliedPitch, b.appliedPitch, 1e-5f)
        }
    }

    @Test fun missingSecondaryKeepsTheOriginalLoopAndMissingPrimaryUsesSecondary() {
        missing += "universe_ambience.observatory_score_b"
        step(Scene.OBSERVATORY, 2000)
        assertEquals(Scene.OBSERVATORY.event, launched.single().cue)
        step(null, 30)
        missing.clear()
        missing += Scene.OBSERVATORY.event.location.path
        step(Scene.OBSERVATORY, 2000)
        assertEquals(2, launched.size)
        assertEquals("universe_ambience.observatory_score_b", launched.last().location.path)
    }

    @Test fun reloadDropsOldHandlesEvenWhenManagerStillReportsAllocated() {
        step(Scene.CHAOS, 40)
        val old = launched.single()
        GuixuMemorialScore.EngineEvents.reloaded(SoundEngineLoadEvent(null))
        assertFalse(old.ready())
        step(Scene.CHAOS, 40)
        assertEquals(2, launched.size)
        assertFalse(old.attach(true))
        assertEquals(1, handles.size)
        assertTrue(handles.single().ready())
    }

    @Test fun lateDecodesAndCancelledQueuedAttachmentsAreClosedExactlyOnce() {
        val cancelled = Bed(Scene.CHAOS, null)
        cancelled.cancel()
        val late = Decoder()
        assertThrows(CancellationException::class.java) { cancelled.decoded(late) }
        assertEquals(1, late.closes)
        val loading = Bed(Scene.ARCHIVE, null)
        val decoded = Decoder()
        val pending = loading.decoded(decoded)
        loading.cancel()
        assertTrue(decoded.closed.await(5, TimeUnit.SECONDS))
        assertFalse(loading.attach(true))
        assertNull(pending.read(8))
        pending.close()
        assertEquals(1, decoded.closes)
    }

    @Test fun engineeringFinalesNeedALiveEdgeInTheSameSession() {
        fun sample(phase: Int, completed: Long, session: Long = 4) = EngineeringScore.Sample(
            null, net.minecraft.core.BlockPos.ZERO, 100, phase, session, completed, .0
        )
        val active = sample(1, 92)
        val finished = sample(2, 92)
        assertFalse(finished.settled(null, 100))
        assertTrue(finished.settled(active, 100))
        assertFalse(finished.settled(finished, 100))
        assertFalse(finished.settled(sample(1, 92, 3), 100))
        assertTrue(sample(1, 98).settled(active, 100))
        assertFalse(sample(1, 90).settled(active, 100))
        assertFalse(sample(1, 98).settled(active, 111))
        assertFalse(sample(1, 101).settled(active, 100))
    }

    @Test fun packagedScenesUseTheMappedSoundParserAndRealStreamFiles() {
        val root = "/assets/gt_shanhai/"
        val manifest = requireNotNull(javaClass.getResourceAsStream(root + "sounds.json"))
            .bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        val gson = GsonBuilder().registerTypeAdapter(
            SoundEventRegistration::class.java, SoundEventRegistrationSerializer()
        ).create()
        for (scene in Scene.entries) {
            val cue = scene.event.location
            val entry = gson.fromJson(manifest[cue.path], SoundEventRegistration::class.java)
            val sound = entry.sounds.single()
            assertTrue(sound.shouldStream(), cue.toString())
            assertNotNull(javaClass.getResource(root + sound.path.path), cue.toString())
            assertEquals(scene != Scene.ONBOARDING_INTRO, Bed(scene, null).isLooping)
        }
    }

    private class Decoder : AudioStream {
        var closes = 0
        val closed = CountDownLatch(1)
        override fun getFormat() = AudioFormat(44100f, 16, 2, true, false)
        override fun read(size: Int): ByteBuffer = ByteBuffer.allocate(size)
        override fun close() { closes++; closed.countDown() }
    }
}
