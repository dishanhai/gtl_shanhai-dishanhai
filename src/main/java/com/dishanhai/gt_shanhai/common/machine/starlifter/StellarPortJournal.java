package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.mixin.replay.ShanhaiChunkStorageAccessor;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.IOWorker;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;

/**
 * These transfers only mutate loaded, chunk-owned block entities on the server thread.
 * The ledger persists their chunk after-images before any of the live chunks can be saved.
 */
final class StellarPortJournal implements AutoCloseable {
    private final LinkedHashMap<BlockEntity, CompoundTag> before = new LinkedHashMap<>();
    private boolean committed;

    void watch(MetaMachine machine) {
        var entity = (BlockEntity) machine.getHolder();
        before.computeIfAbsent(entity, BlockEntity::saveWithFullMetadata);
    }

    ListTag snapshot(ServerLevel level) {
        var positions = new LinkedHashSet<ChunkPos>();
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
        if (!committed) before.forEach((entity, old) -> {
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
