package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigInteger;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftUnifiedLedgerTest {
    private static final HelioliftSite LARGE = new HelioliftSite(WORLD, CENTER, Tier.O, true);

    private static HelioliftLedger unified(String spectrum) {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        ledger.enabled = true;
        assertTrue(ledger.issue("sol", "alpha", spectrum));
        assertTrue(ledger.bind(ledger.get("sol"), 0, LARGE, OWNER));
        return ledger;
    }

    private static CompoundTag starTag(CompoundTag registry) {
        return registry.getList("SingleStars", Tag.TAG_COMPOUND).getCompound(0);
    }

    private static HelioliftLedger reload(HelioliftLedger ledger) {
        var data = ledger.save();
        var result = HelioliftLedger.load(data.copy());
        assertEquals(data, result.save());
        return result;
    }

    private static void reject(CompoundTag saved, Consumer<CompoundTag> change) {
        var copy = saved.copy();
        change.accept(starTag(copy));
        assertThrows(IllegalArgumentException.class, () -> HelioliftLedger.load(copy));
    }

    private static void control(HelioliftLedger ledger, Control action, int value) {
        var star = ledger.get("sol");
        long revision = star.revision;
        assertTrue(ledger.control(star, OWNER, revision, action, value), action.name());
        assertFalse(ledger.control(star, OWNER, revision, action, value));
        assertEquals(revision + 1, star.revision);
    }

    private static HelioliftStatus.Detail detail(Star star) {
        return HelioliftObservationTest.status(star, new HelioliftObservation().read(1, star.station.site.all), 1).detail();
    }

    @Test void sealedCheckpointKeepsMixedEmptyProjectsAndAnUnfinishedLargeBill(@TempDir Path directory) throws Exception {
        CompoundTag checkpoint;
        try (var store = HelioliftStore.open(directory)) {
            store.begin();
            var ledger = store.ledger;
            bind(ledger, Tier.AB);
            var star = ledger.get("sol");
            control(ledger, Control.UNBIND, 0);
            assertTrue(ledger.bind(star, star.revision, LARGE, OWNER));
            control(ledger, Control.UNBIND, 0);
            assertTrue(ledger.bind(star, star.revision, LARGE, OWNER));
            control(ledger, Control.UPGRADE, 6);
            store.changed();
            var s = star.station;
            fund(s.account);
            assertTrue(HelioliftWork.advance(store, s, store.sequence() + 1, s.site.all, null) > 0);
            checkpoint = store.save(new CompoundTag());
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(directory)) {
            assertEquals(checkpoint, store.save(new CompoundTag()));
            var star = store.ledger.get("sol");
            var s = star.station;
            assertTrue(s.site.unified);
            assertEquals(172_800, s.account.getGrant());
            assertEquals(2, HelioliftStarRegistry.snapshot(store.ledger, star, store.sequence(), null).history().closedProjects());
            assertEquals(0, HelioliftWork.advance(store, s, s.account.getLastStep(), s.site.all, null));
            assertEquals(checkpoint, store.save(new CompoundTag()));
        }
    }

    @ParameterizedTest @ValueSource(strings = {"F", "G", "K", "M", "A", "B", "O"})
    void allSpectraKeepTheirIssuanceButUseTheLargeShellForBillsAndStatus(String spectrum) {
        var ledger = unified(spectrum);
        var star = ledger.get("sol");
        var station = star.station;
        var physical = HelioliftTariff.of(Tier.O);
        int issued = switch (spectrum) {
            case "O" -> 691_200;
            case "A", "B" -> 172_800;
            default -> 43_200;
        };
        assertEquals(issued, star.price.getQuota());
        assertEquals(issued, station.account.getGrant());
        assertSame(physical, station.account.getPrice());
        assertSame(physical, station.industry.price);
        assertFalse(ledger.bind(star, 0, LARGE, OWNER));
        assertFalse(ledger.control(star, OWNER, star.revision, Control.CAP, 97));
        control(ledger, Control.CAP, 95);
        for (int target : new int[]{1, 5, 7, 8, 24, 48, 96})
            assertFalse(ledger.control(star, OWNER, star.revision, Control.UPGRADE, target));
        control(ledger, Control.UPGRADE, 6);
        var view = detail(star);
        assertEquals(Tier.O, view.binding().tier());
        assertEquals(spectrum, view.binding().spectrum());
        assertEquals(issued, view.totals().issued());
        assertEquals(issued, view.totals().free());
        assertEquals(96, view.jobs().size());
        assertEquals(95, view.calibration().cap());
        assertEquals(6, view.calibration().nextLimit());
        assertEquals(physical.powerBill(6), view.calibration().quote().targetDueEU());
        var saved = starTag(ledger.save()).getCompound("Station");
        assertTrue(saved.getBoolean("Unified"));
        assertEquals(physical.getFingerprint(), saved.getString("Layout"));
        assertEquals(LARGE.anchor.asLong(), saved.getLong("Anchor"));
        var loaded = reload(ledger).get("sol");
        assertTrue(loaded.station.site.unified);
        assertEquals(view.calibration(), detail(loaded).calibration());
    }

    private static void advance(HelioliftLedger.Station s, int ticks) {
        var a = s.account;
        assertNotEquals(HelioliftAccount.Mode.PAUSED, a.getMode());
        fund(a);
        for (int i = 0; i < ticks && a.getMode() != HelioliftAccount.Mode.PAUSED; i++)
            assertTrue(a.tick(a.getLastStep() + 1, s.site.all, 352, n -> true) > 0);
    }

    private static void build(HelioliftLedger ledger, int target) {
        var star = ledger.get("sol");
        var s = star.station;
        assertEquals(target, s.nextLimit());
        control(ledger, Control.UPGRADE, target);
        while (s.account.getMode() == HelioliftAccount.Mode.UPGRADE) advance(s, 20);
        assertEquals(target, s.account.getUnlocked());
        assertEquals(s.account.getPrice().powerBill(target), s.account.getPaidConstruction());
    }

    private static void refund(HelioliftAccount a) {
        for (var k : LiftSupply.values()) if (a.balance(k) > 0) a.refund(k, a.balance(k));
        assertTrue(a.empty());
    }

    @Test void pausedPartialNodeOnlyResumesTheSameBillAndLegacyOStillAllowsOneSlot() {
        var ledger = unified("G");
        control(ledger, Control.UPGRADE, 6);
        var account = ledger.get("sol").station.account;
        while (account.getUnlocked() == 0) advance(ledger.get("sol").station, 20);
        control(ledger, Control.PAUSE, 0);
        ledger = reload(ledger);
        var star = ledger.get("sol");
        long paid = star.station.account.getPaidConstruction();
        assertEquals(account.getPaidConstruction(), paid);
        assertTrue(paid > 0);
        assertFalse(ledger.control(star, OWNER, star.revision, Control.UPGRADE, 8));
        assertEquals(paid, star.station.account.getPaidConstruction());
        build(ledger, 6);
        assertEquals(8, detail(star).calibration().nextLimit());
        assertFalse(ledger.control(star, OWNER, star.revision, Control.UPGRADE, 7));
        var old = new HelioliftLedger(UUID.randomUUID());
        var legacy = bind(old, Tier.O);
        assertFalse(starTag(old.save()).getCompound("Station").contains("Unified"));
        control(old, Control.UPGRADE, 1);
        assertEquals(8, detail(reload(old).get("sol")).calibration().nextLimit());
        control(old, Control.PAUSE, 0);
        control(old, Control.UNBIND, 0);
        assertTrue(old.bind(old.get("sol"), old.get("sol").revision, LARGE, OWNER));
        assertNotEquals(legacy.id, old.get("sol").station.id);
        control(old, Control.UNBIND, 0);
        assertFalse(starTag(old.save()).contains("UnifiedHistory"));
        assertEquals(2, reload(old).get("sol").history.getClosed());
    }

    @Test void movingAStandardStarToTheLargeShellKeepsCostsRetiredWorkAndAuthorizationSeparate() {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        var old = bind(ledger, Tier.STANDARD);
        install(old, 1);
        control(ledger, Control.RUN, 0);
        advance(old, 1);
        control(ledger, Control.PAUSE, 0);
        control(ledger, Control.RETIRE, 0);
        refund(old.account);
        control(ledger, Control.UNBIND, 0);
        var original = starTag(ledger.save());
        assertFalse(original.contains("UnifiedHistory"));
        ledger = reload(ledger);
        var star = ledger.get("sol");
        assertFalse(ledger.bind(star, star.revision, new HelioliftSite(WORLD, CENTER, Tier.O), OWNER));
        assertTrue(ledger.bind(star, star.revision, LARGE, OWNER));
        var s = star.station;
        assertEquals(43_199, s.account.getGrant());
        assertEquals(0, s.account.getCredit());
        for (int target : new int[]{6, 8, 24, 48, 96}) build(ledger, target);
        control(ledger, Control.RUN, 0);
        advance(s, 1);
        assertEquals(96, s.account.getActive());
        assertEquals(96, detail(star).totals().active());
        control(ledger, Control.DRAIN, 0);
        while (s.account.getActive() > 0) advance(s, 20);
        for (var product : LiftProduct.values()) s.account.deliver(product, s.account.pending(product));
        refund(s.account);
        control(ledger, Control.UNBIND, 0);
        var mixed = starTag(ledger.save());
        for (var key : List.of("History", "Completed", "Discarded", "VoidCredit"))
            assertEquals(original.get(key), mixed.get(key));
        assertEquals(98, mixed.getCompound("UnifiedHistory").getCompound("History").getLongArray("Builds").length);
        ledger = reload(ledger);
        star = ledger.get("sol");
        var view = HelioliftStarRegistry.snapshot(ledger, star, 1, null);
        assertEquals(96, view.completed());
        assertEquals(1, view.lost());
        assertEquals(43_103, view.free());
        assertEquals(2, view.history().closedProjects());
        assertEquals(83, view.history().voidCredits());
        assertEquals(96 * 240 + 1, view.history().paidTicks());
        assertEquals(1, view.history().retiredTicks());
        assertEquals(352 * 240, view.history().computation());
        assertEquals(BigInteger.valueOf(old.account.getPaidConstruction() + s.account.getPaidConstruction()),
                view.history().constructionEu());
        for (var key : LiftSupply.values()) assertEquals(BigInteger.valueOf(old.account.spent(key) + s.account.spent(key)),
                view.history().spent().get(key));
        // Both per-shell histories can be valid in isolation while exceeding the shared issuance by one.
        var exhausted = ledger.save();
        var extra = starTag(exhausted).getCompound("UnifiedHistory");
        extra.put("IndustrialHistory", separationReceipts(view.free()));
        var depleted = HelioliftLedger.load(exhausted);
        var full = depleted.get("sol");
        assertEquals(0, full.free());
        assertFalse(depleted.bind(full, full.revision, LARGE, OWNER));
        reject(exhausted, t -> t.getCompound("UnifiedHistory").put("IndustrialHistory", separationReceipts(view.free() + 1)));
        assertTrue(ledger.bind(star, star.revision, old.site, OWNER));
        assertEquals(view.free(), star.station.account.getGrant());
        assertEquals(6, detail(reload(ledger).get("sol")).jobs().size());
    }

    @Test void lowerSpectrumCanSaveAndRetireLargeOnlyIndustrialWorkWithoutResettingQuota() {
        var ledger = unified("M");
        for (int target : new int[]{6, 8, 24, 48, 96}) build(ledger, target);
        var star = ledger.get("sol");
        var s = star.station;
        refund(s.account);
        var locked = new Plan("Ring", List.of(new Order("cosmic_torrent", List.of(new Group(12, 255)),
                Policy.BATCHES, 0, 2)));
        var legacy = new HelioliftIndustry(s.account.getPrice());
        legacy.savePlan(0, locked);
        var validUnderLegacyRules = legacy.save(s.account);
        reject(ledger.save(), t -> t.getCompound("Station").put("Industry", validUnderLegacyRules));
        assertFalse(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SAVE, 0, locked));
        var group = HelioliftProgram.groups(Tier.O, 96, 1).stream().filter(g -> g.layer() == 12).toList();
        var plan = new Plan("Upper layer", List.of(new Order("refractory_metals", group, Policy.BATCHES, 0, 16)));
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SAVE, 0, plan));
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SELECT, 0, null));
        control(ledger, Control.EXPORT, 1);
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, RUN, -1, null));
        var link = new HelioliftIndustrialFixture.FakeLink();
        for (int i = 0; i < 121; i++) s.industry.tick(s, s.site.all, link, link);
        assertEquals(8, s.industry.active());
        assertEquals(8, star.done());
        assertEquals(HelioliftEnergy.UNIFIED_PER_SLOT.multiply(BigInteger.valueOf(8L * 121)), link.spent);
        reject(ledger.save(), t -> t.getCompound("Station").getCompound("Industry").getCompound("Costs")
                .remove("UnifiedPaid"));
        var line = HelioliftProductionCommands.industrialDetails(star).getFirst();
        assertEquals(96, assertInstanceOf(TranslatableContents.class, line.getContents()).getArgs()[3]);
        ledger = reload(ledger);
        star = ledger.get("sol");
        assertEquals(43_184, star.free());
        assertFalse(ledger.control(star, OWNER, star.revision, Control.UNBIND, 0));
        control(ledger, Control.PAUSE, 0);
        control(ledger, Control.RETIRE, 0);
        control(ledger, Control.UNBIND, 0);
        var saved = ledger.save();
        var tag = starTag(saved);
        assertFalse(tag.contains("IndustrialHistory"));
        assertEquals(8, tag.getCompound("UnifiedHistory").getCompound("IndustrialHistory").getInt("Lost"));
        reject(saved, t -> t.getCompound("UnifiedHistory").getCompound("IndustrialHistory").putInt("Packs", 0));
        reject(saved, t -> t.getCompound("UnifiedHistory").getCompound("IndustrialHistory").remove("UnifiedPaid"));
        ledger = reload(ledger);
        star = ledger.get("sol");
        assertEquals(8, star.done());
        assertEquals(8, star.lost());
        assertTrue(ledger.bind(star, star.revision, LARGE, OWNER));
        assertEquals(43_184, star.station.account.getGrant());
        assertEquals(43_184, detail(star).totals().free());
        assertEquals(0, star.station.industry.credit());
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void legacyArchivesRejectSpecialtyIdsEvenWhenBeamCountsAndSamplesMatch(Tier tier) {
        var f = new HelioliftIndustrialFixture(tier);
        f.start(new Plan("Legacy", List.of(new Order("foundry_metals", List.of(new Group(1, 1)),
                Policy.BATCHES, 0, 2))));
        for (int tick = 0; tick < 241; tick++) f.tick(f.s.site.all);
        control(f.ledger, Control.PAUSE, 0);
        control(f.ledger, Control.RETIRE, 0);
        control(f.ledger, Control.UNBIND, 0);
        var saved = reload(f.ledger).save();
        var history = starTag(saved).getCompound("IndustrialHistory");
        assertEquals(241, history.getLong("Paid"));
        assertFalse(history.contains("UnifiedPaid"));
        for (var key : List.of("Finished", "Retired")) {
            assertEquals(1, history.getCompound(key).getLong("foundry_metals"));
            reject(saved, t -> {
                var receipts = t.getCompound("IndustrialHistory").getCompound(key);
                receipts.remove("foundry_metals");
                receipts.putLong("ion_sort_a", 1);
            });
        }
    }

    @Test void unstartedUnifiedPlanLeavesNoIndustrialHistory() {
        var f = new HelioliftIndustrialFixture(Tier.O, true);
        f.start(new Plan("Blocked", List.of(new Order("foundry_metals", List.of(new Group(1, 1)),
                Policy.BATCHES, 0, 1))));
        f.tick(0);
        control(f.ledger, Control.PAUSE, 0);
        control(f.ledger, Control.UNBIND, 0);
        assertFalse(starTag(reload(f.ledger).save()).contains("IndustrialHistory"));
    }

    @Test void oStarCombinesOldAndNewIndustrialRatesOnlyAfterUnbinding() {
        var f = new HelioliftIndustrialFixture(Tier.O);
        var plan = new Plan("One", List.of(new Order("refractory_metals", List.of(new Group(1, 1)),
                Policy.BATCHES, 0, 1)));
        f.start(plan);
        f.tick(f.s.site.all);
        assertEquals(HelioliftProgram.power(Tier.O), f.link.spent);
        reject(f.ledger.save(), t -> t.getCompound("Station").getCompound("Industry").getCompound("Costs")
                .putLong("UnifiedPaid", 1));
        control(f.ledger, Control.PAUSE, 0);
        control(f.ledger, Control.RETIRE, 0);
        control(f.ledger, Control.UNBIND, 0);
        var ledger = reload(f.ledger);
        var star = ledger.get("sol");
        assertTrue(ledger.bind(star, star.revision, LARGE, OWNER));
        build(ledger, 6);
        var station = star.station;
        refund(station.account);
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SAVE, 0, plan));
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SELECT, 0, null));
        control(ledger, Control.EXPORT, 1);
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, RUN, -1, null));
        var link = new HelioliftIndustrialFixture.FakeLink();
        station.industry.tick(station, station.site.all, link, link);
        assertEquals(HelioliftEnergy.UNIFIED_PER_SLOT, link.spent);
        for (int tick = 1; tick < 120; tick++) station.industry.tick(station, station.site.all, link, link);
        var child = new Plan("Child", List.of(new Order("ion_sort_a", List.of(new Group(1, 1)),
                Policy.BATCHES, 0, 1)));
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, SAVE, 0, child));
        assertTrue(HelioliftPlanService.apply(ledger, star, OWNER, star.revision, RUN, -1, null));
        station.industry.tick(station, station.site.all, link, link);
        control(ledger, Control.PAUSE, 0);
        control(ledger, Control.RETIRE, 0);
        control(ledger, Control.UNBIND, 0);
        var mixed = starTag(ledger.save());
        assertFalse(mixed.contains("UnifiedHistory"));
        assertEquals(122, mixed.getCompound("IndustrialHistory").getLong("Paid"));
        assertEquals(121, mixed.getCompound("IndustrialHistory").getLong("UnifiedPaid"));
        assertEquals(121, mixed.getCompound("IndustrialHistory").getLong("ExtraWork"));
        var restored = reload(ledger).get("sol");
        assertEquals(1L, restored.industrialHistory.abandoned.get("ion_sort_a"));
        assertEquals(2, restored.lost());
        assertEquals(f.link.spent.add(link.spent), restored.industrialHistory.energy(restored.price));
    }

    @Test void rejectWrongTariffHiddenUpgradeAndExtraGrantInsteadOfNormalizingThem() {
        var ledger = unified("G");
        var saved = ledger.save();
        reject(saved, t -> t.getCompound("Station").remove("Unified"));
        reject(saved, t -> t.getCompound("Station").putInt("Unified", 1));
        reject(saved, t -> t.getCompound("Station").putString("Layout", ledger.get("sol").price.getFingerprint()));
        reject(saved, t -> t.getCompound("Station").putLong("Anchor", 0));
        reject(saved, t -> t.getCompound("Station").getCompound("Account").getLongArray("Control")[0]++);
        reject(saved, t -> t.getCompound("Station").getCompound("Account").getLongArray("Control")[1] = 8);
        reject(saved, t -> t.putInt("Issued", 691_200));
        reject(saved, t -> t.putBoolean("Unified", true));
    }

    @Test void statusRejectsThePhysicalShellQuotaAndLegacyEightSlotLimitForAnMStar() {
        var view = detail(unified("M").get("sol"));
        var inflated = new HelioliftStatus.Totals(691_200, 691_200, 0, 0, 0, 0, 0, 0, 0, 0);
        var skipped = new HelioliftStatus.Calibration(96, 8, 12, false, 0, 0, 8, 96, 0, null);
        var query = new HelioliftStatus.Query(1, 1, LARGE.anchor);
        for (boolean wrongQuota : List.of(true, false)) {
            var invalid = new HelioliftStatus.Detail(view.serverSession(), view.frame(), view.sampledAt(),
                    view.binding(), true, view.mode(), view.export(), view.refund(), view.controlReason(),
                    wrongQuota ? inflated : view.totals(), wrongQuota ? view.calibration() : skipped,
                    view.jobs(), view.sample(), view.supply(), view.products(), view.ports(), view.receipt());
            assertThrows(IllegalArgumentException.class, () -> new HelioliftStatus(query, HelioliftStatus.View.FRESH, invalid));
        }
    }

    @Test void zeroYieldProjectsStillCountAndNeitherArchiveCanHideExcessClosures() {
        var ledger = unified("G");
        control(ledger, Control.UNBIND, 0);
        ledger = reload(ledger);
        var star = ledger.get("sol");
        assertEquals(1, HelioliftStarRegistry.snapshot(ledger, star, 0, null).history().closedProjects());
        assertTrue(ledger.bind(star, star.revision, new HelioliftSite(WORLD, CENTER, Tier.STANDARD), OWNER));
        control(ledger, Control.UNBIND, 0);
        var saved = reload(ledger).save();
        reject(saved, t -> { t.putLong("Revision", 3); t.putLong("LastGeneration", 1); });
        reject(saved, t -> t.getCompound("UnifiedHistory").putLong("VoidCredit", 1));
        reject(saved, t -> t.getCompound("UnifiedHistory").put("History", t.getCompound("History").copy()));
        reject(saved, t -> t.getCompound("UnifiedHistory").putInt("Unknown", 1));
        reject(saved, t -> t.getCompound("UnifiedHistory").putInt("Discarded", Integer.MAX_VALUE));
    }

    private static CompoundTag separationReceipts(int done) {
        var totals = new HelioliftIndustrialTotals();
        totals.completed.put("refractory_metals", (long) done);
        totals.done = done;
        totals.pay(done * 240, true);
        totals.packs = (done + 59) / 60;
        totals.check(HelioliftTariff.of(Tier.O), 1, Map.of(), true);
        return totals.save();
    }
}
