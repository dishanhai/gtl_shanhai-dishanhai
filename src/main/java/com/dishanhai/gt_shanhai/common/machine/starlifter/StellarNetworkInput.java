package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.config.Actionable;
import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.IStorageMounts;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import com.dishanhai.gt_shanhai.api.ae2.IExternallyPersistedStorage;
import com.dishanhai.gt_shanhai.common.machine.part.MEDiskHatchPartMachine;
import com.dishanhai.gt_shanhai.common.machine.part.MEStellarStockPartMachine;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** Uses ME stores whose backing block entities can be committed with the stellar ledger. */
final class StellarNetworkInput {
    private record Mount(BlockEntity owner, MEStorage storage, int priority) {}

    private StellarNetworkInput() {}

    static long drain(StarLifterControllerMachine controller, AEKey key, long requested, StellarPortJournal journal) {
        long remaining = requested;
        var visited = new HashSet<IGrid>();
        for (var part : controller.getParts()) {
            if (!(part instanceof MEStellarStockPartMachine hatch) || !hatch.stocks(key)
                    || !hatch.getMainNode().isActive()) continue;
            var grid = hatch.getMainNode().getGrid();
            if (grid == null || !visited.add(grid)) continue;
            var source = hatch.getActionSource();
            long extracted = 0;
            try {
                for (var mount : mounts(grid, controller.getLevel())) {
                    long moved = extract(mount, source, key, remaining, journal);
                    extracted += moved;
                    remaining -= moved;
                    if (remaining == 0) return requested;
                }
            } finally {
                if (extracted > 0) grid.getStorageService().invalidateCache();
            }
        }
        return requested - remaining;
    }

    private static List<Mount> mounts(IGrid grid, Level level) {
        var mounts = new ArrayList<Mount>();
        for (var type : grid.getMachineClasses()) {
            if (BlockEntity.class.isAssignableFrom(type) && IChestOrDrive.class.isAssignableFrom(type)
                    && IStorageProvider.class.isAssignableFrom(type)) {
                for (var machine : grid.getActiveMachines(type)) {
                    add(mounts, level, (BlockEntity) machine, (IStorageProvider) machine);
                }
            } else if (MEDiskHatchPartMachine.class.isAssignableFrom(type)) {
                for (var machine : grid.getActiveMachines(type)) {
                    var disk = (MEDiskHatchPartMachine) machine;
                    add(mounts, level, (BlockEntity) disk.getHolder(), disk);
                }
            }
        }
        mounts.sort(Comparator.comparingInt(Mount::priority));
        return mounts;
    }

    private static void add(List<Mount> mounts, Level level, BlockEntity owner, IStorageProvider provider) {
        if (owner.getLevel() != level || owner.isRemoved()) return;
        IStorageMounts target = (storage, priority) -> mounts.add(new Mount(owner, storage, priority));
        if (provider instanceof MEDiskHatchPartMachine disk) {
            disk.mountChunkStoredInventories(target);
        } else if (provider instanceof IChestOrDrive drive) {
            provider.mountInventories((storage, priority) -> {
                if (isChunkStored(drive, storage)) target.mount(storage, priority);
            });
        }
    }

    private static boolean isChunkStored(IChestOrDrive drive, MEStorage storage) {
        for (int slot = 0; slot < drive.getCellCount(); slot++) {
            if (drive.getCellInventory(slot) != storage) continue;
            var cell = drive.getOriginalCellInventory(slot);
            return cell != null && !(cell instanceof IExternallyPersistedStorage);
        }
        return false;
    }

    private static long extract(Mount mount, IActionSource source, AEKey key, long requested, StellarPortJournal journal) {
        long available = mount.storage().extract(key, requested, Actionable.SIMULATE, source);
        if (available == 0) return 0;
        if (available < 0 || available > requested) throw new IllegalStateException("Invalid stellar ME input quote");
        journal.watch(mount.owner());
        long moved = mount.storage().extract(key, available, Actionable.MODULATE, source);
        if (moved < 0 || moved > available) throw new IllegalStateException("Invalid stellar ME input receipt");
        if (moved > 0) journal.recordChunkSource(mount.owner());
        return moved;
    }
}
