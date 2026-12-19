package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.client.renderer.StellarLoadView;
import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import com.dishanhai.gt_shanhai.common.time.ShanhaiWorldClock;
import com.dishanhai.gt_shanhai.common.time.replay.ShanhaiReplayGate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.function.Supplier;

/** Independent of structural snapshots so load changes never rebuild a shell or collision shape. */
public record StellarLoadPacket(ResourceLocation dimension, BlockPos controller, StellarLoad load) {
    public StellarLoadPacket(FriendlyByteBuf input) {
        this(input.readResourceLocation(), input.readBlockPos(), new StellarLoad(input.readUnsignedByte(),
                input.readUnsignedByte(), input.readUnsignedByte(), input.readUnsignedByte()));
    }

    public void encode(FriendlyByteBuf output) {
        output.writeResourceLocation(dimension);
        output.writeBlockPos(controller);
        output.writeByte(load.primary()).writeByte(load.secondary()).writeByte(load.transferByte())
                .writeByte(load.synthesisByte());
    }

    /** GTL shares an overworld epoch across dimensions. Wait for all cloud withdrawals and refunds. */
    public static boolean due(TickEvent.ServerTickEvent event) {
        return event.phase == TickEvent.Phase.END && !ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode())
                && event.getServer().overworld().getGameTime() % StellarLoad.PERIOD == 0;
    }

    public static void send(ServerLevel level, BlockPos controller, StellarLoad load) {
        StellarLoadPacket packet = null;
        for (var player : level.players()) {
            if (!controller.closerToCenterThan(player.position(), 768)) continue;
            if (packet == null) packet = new StellarLoadPacket(level.dimension().location(), controller.immutable(), load);
            ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
        }
    }

    public static void handle(StellarLoadPacket packet, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        ctx.enqueueWork(() -> StellarLoadView.receive(packet));
        ctx.setPacketHandled(true);
    }
}
