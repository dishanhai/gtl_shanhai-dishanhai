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
    void configuredReserveCostControlsPredictionAndSettlement() throws Exception {
        var json = defaultJson();
        assertEquals(StellarReserveCost.DEFAULT, StellarEvolutionConfig.parse(json).reserveCost());
        json.remove("reserve_cost_bands");
        assertEquals(StellarReserveCost.DEFAULT, StellarEvolutionConfig.parse(json).reserveCost());
        json.add("reserve_cost_bands", JsonParser.parseString("[]"));
        assertEquals(100, StellarEvolutionConfig.parse(json).reserveCost().percent(Long.MAX_VALUE));
        json.add("reserve_cost_bands", JsonParser.parseString("""
                [{"min_parallel":"5","multiplier_percent":150},{"min_parallel":"8","multiplier_percent":175}]
                """));
        var cost = StellarEvolutionConfig.parse(json).reserveCost();
        var recipe = new StellarBatchLedger.Recipe<String>(Map.of(), Map.of("matter", ONE), ONE, ONE,
                StellarResearchLedger.SCALE, cost);
        var stock = new StellarBatchLedger<String>(Map.of(), Map.of(), BigInteger.TEN, 0);
        var reserve = new StellarReserve(BigInteger.valueOf(130));
        var targets = List.of(new StellarBatchLedger.Target(reserve, 1));
        var points = new StellarResearchLedger();
        var quote = stock.predict(recipe, 10, 1, BigInteger.TEN, targets, points, StellarStarPriority.BALANCED);
        assertEquals(7, quote.reserve());
        assertEquals(7, quote.result().parallel());
        assertEquals(BigInteger.valueOf(11), quote.result().extracted());
        assertEquals(quote.result(), stock.execute(1, recipe, 10, BigInteger.TEN, targets, points));
        assertEquals(BigInteger.valueOf(11), reserve.extracted());
        assertEquals(BigInteger.valueOf(7), points.available());
    }

    @Test
    void invalidReserveCostBandsAreRejected() throws Exception {
        var json = defaultJson();
        for (var bands : List.of(
                "[{\"min_parallel\":1,\"multiplier_percent\":105}]",
                "[{\"min_parallel\":2,\"multiplier_percent\":99}]",
                "[{\"min_parallel\":2,\"multiplier_percent\":110},{\"min_parallel\":2,\"multiplier_percent\":115}]",
                "[{\"min_parallel\":3,\"multiplier_percent\":110},{\"min_parallel\":2,\"multiplier_percent\":115}]",
                "[{\"min_parallel\":2,\"multiplier_percent\":115},{\"min_parallel\":3,\"multiplier_percent\":110}]",
                "[{\"min_parallel\":2,\"multiplier_percent\":105.5}]",
                "[{\"min_parallel\":9223372036854775808,\"multiplier_percent\":105}]")) {
            json.add("reserve_cost_bands", JsonParser.parseString(bands));
            assertThrows(RuntimeException.class, () -> StellarEvolutionConfig.parse(json), bands);
        }
    }

    @Test
    void personnelProjectionKeepsAccountEvidenceIsolatedAcrossWorldReload() throws Exception {
        var rules = defaults();
        var dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("minecraft", "overworld"));
        var first = GlobalPos.of(dimension, new BlockPos(1, 64, 0));
        var second = GlobalPos.of(dimension, new BlockPos(2, 64, 0));
        var employee = UUID.randomUUID();
        var oldEmployee = UUID.randomUUID();
        var data = new StellarEvolutionSavedData();
        var certified = data.claim(first, first, employee, 7, 0, rules);
        data.claim(second, second, oldEmployee, 7, 0, rules);
        var nodes = new CompoundTag();
        var result = new CompoundTag();
        result.put("passed", new CompoundTag());
        nodes.put("cert_foundation", result);
        nodes.put("cert_power", new CompoundTag());
        certified.certifications.put("Nodes", nodes);

        var saved = data.save(new CompoundTag());
        var sites = saved.getList("Sites", 10);
        sites.getCompound(0).putLong("Sequence", 1);
        sites.getCompound(0).putInt("HighestSettledStage", rules.stages().size() - 1);
        sites.getCompound(1).putLong("Sequence", 1);
        var reopened = StellarEvolutionSavedData.load(saved);
        var current = reopened.personnelEvidence(employee, rules);
        assertEquals(first, current.site());
        assertTrue(current.started());
        assertTrue(current.finalStageSettled());
        assertEquals(java.util.Set.of("cert_foundation"), current.certifications());

        var migrated = reopened.personnelEvidence(oldEmployee, rules);
        assertEquals(second, migrated.site());
        assertTrue(migrated.started());
        assertFalse(migrated.finalStageSettled());
        assertTrue(migrated.certifications().isEmpty());
        assertNull(reopened.personnelEvidence(UUID.randomUUID(), rules));
    }

    @Test
    void newHomeReserveHasRoomForEarlyResearchAfterMaximumDefaultLegacyUse() throws Exception {
        var rules = defaults();
        var dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("minecraft", "overworld"));
        for (int index = 0; index < 16; index++) {
            var position = GlobalPos.of(dimension, new BlockPos(index, 64, 0));
            var data = new StellarEvolutionSavedData();
            var site = data.claim(position, position, UUID.randomUUID(), 7, 144_000, rules);
            var reserve = data.star(site.home).reserve();
            assertTrue(reserve.original().compareTo(BigInteger.valueOf(187_500_000)) >= 0);
            assertTrue(reserve.original().compareTo(BigInteger.valueOf(337_500_000)) < 0);
            assertEquals(BigInteger.valueOf(144_000), reserve.extracted());
            assertTrue(reserve.accessible(1).compareTo(BigInteger.valueOf(18_606_000)) >= 0);
        }
        for (int index = 1; index < rules.starTypes().size(); index++) {
            assertTrue(rules.starTypes().get(index).minReserve().compareTo(rules.starTypes().get(index - 1).maxReserve()) > 0);
        }
        assertTrue(rules.starTypes().getLast().minReserve().compareTo(BigInteger.valueOf(Long.MAX_VALUE)) > 0);
    }

    @Test
    void legacyDefaultStarMigrationPreservesLayersAndLeavesCustomAndArtificialStarsIntact() throws Exception {
        var rules = defaults();
        var oldTypes = new java.util.ArrayList<>(rules.starTypes());
        oldTypes.set(0, new StellarEvolutionRules.StarType("red_dwarf", 0, BigInteger.TEN.pow(24), BigInteger.TEN.pow(26), ONE));
        var oldRules = new StellarEvolutionRules(rules.tiers(), rules.depths(), rules.stages(), rules.technologies(),
                rules.energyPermille(), rules.researchPermille(), oldTypes, rules.nodeSynergyPercent());
        var dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("minecraft", "overworld"));
        var position = GlobalPos.of(dimension, new BlockPos(23, 64, 25));
        var owner = UUID.randomUUID();
        var data = new StellarEvolutionSavedData();
        var site = data.claim(position, position, owner, 12, 0, oldRules);
        var before = data.star(site.home).reserve();
        before.extract(1, before.accessible(1));
        before.extract(2, before.accessible(2).divide(BigInteger.TWO));
        data.progress(owner).ledger().credit(StellarResearchLedger.SCALE);

        var tag = data.save(new CompoundTag());
        var allStars = tag.getList("Stars", net.minecraft.nbt.Tag.TAG_COMPOUND);
        var custom = allStars.getCompound(0).copy();
        UUID customId = UUID.randomUUID();
        custom.putUUID("Id", customId);
        custom.putLong("Seed", custom.getLong("Seed") + 1);
        allStars.add(custom);
        var artificial = allStars.getCompound(0).copy();
        UUID artificialId = UUID.randomUUID();
        artificial.putUUID("Id", artificialId);
        artificial.putBoolean("Artificial", true);
        allStars.add(artificial);

        var loaded = StellarEvolutionSavedData.load(tag);
        assertEquals(1, loaded.rebalanceNaturalReserves(rules));
        var migrated = loaded.star(site.home).reserve();
        assertTrue(migrated.original().compareTo(rules.starTypes().getFirst().maxReserve()) < 0);
        assertEquals(ZERO, migrated.accessible(1));
        assertTrue(migrated.accessible(2).subtract(migrated.originalLayers().get(1).divide(BigInteger.TWO)).abs()
                .compareTo(ONE) <= 0);
        assertEquals(migrated.originalLayers().subList(2, 4), migrated.remainingLayers().subList(2, 4));
        assertEquals(before.original(), loaded.star(customId).reserve().original());
        assertEquals(before.original(), loaded.star(artificialId).reserve().original());
        assertEquals(ONE, loaded.progress(owner).ledger().available());

        var reopened = StellarEvolutionSavedData.load(loaded.save(new CompoundTag()));
        assertEquals(0, reopened.rebalanceNaturalReserves(rules));
        assertEquals(migrated.remainingLayers(), reopened.star(site.home).reserve().remainingLayers());
    }

    @Test
    void depletedLowTierDefaultsGainShallowReserveWithoutErasingPastExtraction() throws Exception {
        var rules = defaults();
        long seed = 42;
        var oldMinimums = List.of(2_000_000L, 20_000_000L, 200_000_000L);
        for (int index = 0; index < oldMinimums.size(); index++) {
            var minimum = BigInteger.valueOf(oldMinimums.get(index));
            var maximum = minimum.multiply(BigInteger.valueOf(3));
            var before = new StellarReserve(StellarReserve.naturalAmount(seed, minimum, maximum), rules.depths());
            before.extract(2, before.accessible(2));
            assertEquals(ZERO, before.accessible(2));

            var profile = rules.starTypes().get(index);
            var after = before.rebalanceDefault(seed, profile, rules.depths());
            assertEquals(before.extracted(), after.extracted());
            for (int layer = 0; layer < StellarReserve.DEPTHS; layer++) {
                assertEquals(before.originalLayers().get(layer).subtract(before.remainingLayers().get(layer)),
                        after.originalLayers().get(layer).subtract(after.remainingLayers().get(layer)));
            }
            var t6Cost = rules.stages().get(6).cost();
            assertTrue(after.accessible(2).compareTo(t6Cost.multiply(BigInteger.valueOf(6))) >= 0);
            assertSame(after, after.rebalanceDefault(seed, profile, rules.depths()));

            var customLayout = new StellarReserve(before.original(), List.of(20, 20, 30, 30));
            assertSame(customLayout, customLayout.rebalanceDefault(seed, profile, rules.depths()));
        }
    }

    @Test
    void expandedRedDwarfLosesOnlyUnminedReserveOnce() throws Exception {
        var rules = defaults();
        var profile = rules.starTypes().getFirst();
        long seed = 250059;
        var before = new StellarReserve(StellarReserve.naturalAmount(seed, BigInteger.valueOf(250_000_000),
                BigInteger.valueOf(450_000_000)), rules.depths());
        before.extract(1, BigInteger.valueOf(575_123));
        // Reconstruct the migrated screenshot ledger, with past extraction recorded in both open layers.
        var layers = new java.util.ArrayList<>(before.remainingLayers());
        layers.set(1, layers.get(1).subtract(BigInteger.valueOf(1_437_807)));
        before = new StellarReserve(before.originalLayers(), layers);

        var after = before.rebalanceDefault(seed, profile, rules.depths());
        assertEquals(BigInteger.valueOf(105_006_041), after.accessible(2));
        for (int layer = 0; layer < StellarReserve.DEPTHS; layer++) {
            assertEquals(before.originalLayers().get(layer).subtract(before.remainingLayers().get(layer)),
                    after.originalLayers().get(layer).subtract(after.remainingLayers().get(layer)));
        }
        var loaded = new StellarReserve(after.originalLayers(), after.remainingLayers());
        assertSame(loaded, loaded.rebalanceDefault(seed, profile, rules.depths()));
        var fresh = new StellarReserve(StellarReserve.naturalAmount(seed, profile.minReserve(),
                profile.maxReserve()), rules.depths());
        assertSame(fresh, fresh.rebalanceDefault(seed, profile, rules.depths()));
    }

    @Test
    void lowestRedDwarfCanSettleEnoughShallowResearchForT6WithReserveLeft() throws Exception {
        var rules = defaults();
        var star = rules.starTypes().getFirst();
        var reserve = new StellarReserve(star.minReserve(), rules.depths());
        reserve.extract(2, BigInteger.valueOf(2_012_930));
        var points = new StellarResearchLedger();
        points.credit(BigInteger.valueOf(639_746).multiply(StellarResearchLedger.SCALE));
        var t6Cost = rules.stages().get(6).cost();
        long missing = t6Cost.subtract(points.available()).longValueExact();
        var stock = new StellarBatchLedger<String>(Map.of(), Map.of(), BigInteger.valueOf(missing), 0);
        var recipe = new StellarBatchLedger.Recipe<String>(Map.of(), Map.of("matter", ONE), ONE, ONE,
                StellarResearchLedger.SCALE);
        var result = stock.execute(1, recipe, missing, BigInteger.valueOf(missing),
                List.of(new StellarBatchLedger.Target(reserve, rules.stages().get(5).tier(), star.researchFactor())), points);
        assertEquals(missing, result.parallel());
        assertEquals(t6Cost, points.available());
        assertTrue(reserve.accessible(2).compareTo(BigInteger.valueOf(53_000_000)) > 0);
    }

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
        world.put("Owners", new net.minecraft.nbt.ListTag());
        world.put("Sites", new net.minecraft.nbt.ListTag());
        world.put("Legacy", new net.minecraft.nbt.ListTag());

        var data = StellarEvolutionSavedData.load(world);
        var star = data.star(id);
        assertEquals("yellow_dwarf", star.typeId());
        assertEquals(2, star.requiredStage(rules));
        assertEquals(BigInteger.valueOf(1000), star.researchFactor(rules));
        assertEquals(Integer.MAX_VALUE, star.requiredStage(new StellarEvolutionRules(original.tiers(),
                original.depths(), original.stages(), original.technologies())));
        var saved = data.save(new CompoundTag());
        assertEquals(3, saved.getInt("Schema"));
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
                13, Map.of("stage_13", 1, "stage_14", 1), 6);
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
    void tracedParallelMatchesProductionAcrossOperatingStagesAndStructureTiers() throws Exception {
        var rules = defaults();
        var research = new StellarEvolutionProgress(new StellarResearchLedger(), 14,
                Map.of("basic_parallel", 1, "infinite_parallel", 63), 0);
        for (int tier = 1; tier <= 4; tier++) {
            var structure = structure(tier);
            for (int stage = -1; stage < rules.stages().size(); stage++) {
                var trace = new StellarEvaluationTrace();
                long production = StellarEvolutionRuntime.theoretical(rules, research, structure, stage);
                assertEquals(production, StellarEvolutionRuntime.theoretical(rules, research, structure, stage, trace));
                if (stage < 0) {
                    assertEquals(0, production);
                    assertTrue(trace.steps().isEmpty());
                } else {
                    assertEquals("hard_cap", trace.steps().getLast().key());
                    assertEquals(BigInteger.valueOf(production), trace.steps().getLast().output());
                }
            }
        }
    }

    @Test
    void t3ProtocolAndPromotionRequireEveryT2BranchTechnology() throws Exception {
        var rules = defaults();
        var tiers = structure(1);
        var advancement = rules.engineering().getNodes().get(StellarEngineeringCertification.INSTANCE.promotionId(3));
        var requirements = List.of("plasma_recovery", "matter_compression", "gravity_balance", "deep_prospecting");
        for (String missing : requirements) {
            var levels = new java.util.HashMap<>(Map.of("stage_1", 1, "stage_2", 1, "energy_coupling", 1,
                    "stellar_extraction", 1, "ring_synchronization", 1, "reserve_prospecting", 1));
            requirements.stream().filter(id -> !id.equals(missing)).forEach(id -> levels.put(id, 1));
            var budget = BigInteger.valueOf(16_000);
            var fresh = new StellarEvolutionProgress(new StellarResearchLedger(budget, ZERO, ZERO), 2, levels, 0);
            assertEquals(0, fresh.research(rules, tiers, "stage_3", 1, 0), missing);

            levels.put("stage_3", 1);
            var existing = new StellarEvolutionProgress(new StellarResearchLedger(budget, ZERO, ZERO), 2, levels, 0);
            assertFalse(new StellarEngineeringCertification.Assessment(rules.engineering(), rules.stages(),
                    new StellarEngineeringCertification.Inputs(existing, tiers, true, 1, true, true)).valid(advancement));
            var inherited = StellarLegacyReward.plan(StellarLegacyReward.Tier.HIGH, rules, existing, new java.util.Random(17));
            assertEquals(3, inherited.stage());
            assertEquals(List.of(missing), inherited.technologies());
            assertFalse(existing.promote(rules, tiers, 0), missing);
            assertEquals(2, existing.stage());
            assertEquals(budget, existing.ledger().available());
            assertEquals(0, existing.revision());
            assertTrue(existing.promotions().isEmpty());
            var alreadyPromoted = new StellarEvolutionProgress(new StellarResearchLedger(), 3, levels, 0);
            assertEquals(3, alreadyPromoted.operatingStage(rules, tiers));
            assertEquals(1, existing.research(rules, tiers, missing, 1, 0));
            assertEquals(1, existing.level("stage_3"));
            assertTrue(new StellarEngineeringCertification.Assessment(rules.engineering(), rules.stages(),
                    new StellarEngineeringCertification.Inputs(existing, tiers, true, 1, true, true)).valid(advancement));
            assertTrue(existing.promote(rules, tiers, existing.revision()));
            assertEquals(3, existing.stage());
            assertEquals(BigInteger.valueOf(1000), existing.ledger().available());
        }
    }

    @Test
    void middlePromotionsChargeReducedFeeSeparatelyFromTheirResearch() throws Exception {
        var rules = defaults();
        long[][] prices = {{7, 75_000_000L, 10_000_000L}, {8, 7_500_000_000L, 1_000_000_000L}};
        for (var price : prices) {
            int target = (int) price[0];
            var promotion = rules.stages().get(target);
            String topic = promotion.prerequisite();
            var required = rules.technologies().get(topic);
            assertEquals(BigInteger.valueOf(price[1]), promotion.cost());
            var researchFee = required.cost(0, 1);
            assertEquals(BigInteger.valueOf(price[2]), researchFee);
            var exact = promotion.cost().add(researchFee);
            var prior = Map.of(required.prerequisites().getFirst(), 1);
            var structure = structure(promotion.tier());
            for (var balance : List.of(exact.subtract(ONE), exact)) {
                var progress = new StellarEvolutionProgress(new StellarResearchLedger(balance, ZERO, ZERO),
                        target - 1, prior, 0);
                assertFalse(progress.canPromote(rules, structure));
                assertEquals(1, progress.research(rules, structure, topic, 1, progress.revision()));
                assertEquals(researchFee, progress.ledger().spent());
                boolean enough = balance.equals(exact);
                assertEquals(enough, progress.promote(rules, structure, progress.revision()));
                assertEquals(enough ? target : target - 1, progress.stage());
                assertEquals(enough ? exact : researchFee, progress.ledger().spent());
            }
        }
    }

    @Test
    void defaultTwelveRequiresPromotionResearchAndTierFourToOperate() throws Exception {
        var rules = defaults();
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.TEN.pow(40), ZERO, ZERO),
                0, Map.of(), 0);
        var tiers = structure(4);
        for (int target = 1; target <= 12; target++) {
            if (target == 3) {
                for (String foundation : List.of("energy_coupling", "stellar_extraction", "ring_synchronization",
                        "reserve_prospecting", "plasma_recovery", "matter_compression", "gravity_balance", "deep_prospecting")) {
                    assertEquals(1, progress.research(rules, tiers, foundation, 1, progress.revision()));
                }
            }
            var technology = rules.stages().get(target).prerequisite();
            assertEquals(1, progress.research(rules, tiers, technology, 1, progress.revision()));
            assertTrue(progress.promote(rules, tiers, progress.revision()));
        }
        assertEquals(20, progress.technologies().size());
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
            if (role == StellarStructureTiers.Role.NETWORK) {
                tiers.change(role, 1, StarLifterStructure.templateCount('K'));
            } else {
                for (int block = 0; block < 11; block++) tiers.add(role, block < 9 ? 4 : 3);
            }
        }
        for (var role : StellarStructureTiers.Role.values()) {
            assertEquals(role == StellarStructureTiers.Role.NETWORK ? 0 : 1, tiers.missing(role, stage));
        }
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
        for (int i = 4; i < StarLifterStructure.templateCount('K'); i++) tiers.markNetworkHatch();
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
    void personnelQueueReceiptDistinguishesAnObsoleteOrderFromPaidResearch() throws Exception {
        var rules = defaults();
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.TEN, ZERO, ZERO), 0, Map.of(), 0);
        var tiers = structure(1);
        progress.restoreQueue(new StellarEvolutionProgress.ResearchOrder("removed_technology", 1));
        progress.restoreQueue(new StellarEvolutionProgress.ResearchOrder("basic_parallel", 1));

        var obsolete = progress.processQueueWithReceipt(rules, tiers, null);
        assertTrue(obsolete.changed());
        assertNull(obsolete.technology());
        assertEquals(ZERO, progress.ledger().spent());

        var settled = progress.processQueueWithReceipt(rules, tiers, null);
        assertTrue(settled.changed());
        assertEquals("basic_parallel", settled.technology());
        assertEquals(1, progress.level(settled.technology()));
        assertEquals(BigInteger.valueOf(5), progress.ledger().spent());

        var empty = progress.processQueueWithReceipt(rules, tiers, null);
        assertFalse(empty.changed());
        assertNull(empty.technology());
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
        assertEquals(20_000, StellarLegacyReward.Tier.ASCENSION.getWeight());
        assertEquals(StellarLegacyReward.Tier.SINGULARITY, StellarLegacyReward.Tier.at(979_999));
        assertEquals(StellarLegacyReward.Tier.ASCENSION, StellarLegacyReward.Tier.at(980_000));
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
    void completeMixedNetworkKeepsTheSameCertificationAsAllHatches() throws Exception {
        var rules = defaults();
        var tiers = new StellarStructureTiers();
        var network = StellarStructureTiers.Role.NETWORK;
        var base = rules.stages().getFirst();
        var gate = rules.stages().getLast();
        for (var role : StellarStructureTiers.Role.values()) {
            if (role != network) tiers.add(role, 4);
        }
        for (int i = 1; i < StarLifterStructure.templateCount('K'); i++) tiers.markNetworkHatch();
        assertFalse(tiers.certifies(base));
        assertFalse(tiers.certifies(gate));

        tiers.add(network, 1);
        assertTrue(tiers.certifies(base));
        assertTrue(tiers.certifies(gate));
        assertEquals(0, tiers.missing(network, gate));
        assertArrayEquals(new int[] {0, 0, 0}, tiers.upgradeMaterials(network, gate));
        assertEquals(1, tiers.qualified(network, 1));
        assertEquals(0, tiers.qualified(network, gate.tier()));
    }

    @Test
    void newControllerOwnerKeepsSeparateProgressAtTheSamePosition() throws Exception {
        var rules = defaults();
        var position = GlobalPos.of(net.minecraft.world.level.Level.OVERWORLD, new BlockPos(12, 64, 12));
        var oldOwner = UUID.randomUUID();
        var newOwner = UUID.randomUUID();
        var data = new StellarEvolutionSavedData();
        var oldSite = data.claim(position, position, oldOwner, 42, 17, rules);
        oldSite.stock.depositEnergy(11);
        var prior = data.save(new CompoundTag());
        prior.putInt("Schema", 2);
        assertEquals(oldOwner, StellarEvolutionSavedData.load(prior).site(position).owner);

        var newSite = data.claim(position, position, newOwner, 42, 0, rules);
        assertNotNull(newSite);
        assertNotSame(oldSite, newSite);
        assertEquals(oldSite.home, newSite.home);
        assertEquals(BigInteger.valueOf(17), data.star(newSite.home).reserve().extracted());
        var oldDiscovery = data.discover(oldSite, 0, 0, 42, rules);
        var newDiscovery = data.discover(newSite, 0, 0, 42, rules);
        assertNotNull(oldDiscovery);
        assertNotNull(newDiscovery);
        assertNotEquals(oldDiscovery, newDiscovery);
        assertSame(oldSite, data.claim(position, position, oldOwner, 42, 0, rules));

        var loaded = StellarEvolutionSavedData.load(data.save(new CompoundTag()));
        assertEquals(BigInteger.valueOf(11), loaded.claim(position, position, oldOwner, 42, 0, rules).stock.energy());
        assertEquals(ZERO, loaded.claim(position, position, newOwner, 42, 0, rules).stock.energy());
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
        assertEquals(ZERO, old.progress(owner).queueReserve());
        assertNull(old.site(first).modernization);
        assertTrue(data.progress(owner).setQueuePaused(true, data.progress(owner).revision()));
        assertTrue(data.progress(owner).setQueueReserve(BigInteger.TEN.pow(35), data.progress(owner).revision()));
        site.modernization = new StellarModernizationProject(4, 2, 50, null, 123,
                StellarModernizationProject.State.PAUSED);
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
        assertEquals(BigInteger.TEN.pow(35), reload.progress(owner).queueReserve());
        assertEquals(site.modernization, reload.site(first).modernization);
        var otherSite = reload.claim(first, first, UUID.randomUUID(), 42, 0, rules);
        assertFalse(otherSite.permitsTarget(reload.star(site.home)));
    }

    @Test
    void optionalBindingsPreserveResearchAndStrictBindingsGateBothPurchasesAndQueue() throws Exception {
        var json = defaultJson();
        json.add("research_tasks", JsonParser.parseString("""
                {"example:observatory": {"condition": {"earned_srp": "500000"},
                  "bindings": {"basic_parallel": "PREREQUISITE"}}}
                """));
        var technology = "basic_parallel";
        var relaxed = StellarEvolutionConfig.parse(json);
        var cost = relaxed.technologies().get(technology).baseCost();
        var built = structure(1);
        var optional = new StellarEvolutionProgress(new StellarResearchLedger(cost, ZERO, ZERO), 0, Map.of(), 0);
        assertEquals(1, optional.research(relaxed, built, technology, 1, 0));

        json.addProperty("strict_research_tasks", true);
        var strict = StellarEvolutionConfig.parse(json);
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(cost, ZERO, ZERO), 0, Map.of(), 0);
        assertEquals(0, progress.research(strict, built, technology, 1, 0));
        assertTrue(progress.changeQueue(strict, technology, 1, false, 0));
        assertFalse(progress.processQueue(strict, built));
        assertEquals(cost, progress.ledger().available());
        progress.ledger().credit(BigInteger.valueOf(500_000).multiply(StellarResearchLedger.SCALE));
        assertTrue(progress.processQueue(strict, built));
        assertEquals(1, progress.level(technology));
        assertEquals(cost, progress.ledger().spent());
    }

    @Test
    void rejectsTaskCyclesAcrossResearchAndItsPromotionStage() throws Exception {
        var json = defaultJson();
        json.addProperty("strict_research_tasks", true);
        json.add("research_tasks", JsonParser.parseString("""
                {"example:future": {"condition": {"stage": 1},
                  "bindings": {"stage_1": "PREREQUISITE"}}}
                """));
        assertThrows(IllegalArgumentException.class, () -> StellarEvolutionConfig.parse(json));
    }

    @Test
    void strictExperimentTaskRequiresACompletedRunAtTheExecutingSite() throws Exception {
        var json = defaultJson();
        json.addProperty("strict_research_tasks", true);
        json.add("research_tasks", JsonParser.parseString("""
                {"example:measured_energy": {"condition": {"experiment": "energy"},
                  "bindings": {"basic_parallel": "PREREQUISITE"}}}
                """));
        var rules = StellarEvolutionConfig.parse(json);
        var progress = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.TEN, ZERO, ZERO),
                0, Map.of("energy_coupling", 1), 0);
        var built = structure(1);
        var experiments = new StellarExperimentBook();
        assertTrue(experiments.start(StellarExperimentBook.Protocol.ENERGY, "gt_shanhai:harvest"));
        assertEquals(0, progress.research(rules, built, "basic_parallel", 1, 0, experiments));
        assertTrue(progress.changeQueue(rules, "basic_parallel", 1, false, 0));
        assertFalse(progress.processQueue(rules, built, experiments));
        for (int tick : List.of(4, 8)) {
            experiments.advance(tick, 1, 1);
            experiments.settle(tick, 1, BigInteger.TEN, ONE, ZERO, ZERO);
        }
        assertFalse(progress.processQueue(rules, built, new StellarExperimentBook()));
        assertTrue(progress.processQueue(rules, built, StellarExperimentBook.load(experiments.save())));
        assertEquals(1, progress.level("basic_parallel"));
        json.getAsJsonObject("research_tasks").getAsJsonObject("example:measured_energy")
                .getAsJsonObject("bindings").addProperty("energy_coupling", "PREREQUISITE");
        assertThrows(IllegalArgumentException.class, () -> StellarEvolutionConfig.parse(json));
    }

    @Test
    void composedTaskCanLinkMultipleTechnologiesAndUseDifferentPaths() throws Exception {
        var json = defaultJson();
        json.add("research_tasks", JsonParser.parseString("""
                {"example:network": {"condition": {"conditional": [
                    {"research": "stage_1"},
                    {"at_least": {"count": 2, "of": [
                        {"stage": 0}, {"any_of": [{"research": "basic_parallel"}, {"earned_srp": "10"}]},
                        {"not": {"stage": 1}}
                    ]}},
                    {"earned_srp": "1000"}
                  ]}, "bindings": {"stage_1": "UNLOCK", "basic_parallel": "VALIDATION"}}}
                """));
        var rules = StellarEvolutionConfig.parse(json);
        var research = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.TEN, ZERO, ZERO), 0, Map.of(), 0);
        var built = structure(1);
        var history = new CompoundTag();
        assertTrue(rules.tasks().observe(rules, research, built, history, 1));
        assertFalse(history.contains("example:network"));
        assertEquals(1, research.research(rules, built, "stage_1", 1, 0));
        assertTrue(rules.tasks().observe(rules, research, built, history, 2));
        assertEquals(2L, history.getLong("example:network"));
        var projection = rules.tasks().snapshot(rules, research, built, history);
        assertTrue(projection.getList("stage_1", net.minecraft.nbt.Tag.TAG_COMPOUND).stream()
                .map(CompoundTag.class::cast).anyMatch(row -> row.getString("id").equals("example:network")));
        assertTrue(projection.getList("basic_parallel", net.minecraft.nbt.Tag.TAG_COMPOUND).stream()
                .map(CompoundTag.class::cast).anyMatch(row -> row.getString("id").equals("example:network")));
    }

    @Test
    void structureTaskHistorySurvivesDegradationAndReload() throws Exception {
        var rules = defaults();
        assertEquals(67, rules.technologies().size());
        assertEquals(8, rules.technologies().values().stream().filter(tech -> tech.growth() > 0).count());
        var dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation("minecraft", "overworld"));
        var position = GlobalPos.of(dimension, new BlockPos(16, 64, 16));
        var owner = UUID.randomUUID();
        var data = new StellarEvolutionSavedData();
        var site = data.claim(position, position, owner, 51, 0, rules);
        var progress = data.progress(owner);
        var built = structure(2);
        assertTrue(rules.tasks().observe(rules, progress, built, site.taskHistory, 42));
        assertFalse(rules.tasks().observe(rules, progress, built, site.taskHistory, 43));
        var loaded = StellarEvolutionSavedData.load(data.save(new CompoundTag()));
        var history = loaded.site(position).taskHistory;
        assertEquals(42L, history.getLong("gt_shanhai:certification/4"));
        var rows = rules.tasks().snapshot(rules, loaded.progress(owner), structure(1), history)
                .getList("fabrication_2", net.minecraft.nbt.Tag.TAG_COMPOUND);
        var row = rows.stream().map(CompoundTag.class::cast)
                .filter(entry -> entry.getString("id").equals("gt_shanhai:certification/4")).findFirst().orElseThrow();
        assertTrue(row.getBoolean("completed"));
        assertFalse(row.getBoolean("live"));
        assertFalse(row.getBoolean("blocking"));
    }

    @Test
    void materialForecastChargesEveryIntermediateTierAndHonorsMinimumCoverage() {
        var snapshot = structure(1);
        snapshot.add(StellarStructureTiers.Role.PARALLEL, 3);
        snapshot.add(StellarStructureTiers.Role.PARALLEL, 1);
        var stage = new StellarEvolutionRules.Stage(4, 66, 64, ZERO, 1, "");
        assertArrayEquals(new int[]{1, 1, 2}, snapshot.upgradeMaterials(StellarStructureTiers.Role.PARALLEL, stage));
        var minimum = new StellarEvolutionRules.Stage(3, 0, 64, ZERO, 1, "");
        assertArrayEquals(new int[]{1, 1, 0}, snapshot.upgradeMaterials(StellarStructureTiers.Role.ENERGY, minimum));
        assertTrue(snapshot.upgraded(3, 0).certifies(minimum));
        assertEquals(1, snapshot.missing(StellarStructureTiers.Role.ENERGY, minimum));
    }

    @Test
    void upgradePlanningFillsTheCoverageGapFromEligibleComponents() {
        var role = StellarStructureTiers.Role.PARALLEL;
        var built = new StellarStructureTiers();
        built.change(role, 1, 2);
        built.change(role, 2, 2);
        built.change(role, 3, 1);

        assertArrayEquals(new int[]{0, 2}, built.upgradeCounts(role, 3, 60));
        assertArrayEquals(new int[]{2, 0}, built.upgradeCounts(role, 3, 60, new int[]{2, 0}));
        assertArrayEquals(new int[]{1, 1}, built.upgradeCounts(role, 3, 60, new int[]{2, 1}));
    }

    @Test
    void autoResearchKeepsAnExactReserveButManualResearchCanUseIt() throws Exception {
        var rules = defaults();
        var research = new StellarEvolutionProgress(new StellarResearchLedger(BigInteger.valueOf(10), ZERO, ZERO),
                0, Map.of(), 0);
        var built = structure(1);
        assertTrue(research.changeQueue(rules, "basic_parallel", 1, false, 0));
        assertFalse(research.setQueueReserve(BigInteger.valueOf(6), 0));
        assertTrue(research.setQueueReserve(BigInteger.valueOf(6), research.revision()));
        assertFalse(research.processQueue(rules, built));
        assertEquals(BigInteger.valueOf(10), research.ledger().available());
        assertEquals(1, research.research(rules, built, "basic_parallel", 1, research.revision()));
        assertEquals(BigInteger.valueOf(5), research.ledger().available());
        assertEquals(BigInteger.valueOf(6), research.queueReserve());
    }

    @Test
    void modernizationGrowsOnlyAfterAFullCommitAndCapsAt512() {
        int batch = 16;
        for (int next : new int[]{32, 64, 128, 256, 512, 512}) {
            batch = StellarEvolutionRuntime.nextUpgradeBatch(batch, batch);
            assertEquals(next, batch);
        }
        assertEquals(16, StellarEvolutionRuntime.nextUpgradeBatch(512, 511));
        assertEquals(16, StellarEvolutionRuntime.nextUpgradeBatch(512, 0));
    }

    @Test
    void modernizationProjectsKeepTheirRoleStageAndProgressAcrossSaveAndPause() {
        var stage = new StellarEvolutionRules.Stage(3, 75, 64, ZERO, 1, "");
        var project = new StellarModernizationProject(8, 3, 75, StellarStructureTiers.Role.PARALLEL,
                0, StellarModernizationProject.State.ACTIVE);
        assertTrue(project.matches(stage));
        assertFalse(project.matches(new StellarEvolutionRules.Stage(3, 90, 64, ZERO, 1, "")));
        assertTrue(project.isComplete(structure(3), stage));
        assertFalse(project.isComplete(structure(2), stage));
        var paused = project.advance(16).withState(StellarModernizationProject.State.PAUSED);
        var restored = StellarModernizationProject.load(paused.save());
        assertEquals(paused, restored);
        assertEquals(16L, restored.getSteps());
    }

    @Test
    void anExpiredProjectPreservesProgressAndCanBeReplaced() throws Exception {
        var rules = defaults();
        var owner = UUID.randomUUID();
        var position = GlobalPos.of(net.minecraft.world.level.Level.OVERWORLD, BlockPos.ZERO);
        var data = new StellarEvolutionSavedData();
        var site = data.claim(position, position, owner, 42, 0, rules);
        var project = new StellarModernizationProject(8, 3, 75, null, 42, StellarModernizationProject.State.PAUSED);
        assertTrue(project.matches(rules.stages()));
        assertFalse(project.matches(rules.stages().subList(0, 8)));
        site.modernization = project.withState(StellarModernizationProject.State.EXPIRED);

        var ledger = data.save(new CompoundTag());
        var saved = ledger.getList("Sites", net.minecraft.nbt.Tag.TAG_COMPOUND)
                .getCompound(0).getCompound("Modernization");
        assertEquals("PAUSED", saved.getString("State"));
        assertTrue(saved.getBoolean("Expired"));
        var restored = StellarEvolutionSavedData.load(ledger).site(position, owner);
        assertEquals(site.modernization, restored.modernization);
        assertEquals("EXPIRED", restored.modernization.save().getString("State"));

        var progress = new StellarEvolutionProgress(new StellarResearchLedger(), 3, Map.of(), 0);
        assertTrue(StellarEvolutionCommands.changeProject(restored, progress, rules, structure(1),
                StellarEvolutionCommands.ProjectAction.START, null));
        assertNotEquals(project.getId(), restored.modernization.getId());
        assertEquals(StellarModernizationProject.State.ACTIVE, restored.modernization.getState());
    }

    static StellarEvolutionRules defaults() throws Exception {
        return StellarEvolutionConfig.parse(defaultJson());
    }

    private static com.google.gson.JsonObject defaultJson() throws Exception {
        try (var input = new InputStreamReader(java.util.Objects.requireNonNull(
                StellarEvolutionTest.class.getResourceAsStream("/data/gt_shanhai/star_lifter/evolution.json")),
                StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(input).getAsJsonObject();
        }
    }

    private static StellarStructureTiers structure(int tier) {
        var structure = new StellarStructureTiers();
        for (var role : StellarStructureTiers.Role.values()) structure.add(role, tier);
        for (int i = 1; i < StarLifterStructure.templateCount('K'); i++) structure.markNetworkHatch();
        return structure;
    }
}
