package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumScheduleTest {
    private static final String GENERATE = "gt_shanhai:millennium_generation/";
    private static final String SYNTHESIZE = "gt_shanhai:millennium_synthesis/";
    private static final MillenniumTech FULL = MillenniumTech.before("x").research("x");
    private final MillenniumSchedule schedule = new MillenniumSchedule();

    private static CompoundTag action(String id) {
        var tag = new CompoundTag();
        tag.putString("Action", id);
        return tag;
    }

    private static CompoundTag add(String recipe, long count) {
        var tag = action("add");
        tag.putString("Recipe", recipe);
        tag.putString("Strategy", "standard");
        tag.putLong("Count", count);
        tag.putLong("Stock", 0);
        tag.putBoolean("Skip", false);
        return tag;
    }

    private static CompoundTag snapshot(MillenniumSchedule schedule) {
        return schedule.view(6, FULL, true);
    }

    private static CompoundTag saved(MillenniumSchedule schedule) {
        var root = new CompoundTag();
        schedule.save(root);
        return root;
    }

    @Test
    void generatorPoliciesTradePowerForTimeAndRespectShellGates() {
        assertEquals(4_194_304L, MillenniumProduction.power("eco"));
        assertEquals(8_388_608L, MillenniumProduction.power("standard"));
        assertEquals(16_777_216L, MillenniumProduction.power("overdrive"));
        assertTrue(MillenniumProduction.fits(MillenniumProduction.power("overdrive"), 2L * 8_388_608));
        assertFalse(MillenniumProduction.fits(MillenniumProduction.power("overdrive"), 16_777_215));
        assertFalse(MillenniumProduction.fits(-1, Long.MAX_VALUE));
        assertTrue(MillenniumProduction.fits(0, 0));
        assertEquals(400, MillenniumProduction.duration(160, "eco"));
        assertEquals(480, MillenniumProduction.duration(192, "eco"));
        assertEquals(64, MillenniumProduction.duration(160, "overdrive"));
        assertEquals(77, MillenniumProduction.duration(192, "overdrive"));
        var cmd = action("strategy");
        cmd.putString("Strategy", "eco");
        assertFalse(schedule.command(cmd, 1, FULL));
        assertTrue(schedule.command(cmd, 2, FULL));
        assertEquals("eco", schedule.strategyFor(new ResourceLocation(GENERATE + "helium")));
        assertEquals("standard", schedule.strategyFor(new ResourceLocation(SYNTHESIZE + "tritium")));
        cmd.putString("Strategy", "overdrive");
        assertFalse(schedule.command(cmd, 3, FULL));
        assertTrue(schedule.command(cmd, 4, FULL));
        cmd.putString("Strategy", "free");
        assertFalse(schedule.command(cmd, 6, FULL));
        assertEquals(2, schedule.revision());
    }

    @Test
    void calculationIsOptInAndCannotEarnWorkPointsEvenAfterReload() throws Exception {
        for (String fuel : List.of("helium", "oxygen")) {
            String name = GENERATE + "compute_" + fuel;
            var id = new ResourceLocation(name);
            var file = Path.of("src/main/resources/data/gt_shanhai/recipes", id.getPath() + ".json");
            var recipe = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            assertEquals("gtceu:millennium_generation", recipe.get("type").getAsString());
            assertEquals(200, recipe.get("duration").getAsInt());
            var plasma = recipe.getAsJsonObject("inputs").getAsJsonArray("fluid").get(0).getAsJsonObject()
                    .getAsJsonObject("content");
            assertEquals(4_096, plasma.get("amount").getAsInt());
            assertEquals(MillenniumProduction.plasma(id),
                    plasma.getAsJsonArray("value").get(0).getAsJsonObject().get("fluid").getAsString());
            assertFalse(recipe.has("outputs"));
            assertFalse(recipe.has("tickOutputs"));
            assertTrue(MillenniumProduction.computation(id));
            assertTrue(new MillenniumTelemetry.Job(id, 0, 19, 200, 0, List.of(), List.of()).computing());
            assertFalse(new MillenniumTelemetry.Job(id, 1, 19, 200, 0, List.of(), List.of()).computing());
            assertEquals("", MillenniumProduction.identify(new ResourceLocation("gtceu", "millennium_generation"), id));
            var cmd = add(name, 2);
            var plan = new MillenniumSchedule();
            assertFalse(plan.command(cmd, 6, MillenniumTech.empty()));
            assertTrue(plan.command(cmd, 2, MillenniumTech.before("c1").research("c1")));
            var boosted = FULL.tune("c");
            assertTrue(plan.command(action("start"), 6, boosted));
            plan.admitted(id, boosted);
            var restored = MillenniumSchedule.load(saved(plan), id, 6, boosted.tune("g"));
            assertEquals(boosted, restored.computation());
            assertEquals(Long.MAX_VALUE, restored.computation().cwu(false));
            restored.delivered(id);
            assertNull(restored.computation());
            assertEquals(1, snapshot(restored).getLong("Remaining"));
        }
    }

    @Test
    void damagedCalculationCannotResumeOrTurnIntoAnAutomaticJob() {
        var name = GENERATE + "compute_oxygen";
        var id = new ResourceLocation(name);
        assertTrue(schedule.command(add(name, 2), 6, FULL));
        assertTrue(schedule.command(action("start"), 6, FULL));
        schedule.admitted(id, FULL);
        var original = saved(schedule);
        var priceMissing = original.copy();
        priceMissing.getCompound(MillenniumSchedule.ROOT).remove("Calculation");
        for (var root : List.of(new CompoundTag(), priceMissing, original)) {
            var payment = root == original ? null : id;
            var blocked = MillenniumSchedule.load(root, payment, 6, FULL);
            assertTrue(blocked.damaged());
            assertFalse(blocked.running());
            assertFalse(blocked.automatic());
            assertNull(blocked.computation());
            assertEquals("damaged", snapshot(blocked).getString("Reason"));
            assertFalse(blocked.command(action("stop"), 6, FULL));
            assertTrue(MillenniumSchedule.load(saved(blocked), payment, 6, FULL).damaged());
        }
        assertEquals(original, saved(MillenniumSchedule.load(original, null, 6, FULL)));
        assertTrue(schedule.command(action("stop"), 6, FULL));
        var paid = MillenniumSchedule.load(saved(schedule), id, 6, FULL);
        assertTrue(paid.automatic());
        assertEquals(FULL, paid.computation(), "Stopping future work must retain the paid calculation");
        paid.delivered(id);
        assertNull(paid.computation());
    }

    @Test
    void twoDeuteriumOneTritiumFiveOxygenAdvancesOnlyAfterDelivery() {
        var first = add(SYNTHESIZE + "deuterium", 2);
        first.putLong("Stock", 8_000);
        assertTrue(schedule.command(first, 1, FULL));
        assertFalse(schedule.command(add(SYNTHESIZE + "tritium", 1), 2, FULL));
        assertTrue(schedule.command(add(SYNTHESIZE + "tritium", 1), 3, FULL));
        assertTrue(schedule.command(add(GENERATE + "oxygen", 5), 3, FULL));
        assertTrue(schedule.command(action("start"), 3, FULL));
        assertFalse(schedule.command(action("clear"), 3, FULL));
        assertEquals(8_000, schedule.step().stock());
        var plan = schedule;
        int delivered = 0;
        for (var recipe : List.of("deuterium", "deuterium", "tritium", "oxygen", "oxygen", "oxygen", "oxygen", "oxygen")) {
            var id = plan.step().recipe();
            assertTrue(id.getPath().endsWith("/" + recipe));
            plan.admitted(id, FULL);
            long remaining = snapshot(plan).getLong("Remaining");
            plan.waiting("output");
            plan = MillenniumSchedule.load(saved(plan), id, 6, FULL);
            assertEquals(remaining, snapshot(plan).getLong("Remaining"));
            assertEquals("paused", plan.view(6, FULL, false).getString("Reason"));
            plan.delivered(id);
            var after = snapshot(plan);
            plan.delivered(id);
            assertEquals(after, snapshot(plan), "No duplicate debit on retry");
            delivered++;
        }
        assertEquals(8, delivered);
        assertFalse(plan.running());
        assertFalse(plan.automatic(), "Single-run plan must hold and not auto-consume additional fuel");
        assertTrue(snapshot(plan).getBoolean("Finished"));
        assertTrue(plan.command(action("stop"), 6, FULL));
        assertTrue(plan.automatic());
    }

    @Test
    void replacingAPlanCannotClaimThePreviousPaidBatch() {
        String name = GENERATE + "helium";
        var id = new ResourceLocation(name);
        assertTrue(schedule.command(add(name, 1), 1, FULL));
        assertTrue(schedule.command(action("start"), 1, FULL));
        schedule.admitted(id, FULL);
        assertTrue(schedule.command(action("stop"), 1, FULL));
        assertTrue(schedule.command(action("start"), 1, FULL));
        var restored = MillenniumSchedule.load(saved(schedule), id, 6, FULL);
        restored.delivered(id);
        assertTrue(restored.running());
        assertEquals(1, snapshot(restored).getLong("Remaining"));
        restored.admitted(id, FULL);
        restored.delivered(id);
        assertFalse(restored.running());
    }

    @Test
    void loopSkipsUnpaidRowsButCannotSkipAnAdmittedOne() {
        var cmd = add(GENERATE + "helium", Long.MAX_VALUE);
        cmd.putBoolean("Skip", true);
        assertTrue(schedule.command(cmd, 3, FULL));
        var other = add(GENERATE + "oxygen", 1);
        other.putString("Strategy", "eco");
        assertTrue(schedule.command(other, 3, FULL));
        var loop = action("loop");
        loop.putBoolean("Loop", true);
        assertFalse(schedule.command(loop, 2, FULL));
        assertTrue(schedule.command(loop, 3, FULL));
        assertTrue(schedule.command(action("start"), 3, FULL));
        assertTrue(schedule.step().skip());
        schedule.next();
        var oxygen = new ResourceLocation(GENERATE + "oxygen");
        assertEquals("eco", schedule.strategyFor(oxygen));
        schedule.admitted(oxygen, FULL);
        schedule.next();
        assertEquals(oxygen, schedule.step().recipe());
        schedule.delivered(oxygen);
        assertEquals(Long.MAX_VALUE, snapshot(schedule).getLong("Remaining"));
    }

    @Test
    void rejectsMalformedCommandsAndProtectsPersistedAssignments() {
        assertFalse(schedule.command(action("start"), 6, FULL));
        assertFalse(schedule.command(add(GENERATE + "cheat", 1), 6, FULL));
        assertFalse(schedule.command(add(SYNTHESIZE + "helium", 1), 6, FULL));
        assertFalse(schedule.command(add(GENERATE + "helium", 0), 6, FULL));
        var invalid = add(GENERATE + "helium", 1);
        invalid.putLong("Stock", 1);
        assertFalse(schedule.command(invalid, 6, FULL));
        var command = add(SYNTHESIZE + "tritium", 1);
        command.putInt("Count", 1);
        assertFalse(schedule.command(command, 6, FULL));
        command.putLong("Count", 1);
        command.putByte("Skip", (byte) 3);
        assertFalse(schedule.command(command, 6, FULL));
        command.putBoolean("Skip", false);
        command.putString("Strategy", "overdrive");
        assertFalse(schedule.command(command, 6, FULL));
        for (int i = 0; i < MillenniumSchedule.LIMIT; i++) {
            assertTrue(schedule.command(add(GENERATE + "helium", 1), 6, FULL));
        }
        assertFalse(schedule.command(add(GENERATE + "helium", 1), 6, FULL));
        var edited = snapshot(schedule);
        edited.getList("Queue", Tag.TAG_COMPOUND).clear();
        assertEquals(MillenniumSchedule.LIMIT, schedule.size());
        assertTrue(schedule.command(action("start"), 6, FULL));
        schedule.admitted(schedule.step().recipe(), FULL);
        var original = saved(schedule);
        var mismatch = MillenniumSchedule.load(original, new ResourceLocation(GENERATE + "oxygen"), 6, FULL);
        assertEquals("damaged", snapshot(mismatch).getString("Reason"));
        assertFalse(mismatch.automatic());
        assertFalse(mismatch.command(action("clear"), 6, FULL));
        assertEquals(original, saved(mismatch));
        original.getCompound(MillenniumSchedule.ROOT).putInt("Schema", 7);
        var future = MillenniumSchedule.load(original, null, 6, FULL);
        assertEquals(original, saved(future));
        assertTrue(MillenniumSchedule.load(new CompoundTag(), null, 1, MillenniumTech.empty()).automatic());
    }

    @Test
    void liveOutputUsesCompletedTicksAndDoesNotRepeatStaleValues() {
        var sample = new MillenniumOutputSample();
        var view = new CompoundTag();
        sample.record(18, 8_388_608, 256);
        sample.read(view, 19);
        assertEquals(8_388_608, view.getLong("CurrentEU"));
        assertEquals(256, view.getLong("CurrentCwu"));
        sample.record(19, 0, Long.MAX_VALUE);
        sample.read(view, 19);
        assertEquals(8_388_608, view.getLong("CurrentEU"));
        sample.read(view, 20);
        assertEquals(0, view.getLong("CurrentEU"));
        assertEquals(Long.MAX_VALUE, view.getLong("CurrentCwu"));
        sample.read(view, 21);
        assertEquals(0, view.getLong("CurrentCwu"));
    }
}
