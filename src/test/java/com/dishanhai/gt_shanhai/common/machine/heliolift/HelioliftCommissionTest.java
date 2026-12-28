package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftCommissionTest {
    private static final UUID SAVE = UUID.fromString("304ed0f1-9208-437d-b580-a27d283f0ec7");
    private static final HelioliftSite SITE = new HelioliftSite(WORLD, CENTER, Tier.O, true);
    private static final HelioliftSite AWAY = new HelioliftSite(OTHER, CENTER, Tier.O, true);
    private static final int QUOTA = HelioliftTariff.of(Tier.O).getQuota();

    private static void unavailable(HelioliftLedger ledger, HelioliftSite site) {
        var before = ledger.save();
        assertEquals(0, ledger.localQuota(site));
        assertNull(ledger.commission(site, OWNER));
        assertEquals(before, ledger.save());
    }

    private static CompoundTag entry(CompoundTag registry) {
        return registry.getList("SingleStars", Tag.TAG_COMPOUND).getCompound(0);
    }

    private static void act(HelioliftLedger ledger, Star star, Control action, int value) {
        assertTrue(ledger.control(star, OWNER, star.revision, action, value));
    }

    @Test void publicCatalogSwitchAndPermissionToOperateAreDistinctForUnboundSystems() {
        var ledger = new HelioliftLedger(SAVE);
        assertTrue(ledger.issue("sol", "alpha", "G"));
        var issued = ledger.get("sol");
        for (boolean enabled : new boolean[]{false, true}) {
            ledger.enabled = enabled;
            assertEquals(enabled, HelioliftStarRegistry.snapshot(ledger, issued, 1, null).enabled());
            assertFalse(ledger.online(issued));
        }
        ledger.enabled = false;
        var local = ledger.commission(SITE, OWNER);
        assertNotNull(local);
        assertTrue(ledger.online(local));
        act(ledger, local, Control.UNBIND, 0);
        assertTrue(HelioliftStarRegistry.snapshot(ledger, local, 1, null).enabled());
        assertFalse(ledger.online(local));
    }

    @Test void previewCreatesNothingAndIdentityUsesAllThreeCoordinatesDimensionAndSave(@TempDir Path dir) throws Exception {
        try (var store = HelioliftStore.open(dir)) {
            var ledger = store.ledger;
            assertFalse(ledger.enabled);
            assertFalse(ledger.online((Star) null));
            assertFalse(ledger.online((HelioliftLedger.Station) null));
            assertEquals("", ledger.localSystem(null));
            unavailable(ledger, null);
            for (var tier : Tier.values()) unavailable(ledger, new HelioliftSite(WORLD, CENTER, tier));
            unavailable(ledger, new HelioliftSite(null, CENTER, Tier.O, true));
            unavailable(ledger, new HelioliftSite(ResourceLocation.tryParse("test:" + "a".repeat(252)),
                    CENTER, Tier.O, true));
            unavailable(ledger, new HelioliftSite(WORLD, CENTER.atY(-2048), Tier.O, true));
            var key = ledger.localSystem(SITE);
            assertTrue(HelioliftLedger.key(key));
            assertEquals(key, new HelioliftLedger(ledger.world).localSystem(SITE));
            assertNotEquals(key, new HelioliftLedger(UUID.randomUUID()).localSystem(SITE));
            assertNotEquals(key, ledger.localSystem(AWAY));
            for (var center : List.of(CENTER.above(), CENTER.west(), CENTER.north()))
                assertNotEquals(key, ledger.localSystem(new HelioliftSite(WORLD, center, Tier.O, true)));
            assertEquals(QUOTA, ledger.localQuota(SITE));
            assertNull(ledger.commission(SITE, null));
            assertTrue(ledger.catalog().isEmpty());
            assertTrue(ledger.bound().isEmpty());
            assertEquals(0, store.sequence());
            assertFalse(store.isDirty());
        }
        try (var files = Files.list(dir)) { assertEquals(0, files.count()); }
    }

    @Test void oneDurableChangeEnablesOnlyTheNewStationAndRejectsDetachedReferences(@TempDir Path dir) throws Exception {
        SharedConstants.tryDetectVersion();
        CompoundTag saved;
        HelioliftLedger.Station original;
        try (var store = HelioliftStore.open(dir)) {
            var ledger = store.ledger;
            store.begin();
            var old = bind(ledger, Tier.O);
            ledger.enabled = false;
            var legacy = ledger.get("sol");
            assertFalse(ledger.online(legacy));
            assertFalse(store.authorizes(old));
            assertFalse(ledger.control(legacy, OWNER, legacy.revision, Control.CAP, 2));
            unavailable(ledger, SITE);
            var star = ledger.commission(AWAY, OWNER);
            assertNotNull(star);
            original = star.station;
            assertSame(star, ledger.get(ledger.localSystem(AWAY)));
            assertSame(star, ledger.project(original.id));
            assertEquals(1, star.revision);
            assertEquals(1, original.generation);
            assertTrue(ledger.online(star));
            assertTrue(store.authorizes(original));
            assertTrue(HelioliftStarRegistry.snapshot(ledger, star, 1, null).enabled());
            assertFalse(HelioliftStarRegistry.snapshot(ledger, legacy, 1, null).enabled());
            assertFalse(ledger.control(star, UUID.randomUUID(), star.revision, Control.CAP, 2));
            act(ledger, star, Control.UPGRADE, 6);
            fund(original.account);
            store.changed();
            assertTrue(HelioliftWork.advance(store, original, store.sequence() + 1, original.site.all, null) > 0);
            saved = store.save(new CompoundTag());
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(dir)) {
            var ledger = store.ledger;
            assertEquals(saved, store.save(new CompoundTag()));
            assertFalse(ledger.enabled);
            var station = ledger.project(original.id).station;
            assertFalse(store.authorizes(original));
            assertTrue(store.authorizes(station));
            var old = ledger.get("sol");
            assertFalse(ledger.online(old));
            ledger.enabled = true;
            assertTrue(ledger.online(old));
            assertTrue(store.authorizes(station));
            ledger.enabled = false;
            assertTrue(store.authorizes(station));
        }
    }

    @Test void operatorInspectionDoesNotGrantOwnershipAndStaleActionsCannotChangeTheNewProject() {
        var ledger = new HelioliftLedger(SAVE);
        var legacy = bind(ledger, Tier.O);
        ledger.enabled = false;
        var old = ledger.get("sol");
        var current = ledger.commission(AWAY, OWNER);
        assertNotNull(current);
        var visitor = UUID.randomUUID();
        for (var pos : List.of(AWAY.controller, AWAY.anchor)) {
            assertSame(current, HelioliftStatusService.match(ledger, OTHER, pos, OWNER, false));
            assertNull(HelioliftStatusService.match(ledger, OTHER, pos, visitor, false));
            assertSame(current, HelioliftStatusService.match(ledger, OTHER, pos, visitor, true));
            assertSame(old, HelioliftStatusService.match(ledger, WORLD, pos, OWNER, false));
        }
        var before = ledger.save();
        assertFalse(HelioliftPlanService.apply(ledger, current, visitor, current.revision, Action.EXPORT_ON, -1, null));
        assertFalse(HelioliftPlanService.apply(ledger, current, OWNER, current.revision, Action.COMMISSION, -1, null));
        assertFalse(HelioliftPlanService.apply(ledger, old, OWNER, old.revision, Action.EXPORT_ON, -1, null));
        assertFalse(ledger.control(current, visitor, current.revision, Control.UNBIND, 0));
        assertEquals(before, ledger.save());
        long prior = current.revision;
        assertTrue(HelioliftPlanService.apply(ledger, current, OWNER, prior, Action.EXPORT_ON, -1, null));
        assertTrue(current.station.export);
        assertFalse(legacy.export);
        assertFalse(HelioliftPlanService.apply(ledger, current, OWNER, prior, Action.EXPORT_OFF, -1, null));
        var original = current.station;
        act(ledger, current, Control.UNBIND, 0);
        assertSame(current, ledger.commission(AWAY, visitor));
        assertFalse(ledger.online(original));
        assertFalse(HelioliftPlanService.apply(ledger, current, OWNER, current.revision, Action.EXPORT_ON, -1, null));
        assertFalse(HelioliftPlanService.apply(ledger, current, visitor, prior, Action.EXPORT_ON, -1, null));
        assertFalse(current.station.export);
        assertTrue(HelioliftPlanService.apply(ledger, current, visitor, current.revision, Action.EXPORT_ON, -1, null));
        assertTrue(current.station.export);
    }

    @Test void cachedCouplersAndPhysicalHatchesRespectOnlyTheirOwnStationSwitch(@TempDir Path dir) throws Exception {
        SharedConstants.tryDetectVersion();
        try (var store = HelioliftStore.open(dir)) {
            var ledger = store.ledger;
            store.begin();
            var old = bind(ledger, Tier.O);
            act(ledger, ledger.get("sol"), Control.UPGRADE, 1);
            var legacy = new HelioliftPorts.Connection(store, old, 10);
            ledger.enabled = false;
            var local = ledger.commission(AWAY, OWNER);
            assertNotNull(local);
            act(ledger, local, Control.UPGRADE, 6);
            var pipe = new HelioliftPorts.Connection(store, local.station, 10);
            store.changed();
            var before = store.save(new CompoundTag());
            for (boolean simulation : List.of(true, false))
                assertEquals(0, legacy.supply(LiftSupply.EU, 5, simulation));
            HelioliftHatches.classic(store, old, (op, id, fluid, limit) -> fail("disabled legacy station"));
            assertEquals(0, HelioliftWork.advance(store, old, store.sequence() + 1, old.site.all, null));
            assertEquals(before, store.save(new CompoundTag()));
            assertEquals(7, pipe.supply(LiftSupply.EU, 7, true));
            assertEquals(before, store.save(new CompoundTag()));
            assertEquals(7, pipe.supply(LiftSupply.EU, 7, false));
            HelioliftHatches.classic(store, local.station, (op, id, fluid, limit) ->
                    id.equals(LiftSupply.EU.getId()) ? Math.min(11, limit) : 0);
            assertEquals(18, local.station.account.balance(LiftSupply.EU));
            assertEquals(0, old.account.balance(LiftSupply.EU));
            ledger.enabled = true;
            assertEquals(5, legacy.supply(LiftSupply.EU, 5, false));
            assertEquals(3, pipe.supply(LiftSupply.EU, 3, false));
            ledger.enabled = false;
            assertEquals(0, legacy.supply(LiftSupply.EU, 5, false));
            assertEquals(5, old.account.balance(LiftSupply.EU));
            act(ledger, local, Control.PAUSE, 0);
            act(ledger, local, Control.RELINK, 0);
            assertEquals(0, pipe.supply(LiftSupply.EU, 1, false));
            assertEquals(21, local.station.account.balance(LiftSupply.EU));
            assertTrue(store.healthy());
            store.changed();
            store.checkpoint();
            store.seal();
        }
        try (var restored = HelioliftStore.open(dir)) {
            var ledger = restored.ledger;
            var local = ledger.get(ledger.localSystem(AWAY));
            assertTrue(ledger.online(local));
            assertFalse(ledger.online(ledger.get("sol")));
            assertEquals(21, local.station.account.balance(LiftSupply.EU));
            assertEquals(5, ledger.get("sol").station.account.balance(LiftSupply.EU));
        }
    }

    @Test void reopeningTheSameSiteKeepsQuotaAndExternalReservationEvenAfterChangingOwner() {
        var ledger = new HelioliftLedger(SAVE);
        var star = ledger.commission(SITE, OWNER);
        assertNotNull(star);
        var first = star.station;
        unavailable(ledger, SITE);
        unavailable(ledger, new HelioliftSite(WORLD, CENTER.east(), Tier.O, true));
        install(first, 6);
        act(ledger, star, Control.CAP, 1);
        act(ledger, star, Control.RUN, 0);
        var a = first.account;
        fund(a);
        assertTrue(a.tick(a.getLastStep() + 1, SITE.all, 0, ignored -> false) > 0);
        act(ledger, star, Control.PAUSE, 0);
        act(ledger, star, Control.RETIRE, 0);
        for (var material : LiftSupply.values()) if (a.balance(material) > 0) a.refund(material, a.balance(material));
        act(ledger, star, Control.UNBIND, 0);
        assertEquals(1, star.lost());
        assertFalse(ledger.online(first));
        assertEquals(QUOTA - 1, ledger.localQuota(SITE));
        ledger.enabled = true;
        assertFalse(ledger.bind(star, star.revision, AWAY, OWNER));
        assertFalse(ledger.bind(star, star.revision, new HelioliftSite(WORLD, CENTER, Tier.O), OWNER));
        assertTrue(ledger.external(star.system, star.revision, "dyson", false));
        var restored = HelioliftLedger.load(ledger.save());
        unavailable(restored, SITE);
        assertTrue(restored.external(star.system, star.revision, "dyson", true));
        var nextOwner = UUID.randomUUID();
        var next = restored.commission(new HelioliftSite(WORLD, CENTER, Tier.O, true), nextOwner);
        assertNotNull(next);
        assertEquals(star.system, next.system);
        assertEquals(star.uid, next.uid);
        assertEquals(QUOTA - 1, next.station.account.getGrant());
        assertEquals(nextOwner, next.station.owner);
        assertNotEquals(first.id, next.station.id);
        assertTrue(next.station.generation > star.revision);
        assertFalse(restored.control(next, OWNER, next.revision, Control.UNBIND, 0));
        assertEquals(1, restored.catalog().size());
        assertEquals(restored.save(), HelioliftLedger.load(restored.save()).save());
    }

    @Test void issuedNamesAndIdentifiersAreNeverAdoptedAndManualSourcesCanStillBindToANewHost() {
        var template = new HelioliftLedger(SAVE).commission(SITE, OWNER);
        assertNotNull(template);
        for (var system : List.of("manual", template.system)) {
            var ledger = new HelioliftLedger(SAVE);
            assertTrue(ledger.issue(system, template.uid, "O"));
            unavailable(ledger, SITE);
            assertFalse(entry(ledger.save()).contains("Local"));
        }
        var ledger = new HelioliftLedger(SAVE);
        assertTrue(ledger.issue(template.system, "original", "G"));
        unavailable(ledger, SITE);
        var original = ledger.get(template.system);
        assertFalse(ledger.available(original, 0, new HelioliftSite(WORLD, CENTER, Tier.STANDARD)));
        assertTrue(ledger.available(original, 0, SITE));
        assertTrue(ledger.bind(original, 0, SITE, OWNER));
        assertEquals(HelioliftTariff.of(Tier.STANDARD).getQuota(), original.free());
        assertTrue(ledger.online(original));
        assertFalse(ledger.enabled);
        assertFalse(entry(ledger.save()).contains("Local"));
    }

    @Test void fullCatalogAllowsReuseButFullProjectListLeavesNoEmptyIssuance() {
        var ledger = new HelioliftLedger(SAVE);
        var local = ledger.commission(SITE, OWNER);
        assertNotNull(local);
        act(ledger, local, Control.UNBIND, 0);
        for (int i = 1; i < HelioliftLedger.MAX_STARS; i++) assertTrue(ledger.issue("s" + i, "u" + i, "F"));
        unavailable(ledger, AWAY);
        assertSame(local, ledger.commission(SITE, OWNER));
        var full = new HelioliftLedger(SAVE);
        full.enabled = true;
        for (int i = 0; i < HelioliftLedger.MAX_STATIONS; i++) {
            assertTrue(full.issue("s" + i, "u" + i, "F"));
            var sector = ResourceLocation.tryParse("test:sector_" + i);
            assertTrue(full.bind(full.get("s" + i), 0, new HelioliftSite(sector, CENTER, Tier.STANDARD), OWNER));
        }
        unavailable(full, SITE);
        assertNull(full.get(full.localSystem(SITE)));
    }

    @Test void corruptedLocalOriginsRelocatedHostsAndExhaustedArchivesCannotCreateNewEntitlements() {
        var ledger = new HelioliftLedger(SAVE);
        var star = ledger.commission(SITE, OWNER);
        assertNotNull(star);
        List<Consumer<CompoundTag>> corrupt = List.of(
                t -> t.putString("System", "other"),
                t -> t.putString("Star", "other"),
                t -> t.getCompound("Local").putLong("Center", CENTER.east().asLong()),
                t -> t.getCompound("Local").putString("Dimension", OTHER.toString()),
                t -> t.getCompound("Station").putString("Dimension", OTHER.toString()),
                t -> t.getCompound("Station").remove("Unified"),
                t -> t.remove("Station"));
        for (var change : corrupt) {
            var copy = ledger.save();
            change.accept(entry(copy));
            assertThrows(IllegalArgumentException.class, () -> HelioliftLedger.load(copy));
        }
        act(ledger, star, Control.UNBIND, 0);
        var exhausted = ledger.save();
        var totals = new HelioliftIndustrialTotals();
        totals.completed.put("refractory_metals", (long) QUOTA);
        totals.done = QUOTA;
        totals.pay(QUOTA * HelioliftTariff.DURATION, true);
        totals.packs = QUOTA / HelioliftTariff.PACK;
        entry(exhausted).put("IndustrialHistory", totals.save());
        unavailable(HelioliftLedger.load(exhausted), SITE);
        entry(exhausted).getCompound("IndustrialHistory").remove("UnifiedPaid");
        assertThrows(IllegalArgumentException.class, () -> HelioliftLedger.load(exhausted));
    }
}
