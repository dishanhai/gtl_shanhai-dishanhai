package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.item.DShanhaiItems;
import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalConfig;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiTerminalAeBinding;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiTerminalMaterialService;
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Result;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockState;

import java.util.BitSet;
import java.util.function.Function;
import java.util.function.Predicate;

/** A live tool and controller authorize one job. No inventory reservation survives a placement. */
final class HelioliftTerminalConstruction {
    private static final ShanhaiTerminalMaterialService MATERIALS = new ShanhaiTerminalMaterialService();
    private final ServerPlayer player;
    private final HelioliftControllerMachine machine;
    private final ItemStack tool, initial;
    private final boolean creative, useAe;
    private final Predicate<BitSet> afterScan;
    private Component missing;

    HelioliftTerminalConstruction(ServerPlayer player, HelioliftControllerMachine machine, ItemStack tool,
                                  Predicate<BitSet> afterScan) {
        this.player = player;
        this.machine = machine;
        this.tool = tool;
        this.afterScan = afterScan;
        creative = player.isCreative();
        useAe = !creative && tool.is(DShanhaiItems.ULTIMATE_TERMINAL.get())
                && ShanhaiUltimateTerminalConfig.isAeMode(tool);
        initial = tool.copy();
    }

    boolean allowed() {
        var level = player.serverLevel();
        var pos = machine.getPos();
        if (level != machine.getLevel() || !level.getServer().isSameThread()) return false;
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(pos) == machine.getHolder()
                && machine.getHolder().getMetaMachine() == machine
                && level.getServer().getPlayerList().getPlayer(player.getUUID()) == player
                && player.isAlive() && !player.isSpectator() && player.isCreative() == creative
                && player.connection != null && player.connection.isAcceptingMessages()
                && (player.getMainHandItem() == tool || player.getOffhandItem() == tool)
                && HelioliftControllerMachine.isBuilder(tool) && ItemStack.isSameItemSameTags(tool, initial)
                && player.canReach(pos, 0) && MachineEditAccess.allowed(player, pos);
    }

    boolean afterScan(HelioliftConstruction plan) {
        return afterScan.test(plan.installed());
    }

    Result place(BlockState expected, Function<Debit, Result> write) {
        if (!allowed()) return Result.DENIED;
        if (creative) return write.apply(null);
        var ae = useAe ? ShanhaiTerminalAeBinding.resolve(player, tool) : null;
        var material = takeOne(HelioliftMaterials.panelStack(expected), expected.getBlock(),
                wanted -> MATERIALS.takeOne(player, ae, wanted));
        var item = material.item();
        if (item.isEmpty()) {
            missing = material.wanted().getHoverName();
            return Result.DENIED;
        }
        return paid(debit -> material.matches() ? write.apply(debit) : Result.DENIED, () -> {
            if (!MATERIALS.refund(player, ae, item)) player.drop(item, false);
        });
    }

    record Material(ItemStack wanted, ItemStack item) {
        boolean matches() {
            return item.getCount() == 1 && ItemStack.isSameItemSameTags(item, wanted);
        }
    }

    static Material takeOne(ItemStack panel, ItemLike part, Function<ItemStack, ItemStack> take) {
        // Keep the generic stock available for other finishes.
        if (!panel.isEmpty()) {
            var recovered = take.apply(panel);
            if (!recovered.isEmpty()) return new Material(panel, recovered);
        }
        var plain = new ItemStack(part);
        return new Material(plain, take.apply(plain));
    }

    // A failed setBlock or a listener exception alone cannot prove the world was restored.
    static final class Debit {
        private boolean refundable = true;
        private BlockPos placement;

        void beginWrite(BlockPos pos) {
            refundable = false;
            placement = pos.immutable();
        }

        void changed(BlockPos pos) {
            if (pos.equals(placement)) placement = null;
        }

        boolean ownsPlacement() { return placement != null; }
        void rolledBack() { refundable = ownsPlacement(); }
    }

    static Result paid(Function<Debit, Result> write, Runnable refund) {
        var debit = new Debit();
        Result placement = null;
        try {
            placement = write.apply(debit);
            return placement;
        } finally {
            if (placement != Result.PLACED && debit.refundable) refund.run();
        }
    }

    void stopped(Component reason, HelioliftConstruction plan) {
        player.sendSystemMessage(Component.translatable("gt_shanhai.heliolift.terminal.stopped",
                missing == null ? reason : Component.translatable("gt_shanhai.heliolift.terminal.missing", missing),
                plan.position().toShortString(), plan.placed()));
    }
}
