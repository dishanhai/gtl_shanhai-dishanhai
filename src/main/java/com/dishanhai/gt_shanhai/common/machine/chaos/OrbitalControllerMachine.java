// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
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

public final class OrbitalControllerMachine extends MultiblockControllerMachine {
    public static final String ID = "chaos_controller";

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
                .shapeInfo(OrbitalControllerPattern::preview)
                .multiblockPreviewRenderer(true, true)
                .register();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() instanceof ServerLevel level) {
            MultiblockWorldSavedData.getOrCreate(level).removeAsyncLogic(this);
        }
    }

    @Override
    public boolean isFormed() {
        return getLevel() instanceof ServerLevel level
                ? ChaosConstruction.isCertified(level, getPos())
                : ((OrbitalControllerBlockEntity) getHolder()).certified();
    }

    // Verification is budgeted in ChaosConstruction; GT must not register every cell for async rechecks.
    @Override
    public boolean checkPattern() {
        return isFormed();
    }

    @Override
    public void onRotated(Direction oldFacing, Direction newFacing) {
        // Facing changes the console model. The engineering grid is fixed to world coordinates.
    }

    @Override
    public InteractionResult onUse(BlockState state, Level level, BlockPos pos, Player player,
                                   InteractionHand hand, BlockHitResult hit) {
        if (!player.getItemInHand(hand).isEmpty()) return InteractionResult.PASS;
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
