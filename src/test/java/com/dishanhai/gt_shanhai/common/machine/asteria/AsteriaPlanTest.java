package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaPlanTest {
    private static final String GOLD = "minecraft:raw_gold";
    private static final String SILVER = "gtceu:raw_silver";
    private static final String RECIPE = "gt_shanhai:asteria_mining/auriferous_asteroid";

    private static AsteriaPlan target(long amount, long max) {
        return new AsteriaPlan(RECIPE, "target", 1, max, 64, amount, GOLD);
    }

    @Test void ordinaryDrillFallbackNeverSelectsARestrictedOrDifferentOrder() {
        assertEquals(2, AsteriaPlan.ORDINARY_DRILLS.size());
        for (var id : AsteriaPlan.ORDINARY_DRILLS) {
            assertTrue(AsteriaPlan.AUTO.allows(id));
            assertEquals(RECIPE.equals(id.toString()), target(1, 1).allows(id));
        }
        assertFalse(AsteriaPlan.AUTO.allows(new ResourceLocation("gt_shanhai:asteria_mining/focused_silver")));
        assertFalse(AsteriaPlan.AUTO.allows(new ResourceLocation("gt_shanhai:asteria_mining/deep_mine_heavy")));
    }

    @Test void commandsRejectForgedStateNegativePricesAndAmbiguousTargets() {
        var command = target(4800, 32).write();
        command.putString("Action", "apply");
        assertEquals(target(4800, 32), AsteriaPlan.command(command));
        for (String key : new String[]{"Cwu", "Max", "Min", "Target"}) {
            var bad = command.copy();
            bad.putLong(key, -1);
            assertNull(AsteriaPlan.command(bad));
            bad.putInt(key, 1);
            assertNull(AsteriaPlan.command(bad));
        }
        for (String key : new String[]{"Recipe", "Product", "Policy"}) {
            var bad = command.copy();
            bad.putString(key, "");
            assertNull(AsteriaPlan.command(bad));
            bad.putString(key, ":");
            assertNull(AsteriaPlan.command(bad));
        }
        var forged = command.copy();
        forged.putLong("Done", 4800);
        assertNull(AsteriaPlan.command(forged));
        command.putLong("Min", 33);
        assertNull(AsteriaPlan.command(command));
        var fixed = AsteriaPlan.AUTO.write();
        fixed.putString("Policy", "fixed");
        fixed.putString("Action", "apply");
        assertNull(AsteriaPlan.command(fixed));
        fixed.putLong("Max", 1);
        fixed.putLong("Cwu", 0);
        assertTrue(AsteriaPlan.command(fixed).constrained());
        assertFalse(AsteriaPlan.AUTO.constrained());
        var clear = new CompoundTag();
        clear.putString("Action", "reset");
        assertEquals(AsteriaPlan.AUTO, AsteriaPlan.command(clear));
    }

    @Test void finiteAndFocusedRecipesCanOnlyBeSelectedByExactId() {
        var standard = new ResourceLocation(RECIPE);
        assertTrue(AsteriaPlan.AUTO.allows(standard));
        for (String path : new String[]{"deep_survey_rare", "deep_mine_heavy", "focused_platinum", "focused_silver"}) {
            var special = new ResourceLocation("gt_shanhai", "asteria_mining/" + path);
            assertFalse(AsteriaPlan.AUTO.allows(special));
            var selected = new AsteriaPlan(special.toString(), "max", 1, 64, 64, 0, "");
            assertTrue(selected.allows(special));
            assertFalse(selected.allows(standard));
            assertFalse(target(4800, 32).allows(special));
        }
        assertTrue(AsteriaPlan.AUTO.allows(new ResourceLocation("other", "asteria_mining/focused_platinum")));
    }

    @Test void elasticAndFixedDoNotSilentlyStartBelowTheirMinimum() {
        var fixed = new AsteriaPlan("", "fixed", 1, 16, 128, 0, "");
        var elastic = new AsteriaPlan("", "elastic", 4, 16, 128, 0, "");
        var quote = AsteriaBatches.evaluate(RECIPE, fixed, 16, 16, 16, Long.MAX_VALUE, 16, 8, 8);
        assertEquals(0, quote.fit());
        assertEquals("inputs", quote.reason());
        assertEquals(8, AsteriaBatches.evaluate(RECIPE, elastic, 16, 16, 16, Long.MAX_VALUE, 16, 8, 8).fit());
        assertEquals(0, AsteriaBatches.evaluate(RECIPE, elastic, 16, 16, 16, Long.MAX_VALUE, 16, 8, 3).fit());
        assertEquals("outputs", AsteriaBatches.evaluate(RECIPE, elastic, 16, 16, 16, Long.MAX_VALUE, 16, 8, 3).reason());
        assertEquals("survey", AsteriaBatches.evaluate(RECIPE, elastic, 16, 16, 16, 0, 0, -1, -1).reason());
        assertEquals("cwu", AsteriaBatches.evaluate(RECIPE, elastic, 0, 16, 16, 1, 0, -1, -1).reason());
        assertEquals(16, AsteriaBatches.evaluate(RECIPE, fixed, 16, 16, 16, Long.MAX_VALUE, 16, 16, 16).fit());
        var brownout = AsteriaBatches.evaluate(RECIPE, elastic, 16, 5, 16, Long.MAX_VALUE, 5, 12, 9);
        assertEquals(5, brownout.fit());
        assertEquals("power", brownout.reason());
        assertEquals(0, brownout.rejected().fit());
        assertEquals("power", AsteriaBatches.evaluate(RECIPE, elastic, 16, 0, 16, 1, 0, -1, -1).reason());
    }

    @Test void orderResumesAcrossAdmittedBatchesAndStopsOnTheLastDelivery() {
        var ledger = new AsteriaLedger();
        assertTrue(ledger.change(target(4800, 32)));
        long initial = ledger.revision();
        long expected = 0;
        for (long size : new long[]{32, 32, 32, 4}) {
            ledger = AsteriaLedger.load(ledger.save());
            assertTrue(ledger.valid());
            assertEquals(initial, ledger.revision());
            assertEquals(size, ledger.plan().limit(ledger.done(), 48));
            assertEquals(expected, ledger.done());
            ledger.delivered(ledger.order(), Map.of(GOLD, 48 * size, SILVER, 32 * size), 4000);
            expected += 48 * size;
        }
        assertEquals(4800, ledger.done());
        assertEquals(0, ledger.plan().limit(ledger.done(), 48));
        assertTrue(ledger.complete());
        assertTrue(ledger.revision() > initial);
        assertEquals(4800, ledger.view(48).getLong("Produced"));
        assertEquals(16_000, ledger.view(48).getLong("ProducedEnergy"));
        var copy = ledger.view(48).getList("Products", Tag.TAG_COMPOUND);
        copy.getCompound(0).putLong("Count", 0);
        assertEquals(4800, ledger.view(48).getList("Products", Tag.TAG_COMPOUND).getCompound(0).getLong("Count"));
        assertTrue(ledger.change(target(4800, 32)));
        assertEquals(0, ledger.done());
    }

    @Test void changingCapsKeepsPaidOutputButNewObjectiveIgnoresOldPayment() {
        var ledger = new AsteriaLedger();
        ledger.change(target(200, 4));
        long old = ledger.order();
        ledger.delivered(old, Map.of(GOLD, 48L), 100);
        ledger.change(target(200, 2));
        ledger.delivered(old, Map.of(GOLD, 96L), 200);
        assertEquals(144, ledger.done());
        assertEquals(40, ledger.view(48).getLong("Excess"));
        ledger.change(target(201, 2));
        ledger.delivered(old, Map.of(GOLD, 48L), 100);
        assertEquals(0, ledger.done());
        assertEquals(192, ledger.view(48).getLong("Produced"));
        ledger.change(AsteriaPlan.AUTO);
        assertEquals(192, ledger.view(0).getList("Products", Tag.TAG_COMPOUND).getCompound(0).getLong("Count"));
    }

    @Test void hubProductsUseTheActualScaledBatchBeforeTakingAnotherDrillHead() {
        var plan = target(96, 32);
        assertEquals(2, plan.limit(0, 48));
        assertEquals(1, plan.limit(0, 96, lanes -> fail("one scaled lane already meets the order")));
        assertEquals(0, plan.excess(0, 96));
        assertEquals(1, plan.limit(24, 72, lanes -> fail("already satisfies remaining quantity")));
        // GTL applies 1.5 to the already combined count in each output row and truncates separately.
        var order = target(9, 64);
        assertEquals(6, order.limit(0, 1, lanes -> (long) (lanes * 1.5)));
        assertEquals(2, order.limit(6, 1, lanes -> (long) (lanes * 1.5)));
        assertEquals(4, order.limit(0, 2, lanes -> 2 * (long) (lanes * 1.5)));
        assertEquals(4, target(9, 4).limit(0, 1, lanes -> (long) (lanes * 1.5)));
        assertEquals(0, order.limit(9, 1, lanes -> fail("completed order must not be quoted again")));
        assertEquals(0, order.limit(0, 0, lanes -> fail("missing output cannot start")));
        assertEquals(1L << 62, target(Long.MAX_VALUE, Long.MAX_VALUE)
                .limit(0, 1, lanes -> lanes >= (1L << 62) ? Long.MAX_VALUE : lanes * 2));
    }

    @Test void maxValuesSaturateAndUnknownSchemasRoundTripUnchanged() {
        var plan = target(Long.MAX_VALUE, Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, plan.limit(0, 1));
        assertEquals(1, plan.limit(Long.MAX_VALUE - 1, 48));
        assertEquals(47, plan.excess(Long.MAX_VALUE - 1, 48));
        var ledger = new AsteriaLedger();
        ledger.worked(Long.MAX_VALUE - 1);
        ledger.worked(1000);
        assertEquals(Long.MAX_VALUE, ledger.view(0).getLong("Energy"));
        var bad = ledger.save();
        bad.putLong("Energy", -1);
        assertFalse(AsteriaLedger.load(bad).valid());
        bad.putInt("Schema", 99);
        bad.putString("Future", "retain");
        var preserved = AsteriaLedger.load(bad);
        assertFalse(preserved.valid());
        assertFalse(preserved.change(AsteriaPlan.AUTO));
        assertEquals(bad, preserved.save());
    }
}
