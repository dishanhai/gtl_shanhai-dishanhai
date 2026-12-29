package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftInspection.Condition;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Offer;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Port;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResonanceLinks;
import com.dishanhai.gt_shanhai.common.time.ShanhaiWorldClock;
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import com.dishanhai.gt_shanhai.common.time.replay.ShanhaiReplayGate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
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
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.io.IOException;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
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
    // Bound to the live player object, never restored, transferred or reused after a confirmation.
    private record Invitation(Offer offer, UUID formation, int tick) {}
    private final Map<ServerPlayer, Invitation> invitations = new WeakHashMap<>();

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

    // The Star Harvester settles queued transfers at normal priority in the same END phase.
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var session = get(event.getServer());
        if (session == null || session.changing) return;
        if (!session.live() || session.ledger.bound().isEmpty()) {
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
        if (session == null || !session.live()
                || level.captureBlockSnapshots || level.restoringBlockSnapshots) return null;
        var star = session.ledger.project(project);
        if (!session.ledger.online(star)) return null;
        var s = star.station;
        if (s.industry.selected() >= 0 || s.exchange.busy() || !s.site.dimension.equals(level.dimension().location())
                || !coupler.matches(s, port)) return null;
        var pos = coupler.getBlockPos();
        var owner = session.owner(s);
        var host = pos.relative(port.outside.getOpposite());
        if (!HelioliftInspection.access(owner, level, pos) || !HelioliftInspection.access(owner, level, host)
                || !HelioliftInspection.access(owner, level, pos.relative(port.outside))
                || !HelioliftInspection.access(owner, level, s.site.anchor) || !HelioliftInspection.anchor(level, s.site)
                || s.site.unified && !HelioliftInspection.formed(level, owner, s.site)
                || HelioliftCoupler.find(level, pos) != coupler
                || !level.getBlockState(host).is(HelioliftBlocks.get("port"))) return null;
        return new HelioliftPorts.Connection(session.store, s, session.server.getTickCount());
    }

    private ServerPlayer owner(Station station) { return server.getPlayerList().getPlayer(station.owner); }

    boolean publishing() { return !changing && !stopping; }
    long nextFrame() { return ++frame; }
    long now() { return Integer.toUnsignedLong(server.getTickCount()); }

    void invalidateSamples() {
        for (var check : inspections.values()) check.invalidate();
    }

    void invalidateSample(Station station) {
        var check = inspections.get(station.id);
        if (check != null) {
            check.observation.invalidate();
            check.industrial.changed(station);
        }
    }

    @Nullable HelioliftIndustrialObservation industrialObservation(Station station) {
        var check = inspections.get(station.id);
        return check == null || check.site != station.site ? null : check.industrial;
    }

    HelioliftStatus.Sample sample(Station s) {
        var check = inspections.get(s.id);
        var observation = check == null ? new HelioliftObservation() : check.observation;
        if (s.exchange.busy()) return observation.barrier(Condition.RECOVERY, s.site.all);
        if (!ledger.online(s)) return observation.barrier(Condition.DISABLED, s.site.all);
        if (!live()) return observation.barrier(Condition.FROZEN, s.site.all);
        return observation.read(now(), s.site.all);
    }

    boolean near(ServerPlayer player, HelioliftSite site) {
        if (!player.serverLevel().dimension().location().equals(site.dimension)
                || !near(player, site.anchor, site.controller, site.layout)) return false;
        // A legacy polar-only station cannot be operated through a different controller in the same location.
        if (site.anchor.distToCenterSqr(player.getX(), player.getY(), player.getZ()) <= 64) return true;
        return HelioliftInspection.formed(player.serverLevel(), player, site);
    }

    /** The original anchor keeps its local controls. A second, disjoint access point requires a formed GT host. */
    private static boolean near(ServerPlayer player, BlockPos anchor, BlockPos controller, HelioliftLayout layout) {
        var level = player.serverLevel();
        double x = player.getX(), y = player.getY(), z = player.getZ();
        if (anchor.distToCenterSqr(x, y, z) <= 64) return HelioliftInspection.access(player, level, anchor);
        if (controller.distToCenterSqr(x, y, z) > 64 || !HelioliftInspection.access(player, level, controller)
                || !HelioliftInspection.access(player, level, anchor) || !HelioliftInspection.anchor(level, anchor, layout))
            return false;
        var machine = HelioliftControllerMachine.loaded(HelioliftInspection.chunk(level, controller), controller, layout);
        return machine != null && machine.isFormed() && !machine.getMultiblockState().hasError();
    }

    @Nullable
    private HelioliftControllerMachine candidate(ServerPlayer player, BlockPos anchor) {
        var level = player.serverLevel();
        if (!live() || !HelioliftInspection.access(player, level, anchor) || level.captureBlockSnapshots
                || level.restoringBlockSnapshots || HelioliftFlare.tier(level.getBlockState(anchor)) != HelioliftLayout.Tier.O)
            return null;
        var layout = HelioliftLayout.unified();
        var center = anchor.subtract(layout.anchor());
        var controller = center.offset(layout.controller());
        if (!layout.inWorld(center) || !HelioliftSite.packable(center, layout.tier())
                || !near(player, anchor, controller, HelioliftLayout.of(layout.tier()))
                || !HelioliftInspection.access(player, level, controller))
            return null;
        var machine = HelioliftControllerMachine.loaded(HelioliftInspection.chunk(level, controller), controller, layout);
        return machine != null && machine.canCommission(player) && machine.isFormed()
                && !machine.getMultiblockState().hasError() ? machine : null;
    }

    @Nullable
    Offer offer(ServerPlayer player, BlockPos anchor) {
        var machine = candidate(player, anchor);
        if (machine == null) return null;
        var prior = invitations.get(player);
        int tick = server.getTickCount();
        if (prior != null && tick - prior.tick < 20 && tick - prior.tick >= 0
                && prior.formation.equals(machine.formation())) return prior.offer;
        var dimension = player.serverLevel().dimension().location();
        var site = new HelioliftSite(dimension, anchor.subtract(machine.layout().anchor()), machine.layout().tier(), true);
        int quota = ledger.localQuota(site);
        if (quota <= 0) return null;
        var star = ledger.get(ledger.localSystem(site));
        var target = new Target(sessionId, UUID.randomUUID(), star == null ? 1L : star.revision + 1, dimension, anchor);
        var offered = new Offer(target, quota);
        invitations.put(player, new Invitation(offered, machine.formation(), tick));
        return offered;
    }

    @Nullable
    Star commission(ServerPlayer player, Target target) {
        var invitation = invitations.remove(player);
        if (invitation == null || !invitation.offer.target().equals(target)
                || Integer.toUnsignedLong(server.getTickCount() - invitation.tick) > 1200
                || !player.serverLevel().dimension().location().equals(target.dimension())) return null;
        var machine = candidate(player, target.anchor());
        if (machine == null || !invitation.formation.equals(machine.formation())) return null;
        var site = new HelioliftSite(target.dimension(), target.anchor().subtract(machine.layout().anchor()),
                machine.layout().tier(), true);
        String key = ledger.localSystem(site);
        var old = ledger.get(key);
        if (target.generation() != (old == null ? 1L : old.revision + 1)
                || ledger.localQuota(site) != invitation.offer.quota()
                || !admit(player, site, null, 0)) return null;
        return ledger.get(key);
    }

    boolean bind(ServerPlayer player, Star star, long revision, BlockPos anchor) {
        if (!live() || star == null || !star.current(revision) || !star.vacant()
                || star.remaining() <= 0) return false;
        var level = player.serverLevel();
        if (!HelioliftInspection.access(player, level, anchor)) return false;
        var tier = HelioliftFlare.tier(level.getBlockState(anchor));
        if (tier == null) return false;
        var layout = HelioliftLayout.of(tier);
        var center = anchor.subtract(layout.anchor());
        if (!HelioliftSite.packable(center, layout.tier())
                || !near(player, anchor, center.offset(layout.controller()), layout)) return false;
        var control = center.offset(layout.controller());
        var chunk = HelioliftInspection.chunk(level, control);
        if (chunk == null) return false;
        var machine = HelioliftControllerMachine.loaded(chunk, control, layout);
        if (machine == null) {
            // Pre-controller HLL1 stations had an empty east socket. Only a manually issued star may
            // still bind there, at its own tier, under the existing legacy switch and full polar survey.
            if (!chunk.getBlockState(control).isAir()) return false;
        } else if (!machine.isFormed() || machine.getMultiblockState().hasError()
                || !machine.canCommission(player) || !HelioliftInspection.access(player, level, control)) return false;
        boolean unified = machine != null && machine.unified();
        if (unified && !HelioliftLayout.expanded().inWorld(center)) return false;
        if (!unified && tier != star.price.getTier()) return false;
        var site = new HelioliftSite(level.dimension().location(), center, tier, unified);
        return ledger.available(star, revision, site) && admit(player, site, star, revision);
    }

    /** Player registration and an existing star both require the same loaded, permitted, complete structure. */
    private boolean admit(ServerPlayer player, HelioliftSite site, @Nullable Star existing, long revision) {
        var level = player.serverLevel();
        var layout = site.layout;
        if (bindTick != server.getTickCount()) {
            bindTick = server.getTickCount();
            admission = BIND_BUDGET;
        }
        if (admission < layout.size()) return false;
        admission -= layout.size();
        if (!HelioliftPorts.available(HelioliftTariff.of(layout.tier()))) return false;
        var survey = new HelioliftInspection(site);
        if (!survey.inspect(level, player) || survey.mask != site.all || !portsAllowed(player, site)) return false;
        return change(() -> {
            Star star = existing;
            if (star == null) {
                star = ledger.commission(site, player.getUUID());
                if (star == null) return false;
            } else if (!ledger.bind(star, revision, site, player.getUUID())) return false;
            inspections.put(star.station.id, survey);
            attach(level, star.station);
            return true;
        });
    }

    public enum Resonance { LINKED, UNLINKED, ALREADY_LINKED, NOT_LINKED, OCCUPIED, UNAVAILABLE, DENIED }

    public static Resonance linkHarvester(ServerPlayer player, HelioliftControllerMachine controller,
                                          @Nullable GlobalPos address) {
        var level = player.serverLevel();
        var runtime = get(level.getServer());
        if (runtime == null || !runtime.live() || !controller.unified() || controller.getLevel() != level
                || level.captureBlockSnapshots || level.restoringBlockSnapshots) return Resonance.UNAVAILABLE;
        var pos = controller.getPos();
        var star = HelioliftStatusService.match(runtime.ledger, level.dimension().location(), pos, player.getUUID(), false);
        if (star == null || !star.station.site.controller.equals(pos) || !star.station.site.unified)
            return Resonance.UNAVAILABLE;
        var station = star.station;
        if (runtime.owner(station) != player || !controller.canCommission(player)
                || pos.distToCenterSqr(player.getX(), player.getY(), player.getZ()) > 64
                || !HelioliftInspection.access(player, level, pos)) return Resonance.DENIED;
        if (HelioliftControllerMachine.loaded(HelioliftInspection.chunk(level, pos), pos, station.site.layout) != controller)
            return Resonance.UNAVAILABLE;
        // The owner can release a link at the original controller while either structure is under repair.
        if (address == null) {
            if (station.harvester == null) return Resonance.NOT_LINKED;
        } else {
            if (!runtime.near(player, station.site)
                    || !StellarResonanceLinks.supportsLift(player, address, false)) return Resonance.UNAVAILABLE;
            if (address.equals(station.harvester)) return Resonance.ALREADY_LINKED;
            if (station.harvester != null || runtime.ledger.linkedTo(address) != null) return Resonance.OCCUPIED;
        }
        if (!runtime.change(() -> runtime.ledger.linkHarvester(star, player.getUUID(), address)))
            return Resonance.UNAVAILABLE;
        runtime.invalidateSample(station);
        return address == null ? Resonance.UNLINKED : Resonance.LINKED;
    }

    public static void harvesterRemoved(ServerLevel level, GlobalPos address) {
        var runtime = get(level.getServer());
        if (runtime == null || !runtime.live() || level.captureBlockSnapshots || level.restoringBlockSnapshots) return;
        var star = runtime.ledger.linkedTo(address);
        if (star != null && runtime.change(() -> runtime.ledger.linkHarvester(star, star.station.owner, null)))
            runtime.invalidateSample(star.station);
    }

    boolean control(ServerPlayer player, Star star, long revision, Control action, int value) {
        if (!live() || !ledger.online(star) || !star.current(revision)) return false;
        var s = star.station;
        if (s == null || owner(s) != player || !near(player, s.site) || s.exchange.busy()) return false;
        var level = player.serverLevel();
        if (s.site.unified && action != Control.PAUSE && action != Control.UNBIND
                && !HelioliftInspection.formed(level, player, s.site)) return false;
        if (action == Control.RELINK && !portsAllowed(player, s.site)) return false;
        if (action != Control.PAUSE && !HelioliftInspection.anchor(level, s.site)) return false;
        return change(() -> {
            if (!ledger.control(star, player.getUUID(), revision, action, value)) return false;
            invalidateSample(s);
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
            if (!ledger.online(star)) continue;
            var s = star.station;
            var check = inspections.computeIfAbsent(s.id, ignored -> new HelioliftInspection(s.site));
            if (s.exchange.busy()) {
                check.invalidate();
                continue;
            }
            var player = owner(s);
            var level = server.getLevel(ResourceKey.create(Registries.DIMENSION, s.site.dimension));
            if (player == null || level == null) {
                check.idle(now(), s, player == null ? Condition.OWNER : Condition.UNLOADED);
                continue;
            }
            var account = s.account;
            boolean industrial = s.industry.selected() >= 0;
            if (s.mode() == Mode.PAUSED) {
                check.idle(now(), s, Condition.UNCHECKED);
                if (HelioliftPorts.classicRefund(s) && HelioliftInspection.access(player, level, s.site.anchor)
                        && HelioliftInspection.anchor(level, s.site)
                        && (!s.site.unified || HelioliftInspection.formed(level, player, s.site))) {
                    HelioliftWork.returnEnergy(store, level, s, player);
                }
                if (industrial ? !s.industry.needsTick(s)
                        : !(s.export && account.needsOutput() || HelioliftPorts.classicRefund(s) && !account.empty()))
                    continue;
            }
            if (remaining < s.site.layout.size()) {
                check.idle(now(), s, Condition.BUDGET);
                continue;
            }
            remaining -= s.site.layout.size();
            if (!check.inspect(level, player)) {
                check.idle(now(), s, check.condition);
                continue;
            }
            if (industrial) {
                check.observation.invalidate();
                if (s.industry.needsTick(s)) {
                    var supply = HelioliftIndustrialBridge.open(level, s, player);
                    var computer = s.mode() == Mode.PAUSED || check.mask == 0 ? null
                            : HelioliftWork.industrial(level, s, player, supply.hatches());
                    check.industrial.settle(now(), s, check.mask, check.unknown, check.issues,
                            () -> store.industrial(s, check.mask, supply, computer));
                }
                continue;
            }
            HelioliftHatches.transfer(store, s, level, player);
            if (s.mode() == Mode.PAUSED) continue;
            boolean registered = check.mask != 0 && HelioliftPorts.available(account.getPrice());
            check.observation.settle(now(), store, s, check.mask, check.unknown, check.issues, registered,
                    registered ? HelioliftWork.optical(level, s, player) : null);
        }
        cursor = (cursor + 1) % sites.size();
    }
}
