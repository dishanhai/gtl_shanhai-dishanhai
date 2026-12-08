package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

// Author: dishanhai
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import com.dishanhai.gt_shanhai.network.GuixuAnnihilationPacket;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The matched block footprint survives a failed pattern check and a save/reload. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class GuixuAnnihilation {
    private static final ThreadLocal<BlockPos> REMOVING = new ThreadLocal<>();
    private Long2ObjectOpenHashMap<Block> hostBlocks = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<ModuleFootprint> modules = new Long2ObjectOpenHashMap<>();
    private boolean legacyHost;

    private record ModuleFootprint(UUID owner, Long2ObjectOpenHashMap<Block> blocks) {}

    boolean isEmpty() { return hostBlocks.isEmpty() && modules.isEmpty(); }

    boolean captureHost(GuixuVisionCoreMachine host) {
        var captured = capture(host, HostAxes.of(host.getFrontFacing(), host.getUpwardsFacing(), host.isFlipped()));
        if (captured == null) return false;
        hostBlocks = captured;
        legacyHost = false;
        return true;
    }

    boolean captureModule(PrimordialOmegaEngineModuleBase module) {
        UUID owner = module.getUuid();
        if (owner == null) return false;
        var captured = capture(module, null);
        if (captured == null) return false;
        modules.put(module.getPos().asLong(), new ModuleFootprint(owner, captured));
        return true;
    }

    boolean forgetModule(BlockPos position, UUID owner) {
        long packed = position.asLong();
        var previous = modules.get(packed);
        if (previous == null || !previous.owner().equals(owner)) return false;
        modules.remove(packed);
        return true;
    }

    private static Long2ObjectOpenHashMap<Block> capture(MultiblockControllerMachine machine, HostAxes axes) {
        var lock = machine.getPatternLock();
        lock.lock();
        try {
            var state = machine.getMultiblockState();
            if (!machine.isFormed() || state.hasError() || !state.isPosInCache(machine.getPos())) return null;
            var level = machine.getLevel();
            BlockPos controller = machine.getPos();
            var blocks = new Long2ObjectOpenHashMap<Block>();
            for (long packed : state.cache.toLongArray()) {
                BlockPos pos = BlockPos.of(packed);
                if (!level.hasChunkAt(pos)) continue;
                var blockState = level.getBlockState(pos);
                if (!blockState.isAir() && (axes == null
                        || acceptsHostBlock(axes.symbol(pos.subtract(controller)), blockState.getBlock()))) {
                    blocks.put(packed, blockState.getBlock());
                }
            }
            return blocks;
        } finally {
            lock.unlock();
        }
    }

    private static boolean acceptsHostBlock(char symbol, Block block) {
        return switch (symbol) {
            case ' ', GuixuVisionCoreStructure.MODULE_CAVITY_FILLED, GuixuVisionCoreStructure.CAVITY_MOUTH_FILLED,
                    GuixuVisionCoreStructure.MODULE_SHELL_BRONZE, GuixuVisionCoreStructure.MODULE_SHELL_STEAM -> false;
            case GuixuVisionCoreStructure.MODULE_SLOT, GuixuVisionCoreStructure.MODULE_SLOT_FILLED ->
                    block == GuixuVisionCoreStructure.appearanceBlock();
            default -> true;
        };
    }

    record HostAxes(Direction aisle, Direction row, Direction col) {
        static HostAxes of(Direction facing, Direction upwards, boolean flipped) {
            return new HostAxes(RelativeDirection.FRONT.getRelativeFacing(facing, upwards, flipped),
                    RelativeDirection.DOWN.getRelativeFacing(facing, upwards, flipped),
                    RelativeDirection.RIGHT.getRelativeFacing(facing, upwards, flipped));
        }

        char symbol(BlockPos relative) {
            int x = project(relative, aisle) + GuixuHostGeometry.CONTROLLER_X - GuixuHostGeometry.TEMPLATE_MIN_X;
            int z = project(relative, col) + GuixuHostGeometry.CONTROLLER_Z - GuixuHostGeometry.TEMPLATE_MIN_Z;
            int y = project(relative, row) + GuixuHostGeometry.TEMPLATE_MIN_Y + GuixuHostGeometry.TEMPLATE_SIZE_Y - 1
                    - GuixuHostGeometry.CONTROLLER_Y;
            var layout = GuixuVisionCoreStructure.layout();
            if (x < 0 || x >= layout.depth() || y < 0 || y >= layout.height() || z < 0 || z >= layout.width()) return ' ';
            return layout.row(x, y).charAt(z);
        }

        private static int project(BlockPos relative, Direction axis) {
            return relative.getX() * axis.getStepX() + relative.getY() * axis.getStepY() + relative.getZ() * axis.getStepZ();
        }
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.put("Host", saveBlocks(hostBlocks));
        tag.putBoolean("LegacyHost", legacyHost);
        var moduleTags = new ListTag();
        modules.long2ObjectEntrySet().forEach(entry -> {
            var module = entry.getValue();
            var data = new CompoundTag();
            data.putLong("Controller", entry.getLongKey());
            data.putUUID("Owner", module.owner());
            data.put("Blocks", saveBlocks(module.blocks()));
            moduleTags.add(data);
        });
        tag.put("Modules", moduleTags);
        return tag;
    }

    private static CompoundTag saveBlocks(Long2ObjectOpenHashMap<Block> blocks) {
        Map<Block, LongArrayList> byBlock = new HashMap<>();
        blocks.forEach((pos, block) -> byBlock.computeIfAbsent(block, ignored -> new LongArrayList()).add(pos.longValue()));
        var tag = new CompoundTag();
        byBlock.forEach((block, positions) -> tag.putLongArray(ForgeRegistries.BLOCKS.getKey(block).toString(),
                positions.toLongArray()));
        return tag;
    }

    static GuixuAnnihilation load(CompoundTag tag) {
        var footprint = new GuixuAnnihilation();
        boolean scoped = tag.contains("Host", Tag.TAG_COMPOUND);
        footprint.hostBlocks = loadBlocks(scoped ? tag.getCompound("Host") : tag);
        footprint.legacyHost = !scoped || tag.getBoolean("LegacyHost");
        for (var entry : tag.getList("Modules", Tag.TAG_COMPOUND)) {
            var data = (CompoundTag) entry;
            if (data.hasUUID("Owner")) {
                footprint.modules.put(data.getLong("Controller"),
                        new ModuleFootprint(data.getUUID("Owner"), loadBlocks(data.getCompound("Blocks"))));
            }
        }
        return footprint;
    }

    private static Long2ObjectOpenHashMap<Block> loadBlocks(CompoundTag tag) {
        var blocks = new Long2ObjectOpenHashMap<Block>();
        for (String name : tag.getAllKeys()) {
            var id = ResourceLocation.tryParse(name);
            if (id == null || !ForgeRegistries.BLOCKS.containsKey(id)) continue;
            Block block = ForgeRegistries.BLOCKS.getValue(id);
            for (long pos : tag.getLongArray(name)) blocks.put(pos, block);
        }
        return blocks;
    }

    void detonate(ServerLevel level, GuixuAnnihilationPacket burst, GuixuVisionCoreMachine host,
                  long anchorPosition, String anchorId) {
        var blocks = new Long2ObjectOpenHashMap<>(hostBlocks);
        if (legacyHost) {
            var axes = HostAxes.of(host.getFrontFacing(), host.getUpwardsFacing(), host.isFlipped());
            // Legacy saves flattened module and host cells. Only the host template can prove ownership here.
            blocks.long2ObjectEntrySet().removeIf(entry -> !acceptsHostBlock(
                    axes.symbol(BlockPos.of(entry.getLongKey()).subtract(burst.controller())), entry.getValue()));
            BlockPos anchor = BlockPos.of(anchorPosition);
            level.getChunkAt(anchor);
            if (MetaMachine.getMachine(level, anchor) instanceof GuixuPenroseContainmentModule source
                    && host.isMatrixSource(source)) captureModule(source);
        }
        for (var entry : modules.long2ObjectEntrySet()) {
            long position = entry.getLongKey();
            var footprint = entry.getValue();
            if (position != anchorPosition || !footprint.owner().toString().equals(anchorId)) {
                BlockPos controller = BlockPos.of(position);
                level.getChunkAt(controller);
                if (!(MetaMachine.getMachine(level, controller) instanceof PrimordialOmegaEngineModuleBase module)
                        || !footprint.owner().equals(module.getUuid())
                        || (module.getHost() != null && module.getHost() != host)
                        || GuixuVisionCoreMachine.matrixPatternBroken(module)) continue;
            }
            blocks.putAll(footprint.blocks());
        }

        ShanhaiNetwork.sendGuixuAnnihilation(level, burst);
        Vec3 origin = Vec3.atCenterOf(burst.center());
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 8F, 0.55F);

        // Load only chunks containing recorded structure blocks, then remove controllers before casings.
        var chunks = new LongOpenHashSet();
        var controllers = new LongArrayList();
        remove(level, burst.controller(), blocks);
        long[] positions = blocks.keySet().toLongArray();
        for (long packed : positions) {
            BlockPos pos = BlockPos.of(packed);
            if (chunks.add(ChunkPos.asLong(pos))) level.getChunkAt(pos);
            var state = level.getBlockState(pos);
            if (state.hasBlockEntity() && state.is(blocks.get(packed))
                    && MetaMachine.getMachine(level, pos) instanceof MultiblockControllerMachine) {
                controllers.add(packed);
            }
        }
        for (long packed : controllers.toLongArray()) remove(level, BlockPos.of(packed), blocks);
        for (long packed : positions) remove(level, BlockPos.of(packed), blocks);
    }

    private static void remove(ServerLevel level, BlockPos pos, Long2ObjectOpenHashMap<Block> blocks) {
        Block expected = blocks.get(pos.asLong());
        if (expected == null || !level.getBlockState(pos).is(expected)) return;
        REMOVING.set(pos);
        try {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        } finally {
            REMOVING.remove();
        }
    }

    /** GT machine removal hooks can emit inventories and covers even with vanilla drops suppressed. */
    @SubscribeEvent
    public static void suppressAnnihilatedDrops(EntityJoinLevelEvent event) {
        BlockPos pos = REMOVING.get();
        if (pos != null && !event.loadedFromDisk() && event.getEntity() instanceof ItemEntity
                && pos.equals(event.getEntity().blockPosition())) event.setCanceled(true);
    }

    /** Mining a critical controller enters the same no-drop path as a supply failure. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void detonateOnControllerBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        MetaMachine machine = MetaMachine.getMachine(level, event.getPos());
        if (machine instanceof GuixuVisionCoreMachine host && (host.isMatrixArmed() || host.hasMatrixFailed())) {
            event.setCanceled(true);
            host.failMatrix();
        } else if (machine instanceof GuixuPenroseContainmentModule anchor
                && anchor.getHost() instanceof GuixuVisionCoreMachine host && host.isMatrixSource(anchor)) {
            event.setCanceled(true);
            host.failMatrix();
        }
    }
}
