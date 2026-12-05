// Author: dishanhai
package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalMaterialPlayback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** Active sites in one dimension, independent of controller chunk tracking. */
public record OrbitalMaterialPacket(ResourceLocation dimension, List<BlockPos> origins) {
    public OrbitalMaterialPacket(FriendlyByteBuf buffer) {
        this(buffer.readResourceLocation(), buffer.readList(FriendlyByteBuf::readBlockPos));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(dimension);
        buffer.writeCollection(origins, FriendlyByteBuf::writeBlockPos);
    }

    public static void handle(OrbitalMaterialPacket packet, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        ctx.enqueueWork(() -> OrbitalMaterialPlayback.accept(packet));
        ctx.setPacketHandled(true);
    }
}
