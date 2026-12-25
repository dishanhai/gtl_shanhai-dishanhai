package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumRenderer;
import com.dishanhai.gt_shanhai.client.renderer.StellarLoadView;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

/** One controller change, independent of block-entity tracking range. Null facing removes it. */
public record MillenniumSyncPacket(ResourceLocation dimension, BlockPos controller, @Nullable Direction front,
                                    long startTick, MillenniumWork work, int pulseStyle) {
    public MillenniumSyncPacket {
        if ((pulseStyle & ~127) != 0 || (pulseStyle & 31) > 27) throw new IllegalArgumentException("Invalid pulse style");
    }

    public MillenniumSyncPacket(ResourceLocation dimension, BlockPos controller, @Nullable Direction front,
                                long startTick, MillenniumWork work) {
        this(dimension, controller, front, startTick, work, 0);
    }
    public MillenniumSyncPacket(ResourceLocation dimension, BlockPos controller, @Nullable Direction front, long startTick) {
        this(dimension, controller, front, startTick, MillenniumWork.idle(5, "off"));
    }

    public MillenniumSyncPacket(FriendlyByteBuf buffer) {
        this(buffer.readResourceLocation(), buffer.readBlockPos(),
                buffer.readNullable(input -> input.readEnum(Direction.class)), buffer.readLong(), MillenniumWork.read(buffer),
                buffer.readUnsignedByte());
        if (front != null && !front.getAxis().isHorizontal()) throw new IllegalArgumentException("Vertical shell axis");
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(dimension);
        buffer.writeBlockPos(controller);
        buffer.writeNullable(front, FriendlyByteBuf::writeEnum);
        buffer.writeLong(startTick);
        work.write(buffer);
        buffer.writeByte(pulseStyle);
    }

    public static void handle(MillenniumSyncPacket packet, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        ctx.enqueueWork(() -> Client.apply(packet));
        ctx.setPacketHandled(true);
    }

    private static final class Client {
        static void apply(MillenniumSyncPacket packet) {
            var level = Minecraft.getInstance().level;
            if (level != null && MillenniumWorld.apply(level, packet, MillenniumRenderer::refresh)
                    && packet.front() == null) StellarLoadView.remove(level, packet.controller());
        }
    }
}
