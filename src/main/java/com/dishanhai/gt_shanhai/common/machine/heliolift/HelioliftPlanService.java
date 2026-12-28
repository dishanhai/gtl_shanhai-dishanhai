package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftMachineState.Target;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Exact-owner controls. A packet cannot supply costs, completed counts, calibration or beam progress. */
public final class HelioliftPlanService {
    private HelioliftPlanService() {}

    public enum Action {
        VIEW, SAVE, SELECT, CLASSIC, RUN, PAUSE, DRAIN, EXPORT_ON, EXPORT_OFF, RESET,
        CAP, UPGRADE, REFUND_ON, REFUND_OFF, RELINK, COMMISSION;

        public boolean extended() {
            return switch (this) {
                case CAP, UPGRADE, REFUND_ON, REFUND_OFF, RELINK, COMMISSION -> true;
                default -> false;
            };
        }

        /** One scalar argument. Plan addresses and absolute beam counts are disjoint. */
        public boolean valid(int value, @Nullable Plan plan) {
            if ((this == SAVE) != (plan != null)) return false;
            return switch (this) {
                case SAVE, SELECT -> value >= 0 && value < 8;
                case CAP -> value >= 0 && value <= 96;
                case UPGRADE -> value >= 1 && value <= 96;
                default -> value == -1;
            };
        }
    }

    public record View(String system, long revision, HelioliftLayout.Tier tier, int unlocked, int cap, int free,
                       boolean export, String mode, int selected, Map<Integer, Plan> plans, List<Long> completed,
                       List<Integer> progress, List<String> calibrated, String limit, long pending,
                       @Nullable HelioliftMachineState machine) {
        public View(String system, long revision, HelioliftLayout.Tier tier, int unlocked, int cap, int free,
                    boolean export, String mode, int selected, Map<Integer, Plan> plans, List<Long> completed,
                    List<Integer> progress, List<String> calibrated, String limit, long pending) {
            this(system, revision, tier, unlocked, cap, free, export, mode, selected, plans, completed,
                    progress, calibrated, limit, pending, null);
        }
        public View {
            plans = Map.copyOf(plans);
            completed = List.copyOf(completed);
            progress = List.copyOf(progress);
            calibrated = List.copyOf(calibrated);
        }
    }
    /** A short-lived invitation. Its project UUID is a challenge, never a bound project ID. */
    public record Offer(Target target, int quota) {
        public Offer {
            if (target == null || quota < 1 || quota > HelioliftTariff.of(HelioliftLayout.Tier.O).getQuota())
                throw new IllegalArgumentException("Invalid Heliolift offer");
        }
    }

    public record Reply(boolean accepted, @Nullable View view, boolean uncertain, @Nullable Offer offer) {
        public Reply(boolean accepted, @Nullable View view) {
            this(accepted, view, false, null);
        }
        public Reply(boolean accepted, @Nullable View view, boolean uncertain) {
            this(accepted, view, uncertain, null);
        }
        public Reply {
            if (accepted && view == null || uncertain && (accepted || view != null)
                    || offer != null && (accepted || view != null || uncertain))
                throw new IllegalArgumentException("Invalid Heliolift decision");
        }
    }

    /** A fresh server session or a different binding at the same anchor invalidates earlier dialogs. */
    static long revision(UUID session, Star star) {
        long seed = session.getLeastSignificantBits() ^ star.station.id.getMostSignificantBits()
                ^ star.station.id.getLeastSignificantBits();
        return (seed & (Long.MAX_VALUE >>> 1)) + star.revision;
    }

    static View view(UUID session, Star star) {
        return view(session, star, null);
    }

    static View view(UUID session, Star star, @Nullable HelioliftMachineState machine) {
        var s = star.station;
        var a = s.account;
        var state = s.industry;
        int slot = state.selected();
        var price = a.getPrice();
        var progress = new ArrayList<Integer>(price.getSlots());
        for (int i = 0; i < price.getSlots(); i++) progress.add(slot < 0 ? a.progress(i) : state.progress(i));
        long pending = state.pending();
        if (slot < 0) for (var product : LiftProduct.values()) pending += a.pending(product);
        String limit = slot < 0 || machine != null && machine.industrial().step() == null ? "" : state.limit();
        return new View(star.system, revision(session, star), price.getTier(), a.getUnlocked(), a.getCap(),
                star.free(), s.export, s.mode().name(), slot, state.plans,
                slot < 0 ? List.of() : Arrays.stream(state.counts.get(slot)).boxed().toList(),
                progress, state.calibrated(), limit, pending, machine);
    }

    public static Reply handle(ServerPlayer player, BlockPos anchor, long revision, Action action, int slot,
                               @Nullable Plan plan) {
        return handle(player, anchor, revision, action, slot, plan, false, null);
    }

    public static Reply handle(ServerPlayer player, BlockPos anchor, long revision, Action action, int slot,
                               @Nullable Plan plan, boolean extended, @Nullable Target target) {
        var denied = new Reply(false, null);
        if (player == null || anchor == null || action == null || !action.valid(slot, plan)
                || !extended && action != Action.VIEW || (action != Action.VIEW) != (target != null)
                || target != null && !target.anchor().equals(anchor)
                || action == Action.COMMISSION && revision != 0
                || (action == Action.VIEW ? revision != -1 : revision < 0)
                || player.isSpectator() || !player.isAlive() || player.connection == null
                || !player.connection.isAcceptingMessages()) return denied;
        var server = player.getServer();
        if (server == null || !server.isSameThread() || server.getPlayerList().getPlayer(player.getUUID()) != player)
            return denied;
        var runtime = HelioliftProduction.get(server);
        var level = player.serverLevel();
        if (runtime == null || !runtime.live() || level.captureBlockSnapshots
                || level.restoringBlockSnapshots || !HelioliftInspection.access(player, level, anchor)) return denied;
        var star = HelioliftStatusService.match(runtime.ledger, level.dimension().location(), anchor, player.getUUID(), false);
        if (action == Action.COMMISSION) {
            if (star != null || !target.serverSession().equals(runtime.sessionId)
                    || !target.dimension().equals(level.dimension().location())) return denied;
            var bound = runtime.commission(player, target);
            if (!runtime.live()) return new Reply(false, null, true);
            if (bound == null) return denied;
            var station = bound.station;
            if (!runtime.ledger.online(bound) || !station.site.unified || !station.owner.equals(player.getUUID())
                    || !station.site.anchor.equals(anchor) || !station.site.dimension.equals(target.dimension())
                    || station.generation != target.generation() || station.id.equals(target.project()))
                return new Reply(false, null, true);
            return new Reply(true, view(runtime.sessionId, bound, HelioliftMachineState.project(runtime, level, bound)));
        }
        if (star == null && extended && action == Action.VIEW)
            return new Reply(false, null, false, runtime.offer(player, anchor));
        if (!runtime.ledger.online(star)) return denied;
        var s = star.station;
        if (!s.site.anchor.equals(anchor) || !runtime.near(player, s.site) || !HelioliftInspection.anchor(level, s.site)
                || s.exchange.busy() || s.industry.settling) return denied;
        if (target != null && !target.equals(HelioliftMachineState.target(runtime, s))) return denied;
        if (s.site.unified && (!extended || action != Action.VIEW && action != Action.PAUSE
                && !HelioliftInspection.formed(level, player, s.site))) return denied;
        long expected = star.revision;
        boolean ok = action == Action.VIEW;
        if (!ok && revision == revision(runtime.sessionId, star)) {
            // RELINK must recheck port access and attach the real couplers in the same transaction.
            if (action.extended()) {
                var control = machineControl(action);
                ok = runtime.control(player, star, expected, control, controlValue(action, slot));
            } else {
                ok = runtime.change(() -> apply(runtime.ledger, star, player.getUUID(), expected, action, slot, plan));
                if (ok) runtime.invalidateSample(s);
            }
            if (!runtime.live()) return new Reply(false, null, extended);
        }
        var machine = extended ? HelioliftMachineState.project(runtime, level, star) : null;
        return new Reply(ok, view(runtime.sessionId, star, machine));
    }

    static Control machineControl(Action action) {
        return switch (action) {
            case CAP -> Control.CAP;
            case UPGRADE -> Control.UPGRADE;
            case REFUND_ON, REFUND_OFF -> Control.REFUND;
            case RELINK -> Control.RELINK;
            default -> throw new IllegalArgumentException("Not a machine setting");
        };
    }

    static int controlValue(Action action, int value) {
        return switch (action) {
            case REFUND_ON -> 1;
            case REFUND_OFF, RELINK -> 0;
            default -> value;
        };
    }

    static boolean apply(HelioliftLedger ledger, Star star, UUID owner, long expected, Action action, int slot,
                         @Nullable Plan plan) {
        if (!ledger.online(star) || !star.current(expected)
                || action == null || action == Action.VIEW || action.extended() || !action.valid(slot, plan)) return false;
        var s = star.station;
        if (s == null || !s.owner.equals(owner) || s.exchange.busy() || s.industry.settling) return false;
        var a = s.account;
        var state = s.industry;
        boolean ready = s.mode() == Mode.PAUSED && !a.getUpgrading() && a.getActive() == 0 && state.active() == 0;
        if (action == Action.SAVE || action == Action.SELECT || action == Action.RUN && state.selected() >= 0) {
            var proposed = action == Action.SAVE ? plan : state.plans.get(action == Action.SELECT ? slot : state.selected());
            if (s.site.unified) {
                if (!HelioliftUpgrades.allowed(proposed, a.getUnlocked(), HelioliftUpgrades.completed(state))) return false;
            } else if (!HelioliftUpgrades.original(proposed)) return false;
        }
        switch (action) {
            case SAVE -> {
                if (!ready || !HelioliftProgram.valid(plan, a.getPrice().getTier(), a.getUnlocked())) return false;
                if (state.savePlan(slot, plan)) {
                    s.export = false;
                    s.refund = false;
                }
            }
            case SELECT, CLASSIC -> {
                if (!ready || a.needsOutput() || action == Action.SELECT && !state.plans.containsKey(slot)
                        || action == Action.CLASSIC && !state.empty()) return false;
                state.select(slot);
                s.export = false;
                s.refund = false;
            }
            case RESET -> {
                if (!ready || state.selected() < 0) return false;
                Arrays.fill(state.counts.get(state.selected()), 0L);
            }
            case RUN -> {
                if (state.selected() < 0) return ledger.control(star, owner, expected, Control.RUN, 0);
                if (!state.start(a, false)) return false;
                s.refund = false;
            }
            case PAUSE -> { return ledger.control(star, owner, expected, Control.PAUSE, 0); }
            case DRAIN -> { return ledger.control(star, owner, expected, Control.DRAIN, 0); }
            case EXPORT_ON, EXPORT_OFF -> {
                return ledger.control(star, owner, expected, Control.EXPORT, action == Action.EXPORT_ON ? 1 : 0);
            }
            default -> { return false; }
        }
        star.revision++;
        return true;
    }
}
