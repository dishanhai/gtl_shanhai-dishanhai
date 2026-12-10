package com.dishanhai.gt_shanhai.common.easteregg

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.*
import com.dishanhai.gt_shanhai.common.culture.CultureNetwork
import com.dishanhai.gt_shanhai.common.culture.CultureNotice
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.level.saveddata.SavedData
import net.minecraftforge.common.util.FakePlayer
import net.minecraftforge.event.TickEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.entity.player.PlayerInteractEvent
import net.minecraftforge.event.server.ServerStoppedEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.registries.ForgeRegistries
import java.util.HexFormat
import java.util.IdentityHashMap

/** Receives observations chosen by the logical server. There is no network trigger or reward opcode. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
internal object EasterEggServerEvents {
    private class PlayerState {
        val dispatcher = EasterEggEventDispatcher()
        val session = EasterEggSession()
    }

    private val players = IdentityHashMap<ServerPlayer, PlayerState>()
    private val hex = HexFormat.of()

    fun dispatch(player: ServerPlayer, event: Event, target: String, number: Long = 0, attributes: Map<String, *> = emptyMap<String, Any>()) {
        val data = EasterEggManager.snapshot ?: return
        if (data.index()[event]?.none(Entry::server) != false || !eligible(player)) return
        val now = player.server.overworld().gameTime * 50
        val state = players.getOrPut(player, ::PlayerState)
        val id = EasterEggManager.parameter(target)
        val context = if (attributes.isEmpty()) mapOf("dimension" to player.level().dimension().location().toString())
            else attributes + ("dimension" to player.level().dimension().location().toString())
        val store = PlayerStore(player)
        fire(player, state, store, event, id, number, now, context)
    }

    private fun fire(player: ServerPlayer, state: PlayerState, store: PlayerStore, event: Event, target: Long,
                     number: Long, now: Long, context: Map<String, *>) {
        val data = EasterEggManager.snapshot ?: return
        val rule = state.dispatcher.dispatch(data, event, target, number, now, state.session, store, server = true,
            attributes = context) { store.writable(it.scope()) } ?: return
        val level = player.level()
        EasterEggActionExecutor.execute(rule, now, state.session, valid = {
            EasterEggManager.snapshot === data && eligible(player) && (rule.scope() != Scope.WORLD || player.level() === level)
        }, complete = { elapsed ->
            if (state.dispatcher.commit(rule, now + elapsed, state.session, store) && data.index().containsKey(Event.DISCOVERY)) {
                state.session.discovery { fire(player, state, store, Event.DISCOVERY, rule.id(), 0, now + elapsed, context) }
            }
        }) { action, _ ->
            val text = "eecc." + hex.toHexDigits(action.value())
            val id = ResourceLocation(GTDishanhaiMod.MOD_ID, "culture/eecc/" + hex.toHexDigits(rule.id()))
            val tick = player.server.overworld().gameTime
            CultureNetwork.publish(player, CultureNotice(id, "terminal_observation", "", "daily", 0,
                "terminal_notification", "gt_shanhai.culture.ui.notification", text, "", "", "", 110,
                true, 1, tick, tick, false), emptySet(), emptySet())
            true
        }
    }

    private fun eligible(player: ServerPlayer) = player.server.isSameThread && player !is FakePlayer &&
        !player.isSpectator && player.server.playerList.getPlayer(player.uuid) === player && ReplaySaveGuard.allowsMutation()

    @JvmStatic @SubscribeEvent
    fun login(event: PlayerEvent.PlayerLoggedInEvent) {
        val player = event.entity as? ServerPlayer ?: return
        dispatch(player, Event.PLAYER_JOIN, "")
        dispatch(player, Event.ENVIRONMENT, player.level().dimension().location().toString())
    }

    @JvmStatic @SubscribeEvent
    fun logout(event: PlayerEvent.PlayerLoggedOutEvent) {
        (event.entity as? ServerPlayer)?.let(players::remove)
    }

    @JvmStatic @SubscribeEvent
    fun cloned(event: PlayerEvent.Clone) {
        // Respawn/End return replaces the player without a logout. Do not transfer old entity callbacks.
        (event.original as? ServerPlayer)?.let(players::remove)
    }

    @JvmStatic @SubscribeEvent
    fun stopped(event: ServerStoppedEvent) {
        players.keys.removeIf { it.server === event.server }
    }

    @JvmStatic @SubscribeEvent
    fun dimension(event: PlayerEvent.PlayerChangedDimensionEvent) {
        (event.entity as? ServerPlayer)?.let { dispatch(it, Event.ENVIRONMENT, event.to.location().toString()) }
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST)
    fun item(event: PlayerInteractEvent.RightClickItem) {
        val player = event.entity as? ServerPlayer ?: return
        dispatch(player, Event.ITEM, ForgeRegistries.ITEMS.getKey(event.itemStack.item).toString())
    }

    @JvmStatic @SubscribeEvent
    fun tick(event: TickEvent.ServerTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val server = event.server
        val tick = server.overworld().gameTime
        for (state in players.values) state.session.tick(tick * 50)
        val index = EasterEggManager.snapshot?.index() ?: return
        val time = index.containsKey(Event.GAME_TIME)
        val entities = tick % 20 == 0L && index.containsKey(Event.ENTITY)
        if (!time && !entities) return
        for (player in server.playerList.players) {
            if (!eligible(player)) continue
            if (time) dispatch(player, Event.GAME_TIME, "", Math.floorMod(player.level().dayTime, 24_000L))
            if (!entities) continue
            val nearby = player.level().getEntitiesOfClass(LivingEntity::class.java, player.boundingBox.inflate(6.0)) {
                it !== player && it.isAlive && player.distanceToSqr(it) <= 36.0
            }
            for (entity in nearby.asSequence().take(32)) {
                dispatch(player, Event.ENTITY, ForgeRegistries.ENTITY_TYPES.getKey(entity.type).toString(),
                    attributes = mapOf("distance" to player.distanceTo(entity).toInt()))
            }
        }
    }

    private class PlayerStore(private val player: ServerPlayer) : EasterEggDiscoveryStore {
        private fun level(scope: Scope): ServerLevel =
            if (scope == Scope.WORLD) player.serverLevel() else player.server.overworld()

        private fun key(scope: Scope, id: Long): String =
            (if (scope == Scope.PLAYER) player.uuid.toString() else scope.code().toString()) + "/" + hex.toHexDigits(id)

        private fun store(scope: Scope) = level(scope).dataStorage
            .computeIfAbsent(::Records, { Records(CompoundTag()) }, "gt_shanhai_eecc")

        fun writable(scope: Scope) = scope == Scope.SESSION || store(scope).writable
        override fun count(scope: Scope, id: Long) = store(scope).count(key(scope, id))
        override fun record(scope: Scope, id: Long, count: Int) = store(scope).record(key(scope, id), count)
        override fun until(scope: Scope, id: Long): Long =
            if (scope == Scope.SESSION) Long.MIN_VALUE else store(scope).until(key(scope, id))
        override fun coolDown(scope: Scope, id: Long, until: Long) {
            if (scope != Scope.SESSION) store(scope).coolDown(key(scope, id), until)
        }
    }

    internal class Records(tag: CompoundTag) : SavedData() {
        val writable = tag.isEmpty || tag.getInt("version") == 1
        private val counts = tag.getCompound("discoveries").copy()
        private val cooldowns = tag.getCompound("cooldowns").copy()
        fun until(key: String) = cooldowns.getLong(key)

        fun coolDown(key: String, until: Long) {
            if (!writable) return
            cooldowns.putLong(key, until)
            setDirty()
        }

        fun count(key: String) = counts.getInt(key).coerceAtLeast(0)

        fun record(key: String, count: Int) {
            if (!writable) return
            counts.putInt(key, count)
            setDirty()
        }

        override fun save(tag: CompoundTag): CompoundTag = tag.apply {
            putInt("version", 1)
            put("discoveries", counts.copy())
            put("cooldowns", cooldowns.copy())
        }
    }
}
