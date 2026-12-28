package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftInspection.Condition;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.*;

import java.util.HashSet;
import java.util.Objects;
import java.util.UUID;

/** Validate before publishing either a local snapshot or a decoded packet. Fail the entire projection. */
final class HelioliftStatusChecks {
    private HelioliftStatusChecks() {}

    private static void check(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid Heliolift observation");
    }

    static void validate(Query query, Detail d) {
        var b = d.binding();
        var p = HelioliftTariff.of(b.tier());
        var t = d.totals();
        var c = d.calibration();
        check(d.frame() > 0 && d.sampledAt() >= 0 && valid(d.serverSession()) && valid(b.project()));
        check(b.generation() > 0 && b.generation() <= b.connection() && b.connection() <= b.revision()
                && b.revision() <= HelioliftLedger.LIMIT);
        var source = HelioliftLedger.tier(b.spectrum());
        check(HelioliftLedger.key(b.system()) && HelioliftLedger.key(b.star())
                && source != null && (source == b.tier() || b.tier() == Tier.O));
        var layout = p.getLayout();
        check(b.dimension().toString().length() <= 256 && !b.dimension().getPath().isEmpty()
                && HelioliftSite.packable(b.center(), b.tier())
                && b.anchor().equals(b.center().offset(layout.anchor())));
        // Only the controller can originate D1 outside the original HLL1 parts.
        var offset = query.origin().subtract(b.center());
        check(offset.equals(layout.controller()) || layout.find(offset) >= 0);
        check(t.issued() == HelioliftTariff.of(source).getQuota()
                && t.free() >= 0 && t.active() >= 0 && t.completed() >= 0 && t.lost() >= 0
                && t.issued() == (long) t.free() + t.active() + t.completed() + t.lost());
        check(t.doneHere() >= 0 && t.doneHere() <= t.completed() && t.lostHere() >= 0 && t.lostHere() <= t.lost()
                && t.startedHere() == t.active() + t.doneHere() + t.lostHere()
                && t.credit() >= 0 && t.credit() < 60 && 60L * t.packs() == t.startedHere() + t.credit());
        check(c.slots() == p.getSlots() && c.beams() == p.getBeams() && c.ranks() == p.getRanks()
                && c.cap() >= 0 && c.cap() <= c.slots() && c.unlocked() >= 0 && c.unlocked() <= c.slots()
                && c.target() >= c.unlocked() && c.target() <= c.nextLimit());
        // D1 predates the unified station flag. An O source with an O shell can use either progression.
        boolean legacy = source == b.tier() && c.nextLimit() == p.nextLimit(c.unlocked());
        check(legacy || b.tier() == Tier.O && HelioliftLayout.expanded().inWorld(b.center())
                && c.nextLimit() == HelioliftUpgrades.next(c.unlocked())
                && HelioliftLedger.Station.validUnifiedTarget(c.unlocked(), c.target()));
        check(c.paidConstruction() >= 0 && c.paidConstruction() <= p.powerBill(c.target())
                && c.built() == (c.paidConstruction() >= p.getFabrication())
                && c.unlocked() == Math.max(0, c.paidConstruction() - p.getFabrication()) / HelioliftTariff.SLOT_EU);
        boolean upgrading = c.target() > c.unlocked();
        check(upgrading ? (d.mode() == Mode.UPGRADE || d.mode() == Mode.PAUSED) && t.active() == 0 && t.free() > 0
                : d.mode() != Mode.UPGRADE && (c.paidConstruction() == 0 || c.paidConstruction() == p.powerBill(c.unlocked())));
        check(!d.refund() || d.mode() == Mode.PAUSED);
        check(d.mode() != Mode.DRAIN || t.active() > 0);
        check(d.mode() != Mode.RUN || c.unlocked() > 0 && t.free() + t.active() > 0);
        check(d.jobs().size() == c.slots());
        var numbers = new HashSet<Integer>();
        for (int i = 0; i < c.slots(); i++) {
            var job = d.jobs().get(i);
            if (job.progress() == 0) check(job.jobNumber() == 0);
            else check(i < c.unlocked() && job.progress() > 0 && job.progress() < 240
                    && job.jobNumber() > 0 && job.jobNumber() <= t.startedHere() && numbers.add(job.jobNumber()));
        }
        check(numbers.size() == t.active());
        check(d.ports().size() == HelioliftSite.Port.values().length);
        for (var role : HelioliftSite.Port.values()) {
            var port = d.ports().get(role.name());
            check(port != null && port.outside() == role.outside && port.state() != null
                    && port.offset().equals(role.host(b.tier()).relative(role.outside)));
        }
        stocks(d, p);
        sample(d, p);
        receipt(d);
    }

    private static boolean valid(UUID id) {
        return id != null && (id.getMostSignificantBits() != 0 || id.getLeastSignificantBits() != 0);
    }

    private static void stocks(Detail d, HelioliftTariff p) {
        var c = d.calibration();
        var t = d.totals();
        check(d.supply().size() == LiftSupply.values().length && d.products().size() == LiftProduct.values().length);
        for (var key : LiftSupply.values()) {
            var s = d.supply().get(key.getId());
            check(s != null && s.received() >= 0 && s.received() <= HelioliftLedger.LIMIT && s.spent() >= 0
                    && s.spent() <= s.received() && s.returned() >= 0 && s.returned() <= s.received()
                    && s.balance() >= 0 && s.balance() == s.received() - s.spent() - s.returned()
                    && s.room() >= 0 && s.room() <= HelioliftLedger.LIMIT - s.received());
            if (key != LiftSupply.EU && key != LiftSupply.WATER)
                check(s.spent() == (c.built() ? p.installation(key, c.unlocked()) + (p.service(key) ? t.packs() : 0) : 0));
        }
        long water = d.supply().get(LiftSupply.WATER.getId()).spent();
        check(water <= 7L * 240 * t.startedHere() && d.supply().get(LiftSupply.EU.getId()).spent()
                == c.paidConstruction() + water * HelioliftTariff.UNIT);
        for (var key : LiftProduct.values()) {
            var o = d.products().get(key.getId());
            long pieces = key.getPieces();
            check(o != null && o.capacity() == 2L * p.getSlots() * pieces && o.reserved() == t.active() * pieces
                    && o.waiting() >= 0 && o.waiting() <= o.capacity() && o.inTransit() >= 0 && o.inTransit() <= 64
                    && o.waiting() + o.inTransit() + o.reserved() <= o.capacity()
                    && o.delivered() == t.doneHere() * pieces - o.waiting() - o.inTransit() && o.delivered() >= 0);
        }
        check(Objects.equals(c.quote(), HelioliftStatusService.quote(p, c.built(), c.unlocked(), c.target(),
                c.paidConstruction(), d.supply())));
    }

    private static void sample(Detail d, HelioliftTariff p) {
        var s = d.sample();
        var condition = Condition.valueOf(s.condition());
        int all = (1 << p.getBeams()) - 1;
        check(((s.openMask() | s.unknownMask()) & ~all) == 0 && (s.openMask() & s.unknownMask()) == 0);
        if (condition != Condition.READY) check(s.openMask() == 0 && s.unknownMask() == all && s.issues().isEmpty());
        check(s.issues().size() <= p.getBeams() && new HashSet<>(s.limits()).size() == s.limits().size());
        int seen = 0;
        for (var issue : s.issues()) {
            check(issue.beam() >= 0 && issue.beam() < p.getBeams());
            int bit = 1 << issue.beam();
            var ray = p.getLayout().beams().get(issue.beam());
            boolean lens = ray.source().equals(issue.offset()) || ray.sink().equals(issue.offset());
            check(((s.openMask() | seen) & bit) == 0 && (lens || ray.path().contains(issue.offset())));
            check((s.unknownMask() & bit) != 0 ? issue.fault() == Fault.UNLOADED
                    : issue.fault() == (lens ? Fault.LENS : Fault.BLOCKED));
            seen |= bit;
        }
        if (s.step() != null) {
            step(s.step(), p, d.sampledAt());
            check(d.sampledAt() - s.step().tick() <= 1 && s.step().parallel() <= d.calibration().cap());
            if (s.step().kind() != Kind.NONE)
                check(d.enabled() && condition == Condition.READY && s.step().equals(s.lastPaid()));
        }
        if (s.lastPaid() != null) {
            step(s.lastPaid(), p, d.sampledAt());
            check(s.lastPaid().kind() != Kind.NONE);
        }
        check((s.autoPause() == null) == (s.modeBefore() == null));
        if (s.autoPause() != null) {
            check(d.mode() == Mode.PAUSED && s.step() != null && s.step().kind() != Kind.NONE);
            check(switch (s.autoPause()) {
                case TARGET_REACHED -> s.modeBefore() == Mode.UPGRADE && s.step().kind() == Kind.BUILD;
                case DRAIN_COMPLETE -> s.modeBefore() == Mode.DRAIN && d.totals().active() == 0;
                case QUOTA_EXHAUSTED -> s.modeBefore() == Mode.RUN && d.totals().active() == 0 && d.totals().free() == 0;
            });
        }
    }

    private static void step(Step step, HelioliftTariff p, long now) {
        check(step.tick() >= 0 && step.tick() <= now && step.parallel() >= 0 && step.parallel() <= p.getSlots()
                && step.newStarts() >= 0 && step.finished() >= 0 && (long) step.newStarts() + step.finished() <= step.parallel()
                && step.eu() >= 0 && step.eu() <= p.getPower());
        if (step.kind() == Kind.WORK) {
            check(step.parallel() > 0 && step.water() >= 5L * step.parallel() && step.water() <= 7L * step.parallel()
                    && step.eu() == step.water() * HelioliftTariff.UNIT && step.cwu() % 4 == 0 && step.cwu() >= 0
                    && step.cwu() <= 4L * Math.min(step.parallel(), p.getSlots() - p.getBeams()));
        } else check(step.parallel() == 0 && step.water() == 0 && step.cwu() == 0 && (step.kind() == Kind.BUILD) == (step.eu() > 0));
    }

    private static void receipt(Detail d) {
        var r = d.receipt();
        for (var entry : d.products().entrySet()) {
            long transit = entry.getValue().inTransit();
            if (transit != 0) check(r != null && r.flow().equals("PRODUCT") && r.key().equals(entry.getKey())
                    && r.state() != ReceiptState.CONFIRMED && transit == r.quantity());
        }
        if (r == null) return;
        check(r.number() > 0 && r.number() <= HelioliftLedger.LIMIT && r.quantity() > 0);
        check((r.state() == ReceiptState.CONFIRMED) == (r.accepted() != null));
        if (r.accepted() != null) check(r.accepted() >= 0 && r.accepted() <= r.quantity());
        switch (HelioliftExchange.Flow.valueOf(r.flow())) {
            case PRODUCT -> check(d.products().containsKey(r.key()) && r.quantity() <= 64
                    && (r.state() != ReceiptState.PENDING || d.products().get(r.key()).inTransit() == r.quantity()));
            case COMPUTE -> check("cwu".equals(r.key()) && r.quantity() % 4 == 0
                    && r.quantity() <= 4L * (d.calibration().unlocked() - d.calibration().beams())
                    && (r.accepted() == null || r.accepted() == 0 || r.accepted() == r.quantity()));
            case REFUND, SUPPLY -> {
                check(d.supply().containsKey(r.key()));
                for (var k : LiftSupply.values()) if (k.getId().equals(r.key()))
                    check(r.quantity() <= HelioliftExchange.batch(k, d.binding().tier() == HelioliftLayout.Tier.O));
            }
        }
    }
}
