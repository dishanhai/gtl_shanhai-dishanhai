package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallRuntime;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.*;
import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*;

/** The server resolves the station from the open session. No client position, price or deadline is accepted. */
public final class StarfallNetwork {
    private StarfallNetwork() {}

    public static void send(StarfallView view, StarfallOrder order) {
        ShanhaiNetwork.CHANNEL.sendToServer(new Request(view.session(), view.revision(), view.serial(), order));
    }

    public static void publish(ServerPlayer player, StarfallView view) {
        ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Snapshot(view));
    }

    public record Request(long session, long revision, long serial, StarfallOrder order) {
        public Request(FriendlyByteBuf b) {
            this(b.readLong(), b.readVarLong(), b.readVarLong(),
                    new StarfallOrder(b.readEnum(Action.class), b.readVarInt(), b.readEnum(Program.class),
                            bounded(b, 5), list(b, MAX_SELECTION, StarfallNetwork::target)));
        }

        public void encode(FriendlyByteBuf b) {
            b.writeLong(session);
            b.writeVarLong(revision);
            b.writeVarLong(serial);
            b.writeEnum(order.action());
            b.writeVarInt(order.value());
            b.writeEnum(order.program());
            b.writeVarInt(order.range());
            targets(b, order.targets());
        }

        public void handle(Supplier<NetworkEvent.Context> source) {
            var ctx = source.get();
            var player = ctx.getSender();
            if (player != null) ctx.enqueueWork(() -> StarfallRuntime.request(player, this));
            ctx.setPacketHandled(true);
        }
    }

    public record Snapshot(StarfallView view) {
        public Snapshot(FriendlyByteBuf b) {
            this(new StarfallView(b.readBlockPos(), b.readLong(), b.readVarLong(), b.readVarLong(), b.readBoolean(),
                    b.readBoolean(), b.readBoolean(), b.readBoolean(), bounded(b, Integer.MAX_VALUE),
                    bounded(b, 6), bounded(b, Integer.MAX_VALUE), bounded(b, 5), bounded(b, 3), b.readEnum(Phase.class),
                    bounded(b, 4560), bounded(b, 100), bounded(b, 7200), b.readEnum(Notice.class), b.readEnum(Notice.class),
                    list(b, SYSTEMS, StarfallNetwork::node),
                    list(b, Tech.values().length, buf -> new Research(buf.readEnum(Tech.class),
                            bounded(buf, 5), bounded(buf, 5), buf.readBoolean())),
                    list(b, Reward.values().length, buf -> new Loot(buf.readEnum(Reward.class), bounded(buf, Integer.MAX_VALUE))),
                    plan(b), plan(b), b.readEnum(Notice.class),
                    list(b, SYSTEMS, buf -> bounded(buf, (1 << SYSTEMS) - 1))));
            if (view.nodes().size() != SYSTEMS || view.research().size() != Tech.values().length ||
                    view.loot().size() != Reward.values().length) throw new DecoderException("Incomplete Starfall chart");
        }

        public void encode(FriendlyByteBuf b) {
            b.writeBlockPos(view.console());
            b.writeLong(view.session());
            b.writeVarLong(view.revision());
            b.writeVarLong(view.serial());
            b.writeBoolean(view.opening());
            b.writeBoolean(view.editable());
            b.writeBoolean(view.formed());
            b.writeBoolean(view.linked());
            b.writeVarInt(view.sector());
            b.writeVarInt(view.spectrum());
            b.writeVarInt(view.points());
            b.writeVarInt(view.planetLimit());
            b.writeVarInt(view.systemLimit());
            b.writeEnum(view.phase());
            b.writeVarInt(view.charged());
            b.writeVarInt(view.pulseTick());
            b.writeVarInt(view.cooldown());
            b.writeEnum(view.notice());
            b.writeEnum(view.blocked());
            b.writeVarInt(view.nodes().size());
            for (var n : view.nodes()) {
                b.writeVarInt(n.id());
                b.writeVarInt(n.spectrum());
                b.writeVarInt(n.rings());
                b.writeVarInt(n.planets());
                b.writeVarInt(n.broken());
                b.writeVarInt(n.protectedMask());
                b.writeBoolean(n.fleet());
                b.writeBoolean(n.crisis());
                b.writeBoolean(n.sealed());
                b.writeVarInt(n.storm());
                b.writeBoolean(n.locked());
                b.writeEnum(n.fate());
            }
            b.writeVarInt(view.research().size());
            for (var r : view.research()) {
                b.writeEnum(r.tech());
                b.writeVarInt(r.level());
                b.writeVarInt(r.cost());
                b.writeBoolean(r.prediction());
            }
            b.writeVarInt(view.loot().size());
            for (var l : view.loot()) {
                b.writeEnum(l.reward());
                b.writeVarInt(l.amount());
            }
            plan(b, view.plan());
            plan(b, view.receipt());
            b.writeEnum(view.archiveBlocked());
            b.writeVarInt(view.remoteLocks().size());
            for (int mask : view.remoteLocks()) b.writeVarInt(mask);
        }

        public void handle(Supplier<NetworkEvent.Context> source) {
            var ctx = source.get();
            ctx.enqueueWork(() -> Client.accept(view));
            ctx.setPacketHandled(true);
        }
    }

    private static final class Client {
        private static void accept(StarfallView view) {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.level == null || mc.player == null) return;
            if (view.opening()) mc.setScreen(new com.dishanhai.gt_shanhai.client.gui.starfall.StarfallScreen(view));
            else if (mc.screen instanceof com.dishanhai.gt_shanhai.client.gui.starfall.StarfallScreen screen)
                screen.accept(view);
        }
    }

    private static int bounded(FriendlyByteBuf b, int limit) {
        int v = b.readVarInt();
        if (v < 0 || v > limit) throw new DecoderException("Starfall value outside range");
        return v;
    }

    private static <T> List<T> list(FriendlyByteBuf b, int max, Function<FriendlyByteBuf, T> read) {
        int size = bounded(b, max);
        var items = new ArrayList<T>(size);
        for (int i = 0; i < size; i++) items.add(read.apply(b));
        return items;
    }

    private static Node node(FriendlyByteBuf b) {
        return new Node(bounded(b, SYSTEMS - 1), bounded(b, 6), bounded(b, 8), bounded(b, 5), bounded(b, 31),
                bounded(b, 31), b.readBoolean(), b.readBoolean(), b.readBoolean(), bounded(b, 3),
                b.readBoolean(), b.readEnum(Fate.class));
    }

    private static void target(FriendlyByteBuf b, Target t) {
        b.writeVarInt(t.system());
        b.writeVarInt(t.planet() + 1);
    }

    private static Target target(FriendlyByteBuf b) {
        return new Target(bounded(b, SYSTEMS - 1), bounded(b, 5) - 1);
    }

    private static void targets(FriendlyByteBuf b, List<Target> targets) {
        b.writeVarInt(targets.size());
        for (var t : targets) target(b, t);
    }

    private static void plan(FriendlyByteBuf b, Plan p) {
        b.writeBoolean(p != null);
        if (p == null) return;
        b.writeEnum(p.program());
        b.writeVarInt(p.range());
        targets(b, p.targets());
        b.writeVarInt(p.hits().size());
        for (var hit : p.hits()) {
            target(b, hit.target());
            b.writeBoolean(hit.intercepted());
            b.writeVarInt(hit.ringsAfter());
            b.writeEnum(hit.fate());
            b.writeBoolean(hit.reward() != null);
            if (hit.reward() != null) b.writeEnum(hit.reward());
            b.writeVarInt(hit.amount());
        }
        b.writeVarInt(p.matter());
        b.writeVarInt(p.spacetime());
        b.writeVarInt(p.plasma());
        b.writeVarInt(p.ticks());
        b.writeVarInt(p.cooldown());
    }

    private static Plan plan(FriendlyByteBuf b) {
        if (!b.readBoolean()) return null;
        return new Plan(b.readEnum(Program.class), bounded(b, 5), list(b, MAX_SELECTION, StarfallNetwork::target),
                list(b, SYSTEMS, buf -> new Hit(target(buf), buf.readBoolean(), bounded(buf, 8), buf.readEnum(Fate.class),
                        buf.readBoolean() ? buf.readEnum(Reward.class) : null, bounded(buf, 9))),
                bounded(b, 2880), bounded(b, 64000), bounded(b, 307200), bounded(b, 4560), bounded(b, 7200));
    }
}
