package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.common.machine.MachineSaveFiles
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import net.minecraft.SharedConstants
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtIo
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

internal class StarfallTransferTest {
    companion object {
        @JvmStatic @BeforeAll fun version() = SharedConstants.tryDetectVersion()
    }

    @TempDir lateinit var root: Path
    private val file get() = root.resolve("data/gt_shanhai_starfall.dat")
    private val levelFile get() = root.resolve("level.dat")
    private val playerFile get() = root.resolve("playerdata/$owner.dat")
    private val owner = UUID(63, 4)
    private val token = UUID(7, 11)
    private val previous = UUID(8, 17)
    private val index = Reward.DEBRIS.ordinal
    private val data = StarfallData()
    private val site = StarfallSite(requireNotNull(ResourceLocation.tryParse("minecraft:overworld")), 12)
    private val c = data.station(owner, site, 7788).campaign
    private val receiptKey = "gt_shanhai:starfall_receipt"
    private val debris = "gt_shanhai:starfall_debris"

    private fun item(id: String, count: Int) = CompoundTag().apply {
        putString("id", id)
        putByte("Count", count.toByte())
    }

    private fun playerImage(receipt: UUID? = null) = CompoundTag().apply {
        putUUID("UUID", owner)
        put("Inventory", ListTag().apply {
            add(item("minecraft:stone", 12).apply { putByte("Slot", 11) })
            add(item("minecraft:shield", 1).apply { putByte("Slot", -106) })
        })
        put("ForgeData", CompoundTag().apply {
            put("PlayerPersisted", CompoundTag().apply {
                putString("unrelated", "preserved")
                receipt?.let { putUUID(receiptKey, it) }
            })
        })
    }

    private fun receipt(image: CompoundTag): UUID? {
        val persisted = image.getCompound("ForgeData").getCompound("PlayerPersisted")
        assertEquals("preserved", persisted.getString("unrelated"))
        return if (persisted.contains(receiptKey)) persisted.getUUID(receiptKey) else null
    }

    private fun inventory(image: CompoundTag): Map<Int, CompoundTag> {
        val items = image.getList("Inventory", Tag.TAG_COMPOUND.toInt())
        val slots = items.associate { tag ->
            val stack = tag as CompoundTag
            assertTrue(stack.contains("Slot", Tag.TAG_BYTE.toInt()))
            stack.getByte("Slot").toInt() to stack.copy().apply { remove("Slot") }
        }
        assertEquals(items.size, slots.size, "duplicate inventory slots")
        return slots
    }

    private fun seedFiles(player: CompoundTag, embedded: Boolean) {
        MachineSaveFiles.writeAtomic(playerFile, player)
        MachineSaveFiles.writeAtomic(levelFile, CompoundTag().apply {
            put("Data", CompoundTag().apply {
                putLong("Time", 987L)
                if (embedded) put("Player", player)
            })
        })
    }

    // PlayerList.load reads Data.Player for the integrated host when present, and playerdata otherwise.
    private fun loadedPlayer(host: Boolean = true): CompoundTag {
        val level = NbtIo.readCompressed(levelFile.toFile()).getCompound("Data")
        assertEquals(987L, level.getLong("Time"))
        return if (host && level.contains("Player", Tag.TAG_COMPOUND.toInt())) level.getCompound("Player")
        else NbtIo.readCompressed(playerFile.toFile())
    }

    private fun writePlayer(image: CompoundTag, afterWrite: (Path) -> Unit = {}) {
        val pending = CompoundTag().apply {
            putUUID("Player", owner)
            put("PlayerData", image)
            putBoolean("SingleplayerOwner", true)
        }
        val files = linkedMapOf<Path, CompoundTag>()
        MachineSaveFiles.preparePlayerAfterImages(root, pending, files)
        assertEquals(listOf(playerFile, levelFile), files.keys.toList())
        files.forEach { (path, tag) ->
            MachineSaveFiles.writeAtomic(path, tag)
            afterWrite(path)
        }
    }

    private fun saved(): StarfallCampaign {
        val nbt = NbtIo.readCompressed(file.toFile())
        assertTrue(nbt.getInt("DataVersion") > 0)
        val loaded = StarfallData.load(nbt.getCompound("data"))
        assertTrue(loaded.writable)
        return loaded.campaigns.getValue(owner)
    }

    private fun claim(previousId: UUID? = previous): StarfallTransfer {
        c.loot[index] = 67
        assertEquals(Notice.CLAIMED, c.claim(index) { r, n -> r == Reward.DEBRIS && n == 64 })
        return StarfallTransfer(token, previousId, Reward.DEBRIS, 64)
    }

    @Test fun failedInitialCheckpointRollsBackBeforeTouchingSlotsAndKeepsDirty() {
        val transfer = claim()
        Files.writeString(file.parent, "occupied")
        assertEquals(Notice.STORAGE, transfer.commit(c, { data.checkpoint(file) }, { fail("granted without debit") }))
        assertEquals(67, c.loot[index])
        assertNull(c.pending)
        assertEquals(0L, c.revision)
        data.save(file.toFile())
        assertTrue(data.isDirty)
        assertEquals("occupied", Files.readString(file.parent))
        val valid = root.resolve("retry.dat")
        data.save(valid.toFile())
        assertFalse(data.isDirty)
        assertTrue(Files.size(valid) > 0)
    }

    @Test fun failedResearchCheckpointRestoresPointsLevelAndRevisionBeforeWritingPrediction() {
        c.points = 9
        c.tech[Tech.RANGE.ordinal] = 2
        data.checkpoint(file)
        assertEquals(Notice.LEARNED, c.learn(Tech.RANGE.ordinal) { true })
        val transfer = StarfallTransfer(token, previous, null, 3)
        assertEquals(Notice.STORAGE, transfer.commit(c, { throw IOException("first write") }) {
            fail("prediction changed before the chart was written")
        })
        assertNull(c.pending)
        assertEquals(0L, c.revision)
        assertEquals(9, c.points)
        assertEquals(2, c.level(Tech.RANGE))
        assertEquals(NbtIo.readCompressed(file.toFile()).getCompound("data"), data.save(CompoundTag()))
    }

    @Test fun interruptedClaimUsesLoadedReceiptAndNeverReplaysPlayerInventory() {
        val transfer = claim()
        assertEquals(Notice.PENDING, transfer.commit(c, { data.checkpoint(file) }, { throw IOException("fault") }))
        val before = saved()
        before.loot[index] += 2
        assertTrue(transfer.resolve(before, previous))
        assertEquals(69, before.loot[index])
        assertFalse(transfer.resolve(before, previous))
        val after = saved()
        assertTrue(transfer.resolve(after, token))
        assertEquals(3, after.loot[index])
        assertFalse(transfer.resolve(after, token))
        assertFalse(transfer.resolve(after, previous))
        val unrelated = saved()
        assertFalse(transfer.resolve(unrelated, null))
        assertFalse(transfer.resolve(unrelated, UUID(4, 7)))
        assertEquals(transfer, unrelated.pending)
        assertEquals(3, unrelated.loot[index])
    }

    @Test fun hostWithoutEmbeddedPlayerReadsTheFirstPlayerWriteEvenBeforeLevelDatIsReplaced() {
        val transfer = claim(null)
        val original = playerImage()
        seedFiles(original, embedded = false)
        val stack = item(debris, 64)
        val staged = transfer.stagePlayer(original, mapOf(0 to stack))
        assertEquals(playerImage(), original)
        assertEquals(item(debris, 64), stack)
        assertEquals(inventory(original) + (0 to stack), inventory(staged))
        val result = transfer.commit(c, { data.checkpoint(file) }) {
            val before = saved()
            assertTrue(transfer.resolve(before, receipt(loadedPlayer())))
            assertEquals(67, before.loot[index])
            writePlayer(staged) { path ->
                val level = NbtIo.readCompressed(levelFile.toFile()).getCompound("Data")
                assertEquals(path == levelFile, level.contains("Player"))
                assertEquals(staged, loadedPlayer())
                assertEquals(token, receipt(loadedPlayer()))
                val interrupted = saved()
                assertTrue(transfer.resolve(interrupted, receipt(loadedPlayer())))
                assertEquals(3, interrupted.loot[index])
            }
        }
        assertEquals(Notice.CLAIMED, result)
        assertEquals(staged, loadedPlayer(host = false))
        data.checkpoint(file)
        assertNull(saved().pending)
        assertEquals(3, saved().loot[index])
    }

    @Test fun interruptedSecondClaimKeepsTheCompletedFirstClaimAndUsesThePlayerThatLoaded() {
        val original = playerImage()
        seedFiles(original, embedded = true)
        val first = claim(null).copy(id = previous)
        val a = first.stagePlayer(original, mapOf(0 to item(debris, 64)))
        assertEquals(Notice.CLAIMED, first.commit(c, { data.checkpoint(file) }) { writePlayer(a) })
        assertEquals(previous, receipt(loadedPlayer()))
        assertEquals(a, loadedPlayer(host = false))
        assertNull(c.pending)
        assertEquals(3, c.loot[index])

        // The next debit supersedes the first checkpoint even when no world autosave occurred in between.
        assertEquals(Notice.CLAIMED, c.claim(index) { r, n -> r == Reward.DEBRIS && n == 3 })
        val second = StarfallTransfer(token, previous, Reward.DEBRIS, 3)
        val b = second.stagePlayer(a, mapOf(1 to item(debris, 3)))
        assertEquals(Notice.PENDING, second.commit(c, { data.checkpoint(file) }) {
            writePlayer(b) { if (it == playerFile) throw IOException("interrupted before level.dat") }
        })
        assertEquals(a, loadedPlayer())
        assertEquals(b, loadedPlayer(host = false))
        assertEquals(inventory(a) + (1 to item(debris, 3)), inventory(b))
        val host = saved()
        assertEquals(second, host.pending)
        assertFalse(first.resolve(host, previous))
        assertTrue(second.resolve(host, receipt(loadedPlayer())))
        assertEquals(3, host.loot[index])
        assertFalse(second.resolve(host, previous))
        val standalone = saved()
        assertTrue(second.resolve(standalone, receipt(loadedPlayer(host = false))))
        assertEquals(0, standalone.loot[index])
        assertFalse(second.resolve(standalone, token))
    }

    @Test fun embeddedCurrentReceiptTakesPriorityOverAStalePlayerFileAndSurvivesCompaction() {
        val original = playerImage(previous)
        seedFiles(original, embedded = true)
        val transfer = claim()
        val staged = transfer.stagePlayer(original, mapOf(0 to item(debris, 64)))
        assertEquals(Notice.CLAIMED, transfer.commit(c, { data.checkpoint(file) }) { writePlayer(staged) })
        MachineSaveFiles.writeAtomic(playerFile, original)
        assertEquals(previous, receipt(loadedPlayer(host = false)))
        assertEquals(token, receipt(loadedPlayer()))
        val recovered = StarfallData.load(NbtIo.readCompressed(file.toFile()).getCompound("data"))
        val chart = recovered.campaigns.getValue(owner)
        val authoritative = loadedPlayer()
        writePlayer(authoritative)
        assertTrue(transfer.resolve(chart, receipt(authoritative)))
        recovered.checkpoint(file)
        assertEquals(staged, loadedPlayer(host = false))
        assertEquals(staged, loadedPlayer())
        assertNull(saved().pending)
        assertEquals(3, saved().loot[index])
    }

    @Test fun stageRefusesMissingOrMismatchedPreviousReceiptWithoutChangingPlayer() {
        val transfer = claim()
        for (id in listOf(null, token, UUID(55, 66))) {
            val player = playerImage(id)
            assertThrows(IllegalArgumentException::class.java) {
                transfer.stagePlayer(player, mapOf(0 to item(debris, 64)))
            }
            assertEquals(playerImage(id), player)
        }
    }

    @Test fun predictionAndResearchPointsFollowTheSameReceipt() {
        c.points = 9
        c.tech[Tech.RANGE.ordinal] = 2
        assertEquals(Notice.LEARNED, c.learn(Tech.RANGE.ordinal) { true })
        val transfer = StarfallTransfer(token, previous, null, 3)
        val original = playerImage(previous)
        original.getList("Inventory", Tag.TAG_COMPOUND.toInt()).add(
            item("gt_shanhai:starfall_prediction", 1).apply { putByte("Slot", 5) })
        val snapshot = original.copy()
        seedFiles(original, embedded = true)
        val staged = transfer.stagePlayer(original, mapOf(5 to null))
        assertEquals(snapshot, original)
        assertEquals(inventory(snapshot) - 5, inventory(staged))
        assertEquals(Notice.PENDING, transfer.commit(c, { data.checkpoint(file) }) {
            writePlayer(staged) { if (it == playerFile) throw IOException("interrupted before level.dat") }
        })
        val before = saved()
        assertEquals(snapshot, loadedPlayer())
        assertTrue(transfer.resolve(before, receipt(loadedPlayer())))
        assertEquals(9, before.points)
        assertEquals(2, before.level(Tech.RANGE))
        assertFalse(transfer.resolve(before, previous))
        val after = saved()
        assertEquals(staged, loadedPlayer(host = false))
        assertTrue(transfer.resolve(after, receipt(loadedPlayer(host = false))))
        assertEquals(6, after.points)
        assertEquals(3, after.level(Tech.RANGE))
        val invalid = data.save(CompoundTag())
        invalid.getList("operators", Tag.TAG_COMPOUND.toInt()).getCompound(0)
            .getCompound("transfer").putInt("amount", 4)
        val loaded = StarfallData.load(invalid)
        assertFalse(loaded.writable)
        assertEquals(invalid, loaded.save(CompoundTag()))
    }

    @Test fun oldRecordsWithoutReceiptsRoundTripAndUnknownTransferKindsStayReadOnly() {
        val old = data.save(CompoundTag())
        assertTrue(StarfallData.load(old).writable)
        assertEquals(old, StarfallData.load(old).save(CompoundTag()))
        c.pending = claim()
        for (malformed in listOf<(CompoundTag) -> Unit>(
            { it.putString("kind", "FUTURE") }, { it.putUUID("previous", token) },
            { it.putInt("amount", 65) }, { it.remove("id") })) {
            val bad = data.save(CompoundTag())
            malformed(bad.getList("operators", Tag.TAG_COMPOUND.toInt()).getCompound(0).getCompound("transfer"))
            assertFalse(StarfallData.load(bad).writable)
        }
    }
}
