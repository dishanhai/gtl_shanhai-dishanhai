package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.IOWorker;
import net.minecraft.world.level.chunk.storage.RegionFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.UUID;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;

class StellarPortJournalTest {
    @TempDir Path world;

    @Test
    void repeatedRecoveryReplacesTheVirtualCellStoreWithTheSameAfterImage() throws Exception {
        var directory = java.nio.file.Files.createDirectories(world.resolve("data"));
        var store = directory.resolve("gt_shanhai_virtual_cells.dat");
        var before = new CompoundTag();
        before.putInt("DataVersion", 3465);
        var data = new CompoundTag();
        data.putInt("BeforeDebit", 1);
        before.put("data", data);
        NbtIo.writeCompressed(before, store.toFile());

        var pending = new CompoundTag();
        StellarEvolutionSavedData.writeVirtualCellsAfterImage(directory, pending);
        assertEquals(before, NbtIo.readCompressed(store.toFile()));

        var after = before.copy();
        after.getCompound("data").remove("BeforeDebit");
        after.getCompound("data").put("cells", new ListTag());
        pending.put("VirtualCells", after);
        for (int attempt = 0; attempt < 2; attempt++) {
            StellarEvolutionSavedData.writeVirtualCellsAfterImage(directory, pending);
            assertEquals(after, NbtIo.readCompressed(store.toFile()));
        }

        pending.put("VirtualCells", new CompoundTag());
        assertThrows(java.io.IOException.class,
                () -> StellarEvolutionSavedData.writeVirtualCellsAfterImage(directory, pending));
        assertEquals(after, NbtIo.readCompressed(store.toFile()));
    }

    @Test
    void repeatedRecoveryWritesTheSamePlayerAndPreservesOtherWorldData() throws Exception {
        var id = UUID.randomUUID();
        var level = new CompoundTag();
        var data = new CompoundTag();
        data.putString("LevelName", "Star Lifter");
        data.put("Player", new CompoundTag());
        level.put("Data", data);
        NbtIo.writeCompressed(level, world.resolve("level.dat").toFile());
        var player = new CompoundTag();
        player.putInt("XpLevel", 11);
        var pending = new CompoundTag();
        pending.putUUID("Player", id);
        pending.put("PlayerData", player);
        pending.putBoolean("SingleplayerOwner", true);

        for (int attempt = 0; attempt < 2; attempt++) {
            StellarEvolutionSavedData.writePlayerAfterImage(world, pending);
            assertEquals(player, NbtIo.readCompressed(world.resolve("playerdata").resolve(id + ".dat").toFile()));
            var restoredLevel = NbtIo.readCompressed(world.resolve("level.dat").toFile()).getCompound("Data");
            assertEquals(player, restoredLevel.getCompound("Player"));
            assertEquals("Star Lifter", restoredLevel.getString("LevelName"));
        }
    }

    @Test
    void dedicatedPlayerRecoveryDoesNotRequireLevelDat() throws Exception {
        var id = UUID.randomUUID();
        var pending = new CompoundTag();
        pending.putUUID("Player", id);
        pending.put("PlayerData", new CompoundTag());
        StellarEvolutionSavedData.writePlayerAfterImage(world, pending);
        assertTrue(java.nio.file.Files.exists(world.resolve("playerdata").resolve(id + ".dat")));
        assertFalse(java.nio.file.Files.exists(world.resolve("level.dat")));
    }

    @Test
    void recoversChunkGroupsByDimensionAndReadsLegacyPendingRecords() throws Exception {
        var overworld = chunksAtSamePosition("controller");
        var nether = chunksAtSamePosition("drive");
        var pending = new CompoundTag();
        pending.putString("Dimension", "minecraft:overworld");
        pending.put("Chunks", overworld);
        assertEquals(java.util.Map.of(Level.OVERWORLD, overworld), StellarEvolutionSavedData.pendingChunks(pending));

        var groups = new ListTag();
        groups.add(chunkGroup("minecraft:overworld", overworld));
        groups.add(chunkGroup("minecraft:the_nether", nether));
        pending.put("ChunkDimensions", groups);
        var decoded = StellarEvolutionSavedData.pendingChunks(pending);
        assertEquals(java.util.Map.of(Level.OVERWORLD, overworld, Level.NETHER, nether), decoded);
        for (int attempt = 0; attempt < 2; attempt++) {
            StellarEvolutionSavedData.recoverChunkAfterImages(world, decoded);
            assertEquals("controller", readChunk(world.resolve("region")).getString("Kind"));
            assertEquals("drive", readChunk(world.resolve("DIM-1/region")).getString("Kind"));
        }
    }

    private static ListTag chunksAtSamePosition(String kind) {
        var chunk = new CompoundTag();
        chunk.putInt("xPos", 4);
        chunk.putInt("zPos", 8);
        chunk.putString("Kind", kind);
        var chunks = new ListTag();
        chunks.add(chunk);
        return chunks;
    }

    private static CompoundTag chunkGroup(String dimension, ListTag chunks) {
        var group = new CompoundTag();
        group.putString("Dimension", dimension);
        group.put("Chunks", chunks);
        return group;
    }

    private static CompoundTag readChunk(Path directory) throws Exception {
        try (var region = new RegionFile(directory.resolve("r.0.0.mca"), directory, true);
             var input = region.getChunkDataInputStream(new ChunkPos(4, 8))) {
            assertNotNull(input);
            return NbtIo.read(input);
        }
    }

    @Test
    void malformedPlayerReceiptLeavesEarlierChunkAndWirelessFilesUntouched() throws Exception {
        var pending = chunkGroup("minecraft:overworld", chunksAtSamePosition("uncommitted"));
        pending.putUUID("Player", UUID.randomUUID());
        var wireless = new CompoundTag();
        wireless.putInt("DataVersion", 3465);
        wireless.put("data", new CompoundTag());
        pending.put("WirelessEnergy", wireless);

        var dataDirectory = world.resolve("data");
        assertThrows(java.io.IOException.class, () -> StellarEvolutionSavedData.recoverPending(
                world, dataDirectory.resolve("ledger.dat"), pending));
        assertFalse(java.nio.file.Files.exists(world.resolve("region")));
        assertFalse(java.nio.file.Files.exists(dataDirectory.resolve("gtceu_wireless_energy.dat")));
    }

    @Test
    void classicReserveAndPlayerAfterImagesAreRecoveredTogetherAcrossRestarts() throws Exception {
        var id = UUID.randomUUID();
        var player = new CompoundTag();
        player.putInt("XpLevel", 33);
        var reserves = new CompoundTag();
        reserves.putInt("DataVersion", 3465);
        reserves.put("data", new CompoundTag());
        var classic = new CompoundTag();
        classic.putString("Dimension", "minecraft:the_nether");
        classic.put("SavedData", reserves);
        var pending = new CompoundTag();
        pending.putUUID("Player", id);
        pending.put("PlayerData", player);
        pending.put("ClassicReserves", classic);

        var ledger = world.resolve("data/ledger.dat");
        for (int attempt = 0; attempt < 2; attempt++) {
            assertEquals(0, StellarEvolutionSavedData.recoverPending(world, ledger, pending));
            assertEquals(reserves, NbtIo.readCompressed(world.resolve("DIM-1/data/gt_shanhai_star_lifters.dat").toFile()));
            assertEquals(player, NbtIo.readCompressed(world.resolve("playerdata").resolve(id + ".dat").toFile()));
        }
    }

    @Test
    void transferAndSettlementUseOneCheckpointFlag() {
        try (var journal = new StellarPortJournal()) {
            assertFalse(journal.requiresCheckpoint());
            journal.portReceipt();
            journal.portReceipt();
            journal.checkpoint();
            assertTrue(journal.requiresCheckpoint());
            assertTrue(journal.hasPortReceipt());
        }
    }

    @Test
    void liveDimensionWritesKeepTheTwoRegionAfterImagesDistinct() throws Exception {
        var firstDirectory = world.resolve("first");
        var secondDirectory = world.resolve("second");
        try (var first = new IOWorker(firstDirectory, true, "StellarTestFirst") {};
             var second = new IOWorker(secondDirectory, true, "StellarTestSecond") {}) {
            StellarPortJournal.submitChunkWrites(Map.of(
                    first, chunksAtSamePosition("controller"), second, chunksAtSamePosition("drive"))).join();
            assertEquals("controller", readChunk(firstDirectory).getString("Kind"));
            assertEquals("drive", readChunk(secondDirectory).getString("Kind"));
        }
    }

    @Test
    void liveDimensionWritesOverlapButWaitForEveryFlush() throws Exception {
        try (var first = new ControlledWorker(world.resolve("first"));
             var second = new ControlledWorker(world.resolve("second"))) {
            var all = StellarPortJournal.submitChunkWrites(Map.of(
                    first, chunksAtSamePosition("controller"), second, chunksAtSamePosition("drive")));
            assertEquals("controller", first.image.getString("Kind"));
            assertEquals("drive", second.image.getString("Kind"));
            assertFalse(first.syncRequested);
            assertFalse(second.syncRequested);
            first.stored.complete(null);
            second.stored.complete(null);
            assertTrue(first.syncRequested);
            assertTrue(second.syncRequested);
            first.synced.complete(null);
            assertFalse(all.isDone(), "one completed dimension must not retire the redo record");
            second.synced.complete(null);
            all.join();
        }
    }

    @Test
    void liveDimensionFailureDoesNotReportSuccess() throws Exception {
        try (var first = new ControlledWorker(world.resolve("first"));
             var second = new ControlledWorker(world.resolve("second"))) {
            var all = StellarPortJournal.submitChunkWrites(Map.of(
                    first, chunksAtSamePosition("controller"), second, chunksAtSamePosition("drive")));
            var failure = new IllegalStateException("region sync failed");
            first.stored.complete(null);
            second.stored.complete(null);
            first.synced.completeExceptionally(failure);
            assertFalse(all.isDone(), "even after failure the other dimension must finish syncing");
            second.synced.complete(null);
            assertSame(failure, assertThrows(CompletionException.class, all::join).getCause());
        }
    }

    private static final class ControlledWorker extends IOWorker {
        private final CompletableFuture<Void> stored = new CompletableFuture<>();
        private final CompletableFuture<Void> synced = new CompletableFuture<>();
        private CompoundTag image;
        private boolean syncRequested;

        private ControlledWorker(Path directory) {
            super(directory, true, "StellarTest");
        }

        @Override
        public CompletableFuture<Void> store(ChunkPos pos, CompoundTag tag) {
            assertEquals(new ChunkPos(4, 8), pos);
            assertNull(image);
            image = tag;
            return stored;
        }

        @Override
        public CompletableFuture<Void> synchronize(boolean sync) {
            assertTrue(sync);
            syncRequested = true;
            return synced;
        }
    }
}
