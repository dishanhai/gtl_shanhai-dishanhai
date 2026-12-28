package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Real star, calibration, plan actions and scheduler. Only the external ME, energy and CWU routes are simulated. */
final class HelioliftIndustrialFixture {
    final HelioliftLedger ledger = new HelioliftLedger(UUID.randomUUID());
    final Star star;
    final Station s;
    final FakeLink link = new FakeLink();

    HelioliftIndustrialFixture(Tier tier) {
        this(tier, false);
    }

    HelioliftIndustrialFixture(Tier tier, boolean unified) {
        if (unified) {
            assertEquals(Tier.O, tier);
            ledger.enabled = true;
            assertTrue(ledger.issue("sol", "alpha", "O"));
            assertTrue(ledger.bind(ledger.get("sol"), 0, new HelioliftSite(WORLD, CENTER, tier, true), OWNER));
            s = ledger.get("sol").station;
        } else {
            s = bind(ledger, tier);
        }
        star = ledger.get("sol");
        if (unified) {
            var account = s.account;
            for (int target : HelioliftUpgrades.MILESTONES) {
                assertTrue(ledger.control(star, OWNER, star.revision, HelioliftLedger.Control.UPGRADE, target));
                while (account.getMode() == HelioliftAccount.Mode.UPGRADE) {
                    fund(account);
                    for (int i = 0; i < 20 && account.getMode() == HelioliftAccount.Mode.UPGRADE; i++)
                        assertTrue(account.tick(account.getLastStep() + 1, s.site.all, 0, n -> false) > 0);
                }
                assertEquals(target, account.getUnlocked());
                assertEquals(account.getPrice().powerBill(target), account.getPaidConstruction());
            }
            account.check();
        } else {
            install(s, star.price.getSlots());
        }
        // The last construction packet can leave spare EU. Start each industrial test with empty legacy ports.
        for (var key : LiftSupply.values()) {
            long remaining = s.account.balance(key);
            if (remaining > 0) s.account.refund(key, remaining);
        }
        assertTrue(s.account.empty());
    }

    boolean act(Action action, int slot, Plan plan) {
        return HelioliftPlanService.apply(ledger, star, s.owner, star.revision, action, slot, plan);
    }

    void start(Plan plan) {
        assertTrue(act(Action.SAVE, 0, plan), "save");
        assertTrue(act(Action.SELECT, 0, null), "select");
        assertTrue(act(Action.EXPORT_ON, -1, null), "export");
        assertTrue(act(Action.RUN, -1, null), "run");
    }

    void tick(int mask) {
        link.used = 0;
        link.refundable = BigInteger.ZERO;
        s.industry.tick(s, mask, link, link);
    }

    static final class FakeLink implements HelioliftIndustrialLink, HelioliftWork.Computation {
        final Map<String, Long> sent = new HashMap<>();
        final Map<String, Long> taken = new HashMap<>();
        final Map<String, Long> inputs = new HashMap<>();
        final Map<String, Boolean> media = new HashMap<>();
        final Set<String> missing = new HashSet<>();
        BigInteger balance = BigInteger.TEN.pow(80);
        BigInteger spent = BigInteger.ZERO;
        int debits, refunds;
        long computed;
        long cwu = Long.MAX_VALUE;
        long insertLimit = Long.MAX_VALUE;
        long extractLimit = Long.MAX_VALUE;
        boolean refuseCompute, refuseDebit, offlineStock;
        private long used;
        private BigInteger refundable = BigInteger.ZERO;

        @Override public boolean registered(String id, boolean fluid) {
            return !missing.contains(id);
        }

        private void recordMedium(String id, boolean fluid) {
            var previous = media.putIfAbsent(id, fluid);
            if (previous != null) assertEquals(previous.booleanValue(), fluid, id);
        }

        @Override public long stock(String id, boolean fluid) {
            return offlineStock || !registered(id, fluid) ? -1 : sent.getOrDefault(id, 0L);
        }

        @Override public long available(String id, boolean fluid) {
            return registered(id, fluid) ? inputs.getOrDefault(id, Long.MAX_VALUE) : -1;
        }

        @Override public long extract(String id, boolean fluid, long amount) {
            long actual = Math.min(Math.min(amount, extractLimit), available(id, fluid));
            if (actual <= 0) return 0;
            recordMedium(id, fluid);
            inputs.computeIfPresent(id, (ignored, n) -> n - actual);
            taken.merge(id, actual, Math::addExact);
            return actual;
        }

        @Override public boolean accepts(String id, boolean fluid, long amount) {
            return amount > 0 && insertLimit > 0 && registered(id, fluid);
        }

        @Override public long insert(String id, boolean fluid, long amount) {
            long actual = Math.min(amount, insertLimit);
            if (actual <= 0 || !registered(id, fluid)) return 0;
            recordMedium(id, fluid);
            sent.merge(id, actual, Math::addExact);
            return actual;
        }

        @Override public BigInteger energy() { return balance; }

        @Override public boolean debit(BigInteger amount) {
            if (refuseDebit || amount.signum() <= 0 || amount.compareTo(balance) > 0) return false;
            balance = balance.subtract(amount);
            spent = spent.add(amount);
            refundable = refundable.add(amount);
            debits++;
            return true;
        }

        @Override public void refund(BigInteger amount) {
            assertTrue(amount.signum() > 0 && amount.compareTo(refundable) <= 0);
            balance = balance.add(amount);
            spent = spent.subtract(amount);
            refundable = refundable.subtract(amount);
            refunds++;
        }

        @Override public long quote() { return cwu - used; }

        @Override public boolean commit(long amount) {
            if (refuseCompute || amount <= 0 || amount > quote()) return false;
            used += amount;
            computed = Math.addExact(computed, amount);
            return true;
        }
    }
}
