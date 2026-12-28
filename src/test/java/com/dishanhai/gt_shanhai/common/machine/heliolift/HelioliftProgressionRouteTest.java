package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAccount.Mode;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftIndustrialFixture.FakeLink;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRegistryTest.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node.*;
import static org.junit.jupiter.api.Assertions.*;

/** The five-wave starter route. Only external storage, computation and electricity are simulated. */
class HelioliftProgressionRouteTest {
    private static final String PLASMA = "gtceu:raw_star_matter_plasma";
    private static final String CONFINED = "gtceu:magnetohydrodynamicallyconstrainedstarmatter";
    private static final String METAL = "gtceu:transcendentmetal";
    private final HelioliftLedger ledger = new HelioliftLedger(UUID.randomUUID());
    private final HelioliftLedger.Star star = ledger.commission(new HelioliftSite(WORLD, CENTER, Tier.O, true), OWNER);
    private final FakeLink link = new FakeLink();

    @Test void fourWavesOpenAllFortyRecipesAndTheFifthUsesOnlyReturnedSamples() throws IOException {
        assertNotNull(star);
        var station = star.station;
        // Paying for all five capacities up front must not certify a single process.
        for (int slots : new int[]{6, 8, 24, 48, 96}) {
            assertEquals(slots, station.nextLimit());
            assertTrue(ledger.control(star, OWNER, star.revision, Control.UPGRADE, slots));
            var account = station.account;
            while (account.getMode() == Mode.UPGRADE) {
                fund(account);
                for (int i = 0; i < 20 && account.getMode() == Mode.UPGRADE; i++)
                    assertTrue(account.tick(account.getLastStep() + 1, station.site.all, 0, n -> false) > 0);
            }
            assertEquals(slots, account.getUnlocked());
        }
        assertEquals(29_627_116_421_120L, station.account.getPaidConstruction());
        assertEquals(691_200, star.free());
        assertEquals(0, HelioliftUpgrades.completed(station.industry));

        // FakeLink normally grants unlisted inputs. Begin with an empty network and a finite budget.
        HelioliftIndustry.MEDIA.keySet().forEach(key -> link.inputs.put(key, 0L));
        link.balance = BigInteger.valueOf(2_295_123_148_800L);
        link.inputs.put(WATER, 1_245_184_000L);
        link.inputs.put(STABILIZER, 1L);
        link.inputs.put(COIL, 1L);
        link.inputs.put(MATRIX, 6L);
        for (String id : List.of("double_tritanium_plate", "double_neutronium_plate", "hssg_frame", "graphene_plate"))
            link.inputs.put("gtceu:" + id, 64L);
        for (String id : List.of("heavy_lepton_mixture", "quantum_dots", "super_mutated_living_solder", "indalloy_140",
                "euv_photoresist", "spacetime", "spatialfluid", "temporalfluid"))
            link.inputs.put("gtceu:" + id, 1_000L);
        for (String key : List.of(PLASMA, CONFINED, METAL)) link.inputs.put(key, 1_000L);

        var separation = plan("Separation", batch("naquadah", 1));
        var parallel = plan("Parallel", batch("armor", 1), batch("stellar_refining", 0x12));
        var branches = plan("Branches", batch("electronics", 1), batch("spacetime", 0x12));
        var confinement = plan("Confinement", batch("stellar_confinement", 0x1b));
        var ring = plan("Ring", batch("stellar_torrent", 0xff));
        assertFalse(act(SAVE, 1, parallel));
        wave(0, separation, 1, SEPARATION.bit());
        assertFalse(act(SAVE, 2, branches));
        wave(1, parallel, 3, SMELTING.bit() | RECONSTRUCTION.bit());
        assertFalse(act(SAVE, 3, confinement));
        wave(2, branches, 3, ALLOYS.bit() | SPACETIME.bit());
        assertFalse(act(SAVE, 4, ring));
        recycle(METAL);
        wave(3, confinement, 4, CONFINEMENT.bit());

        assertEquals(11, star.done());
        var originals = HelioliftRecipe.all().stream().filter(r -> HelioliftUpgrades.original(r.id())).toList();
        assertEquals(40, originals.size());
        for (var recipe : originals) {
            var group = groups(Tier.O, 96, recipe.beams()).getFirst();
            assertTrue(act(SAVE, 7, plan("Available", batch(recipe.id(), group.mask()))), recipe.id());
        }
        supplySyncCore();
        recycle(PLASMA);
        recycle(CONFINED);
        wave(4, ring, 8, RING.bit());

        assertEquals(127, HelioliftUpgrades.completed(station.industry));
        assertEquals(7, station.industry.totals.completed.size());
        assertEquals(6, station.industry.calibrated().size());
        assertEquals(41, station.industry.credit());
        assertEquals(691_181, star.free());
        assertEquals(19, star.done());
        assertEquals(0, star.lost());
        assertEquals(1L, link.taken.get(STABILIZER));
        assertEquals(1L, link.taken.get(COIL));
        assertEquals(1L, link.taken.get(SYNC));
        assertEquals(6L, link.taken.get(MATRIX));
        assertEquals(1_245_184_000L, link.taken.get(WATER));
        assertTrue(link.inputs.values().stream().allMatch(n -> n == 0));
        assertEquals(BigInteger.ZERO, link.balance);
        assertEquals(74_711_040L, link.computed);
        assertEquals(ledger.save(), HelioliftLedger.load(ledger.save()).save());
    }

    private static Order batch(String recipe, int mask) {
        return new Order(recipe, List.of(new Group(1, mask)), Policy.BATCHES, 0, 1);
    }

    private static Plan plan(String name, Order... orders) { return new Plan(name, List.of(orders)); }

    private boolean act(Action action, int slot, Plan plan) {
        return HelioliftPlanService.apply(ledger, star, OWNER, star.revision, action, slot, plan);
    }

    private void wave(int slot, Plan plan, int beams, int newBranches) {
        var station = star.station;
        var state = station.industry;
        int before = HelioliftUpgrades.completed(state);
        int quota = star.free();
        var delivered = Map.copyOf(link.sent);
        var paid = link.spent;
        long computation = link.computed;
        assertTrue(act(SAVE, slot, plan), plan.name());
        assertTrue(act(SELECT, slot, null));
        assertTrue(act(EXPORT_ON, -1, null));
        assertTrue(act(RUN, -1, null));
        state.tick(station, station.site.all, link, link);
        assertEquals(quota - beams, star.free());
        assertEquals(beams, state.active());
        for (var order : plan.orders())
            assertEquals(slot != 0, state.calibrated().contains(order.recipe()), order.recipe());
        for (int tick = 2; tick < 240; tick++) state.tick(station, station.site.all, link, link);
        assertEquals(before, HelioliftUpgrades.completed(state));
        assertEquals(delivered, link.sent);
        assertEquals(239 * beams, state.atRisk());
        state.tick(station, station.site.all, link, link);
        assertEquals(Mode.PAUSED, station.mode());
        assertTrue(state.empty());
        assertEquals(before | newBranches, HelioliftUpgrades.completed(state));
        for (var order : plan.orders()) assertEquals(1L, state.totals.completed.get(order.recipe()));
        assertEquals(quota - beams, star.free());
        assertEquals(BigInteger.valueOf(503_316_480L * 240 * beams), link.spent.subtract(paid));
        assertEquals(16_384L * 240 * beams, link.computed - computation);
        state.check(station.account);
    }

    private void recycle(String id) {
        assertEquals(0L, link.inputs.get(id), id);
        withdraw(id, 1_000L);
        link.inputs.put(id, 1_000L);
    }

    private void withdraw(String id, long amount) {
        long stored = link.sent.getOrDefault(id, 0L);
        assertTrue(stored >= amount, id);
        link.sent.put(id, stored - amount);
    }

    /** External MAX assembly supplies its own items, but the entire liquid bill must come from earlier waves. */
    private void supplySyncCore() throws IOException {
        var path = Path.of("src/main/resources/data/gt_shanhai/recipes/suprachronal_assembly_line/heliolift_sync_core.json");
        var recipe = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        var fluids = recipe.getAsJsonObject("inputs").getAsJsonArray("fluid");
        assertEquals(4, fluids.size());
        for (var entry : fluids) {
            var content = entry.getAsJsonObject().getAsJsonObject("content");
            var fluid = content.getAsJsonArray("value").get(0).getAsJsonObject().get("fluid").getAsString();
            withdraw(fluid, content.get("amount").getAsLong());
        }
        var core = recipe.getAsJsonObject("outputs").getAsJsonArray("item").get(0).getAsJsonObject().getAsJsonObject("content");
        assertEquals(SYNC, core.getAsJsonObject("ingredient").get("item").getAsString());
        link.inputs.put(SYNC, core.get("count").getAsLong());
    }
}
