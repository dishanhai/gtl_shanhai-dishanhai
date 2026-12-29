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
    private final LongOpenHashSet rejectedControllers = new LongOpenHashSet();
    private boolean legacyHost;
    private Origin origin;

    record Origin(String dimension, long controller, UUID instance) {
        static Origin of(GuixuVisionCoreMachine host) {
            return new Origin(GuixuEngineLink.dimensionOf(host.getLevel()), host.getPos().asLong(), host.guixuInstanceId());
        }

        void save(CompoundTag tag) {
            var data = new CompoundTag();
            data.putString("Dimension", dimension);
            data.putLong("Controller", controller);
            data.putUUID("Instance", instance);
            tag.put("Origin", data);
        }

        static Origin read(CompoundTag tag) {
            if (!tag.contains("Origin")) return null; // pre-identity save
            var data = tag.getCompound("Origin");
            if (!data.contains("Controller", Tag.TAG_LONG) || !data.hasUUID("Instance")) {
                return new Origin("", 0, new UUID(0, 0));
            }
            return new Origin(data.getString("Dimension"), data.getLong("Controller"), data.getUUID("Instance"));
        }
    }

    private record ModuleFootprint(UUID owner, UUID instance, Long2ObjectOpenHashMap<Block> blocks) {}

    boolean isEmpty() { return hostBlocks.isEmpty() && modules.isEmpty() && rejectedControllers.isEmpty(); }

    boolean captureHost(GuixuVisionCoreMachine host) {
        var live = Origin.of(host);
        if (origin != null && !origin.equals(live)) return false;
        var captured = capture(host, HostAxes.of(host.getFrontFacing(), host.getUpwardsFacing(), host.isFlipped()));
        if (captured == null || !captured.containsKey(live.controller())) return false;
        hostBlocks = captured;
        origin = live;
        // A flattened legacy save may still be waiting for its anchor chunk to return.
        return true;
    }

    boolean captureModule(PrimordialOmegaEngineModuleBase module) {
        UUID owner = module.getUuid();
        if (owner == null || rejectedControllers.contains(module.getPos().asLong())) return false;
        var captured = capture(module, null);
        if (captured == null) return false;
        modules.put(module.getPos().asLong(), new ModuleFootprint(owner, module.guixuInstanceId(), captured));
        return true;
    }

    boolean matchesAnchor(long position, UUID instance) {
        if (rejectedControllers.contains(position)) return false;
        var saved = modules.get(position);
        // Only normal recertification can upgrade a legacy anchor. Replay requires an existing instance below.
        return saved == null ? legacyHost : saved.instance() == null || saved.instance().equals(instance);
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
        if (origin != null) origin.save(tag);
        tag.putBoolean("LegacyHost", legacyHost);
        if (!rejectedControllers.isEmpty()) tag.putLongArray("RejectedControllers", rejectedControllers.toLongArray());
        var moduleTags = new ListTag();
        modules.long2ObjectEntrySet().forEach(entry -> {
            var module = entry.getValue();
            var data = new CompoundTag();
            data.putLong("Controller", entry.getLongKey());
            data.putUUID("Owner", module.owner());
            if (module.instance() != null) data.putUUID("Instance", module.instance());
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
        footprint.origin = Origin.read(tag);
        footprint.hostBlocks = loadBlocks(scoped ? tag.getCompound("Host") : tag);
        footprint.legacyHost = !scoped || tag.getBoolean("LegacyHost");
        for (long rejected : tag.getLongArray("RejectedControllers")) footprint.rejectedControllers.add(rejected);
        for (var entry : tag.getList("Modules", Tag.TAG_COMPOUND)) {
            var data = (CompoundTag) entry;
            if (!data.contains("Controller", Tag.TAG_LONG)) continue;
            long position = data.getLong("Controller");
            if (footprint.rejectedControllers.contains(position)) continue;
            boolean requiresInstance = footprint.origin != null || data.contains("Instance");
            if (footprint.modules.containsKey(position) || !data.hasUUID("Owner")
                    || (requiresInstance && !data.hasUUID("Instance"))) {
                // Neither entry of an ambiguous pair may win, even after another save/load.
                footprint.modules.remove(position);
                footprint.rejectedControllers.add(position);
                continue;
            }
            footprint.modules.put(position, new ModuleFootprint(data.getUUID("Owner"),
                    data.hasUUID("Instance") ? data.getUUID("Instance") : null, loadBlocks(data.getCompound("Blocks"))));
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

    static boolean validOrigin(Origin saved, Origin live, BlockPos center, Direction facing, boolean controllerRecorded) {
        return controllerRecorded && (saved == null || saved.equals(live))
                && GuixuHostGeometry.centerWorld(BlockPos.of(live.controller()), facing).equals(center);
    }

    static boolean matchesModule(UUID owner, UUID instance, UUID liveOwner, UUID liveInstance,
                                 boolean attachedElsewhere, boolean broken, boolean anchor) {
        return owner != null && owner.equals(liveOwner) && instance != null && instance.equals(liveInstance)
                && !attachedElsewhere && (anchor || !broken);
    }

    static boolean validateHostBlocks(BlockPos controller, HostAxes axes, Long2ObjectOpenHashMap<Block> blocks,
                                      boolean legacy) {
        int originalSize = blocks.size();
        blocks.long2ObjectEntrySet().removeIf(entry -> !acceptsHostBlock(
                axes.symbol(BlockPos.of(entry.getLongKey()).subtract(controller)), entry.getValue()));
        return blocks.containsKey(controller.asLong()) && (legacy || blocks.size() == originalSize);
    }

    boolean detonate(ServerLevel level, GuixuAnnihilationPacket burst, GuixuVisionCoreMachine host,
                     long anchorPosition) {
        BlockPos controller = burst.controller();
        if (!validOrigin(origin, Origin.of(host), burst.center(), host.getFrontFacing(),
                hostBlocks.containsKey(controller.asLong()))
                || !level.getBlockState(controller).is(hostBlocks.get(controller.asLong()))) return false;
        var slots = new LongOpenHashSet();
        for (var slot : host.getModuleScanPositions()) slots.add(slot.asLong());
        if (!slots.contains(anchorPosition)) return false;
        var axes = HostAxes.of(host.getFrontFacing(), host.getUpwardsFacing(), host.isFlipped());
        var blocks = new Long2ObjectOpenHashMap<>(hostBlocks);
        // Both save formats carry absolute positions. Validate before any saved position can load a chunk.
        if (!validateHostBlocks(controller, axes, blocks, legacyHost)) return false;
        for (var entry : modules.long2ObjectEntrySet()) {
            long position = entry.getLongKey();
            if (!slots.contains(position)) continue;
            var footprint = entry.getValue();
            // Never learn an identity from a possibly replaced machine while replaying FAILURE.
            if (footprint.instance() == null || !footprint.blocks().containsKey(position)) continue;
            BlockPos slot = BlockPos.of(position);
            level.getChunkAt(slot);
            if (!(MetaMachine.getMachine(level, slot) instanceof PrimordialOmegaEngineModuleBase module)
                    || module.isInValid()
                    || !level.getBlockState(slot).is(footprint.blocks().get(position))) continue;
            boolean anchor = position == anchorPosition;
            if (anchor && (!(module instanceof GuixuPenroseContainmentModule source) || !host.isMatrixSource(source))) continue;
            if (!matchesModule(footprint.owner(), footprint.instance(), module.getUuid(), module.guixuInstanceId(),
                    module.getHost() != null && module.getHost() != host, GuixuVisionCoreMachine.matrixPatternBroken(module),
                    anchor)) continue;
            var allowed = module.guixuTemplatePositions();
            if (!allowed.contains(position)) continue;
            footprint.blocks().long2ObjectEntrySet().forEach(cell -> {
                if (allowed.contains(cell.getLongKey())) blocks.put(cell.getLongKey(), cell.getValue());
            });
        }

        GuixuNyarlathotepLink.unlinkHost(host);
        host.unlinkEngine();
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
        return true;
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
        if (machine instanceof GuixuVisionCoreMachine host && (host.isMatrixArmed() || host.matrixDetonationPending())) {
            event.setCanceled(true);
            host.failMatrix();
        } else if (machine instanceof GuixuPenroseContainmentModule anchor
                && anchor.getHost() instanceof GuixuVisionCoreMachine host && host.isMatrixSource(anchor)
                && (host.isMatrixArmed() || host.matrixDetonationPending())) {
            event.setCanceled(true);
            host.failMatrix();
        }
    }
}
