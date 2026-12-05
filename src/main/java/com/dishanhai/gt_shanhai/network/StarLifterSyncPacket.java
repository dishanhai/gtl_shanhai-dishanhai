package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialState;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterBlockModels;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Login and dimension changes send a complete topology. Structural changes send one replacement or removal. */
public record StarLifterSyncPacket(ResourceLocation dimension, List<StarLifterInstallation> installations,
                                   boolean fullSnapshot, @Nullable String removed, int part, boolean last) {
    public StarLifterSyncPacket(ResourceLocation dimension, List<StarLifterInstallation> installations,
                               boolean fullSnapshot, @Nullable String removed) {
        this(dimension, installations, fullSnapshot, removed, 0, true);
    }

    public StarLifterSyncPacket(ResourceLocation dimension, List<StarLifterInstallation> installations) {
        this(dimension, installations, true, null);
    }

    public static void sendFull(ResourceLocation dimension, List<StarLifterInstallation> sites,
                                Consumer<StarLifterSyncPacket> send) {
        int start = 0;
        int part = 0;
        do {
            int end = StarLifterPacketBudget.end(dimension, sites, start, StarLifterInstallation::materials);
            send.accept(new StarLifterSyncPacket(dimension, sites.subList(start, end), true, null, part++, end == sites.size()));
            start = end;
        } while (start < sites.size());
    }

    public static StarLifterSyncPacket upsert(ResourceLocation dimension, StarLifterInstallation installation) {
        return new StarLifterSyncPacket(dimension, List.of(installation), false, null);
    }

    public static StarLifterSyncPacket remove(ResourceLocation dimension, String name) {
        return new StarLifterSyncPacket(dimension, List.of(), false, name);
    }

    public StarLifterSyncPacket(FriendlyByteBuf buffer) {
        this(StarLifterPacketBudget.readDimension(buffer), StarLifterPacketBudget.readEntries(buffer, buf -> {
            var installation = new StarLifterInstallation(buf.readUtf(64),
                    new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
                    buf.readFloat(), buf.readFloat(), buf.readLong());
            installation.setVisual(StarLifterVisualState.read(buf));
            installation.setMaterials(buf.readNullable(StarLifterMaterialState::read));
            return installation;
        }), buffer.readBoolean(), buffer.readNullable(buf -> buf.readUtf(64)), buffer.readVarInt(), buffer.readBoolean());
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeResourceLocation(dimension);
        buffer.writeCollection(installations, (buf, installation) -> {
            buf.writeUtf(installation.name(), 64);
            Vec3 center = installation.center();
            buf.writeDouble(center.x);
            buf.writeDouble(center.y);
            buf.writeDouble(center.z);
            buf.writeFloat(installation.radius());
            buf.writeFloat(installation.heading());
            buf.writeLong(installation.startTick());
            installation.visual().write(buf);
            buf.writeNullable(installation.materials(), (output, state) -> state.write(output));
        });
        buffer.writeBoolean(fullSnapshot);
        buffer.writeNullable(removed, (buf, name) -> buf.writeUtf(name, 64));
        buffer.writeVarInt(part).writeBoolean(last);
    }

    public static void handle(StarLifterSyncPacket packet, Supplier<NetworkEvent.Context> context) {
        var ctx = context.get();
        ctx.enqueueWork(() -> StarLifterBlockModels.acceptSnapshot(packet));
        ctx.setPacketHandled(true);
    }
}
