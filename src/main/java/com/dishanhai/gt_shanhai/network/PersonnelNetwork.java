// Author: dishanhai
package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.personnel.PersonnelClient;
import com.dishanhai.gt_shanhai.common.personnel.PersonnelService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class PersonnelNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "personnel"), () -> VERSION,
            NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));

    private PersonnelNetwork() {}

    public static void init() {
        CHANNEL.messageBuilder(Request.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Request::encode).decoder(Request::decode)
                .consumerMainThread((message, context) -> {
                    var player = context.get().getSender();
                    if (player != null) PersonnelService.handle(player, message.action, message.value);
                }).add();
        CHANNEL.messageBuilder(Snapshot.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Snapshot::encode).decoder(Snapshot::decode)
                .consumerMainThread((message, context) -> {
                    var origin = context.get().getNetworkManager();
                    DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> PersonnelClient.receive(origin, message.data, message.open));
                }).add();
    }

    public static boolean supported(Connection connection) {
        return CHANNEL.isRemotePresent(connection);
    }

    public static void request(Connection connection, String action, String value) {
        if (supported(connection)) CHANNEL.sendToServer(new Request(action, value));
    }

    public static void sync(ServerPlayer player, CompoundTag data, boolean open) {
        if (supported(player.connection.connection)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Snapshot(data, open));
        }
    }

    private record Request(String action, String value) {
        void encode(FriendlyByteBuf buffer) {
            buffer.writeUtf(action, 24);
            buffer.writeUtf(value, 96);
        }

        static Request decode(FriendlyByteBuf buffer) {
            return new Request(buffer.readUtf(24), buffer.readUtf(96));
        }
    }

    private record Snapshot(CompoundTag data, boolean open) {
        void encode(FriendlyByteBuf buffer) {
            buffer.writeNbt(data);
            buffer.writeBoolean(open);
        }

        static Snapshot decode(FriendlyByteBuf buffer) {
            return new Snapshot(buffer.readNbt(), buffer.readBoolean());
        }
    }
}
