package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumMinerHatch;
import com.dishanhai.gt_shanhai.common.machine.part.CosmicCleanGravityMaintenanceHatchMachine;
import com.dishanhai.gt_shanhai.common.machine.part.DShanhaiDivergenceEngineMachine;
import com.dishanhai.gt_shanhai.common.machine.part.DShanhaiMaintenanceHatchMachine;
import com.dishanhai.gt_shanhai.common.machine.part.DShanhaiOverclockHatchMachine;
import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import com.dishanhai.gt_shanhai.common.machine.part.LogicalComputeHatchMachine;
import com.dishanhai.gt_shanhai.common.machine.part.ProgrammableHatchPartMachine;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudAECoreMachine;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

/** Local settings only. Existing Jade providers own network, inventory and controller readings. */
public enum HatchJadeData implements IServerDataProvider<BlockAccessor> {
    INSTANCE;

    static final ResourceLocation ID = new ResourceLocation("gt_shanhai", "hatch");
    static final String DATA = "gtShanhaiHatch";

    @Override public ResourceLocation getUid() { return ID; }

    @Override
    public void appendServerData(CompoundTag root, BlockAccessor accessor) {
        if (!(accessor.getLevel() instanceof ServerLevel level) || accessor.isFakeBlock()
                || !(accessor.getBlockEntity() instanceof MetaMachineBlockEntity holder)
                || holder.isRemoved() || holder.getLevel() != level || !holder.getBlockPos().equals(accessor.getPosition())
                || !(holder.getMetaMachine() instanceof MultiblockPartMachine part)) return;
        var definition = part.getDefinition();
        var id = definition.getId();
        var guide = HatchGuide.find(id);
        if (guide == null || accessor.getBlock() != definition.getBlock()) return;

        var tag = new CompoundTag();
        tag.putString("dimension", level.dimension().location().toString());
        tag.putString("id", id.toString());
        tag.putLong("pos", holder.getBlockPos().asLong());
        if (!standalone(guide)) tag.putBoolean("installed", part.isFormed());
        if (part instanceof LogicalComputeHatchMachine compute) {
            tag.putBoolean("compute", compute.isComputationBypassEnabled());
        } else if (part instanceof DShanhaiOverclockHatchMachine clock) {
            tag.putLong("divisor", clock.getConfiguredDivisor());
        } else if (part instanceof DShanhaiDivergenceEngineMachine engine) {
            var slots = engine.controlSlots();
            tag.putInt("parallel", engine.getCurrentParallel());
            tag.putInt("threads", engine.getThreadCount());
            tag.putInt("parallelLimit", slots.parallelLimit());
            tag.putInt("threadLimit", slots.threadLimit());
            tag.putBoolean("parallelOn", slots.parallelEnabled());
            tag.putBoolean("threadOn", slots.threadEnabled());
        } else if (part instanceof CosmicCleanGravityMaintenanceHatchMachine clean) {
            tag.putBoolean("batch", clean.isBatchModeEnabled());
        } else if (part instanceof ProgrammableHatchPartMachine program) {
            String type = program.getConfiguredRecipeTypeId();
            boolean follow = ProgrammableHatchPartMachine.HATCH_COMBINED_ID.equals(type);
            tag.putBoolean("follow", follow);
            if (!follow && recipeType(type)) tag.putString("type", type);
        } else if (part instanceof MillenniumMinerHatch miner) {
            tag.putInt("boards", miner.boards());
        } else if (part instanceof DShanhaiMaintenanceHatchMachine hub) {
            tag.putLong("hubCapacity", hub.getRecipeThreadCapacity());
        } else if (part instanceof StellarCloudAECoreMachine cloud) {
            var node = cloud.getMainNode().getNode();
            if (node != null) tag.putBoolean("active", node.isActive());
        }
        root.put(DATA, tag);
    }

    /** Inspect live block entities only. A normal lookup can load chunks or unpack a pending block entity. */
    static @Nullable MetaMachine loadedMachine(ServerLevel level, BlockPos pos) {
        if (!level.isInWorldBounds(pos)) return null;
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        var entity = chunk.getBlockEntities().get(pos);
        if (!(entity instanceof IMachineBlockEntity holder) || entity.isRemoved() || entity.getLevel() != level
                || !entity.getBlockPos().equals(pos)) return null;
        return holder.getMetaMachine();
    }

    static boolean matches(CompoundTag root, String dimension, ResourceLocation id, BlockPos pos) {
        if (root == null || dimension == null || id == null || pos == null || !root.contains(DATA, Tag.TAG_COMPOUND)) {
            return false;
        }
        var tag = root.getCompound(DATA);
        return dimension.equals(tag.getString("dimension")) && id.toString().equals(tag.getString("id"))
                && tag.contains("pos", Tag.TAG_LONG) && pos.asLong() == tag.getLong("pos");
    }

    /** Reject stale target data and numeric coercions before Jade can turn missing readings into zero. */
    static @Nullable CompoundTag read(CompoundTag root, String dimension, ResourceLocation id, BlockPos pos) {
        if (!matches(root, dimension, id, pos)) return null;
        var tag = root.getCompound(DATA);
        var guide = HatchGuide.find(id);
        if (guide == null) return null;
        if (standalone(guide)) return tag.size() == 3 ? tag : null;
        if (!flag(tag, "installed")) return null;
        int extras = tag.size() - 4; // dimension, id, pos and installed
        boolean valid = switch (guide.kind()) {
            case COMPUTE -> extras == 1 && flag(tag, "compute");
            case CLEAN -> extras == 1 && flag(tag, "batch");
            case CLOUD -> extras == 0 || extras == 1 && flag(tag, "active");
            case OVERCLOCK -> extras == 1 && tag.contains("divisor", Tag.TAG_LONG)
                    && tag.getLong("divisor") >= 2
                    && tag.getLong("divisor") <= DShanhaiOverclockHatchMachine.getMaxDivisorForTier(guide.tier());
            case DIVERGENCE -> extras == 6 && flag(tag, "parallelOn") && flag(tag, "threadOn")
                    && control(tag, "parallel", "parallelLimit", tag.getBoolean("parallelOn"), 1,
                            DShanhaiDivergenceEngineMachine.PARALLEL_PER_ITEM)
                    && control(tag, "threads", "threadLimit", tag.getBoolean("threadOn"), 0,
                            DShanhaiDivergenceEngineMachine.THREADS_PER_SEED);
            case PROGRAM -> flag(tag, "follow") && (extras == 1 || extras == 2 && !tag.getBoolean("follow")
                    && tag.contains("type", Tag.TAG_STRING) && recipeType(tag.getString("type")));
            case MINER -> extras == 1 && tag.contains("boards", Tag.TAG_INT)
                    && tag.getInt("boards") >= 0 && tag.getInt("boards") <= MillenniumMinerHatch.BOARD_SLOTS;
            case HUB -> extras == 1 && tag.contains("hubCapacity", Tag.TAG_LONG) && tag.getLong("hubCapacity") >= 1;
            default -> extras == 0;
        };
        return valid ? tag : null;
    }

    private static boolean control(CompoundTag tag, String current, String maximum, boolean enabled,
                                   int idle, int perItem) {
        if (!tag.contains(current, Tag.TAG_INT) || !tag.contains(maximum, Tag.TAG_INT)) return false;
        int value = tag.getInt(current), limit = tag.getInt(maximum);
        if (limit < 0 || limit > 64 * perItem || limit % perItem != 0) return false;
        return enabled && limit > 0 ? value >= idle && value <= limit : value == idle;
    }

    private static boolean standalone(HatchGuide guide) {
        return guide.kind() == HatchGuide.Kind.SYNTHESIS;
    }

    static boolean flag(CompoundTag tag, String key) {
        return tag.contains(key, Tag.TAG_BYTE) && (tag.getByte(key) == 0 || tag.getByte(key) == 1);
    }

    private static boolean recipeType(String value) {
        if (value.length() > 256 || ProgrammableHatchPartMachine.HATCH_COMBINED_ID.equals(value)) return false;
        var id = ResourceLocation.tryParse(value);
        return id != null && !id.getPath().isEmpty() && value.equals(id.toString());
    }
}
