package com.dishanhai.gt_shanhai.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.machine.PrimordialOmegaEngineRingBuffer;
import com.dishanhai.gt_shanhai.client.renderer.machine.SpacetimeWaveMatrixRingBuffer;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gtladd.gtladditions.common.machine.multiblock.structure.StructureResourceLoader;
import com.gtladd.gtladditions.utils.CommonUtils;
import com.mojang.blaze3d.systems.RenderSystem;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 客户端侧环隐藏助手。
 * 使用 GTL Additions 的环资源与坐标变换，保存实际方块状态以便恢复山海自己的外壳。
 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public class ShanhaiRingHelper {

    private static final Map<BlockPos, HiddenRing> HIDDEN = new HashMap<>();
    private static final Map<Direction, long[]> ROTATED_OFFSETS = new EnumMap<>(Direction.class);
    private static final long RESCAN_TICKS = 40L;
    private static Level ledgerLevel;
    private static String[][][] ringPatterns;
    private static List<SparseRing> sparseRings;
    private static char[] ringSymbols;

    private record SparseRing(int centerOffset, long[] cells) {}

    private static final class HiddenRing {
        final Direction facing;
        final boolean omega;
        // A reloaded chunk is a fresh server snapshot; never restore pre-unload states into it.
        final Long2ObjectOpenHashMap<Long2ObjectOpenHashMap<BlockState>> chunks = new Long2ObjectOpenHashMap<>();
        long lastScan;

        HiddenRing(Direction facing, boolean omega) {
            this.facing = facing;
            this.omega = omega;
        }
    }

    public static void init() {}

    public static String[][][] ringPatterns() {
        if (ringPatterns == null) {
            ringPatterns = StructureResourceLoader.INSTANCE.loadRings(
                    "rings/forge_of_the_antichrist_rings.bin", "forge_of_the_antichrist_rings");
        }
        return ringPatterns;
    }

    /** The sparse mask and baked vertex frame are calibrated to the upright, unmirrored BIN. */
    public static boolean supportsOmegaPose(Direction front, Direction up, boolean flipped) {
        return !flipped && front.getAxis().isHorizontal() && up != null
                && RelativeDirection.UP.getRelativeFacing(front, up, false) == Direction.UP;
    }

    /** A delayed hide packet must not touch a replaced or differently oriented controller. */
    public static boolean canSubstitute(Level level, BlockPos pos, Direction facing) {
        return level.isLoaded(pos) && MetaMachine.getMachine(level, pos) instanceof PrimordialOmegaEngineMachine host
                && host.isFormed() && host.getFrontFacing() == facing
                && supportsOmegaPose(facing, host.getUpwardsFacing(), host.isFlipped());
    }

    public static void hideRings(Level level, BlockPos machinePos, Direction facing) {
        hideRings(level, machinePos, facing, false);
    }

    public static void hideRings(Level level, BlockPos machinePos, Direction facing, boolean omegaMaterials) {
        if (!level.isClientSide) return;
        if (ledgerLevel != level) {
            clearAll();
            ledgerLevel = level;
        }
        if (!facing.getAxis().isHorizontal()) {
            restoreRings(level, machinePos, facing);
            return;
        }
        long tick = level.getGameTime();
        HiddenRing hidden = HIDDEN.get(machinePos);
        if (hidden != null && (hidden.facing != facing || hidden.omega != omegaMaterials)) {
            restoreRings(level, machinePos, hidden.facing);
            hidden = null;
        }
        if (hidden != null && tick >= hidden.lastScan && tick - hidden.lastScan < RESCAN_TICKS) return;

        long[] offsets = ringOffsets(facing);
        if (hidden == null) {
            hidden = new HiddenRing(facing, omegaMaterials);
            HIDDEN.put(machinePos.immutable(), hidden);
        }
        hidden.lastScan = tick;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int i = 0; i < offsets.length; i++) {
            long offset = offsets[i];
            cursor.set(machinePos.getX() + BlockPos.getX(offset), machinePos.getY() + BlockPos.getY(offset),
                    machinePos.getZ() + BlockPos.getZ(offset));
            if (!level.isLoaded(cursor)) continue;
            BlockState state = level.getBlockState(cursor);
            if (state.isAir() || (omegaMaterials &&
                    !com.dishanhai.gt_shanhai.client.renderer.machine.PrimordialRingMaterials.matches(ringSymbols[i], state))) continue;
            BlockPos pos = cursor.immutable();
            if (level.setBlock(pos, air, 122)) {
                hidden.chunks.computeIfAbsent(ChunkPos.asLong(pos), ignored -> new Long2ObjectOpenHashMap<>())
                        .put(pos.asLong(), state);
            }
        }
    }

    public static void restoreRings(Level level, BlockPos machinePos, Direction facing) {
        if (level != ledgerLevel) return;
        HiddenRing hidden = HIDDEN.remove(machinePos);
        if (hidden == null) return;
        for (var states : hidden.chunks.values()) {
            for (var entry : states.long2ObjectEntrySet()) {
                BlockPos pos = BlockPos.of(entry.getLongKey());
                if (level.isLoaded(pos) && level.getBlockState(pos).isAir()) {
                    level.setBlock(pos, entry.getValue(), 122);
                }
            }
        }
    }

    public static boolean isBlockProtected(Level level, BlockPos pos) {
        if (level != ledgerLevel) return false;
        long chunk = ChunkPos.asLong(pos);
        long cell = pos.asLong();
        for (HiddenRing hidden : HIDDEN.values()) {
            var states = hidden.chunks.get(chunk);
            if (states != null && states.containsKey(cell)) return true;
        }
        return false;
    }

    public static void clearAll() {
        if (ledgerLevel != null) {
            for (BlockPos controller : List.copyOf(HIDDEN.keySet())) restoreRings(ledgerLevel, controller, Direction.EAST);
        }
        HIDDEN.clear();
        ledgerLevel = null;
    }

    /** The 94-cell inner orbit has its pivot one layer behind the common center. */
    public static int axialCorrection(int layers) {
        return layers == 94 ? 1 : 0;
    }

    // Each BIN is scanned once; each facing is transformed once, then shared by all controllers.
    static long[] ringOffsets(Direction facing) {
        return ROTATED_OFFSETS.computeIfAbsent(facing, ShanhaiRingHelper::rotateSparseRings);
    }

    private static long[] rotateSparseRings(Direction facing) {
        if (sparseRings == null) {
            var rings = new ArrayList<SparseRing>();
            StringBuilder symbols = new StringBuilder();
            for (String[][] pattern : ringPatterns()) {
                int centerX = pattern.length / 2, centerY = pattern[0].length / 2, centerZ = pattern[0][0].length() / 2;
                var cells = new LongArrayList();
                for (int x = 0; x < pattern.length; x++) {
                    for (int y = 0; y < pattern[x].length; y++) {
                        String row = pattern[x][y];
                        for (int z = 0; z < row.length(); z++) {
                            if (row.charAt(z) != ' ') {
                                cells.add(BlockPos.asLong(x - centerX, centerY - y, z - centerZ));
                                symbols.append(row.charAt(z));
                            }
                        }
                    }
                }
                rings.add(new SparseRing(-122 - axialCorrection(pattern.length), cells.toLongArray()));
            }
            ringSymbols = symbols.toString().toCharArray();
            sparseRings = rings;
        }
        var offsets = new LongArrayList();
        for (SparseRing ring : sparseRings) {
            BlockPos center = BlockPos.containing(CommonUtils.INSTANCE.getRotatedRenderPosition(
                    Direction.EAST, facing, ring.centerOffset, 0.0, 0.0));
            for (long cell : ring.cells) {
                BlockPos local = BlockPos.containing(CommonUtils.INSTANCE.getRotatedRenderPosition(
                        Direction.WEST, facing, BlockPos.getX(cell), BlockPos.getY(cell), BlockPos.getZ(cell)));
                offsets.add(BlockPos.asLong(center.getX() + local.getX(), center.getY() + local.getY(),
                        center.getZ() + local.getZ()));
            }
        }
        return offsets.toLongArray();
    }

    /** Single- and section-block packets pass here even if both old and new states appear as AIR. */
    public static void forgetServerUpdatedCell(Level level, BlockPos pos) {
        if (level != ledgerLevel || HIDDEN.isEmpty()) return;
        long chunk = ChunkPos.asLong(pos), cell = pos.asLong();
        for (HiddenRing hidden : HIDDEN.values()) {
            var states = hidden.chunks.get(chunk);
            if (states != null) states.remove(cell);
        }
    }

    // Forge posts Load even when a full chunk packet replaces an existing chunk in place.
    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        forgetChunk(event);
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        forgetChunk(event);
    }

    private static void forgetChunk(ChunkEvent event) {
        if (event.getLevel() != ledgerLevel) return;
        long chunk = event.getChunk().getPos().toLong();
        for (HiddenRing hidden : HIDDEN.values()) hidden.chunks.remove(chunk);
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Reload {
        @SubscribeEvent
        public static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) resources -> {
                if (RenderSystem.isOnRenderThread()) resetResources();
                else RenderSystem.recordRenderCall(ShanhaiRingHelper::resetResources);
            });
        }
    }

    private static void resetResources() {
        // The geometry BIN is a library classpath asset, not a client resource-pack input.
        // Only the baked models and atlas coordinates are invalidated by F3+T.
        PrimordialOmegaEngineRingBuffer.release();
        SpacetimeWaveMatrixRingBuffer.release();
    }

    @SubscribeEvent
    public static void onLogout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        if (RenderSystem.isOnRenderThread()) PrimordialOmegaEngineRingBuffer.release();
        else RenderSystem.recordRenderCall(PrimordialOmegaEngineRingBuffer::release);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() == ledgerLevel) clearAll();
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ledgerLevel == null) return;
        if (Minecraft.getInstance().level != ledgerLevel) {
            clearAll();
            return;
        }
        if (ledgerLevel.getGameTime() % 20L != 0L) return;
        for (BlockPos pos : List.copyOf(HIDDEN.keySet())) {
            HiddenRing hidden = HIDDEN.get(pos);
            if (hidden == null) continue;
            if (hidden.omega) {
                // F3+T and off-screen pose changes may not be followed by another render callback.
                if (!PrimordialOmegaEngineRingBuffer.hasReadyMeshes() || !canSubstitute(ledgerLevel, pos, hidden.facing)) {
                    restoreRings(ledgerLevel, pos, hidden.facing);
                }
            } else if (!ledgerLevel.isLoaded(pos)
                    || !(MetaMachine.getMachine(ledgerLevel, pos) instanceof IMultiController controller)
                    || !controller.isFormed()) {
                restoreRings(ledgerLevel, pos, hidden.facing);
            }
        }
    }
}
