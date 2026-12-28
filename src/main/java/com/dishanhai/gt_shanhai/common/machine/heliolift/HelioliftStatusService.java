package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.*;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Player-scoped projection. Never return the unrestricted server registry across this boundary. */
public final class HelioliftStatusService {
    private HelioliftStatusService() {}

    public static HelioliftStatus read(Connection connection, ServerPlayer player, Query query) {
        var denied = new HelioliftStatus(query, View.RESTRICTED, null);
        var server = player.getServer();
        if (server == null || !server.isSameThread() || player.connection == null
                || player.connection.connection != connection || !player.connection.isAcceptingMessages()
                || server.getPlayerList().getPlayer(player.getUUID()) != player
                || player.isSpectator() || !player.isAlive()) return denied;
        var level = player.serverLevel();
        var pos = query.origin();
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !inRange(pos, player.getX(), player.getY(), player.getZ())) return denied;
        var chunk = HelioliftInspection.chunk(level, pos);
        if (chunk == null) return denied;
        var state = chunk.getBlockState(pos);
        boolean part = state.getBlock() instanceof HelioliftPart;
        if (!part && !(chunk.getBlockEntities().get(pos) instanceof IMachineBlockEntity holder
                && holder.getMetaMachine() instanceof HelioliftControllerMachine)) return denied;
        var runtime = HelioliftProduction.get(server);
        boolean operator = player.hasPermissions(2);
        if (runtime == null || !runtime.store.healthy())
            return operator ? new HelioliftStatus(query, View.QUARANTINED, null) : denied;
        if (!runtime.publishing()) return denied;
        var star = match(runtime.ledger, level.dimension().location(), pos, player.getUUID(), operator);
        if (star == null) return denied;
        var s = star.station;
        if (pos.equals(s.site.controller)) {
            var machine = HelioliftControllerMachine.loaded(chunk, pos, s.site.layout);
            if (part || machine == null || machine.unified() != s.site.unified
                    || !HelioliftInspection.access(player, level, pos)
                    || !HelioliftInspection.access(player, level, s.site.anchor)
                    || !HelioliftInspection.anchor(level, s.site)) return denied;
        } else if (!part || state != HelioliftBlocks.state(s.site.layout, s.site.layout.find(pos.subtract(s.site.center)))) {
            return denied;
        }
        // The original status protocol only describes the three classic products and their fixed ratios.
        if (s.industry.selected() >= 0 || level.captureBlockSnapshots || level.restoringBlockSnapshots)
            return new HelioliftStatus(query, View.UNAVAILABLE, null);

        var ports = new HashMap<String, Port>();
        for (var role : HelioliftSite.Port.values()) {
            var contact = s.site.ports.get(role);
            ports.put(role.name(), new Port(portState(level, s, role), contact.subtract(s.site.center), role.outside));
        }
        var reason = controlReason(runtime, star, player);
        return new HelioliftStatus(query, View.FRESH, project(runtime.sessionId, runtime.nextFrame(), runtime.now(),
                runtime.ledger.online(s), star, runtime.sample(s), ports, reason));
    }

    static boolean inRange(BlockPos pos, double x, double y, double z) {
        return pos.distToCenterSqr(x, y, z) <= 144;
    }

    @Nullable
    static Star match(HelioliftLedger ledger, ResourceLocation dimension, BlockPos origin, UUID viewer, boolean admin) {
        Star found = null;
        for (var star : ledger.bound()) {
            var s = star.station;
            if (!s.site.dimension.equals(dimension)) continue;
            if (!s.site.controller.equals(origin) && s.site.layout.find(origin.subtract(s.site.center)) < 0) continue;
            if (found != null || !admin && !s.owner.equals(viewer)) return null;
            found = star;
        }
        return found;
    }

    static PortState portState(ServerLevel level, HelioliftLedger.Station s, HelioliftSite.Port role) {
        var pos = s.site.ports.get(role);
        var chunk = HelioliftInspection.chunk(level, pos);
        if (chunk == null) return PortState.UNKNOWN;
        if (!(chunk.getBlockState(pos).getBlock() instanceof HelioliftCoupler.CouplerBlock)) return PortState.ABSENT;
        var coupler = HelioliftCoupler.find(level, pos);
        return coupler != null && coupler.matches(s, role) ? PortState.LINKED : PortState.UNLINKED;
    }

    @Nullable
    private static ControlReason controlReason(HelioliftProduction runtime, Star star, ServerPlayer player) {
        var s = star.station;
        if (!s.owner.equals(player.getUUID())) return ControlReason.DENIED;
        if (!runtime.ledger.online(s)) return ControlReason.DISABLED;
        if (!runtime.live()) return ControlReason.FROZEN;
        if (s.exchange.busy()) return ControlReason.RECEIPT;
        if (!star.current(star.revision)) return ControlReason.REVISION_LIMIT;
        if (!s.site.inControlRange(player.getX(), player.getY(), player.getZ())) return ControlReason.RANGE;
        if (!runtime.near(player, s.site)) return ControlReason.ACCESS;
        if (!HelioliftInspection.anchor(player.serverLevel(), s.site)) return ControlReason.ANCHOR;
        return null;
    }

    static Detail project(UUID session, long frame, long tick, boolean enabled, Star star, Sample sample,
                          Map<String, Port> ports, @Nullable ControlReason reason) {
        var s = star.station;
        var a = s.account;
        var p = a.getPrice();
        var binding = new Binding(s.site.dimension, p.getTier(), s.site.center, s.site.anchor, star.system,
                star.uid, star.spectrum, s.id, s.generation, s.connection, star.revision);
        var totals = new Totals(star.price.getQuota(), star.free(), a.getActive(), star.done(), star.lost(),
                a.getStarted(), a.getDone(), a.getLost(), a.getPacks(), a.getCredit());
        var jobs = new ArrayList<Job>(p.getSlots());
        for (int i = 0; i < p.getSlots(); i++) jobs.add(new Job(a.jobNumber(i), a.progress(i)));
        var supply = new HashMap<String, Supply>();
        for (var k : LiftSupply.values()) {
            long room = s.site.unified ? HelioliftPorts.demand(a, k, false) : a.room(k);
            supply.put(k.getId(), new Supply(a.imported(k), a.spent(k), a.refunded(k), a.balance(k), room));
        }
        var products = new HashMap<String, Product>();
        for (var k : LiftProduct.values()) {
            long transit = s.exchange.inFlight(k);
            products.put(k.getId(), new Product(2L * p.getSlots() * k.getPieces(), a.reserved(k),
                    a.pending(k) - transit, transit, a.exported(k)));
        }
        int unlocked = a.getUnlocked();
        var calibration = new Calibration(p.getSlots(), p.getBeams(), p.getRanks(), a.getBuilt(), unlocked,
                a.getTarget(), s.nextLimit(), a.getCap(), a.getPaidConstruction(),
                quote(p, a.getBuilt(), unlocked, a.getTarget(), a.getPaidConstruction(), supply));
        return new Detail(session, frame, tick, binding, enabled, a.getMode(), s.export, s.refund, reason,
                totals, calibration, jobs, sample, supply, products, ports, s.exchange.receipt(s.connection));
    }

    @Nullable
    static Quote quote(HelioliftTariff p, boolean built, int unlocked, int target, long paid,
                       Map<String, Supply> supply) {
        if (target == unlocked) return null;
        int next = built ? unlocked + 1 : 0;
        var segment = new HashMap<String, Material>();
        var total = new HashMap<String, Material>();
        for (var k : LiftSupply.values()) {
            if (k == LiftSupply.EU || k == LiftSupply.WATER) continue;
            long base = built ? p.installation(k, unlocked) : 0;
            long balance = supply.get(k.getId()).balance();
            addMaterial(segment, k, p.installation(k, next) - base, balance);
            addMaterial(total, k, p.installation(k, target) - base, balance);
        }
        return new Quote(next, p.powerBill(next) - paid, p.powerBill(target) - paid, segment, total);
    }

    private static void addMaterial(Map<String, Material> list, LiftSupply key, long required, long balance) {
        if (required > 0) list.put(key.getId(), new Material(required, balance, Math.max(0, required - balance)));
    }
}
