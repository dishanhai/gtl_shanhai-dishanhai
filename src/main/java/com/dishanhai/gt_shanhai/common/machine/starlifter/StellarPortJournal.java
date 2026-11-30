package com.dishanhai.gt_shanhai.common.machine.starlifter;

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
import java.util.UUID;

/**
 * Port transfers run on the server thread. The ledger persists their after-images before
 * the affected chunks, player and wireless energy data are saved.
 */
final class StellarPortJournal implements AutoCloseable {
    private final LinkedHashMap<BlockEntity, CompoundTag> before = new LinkedHashMap<>();
    private final LinkedHashMap<UUID, BigInteger> wirelessBefore = new LinkedHashMap<>();
    private final LinkedHashSet<ChunkPos> changedBlocks = new LinkedHashSet<>();
    private final ArrayList<Runnable> rollback = new ArrayList<>();
    private ServerPlayer player;
    private boolean checkpoint;
    private boolean portReceipt;
    private boolean committed;

    void checkpoint() { checkpoint = true; }
    boolean requiresCheckpoint() { return checkpoint; }
    void portReceipt() { checkpoint = portReceipt = true; }
    boolean hasPortReceipt() { return portReceipt; }

    void watchUpgrade(ServerPlayer player, BlockPos changedBlock, Runnable restore) {
        this.player = player;
        if (changedBlock != null) changedBlocks.add(new ChunkPos(changedBlock));
        rollback.add(restore);
        checkpoint();
    }

    ServerPlayer player() { return player; }

    void watch(MetaMachine machine) {
        watch((BlockEntity) machine.getHolder());
    }

    void watch(BlockEntity entity) {
        before.computeIfAbsent(entity, BlockEntity::saveWithFullMetadata);
    }

    void recordChunkSource(BlockEntity entity) {
        changedBlocks.add(new ChunkPos(entity.getBlockPos()));
    }

    void watchWireless(UUID account) {
        wirelessBefore.computeIfAbsent(account, WirelessEnergyManager::getUserEU);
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

    ListTag snapshot(ServerLevel level) {
        var positions = new LinkedHashSet<>(changedBlocks);
        before.forEach((entity, old) -> {
            if (old.equals(entity.saveWithFullMetadata())) return;
            entity.setChanged();
            positions.add(new ChunkPos(entity.getBlockPos()));
        });
        var snapshots = new ListTag();
        for (var pos : positions) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) throw new IllegalStateException("Stellar port chunk unloaded during transfer: " + pos);
            snapshots.add(ChunkSerializer.write(level, chunk));
        }
        return snapshots;
    }

    void committed() {
        committed = true;
    }

    @Override
    public void close() {
        if (committed) return;
        for (int i = rollback.size() - 1; i >= 0; i--) rollback.get(i).run();
        // Two differently bound terminals can debit the same team account.
        wirelessBefore.reversed().forEach(WirelessEnergyManager::setUserEU);
        before.forEach((entity, old) -> {
            if (!old.equals(entity.saveWithFullMetadata())) {
                entity.load(old);
                entity.setChanged();
            }
        });
    }

    static void writeLive(ServerLevel level, ListTag snapshots) {
        var worker = ((ShanhaiChunkStorageAccessor) level.getChunkSource().chunkMap).shanhai$getWorker();
        writeChunks(worker, snapshots);
    }

    static void writeBeforeWorldLoad(Path directory, ListTag snapshots) throws java.io.IOException {
        try (var worker = new RecoveryWorker(directory)) {
            writeChunks(worker, snapshots);
        }
    }

    private static void writeChunks(IOWorker worker, ListTag snapshots) {
        for (var entry : snapshots) {
            var snapshot = (CompoundTag) entry;
            worker.store(new ChunkPos(snapshot.getInt("xPos"), snapshot.getInt("zPos")), snapshot).join();
        }
        worker.synchronize(true).join();
    }

    private static final class RecoveryWorker extends IOWorker {
        RecoveryWorker(Path directory) {
            super(directory, true, "StellarPortRecovery");
        }
    }
}
