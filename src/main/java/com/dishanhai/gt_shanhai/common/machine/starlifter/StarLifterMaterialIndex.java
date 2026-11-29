package com.dishanhai.gt_shanhai.common.machine.starlifter;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

/** Maintained with the same formed structure and changed-cell callback as the pattern cache. */
final class StarLifterMaterialIndex {
    private final byte[] tiers = new byte[StarLifterMaterialLayout.size()];
    private final int[] ringCounts = new int[StarLifterMaterialLayout.FIXED_START * 4];
    private final Long2ByteOpenHashMap alternatives = new Long2ByteOpenHashMap();
    private boolean dirty;

    StarLifterMaterialIndex(ServerLevel level, StarLifterInstallation installation, int controllerTier) {
        alternatives.defaultReturnValue((byte) 1);
        Arrays.fill(tiers, 0, StarLifterMaterialLayout.FIXED_START, (byte) 1);
        var controller = installation.controllerPosition();
        var positions = StarLifterMaterialLayout.positions();
        for (var cursor = positions.long2IntEntrySet().fastIterator(); cursor.hasNext();) {
            var entry = cursor.next();
            long packed = entry.getLongKey();
            int slot = entry.getIntValue();
            var pos = StarLifterStructure.materialWorld(installation, BlockPos.of(packed));
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            int tier = pos.equals(controller) ? controllerTier : tier(chunk == null ? null : chunk.getBlockState(pos), slot);
            if (slot < StarLifterMaterialLayout.FIXED_START) {
                ringCounts[slot * 4 + tier - 1]++;
                if (tier != 1) alternatives.put(packed, (byte) tier);
            } else {
                tiers[slot] = (byte) tier;
            }
        }
        for (int i = 0; i < StarLifterMaterialLayout.FIXED_START; i++) updateRing(i);
    }

    void changed(StarLifterInstallation installation, BlockPos pos, BlockState state) {
        long local = StarLifterStructure.materialLocal(installation, pos).asLong();
        int slot = StarLifterMaterialLayout.positions().get(local);
        if (slot < 0) return;
        int next = tier(state, slot);
        if (slot >= StarLifterMaterialLayout.FIXED_START) {
            set(slot, next);
            return;
        }
        byte before = alternatives.get(local);
        if (before == next) return;
        if (next == 1) alternatives.remove(local);
        else alternatives.put(local, (byte) next);
        ringCounts[slot * 4 + before - 1]--;
        ringCounts[slot * 4 + next - 1]++;
        updateRing(slot);
    }

    StarLifterMaterialState snapshot(StarLifterMaterialState previous, StarLifterInstallation installation,
                                    int controllerTier, int networkTier, long tick) {
        int slot = StarLifterMaterialLayout.positions().get(
                StarLifterStructure.materialLocal(installation, installation.controllerPosition()).asLong());
        set(slot, controllerTier);
        if (!dirty && previous != null && previous.networkTier() == networkTier) return previous;
        dirty = false;
        return previous == null ? StarLifterMaterialState.initial(tiers, networkTier, tick)
                : previous.update(tiers, networkTier, tick);
    }

    private void set(int slot, int tier) {
        if (tiers[slot] == tier) return;
        tiers[slot] = (byte) tier;
        dirty = true;
    }

    private void updateRing(int slot) {
        // A generated sector can represent several template parts. Give it their lowest real tier.
        for (int tier = 1; tier <= 4; tier++) {
            if (ringCounts[slot * 4 + tier - 1] == 0) continue;
            set(slot, tier);
            return;
        }
        set(slot, 1);
    }

    private static int tier(BlockState state, int slot) {
        return state != null && state.hasProperty(StellarTierBlock.TIER) ? state.getValue(StellarTierBlock.TIER)
                : slot < StarLifterMaterialLayout.FIXED_START ? 1 : 0;
    }
}
