package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumHazardHud;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Personal impact receipt. No packet can request or trigger a damage calculation. */
public record MillenniumHazardPacket(ResourceLocation dimension, BlockPos controller, int player, boolean flare, float loss) {
    public MillenniumHazardPacket {
        if (!Float.isFinite(loss) || loss < 0) throw new IllegalArgumentException("Invalid health loss");
    }

    public MillenniumHazardPacket(FriendlyByteBuf in) {
        this(in.readResourceLocation(), in.readBlockPos(), in.readVarInt(), in.readBoolean(), in.readFloat());
    }

    public void encode(FriendlyByteBuf out) {
        out.writeResourceLocation(dimension);
        out.writeBlockPos(controller);
        out.writeVarInt(player);
        out.writeBoolean(flare);
        out.writeFloat(loss);
    }

    public static void handle(MillenniumHazardPacket packet, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        if (ctx.getDirection().getReceptionSide().isClient()) ctx.enqueueWork(() -> MillenniumHazardHud.receive(packet));
        ctx.setPacketHandled(true);
    }
}
