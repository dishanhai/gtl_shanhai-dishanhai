package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Reply;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import io.netty.util.AttributeKey;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Optional industrial controls. Existing observation clients never need to negotiate this channel. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HelioliftPlanNetwork {
    static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "heliolift_plan");
    static final ResourceLocation MACHINE = ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "heliolift_machine");
    private static final String VERSION = "1";
    private static final String MACHINE_VERSION = "4";
    private static final AttributeKey<Gate> GATE = AttributeKey.valueOf("gt_shanhai:heliolift_plan/gate");
    private static volatile boolean registered;

    private final ResourceLocation channelId;
    private final boolean machine;

    private HelioliftPlanNetwork(ResourceLocation channelId, boolean machine) {
        this.channelId = channelId;
        this.machine = machine;
        var channel = NetworkRegistry.newEventChannel(channelId, () -> machine ? MACHINE_VERSION : VERSION,
                ignored -> true, ignored -> true);
        channel.addListener(this::fromClient);
        channel.addListener(this::fromServer);
    }

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            new HelioliftPlanNetwork(ID, false);
            new HelioliftPlanNetwork(MACHINE, true);
            registered = true;
        });
    }

    static boolean negotiated(@Nullable Map<ResourceLocation, String> channels) {
        return channels != null && VERSION.equals(channels.get(ID))
                && (!channels.containsKey(MACHINE) || MACHINE_VERSION.equals(channels.get(MACHINE)));
    }

    static boolean machineNegotiated(@Nullable Map<ResourceLocation, String> channels) {
        return negotiated(channels) && MACHINE_VERSION.equals(channels.get(MACHINE));
    }

    @Nullable
    private static Map<ResourceLocation, String> channels(@Nullable Connection connection) {
        if (!registered || connection == null || !connection.isConnected()) return null;
        var data = NetworkHooks.getConnectionData(connection);
        return data == null ? null : data.getChannels();
    }

    public static boolean supported(@Nullable Connection connection) {
        return negotiated(channels(connection));
    }

    public static boolean extended(@Nullable Connection connection) {
        return machineNegotiated(channels(connection));
    }

    /** A negotiated machine session may never downgrade a write to the unbound legacy grammar. */
    private boolean active(Connection connection) {
        var channels = channels(connection);
        return negotiated(channels) && machine == machineNegotiated(channels);
    }

    public record Request(long id, BlockPos anchor, long revision, Action action, int slot, @Nullable Plan plan,
                          @Nullable Target target) {
        public Request(long id, BlockPos anchor, long revision, Action action, int slot, @Nullable Plan plan) {
            this(id, anchor, revision, action, slot, plan, null);
        }
        public Request {
            anchor = anchor.immutable();
            if (id <= 0 || !BlockPos.of(anchor.asLong()).equals(anchor)
                    || Math.abs((long) anchor.getX()) > 30_000_000 || Math.abs((long) anchor.getZ()) > 30_000_000
                    || action == null || (action == Action.VIEW ? revision != -1 : revision < 0)
                    || action == Action.COMMISSION && revision != 0
                    || !action.valid(slot, plan) || action.extended() && target == null
                    || target != null && (action == Action.VIEW || !anchor.equals(target.anchor())))
                throw new IllegalArgumentException("Invalid heliolift plan request");
        }

        boolean compatible(boolean machine) {
            return (machine && action != Action.VIEW) == (target != null);
        }

        // Retain the v1 wire grammar, but never dispatch a write without a negotiated machine target.
        boolean permitted(boolean machine) {
            return compatible(machine) && (machine || action == Action.VIEW);
        }
    }

    private record Pending(long id, boolean machine, Consumer<Reply> receive) {}

    private static final class Gate {
        final AtomicBoolean queued = new AtomicBoolean();
        volatile Pending pending;
        private long lastRead = -1L;
        private long lastWrite = -1L;

        boolean admit(int tick, boolean read) {
            long now = Integer.toUnsignedLong(tick);
            if ((read ? lastRead : lastWrite) == now) return false;
            if (read) lastRead = now;
            else lastWrite = now;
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

    public static boolean send(Connection wire, Request request, Consumer<Reply> receive) {
        var channels = channels(wire);
        boolean machine = machineNegotiated(channels);
        if (!negotiated(channels) || wire.getSending() != PacketFlow.SERVERBOUND || !request.permitted(machine))
            return false;
        var gate = gate(wire);
        if (gate.pending != null) return false;
        gate.pending = new Pending(request.id(), machine, receive);
        try {
            wire.send(new ServerboundCustomPayloadPacket(machine ? MACHINE : ID, HelioliftPlanCodec.encode(request, machine)));
            return true;
        } catch (RuntimeException error) {
            gate.pending = null;
            return false;
        }
    }

    /** Disconnecting the UI detaches only its listener, never retries or reverses an operation. */
    public static void cancel(@Nullable Connection wire, long id) {
        if (wire == null || wire.channel() == null) return;
        var gate = wire.channel().attr(GATE).get();
        if (gate != null && gate.pending != null && gate.pending.id == id) gate.pending = null;
    }

    private void fromClient(NetworkEvent.ClientCustomPayloadEvent event) {
        var ctx = event.getSource().get();
        ctx.setPacketHandled(true);
        var wire = ctx.getNetworkManager();
        if (ctx.getDirection() != NetworkDirection.PLAY_TO_SERVER || wire.getSending() != PacketFlow.CLIENTBOUND
                || !active(wire) || !HelioliftPlanCodec.header(event.getPayload(), HelioliftPlanCodec.COMMAND, machine)) return;
        var gate = gate(wire);
        if (!gate.queued.compareAndSet(false, true)) return;
        Request command;
        try {
            command = HelioliftPlanCodec.decodeRequest(event.getPayload(), machine);
        } catch (RuntimeException invalid) {
            gate.queued.set(false);
            return;
        }
        ctx.enqueueWork(() -> {
            try {
                var player = ctx.getSender();
                if (player == null || player.connection.connection != wire || !active(wire)) return;
                Reply reply = new Reply(false, null);
                if (command.permitted(machine)
                        && gate.admit(player.serverLevel().getServer().getTickCount(), command.action() == Action.VIEW)) {
                    try {
                        reply = HelioliftPlanService.handle(player, command.anchor(), command.revision(),
                                command.action(), command.slot(), command.plan(), machine, command.target());
                    } catch (RuntimeException error) {
                        reply = new Reply(false, null, machine && command.action() != Action.VIEW);
                        GTDishanhaiMod.LOGGER.warn("Heliolift plan operation unavailable", error);
                    }
                }
                if (ctx.getSender() == player && player.connection.connection == wire && active(wire))
                    wire.send(new ClientboundCustomPayloadPacket(channelId, HelioliftPlanCodec.encode(command.id(), reply, machine)));
            } finally {
                gate.queued.set(false);
            }
        });
    }

    private void fromServer(NetworkEvent.ServerCustomPayloadEvent event) {
        var ctx = event.getSource().get();
        ctx.setPacketHandled(true);
        var wire = ctx.getNetworkManager();
        if (ctx.getDirection() != NetworkDirection.PLAY_TO_CLIENT || wire.getSending() != PacketFlow.SERVERBOUND
                || !active(wire) || !HelioliftPlanCodec.header(event.getPayload(), HelioliftPlanCodec.RESULT, machine)) return;
        var gate = gate(wire);
        var pending = gate.pending;
        if (pending == null || pending.machine != machine) return;
        Reply reply;
        try {
            reply = HelioliftPlanCodec.decodeReply(event.getPayload(), pending.id, machine);
        } catch (RuntimeException invalid) {
            return;
        }
        ctx.enqueueWork(() -> {
            if (gate.pending != pending || !active(wire)) return;
            gate.pending = null;
            pending.receive.accept(reply);
        });
    }
}
