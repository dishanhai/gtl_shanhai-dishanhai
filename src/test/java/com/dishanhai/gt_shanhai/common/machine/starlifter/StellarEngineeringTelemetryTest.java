package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.*;

class StellarEngineeringTelemetryTest {
    static final BigInteger HOME = BigInteger.TEN.pow(60);

    private static void tick(StellarTerminalLog log, long t, String draw, BigInteger home) {
        log.add(StellarTerminalLog.INTAKE, new BigInteger(draw));
        if (log.observe(t, 4)) log.sampleHome(home);
    }

    @Test void existingWorldWithoutObservationRecordIsUnknownUntilObserved() {
        var log = new StellarTerminalLog();
        log.load(new CompoundTag());
        assertFalse(log.started());
        assertEquals(-1L, log.summary().getLong("since"));
        tick(log, 30, "0", HOME);
        assertEquals(30L, log.summary().getLong("since"));
        assertTrue(log.history().getList("events",10).isEmpty());
        assertTrue(StellarEngineeringSamples.read(log.history()).isEmpty());
    }

    @Test void countersStayExactAndSplitStockIntoDifferentUnits() {
        var log = new StellarTerminalLog();
        for (int t=0; t<=100; t++) {
            if (t==2) {
                log.add(StellarTerminalLog.ITEMS, BigInteger.valueOf(32));
                log.add(StellarTerminalLog.FLUID, BigInteger.valueOf(8000));
                log.add(StellarTerminalLog.SPENT, HOME);
                log.add(StellarTerminalLog.CYCLES, BigInteger.ONE);
            }
            tick(log,t,t==1?HOME.toString():"0",HOME);
        }
        var sample = StellarEngineeringSamples.read(log.history()).getFirst();
        assertEquals(HOME, sample.spent());
        assertEquals(HOME, sample.intake());
        assertEquals(BigInteger.valueOf(32), sample.items());
        assertEquals(BigInteger.valueOf(8000), sample.fluid());
        assertEquals("0.32", sample.rate(sample.items()));
        assertEquals(HOME.toString(),log.save().getString("spentEu"));
    }

    @Test void windowsMustBeContinuousAndForecastUsesHomeNotNetworkDraw() {
        var log = new StellarTerminalLog();
        for (int t=0;t<=300;t++) {
            if (t==85 || t==160) {
                log.add(StellarTerminalLog.CYCLES,BigInteger.ONE);
                log.add(StellarTerminalLog.HARVEST,BigInteger.valueOf(5000)); // other targets included
            }
            tick(log,t,"0",HOME.subtract(BigInteger.valueOf(t>=160?100:t>=85?50:0)));
        }
        var series=StellarEngineeringSamples.read(log.history());
        assertEquals(3,series.size());
        assertEquals(BigInteger.valueOf(20),StellarEngineeringSamples.remainingCycles(series,BigInteger.valueOf(1000),true,300));
        assertNull(StellarEngineeringSamples.remainingCycles(series,BigInteger.valueOf(1000),false,300));
        assertNull(StellarEngineeringSamples.remainingCycles(series,BigInteger.valueOf(1000),true,601));
        tick(log,700,"0",HOME.subtract(BigInteger.valueOf(100)));
        assertEquals(3,StellarEngineeringSamples.read(log.history()).size());
    }

    @Test void reloadPreservesCountersAndExplicitlyGapsFirstSample() {
        var before=new StellarTerminalLog();
        for(int t=0;t<=100;t++) tick(before,t,"1",HOME);
        before.event(91,"paused","");
        var after=new StellarTerminalLog();after.load(before.save().copy());
        assertEquals(before.summary(),after.summary());
        assertEquals(before.history(),after.history());
        for(int t=101;t<=200;t++) tick(after,t,"1",HOME);
        assertTrue(after.history().getList("points",10).getCompound(2).getBoolean("gap"));
        assertEquals(1,StellarEngineeringSamples.read(after.history()).size());
    }

    @Test void rowsAreCappedAndDuplicateNetworkDeltasDoNotDuplicateAccounting() {
        var log=new StellarTerminalLog();
        for(int t=0;t<=6200;t++) { tick(log,t,"1",HOME); if (t%40==0) log.event(t,"settled","4"); }
        var cache=new CompoundTag();var all=log.changes(-1,-1);all.putBoolean("reset",true);
        StellarTerminalLog.apply(cache,all);StellarTerminalLog.apply(cache,all);
        assertEquals(48,cache.getList("points",Tag.TAG_COMPOUND).size());
        assertEquals(48,cache.getList("events",Tag.TAG_COMPOUND).size());
        var cursor=log.eventVersion();log.event(6201,"paused","");
        var delta=log.changes(log.pointVersion(),cursor);
        assertFalse(delta.contains("points"));
        StellarTerminalLog.apply(cache,delta);StellarTerminalLog.apply(cache,delta);
        assertEquals(log.history(),cache);
    }

    @Test void invalidObservationArchiveRestartsMeasurementWithoutInvalidatingProduction() {
        var a=new StellarTerminalLog();tick(a,3,"37",HOME);
        var saved=a.save();saved.putString("exportItems","not-a-counter");
        var b=new StellarTerminalLog();b.load(saved);
        assertFalse(b.started());tick(b,904,"0",HOME);
        assertEquals(904,b.summary().getLong("since"));
        assertEquals("meter_reset",b.history().getList("events",10).getCompound(0).getString("kind"));
        assertTrue(StellarEngineeringSamples.read(b.history()).isEmpty());
    }

    @Test void rewindingWorldTimeStartsNewPointEpochAndSmallerHistory() {
        var log=new StellarTerminalLog();
        for(int i=0;i<=300;i++) tick(log,i,"1",HOME);
        long version=log.pointVersion();
        tick(log,5,"1",HOME);
        assertEquals(1,log.pointEpoch());assertTrue(log.pointVersion()>version);
        assertEquals(1,log.history().getList("points",10).size());
        assertTrue(StellarEngineeringSamples.read(log.history()).isEmpty());
    }

    @Test void conditionalSingleStarQuoteUsesTheSameSurchargeAndRoundingAsActualSettlement() {
        var one=BigInteger.ONE;
        var recipe=new StellarBatchLedger.Recipe<String>(java.util.Map.of(),java.util.Map.of("matter",one),
                one,BigInteger.valueOf(7),BigInteger.ZERO);
        assertEquals(BigInteger.ZERO,StellarBatchLedger.singleStarDebit(recipe,0));
        for (long requested : new long[]{1,65535,65536,65537,1_048_576,Long.MAX_VALUE}) {
            var plentiful=BigInteger.TEN.pow(24);
            var ledger=new StellarBatchLedger<String>(java.util.Map.of(),java.util.Map.of(),plentiful,0);
            var star=new StellarReserve(plentiful);
            var settlement=ledger.execute(1,recipe,requested,plentiful,
                    java.util.List.of(new StellarBatchLedger.Target(star,1)),new StellarResearchLedger());
            assertEquals(requested,settlement.parallel());
            assertEquals(star.extracted(),StellarBatchLedger.singleStarDebit(recipe,requested));
        }
    }

    @Test void bindingWasObservedNotAssumedAndRepeatedFaultsAreCoalesced() {
        var log=new StellarTerminalLog();log.binding(10,"");log.binding(20,"");
        assertTrue(log.history().getList("events",10).isEmpty());
        log.binding(30,"overworld @ 2, 3, 5");log.binding(40,"overworld @ 2, 3, 5");log.binding(60,"");
        log.condition(70,"energy");log.condition(72,"energy");log.condition(74,"");
        var events=log.history().getList("events",10);
        assertEquals(4,events.size());
        assertEquals("bound",events.getCompound(0).getString("kind"));assertEquals("unbound",events.getCompound(1).getString("kind"));
        assertEquals("blocker",events.getCompound(2).getString("kind"));assertEquals("recovery",events.getCompound(3).getString("kind"));
    }
}
