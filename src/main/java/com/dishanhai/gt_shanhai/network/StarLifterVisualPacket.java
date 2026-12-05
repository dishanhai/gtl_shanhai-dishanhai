package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialState;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterBlockModels;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkEvent;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Telemetry updates never replace the installation or resend its geometry. */
public record StarLifterVisualPacket(ResourceLocation dimension, List<Update> updates) {
    public record Update(long controller, long installationTick, StarLifterVisualState visual, StarLifterMaterialState materials) {
        public Update(long controller, long installationTick, StarLifterVisualState visual) {
            this(controller, installationTick, visual, null);
        }
    }

    public StarLifterVisualPacket(FriendlyByteBuf buffer) {
        this(StarLifterPacketBudget.readDimension(buffer), StarLifterPacketBudget.readEntries(buffer, input ->
                new Update(input.readLong(), input.readLong(), StarLifterVisualState.read(input),
                        input.readNullable(StarLifterMaterialState::read))));
    }

    public static void sendBatches(ResourceLocation dimension, List<Update> updates, Consumer<StarLifterVisualPacket> send) {
        for (int start = 0; start < updates.size();) {
            int end = StarLifterPacketBudget.end(dimension, updates, start, Update::materials);
            send.accept(new StarLifterVisualPacket(dimension, updates.subList(start, end)));
            start = end;
        }
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(dimension);
        buffer.writeCollection(updates, (output, update) -> {
            output.writeLong(update.controller()).writeLong(update.installationTick());
            update.visual().write(output);
            output.writeNullable(update.materials(), (buf, state) -> state.write(buf));
        });
    }

    public static void handle(StarLifterVisualPacket packet, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        ctx.enqueueWork(() -> StarLifterBlockModels.acceptVisuals(packet.dimension(), packet.updates()));
        ctx.setPacketHandled(true);
    }
}
