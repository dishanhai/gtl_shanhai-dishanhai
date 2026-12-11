// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.gregtechceu.gtceu.api.block.ActiveBlock;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.api.pattern.error.PatternStringError;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Server-thread-only GT match state; a pending scan never enters the native mapping. */
final class OrbitalStructureScan extends MultiblockState {
    enum Result { RUNNING, WAITING, FAILED, PASSED }

    private static final Map<ServerLevel, Set<OrbitalStructureScan>> IN_FLIGHT = new IdentityHashMap<>();

    final OrbitalLayout layout;
    private final OrbitalControllerPattern pattern;
    private final ChaosStructure structure;
    final BlockPos origin;
    final OrbitalOrientation orientation;
    private final Map<ChunkPos, WeakReference<LevelChunk>> chunks = new HashMap<>();
    private final LongLinkedOpenHashSet dirty = new LongLinkedOpenHashSet();
    private final Long2ObjectOpenHashMap<IMultiPart> parts = new Long2ObjectOpenHashMap<>();
    private int group, cell, visited, cellsRead;
    private BlockPos waiting;

    OrbitalStructureScan(ServerLevel level, OrbitalControllerMachine machine, OrbitalLayout layout) {
        this(level, machine, layout, ChaosConstruction.archiveOrientation(level, machine.getPos(), layout));
    }

    OrbitalStructureScan(ServerLevel level, OrbitalControllerMachine machine, OrbitalLayout layout, OrbitalOrientation orientation) {
        super(level, machine.getPos());
        this.layout = layout;
        pattern = OrbitalControllerPattern.forLayout(machine.getDefinition(), layout);
        structure = ChaosConstruction.orbitalStructure(layout);
        this.orientation = orientation;
        origin = layout.origin(controllerPos, orientation);
        lastController = machine;
        clean();
        IN_FLIGHT.computeIfAbsent(level, unused -> new HashSet<>()).add(this);
    }

    static void invalidateCheckedCell(LevelChunk chunk, BlockPos position) {
        if (!(chunk.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        var scans = IN_FLIGHT.get(level);
        if (scans == null) return;
        long coordinate = position.asLong();
        for (var scan : scans) {
            if (scan.cache.contains(coordinate)) scan.dirty.add(coordinate);
        }
    }

    static void forgetLevel(ServerLevel level) {
        IN_FLIGHT.remove(level);
    }

    int visited() { return visited; }
    int cellsRead() { return cellsRead; }
    BlockPos waiting() { return waiting; }

    Result advance(ServerLevel level, int budget) {
        cellsRead = 0;
        if (level.hasChunkAt(controllerPos) && !facingStillMatches(level.getBlockState(controllerPos))) {
            match(controllerPos);
            return Result.FAILED;
        }
        if (waiting != null && !level.hasChunkAt(waiting)) return Result.WAITING;
        waiting = null;
        // A chunk reloaded during a multi-tick scan is a different snapshot, even if no edit hook ran.
        for (var entry : chunks.entrySet()) {
            var key = entry.getKey();
            var previous = entry.getValue().get();
            var current = level.getChunkSource().getChunkNow(key.x, key.z);
            if (previous == null || previous != current) {
                clean();
                group = cell = visited = 0;
                dirty.clear();
                parts.clear();
                chunks.clear();
                waiting = new BlockPos(key.getMinBlockX(), origin.getY(), key.getMinBlockZ());
                return Result.WAITING;
            }
        }
        while (budget-- > 0) {
            boolean revisit = group == structure.sections.size();
            if (revisit && dirty.isEmpty()) return Result.PASSED;
            var section = revisit ? null : structure.sections.get(group);
            var position = revisit ? BlockPos.of(dirty.firstLong())
                    : ChaosStructure.position(origin, section, section.entries()[cell], orientation);
            var chunkPos = new ChunkPos(position);
            if (!chunks.containsKey(chunkPos)) {
                var chunk = level.getChunkSource().getChunkNow(chunkPos.x, chunkPos.z);
                if (chunk == null) {
                    waiting = position;
                    return Result.WAITING;
                }
                chunks.put(chunkPos, new WeakReference<>(chunk));
            }
            cellsRead++;
            if (!match(position)) return Result.FAILED;
            if (revisit) {
                dirty.removeFirstLong();
            } else {
                addPosCache(position);
                visited++;
                if (++cell == section.entries().length) {
                    group++;
                    cell = 0;
                }
            }
        }
        return Result.RUNNING;
    }

    static boolean validFacing(OrbitalLayout layout, Direction front) {
        return layout == OrbitalLayout.LEGACY || (front != null && front.getAxis().isHorizontal());
    }

    private boolean facingStillMatches(BlockState state) {
        return layout == OrbitalLayout.LEGACY
                || state.getOptionalValue(BlockStateProperties.HORIZONTAL_FACING).orElse(null) == orientation.front();
    }

    boolean requirementPresent(ServerLevel level) {
        if (getPos().equals(controllerPos)) return getController() == lastController
                && facingStillMatches(level.getBlockState(controllerPos));
        return OrbitalControllerPattern.matchesBlock(predicate, level.getBlockState(getPos()), orientation);
    }

    private boolean match(BlockPos position) {
        var expected = pattern.constraintAt(orientation.local(origin, position));
        if (!update(position, expected)) return false;
        // This fixed archive has no pooled predicates; each explicit cell still uses its native predicate.
        if (position.equals(controllerPos) && !facingStillMatches(getBlockState())) {
            setError(new PatternStringError("gt_shanhai.chaos.orbital.facing_changed"));
            return false;
        }
        if (!OrbitalControllerPattern.matchesAt(this, expected, orientation)) {
            if (error == null || error.getClass() == com.gregtechceu.gtceu.api.pattern.error.PatternError.class) {
                setError(OrbitalControllerPattern.archiveError());
            }
            return false;
        }
        var state = getBlockState();
        IMultiPart part = state.hasBlockEntity() && getTileEntity() instanceof IMachineBlockEntity holder
                && holder.getMetaMachine() instanceof IMultiPart found ? found : null;
        if (part != null && part.isFormed() && !part.canShared() && !part.hasController(controllerPos)) {
            setError(new PatternStringError("multiblocked.pattern.error.share"));
            return false;
        }
        long packed = position.asLong();
        if (part == null) parts.remove(packed);
        else parts.put(packed, part);
        var context = getMatchContext();
        var active = context.getOrCreate("vaBlocks", LongOpenHashSet::new);
        if (state.getBlock() instanceof ActiveBlock) active.add(packed);
        else active.remove(packed);
        var ioMap = context.<Long2ObjectOpenHashMap<com.gregtechceu.gtceu.api.capability.recipe.IO>>
                getOrCreate("ioMap", Long2ObjectOpenHashMap::new);
        ioMap.put(packed, io);
        return true;
    }

    void finishMatchContext() {
        getMatchContext().set("parts", new HashSet<>(parts.values()));
    }

    void publishMapping(ServerLevel level) {
        var saved = MultiblockWorldSavedData.getOrCreate(level);
        var previous = saved.mapping.get(controllerPos);
        if (previous != null && previous != this) saved.removeMapping(previous);
        saved.mapping.put(controllerPos, this);
        // Equivalent to GT addMapping, but each validated chunk is already known.
        for (var chunk : chunks.keySet()) {
            saved.chunkPosMapping.computeIfAbsent(chunk, unused -> new HashSet<>()).add(this);
        }
        saved.setDirty();
    }

    void close(ServerLevel level) {
        var scans = IN_FLIGHT.get(level);
        if (scans != null) {
            scans.remove(this);
            if (scans.isEmpty()) IN_FLIGHT.remove(level);
        }
        chunks.clear();
        dirty.clear();
    }

    @Override
    public void onBlockStateChanged(BlockPos position, BlockState newState) {
        if (!(world instanceof ServerLevel level) || !isPosInCache(position)) return;
        var saved = MultiblockWorldSavedData.getOrCreate(level);
        if (saved.mapping.get(controllerPos) != this) return;
        if (controllerPos.equals(position)) {
            if (!level.hasChunkAt(position)) return;
            var controller = getController();
            var current = level.getBlockState(position);
            if (controller instanceof OrbitalControllerMachine machine && controller == lastController
                    && !facingStillMatches(current)) {
                match(position); // retain the facing-specific error as the reason for invalidation
                machine.onStructureInvalid();
                saved.removeMapping(this);
            } else {
                super.onBlockStateChanged(position, current);
            }
            return;
        }
        if (hasError() || !(getController() instanceof OrbitalControllerMachine machine)
                || !machine.isFormed() || machine.getMultiblockState() != this) return;
        var priorPart = parts.get(position.asLong());
        // A mapped edit revalidates the changed requirement, not all 14.86 million candidates.
        boolean valid = match(position);
        if (valid && parts.get(position.asLong()) == priorPart) return;
        machine.setFlipped(false);
        machine.onStructureInvalid();
        saved.removeMapping(this);
    }
}
