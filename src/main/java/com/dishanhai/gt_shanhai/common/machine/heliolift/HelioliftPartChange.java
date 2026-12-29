package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.gregtechceu.gtceu.api.block.IMachineBlock;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.gtlcore.gtlcore.api.pattern.PatternRetryController;

import javax.annotation.Nullable;
import java.util.Set;

/** GTL fix5 ignores bus and tank updates even when a new part replaces a panel or obstructs a beam. */
public final class HelioliftPartChange {
    private HelioliftPartChange() {}

    /** Called on the world thread for a formed Heliolift's non-controller notifications only. */
    public static boolean handle(HelioliftControllerMachine machine, MultiblockState structure,
                                 ServerLevel level, BlockPos pos) {
        if (!(structure.lastController instanceof PatternRetryController retry)) return false;
        if (machine.isInValid() || structure != machine.getMultiblockState()
                || MultiblockWorldSavedData.getOrCreate(level).mapping.get(structure.controllerPos) != structure
                || !structure.isPosInCache(pos)) return true;
        var chunk = HelioliftInspection.chunk(level, pos);
        if (chunk == null) return true;
        var state = chunk.getBlockState(pos);
        var entity = chunk.getBlockEntities().get(pos);
        var current = entity instanceof IMachineBlockEntity holder && holder.getMetaMachine() instanceof IMultiPart part
                ? part : null;
        if (current == null && !(state.getBlock() instanceof IMachineBlock)) return false;

        // Never let getParts() rebuild its cache from the replacement before checking the old match.
        boolean valid = current != null && !structure.hasError() && machine.hatchPosition(pos)
                && HelioliftHatches.accepts(state, machine.unified())
                && current.self().getDefinition().getBlock() == state.getBlock()
                && current.self().getHolder() == entity && !current.self().isInValid();
        recheck(structure, retry, current, valid);
        return true;
    }

    static void recheck(MultiblockState structure, PatternRetryController retry, @Nullable IMultiPart current,
                        boolean validHatch) {
        if (validHatch && current != null && current.hasController(structure.controllerPos)) {
            for (var matched : structure.getMatchContext().getOrDefault("parts", Set.of())) {
                if (matched == current) return;
            }
        }
        // The GTL entry point handles the pattern lock, reentrant updates, mappings and invalidation.
        retry.gtlcore$onStructureBlockChanged(false);
    }
}
