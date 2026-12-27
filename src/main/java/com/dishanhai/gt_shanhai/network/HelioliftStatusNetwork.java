package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Query;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatusService;
import io.netty.util.AttributeKey;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.NetworkRegistry;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

/** Optional transport. Never veto a login on D1's behalf; never infer a version from channel presence. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HelioliftStatusNetwork {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "heliolift_status");
    private static final String VERSION = "1";
    private static final AttributeKey<Gate> GATE = AttributeKey.valueOf("gt_shanhai:heliolift_status/gate");
    private static volatile boolean registered;

    private HelioliftStatusNetwork() {}

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            var channel = NetworkRegistry.newEventChannel(ID, () -> VERSION,
                    HelioliftStatusNetwork::acceptLogin, HelioliftStatusNetwork::acceptLogin);
            channel.addListener(HelioliftStatusNetwork::fromClient);
            channel.addListener(HelioliftStatusNetwork::fromServer);
            registered = true;
        });
    }

    static boolean acceptLogin(String ignored) { return true; }

    static boolean negotiated(@Nullable Map<ResourceLocation, String> channels) {
        return channels != null && VERSION.equals(channels.get(ID));
    }

    public static boolean supported(@Nullable Connection connection) {
        if (!registered || connection == null || !connection.isConnected()) return false;
        var data = NetworkHooks.getConnectionData(connection);
        return data != null && negotiated(data.getChannels());
    }

    /** One connection, at most one queued server task and one live client callback. No world or player cache. */
    static final class Gate {
        final AtomicBoolean queued = new AtomicBoolean();
        volatile Pending pending;
        private boolean seen;
        private int last;
        boolean admit(int tick) {
            if (seen && Integer.compareUnsigned(tick - last, 10) < 0) return false;
            seen = true;
            last = tick;
            return true;
        }
    }

    private static Gate gate(Connection connection) {
        var attr = connection.channel().attr(GATE);
        var gate = attr.get();
        if (gate != null) return gate;
        var created = new Gate();
        var existing = attr.setIfAbsent(created);
        return existing == null ? created : existing;
    }

    private record Pending(Query query, BiConsumer<Connection, HelioliftStatus> receive) {}

    /** Client thread. Register before sending. The UI owns client tick throttling, expiry and screen identity. */
    public static boolean request(Connection connection, Query query, BiConsumer<Connection, HelioliftStatus> receive) {
        if (!supported(connection) || connection.getSending() != PacketFlow.SERVERBOUND) return false;
        var gate = gate(connection);
        if (gate.pending != null) return false;
        gate.pending = new Pending(query, Objects.requireNonNull(receive));
        try {
            connection.send(new ServerboundCustomPayloadPacket(ID, HelioliftStatusCodec.encode(query)));
            return true;
        } catch (RuntimeException failed) {
            gate.pending = null;
            return false;
        }
    }

    /** Client thread. Local cancellation only, including on timeout, close, disconnect and view change. */
    public static void cancel(@Nullable Connection connection, Query query) {
        if (connection == null || connection.channel() == null) return;
        var gate = connection.channel().attr(GATE).get();
        if (gate != null && gate.pending != null && gate.pending.query.equals(query)) gate.pending = null;
    }

    static boolean allowed(boolean negotiated, PacketFlow sending, NetworkDirection direction, FriendlyByteBuf data) {
        if (!negotiated) return false;
        return switch (direction) {
            case PLAY_TO_SERVER -> sending == PacketFlow.CLIENTBOUND
                    && HelioliftStatusCodec.header(data, HelioliftStatusCodec.QUERY);
            case PLAY_TO_CLIENT -> sending == PacketFlow.SERVERBOUND
                    && HelioliftStatusCodec.header(data, HelioliftStatusCodec.STATUS);
            default -> false;
        };
    }

    private static void fromClient(NetworkEvent.ClientCustomPayloadEvent event) {
        var ctx = event.getSource().get();
        ctx.setPacketHandled(true);
        var connection = ctx.getNetworkManager();
        if (ctx.getDirection() != NetworkDirection.PLAY_TO_SERVER ||
                !allowed(supported(connection), connection.getSending(), ctx.getDirection(), event.getPayload())) return;
        var gate = gate(connection);
        if (!gate.queued.compareAndSet(false, true)) return;
        Query query;
        try {
            query = HelioliftStatusCodec.decodeQuery(event.getPayload());
        } catch (RuntimeException invalid) {
            gate.queued.set(false);
            return;
        }
        ctx.enqueueWork(() -> {
            try {
                var sender = ctx.getSender();
                if (sender == null || !supported(connection) || sender.connection.connection != connection
                        || !gate.admit(sender.serverLevel().getServer().getTickCount())) return;
                HelioliftStatus result;
                try {
                    result = HelioliftStatusService.read(connection, sender, query);
                } catch (RuntimeException failed) {
                    GTDishanhaiMod.LOGGER.warn("Heliolift observation unavailable", failed);
                    result = new HelioliftStatus(query, HelioliftStatus.View.UNAVAILABLE, null);
                }
                if (supported(connection) && ctx.getSender() == sender && sender.connection.connection == connection)
                    connection.send(new ClientboundCustomPayloadPacket(ID, HelioliftStatusCodec.encode(result)));
            } finally {
                gate.queued.set(false);
            }
        });
    }

    private static void fromServer(NetworkEvent.ServerCustomPayloadEvent event) {
        var ctx = event.getSource().get();
        ctx.setPacketHandled(true);
        var connection = ctx.getNetworkManager();
        if (ctx.getDirection() != NetworkDirection.PLAY_TO_CLIENT ||
                !allowed(supported(connection), connection.getSending(), ctx.getDirection(), event.getPayload())) return;
        var gate = gate(connection);
        var pending = gate.pending;
        if (pending == null) return;
        HelioliftStatus result;
        try {
            result = HelioliftStatusCodec.decodeStatus(event.getPayload());
        } catch (RuntimeException invalid) {
            return;
        }
        if (!result.query().equals(pending.query)) return;
        ctx.enqueueWork(() -> {
            if (gate.pending != pending || !supported(connection)) return;
            gate.pending = null;
            pending.receive.accept(connection, result);
        });
    }
}
