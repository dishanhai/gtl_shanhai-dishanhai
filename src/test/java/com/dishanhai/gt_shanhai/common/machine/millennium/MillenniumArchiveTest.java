package com.dishanhai.gt_shanhai.common.machine.millennium;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumArchiveTest {
    private final UUID owner = UUID.randomUUID(), visitor = UUID.randomUUID();
    private MillenniumTransfers transfers = new MillenniumTransfers();
    private int writes;

    private MillenniumArchive archive() { return new MillenniumArchive(() -> writes++, () -> transfers); }

    private static CompoundTag save(MillenniumArchive ledger) {
        var disk = new CompoundTag();
        ledger.save(disk);
        return disk;
    }

    private MillenniumArchive seeded(MillenniumTech initial) {
        var ledger = archive();
        var disk = save(ledger);
        var raw = disk.getCompound(MillenniumArchive.ROOT);
        raw.putUUID("Owner", owner);
        raw.put("Current", initial.save());
        ledger.load(disk);
        return ledger;
    }

    @Test void finalRevisionRemainsAvailableForCompletionAfterReload() {
        long last = Long.MAX_VALUE - 1;
        var a = seeded(new MillenniumTech(0, 12, 0, "off", last - 2, new MillenniumTech.Jobs(1, 0, 0, 0, 0, 0)));
        assertEquals("accepted", a.apply(owner, "write", "research", "g1", last - 2));
        assertEquals("paused", a.apply(owner, "write", "pause", "g1", last - 1));
        a.load(save(a));
        assertEquals("paused", a.work().state());
        assertEquals("stale", a.apply(owner, "write", "resume", "g1", last - 1));
        assertEquals("denied", a.apply(visitor, "write", "resume", "g1", last));
        assertEquals("invalid", a.apply(owner, "write", "resume", "c1", last));
        assertEquals("accepted", a.apply(owner, "write", "resume", "g1", last));
        assertEquals("invalid", a.apply(owner, "write", "resume", "g1", last));
        assertEquals("invalid", a.apply(owner, "write", "pause", "g1", last));
        assertEquals(last, a.current().revision());
        assertEquals(12L, a.current().points());
        for (int i = 0; i < 59; i++) assertFalse(a.advance(0));
        assertTrue(a.advance(0));
        assertFalse(a.advance(0));
        assertEquals(Long.MAX_VALUE, a.current().revision());
        assertTrue(a.current().has("g1"));
        assertEquals(0L, a.current().points());
        assertEquals("stale", a.apply(owner, "write", "resume", "g1", last));
    }

    @Test void lastAdmissibleOrderCanRetrySupplyAndBlockedStatesWithoutWrapping() {
        long last = Long.MAX_VALUE - 1;
        var a = seeded(new MillenniumTech(0, 12, 0, "off", last, new MillenniumTech.Jobs(1, 0, 0, 0, 0, 0)));
        assertEquals("invalid", a.apply(owner, "write", "research", "g1", last));
        a = seeded(new MillenniumTech(0, 12, 0, "off", last - 1, new MillenniumTech.Jobs(1, 0, 0, 0, 0, 0)));
        assertEquals("accepted", a.apply(owner, "write", "research", "g1", last - 1));
        assertFalse(a.certifiedCreative(6));
        a.hold("offline", 0, "", 0);
        assertEquals("invalid", a.apply(owner, "write", "resume", "g1", last));
        a.online();
        a.hold("material", 0, MillenniumWork.materials(2).keySet().iterator().next(), 1);
        assertEquals("invalid", a.apply(owner, "write", "pause", "g1", last));
        assertEquals("accepted", a.apply(owner, "write", "resume", "g1", last));
        a.hold("blocked", 0, "", 0);
        assertEquals("accepted", a.apply(owner, "write", "resume", "g1", last));
        assertTrue(a.work().running());
        assertEquals(last, a.current().revision());
    }

    @Test void creativeCertificationAtLastRevisionRetainsResumableResearch() {
        long last = Long.MAX_VALUE - 1;
        var a = seeded(new MillenniumTech(0, 12, 0, "off", last - 2, new MillenniumTech.Jobs(1, 0, 0, 0, 0, 0)));
        assertEquals("accepted", a.apply(owner, "write", "research", "g1", last - 2));
        assertTrue(a.certifiedCreative(6));
        a.load(save(a));
        assertEquals("paused", a.work().state());
        assertEquals("accepted", a.apply(owner, "write", "resume", "g1", last));
        assertEquals(6, a.work().grade());
        assertEquals(12L, a.current().points());
        assertFalse(a.current().has("g1"));
    }

    @Test void firstShellWaitsWithoutSpendingAndRetriesOnlyAnAdmittedMaterialOrder() {
        var initial = new MillenniumTech(0, 50, 0, "off", 0, new MillenniumTech.Jobs(1, 0, 0, 0, 0, 0));
        var a = seeded(initial);
        assertEquals("accepted", a.apply(owner, "write", "research", "g1", 0));
        assertEquals(2, a.work().target());
        String material = MillenniumWork.materials(2).keySet().iterator().next();
        a.hold("material", 0, material, 1);
        assertTrue(a.supplyRetryDue(200));
        assertFalse(a.supplyRetryDue(201));
        assertFalse(a.supplyRetryDue(299));
        assertTrue(a.supplyRetryDue(300));
        assertEquals(0, a.work().ticks());
        assertEquals(50, a.current().points());
        a.supplyAvailable();
        assertTrue(a.work().running());
        assertFalse(a.advance(1));
        assertEquals(1, a.work().ticks());
        assertEquals(50, a.current().points());
        a.hold("material", 1, material, 1);
        assertEquals("paused", a.apply(owner, "write", "pause", "g1", a.current().revision()));
        assertFalse(a.supplyRetryDue(1_000));
        a.supplyAvailable();
        assertFalse(a.work().running());
    }

    @Test void creativeCertificationRetainsResearchWithoutGrantingTechOrChargingMaterials() {
        var initial = new MillenniumTech(0, 50, 0, "off", 0, new MillenniumTech.Jobs(1, 0, 0, 0, 0, 0));
        var a = seeded(initial);
        assertFalse(MillenniumCreativeBuild.eligible(false, true, 1, 6));
        assertFalse(MillenniumCreativeBuild.eligible(true, false, 1, 6));
        assertFalse(MillenniumCreativeBuild.eligible(true, true, 3, 3));
        assertFalse(MillenniumCreativeBuild.eligible(true, true, 3, 7));
        assertTrue(MillenniumCreativeBuild.eligible(true, true, 1, 6));
        assertEquals("accepted", a.apply(owner, "write", "research", "g1", 0));
        for(int i = 0; i < 43; i++) assertFalse(a.advance(0));
        long id = a.work().id();
        assertTrue(a.certifiedCreative(6));
        assertFalse(a.certifiedCreative(6));
        assertEquals(6, a.work().grade());
        assertEquals("paused", a.work().state());
        assertEquals(43, a.work().ticks());
        assertEquals(60, a.work().duration());
        assertEquals(id, a.work().id());
        assertEquals(50, a.current().points());
        assertFalse(a.current().has("g1"));
        a.load(save(a));
        assertEquals(43, a.work().ticks());
        assertEquals(id, a.work().id());
        assertEquals(6, a.work().grade());
        assertEquals("accepted", a.apply(owner, "write", "resume", "g1", a.current().revision()));
        for(int i = 43; i < 59; i++) assertFalse(a.advance(0));
        assertTrue(a.advance(0));
        assertTrue(a.current().has("g1"));
        assertEquals(50 - MillenniumTech.node("g1").cost(), a.current().points());
        assertEquals(6, a.work().grade());
    }

    @Test void creativeStructureAloneDoesNotGrantEarlyTechnologyAndCanStillAdmitItNormally() {
        var initial = new MillenniumTech(0, 50, 0, "off", 0, new MillenniumTech.Jobs(1, 0, 0, 0, 0, 0));
        var a = seeded(initial);
        assertTrue(a.certifiedCreative(6));
        assertEquals("locked", a.apply(owner, "write", "research", "g5", a.current().revision()));
        assertEquals("accepted", a.apply(owner, "write", "research", "g1", a.current().revision()));
        assertEquals(30, a.work().duration());
        assertEquals(1, a.work().originGrade());
        var b = archive();
        b.load(save(a));
        assertEquals(a.work(), b.work());
        assertFalse(b.current().has("g1"));
        for (int i = 0; i < 29; i++) assertFalse(b.advance(0));
        assertTrue(b.advance(0));
        assertTrue(b.current().has("g1"));
        assertEquals(6, b.work().grade());
    }

    @Test void paidHighTierBatchSurvivesReloadAndCountsOnlyOnce() {
        var tech = MillenniumTech.before("x").research("x").tune("g");
        var ledger = seeded(tech);
        ledger.begin("chaos");
        for (int i = 0; i < 199; i++) ledger.working();
        var fresh = archive();
        fresh.load(save(ledger));
        assertEquals("chaos", fresh.job());
        assertEquals(1_472, fresh.active().fuel("chaos"));
        assertEquals(tech, fresh.active());
        assertEquals(tech.jobs(), fresh.current().jobs());
        fresh.working();
        fresh.finish(true);
        fresh.finish(true);
        assertEquals(tech.points() + 12, fresh.current().points());
        assertEquals(0, fresh.current().carry());
        assertEquals(tech.count("g") + 1, fresh.current().count("g"));
        assertEquals(tech.count("tx") + 1, fresh.current().count("tx"));
        assertEquals(tech.count("he"), fresh.current().count("he"));
        var reloaded = archive();
        reloaded.load(save(fresh));
        assertEquals(fresh.current(), reloaded.current());
    }

    @Test void oldControllersKeepRunningUntilAnAuthorizedAdminExplicitlyBinds() {
        var a = archive();
        a.load(new CompoundTag());
        a.restoreLegacy("helium");
        for (int i = 0; i < 160; i++) a.working();
        a.finish(false);
        a.begin("deuterium");
        for (int i = 0; i < 41; i++) a.working();
        assertEquals(1, a.current().points());
        assertEquals(1, a.current().carry());
        assertEquals(1, a.current().count("g"));
        assertEquals("unbound", a.access(owner, true, false));
        assertEquals("unbound", a.access(owner, false, true));
        assertEquals("denied", a.apply(owner, "unbound", "bind", "", 0));
        assertEquals("success", a.apply(owner, a.access(owner, true, true), "bind", "", 0));
        assertEquals("denied", a.apply(visitor, "bind", "bind", "", 0));
        var b = archive();
        b.load(save(a));
        assertEquals("write", b.access(owner, true, false));
        assertEquals("read", b.access(owner, false, true));
        assertEquals("read", b.access(visitor, true, true));
        assertEquals(a.current(), b.current());
        assertEquals("deuterium", b.job());
        assertEquals("short", b.apply(owner, "write", "research", "g1", 0));
        assertEquals("locked", b.apply(owner, "write", "research", "x", 0));
    }

    @Test void exactDebitIsLocalAndPaidBatchSurvivesReloadWithItsOriginalRating() {
        var initial = new MillenniumTech(275, 84, 199, "off", 4, new MillenniumTech.Jobs(4, 0, 1, 0, 0, 1));
        var a = seeded(initial);
        var b = seeded(initial);
        a.begin("helium");
        int before = writes;
        assertEquals("denied", a.apply(visitor, "write", "research", "c2", 4));
        assertEquals("denied", a.apply(owner, "read", "research", "c2", 4));
        assertEquals("invalid", a.apply(owner, "write", "research", "unknown", 4));
        assertEquals("invalid", a.apply(owner, "write", "tune", "c", 4));
        assertEquals(before, writes);
        assertEquals("accepted", a.apply(owner, "write", "research", "c2", 4));
        assertEquals(84, a.current().points());
        assertFalse(a.current().has("c2"));
        assertEquals("busy", a.apply(owner, "write", "research", "c2", 5));
        for (int i = 1; i < 30; i++) assertFalse(a.advance(0));
        assertTrue(a.advance(0));
        assertEquals(48, a.current().points());
        assertEquals("stale", a.apply(owner, "write", "research", "c2", 4));
        assertEquals("invalid", a.apply(owner, "write", "research", "c2", 6));
        assertEquals(initial, b.current());
        a.working();
        b.load(save(a));
        assertEquals(49, b.current().points());
        assertEquals(1_024L, b.active().cwu(false));
        assertEquals(8_192L, b.current().cwu(false));
        b.finish(true);
        b.finish(true);
        assertEquals(5, b.current().count("he"));
        assertEquals(2, b.current().count("tx"));
        assertEquals(8_192L, b.active().cwu(false));
        b.begin("unknown");
        b.working();
        b.finish(true);
        assertEquals(0, b.current().carry());
        assertEquals(2, b.current().count("tx"));
    }

    @Test void tuningIsFreeAndLockedUntilNextAdmission() {
        var all = MillenniumTech.before("x").research("x");
        var a = seeded(all);
        a.begin("tritium");
        assertEquals("success", a.apply(owner, "write", "tune", "s", all.revision()));
        a.load(save(a));
        assertEquals(0, a.current().points());
        assertEquals(80, a.active().duration("tritium"));
        assertEquals(64, a.current().duration("tritium"));
        a.finish(false);
        a.begin("tritium");
        assertEquals(64, a.active().duration("tritium"));
    }

    @Test void fullRatingStaysBoundToThePaidBatchAcrossRetuningAndReload() {
        var compute = MillenniumTech.before("x").research("x").tune("c");
        var a = seeded(compute);
        a.begin("helium");
        assertEquals("success", a.apply(owner, "write", "tune", "g", compute.revision()));
        a.load(save(a));
        assertEquals(Long.MAX_VALUE, a.active().cwu(false));
        assertEquals(12_288, a.active().fuel("helium"));
        assertEquals(131_072L, a.current().cwu(false));
        assertEquals(10_240, a.current().fuel("helium"));
        a.finish(true);
        a.begin("helium");
        assertEquals(131_072L, a.active().cwu(false));
        assertEquals(10_240, a.active().fuel("helium"));
    }

    @Test void unknownSchemaAndDamagedFieldsStayReadOnlyAndRoundTripVerbatim() {
        for (String field : List.of("Schema", "Owner", "Current", "Unrecognized", "Job")) {
            var a = seeded(MillenniumTech.before("s3"));
            var disk = save(a);
            disk.getCompound(MillenniumArchive.ROOT).putString(field, "future");
            a.load(disk);
            assertEquals("damaged", a.access(owner, true, true));
            assertEquals("damaged", a.apply(owner, "write", "research", "g1", 0));
            a.begin("oxygen");
            a.working();
            a.finish(true);
            assertEquals(disk, save(a));
        }
    }

    @Test void copiedDropOnlyMovesAnActuallyRemovedControllerOnceAndNeverTransfersItsPaidWork() {
        for (boolean dropFirst : List.of(true, false)) {
            var a = seeded(MillenniumTech.before("c2"));
            a.begin("oxygen");
            a.working();
            var item = new CompoundTag();
            if (dropFirst) {
                a.saveDrop(item);
                var clone = archive();
                clone.loadDrop(item);
                assertEquals(MillenniumTech.empty(), clone.current());
            }
            a.removed(false);
            a.saveDrop(item);
            var duplicate = new CompoundTag();
            a.saveDrop(duplicate);
            assertEquals(item, duplicate);
            assertFalse(item.contains(MillenniumArchive.ROOT));
            transfers = new MillenniumTransfers(transfers.save(new CompoundTag()));
            var b = archive();
            b.loadDrop(item);
            assertEquals(a.current(), b.current());
            assertEquals("write", b.access(owner, true, false));
            assertTrue(b.job().isEmpty());
            var c = archive();
            c.loadDrop(duplicate);
            c.loadDrop(save(a));
            assertEquals(MillenniumTech.empty(), c.current());
        }
    }

    @Test void cancelledForgePlacementReturnsEvenAnEmptyClaimedArchiveToTheOriginalStack() {
        var original = seeded(MillenniumTech.empty());
        var item = new CompoundTag();
        original.saveDrop(item);
        original.removed(false);
        var cancelled = archive();
        assertTrue(cancelled.loadDrop(item));
        assertFalse(archive().loadDrop(item));
        cancelled.removed(true);
        cancelled.placementFinished();
        var placed = archive();
        assertTrue(placed.loadDrop(item));
        placed.placementFinished();
        assertEquals("write", placed.access(owner, true, false));
        assertEquals("read", placed.access(visitor, true, true));
        assertFalse(archive().loadDrop(item));
        placed.removed(true);
        assertFalse(archive().loadDrop(item));
    }

    @Test void finalGradeResearchCanPauseReloadAndSettleWithoutAnotherConstructionOrder() {
        for (String node : List.of("g5", "g6", "c5", "c6", "s5", "s6")) {
            var before = MillenniumTech.before(node).tune("s");
            var ledger = seeded(before);
            assertEquals(6, ledger.work().grade(), node);
            assertEquals("accepted", ledger.apply(owner, "write", "research", node, before.revision()));
            assertEquals(30, ledger.work().duration());
            assertFalse(ledger.work().building());
            for (int i = 0; i < 29; i++) assertFalse(ledger.advance(0));
            assertEquals("paused", ledger.apply(owner, "write", "pause", node, ledger.current().revision()));
            var restored = archive();
            restored.load(save(ledger));
            assertEquals(ledger.work(), restored.work());
            assertEquals(before.points(), restored.current().points());
            assertFalse(restored.advance(0));
            assertEquals("accepted", restored.apply(owner, "write", "resume", node, restored.current().revision()));
            assertTrue(restored.advance(0));
            assertFalse(restored.advance(0));
            assertTrue(restored.current().has(node));
            assertEquals(before.points() - MillenniumTech.node(node).cost(), restored.current().points());
            assertEquals(MillenniumWork.idle(6, "s"), restored.work());
            ledger.load(save(restored));
            assertEquals(restored.current(), ledger.current());
            assertEquals(restored.work(), ledger.work());
        }
    }

    @Test void aNonStructuralOrderCannotClaimShellDeliveriesOnReload() {
        var before = MillenniumTech.before("g5");
        var ledger = seeded(before);
        assertEquals("accepted", ledger.apply(owner, "write", "research", "g5", before.revision()));
        var disk = save(ledger);
        disk.getCompound(MillenniumArchive.ROOT).getCompound("Order").putInt("Cursor", 1);
        var restored = archive();
        restored.load(disk);
        assertEquals("damaged", restored.access(owner, true, true));
        assertEquals(disk, save(restored));
    }

    @Test void requestWireRejectsMalformedUnboundedAndUnknownChoices() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (var request : List.of(new Request(1, 1, 0, "bind", ""), new Request(2, 3, 10, "research", "c2"),
                    new Request(1, 4, 14, "tune", "off"), new Request(8, 20, 2, "tune", "g"),
                    new Request(7, 2, 4, "pause", "g1"), new Request(7, 3, 5, "resume", "x"),
                    new Request(8, 21, 14, "research", "g5"), new Request(8, 22, 15, "pause", "c6"),
                    new Request(8, 23, 16, "resume", "s6"))) {
                buf.clear();
                request.write(buf);
                assertEquals(request, Request.read(buf));
                assertFalse(buf.isReadable());
            }
            for (var request : List.of(new Request(0, 1, 0, "bind", ""), new Request(1, -1, 0, "bind", ""),
                    new Request(1, 1, -1, "tune", "g"), new Request(1, 1, 0, "research", "g9"),
                    new Request(1, 1, 0, "bind", "g"), new Request(1, 1, 0, "tune", "x"))) {
                buf.clear();
                request.write(buf);
                assertNull(Request.read(buf));
            }
            buf.clear();
            new Request(1, 1, 0, "research", "x").write(buf);
            int size = buf.writerIndex();
            for (int i = 0; i < size; i++) {
                buf.setIndex(0, i);
                assertNull(Request.read(buf));
            }
            buf.setIndex(0, size);
            buf.writeByte(0);
            assertNull(Request.read(buf));
            buf.setIndex(0, size);
            buf.setByte(0, 2);
            assertNull(Request.read(buf));
            buf.setIndex(0, size);
            buf.setByte(0, 99);
            assertNull(Request.read(buf));
        } finally { buf.release(); }
    }

    @Test void receiptAndDifferentActiveAndNextPlansRoundTripTogether() {
        var before = MillenniumTech.before("c2");
        var research = new Research(before.research("c2"), before, "write", 32, "success");
        var sample = new Snapshot(12, true, true, "working", 0, true, null, List.of(), 32, 1_024, 0,
                null, null, false, List.of(), false, true, research);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MillenniumTelemetry.write(buf, sample);
            assertEquals(sample, MillenniumTelemetry.read(buf));
            assertFalse(buf.isReadable());
            assertEquals(1_024L, sample.ratedCwu());
        } finally { buf.release(); }
    }

    @Test void fullRatingAndSingleOpticalWithdrawalRoundTripWithoutRounding() {
        var tech = MillenniumTech.before("x").research("x").tune("c");
        var research = new Research(tech, tech, "write", 0, "");
        var sample = new Snapshot(12, true, true, "working", 1, true, null, List.of(),
                Long.MAX_VALUE - 64, Long.MAX_VALUE, 0, null, null, false, List.of(), false, true, research);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MillenniumTelemetry.write(buf, sample);
            var copy = MillenniumTelemetry.read(buf);
            assertEquals(sample, copy);
            assertEquals(Long.MAX_VALUE, copy.ratedCwu());
            assertEquals(64L, copy.capacity() - copy.available());
            assertFalse(buf.isReadable());
        } finally { buf.release(); }
    }
}
