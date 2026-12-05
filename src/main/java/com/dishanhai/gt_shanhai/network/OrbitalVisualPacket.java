// Author: dishanhai
package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Supplier;

/** A player's nearby orbital sites, including sites outside controller chunk tracking. */
public record OrbitalVisualPacket(ResourceLocation dimension, List<CompoundTag> sites) {
    public OrbitalVisualPacket(FriendlyByteBuf buffer) {
        this(buffer.readResourceLocation(), buffer.readList(buf -> {
            CompoundTag tag = buf.readNbt();
            return tag == null ? new CompoundTag() : tag;
        }));
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(dimension);
        buffer.writeCollection(sites, FriendlyByteBuf::writeNbt);
    }

    public static void handle(OrbitalVisualPacket packet, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        ctx.enqueueWork(() -> OrbitalControllerBlockEntity.acceptVisuals(packet.dimension(), packet.sites()));
        ctx.setPacketHandled(true);
    }
}
