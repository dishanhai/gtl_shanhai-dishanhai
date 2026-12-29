// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.common.item.StarfallItems;
import com.dishanhai.gt_shanhai.common.item.StarfallRecovery;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockShapeInfo;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

public final class OrbitalControllerMachine extends MultiblockControllerMachine {
    public static final String ID = "chaos_controller";

    private OrbitalStructureScan matchState;
    private OrbitalStructureScan automaticScan;

    public OrbitalControllerMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    public static void register() {
        GTDishanhaiRegistration.REGISTRATE.multiblock(ID, OrbitalControllerMachine::new,
                        ControllerBlock::new, MetaMachineItem::new, OrbitalControllerBlockEntity::new)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .blockProp(properties -> properties.lightLevel(state -> 2))
                .modelRenderer(() -> new ResourceLocation("gt_shanhai", "block/chaos_controller"))
                .tooltips(Component.translatable(ChaosDeviceBlock.TEXT + "device.controller"))
                .pattern(OrbitalControllerPattern::create)
                .shapeInfos(OrbitalControllerPattern::previews)
                .multiblockPreviewRenderer(true, true)
                .register();
    }

    private OrbitalLayout currentLayout() {
        var level = getLevel();
        if (level instanceof ServerLevel server) {
            if (server.getServer().isSameThread()) return ChaosConstruction.orbitalLayout(server, getPos());
            var checked = matchState;
            return checked == null ? OrbitalLayout.DEFAULT : checked.layout;
        }
        if (level == null) return OrbitalLayout.DEFAULT;
        if (level.getBlockEntity(getPos()) instanceof OrbitalControllerBlockEntity entity) {
            var visual = entity.visualState();
            if (visual != null) {
                return visual.sealedHall() ? OrbitalLayout.SEALED : visual.rift() ? OrbitalLayout.RIFT : OrbitalLayout.LEGACY;
            }
        }
        return ChaosConstruction.recognizeUnregisteredLayout(level, getPos());
    }

    public OrbitalOrientation archiveOrientation() {
        // A placed controller identifies its local basis. Legacy geometry was always world-aligned.
        var level = getLevel();
        if (level instanceof ServerLevel server && server.getServer().isSameThread())
            return ChaosConstruction.archiveOrientation(server, getPos(), currentLayout());
        return currentLayout().orientation(getFrontFacing());
    }

    @Override
    public void setFrontFacing(Direction facing) {
        if (getLevel() instanceof ServerLevel level && level.getServer().isSameThread()) {
            if (!ChaosConstruction.canChangeFacing(level, getPos(), facing)) return;
            if (facing != getFrontFacing()) stopAutomaticScan(level);
        }
        super.setFrontFacing(facing);
    }

    @Override
    public BlockPattern getPattern() {
        return OrbitalControllerPattern.forLayout(getDefinition(), currentLayout());
    }

    public List<MultiblockShapeInfo> worldPreviewShapes() {
        return OrbitalControllerPattern.worldPreviews(getDefinition(), currentLayout(), archiveOrientation());
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel level) {
            var saved = MultiblockWorldSavedData.getOrCreate(level);
            saved.removeAsyncLogic(this);
            // Restored GT entries carry cache positions, not a live certificate for this block entity.
            var previous = saved.mapping.get(getPos());
            if (previous != null) saved.removeMapping(previous);
            if (isFormed()) onStructureInvalid();
            ChaosConstruction.onOrbitalLoaded(level, this);
        }
    }

    @Override
    public void onUnload() {
        if (getLevel() instanceof ServerLevel level) {
            stopAutomaticScan(level);
            if (matchState != null) {
                var saved = MultiblockWorldSavedData.getOrCreate(level);
                if (saved.mapping.get(getPos()) == matchState) saved.removeMapping(matchState);
                if (isFormed()) onStructureInvalid();
                matchState = null;
            }
            ChaosConstruction.onOrbitalUnloaded(level, this);
        }
        super.onUnload();
    }

    @Override
    public MultiblockState getMultiblockState() {
        return matchState == null ? super.getMultiblockState() : matchState;
    }

    @Override
    public void asyncCheckPattern(long period) {
        // Formation and rechecks use the shared chaos budget on the world thread.
    }

    @Override
    public boolean checkPattern() {
        if (getLevel() instanceof ServerLevel) return isFormed() && !getMultiblockState().hasError();
        return super.checkPattern();
    }

    @Override
    public void onPartUnload() {
        super.onPartUnload();
        if (getLevel() instanceof ServerLevel level) {
            stopAutomaticScan(level);
            MultiblockWorldSavedData.getOrCreate(level).removeAsyncLogic(this);
        }
    }

    void onRequiredChunkUnload(OrbitalStructureScan scan) {
        if (matchState == scan && isFormed() && !scan.hasError()) onPartUnload();
    }

    boolean needsAutomaticScan() {
        return !checkPattern();
    }

    void stopAutomaticScan(ServerLevel level) {
        if (automaticScan != null) {
            automaticScan.close(level);
            automaticScan = null;
        }
    }

    boolean advanceAutomaticScan(ServerLevel level, int budget) {
        var layout = ChaosConstruction.orbitalLayout(level, getPos());
        var orientation = ChaosConstruction.archiveOrientation(level, getPos(), layout);
        if (automaticScan != null && (automaticScan.layout != layout || automaticScan.orientation != orientation))
            stopAutomaticScan(level);
        if (automaticScan == null) {
            if (matchState != null && matchState.layout == layout && matchState.orientation == orientation && matchState.error != null && matchState.error != MultiblockState.UNLOAD_ERROR
                    && matchState.getPos() != null && level.hasChunkAt(matchState.getPos())
                    && !matchState.requirementPresent(level)) {
                return false;
            }
            automaticScan = new OrbitalStructureScan(level, this, layout, orientation);
        }
        var scan = automaticScan;
        var result = advanceScan(level, scan, budget);
        if (result == OrbitalStructureScan.Result.PASSED || result == OrbitalStructureScan.Result.FAILED) {
            stopAutomaticScan(level);
        }
        return result != OrbitalStructureScan.Result.WAITING || scan.cellsRead() > 0;
    }

    OrbitalStructureScan.Result advanceScan(ServerLevel level, OrbitalStructureScan scan, int budget) {
        var lock = getPatternLock();
        if (!lock.tryLock()) return OrbitalStructureScan.Result.RUNNING;
        try {
            var result = scan.advance(level, budget);
            if (result == OrbitalStructureScan.Result.PASSED) {
                if (scan.getController() != this) {
                    scan.setError(MultiblockState.UNLOAD_ERROR);
                    return OrbitalStructureScan.Result.FAILED;
                }
                if (!checkPattern()) {
                    matchState = scan;
                    scan.finishMatchContext();
                    setFlipped(false);
                    onStructureFormed();
                    scan.publishMapping(level);
                    MultiblockWorldSavedData.getOrCreate(level).removeAsyncLogic(this);
                }
            } else if (result == OrbitalStructureScan.Result.FAILED) {
                if (isFormed()) {
                    var saved = MultiblockWorldSavedData.getOrCreate(level);
                    saved.removeMapping(getMultiblockState());
                    onStructureInvalid();
                }
                matchState = scan;
                ChaosConstruction.publishFirstOrbitalFault(level, this, scan);
            }
            return result;
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        if (getLevel() instanceof ServerLevel level) {
            if (matchState != null) ChaosConstruction.onOrbitalFormed(level, getPos(), matchState.layout, matchState.orientation);
        }
    }

    @Override
    public InteractionResult onUse(BlockState state, Level level, BlockPos pos, Player player,
                                   InteractionHand hand, BlockHitResult hit) {
        if (!player.getItemInHand(hand).isEmpty()) {
            return StarfallRecovery.use(this, level, pos, player, hand, StarfallItems.RELIC.get(),
                    operator -> StarfallForecast.issue(operator, pos));
        }
        if (player.isShiftKeyDown() && !isFormed()) {
            return super.onUse(state, level, pos, player, hand, hit);
        }
        if (level instanceof ServerLevel server && player instanceof ServerPlayer operator
                && level.mayInteract(player, pos)) {
            ChaosConstruction.useOrbital(server, pos, operator, hand, ChaosDeviceBlock.Device.CONTROLLER);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static final class ControllerBlock extends MetaMachineBlock {
        ControllerBlock(Properties properties, MachineDefinition definition) {
            super(properties, definition);
        }
    }
}
