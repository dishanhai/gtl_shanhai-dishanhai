package com.dishanhai.gt_shanhai.common.item;

import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.Event.Result;

import java.util.UUID;

/** The address finds a loaded machine. Only the server-side instance ID can confirm the recorded source. */
public final class GuixuLinkAccess {
    private static final String INSTANCE = "sourceInstance";

    private GuixuLinkAccess() {}

    /** Forge can still call Item.useOn after a block interaction is denied. */
    public static Result itemUse(Class<? extends Item> type, Result useBlock, Result useItem) {
        if (useBlock == Result.DENY && (GuixuHyperdimensionalLinkModuleItem.class.isAssignableFrom(type)
                || GuixuNyarlathotepLinkModuleItem.class.isAssignableFrom(type)
                || NyarlathotepEchoLinkModuleItem.class.isAssignableFrom(type))) return Result.DENY;
        return useItem;
    }

    static void record(CompoundTag address, UUID instance) {
        address.putUUID(INSTANCE, instance);
    }

    static boolean matches(CompoundTag address, UUID live) {
        return address.hasUUID(INSTANCE) && address.getUUID(INSTANCE).equals(live);
    }

    static boolean mayEdit(Player player, MetaMachine machine) {
        if (player instanceof ServerPlayer serverPlayer && player.isAlive() && !player.isSpectator()
                && machine.getLevel() instanceof ServerLevel level && !machine.isInValid()
                && level.getServer() == serverPlayer.serverLevel().getServer()
                && MachineEditAccess.allowed(serverPlayer, level, machine.getPos())
                && MetaMachine.getMachine(level, machine.getPos()) == machine) return true;
        player.displayClientMessage(Component.translatable("gt_shanhai.millennium.ui.pulse.receipt.denied")
                .withStyle(ChatFormatting.RED), true);
        return false;
    }
}
