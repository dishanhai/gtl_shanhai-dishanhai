// Author: dishanhai
package com.dishanhai.gt_shanhai.common.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMemorialScreen
import com.dishanhai.gt_shanhai.common.culture.GuixuMemorial as Archive
import io.netty.handler.codec.DecoderException
import net.minecraft.Util
import net.minecraft.network.Connection
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.fml.DistExecutor
import net.minecraftforge.network.NetworkDirection
import net.minecraftforge.network.NetworkRegistry
import net.minecraftforge.network.PacketDistributor
import java.util.WeakHashMap
import java.util.concurrent.CompletableFuture

/** Optional read-only protocol, with no client-supplied world, profile or position. */
object GuixuMemorialNetwork {
    private const val VERSION = "2"
    private const val CHUNK = 384
    private const val MAX_READS = 4
    private val pending = WeakHashMap<ServerPlayer, Pending>()
    private val channel = NetworkRegistry.newSimpleChannel(
        ResourceLocation(GTDishanhaiMod.MOD_ID, "guixu_memorial"), { VERSION },
        NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION)
    )

    @JvmStatic
    fun init() {
        channel.messageBuilder(Request::class.java, 0, NetworkDirection.PLAY_TO_SERVER)
            .encoder { message, buffer -> buffer.writeLong(message.visit).writeBoolean(message.cancel) }
            .decoder { Request(it.readLong(), it.readBoolean()) }
            .consumerMainThread { message, context ->
                context.get().sender?.let { player ->
                    if (message.cancel) pending[player]?.takeIf { it.visit == message.visit }?.visit = null
                    else read(player, message.visit)
                }
            }.add()
        channel.messageBuilder(Chunk::class.java, 1, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(Chunk::write).decoder(Chunk::read)
            .consumerMainThread { chunk, _ ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT) { Runnable { GuixuMemorialScreen.receive(chunk) } }
            }.add()
    }

    internal fun request(connection: Connection, visit: Long): Boolean {
        if (!channel.isRemotePresent(connection)) return false
        channel.sendToServer(Request(visit, cancel = false))
        return true
    }

    internal fun cancel(connection: Connection, visit: Long) {
        if (connection.isConnected && channel.isRemotePresent(connection)) channel.sendToServer(Request(visit, cancel = true))
    }

    private fun read(player: ServerPlayer, visit: Long) {
        val server = player.server ?: return
        val active = pending[player]
        if (active != null) {
            active.visit = visit
            return
        }
        if (pending.size >= MAX_READS) {
            send(player, visit, Archive.Snapshot(Archive.State.FAILED))
            return
        }
        pending[player] = Pending(visit)
        val file = CultureHistory.file(server)
        val reader = player.uuid
        CompletableFuture.supplyAsync({ CultureHistory.readMemorial(file, reader) }, Util.ioPool())
            .whenComplete { result, _ ->
                server.execute {
                    val latest = pending.remove(player)?.visit ?: return@execute
                    if (server.playerList.getPlayer(reader) === player && player.connection.connection.isConnected) {
                        send(player, latest, result ?: Archive.Snapshot(Archive.State.FAILED))
                    }
                }
            }
    }

    private fun send(player: ServerPlayer, visit: Long, snapshot: Archive.Snapshot) {
        if (!channel.isRemotePresent(player.connection.connection)) return
        val destination = PacketDistributor.PLAYER.with { player }
        var offset = 0
        do {
            val end = minOf(offset + CHUNK, snapshot.rows.size)
            channel.send(destination, Chunk(visit, snapshot.state, snapshot.rows.size, offset,
                snapshot.rows.subList(offset, end), if (offset == 0) snapshot.receipts else emptyList(), snapshot.issue))
            offset = end
        } while (offset < snapshot.rows.size)
    }

    private class Pending(var visit: Long?)
    private data class Request(val visit: Long, val cancel: Boolean)

    internal data class Chunk(val visit: Long, val state: Archive.State, val total: Int, val offset: Int,
                              val rows: List<Archive.Row>, val receipts: List<Archive.Receipt>, val issue: Archive.State? = null) {
        fun write(buffer: FriendlyByteBuf) {
            buffer.writeLong(visit)
            buffer.writeEnum(state)
            buffer.writeBoolean(issue != null)
            issue?.let(buffer::writeEnum)
            buffer.writeVarInt(total)
            buffer.writeVarInt(offset)
            buffer.writeVarInt(rows.size)
            for (row in rows) {
                buffer.writeEnum(row.kind)
                buffer.writeVarLong(row.tick)
                buffer.writeEnum(row.source)
                buffer.writeBoolean(row.creative)
                buffer.writeBoolean(row.site != null)
                row.site?.let {
                    buffer.writeUtf(it.dimension.toString(), 192)
                    buffer.writeLong(it.position)
                }
            }
            buffer.writeVarInt(receipts.size)
            for (receipt in receipts) {
                buffer.writeEnum(receipt.kind)
                buffer.writeVarLong(receipt.tick)
            }
        }

        companion object {
            fun read(buffer: FriendlyByteBuf): Chunk {
                val visit = buffer.readLong()
                val state = buffer.readEnum(Archive.State::class.java)
                val issue = if (buffer.readBoolean()) buffer.readEnum(Archive.State::class.java) else null
                if (issue != null && issue != Archive.State.FAILED && issue != Archive.State.INCOMPATIBLE)
                    throw DecoderException("Invalid Guixu memorial partial status")
                val total = buffer.readVarInt()
                val offset = buffer.readVarInt()
                val size = buffer.readVarInt()
                if (total !in 0..Archive.MAX_ROWS || offset !in 0..total || size !in 0..minOf(CHUNK, total - offset)
                    || (size == 0 && total > 0)) throw DecoderException("Invalid Guixu memorial row range")
                val rows = List(size) {
                    val kind = buffer.readEnum(Archive.Kind::class.java)
                    val tick = buffer.readVarLong()
                    if (tick < 0) throw DecoderException("Invalid Guixu memorial row timestamp")
                    val source = buffer.readEnum(Archive.Source::class.java)
                    val creative = buffer.readBoolean()
                    val site = if (buffer.readBoolean()) CultureHistory.Device(
                        ResourceLocation.parse(buffer.readUtf(192)), buffer.readLong()) else null
                    Archive.Row(kind, tick, site, creative, source)
                }
                val count = buffer.readVarInt()
                if (count !in 0..if (offset == 0) 2 else 0) throw DecoderException("Invalid Guixu memorial receipt count")
                val receipts = List(count) {
                    val kind = buffer.readEnum(Archive.Kind::class.java)
                    if (kind.archiveId == null) throw DecoderException("Unknown Guixu memorial receipt")
                    val tick = buffer.readVarLong()
                    if (tick < 0) throw DecoderException("Invalid Guixu memorial receipt timestamp")
                    Archive.Receipt(kind, tick)
                }
                return Chunk(visit, state, total, offset, rows, receipts, issue)
            }
        }
    }
}
