// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.guide.NexusPersonalWorkspace
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.uge.GuideDestination
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import java.util.Locale
import java.util.UUID

internal enum class NexusCue {
    ACTIVATION, LOGO, NETWORK, IDENTITY, SPATIAL_EXPAND, INDEX_READY, QUICK_OPEN, ARCHIVE_TRANSITION, CLOSE;

    val sound: SoundEvent = SoundEvent.createVariableRangeEvent(
        ResourceLocation(GTDishanhaiMod.MOD_ID, "nexus." + name.lowercase(Locale.ROOT))
    )
}

/** All Nexus cues share one client channel, including the contextual index selector. */
internal object NexusSound {
    private var playing: SimpleSoundInstance? = null
    private var last: NexusCue? = null
    private var playedAt = 0L

    fun play(cue: NexusCue) {
        val now = ArchiveDesign.now()
        if (cue == last && now - playedAt < 160) return
        stop()
        val volume = Config.nexusVolume()
        if (volume == 0 || !Config.ArchiveEffect.SOUND.enabled()) return
        val manager = Minecraft.getInstance().soundManager
        val sound = SimpleSoundInstance.forUI(cue.sound, 1f, volume / 100f)
        manager.play(sound)
        playing = sound
        last = cue
        playedAt = now
    }

    fun stop() {
        playing?.let(Minecraft.getInstance().soundManager::stop)
        playing = null
    }
}

internal object NexusVisits {
    private val attended = hashSetOf<UUID>()

    fun account(): UUID {
        val user = Minecraft.getInstance().user
        return user.profileId ?: UUID.nameUUIDFromBytes("OfflinePlayer:${user.name}".toByteArray(Charsets.UTF_8))
    }

    private fun entry(account: UUID): List<String> =
        Config.nexusAccounts().firstOrNull { it.startsWith("$account|") }?.split('|', limit = 3).orEmpty()

    fun choose(account: UUID, direct: Boolean, disabled: Boolean, reduced: Boolean): NexusSequence.Access =
        NexusSequence.choose(direct, Config.nexusOpening(), disabled, reduced,
            entry(account).getOrNull(1)?.ifBlank { null }, NexusArtwork.version, account in attended)

    fun lastDestination(account: UUID, workspaceProfile: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current()): GuideDestination? =
        workspaceProfile.takeIf { it.scope.account == account }?.continueReading()

    fun remember(account: UUID, destination: GuideDestination, confirmedVersion: String? = null,
                 workspaceProfile: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current()) {
        if (workspaceProfile.scope.account == account) workspaceProfile.edit { it.copy(last = destination.toString()) }
        if (confirmedVersion != null) rememberOpening(account, confirmedVersion)
    }

    fun rememberOpening(account: UUID, version: String) {
        attended.add(account)
        val record = "$account|$version|${entry(account).getOrNull(2).orEmpty()}"
        val accounts = Config.nexusAccounts()
        if (accounts.firstOrNull { it.startsWith("$account|") } == record) return
        Config.setNexusAccounts((listOf(record) + accounts.filterNot { it.startsWith("$account|") }).take(64))
        Config.SPEC.save()
    }
}

/** GUI-normalized coordinates survive a resize between the gesture and its destination. */
internal data class NexusSource(val u: Float, val v: Float)
