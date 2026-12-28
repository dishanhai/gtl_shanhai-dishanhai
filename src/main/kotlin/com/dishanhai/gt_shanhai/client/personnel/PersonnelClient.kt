// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingClient
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.gt_shanhai.network.PersonnelNetwork
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.Util
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.Connection
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.ClientPlayerNetworkEvent
import net.minecraftforge.client.event.RegisterKeyMappingsEvent
import net.minecraftforge.client.settings.KeyConflictContext
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod

/** Waits for the loading surface and player state before opening the session's first personnel screen. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
object PersonnelClient {
    var snapshot: CompoundTag? = null
        private set
    private var baseline: CompoundTag? = null
    private var receiptBaseline: CompoundTag? = null
    private var deltaRequested = false
    private var expectingFull = false
    private var waitingForWelcome = false
    private var entryPending = true
    private var requestedOpen = false

    private var safeTicks = 0
    private var refreshes = 0
    private var pendingSoundAt = 0L
    private var bootSoundAt = 0L
    private var archiveCuePlayed = false
    private val seenHonors = mutableSetOf<String>()
    internal data class OnboardingRequest(val action: String, val sentAt: Long)
    private var onboardingRequest: OnboardingRequest? = null

    /** Let time-limited HUD presentations wait for the login screen decision. */
    internal fun entryScreenPending(connection: Connection): Boolean =
        (entryPending || requestedOpen) && PersonnelNetwork.supported(connection)

    internal fun pendingOnboarding(): OnboardingRequest? =
        onboardingRequest?.takeIf { Util.getMillis() - it.sentAt <= ONBOARDING_TIMEOUT }

    internal fun requestOnboarding(action: String): OnboardingRequest? {
        if (pendingOnboarding() != null) return null
        val connection = Minecraft.getInstance().connection?.connection ?: return null
        if (!PersonnelNetwork.supported(connection)) return null
        return OnboardingRequest(action, Util.getMillis()).also {
            onboardingRequest = it
            PersonnelNetwork.request(connection, action, "")
        }
    }

    @JvmStatic
    fun receive(connection: Connection, data: CompoundTag?, open: Boolean) {
        val client = Minecraft.getInstance()
        if (data == null || client.connection?.connection !== connection) return
        if (data.contains("reportArchiveResult")) {
            (client.screen as? PersonnelCareerScreen)?.receiveArchive(data.getCompound("reportArchiveResult"))
            return
        }
        val previous = receiptBaseline
        val merged = if (data.contains("syncBaseRevision")) {
            val base = baseline
            if (base == null || base.getLong("syncRevision") != data.getLong("syncBaseRevision")) {
                if (!expectingFull) refresh(clearCache = true)
                requestedOpen = requestedOpen || open
                return
            }
            base.copy().apply {
                val removed = data.getList("syncRemoved", Tag.TAG_STRING.toInt())
                for (index in removed.indices) remove(removed.getString(index))
                val changes = data.getCompound("syncChanges")
                for (key in changes.allKeys) changes.get(key)?.let { put(key, it.copy()) }
                putLong("syncRevision", data.getLong("syncRevision"))
            }
        } else {
            expectingFull = false
            data.copy().apply { TRANSIENT.forEach(::remove) }
        }
        if (merged.hasUUID("accountId") && client.player?.uuid?.let { it != merged.getUUID("accountId") } == true) return
        baseline = merged
        val currentSnapshot = if (TRANSIENT.any(data::contains)) merged.copy().apply {
            TRANSIENT.forEach { key -> data.get(key)?.let { put(key, it.copy()) } }
        } else merged
        snapshot = currentSnapshot
        val acknowledgedAction = data.getCompound("actionResult").getString("action")
        if (onboardingRequest?.action == acknowledgedAction) onboardingRequest = null
        if (data.contains("stellarLink")) PersonnelArchiveRoute.receive(data.getCompound("stellarLink"))
        requestedOpen = requestedOpen || open
        if (waitingForWelcome && !currentSnapshot.getBoolean("unavailable")) {
            waitingForWelcome = false
            if (!currentSnapshot.getBoolean("welcomed")) send("shown")
        }
        if (currentSnapshot.getBoolean("unavailable") || currentSnapshot.getBoolean("archiveWritePending")) return
        receiptBaseline = merged
        val newHonor = currentSnapshot.records("honorArchive").filter { seenHonors.add(it.getString("id")) && !it.getBoolean("historical") }
        if (previous != null) {
            val old = previous.getCompound("training")
            val current = currentSnapshot.getCompound("training")
            val cue = when {
                previous.getString("phase") == "WELCOME_PENDING" &&
                    currentSnapshot.getString("phase") == "IDENTITY_REGISTERED" -> Cue.IDENTITY
                previous.getLong("completedAt") == 0L && currentSnapshot.getLong("completedAt") > 0L -> Cue.ONBOARDING_COMPLETE
                previous.getLong("trainedAt") == 0L && currentSnapshot.getLong("trainedAt") > 0L -> Cue.TRAINING_COMPLETE
                previous.getCompound("history").getLong("CREDENTIAL_ISSUED") == 0L &&
                    currentSnapshot.getCompound("history").getLong("CREDENTIAL_ISSUED") > 0L -> Cue.CREDENTIAL
                newHonor.isNotEmpty() -> Cue.HONOR
                previous.getString("rank") != currentSnapshot.getString("rank") -> Cue.PROMOTION
                previous.getString("phase") == "CREDENTIAL_ISSUED" &&
                    currentSnapshot.getString("phase") == "TERMINAL_INITIALIZED" -> Cue.INITIALIZE
                previous.getString("phase") != currentSnapshot.getString("phase") -> Cue.SUCCESS
                current.allKeys.any { current.getString(it) == "FAILED" && old.getString(it) != "FAILED" } -> Cue.FAILURE
                current.allKeys.any { current.getString(it) in setOf("PASSED", "OBSERVED") &&
                    current.getString(it) != old.getString(it) } -> Cue.SUCCESS
                else -> null
            }
            if (cue != null) sound(cue)
        }
    }

    fun send(action: String, value: String = "") {
        val connection = Minecraft.getInstance().connection?.connection ?: return
        PersonnelNetwork.request(connection, action, value)
    }

    internal fun refresh(clearCache: Boolean = false) {
        if (clearCache) {
            snapshot = null
            baseline = null
        }
        val action = if (baseline?.contains("syncRevision") == true) "refresh_delta" else "refresh"
        expectingFull = action == "refresh"
        send(action)
    }

    @JvmStatic @SubscribeEvent
    fun logout(event: ClientPlayerNetworkEvent.LoggingOut) {
        snapshot = null
        baseline = null
        receiptBaseline = null
        deltaRequested = false
        expectingFull = false
        waitingForWelcome = false
        entryPending = true
        requestedOpen = false
        safeTicks = 0
        refreshes = 0
        pendingSoundAt = 0L
        bootSoundAt = 0L
        activeCues.forEach(Minecraft.getInstance().soundManager::stop)
        activeCues.clear()
        archiveCuePlayed = false
        onboardingRequest = null
        seenHonors.clear()
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST)
    fun tick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return
        val connection = mc.connection?.connection ?: return
        val cached = snapshot
        if (cached != null && cached.hasUUID("accountId") && cached.getUUID("accountId") != player.uuid) {
            receiptBaseline = null
            refresh(clearCache = true)
        }
        if (PersonnelKeys.open.consumeClick()) {
            if (PersonnelNetwork.supported(connection)) {
                requestedOpen = true
                if (snapshot == null) send("refresh")
            } else player.displayClientMessage(Component.translatable("gt_shanhai.personnel.unsupported"), false)
        }
        if (!PersonnelNetwork.supported(connection)) return
        if (!archiveCuePlayed && mc.screen is PersonnelScreen && bootSoundAt > 0 &&
            Util.getMillis() - bootSoundAt >= BOOT_CUE_LENGTH_MS && snapshot?.getString("archiveState") == "created" &&
            snapshot?.getBoolean("archiveWritePending") == false) {
            archiveCuePlayed = true
            sound(Cue.ARCHIVE)
        }
        if (!deltaRequested && snapshot != null) {
            deltaRequested = true
            send("refresh_delta")
        }
        if (!entryPending && !requestedOpen) return
        if (mc.screen != null || mc.overlay != null || mc.level == null || !player.isAlive ||
                !ShanhaiLoadingClient.entryPresentationReady()) {
            safeTicks = 0
            return
        }
        if (++safeTicks < 5) return
        val data = snapshot
        if (data == null && (safeTicks == 5 || safeTicks % 40 == 0) && refreshes < 4) {
            refreshes++
            send("refresh")
        }
        if (data == null && !requestedOpen && safeTicks < 45) return
        val manual = requestedOpen
        requestedOpen = false
        entryPending = false
        val loadingArchive = data?.getString("unavailableReason") == "archive_loading"
        val awaitingArchive = data == null || loadingArchive
        val mayInvite = data != null && !data.getBoolean("unavailable") && data.getLong("completedAt") == 0L &&
            !data.getBoolean("deferred") && data.getString("phase") != "ONBOARDING_COMPLETED"
        if (!manual && !mayInvite && data?.getBoolean("unavailable") != true && data != null) return
        val welcome = !manual && (awaitingArchive || mayInvite && data?.getBoolean("welcomed") == false &&
            !data.getBoolean("legacy"))
        try {
            val screen = PersonnelScreen(welcome)
            mc.setScreen(screen)
            if (mc.screen === screen) {
                if (awaitingArchive) waitingForWelcome = true
                else if (data?.getBoolean("welcomed") == false && !data.getBoolean("unavailable")) send("shown")
                if (!welcome) sound(Cue.BOOT)
            }
        } catch (failure: RuntimeException) {
            GTDishanhaiMod.LOGGER.error("Could not open the personnel terminal", failure)
            if (mc.screen is PersonnelScreen) mc.setScreen(null)
        }
    }

    internal enum class Cue(val path: String) {
        CLICK("star_lifter.ui.research.select"), NAVIGATE("star_lifter.ui.navigate"), OPEN("star_lifter.ui.open"),
        IDENTITY("personnel.identity_verified"), INITIALIZE("personnel.terminal_initialized"),
        ONBOARDING_COMPLETE("personnel.onboarding_completed"),
        ARCHIVE("personnel.archive_created"), CREDENTIAL("personnel.credential_issued"),
        SUCCESS("personnel.training_step"), FAILURE("personnel.training_retry"), TRAINING_COMPLETE("personnel.training_complete"),
        HONOR("personnel.honor_received"), HONOR_REPLAY("personnel.honor_replay"), REPORT_CHAPTER("personnel.report_chapter"),
        PROMOTION("star_lifter.ui.research.upgrade"), BOOT("personnel.boot"), EGG("culture.rare"),
        OBSERVATORY_PROJECTOR("universe_ambience.observatory_projector"),
        OBSERVATORY_SCIENCE("universe_ambience.observatory_science")
    }

    internal fun playEasterEggCue() = sound(Cue.EGG)

    private val activeCues = ArrayDeque<SimpleSoundInstance>()

    internal fun sound(cue: Cue) {
        val options = CultureDisplayConfig.get()
        val now = Util.getMillis()
        if (cue == Cue.BOOT) bootSoundAt = now
        val important = cue == Cue.BOOT || cue == Cue.ARCHIVE || cue == Cue.IDENTITY ||
            cue == Cue.CREDENTIAL || cue == Cue.TRAINING_COMPLETE || cue == Cue.ONBOARDING_COMPLETE || cue == Cue.INITIALIZE
        val ceremony = cue in setOf(Cue.CREDENTIAL, Cue.ONBOARDING_COMPLETE, Cue.HONOR, Cue.HONOR_REPLAY)
        val volume = when (cue) {
            Cue.OBSERVATORY_PROJECTOR, Cue.OBSERVATORY_SCIENCE -> options.observatoryFeedbackPercent() * .0035f
            else -> if (ceremony) options.personnelCeremonyPercent() / 100f else options.personnelVolume()
        }
        if (!options.sounds() || volume <= 0 || now < pendingSoundAt && !important) return
        val manager = Minecraft.getInstance().soundManager
        activeCues.removeAll { !manager.isActive(it) }
        if (activeCues.size >= 3) {
            if (!important) return
            manager.stop(activeCues.removeFirst())
        }
        val event = SoundEvent.createVariableRangeEvent(ResourceLocation(GTDishanhaiMod.MOD_ID, cue.path))
        val instance = SimpleSoundInstance.forUI(event, 1f, volume)
        manager.play(instance)
        activeCues.addLast(instance)
        pendingSoundAt = now + 100
    }

    private const val BOOT_CUE_LENGTH_MS = 680L
    private val TRANSIENT = listOf("stellarLink", "linkError", "actionResult")
    internal const val ONBOARDING_TIMEOUT = 5_000L
}

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
object PersonnelKeys {
    internal val open = KeyMapping("key.gt_shanhai.personnel", KeyConflictContext.IN_GAME,
        InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.value, "key.categories.gt_shanhai")

    @JvmStatic @SubscribeEvent
    fun register(event: RegisterKeyMappingsEvent) = event.register(open)
}
