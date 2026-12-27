package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialFixture.FakeLink;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftIndustrialRecoveryTest {
    @TempDir Path root;

    @BeforeAll static void version() { SharedConstants.tryDetectVersion(); }

    private static Plan plan(Tier tier, String id, long target) {
        var r = HelioliftRecipe.find(id);
        var group = HelioliftProgram.groups(tier, HelioliftTariff.of(tier).getSlots(), r.beams()).getFirst();
        return new Plan(id, List.of(new Order(id, List.of(group), Policy.BATCHES, 0, target)));
    }

    private static Station make(HelioliftStore store, Tier tier, Plan plan) {
        store.begin();
        var s = bind(store.ledger, tier);
        var star = store.ledger.get("sol");
        var a = s.account;
        store.changed();
        assertTrue(a.upgrade(star.price.getBeams()));
        while (a.getMode() == Mode.UPGRADE) {
            fund(a);
            assertTrue(HelioliftWork.advance(store, s, store.sequence() + 1, s.site.all, null) > 0);
        }
        for (var key : LiftSupply.values()) if (a.balance(key) > 0) a.refund(key, a.balance(key));
        assertTrue(HelioliftPlanService.apply(store.ledger, star, s.owner, star.revision, SAVE, 7, plan));
        assertTrue(HelioliftPlanService.apply(store.ledger, star, s.owner, star.revision, SELECT, 7, null));
        assertTrue(HelioliftPlanService.apply(store.ledger, star, s.owner, star.revision, RUN, -1, null));
        store.changed();
        return s;
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void fullReceiptJournalAcrossReloadsAt239AndPartialExport(Tier tier) throws Exception {
        String id = tier == Tier.O ? "stellar_torrent" : tier == Tier.AB ? "dense_matter" : "dwarf_matter";
        var recipe = HelioliftRecipe.find(id);
        var plan = plan(tier, id, 1);
        var link = new FakeLink();
        UUID project;
        int free;
        Map<String, Long> material;
        try (var store = HelioliftStore.open(root)) {
            var station = make(store, tier, plan);
            project = station.id;
            for (int i = 0; i < 239; i++) store.industrial(station, station.site.all, link, link);
            assertEquals(239 * recipe.beams(), station.industry.atRisk());
            free = station.account.getFree();
            material = Map.copyOf(link.taken);
            assertEquals(station.account.getGrant() - recipe.beams(), free);
            assertEquals(0, station.industry.pending());
            store.checkpoint();
            assertThrows(IOException.class, () -> HelioliftStore.open(root));
            store.seal();
        }
        try (var store = HelioliftStore.open(root)) {
            var star = store.ledger.project(project);
            var station = star.station;
            assertEquals(7, station.industry.selected());
            assertEquals(plan, station.industry.plans.get(7));
            assertEquals(239 * recipe.beams(), station.industry.atRisk());
            assertEquals(Mode.RUN, station.mode());
            assertEquals(free, star.free());
            assertEquals(0, HelioliftWork.advance(store, station, store.sequence() + 1, station.site.all, link));
            store.industrial(station, 0, link, link);
            assertFalse(store.isDirty());
            store.industrial(station, station.site.all, link, link);
            assertEquals(material, link.taken);
            assertEquals(Mode.PAUSED, station.mode());
            assertTrue(link.sent.isEmpty());
            assertEquals(recipe.beams(), star.done());
            assertEquals(free, star.free());
            assertEquals(List.of(1L), HelioliftPlanService.view(UUID.randomUUID(), star).completed());
            assertEquals(HelioliftProgram.power(tier).multiply(BigInteger.valueOf(240L * recipe.beams())), link.spent);
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.EXPORT, 1));
            link.insertLimit = 31;
            store.industrial(station, station.site.all, link, link);
            for (var product : recipe.outputs()) assertEquals(31L, link.sent.get(product.id()));
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(root)) {
            var star = store.ledger.project(project);
            var station = star.station;
            link.insertLimit = Long.MAX_VALUE;
            for (int i = 0; i < 2; i++) store.industrial(station, station.site.all, link, link);
            assertEquals(240, link.debits);
            assertEquals(material, link.taken);
            assertEquals(0, station.industry.pending());
            for (var product : recipe.outputs()) assertEquals(product.amount(), link.sent.get(product.id()));
            assertTrue(HelioliftPlanService.apply(store.ledger, star, OWNER, star.revision, CLASSIC, -1, null));
            assertFalse(station.export);
            assertEquals(free, station.account.getFree());
            assertTrue(store.ledger.control(star, OWNER, star.revision, Control.RUN, 0));
            fund(station.account);
            assertTrue(HelioliftWork.advance(store, station, store.sequence() + 1, station.site.all, null) > 0);
            assertEquals(free - star.price.getBeams(), star.free());
            store.checkpoint();
            store.seal();
        }
        try (var store = HelioliftStore.open(root)) {
            var star = store.ledger.project(project);
            assertEquals(Mode.RUN, star.station.mode());
            assertEquals(-1, star.station.industry.selected());
            assertEquals(star.price.getQuota(), star.done() + star.free() + star.lost() + star.station.account.getActive());
        }
    }

    @Test void ambiguousExternalReceiptCannotBeSealedOrRetried() throws Exception {
        try (var store = HelioliftStore.open(root)) {
            var s = make(store, Tier.STANDARD, plan(Tier.STANDARD, "armor", 1));
            var link = new FakeLink();
            var provider = new HelioliftWork.Computation() {
                @Override public long quote() { return 16_384L; }
                @Override public boolean commit(long amount) { throw new IllegalStateException("Unknown provider receipt"); }
            };
            assertThrows(IllegalStateException.class, () -> store.industrial(s, s.site.all, link, provider));
            assertFalse(store.healthy());
            assertEquals(1, link.debits);
            assertEquals(0, link.refunds);
            assertTrue(Files.size(root.resolve(HelioliftStore.NAME + ".wal")) >= 136);
            store.industrial(s, s.site.all, link, link);
            assertEquals(1, link.debits);
            assertThrows(IOException.class, store::seal);
        }
        assertThrows(IOException.class, () -> HelioliftStore.open(root));
    }

    @Test void unfinishedOrdersCannotBeMovedAndClosedProjectsRetainCostsAndQuota() {
        var f = new HelioliftIndustrialFixture(Tier.O);
        f.start(plan(Tier.O, "cosmic_torrent", 2));
        for (int i = 0; i < 241; i++) f.tick(255);
        assertTrue(f.act(PAUSE, -1, null));
        for (var action : List.of(RESET, CLASSIC, SELECT, SAVE))
            assertFalse(f.act(action, action == SAVE || action == SELECT ? 0 : -1,
                    action == SAVE ? plan(Tier.O, "chaos", 10) : null));
        assertFalse(f.ledger.control(f.star, OWNER, f.star.revision, Control.UNBIND, 0));
        assertTrue(f.ledger.control(f.star, OWNER, f.star.revision, Control.RETIRE, 0));
        assertTrue(f.ledger.control(f.star, OWNER, f.star.revision, Control.UNBIND, 0));
        var registry = HelioliftLedger.load(f.ledger.save());
        var star = registry.get("sol");
        assertEquals(8, star.done());
        assertEquals(8, star.lost());
        assertEquals(8, star.industrialHistory.lostTicks);
        assertEquals(f.link.spent, star.industrialHistory.energy(star.price));
        assertEquals(f.link.taken, star.industrialHistory.supplies(star.price, 0));
        assertEquals(f.link.sent, star.industrialHistory.produced());
        assertTrue(registry.bind(star, star.revision, f.s.site, OWNER));
        assertEquals(691_184, star.free());
        assertEquals(0, star.station.industry.credit());
        assertEquals(-1, star.station.industry.selected());
        assertTrue(star.station.industry.plans.isEmpty());
        assertEquals(registry.save(), HelioliftLedger.load(registry.save()).save());
    }

    @Test void refusesCorruptOwnershipProgressPlansAndFinancialReceipts() {
        var f = new HelioliftIndustrialFixture(Tier.O);
        f.start(plan(Tier.O, "spacetime_torrent", 2));
        for (int i = 0; i < 241; i++) f.tick(255);
        var before = f.ledger.save();
        assertEquals(before, HelioliftLedger.load(before).save());
        List<Consumer<CompoundTag>> damage = List.of(
                t -> t.putInt("Schema", 2),
                t -> t.putString("Mode", "UPGRADE"),
                t -> t.putInt("Selected", 7),
                t -> t.getIntArray("Work")[2] = 3,
                t -> t.getIntArray("Work")[8] = 240,
                t -> t.getCompound("Costs").putLong("Paid", 0L),
                t -> t.getCompound("Costs").putInt("Coils", 2),
                t -> t.getCompound("Costs").putInt("Rings", 0),
                t -> t.getCompound("Costs").putInt("Packs", 2),
                t -> t.getCompound("Costs").getCompound("Calibrations").remove("spacetime_torrent"),
                t -> t.getCompound("Received").putLong(HelioliftProgram.WATER, 1),
                t -> t.getCompound("Held").putLong(HelioliftProgram.WATER, 1),
                t -> t.getCompound("Returned").putLong(HelioliftProgram.WATER, 1),
                t -> t.getCompound("Delivered").putLong("gtceu:transcendentmetal", 32_000_000_000L),
                t -> t.getCompound("Pending").putLong("gtceu:transcendentmetal", 1),
                t -> t.getList("Plans", 10).getCompound(0).getLongArray("Completed")[0] = 2,
                t -> order(t).putString("Recipe", "not_a_recipe"),
                t -> order(t).putString("Policy", "INFINITE"),
                t -> order(t).putIntArray("Groups", new int[]{0x1ff, 0x1ff}),
                t -> order(t).putLong("Target", 1L),
                t -> order(t).putInt("Product", 3),
                t -> t.putBoolean("Unexpected", true));
        for (int i = 0; i < damage.size(); i++) {
            var copy = before.copy();
            var ext = copy.getList("SingleStars", Tag.TAG_COMPOUND).getCompound(0).getCompound("Station").getCompound("Industry");
            damage.get(i).accept(ext);
            assertThrows(IllegalArgumentException.class, () -> HelioliftLedger.load(copy), "corruption " + i);
        }
    }

    @Test void denseLegalOrdersSurviveTheCompressedCheckpointReadBudget() throws Exception {
        var f = new HelioliftIndustrialFixture(Tier.O);
        var orders = HelioliftProgram.groups(Tier.O, 96, 1).stream().map(group ->
                new Order("naquadah", List.of(group), Policy.LOOP, 0, 0)).toList();
        for (int slot = 0; slot < 8; slot++) assertTrue(f.act(SAVE, slot, new Plan("full " + slot, orders)));
        var registry = f.ledger.save();
        var entries = registry.getList("SingleStars", Tag.TAG_COMPOUND);
        for (int i = 1; i < HelioliftLedger.MAX_STATIONS; i++) {
            var copy = entries.getCompound(0).copy();
            copy.putString("System", "system" + i);
            copy.putString("Star", "star" + i);
            var station = copy.getCompound("Station");
            station.putUUID("Project", new UUID(0, i));
            station.putString("Dimension", "example:sector" + i);
            entries.add(copy);
        }
        var data = new CompoundTag();
        data.putLong("Sequence", f.s.account.getLastStep() + 128);
        data.put("Registry", registry);
        var payload = new CompoundTag();
        payload.put("data", data);
        var path = root.resolve(HelioliftStore.NAME + ".dat");
        NbtIo.writeCompressed(payload, path.toFile());
        Files.write(root.resolve(HelioliftStore.NAME + ".wal"),
                MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(path)));
        try (var store = HelioliftStore.open(root)) {
            assertEquals(128, store.ledger.bound().size());
            assertEquals(96, store.ledger.get("system127").station.industry.plans.get(7).orders().size());
        }
    }

    private static CompoundTag order(CompoundTag ext) {
        return ext.getList("Plans", Tag.TAG_COMPOUND).getCompound(0).getList("Orders", Tag.TAG_COMPOUND).getCompound(0);
    }
}
