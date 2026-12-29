// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalMaterialPlayback;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Collection;
import java.util.List;

public final class OrbitalControllerBlockEntity extends MetaMachineBlockEntity {
    private static final java.util.Set<OrbitalControllerBlockEntity> VISIBLE =
            java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private CompoundTag telemetry = new CompoundTag();
    private VisualState visual;

    public record VisualState(BlockPos origin, long seed, String state, boolean formed, int stage, int load,
                              int extracted, int pending, long stateSince, long stageSince, long startupSince,
                              int extractorMask, int nodeMask, int shellMask, int clusterMask, int captureMask,
                              int captureWorkingMask, int ringMask, int throughput, boolean energized,
                              boolean computing, boolean materialWorking, boolean certifiedBefore, BlockPos faultPos,
                              OrbitalDrives drives, int dysonActive, long completed, int branchesProcessed,
                              int captureQueuedMask, boolean rift, boolean sealedHall, long workSampleTick, OrbitalOrientation orientation,
                              int extractorWorkingMask, int clusterWorkingMask) {
        public VisualState {
            extractorWorkingMask = formed && extracted > 0 ? extractorWorkingMask & extractorMask & 63 : 0;
            clusterWorkingMask = formed && energized && computing ? clusterWorkingMask & clusterMask : 0;
        }

        public VisualState(BlockPos origin, long seed, String state, boolean formed, int stage, int load,
                           int extracted, int pending, long stateSince, long stageSince, long startupSince,
                           int extractorMask, int nodeMask, int shellMask, int clusterMask, int captureMask,
                           int captureWorkingMask, int ringMask, int throughput, boolean energized,
                           boolean computing, boolean materialWorking, boolean certifiedBefore, BlockPos faultPos,
                           OrbitalDrives drives, int dysonActive, long completed, int branchesProcessed,
                           int captureQueuedMask, boolean rift, boolean sealedHall, long workSampleTick, OrbitalOrientation orientation) {
            this(origin, seed, state, formed, stage, load, extracted, pending, stateSince, stageSince, startupSince,
                    extractorMask, nodeMask, shellMask, clusterMask, captureMask, captureWorkingMask, ringMask, throughput,
                    energized, computing, materialWorking, certifiedBefore, faultPos, drives, dysonActive, completed,
                    branchesProcessed, captureQueuedMask, rift, sealedHall, workSampleTick, orientation, extractorMask, clusterMask);
        }
        public VisualState(BlockPos origin, long seed, String state, boolean formed, int stage, int load,
                           int extracted, int pending, long stateSince, long stageSince, long startupSince,
                           int extractorMask, int nodeMask, int shellMask, int clusterMask, int captureMask,
                           int captureWorkingMask, int ringMask, int throughput, boolean energized,
                           boolean computing, boolean materialWorking, boolean certifiedBefore, BlockPos faultPos,
                           OrbitalDrives drives, int dysonActive, long completed, int branchesProcessed,
                           int captureQueuedMask, boolean rift, boolean sealedHall, long workSampleTick) {
            this(origin,seed,state,formed,stage,load,extracted,pending,stateSince,stageSince,startupSince,extractorMask,
                    nodeMask,shellMask,clusterMask,captureMask,captureWorkingMask,ringMask,throughput,energized,computing,
                    materialWorking,certifiedBefore,faultPos,drives,dysonActive,completed,branchesProcessed,
                    captureQueuedMask,rift,sealedHall,workSampleTick,OrbitalOrientation.NORTH);
        }
        /** The older public constructor intentionally represents work freshness as unknown. */
        public VisualState(BlockPos origin, long seed, String state, boolean formed, int stage, int load,
                           int extracted, int pending, long stateSince, long stageSince, long startupSince,
                           int extractorMask, int nodeMask, int shellMask, int clusterMask, int captureMask,
                           int captureWorkingMask, int ringMask, int throughput, boolean energized,
                           boolean computing, boolean materialWorking, boolean certifiedBefore, BlockPos faultPos,
                           OrbitalDrives drives, int dysonActive, long completed, int branchesProcessed,
                           int captureQueuedMask, boolean rift, boolean sealedHall) {
            this(origin, seed, state, formed, stage, load, extracted, pending, stateSince, stageSince, startupSince,
                    extractorMask, nodeMask, shellMask, clusterMask, captureMask, captureWorkingMask, ringMask, throughput,
                    energized, computing, materialWorking, certifiedBefore, faultPos, drives, dysonActive, completed,
                    branchesProcessed, captureQueuedMask, rift, sealedHall, -1L);
        }

        public boolean hasRecentWork(long worldTick) {
            return formed && energized && computing && branchesProcessed > 0 && workSampleTick >= 0
                    && worldTick >= workSampleTick && worldTick - workSampleTick <= 2L * OrbitalComputation.WINDOW_TICKS;
        }

        public VisualState(BlockPos origin, long seed, String state, boolean formed, int stage, int load,
                           int extracted, int pending, long stateSince, long stageSince, long startupSince,
                           int extractorMask, int nodeMask, int shellMask, int clusterMask, int captureMask,
                           int captureWorkingMask, int ringMask, int throughput, boolean energized,
                           boolean computing, boolean materialWorking, boolean certifiedBefore, BlockPos faultPos,
                           OrbitalDrives drives, int dysonActive, long completed, int branchesProcessed, int captureQueuedMask) {
            this(origin, seed, state, formed, stage, load, extracted, pending, stateSince, stageSince, startupSince,
                    extractorMask, nodeMask, shellMask, clusterMask, captureMask, captureWorkingMask, ringMask, throughput,
                    energized, computing, materialWorking, certifiedBefore, faultPos, drives, dysonActive, completed,
                    branchesProcessed, captureQueuedMask, false, false);
        }

        public VisualState(BlockPos origin, long seed, String state, boolean formed, int stage, int load,
                           int extracted, int pending, long stateSince, long stageSince, long startupSince,
                           int extractorMask, int nodeMask, int shellMask, int clusterMask, int captureMask,
                           int captureWorkingMask, int ringMask, int throughput, boolean energized,
                           boolean computing, boolean materialWorking, boolean certifiedBefore, BlockPos faultPos,
                           OrbitalDrives drives, int dysonActive, long completed) {
            this(origin, seed, state, formed, stage, load, extracted, pending, stateSince, stageSince, startupSince,
                    extractorMask, nodeMask, shellMask, clusterMask, captureMask, captureWorkingMask, ringMask,
                    throughput, energized, computing, materialWorking, certifiedBefore, faultPos, drives,
                    dysonActive, completed, 0, 0);
        }

        public VisualState(BlockPos origin, long seed, String state, boolean formed, int stage, int load,
                           int extracted, int pending, long stateSince, long stageSince, long startupSince,
                           int extractorMask, int nodeMask, int shellMask, int clusterMask, int captureMask,
                           int captureWorkingMask, int ringMask, int throughput, boolean energized,
                           boolean computing, boolean materialWorking, boolean certifiedBefore, BlockPos faultPos,
                           OrbitalDrives drives, int dysonActive) {
            this(origin, seed, state, formed, stage, load, extracted, pending, stateSince, stageSince, startupSince,
                    extractorMask, nodeMask, shellMask, clusterMask, captureMask, captureWorkingMask, ringMask,
                    throughput, energized, computing, materialWorking, certifiedBefore, faultPos, drives, dysonActive, 0);
        }

        public VisualState(BlockPos origin, long seed, String state, boolean formed, int stage, int load,
                           int extracted, int pending, long stateSince, long stageSince, long startupSince,
                           int extractorMask, int nodeMask, int shellMask, int clusterMask, int captureMask,
                           int captureWorkingMask, int ringMask, int throughput, boolean energized,
                           boolean computing, boolean materialWorking, boolean certifiedBefore, BlockPos faultPos) {
            this(origin, seed, state, formed, stage, load, extracted, pending, stateSince, stageSince, startupSince,
                    extractorMask, nodeMask, shellMask, clusterMask, captureMask, captureWorkingMask, ringMask,
                    throughput, energized, computing, materialWorking, certifiedBefore, faultPos,
                    OrbitalDrives.legacy(stateSince, energized, stage, load), 0);
        }

        public boolean operational() {
            return computing || "stable".equals(state) || "high".equals(state) || "limit".equals(state);
        }

        public int dysonNodeMask() { return OrbitalDysonNetwork.receivingNodes(dysonActive); }

        public Boolean moduleActive(String module) {
            var topology = rift ? OrbitalLayout.RIFT.topology() : VisualTopology.INSTANCE;
            return topology == null ? null : topology.moduleActive(module, this);
        }

        public OrbitalKinematics kinetics() { return drives.at(4); }

        public OrbitalKinematics kinetics(String kind, int index) {
            return drives.at(switch (kind) {
                case "panel" -> 7;
                case "ring" -> 5 + index;
                default -> 4;
            });
        }

        static VisualState read(CompoundTag tag) {
            return new VisualState(BlockPos.of(tag.getLong("origin")), tag.getLong("seed"), tag.getString("state"),
                    tag.getBoolean("formed"), tag.getInt("stage"), tag.getInt("load"), tag.getInt("extracted"),
                    tag.getInt("pending"), tag.getLong("stateSince"), tag.getLong("stageSince"),
                    tag.contains("startupSince") ? tag.getLong("startupSince") : -1,
                    tag.getInt("extractorMask"), tag.getInt("nodeMask"), tag.getInt("shellMask"),
                    tag.getInt("clusterMask"), tag.getInt("captureMask"), tag.getInt("captureWorkingMask"),
                    tag.getInt("ringMask"), tag.getInt("throughput"), tag.getBoolean("energized"),
                    tag.getBoolean("computing"), tag.getBoolean("materialWorking"),
                    tag.getBoolean("certifiedBefore") || tag.getBoolean("formed"),
                    tag.contains("faultPos") ? BlockPos.of(tag.getLong("faultPos")) : null,
                    tag.contains("drives") ? OrbitalDrives.read(tag.getCompound("drives"))
                            : OrbitalDrives.legacy(tag.getLong("stateSince"), tag.getBoolean("energized"), tag.getInt("stage"), tag.getInt("load")),
                    tag.getInt("dysonActive") & OrbitalDysonNetwork.SHELL_MASK, tag.getLong("completed"),
                    tag.getInt("branchesProcessed"), tag.getInt("captureQueuedMask"), OrbitalTerminalTopology.isRift(tag),
                    OrbitalTerminalTopology.isSealed(tag),tag.contains("workSampleTick",Tag.TAG_LONG) ? tag.getLong("workSampleTick") : -1L,
                    OrbitalTerminalTopology.isRift(tag) ? OrbitalOrientation.read(tag) : OrbitalOrientation.NORTH,
                    tag.getInt("extractorWorkingMask"),
                    tag.getInt("branchesProcessed") > 0 ? tag.getInt("clusterWorkingMask") : 0);
        }
    }

    private static final class VisualTopology {
        private static final OrbitalTopology INSTANCE = load();

        private static OrbitalTopology load() {
            try {
                return new OrbitalTopology();
            } catch (java.io.IOException ex) {
                com.mojang.logging.LogUtils.getLogger().warn("Unable to resolve orbital telemetry modules", ex);
                return null;
            }
        }
    }

    public OrbitalControllerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    void publish(CompoundTag snapshot) {
        if (telemetry.equals(snapshot)) return;
        telemetry = snapshot;
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return super.getUpdateTag().merge(telemetry);
    }

    public CompoundTag telemetry() { return telemetry.copy(); }

    public VisualState visualState() { return visual; }

    public static void acceptVisuals(ResourceLocation dimension, List<CompoundTag> snapshots) {
        var visuals = snapshots.stream().filter(tag -> tag.contains("origin")).map(VisualState::read).toList();
        OrbitalMaterialPlayback.acceptVisuals(dimension, visuals);
    }

    public static Collection<VisualState> visibleIn(Level level) {
        return OrbitalMaterialPlayback.visibleIn(level);
    }

    public static OrbitalControllerBlockEntity findVisible(Level level, BlockPos pos) {
        for (var controller : VISIBLE) {
            var view = controller.visual;
            if (view == null || controller.isRemoved() || controller.level != level) continue;
            BlockPos relative = pos.subtract(view.origin());
            if (Math.abs(relative.getX()) <= 128 && Math.abs(relative.getY()) <= 112
                    && Math.abs(relative.getZ()) <= 128) return controller;
        }
        return null;
    }

    @Override
    public AABB getRenderBoundingBox() {
        return visual == null ? new AABB(worldPosition) : new AABB(visual.origin()).inflate(128,112,128);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        super.handleUpdateTag(tag);
        telemetry = tag.copy();
        visual = telemetry.contains("origin") ? VisualState.read(telemetry) : null;
        if (visual != null) VISIBLE.add(this);
    }

    @Override
    public void setRemoved() {
        if (level != null && level.isClientSide) VISIBLE.remove(this);
        super.setRemoved();
    }

    @Override
    public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet) {
        if (packet.getTag() != null) handleUpdateTag(packet.getTag());
    }
}
