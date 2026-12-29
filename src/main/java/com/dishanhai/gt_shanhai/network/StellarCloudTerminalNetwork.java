package com.dishanhai.gt_shanhai.network;

import appeng.menu.implementations.PatternAccessTermMenu;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudTerminal;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** 可選通道同時標識兩端均支援雲端管理和客戶端本地化搜尋。 */
public final class StellarCloudTerminalNetwork {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(GTDishanhaiMod.MOD_ID, "cloud_terminal"), () -> VERSION,
            NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));

    private StellarCloudTerminalNetwork() {}

    public static void init() {
        StellarCloudTerminal.register();
        CHANNEL.messageBuilder(Open.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((request, buffer) -> buffer.writeVarInt(request.menuId()))
                .decoder(buffer -> new Open(buffer.readVarInt()))
                .consumerMainThread((request, context) -> {
                    var player = context.get().getSender();
                    if (player != null && player.containerMenu instanceof PatternAccessTermMenu menu
                            && menu.containerId == request.menuId() && supported(player.connection.connection)) {
                        StellarCloudTerminal.open(player, menu);
                    }
                }).add();
    }

    public static boolean supported(Connection connection) {
        return connection != null && (connection.isMemoryConnection() || CHANNEL.isRemotePresent(connection));
    }

    public static void request(Connection connection, int menuId) {
        if (supported(connection)) CHANNEL.sendToServer(new Open(menuId));
    }

    private record Open(int menuId) {}
}
