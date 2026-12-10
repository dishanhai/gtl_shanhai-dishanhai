package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.api.ae.DShanhaiVirtualCellSavedData;
import com.dishanhai.gt_shanhai.mixin.replay.ShanhaiChunkStorageAccessor;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.hepdd.gtmthings.api.misc.WirelessEnergyManager;
import com.hepdd.gtmthings.data.WirelessEnergySavaedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.IOWorker;

import java.math.BigInteger;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Port transfers run on the server thread. The ledger persists their after-images before
 * the affected chunks, player and wireless energy data are saved.
 */
final class StellarPortJournal implements AutoCloseable {
    private final LinkedHashMap<BlockEntity, CompoundTag> before = new LinkedHashMap<>();
    private final LinkedHashMap<UUID, BigInteger> wirelessBefore = new LinkedHashMap<>();
    private final LinkedHashMap<ServerLevel, LinkedHashSet<ChunkPos>> changedBlocks = new LinkedHashMap<>();
    private final ArrayList<Runnable> rollback = new ArrayList<>();
    private final ArrayList<Runnable> virtualCellRollback = new ArrayList<>();
    private ServerPlayer player;
    private StarLifterWorld.CaptureReserve classicReserve;
    private boolean checkpoint;
    private boolean portReceipt;
    private boolean committed;

    void checkpoint() { checkpoint = true; }
    boolean requiresCheckpoint() { return checkpoint; }
    void portReceipt() { checkpoint = portReceipt = true; }
    boolean hasPortReceipt() { return portReceipt; }

    void watchUpgrade(ServerLevel level, ServerPlayer player, BlockPos changedBlock, Runnable restore) {
        if (player != null) this.player = player;
        if (changedBlock != null) recordChunk(level, changedBlock);
        rollback.add(restore);
        checkpoint();
    }

    void undoLastUpgrade() { rollback.removeLast().run(); }

    ServerPlayer player() { return player; }

    void watchClassicReserve(ServerLevel level, ServerPlayer player, StarLifterWorld.CaptureReserve reserve, Runnable restoreInventory) {
        long spent = reserve.spent();
        int blocked = reserve.blockedCost();
        watchUpgrade(level, player, null, () -> {
            restoreInventory.run();
            reserve.restore(spent, blocked);
        });
        classicReserve = reserve;
    }

    CompoundTag snapshotClassicReserve(ServerLevel level) {
        return classicReserve == null ? null : classicReserve.afterImage(level);
    }

    void markClassicReserveSaved() {
        if (classicReserve != null) classicReserve.markSaved();
    }

    void watch(MetaMachine machine) {
        watch((BlockEntity) machine.getHolder());
    }

    void watch(BlockEntity entity) {
        before.computeIfAbsent(entity, BlockEntity::saveWithFullMetadata);
    }

    void recordChunkSource(BlockEntity entity) {
        recordChunk((ServerLevel) entity.getLevel(), entity.getBlockPos());
    }

    private void recordChunk(ServerLevel level, BlockPos position) {
        changedBlocks.computeIfAbsent(level, ignored -> new LinkedHashSet<>()).add(new ChunkPos(position));
    }

    void watchWireless(UUID account) {
        wirelessBefore.computeIfAbsent(account, WirelessEnergyManager::getUserEU);
    }

    void watchVirtualCell(Runnable restore) {
        virtualCellRollback.add(restore);
    }

    CompoundTag snapshotVirtualCells(ServerLevel level) {
        if (virtualCellRollback.isEmpty()) return null;
        var snapshot = new CompoundTag();
        snapshot.put("data", DShanhaiVirtualCellSavedData.get(level.getServer()).save(new CompoundTag()));
        snapshot.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        return snapshot;
    }

    CompoundTag snapshotWireless(ServerLevel level) {
        boolean changed = wirelessBefore.entrySet().stream()
                .anyMatch(entry -> !entry.getValue().equals(WirelessEnergyManager.getUserEU(entry.getKey())));
        if (!changed) return null;
        var snapshot = new CompoundTag();
        snapshot.put("data", WirelessEnergySavaedData.getOrCreate(level.getServer().overworld()).save(new CompoundTag()));
        snapshot.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        return snapshot;
    }

    ListTag snapshot() {
        before.forEach((entity, old) -> {
            if (old.equals(entity.saveWithFullMetadata())) return;
            entity.setChanged();
            recordChunkSource(entity);
        });
        var snapshots = new ListTag();
        changedBlocks.forEach((level, positions) -> {
            var chunks = new ListTag();
            for (var pos : positions) {
                var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
                if (chunk == null) throw new IllegalStateException("Stellar port chunk unloaded during transfer: " + pos);
                chunks.add(ChunkSerializer.write(level, chunk));
            }
            var group = new CompoundTag();
            group.putString("Dimension", level.dimension().location().toString());
            group.put("Chunks", chunks);
            snapshots.add(group);
        });
        return snapshots;
    }

    void committed() {
        committed = true;
    }

    @Override
    public void close() {
        if (committed) return;
        for (int i = rollback.size() - 1; i >= 0; i--) rollback.get(i).run();
        for (var restore : virtualCellRollback.reversed()) restore.run();
        // Two differently bound terminals can debit the same team account.
        wirelessBefore.reversed().forEach(WirelessEnergyManager::setUserEU);
        before.forEach((entity, old) -> {
            if (!old.equals(entity.saveWithFullMetadata())) {
                entity.load(old);
                entity.setChanged();
            }
        });
    }

    static void writeLive(Map<ServerLevel, ListTag> targets) {
        var workers = new LinkedHashMap<IOWorker, ListTag>();
        targets.forEach((level, snapshots) -> {
            var worker = ((ShanhaiChunkStorageAccessor) level.getChunkSource().chunkMap).shanhai$getWorker();
            workers.put(worker, snapshots);
        });
        submitChunkWrites(workers).join();
    }

    // Dimensions have independent region workers. Start all writes, but do not allow the
    // caller to clear the durable redo record until every storage worker has synced.
    static CompletableFuture<Void> submitChunkWrites(Map<IOWorker, ListTag> workers) {
        var flushes = workers.entrySet().stream()
                .map(entry -> writeChunks(entry.getKey(), entry.getValue()))
                .toArray(CompletableFuture[]::new);
        return CompletableFuture.allOf(flushes);
    }

    static void writeBeforeWorldLoad(Path directory, ListTag snapshots) throws java.io.IOException {
        try (var worker = new RecoveryWorker(directory)) {
            writeChunks(worker, snapshots).join();
        }
    }

    private static CompletableFuture<Void> writeChunks(IOWorker worker, ListTag snapshots) {
        var writes = snapshots.stream().map(CompoundTag.class::cast)
                .map(tag -> worker.store(new ChunkPos(tag.getInt("xPos"), tag.getInt("zPos")), tag))
                .toArray(CompletableFuture[]::new);
        return CompletableFuture.allOf(writes).thenCompose(ignored -> worker.synchronize(true));
    }

    private static final class RecoveryWorker extends IOWorker {
        RecoveryWorker(Path directory) {
            super(directory, true, "StellarPortRecovery");
        }
    }
}
