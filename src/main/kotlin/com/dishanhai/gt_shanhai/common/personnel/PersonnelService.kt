// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Event
import com.dishanhai.gt_shanhai.common.easteregg.EasterEggServerEvents
import com.dishanhai.gt_shanhai.common.culture.CultureEvents
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard
import com.dishanhai.gt_shanhai.network.PersonnelNetwork
import com.gregtechceu.gtceu.api.block.MetaMachineBlock
import com.mojang.brigadier.Command
import net.minecraft.commands.Commands
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.Connection
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import net.minecraft.stats.Stats
import net.minecraftforge.common.util.FakePlayer
import net.minecraftforge.event.RegisterCommandsEvent
import net.minecraftforge.event.TickEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.server.ServerAboutToStartEvent
import net.minecraftforge.event.server.ServerStartedEvent
import net.minecraftforge.event.server.ServerStoppedEvent
import net.minecraftforge.event.level.BlockEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.registries.ForgeRegistries
import java.util.UUID
import java.util.WeakHashMap

/** The server thread owns profile mutations. UI observations carry less authority than game receipts. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
object PersonnelService {
    private const val RETURN_AFTER = 30L * 24 * 60 * 60 * 1000
    private const val PROGRESS_INTERVAL = 100
    private val stableId = Regex("[a-z0-9_./:-]{1,96}")
    private val requestedPhases = mapOf(
        "start" to OnboardingPhase.IDENTITY_REGISTERED,
        "confirm" to OnboardingPhase.DECLARATION_CONFIRMED,
        "issue" to OnboardingPhase.CREDENTIAL_ISSUED,
        "initialize" to OnboardingPhase.TERMINAL_INITIALIZED,
        "train" to OnboardingPhase.TRAINING_IN_PROGRESS
    )
    private val newWorlds = WeakHashMap<MinecraftServer, Boolean>()
    private val requestRates = WeakHashMap<ServerPlayer, RequestRate>()
    private val progressViews = WeakHashMap<ServerPlayer, PersonnelProgress.Result>()
    private val deltaViews = WeakHashMap<Connection, PersonnelSnapshotSync>()
    private val sessions = WeakHashMap<Connection, Session>()

    @JvmStatic @SubscribeEvent
    fun serverAboutToStart(event: ServerAboutToStartEvent) {
        PersonnelRegistry.preload(event.server)
    }

    @JvmStatic @SubscribeEvent
    fun serverStarted(event: ServerStartedEvent) {
        val server = event.server
        newWorlds[server] = server.overworld().gameTime == 0L
        PersonnelRegistry.finishPreload(server) {
            for (player in server.playerList.players) {
                val active = sessions[player.connection.connection] ?: continue
                val request = active.pendingRefresh
                active.pendingRefresh = null
                refresh(player, open = false, request = request, tryRecovery = false)
            }
        }
    }

    @JvmStatic @SubscribeEvent
    fun serverStopped(event: ServerStoppedEvent) {
        newWorlds.remove(event.server)
        PersonnelRegistry.discardPreload(event.server)
    }

    @JvmStatic @SubscribeEvent
    fun commands(event: RegisterCommandsEvent) {
        event.dispatcher.register(Commands.literal("shpersonnel").executes { context ->
            val player = context.source.playerOrException
            if (PersonnelNetwork.supported(player.connection.connection)) {
                refresh(player, open = true)
            } else {
                context.source.sendFailure(text("unsupported"))
            }
            Command.SINGLE_SUCCESS
        })
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST)
    fun login(event: PlayerEvent.PlayerLoggedInEvent) {
        val player = event.entity as? ServerPlayer ?: return
        if (!connected(player)) return
        session(player).loginPending = true
        refresh(player)
    }

    private fun finishLogin(player: ServerPlayer, registry: PersonnelRegistry, profile: PersonnelProfile): String? {
        val session = session(player)
        if (!session.loginPending) return null
        session.loginPending = false
        val now = System.currentTimeMillis()
        PersonnelCareerService.record(player.server, registry, profile, "world_joined", "world", "forge", now.toString())
        val lastExit = profile.lastExit
        if (lastExit <= 0L) return null
        profile.lastExit = 0L
        registry.setDirty()
        if (profile.completedAt == 0L || now < lastExit) return null
        return if (now - lastExit >= RETURN_AFTER) "return" else "welcome_back"
    }

    @JvmStatic @SubscribeEvent
    fun craft(event: PlayerEvent.ItemCraftedEvent) {
        val player = event.entity as? ServerPlayer ?: return
        if (player.isSpectator || event.crafting.isEmpty) return
        val registry = registry(player) ?: return
        val profile = registry.profiles[player.uuid] ?: return
        val item = ForgeRegistries.ITEMS.getKey(event.crafting.item)?.toString() ?: return
        val role = if (player.isCreative) "creative" else "direct"
        if (PersonnelCareerService.record(player.server, registry, profile, "item_crafted", item, "forge",
                if (player.isCreative) "creative/$item" else item, role, event.crafting.count.toString())) send(player, profile, registry)
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST)
    fun machinePlaced(event: BlockEvent.EntityPlaceEvent) {
        val player = event.entity as? ServerPlayer ?: return
        if (player.isSpectator || event.placedBlock.block !is MetaMachineBlock) return
        val machine = ForgeRegistries.BLOCKS.getKey(event.placedBlock.block)?.toString() ?: return
        val registry = registry(player) ?: return
        val profile = registry.profiles[player.uuid] ?: return
        val role = if (player.isCreative) "creative" else "direct"
        if (PersonnelCareerService.record(player.server, registry, profile, "machine_constructed", machine,
                "forge", "$role/$machine", role)) send(player, profile, registry)
    }

    @JvmStatic @SubscribeEvent
    fun logout(event: PlayerEvent.PlayerLoggedOutEvent) {
        val player = event.entity as? ServerPlayer ?: return
        requestRates.remove(player)
        progressViews.remove(player)
        deltaViews.remove(player.connection.connection)
        sessions.remove(player.connection.connection)
        if (!ReplaySaveGuard.allowsMutation()) return
        val registry = PersonnelRegistry.get(player.server) ?: return
        registry.profiles[player.uuid]?.let {
            it.lastExit = System.currentTimeMillis()
            registry.setDirty()
        }
    }

    @JvmStatic @SubscribeEvent
    fun respawn(event: PlayerEvent.PlayerRespawnEvent) {
        if (event.isEndConquered) return
        val player = event.entity as? ServerPlayer ?: return
        val registry = registry(player) ?: return
        val profile = registry.profiles[player.uuid] ?: return
        if (profile.firstDeath || player.stats.getValue(Stats.CUSTOM.get(Stats.DEATHS)) != 1) return
        profile.firstDeath = true
        registry.setDirty()
        care(player, "first_death")
    }

    @JvmStatic @SubscribeEvent
    fun tick(event: TickEvent.PlayerTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val player = event.player as? ServerPlayer ?: return
        if ((player.tickCount + player.id) % PROGRESS_INTERVAL != 0) return
        val registry = registry(player) ?: return
        val profile = registry.profiles[player.uuid] ?: return
        if (updateProgress(player, registry, profile)) send(player, profile, registry)
    }

    @JvmStatic
    fun refresh(player: ServerPlayer) = refresh(player, open = false)

    private fun refresh(player: ServerPlayer, open: Boolean, request: String? = null, tryRecovery: Boolean = true) {
        val full = request != null
        val registry = registry(player)
        if (registry == null) {
            val status = unavailable(player)
            if (status.getString("unavailableReason") == "archive_loading") {
                if (request != null) session(player).pendingRefresh = request
                sendSnapshot(player, status, open, full)
                return
            }
            val recovering = tryRecovery && (full || open) && recoverArchive(player, request)
            val result = if (recovering) null else request?.let { actionResult(it, "", false) }
            sendSnapshot(player, unavailable(player), open, full, actionResult = result)
            return
        }
        if ((full || open) && !registry.archiveDurable) registry.commitArchive(player.server)
        val profile = profile(player, registry)
        val greeting = finishLogin(player, registry, profile)
        if (!profile.paused && finishTraining(player, registry, profile, System.currentTimeMillis()) &&
            registry.commitArchive(player.server)) {
            EasterEggServerEvents.dispatch(player, Event.ONBOARDING, "onboarding_completed")
        }
        updateProgress(player, registry, profile)
        val result = request?.let { actionResult(it, "", registry.archiveDurable) }
        send(player, profile, registry, open, full = full, actionResult = result)
        if (greeting != null) care(player, greeting)
    }

    private fun recoverArchive(player: ServerPlayer, request: String?): Boolean {
        if (!connected(player) || !ReplaySaveGuard.allowsMutation()) return false
        val server = player.server
        val playerId = player.uuid
        val connection = player.connection.connection
        val archive = PersonnelRegistry.get(server) ?: return false
        return archive.recover(server, playerId) {
            val current = server.playerList.getPlayer(playerId)
            if (current != null && current.connection.connection === connection) {
                if (PersonnelRegistry.get(server)?.available == true) session(current).archiveState = ArchiveState.RECOVERED
                refresh(current, open = false, request = request, tryRecovery = false)
            }
        }
    }

    @JvmStatic
    fun handle(player: ServerPlayer, action: String, value: String) {
        if (!requestRates.getOrPut(player, ::RequestRate).admit(player.server.tickCount)) return
        if (action == "refresh" || action == "refresh_delta") {
            if (action == "refresh_delta") deltaViews.getOrPut(player.connection.connection, ::PersonnelSnapshotSync)
            refresh(player, open = false, request = action)
            return
        }
        val registry = registry(player)
        if (registry == null) {
            sendSnapshot(player, unavailable(player), open = false, full = false, actionResult = actionResult(action, value, false))
            return
        }
        val profile = profile(player, registry)
        if (PersonnelCareerService.handle(player, registry, profile, action, value) { recipient ->
                updateProgress(recipient, registry, profile)
                send(recipient, profile, registry, actionResult = actionResult(action, value, true))
            }) return
        if (action.startsWith("course_")) {
            val now = System.currentTimeMillis()
            val craftingAvailable = TrainingRuntime.target(player, TrainingRuntime.industrialCraft.id) != null
            val accepted = TrainingCourses.handle(profile, action, value, now, craftingAvailable)
            if (accepted) {
                registry.setDirty()
                if (action == "course_start" || action == "course_assess") {
                    TrainingCourses.activeAttempt(profile)?.let { (course, id) ->
                        PersonnelCareerService.record(player.server, registry, profile, "training_started",
                            PersonnelCareerService.stable(course), "training", id.toString())
                    }
                }
                issueCourseAwards(player, registry, profile, now)
            }
            if (action != "course_observe") {
                send(player, profile, registry, actionResult = actionResult(action, value, accepted))
            } else if (accepted) {
                send(player, profile, registry)
            }
            return
        }
        if (action == "stellar_link") {
            val reason = PersonnelProgress.openStellarLink(player, value) { route ->
                send(player, profile, registry, route = route)
            }
            if (reason != null) send(player, profile, registry, linkError = reason)
            return
        }
        if (action == "observe") {
            record(player, value, false)
            return
        }
        if (action == "demonstrate") {
            val step = TrainingRuntime.steps.firstOrNull { it.id == value } ?: return
            if (profile.phase == OnboardingPhase.TRAINING_IN_PROGRESS && !profile.paused &&
                !profile.training.contains(step.id)) {
                profile.training.putString(step.id, "DEMONSTRATED")
                registry.setDirty()
                send(player, profile, registry)
            }
            return
        }
        val now = System.currentTimeMillis()
        val phaseBefore = profile.phase
        val changed = when (action) {
            "shown" -> !profile.welcomed && profile.phase == OnboardingPhase.WELCOME_PENDING &&
                change { profile.welcomed = true }
            "defer" -> profile.completedAt == 0L && !profile.deferred && change {
                profile.welcomed = true
                profile.deferred = true
            }
            "start" -> profile.advance(OnboardingPhase.IDENTITY_REGISTERED, now) && change {
                profile.welcomed = true
                profile.deferred = false
            }
            "confirm" -> profile.advance(OnboardingPhase.DECLARATION_CONFIRMED, now)
            "issue" -> profile.advance(OnboardingPhase.CREDENTIAL_ISSUED, now)
            "initialize" -> profile.advance(OnboardingPhase.TERMINAL_INITIALIZED, now)
            "train" -> profile.advance(OnboardingPhase.TRAINING_IN_PROGRESS, now)
            "pause" -> profile.phase == OnboardingPhase.TRAINING_IN_PROGRESS && !profile.paused &&
                change { profile.paused = true }
            "resume" -> profile.phase == OnboardingPhase.TRAINING_IN_PROGRESS && profile.paused &&
                change { profile.paused = false }
            "skip" -> skip(profile, value, now, all = false)
            "skip_all" -> skip(profile, "", now, all = true)
            "reset" -> profile.resetTraining(now)
            "alias" -> profile.phase >= OnboardingPhase.IDENTITY_REGISTERED &&
                value.length <= 32 && value.none { it.isISOControl() || it == '§' || Character.getType(it) == Character.FORMAT.toInt() } &&
                value.trim() != profile.alias && change { profile.alias = value.trim() }
            else -> return
        }
        val finishedOnResume = changed && action == "resume" && finishTraining(player, registry, profile, now)
        if (changed) {
            registry.setDirty()
            when (action) {
                "start" -> PersonnelCareerService.record(player.server, registry, profile, "personnel_registered",
                    "identity", "personnel", "identity")
                "train" -> PersonnelCareerService.record(player.server, registry, profile, "training_started",
                    "onboarding", "personnel", "onboarding")
                "skip", "skip_all" -> PersonnelCareerService.record(player.server, registry, profile, "training_skipped",
                    "onboarding", "personnel", "${now}_$action")
            }
            if (!finishedOnResume && phaseBefore != profile.phase && profile.phase == OnboardingPhase.ONBOARDING_COMPLETED) {
                PersonnelCareerService.record(player.server, registry, profile, "onboarding_completed", "onboarding", "personnel", "onboarding",
                    commitHonors = false)
            }
        }
        val reachedPhase = requestedPhases[action]?.let { profile.phase >= it } == true
        val reachedState = when (action) {
            "pause" -> profile.phase == OnboardingPhase.TRAINING_IN_PROGRESS && profile.paused
            "resume" -> profile.phase == OnboardingPhase.TRAINING_IN_PROGRESS && !profile.paused
            "skip" -> value.isNotEmpty() && profile.training.getString(value) == "SKIPPED"
            "skip_all" -> profile.phase == OnboardingPhase.ONBOARDING_COMPLETED
            "reset" -> profile.phase == OnboardingPhase.TRAINING_IN_PROGRESS && !profile.paused && profile.training.isEmpty
            "shown" -> profile.welcomed
            "defer" -> profile.deferred
            else -> false
        }
        val archiveReceipt = action == "issue" || finishedOnResume ||
            ((action == "skip" || action == "skip_all") && profile.phase == OnboardingPhase.ONBOARDING_COMPLETED)
        val accepted = (changed || reachedPhase || reachedState) && (!archiveReceipt || registry.commitArchive(player.server))
        if (accepted && changed && phaseBefore != profile.phase)
            EasterEggServerEvents.dispatch(player, Event.ONBOARDING, profile.phase.name.lowercase(java.util.Locale.ROOT))
        send(player, profile, registry, actionResult = actionResult(action, value, accepted))
    }

    private fun actionResult(action: String, value: String, accepted: Boolean) = CompoundTag().apply {
        putString("action", action)
        putString("value", value)
        putBoolean("accepted", accepted)
    }

    /** Only code attached to a server-side gameplay result may set authoritative=true. */
    @JvmStatic @JvmOverloads
    fun record(player: ServerPlayer, stepId: String, authoritative: Boolean, proof: String = "") {
        val step = TrainingRuntime.definition(stepId)?.takeIf { it.authoritative == authoritative } ?: return
        val registry = registry(player) ?: return
        val profile = registry.profiles[player.uuid] ?: return
        val now = System.currentTimeMillis()
        val enrolled = step in TrainingRuntime.steps &&
            profile.recordTraining(stepId, if (step.authoritative) "PASSED" else "OBSERVED", now)
        val role = if (player.isCreative) "creative" else "direct"
        val course = authoritative && TrainingCourses.record(profile, step, now, proof, role)
        if (!enrolled && !course) return
        registry.setDirty()
        if (authoritative) PersonnelCareerService.record(player.server, registry, profile, "training_step_verified",
            stepId, "training", "$stepId/$now", role = role)
        if (enrolled && stepId == "knowledge_search") PersonnelCareerService.record(player.server, registry, profile,
            "knowledge_viewed", TrainingRuntime.KNOWLEDGE_DOCUMENT, "ukn", "onboarding_search", evidence = "observed")
        if (enrolled && stepId == "knowledge_note") PersonnelCareerService.record(player.server, registry, profile,
            "note_created", "private_note", "ukn", "onboarding_note", evidence = "observed")
        val onboardingFinished = enrolled && finishTraining(player, registry, profile, now)
        issueCourseAwards(player, registry, profile, now)
        if (onboardingFinished && registry.commitArchive(player.server))
            EasterEggServerEvents.dispatch(player, Event.ONBOARDING, "onboarding_completed")
        send(player, profile, registry)
    }

    private fun finishTraining(player: ServerPlayer, registry: PersonnelRegistry, profile: PersonnelProfile, now: Long): Boolean {
        val firstQualification = profile.trainedAt == 0L
        if (!profile.finishTraining(TrainingRuntime.steps, now)) return false
        registry.setDirty()
        PersonnelCareerService.record(player.server, registry, profile,
            "onboarding_completed", "onboarding", "personnel", "onboarding", commitHonors = false)
        if (firstQualification && profile.trainedAt > 0L) {
            profile.trainingCarePending = true
            PersonnelCareerService.record(player.server, registry, profile, "training_completed", "onboarding", "personnel", "onboarding",
                commitHonors = false)
        }
        return true
    }

    private fun issueCourseAwards(player: ServerPlayer, registry: PersonnelRegistry, profile: PersonnelProfile, now: Long) {
        val honorsBefore = profile.honors.size()
        var completion: TrainingCourses.Completion? = null
        val certificatesIssued = TrainingCourses.synchronize(profile, now) { completion = it }
        completion?.let { completed ->
            val event = if (completed.skipped) "training_skipped" else "training_completed"
            PersonnelCareerService.record(player.server, registry, profile, event, PersonnelCareerService.stable(completed.course),
                "training", completed.session.toString(), role = completed.role, evidence = completed.evidence, commitHonors = false)
        }
        for (id in certificatesIssued) {
            val subject = PersonnelCareerService.stable(id)
            val certificates = profile.courses.getCompound("certificates").getCompound(id)
            val newest = certificates.allKeys.mapNotNull(String::toIntOrNull).maxOrNull()?.toString() ?: continue
            val certificate = certificates.getCompound(newest)
            val version = certificate.getInt("courseVersion")
            PersonnelCareerService.record(player.server, registry, profile, "certification_issued", subject, "training", "$subject/$version",
                role = certificate.getString("role").ifEmpty { "direct" }, commitHonors = false)
        }
        if (certificatesIssued.isNotEmpty() || profile.honors.size() > honorsBefore) registry.commitArchive(player.server)
    }

    @JvmStatic
    fun recordFailure(player: ServerPlayer, stepId: String, reason: String) {
        if (!stableId.matches(reason) || TrainingRuntime.steps.none { it.id == stepId && it.authoritative }) return
        val registry = registry(player) ?: return
        val profile = registry.profiles[player.uuid] ?: return
        if (!profile.recordTraining(stepId, "FAILED", System.currentTimeMillis())) return
        val retry = profile.retries.getCompound(stepId)
        retry.putInt("count", (retry.getInt("count") + 1).coerceAtMost(10_000))
        retry.putString("reason", reason)
        retry.putLong("at", System.currentTimeMillis())
        profile.retries.put(stepId, retry)
        registry.setDirty()
        send(player, profile, registry)
        care(player, "training_failure")
    }

    @JvmStatic
    fun recordMilestone(player: ServerPlayer, id: String) {
        if (!stableId.matches(id)) return
        val registry = registry(player) ?: return
        val profile = profile(player, registry)
        if (profile.milestones.getLong(id) > 0L) return
        profile.milestones.putLong(id, System.currentTimeMillis())
        registry.setDirty()
        PersonnelCareerService.record(player.server, registry, profile, "official_milestone", id,
            if (id.startsWith("guixu_")) "guixu" else "starlifter", id, role = if (player.isCreative) "creative" else "direct")
        updateProgress(player, registry, profile)
        issueCourseAwards(player, registry, profile, System.currentTimeMillis())
        send(player, profile, registry)
        if (id == "stellar_complete") care(player, "stellar_complete")
    }

    /** Service entry point for settlements that have already committed in their source machine. */
    @JvmStatic @JvmOverloads
    fun recordContribution(server: MinecraftServer, playerId: UUID, type: String, subject: String, source: String,
                           receipt: String, amount: String, role: String, project: String = "") {
        if (!server.isSameThread || !ReplaySaveGuard.allowsMutation()) return
        val registry = PersonnelRegistry.get(server) ?: return
        if (!registry.available) return
        val player = server.playerList.getPlayer(playerId)
        if (player is FakePlayer || (role in setOf("direct", "creative") && player?.isSpectator == true)) return
        val profile = registry.profiles[playerId] ?: return
        val recorded = PersonnelCareerService.record(server, registry, profile, type, subject, source, receipt, role, amount, project = project)
        if (player != null) {
            val course = acceptTrainingContribution(player, registry, profile, type, subject, source, role, project,
                if (recorded) receipt else "")
            if (recorded || course) send(player, profile, registry)
        }
    }

    /** A real repeat operation can satisfy an active exam after the flagship milestone has been recorded. */
    @JvmStatic
    fun recordTrainingContribution(player: ServerPlayer, type: String, subject: String, source: String, role: String, project: String) {
        val registry = registry(player) ?: return
        val profile = registry.profiles[player.uuid] ?: return
        if (acceptTrainingContribution(player, registry, profile, type, subject, source, role, project)) send(player, profile, registry)
    }

    private fun acceptTrainingContribution(player: ServerPlayer, registry: PersonnelRegistry, profile: PersonnelProfile,
                                           type: String, subject: String, source: String, role: String, project: String,
                                           committedReceipt: String = ""): Boolean {
        val now = System.currentTimeMillis()
        if (!TrainingCourses.recordContribution(profile, type, subject, source, role, project, now, committedReceipt)) return false
        registry.setDirty()
        issueCourseAwards(player, registry, profile, now)
        return true
    }

    private fun profile(player: ServerPlayer, registry: PersonnelRegistry): PersonnelProfile {
        val session = session(player)
        registry.profiles[player.uuid]?.let {
            if (session.archiveState == null) session.archiveState = ArchiveState.LOADED
            return it
        }
        val progress = PersonnelProgress.inspect(player)
        val legacy = progress.hasLegacyEvidence || player.stats.getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) > 0
        val kind = when {
            legacy -> "migration"
            player.server.isDedicatedServer -> "server"
            player.server.isSingleplayerOwner(player.gameProfile) && newWorlds[player.server] == true &&
                registry.profiles.isEmpty() -> "new_world"
            else -> "existing_world"
        }
        val now = System.currentTimeMillis()
        val profile = PersonnelProfile(player.uuid, player.gameProfile.name, now, kind, legacy)
        session.archiveState = ArchiveState.CREATED
        profile.history.putLong(OnboardingPhase.WELCOME_PENDING.name, now)
        registry.profiles[player.uuid] = profile
        registry.setDirty()
        PersonnelCareerService.migrate(player.server, registry, profile, progress, newProfile = true)
        return profile
    }

    private fun updateProgress(player: ServerPlayer, registry: PersonnelRegistry, profile: PersonnelProfile): Boolean {
        val progress = PersonnelProgress.inspect(player, profile.milestones.allKeys)
        val previous = progressViews.put(player, progress)
        PersonnelCareerService.migrate(player.server, registry, profile, progress)
        var changed = false
        if (profile.name != player.gameProfile.name) {
            profile.name = player.gameProfile.name
            changed = true
        }
        if (profile.rank != progress.rank || profile.department != progress.department) {
            val promoted = PersonnelProgress.ranks.indexOf(progress.rank) > PersonnelProgress.ranks.indexOf(profile.rank)
            profile.rank = progress.rank
            profile.department = progress.department
            if (promoted && previous != null) {
                while (profile.promotions.size >= 48) profile.promotions.removeAt(0)
                profile.promotions.add(CompoundTag().apply {
                    putString("rank", progress.rank)
                    putLong("at", System.currentTimeMillis())
                })
            }
            if (previous != null) PersonnelCareerService.record(player.server, registry, profile, "rank_changed", progress.rank,
                "personnel", "${player.server.overworld().gameTime}/${progress.rank}/${progress.department}")
            changed = true
        }
        if (profile.qualifications != progress.qualifications) {
            profile.qualifications.clear()
            profile.qualifications.addAll(progress.qualifications)
            issueCourseAwards(player, registry, profile, System.currentTimeMillis())
            if (previous != null && "guixu_engineering" in progress.qualifications) {
                PersonnelCareerService.record(player.server, registry, profile, "official_milestone", "guixu_engineering", "guixu",
                    "guixu_engineering", role = if (player.isCreative) "creative" else "direct")
            }
            changed = true
        }
        for (id in progress.milestones) {
            if (profile.milestones.contains(id)) continue
            // Historical sources may have no wall-clock timestamp. Zero preserves that distinction.
            profile.milestones.putLong(id, 0L)
            changed = true
        }
        if (previous != null && "stellar_legacy" in progress.honors && "stellar_legacy" !in previous.honors) {
            changed = PersonnelCareerService.record(player.server, registry, profile, "official_milestone", "stellar_legacy",
                "starlifter", "stellar_legacy", role = if (player.isCreative) "creative" else "direct") || changed
        }
        if (changed) registry.setDirty()
        return changed || previous != progress
    }

    private fun skip(profile: PersonnelProfile, stepId: String, now: Long, all: Boolean): Boolean {
        if (profile.phase != OnboardingPhase.TRAINING_IN_PROGRESS) return false
        val pending = TrainingRuntime.steps.filter { !profile.isResolved(it.id) }
        val selected = when {
            all -> pending
            stepId.isEmpty() -> pending.take(1)
            else -> pending.filter { it.id == stepId }
        }
        if (selected.isEmpty()) return false
        selected.forEach { profile.skipTraining(it.id, now) }
        profile.finishTraining(TrainingRuntime.steps, now)
        return true
    }

    private fun send(player: ServerPlayer, profile: PersonnelProfile, registry: PersonnelRegistry,
                     open: Boolean = false, route: CompoundTag? = null, linkError: String? = null,
                     full: Boolean = false, actionResult: CompoundTag? = null) {
        if (!PersonnelNetwork.supported(player.connection.connection)) return
        val progress = progressViews[player]
        val snapshot = profile.snapshot(registry.worldId)
        snapshot.putBoolean("identityVerified", true)
        snapshot.putUUID("accountId", profile.playerId)
        snapshot.putString("archiveState", (session(player).archiveState ?: ArchiveState.LOADED).key)
        snapshot.putInt("profileVersion", PersonnelRegistry.SCHEMA)
        val craftingStep = TrainingRuntime.industrialCraft.id
        val craftingTarget = TrainingRuntime.target(player, craftingStep).orEmpty()
        snapshot.put("targets", CompoundTag().apply {
            for (step in TrainingRuntime.steps) TrainingRuntime.target(player, step.id)?.let { putString(step.id, it) }
            if (craftingTarget.isNotEmpty()) putString(craftingStep, craftingTarget)
        })
        snapshot.putString("trainingTarget", craftingTarget)
        snapshot.put("courses", TrainingCourses.snapshot(profile, craftingTarget.isNotEmpty()))
        PersonnelCareerService.snapshot(profile, registry, snapshot)
        if (progress != null) {
            snapshot.put("honors", net.minecraft.nbt.ListTag().apply {
                progress.honors.sorted().forEach { add(net.minecraft.nbt.StringTag.valueOf(it)) }
            })
            progress.stellarSite?.let {
                snapshot.putString("stellarDimension", it.dimension().location().toString())
                snapshot.putLong("stellarPosition", it.pos().asLong())
            }
        }
        sendSnapshot(player, snapshot, open, full, route, linkError, actionResult)
        if (registry.archiveDurable && profile.trainingCarePending) {
            profile.trainingCarePending = false
            care(player, "training_complete")
        }
    }

    private fun sendSnapshot(player: ServerPlayer, snapshot: CompoundTag, open: Boolean, full: Boolean,
                             route: CompoundTag? = null, linkError: String? = null, actionResult: CompoundTag? = null) {
        val delta = deltaViews[player.connection.connection]
        val needsPacket = open || route != null || linkError != null || actionResult != null
        val payload = if (delta == null) snapshot else delta.encode(snapshot, full, needsPacket) ?: return
        if (route != null) payload.put("stellarLink", route)
        if (linkError != null) payload.putString("linkError", linkError)
        if (actionResult != null) payload.put("actionResult", actionResult)
        PersonnelNetwork.sync(player, payload, open)
    }

    private fun unavailable(player: ServerPlayer) = CompoundTag().apply {
        putBoolean("unavailable", true)
        putString("unavailableReason", when {
            !connected(player) -> "identity_unavailable"
            !ReplaySaveGuard.allowsMutation() -> "replay_read_only"
            else -> {
                val archive = PersonnelRegistry.get(player.server)
                when {
                    archive == null -> "archive_loading"
                    archive.recovering -> "archive_recovering"
                    else -> "archive_unreadable"
                }
            }
        })
    }

    private fun connected(player: ServerPlayer): Boolean {
        val server = player.server
        return server.isSameThread && player !is FakePlayer && server.playerList.getPlayer(player.uuid) === player
    }

    private fun registry(player: ServerPlayer): PersonnelRegistry? {
        if (!connected(player) || !ReplaySaveGuard.allowsMutation()) return null
        return PersonnelRegistry.get(player.server)?.takeIf { it.available }
    }

    private fun session(player: ServerPlayer) = sessions.getOrPut(player.connection.connection, ::Session)

    private fun care(player: ServerPlayer, event: String) = CultureEvents.emit(player, "employee_care", "personnel_$event")

    private inline fun change(update: () -> Unit): Boolean {
        update()
        return true
    }

    private fun text(key: String) = Component.translatable("gt_shanhai.personnel.$key")

    private enum class ArchiveState(val key: String) {
        CREATED("created"), LOADED("loaded"), RECOVERED("recovered")
    }

    private class Session {
        var loginPending = false
        var pendingRefresh: String? = null
        var archiveState: ArchiveState? = null
    }

    private class RequestRate {
        private var began = 0
        private var count = 0

        fun admit(tick: Int): Boolean {
            if (tick - began >= 20) {
                began = tick
                count = 0
            }
            if (count >= 12) return false
            count++
            return true
        }
    }
}
