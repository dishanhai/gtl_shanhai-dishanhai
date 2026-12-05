package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuJournalScreen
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
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod

/** Non-positional soundscapes only while a matching Universe United interface is open. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
internal object UniverseAmbience {
    enum class Scene(eventId: String, private val gain: Float) {
        ONBOARDING_INTRO("universe_score.onboarding_ceremony", .14f),
        ONBOARDING_WAIT("universe_score.onboarding_wait", .14f),
        PERSONNEL("universe_score.onboarding_wait", .14f),
        OBSERVATORY("universe_ambience.observatory_score_a", .18f),
        OBSERVATORY_ROOM("universe_ambience.observatory", .13f),
        REPOSE_STILL_LIGHT("repose.still_light", .21f),
        REPOSE_NIGHT_WINDOW("repose.night_window", .19f),
        REPOSE_ROOM("repose.room", .20f),
        HALL_OF_HONORS("universe_score.hall_of_honors", .11f),
        ARCHIVE("universe_score.archive", .14f),
        RESEARCH("universe_score.stellar_research", .14f),
        GUIXU("universe_score.guixu", .15f),
        TERMINAL("universe_score.stellar_terminal", .15f),
        TRAINING("universe_ambience.training", .16f),
        PRACTICE("universe_ambience.practice", .16f),
        CERTIFICATION("universe_ambience.certification", .16f),
        CIVILIZATION("universe_ambience.civilization", .18f),
        PRIMORDIAL("universe_ambience.primordial", .18f);

        val event = SoundEvent.createVariableRangeEvent(
            requireNotNull(ResourceLocation.tryBuild(GTDishanhaiMod.MOD_ID, eventId))
        )

        fun volume(): Float = gain * when (this) {
            GUIXU -> ShanhaiUiClientConfig.guixuVolume()
            ONBOARDING_INTRO, ONBOARDING_WAIT, PERSONNEL, OBSERVATORY -> CultureDisplayConfig.get().let {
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
    private var secondScore = false

    internal fun silence(game: Minecraft) {
        current?.let(game.soundManager::stop)
        outgoing?.let(game.soundManager::stop)
        room?.let(game.soundManager::stop)
        outgoingRoom?.let(game.soundManager::stop)
        current = null
        outgoing = null
        room = null
        outgoingRoom = null
        secondScore = false
    }

    @JvmStatic @SubscribeEvent
    fun tick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val game = Minecraft.getInstance()
        if (GuixuMemorialScore.blocksBackground()) {
            silence(game)
            return
        }
        val sounds = game.soundManager
        val world = game.level
        val muted = game.options.getSoundSourceVolume(SoundSource.AMBIENT) == 0f ||
            game.options.getSoundSourceVolume(SoundSource.MASTER) == 0f
        if (world !== level || game.player == null || muted) {
            silence(game)
            level = world
        }
        if (game.player == null || world == null || game.isPaused || muted) return
        if (outgoing?.isStopped == true) outgoing = null

        val screen = game.screen
        val lounge = screen as? InterstellarReposeScreen
        val observation = (screen as? PersonnelScreen)?.takeIf { it.isPublicObservation() }
        val welcome = (screen as? PersonnelScreen)?.takeIf { it.playsWelcomeScore() }
        val hall = (screen as? PersonnelCareerScreen)?.takeIf { it.playsHallScore() }
        val personnel = screen is PersonnelScreen || screen is PersonnelCareerScreen ||
            screen is GuideNotebookScreen && screen.isObservatory() || screen is GuideNoteEditor && screen.isObservatory()
        val desired = (when {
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
        })
            ?.takeIf { it.volume() > 0f }
        val owner: Screen? = if (desired == null) null else lounge ?: welcome ?: hall
        val roomScene = when {
            lounge != null -> Scene.REPOSE_ROOM
            observation != null -> Scene.OBSERVATORY_ROOM
            else -> null
        }
        val roomGain = lounge?.roomGain() ?: observation?.observationGain() ?: 0f
        updateRoom(game, roomScene, lounge, roomGain)
        val scoreGain = lounge?.musicGain() ?: observation?.observationGain() ?: 1f
        val playing = current
        if (observation == null) secondScore = false
        if (desired == Scene.OBSERVATORY && playing != null && playing.scene == desired && playing.age >= 1840) {
            secondScore = !secondScore
        }
        val event = if (desired == Scene.OBSERVATORY && secondScore) observatorySecondScore else desired?.event
        if (playing?.scene != desired || playing?.owner !== owner || playing?.cue != event) {
            val returning = outgoing?.takeIf {
                it.scene == desired && it.owner === owner && it.cue == event &&
                    desired != Scene.ONBOARDING_INTRO && sounds.isActive(it)
            }
            if (returning == null) outgoing?.let(sounds::stop)
            playing?.target = 0f
            outgoing = playing
            current = returning
        }
        current?.let {
            it.target = it.scene.volume() * scoreGain
            it.targetPitch = observation?.observationPitch() ?: 1f
            if (++it.age > 30 && !sounds.isActive(it)) current = null
        }
        if (current == null && desired != null && scoreGain > 0f && event != null && sounds.getSoundEvent(event.location) != null) {
            if (desired == Scene.ONBOARDING_INTRO) welcome?.welcomeScorePlayed = true
            current = Bed(desired, owner, event).also {
                it.target *= scoreGain
                it.targetPitch = observation?.observationPitch() ?: 1f
                sounds.play(it)
            }
        }
    }

    private fun updateRoom(game: Minecraft, scene: Scene?, owner: Screen?, gain: Float) {
        val sounds = game.soundManager
        if (outgoingRoom?.isStopped == true) outgoingRoom = null
        val desired = scene?.takeIf { it.volume() * gain > 0f }
        val activeOwner = if (desired == null) null else owner
        val playing = room
        if (playing?.scene != desired || playing?.owner !== activeOwner) {
            val returning = outgoingRoom?.takeIf { it.scene == desired && it.owner === activeOwner && sounds.isActive(it) }
            if (returning == null) outgoingRoom?.let(sounds::stop)
            playing?.target = 0f
            outgoingRoom = playing
            room = returning
        }
        room?.let {
            it.target = it.scene.volume() * gain
            if (it.isStopped || ++it.age > 30 && !sounds.isActive(it)) room = null
        }
        if (room == null && desired != null && sounds.getSoundEvent(desired.event.location) != null) {
            room = Bed(desired, activeOwner).also {
                it.target *= gain
                sounds.play(it)
            }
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
        return Scene.ONBOARDING_WAIT
    }

    private fun scene(game: Minecraft): Scene? {
        val screen = game.screen ?: return null
        StellarResearchOverlay.audioWorkspace(screen)?.let { return it.ambienceScene() }
        val holder = ((screen as? AbstractContainerScreen<*>)?.menu as? ModularUIContainer)?.modularUI?.holder
        return when {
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

    private class Bed(val scene: Scene, val owner: Screen?, val cue: SoundEvent = scene.event) :
        AbstractTickableSoundInstance(cue, SoundSource.AMBIENT, SoundInstance.createUnseededRandom()) {
        var target = scene.volume()
        var targetPitch = 1f
        var age = 0

        init {
            relative = true
            attenuation = SoundInstance.Attenuation.NONE
            looping = scene != Scene.ONBOARDING_INTRO
            volume = 0f
        }

        override fun canStartSilent() = true

        override fun tick() {
            volume += (target - volume) * if (scene == Scene.OBSERVATORY) .052f else .12f
            pitch += (targetPitch - pitch) * .075f
            if (target == 0f && volume < .001f) stop()
        }
    }
}

