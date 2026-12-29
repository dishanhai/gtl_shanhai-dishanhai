package com.dishanhai.gt_shanhai.common.item;

import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;

import java.util.Locale;
import java.util.function.Function;

/** Handles only deliberate main-hand deposits, before GT opens the ordinary machine UI. */
public final class StarfallRecovery {
    public enum Result { DENIED, FULL, IDLE, FORECAST, OMEGA, QUEUED, LOADED }

    private StarfallRecovery() {}

    public static InteractionResult use(MetaMachine machine, Level world, BlockPos pos, Player player,
                                        InteractionHand hand, Item item, Function<ServerPlayer, Result> action) {
        if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().is(item)) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer operator) || player instanceof FakePlayer
                || !(world instanceof ServerLevel level) || !level.getServer().isSameThread()) return InteractionResult.FAIL;
        if (operator.getCooldowns().isOnCooldown(item)) return InteractionResult.CONSUME;
        var result = Result.DENIED;
        if (operator.serverLevel() == level && operator.isAlive() && !operator.isSpectator()
                && operator.containerMenu == operator.inventoryMenu && operator.canReach(pos, 0)
                && ReplaySaveGuard.allowsMutation() && MachineEditAccess.allowed(operator, level, pos)
                && !machine.isInValid() && MetaMachine.getMachine(level, pos) == machine
                && operator.getMainHandItem().is(item)) {
            // Reserve before the debit. A repeated click must not pay for two exchanges.
            operator.getCooldowns().addCooldown(item, 20);
            result = action.apply(operator);
            if (result == Result.FORECAST || result == Result.LOADED) {
                operator.getInventory().setChanged();
                operator.inventoryMenu.broadcastChanges();
            } else {
                operator.getCooldowns().removeCooldown(item);
            }
        }
        operator.displayClientMessage(Component.translatable("gt_shanhai.starfall.recovery."
                + result.name().toLowerCase(Locale.ROOT)), true);
        return InteractionResult.CONSUME;
    }
}
