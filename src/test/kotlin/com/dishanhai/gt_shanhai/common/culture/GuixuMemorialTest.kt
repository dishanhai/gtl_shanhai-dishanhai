// Author: dishanhai
package com.dishanhai.gt_shanhai.common.culture

import com.dishanhai.gt_shanhai.common.culture.GuixuMemorial as Archive
import io.netty.buffer.Unpooled
import net.minecraft.SharedConstants
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

class GuixuMemorialTest {
    private val reader = UUID.randomUUID()
    private val other = UUID.randomUUID()

    @Test
    fun `historical signals retain their two known endpoints without interpolating events`() {
        val history = CultureHistory()
        val signal = CultureEvents.signal("guixu_operation", "engine_linked")
        for (tick in listOf(100L, 300L, 400L, 900L)) history.admit(reader, signal, tick, 0)
        val snapshot = CultureHistory.memorialFromTag(history.save(CompoundTag()), reader)
        assertEquals(Archive.State.UNARCHIVED, snapshot.state)
        assertEquals(listOf(900L, 100L), snapshot.rows.map { it.tick })
        assertTrue(snapshot.rows.all { it.site == null && it.kind.direct && it.source == Archive.Source.LEGACY_SIGNAL })
        val unrelated = CultureHistory.memorialFromTag(history.save(CompoundTag()), other)
        assertEquals(Archive.State.EMPTY, unrelated.state)
        assertTrue(unrelated.rows.isEmpty())
        assertEquals(Archive.State.PREVIEW, Archive.Snapshot(Archive.State.PREVIEW).state)
    }

    @Test
    fun `damaged detail keeps independently persisted endpoints and valid rows`() {
        val history = CultureHistory()
        val kind = Archive.Kind.ENGINE_LINKED
        val signal = CultureEvents.signal("guixu_operation", kind.key)
        for (tick in listOf(17L, 60L, 84L)) history.admit(reader, signal, tick, 0)
        val detail = Archive.Row(kind, 60, CultureHistory.Device(ResourceLocation("minecraft", "overworld"), 0))
        history.recordMemorial(reader, detail)
        val root = history.save(CompoundTag())
        val journal = root.getList("players", 10).getCompound(0).getCompound(Archive.FIELD)
        journal.getList("rows", 10).add(CompoundTag().apply { putString("kind", kind.key) })

        val snapshot = CultureHistory.memorialFromTag(root, reader)
        assertEquals(Archive.State.UNARCHIVED, snapshot.state)
        assertEquals(Archive.State.FAILED, snapshot.issue)
        assertEquals(listOf(84L, 60L, 17L), snapshot.rows.map { it.tick })
        assertEquals(detail, snapshot.rows[1])
        assertEquals(journal, CultureHistory.load(root).save(CompoundTag()).getList("players", 10)
            .getCompound(0).get(Archive.FIELD))
    }

    @Test
    fun `malformed signal cannot create an event at tick zero`() {
        val history = CultureHistory()
        val kind = Archive.Kind.LINK_REMOVED
        val signal = CultureEvents.signal("guixu_operation", kind.key)
        history.admit(reader, signal, 17, 0)
        history.admit(reader, signal, 30, 0)
        val root = history.save(CompoundTag())
        root.getList("players", 10).getCompound(0).getList("signals", 10).getCompound(0).remove("first")

        val snapshot = CultureHistory.memorialFromTag(root, reader)
        assertEquals(Archive.State.FAILED, snapshot.state)
        assertTrue(snapshot.rows.isEmpty())
        val resaved = CultureHistory.load(root).save(CompoundTag())
        assertTrue(CultureHistory.memorialFromTag(resaved, reader).rows.isEmpty())
    }

    @Test
    fun `malformed archive section does not hide valid rows`() {
        val history = CultureHistory()
        val kind = Archive.Kind.WHITE_HOLE
        history.admit(reader, CultureEvents.signal("guixu_operation", kind.key), 4, 0)
        val root = history.save(CompoundTag())
        root.getList("players", 10).getCompound(0).putString("archives", "invalid list")

        val snapshot = CultureHistory.memorialFromTag(root, reader)
        assertEquals(Archive.State.UNARCHIVED, snapshot.state)
        assertEquals(Archive.State.FAILED, snapshot.issue)
        assertEquals(listOf(4L), snapshot.rows.map { it.tick })
        assertTrue(snapshot.receipts.isEmpty())
    }

    @Test
    fun `archived needs both the real signal and the matching persisted collection receipt`() {
        val kind = Archive.Kind.WHITE_HOLE
        val signal = CultureEvents.signal("guixu_operation", kind.key)
        val discoveries = mapOf(requireNotNull(kind.discoveryId) to CultureHistory.Stamp(1, 62, 62, 62))
        val awards = setOf(requireNotNull(kind.archiveId))
        val history = mapOf(signal to CultureHistory.Stamp(2, 62, 83, 83))
        assertEquals(Archive.State.EMPTY, Archive.project(Archive.Journal(), emptyMap(), discoveries, awards).state)
        assertEquals(Archive.State.UNARCHIVED, Archive.project(Archive.Journal(), history, discoveries, emptySet()).state)
        val archived = Archive.project(Archive.Journal(), history, discoveries, awards)
        assertEquals(Archive.State.ARCHIVED, archived.state)
        assertEquals(listOf(Archive.Receipt(kind, 62)), archived.receipts)
        assertEquals(Archive.State.UNARCHIVED, Archive.project(Archive.Journal(), history,
            mapOf(requireNotNull(kind.discoveryId) to CultureHistory.Stamp(1, 30, 30, 30)), awards).state)
        val partial = Archive.project(Archive.Journal(failure = Archive.State.FAILED), history, discoveries, awards)
        assertEquals(Archive.State.ARCHIVED, partial.state)
        assertEquals(Archive.State.FAILED, partial.issue)
        assertEquals(archived.receipts, partial.receipts)
    }

    @Test
    fun `unavailable states distinguish file errors missing records and unsupported schema`(@TempDir directory: Path) {
        val file = directory.resolve("gt_shanhai_culture.dat")
        assertEquals(Archive.State.MISSING, CultureHistory.readMemorial(file.toFile(), reader).state)
        Files.writeString(file, "invalid NBT")
        assertEquals(Archive.State.FAILED, CultureHistory.readMemorial(file.toFile(), reader).state)
        val root = CultureHistory().save(CompoundTag())
        root.putInt("version", 99)
        assertEquals(Archive.State.INCOMPATIBLE, CultureHistory.memorialFromTag(root, reader).state)
        val history = CultureHistory()
        history.admit(reader, CultureEvents.signal("guixu_operation", "white_hole"), 4, 0)
        val saved = history.save(CompoundTag())
        val future = Archive.write(emptyList()).apply { putInt("schema", 2) }
        saved.getList("players", 10).getCompound(0).put(Archive.FIELD, future)
        val restored = CultureHistory.load(saved)
        val unchanged = restored.save(CompoundTag())
        assertEquals(future, unchanged.getList("players", 10).getCompound(0).get(Archive.FIELD))
        val partial = CultureHistory.memorialFromTag(unchanged, reader)
        assertEquals(Archive.State.UNARCHIVED, partial.state)
        assertEquals(Archive.State.INCOMPATIBLE, partial.issue)
        assertEquals(listOf(4L), partial.rows.map { it.tick })
        unchanged.getList("players", 10).getCompound(0).remove("signals")
        assertEquals(Archive.State.INCOMPATIBLE, CultureHistory.memorialFromTag(unchanged, reader).state)
    }

    @Test
    fun `ten thousand rows survive disk reload and paginate without rebuilding the source`(@TempDir directory: Path) {
        SharedConstants.tryDetectVersion()
        val kind = Archive.Kind.ENGINE_LINKED
        val history = CultureHistory()
        val dimension = ResourceLocation("minecraft", "overworld")
        val signal = CultureEvents.signal("guixu_operation", kind.key)
        for (tick in 1L..10_000L) {
            history.admit(reader, signal, tick, 0)
            history.recordMemorial(reader, Archive.Row(kind, tick,
                CultureHistory.Device(dimension, BlockPos(tick.toInt(), 64, -123).asLong()), creative = tick == 9L))
        }
        val destination = directory.resolve("gt_shanhai_culture.dat").toFile()
        history.save(destination)
        assertFalse(history.isDirty)
        val committedBytes = Files.readAllBytes(destination.toPath())
        val snapshot = CultureHistory.readMemorial(destination, reader)
        assertEquals(Archive.State.UNARCHIVED, snapshot.state)
        assertEquals(10_000, snapshot.rows.size)
        assertEquals(10_000L, snapshot.rows.first().tick)
        assertEquals(1L, snapshot.rows.last().tick)
        assertEquals(true, snapshot.rows.first { it.tick == 9L }.creative)
        repeat(30) {
            val pages = Archive.pageCount(snapshot.rows.size)
            assertEquals(417, pages)
            assertEquals(10_000, (0 until pages).sumOf { Archive.page(snapshot.rows, it).size })
            assertEquals(16, Archive.page(snapshot.rows, pages - 1).size)
        }
        val restored = CultureHistory.load(history.save(CompoundTag()))
        assertEquals(snapshot, CultureHistory.memorialFromTag(restored.save(CompoundTag()), reader))
        assertArrayEquals(committedBytes, Files.readAllBytes(destination.toPath()))
    }

    @Test
    fun `network pages preserve order and spatial provenance`() {
        val row = Archive.Row(Archive.Kind.WHITE_HOLE, 12321,
            CultureHistory.Device(ResourceLocation("minecraft", "the_nether"), BlockPos(-8, 72, 19).asLong()), true)
        val endpoint = Archive.Row(Archive.Kind.ENGINE_LINKED, 12300, source = Archive.Source.LEGACY_SIGNAL)
        val chunk = GuixuMemorialNetwork.Chunk(7, Archive.State.ARCHIVED, 853, 0,
            listOf(row, endpoint), listOf(Archive.Receipt(row.kind, row.tick)), Archive.State.FAILED)
        val buffer = FriendlyByteBuf(Unpooled.buffer())
        try {
            chunk.write(buffer)
            assertEquals(chunk, GuixuMemorialNetwork.Chunk.read(buffer))
            assertEquals(0, buffer.readableBytes())
        } finally {
            buffer.release()
        }
    }
}
