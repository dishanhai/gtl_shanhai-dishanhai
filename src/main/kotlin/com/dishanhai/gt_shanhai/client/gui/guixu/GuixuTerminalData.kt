package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineLink
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringTelemetry
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import com.lowdragmc.lowdraglib.gui.widget.Widget
import net.minecraft.core.BlockPos
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.Level

/** Existing menu channel, with change-only updates. No tickets or client queries for remote chunks. */
internal class GuixuTerminalData(private val host: GuixuVisionCoreMachine, private val localOnly: Boolean = false) :
    Widget(0, 0, 0, 0) {
    data class Address(val position: BlockPos, val loaded: Boolean)
    data class Remote(val dimension: ResourceLocation, val slots: List<Address>)
    data class Parameters(val lines: List<Component>, val capacity: Int, val mounts: Int)

    private var tick = Long.MIN_VALUE
    private var revision = -1
    var remote: Remote? = null
        private set
    var history: List<GuixuEngineeringJournal.Event>? = null
        private set
    var parameters: Parameters? = null
        private set
    var loadedLocalSlots: Long? = null
        private set

    override fun detectAndSendChanges() {
        val level = host.level ?: return
        if (host.isRemote || level.gameTime < tick) return
        tick = level.gameTime + GuixuVisionCoreMachine.SNAPSHOT_INTERVAL_TICKS
        var loaded = 0L
        if (host.isFormed) host.moduleScanPositions.forEachIndexed { i, position ->
            if (level.hasChunkAt(position)) loaded = loaded or (1L shl i)
        }
        if (loaded != loadedLocalSlots) {
            loadedLocalSlots = loaded
            writeUpdateInfo(4) { it.writeLong(loaded) }
        }
        if (localOnly) return
        val next = readRemote(host, level)
        if (next != remote) {
            remote = next
            writeUpdateInfo(1) { buffer ->
                buffer.writeBoolean(next != null)
                if (next != null) {
                    buffer.writeResourceLocation(next.dimension)
                    buffer.writeCollection(next.slots) { out, address ->
                        out.writeBlockPos(address.position)
                        out.writeBoolean(address.loaded)
                    }
                }
            }
        }
        val journal = host.engineeringJournal
        if (journal.revision != revision) {
            revision = journal.revision
            writeUpdateInfo(2, journal::write)
        }
        val readings = Parameters(GuixuEngineeringTelemetry.hostLines(host).drop(1), host.maxModuleCount,
            if (host.isFormed) (0 until GuixuArchiveReadouts.mountSlots).count { !host.getExtraMountStack(it).isEmpty } else -1)
        if (readings != parameters) {
            parameters = readings
            writeUpdateInfo(3) {
                it.writeCollection(readings.lines, FriendlyByteBuf::writeComponent)
                it.writeVarInt(readings.capacity)
                it.writeVarInt(readings.mounts + 1)
            }
        }
    }

    override fun readUpdateInfo(id: Int, buffer: FriendlyByteBuf) {
        when (id) {
            1 -> remote = if (buffer.readBoolean()) Remote(buffer.readResourceLocation(),
                buffer.readList { Address(it.readBlockPos(), it.readBoolean()) }) else null
            2 -> history = GuixuEngineeringJournal.read(buffer)
            3 -> parameters = Parameters(buffer.readList(FriendlyByteBuf::readComponent), buffer.readVarInt(), buffer.readVarInt() - 1)
            4 -> loadedLocalSlots = buffer.readLong()
            else -> super.readUpdateInfo(id, buffer)
        }
    }

    private fun readRemote(host: GuixuVisionCoreMachine, level: Level): Remote? {
        if (!host.isFormed || !host.isEngineLinkReady || !host.hasEngineLink()) return null
        val target = GuixuEngineLink.resolve(level.server, host.linkedEngineDim, host.linkedEnginePos.asLong())
        val engine = target.engine() ?: return null
        if (engine.linkedGuixuHost !== host) return null
        val remoteLevel = engine.level ?: return null
        return Remote(remoteLevel.dimension().location(), engine.moduleScanPositions.map { Address(it, remoteLevel.hasChunkAt(it)) })
    }
}
