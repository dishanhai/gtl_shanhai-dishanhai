package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.common.culture.CultureEvents;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import io.netty.buffer.Unpooled;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.Locale;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public final class StarLifterTerminalSync extends Widget {
    private static final int STATE = 0, ACK = 1;
    public enum Command { WORK, SHOW, REACTIVATE, EVOLUTION_ACTIVATE, EVOLUTION_PROMOTE, EVOLUTION_RESEARCH,
        EVOLUTION_PAGE, EVOLUTION_QUEUE, EVOLUTION_UPGRADE, EVOLUTION_PRIORITY, EVOLUTION_RECIPE, EVOLUTION_QUEUE_PAUSE,
        EVOLUTION_COMPARISON, EVOLUTION_PROJECT, EVOLUTION_ENERGY_BUDGET, EVOLUTION_EXPERIMENT, EVOLUTION_CERTIFY,
        STRUCTURE_CHECK }
    public record Response(Command command, int request, String message, long since) {
        boolean pending() { return message.equals("action.pending"); }
        boolean successful() { return message.equals("action.applied") || message.equals("capture.restored"); }
    }
    private static final String[] GROUPS = {"status", "progress", "recipe", "structure", "link", "reserve", "cost",
            "evolution", "engineeringStats", "engineeringClock", "plasmaCatalog", "evolutionGraph", "evolutionResearch", "evolutionEngineering", "evolutionLegacy", "evolutionNetwork",
            "evolutionComparison", "evolutionPrediction", "evolutionModifiers", "evolutionCeremonies", "evolutionAdmission",
            "evolutionExperiments", "evolutionCertification", "stellarTrainingRules", EngineeringRecognition.SYNC_GROUP};
    private static final PartAbility[] ABILITIES = {
            PartAbility.IMPORT_ITEMS, PartAbility.EXPORT_ITEMS, PartAbility.IMPORT_FLUIDS, PartAbility.EXPORT_FLUIDS,
            PartAbility.INPUT_ENERGY, PartAbility.INPUT_LASER, PartAbility.MAINTENANCE
    };
    static final String[] ABILITY_KEYS = {"item_in", "item_out", "fluid_in", "fluid_out", "energy", "laser", "maintenance"};

    private final StarLifterControllerMachine machine;
    private final CompoundTag state = new CompoundTag();
    private final EnumMap<Command, Response> responses = new EnumMap<>(Command.class);
    private Consumer<Response> feedback = ignored -> {};
    private long lastServerPacket = -1;
    private final CompoundTag engineeringHistory = new CompoundTag();
    private StellarTerminalLog historySource;
    private long lastPoint, lastEvent, historyRevision, lastPointEpoch;
    long lastServerPacket() { return lastServerPacket; }
    long historyRevision() { return historyRevision; }
    CompoundTag engineeringHistory() { return engineeringHistory; }
    private int age;
    private int request;
    private int receivedRequest;
    private int activationRequest;
    private boolean workspaceActivation;
    private String researchTarget = "";
    private int evolutionPage;
    private int requestedEvolutionPage;
    private boolean evolutionChanged;
    private long researchSampleTick = -1;
    private BigInteger researchSample = BigInteger.ZERO;
    private BigInteger researchRate = BigInteger.ZERO;
    private StellarEvolutionRules graphRules;
    private StellarEvolutionRules trainingRules;
    private String comparisonTarget = "";
    private int comparisonMode;
    private int comparisonScenario;
    private java.util.List<String> comparisonPortfolio = java.util.List.of();
    private record ComparisonKey(String id, StellarEvolutionRules rules, StellarEvolutionProgress progress, long revision,
                                 StellarStructureTiers structure, StellarHarvestRecipe recipe, int mode) {}
    private ComparisonKey comparisonKey;
    private record ModifierKey(StellarEvolutionRules rules, StellarEvolutionProgress progress, long revision,
                               StellarStructureTiers structure, StellarHarvestRecipe recipe, List<UUID> targets) {}
    private ModifierKey modifierKey;
    private StellarStructureTiers candidateStructure;
    private int candidateTier;
    private CompoundTag upgradeCandidates = new CompoundTag();
    private GTRecipe recipe;
    private StellarCaptureRules.Rules rules;

    StarLifterTerminalSync(StarLifterControllerMachine machine) {
        super(0, 0, 0, 0);
        this.machine = machine;
    }

    CompoundTag group(String key) {
        return state.getCompound(key);
    }

    GTRecipe recipe() {
        return recipe;
    }

    boolean ready() {
        return state.contains("status");
    }

    boolean controlsAllowed() {
        var status = group("status");
        if (status.contains("canControl")) return status.getBoolean("canControl");
        var evolution = group("evolution");
        return ready() && (!evolution.contains("stage") || evolution.getBoolean("canManage"));
    }

    boolean evolvedCapture() {
        var status = group("status");
        return status.contains("evolvedCapture") ? status.getBoolean("evolvedCapture") : group("evolution").contains("stage");
    }

    void onFeedback(Consumer<Response> feedback) {
        this.feedback = feedback;
    }

    @Nullable Response response(Command command) {
        return responses.get(command);
    }

    String pendingResearch() {
        var response = response(Command.EVOLUTION_RESEARCH);
        return response != null && response.pending() ? researchTarget : "";
    }

    boolean consumeWorkspaceActivation() {
        boolean pending = workspaceActivation;
        workspaceActivation = false;
        return pending;
    }

    void tickFeedback() {
        long now = Util.getMillis();
        var entries = responses.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            var response = entry.getValue();
            if (response.pending() && now - response.since > 5000) {
                var timeout = new Response(entry.getKey(), response.request, "action.timeout", now);
                entry.setValue(timeout);
                feedback.accept(timeout);
            } else if (!response.pending() && now - response.since > 3200) {
                entries.remove();
            }
        }
    }

    boolean submit(Command command, boolean enabled) {
        return submit(command, enabled, group("evolution").getString("nextTechnology"), 1, 0);
    }

    boolean submit(Command command, boolean enabled, String technology, int amount, long position) {
        return submit(command, enabled, technology, amount, position, null);
    }

    boolean reactivate(CompoundTag displayedCost) {
        return submit(Command.REACTIVATE, true, "", 0, 0, displayedCost);
    }

    boolean requestStructureCheck() { return submit(Command.STRUCTURE_CHECK, true); }

    private boolean submit(Command command, boolean enabled, String technology, int amount, long position,
                           @Nullable CompoundTag displayedCost) {
        var previous = response(command);
        if (!ready() || previous != null && previous.pending()) return false;
        if (command == Command.EVOLUTION_RESEARCH) researchTarget = technology;
        int sequence = ++request;
        if (command == Command.EVOLUTION_ACTIVATE) activationRequest = sequence;
        if (command == Command.REACTIVATE && (displayedCost == null || !displayedCost.equals(group("cost")))) {
            var changed = new Response(command, sequence, "capture.changed", Util.getMillis());
            responses.put(command, changed);
            feedback.accept(changed);
            return false;
        }
        responses.put(command, new Response(command, sequence, "action.pending", Util.getMillis()));
        writeClientAction(command.ordinal(), buf -> {
            buf.writeVarInt(sequence);
            if (command == Command.REACTIVATE) buf.writeInt(displayedCost.hashCode());
            else if (command == Command.EVOLUTION_PROMOTE) buf.writeLong(group("evolution").getLong("revision"));
            else if (command == Command.EVOLUTION_QUEUE_PAUSE) {
                buf.writeLong(group("evolution").getLong("revision"));
                buf.writeBoolean(enabled);
            }
            else if (command == Command.EVOLUTION_RESEARCH || command == Command.EVOLUTION_QUEUE) {
                buf.writeLong(group("evolution").getLong("revision"));
                buf.writeUtf(technology, 64);
                buf.writeVarInt(amount);
                buf.writeBoolean(enabled);
            } else if (command == Command.EVOLUTION_PRIORITY || command == Command.EVOLUTION_RECIPE) {
                buf.writeUtf(technology, 256);
            } else if (command == Command.EVOLUTION_UPGRADE) {
                buf.writeLong(position);
                buf.writeVarInt(amount);
            } else if (command == Command.EVOLUTION_PROJECT) {
                var project = group("evolutionEngineering").getCompound("project");
                buf.writeVarInt(amount);
                // Old menus still recognize the original prefix.
                buf.writeInt(project.hashCode());
                buf.writeLong(group("evolution").getLong("revision"));
                buf.writeBoolean(enabled);
                if (project.hasUUID("Id") || project.isEmpty()) {
                    buf.writeBoolean(!project.isEmpty());
                    if (!project.isEmpty()) {
                        buf.writeUUID(project.getUUID("Id"));
                        buf.writeUtf(project.getString("State"), 16);
                    }
                }
            } else if (command == Command.EVOLUTION_ENERGY_BUDGET) {
                var evolution = group("evolution");
                buf.writeUtf(evolution.getString("energyBudget"), 4096);
                buf.writeUtf(enabled ? evolution.getString("energyPerJob") : "0", 4096);
            } else if (command == Command.EVOLUTION_EXPERIMENT) {
                buf.writeVarInt(amount);
                buf.writeLong(group("evolutionExperiments").getLong("revision"));
                buf.writeUtf(technology, 32);
            } else if (command == Command.EVOLUTION_CERTIFY) {
                buf.writeUtf(technology, 64);
                buf.writeLong(group("evolutionCertification").getLong("revision"));
            }
            else if (command != Command.STRUCTURE_CHECK) buf.writeBoolean(enabled);
        });
        return true;
    }

    void evolutionPage(int page) {
        if (ready() && requestedEvolutionPage != page) {
            requestedEvolutionPage = page;
            writeClientAction(Command.EVOLUTION_PAGE.ordinal(), buf -> buf.writeVarInt(page));
        }
    }

    void researchComparison(String id, int mode) {
        researchComparison(id, mode, 0, java.util.List.of());
    }

    void researchComparison(String id, int mode, int scenario, java.util.List<String> portfolio) {
        if (!ready() || comparisonTarget.equals(id) && comparisonMode == mode && comparisonScenario == scenario
                && comparisonPortfolio.equals(portfolio)) return;
        comparisonTarget = id;
        comparisonMode = mode;
        comparisonScenario = scenario;
        comparisonPortfolio = java.util.List.copyOf(portfolio);
        writeClientAction(Command.EVOLUTION_COMPARISON.ordinal(), buf -> {
            buf.writeUtf(id, 64);
            buf.writeByte(mode);
            buf.writeByte(scenario);
            buf.writeCollection(comparisonPortfolio, (buffer, technology) -> buffer.writeUtf(technology, 64));
        });
    }

    @Override
    public void handleClientAction(int id, FriendlyByteBuf buf) {
        var commands = Command.values();
        if (id < 0 || id >= commands.length || !(getGui().entityPlayer instanceof ServerPlayer player)) return;
        var command = commands[id];
        if (command == Command.EVOLUTION_COMPARISON) {
            if (evolutionPage == 1 && machine.canUseTerminal(player)) {
                comparisonTarget = buf.readUtf(64);
                comparisonMode = buf.isReadable() ? buf.readUnsignedByte() & 7 : 0;
                comparisonScenario = buf.isReadable() ? buf.readUnsignedByte() & 3 : 0;
                var portfolio = new java.util.ArrayList<String>(8);
                int count = buf.isReadable() ? buf.readVarInt() : 0;
                if (count < 0 || count > 8) return;
                for (int i = 0; i < count; i++) portfolio.add(buf.readUtf(64));
                comparisonPortfolio = portfolio.stream().distinct().toList();
                evolutionChanged = true;
            }
            return;
        }
        if (command == Command.EVOLUTION_PAGE) {
            int page = buf.readVarInt();
            if (page >= 0 && page <= 4 && machine.canUseTerminal(player)) {
                if (page != evolutionPage && (page == 1 || evolutionPage == 1)) {
                    researchSampleTick = -1;
                    researchRate = BigInteger.ZERO;
                }
                evolutionPage = page;
                evolutionChanged = true;
            }
            return;
        }
        int sequence = buf.readVarInt();
        if (sequence <= receivedRequest) return;
        receivedRequest = sequence;
        String result;
        if (!machine.canUseTerminal(player)) {
            result = "action.unavailable";
        } else if (command == Command.STRUCTURE_CHECK) {
            result = machine.checkWorkbenchStructure(player.serverLevel());
            if (result.equals("workbench.diagnostic.scan_failed") && StellarEvolutionSavedData.canMutate()) {
                StellarCulture.machine(player, machine.getPos(), "unformed", Map.of());
            }
        } else if (!StellarEvolutionSavedData.canMutate()) {
            result = "action.replay_locked";
        } else if (!StellarEvolutionSavedData.get(player.serverLevel().getServer()).available()) {
            result = "action.ledger_unavailable";
        } else if (command == Command.REACTIVATE) {
            result = matchesCaptureQuote(buf.readInt(), group("cost"), cost(StellarCaptureRules.current()))
                    ? machine.reactivateCapture(player) : "capture.changed";
        } else if (command == Command.EVOLUTION_ACTIVATE) {
            if (machine.canActivateEvolution(player)
                    && machine.evolution().site(player.serverLevel()) == null
                    && machine.evolution().claim(player.serverLevel(), player.getUUID()) != null) {
                machine.getRecipeLogic().updateTickSubscription();
                result = "action.applied";
            } else result = "action.unavailable";
        } else if (command == Command.EVOLUTION_PROMOTE || command == Command.EVOLUTION_RESEARCH
                || command == Command.EVOLUTION_QUEUE || command == Command.EVOLUTION_UPGRADE
                || command == Command.EVOLUTION_PRIORITY || command == Command.EVOLUTION_RECIPE
                || command == Command.EVOLUTION_QUEUE_PAUSE || command == Command.EVOLUTION_PROJECT
                || command == Command.EVOLUTION_ENERGY_BUDGET || command == Command.EVOLUTION_EXPERIMENT
                || command == Command.EVOLUTION_CERTIFY) {
            var level = player.serverLevel();
            var site = machine.evolution().site(level);
            var rules = StellarEvolutionConfig.current();
            if (rules == null || site == null || !machine.canManageEvolution(player, site.owner)) {
                result = "action.unavailable";
            } else {
                var data = StellarEvolutionSavedData.get(level.getServer());
                var progress = data.progress(site.owner);
                var structure = machine.evolution().structure(level, site);
                boolean researchMutation = command == Command.EVOLUTION_RESEARCH || command == Command.EVOLUTION_PROMOTE;
                var spentBefore = progress.ledger().spent();
                boolean treeCompleteBefore = researchMutation && StellarCulture.treeComplete(rules, progress);
                int queueSizeBefore = command == Command.EVOLUTION_QUEUE ? progress.queue().size() : 0;
                boolean allScansBefore = command == Command.EVOLUTION_PROMOTE && StellarCulture.allScansPassed(site, rules);
                String rejection = "action.rejected";
                String purchasedTechnology = null;
                boolean changed = switch (command) {
                    case EVOLUTION_PROMOTE -> machine.evolution().promote(level, site, rules, progress, buf.readLong());
                    case EVOLUTION_QUEUE_PAUSE -> {
                        long revision = buf.readLong();
                        yield progress.setQueuePaused(buf.readBoolean(), revision);
                    }
                    case EVOLUTION_PRIORITY -> {
                        var priority = StellarStarPriority.parse(buf.readUtf(256));
                        if (priority == null) yield false;
                        site.priority = priority;
                        yield true;
                    }
                    case EVOLUTION_RECIPE -> {
                        var recipe = net.minecraft.resources.ResourceLocation.tryParse(buf.readUtf(256));
                        int stage = progress.operatingStage(rules, structure);
                        yield recipe != null && machine.evolution().selectHarvest(level, site, stage, recipe);
                    }
                    case EVOLUTION_RESEARCH, EVOLUTION_QUEUE -> {
                        long revision = buf.readLong();
                        var technology = buf.readUtf(64);
                        int amount = buf.readVarInt();
                        boolean priority = buf.readBoolean();
                        if (command == Command.EVOLUTION_QUEUE) {
                            yield progress.changeQueue(rules, technology, amount, priority, revision);
                        }
                        if (progress.research(rules, structure, technology, amount, revision, site.experiments) > 0) {
                            purchasedTechnology = technology;
                            yield true;
                        }
                        if (amount > 0) {
                            rejection = researchRejection(progress, rules, structure, technology, revision, site.experiments);
                            StellarCulture.researchFailed(player, rejection);
                        }
                        yield false;
                    }
                    case EVOLUTION_UPGRADE -> {
                        var pos = BlockPos.of(buf.readLong());
                        int previous = buf.readVarInt();
                        boolean listed = upgradeCandidates.getAllKeys().stream().anyMatch(key -> {
                            var candidate = upgradeCandidates.getCompound(key);
                            return candidate.getLong("pos") == pos.asLong() && candidate.getInt("from") == previous;
                        });
                        int stage = progress.operatingStage(rules, structure);
                        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                        var state = chunk == null ? null : chunk.getBlockState(pos);
                        int actual = machine.getPos().equals(pos) ? site.controllerTier : state != null
                                && state.hasProperty(StellarTierBlock.TIER) ? state.getValue(StellarTierBlock.TIER) : 0;
                        yield listed && stage >= 0 && previous == actual
                                && StellarEvolutionCommands.upgrade(player, machine, site, progress, stage, pos);
                    }
                    case EVOLUTION_PROJECT -> {
                        int operation = buf.readVarInt();
                        int quote = buf.readInt();
                        long revision = buf.readLong();
                        boolean useAe = buf.isReadable() && buf.readBoolean();
                        var options = StellarEvolutionCommands.ProjectAction.values();
                        var project = site.modernization;
                        if (operation < 0 || operation >= options.length) yield false;
                        if (buf.isReadable()) {
                            boolean present = buf.readBoolean();
                            UUID expectedId = present ? buf.readUUID() : null;
                            String expectedState = present ? buf.readUtf(16) : "";
                            if (!matchesProjectQuote(project, expectedId, expectedState)) yield false;
                        } else if (quote != (project == null ? new CompoundTag() : project.save()).hashCode()) {
                            yield false;
                        }
                        var action = options[operation];
                        boolean applied = (action != StellarEvolutionCommands.ProjectAction.START || revision == progress.revision())
                                && StellarEvolutionCommands.changeProject(site, progress, rules, structure, action, null, useAe);
                        if (applied) StellarEvolutionCommands.showProjectCare(player, action);
                        yield applied;
                    }
                    case EVOLUTION_ENERGY_BUDGET -> {
                        String expected = buf.readUtf(4096);
                        String budget = buf.readUtf(4096);
                        yield expected.equals(site.energyBudget.toString()) && StellarEvolutionCommands.changeBudget(site,
                                progress, rules, progress.operatingStage(rules, structure), budget);
                    }
                    case EVOLUTION_EXPERIMENT -> {
                        int index = buf.readVarInt();
                        long revision = buf.readLong();
                        var protocol = buf.readUtf(32);
                        var actions = StellarExperimentBook.Action.values();
                        yield revision == site.experiments.getRevision() && index >= 0 && index < actions.length
                                && StellarEvolutionCommands.changeExperiment(site, progress, rules,
                                progress.operatingStage(rules, structure), machine.evolution(), level, actions[index], protocol);
                    }
                    case EVOLUTION_CERTIFY -> machine.evolution().requestCertification(level, site, rules, progress,
                            buf.readUtf(64), buf.readLong(), player);
                    default -> false;
                };
                if (changed) {
                    switch (command) {
                        case EVOLUTION_PROMOTE, EVOLUTION_RESEARCH, EVOLUTION_QUEUE, EVOLUTION_QUEUE_PAUSE,
                             EVOLUTION_ENERGY_BUDGET, EVOLUTION_EXPERIMENT ->
                                data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                        case EVOLUTION_PROJECT -> {
                            data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                            machine.evolution().updateModernization(level, site);
                        }
                        case EVOLUTION_UPGRADE -> { } // The upgrade transaction is already committed.
                        case EVOLUTION_CERTIFY -> { } // Scan results are persisted when verification completes.
                        default -> data.setDirty();
                    }
                    if (researchMutation) {
                        StellarCulture.researchCommitted(player, machine.getPos(), rules, progress, spentBefore, treeCompleteBefore);
                    }
                    if (purchasedTechnology != null) {
                        machine.evolution().recordPersonnelResearch(player, site, progress, purchasedTechnology, spentBefore);
                    }
                    if (command == Command.EVOLUTION_PROMOTE) {
                        machine.evolution().recordPersonnelCertification(player, site,
                                StellarEngineeringCertification.certificationId(progress.stage()));
                        StellarCulture.certificationCommitted(player, machine.getPos(), site, rules,
                                StellarEngineeringCertification.certificationId(progress.stage()), true, allScansBefore);
                        StellarCulture.machine(player, machine.getPos(), "stage_promoted", Map.of("stage", progress.stage()));
                    }
                    if (command == Command.EVOLUTION_QUEUE) {
                        int size = progress.queue().size();
                        if (size > queueSizeBefore && (size == 4 || size == StellarEvolutionProgress.MAX_QUEUE)) {
                            CultureEvents.emit(player, "stellar_research", "parallel_queue", machine.getPos(),
                                    Map.of("queue_size", size, "capacity", StellarEvolutionProgress.MAX_QUEUE));
                        }
                    }
                    result = "action.applied";
                } else result = rejection;
                evolutionChanged = true;
            }
        } else {
            boolean enabled = buf.readBoolean();
            if (!machine.canControlTerminal(player)) {
                result = "action.unavailable";
            } else if (command == Command.WORK && enabled && !machine.isStructureAvailable()) {
                result = machine.getMultiblockState().error == MultiblockState.UNLOAD_ERROR
                        ? "diagnostic.unloaded" : "state.unformed";
                if (result.equals("state.unformed") && StellarEvolutionSavedData.canMutate()) {
                    StellarCulture.machine(player, machine.getPos(), "unformed", Map.of());
                }
            } else {
                boolean wasEnabled = command == Command.WORK && machine.isWorkingEnabled();
                boolean wasOperating = wasEnabled && machine.isActive();
                if (command == Command.WORK) machine.setWorkingEnabled(enabled);
                else machine.setShowEnabled(enabled);
                boolean applied = command == Command.WORK ? machine.isWorkingEnabled() : machine.isShowEnabled();
                if (command == Command.WORK && applied == enabled && applied != wasEnabled) {
                    var site = machine.evolution().site(player.serverLevel());
                    if (site != null) {
                        site.engineeringLog.event(player.serverLevel().getGameTime(), enabled ? "enabled" : "paused", "");
                        StellarEvolutionSavedData.get(player.serverLevel().getServer()).setDirty();
                    }
                    if (enabled) machine.evolution().recordPersonnelWorkEnabled(player);
                    player.sendSystemMessage(EngineeringRecognition.inline(enabled
                            ? EngineeringRecognition.Event.WORK_RESUMED : EngineeringRecognition.Event.WORK_PAUSED));
                    if (!enabled && wasOperating && StellarEvolutionSavedData.canMutate()) {
                        StellarCulture.machine(player, machine.getPos(), "stopped", Map.of());
                    }
                }
                result = applied == enabled ? "action.applied" : "action.rejected";
            }
        }
        detectAndSendChanges();
        String message = result;
        writeUpdateInfo(ACK, response -> {
            response.writeEnum(command);
            response.writeVarInt(sequence);
            response.writeUtf(message);
        });
    }

    static String researchRejection(StellarEvolutionProgress progress, StellarEvolutionRules rules,
                                            StellarStructureTiers structure, String id, long revision,
                                            StellarExperimentBook experiments) {
        if (progress.revision() != revision) return "evolution.tree.changed";
        var tech = rules.technologies().get(id);
        if (tech == null) return "action.unavailable";
        int level = progress.level(id);
        if (tech.growth() == 0 && level > 0) return "evolution.tree.complete";
        if (progress.stage() < tech.stage()) return "evolution.tree.stage_locked";
        int operating = progress.operatingStage(rules, structure);
        if (operating < tech.stage()) return "evolution.tree.structure_locked";
        if (tech.prerequisites().stream().anyMatch(parent -> progress.level(parent) == 0)) return "evolution.tree.dependencies";
        if (!rules.tasks().permits(rules, progress, structure, id, experiments)) return "evolution.tree.task_blocked";
        if (tech.growth() > 0 && tech.effect().equals("parallel") && StellarEvolutionProgress.usefulParallelLevels(
                StellarEvolutionRuntime.theoretical(rules, progress, structure, operating),
                rules.stages().get(operating).parallel(), tech.bonus()) == 0) return "evolution.tree.capped";
        if (tech.affordable(level, 1, progress.ledger().available()) == 0) return "evolution.tree.points";
        return "action.rejected";
    }

    @Override
    public void writeInitialData(FriendlyByteBuf buf) {
        update(true);
        buf.writeNbt(state);
    }

    @Override
    public void readInitialData(FriendlyByteBuf buf) {
        receive(buf.readNbt());
    }

    @Override
    public void detectAndSendChanges() {
        var delta = update(false);
        if (!delta.isEmpty()) writeUpdateInfo(STATE, buf -> buf.writeNbt(delta));
    }

    @Override
    public void readUpdateInfo(int id, FriendlyByteBuf buf) {
        if (id == STATE) receive(buf.readNbt());
        else if (id == ACK) {
            var command = buf.readEnum(Command.class);
            int sequence = buf.readVarInt();
            String message = buf.readUtf();
            if (command == Command.EVOLUTION_ACTIVATE && sequence == activationRequest) {
                activationRequest = 0;
                workspaceActivation = new Response(command, sequence, message, 0).successful();
            }
            var outstanding = responses.get(command);
            if (outstanding != null && outstanding.request == sequence) {
                var response = new Response(command, sequence, message, Util.getMillis());
                responses.put(command, response);
                if (outstanding.pending()) feedback.accept(response);
            }
        }
    }

    private void receive(@Nullable CompoundTag delta) {
        if (delta == null) return;
        lastServerPacket = Util.getMillis();
        if (delta.contains("engineeringStream")) {
            StellarTerminalLog.apply(engineeringHistory, delta.getCompound("engineeringStream"));
            historyRevision++;
        }
        for (String key : GROUPS) {
            if (delta.contains(key)) state.put(key, delta.getCompound(key));
        }
        if (delta.contains("recipe")) {
            var recipeTag = group("recipe");
            byte[] data = recipeTag.getByteArray("payload");
            recipe = null;
            if (data.length > 0) {
                var buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
                try {
                    recipe = GTRecipeSerializer.SERIALIZER.fromNetwork(buf.readResourceLocation(), buf);
                } finally {
                    buf.release();
                }
            }
        }
    }

    private CompoundTag update(boolean initial) {
        var delta = new CompoundTag();
        if (!(machine.getLevel() instanceof ServerLevel level)) return delta;
        var logic = machine.getRecipeLogic();
        boolean formed = machine.isStructureAvailable();
        var siteState = machine.evolution().site(level);
        if (initial || age % 20 == 0) {
            var clock = new CompoundTag();
            clock.putString("dimension", level.dimension().location().toString());
            clock.putLong("pos", machine.getPos().asLong());
            clock.putLong("tick", level.getGameTime());
            clock.putFloat("mspt", level.getServer().getAverageTickTime());
            put(delta, "engineeringClock", clock);
            var log = siteState == null || !(getGui().entityPlayer instanceof ServerPlayer viewer)
                    || !machine.canUseTerminal(viewer) ? null : siteState.engineeringLog;
            put(delta, "engineeringStats", log == null ? new CompoundTag() : log.summary());
            boolean reset = initial || log != historySource || log != null && log.pointEpoch() != lastPointEpoch;
            if (reset || log != null && (lastPoint != log.pointVersion() || lastEvent != log.eventVersion())) {
                var chunk = log == null ? new CompoundTag() : log.changes(reset ? -1 : lastPoint, reset ? -1 : lastEvent);
                if (reset) chunk.putBoolean("reset", true);
                if (initial) state.put("engineeringStream", chunk);
                else delta.put("engineeringStream", chunk);
                historySource = log;
                lastPointEpoch = log == null ? 0 : log.pointEpoch();
                lastPoint = log == null ? 0 : log.pointVersion();
                lastEvent = log == null ? 0 : log.eventVersion();
            }
        }
        var active = siteState == null ? null : machine.evolution().activeHarvest(level, siteState);
        var status = new CompoundTag();
        var mode = active == null ? StarLifterVisualState.Mode.IDLE : active.mode();
        var evolutionState = StarLifterHudTelemetry.evolutionState(machine.isWorkingEnabled(), mode, false);
        status.putString("state", siteState == null ? logic.getStatus().name().toLowerCase(Locale.ROOT)
                : switch (evolutionState) {
                    case PROCESSING, HIGH_LOAD -> "working";
                    case FAULT -> "waiting";
                    default -> "idle";
                });
        status.putBoolean("formed", formed);
        status.putBoolean("work", machine.isWorkingEnabled());
        status.putBoolean("show", machine.isShowEnabled());
        status.putBoolean("evolvedCapture", siteState != null);
        String captureBlocker = siteState == null ? "" : machine.evolution().captureBlocker(siteState, level.getGameTime());
        if (siteState != null) status.putString("captureBlocker", captureBlocker);
        if (getGui().entityPlayer instanceof ServerPlayer player) status.putBoolean("canControl", machine.canControlTerminal(player));
        if (!StellarEvolutionSavedData.canMutate()) status.putString("captureAccess", "action.replay_locked");
        else if (!StellarEvolutionSavedData.get(level.getServer()).available()) {
            status.putString("captureAccess", "action.ledger_unavailable");
        }
        status.putLong("start", machine.visualStartTick());
        status.putFloat("heading", StarLifterStructure.heading(machine.getFrontFacing()));
        status.merge(machine.visualState(level).save());
        if (siteState == null) {
            var reason = logic.getFancyTooltip();
            if (!reason.isEmpty()) status.putString("reason", Component.Serializer.toJson(reason.get(0)));
        }
        boolean structureChanged = formed != group("status").getBoolean("formed");
        put(delta, "status", status);

        var running = siteState == null ? formed && !logic.isIdle() ? logic.getLastRecipe() : null
                : active == null ? null : active.recipe();
        if (initial || running != recipe || active != null && active.parallels() != group("recipe").getLong("harvestParallel")) {
            put(delta, "recipe", encodeRecipe(running, active));
        }
        if (initial || delta.contains("status") || delta.contains("recipe") || age % 4 == 0) {
            var progress = new CompoundTag();
            progress.putInt("current", active != null ? active.progress() : running == null ? 0 : logic.getProgress());
            progress.putInt("total", active != null ? active.duration() : running == null ? 0 : logic.getDuration());
            progress.putLong("completed", machine.completedBatches());
            put(delta, "progress", progress);
            var reserve = new CompoundTag();
            var stellarReserve = siteState == null ? null
                    : StellarEvolutionSavedData.get(level.getServer()).star(siteState.home).reserve();
            reserve.putLong("remaining", stellarReserve == null ? machine.captureRemaining()
                    : StellarBatchLedger.capacity(stellarReserve.remaining(), BigInteger.ONE));
            reserve.putBoolean("depleted", stellarReserve == null ? machine.captureDepleted()
                    : "reserve".equals(captureBlocker));
            reserve.putBoolean("recoverable", stellarReserve == null && machine.captureCanBeReactivated());
            put(delta, "reserve", reserve);
        }
        var activeRules = StellarCaptureRules.current();
        if (initial || rules != activeRules) {
            rules = activeRules;
            put(delta, "cost", cost(rules));
        }
        if (initial || structureChanged || age % 10 == 0) {
            put(delta, "structure", structure(level, formed));
            put(delta, "link", link(level, formed));
        }
        if (initial || structureChanged || evolutionChanged || age % 10 == 0) {
            var plasmaCatalog = new CompoundTag();
            var summary = machine.evolution().summary(level, plasmaCatalog);
            put(delta, "plasmaCatalog", plasmaCatalog);
            var recognition = new CompoundTag();
            boolean refreshPrediction = initial || structureChanged || evolutionChanged || age % 20 == 0;
            evolutionChanged = false;
            if (getGui().entityPlayer instanceof ServerPlayer player) {
                var runtime = machine.evolution();
                var site = runtime.site(level);
                if (site == null) {
                    String blocker = machine.evolutionActivationBlocker(player);
                    summary.putBoolean("canActivate", blocker.isEmpty());
                    summary.putString("activationBlocker", blocker);
                }
                summary.putBoolean("canManage", site != null && machine.canManageEvolution(player, site.owner));
                var current = StellarEvolutionConfig.current();
                if (evolutionPage == 1 && current != null && trainingRules != current && machine.canUseTerminal(player)) {
                    trainingRules = current;
                    var training = new CompoundTag();
                    training.putBoolean("ready", true);
                    var source = StellarEvolutionConfig.trainingSource(current);
                    // Leave room for the ordinary LDLib tree state on the same packet.
                    if (source.length <= 512 * 1024) training.putByteArray("rules", source);
                    put(delta, "stellarTrainingRules", training);
                }
                if (evolutionPage == 1) put(delta, "evolutionComparison",
                        site != null && current != null && machine.canUseTerminal(player)
                                ? comparison(level, runtime, site, current) : new CompoundTag());
                if (machine.canUseTerminal(player)) {
                    var personal = StellarEvolutionSavedData.get(level.getServer()).legacy(player.getUUID());
                    if (personal != null && personal.claimed()) {
                        summary.putBoolean("legacy", true);
                        summary.putBoolean("legacyOmega", personal.tier() == StellarLegacyReward.Tier.ASCENSION);
                        if (evolutionPage == 1 || evolutionPage == 3) put(delta, "evolutionLegacy", personal.save());
                    }
                }
                if (site != null && current != null && machine.canUseTerminal(player)) {
                    var data = StellarEvolutionSavedData.get(level.getServer());
                    var progressData = data.progress(site.owner);
                    recognition = EngineeringRecognition.archive(progressData.promotions(), site.home);
                    if (evolutionPage == 1) {
                        if (graphRules != current) {
                            graphRules = current;
                            put(delta, "evolutionGraph", StellarEvolutionTerminalData.graph(current));
                        }
                        var snapshot = runtime.structure(level, site);
                        put(delta, "evolutionCertification", runtime.certificationView(level, site, current, progressData, comparisonTarget));
                        var research = StellarEvolutionTerminalData.research(progressData);
                        research.put("tasks", runtime.tasks(level, site, current, progressData, snapshot));
                        put(delta, "evolutionResearch", research);
                        put(delta, "evolutionExperiments", summary.getBoolean("canManage")
                                ? site.experiments.snapshot() : new CompoundTag());
                        var ceremonies = new CompoundTag();
                        var legacyCertificates = new CompoundTag();
                        for (int tier = 1; tier <= 4; tier++) {
                            var key = Integer.toString(tier);
                            if (site.certifications.contains(key)) legacyCertificates.put(key, site.certifications.getCompound(key));
                        }
                        ceremonies.put("certifications", legacyCertificates);
                        ceremonies.put("promotions", progressData.promotions());
                        put(delta, "evolutionCeremonies", ceremonies);
                        if ((comparisonMode & 4) != 0) {
                            var plan = runtime.harvest(level, site.harvestRecipe);
                            var key = new ModifierKey(current, progressData, progressData.revision(), snapshot, plan,
                                    List.copyOf(site.targets));
                            if (!key.equals(modifierKey)) {
                                modifierKey = key;
                                put(delta, "evolutionModifiers", StellarEvolutionTerminalData.modifierLedger(
                                        data, site, current, progressData, snapshot, plan));
                            }
                            if (refreshPrediction) put(delta, "evolutionAdmission", StellarEvolutionTerminalData.currentAdmission(
                                    data, site, current, progressData, snapshot, plan, summary.getBoolean("millenniumConnected")));
                        } else if (modifierKey != null) {
                            modifierKey = null;
                            put(delta, "evolutionModifiers", new CompoundTag());
                            put(delta, "evolutionAdmission", new CompoundTag());
                        }
                        if (refreshPrediction) put(delta, "evolutionPrediction", (comparisonMode & 1) != 0
                                ? StellarEvolutionTerminalData.prediction(data, site, machine, current, progressData,
                                        snapshot, runtime.harvest(level, site.harvestRecipe), comparisonTarget,
                                        comparisonScenario, comparisonPortfolio, summary.getBoolean("millenniumConnected"))
                                : new CompoundTag());
                        boolean certification = current.engineering().getNodes().containsKey(comparisonTarget);
                        put(delta, "evolutionEngineering", StellarEvolutionTerminalData.engineering(machine, player, site,
                                current, progressData, snapshot, certification
                                        ? upgradeCandidates(machine, player, site, current, progressData, snapshot) : new CompoundTag(), certification));
                        sampleResearch(level.getGameTime(), progressData.ledger().earned());
                        summary.putString("rate", researchRate.toString());
                    } else if (evolutionPage == 2) {
                        var snapshot = runtime.structure(level, site);
                        put(delta, "evolutionEngineering", StellarEvolutionTerminalData.engineering(machine, player, site,
                                current, progressData, snapshot, upgradeCandidates(machine, player, site, current,
                                        progressData, snapshot), false));
                    } else if (evolutionPage == 4 && refreshPrediction) {
                        int operating = summary.getInt("operating");
                        put(delta, "evolutionNetwork", StellarEvolutionTerminalData.network(
                                data, site, current, progressData, operating, summary.getLong("theoretical"),
                                runtime.availableHarvestRecipes(level, site, operating)));
                    }
                }
            }
            put(delta, EngineeringRecognition.SYNC_GROUP, recognition);
            put(delta, "evolution", summary);
        }
        age++;
        return delta;
    }

    private CompoundTag comparison(ServerLevel level, StellarEvolutionRuntime runtime,
                                   StellarEvolutionSavedData.Site site, StellarEvolutionRules rules) {
        if (!rules.technologies().containsKey(comparisonTarget)) {
            comparisonKey = null;
            return new CompoundTag();
        }
        var progress = StellarEvolutionSavedData.get(level.getServer()).progress(site.owner);
        var structure = runtime.structure(level, site);
        var recipe = runtime.harvest(level, site.harvestRecipe);
        if (comparisonKey != null && comparisonKey.id().equals(comparisonTarget) && comparisonKey.rules() == rules
                && comparisonKey.progress() == progress && comparisonKey.revision() == progress.revision()
                && comparisonKey.structure() == structure && comparisonKey.recipe() == recipe && comparisonKey.mode() == comparisonMode
                && group("evolutionComparison").contains("id")) return group("evolutionComparison");
        comparisonKey = new ComparisonKey(comparisonTarget, rules, progress, progress.revision(), structure, recipe, comparisonMode);
        return StellarEvolutionTerminalData.comparison(rules, progress, structure, recipe, comparisonTarget, (comparisonMode & 2) != 0);
    }

    private CompoundTag upgradeCandidates(StarLifterControllerMachine machine, ServerPlayer player, StellarEvolutionSavedData.Site site,
                                          StellarEvolutionRules rules, StellarEvolutionProgress progress, StellarStructureTiers snapshot) {
        int neededTier = rules.stages().get(Math.min(progress.stage() + 1, rules.stages().size() - 1)).tier();
        if (candidateStructure != snapshot || candidateTier != neededTier) {
            candidateStructure = snapshot;
            candidateTier = neededTier;
            upgradeCandidates = StellarEvolutionTerminalData.candidates(machine, player, site, neededTier);
        }
        return upgradeCandidates;
    }

    private void sampleResearch(long tick, BigInteger earned) {
        long duration = tick - researchSampleTick;
        if (researchSampleTick < 0 || duration < 0 || duration > 200 || earned.compareTo(researchSample) < 0) {
            researchRate = BigInteger.ZERO;
        } else if (duration < 100) return;
        else {
            researchRate = earned.subtract(researchSample).multiply(BigInteger.valueOf(20)).divide(BigInteger.valueOf(duration));
        }
        researchSampleTick = tick;
        researchSample = earned;
    }

    private void put(CompoundTag delta, String key, CompoundTag value) {
        if (!value.equals(state.get(key))) {
            delta.put(key, value);
            state.put(key, value);
        }
    }

    private CompoundTag encodeRecipe(@Nullable GTRecipe running, StellarEvolutionRuntime.ActiveHarvest active) {
        recipe = running;
        var data = new CompoundTag();
        if (running == null) return data;
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeResourceLocation(running.getId());
            GTRecipeSerializer.SERIALIZER.toNetwork(buf, running);
            byte[] recipeBytes = new byte[buf.readableBytes()];
            buf.readBytes(recipeBytes);
            data.putByteArray("payload", recipeBytes);
        } finally {
            buf.release();
        }
        var origin = active == null ? machine.getRecipeLogic().getLastOriginRecipe() : null;
        data.putString("id", (active == null ? (origin == null ? running : origin).getId() : active.id()).toString());
        data.putInt("parallel", active == null ? running.parallels : (int) Math.min(Integer.MAX_VALUE, active.parallels()));
        data.putInt("oc", active == null ? running.ocTier : 0);
        if (active != null) data.putLong("harvestParallel", active.parallels());
        return data;
    }

    static long displayedParallel(CompoundTag recipe) {
        return recipe.contains("harvestParallel") ? recipe.getLong("harvestParallel")
                : Math.max(1, recipe.getInt("parallel"));
    }

    static boolean matchesCaptureQuote(int confirmedHash, CompoundTag sent, CompoundTag current) {
        return sent.equals(current) && confirmedHash == sent.hashCode();
    }

    static boolean matchesProjectQuote(@Nullable StellarModernizationProject project, @Nullable UUID id, String state) {
        return project == null ? id == null && state.isEmpty()
                : project.getId().equals(id) && project.getState().name().equals(state);
    }

    static String nextHarvestRecipe(CompoundTag network) {
        var recipes = network.getList("recipes", Tag.TAG_STRING);
        if (recipes.isEmpty()) return "";
        String current = network.getString("recipe");
        for (int index = 0; index < recipes.size(); index++) {
            if (recipes.getString(index).equals(current)) {
                return recipes.size() == 1 ? "" : recipes.getString((index + 1) % recipes.size());
            }
        }
        return recipes.getString(0);
    }

    private static CompoundTag cost(StellarCaptureRules.Rules rules) {
        var data = new CompoundTag();
        data.putLong("capacity", rules.workTicks());
        var requirements = new ListTag();
        rules.items().forEach((item, count) -> {
            var line = new CompoundTag();
            line.putString("item", BuiltInRegistries.ITEM.getKey(item).toString());
            line.putInt("count", count);
            requirements.add(line);
        });
        data.put("items", requirements);
        return data;
    }

    private CompoundTag structure(ServerLevel level, boolean formed) {
        var data = new CompoundTag();
        if (formed) {
            var counts = new int[ABILITIES.length];
            var parts = machine.getParts();
            for (var part : parts) {
                var block = part.self().getBlockState().getBlock();
                for (int i = 0; i < counts.length; i++) {
                    if (ABILITIES[i].isApplicable(block)) counts[i]++;
                }
            }
            data.putIntArray("parts", counts);
            data.putInt("partCount", parts.size());
            return data;
        }
        var pattern = machine.getMultiblockState();
        boolean unloaded = pattern.error == MultiblockState.UNLOAD_ERROR;
        if (unloaded) data.putBoolean("unloaded", true);
        BlockPos failed = machine.failedPosition();
        if (failed == null && pattern.error != null && pattern.error != MultiblockState.UNINIT_ERROR) {
            failed = pattern.getPos();
        }
        if (failed != null) {
            var chunk = level.getChunkSource().getChunkNow(failed.getX() >> 4, failed.getZ() >> 4);
            if (chunk == null) {
                data.putLong("pos", failed.asLong());
                data.putBoolean("unloaded", true);
            } else if (!unloaded) {
                data.putLong("pos", failed.asLong());
                char symbol = StarLifterStructure.symbolAt(machine.getPos(), machine.getFrontFacing(), failed);
                var role = StarLifterStructure.role(symbol);
                if (role != null) data.putString("role", role.name().toLowerCase(java.util.Locale.ROOT));
                data.putString("actual", chunk.getBlockState(failed).getBlock().getDescriptionId());
                if (symbol == '.') data.putString("expected", "block.minecraft.air");
                else if (symbol == '~') data.putString("expected", machine.getBlockState().getBlock().getDescriptionId());
                else if (symbol != ' ') data.putString("expected", StarLifterStructure.expectedBlock(symbol).getDescriptionId());
                data.putBoolean("port", symbol == 'K');
            }
        }
        return data;
    }

    private CompoundTag link(ServerLevel level, boolean formed) {
        var data = new CompoundTag();
        var endpoint = StellarResonanceLinks.get(level.getServer()).endpoint(level, machine.getPos(), formed);
        if (endpoint.address() != null) {
            data.putString("dimension", endpoint.address().dimension().location().toString());
            data.putLong("pos", endpoint.address().pos().asLong());
        }
        if (endpoint.host() != null) {
            data.putLong("host", endpoint.host().getPos().asLong());
            data.putBoolean("hostFormed", endpoint.host().isFormed());
        }
        data.putString("state", endpoint.state());
        return data;
    }
}
