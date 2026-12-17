package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** The full rings can be in view while the controller is outside block entity tracking range. */
public record AsteriaSyncPacket(ResourceLocation dimension, BlockPos controller, @Nullable Direction front,
                                long ticks, int progress, int duration, boolean working, long completion) {
    public AsteriaSyncPacket {
        if (front != null && !front.getAxis().isHorizontal() || ticks < 0 || progress < 0 ||
                progress > duration || working && progress == duration)
            throw new IllegalArgumentException("Invalid ASTERIA work sample");
        controller = controller.immutable();
    }

    public AsteriaSyncPacket(FriendlyByteBuf buf) {
        this(buf.readResourceLocation(), buf.readBlockPos(), buf.readNullable(b -> b.readEnum(Direction.class)),
                buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readLong());
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeResourceLocation(dimension);
        buf.writeBlockPos(controller);
        buf.writeNullable(front, FriendlyByteBuf::writeEnum);
        buf.writeVarLong(ticks);
        buf.writeVarInt(progress);
        buf.writeVarInt(duration);
        buf.writeBoolean(working);
        buf.writeLong(completion);
    }

    public static void handle(AsteriaSyncPacket packet, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        ctx.enqueueWork(() -> AsteriaRenderer.receive(packet));
        ctx.setPacketHandled(true);
    }
}
