package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.config.Actionable;
import appeng.api.implementations.blockentities.IChestOrDrive;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import com.dishanhai.gt_shanhai.api.ae2.IExternallyPersistedStorage;
import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayInventory;
import com.dishanhai.gt_shanhai.common.machine.part.MEDiskHatchPartMachine;
import com.dishanhai.gt_shanhai.common.machine.part.MEStellarStockPartMachine;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** Uses ME stores whose backing data can be committed with the stellar ledger. */
final class StellarNetworkInput {
    record Mount(BlockEntity owner, MEStorage storage, int priority, SuperDiskArrayInventory array) {}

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
                for (var mount : mounts(grid, (ServerLevel) controller.getLevel(), false)) {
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

    static List<Mount> mounts(IGrid grid, ServerLevel level, boolean construction) {
        var mounts = new ArrayList<Mount>();
        for (var type : grid.getMachineClasses()) {
            if (BlockEntity.class.isAssignableFrom(type) && IChestOrDrive.class.isAssignableFrom(type)
                    && IStorageProvider.class.isAssignableFrom(type)) {
                for (var machine : grid.getActiveMachines(type)) {
                    add(mounts, level, construction, (BlockEntity) machine, (IStorageProvider) machine);
                }
            } else if (MEDiskHatchPartMachine.class.isAssignableFrom(type)) {
                for (var machine : grid.getActiveMachines(type)) {
                    var disk = (MEDiskHatchPartMachine) machine;
                    add(mounts, level, construction, (BlockEntity) disk.getHolder(), disk);
                }
            }
        }
        mounts.sort(Comparator.comparingInt(Mount::priority));
        return mounts;
    }

    private static void add(List<Mount> mounts, ServerLevel level, boolean construction,
                            BlockEntity owner, IStorageProvider provider) {
        if (owner.isRemoved() || !(owner.getLevel() instanceof ServerLevel storageLevel)
                || (construction ? storageLevel.getServer() != level.getServer() : storageLevel != level)) return;
        if (provider instanceof MEDiskHatchPartMachine disk) {
            if (construction) {
                disk.mountConstructionInventories((storage, priority, array) ->
                        mounts.add(new Mount(owner, storage, priority, array)));
            } else {
                disk.mountChunkStoredInventories((storage, priority) ->
                        mounts.add(new Mount(owner, storage, priority, null)));
            }
        } else if (provider instanceof IChestOrDrive drive) {
            provider.mountInventories((storage, priority) -> {
                for (int slot = 0; slot < drive.getCellCount(); slot++) {
                    if (drive.getCellInventory(slot) != storage) continue;
                    var cell = drive.getOriginalCellInventory(slot);
                    if (cell instanceof SuperDiskArrayInventory array) {
                        if (construction && array.recoverableStorageId() != null) {
                            mounts.add(new Mount(owner, storage, priority, array));
                        }
                    } else if (cell != null && !(cell instanceof IExternallyPersistedStorage)) {
                        mounts.add(new Mount(owner, storage, priority, null));
                    }
                    break;
                }
            });
        }
    }

    static long extract(Mount mount, IActionSource source, AEKey key, long requested, StellarPortJournal journal) {
        long available = mount.storage().extract(key, requested, Actionable.SIMULATE, source);
        if (available == 0) return 0;
        if (available < 0 || available > requested) throw new IllegalStateException("Invalid stellar ME input quote");
        journal.watch(mount.owner());
        var array = mount.array();
        if (array != null) journal.watchVirtualCell(array.captureAmountRestore((AEItemKey) key));
        long moved = mount.storage().extract(key, available, Actionable.MODULATE, source);
        if (moved < 0 || moved > available) throw new IllegalStateException("Invalid stellar ME input receipt");
        if (moved > 0) {
            if (array != null) array.persist();
            journal.recordChunkSource(mount.owner());
        }
        return moved;
    }
}
