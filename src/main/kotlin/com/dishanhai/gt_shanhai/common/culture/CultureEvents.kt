package com.dishanhai.gt_shanhai.common.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Event
import com.dishanhai.gt_shanhai.common.easteregg.EasterEggServerEvents
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard
import com.google.common.util.concurrent.RateLimiter
import com.mojang.logging.LogUtils
import net.minecraft.core.BlockPos
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.common.util.FakePlayer
import net.minecraftforge.event.AddReloadListenerEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import java.time.LocalDate
import java.time.MonthDay
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom

internal class CultureContext(
    val player: UUID, val dimension: ResourceLocation, val device: CultureHistory.Device?,
    val tick: Long, private val dayTime: Long, val interactions: Long,
    val history: CultureHistory, private val attributes: Map<String, *>, private val weather: String = "clear"
) {
    val date: MonthDay by lazy(LazyThreadSafetyMode.NONE) { MonthDay.from(LocalDate.now()) }

    fun attribute(key: String): Any? = when (key) {
        "world_day" -> Math.floorDiv(dayTime, 24_000L)
        "day_time" -> Math.floorMod(dayTime, 24_000L)
        "weather" -> weather
        else -> attributes[key]
    }
}

/** Server-side hook for verified gameplay events. Call after the gameplay outcome is known. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
object CultureEvents {
    private const val LEGACY_TRIGGER = "stellar_legacy"
    private val LOGGER = LogUtils.getLogger()
    private val LOG_FAILURES = RateLimiter.create(0.5)

    @JvmStatic
    @SubscribeEvent
    fun registerReload(event: AddReloadListenerEvent) {
        event.addListener(CultureReload())
    }

    @JvmStatic
    @SubscribeEvent
    fun onLogin(event: PlayerEvent.PlayerLoggedInEvent) {
        val player = event.entity as? ServerPlayer ?: return
        synchronize(player)
    }

    @JvmStatic
    fun emit(player: ServerPlayer, type: String, target: String) = emit(player, type, target, null, emptyMap<String, Any>())

    @JvmStatic
    fun emit(player: ServerPlayer, type: String, target: String, device: BlockPos?, attributes: Map<String, *>) {
        val server = player.server ?: return
        if (!server.isSameThread) {
            val immutableDevice = device?.immutable()
            val immutableAttributes = attributes.toMap()
            server.execute { emit(player, type, target, immutableDevice, immutableAttributes) }
            return
        }
        isolate(type, target) {
            if (!enabled(type) || !ReplaySaveGuard.allowsMutation() || !CultureReload.isKey(target) ||
                player is FakePlayer || player.isSpectator ||
                server.playerList.getPlayer(player.uuid) !== player) return@isolate
            val event = when (type) {
                "stellar_research" -> Event.RESEARCH
                "stellar_machine", "stellar_capture", "guixu_operation" -> Event.MACHINE
                "stellar_certification" -> Event.CERTIFICATION
                "stellar_environment" -> Event.ENVIRONMENT
                else -> null
            }
            event?.let { EasterEggServerEvents.dispatch(player, it, target, attributes = attributes) }
            val pools = CultureReload.current.candidates(type, target)
            if (pools.isEmpty()) return@isolate
            val level = player.serverLevel()
            val profiler = level.profiler
            profiler.push("gt_shanhai.culture")
            try {
                val history = CultureHistory.get(server)
                val tick = server.overworld().gameTime
                val count = history.admit(player.uuid, signal(type, target), tick, CultureServerConfig.MINIMUM_INTERVAL_TICKS.get())
                    ?: return@isolate
                val context = context(player, device, attributes, history, count)
                if (type == "guixu_operation") GuixuMemorial.kind(target)?.let { kind ->
                    history.recordMemorial(player.uuid, GuixuMemorial.Row(kind, tick, context.device,
                        creative = kind.direct && player.isCreative))
                }
                val random = ThreadLocalRandom.current()
                val multiplier = CultureServerConfig.PROBABILITY_MULTIPLIER.get()
                for (pool in pools) isolate(type, target) dispatch@{
                    profiler.push("conditions_and_selection")
                    val selected = try {
                        CultureSelection.choose(pool, context, multiplier, random::nextDouble)
                    } finally {
                        profiler.pop()
                    } ?: return@dispatch
                    val receipt = history.complete(selected, player.uuid, context.device, context.tick) ?: return@dispatch
                    CultureNetwork.publish(player, selected.notice(receipt.stamp), receipt.awards.archives, receipt.awards.achievements)
                }
            } finally {
                profiler.pop()
            }
        }
    }

    @JvmStatic
    fun emitNearby(level: ServerLevel, device: BlockPos, radius: Double, type: String, target: String, attributes: Map<String, *>) {
        if (!radius.isFinite() || radius <= 0) return
        if (!level.server.isSameThread) {
            val position = device.immutable()
            val data = attributes.toMap()
            level.server.execute { emitNearby(level, position, radius, type, target, data) }
            return
        }
        isolate(type, target) {
            if (!enabled(type) || !ReplaySaveGuard.allowsMutation() ||
                CultureReload.current.candidates(type, target).isEmpty()) return@isolate
            val profiler = level.profiler
            profiler.push("gt_shanhai.culture.nearest_player")
            val player = try {
                level.getNearestPlayer(device.x + 0.5, device.y + 0.5, device.z + 0.5, radius) {
                    it is ServerPlayer && it.isAlive && !it.isSpectator && it !is FakePlayer
                } as? ServerPlayer
            } finally {
                profiler.pop()
            }
            if (player != null) emit(player, type, target, device, attributes)
        }
    }

    /** Reconcile culture collections from the game's already committed, one-time technology sharing receipt. */
    @JvmStatic
    fun restoreStellarLegacy(player: ServerPlayer, target: String, dimension: ResourceLocation, claimedAt: Long,
                             attributes: Map<String, *>) = isolate(LEGACY_TRIGGER, target) {
        val server = player.server ?: return@isolate
        if (!server.isSameThread || player is FakePlayer || !ReplaySaveGuard.allowsMutation() ||
            !enabled(LEGACY_TRIGGER) || server.playerList.getPlayer(player.uuid) !== player) return@isolate
        val history = CultureHistory.get(server)
        if (restoreStellarLegacy(CultureReload.current, history, player.uuid, target, dimension, claimedAt, attributes)) {
            synchronize(player)
        }
    }

    internal fun restoreStellarLegacy(registry: CultureRegistry, history: CultureHistory, player: UUID,
                                      target: String, dimension: ResourceLocation, claimedAt: Long,
                                      attributes: Map<String, *>): Boolean {
        if (!history.writable || claimedAt < 0 || (target != "villager" && target != "fumo")) return false
        val receipt = CultureContext(player, dimension, null, claimedAt, 0, 0, history, attributes)
        var changed = false
        for (pool in registry.candidates(LEGACY_TRIGGER, target)) {
            if (pool.tiers.any { tier -> tier.any { history.stamp(CultureScope.PLAYER, player, null, it.id) != null } }) continue
            val entry = CultureSelection.fromStellarReceipt(pool, receipt, attributes.keys) ?: continue
            if (history.complete(entry, player, null, claimedAt) != null) changed = true
        }
        return changed
    }

    @JvmStatic
    fun synchronize(player: ServerPlayer) = isolate("sync", "history") {
        if (!CultureNetwork.supported(player.connection.connection)) return@isolate
        val server = player.server ?: return@isolate
        val history = CultureHistory.get(server)
        val registry = CultureReload.current
        if (server.isSameThread && player !is FakePlayer && server.playerList.getPlayer(player.uuid) === player &&
            CultureServerConfig.ENABLED.get() && ReplaySaveGuard.allowsMutation()) {
            restoreWorldviewTransmissions(registry, history, player.uuid)
        }
        val definitions = registry.byId
        val discoveries = history.discoveries(player.uuid).entries
            .sortedByDescending { it.value.last }
            .asSequence()
            .mapNotNull { (id, stamp) -> definitions[id]?.notice(stamp) }
            .take(CultureNetwork.HISTORY_LIMIT)
            .toList()
        val awards = history.awards(player.uuid)
        CultureNetwork.snapshot(player, discoveries, awards.archives, awards.achievements)
    }

    /** Reuse recorded server events when connecting with a save that predates historical transmissions. */
    internal fun restoreWorldviewTransmissions(registry: CultureRegistry, history: CultureHistory, player: UUID) {
        if (!history.writable) return
        for (entry in registry.worldviewTransmissions) {
            val target = requireNotNull(entry.target)
            val recorded = history.signalStamp(player, signal(entry.trigger, target)) ?: continue
            if (!history.hasArchive(player, entry.archives.single())) {
                history.complete(entry, player, null, recorded.first)
            }
        }
    }

    /** A settled operation can belong to an employee who is away from the machine or offline. */
    @JvmStatic
    fun recordWorldviewReceipt(server: MinecraftServer, player: UUID, type: String, target: String) = isolate(type, target) {
        if (!server.isSameThread || !enabled(type) || !ReplaySaveGuard.allowsMutation()) return@isolate
        val history = CultureHistory.get(server)
        if (completeWorldviewReceipt(CultureReload.current, history, player, type, target, server.overworld().gameTime)) {
            server.playerList.getPlayer(player)?.let(::synchronize)
        }
    }

    internal fun completeWorldviewReceipt(registry: CultureRegistry, history: CultureHistory, player: UUID,
                                          type: String, target: String, tick: Long): Boolean {
        var changed = false
        for (entry in registry.worldviewTransmissions) {
            if (entry.trigger == type && entry.target == target &&
                history.complete(entry, player, null, tick) != null) changed = true
        }
        return changed
    }

    @JvmStatic
    fun hasArchive(player: ServerPlayer, archive: ResourceLocation): Boolean =
        player.server?.takeIf { it.isSameThread }?.let { CultureHistory.get(it).hasArchive(player.uuid, archive) } ?: false

    @JvmStatic
    fun hasAchievement(player: ServerPlayer, achievement: ResourceLocation): Boolean =
        player.server?.takeIf { it.isSameThread }?.let { CultureHistory.get(it).hasAchievement(player.uuid, achievement) } ?: false

    internal fun context(player: ServerPlayer, device: BlockPos?, attributes: Map<String, *>,
                         history: CultureHistory, interactions: Long): CultureContext {
        val level = player.serverLevel()
        val dimension = level.dimension().location()
        val weather = when {
            level.isThundering -> "thunder"
            level.isRaining -> "rain"
            else -> "clear"
        }
        return CultureContext(player.uuid, dimension, device?.let { CultureHistory.Device(dimension, it.asLong()) },
            level.server.overworld().gameTime, level.dayTime, interactions, history, attributes, weather)
    }

    internal fun signal(type: String, target: String) = "$type|$target"

    internal fun enabled(type: String): Boolean = CultureServerConfig.ENABLED.get() && when (type) {
        "entity_interaction", LEGACY_TRIGGER -> CultureServerConfig.ENTITY_EVENTS.get()
        "employee_care" -> CultureServerConfig.EMPLOYEE_CARE.get()
        "terminal_interaction" -> CultureServerConfig.HIDDEN_INTERACTIONS.get()
        else -> true
    }

    private inline fun isolate(type: String, target: String, work: () -> Unit) {
        try {
            work()
        } catch (failure: RuntimeException) {
            if (LOG_FAILURES.tryAcquire()) LOGGER.error("Culture event {}/{} failed", type, target, failure)
        }
    }
}

internal object CultureSelection {
    private val LIVE_ATTRIBUTES = setOf("world_day", "day_time", "weather")

    fun chance(entry: CultureEntry, multiplier: Double): Double =
        if (entry.probability == 1.0) 1.0 else (entry.probability * multiplier).coerceAtMost(1.0)

    fun exclusions(entry: CultureEntry, context: CultureContext): List<String> = buildList {
        if (entry.scope == CultureScope.DEVICE && context.device == null) add("device_required")
        val stamp = context.history.stamp(entry.scope, context.player, context.device, entry.id)
        if (stamp != null) {
            if (entry.once) add("already_discovered")
            if (context.tick < stamp.until || context.tick - stamp.last < entry.cooldown) add("event_cooldown")
        }
        if (entry.group != null && context.history.groupUntil(context.player, entry.group) > context.tick) add("group_cooldown")
        entry.conditions.filterNot { it.matches(context) }.mapTo(this) { it.diagnostic }
    }

    fun choose(pool: CultureRegistry.Pool, context: CultureContext, multiplier: Double, roll: () -> Double): CultureEntry? {
        for (tier in pool.tiers) {
            if (tier.size == 1) {
                val entry = tier[0]
                val probability = chance(entry, multiplier)
                if (probability > 0 && eligible(entry, context) && roll() < probability) return entry
                continue
            }
            val eligible = tier.filter { chance(it, multiplier) > 0 && eligible(it, context) }
            if (eligible.isEmpty()) continue
            val selected = weighted(eligible, roll)
            if (roll() < chance(selected, multiplier)) return selected
        }
        return null
    }

    fun fromStellarReceipt(pool: CultureRegistry.Pool, receipt: CultureContext, attributes: Set<String>): CultureEntry? {
        fun known(condition: CultureCondition) = condition is CultureCondition.Dimension ||
            condition is CultureCondition.Attribute && condition.key in attributes &&
            condition.key !in LIVE_ATTRIBUTES
        for (tier in pool.tiers) {
            val possible = tier.filter { entry ->
                entry.probability > 0 && entry.conditions.none { known(it) && !it.matches(receipt) }
            }
            if (possible.isEmpty()) continue
            // A possible competing or stochastic result blocks inference in this entire pool.
            val only = possible.singleOrNull() ?: return null
            return only.takeIf { entry ->
                entry.probability == 1.0 && entry.once && entry.scope == CultureScope.PLAYER && entry.group == null &&
                    (entry.archives.isNotEmpty() || entry.achievements.isNotEmpty()) && entry.conditions.all(::known)
            }
        }
        return null
    }

    private fun eligible(entry: CultureEntry, context: CultureContext): Boolean {
        if (entry.scope == CultureScope.DEVICE && context.device == null) return false
        if (entry.group != null && context.history.groupUntil(context.player, entry.group) > context.tick) return false
        val stamp = context.history.stamp(entry.scope, context.player, context.device, entry.id)
        if (stamp != null && (entry.once || context.tick < stamp.until || context.tick - stamp.last < entry.cooldown)) return false
        return entry.conditions.all { it.matches(context) }
    }

    private fun weighted(entries: List<CultureEntry>, roll: () -> Double): CultureEntry {
        if (entries.size == 1) return entries[0]
        var point = roll() * entries.sumOf { it.weight }
        for (entry in entries) {
            point -= entry.weight
            if (point < 0) return entry
        }
        return entries.last()
    }
}
