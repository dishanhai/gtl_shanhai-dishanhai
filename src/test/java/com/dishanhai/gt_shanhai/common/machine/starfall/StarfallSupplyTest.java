package com.dishanhai.gt_shanhai.common.machine.starfall;

import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSupply.*;
import static org.junit.jupiter.api.Assertions.*;

class StarfallSupplyTest {
    private static final long EU = 503_316_480L, CWU = 16_384L;
    private static final StarfallSupply VOLLEY = new StarfallSupply(960, 64_000, 307_200, EU, CWU);
    private static final StarfallSupply BASIC = new StarfallSupply(64, 64_000, 0, EU, CWU);
    private static final StarfallSupply RUN = new StarfallSupply(0, 0, 0, EU, CWU);

    @Test
    void quoteNeverClaimsCwuOrChangesInventory() {
        var ports = new Station();
        long[] initial = ports.stock.clone();
        for (int i = 0; i < 8; i++) assertEquals(OK, VOLLEY.pay(ports, true));
        assertArrayEquals(initial, ports.stock);
        assertEquals(0, ports.reservations);
        assertEquals(0, ports.snapshots);
        assertEquals(0, ports.writes);
        assertEquals(0, ports.published);
    }

    @Test
    void singleTankTrialAndEverySubsequentTickOnlyPayTheirOwnCosts() {
        var ports = new Station();
        ports.stock[DARK_MATTER] = 64;
        ports.stock[PLASMA] = 0;
        assertEquals(OK, BASIC.pay(ports, false));
        assertEquals(OK, RUN.pay(ports, false));
        assertEquals(OK, RUN.pay(ports, false));
        assertArrayEquals(new long[7], ports.stock);
        assertEquals(3, ports.commits);
        assertEquals(3, ports.published);
        assertEquals(5, ports.writes); // Two material transfers and three EU transfers, plus three CWU receipts.
        assertEquals(ENERGY, RUN.pay(ports, false));
        assertEquals(3, ports.reservations);
    }

    @Test
    void maximumVolleyConsumesExactlyOneLaunchChargeEvenWithSpareStock() {
        var ports = new Station();
        ports.stock[DARK_MATTER] = 1024;
        ports.stock[PLASMA] = 512_000;
        assertEquals(OK, VOLLEY.pay(ports, false));
        assertEquals(64, ports.stock[DARK_MATTER]);
        assertEquals(0, ports.stock[SPACETIME]);
        assertEquals(204_800, ports.stock[PLASMA]);
        assertEquals(2 * EU, ports.stock[ENERGY]);
        assertEquals(2 * CWU, ports.stock[COMPUTATION]);
        assertEquals(1, ports.commits);
        assertEquals(1, ports.published);
        assertEquals(DARK_MATTER, VOLLEY.pay(ports, false));
        assertEquals(1, ports.commits);
    }

    @Test
    void everyShortageReturnsTheCorrespondingNoticeWithoutLocalWrites() {
        for (int resource = DARK_MATTER; resource <= COMPUTATION; resource++) {
            var ports = new Station();
            ports.stock[resource] = switch (resource) {
                case ENERGY -> EU - 1;
                case COMPUTATION -> CWU - 1;
                default -> ports.stock[resource] - 1;
            };
            long[] initial = ports.stock.clone();
            assertEquals(resource, VOLLEY.pay(ports, true));
            assertEquals(resource, VOLLEY.pay(ports, false));
            assertArrayEquals(initial, ports.stock);
            assertEquals(0, ports.writes);
            assertEquals(0, ports.snapshots);
            assertEquals(0, ports.commits);
            assertEquals(0, ports.published);
        }
    }

    @Test
    void partialExtractionOrListenerFailureRestoresAllPortsIncludingCwu() {
        for (int resource = DARK_MATTER; resource <= ENERGY; resource++) {
            var ports = new Station();
            long[] initial = ports.stock.clone();
            ports.partial = resource;
            assertEquals(resource, VOLLEY.pay(ports, false));
            assertArrayEquals(initial, ports.stock);
            ports.partial = 0;
            ports.exception = resource;
            assertThrows(IllegalStateException.class, () -> VOLLEY.pay(ports, false));
            assertArrayEquals(initial, ports.stock);
            assertEquals(0, ports.commits);
            assertEquals(0, ports.published);
            ports.exception = 0;
            assertEquals(OK, VOLLEY.pay(ports, false));
            assertEquals(1, ports.commits);
            assertEquals(1, ports.published);
        }
    }

    @Test
    void invalidationBeforeReservationDuringReservationAndAfterEnergyNeverSettles() {
        for (int check = 1; check <= 3; check++) {
            var ports = new Station();
            ports.invalidAt = check;
            long[] initial = ports.stock.clone();
            assertEquals(STRUCTURE, VOLLEY.pay(ports, false));
            assertArrayEquals(initial, ports.stock);
            assertEquals(0, ports.commits);
            assertEquals(0, ports.published);
        }
    }

    @Test
    void negativeCountsRejectBeforeAnyInteractionAndLargeQuotesDoNotOverflow() {
        var ports = new Station();
        for (var invalid : new StarfallSupply[]{
                new StarfallSupply(-1, 1, 1, 1, 1), new StarfallSupply(1, -1, 1, 1, 1),
                new StarfallSupply(1, 1, -1, 1, 1), new StarfallSupply(1, 1, 1, -1, 1),
                new StarfallSupply(1, 1, 1, 1, Long.MIN_VALUE)}) {
            assertEquals(ERROR, invalid.pay(ports, true));
            assertEquals(ERROR, invalid.pay(ports, false));
        }
        assertEquals(0, ports.checks);
        assertEquals(ENERGY, new StarfallSupply(0, 0, 0, Long.MAX_VALUE, 0).pay(ports, false));
        assertEquals(COMPUTATION, new StarfallSupply(0, 0, 0, 0, Long.MAX_VALUE).pay(ports, false));
        assertEquals(0, ports.writes);
    }

    /** Simulate ordinary local hatches plus a separate computation receipt, just as in GTL. */
    private static final class Station implements Ports {
        final long[] stock = {0, 0, 960, 64_000, 307_200, 3 * EU, 3 * CWU};
        int reservations, commits, writes, snapshots, published, checks;
        int partial, exception, invalidAt;

        @Override public boolean current() { return ++checks != invalidAt; }
        @Override public long availableCwu() { return stock[COMPUTATION]; }
        @Override public void publish(StarfallSupply cost) { published++; }

        @Override public long take(int resource, long amount, boolean simulate) {
            long offered = Math.min(amount, stock[resource]);
            if (simulate) return offered;
            writes++;
            if (resource == partial) offered--;
            stock[resource] -= offered;
            if (resource == exception) throw new IllegalStateException("listener failed after debit");
            return offered;
        }

        @Override public Runnable checkpoint(StarfallSupply cost) {
            snapshots++;
            long[] before = stock.clone();
            return () -> System.arraycopy(before, DARK_MATTER, stock, DARK_MATTER, COMPUTATION - DARK_MATTER);
        }

        @Override public Reservation reserve(long cwu) {
            reservations++;
            if (stock[COMPUTATION] < cwu) return null;
            stock[COMPUTATION] -= cwu;
            return new Reservation() {
                boolean committed;
                @Override public void commit() { commits++; committed = true; }
                @Override public void close() { if (!committed) stock[COMPUTATION] += cwu; }
            };
        }
    }
}
