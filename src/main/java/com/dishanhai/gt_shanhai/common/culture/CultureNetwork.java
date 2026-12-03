package com.dishanhai.gt_shanhai.common.culture;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.culture.CultureClient;
import io.netty.handler.codec.DecoderException;
import net.minecraft.client.Minecraft;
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

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/** The client may request its own read-only history. Receipt publication stays server-side. */
public final class CultureNetwork {
    private static final String VERSION = "1";
    public static final int HISTORY_LIMIT = 128;
    private static final int REQUEST_INTERVAL = 100;
    private static final int TEXT_LIMIT = 160;
    private static final int ID_LIMIT = 192;
    private static final int UNLOCK_LIMIT = 1024;
    private static final WeakHashMap<ServerPlayer, Long> LAST_REQUEST = new WeakHashMap<>();
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "culture"), () -> VERSION,
            NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));

    private CultureNetwork() {}

    public static void init() {
        CHANNEL.messageBuilder(Request.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {}).decoder(buffer -> new Request())
                .consumerMainThread((message, context) -> onRequest(context.get().getSender())).add();
        CHANNEL.messageBuilder(Update.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Update::write).decoder(Update::read)
                .consumerMainThread((message, context) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                        CultureClient.receive(message.notices, message.snapshot, message.archives, message.achievements)))
                .add();
    }

    public static boolean supported(Connection connection) {
        return CHANNEL.isRemotePresent(connection);
    }

    public static void requestSnapshot() {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null && supported(connection.getConnection())) CHANNEL.sendToServer(new Request());
    }

    public static void publish(ServerPlayer player, CultureNotice notice, Set<ResourceLocation> archives,
                               Set<ResourceLocation> achievements) {
        send(player, new Update(false, List.of(notice), archives, achievements));
    }

    public static void snapshot(ServerPlayer player, List<CultureNotice> notices, Set<ResourceLocation> archives,
                                Set<ResourceLocation> achievements) {
        send(player, new Update(true, notices, archives, achievements));
    }

    private static void onRequest(ServerPlayer player) {
        if (player == null || player.getServer() == null) return;
        long now = player.getServer().overworld().getGameTime();
        Long previous = LAST_REQUEST.get(player);
        if (previous != null && now - previous < REQUEST_INTERVAL) return;
        LAST_REQUEST.put(player, now);
        CultureEvents.synchronize(player);
    }

    private static void send(ServerPlayer player, Update update) {
        if (supported(player.connection.connection)) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), update);
        }
    }

    private record Request() {}

    record Update(boolean snapshot, List<CultureNotice> notices, Set<ResourceLocation> archives,
                  Set<ResourceLocation> achievements) {
        void write(FriendlyByteBuf buffer) {
            buffer.writeBoolean(snapshot);
            buffer.writeVarInt(notices.size());
            for (CultureNotice notice : notices) {
                writeId(buffer, notice.id());
                buffer.writeUtf(notice.category(), TEXT_LIMIT);
                buffer.writeUtf(notice.department(), TEXT_LIMIT);
                buffer.writeUtf(notice.rarity(), TEXT_LIMIT);
                buffer.writeVarInt(notice.rarityRank());
                buffer.writeUtf(notice.type(), TEXT_LIMIT);
                buffer.writeUtf(notice.title(), TEXT_LIMIT);
                buffer.writeUtf(notice.content(), TEXT_LIMIT);
                buffer.writeUtf(notice.icon(), TEXT_LIMIT);
                buffer.writeUtf(notice.animation(), TEXT_LIMIT);
                buffer.writeUtf(notice.sound(), TEXT_LIMIT);
                buffer.writeVarInt(notice.durationTicks());
                buffer.writeBoolean(notice.dismissible());
                buffer.writeVarLong(notice.count());
                buffer.writeVarLong(notice.firstTick());
                buffer.writeVarLong(notice.lastTick());
                buffer.writeBoolean(notice.preview());
            }
            writeIds(buffer, archives);
            writeIds(buffer, achievements);
        }

        static Update read(FriendlyByteBuf buffer) {
            boolean snapshot = buffer.readBoolean();
            int count = readSize(buffer, HISTORY_LIMIT);
            var notices = new ArrayList<CultureNotice>(count);
            for (int i = 0; i < count; i++) {
                notices.add(new CultureNotice(readId(buffer), buffer.readUtf(TEXT_LIMIT), buffer.readUtf(TEXT_LIMIT),
                        buffer.readUtf(TEXT_LIMIT), buffer.readVarInt(), buffer.readUtf(TEXT_LIMIT),
                        buffer.readUtf(TEXT_LIMIT), buffer.readUtf(TEXT_LIMIT), buffer.readUtf(TEXT_LIMIT),
                        buffer.readUtf(TEXT_LIMIT), buffer.readUtf(TEXT_LIMIT), buffer.readVarInt(), buffer.readBoolean(),
                        buffer.readVarLong(), buffer.readVarLong(), buffer.readVarLong(), buffer.readBoolean()));
            }
            return new Update(snapshot, List.copyOf(notices), readIds(buffer), readIds(buffer));
        }

        private static void writeIds(FriendlyByteBuf buffer, Set<ResourceLocation> ids) {
            buffer.writeVarInt(ids.size());
            ids.forEach(id -> writeId(buffer, id));
        }

        private static Set<ResourceLocation> readIds(FriendlyByteBuf buffer) {
            int count = readSize(buffer, UNLOCK_LIMIT);
            var ids = new LinkedHashSet<ResourceLocation>(count);
            for (int i = 0; i < count; i++) ids.add(readId(buffer));
            return Set.copyOf(ids);
        }

        private static void writeId(FriendlyByteBuf buffer, ResourceLocation id) {
            buffer.writeUtf(id.toString(), ID_LIMIT);
        }

        private static ResourceLocation readId(FriendlyByteBuf buffer) {
            return ResourceLocation.parse(buffer.readUtf(ID_LIMIT));
        }

        private static int readSize(FriendlyByteBuf buffer, int limit) {
            int size = buffer.readVarInt();
            if (size < 0 || size > limit) throw new DecoderException("Invalid culture packet size " + size);
            return size;
        }
    }
}
