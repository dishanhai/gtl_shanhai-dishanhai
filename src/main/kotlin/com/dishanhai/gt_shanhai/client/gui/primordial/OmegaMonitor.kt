package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.common.machine.primordial.OmegaPrecision
import com.dishanhai.gt_shanhai.common.machine.primordial.OmegaTelemetry
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine
import com.gregtechceu.gtceu.api.recipe.GTRecipeType
import com.lowdragmc.lowdraglib.gui.widget.Widget
import net.minecraft.Util
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.world.level.Level
import java.math.BigInteger

/** One server subscription for the open container, independent of the selected tab. */
internal class OmegaMonitor(private val engine: PrimordialOmegaEngineMachine) : Widget(0, 0, 0, 0) {
    private var nextSample = Long.MIN_VALUE
    private var nextHeartbeat = Long.MIN_VALUE
    private var sent = CompoundTag()
    var current = Reading(CompoundTag())
        private set
    data class Sample(val tick: Long, val draw: BigInteger)
    private val samples = ArrayDeque<Sample>()
    private val events = ArrayDeque<Component>()
    private var receivedAt = -1L
    val stale get() = receivedAt >= 0 && Util.getMillis() - receivedAt > 5_000
    var lastSampleTick = Long.MIN_VALUE
        private set

    fun owns(level: Level) = engine.level === level && !engine.isInValid && level.hasChunkAt(engine.pos) &&
        level.getBlockEntity(engine.pos) === engine.holder && engine.holder.metaMachine === engine

    override fun detectAndSendChanges() {
        val time = engine.level?.gameTime ?: return
        if (time < nextSample) return
        nextSample = time + 5
        val next = OmegaTelemetry.capture(engine, true)
        if (next == sent && time < nextHeartbeat) return
        if (time >= nextHeartbeat) nextHeartbeat = time + 20
        sent = next
        writeUpdateInfo(1) { it.writeLong(time); it.writeNbt(next) }
    }

    override fun readUpdateInfo(id: Int, buffer: FriendlyByteBuf) {
        if (id != 1) return super.readUpdateInfo(id, buffer)
        val tick = buffer.readLong()
        val tag = buffer.readNbt() ?: return
        receivedAt = Util.getMillis()
        val previous = current
        // A heartbeat is still a real sample. Keep the same formatted view when only its age changed.
        val next = if (tag == previous.data) previous else Reading(tag)
        if (next.state != previous.state) events.appendBounded(text("deck.event", tick, next.status), 24)
        if (next.protocols != previous.protocols) events.appendBounded(text("deck.event", tick, next.protocolSummary), 24)
        if (next.blocked != previous.blocked) {
            val change = if (next.blocked.isEmpty()) text("deck.clear") else next.blockers
            events.appendBounded(text("deck.event", tick, change), 24)
        }
        if (lastSampleTick == Long.MIN_VALUE || tick - lastSampleTick >= 20) {
            next.power.value()?.let { samples.appendBounded(Sample(tick, it), 60) }
            lastSampleTick = tick
        }
        if (next === previous) return
        current = next
        OmegaSound.observe(previous, next)
    }

    fun history() = samples.toList()
    fun log() = events.toList()

    private fun <T> ArrayDeque<T>.appendBounded(value: T, maximum: Int) {
        if (size == maximum) removeFirst()
        addLast(value)
    }

    class Reading(val data: CompoundTag) {
        val state = data.getString("state").ifEmpty { "syncing" }
        val status: Component = text("state.$state")
        val running = data.getInt("running")
        val capacity = data.getLong("capacity")
        val parallel = data.getLong("parallel")
        val configured = data.getLong("configured")
        val protocols = readSet("protocols")
        // The machine descriptor and the menu arrive independently. The count, latches and
        // filters must agree on this menu snapshot, including a confirmed empty selection.
        val admission = protocols.takeIf { data.contains("protocols", 9) }
        val active = readSet("runningProtocols")
        val blocked = readSet("blockedProtocols")
        val blockers: Component by lazy { text("deck.stalled", paths(blocked)) }
        val advancing: Component by lazy { text("deck.advancing", paths(active)) }

        private fun paths(ids: Set<String>): Component = Component.empty().apply {
            ids.forEachIndexed { index, id ->
                if (index > 0) append(" · ")
                val known = OmegaProtocol.entries.firstOrNull { id == "gtceu:${it.path}" }
                append(if (known == null) Component.literal(id) else text("craft.${known.path}"))
            }
        }

        val protocolSummary: Component = text("active_protocols", if (protocols.isEmpty()) text("no_protocols") else
            Component.empty().apply {
                protocols.forEachIndexed { i, key ->
                    if (i > 0) append(" · ")
                    append(text("craft.$key"))
                }
            })
        val power = number("draw")
        val supply = number("supply")
        val balance = number("balance")
        val balanceBits = data.getInt("balanceBits")
        val hasBalance = balance.value() != null || balanceBits > 0
        fun balanceLabel(mode: OmegaPrecision.Mode? = null, digits: Int = 4): Component =
            OmegaTelemetry.formatBalance(data, mode, digits)
        val reason: Component? = data.getString("reason").takeIf(String::isNotEmpty)?.let(Component.Serializer::fromJson)
        val threads: Component = if (state == "syncing") text("unknown") else text("thread_live", running, configured)
        val parallelDisplay: String = OmegaPrecision.parse(parallel.toString().takeIf { parallel >= 0 && state != "syncing" }).compact()

        private fun number(key: String): OmegaPrecision = OmegaPrecision.fromCopy(data.getByteArray(key))
        private fun readSet(key: String): Set<String> = data.getList(key, 8).let { list ->
            List(list.size) { list.getString(it) }.toSet()
        }

        fun enabled(type: GTRecipeType) = admission?.contains(type.registryName.path)
        fun running(type: GTRecipeType) = type.registryName.toString() in active
        fun blocked(type: GTRecipeType) = type.registryName.toString() in blocked
    }
}
