package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.client.gui.terminal.UltimateTerminalScreen;
import com.dishanhai.gt_shanhai.common.item.DShanhaiItems;
import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalConfig;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiTerminalAeBinding;
import net.minecraft.client.Minecraft;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** Read-only status for the terminal in the requesting player's hand. */
public final class UltimateTerminalNetworkStatus {
    public enum Access { UNBOUND, UNLOADED, UNAVAILABLE, AVAILABLE }

    private UltimateTerminalNetworkStatus() {}

    public record Request(InteractionHand hand, long sequence) {
        public Request(FriendlyByteBuf buf) { this(buf.readEnum(InteractionHand.class), buf.readVarLong()); }

        public void encode(FriendlyByteBuf buf) {
            buf.writeEnum(hand);
            buf.writeVarLong(sequence);
        }

        public static void handle(Request packet, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            context.enqueueWork(() -> {
                var player = context.getSender();
                if (player == null) return;
                var held = player.getItemInHand(packet.hand);
                if (!held.is(DShanhaiItems.ULTIMATE_TERMINAL.get())) return;
                var terminal = held.copy();
                var bound = ShanhaiUltimateTerminalConfig.getBoundAe(terminal);
                Access access = Access.UNBOUND;
                if (bound != null) {
                    var level = player.serverLevel().getServer().getLevel(bound.dimension());
                    if (level == null || !level.hasChunkAt(bound.pos())) access = Access.UNLOADED;
                    else access = ShanhaiTerminalAeBinding.resolve(player, terminal) == null
                            ? Access.UNAVAILABLE : Access.AVAILABLE;
                }
                ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                        new Reply(packet.sequence, bound, access, ShanhaiUltimateTerminalConfig.isAeMode(terminal),
                                ShanhaiUltimateTerminalConfig.isOrderMode(terminal)));
            });
            context.setPacketHandled(true);
        }
    }

    public record Reply(long sequence, GlobalPos bound, Access access, boolean aeMode, boolean orderMode) {
        public Reply(FriendlyByteBuf buf) {
            this(buf.readVarLong(), readPosition(buf), buf.readEnum(Access.class), buf.readBoolean(), buf.readBoolean());
        }

        private static GlobalPos readPosition(FriendlyByteBuf buf) {
            if (!buf.readBoolean()) return null;
            return GlobalPos.of(ResourceKey.create(Registries.DIMENSION, buf.readResourceLocation()), buf.readBlockPos());
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeVarLong(sequence);
            buf.writeBoolean(bound != null);
            if (bound != null) {
                buf.writeResourceLocation(bound.dimension().location());
                buf.writeBlockPos(bound.pos());
            }
            buf.writeEnum(access);
            buf.writeBoolean(aeMode);
            buf.writeBoolean(orderMode);
        }

        public static void handle(Reply packet, Supplier<NetworkEvent.Context> supplier) {
            var context = supplier.get();
            context.enqueueWork(() -> applyClient(packet));
            context.setPacketHandled(true);
        }

        @OnlyIn(Dist.CLIENT)
        private static void applyClient(Reply packet) {
            if (Minecraft.getInstance().screen instanceof UltimateTerminalScreen screen) screen.acceptNetworkStatus(packet);
        }
    }
}
