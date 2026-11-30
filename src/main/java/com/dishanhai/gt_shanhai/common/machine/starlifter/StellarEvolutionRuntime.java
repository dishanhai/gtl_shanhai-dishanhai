package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.gtladd.gtladditions.common.machine.multiblock.part.WirelessEnergyNetworkTerminalPartMachineBase;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEvolutionSavedData.Commit.*;
import static java.math.BigInteger.ONE;
import static java.math.BigInteger.ZERO;

final class StellarEvolutionRuntime {
    private long visualTick = Long.MIN_VALUE;
    private long settledTick = Long.MIN_VALUE;
    private StarLifterVisualState.Mode visualMode = StarLifterVisualState.Mode.IDLE;
    private int visualLoad;
    private int visualProgress;
    private boolean catalystsAligned;
    private long catalystCheckTick = Long.MIN_VALUE;
    private final int[] collectorTiers = new int[StellarReserve.DEPTHS];

    int collectorInterlocks(int activeTier) {
        int compatible = 0;
        for (int tier = activeTier - 1; tier < collectorTiers.length; tier++) compatible |= collectorTiers[tier];
        int installed = 0;
        for (int tier : collectorTiers) installed |= tier;
        return installed & ~compatible;
    }

    StarLifterVisualState.Mode visualMode(long tick) {
        return currentVisualMode(visualMode, visualTick, tick);
    }

    static StarLifterVisualState.Mode currentVisualMode(StarLifterVisualState.Mode sampled, long sampleTick, long tick) {
        // Recipe ticks can briefly skip a sample. Hold it for one broadcast interval so a missed sample cannot restart ignition.
        return sampleTick <= tick && sampleTick >= tick - StarLifterWorld.VISUAL_SYNC_TICKS
                ? sampled : StarLifterVisualState.Mode.IDLE;
    }

    int visualLoad(long tick) { return visualMode(tick) == StarLifterVisualState.Mode.IDLE ? 0 : visualLoad; }
    int visualProgress(long tick) { return visualMode(tick) == StarLifterVisualState.Mode.IDLE ? 0 : visualProgress; }

    boolean recentlySettled(long tick) { return settledTick != Long.MIN_VALUE && tick - settledTick <= 4; }
    private static final int EXPORT_KEYS_PER_PASS = 12;
    private final StarLifterControllerMachine machine;
    private StellarStructureTiers structure;
    private GTRecipe lastSource;
    private StellarHarvestRecipe harvest;
    private Configuration cached;

    record ActiveHarvest(GTRecipe recipe, int progress, int duration, long energyPerTick,
                         long parallels,
                         net.minecraft.resources.ResourceLocation id, StarLifterVisualState.Mode mode) {}

    ActiveHarvest activeHarvest(ServerLevel level, StellarEvolutionSavedData.Site site) {
        var rules = StellarEvolutionConfig.current();
        var plan = harvest(level, site.harvestRecipe);
        if (rules == null || plan == null || !machine.isStructureAvailable()) return null;
        var data = StellarEvolutionSavedData.get(level.getServer());
        var configuration = configure(rules, structure(level, site), data.progress(site.owner), plan);
        if (configuration.stage < StellarEvolutionConfig.harvestRecipes().getOrDefault(site.harvestRecipe, Integer.MAX_VALUE)) {
            return null;
        }
        return new ActiveHarvest(plan.source(), Math.min(site.progress, configuration.duration), configuration.duration,
                StellarBatchLedger.capacity(configuration.recipe.energy().divide(BigInteger.valueOf(configuration.duration)), ONE),
                site.lastParallel,
                site.harvestRecipe, visualMode(level.getGameTime()));
    }

    record Configuration(StellarEvolutionRules rules, StellarStructureTiers structure, long researchRevision,
                                 StellarHarvestRecipe plan, int stage, long parallel, int duration,
                                 StellarBatchLedger.Recipe<appeng.api.stacks.AEKey> recipe, BigInteger outputCapacity) {}

    StellarEvolutionRuntime(StarLifterControllerMachine machine) {
        this.machine = machine;
    }

    GlobalPos position(ServerLevel level) { return GlobalPos.of(level.dimension(), machine.getPos()); }

    StellarEvolutionSavedData.Site site(ServerLevel level) {
        return StellarEvolutionSavedData.get(level.getServer()).site(position(level));
    }

    StellarEvolutionSavedData.Site claim(ServerLevel level, UUID owner) {
        if (!StellarEvolutionSavedData.canMutate()) return null;
        var center = BlockPos.containing(StarLifterStructure.center(machine.getPos(), machine.getFrontFacing()));
        var data = StellarEvolutionSavedData.get(level.getServer());
        var site = data.claim(position(level), GlobalPos.of(level.dimension(), center),
                owner, level.getSeed(), StarLifterWorld.captureReserve(level, center).spent(), StellarEvolutionConfig.current());
        if (site != null) {
            try (var journal = new StellarPortJournal()) {
                journal.watch(machine);
                machine.setEvolutionOwner(owner);
                data.commit(level, ACTIVATE, journal);
            }
            StellarLegacy.observe(level, machine);
        }
        return site;
    }

    void structureChanged() { structure = null; }

    StellarStructureTiers structure(ServerLevel level, StellarEvolutionSavedData.Site site) {
        if (structure != null) return structure;
        var snapshot = new StellarStructureTiers();
        if (!machine.isStructureAvailable()) return snapshot;
        java.util.Arrays.fill(collectorTiers, 0);
        var facing = machine.getFrontFacing();
        var center = StarLifterStructure.center(machine.getPos(), facing);
        StarLifterStructure.forEachFunctionalBlock(machine.getPos(), facing, (pos, role) -> {
            if (role == StellarStructureTiers.Role.CONTROLLER) {
                snapshot.add(role, site.controllerTier);
            } else {
                var chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                        SectionPos.blockToSectionCoord(pos.getZ()));
                if (chunk == null) return;
                var state = chunk.getBlockState(pos);
                if (state.hasProperty(StellarTierBlock.TIER)) {
                    int tier = state.getValue(StellarTierBlock.TIER);
                    snapshot.add(role, tier);
                    if (role == StellarStructureTiers.Role.EXTRACTION) {
                        collectorTiers[tier - 1] |= StarLifterStructure.collectorBit(center, facing, pos);
                    }
                }
            }
        });
        structure = snapshot;
        var rules = StellarEvolutionConfig.current();
        if (rules != null && StellarEvolutionSavedData.canMutate()) {
            var data = StellarEvolutionSavedData.get(level.getServer());
            var progress = data.progress(site.owner);
            var records = site.certifications.copy();
            if (StellarEvolutionTerminalData.certify(records, rules, snapshot, progress.stage(),
                    progress.operatingStage(rules, snapshot), level.getGameTime())) {
                site.certifications = records;
                data.setDirty();
            }
        }
        return snapshot;
    }

    void tick(ServerLevel level, StellarEvolutionSavedData.Site site) {
        if (!StellarEvolutionSavedData.canMutate()) return;
        long tick = level.getGameTime();
        visualTick = tick;
        visualMode = StarLifterVisualState.Mode.IDLE;
        visualLoad = 0;
        visualProgress = 0;
        if (!machine.isStructureAvailable() || !machine.isWorkingEnabled() || !machine.ownsEvolution(site.owner)) return;
        var rules = StellarEvolutionConfig.current();
        if (rules == null) return;
        var data = StellarEvolutionSavedData.get(level.getServer());
        var research = data.progress(site.owner);
        var plan = harvest(level, site.harvestRecipe);
        if (plan == null) return;

        if (tick % 4 != 0) {
            advance(level, data, site, rules, research, plan, null);
            return;
        }
        try (var journal = new StellarPortJournal()) {
            advance(level, data, site, rules, research, plan, journal);
            if (journal.requiresCheckpoint()) data.commit(level, TRANSFER, journal);
        } catch (RuntimeException failure) {
            throw data.abort(level, TRANSFER, failure);
        }
    }

    private void advance(ServerLevel level, StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                         StellarEvolutionRules rules, StellarEvolutionProgress research, StellarHarvestRecipe plan,
                         StellarPortJournal journal) {
        long tick = level.getGameTime();
        boolean transferTick = journal != null;
        if (transferTick && !site.holdOutput) flush(site, plan, journal);
        var snapshot = structure(level, site);
        if (transferTick && tick % 20 == 0 && research.processQueue(rules, snapshot)) journal.checkpoint();
        var configuration = configure(rules, snapshot, research, plan);
        var stage = configuration.stage;
        if (stage < StellarEvolutionConfig.harvestRecipes().getOrDefault(site.harvestRecipe, Integer.MAX_VALUE)) return;
        var recipe = configuration.recipe;
        long theoretical = configuration.parallel;
        long requested = Math.min(theoretical, site.userLimit);
        if (requested == 0) return;
        visualMode = StarLifterVisualState.Mode.SCANNING;
        var demand = BigInteger.valueOf(requested);

        visualProgress = StarLifterVisualState.telemetryLevel(site.progress, configuration.duration);
        if (!transferTick && site.progress >= configuration.duration) {
            if (site.lastParallel == 0) applyVisualLimit(site.lastLimit);
            return;
        }
        if (!transferTick && site.stock.energy().compareTo(recipe.energy()) < 0) return;
        catalystsAligned = plan.catalystsMatch(machine);
        catalystCheckTick = tick;
        if (!catalystsAligned) return;

        // Only draw or advance while the current recipe's circuit is present.
        if (transferTick) {
            importInputs(site, plan, recipe, demand, journal);
            var neededEu = recipe.energy().multiply(demand).subtract(site.stock.energy()).max(ZERO);
            debitEnergy(site, StellarBatchLedger.capacity(neededEu, ONE), journal);
        }

        boolean advancing = site.progress < configuration.duration && site.stock.energy().compareTo(recipe.energy()) >= 0;
        if (advancing) {
            site.progress++;
            data.setDirty();
        }
        visualProgress = StarLifterVisualState.telemetryLevel(site.progress, configuration.duration);
        if (advancing) {
            long recent = settledTick != Long.MIN_VALUE && tick - settledTick <= (long) configuration.duration + 4
                    ? site.lastParallel : 0;
            visualLoad = StarLifterVisualState.throughputLevel(Math.max(1, Math.min(requested, recent)), configuration.duration);
            visualMode = StarLifterVisualState.extractionMode(visualLoad);
        }
        if (site.progress < configuration.duration || !transferTick) return;

        var targets = targets(data, site, configuration, research);
        long minimum = site.requireFullBatch ? site.userLimit : 1;
        var result = site.stock.execute(site.stock.sequence() + 1, recipe, requested, minimum, configuration.outputCapacity,
                targets, research.ledger(), site.priority);
        if (site.lastParallel != result.parallel() || !site.lastLimit.equals(result.limit().name().toLowerCase(Locale.ROOT))) {
            site.lastParallel = result.parallel();
            site.lastLimit = result.limit().name().toLowerCase(Locale.ROOT);
            data.setDirty();
        }
        if (result.parallel() > 0) {
            settledTick = tick;
            visualLoad = StarLifterVisualState.throughputLevel(result.parallel(), configuration.duration);
            visualMode = StarLifterVisualState.extractionMode(visualLoad);
            site.progress = 0;
            journal.checkpoint();
        } else {
            applyVisualLimit(site.lastLimit);
        }
    }

    private void applyVisualLimit(String limit) {
        visualMode = switch (limit) {
            case "output" -> StarLifterVisualState.Mode.OVERLOAD;
            case "reserve" -> StarLifterVisualState.Mode.DEPLETED;
            case "sequence" -> StarLifterVisualState.Mode.FAULT;
            default -> StarLifterVisualState.Mode.SCANNING;
        };
    }

    static List<StellarBatchLedger.Target> targets(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                                                  Configuration configuration, StellarEvolutionProgress research) {
        var rules = configuration.rules;
        int stage = configuration.stage;
        var activeTargets = activeStars(data, site, rules, research, stage);
        int count = activeTargets.size();
        if (count == 0) return List.of();
        int cursor = (int) (site.stock.sequence() % count);
        var targets = new ArrayList<StellarBatchLedger.Target>(count);
        for (int i = 0; i < count; i++) {
            var star = activeTargets.get((cursor + i) % count);
            targets.add(new StellarBatchLedger.Target(star.reserve(), rules.stages().get(stage).tier(), star.researchFactor(rules)));
        }
        return targets;
    }

    static List<StellarEvolutionSavedData.Star> activeStars(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                                                           StellarEvolutionRules rules, StellarEvolutionProgress research, int stage) {
        var activeTargets = site.targets.stream().map(data::star).filter(star -> star.requiredStage(rules) <= stage
                        && (!star.artificial() || StellarHarvestRecipe.ID.equals(site.harvestRecipe)))
                .limit(connectionLimit(research, rules, stage)).toList();
        if (!activeTargets.isEmpty()) return activeTargets;
        var home = data.star(site.home);
        return home.requiredStage(rules) <= stage && (!home.artificial() || StellarHarvestRecipe.ID.equals(site.harvestRecipe))
                ? List.of(home) : List.of();
    }

    private void importInputs(StellarEvolutionSavedData.Site site, StellarHarvestRecipe plan,
                              StellarBatchLedger.Recipe<AEKey> recipe, BigInteger demand, StellarPortJournal journal) {
        var receipts = new LinkedHashMap<AEKey, Long>();
        for (var input : recipe.inputs().entrySet()) {
            var missing = input.getValue().multiply(demand).subtract(site.stock.inputs().getOrDefault(input.getKey(), ZERO));
            long requested = StellarBatchLedger.capacity(missing.max(ZERO), ONE);
            long moved = plan.move(machine, IO.IN, input.getKey(), requested, journal);
            if (moved < 0 || moved > requested) throw new IllegalStateException("Invalid stellar input receipt");
            if (moved > 0) receipts.put(input.getKey(), moved);
        }
        if (receipts.isEmpty()) return;
        receipts.forEach(site.stock::depositInput);
        journal.portReceipt();
    }

    private void debitEnergy(StellarEvolutionSavedData.Site site, long requested, StellarPortJournal journal) {
        if (requested <= 0) return;
        long remaining = requested;
        for (var part : machine.getParts()) {
            var hatch = localEnergyHatch(part);
            if (hatch == null) continue;
            long draw = Math.min(remaining, hatch.energyContainer.getEnergyStored());
            if (draw <= 0) continue;
            journal.watch(hatch);
            long received = hatch.energyContainer.removeEnergy(draw);
            if (received < 0 || received > draw) throw new IllegalStateException("Invalid stellar energy receipt");
            remaining -= received;
            if (remaining == 0) break;
        }
        if (remaining > 0) {
            for (var part : machine.getParts()) {
                var terminal = wirelessEnergyInput(part);
                if (terminal == null || terminal.getUUID() == null) continue;
                var energy = terminal.getEnergyContainer();
                long draw = Math.min(remaining, energy.getEnergyStored());
                if (draw <= 0) continue;
                journal.watchWireless(terminal.getUUID());
                long received = energy.removeEnergy(draw);
                if (received < 0 || received > draw) throw new IllegalStateException("Invalid wireless energy receipt");
                remaining -= received;
                if (remaining == 0) break;
            }
        }
        if (remaining == requested) return;
        site.stock.depositEnergy(requested - remaining);
        journal.portReceipt();
    }

    private static EnergyHatchPartMachine localEnergyHatch(IMultiPart part) {
        // The generic energy aggregate may include remote accounts with independent persistence.
        return part instanceof EnergyHatchPartMachine hatch && hatch.energyContainer.getInputVoltage() > 0
                && hatch.energyContainer.getClass() == NotifiableEnergyContainer.class ? hatch : null;
    }

    private static WirelessEnergyNetworkTerminalPartMachineBase wirelessEnergyInput(IMultiPart part) {
        return part instanceof WirelessEnergyNetworkTerminalPartMachineBase terminal
                && terminal.getEnergyContainer().getHandlerIO() == IO.IN ? terminal : null;
    }

    private Configuration configure(StellarEvolutionRules rules, StellarStructureTiers structure,
                                    StellarEvolutionProgress research, StellarHarvestRecipe plan) {
        if (cached != null && cached.rules == rules && cached.structure == structure && cached.plan == plan
                && cached.researchRevision == research.revision()) return cached;
        cached = evaluate(rules, structure, research, plan, research.operatingStage(rules, structure));
        return cached;
    }

    static Configuration evaluate(StellarEvolutionRules rules, StellarStructureTiers structure,
                                  StellarEvolutionProgress research, StellarHarvestRecipe plan, int stage) {
        return evaluate(rules, structure, research, plan, stage, "", null);
    }

    static Configuration evaluate(StellarEvolutionRules rules, StellarStructureTiers structure,
                                  StellarEvolutionProgress research, StellarHarvestRecipe plan, int stage,
                                  String tracedEffect, StellarEvaluationTrace trace) {
        var base = plan.settlement();
        if (stage < 0) {
            return new Configuration(rules, structure, research.revision(), plan, -1, 0, 1, base, ZERO);
        }
        long parallel = theoretical(rules, research, structure, stage);
        int tier = rules.stages().get(stage).tier();
        var scale = BigInteger.valueOf(1000);
        var researchQuality = BigInteger.valueOf(structure.average(StellarStructureTiers.Role.EXTRACTION, tier,
                rules.researchPermille()));
        var energyQuality = BigInteger.valueOf(structure.average(StellarStructureTiers.Role.ENERGY, tier,
                rules.energyPermille()));
        var researchTrace = tracedEffect.equals("research") ? trace : null;
        var energyTrace = tracedEffect.equals("energy") ? trace : null;
        var researchInput = research.applyEffect(rules, stage, "research", base.researchRate(), researchTrace);
        var rate = researchInput.multiply(researchQuality).divide(scale);
        if (researchTrace != null) trace.add("extraction_quality", researchInput, researchQuality, rate);
        var energyInput = research.applyEffect(rules, stage, "energy", base.energy(), energyTrace);
        var energy = energyInput.multiply(energyQuality).divide(scale).max(ONE);
        if (energyTrace != null) trace.add("energy_quality", energyInput, energyQuality, energy);
        var outputs = new java.util.LinkedHashMap<appeng.api.stacks.AEKey, BigInteger>();
        base.outputs().forEach((key, quantity) -> outputs.put(key, research.applyEffect(rules, stage, "yield", quantity)));
        var recipe = new StellarBatchLedger.Recipe<>(base.inputs(), outputs, energy, base.reserve(), rate);
        var speed = research.applyEffect(rules, stage, "speed", scale, tracedEffect.equals("speed") ? trace : null);
        var baseDuration = BigInteger.valueOf(plan.source().duration);
        int duration = baseDuration.multiply(scale).divide(speed).max(ONE).intValueExact();
        if (trace != null && tracedEffect.equals("speed")) trace.add("duration", baseDuration, speed, BigInteger.valueOf(duration));
        var outputCapacity = research.applyEffect(rules, stage, "transfer",
                recipe.outputUnits().multiply(BigInteger.valueOf(parallel)), tracedEffect.equals("transfer") ? trace : null);
        return new Configuration(rules, structure, research.revision(), plan, stage, parallel, duration, recipe, outputCapacity);
    }

    static int connectionLimit(StellarEvolutionProgress research, StellarEvolutionRules rules, int stage) {
        return connectionLimit(research, rules, stage, null);
    }

    static int connectionLimit(StellarEvolutionProgress research, StellarEvolutionRules rules, int stage, StellarEvaluationTrace trace) {
        int base = rules.stages().get(stage).connections();
        if (trace != null) trace.add("base_connections", ZERO, BigInteger.valueOf(base), BigInteger.valueOf(base));
        if (stage != 14) return base;
        long bonus = research.level("infinite_network") * 8L;
        var raw = BigInteger.valueOf(base + bonus);
        if (trace != null && bonus > 0) {
            trace.add("connection_bonus", "infinite_network", BigInteger.valueOf(base), BigInteger.valueOf(bonus), raw);
            return trace.limit("connection_cap", raw, BigInteger.valueOf(StellarEvolutionRules.MAX_CONNECTIONS)).intValueExact();
        }
        return (int) Math.min(StellarEvolutionRules.MAX_CONNECTIONS, base + bonus);
    }

    static long theoretical(StellarEvolutionRules rules, StellarEvolutionProgress research, StellarStructureTiers snapshot, int stage) {
        return theoretical(rules, research, snapshot, stage, null);
    }

    static long theoretical(StellarEvolutionRules rules, StellarEvolutionProgress research, StellarStructureTiers snapshot,
                            int stage, StellarEvaluationTrace trace) {
        if (stage < 0) return 0;
        var settings = rules.stages().get(stage);
        var structural = snapshot.capacity(StellarStructureTiers.Role.PARALLEL, settings.tier(), rules.tiers());
        var compute = snapshot.capacity(StellarStructureTiers.Role.COMPUTE, settings.tier(), rules.tiers());
        var stability = snapshot.capacity(StellarStructureTiers.Role.STABILITY, settings.tier(), rules.tiers());
        var extraction = snapshot.capacity(StellarStructureTiers.Role.EXTRACTION, settings.tier(), rules.tiers());
        var transfer = snapshot.capacity(StellarStructureTiers.Role.TRANSFER, settings.tier(), rules.tiers());
        if (trace != null) trace.add("base_parallel", ZERO, structural, structural);
        var synergyPercent = equilibrium(rules, research, snapshot, stage, trace);
        var coordinated = structural.multiply(synergyPercent).divide(BigInteger.valueOf(100));
        var stageCap = BigInteger.valueOf(settings.parallel());
        if (trace == null) {
            return coordinated.min(compute).min(stability).min(extraction).min(transfer)
                    .multiply(research.parallelMultiplier(rules, stage)).min(stageCap).longValueExact();
        }
        trace.add("synergy", structural, synergyPercent, coordinated);
        var limited = trace.limit("compute", coordinated, compute);
        limited = trace.limit("stability", limited, stability);
        limited = trace.limit("extraction", limited, extraction);
        limited = trace.limit("transfer", limited, transfer);
        var multiplier = research.parallelMultiplier(rules, stage, trace);
        var theoretical = limited.multiply(trace.unclippedMultiplier());
        var raw = limited.multiply(multiplier);
        trace.add("multiply", limited, trace.unclippedMultiplier(), theoretical);
        trace.add("engine_capacity", theoretical, multiplier, raw);
        var capped = trace.limit("stage_limit", raw, stageCap);
        return trace.limit("hard_cap", capped, BigInteger.valueOf(Long.MAX_VALUE)).longValueExact();
    }

    static BigInteger equilibrium(StellarEvolutionRules rules, StellarEvolutionProgress research,
                                  StellarStructureTiers structure, int stage) {
        return equilibrium(rules, research, structure, stage, null);
    }

    static BigInteger equilibrium(StellarEvolutionRules rules, StellarEvolutionProgress research,
                                  StellarStructureTiers structure, int stage, StellarEvaluationTrace trace) {
        var nodes = structure.capacity(StellarStructureTiers.Role.NETWORK, rules.stages().get(stage).tier(), rules.tiers());
        var base = BigInteger.valueOf(100 + rules.nodeSynergyPercent() * Math.max(0, nodes.bitLength() - 1));
        if (trace != null) trace.add("network_coordination", nodes, BigInteger.valueOf(rules.nodeSynergyPercent()), base);
        return research.applyEffect(rules, stage, "synergy", base, trace);
    }

    private void flush(StellarEvolutionSavedData.Site site, StellarHarvestRecipe plan, StellarPortJournal journal) {
        if (site.stock.outputs().isEmpty()) return;
        var keys = new ArrayList<>(site.stock.outputs().keySet());
        int visits = Math.min(EXPORT_KEYS_PER_PASS, keys.size());
        var receipts = new LinkedHashMap<AEKey, Long>();
        for (int i = 0; i < visits; i++) {
            var key = keys.get(Math.floorMod(site.exportCursor++, keys.size()));
            long requested = StellarBatchLedger.capacity(site.stock.outputs().get(key), ONE);
            long moved = plan.move(machine, IO.OUT, key, requested, journal);
            if (moved < 0 || moved > requested) throw new IllegalStateException("Invalid stellar output receipt");
            if (moved > 0) receipts.put(key, moved);
        }
        if (receipts.isEmpty()) return;
        receipts.forEach((key, moved) -> site.stock.flushOutput(key, moved, ignored -> moved));
        journal.portReceipt();
    }

    StellarHarvestRecipe harvest(ServerLevel level) { return harvest(level, StellarHarvestRecipe.ID); }

    StellarHarvestRecipe harvest(ServerLevel level, net.minecraft.resources.ResourceLocation id) {
        var recipe = level.getRecipeManager().byKey(id).orElse(null);
        if (!(recipe instanceof GTRecipe gtRecipe) || gtRecipe.recipeType != machine.getRecipeType()) {
            lastSource = null;
            harvest = null;
        } else if (gtRecipe != lastSource) {
            lastSource = gtRecipe;
            harvest = null;
            try {
                harvest = StellarHarvestRecipe.compile(gtRecipe);
            } catch (IllegalArgumentException invalid) {
                GTDishanhaiMod.LOGGER.warn("Failed to compile stellar harvest recipe {}", gtRecipe.id, invalid);
            }
        }
        return harvest;
    }

    boolean selectHarvest(ServerLevel level, StellarEvolutionSavedData.Site site, int stage,
                          net.minecraft.resources.ResourceLocation id) {
        var allowed = StellarEvolutionConfig.harvestRecipes().get(id);
        if (allowed == null || stage < allowed || machine.isWorkingEnabled() && site.progress != 0 || harvest(level, id) == null) {
            return false;
        }
        if (!site.harvestRecipe.equals(id)) {
            site.harvestRecipe = id;
            site.progress = 0;
        }
        return true;
    }

    CompoundTag summary(ServerLevel level) {
        var summary = new CompoundTag();
        var site = site(level);
        var rules = StellarEvolutionConfig.current();
        if (site == null || rules == null) return summary;
        var data = StellarEvolutionSavedData.get(level.getServer());
        var research = data.progress(site.owner);
        var snapshot = structure(level, site);
        int stage = research.operatingStage(rules, snapshot);
        var star = data.star(site.home);
        var reserve = star.reserve();
        summary.putInt("tier", site.controllerTier);
        summary.putLong("revision", research.revision());
        summary.putInt("stage", research.stage());
        summary.putInt("operating", stage);
        summary.putInt("operatingTier", stage < 0 ? 0 : rules.stages().get(stage).tier());
        summary.putLong("parallelCap", stage < 0 ? 0 : rules.stages().get(stage).parallel());
        summary.putLong("theoretical", theoretical(rules, research, snapshot, stage));
        summary.putLong("parallel", site.lastParallel);
        summary.putString("limit", site.lastLimit);
        boolean formed = machine.isStructureAvailable();
        summary.putBoolean("online", formed);
        if (formed) {
            var parts = machine.getParts();
            summary.putBoolean("missingEnergyHatch", parts.stream().noneMatch(part ->
                    localEnergyHatch(part) != null || wirelessEnergyInput(part) != null));
            var plan = harvest(level, site.harvestRecipe);
            if (plan != null) {
                summary.putString("harvestName", plan.source().data.getString("channel"));
                summary.putString("harvestId", site.harvestRecipe.toString());
                var active = activeHarvest(level, site);
                if (active != null) {
                    summary.putInt("harvestDuration", active.duration());
                    summary.putBoolean("catalystMismatch", machine.isWorkingEnabled() && !catalystsAligned
                            && catalystCheckTick >= level.getGameTime() - 4);
                }
                for (var key : plan.settlement().inputs().keySet()) {
                    if (parts.stream().noneMatch(part -> StellarHarvestRecipe.supportsInput(part, key))) {
                        summary.putBoolean(key instanceof AEFluidKey ? "missingFluidHatch" : "missingItemBus", true);
                    }
                }
            }
        }
        summary.putBoolean("working", machine.isWorkingEnabled());
        summary.putLong("batch", site.stock.sequence());
        summary.putInt("progress", site.progress);
        summary.putInt("targets", site.targets.size());
        summary.putInt("connections", stage < 0 ? 0 : connectionLimit(research, rules, stage));
        summary.putInt("inputKeys", site.stock.inputs().size());
        summary.putInt("starType", Math.max(0, StarLifterVisualState.spectrum(star.typeId()) - 1));
        summary.putInt("starReservePermille", reserve.original().signum() == 0 ? 0 :
                reserve.remaining().multiply(BigInteger.valueOf(1000)).divide(reserve.original()).intValueExact());
        summary.putString("energyBuffered", site.stock.energy().toString());
        summary.putString("outputBuffered", site.stock.outputStored().toString());
        summary.putString("research", research.ledger().available().toString());
        summary.putString("remaining", reserve.remaining().toString());
        summary.putString("accessible", stage < 0 ? "0" : reserve.accessible(rules.stages().get(stage).tier()).toString());
        var layers = new net.minecraft.nbt.ListTag();
        var remainingLayers = reserve.remainingLayers();
        for (int i = 0; i < StellarReserve.DEPTHS; i++) {
            var layer = new CompoundTag();
            layer.putString("remaining", remainingLayers.get(i).toString());
            layer.putString("original", reserve.originalLayers().get(i).toString());
            layers.add(layer);
        }
        summary.put("layers", layers);
        if (research.stage() + 1 < rules.stages().size()) {
            var target = rules.stages().get(research.stage() + 1);
            summary.putString("nextTechnology", target.prerequisite());
            summary.putBoolean("nextResearched", research.level(target.prerequisite()) > 0);
        }
        summary.putUUID("star", site.home);
        return summary;
    }
}
