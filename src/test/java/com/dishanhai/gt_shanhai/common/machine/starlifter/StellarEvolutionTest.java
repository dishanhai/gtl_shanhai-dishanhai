package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static java.math.BigInteger.ONE;
import static java.math.BigInteger.ZERO;
import static org.junit.jupiter.api.Assertions.*;

class StellarEvolutionTest {
    @Test
    void legacyStarIndexMigratesToStableIdEvenWhenProfilesAreReordered() throws Exception {
        var original = defaults();
        var reordered = new java.util.ArrayList<>(original.starTypes());
        java.util.Collections.swap(reordered, 1, 2);
        var rules = new StellarEvolutionRules(original.tiers(), original.depths(), original.stages(),
                original.technologies(), original.energyPermille(), original.researchPermille(), reordered,
                original.nodeSynergyPercent());
        var world = new CompoundTag();
        world.putInt("Schema", 1);
        var entry = new CompoundTag();
        UUID id = UUID.randomUUID();
        entry.putUUID("Id", id);
        entry.putUUID("Owner", UUID.randomUUID());
        entry.putInt("Type", 1);
        var layers = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < StellarReserve.DEPTHS; i++) layers.add(net.minecraft.nbt.StringTag.valueOf("100"));
        entry.put("Original", layers);
        entry.put("Remaining", layers.copy());
        var stars = new net.minecraft.nbt.ListTag();
        stars.add(entry);
        world.put("Stars", stars);

        var data = StellarEvolutionSavedData.load(world);
        var star = data.star(id);
        assertEquals("yellow_dwarf", star.typeId());
        assertEquals(2, star.requiredStage(rules));
        assertEquals(BigInteger.valueOf(1000), star.researchFactor(rules));
        assertEquals(Integer.MAX_VALUE, star.requiredStage(new StellarEvolutionRules(original.tiers(),
                original.depths(), original.stages(), original.technologies())));
        var saved = data.save(new CompoundTag());
        assertEquals(2, saved.getInt("Schema"));
        assertEquals("yellow_dwarf", StellarEvolutionSavedData.load(saved).star(id).typeId());
    }

    @Test
    void ceremonyReceiptsCaptureRealBlocksAndOnlySuccessfulPromotions() throws Exception {
        var rules = defaults();
        var records = new CompoundTag();
        assertTrue(StellarEvolutionTerminalData.certify(records, rules, structure(1), 0, 0, 20));
        assertEquals(java.util.Set.of("1"), records.getAllKeys());
        assertFalse(StellarEvolutionTerminalData.certify(records, rules, structure(1), 3, 3, 30));
        assertTrue(StellarEvolutionTerminalData.certify(records, rules, structure(4), 13, 13, 40));
        assertEquals(4, records.size());
        assertEquals(20, records.getCompound("1").getLong("tick"));
        var fourth = records.getCompound("4");
        assertEquals(12, fourth.getInt("gate"));
        assertEquals(13, fourth.getInt("operating"));
        assertEquals(90, fourth.getInt("coverage"));
        var firstRole = fourth.getList("roles", 10).getCompound(0);
        assertEquals(firstRole.getIntArray("counts")[3], firstRole.getInt("qualified"));
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.TEN.pow(40), ZERO, ZERO),
                13, Map.of("stage_14", 1), 6);
        assertFalse(progress.promote(rules, structure(3), 6));
        assertTrue(progress.promotions().isEmpty());
        assertTrue(progress.promote(rules, structure(4), 6));
        var receipt = progress.promotions().getCompound("14");
        assertEquals(Long.MAX_VALUE, receipt.getLong("capacity"));
        assertEquals(rules.stages().get(13).parallel(), receipt.getLong("previousCap"));
        assertEquals(rules.stages().getLast().cost().toString(), receipt.getString("cost"));
        assertEquals(13, receipt.getInt("previousOperating"));
    }

    @Test
    void detailedParallelEvaluationMatchesProductionAndPreservesExactUnclippedCapacity() throws Exception {
        var rules = defaults();
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(), 14,
                Map.of("infinite_parallel", 63, "basic_parallel", 1), 0);
        var structure = structure(4);
        var trace = new StellarEvaluationTrace();
        assertEquals(StellarEvolutionRuntime.theoretical(rules, progress, structure, 14),
                StellarEvolutionRuntime.theoretical(rules, progress, structure, 14, trace));
        assertEquals(ONE.shiftLeft(64), trace.unclippedMultiplier());
        var stageLimit = trace.steps().stream().filter(step -> step.key().equals("stage_limit")).findFirst().orElseThrow();
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE), stageLimit.output());
        assertTrue(stageLimit.input().compareTo(stageLimit.output()) > 0);
    }

    @Test
    void defaultTwelveRequiresTwelvePromotionTechnologiesAndTierFourToOperate() throws Exception {
        var rules = defaults();
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.TEN.pow(40), ZERO, ZERO),
                0, Map.of(), 0);
        var tiers = structure(4);
        for (int target = 1; target <= 12; target++) {
            var technology = rules.stages().get(target).prerequisite();
            assertEquals(1, progress.research(rules, tiers, technology, 1, progress.revision()));
            assertTrue(progress.promote(rules, tiers, progress.revision()));
        }
        assertEquals(12, progress.technologies().size());
        assertEquals(12, progress.stage());
        assertEquals(12, progress.operatingStage(rules, tiers));
        assertEquals(3, progress.operatingStage(rules, structure(1)));
        var start = new StellarEvolutionProgress();
        var grant = StellarLegacyReward.plan(StellarLegacyReward.Tier.SINGULARITY, rules, start, new java.util.Random(17));
        var inherited = start.withLegacy(grant);
        for (int stage = 1; stage <= inherited.stage(); stage++) {
            assertTrue(inherited.level(rules.stages().get(stage).prerequisite()) > 0);
        }
    }

    @Test
    void promotionRequiresPriorResearchAndCertifiedStructureAndRestoresWithoutPayment() {
        var rules = new StellarEvolutionRules(
                List.of(16L, 256L, 4096L, 65_536L), List.of(10, 25, 35, 30),
                List.of(new StellarEvolutionRules.Stage(1, 0, 64, ZERO, 1, ""),
                        new StellarEvolutionRules.Stage(2, 50, 1024, BigInteger.TEN, 4, "fabrication")),
                Map.of("fabrication", new StellarEvolutionRules.Technology(0, 1, ONE, List.of(), 0, "parallel", 2)));
        var data = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.valueOf(100), ZERO, ZERO), 0, Map.of(), 0);
        var tierOne = structure(1);
        var tierTwo = structure(2);
        assertFalse(data.promote(rules, tierTwo, 0));
        assertEquals(1, data.research(rules, tierOne, "fabrication", 1, 0));
        assertEquals(0, data.research(rules, tierOne, "fabrication", 1, 0));
        assertFalse(data.promote(rules, tierOne, 1));
        assertTrue(data.promote(rules, tierTwo, 1));
        assertEquals(1, data.operatingStage(rules, tierTwo));
        assertEquals(0, data.operatingStage(rules, tierOne));
        assertEquals(1, data.operatingStage(rules, tierTwo));
        assertEquals(BigInteger.valueOf(89), data.ledger().available());
    }

    @Test
    void geometricResearchPurchaseMatchesIndividualCostsAndUsesExactBounds() {
        var tech = new StellarEvolutionRules.Technology(0, 1, BigInteger.valueOf(3), List.of(), 2, "parallel", 2);
        assertEquals(BigInteger.valueOf(21), tech.cost(0, 3));
        assertEquals(BigInteger.valueOf(84), tech.cost(2, 3));
        assertEquals(2, tech.affordable(0, 99, BigInteger.valueOf(20)));
        assertEquals(3, tech.affordable(0, 99, BigInteger.valueOf(21)));
        assertEquals(1024, tech.affordable(0, Integer.MAX_VALUE, ONE.shiftLeft(1024).subtract(ONE).multiply(BigInteger.valueOf(3))));
    }

    @Test
    void certificationAndProjectionUseTheSameRoundedThreshold() throws Exception {
        var rules = defaults();
        var stage = rules.stages().get(12);
        var tiers = new StellarStructureTiers();
        for (var role : StellarStructureTiers.Role.values()) {
            for (int block = 0; block < 11; block++) tiers.add(role, block < 9 ? 4 : 3);
        }
        for (var role : StellarStructureTiers.Role.values()) assertEquals(1, tiers.missing(role, stage));
        assertFalse(tiers.certifies(stage));
        assertTrue(tiers.upgraded(4, 90).certifies(stage));
        assertFalse(tiers.upgraded(4, 90).certifies(rules.stages().getLast()));
        assertEquals(63, StellarEvolutionProgress.usefulParallelLevels(1, Long.MAX_VALUE, 2));
        assertEquals(0, StellarEvolutionProgress.usefulParallelLevels(Long.MAX_VALUE, Long.MAX_VALUE, 2));
    }

    @Test
    void previewKeepsProgressUntouchedAndDistinguishesStructureCapsFromResearch() throws Exception {
        var rules = defaults();
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.TEN, ZERO, ZERO),
                0, Map.of(), 0);
        var tiers = structure(1);
        var parallel = StellarEvolutionTerminalData.comparison(rules, progress, tiers, null, "basic_parallel");
        var row = parallel.getList("rows", 10).getCompound(0);
        assertEquals("16", row.getString("before"));
        assertEquals("32", row.getString("after"));
        assertEquals(0, progress.level("basic_parallel"));
        assertEquals(BigInteger.TEN, progress.ledger().available());

        var fabrication = StellarEvolutionTerminalData.comparison(rules, progress, tiers, null, "fabrication_2");
        assertTrue(fabrication.getBoolean("conditional"));
        assertEquals("2", fabrication.getList("rows", 10).getCompound(0).getString("after"));
        assertEquals(16_777_216L, fabrication.getList("promotions", 10).getCompound(0).getLong("capacity"));
        var artificial = StellarEvolutionTerminalData.comparison(rules, progress, tiers, null, "artificial_stars");
        assertTrue(artificial.getBoolean("afterPermission"));
        assertFalse(artificial.getBoolean("operationActive"));
        var certified = new StellarEvolutionProgress(new StellarResearchLedger(), 14,
                Map.of("infinite_parallel", 63, "infinite_network", 24), 0);
        var capped = StellarEvolutionTerminalData.comparison(rules, certified, structure(4), null, "infinite_parallel");
        assertTrue(capped.getBoolean("capped"));
        assertEquals(Long.toString(Long.MAX_VALUE), capped.getList("rows", 10).getCompound(0).getString("after"));
        var network = StellarEvolutionTerminalData.comparison(rules, certified, structure(4), null, "infinite_network");
        assertEquals("256", network.getList("rows", 10).getCompound(0).getString("before"));
        assertEquals("256", network.getList("rows", 10).getCompound(0).getString("after"));
    }

    @Test
    void basicParallelStillReportsTheGainWhenT0ClipsBothPredictionsTo64() throws Exception {
        var rules = defaults();
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(), 0, Map.of(), 0);
        var tiers = new StellarStructureTiers();
        for (var role : StellarStructureTiers.Role.values()) {
            for (int i = 0; i < 4; i++) tiers.add(role, 1);
        }
        var comparison = StellarEvolutionTerminalData.comparison(rules, progress, tiers, null, "basic_parallel", true);
        var rows = comparison.getList("rows", 10);
        assertEquals("64", rows.getCompound(0).getString("before"));
        assertEquals("64", rows.getCompound(0).getString("after"));
        assertEquals("parallel_before_stage_limit", rows.getCompound(1).getString("key"));
        assertEquals("128", rows.getCompound(1).getString("after"));
        assertEquals("64", comparison.getString("parallelClipped"));
        assertEquals("64", comparison.getString("parallelStageCap"));
        assertEquals(0, progress.level("basic_parallel"));
    }

    @Test
    void settlementPrioritizesRealResearchFactorsOrWideReserve() {
        var small = new StellarReserve(ONE.shiftLeft(90));
        var large = new StellarReserve(ONE.shiftLeft(95));
        var targets = List.of(new StellarBatchLedger.Target(small, 4, BigInteger.TEN),
                new StellarBatchLedger.Target(large, 4, ONE));
        var recipe = new StellarBatchLedger.Recipe<>(Map.of("water", ONE), Map.of("matter", ONE), ONE, ONE, StellarResearchLedger.SCALE);
        var research = new StellarResearchLedger();
        var account = new StellarBatchLedger<>(Map.of("water", BigInteger.TEN), Map.of(), BigInteger.TEN, 0);
        assertEquals(2, account.execute(1, recipe, 2, 2, BigInteger.TEN, targets, research, StellarStarPriority.RESEARCH).parallel());
        assertEquals(BigInteger.TWO, small.extracted());
        assertEquals(ZERO, large.extracted());
        assertEquals(BigInteger.valueOf(20), research.available());
        assertEquals(2, account.execute(2, recipe, 2, 2, BigInteger.TEN, targets, research, StellarStarPriority.RESERVE).parallel());
        assertEquals(BigInteger.TWO, large.extracted());
        assertEquals(BigInteger.valueOf(22), research.available());
    }

    @Test
    void alternateHarvestsKeepTheCanonicalRecipeAndValidateStageGates() {
        var survey = new ResourceLocation("gt_shanhai", "stellar_deconstruction/survey");
        var json = JsonParser.parseString("{\"harvest_recipes\": {\"gt_shanhai:stellar_deconstruction/survey\": 6}}").getAsJsonObject();
        var recipes = StellarEvolutionConfig.parseHarvests(json, 15);
        assertEquals(0, recipes.get(StellarHarvestRecipe.ID));
        assertEquals(6, recipes.get(survey));
        assertThrows(IllegalArgumentException.class, () -> StellarEvolutionConfig.parseHarvests(json, 5));
    }

    @Test
    void queueSkipsLockedOrdersAndRestoresPriorityWithResearchRevision() throws Exception {
        var rules = defaults();
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.TEN, ZERO, ZERO), 0, Map.of(), 0);
        var tiers = structure(1);
        assertTrue(progress.changeQueue(rules, "stage_2", 1, false, 0));
        assertTrue(progress.changeQueue(rules, "basic_parallel", 1, false, 1));
        assertFalse(progress.changeQueue(rules, "basic_parallel", 1, true, 1));
        assertFalse(progress.setQueuePaused(true, 1));
        assertTrue(progress.setQueuePaused(true, 2));
        assertFalse(progress.processQueue(rules, tiers));
        assertEquals(2, progress.queue().size());
        assertEquals(BigInteger.TEN, progress.ledger().available());
        assertTrue(progress.setQueuePaused(false, 3));
        assertTrue(progress.processQueue(rules, tiers));
        assertEquals(1, progress.level("basic_parallel"));
        assertEquals(List.of(new StellarEvolutionProgress.ResearchOrder("stage_2", 1)), progress.queue());
        assertEquals(BigInteger.valueOf(5), progress.ledger().available());
        assertFalse(progress.processQueue(rules, tiers));
    }

    @Test
    void legacyWeightsAndT0AscensionKeepResearchSeparateFromOperatingStage() throws Exception {
        var rules = defaults();
        var tiers = StellarLegacyReward.Tier.values();
        int cumulative = 0;
        for (var tier : tiers) {
            assertEquals(tier, StellarLegacyReward.Tier.at(cumulative));
            cumulative += tier.getWeight();
            assertEquals(tier, StellarLegacyReward.Tier.at(cumulative - 1));
        }
        assertEquals(1_000_000, cumulative);
        assertEquals(StellarLegacyReward.Tier.SINGULARITY, StellarLegacyReward.Tier.at(999_998));
        assertEquals(StellarLegacyReward.Tier.ASCENSION, StellarLegacyReward.Tier.at(999_999));
        var start = new StellarEvolutionProgress();
        var random = new java.util.Random(17);
        for (var tier : tiers) assertTrue(StellarLegacyReward.plan(tier, rules, start, random).benefits(0));
        var grant = StellarLegacyReward.plan(StellarLegacyReward.Tier.ASCENSION, rules, start, random);
        var awarded = start.withLegacy(grant);
        assertEquals(14, awarded.stage());
        assertEquals(3, awarded.operatingStage(rules, structure(1)));
        assertEquals(Long.MAX_VALUE, rules.stages().get(awarded.stage()).parallel());
        assertEquals(0, awarded.level("infinite_parallel"));
        assertEquals(ZERO, awarded.ledger().available());
        for (var tech : rules.technologies().entrySet()) {
            if (tech.getValue().growth() == 0) assertEquals(1, awarded.level(tech.getKey()), tech.getKey());
        }
        var repeat = StellarLegacyReward.plan(StellarLegacyReward.Tier.ORDINARY, rules, awarded, random);
        assertTrue(repeat.points().signum() > 0);
        assertEquals(14, repeat.stage());
        assertTrue(repeat.technologies().isEmpty());
    }

    @Test
    void legacyPendingRecordKeepsExactRollAndSchedulerDeduplicatesControllers() throws Exception {
        var rules = defaults();
        var world = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("minecraft", "overworld"));
        var controller = GlobalPos.of(world, new BlockPos(1, 64, 1));
        var other = GlobalPos.of(world, new BlockPos(2, 64, 1));
        var owner = UUID.randomUUID();
        var scheduler = new StellarLegacySchedule();
        scheduler.offer(owner, controller, 0);
        scheduler.offer(owner, controller, 0);
        scheduler.offer(owner, other, 0);
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        scheduler.drain(0, 1200, (player, sources) -> {
            assertEquals(owner, player);
            assertEquals(2, sources.size());
            calls.incrementAndGet();
            return StellarLegacySchedule.Outcome.SEARCHED;
        });
        scheduler.offer(owner, other, 1199);
        scheduler.drain(1199, 1200, (player, sources) -> {
            fail("Same player must still be cooling down");
            return StellarLegacySchedule.Outcome.INELIGIBLE;
        });
        assertEquals(1, calls.get());
        var start = new StellarEvolutionProgress();
        var reward = StellarLegacyReward.plan(StellarLegacyReward.Tier.SINGULARITY, rules, start, new java.util.Random(1));
        var pending = new StellarLegacyRecord(owner, UUID.randomUUID(), new ResourceLocation("minecraft", "villager"), other,
                controller, owner, StellarLegacyReward.Tier.SINGULARITY, 0, 64L, rules.stages().get(13).parallel(), reward, 42, 1, false);
        assertEquals(pending, StellarLegacyRecord.load(pending.save()));
        assertEquals(pending.committed(), StellarLegacyRecord.load(pending.committed().save()));
        assertTrue(StellarLegacy.within(net.minecraft.world.phys.Vec3.ZERO, new net.minecraft.world.phys.Vec3(0, 150, 0)));
        assertFalse(StellarLegacy.within(net.minecraft.world.phys.Vec3.ZERO, new net.minecraft.world.phys.Vec3(0, 150, 1)));
    }

    @Test
    void legacyRestartsFromDurableRollAndAppliesTheSameGrantOnce(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        var rules = defaults();
        var dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("minecraft", "overworld"));
        var location = GlobalPos.of(dimension, new BlockPos(16, 64, 16));
        var owner = UUID.randomUUID();
        var saved = new StellarEvolutionSavedData();
        saved.claim(location, location, owner, 7, 0, rules);
        var earned = BigInteger.valueOf(17);
        var reward = new StellarLegacyReward.Grant(14, List.of("stage_1"), earned);
        var decision = new StellarLegacyRecord(owner, UUID.randomUUID(), new ResourceLocation("minecraft", "villager"),
                location, location, owner, StellarLegacyReward.Tier.ASCENSION, 0, 64, Long.MAX_VALUE, reward, 16, 0, false);
        var file = dir.resolve("gt_shanhai_stellar_evolution.dat");
        assertTrue(saved.prepareLegacy(file, decision));
        var restarted = StellarEvolutionSavedData.load(net.minecraft.nbt.NbtIo.readCompressed(file.toFile()).getCompound("data"));
        assertEquals(decision, restarted.legacy(owner));
        assertEquals(ZERO, restarted.progress(owner).ledger().available());
        assertFalse(restarted.prepareLegacy(file, decision.committed()));
        assertTrue(restarted.finishLegacy(file, owner));
        var recovered = StellarEvolutionSavedData.load(net.minecraft.nbt.NbtIo.readCompressed(file.toFile()).getCompound("data"));
        assertEquals(decision.committed(), recovered.legacy(owner));
        assertEquals(earned, recovered.progress(owner).ledger().available());
        assertEquals(14, recovered.progress(owner).stage());
        assertFalse(recovered.finishLegacy(file, owner));
        assertEquals(earned, recovered.progress(owner).ledger().available());
    }

    @Test
    void rejectsCircularOrUnavailablePromotionPrerequisites() {
        var start = new StellarEvolutionRules.Stage(1, 0, 64, ZERO, 1, "");
        var next = new StellarEvolutionRules.Stage(2, 50, 1024, BigInteger.TEN, 4, "required");
        var stages = List.of(start, next);
        var tiers = List.of(16L, 256L, 4096L, 65_536L);
        var depths = List.of(10, 25, 35, 30);
        var cycle = new StellarEvolutionRules.Technology(0, 1, ONE, List.of("required"), 0, "fabrication", 1);
        var deadlock = new StellarEvolutionRules.Technology(1, 2, ONE, List.of(), 0, "fabrication", 1);
        assertThrows(IllegalArgumentException.class,
                () -> new StellarEvolutionRules(tiers, depths, stages, Map.of("required", cycle)));
        assertThrows(IllegalArgumentException.class,
                () -> new StellarEvolutionRules(tiers, depths, stages, Map.of("required", deadlock)));
    }

    @Test
    void bundledRulesReachOmegaAndRetainSavedOwnersAndStarReserves() throws Exception {
        var rules = defaults();
        assertEquals(15, rules.stages().size());
        assertEquals(Long.MAX_VALUE, rules.stages().getLast().parallel());
        assertEquals(List.of(16L, 256L, 4096L, 65_536L), rules.tiers());
        var dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("minecraft", "overworld"));
        var first = GlobalPos.of(dimension, new BlockPos(4, 64, 4));
        var second = GlobalPos.of(dimension, new BlockPos(32, 64, 4));
        var owner = UUID.fromString("be3a79e4-50ed-4f2d-9fd5-7c2526f6fa03");
        var data = new StellarEvolutionSavedData();
        var site = data.claim(first, second, owner, 42, 17, rules);
        var neighbor = data.claim(second, second, owner, 42, 17, rules);
        assertEquals(site.home, neighbor.home);
        assertEquals(BigInteger.valueOf(17), data.star(site.home).reserve().extracted());
        var amount = BigInteger.TEN.pow(40);
        data.progress(owner).ledger().credit(amount.multiply(StellarResearchLedger.SCALE).add(ONE));
        var old = StellarEvolutionSavedData.load(data.save(new CompoundTag()));
        assertFalse(old.progress(owner).queuePaused());
        assertTrue(data.progress(owner).setQueuePaused(true, data.progress(owner).revision()));
        site.stock.depositEnergy(Long.MAX_VALUE);
        site.stock.depositEnergy(Long.MAX_VALUE);
        site.progress = 80;
        site.controllerTier = 2;
        var reload = StellarEvolutionSavedData.load(data.save(new CompoundTag()));
        assertEquals(site.home, reload.site(first).home);
        assertEquals(site.home, reload.site(second).home);
        assertEquals(80, reload.site(first).progress);
        assertEquals(2, reload.site(first).controllerTier);
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.TWO), reload.site(first).stock.energy());
        assertEquals(BigInteger.valueOf(17), reload.star(site.home).reserve().extracted());
        assertEquals(amount, reload.progress(owner).ledger().available());
        assertEquals(ONE, reload.progress(owner).ledger().remainder());
        assertTrue(reload.progress(owner).queuePaused());
        assertFalse(reload.canConnect(site.home, UUID.randomUUID(), 0, rules));
    }

    private static StellarEvolutionRules defaults() throws Exception {
        try (var input = new InputStreamReader(java.util.Objects.requireNonNull(
                StellarEvolutionTest.class.getResourceAsStream("/data/gt_shanhai/star_lifter/evolution.json")),
                StandardCharsets.UTF_8)) {
            return StellarEvolutionConfig.parse(JsonParser.parseReader(input).getAsJsonObject());
        }
    }

    private static StellarStructureTiers structure(int tier) {
        var structure = new StellarStructureTiers();
        for (var role : StellarStructureTiers.Role.values()) structure.add(role, tier);
        return structure;
    }
}
