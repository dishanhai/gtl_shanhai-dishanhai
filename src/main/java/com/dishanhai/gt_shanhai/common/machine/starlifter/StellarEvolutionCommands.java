package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.ModList;

import java.util.UUID;
import java.util.Map;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
final class StellarEvolutionCommands {
    static final String TEXT = "gt_shanhai.star_lifter.evolution.";
    enum ProjectAction { START, PAUSE, RESUME, CANCEL }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var controller = Commands.argument("controller", BlockPosArgument.blockPos())
                        .then(Commands.literal("activate").executes(context -> run(context, "activate")))
                        .then(Commands.literal("status").executes(context -> run(context, "status")))
                        .then(Commands.literal("structure").executes(context -> run(context, "structure")))
                        .then(Commands.literal("promote").executes(context -> run(context, "promote")))
                        .then(Commands.literal("certification")
                                .then(Commands.literal("scan").then(certificationNode("certification_scan")))
                                .then(Commands.literal("status").then(certificationNode("certification_status"))))
                        .then(Commands.literal("automatic").executes(context -> run(context, "automatic")))
                        .then(Commands.literal("priority").then(Commands.argument("strategy", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        java.util.Arrays.stream(StellarStarPriority.values()).map(StellarStarPriority::id), builder))
                                .executes(context -> run(context, "priority"))))
                        .then(Commands.literal("recipe").then(Commands.argument("recipe", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggestResource(
                                        StellarEvolutionConfig.harvestRecipes().keySet(), builder))
                                .executes(context -> run(context, "recipe"))))
                        .then(Commands.literal("hold_output").then(Commands.argument("hold", com.mojang.brigadier.arguments.BoolArgumentType.bool())
                                .executes(context -> run(context, "hold_output"))))
                        .then(Commands.literal("parallel").then(Commands.argument("amount", LongArgumentType.longArg(0))
                                .executes(context -> run(context, "parallel"))))
                        .then(Commands.literal("research").then(Commands.argument("technology", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    var rules = StellarEvolutionConfig.current();
                                    return rules == null ? builder.buildFuture()
                                            : SharedSuggestionProvider.suggest(rules.technologies().keySet(), builder);
                                })
                                .executes(context -> run(context, "research"))
                                .then(Commands.argument("levels", IntegerArgumentType.integer(1))
                                        .executes(context -> run(context, "research_many")))))
                        .then(Commands.literal("upgrade").then(Commands.argument("part", BlockPosArgument.blockPos())
                                .executes(context -> run(context, "upgrade"))))
                        .then(Commands.literal("queue_reserve").then(Commands.argument("srp", StringArgumentType.word())
                                .executes(context -> run(context, "queue_reserve"))))
                        .then(Commands.literal("energy_budget").then(Commands.argument("eu", StringArgumentType.word())
                                .executes(context -> run(context, "energy_budget"))))
                        .then(Commands.literal("experiment")
                                .then(Commands.literal("start").then(Commands.argument("protocol", StringArgumentType.word())
                                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                java.util.Arrays.stream(StellarExperimentBook.Protocol.values())
                                                        .map(StellarExperimentBook.Protocol::getId), builder))
                                        .executes(context -> run(context, "experiment_start"))))
                                .then(Commands.literal("status").executes(context -> run(context, "experiment_status")))
                                .then(Commands.literal("pause").executes(context -> run(context, "experiment_pause")))
                                .then(Commands.literal("resume").executes(context -> run(context, "experiment_resume")))
                                .then(Commands.literal("cancel").executes(context -> run(context, "experiment_cancel"))))
                        .then(Commands.literal("project")
                                .then(Commands.literal("start").executes(context -> run(context, "project_start"))
                                        .then(Commands.literal("ae").executes(context -> run(context, "project_start_ae")))
                                        .then(Commands.argument("role", StringArgumentType.word())
                                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                                        java.util.Arrays.stream(StellarStructureTiers.Role.values()).map(
                                                                role -> role.name().toLowerCase(java.util.Locale.ROOT)), builder))
                                                .executes(context -> run(context, "project_start_role"))))
                                .then(Commands.literal("status").executes(context -> run(context, "project_status")))
                                .then(Commands.literal("pause").executes(context -> run(context, "project_pause")))
                                .then(Commands.literal("resume").executes(context -> run(context, "project_resume")))
                                .then(Commands.literal("cancel").executes(context -> run(context, "project_cancel"))))
                        .then(Commands.literal("upgrade_many").then(Commands.argument("tier", IntegerArgumentType.integer(2, 4))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 512))
                                        .executes(context -> run(context, "upgrade_many")))))
                        .then(Commands.literal("connect").then(Commands.argument("star", StringArgumentType.word())
                                .executes(context -> run(context, "connect"))))
                        .then(Commands.literal("disconnect").then(Commands.argument("star", StringArgumentType.word())
                                .executes(context -> run(context, "disconnect"))))
                        .then(Commands.literal("create_star").then(Commands.argument("slot", IntegerArgumentType.integer(1, 255))
                                .then(Commands.argument("reserve", LongArgumentType.longArg(1))
                                        .executes(context -> run(context, "create_star")))))
                        .then(Commands.literal("reconstruct").then(Commands.argument("star", StringArgumentType.word())
                                .then(Commands.argument("reserve", LongArgumentType.longArg(1))
                                        .executes(context -> run(context, "reconstruct")))))
                        .then(Commands.literal("discover").then(Commands.argument("slot", IntegerArgumentType.integer(1, 255))
                                .executes(context -> run(context, "discover"))));
        event.getDispatcher().register(Commands.literal("shanhai")
                .then(Commands.literal("stellar_evolution").then(controller)));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> certificationNode(String operation) {
        return Commands.argument("node", StringArgumentType.word()).suggests((context, builder) -> {
            var rules = StellarEvolutionConfig.current();
            return rules == null ? builder.buildFuture() : SharedSuggestionProvider.suggest(rules.engineering().getNodes().keySet(), builder);
        }).executes(context -> run(context, operation));
    }

    private static int run(CommandContext<CommandSourceStack> context, String operation)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var source = context.getSource();
        var player = source.getPlayerOrException();
        var level = player.serverLevel();
        var pos = BlockPosArgument.getBlockPos(context, "controller");
        if (player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > 64 || !level.hasChunkAt(pos)
                || !(MetaMachine.getMachine(level, pos) instanceof StarLifterControllerMachine machine)
                || !machine.canUseTerminal(player)) return failure(source, "unavailable");
        var rules = StellarEvolutionConfig.current();
        if (rules == null) return failure(source, "unavailable");
        if (!operation.equals("status") && !operation.equals("structure") && !operation.equals("project_status")
                && !operation.equals("experiment_status") && !operation.equals("certification_status")
                && !StellarEvolutionSavedData.canMutate()) {
            source.sendFailure(Component.translatable(StarLifterTerminal.TEXT + "action.replay_locked"));
            return 0;
        }
        var evolution = machine.evolution();
        var data = StellarEvolutionSavedData.get(level.getServer());
        if (!data.available()) {
            source.sendFailure(Component.translatable(StarLifterTerminal.TEXT + "action.ledger_unavailable"));
            return 0;
        }
        var site = evolution.site(level);
        if (operation.equals("activate")) {
            if (site != null || !machine.canActivateEvolution(player) || evolution.claim(level, player.getUUID()) == null) {
                return failure(source, "unavailable");
            }
            machine.getRecipeLogic().updateTickSubscription();
            return success(source, "activated");
        }
        if (site == null || !machine.canManageEvolution(player, site.owner)) return failure(source, "unavailable");
        var research = data.progress(site.owner);
        var structure = evolution.structure(level, site);
        int stage = research.operatingStage(rules, structure);
        switch (operation) {
            case "status" -> {
                var state = evolution.summary(level);
                return success(source, "status", stageName(state.getInt("stage")), stageName(state.getInt("operating")),
                        state.getInt("tier"), state.getString("research"), state.getString("remaining"),
                        state.getLong("parallel"), state.getLong("theoretical"), site.home);
            }
            case "structure" -> {
                for (var role : StellarStructureTiers.Role.values()) {
                    source.sendSuccess(() -> Component.translatable(TEXT + "role_distribution",
                            Component.translatable(TEXT + "role." + role.name().toLowerCase(java.util.Locale.ROOT)),
                            structure.count(role, 1), structure.count(role, 2), structure.count(role, 3),
                            structure.count(role, 4)), false);
                }
                return 1;
            }
            case "promote" -> {
                var spentBefore = research.ledger().spent();
                boolean treeCompleteBefore = StellarCulture.treeComplete(rules, research);
                boolean allScansBefore = StellarCulture.allScansPassed(site, rules);
                if (!evolution.promote(level, site, rules, research, research.revision())) return failure(source, "requirements");
                data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                evolution.recordPersonnelCertification(player, site, StellarEngineeringCertification.certificationId(research.stage()));
                StellarCulture.researchCommitted(player, pos, rules, research, spentBefore, treeCompleteBefore);
                StellarCulture.certificationCommitted(player, pos, site, rules,
                        StellarEngineeringCertification.certificationId(research.stage()), true, allScansBefore);
                StellarCulture.machine(player, pos, "stage_promoted", Map.of("stage", research.stage()));
                return success(source, "promoted", stageName(research.stage()));
            }
            case "certification_scan", "certification_status" -> {
                var id = StringArgumentType.getString(context, "node");
                if (operation.equals("certification_scan")) {
                    if (!evolution.requestCertification(level, site, rules, research, id, evolution.structureRevision(), player))
                        return failure(source, "requirements");
                    return success(source, "updated");
                }
                var states = evolution.certificationView(level, site, rules, research, id).getCompound("states");
                if (!states.contains(id)) return failure(source, "requirements");
                int status = states.getByte(id);
                var label = StellarEngineeringCertification.State.values()[status].name().toLowerCase(java.util.Locale.ROOT);
                source.sendSuccess(() -> Component.translatable(StarLifterTerminal.TEXT + "evolution.cert.command_status",
                        id, Component.translatable(StarLifterTerminal.TEXT + "evolution.cert.state." + label)), false);
                return status + 1;
            }
            case "research", "research_many" -> {
                var id = StringArgumentType.getString(context, "technology");
                int requested = operation.equals("research") ? 1 : IntegerArgumentType.getInteger(context, "levels");
                var spentBefore = research.ledger().spent();
                boolean treeCompleteBefore = StellarCulture.treeComplete(rules, research);
                int levels = research.research(rules, structure, id, requested, research.revision(), site.experiments);
                if (levels == 0) {
                    StellarCulture.researchFailed(player, StarLifterTerminalSync.researchRejection(
                            research, rules, structure, id, research.revision(), site.experiments));
                    return failure(source, "requirements");
                }
                data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                evolution.recordPersonnelResearch(player, site, research, id, spentBefore);
                StellarCulture.researchCommitted(player, pos, rules, research, spentBefore, treeCompleteBefore);
                return success(source, "researched", id, levels);
            }
            case "queue_reserve" -> {
                java.math.BigInteger reserve;
                try {
                    reserve = StellarEvolutionSavedData.parseAmount(StringArgumentType.getString(context, "srp"));
                } catch (IllegalArgumentException invalid) {
                    return failure(source, "requirements");
                }
                if (research.setQueueReserve(reserve, research.revision())) {
                    data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                }
                return success(source, "queue_reserve", reserve.toString());
            }
            case "energy_budget" -> {
                if (!changeBudget(site, research, rules, stage, StringArgumentType.getString(context, "eu"))) {
                    return failure(source, "requirements");
                }
                data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                return site.energyBudget.signum() == 0 ? success(source, "budget.off")
                        : success(source, "budget.amount", site.energyBudget.toString());
            }
            case "experiment_start", "experiment_pause", "experiment_resume", "experiment_cancel", "experiment_status" -> {
                if (operation.equals("experiment_status")) return experimentStatus(source, site.experiments);
                var action = switch (operation) {
                    case "experiment_start" -> StellarExperimentBook.Action.START;
                    case "experiment_pause" -> StellarExperimentBook.Action.PAUSE;
                    case "experiment_resume" -> StellarExperimentBook.Action.RESUME;
                    default -> StellarExperimentBook.Action.CANCEL;
                };
                String id = action == StellarExperimentBook.Action.START ? StringArgumentType.getString(context, "protocol") : "";
                if (!changeExperiment(site, research, rules, stage, evolution, level, action, id)) {
                    return failure(source, "requirements");
                }
                data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                return experimentStatus(source, site.experiments);
            }
            case "project_start", "project_start_ae", "project_start_role", "project_status", "project_pause", "project_resume", "project_cancel" -> {
                return project(context, operation, rules, level, data, site, research, structure, evolution);
            }
            case "automatic", "parallel" -> {
                site.requireFullBatch = operation.equals("parallel");
                site.userLimit = site.requireFullBatch ? LongArgumentType.getLong(context, "amount") : Long.MAX_VALUE;
                data.setDirty();
                return success(source, "updated");
            }
            case "hold_output" -> {
                site.holdOutput = com.mojang.brigadier.arguments.BoolArgumentType.getBool(context, "hold");
                data.setDirty();
                return success(source, "updated");
            }
            case "priority" -> {
                var priority = StellarStarPriority.parse(StringArgumentType.getString(context, "strategy"));
                if (priority == null) return failure(source, "requirements");
                site.priority = priority;
                data.setDirty();
                return success(source, "updated");
            }
            case "recipe" -> {
                var id = net.minecraft.commands.arguments.ResourceLocationArgument.getId(context, "recipe");
                if (!evolution.selectHarvest(level, site, stage, id)) return failure(source, "requirements");
                data.setDirty();
                return success(source, "updated");
            }
            case "upgrade" -> {
                var part = BlockPosArgument.getBlockPos(context, "part");
                if (stage < 0 || !upgrade(player, machine, site, research, stage, part)) return failure(source, "requirements");
                return success(source, "updated");
            }
            case "upgrade_many" -> {
                int tier = IntegerArgumentType.getInteger(context, "tier") - 1;
                int requested = IntegerArgumentType.getInteger(context, "count");
                if (stage < 0 || rules.stages().get(stage).tier() < tier
                        || research.level("fabrication_" + (tier + 1)) == 0) return failure(source, "requirements");
                var positions = new java.util.ArrayList<BlockPos>();
                StarLifterStructure.forEachFunctionalBlock(machine.getPos(), machine.getFrontFacing(), (part, role) -> {
                    if (!canUpgradeAt(player, part)) return;
                    var state = level.getBlockState(part);
                    if (role == StellarStructureTiers.Role.CONTROLLER && site.controllerTier == tier
                            || state.hasProperty(StellarTierBlock.TIER) && state.getValue(StellarTierBlock.TIER) == tier) {
                        positions.add(part);
                    }
                });
                int upgraded = upgradeParts(player, machine, site, research, stage, positions, requested, null,
                        new StellarUpgradeSupply(player, machine, false));
                if (upgraded == 0) return failure(source, "requirements");
                return success(source, "upgraded", upgraded);
            }
            case "connect", "discover" -> {
                if (stage < 0 || site.targets.size() >= StellarEvolutionRuntime.connectionLimit(research, rules, stage)
                        && !(site.targets.size() == 1 && site.targets.getFirst().equals(site.home))) {
                    return failure(source, "capacity");
                }
                UUID id;
                if (operation.equals("discover")) {
                    int slot = IntegerArgumentType.getInteger(context, "slot");
                    id = data.discover(site, slot, stage, level.getSeed(), rules);
                } else {
                    id = starArgument(context);
                }
                var star = data.star(id);
                if (site.targets.contains(id) || !site.permitsTarget(star) || star.requiredStage(rules) > stage) {
                    return failure(source, "unavailable");
                }
                if (site.targets.size() >= StellarEvolutionRuntime.connectionLimit(research, rules, stage)) site.targets.clear();
                site.targets.add(id);
                data.setDirty();
                if (operation.equals("discover")) {
                    StellarCulture.capture(player, pos, data.star(id), false);
                }
                return success(source, "connected", id);
            }
            case "disconnect" -> {
                var id = starArgument(context);
                if (!site.targets.remove(id)) return failure(source, "unavailable");
                if (site.targets.isEmpty()) site.targets.add(site.home);
                data.setDirty();
                return success(source, "updated");
            }
            case "create_star", "reconstruct" -> {
                if (stage != 14) return failure(source, "requirements");
                boolean creation = operation.equals("create_star");
                var plan = evolution.harvest(level);
                if (plan == null || research.level(creation ? "artificial_stars" : "stellar_reconstruction") == 0) {
                    return failure(source, "requirements");
                }
                var existing = creation ? null : starArgument(context);
                if (!creation && existing == null) return failure(source, "unavailable");
                int slot = creation ? IntegerArgumentType.getInteger(context, "slot") : 0;
                var units = java.math.BigInteger.valueOf(LongArgumentType.getLong(context, "reserve"));
                var id = data.createArtificial(site, slot, existing, units, rules, plan.settlement());
                if (id == null) return failure(source, "requirements");
                data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                StellarCulture.capture(player, pos, data.star(id), !creation);
                return success(source, "created", id);
            }
            default -> throw new IllegalArgumentException(operation);
        }
    }

    static boolean changeBudget(StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                StellarEvolutionRules rules, int stage, String value) {
        try {
            var budget = StellarEvolutionSavedData.parseAmount(value);
            if (budget.signum() != 0 && !StellarEvolutionRuntime.applies(rules, research, stage, StellarOperationalBudget.TECHNOLOGY)) {
                return false;
            }
            site.energyBudget = budget;
            return true;
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    static boolean changeExperiment(StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                    StellarEvolutionRules rules, int stage, StellarEvolutionRuntime runtime,
                                    net.minecraft.server.level.ServerLevel level, StellarExperimentBook.Action action, String id) {
        var book = site.experiments;
        return switch (action) {
            case START -> {
                var protocol = StellarExperimentBook.Protocol.fromId(id);
                yield protocol != null && StellarEvolutionRuntime.applies(rules, research, stage, protocol.getTechnology())
                        && stage >= StellarEvolutionConfig.harvestRecipes().getOrDefault(site.harvestRecipe, Integer.MAX_VALUE)
                        && runtime.harvest(level, site.harvestRecipe) != null && book.start(protocol, site.harvestRecipe.toString());
            }
            case PAUSE -> book.pause();
            case RESUME -> book.resume();
            case CANCEL -> book.cancel();
        };
    }

    private static int experimentStatus(CommandSourceStack source, StellarExperimentBook book) {
        var snapshot = book.snapshot();
        var active = snapshot.getCompound("run");
        if (!active.isEmpty()) showExperiment(source, active, active.getBoolean("paused") ? "paused" : "running");
        var completed = snapshot.getCompound("completed");
        for (var protocol : StellarExperimentBook.Protocol.values()) {
            if (completed.contains(protocol.getId())) showExperiment(source, completed.getCompound(protocol.getId()), "completed");
        }
        return active.isEmpty() && completed.isEmpty() ? success(source, "experiment.none") : 1;
    }

    private static void showExperiment(CommandSourceStack source, net.minecraft.nbt.CompoundTag report, String state) {
        var protocol = Component.translatable(TEXT + "experiment.protocol." + report.getString("protocol"));
        success(source, "experiment.status", protocol, Component.translatable(TEXT + "experiment." + state),
                report.getLong("batches"), report.getLong("workTicks"));
        success(source, "experiment.measurements", report.getLong("peakParallel"), report.getString("jobs"),
                report.getString("energy"), report.getString("items"), report.getString("fluids"),
                report.getString("srp"), report.getLong("bestStreak"));
    }

    private static int project(CommandContext<CommandSourceStack> context, String operation, StellarEvolutionRules rules,
                               net.minecraft.server.level.ServerLevel level, StellarEvolutionSavedData data,
                               StellarEvolutionSavedData.Site site, StellarEvolutionProgress research, StellarStructureTiers structure,
                               StellarEvolutionRuntime evolution) {
        var source = context.getSource();
        var project = site.modernization;
        if (operation.equals("project_status")) {
            if (project == null) return failure(source, "project.none");
            return success(source, "project.status", stageName(project.getTargetStage()),
                    Component.translatable(TEXT + "project." + project.getState().name().toLowerCase(java.util.Locale.ROOT)),
                    project.getSteps());
        }
        StellarStructureTiers.Role role = null;
        if (operation.equals("project_start_role")) {
            try {
                role = StellarStructureTiers.Role.valueOf(
                        StringArgumentType.getString(context, "role").toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException invalid) {
                return failure(source, "requirements");
            }
        }
        var action = switch (operation) {
            case "project_start", "project_start_ae", "project_start_role" -> ProjectAction.START;
            case "project_pause" -> ProjectAction.PAUSE;
            case "project_resume" -> ProjectAction.RESUME;
            case "project_cancel" -> ProjectAction.CANCEL;
            default -> throw new IllegalArgumentException(operation);
        };
        if (!changeProject(site, research, rules, structure, action, role, operation.equals("project_start_ae")))
            return failure(source, "requirements");
        data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
        evolution.updateModernization(level, site);
        if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) showProjectCare(player, action);
        return success(source, "updated");
    }

    static void showProjectCare(net.minecraft.server.level.ServerPlayer player, ProjectAction action) {
        var event = switch (action) {
            case PAUSE -> EngineeringRecognition.Event.PROJECT_PAUSED;
            case RESUME -> EngineeringRecognition.Event.PROJECT_RESUMED;
            default -> null;
        };
        if (event != null) player.sendSystemMessage(EngineeringRecognition.inline(event));
    }

    static boolean changeProject(StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                 StellarEvolutionRules rules, StellarStructureTiers structure,
                                 ProjectAction action, StellarStructureTiers.Role role) {
        return changeProject(site, research, rules, structure, action, role, false);
    }

    static boolean changeProject(StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                 StellarEvolutionRules rules, StellarStructureTiers structure,
                                 ProjectAction action, StellarStructureTiers.Role role, boolean useAe) {
        var project = site.modernization;
        switch (action) {
            case START -> {
                if (!structure.certifies(rules.stages().getFirst())) return false;
                if (project != null && project.getState() != StellarModernizationProject.State.COMPLETE
                        && project.getState() != StellarModernizationProject.State.EXPIRED
                        && project.matches(rules.stages())) return false;
                int target = Math.min(research.stage() + 1, rules.stages().size() - 1);
                var gate = rules.stages().get(target);
                project = new StellarModernizationProject(target, gate.tier(), gate.coverage(), role, 0,
                        StellarModernizationProject.State.ACTIVE, useAe);
                if (project.isComplete(structure, gate)) return false;
            }
            case PAUSE -> {
                if (project == null || project.getState() != StellarModernizationProject.State.ACTIVE) return false;
                project = project.withState(StellarModernizationProject.State.PAUSED);
            }
            case RESUME -> {
                if (project == null || project.getState() != StellarModernizationProject.State.PAUSED
                        || !project.matches(rules.stages())) return false;
                project = project.withState(StellarModernizationProject.State.ACTIVE);
            }
            case CANCEL -> {
                if (project == null) return false;
                project = null;
            }
        }
        site.modernization = project;
        return true;
    }

    private static UUID starArgument(CommandContext<CommandSourceStack> context) {
        try {
            return UUID.fromString(StringArgumentType.getString(context, "star"));
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    static net.minecraft.world.item.Item upgradeMaterial(int tier) {
        return switch (tier) {
            case 1 -> Items.NETHER_STAR;
            case 2 -> Items.NETHERITE_INGOT;
            case 3 -> Items.DRAGON_BREATH;
            default -> throw new IllegalArgumentException("Invalid stellar structural tier");
        };
    }

    static int[] upgradeStock(ServerPlayer player) {
        var stock = new int[StellarReserve.DEPTHS - 1];
        for (int i = 0; i < stock.length; i++) {
            var material = upgradeMaterial(i + 1);
            stock[i] = player.getInventory().items.stream().filter(stack -> stack.is(material))
                    .mapToInt(net.minecraft.world.item.ItemStack::getCount).sum();
        }
        return stock;
    }

    static boolean upgrade(ServerPlayer player, StarLifterControllerMachine machine,
                                   StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                   int stage, BlockPos part) {
        return upgradeParts(player, machine, site, research, stage, java.util.List.of(part), 1, null,
                new StellarUpgradeSupply(player, machine, false)) != 0;
    }

    static int upgradeParts(ServerPlayer player, StarLifterControllerMachine machine,
                                    StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                    int stage, java.util.List<BlockPos> parts, int requested,
                                    StellarModernizationProject project, StellarUpgradeSupply supply) {
        if (!StellarEvolutionSavedData.canMutate()) return 0;
        var level = player.serverLevel();
        var data = StellarEvolutionSavedData.get(level.getServer());
        int upgraded = 0;
        int ringParts = 0;
        int[] ringPartsByTier = new int[StellarReserve.DEPTHS + 1];
        try (var journal = new StellarPortJournal()) {
            for (var part : parts) {
                int tier = upgradePart(player, machine, site, research, stage, part, supply, journal);
                if (tier == 0) continue;
                if (!part.equals(machine.getPos())) {
                    ringPartsByTier[tier]++;
                    ringParts++;
                }
                if (++upgraded == requested) break;
            }
            if (upgraded != 0) {
                if (project != null) site.modernization = project.advance(upgraded);
                if (ringParts > 0) site.engineeringLog.event(level.getGameTime(), "material", Integer.toString(ringParts));
                data.commit(level, StellarEvolutionSavedData.Commit.UPGRADE, journal);
            }
        } catch (RuntimeException failure) {
            throw data.abort(level, StellarEvolutionSavedData.Commit.UPGRADE, failure);
        }
        for (int tier = 2; tier < ringPartsByTier.length; tier++) {
            int count = ringPartsByTier[tier];
            if (count > 0) machine.evolution().recordPersonnelRingUpgrade(player, site, project != null, tier, count);
        }
        if (ringParts > 0) StellarCulture.machine(player, machine.getPos(), "ring_upgraded", Map.of("upgraded", ringParts));
        return upgraded;
    }

    static boolean canUpgradeAt(ServerPlayer player, BlockPos part) {
        var level = player.serverLevel();
        return player.mayBuild() && level.hasChunkAt(part) && level.mayInteract(player, part)
                && (!ModList.get().isLoaded("ftbchunks") || FtbClaims.canEdit(player, part));
    }

    private static final class FtbClaims {
        private static boolean canEdit(ServerPlayer player, BlockPos pos) {
            var api = dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api();
            return api.isManagerLoaded() && !api.getManager().shouldPreventInteraction(player,
                    InteractionHand.MAIN_HAND, pos, dev.ftb.mods.ftbchunks.api.Protection.EDIT_BLOCK, null);
        }
    }

    private static int upgradePart(ServerPlayer player, StarLifterControllerMachine machine,
                                   StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                   int stage, BlockPos part, StellarUpgradeSupply supply, StellarPortJournal journal) {
        var level = player.serverLevel();
        if (!canUpgradeAt(player, part)) return 0;
        boolean controller = machine.getPos().equals(part);
        char symbol = StarLifterStructure.symbolAt(machine.getPos(), machine.getFrontFacing(), part);
        if (StarLifterStructure.role(symbol) == null) return 0;
        var state = level.getBlockState(part);
        if (!controller && (!state.hasProperty(StellarTierBlock.TIER) || !StarLifterStructure.matches(symbol, state))) return 0;
        int tier = controller ? site.controllerTier : state.getValue(StellarTierBlock.TIER);
        if (tier >= 4 || research.level("fabrication_" + (tier + 1)) == 0
                || StellarEvolutionConfig.current().stages().get(stage).tier() < tier) return 0;
        var debit = supply.debit(upgradeMaterial(tier), journal);
        if (debit == null) return 0;
        journal.watchUpgrade(level, debit.playerInventory() ? player : null, controller ? null : part, () -> {
            if (debit.playerInventory()) debit.refund().run();
            if (controller) {
                site.controllerTier = tier;
                machine.synchronizeMaterialTier(level);
            } else if (level.getBlockState(part) != state) {
                level.setBlock(part, state, 3);
            }
            machine.evolution().structureChanged();
        });
        if (!controller && !level.setBlock(part, state.setValue(StellarTierBlock.TIER, tier + 1), 3)) {
            if (!debit.playerInventory()) debit.refund().run();
            journal.undoLastUpgrade();
            return 0;
        }
        if (controller) {
            site.controllerTier = tier + 1;
            machine.synchronizeMaterialTier(level);
        }
        machine.evolution().structureChanged();
        return tier + 1;
    }

    static String stageName(int stage) { return stage == 14 ? "Ω" : stage < 0 ? "—" : "T" + stage; }

    private static int failure(CommandSourceStack source, String key) {
        source.sendFailure(Component.translatable(TEXT + key));
        return 0;
    }

    private static int success(CommandSourceStack source, String key, Object... args) {
        source.sendSuccess(() -> Component.translatable(TEXT + key, args), false);
        return 1;
    }
}
