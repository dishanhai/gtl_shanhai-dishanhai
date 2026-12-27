package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftInspection.Condition;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Port;
import com.dishanhai.gt_shanhai.common.time.ShanhaiWorldClock;
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import com.dishanhai.gt_shanhai.common.time.replay.ShanhaiReplayGate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** All controls, transfers and paid work execute on the same server thread, independently of client presentation. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HelioliftProduction {
    private static final Map<MinecraftServer, HelioliftProduction> SERVERS = new IdentityHashMap<>();
    // A whole-shell proof must fit in this tick. Rotate first choice even when all the sites fit.
    private static final int WORK_BUDGET = 524_288;
    private static final int BIND_BUDGET = 65_536;
    private final Map<UUID, HelioliftInspection> inspections = new HashMap<>();
    final HelioliftStore store;
    final HelioliftLedger ledger;
    private final MinecraftServer server;
    final UUID sessionId = UUID.randomUUID();
    private long frame;
    private boolean stopping;
    private boolean changing;
    private int cursor;
    private int lastTick = Integer.MIN_VALUE;
    private int bindTick = Integer.MIN_VALUE;
    private int admission;

    private HelioliftProduction(MinecraftServer server, HelioliftStore store) {
        this.server = server;
        this.store = store;
        this.ledger = store.ledger;
    }

    @SubscribeEvent
    public static void started(ServerStartedEvent event) {
        var server = event.getServer();
        try {
            var dir = server.getWorldPath(LevelResource.ROOT).resolve("data");
            var store = HelioliftStore.open(dir);
            server.overworld().getDataStorage().set(HelioliftStore.NAME, store);
            SERVERS.put(server, new HelioliftProduction(server, store));
        } catch (IOException | RuntimeException e) {
            GTDishanhaiMod.LOGGER.error("Heliolift ledger quarantined. Preserve the .dat and .wal files together.", e);
        }
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        var session = SERVERS.get(event.getServer());
        if (session == null) return;
        session.stopping = true;
        // Require positive evidence of the final world save. An earlier autosave alone is insufficient.
        if (session.store.healthy() && session.store.inSession()) session.store.setDirty();
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        var session = SERVERS.remove(event.getServer());
        if (session == null) return;
        try (var store = session.store) {
            if (session.stopping) store.seal();
        } catch (IOException | RuntimeException e) {
            GTDishanhaiMod.LOGGER.error("Heliolift final save could not be verified. Journal retained.", e);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var session = get(event.getServer());
        if (session == null || session.changing) return;
        if (!session.live() || !session.ledger.enabled || session.ledger.bound().isEmpty()) {
            session.invalidateSamples();
            return;
        }
        int tick = session.server.getTickCount();
        if (session.lastTick == tick) return;
        session.lastTick = tick;
        session.changing = true;
        try {
            session.runStations();
        } catch (RuntimeException e) {
            session.store.quarantine(e);
        } finally {
            session.changing = false;
        }
    }

    @Nullable
    static HelioliftProduction get(MinecraftServer server) {
        return server.isSameThread() ? SERVERS.get(server) : null;
    }

    boolean live() {
        return !changing && !stopping && store.healthy() && ReplaySaveGuard.allowsMutation()
                && !ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode());
    }

    boolean change(BooleanSupplier action) {
        if (!live()) return false;
        changing = true;
        try {
            store.begin();
            if (!action.getAsBoolean()) return false;
            store.changed();
            store.checkpoint();
            return true;
        } catch (IOException | RuntimeException e) {
            store.quarantine(e);
            return false;
        } finally {
            changing = false;
        }
    }

    @Nullable
    static HelioliftPorts.Connection contact(ServerLevel level, HelioliftCoupler coupler, UUID project, Port port) {
        var session = get(level.getServer());
        if (session == null || !session.live() || !session.ledger.enabled
                || level.captureBlockSnapshots || level.restoringBlockSnapshots) return null;
        var star = session.ledger.project(project);
        if (star == null) return null;
        var s = star.station;
        if (s.exchange.busy() || !s.site.dimension.equals(level.dimension().location())
                || !coupler.matches(s, port)) return null;
        var pos = coupler.getBlockPos();
        var owner = session.owner(s);
        var host = pos.relative(port.outside.getOpposite());
        if (!HelioliftInspection.access(owner, level, pos) || !HelioliftInspection.access(owner, level, host)
                || !HelioliftInspection.access(owner, level, pos.relative(port.outside))
                || !HelioliftInspection.access(owner, level, s.site.anchor) || !HelioliftInspection.anchor(level, s.site)
                || HelioliftCoupler.find(level, pos) != coupler
                || !level.getBlockState(host).is(HelioliftBlocks.get("port"))) return null;
        return new HelioliftPorts.Connection(session.store, s, session.server.getTickCount());
    }

    private ServerPlayer owner(Station station) { return server.getPlayerList().getPlayer(station.owner); }

    boolean publishing() { return !changing && !stopping; }
    long nextFrame() { return ++frame; }
    long now() { return Integer.toUnsignedLong(server.getTickCount()); }

    void invalidateSamples() {
        for (var check : inspections.values()) check.observation.invalidate();
    }

    HelioliftStatus.Sample sample(Station s) {
        var check = inspections.get(s.id);
        var observation = check == null ? new HelioliftObservation() : check.observation;
        if (s.exchange.busy()) return observation.barrier(Condition.RECOVERY, s.site.all);
        if (!ledger.enabled) return observation.barrier(Condition.DISABLED, s.site.all);
        if (!live()) return observation.barrier(Condition.FROZEN, s.site.all);
        return observation.read(now(), s.site.all);
    }

    boolean near(ServerPlayer player, HelioliftSite site) {
        var level = player.serverLevel();
        return level.dimension().location().equals(site.dimension) && player.distanceToSqr(
                site.anchor.getX() + 0.5, site.anchor.getY() + 0.5, site.anchor.getZ() + 0.5) <= 64
                && HelioliftInspection.access(player, level, site.anchor);
    }

    boolean bind(ServerPlayer player, Star star, long revision, BlockPos anchor) {
        if (!live() || !ledger.enabled || star == null || !star.current(revision) || !star.vacant()
                || star.remaining() <= 0 || !HelioliftInspection.access(player, player.serverLevel(), anchor)
                || player.distanceToSqr(anchor.getX() + 0.5, anchor.getY() + 0.5, anchor.getZ() + 0.5) > 64) return false;
        var level = player.serverLevel();
        var layout = star.price.getLayout();
        if (HelioliftFlare.tier(level.getBlockState(anchor)) != layout.tier()) return false;
        if (bindTick != server.getTickCount()) {
            bindTick = server.getTickCount();
            admission = BIND_BUDGET;
        }
        if (admission < layout.size()) return false;
        admission -= layout.size();
        var center = anchor.subtract(layout.anchor());
        if (!HelioliftSite.packable(center, layout.tier())) return false;
        var site = new HelioliftSite(level.dimension().location(), center, layout.tier());
        if (!ledger.available(star, revision, site) || !HelioliftPorts.available(star.price)) return false;
        var survey = new HelioliftInspection(site);
        if (!survey.inspect(level, player) || survey.mask != site.all || !portsAllowed(player, site)) return false;
        return change(() -> {
            if (!ledger.bind(star, revision, site, player.getUUID())) return false;
            inspections.put(star.station.id, survey);
            attach(level, star.station);
            return true;
        });
    }

    boolean control(ServerPlayer player, Star star, long revision, Control action, int value) {
        if (!live() || !ledger.enabled || star == null || !star.current(revision)) return false;
        var s = star.station;
        if (s == null || owner(s) != player || !near(player, s.site) || s.exchange.busy()) return false;
        var level = player.serverLevel();
        if (action == Control.RELINK && !portsAllowed(player, s.site)) return false;
        if (action != Control.PAUSE && !HelioliftInspection.anchor(level, s.site)) return false;
        return change(() -> {
            if (!ledger.control(star, player.getUUID(), revision, action, value)) return false;
            var check = inspections.get(s.id);
            if (check != null) check.observation.invalidate();
            if (action == Control.RELINK) attach(level, s);
            if (action == Control.UNBIND) inspections.remove(s.id);
            return true;
        });
    }

    private static boolean portsAllowed(ServerPlayer player, HelioliftSite site) {
        var level = player.serverLevel();
        for (var port : Port.values()) {
            var pos = site.ports.get(port);
            if (!HelioliftInspection.access(player, level, pos)
                    || !HelioliftInspection.access(player, level, pos.relative(port.outside.getOpposite()))) return false;
        }
        return true;
    }

    private static void attach(ServerLevel level, Station s) {
        s.site.ports.forEach((role, pos) -> {
            var coupler = HelioliftCoupler.find(level, pos);
            if (coupler != null) coupler.link(s, role);
        });
    }

    private void runStations() {
        var sites = List.copyOf(ledger.bound());
        int remaining = WORK_BUDGET;
        for (int i = 0; i < sites.size(); i++) {
            var star = sites.get((cursor + i) % sites.size());
            var s = star.station;
            var check = inspections.computeIfAbsent(s.id, ignored -> new HelioliftInspection(s.site));
            if (s.exchange.busy()) {
                check.observation.invalidate();
                continue;
            }
            var player = owner(s);
            var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, s.site.dimension));
            if (player == null || level == null) {
                check.observation.idle(now(), player == null ? Condition.OWNER : Condition.UNLOADED, s.site.all, false);
                continue;
            }
            var account = s.account;
            if (account.getMode() == Mode.PAUSED) {
                check.observation.idle(now(), Condition.UNCHECKED, s.site.all, true);
                if (s.refund && HelioliftInspection.access(player, level, s.site.anchor)
                        && HelioliftInspection.anchor(level, s.site)) HelioliftWork.returnEnergy(store, level, s, player);
                continue;
            }
            if (remaining < s.site.layout.size()) {
                check.observation.idle(now(), Condition.BUDGET, s.site.all, false);
                continue;
            }
            remaining -= s.site.layout.size();
            if (!check.inspect(level, player)) {
                check.observation.idle(now(), check.condition, s.site.all, false);
                continue;
            }
            boolean registered = check.mask != 0 && HelioliftPorts.available(star.price);
            check.observation.settle(now(), store, s, check.mask, check.unknown, check.issues, registered,
                    registered ? HelioliftWork.optical(level, s, player) : null);
        }
        cursor = (cursor + 1) % sites.size();
    }
}
