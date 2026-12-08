package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GuixuSpacetimeSupplyTest {
    @Test
    void twoStockingPortsOnTheSameGridCannotPayFromTheSameSixtyMillibucketsTwice() {
        var grid = new Inventory(60);
        assertFalse(GuixuSpacetimeSupply.drain(100, List.of(grid.port(60), grid.port(60))));
        assertEquals(60, grid.balance);
        assertEquals(0, grid.withdrawals);
    }

    @Test
    void takesTheBestPortPerGridAndCombinesIndependentInventories() {
        var firstGrid = new Inventory(60);
        var secondGrid = new Inventory(25);
        var tank = new Inventory(20);
        assertTrue(GuixuSpacetimeSupply.drain(100, List.of(firstGrid.port(15), firstGrid.port(60),
                secondGrid.port(25), tank.port(20))));
        assertEquals(0, firstGrid.balance);
        assertEquals(1, firstGrid.withdrawals);
        assertEquals(0, secondGrid.balance);
        assertEquals(5, tank.balance);
    }

    @Test
    void aShortRealWithdrawalRevertsThePartialAndEarlierDebits() {
        var first = new Inventory(60);
        var second = new Inventory(40);
        second.realLimit = 10;
        assertFalse(GuixuSpacetimeSupply.drain(100, List.of(first.port(60), second.port(40))));
        assertEquals(1, first.withdrawals);
        assertEquals(1, second.withdrawals);
        assertEquals(60, first.balance);
        assertEquals(40, second.balance);
    }

    private static final class Inventory {
        long balance;
        long realLimit = Long.MAX_VALUE;
        int withdrawals;

        Inventory(long balance) {
            this.balance = balance;
        }

        GuixuSpacetimeSupply.Source port(long visibleLimit) {
            return new GuixuSpacetimeSupply.Source(this, amount -> Math.min(amount, Math.min(balance, visibleLimit)),
                    amount -> {
                        withdrawals++;
                        long taken = Math.min(amount, Math.min(realLimit, balance));
                        balance -= taken;
                        return new GuixuSpacetimeSupply.Withdrawal(taken, () -> balance += taken);
                    });
        }
    }
}
