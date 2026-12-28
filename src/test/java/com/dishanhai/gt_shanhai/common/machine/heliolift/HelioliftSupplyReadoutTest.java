package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.LiftSupply.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftSupplyReadoutTest {
    private static Star unified() {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        var star = ledger.commission(new HelioliftSite(WORLD, CENTER, Tier.O, true), OWNER);
        assertNotNull(star);
        assertTrue(ledger.control(star, OWNER, star.revision, HelioliftLedger.Control.UPGRADE, 6));
        return star;
    }

    private static HelioliftStatus.Supply read(Star star, LiftSupply key) {
        var sample = new HelioliftObservation().read(1, star.station.site.all);
        return HelioliftObservationTest.status(star, sample, 1).detail().supply().get(key.getId());
    }

    private static void leaveUnpaid(Star star, long remaining) {
        var a = star.station.account;
        long stop = a.getPrice().powerBill(a.getTarget()) - remaining;
        fund(a);
        while (a.getPaidConstruction() < stop) {
            long n = Math.min(a.room(EU), stop - a.imported(EU));
            if (n > 0) a.deposit(EU, n);
            assertTrue(a.tick(a.getLastStep() + 1, star.station.site.all, 0, ignored -> false) > 0);
        }
        assertEquals(stop, a.getPaidConstruction());
        assertEquals(0, a.balance(EU));
    }

    @Test void unifiedReportsTheNormalBufferAndStopsAcceptingWhilePaused() {
        var star = unified();
        var a = star.station.account;
        long rate = a.getPrice().getPower();
        assertEquals(20 * rate, read(star, EU).room());
        a.deposit(EU, rate);
        a.deposit(COPPER, 23);
        assertEquals(19 * rate, read(star, EU).room());
        assertEquals(a.room(COPPER), read(star, COPPER).room());
        a.pause();
        assertEquals(0, read(star, EU).room());
        assertEquals(rate, read(star, EU).balance());
    }

    @Test void unifiedReportsOnlyTheUnfundedPartOfTheLastTenTicks() {
        var star = unified();
        var a = star.station.account;
        long remaining = 10 * a.getPrice().getPower();
        leaveUnpaid(star, remaining);
        assertEquals(remaining, read(star, EU).room());
        a.deposit(EU, remaining - 17);
        assertEquals(17, read(star, EU).room());
        a.deposit(EU, 17);
        assertEquals(0, read(star, EU).room());
        assertEquals(remaining, read(star, EU).balance());
    }

    @Test void wholePacketSurplusIsStockAndNeverNegativeDemand() {
        var star = unified();
        var a = star.station.account;
        leaveUnpaid(star, 17);
        long packet = 1L << 31;
        a.deposit(EU, packet);
        var supply = read(star, EU);
        assertEquals(0, supply.room());
        assertEquals(packet, supply.balance());
        assertEquals(17, a.tick(a.getLastStep() + 1, star.station.site.all, 0, ignored -> false));
        assertEquals(packet - 17, read(star, EU).balance());
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void legacyStationsKeepTheFullInputWindowEvenNearCompletion(Tier tier) {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        var a = bind(ledger, tier).account;
        var star = ledger.get("sol");
        assertTrue(a.upgrade(6));
        leaveUnpaid(star, 17);
        a.deposit(EU, 17);
        assertEquals(20 * a.getPrice().getPower() - 17, read(star, EU).room());
    }
}
