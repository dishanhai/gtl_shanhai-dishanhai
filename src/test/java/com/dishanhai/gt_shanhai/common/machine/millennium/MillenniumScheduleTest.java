package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import com.google.gson.JsonParser;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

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
        return schedule.view(6, true, FULL, FULL, FULL, id -> true);
    }

    @Test
    void plannerQuotesTheNextPlasmaBatchAndUsesOnlyAcceptedFuels() {
        var manual = FULL.tune("c");
        var plasma = manual.tune("g");
        var chaos = MillenniumFuel.find("chaos");
        var view = schedule.view(6, true, manual, plasma, manual, chaos.id()::equals);
        assertEquals(1_728, manual.fuel("chaos"));
        assertEquals(1_472, chaos.amount(view.getInt("FuelMask"), view.getString("FuelProfile")));
        assertEquals(java.util.Set.of("chaos"), view.getCompound("RegisteredFuels").getAllKeys());
        assertEquals(manual.cwu(false), view.getLong("GenerationCWU"));
        assertEquals(plasma.cwu(false), view.getLong("PlasmaCWU"));
        assertEquals(manual.cwu(false), view.getLong("CalculationCWU"));
    }

    @Test
    void stockUsesOnlyTheRemainingDiscountsAndNeverCountsThePaidBatchAgain() {
        var manual = FULL.tune("c");
        var plasma = manual.tune("g");
        var chaos = MillenniumFuel.find("chaos");
        long regular = manual.fuel(chaos.job()), tuned = plasma.fuel(chaos.job());
        assertEquals(1, MillenniumStock.jobsLeft(2944, tuned, regular, 0));
        assertEquals(1, MillenniumStock.jobsLeft(2944, tuned, regular, 1));
        assertEquals(2, MillenniumStock.jobsLeft(2944, tuned, regular, 2));
        assertEquals(2, MillenniumStock.jobsLeft(tuned + regular, tuned, regular, 1));
        assertEquals(0, MillenniumStock.jobsLeft(2944 - tuned, tuned, regular, 0));
        assertEquals(2, MillenniumStock.jobsLeft(2944, tuned, tuned, 0));
        assertEquals(-1, MillenniumStock.jobsLeft(-1, tuned, regular, 1));
        assertEquals(-1, MillenniumStock.jobsLeft(2944, 0, regular, 1));
        assertEquals(Long.MAX_VALUE, MillenniumStock.jobsLeft(Long.MAX_VALUE, 1, 1, 16));
        assertEquals(16 + (Long.MAX_VALUE - 16 * tuned) / regular,
                MillenniumStock.jobsLeft(Long.MAX_VALUE, tuned, regular, 16));
    }

    private static CompoundTag saved(MillenniumSchedule schedule) {
        var root = new CompoundTag();
        schedule.save(root);
        return root;
    }

    @Test
    void nativeRecipeTickRetainsTheBlockedSearchUntilItsNextLookup() throws Exception {
        var clock = new AtomicLong();
        var definition = MultiblockMachineDefinition.createDefinition(new ResourceLocation("gt_shanhai", "grid_retry_test"));
        var holder = (IMachineBlockEntity) Proxy.newProxyInstance(IMachineBlockEntity.class.getClassLoader(),
                new Class<?>[]{IMachineBlockEntity.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getRootStorage" -> null;
                    case "getDefinition" -> definition;
                    case "getOffsetTimer" -> clock.get();
                    default -> throw new AssertionError(method);
                });
        var controller = new MillenniumControllerMachine(holder);
        var plan = MillenniumControllerMachine.class.getDeclaredField("schedule");
        plan.setAccessible(true);
        var production = (MillenniumSchedule) plan.get(controller);
        // Substitute the recipe lookup only. GT decides whether to run it and when to unsubscribe.
        class GridLookup extends RecipeLogic {
            final TickableSubscription ticks = new TickableSubscription(this::serverTick);
            int searches;
            String result = "wireless_full";

            GridLookup() {
                super(controller);
                subscription = ticks;
            }

            @Override public void findAndHandleRecipe() {
                searches++;
                production.waiting(result);
            }
        }
        var lookup = new GridLookup();
        lookup.ticks.run();
        assertEquals(1, lookup.searches);
        assertTrue(lookup.ticks.isStillSubscribed());

        lookup.result = "idle";
        for (int tick = 1; tick < 5; tick++) {
            clock.set(tick);
            lookup.ticks.run();
        }
        assertEquals(1, lookup.searches);
        clock.set(5);
        lookup.ticks.run();
        assertEquals(2, lookup.searches);
        assertFalse(lookup.ticks.isStillSubscribed(), "An empty retry must release the native subscription");
    }

    @Test
    void automaticSearchRetriesExternalGridFailuresUntilAdmissionOrFuelRemoval() {
        var rod = new ResourceLocation(GENERATE + "draconium_antimatter_fuel_rod");
        assertFalse(schedule.keepSubscribing());
        for (String reason : List.of("wireless_full", "wireless_unavailable")) {
            schedule.waiting(reason);
            assertTrue(schedule.keepSubscribing(), reason);
            schedule.admitted(rod, FULL);
            assertFalse(schedule.keepSubscribing());
            schedule.waiting(reason);
            // An empty lookup clears the previous rejection if the fuel was removed.
            schedule.waiting("idle");
            assertFalse(schedule.keepSubscribing());
        }
        schedule.waiting("wireless_owner");
        assertFalse(schedule.keepSubscribing());
        assertTrue(schedule.command(add(rod.toString(), 1), 6, FULL));
        assertTrue(schedule.command(action("start"), 6, FULL));
        schedule.waiting("missing");
        assertTrue(schedule.keepSubscribing());
        schedule.admitted(rod, FULL);
        schedule.delivered(rod);
        assertFalse(schedule.keepSubscribing());
    }

    @Test
    void stoppedPlanStillReportsGridFailureOfPaidBatch() {
        assertTrue(schedule.command(add(GENERATE + "chaos", 1), 6, FULL));
        assertTrue(schedule.command(action("start"), 6, FULL));
        schedule.admitted(schedule.step().recipe(), FULL);
        var restored = MillenniumSchedule.load(saved(schedule), schedule.step().recipe(), 6, FULL);
        assertTrue(restored.matchesPaidDuration(2400));
        assertFalse(restored.matchesPaidDuration(960));
        assertTrue(schedule.command(action("stop"), 6, FULL));
        assertTrue(schedule.matchesPaidDuration(960));
        schedule.waiting("wireless_full");
        assertEquals("wireless_full", snapshot(schedule).getString("Reason"));
        assertEquals("paused", schedule.statusReason(false));
        schedule.waiting("running");
        assertEquals("queue_ready", snapshot(schedule).getString("Reason"));
    }

    @Test
    void tierTwoRodCanRunAutomaticallyOrInAnExplicitPlan() {
        String rod = GENERATE + "draconium_antimatter_fuel_rod";
        assertTrue(MillenniumProduction.AUTOMATIC.allows(new ResourceLocation(rod), 3, id -> true));
        assertTrue(schedule.automatic());
        assertEquals("queue_empty", snapshot(schedule).getString("Reason"));
        assertFalse(schedule.command(action("start"), 5, FULL));
        assertFalse(schedule.command(add(rod, 1), 2, FULL));
        assertTrue(schedule.command(add(rod, 1), 3, FULL));
        assertEquals("queue_ready", snapshot(schedule).getString("Reason"));
        assertNull(schedule.step());
        assertTrue(schedule.automatic());
        assertTrue(schedule.command(action("start"), 5, FULL));
        assertEquals("waiting", snapshot(schedule).getString("Reason"));
        for (String actual : List.of("missing", "wireless_owner", "wireless_full", "wireless_unavailable")) {
            schedule.waiting(actual);
            assertEquals(actual, snapshot(schedule).getString("Reason"));
            assertEquals("paused", schedule.statusReason(false));
        }
    }

    @Test
    void generatorPoliciesTradePowerForTimeAndRespectShellGates() {
        var helium = MillenniumFuel.find("helium");
        var oxygen = MillenniumFuel.find("oxygen");
        assertEquals(4_194_304L, helium.power("eco"));
        assertEquals(8_388_608L, helium.power("standard"));
        assertEquals(16_777_216L, helium.power("overdrive"));
        assertTrue(MillenniumProduction.fits(helium.power("overdrive"), 2L * 8_388_608));
        assertFalse(MillenniumProduction.fits(helium.power("overdrive"), 16_777_215));
        assertFalse(MillenniumProduction.fits(-1, Long.MAX_VALUE));
        assertTrue(MillenniumProduction.fits(0, 0));
        assertEquals(400, helium.duration("eco"));
        assertEquals(480, oxygen.duration("eco"));
        assertEquals(64, helium.duration("overdrive"));
        assertEquals(77, oxygen.duration("overdrive"));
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
    void eachGeneratorChecksGradeOnAdmissionStartAndReload() {
        for (var fuel : MillenniumFuel.ALL) {
            int grade = switch (fuel.tier()) {
                case 1 -> 1;
                case 2 -> 3;
                case 3 -> 5;
                case 4 -> 6;
                default -> throw new AssertionError(fuel);
            };
            assertTrue(MillenniumProduction.AUTOMATIC.allows(fuel.id(), grade, id -> true), fuel.job());
            assertFalse(MillenniumProduction.AUTOMATIC.allows(fuel.id(), grade - 1, id -> true), fuel.job());
            var automatic = new MillenniumSchedule();
            automatic.admitted(fuel.id(), FULL);
            var resumed = MillenniumSchedule.load(saved(automatic), fuel.id(), grade, FULL);
            assertTrue(resumed.automatic());
            assertNull(resumed.step());
            assertEquals(grade > 1, MillenniumSchedule.load(new CompoundTag(), fuel.id(), grade, FULL).damaged());
            var cmd = add(fuel.id().toString(), 2);
            var plan = new MillenniumSchedule();
            assertFalse(plan.command(cmd, grade - 1, FULL));
            assertTrue(plan.command(cmd, grade, FULL));
            assertFalse(plan.command(action("start"), grade - 1, FULL));
            assertTrue(plan.command(action("start"), grade, FULL));
            plan.admitted(fuel.id(), FULL);
            var disk = saved(plan);
            assertTrue(MillenniumSchedule.load(disk, fuel.id(), grade - 1, FULL).damaged());
            var restored = MillenniumSchedule.load(disk, fuel.id(), grade, FULL);
            assertTrue(restored.running());
            restored.delivered(fuel.id());
            assertEquals(1, snapshot(restored).getLong("Remaining"));
        }
        assertFalse(MillenniumProduction.AUTOMATIC.allows(new ResourceLocation(GENERATE + "compute_oxygen"), 6, id -> true));
        assertFalse(schedule.command(add(GENERATE + "raw_star_matter", 1), 6, FULL));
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
    void fusionOrderResumesWithTheFullSourcePathAndCountsDeliveryOnce() {
        String name = SYNTHESIZE + "fusion/gtceu/fusion_reactor/" + "long_path_".repeat(6) + "europium";
        var id = new ResourceLocation(name);
        assertTrue(schedule.command(add(name, 2), 1, MillenniumTech.empty()));
        assertTrue(schedule.command(action("start"), 1, MillenniumTech.empty()));
        schedule.admitted(id, MillenniumTech.empty());
        var restored = MillenniumSchedule.load(saved(schedule), id, 1, MillenniumTech.empty());
        assertEquals(id, restored.step().recipe());
        restored.delivered(id);
        restored.delivered(id);
        assertEquals(1, snapshot(restored).getLong("Remaining"));
        assertFalse(schedule.command(add(name + "a".repeat(256), 1), 1, FULL));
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
            assertEquals("paused", plan.statusReason(false));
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
    void loadSamplingKeepsShortJobsWithoutConsumingTheTerminalReadout() {
        var sample = new MillenniumOutputSample();
        sample.record(21, 8_388_608, 64);
        sample.record(22, 0, Long.MAX_VALUE);
        sample.synthesizing(1, 2);
        assertEquals(StellarLoad.production(8_388_608, Long.MAX_VALUE, .625f, 192), sample.drain(192));
        assertSame(StellarLoad.NONE, sample.drain(0));
        var view = new CompoundTag();
        sample.read(view, 23);
        assertEquals(Long.MAX_VALUE, view.getLong("CurrentCwu"));
        sample.synthesizing(1, 1);
        assertEquals(1, sample.drain(0).synthesis());
    }

    @Test
    void rollingProductionKeepsOnlyCompletedTicksAndNeverDoubleCountsARepeatedRead() {
        var sample = new MillenniumOutputSample();
        var energy = java.math.BigInteger.TEN.pow(60);
        sample.begin(10);
        var view = new CompoundTag();
        sample.readWindow(view, 10);
        assertFalse(view.contains("WindowTicks"));
        sample.record(10, 8192, 64);
        sample.readWindow(view, 11);
        assertEquals(1, view.getInt("WindowTicks"));
        assertEquals("8192", view.getString("WindowEU"));
        for (int tick = 11; tick <= 30; tick++) sample.record(tick, 0, Long.MAX_VALUE, energy);
        sample.readWindow(view, 30);
        assertEquals(20, view.getInt("WindowTicks"));
        assertEquals(energy.multiply(java.math.BigInteger.valueOf(19)).add(java.math.BigInteger.valueOf(8192)).toString(),
                view.getString("WindowEU"));
        sample.drain(0);
        sample.readWindow(view, 31);
        sample.readWindow(view, 31);
        assertEquals(energy.multiply(java.math.BigInteger.valueOf(20)).toString(), view.getString("WindowEU"));
        assertEquals(java.math.BigInteger.valueOf(Long.MAX_VALUE).multiply(java.math.BigInteger.valueOf(20)).toString(),
                view.getString("WindowCwu"));
        sample.readWindow(view, 50);
        assertEquals(energy.toString(), view.getString("WindowEU"));
        sample.readWindow(view, 51);
        assertEquals("0", view.getString("WindowEU"));
        sample.begin(60);
        sample.readWindow(view, 61);
        assertEquals("0", view.getString("WindowCwu"));
        assertEquals(1, view.getInt("WindowTicks"));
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
