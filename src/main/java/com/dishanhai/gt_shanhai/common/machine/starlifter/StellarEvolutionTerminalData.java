package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.math.BigInteger;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class StellarEvolutionTerminalData {
    private StellarEvolutionTerminalData() {}

    static CompoundTag graph(StellarEvolutionRules rules) {
        var result = new CompoundTag();
        var nodes = new ListTag();
        rules.technologies().entrySet().stream().sorted(Comparator
                .<Map.Entry<String, StellarEvolutionRules.Technology>>comparingInt(entry -> entry.getValue().stage())
                .thenComparing(Map.Entry::getKey)).forEach(entry -> {
            var tech = entry.getValue();
            var node = new CompoundTag();
            node.putString("id", entry.getKey());
            node.putString("kind", tech.effect().equals("fabrication") ? "MANUFACTURING"
                    : tech.effect().equals("parallel") || tech.effect().equals("transfer") || tech.effect().equals("energy")
                    ? "ENGINEERING" : "RESEARCH");
            node.putInt("stage", tech.stage());
            node.putInt("tier", tech.tier());
            node.putString("base", tech.baseCost().toString());
            node.putInt("growth", tech.growth());
            node.putString("effect", tech.effect());
            node.putInt("bonus", tech.bonus());
            for (int stage = 1; stage < rules.stages().size(); stage++) {
                if (rules.stages().get(stage).prerequisite().equals(entry.getKey())) node.putInt("promotes", stage);
            }
            var dependencies = new ListTag();
            tech.prerequisites().forEach(id -> dependencies.add(StringTag.valueOf(id)));
            node.put("dependencies", dependencies);
            nodes.add(node);
        });
        rules.engineering().appendGraph(nodes);
        result.put("nodes", nodes);
        var stages = new ListTag();
        for (int stage = 0; stage < rules.stages().size(); stage++) {
            var definition = rules.stages().get(stage);
            var entry = new CompoundTag();
            entry.putInt("stage", stage);
            entry.putInt("tier", definition.tier());
            entry.putInt("coverage", definition.coverage());
            entry.putLong("capacity", definition.parallel());
            entry.putString("cost", definition.cost().toString());
            entry.putString("prerequisite", definition.prerequisite());
            stages.add(entry);
        }
        result.put("stages", stages);
        return result;
    }

    static CompoundTag research(StellarEvolutionProgress progress) {
        var result = new CompoundTag();
        var levels = new CompoundTag();
        progress.technologies().forEach(levels::putInt);
        result.put("levels", levels);
        var queue = new ListTag();
        for (var order : progress.queue()) {
            var item = new CompoundTag();
            item.putString("id", order.id());
            item.putInt("levels", order.levels());
            queue.add(item);
        }
        result.put("queue", queue);
        result.putBoolean("paused", progress.queuePaused());
        result.putString("reserve", progress.queueReserve().toString());
        result.putString("spent", progress.ledger().spent().toString());
        return result;
    }

    static CompoundTag comparison(StellarEvolutionRules rules, StellarEvolutionProgress progress,
                                  StellarStructureTiers structure, StellarHarvestRecipe recipe, String id) {
        return comparison(rules, progress, structure, recipe, id, false);
    }

    static CompoundTag comparison(StellarEvolutionRules rules, StellarEvolutionProgress progress,
                                  StellarStructureTiers structure, StellarHarvestRecipe recipe, String id, boolean detailed) {
        var result = new CompoundTag();
        var tech = rules.technologies().get(id);
        if (tech == null) return result;
        int level = progress.level(id);
        int operating = progress.operatingStage(rules, structure);
        int stage = Math.max(operating, tech.stage());
        var settings = rules.stages().get(stage);
        var certified = stage == operating ? structure : structure.upgraded(settings.tier(), settings.coverage());
        long parallel = StellarEvolutionRuntime.theoretical(rules, progress, certified, stage);
        boolean complete = tech.growth() == 0 && level > 0 || level == Integer.MAX_VALUE;
        boolean capped = tech.growth() > 0 && tech.effect().equals("parallel") && parallel >= settings.parallel();
        int beforeLevel = complete ? level - 1 : level;
        int afterLevel = complete || capped ? level : level + 1;
        var before = beforeLevel == level ? progress : progress.projectedLevel(id, beforeLevel);
        var after = afterLevel == level ? progress : progress.projectedLevel(id, afterLevel);
        result.putString("id", id);
        result.putInt("level", level);
        result.putInt("before", beforeLevel);
        result.putInt("after", afterLevel);
        result.putInt("stage", stage);
        result.putBoolean("conditional", operating < stage);
        result.putBoolean("complete", complete);
        result.putBoolean("capped", capped);
        if (detailed) addTrace(result, rules, progress, structure, recipe, tech.effect(), operating);
        var rows = new ListTag();
        result.put("rows", rows);
        switch (tech.effect()) {
            case "parallel", "synergy" -> {
                if (tech.effect().equals("synergy")) {
                    comparisonRow(rows, "synergy", equilibrium(rules, before, certified, stage),
                            equilibrium(rules, after, certified, stage));
                }
                var baseline = new StellarEvaluationTrace();
                var projected = new StellarEvaluationTrace();
                long oldParallel = StellarEvolutionRuntime.theoretical(rules, before, certified, stage, baseline);
                long newParallel = StellarEvolutionRuntime.theoretical(rules, after, certified, stage, projected);
                comparisonRow(rows, "parallel", oldParallel, newParallel);
                var oldLimit = baseline.steps().stream().filter(step -> step.key().equals("stage_limit")).findFirst().orElseThrow();
                var newLimit = projected.steps().stream().filter(step -> step.key().equals("stage_limit")).findFirst().orElseThrow();
                if (!oldLimit.input().equals(newLimit.input())) {
                    comparisonRow(rows, "parallel_before_stage_limit", oldLimit.input(), newLimit.input());
                    if (newLimit.input().compareTo(newLimit.output()) > 0) {
                        result.putString("parallelClipped", newLimit.input().subtract(newLimit.output()).toString());
                        result.putString("parallelStageCap", newLimit.operand().toString());
                    }
                }
                comparisonRow(rows, "stage_limit", settings.parallel(), settings.parallel());
            }
            case "fabrication" -> {
                int tier = fabricationTier(id);
                if (tier > 0) {
                    comparisonRow(rows, "fabrication", beforeLevel > 0 ? tier : 0, afterLevel > 0 ? tier : 0);
                    result.putString("material", StellarEvolutionCommands.upgradeMaterial(tier - 1).getDescriptionId());
                }
            }
            case "network", "depth" -> {
                comparisonRow(rows, "connections", StellarEvolutionRuntime.connectionLimit(before, rules, stage),
                        StellarEvolutionRuntime.connectionLimit(after, rules, stage));
                comparisonRow(rows, "depth", settings.tier(), settings.tier());
            }
            default -> {
                if (recipe != null) {
                    var from = StellarEvolutionRuntime.evaluate(rules, certified, before, recipe, stage);
                    var to = StellarEvolutionRuntime.evaluate(rules, certified, after, recipe, stage);
                    result.putString("recipe", recipe.source().id.toString());
                    switch (tech.effect()) {
                        case "energy" -> comparisonRow(rows, "energy", from.recipe().energy(), to.recipe().energy());
                        case "research" -> comparisonRow(rows, "research", from.recipe().researchRate(), to.recipe().researchRate());
                        case "transfer" -> comparisonRow(rows, "transfer", from.outputCapacity(), to.outputCapacity());
                        case "speed" -> comparisonRow(rows, "speed", from.duration(), to.duration());
                        case "yield" -> to.recipe().outputs().entrySet().stream().sorted(Comparator
                                .comparing(entry -> entry.getKey().toTagGeneric().toString())).forEach(entry ->
                                comparisonRow(rows, "yield", from.recipe().outputs().get(entry.getKey()), entry.getValue())
                                        .put("resource", entry.getKey().toTagGeneric()));
                    }
                } else result.putBoolean("noRecipe", true);
            }
        }
        if (id.equals("stellar_reconstruction") || id.equals("artificial_stars")) {
            // Both operations require an operational Ω, along with the selected technology.
            result.putString("operation", id);
            result.putBoolean("beforePermission", beforeLevel > 0);
            result.putBoolean("afterPermission", afterLevel > 0);
            result.putBoolean("operationActive", operating == 14 && recipe != null);
        }
        var promotions = new ListTag();
        for (int target = Math.max(1, progress.stage() + 1); target < rules.stages().size(); target++) {
            if (!rules.stages().get(target).prerequisite().equals(id)) continue;
            var info = stageEffects(rules, target, target - 1);
            info.putLong("previousCap", rules.stages().get(target - 1).parallel());
            info.putInt("previousDepth", rules.stages().get(target - 1).tier());
            info.putInt("previousConnections", StellarEvolutionRuntime.connectionLimit(after, rules, target - 1));
            promotions.add(info);
        }
        result.put("promotions", promotions);
        return result;
    }

    private static void addTrace(CompoundTag result, StellarEvolutionRules rules, StellarEvolutionProgress progress,
                                 StellarStructureTiers structure, StellarHarvestRecipe recipe, String effect, int operating) {
        var parallel = new StellarEvaluationTrace();
        StellarEvolutionRuntime.theoretical(rules, progress, structure, operating, parallel);
        result.put("parallelTrace", trace(parallel));
        result.put("modifiers", modifiers(rules, progress, operating));
        var details = new StellarEvaluationTrace();
        if (operating >= 0 && effect.equals("synergy")) {
            StellarEvolutionRuntime.equilibrium(rules, progress, structure, operating, details);
        } else if (recipe != null && operating >= 0) {
            if (effect.equals("yield")) {
                var output = recipe.settlement().outputs().entrySet().stream().min(Comparator
                        .comparing(entry -> entry.getKey().toTagGeneric().toString())).orElseThrow();
                progress.applyEffect(rules, operating, effect, output.getValue(), details);
                result.put("traceResource", output.getKey().toTagGeneric());
            } else if (java.util.Set.of("research", "energy", "transfer", "speed").contains(effect)) {
                StellarEvolutionRuntime.evaluate(rules, structure, progress, recipe, operating, effect, details);
            }
        }
        result.put("effectTrace", trace(details));
    }

    static CompoundTag modifierLedger(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                                      StellarEvolutionRules rules, StellarEvolutionProgress progress,
                                      StellarStructureTiers structure, StellarHarvestRecipe recipe) {
        int stage = progress.operatingStage(rules, structure);
        var result = new CompoundTag();
        result.putInt("stage", stage);
        result.put("technologies", modifiers(rules, progress, stage));
        var pipelines = new ListTag();
        result.put("pipelines", pipelines);
        if (stage < 0) return result;
        var parallel = new StellarEvaluationTrace();
        StellarEvolutionRuntime.theoretical(rules, progress, structure, stage, parallel);
        pipeline(pipelines, "parallel", parallel, new CompoundTag());
        var synergy = new StellarEvaluationTrace();
        StellarEvolutionRuntime.equilibrium(rules, progress, structure, stage, synergy);
        pipeline(pipelines, "synergy", synergy, new CompoundTag());
        var network = new StellarEvaluationTrace();
        StellarEvolutionRuntime.connectionLimit(progress, rules, stage, network);
        pipeline(pipelines, "network", network, new CompoundTag());
        var depth = new StellarEvaluationTrace();
        var unlocked = BigInteger.valueOf(rules.stages().get(stage).tier());
        depth.add("operating_depth", BigInteger.ZERO, unlocked, unlocked);
        pipeline(pipelines, "depth", depth, new CompoundTag());
        if (recipe != null) {
            for (var effect : List.of("research", "energy", "transfer", "speed")) {
                var steps = new StellarEvaluationTrace();
                var configuration = StellarEvolutionRuntime.evaluate(rules, structure, progress, recipe, stage, effect, steps);
                if (effect.equals("research")) {
                    var rate = configuration.recipe().researchRate();
                    for (var star : StellarEvolutionRuntime.activeStars(data, site, rules, progress, stage).stream()
                            .map(s -> new ResearchSource(s.typeId(),
                                    s.researchFactor(rules))).distinct().toList()) {
                        steps.add("star_factor", star.id(), rate, star.factor(), rate.multiply(star.factor()));
                    }
                }
                pipeline(pipelines, effect, steps, new CompoundTag());
            }
            recipe.settlement().outputs().entrySet().stream()
                    .sorted(Comparator.comparing(entry -> entry.getKey().toTagGeneric().toString())).forEach(entry -> {
                        var steps = new StellarEvaluationTrace();
                        progress.applyEffect(rules, stage, "yield", entry.getValue(), steps);
                        pipeline(pipelines, "yield", steps, entry.getKey().toTagGeneric());
                    });
        }
        return result;
    }

    private record ResearchSource(String id, BigInteger factor) {}

    private static void pipeline(ListTag pipelines, String effect, StellarEvaluationTrace steps, CompoundTag resource) {
        var pipeline = new CompoundTag();
        pipeline.putString("effect", effect);
        if (!resource.isEmpty()) pipeline.put("resource", resource);
        pipeline.put("steps", trace(steps));
        pipelines.add(pipeline);
    }

    static CompoundTag prediction(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                                  StarLifterControllerMachine machine, StellarEvolutionRules rules,
                                  StellarEvolutionProgress progress, StellarStructureTiers structure,
                                  StellarHarvestRecipe recipe, String id, int scenario, List<String> portfolio,
                                  boolean connected) {
        var result = new CompoundTag();
        var tech = rules.technologies().get(id);
        int stage = progress.operatingStage(rules, structure);
        if (tech == null || recipe == null || stage < 0) return result;
        var current = StellarEvolutionRuntime.evaluate(rules, structure, progress, recipe, stage);
        int currentLevel = progress.level(id);
        var projected = progress;
        var projectedStructure = structure;
        int projectedStage = stage;
        if (scenario == 1) {
            projectedStructure = structure.upgraded(rules.stages().get(stage).tier(), 100);
        } else if (scenario == 2) {
            projectedStage = Math.min(progress.stage() + 1, rules.stages().size() - 1);
            var target = rules.stages().get(projectedStage);
            projectedStructure = structure.upgraded(target.tier(), target.coverage());
            if (!target.prerequisite().isEmpty() && projected.level(target.prerequisite()) == 0) {
                projected = projected.projectedLevel(target.prerequisite(), 1);
            }
        } else {
            var requested = scenario == 3 ? portfolio : List.of(id);
            for (var technology : requested) {
                var definition = rules.technologies().get(technology);
                int level = projected.level(technology);
                if (definition == null || stage < definition.stage() || level == Integer.MAX_VALUE
                        || level > 0 && definition.growth() == 0) continue;
                if (definition.effect().equals("parallel") && definition.growth() > 0
                        && StellarEvolutionProgress.usefulParallelLevels(StellarEvolutionRuntime.theoretical(rules, projected, structure, stage),
                                rules.stages().get(stage).parallel(), definition.bonus()) == 0) continue;
                projected = projected.projectedLevel(technology, level + 1);
            }
        }
        boolean canModel = projected != progress || projectedStructure != structure || projectedStage != stage;
        var next = canModel ? StellarEvolutionRuntime.evaluate(rules, projectedStructure, projected, recipe, projectedStage) : current;
        result.putString("id", id);
        result.putInt("level", currentLevel);
        result.putInt("stage", stage);
        result.putInt("afterStage", projectedStage);
        result.putInt("beforeMaterialTier", rules.stages().get(stage).tier());
        result.putInt("afterMaterialTier", rules.stages().get(projectedStage).tier());
        result.putInt("scenario", scenario);
        var technologies = new ListTag();
        portfolio.forEach(technology -> technologies.add(StringTag.valueOf(technology)));
        result.put("portfolio", technologies);
        result.putLong("revision", progress.revision());
        result.putBoolean("projected", canModel);
        boolean supplied = stage < MillenniumResearch.REQUIRED_STAGE || connected;
        boolean projectedSupply = projectedStage < MillenniumResearch.REQUIRED_STAGE || connected
                || stage < MillenniumResearch.REQUIRED_STAGE && machine.evolution().canSupplyMillennium();
        result.putBoolean("running", supplied && machine.isStructureAvailable() && machine.isWorkingEnabled()
                && machine.ownsEvolution(site.owner)
                && stage >= StellarEvolutionConfig.harvestRecipes().getOrDefault(site.harvestRecipe, Integer.MAX_VALUE));
        result.putBoolean("catalysts", recipe.catalystsMatch(machine));
        result.put("before", admission(data, site, progress, current, supplied));
        result.put("after", canModel ? admission(data, site, projected, next, projectedSupply)
                : result.getCompound("before").copy());
        return result;
    }

    private static CompoundTag admission(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                                         StellarEvolutionProgress progress, StellarEvolutionRuntime.Configuration configuration,
                                         boolean supplied) {
        var result = new CompoundTag();
        var recipe = configuration.recipe();
        var targets = StellarEvolutionRuntime.targets(data, site, configuration, progress);
        var request = configuration.request(site, progress);
        var batch = site.stock.predict(recipe, request.getBudgeted(),
                site.minimumBatch(), configuration.outputCapacity(), targets, progress.ledger(), site.priority,
                site.millenniumBonus(configuration.stage()), supplied);
        var admissionLimit = supplied ? request.admissionLimit(batch.minimum()) : "millennium";
        result.putLong("theoretical", configuration.parallel());
        result.putLong("actual", batch.result().parallel());
        result.putString("limit", admissionLimit == null ? request.limit(batch.result().limit()) : admissionLimit);
        result.putLong("request", batch.requested());
        result.putLong("minimum", batch.minimum());
        result.putLong("input", batch.input());
        result.putLong("output", batch.output());
        result.putLong("energy", batch.energy());
        result.putLong("reserve", batch.reserve());
        result.putInt("duration", configuration.duration());
        result.putInt("connections", StellarEvolutionRuntime.connectionLimit(progress, configuration.rules(), configuration.stage()));
        result.putString("energyPerJob", recipe.energy().toString());
        result.putString("research", batch.result().research().toString());
        result.putString("researchCredit", batch.researchCredit().toString());
        result.putString("extracted", batch.result().extracted().toString());
        result.putString("transfer", configuration.outputCapacity().toString());
        var available = BigInteger.ZERO;
        var seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<StellarReserve, Boolean>());
        for (var target : targets) {
            if (seen.add(target.reserve())) available = available.add(target.reserve().accessible(target.depth()));
        }
        result.putString("networkReserve", available.toString());
        var jobs = BigInteger.valueOf(batch.result().parallel());
        var items = BigInteger.ZERO;
        var fluids = BigInteger.ZERO;
        for (var output : recipe.outputs().entrySet()) {
            if (output.getKey() instanceof appeng.api.stacks.AEFluidKey) fluids = fluids.add(output.getValue());
            else items = items.add(output.getValue());
        }
        result.putString("items", items.multiply(jobs).toString());
        result.putString("fluids", fluids.multiply(jobs).toString());
        return result;
    }

    static CompoundTag currentAdmission(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                                        StellarEvolutionRules rules, StellarEvolutionProgress progress,
                                        StellarStructureTiers structure, StellarHarvestRecipe recipe, boolean connected) {
        var output = new CompoundTag();
        int stage = progress.operatingStage(rules, structure);
        if (stage < 0 || recipe == null || stage < StellarEvolutionConfig.harvestRecipes()
                .getOrDefault(site.harvestRecipe, Integer.MAX_VALUE)) return output;
        var plan = StellarEvolutionRuntime.evaluate(rules, structure, progress, recipe, stage);
        var request = plan.request(site, progress);
        boolean supplied = stage < MillenniumResearch.REQUIRED_STAGE || connected;
        var batch = site.stock.predict(plan.recipe(), request.getBudgeted(),
                site.minimumBatch(), plan.outputCapacity(),
                StellarEvolutionRuntime.targets(data, site, plan, progress), progress.ledger(), site.priority,
                site.millenniumBonus(stage), supplied);
        var admissionLimit = supplied ? request.admissionLimit(batch.minimum()) : "millennium";
        var steps = new StellarEvaluationTrace();
        var possible = steps.limit("request_cap", BigInteger.valueOf(plan.parallel()), BigInteger.valueOf(site.userLimit));
        if (request.getBudgeted() < request.getDesired()) {
            possible = steps.limit("budget_cap", possible, BigInteger.valueOf(request.getBudgeted()));
        }
        possible = steps.limit("input_cap", possible, BigInteger.valueOf(batch.input()));
        possible = steps.limit("output_cap", possible, BigInteger.valueOf(batch.output()));
        possible = steps.limit("energy_cap", possible, BigInteger.valueOf(batch.energy()));
        possible = steps.limit("reserve_cap", possible, BigInteger.valueOf(batch.reserve()));
        var minimum = BigInteger.valueOf(batch.minimum());
        var admitted = BigInteger.valueOf(batch.result().parallel());
        steps.add("minimum_batch", possible, minimum, possible.compareTo(minimum) < 0 ? BigInteger.ZERO : possible);
        steps.add("admission_result", possible, minimum, admitted);
        output.put("steps", trace(steps));
        output.putLong("theoretical", plan.parallel());
        output.putLong("admitted", batch.result().parallel());
        output.putLong("settled", site.lastParallel);
        output.putLong("unreleased", plan.parallel() - batch.result().parallel());
        output.putString("limit", admissionLimit == null ? request.limit(batch.result().limit()) : admissionLimit);
        return output;
    }

    private static ListTag trace(StellarEvaluationTrace trace) {
        var output = new ListTag();
        for (var step : trace.steps()) {
            var row = new CompoundTag();
            row.putString("key", step.key());
            row.putString("source", step.source());
            row.putString("input", step.input().toString());
            row.putString("operand", step.operand().toString());
            row.putString("output", step.output().toString());
            output.add(row);
        }
        return output;
    }

    private static ListTag modifiers(StellarEvolutionRules rules, StellarEvolutionProgress progress, int operating) {
        var result = new ListTag();
        rules.technologies().entrySet().stream().filter(entry -> progress.level(entry.getKey()) > 0)
                .sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                    var id = entry.getKey();
                    var tech = entry.getValue();
                    var row = new CompoundTag();
                    row.putString("source", id);
                    row.putString("effect", tech.effect());
                    row.putInt("stage", tech.stage());
                    row.putInt("level", progress.level(id));
                    row.putInt("bonus", tech.bonus());
                    row.putInt("tier", tech.tier());
                    row.putBoolean("repeatable", tech.growth() > 0);
                    row.putBoolean("active", operating >= tech.stage());
                    result.add(row);
                });
        return result;
    }

    private static BigInteger equilibrium(StellarEvolutionRules rules, StellarEvolutionProgress progress,
                                          StellarStructureTiers structure, int stage) {
        return StellarEvolutionRuntime.equilibrium(rules, progress, structure, stage);
    }

    private static int fabricationTier(String id) {
        return switch (id) {
            case "fabrication_2" -> 2;
            case "fabrication_3" -> 3;
            case "fabrication_4" -> 4;
            default -> 0;
        };
    }

    private static void comparisonRow(ListTag rows, String key, long before, long after) {
        comparisonRow(rows, key, BigInteger.valueOf(before), BigInteger.valueOf(after));
    }

    private static CompoundTag comparisonRow(ListTag rows, String key, BigInteger before, BigInteger after) {
        var row = new CompoundTag();
        row.putString("key", key);
        row.putString("before", before.toString());
        row.putString("after", after.toString());
        rows.add(row);
        return row;
    }

    static CompoundTag stageEffects(StellarEvolutionRules rules, int target, int previous) {
        var stage = rules.stages().get(target);
        var result = new CompoundTag();
        result.putInt("stage", target);
        result.putString("prerequisite", stage.prerequisite());
        result.putLong("capacity", stage.parallel());
        result.putInt("depth", stage.tier());
        result.putInt("connections", stage.connections());
        result.putString("cost", stage.cost().toString());
        var stars = new ListTag();
        for (var star : rules.starTypes()) {
            if (star.stage() > previous && star.stage() <= target) stars.add(StringTag.valueOf(star.id()));
        }
        result.put("stars", stars);
        return result;
    }

    static boolean certify(CompoundTag records, StellarEvolutionRules rules, StellarStructureTiers structure,
                           int stage, int operating, long tick) {
        boolean changed = false;
        int previousTier = 0;
        for (int index = 0; index < rules.stages().size(); index++) {
            var gate = rules.stages().get(index);
            if (gate.tier() == previousTier) continue;
            previousTier = gate.tier();
            String key = Integer.toString(gate.tier());
            if (records.contains(key) || !structure.certifies(gate)) continue;
            var result = new CompoundTag();
            result.putInt("tier", gate.tier());
            result.putInt("gate", index);
            result.putInt("stage", stage);
            result.putInt("operating", operating);
            result.putInt("coverage", gate.coverage());
            result.putString("prerequisite", gate.prerequisite());
            result.putString("cost", gate.cost().toString());
            result.putLong("tick", tick);
            result.put("roles", certifiedRoles(structure, gate));
            records.put(key, result);
            changed = true;
        }
        return changed;
    }

    static ListTag certifiedRoles(StellarStructureTiers structure, StellarEvolutionRules.Stage gate) {
        var roles = new ListTag();
        for (var role : StellarStructureTiers.Role.values()) {
            var entry = new CompoundTag();
            entry.putString("role", role.name().toLowerCase(java.util.Locale.ROOT));
            var counts = new int[4];
            for (int tier = 1; tier <= counts.length; tier++) counts[tier - 1] = structure.count(role, tier);
            entry.putIntArray("counts", counts);
            entry.putInt("qualified", role == StellarStructureTiers.Role.NETWORK
                    ? structure.total(role) : structure.qualified(role, gate.tier()));
            entry.putInt("needed", structure.needed(role, gate.coverage()));
            if (role == StellarStructureTiers.Role.NETWORK) {
                entry.putInt("coverage", structure.networkSlotCoverage());
                entry.putInt("occupied", structure.networkOccupiedSlots());
                entry.putInt("slots", StarLifterStructure.templateCount('K'));
            }
            roles.add(entry);
        }
        return roles;
    }

    static CompoundTag network(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                               StellarEvolutionRules rules, StellarEvolutionProgress progress,
                               int operating, long theoretical, List<ResourceLocation> availableRecipes) {
        var result = new CompoundTag();
        var stars = new ListTag();
        var availableStars = new LinkedHashSet<UUID>();
        if (operating >= 0 && availableRecipes.contains(site.harvestRecipe)) {
            StellarEvolutionRuntime.activeStars(data, site, rules, progress, operating)
                    .forEach(star -> availableStars.add(star.id()));
        }
        var visibleStars = new LinkedHashSet<>(site.targets);
        visibleStars.addAll(availableStars);
        for (var id : visibleStars) {
            var star = data.star(id);
            var tag = new CompoundTag();
            boolean available = availableStars.contains(id);
            var reserve = star.reserve();
            tag.putUUID("id", id);
            tag.putString("type", star.typeId());
            tag.putBoolean("available", available);
            tag.putString("original", reserve.original().toString());
            tag.putString("remaining", reserve.remaining().toString());
            tag.putString("extracted", reserve.extracted().toString());
            tag.putString("accessible", (available ? reserve.accessible(rules.stages().get(operating).tier()) : BigInteger.ZERO).toString());
            var layers = new ListTag();
            for (int depth = 0; depth < StellarReserve.DEPTHS; depth++) {
                var layer = new CompoundTag();
                layer.putString("original", reserve.originalLayers().get(depth).toString());
                layer.putString("remaining", reserve.remainingLayers().get(depth).toString());
                layers.add(layer);
            }
            tag.put("layers", layers);
            stars.add(tag);
        }
        result.put("stars", stars);
        result.putInt("connected", site.targets.size());
        result.putInt("connections", operating < 0 ? 0 : StellarEvolutionRuntime.connectionLimit(progress, rules, operating));
        result.putString("energy", site.stock.energy().toString());
        result.putLong("batches", site.stock.sequence());
        result.putInt("outputKeys", site.stock.outputs().size());
        result.putString("outputUnits", site.stock.outputStored().toString());
        result.putBoolean("held", site.holdOutput);
        result.putString("priority", site.priority.id());
        result.putString("recipe", site.harvestRecipe.toString());
        var reserveCostBands = new ListTag();
        for (var band : rules.reserveCost().bands()) {
            var entry = new CompoundTag();
            entry.putLong("minimum", band.minimum());
            entry.putInt("percent", band.percent());
            reserveCostBands.add(entry);
        }
        result.put("reserveCostBands", reserveCostBands);
        if (theoretical > 0) {
            result.putLong("theoreticalParallel", theoretical);
            result.putInt("theoreticalReserveCostPercent", rules.reserveCost().percent(theoretical));
        }
        var recipes = new ListTag();
        availableRecipes.forEach(id -> recipes.add(StringTag.valueOf(id.toString())));
        result.put("recipes", recipes);
        return result;
    }

    static CompoundTag engineering(StarLifterControllerMachine machine, ServerPlayer player,
                                   StellarEvolutionSavedData.Site site, StellarEvolutionRules rules,
                                   StellarEvolutionProgress progress, StellarStructureTiers structure, CompoundTag positions,
                                   boolean networkQuote) {
        var result = new CompoundTag();
        int operating = progress.operatingStage(rules, structure);
        int currentTier = operating < 0 ? 0 : rules.stages().get(operating).tier();
        int targetStage = Math.min(progress.stage() + 1, rules.stages().size() - 1);
        var stage = rules.stages().get(targetStage);
        var projected = structure.upgraded(stage.tier(), stage.coverage());
        result.putInt("stage", targetStage);
        result.putBoolean("formed", machine.isStructureAvailable());
        if (operating >= 0) {
            result.putInt("operatingCoverage", rules.stages().get(operating).coverage());
            result.put("operatingBenefits", stageEffects(rules, operating, operating - 1));
        }
        result.putInt("tier", stage.tier());
        result.putInt("coverage", stage.coverage());
        result.put("benefits", stageEffects(rules, targetStage, operating));
        result.putString("cost", stage.cost().toString());
        result.putString("missingPoints", stage.cost().subtract(progress.ledger().available()).max(BigInteger.ZERO).toString());
        result.putString("prerequisite", stage.prerequisite());
        result.putBoolean("certified", structure.certifies(stage));
        result.putLong("capacity", stage.parallel());
        result.putBoolean("promote", progress.canPromote(rules, structure));
        result.putLong("parallel", StellarEvolutionRuntime.theoretical(rules, progress, projected, targetStage));
        result.putInt("energy", projected.average(StellarStructureTiers.Role.ENERGY, stage.tier(), rules.energyPermille()));
        result.putInt("research", projected.average(StellarStructureTiers.Role.EXTRACTION, stage.tier(), rules.researchPermille()));
        var roles = new ListTag();
        var requiredMaterials = new int[StellarReserve.DEPTHS - 1];
        var materialStock = StellarEvolutionCommands.upgradeStock(player);
        var aeStock = new int[StellarReserve.DEPTHS - 1];
        if (networkQuote && machine.canManageEvolution(player, site.owner)) {
            var supply = new StellarUpgradeSupply(player, machine, true);
            result.putInt("aeNetworks", supply.connectedNetworks());
            aeStock = supply.stock(false, Integer.MAX_VALUE);
        }
        for (var role : StellarStructureTiers.Role.values()) {
            var entry = positions.getCompound(role.name()).copy();
            entry.putString("role", role.name().toLowerCase(java.util.Locale.ROOT));
            var counts = new int[4];
            for (int tier = 1; tier <= 4; tier++) counts[tier - 1] = structure.count(role, tier);
            entry.putIntArray("counts", counts);
            entry.putInt("qualified", role == StellarStructureTiers.Role.NETWORK
                    ? structure.total(role) : structure.qualified(role, stage.tier()));
            entry.putInt("needed", structure.needed(role, stage.coverage()));
            var materials = structure.upgradeMaterials(role, stage);
            entry.putIntArray("materials", materials);
            for (int i = 0; i < materials.length; i++) requiredMaterials[i] += materials[i];
            entry.putInt("missing", structure.missing(role, stage));
            entry.putInt("coverage", role == StellarStructureTiers.Role.NETWORK
                    ? structure.networkSlotCoverage() : structure.coverage(role, stage.tier()));
            if (role == StellarStructureTiers.Role.NETWORK) {
                entry.putInt("occupied", structure.networkOccupiedSlots());
                entry.putInt("slots", StarLifterStructure.templateCount('K'));
            }
            int from = entry.getInt("from");
            if (from > 0 && from < 4) {
                var material = StellarEvolutionCommands.upgradeMaterial(from);
                int owned = materialStock[from - 1];
                entry.putString("material", material.getDescriptionId());
                entry.putInt("available", owned);
                entry.putBoolean("upgrade", currentTier >= from && progress.level("fabrication_" + (from + 1)) > 0
                        && owned > 0 && machine.canManageEvolution(player, site.owner)
                        && StellarEvolutionCommands.canUpgradeAt(player, BlockPos.of(entry.getLong("pos"))));
            }
            roles.add(entry);
        }
        result.put("roles", roles);
        var materials = new ListTag();
        for (int i = 0; i < requiredMaterials.length; i++) {
            if (requiredMaterials[i] == 0) continue;
            var row = new CompoundTag();
            row.putString("id", StellarEvolutionCommands.upgradeMaterial(i + 1).getDescriptionId());
            row.putInt("required", requiredMaterials[i]);
            row.putInt("missing", Math.max(0, requiredMaterials[i] - materialStock[i]));
            row.putInt("inventory", materialStock[i]);
            row.putInt("ae", aeStock[i]);
            materials.add(row);
        }
        result.put("materials", materials);
        if (site.modernization != null) {
            result.put("project", site.modernization.save());
            if (site.modernization.getState() == StellarModernizationProject.State.ACTIVE) {
                result.putString("projectWait", machine.evolution().modernizationWait(site.modernization));
            }
        }
        return result;
    }

    static CompoundTag candidates(StarLifterControllerMachine machine, ServerPlayer player,
                                  StellarEvolutionSavedData.Site site, int targetTier) {
        var result = new CompoundTag();
        if (!machine.isStructureAvailable()) return result;
        var level = player.serverLevel();
        StarLifterStructure.forEachFunctionalBlock(machine.getPos(), machine.getFrontFacing(), (pos, role) -> {
            if (!StellarEvolutionCommands.canUpgradeAt(player, pos)) return;
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) return;
            var state = chunk.getBlockState(pos);
            int tier = role == StellarStructureTiers.Role.CONTROLLER ? site.controllerTier
                    : state.hasProperty(StellarTierBlock.TIER) ? state.getValue(StellarTierBlock.TIER) : 0;
            if (tier <= 0 || tier >= targetTier) return;
            var key = role.name();
            // Finish the upgrade nearest to the target tier first.
            if (result.contains(key) && result.getCompound(key).getInt("from") >= tier) return;
            var entry = new CompoundTag();
            entry.putLong("pos", pos.asLong());
            entry.putInt("from", tier);
            result.put(key, entry);
        });
        return result;
    }
}
