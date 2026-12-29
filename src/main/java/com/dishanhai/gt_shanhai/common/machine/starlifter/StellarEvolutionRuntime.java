package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.culture.CultureEvents;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch;
import com.dishanhai.gt_shanhai.common.personnel.PersonnelService;
import com.gtladd.gtladditions.common.machine.multiblock.part.WirelessEnergyNetworkTerminalPartMachineBase;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNetwork;

import javax.annotation.Nullable;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import static com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEvolutionSavedData.Commit.*;
import static java.math.BigInteger.ONE;
import static java.math.BigInteger.ZERO;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
final class StellarEvolutionRuntime {
    private static final StellarStructureTiers UNAVAILABLE_STRUCTURE = new StellarStructureTiers();
    static final int TRANSFER_PERIOD = 4;
    private record TransferTick(StellarEvolutionRuntime runtime, ServerLevel level, StellarEvolutionSavedData.Site site) {}
    private static final Map<MinecraftServer, List<TransferTick>> TRANSFERS = new WeakHashMap<>();
    record HarvestBlock(StellarEvolutionSavedData.Site site, net.minecraft.resources.ResourceLocation recipe,
                        long tick, String limit) {
        boolean matches(StellarEvolutionSavedData.Site currentSite) {
            return site == currentSite && recipe.equals(currentSite.harvestRecipe);
        }

        HarvestBlock recheck(StellarBatchLedger.Limit current, long now) {
            boolean same = switch (limit) {
                case "reserve" -> current == StellarBatchLedger.Limit.RESERVE;
                case "input" -> current == StellarBatchLedger.Limit.INPUT;
                case "energy" -> current == StellarBatchLedger.Limit.ENERGY;
                default -> false;
            };
            return same ? new HarvestBlock(site, recipe, now, limit) : null;
        }
    }
    private HarvestBlock harvestBlock;
    private long visualTick = Long.MIN_VALUE;
    private long settledTick = Long.MIN_VALUE;
    private int lastSettledStage = -1;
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

    /** Only a real probe or a limit proven against the current configuration is a confirmed blocker. */
    String captureBlocker(StellarEvolutionSavedData.Site site, long tick) {
        return machine.isWorkingEnabled() && machine.isStructureAvailable() ? harvestLimit(site, tick, "") : "";
    }

    private String harvestLimit(StellarEvolutionSavedData.Site site, long tick, String provisional) {
        var sample = harvestBlock;
        if (sample == null || !sample.matches(site)) return provisional;
        return stableHarvestLimit(sample.limit(), sample.tick(), tick, provisional);
    }

    static String stableHarvestLimit(String confirmed, long sampledAt, long tick, String provisional) {
        return !confirmed.isEmpty() && sampledAt <= tick && sampledAt >= tick - TRANSFER_PERIOD
                ? confirmed : provisional;
    }

    void clearHarvestBlock() {
        harvestBlock = null;
    }

    private void observeHarvestBlock(StellarEvolutionSavedData.Site site, String limit) {
        harvestBlock = new HarvestBlock(site, site.harvestRecipe, visualTick, limit);
        applyVisualLimit(limit);
    }

    int visualLoad(long tick) { return visualMode(tick) == StarLifterVisualState.Mode.IDLE ? 0 : visualLoad; }
    int visualProgress(long tick) { return visualMode(tick) == StarLifterVisualState.Mode.IDLE ? 0 : visualProgress; }

    boolean recentlySettled(long tick) { return settledTick != Long.MIN_VALUE && tick - settledTick <= 4; }
    private static final int EXPORT_KEYS_PER_PASS = 12;
    private static final int INITIAL_UPGRADE_BATCH = 16;
    private static final int MAX_UPGRADE_BATCH = 512;
    private final StarLifterControllerMachine machine;
    private long millenniumPaidTick = Long.MIN_VALUE;
    private StellarStructureTiers structure;
    private long structureRevision;
    private StellarEngineeringCertification.Scan certificationScan;
    private record CertificationRequester(UUID id, String role) {}
    private CertificationRequester certificationRequester;
    private StellarEvolutionSavedData.Site personnelProjectSite;
    private String personnelProjectId;
    private TickableSubscription certificationSubscription;
    private TickableSubscription modernizationSubscription;
    private TickableSubscription pausedExportSubscription;
    private int modernizationBatch = INITIAL_UPGRADE_BATCH;
    private UUID modernizationProgressId;
    private String modernizationWait = "pending";
    private StellarEvolutionRules scanRules;
    private record CertificationKey(StellarEvolutionRules rules, StellarStructureTiers structure, long structureRevision,
                                    long researchRevision, BigInteger points, long parallel, boolean energy, boolean resonance) {}
    private CertificationKey certificationKey;
    private StellarEngineeringCertification.Assessment certificationAssessment;
    private record HarvestSource(GTRecipe source, StellarHarvestRecipe plan) {}
    private final Map<net.minecraft.resources.ResourceLocation, HarvestSource> harvests = new java.util.HashMap<>();
    private StellarHarvestRecipe enrichedSpectrum;
    private Configuration cached;
    private StellarHarvestRecipe cachedSource;
    private record TargetCache(StellarEvolutionSavedData.Site site, Configuration configuration, long starRevision,
                               List<UUID> selection, List<StellarBatchLedger.Target> targets) {}
    private TargetCache targetCache;
    private StellarExperimentBook observedExperiment;
    private record TaskKey(StellarEvolutionRules rules, StellarEvolutionSavedData.Site site, StellarStructureTiers structure,
                           long revision, BigInteger earned, BigInteger spent, long experimentRevision) {}
    private TaskKey taskKey;
    private CompoundTag taskSnapshot;

    CompoundTag tasks(ServerLevel level, StellarEvolutionSavedData.Site site, StellarEvolutionRules rules,
                      StellarEvolutionProgress progress, StellarStructureTiers structure) {
        observeTasks(level, site, rules, progress, structure);
        if (taskSnapshot == null) taskSnapshot = rules.tasks().snapshot(rules, progress, structure, site.taskHistory, site.experiments);
        return taskSnapshot;
    }

    private void observeTasks(ServerLevel level, StellarEvolutionSavedData.Site site, StellarEvolutionRules rules,
                              StellarEvolutionProgress progress, StellarStructureTiers structure) {
        var key = new TaskKey(rules, site, structure, progress.revision(), progress.ledger().earned(), progress.ledger().spent(),
                site.experiments.getRevision());
        if (key.equals(taskKey)) return;
        taskSnapshot = null;
        if (!StellarEvolutionSavedData.canMutate()) return;
        taskKey = key;
        if (rules.tasks().observe(rules, progress, structure, site.taskHistory, level.getGameTime(), site.experiments)) {
            StellarEvolutionSavedData.get(level.getServer()).setDirty();
        }
    }

    record ActiveHarvest(GTRecipe recipe, int progress, int duration, long energyPerTick,
                         long parallels,
                         net.minecraft.resources.ResourceLocation id, StarLifterVisualState.Mode mode) {}

    ActiveHarvest activeHarvest(ServerLevel level, StellarEvolutionSavedData.Site site) {
        var rules = StellarEvolutionConfig.current();
        var plan = harvest(level, site.harvestRecipe, site);
        if (rules == null || plan == null || !machine.isStructureAvailable()) return null;
        var data = StellarEvolutionSavedData.get(level.getServer());
        var configuration = configure(rules, structure(level, site), data.progress(site.owner), plan);
        if (!meetsHarvestStage(site, configuration)) return null;
        return new ActiveHarvest(configuration.plan.source(), Math.min(site.progress, configuration.duration), configuration.duration,
                StellarBatchLedger.capacity(configuration.recipe.energy().divide(BigInteger.valueOf(configuration.duration)), ONE),
                site.lastParallel,
                site.harvestRecipe, visualMode(level.getGameTime()));
    }

    record Configuration(StellarEvolutionRules rules, StellarStructureTiers structure, long researchRevision,
                                 StellarHarvestRecipe plan, int stage, long parallel, int duration,
                                 StellarBatchLedger.Recipe<AEKey> recipe, BigInteger outputCapacity) {
        StellarOperationalBudget.Request request(StellarEvolutionSavedData.Site site, StellarEvolutionProgress research) {
            var budget = site.energyBudget.signum() > 0 && applies(rules, research, stage, StellarOperationalBudget.TECHNOLOGY)
                    ? site.energyBudget : ZERO;
            return StellarOperationalBudget.request(parallel, site.userLimit, budget, recipe.energy());
        }
    }

    static boolean applies(StellarEvolutionRules rules, StellarEvolutionProgress research, int stage, String technology) {
        var definition = rules.technologies().get(technology);
        return definition != null && stage >= definition.stage() && research.level(technology) > 0;
    }

    StellarEvolutionRuntime(StarLifterControllerMachine machine) {
        this.machine = machine;
    }

    GlobalPos position(ServerLevel level) { return GlobalPos.of(level.dimension(), machine.getPos()); }

    StellarEvolutionSavedData.Site site(ServerLevel level) {
        return StellarEvolutionSavedData.get(level.getServer()).site(position(level), machine.placedOwner());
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
            refreshPausedExport(level);
            StellarLegacy.observe(level, machine);
            var player = StellarCulture.ownerNearby(level, machine, owner);
            if (player != null) StellarCulture.capture(player, machine.getPos(), data.star(site.home), false);
        }
        return site;
    }

    void structureChanged() {
        millenniumPaidTick = Long.MIN_VALUE;
        structure = null;
        structureRevision++;
        clearHarvestBlock();
        interruptObservation();
    }

    private StellarEngineeringCertification.Assessment assessment(ServerLevel level, StellarEvolutionSavedData.Site site,
                                                                  StellarEvolutionRules rules, StellarEvolutionProgress progress) {
        var snapshot = structure(level, site);
        boolean formed = snapshot != UNAVAILABLE_STRUCTURE;
        long parallel = theoretical(rules, progress, snapshot, progress.operatingStage(rules, snapshot));
        boolean energy = formed && machine.getParts().stream().anyMatch(part ->
                localEnergyHatch(part) != null || wirelessEnergyInput(part) != null);
        var endpoint = StellarResonanceLinks.get(level.getServer()).endpoint(level, machine.getPos(), formed);
        boolean resonance = endpoint.resonant();
        var key = new CertificationKey(rules, snapshot, structureRevision, progress.revision(),
                progress.ledger().available(), parallel, energy, resonance);
        if (!key.equals(certificationKey)) {
            certificationKey = key;
            certificationAssessment = new StellarEngineeringCertification.Assessment(rules.engineering(), rules.stages(),
                    new StellarEngineeringCertification.Inputs(progress, snapshot, formed, parallel, energy, resonance));
        }
        return certificationAssessment;
    }

    boolean requestCertification(ServerLevel level, StellarEvolutionSavedData.Site site, StellarEvolutionRules rules,
                                 StellarEvolutionProgress progress, String id, long expectedRevision, ServerPlayer requester) {
        var node = rules.engineering().getNodes().get(id);
        if (certificationScan != null || structureRevision != expectedRevision || node == null
                || node.getKind() == StellarEngineeringCertification.Kind.STAGE_ADVANCEMENT
                || node.getKind() == StellarEngineeringCertification.Kind.OPERATION_PERMISSION
                || !assessment(level, site, rules, progress).unlocked(node)) return false;
        var history = site.certifications.getCompound("Nodes").getCompound(id);
        if (history.contains("last") && level.getGameTime() - history.getCompound("last").getLong("tick") < 20) return false;
        certificationScan = new StellarEngineeringCertification.Scan(id, structureRevision, level.getGameTime(), history.contains("passed"));
        certificationRequester = new CertificationRequester(requester.getUUID(), directRole(requester));
        scanRules = rules;
        certificationSubscription = machine.subscribeServerTick(() -> {
            var data = StellarEvolutionSavedData.get(level.getServer());
            var current = StellarEvolutionConfig.current();
            if (current == null || !StellarEvolutionSavedData.canMutate() || !machine.ownsEvolution(site.owner)) {
                cancelCertification();
                return;
            }
            advanceCertification(level, data, site, current, data.progress(site.owner));
        });
        return true;
    }

    long structureRevision() { return structureRevision; }

    boolean promote(ServerLevel level, StellarEvolutionSavedData.Site site, StellarEvolutionRules rules,
                    StellarEvolutionProgress progress, long expectedRevision) {
        int target = progress.stage() + 1;
        var node = rules.engineering().getNodes().get(StellarEngineeringCertification.certificationId(target));
        if (node == null) return false;
        var evaluation = assessment(level, site, rules, progress);
        if (!evaluation.valid(node) || !progress.promote(rules, structure(level, site), expectedRevision)) return false;
        long tick = level.getGameTime();
        site.engineeringLog.event(tick, "promotion", Integer.toString(target));
        recordCertification(site, node, evaluation, tick, "passed", true);
        EngineeringRecognition.markPromotion(progress.promotions().getCompound(Integer.toString(target)), target, site.home, tick);
        return true;
    }

    void cancelCertification() {
        certificationScan = null;
        certificationRequester = null;
        scanRules = null;
        if (certificationSubscription != null) certificationSubscription.unsubscribe();
        certificationSubscription = null;
    }

    void advanceCertification(ServerLevel level, StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                              StellarEvolutionRules rules, StellarEvolutionProgress progress) {
        var scan = certificationScan;
        if (scan == null || level.getGameTime() - scan.getBegan() < 12) return;
        var node = rules.engineering().getNodes().get(scan.getNode());
        boolean stale = scanRules != rules || scan.getRevision() != structureRevision;
        var requester = certificationRequester;
        cancelCertification();
        if (node == null) return;
        var evaluation = assessment(level, site, rules, progress);
        boolean valid = !stale && evaluation.valid(node);
        boolean allPassedBefore = valid && StellarCulture.allScansPassed(site, rules);
        if (valid && !site.certifications.getCompound("Nodes").getCompound(node.getId()).contains("passed")) {
            site.engineeringLog.event(level.getGameTime(), "certified", node.getId());
        }
        recordCertification(site, node, evaluation, level.getGameTime(), stale ? "stale" : valid ? "passed" : "failed", valid);
        data.commit(level, RESEARCH);
        if (node.getKind() == StellarEngineeringCertification.Kind.STRUCTURE_CERTIFICATION
                || node.getKind() == StellarEngineeringCertification.Kind.SYSTEM_CERTIFICATION) {
            if (valid && requester != null) {
                recordPersonnelCertification(level, site, requester.id(), requester.role(), node.getId());
                if (!requester.id().equals(site.owner) || StellarCulture.ownerNearby(level, machine, site.owner) == null) {
                    CultureEvents.recordWorldviewReceipt(level.getServer(), requester.id(), "stellar_certification", "passed");
                    if (!allPassedBefore && StellarCulture.allScansPassed(site, rules)) {
                        CultureEvents.recordWorldviewReceipt(level.getServer(), requester.id(), "stellar_certification", "all_passed");
                    }
                }
            }
            var employee = requester == null ? null : level.getServer().getPlayerList().getPlayer(requester.id());
            if (employee != null) {
                if (valid) com.dishanhai.gt_shanhai.common.personnel.TrainingRuntime.certified(employee, node.getId());
                else com.dishanhai.gt_shanhai.common.personnel.PersonnelService.recordFailure(employee,
                        "structure_certify", stale ? "structure_changed" : "conditions_unmet");
            }
        }
        if (!stale) {
            var player = StellarCulture.ownerNearby(level, machine, site.owner);
            if (player != null) StellarCulture.certificationCommitted(player, machine.getPos(), site, rules,
                    node.getId(), valid, allPassedBefore);
        }
    }

    void recordPersonnelCertification(ServerPlayer player, StellarEvolutionSavedData.Site site, String node) {
        recordPersonnelCertification(player.serverLevel(), site, player.getUUID(), directRole(player), node);
    }

    private void recordPersonnelCertification(ServerLevel level, StellarEvolutionSavedData.Site site, UUID player,
                                              String role, String node) {
        if (role == null) return;
        var project = personnelProject(level, site);
        var receipt = project + ":certification:" + node;
        PersonnelService.recordContribution(level.getServer(), player, "structure_certified", node,
                "stellar_certification", receipt, "", role, project);
    }

    void recordPersonnelResearch(ServerPlayer player, StellarEvolutionSavedData.Site site,
                                 StellarEvolutionProgress research, String technology, BigInteger spentBefore) {
        var role = directRole(player);
        if (role == null) return;
        recordPersonnelResearch(player.serverLevel(), site, player.getUUID(), role, research, technology, spentBefore);
    }

    private void recordPersonnelResearch(ServerLevel level, StellarEvolutionSavedData.Site site, UUID player, String role,
                                         StellarEvolutionProgress research, String technology, BigInteger spentBefore) {
        recordPersonnelResearch(level, site, player, role, technology, research.level(technology),
                research.ledger().spent().subtract(spentBefore));
    }

    private void recordPersonnelResearch(ServerLevel level, StellarEvolutionSavedData.Site site, UUID player, String role,
                                         String technology, int attainedLevel, BigInteger spent) {
        // Progress is shared across the employee's sites, so technology and attained level identify the purchase.
        var receipt = "stellar_research:" + technology + ":" + attainedLevel;
        PersonnelService.recordContribution(level.getServer(), player, "research_completed", technology,
                "stellar_research", receipt, spent.toString(), role,
                personnelProject(level, site));
    }

    void recordPersonnelRingUpgrade(ServerPlayer player, StellarEvolutionSavedData.Site site, boolean automated,
                                    int tier, int parts) {
        var role = automated ? "owner" : directRole(player);
        if (role == null) return;
        var level = player.serverLevel();
        var subject = "stellar_ring_tier_" + tier;
        var project = personnelProject(level, site);
        var receipt = project + ":upgrade:" + tier;
        var contributor = automated ? site.owner : player.getUUID();
        PersonnelService.recordContribution(level.getServer(), contributor, "engineering_milestone_reached", subject,
                "stellar_upgrade", receipt, Integer.toString(parts), role, project);
    }

    void recordPersonnelWorkEnabled(ServerPlayer player) {
        var role = directRole(player);
        if (role == null) return;
        var level = player.serverLevel();
        var site = site(level);
        if (site == null) return;
        PersonnelService.recordTrainingContribution(player, "engineering_work_enabled", "stellar_harvesting",
                "stellar_control", role, personnelProject(level, site));
    }

    private String personnelProject(ServerLevel level, StellarEvolutionSavedData.Site site) {
        if (personnelProjectSite != site) {
            var identity = "stellar:" + level.dimension().location() + ":" + machine.getPos().asLong() + ":" + site.home;
            personnelProjectId = "stellar_site_" + UUID.nameUUIDFromBytes(identity.getBytes(StandardCharsets.UTF_8));
            personnelProjectSite = site;
        }
        return personnelProjectId;
    }

    private static String directRole(ServerPlayer player) {
        if (player instanceof FakePlayer || player.isSpectator()) return null;
        return player.isCreative() ? "creative" : "direct";
    }

    private void recordCertification(StellarEvolutionSavedData.Site site, StellarEngineeringCertification.Node node,
                                     StellarEngineeringCertification.Assessment evaluation, long tick, String reason, boolean valid) {
        var certificates = site.certifications.copy();
        var nodes = certificates.getCompound("Nodes");
        var history = nodes.getCompound(node.getId());
        var record = evaluation.recorded(node, tick, structureRevision, reason);
        record.putUUID("site", site.home);
        StellarEngineeringCertification.INSTANCE.appendRecord(history, record, valid);
        nodes.put(node.getId(), history);
        certificates.putInt("NodeVersion", 1);
        certificates.put("Nodes", nodes);
        site.certifications = certificates;
    }

    CompoundTag certificationView(ServerLevel level, StellarEvolutionSavedData.Site site, StellarEvolutionRules rules,
                                  StellarEvolutionProgress progress, String selected) {
        var evaluation = assessment(level, site, rules, progress);
        var saved = site.certifications.getCompound("Nodes");
        var result = new CompoundTag();
        result.putLong("revision", structureRevision);
        var states = new CompoundTag();
        long tick = level.getGameTime();
        for (var node : rules.engineering().getNodes().values()) {
            var status = StellarEngineeringCertification.INSTANCE.status(node, evaluation, saved.getCompound(node.getId()),
                    certificationScan, tick);
            states.putByte(node.getId(), (byte) status.ordinal());
        }
        result.put("states", states);
        var node = rules.engineering().getNodes().get(selected);
        if (node != null) {
            result.putString("selected", selected);
            result.put("conditions", evaluation.conditions(node));
            result.put("history", StellarEngineeringCertification.historyView(saved.getCompound(selected)));
        }
        return result;
    }

    void interruptObservation() {
        if (observedExperiment == null) return;
        observedExperiment.interrupt();
        observedExperiment = null;
    }

    StellarStructureTiers structure(ServerLevel level, StellarEvolutionSavedData.Site site) {
        if (!machine.isStructureAvailable()) return UNAVAILABLE_STRUCTURE;
        if (structure != null) return structure;
        var snapshot = new StellarStructureTiers();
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
                } else if (role == StellarStructureTiers.Role.NETWORK && StarLifterStructure.matches('K', state)) {
                    snapshot.markNetworkHatch();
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
        if (!StellarEvolutionSavedData.canMutate() || !machine.isWorkingEnabled()) return;
        if (level.getGameTime() % TRANSFER_PERIOD == 0) {
            queueTransfer(level, site);
        } else {
            advanceTick(level, site, null);
        }
    }

    void refreshPausedExport(ServerLevel level) {
        if (machine.isWorkingEnabled() || !machine.isStructureAvailable() || site(level) == null) {
            stopPausedExport();
        } else if (pausedExportSubscription == null) {
            // GT suspends its recipe tick subscription when work is disabled.
            pausedExportSubscription = machine.subscribeServerTick(() -> {
                if (level.getGameTime() % TRANSFER_PERIOD != 0 || !StellarEvolutionSavedData.canMutate()) return;
                var site = site(level);
                if (site != null && !site.holdOutput && !site.stock.outputs().isEmpty()) queueTransfer(level, site);
            });
        }
    }

    void stopPausedExport() {
        if (pausedExportSubscription != null) pausedExportSubscription.unsubscribe();
        pausedExportSubscription = null;
    }

    private void queueTransfer(ServerLevel level, StellarEvolutionSavedData.Site site) {
        TRANSFERS.computeIfAbsent(level.getServer(), ignored -> new ArrayList<>()).add(new TransferTick(this, level, site));
    }

    @SubscribeEvent
    public static void flushTransfers(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var server = event.getServer();
        var transfers = TRANSFERS.remove(server);
        if (transfers == null || !StellarEvolutionSavedData.canMutate()) return;
        var data = StellarEvolutionSavedData.get(server);
        if (!data.available()) return;
        var notices = new ArrayList<Runnable>();
        var level = transfers.getFirst().level;
        var profiler = server.getProfiler();
        profiler.push("gtsh.stellar_transfer");
        try (var journal = new StellarPortJournal()) {
            for (var transfer : transfers) {
                var runtime = transfer.runtime;
                if (runtime.machine.getLevel() != transfer.level || runtime.site(transfer.level) != transfer.site) continue;
                var notice = runtime.advanceTick(transfer.level, transfer.site, journal);
                runtime.machine.updateEvolutionActivity(transfer.level.getGameTime());
                if (notice != null) notices.add(notice);
            }
            if (journal.requiresCheckpoint()) {
                profiler.push("durable_checkpoint");
                try {
                    data.commit(level, TRANSFER, journal);
                } finally {
                    profiler.pop();
                }
            }
        } catch (RuntimeException failure) {
            throw data.abort(level, TRANSFER, failure);
        } finally {
            profiler.pop();
        }
        notices.forEach(Runnable::run);
    }

    @SubscribeEvent
    public static void clearTransfers(ServerStoppedEvent event) {
        TRANSFERS.remove(event.getServer());
    }

    private Runnable advanceTick(ServerLevel level, StellarEvolutionSavedData.Site site, StellarPortJournal journal) {
        long tick = level.getGameTime();
        visualTick = tick;
        visualMode = StarLifterVisualState.Mode.IDLE;
        visualLoad = 0;
        visualProgress = 0;
        if (journal != null) harvestBlock = null;
        if (!machine.isStructureAvailable() || !machine.ownsEvolution(site.owner)) {
            harvestBlock = null;
            site.experiments.interrupt();
            return null;
        }
        if (journal != null && !site.holdOutput) flush(site, journal);
        if (site.engineeringLog.observe(tick, site.lastParallel)) {
            var data = StellarEvolutionSavedData.get(level.getServer());
            site.engineeringLog.sampleHome(data.star(site.home).reserve().remaining());
            var module = StellarResonanceLinks.get(level.getServer()).moduleFor(position(level));
            site.engineeringLog.binding(tick, module == null ? "" : module.dimension().location() + " @ " + module.pos().toShortString());
            data.setDirty();
        }
        var rules = StellarEvolutionConfig.current();
        if (rules == null || !machine.isWorkingEnabled()) {
            harvestBlock = null;
            if (rules != null) site.experiments.interrupt();
            return null;
        }
        var data = StellarEvolutionSavedData.get(level.getServer());
        var research = data.progress(site.owner);
        if (tick % 20 == 0) observeTasks(level, site, rules, research, structure(level, site));
        if (site.progress == 0 && site.pendingHarvestRecipe != null) {
            if (journal == null) return null;
            var next = site.pendingHarvestRecipe;
            site.pendingHarvestRecipe = null;
            int stage = research.operatingStage(rules, structure(level, site));
            if (harvestAllowed(level, site, stage, next)) switchHarvest(site, next);
            journal.checkpoint();
        }
        var plan = harvest(level, site.harvestRecipe, site);

        if (journal == null) {
            advance(level, data, site, rules, research, plan, null);
            return null;
        }
        long previousSequence = site.stock.sequence();
        int previousSettledStage = site.highestSettledStage;
        long previousParallel = site.lastParallel;
        String previousLimit = site.lastLimit;
        var home = data.star(site.home).reserve();
        var previousHomeReserve = home.remaining();
        var experimentBefore = site.experiments.activeProtocol(site.harvestRecipe);
        var spentBefore = research.ledger().spent();
        boolean processingQueue = tick % 20 == 0 && !research.queuePaused() && !research.queue().isEmpty();
        boolean treeCompleteBefore = processingQueue && StellarCulture.treeComplete(rules, research);
        var queuedTechnology = advance(level, data, site, rules, research, plan, journal);
        var spentAfter = research.ledger().spent();
        boolean queuePurchased = processingQueue && !spentBefore.equals(spentAfter);
        boolean treeCompleted = queuePurchased && !treeCompleteBefore && StellarCulture.treeComplete(rules, research);
        int purchasedLevel = queuedTechnology == null ? 0 : research.level(queuedTechnology);
        int researchStage = research.stage();
        var reserveAfter = home.remaining();
        boolean settled = site.stock.sequence() != previousSequence;
        boolean changedLimit = site.lastParallel == 0 && (previousParallel != 0 || !site.lastLimit.equals(previousLimit));
        if (queuedTechnology == null && !queuePurchased && !settled && !changedLimit) return null;
        return () -> {
            if (queuedTechnology != null) {
                recordPersonnelResearch(level, site, site.owner, "owner", queuedTechnology, purchasedLevel, spentAfter.subtract(spentBefore));
            }
            if (queuePurchased) {
                var player = StellarCulture.ownerNearby(level, machine, site.owner);
                if (player != null) StellarCulture.researchCommitted(player, machine.getPos(), spentBefore, spentAfter,
                        researchStage, treeCompleted);
                else if (spentAfter.compareTo(spentBefore) > 0) {
                    CultureEvents.recordWorldviewReceipt(level.getServer(), site.owner, "stellar_research", "invested");
                    if (treeCompleted) {
                        CultureEvents.recordWorldviewReceipt(level.getServer(), site.owner, "stellar_research", "tree_complete");
                    }
                }
            }
            if (settled) {
                recordPersonnelHarvest(level, site, previousSequence, previousSettledStage, previousParallel, previousLimit);
                boolean finalStageSettled = site.highestSettledStage > previousSettledStage
                        && site.highestSettledStage == rules.stages().size() - 1;
                if (previousSequence == 0 || finalStageSettled) {
                    var employee = level.getServer().getPlayerList().getPlayer(site.owner);
                    if (employee != null) {
                        if (finalStageSettled) {
                            PersonnelService.recordMilestone(employee, "stellar_complete");
                        }
                        if (previousSequence == 0) {
                            PersonnelService.recordMilestone(employee, "stellar_started");
                        }
                    }
                }
                emitSettlement(level, site, rules, previousSequence, previousParallel, previousLimit,
                        home.original(), previousHomeReserve, reserveAfter);
                if (experimentBefore != null && site.experiments.activeProtocol(site.harvestRecipe) == null
                        && site.experiments.completed(experimentBefore)) {
                    var player = StellarCulture.ownerNearby(level, machine, site.owner);
                    if (player != null) CultureEvents.emit(player, "stellar_research", "experiment_completed",
                            machine.getPos(), Map.of("protocol", experimentBefore.getId()));
                }
            } else if (changedLimit) {
                String target = switch (site.lastLimit) {
                    case "reserve" -> "reserve_depleted";
                    case "output" -> "overload";
                    default -> "";
                };
                if (!target.isEmpty()) {
                    var player = StellarCulture.ownerNearby(level, machine, site.owner);
                    if (player != null) StellarCulture.machine(player, machine.getPos(), target, Map.of());
                }
            }
        };
    }

    private void recordPersonnelHarvest(ServerLevel level, StellarEvolutionSavedData.Site site, long previousSequence,
                                        int previousSettledStage, long previousParallel, String previousLimit) {
        boolean started = previousSequence == 0;
        boolean newStage = site.highestSettledStage > previousSettledStage;
        boolean recovered = recoveredFromFault(previousParallel, previousLimit);
        var server = level.getServer();
        if (!started && !newStage) {
            var player = server.getPlayerList().getPlayer(site.owner);
            if (player != null) {
                PersonnelService.recordTrainingContribution(player, "stellar_harvest_completed", site.harvestRecipe.toString(),
                        "stellar_harvest", "owner", personnelProject(level, site));
            }
        }
        if (!started && !newStage && !recovered) return;
        var project = personnelProject(level, site);
        var receipt = project + ":batch:" + site.stock.sequence();
        if (started) {
            PersonnelService.recordContribution(server, site.owner, "engineering_started", "stellar_harvesting",
                    "stellar_harvest", receipt + ":start", "", "owner", project);
        }
        if (newStage) {
            PersonnelService.recordContribution(server, site.owner, "engineering_milestone_reached",
                    "stellar_stage_" + site.highestSettledStage, "stellar_harvest", receipt + ":stage", "", "owner", project);
        }
        if (recovered) {
            PersonnelService.recordContribution(server, site.owner, "engineering_fault_resolved", "stellar_" + previousLimit,
                    "stellar_harvest", receipt + ":recovery", "", "owner", project);
        }
        if (started || newStage) {
            PersonnelService.recordContribution(server, site.owner, "stellar_harvest_completed", site.harvestRecipe.toString(),
                    "stellar_harvest", receipt + ":harvest", Long.toString(site.lastParallel), "owner", project);
        }
    }

    private void emitSettlement(ServerLevel level, StellarEvolutionSavedData.Site site, StellarEvolutionRules rules,
                                long previousSequence, long previousParallel, String previousLimit, BigInteger original,
                                BigInteger previousHomeReserve, BigInteger remaining) {
        var player = StellarCulture.ownerNearby(level, machine, site.owner);
        if (player == null) return;
        int stage = cached.stage();
        boolean maximumStage = stage == rules.stages().size() - 1;
        boolean reachedMaximumStage = maximumStage && stage != lastSettledStage;
        boolean reachedMaximumParallel = maximumStage && site.lastParallel == rules.stages().get(stage).parallel()
                && (site.lastParallel != previousParallel || stage != lastSettledStage);
        lastSettledStage = stage;
        var details = Map.of("parallel", site.lastParallel, "stage", stage);
        if (reachedMaximumStage) StellarCulture.machine(player, machine.getPos(), "maximum_stage", details);
        if (reachedMaximumParallel) StellarCulture.machine(player, machine.getPos(), "maximum_parallel", details);
        if (recoveredFromFault(previousParallel, previousLimit)) {
            StellarCulture.machine(player, machine.getPos(), "recovered", details);
        }
        if (previousSequence == 0) StellarCulture.machine(player, machine.getPos(), "started", details);
        if (remaining.compareTo(previousHomeReserve) < 0) {
            int threshold = crossedReserveThreshold(original, previousHomeReserve, remaining);
            if (threshold > 0) {
                StellarCulture.machine(player, machine.getPos(), "reserve_threshold", Map.of("threshold", threshold));
            }
        }
        StellarCulture.machine(player, machine.getPos(), "settled", details);
    }

    private static boolean recoveredFromFault(long previousParallel, String previousLimit) {
        return previousParallel == 0 && (previousLimit.equals("output") || previousLimit.equals("reserve")
                || previousLimit.equals("sequence"));
    }

    private static int crossedReserveThreshold(BigInteger original, BigInteger previous, BigInteger remaining) {
        var tenth = original.divide(BigInteger.TEN);
        if (previous.compareTo(tenth) > 0 && remaining.compareTo(tenth) <= 0) return 10;
        var half = original.shiftRight(1);
        return previous.compareTo(half) > 0 && remaining.compareTo(half) <= 0 ? 50 : 0;
    }

    void updateModernization(ServerLevel level, StellarEvolutionSavedData.Site site) {
        var project = site == null ? null : site.modernization;
        if (project == null || project.getState() == StellarModernizationProject.State.COMPLETE
                || project.getState() == StellarModernizationProject.State.EXPIRED) {
            stopModernization();
            return;
        }
        if (!project.getId().equals(modernizationProgressId)
                || project.getState() == StellarModernizationProject.State.PAUSED) {
            modernizationProgressId = project.getId();
            modernizationWait = "pending";
            modernizationBatch = INITIAL_UPGRADE_BATCH;
        }
        if (modernizationSubscription == null) {
            modernizationSubscription = machine.subscribeServerTick(() -> {
                if (Math.floorMod(level.getGameTime() + machine.getPos().hashCode(), 20) != 0) return;
                var rules = StellarEvolutionConfig.current();
                if (rules == null || !StellarEvolutionSavedData.canMutate() || !machine.ownsEvolution(site.owner)) {
                    modernizationWait = "unavailable";
                    modernizationBatch = INITIAL_UPGRADE_BATCH;
                    return;
                }
                var data = StellarEvolutionSavedData.get(level.getServer());
                int upgraded = modernize(level, data, site, rules, data.progress(site.owner));
                modernizationBatch = nextUpgradeBatch(modernizationBatch, upgraded);
                updateModernization(level, site);
            });
        }
    }

    void stopModernization() {
        if (modernizationSubscription != null) modernizationSubscription.unsubscribe();
        modernizationSubscription = null;
        modernizationBatch = INITIAL_UPGRADE_BATCH;
        modernizationProgressId = null;
        modernizationWait = "pending";
    }

    String modernizationWait(StellarModernizationProject project) {
        return project.getId().equals(modernizationProgressId) ? modernizationWait : "pending";
    }

    private int waitingForModernization(String reason) {
        modernizationWait = reason;
        return 0;
    }

    static int nextUpgradeBatch(int batch, int upgraded) {
        return upgraded == batch ? Math.min(batch * 2, MAX_UPGRADE_BATCH) : INITIAL_UPGRADE_BATCH;
    }

    private int modernize(ServerLevel level, StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                           StellarEvolutionRules rules, StellarEvolutionProgress research) {
        var project = site.modernization;
        if (!project.matches(rules.stages())) {
            site.modernization = project.withState(StellarModernizationProject.State.EXPIRED);
            data.commit(level, UPGRADE);
            return 0;
        }
        if (project.getState() != StellarModernizationProject.State.ACTIVE) return 0;
        if (!machine.isStructureAvailable()) return waitingForModernization("structure");
        var target = rules.stages().get(project.getTargetStage());
        var snapshot = structure(level, site);
        if (project.isComplete(snapshot, target)) {
            site.modernization = project.withState(StellarModernizationProject.State.COMPLETE);
            data.commit(level, UPGRADE);
            return 0;
        }
        var player = level.getServer().getPlayerList().getPlayer(site.owner);
        if (player == null || !machine.canManageEvolution(player, site.owner)) return waitingForModernization("owner");
        int stage = research.operatingStage(rules, snapshot);
        if (stage < 0) return waitingForModernization("operation");
        var supply = new StellarUpgradeSupply(player, machine, project.getUseAe());
        int batch = modernizationBatch;
        var stock = supply.stock(true, batch);
        int activeTier = rules.stages().get(stage).tier();
        for (int i = 0; i < stock.length; i++) {
            if (i + 1 > activeTier || research.level("fabrication_" + (i + 2)) == 0) stock[i] = 0;
        }
        if (java.util.Arrays.stream(stock).allMatch(count -> count == 0)) return waitingForModernization("supply");
        var candidates = new EnumMap<StellarStructureTiers.Role, List<List<BlockPos>>>(StellarStructureTiers.Role.class);
        boolean supplied = false;
        for (var role : StellarStructureTiers.Role.values()) {
            if (!project.includes(role) || snapshot.missing(role, target) == 0) continue;
            var tiers = new ArrayList<List<BlockPos>>(target.tier() - 1);
            for (int tier = 1; tier < target.tier(); tier++) {
                tiers.add(new ArrayList<>());
                supplied |= stock[tier - 1] > 0 && snapshot.count(role, tier) > 0;
            }
            candidates.put(role, tiers);
        }
        var front = machine.getFrontFacing();
        StarLifterStructure.forEachFunctionalBlock(machine.getPos(), front, (position, role) -> {
            var tiers = candidates.get(role);
            if (tiers == null) return;
            var chunk = level.getChunkSource().getChunkNow(position.getX() >> 4, position.getZ() >> 4);
            if (chunk == null) return;
            boolean controller = role == StellarStructureTiers.Role.CONTROLLER;
            var state = chunk.getBlockState(position);
            int tier = controller ? site.controllerTier : state.getOptionalValue(StellarTierBlock.TIER).orElse(0);
            if (tier <= 0 || tier > tiers.size()) return;
            var available = tiers.get(tier - 1);
            if (available.size() < stock[tier - 1] && StellarEvolutionCommands.canUpgradeAt(player, position)
                    && (controller || StarLifterStructure.matches(StarLifterStructure.symbolAt(machine.getPos(), front, position), state))) {
                available.add(position);
            }
        });
        var positions = new ArrayList<BlockPos>(batch);
        for (var entry : candidates.entrySet()) {
            var tiers = entry.getValue();
            var available = new int[tiers.size()];
            for (int i = 0; i < available.length; i++) available[i] = Math.min(stock[i], tiers.get(i).size());
            var limits = snapshot.upgradeCounts(entry.getKey(), target.tier(), target.coverage(), available);
            for (int i = limits.length - 1; i >= 0; i--) {
                int count = Math.min(limits[i], batch - positions.size());
                positions.addAll(tiers.get(i).subList(0, count));
                stock[i] -= count;
            }
            if (positions.size() == batch) break;
        }
        if (positions.isEmpty()) return waitingForModernization(supplied ? "candidate" : "supply");
        int upgraded = StellarEvolutionCommands.upgradeParts(player, machine, site, research, stage, positions, positions.size(),
                project, supply);
        modernizationWait = upgraded > 0 ? "" : "commit";
        return upgraded;
    }

    boolean canSupplyMillennium() {
        return machine.isStructureAvailable() && drawMillennium(true);
    }

    private boolean drawMillennium(boolean simulate) {
        if (!(machine.getLevel() instanceof ServerLevel level)) return false;
        long tick = ComputationNetwork.tick(level);
        if (millenniumPaidTick == tick) return true;
        for (var part : machine.getParts()) {
            if (!MillenniumComputation.draw(part, simulate, machine)) continue;
            if (!simulate) millenniumPaidTick = tick;
            return true;
        }
        return false;
    }

    private void waitForMillennium(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site) {
        site.experiments.interrupt();
        observeHarvestBlock(site, "millennium");
        publishSettlement(data, site, 0, "millennium");
    }

    private String advance(ServerLevel level, StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                           StellarEvolutionRules rules, StellarEvolutionProgress research, StellarHarvestRecipe plan,
                           StellarPortJournal journal) {
        long tick = level.getGameTime();
        boolean transferTick = journal != null;
        if (plan == null && (!transferTick || tick % 20 != 0)) {
            harvestBlock = null;
            interruptObservation();
            return null;
        }
        var snapshot = structure(level, site);
        var previous = harvestBlock;
        String confirmed = !transferTick && previous != null && previous.matches(site) ? previous.limit() : "";
        // Check before the queue or any imports, even for an already complete batch awaiting its transfer.
        // A simultaneous budget shortfall must not replace a confirmed outage between transfer passes.
        boolean recovering = "millennium".equals(confirmed);
        if ((transferTick || recovering) && research.operatingStage(rules, snapshot) >= MillenniumResearch.REQUIRED_STAGE
                && !drawMillennium(true)) {
            waitForMillennium(data, site);
            return null;
        }
        if (recovering) harvestBlock = null;
        String queuedTechnology = null;
        if (transferTick && tick % 20 == 0) {
            var purchase = research.processQueueWithReceipt(rules, snapshot, site.experiments);
            if (purchase.changed()) journal.checkpoint();
            queuedTechnology = purchase.technology();
        }
        if (plan == null) {
            interruptObservation();
            return queuedTechnology;
        }
        var configuration = configure(rules, snapshot, research, plan);
        var stage = configuration.stage;
        if (stage < StellarEvolutionConfig.harvestRecipes().getOrDefault(site.harvestRecipe, Integer.MAX_VALUE)
                || StellarPlasmaSpectrum.isPlasma(site.harvestRecipe) && data.star(site.home).artificial()) {
            harvestBlock = null;
            site.experiments.interrupt();
            return queuedTechnology;
        }
        plan = configuration.plan;
        var recipe = configuration.recipe;
        var request = configuration.request(site, research);
        long requested = request.getBudgeted();
        long minimum = site.minimumBatch();
        var protocol = site.experiments.activeProtocol(site.harvestRecipe);
        boolean observing = protocol != null && applies(rules, research, stage, protocol.getTechnology());
        observedExperiment = observing ? site.experiments : null;
        if (!observing) site.experiments.interrupt();
        var admissionLimit = request.admissionLimit(minimum);
        if (admissionLimit != null) {
            publishSettlement(data, site, 0, admissionLimit);
            observeHarvestBlock(site, admissionLimit);
            return queuedTechnology;
        }
        if (requested == 0) {
            harvestBlock = null;
            return queuedTechnology;
        }
        visualMode = StarLifterVisualState.Mode.SCANNING;

        // A skipped transfer is not recovery. Recheck the last confirmed admission/buffer block
        // against live data without attempting imports or settlements between transfer ticks.
        boolean reserveConfirmed = "reserve".equals(confirmed);
        boolean bufferConfirmed = "input".equals(confirmed) || "energy".equals(confirmed);
        List<StellarBatchLedger.Target> targets = reserveConfirmed ? cachedTargets(data, site, configuration, research) : null;
        var admission = reserveConfirmed ? site.stock.admissionBlock(recipe, minimum, configuration.outputCapacity, targets) : null;
        var buffer = bufferConfirmed ? site.stock.bufferBlock(recipe, minimum) : null;
        if (reserveConfirmed || bufferConfirmed) harvestBlock = previous.recheck(reserveConfirmed ? admission : buffer, tick);

        visualProgress = StarLifterVisualState.telemetryLevel(site.progress, configuration.duration);
        boolean scheduledWait = !transferTick && site.progress >= configuration.duration;
        if (scheduledWait && (!observing || protocol != StellarExperimentBook.Protocol.STABILITY)) {
            applyVisualLimit(harvestLimit(site, tick, ""));
            return queuedTechnology;
        }
        if (!transferTick) {
            var missing = bufferConfirmed ? buffer : site.stock.bufferBlock(recipe, minimum);
            if (missing != null) {
                waitForBatch(data, site, missing, false, false);
                return queuedTechnology;
            }
        }
        catalystsAligned = plan.catalystsMatch(machine);
        catalystCheckTick = tick;
        if (!catalystsAligned) {
            if (transferTick) {
                observeHarvestBlock(site, "catalyst");
                if (observing && site.progress >= configuration.duration) site.experiments.awaitSettlement(tick);
            } else applyVisualLimit(harvestLimit(site, tick, "catalyst"));
            return queuedTechnology;
        }

        if (targets == null) targets = cachedTargets(data, site, configuration, research);
        StellarBatchLedger.Intake intake = null;
        if (transferTick) {
            if (site.progress >= configuration.duration - 1) targets = orderTargets(targets, site.stock.sequence());
            intake = site.stock.intake(recipe, requested, configuration.outputCapacity, targets);
            if (intake.parallel() < minimum) {
                waitForBatch(data, site, intake.limit(), true, site.progress >= configuration.duration);
                return queuedTechnology;
            }
            var demand = BigInteger.valueOf(intake.parallel());
            importInputs(site, plan, recipe, demand, journal);
            var neededEu = recipe.energy().multiply(demand).subtract(site.stock.energy()).max(ZERO);
            debitEnergy(site, StellarBatchLedger.capacity(neededEu, ONE), journal);
            var missing = site.stock.bufferBlock(recipe, minimum);
            if (missing != null) {
                waitForBatch(data, site, missing, true, site.progress >= configuration.duration);
                return queuedTechnology;
            }
        } else {
            if (!reserveConfirmed) admission = site.stock.admissionBlock(recipe, minimum, configuration.outputCapacity, targets);
            if (admission != null) {
                waitForBatch(data, site, admission, false, false);
                return queuedTechnology;
            }
            if (scheduledWait) {
                if (observing) site.experiments.deferScheduledSettlement(tick, configuration.duration);
                applyVisualLimit(harvestLimit(site, tick, ""));
                return queuedTechnology;
            }
        }

        boolean advancing = site.progress < configuration.duration;
        if (advancing) {
            // Only a real step draws computation. Plasma also requires the link, but has zero research credit.
            if (stage >= MillenniumResearch.REQUIRED_STAGE && !drawMillennium(false)) {
                waitForMillennium(data, site);
                return queuedTechnology;
            }
            harvestBlock = null;
            site.advanceProgress(stage);
            machine.recordHarvestStep(level);
            site.engineeringLog.add(StellarTerminalLog.TICKS, ONE);
            if (observing) site.experiments.advance(tick, site.progress, configuration.duration);
            data.setDirty();
        }
        visualProgress = StarLifterVisualState.telemetryLevel(site.progress, configuration.duration);
        if (advancing) {
            long recent = settledTick != Long.MIN_VALUE && tick - settledTick <= (long) configuration.duration + 4
                    ? site.lastParallel : 0;
            visualLoad = StarLifterVisualState.throughputLevel(Math.max(1, Math.min(requested, recent)), configuration.duration);
            visualMode = StarLifterVisualState.extractionMode(visualLoad);
        }
        if (site.progress < configuration.duration || !transferTick) return queuedTechnology;

        var homeReserve = data.star(site.home).reserve();
        var before = homeReserve.remaining();
        var result = site.stock.execute(site.stock.sequence() + 1, recipe, requested, minimum, configuration.outputCapacity,
                intake, research.ledger(), site.priority, site.millenniumBonus(stage));
        publishSettlement(data, site, result.parallel(), request.limit(result.limit()));
        if (result.parallel() > 0) {
            machine.recordHarvestStep(level);
            site.engineeringLog.add(StellarTerminalLog.CYCLES, ONE);
            site.engineeringLog.add(StellarTerminalLog.HARVEST, result.extracted());
            site.engineeringLog.add(StellarTerminalLog.SPENT, recipe.energy().multiply(BigInteger.valueOf(result.parallel())));
            site.engineeringLog.event(tick, "settled", Long.toString(result.parallel()));
            site.engineeringLog.settlement(tick, site.stock.sequence(), result.parallel(),
                    cycleScope(site, configuration, requested, data.starTopologyRevision()), before, homeReserve.remaining());
            site.engineeringLog.reserve(tick, homeReserve.remaining(), homeReserve.original());
            site.lastHarvest = StellarBatchReceipt.settled(site.harvestRecipe, recipe, configuration.duration, result.parallel()).save();
            site.highestSettledStage = Math.max(site.highestSettledStage, configuration.stage());
            if (observing) {
                long experimentRevision = site.experiments.getRevision();
                site.experiments.deferScheduledSettlement(tick, configuration.duration);
                recordExperiment(site.experiments, tick, recipe, result);
                if (site.experiments.getRevision() != experimentRevision) {
                    observeTasks(level, site, rules, research, snapshot);
                }
            }
            settledTick = tick;
            visualLoad = StarLifterVisualState.throughputLevel(result.parallel(), configuration.duration);
            visualMode = StarLifterVisualState.extractionMode(visualLoad);
            site.resetProgress();
            journal.checkpoint();
        } else {
            site.experiments.interrupt();
            observeHarvestBlock(site, site.lastLimit);
        }
        return queuedTechnology;
    }

    private static StellarTerminalLog.CycleScope cycleScope(StellarEvolutionSavedData.Site site, Configuration configuration,
                                                            long budget, long topology) {
        return new StellarTerminalLog.CycleScope(site.harvestRecipe.toString(), configuration.duration, configuration.stage,
                budget, site.minimumBatch(), site.priority, site.targets, configuration.recipe.reserve(),
                configuration.recipe.reserveCost(), topology);
    }

    private void waitForBatch(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                              StellarBatchLedger.Limit limit, boolean transferTick, boolean awaitingSettlement) {
        var reason = limit.name().toLowerCase(java.util.Locale.ROOT);
        if (transferTick) {
            if (awaitingSettlement) site.experiments.interrupt();
            publishSettlement(data, site, 0, reason);
            observeHarvestBlock(site, reason);
        } else {
            // A cache miss between transfers cannot override the condition found by the actual probe.
            applyVisualLimit(harvestLimit(site, visualTick, reason));
        }
    }

    private void publishSettlement(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                                          long parallel, String limit) {
        if (site.lastParallel == parallel && site.lastLimit.equals(limit)) return;
        site.engineeringLog.condition(visualTick, parallel > 0 ? "" : limit);
        site.lastParallel = parallel;
        site.lastLimit = limit;
        data.setDirty();
    }

    private static void recordExperiment(StellarExperimentBook book, long tick,
                                         StellarBatchLedger.Recipe<AEKey> recipe, StellarBatchLedger.Result result) {
        var jobs = BigInteger.valueOf(result.parallel());
        BigInteger items = ZERO;
        BigInteger fluids = ZERO;
        for (var entry : recipe.outputs().entrySet()) {
            if (entry.getKey() instanceof AEFluidKey) fluids = fluids.add(entry.getValue());
            else items = items.add(entry.getValue());
        }
        book.settle(tick, result.parallel(), recipe.energy().multiply(jobs), items.multiply(jobs), fluids.multiply(jobs),
                result.research());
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
        return orderTargets(resolveTargets(data, site, configuration, research), site.stock.sequence());
    }

    private List<StellarBatchLedger.Target> cachedTargets(StellarEvolutionSavedData data, StellarEvolutionSavedData.Site site,
                                                         Configuration configuration, StellarEvolutionProgress research) {
        long starRevision = data.starTopologyRevision();
        if (targetCache == null || targetCache.site != site || targetCache.configuration != configuration
                || targetCache.starRevision != starRevision || !targetCache.selection.equals(site.targets)) {
            targetCache = new TargetCache(site, configuration, starRevision, List.copyOf(site.targets),
                    resolveTargets(data, site, configuration, research));
        }
        return targetCache.targets;
    }

    private static List<StellarBatchLedger.Target> resolveTargets(StellarEvolutionSavedData data,
            StellarEvolutionSavedData.Site site, Configuration configuration, StellarEvolutionProgress research) {
        var rules = configuration.rules;
        int stage = configuration.stage;
        int depth = rules.stages().get(stage).tier();
        return activeStars(data, site, rules, research, stage).stream()
                .map(star -> new StellarBatchLedger.Target(star.reserve(), depth, star.researchFactor(rules))).toList();
    }

    private static List<StellarBatchLedger.Target> orderTargets(List<StellarBatchLedger.Target> targets, long sequence) {
        if (targets.size() <= 1) return targets;
        int cursor = (int) (sequence % targets.size());
        if (cursor == 0) return targets;
        var ordered = new ArrayList<StellarBatchLedger.Target>(targets.size());
        ordered.addAll(targets.subList(cursor, targets.size()));
        ordered.addAll(targets.subList(0, cursor));
        return ordered;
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
            if (plan == enrichedSpectrum && StarfallSpectroscopy.isSample(input.getKey())) continue;
            var missing = input.getValue().multiply(demand).subtract(site.stock.inputs().getOrDefault(input.getKey(), ZERO));
            long requested = StellarBatchLedger.capacity(missing.max(ZERO), ONE);
            long moved = plan.moveInput(machine, input.getKey(), requested, journal);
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
        site.engineeringLog.add(StellarTerminalLog.INTAKE, BigInteger.valueOf(requested - remaining));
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
        if (cached != null && cached.rules == rules && cached.structure == structure && cachedSource == plan
                && cached.researchRevision == research.revision()) return cached;
        cached = evaluate(rules, structure, research, plan, research.operatingStage(rules, structure));
        cachedSource = plan;
        return cached;
    }

    static Configuration evaluate(StellarEvolutionRules rules, StellarStructureTiers structure,
                                  StellarEvolutionProgress research, StellarHarvestRecipe plan, int stage) {
        return evaluate(rules, structure, research, plan, stage, "", null);
    }

    static Configuration evaluate(StellarEvolutionRules rules, StellarStructureTiers structure,
                                  StellarEvolutionProgress research, StellarHarvestRecipe plan, int stage,
                                  String tracedEffect, StellarEvaluationTrace trace) {
        if (StellarPlasmaSpectrum.isPlasma(plan.source().getId())) {
            var group = StellarPlasmaSpectrum.unlocked(stage);
            if (group != null) plan = StellarPlasmaSpectrum.atStage(plan, group);
            var base = plan.settlement();
            var recipe = new StellarBatchLedger.Recipe<>(base.inputs(), base.outputs(), base.energy(),
                    base.reserve(), ZERO, rules.reserveCost());
            return new Configuration(rules, structure, research.revision(), plan, stage, group == null ? 0 : 1,
                    plan.source().duration, recipe, recipe.outputUnits());
        }
        var base = plan.settlement();
        if (stage < 0) {
            var recipe = new StellarBatchLedger.Recipe<>(base.inputs(), base.outputs(), base.energy(),
                    base.reserve(), base.researchRate(), rules.reserveCost());
            return new Configuration(rules, structure, research.revision(), plan, -1, 0, 1, recipe, ZERO);
        }
        long parallel = theoretical(rules, research, structure, stage);
        int tier = rules.stages().get(stage).tier();
        var scale = BigInteger.valueOf(1000);
        var energyQuality = BigInteger.valueOf(structure.average(StellarStructureTiers.Role.ENERGY, tier,
                rules.energyPermille()));
        var researchTrace = tracedEffect.equals("research") ? trace : null;
        var energyTrace = tracedEffect.equals("energy") ? trace : null;
        var rate = researchRate(rules, structure, research, stage, base.researchRate(), researchTrace);
        var energyInput = research.applyEffect(rules, stage, "energy", base.energy(), energyTrace);
        var energy = energyInput.multiply(energyQuality).divide(scale).max(ONE);
        if (energyTrace != null) trace.add("energy_quality", energyInput, energyQuality, energy);
        var outputs = new java.util.LinkedHashMap<appeng.api.stacks.AEKey, BigInteger>();
        base.outputs().forEach((key, quantity) -> outputs.put(key, research.applyEffect(rules, stage, "yield", quantity)));
        var recipe = new StellarBatchLedger.Recipe<>(base.inputs(), outputs, energy, base.reserve(), rate, rules.reserveCost());
        var speed = research.applyEffect(rules, stage, "speed", scale, tracedEffect.equals("speed") ? trace : null);
        var baseDuration = BigInteger.valueOf(plan.source().duration);
        int duration = baseDuration.multiply(scale).divide(speed).max(ONE).intValueExact();
        if (trace != null && tracedEffect.equals("speed")) trace.add("duration", baseDuration, speed, BigInteger.valueOf(duration));
        var outputCapacity = research.applyEffect(rules, stage, "transfer",
                recipe.outputUnits().multiply(BigInteger.valueOf(parallel)), tracedEffect.equals("transfer") ? trace : null);
        return new Configuration(rules, structure, research.revision(), plan, stage, parallel, duration, recipe, outputCapacity);
    }

    static BigInteger researchRate(StellarEvolutionRules rules, StellarStructureTiers structure,
                                   StellarEvolutionProgress research, int stage, BigInteger base, StellarEvaluationTrace trace) {
        int tier = rules.stages().get(stage).tier();
        var quality = BigInteger.valueOf(structure.average(StellarStructureTiers.Role.EXTRACTION, tier, rules.researchPermille()));
        var input = research.applyEffect(rules, stage, "research", base, trace);
        var rate = input.multiply(quality).divide(BigInteger.valueOf(1000));
        if (trace != null) trace.add("extraction_quality", input, quality, rate);
        return rate;
    }

    static int connectionLimit(StellarEvolutionProgress research, StellarEvolutionRules rules, int stage) {
        return connectionLimit(research, rules, stage, null);
    }

    static int connectionLimit(StellarEvolutionProgress research, StellarEvolutionRules rules, int stage, StellarEvaluationTrace trace) {
        int base = rules.stages().get(stage).connections();
        if (trace != null) trace.add("base_connections", ZERO, BigInteger.valueOf(base), BigInteger.valueOf(base));
        if (stage != 14) return base;
        long bonus = research.level("infinite_network") * 8L;
        if (trace != null && bonus > 0) {
            var raw = BigInteger.valueOf(base + bonus);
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
        if (trace != null) trace.add("synergy", structural, synergyPercent, coordinated);
        var limited = limitParallel(trace, "compute", coordinated, compute);
        limited = limitParallel(trace, "stability", limited, stability);
        limited = limitParallel(trace, "extraction", limited, extraction);
        limited = limitParallel(trace, "transfer", limited, transfer);
        var multiplier = research.parallelMultiplier(rules, stage, trace);
        var raw = limited.multiply(multiplier);
        if (trace != null) {
            var unclipped = limited.multiply(trace.unclippedMultiplier());
            trace.add("multiply", limited, trace.unclippedMultiplier(), unclipped);
            trace.add("engine_capacity", unclipped, multiplier, raw);
        }
        var capped = limitParallel(trace, "stage_limit", raw, BigInteger.valueOf(settings.parallel()));
        // The stage cap is already a long; keep the final step for the inspection record.
        if (trace != null) trace.limit("hard_cap", capped, BigInteger.valueOf(Long.MAX_VALUE));
        return capped.longValueExact();
    }

    private static BigInteger limitParallel(@Nullable StellarEvaluationTrace trace, String label,
                                            BigInteger value, BigInteger cap) {
        return trace == null ? value.min(cap) : trace.limit(label, value, cap);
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

    private void flush(StellarEvolutionSavedData.Site site, StellarPortJournal journal) {
        if (site.stock.outputs().isEmpty()) return;
        var keys = new ArrayList<>(site.stock.outputs().keySet());
        int visits = Math.min(EXPORT_KEYS_PER_PASS, keys.size());
        var receipts = new LinkedHashMap<AEKey, Long>();
        for (int i = 0; i < visits; i++) {
            var key = keys.get(Math.floorMod(site.exportCursor++, keys.size()));
            long requested = StellarBatchLedger.capacity(site.stock.outputs().get(key), ONE);
            long moved = StellarHarvestRecipe.moveOutput(machine, key, requested, journal);
            if (moved < 0 || moved > requested) throw new IllegalStateException("Invalid stellar output receipt");
            if (moved > 0) receipts.put(key, moved);
        }
        if (receipts.isEmpty()) return;
        receipts.forEach((key, moved) -> {
            site.stock.flushOutput(key, moved, ignored -> moved);
            site.engineeringLog.add(key instanceof AEFluidKey ? StellarTerminalLog.FLUID : StellarTerminalLog.ITEMS, BigInteger.valueOf(moved));
        });
        journal.portReceipt();
    }

    StellarHarvestRecipe harvest(ServerLevel level) { return harvest(level, StellarHarvestRecipe.ID); }

    StellarHarvestRecipe harvest(ServerLevel level, net.minecraft.resources.ResourceLocation id) {
        return harvest(level, id, StellarPlasmaSpectrum.ID.equals(id) ? site(level) : null);
    }

    private StellarHarvestRecipe harvest(ServerLevel level, net.minecraft.resources.ResourceLocation id,
                                          StellarEvolutionSavedData.Site site) {
        var plan = harvestBase(level, id);
        if (plan == null || !StellarPlasmaSpectrum.ID.equals(id)) return plan;
        if (site == null || !id.equals(site.harvestRecipe) || !StarfallSpectroscopy.queued(site.stock)) return plan;
        // Lower stages rebuild from the unchanged GT source in atStage(), leaving the deposit untouched.
        if (enrichedSpectrum == null || enrichedSpectrum.source() != plan.source()) {
            enrichedSpectrum = StarfallSpectroscopy.enrich(plan);
        }
        return enrichedSpectrum;
    }

    private StellarHarvestRecipe harvestBase(ServerLevel level, net.minecraft.resources.ResourceLocation id) {
        var recipe = level.getRecipeManager().byKey(id).orElse(null);
        var expectedType = StellarPlasmaSpectrum.isPlasma(id)
                ? DShanhaiRecipeTypes.STELLAR_PLASMA_SPECTROSCOPY
                : machine.getRecipeType();
        if (!(recipe instanceof GTRecipe gtRecipe) || gtRecipe.recipeType != expectedType) {
            harvests.remove(id);
            return null;
        }
        var cached = harvests.get(id);
        if (cached != null && cached.source() == gtRecipe) return cached.plan();
        StellarHarvestRecipe plan = null;
        try {
            plan = StellarHarvestRecipe.compile(gtRecipe);
            if (StellarPlasmaSpectrum.ID.equals(id)) StellarPlasmaSpectrum.validate(plan);
        } catch (IllegalArgumentException invalid) {
            plan = null;
            GTDishanhaiMod.LOGGER.warn("Failed to compile stellar harvest recipe {}", gtRecipe.id, invalid);
        }
        harvests.put(id, new HarvestSource(gtRecipe, plan));
        return plan;
    }

    List<net.minecraft.resources.ResourceLocation> availableHarvestRecipes(ServerLevel level,
            StellarEvolutionSavedData.Site site, int stage) {
        return StellarEvolutionConfig.harvestRecipes().keySet().stream()
                .filter(id -> harvestAllowed(level, site, stage, id)).toList();
    }

    boolean selectHarvest(ServerLevel level, StellarEvolutionSavedData.Site site, int stage,
                          net.minecraft.resources.ResourceLocation id) {
        if (!harvestAllowed(level, site, stage, id)) return false;
        boolean waiting = machine.isWorkingEnabled() && site.progress > 0
                && harvestAllowed(level, site, stage, site.harvestRecipe);
        return selectHarvest(site, id, waiting);
    }

    static boolean selectHarvest(StellarEvolutionSavedData.Site site, net.minecraft.resources.ResourceLocation id,
                                 boolean waiting) {
        if (site.harvestRecipe.equals(id)) {
            site.pendingHarvestRecipe = null;
            return true;
        }
        if (waiting) {
            if (!StellarPlasmaSpectrum.isPlasma(id) && !StellarPlasmaSpectrum.isPlasma(site.harvestRecipe)) return false;
            site.pendingHarvestRecipe = id;
            return true;
        }
        site.pendingHarvestRecipe = null;
        switchHarvest(site, id);
        return true;
    }

    private static boolean meetsHarvestStage(StellarEvolutionSavedData.Site site, Configuration configuration) {
        return configuration.stage >= StellarEvolutionConfig.harvestRecipes()
                .getOrDefault(site.harvestRecipe, Integer.MAX_VALUE);
    }

    private boolean harvestAllowed(ServerLevel level, StellarEvolutionSavedData.Site site, int stage,
                                   net.minecraft.resources.ResourceLocation id) {
        var allowed = StellarEvolutionConfig.harvestRecipes().get(id);
        return allowed != null && stage >= allowed && harvest(level, id) != null
                && (!StellarPlasmaSpectrum.isPlasma(id)
                    || !StellarEvolutionSavedData.get(level.getServer()).star(site.home).artificial());
    }

    private static void switchHarvest(StellarEvolutionSavedData.Site site, net.minecraft.resources.ResourceLocation id) {
        site.engineeringLog.clearForecast();
        site.harvestRecipe = id;
        site.resetProgress();
        site.experiments.interrupt();
    }

    CompoundTag summary(ServerLevel level) { return summary(level, null); }

    CompoundTag summary(ServerLevel level, @Nullable CompoundTag plasmaCatalog) {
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
        int certified = -1;
        for (int candidate = rules.stages().size() - 1; candidate >= 0; candidate--) {
            if (snapshot.certifies(rules.stages().get(candidate))) {
                certified = candidate;
                break;
            }
        }
        summary.putInt("certifiedStage", certified);
        summary.putInt("authorizationStage", research.stage());
        summary.putInt("structureTier", certified < 0 ? 0 : rules.stages().get(certified).tier());
        summary.putInt("operating", stage);
        summary.putString("harvestId", site.harvestRecipe.toString());
        if (site.pendingHarvestRecipe != null) summary.putString("plasmaQueued", site.pendingHarvestRecipe.toString());
        summary.putLong("plasmaAvailable", StellarPlasmaSpectrum.writeCatalog(plasmaCatalog, stage, !star.artificial(),
                StellarEvolutionConfig.harvestRecipes(), () -> harvest(level, StellarPlasmaSpectrum.ID)));
        summary.putInt("operatingTier", stage < 0 ? 0 : rules.stages().get(stage).tier());
        summary.putLong("parallelCap", stage < 0 ? 0 : rules.stages().get(stage).parallel());
        summary.putLong("theoretical", theoretical(rules, research, snapshot, stage));
        StellarBatchReceipt.writeParallelTelemetry(summary, site.lastParallel, site.lastHarvest);
        summary.putString("limit", site.lastLimit);
        summary.putString("energyBudget", site.energyBudget.toString());
        summary.putBoolean("energyBudgetAvailable", applies(rules, research, stage, StellarOperationalBudget.TECHNOLOGY));
        boolean formed = machine.isStructureAvailable();
        summary.putBoolean("online", formed);
        if (formed) {
            var parts = machine.getParts();
            boolean required = stage >= MillenniumResearch.REQUIRED_STAGE;
            boolean connected = required && drawMillennium(true);
            summary.putBoolean("millenniumRequired", required);
            summary.putBoolean("millenniumConnected", connected);
            if (required && !connected) summary.putString("limit", "millennium");
            else if ("millennium".equals(site.lastLimit)) summary.putString("limit", "");
            summary.putBoolean("missingEnergyHatch", parts.stream().noneMatch(part ->
                    localEnergyHatch(part) != null || wirelessEnergyInput(part) != null));
            var plan = harvest(level, site.harvestRecipe, site);
            if (plan != null) {
                summary.putString("harvestName", StellarPlasmaSpectrum.ID.equals(site.harvestRecipe)
                        ? "gtceu.stellar_plasma_spectroscopy" : plan.source().data.getString("channel"));
                var configuration = configure(rules, snapshot, research, plan);
                if (meetsHarvestStage(site, configuration)) {
                    summary.putInt("harvestDuration", configuration.duration());
                    var recipe = configuration.recipe();
                    if (connected && recipe.researchRate().signum() > 0) {
                        int bonus = site.millenniumBonus(stage);
                        summary.putInt("millenniumBonus", bonus);
                        if (bonus == 0) {
                            summary.putBoolean("millenniumPartial", true);
                            summary.putInt("millenniumNextBonus", MillenniumResearch.bonusPercent(stage));
                        }
                    }
                    summary.putString("energyPerJob", recipe.energy().toString());
                    var request = configuration.request(site, research);
                    long budgeted = request.getBudgeted(), minimum = site.minimumBatch();
                    summary.putLong("desiredJobs", request.getDesired());
                    summary.putLong("budgetedJobs", budgeted);
                    summary.putLong("minimumJobs", minimum);
                    if (machine.isWorkingEnabled() && site.engineeringLog.hasForecast()) {
                        var pair = site.engineeringLog.pairedDebit(level.getGameTime(),
                                cycleScope(site, configuration, budgeted, data.starTopologyRevision()), reserve.remaining(), site.lastParallel);
                        if (pair != null) summary.putString("homeDebitForTwoSettlements", pair.toString());
                    }
                    if (budgeted >= minimum && !(StellarPlasmaSpectrum.isPlasma(site.harvestRecipe) && star.artificial())) {
                        summary.putString("homeQuoteMin", StellarBatchLedger.singleStarDebit(recipe, minimum).toString());
                        summary.putString("homeQuoteConfigured", StellarBatchLedger.singleStarDebit(recipe, budgeted).toString());
                    }
                    var items = ZERO; var fluid = ZERO;
                    for (var entry : recipe.outputs().entrySet()) {
                        if (entry.getKey() instanceof AEFluidKey) fluid = fluid.add(entry.getValue());
                        else if (entry.getKey() instanceof appeng.api.stacks.AEItemKey) items = items.add(entry.getValue());
                    }
                    summary.putString("itemsPerJob", items.toString());
                    summary.putString("fluidPerJob", fluid.toString());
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
        int depth = stage < 0 ? 0 : rules.stages().get(stage).tier();
        var accessible = depth == 0 ? ZERO : reserve.accessible(depth);
        var initialAccessible = reserve.initialAccessible(depth);
        summary.putString("accessible", accessible.toString());
        summary.putInt("accessibleReservePermille", initialAccessible.signum() == 0 ? 0
                : accessible.multiply(BigInteger.valueOf(1000)).divide(initialAccessible).intValueExact());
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
            summary.putBoolean("nextResearched", research.hasPromotionResearch(rules, target));
            summary.putString("nextStageCost", target.cost().toString());
        }
        summary.putUUID("star", site.home);
        summary.putString("stellarType", star.typeId());
        summary.putBoolean("artificial", star.artificial());
        summary.putString("original", reserve.original().toString());
        summary.putString("extracted", reserve.extracted().toString());
        summary.putString("invested", research.ledger().spent().toString());
        return summary;
    }
}
