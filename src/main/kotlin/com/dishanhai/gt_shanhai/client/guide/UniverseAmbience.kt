package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.gui.chaos.ChaosWorkbenchScreen
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuJournalScreen
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalAudio
import com.dishanhai.gt_shanhai.client.personnel.PersonnelScreen
import com.dishanhai.gt_shanhai.client.personnel.PersonnelCareerScreen
import com.dishanhai.gt_shanhai.client.personnel.InterstellarReposeScreen
import com.dishanhai.gt_shanhai.client.personnel.ReposeEnvironments.Track
import net.minecraft.client.gui.screens.Screen
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterControllerMachine
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.uge.GuideId
import com.lowdragmc.lowdraglib.gui.modular.ModularUIContainer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.multiplayer.ClientLevel
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.ClientPlayerNetworkEvent
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod

/** Non-positional soundscapes only while a matching Universe United interface is open. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
internal object UniverseAmbience {
    enum class Scene(eventId: String, private val gain: Float, val source: SoundSource = SoundSource.MUSIC) {
        ONBOARDING_INTRO("universe_score.onboarding_ceremony", .14f),
        PERSONNEL("universe_score.onboarding_wait", .14f),
        OBSERVATORY("universe_ambience.observatory_score_a", .18f),
        OBSERVATORY_ROOM("universe_ambience.observatory", .13f, SoundSource.AMBIENT),
        REPOSE_STILL_LIGHT("repose.still_light", .21f),
        REPOSE_NIGHT_WINDOW("repose.night_window", .19f),
        REPOSE_ROOM("repose.room", .20f, SoundSource.AMBIENT),
        HALL_OF_HONORS("universe_score.hall_of_honors", .11f),
        ARCHIVE("universe_score.archive", .14f),
        RESEARCH("universe_score.stellar_research", .14f),
        GUIXU("universe_score.guixu", .15f),
        TERMINAL("universe_score.stellar_terminal", .15f),
        CHAOS("universe_score.chaos_terminal", .14f),
        TRAINING("universe_ambience.training", .16f, SoundSource.AMBIENT),
        PRACTICE("universe_ambience.practice", .16f, SoundSource.AMBIENT),
        CERTIFICATION("universe_ambience.certification", .16f, SoundSource.AMBIENT),
        CIVILIZATION("universe_ambience.civilization", .18f, SoundSource.AMBIENT),
        PRIMORDIAL("universe_ambience.primordial", .18f, SoundSource.AMBIENT);

        val event = SoundEvent.createVariableRangeEvent(
            requireNotNull(ResourceLocation.tryBuild(GTDishanhaiMod.MOD_ID, eventId))
        )

        fun volume(): Float = gain * when (this) {
            GUIXU -> ShanhaiUiClientConfig.guixuVolume()
            ONBOARDING_INTRO, PERSONNEL, OBSERVATORY -> CultureDisplayConfig.get().let {
                if (it.sounds()) it.observatoryMusicPercent() / 100f else 0f
            }
            OBSERVATORY_ROOM -> CultureDisplayConfig.get().let {
                if (it.sounds()) it.observatoryAmbiencePercent() / 100f else 0f
            }
            REPOSE_STILL_LIGHT, REPOSE_NIGHT_WINDOW, REPOSE_ROOM -> if (CultureDisplayConfig.get().sounds()) 1f else 0f
            else -> 1f
        }
    }

    private var level: ClientLevel? = null
    private var current: Bed? = null
    private var outgoing: Bed? = null
    private var room: Bed? = null
    private var outgoingRoom: Bed? = null
    private val observatorySecondScore = SoundEvent.createVariableRangeEvent(
        ResourceLocation(GTDishanhaiMod.MOD_ID, "universe_ambience.observatory_score_b")
    )

    internal fun silence(game: Minecraft) {
        val sounds = game.soundManager
        current?.discard(sounds)
        outgoing?.discard(sounds)
        room?.discard(sounds)
        outgoingRoom?.discard(sounds)
        current = null
        outgoing = null
        room = null
        outgoingRoom = null
        level = null
    }

    @JvmStatic @SubscribeEvent
    fun logout(event: ClientPlayerNetworkEvent.LoggingOut) = silence(Minecraft.getInstance())

    @JvmStatic
    fun hasScore() = current?.let {
        it.source == SoundSource.MUSIC && (it.ready() || outgoing?.let { old ->
            old.source == SoundSource.MUSIC && old.ready()
        } == true)
    } ?: false

    @JvmStatic @SubscribeEvent
    fun tick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val game = Minecraft.getInstance()
        val world = game.level
        if (GuixuMemorialScore.blocksBackground() || world == null || game.player == null ||
            game.options.getSoundSourceVolume(SoundSource.MASTER) <= 0f) {
            silence(game)
            return
        }
        if (world !== level) {
            silence(game)
            level = world
        }
        if (game.isPaused) {
            // SoundEngine can drop a muted handle while paused; do not retain a dead instance.
            current = current?.takeIf { ClientOutput.keep(it, true) }
            outgoing = outgoing?.takeIf { ClientOutput.keep(it, true) }
            room = room?.takeIf { ClientOutput.keep(it, true) }
            outgoingRoom = outgoingRoom?.takeIf { ClientOutput.keep(it, true) }
            return
        }
        val screen = game.screen
        val lounge = screen as? InterstellarReposeScreen
        val observation = (screen as? PersonnelScreen)?.takeIf { it.isPublicObservation() }
        val welcome = (screen as? PersonnelScreen)?.takeIf { it.playsWelcomeScore() }
        val hall = (screen as? PersonnelCareerScreen)?.takeIf { it.playsHallScore() }
        val personnel = screen is PersonnelScreen || screen is PersonnelCareerScreen ||
            screen is GuideNotebookScreen && screen.isObservatory() || screen is GuideNoteEditor && screen.isObservatory()
        val desired = when {
            lounge != null -> when (lounge.track()) {
                Track.STILL_LIGHT -> Scene.REPOSE_STILL_LIGHT
                Track.NIGHT_WINDOW -> Scene.REPOSE_NIGHT_WINDOW
                null -> null
            }
            welcome != null -> welcomeScene(welcome, game)
            hall != null -> Scene.HALL_OF_HONORS
            observation != null -> Scene.OBSERVATORY
            personnel -> Scene.PERSONNEL
            else -> scene(game)
        }
        val roomScene = when {
            lounge != null -> Scene.REPOSE_ROOM
            observation != null -> Scene.OBSERVATORY_ROOM
            else -> null
        }
        val roomGain = lounge?.roomGain() ?: observation?.observationGain() ?: 0f
        val scoreGain = lounge?.musicGain() ?: observation?.observationGain() ?: 1f
        val owner = welcome.takeIf { desired == Scene.ONBOARDING_INTRO }
        update(ClientOutput, roomScene, roomGain, roomBus = true)
        update(ClientOutput, desired, scoreGain, observation?.observationPitch() ?: 1f, owner,
            solo = OrbitalAudio.firstSolutionPlaying(game))
    }

    internal interface Output {
        fun enabled(source: SoundSource): Boolean
        fun registered(cue: SoundEvent): Boolean
        fun allocated(bed: Bed): Boolean
        fun play(bed: Bed)
        fun stop(bed: Bed)
    }

    private object ClientOutput : Output {
        private val game get() = Minecraft.getInstance()
        override fun enabled(source: SoundSource) = game.options.getSoundSourceVolume(source) > 0f
        override fun registered(cue: SoundEvent) = game.soundManager.getSoundEvent(cue.location) != null
        override fun allocated(bed: Bed) = game.soundManager.isActive(bed)
        override fun play(bed: Bed) = game.soundManager.play(bed)
        override fun stop(bed: Bed) = game.soundManager.stop(bed)
    }

    private fun Output.drop(bed: Bed) {
        bed.cancel()
        stop(bed)
    }

    private fun Output.keep(bed: Bed, paused: Boolean = false): Boolean {
        if (enabled(bed.source) && (if (paused) bed.canPlaySound() else bed.retained(allocated(bed)))) return true
        drop(bed)
        return false
    }

    private fun Output.observatoryCue(active: Bed?): SoundEvent {
        val a = Scene.OBSERVATORY.event
        val b = observatorySecondScore
        if (active?.scene != Scene.OBSERVATORY) return if (registered(a)) a else b
        if (active.ready() && active.age >= 1840) {
            val next = if (active.cue == a) b else a
            if (registered(next)) return next
            active.age = 0 // Keep the valid loop if a resource pack omits its partner.
        }
        return active.cue
    }

    /** Each bus has one foreground and one reversible tail. The room has its own volume category. */
    internal fun update(output: Output, scene: Scene?, gain: Float = 1f, pitch: Float = 1f,
                        owner: PersonnelScreen? = null, roomBus: Boolean = false, solo: Boolean = false) {
        var active = (if (roomBus) room else current)?.takeIf { output.keep(it) }
        var tail = (if (roomBus) outgoingRoom else outgoing)?.takeIf { output.keep(it) }
        val target = if (scene != null && output.enabled(scene.source)) scene.volume() * gain else 0f
        val wanted = scene?.takeIf { target > 0f }
        val cue = if (wanted == Scene.OBSERVATORY) output.observatoryCue(active) else wanted?.event
        val duck = solo && wanted?.source == SoundSource.MUSIC
        if (active != null && !active.matches(wanted, owner, cue)) {
            val returning = tail?.takeIf { it.matches(wanted, owner, cue) && it.scene != Scene.ONBOARDING_INTRO }
            if (returning != null) tail = null
            if (tail != null && tail.gainNow() > 0 && active.gainNow() > 0) {
                // Third request mid-crossfade: collapse onto the louder bed before admitting it.
                // A close instead releases both in place. Never cut a live channel or open a third.
                val carry = wanted != null && !duck && cue != null && output.registered(cue)
                val keepActive = active.gainNow() >= tail.gainNow()
                val step = if (carry) 3 else 1
                active.aim(if (carry && keepActive) active.baseGain() else 0f, solo, step)
                tail.aim(if (carry && !keepActive) tail.baseGain() else 0f, solo, step)
                return
            }
            if (active.gainNow() <= 0f) output.drop(active)
            else {
                tail?.let { output.drop(it) }
                tail = active
            }
            active = returning
        }
        if (active == null && wanted != null && cue != null && !duck) {
            if (tail != null && tail.matches(wanted, owner, cue) && wanted != Scene.ONBOARDING_INTRO) {
                active = tail
                tail = null
            } else if (output.registered(cue)) {
                active = Bed(wanted, owner, cue)
                if (wanted == Scene.OBSERVATORY) active.tuneTo(tail, pitch)
                output.play(active)
                if (wanted == Scene.ONBOARDING_INTRO) owner?.welcomeScorePlayed = true
            }
        }
        active?.aim(target, solo)
        active?.targetPitch = pitch
        if (wanted == Scene.OBSERVATORY && tail?.scene == wanted) {
            // A decoder can be pending while the observer changes target.
            if (active?.age == 0) active.tuneTo(tail, pitch)
            tail.targetPitch = pitch
        }
        tail?.aim(0f, solo, waitFor = active?.takeUnless { it.ready() })
        if (roomBus) {
            room = active
            outgoingRoom = tail
        } else {
            current = active
            outgoing = tail
        }
    }

    private fun welcomeScene(owner: PersonnelScreen, game: Minecraft): Scene {
        val intro = current?.takeIf { it.owner === owner && it.scene == Scene.ONBOARDING_INTRO }
        // The built-in cue is 61.8 seconds. Begin the crossfade at 59.8 seconds.
        if (intro != null && intro.age < 1196 && (intro.age <= 30 || game.soundManager.isActive(intro))) {
            return Scene.ONBOARDING_INTRO
        }
        if (!owner.welcomeScorePlayed && game.soundManager.getSoundEvent(Scene.ONBOARDING_INTRO.event.location) != null) {
            return Scene.ONBOARDING_INTRO
        }
        return Scene.PERSONNEL
    }

    private fun scene(game: Minecraft): Scene? {
        val screen = game.screen ?: return null
        StellarResearchOverlay.audioWorkspace(screen)?.let { return it.ambienceScene() }
        val holder = ((screen as? AbstractContainerScreen<*>)?.menu as? ModularUIContainer)?.modularUI?.holder
        return when {
            screen is ChaosWorkbenchScreen -> Scene.CHAOS
            screen is StellarEngineeringArchive -> screen.ambienceScene()
            screen is GuixuJournalScreen || holder is GuixuVisionCoreMachine -> Scene.GUIXU
            holder is StarLifterControllerMachine -> Scene.TERMINAL
            holder is PrimordialOmegaEngineMachine -> Scene.PRIMORDIAL
            screen is GuideSvgScreen -> if (guixuResource(screen.sourceId())) Scene.GUIXU else Scene.ARCHIVE
            screen is KnowledgeComponentScreen -> Scene.ARCHIVE
            else -> null
        }
    }

    fun guixuResource(id: GuideId): Boolean {
        val name = id.path.substringAfterLast('/')
        return id.namespace == GTDishanhaiMod.MOD_ID && (name == "guixu" || name.startsWith("guixu_"))
    }

    internal class Bed(val scene: Scene, val owner: Screen?, val cue: SoundEvent = scene.event) :
        ScoreVoice(cue, scene.source, scene != Scene.ONBOARDING_INTRO) {
        private var target = 0f
        var targetPitch = 1f
        var age = 0
        private var fractionalTick = 0f
        private var waitFor: Bed? = null
        private var step = 1
        private var ducking = false
        private var duck = 0

        val appliedPitch get() = pitch

        fun tuneTo(previous: Bed?, requested: Float) {
            // A and B share sustained tones. Match the playing pitch before SoundManager.play().
            pitch = previous?.takeIf { it.scene == scene }?.appliedPitch ?: requested
            targetPitch = requested
        }

        fun aim(target: Float, solo: Boolean, step: Int = 1, waitFor: Bed? = null) {
            this.target = target
            this.step = step
            this.waitFor = waitFor
            ducking = solo && source == SoundSource.MUSIC
        }

        fun matches(desired: Scene?, owner: Screen?, event: SoundEvent?) =
            scene == desired && this.owner === owner && cue == event

        override fun tick() {
            if (!ready()) return
            // Integrate the speed actually applied, not the requested pitch or time spent loading.
            fractionalTick += pitch
            val elapsed = fractionalTick.toInt()
            age += elapsed
            fractionalTick -= elapsed
            pitch += (targetPitch - pitch) * .075f
            mix(target, step, if (ducking) null else waitFor)
            // First solution is a one-shot. Keep the underlying stream in time instead of restarting it.
            duck = (duck + if (ducking) 2 else -1).coerceIn(0, 12)
            volume *= 1f - duck / 12f
        }
    }
}
