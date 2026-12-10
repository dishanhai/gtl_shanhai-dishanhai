package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.common.machine.primordial.OmegaPrecision
import com.dishanhai.gt_shanhai.common.machine.primordial.OmegaTelemetry
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine
import com.gregtechceu.gtceu.api.recipe.GTRecipeType
import com.lowdragmc.lowdraglib.gui.widget.Widget
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import java.math.BigInteger

/** One server subscription for the open container, independent of the selected tab. */
internal class OmegaMonitor(private val engine: PrimordialOmegaEngineMachine) : Widget(0, 0, 0, 0) {
    private var nextSample = Long.MIN_VALUE
    private var nextHeartbeat = Long.MIN_VALUE
    private var sent = CompoundTag()
    var current = Reading(CompoundTag())
        private set
    private val samples = ArrayDeque<BigInteger>()
    private val events = ArrayDeque<Component>()
    private var lastSampleTick = Long.MIN_VALUE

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
        val next = Reading(buffer.readNbt() ?: return)
        if (next.state != current.state) events.appendBounded(next.status, 24)
        if (next.protocols != current.protocols) events.appendBounded(next.protocolSummary, 24)
        if (lastSampleTick == Long.MIN_VALUE || tick - lastSampleTick >= 20) {
            next.power.value()?.let { samples.appendBounded(it, 60) }
            lastSampleTick = tick
        }
        val previous = current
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
        val active = readSet("runningProtocols")
        val blocked = readSet("blockedProtocols")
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

        fun running(type: GTRecipeType) = type.registryName.toString() in active
        fun blocked(type: GTRecipeType) = type.registryName.toString() in blocked
    }
}
