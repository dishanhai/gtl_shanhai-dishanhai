package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.common.item.StarfallItems
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Action
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import com.dishanhai.gt_shanhai.common.time.ShanhaiWorldClock
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard
import com.dishanhai.gt_shanhai.network.StarfallNetwork
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity
import com.gregtechceu.gtceu.api.machine.MetaMachine
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceKey
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.ItemStack
import net.minecraftforge.common.util.FakePlayer
import net.minecraftforge.event.TickEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.server.ServerStoppedEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import java.util.IdentityHashMap
import java.util.concurrent.ThreadLocalRandom

/** Single-threaded server authority for the console, remote star chart and flight clock. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
object StarfallRuntime {
    private val sessions = IdentityHashMap<ServerPlayer, Session>()
    private fun live() = ShanhaiWorldClock.SERVER.isLive && ReplaySaveGuard.allowsMutation()
    private fun site(level: ServerLevel, pos: BlockPos) = StarfallSite(level.dimension().location(), pos.asLong())

    /** Never create a block entity or request a chunk to find a link. */
    private fun machine(level: ServerLevel, pos: BlockPos): MetaMachine? {
        val chunk = level.chunkSource.getChunkNow(pos.x shr 4, pos.z shr 4) ?: return null
        val be = chunk.blockEntities[pos] as? IMachineBlockEntity ?: return null
        val machine = be.metaMachine ?: return null
        if (machine.isInValid || machine.holder !== be || machine.level !== level || machine.pos != pos ||
            !chunk.getBlockState(pos).`is`(machine.definition.block)) return null
        return machine
    }

    @JvmStatic
    fun occupied(spear: StarfallSpearMachine): Boolean {
        val level = spear.level as? ServerLevel ?: return true
        if (!live() || !level.server.isSameThread) return true
        return StarfallData.get(level.server).active.containsKey(site(level, spear.pos))
    }

    private fun show(s: StarfallStation, spear: StarfallSpearMachine?) {
        if (spear == null || !spear.permits(s.campaign.owner)) return
        val playing = s.phase == Phase.PULSE || s.phase == Phase.TRANSIT
        val plan = s.plan?.takeIf { s.phase != Phase.COOLING }
        spear.show(s.spectrum, plan?.targets()?.size ?: 0, s.charged,
            plan?.ticks() ?: 1, if (playing) s.pulse else -1)
    }

    private fun lookup(server: MinecraftServer, s: StarfallStation): StarfallSpearMachine? {
        val level = server.getLevel(ResourceKey.create(Registries.DIMENSION, s.site.dimension)) ?: return null
        return machine(level, BlockPos.of(s.site.position)) as? StarfallSpearMachine
    }

    private fun link(console: StarfallConsoleMachine, s: StarfallStation): StarfallSpearMachine? {
        val level = console.level as? ServerLevel ?: return null
        val spear = machine(level, console.spearPos()) as? StarfallSpearMachine ?: return null
        return spear.takeIf { it.frontFacing == console.frontFacing && it.permits(s.campaign.owner) }
    }

    // A console straddling a claim boundary must not auto-draw from inaccessible hatches.
    private fun authorized(owner: ServerPlayer?, level: ServerLevel, console: StarfallConsoleMachine): Boolean {
        if (owner == null || owner is FakePlayer || !owner.isAlive || owner.isSpectator ||
            owner.hasDisconnected() || owner.uuid != console.operatorId()) return false
        fun canEdit(pos: BlockPos) = level.worldBorder.isWithinBounds(pos) &&
            level.chunkSource.getChunkNow(pos.x shr 4, pos.z shr 4) != null &&
            MachineEditAccess.allowed(owner, level, pos)
        return canEdit(console.pos) && canEdit(console.spearPos()) && console.partPositions.all(::canEdit)
    }

    private fun status(console: StarfallConsoleMachine, spear: StarfallSpearMachine?, deep: Boolean): Notice = when {
        !console.isFormed || console.isInValid -> Notice.CONSOLE
        spear == null || !spear.available(deep) -> Notice.SPEAR
        spear.demonstrating() -> Notice.DEMO
        deep && console.supply(0, 0, 0, 0, 0, true) != 0 -> Notice.CONSOLE
        else -> Notice.NONE
    }

    private fun pay(console: StarfallConsoleMachine, p: Plan?, simulate: Boolean): Notice =
        when (console.supply(p?.matter() ?: 0, p?.spacetime() ?: 0, p?.plasma() ?: 0,
            StarfallView.EU, StarfallView.CWU.toLong(), simulate)) {
            StarfallSupply.OK -> Notice.NONE
            StarfallSupply.STRUCTURE -> Notice.CONSOLE
            StarfallSupply.DARK_MATTER -> Notice.MATTER
            StarfallSupply.SPACETIME -> Notice.SPACETIME
            StarfallSupply.PLASMA -> Notice.PLASMA
            StarfallSupply.ENERGY -> Notice.POWER
            StarfallSupply.COMPUTATION -> Notice.COMPUTE
            else -> Notice.SUPPLY
        }

    /** GT calls this only for a formed console. The first payment was settled by the confirmation. */
    @JvmStatic
    fun tick(console: StarfallConsoleMachine) {
        val level = console.level as? ServerLevel ?: return
        if (!level.server.isSameThread || !live()) return
        val operator = console.operatorId() ?: return
        val data = StarfallData.get(level.server)
        val address = site(level, console.spearPos())
        val s = data.active[address] ?: run {
            if (console.offsetTimer % 20L == 0L) data.campaigns[operator]?.stations?.get(address)?.let {
                show(it, link(console, it))
            }
            return
        }
        if (s.campaign.owner != operator || s.phase == Phase.TRANSIT || s.phase == Phase.COOLING ||
            machine(level, console.pos) !== console) return
        val spear = link(console, s)
        if (s.local(level.server.overworld().gameTime, { deep ->
                when {
                    s.campaign.pending != null -> Notice.PENDING
                    spear == null -> Notice.SPEAR
                    !spear.boundTo(operator) || !authorized(level.server.playerList.getPlayer(operator), level, console) ->
                        Notice.DENIED
                    else -> status(console, spear, deep)
                }
            },
                { pay(console, null, false) })) data.setDirty()
        show(s, spear)
    }

    @JvmStatic @SubscribeEvent
    fun end(event: TickEvent.ServerTickEvent) {
        if (event.phase != TickEvent.Phase.END || !live()) return
        val server = event.server
        val data = StarfallData.get(server)
        val now = server.overworld().gameTime
        val active = data.active.values.iterator()
        while (active.hasNext()) {
            val s = active.next()
            val before = s.phase
            if (!s.world(now)) continue
            data.setDirty()
            if (s.phase == Phase.TRANSIT || before != s.phase) show(s, lookup(server, s))
            if (s.phase == Phase.IDLE) active.remove()
        }
        if (sessions.isEmpty()) return
        val it = sessions.values.iterator()
        while (it.hasNext()) {
            val session = it.next()
            if (session.level.server !== server) continue
            if (!session.valid()) {
                session.deny()
                it.remove()
            } else if (session.due(now)) session.publish()
        }
    }

    @JvmStatic @SubscribeEvent
    fun logout(event: PlayerEvent.PlayerLoggedOutEvent) {
        (event.entity as? ServerPlayer)?.let { sessions.remove(it) }
    }

    @JvmStatic @SubscribeEvent
    fun stopped(event: ServerStoppedEvent) {
        sessions.values.removeIf { it.level.server === event.server }
    }

    @JvmStatic
    fun open(console: StarfallConsoleMachine, player: ServerPlayer) {
        val level = player.serverLevel()
        if (!level.server.isSameThread || player is FakePlayer) return
        val data = StarfallData.get(level.server)
        if (!data.writable || !live() || !allowed(player, level, console, claim = true)) {
            player.displayClientMessage(Component.translatable(
                if (data.writable) Notice.DENIED.key() else Notice.CORRUPT.key()), true)
            return
        }
        val address = site(level, console.spearPos())
        if (data.active[address]?.campaign?.owner?.let { it != player.uuid } == true) {
            player.displayClientMessage(Component.translatable(Notice.BUSY.key()), true)
            return
        }
        if (!StarfallTransfer.reconcile(data, player)) {
            player.displayClientMessage(Component.translatable(Notice.PENDING.key()), true)
        }
        if (console.operatorId() == null) console.claimUnassigned(player)
        if (console.operatorId() != player.uuid) return
        val s = data.station(player.uuid, address, level.server.overworld().seed)
        val session = Session(player, level, console, data, s)
        sessions[player] = session
        session.publish(opening = true)
    }

    private fun allowed(player: ServerPlayer, level: ServerLevel, console: StarfallConsoleMachine, claim: Boolean = false) =
        player.serverLevel() === level && !player.hasDisconnected() && player.isAlive && !player.isSpectator &&
            player.containerMenu === player.inventoryMenu &&
            (player.uuid == console.operatorId() || claim && console.operatorId() == null && player.hasPermissions(2)) &&
            player.canReach(console.pos, 0.0) && machine(level, console.pos) === console &&
            MachineEditAccess.allowed(player, level, console.pos)

    @JvmStatic
    fun request(player: ServerPlayer, request: StarfallNetwork.Request) {
        if (!player.serverLevel().server.isSameThread) return
        val session = sessions[player] ?: return
        if (request.session() != session.id) return
        if (request.order().action() == Action.CLOSE) {
            sessions.remove(player)
            return
        }
        if (!session.valid() || !live()) {
            sessions.remove(player)
            session.deny()
            return
        }
        session.request(request)
    }

    private class Session(val player: ServerPlayer, val level: ServerLevel, val console: StarfallConsoleMachine,
                          val data: StarfallData, val s: StarfallStation) {
        val id = ThreadLocalRandom.current().nextLong()
        private val c = s.campaign
        private var serial = 0L
        private var last: StarfallView? = null
        private var quote: Plan? = null
        private var notice = Notice.NONE
        private var previousTick = -1L
        private var lastSent = -1L

        fun valid() = allowed(player, level, console) && console.spearPos().asLong() == s.site.position &&
            (data.active[s.site] ?: s) === s

        fun due(now: Long): Boolean {
            val sent = last ?: return true
            if (c.revision != sent.revision() || s.blocked != sent.blocked() && s.phase == Phase.CHARGING) return true
            return now - lastSent >= when (s.phase) {
                Phase.PULSE, Phase.TRANSIT -> 2
                Phase.CHARGING -> 5
                else -> 10
            }
        }

        fun deny() {
            if (!player.hasDisconnected()) {
                serial++
                notice = Notice.DENIED
                quote = null
                publish(disabled = true)
            }
        }

        fun publish(opening: Boolean = false, disabled: Boolean = false) {
            if (last?.revision() != c.revision) quote = null
            if (s.receipt != null && s.receipt !== last?.receipt() && !opening) notice = Notice.IMPACT
            val spear = if (disabled) null else link(console, s)
            val permission = spear != null && MachineEditAccess.allowed(player, level, spear.pos)
            val linked = permission && spear!!.isFormed
            val ready = when {
                disabled -> Notice.DENIED
                c.pending != null -> Notice.PENDING
                s.phase == Phase.TRANSIT || s.phase == Phase.COOLING -> Notice.NONE
                !console.isFormed -> Notice.CONSOLE
                !linked -> Notice.SPEAR
                s.phase != Phase.IDLE -> s.blocked
                spear!!.demonstrating() -> Notice.DEMO
                quote != null && !authorized(player, level, console) -> Notice.DENIED
                quote != null -> pay(console, quote, true)
                else -> Notice.NONE
            }
            val view = StarfallView(console.pos, id, c.revision, serial, opening, !disabled, console.isFormed,
                linked, c.sector, s.spectrum, c.points, c.planetLimit(), c.systemLimit(), s.phase,
                s.charged, s.pulse, s.cooldown, notice, ready, c.chart(), c.research(), c.rewards(),
                s.plan ?: quote, s.receipt, c.archiveBlocked(), c.remoteOrders(s).keys.toList())
            if (view != last) StarfallNetwork.publish(player, view)
            last = view
            lastSent = level.server.overworld().gameTime
        }

        fun request(r: StarfallNetwork.Request) {
            if (r.serial() != serial) return
            val now = level.server.overworld().gameTime
            val oldQuote = quote
            quote = null
            serial++
            val previousRevision = c.revision
            notice = when {
                r.revision() != c.revision || last?.revision() != c.revision -> Notice.STALE
                previousTick == now -> Notice.BUSY
                else -> {
                    previousTick = now
                    execute(r.order(), oldQuote, now)
                }
            }
            if (c.revision != previousRevision) {
                data.changed(s)
                show(s, link(console, s))
            }
            publish()
        }

        private fun execute(order: StarfallOrder, prior: Plan?, now: Long): Notice {
            val action = order.action()
            val value = order.value()
            if (action != Action.PREVIEW && action != Action.FIRE &&
                (order.targets().isNotEmpty() || order.range() != 0 || order.program() != StarfallOrder.Program.CRACK))
                return Notice.INVALID
            if (action == Action.PAUSE || action == Action.CANCEL) return s.control(action, value)
            if (action == Action.RECALL) {
                val offered = last ?: return Notice.STALE
                if (value !in offered.remoteLocks()) return Notice.STALE
                val remote = data.recall(s, value, offered.revision()) ?: return Notice.STALE
                show(remote, lookup(level.server, remote))
                return Notice.CANCELLED
            }
            if (c.pending != null) return Notice.PENDING
            val spear = link(console, s)
            if (spear == null || !MachineEditAccess.allowed(player, level, spear.pos)) return Notice.SPEAR
            if (action == Action.PREVIEW) {
                if (s.phase != Phase.IDLE) return Notice.BUSY
                val result = c.quote(order)
                quote = result.plan
                return result.reason
            }
            val status = status(console, spear, false)
            if (status != Notice.NONE) return status
            if (!authorized(player, level, console)) return Notice.DENIED
            if (action == Action.CLAIM) {
                val reward = Reward.values().getOrNull(value) ?: return Notice.INVALID
                return StarfallTransfer.settle(data, c, player, reward) { changes ->
                    c.claim(value) { item, amount -> deliver(changes, item, amount) }
                }
            }
            if (action == Action.RESEARCH) {
                if (value != Tech.RANGE.ordinal) return c.learn(value) { false }
                return StarfallTransfer.settle(data, c, player, null) { changes ->
                    c.learn(value) { prediction(changes) }
                }
            }
            return when (action) {
                Action.FIRE -> s.start(now, order, prior) { plan ->
                    val ready = status(console, spear, true)
                    if (ready != Notice.NONE) ready else pay(console, plan, false).also {
                        if (it == Notice.NONE) spear.bind(player.uuid)
                    }
                }
                Action.SURVEY -> if (s.phase != Phase.IDLE) Notice.BUSY else c.survey { pay(console, null, false) }
                Action.ARCHIVE -> c.archive()
                Action.RESUME -> s.control(action, value).also { if (it == Notice.RESUMED) spear.bind(player.uuid) }
                Action.SPECTRUM -> s.control(action, value)
                else -> Notice.INVALID
            }
        }

        private fun prediction(changes: MutableMap<Int, ItemStack>): Boolean {
            val i = player.inventory.items.indexOfFirst {
                !it.isEmpty && it.`is`(StarfallItems.PREDICTION.get()) && !it.hasTag()
            }
            if (i < 0) return false
            changes[i] = player.inventory.items[i].copy().apply { shrink(1) }
            return true
        }

        /** Preflight a whole batch before changing any slots. Inventory.add can discard creative overflow. */
        private fun deliver(changes: MutableMap<Int, ItemStack>, reward: Reward, amount: Int): Boolean {
            val item = when (reward) {
                Reward.DEBRIS -> StarfallItems.DEBRIS
                Reward.SINGULARITY -> StarfallItems.SINGULARITY
                Reward.NEUTRON -> StarfallItems.NEUTRON
                Reward.SHROUD -> StarfallItems.SHROUD
                Reward.RELIC -> StarfallItems.RELIC
            }.get()
            val stack = ItemStack(item)
            val slots = player.inventory.items
            var left = amount
            for (empty in listOf(false, true)) for (i in slots.indices) {
                val before = slots[i]
                if (left == 0 || before.isEmpty != empty ||
                    !empty && !ItemStack.isSameItemSameTags(before, stack)) continue
                val count = if (empty) 0 else before.count
                val take = minOf(left, minOf(stack.maxStackSize, player.inventory.maxStackSize) - count)
                if (take <= 0) continue
                changes[i] = stack.copyWithCount(count + take)
                left -= take
            }
            return left == 0
        }
    }
}
