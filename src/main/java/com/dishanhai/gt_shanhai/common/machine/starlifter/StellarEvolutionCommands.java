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
import net.minecraft.world.item.Items;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.UUID;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
final class StellarEvolutionCommands {
    static final String TEXT = "gt_shanhai.star_lifter.evolution.";

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var controller = Commands.argument("controller", BlockPosArgument.blockPos())
                        .then(Commands.literal("activate").executes(context -> run(context, "activate")))
                        .then(Commands.literal("status").executes(context -> run(context, "status")))
                        .then(Commands.literal("structure").executes(context -> run(context, "structure")))
                        .then(Commands.literal("promote").executes(context -> run(context, "promote")))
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
        if (!operation.equals("status") && !operation.equals("structure") && !StellarEvolutionSavedData.canMutate()) {
            source.sendFailure(Component.translatable(StarLifterTerminal.TEXT + "action.replay_locked"));
            return 0;
        }
        var evolution = machine.evolution();
        var data = StellarEvolutionSavedData.get(level.getServer());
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
                if (!research.promote(rules, structure, research.revision())) return failure(source, "requirements");
                data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                return success(source, "promoted", stageName(research.stage()));
            }
            case "research", "research_many" -> {
                var id = StringArgumentType.getString(context, "technology");
                int requested = operation.equals("research") ? 1 : IntegerArgumentType.getInteger(context, "levels");
                int levels = research.research(rules, structure, id, requested, research.revision());
                if (levels == 0) return failure(source, "requirements");
                data.commit(level, StellarEvolutionSavedData.Commit.RESEARCH);
                return success(source, "researched", id, levels);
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
                    if (!level.hasChunkAt(part)) return;
                    var state = level.getBlockState(part);
                    if (role == StellarStructureTiers.Role.CONTROLLER && site.controllerTier == tier
                            || state.hasProperty(StellarTierBlock.TIER) && state.getValue(StellarTierBlock.TIER) == tier) {
                        positions.add(part);
                    }
                });
                int upgraded = upgradeParts(player, machine, site, research, stage, positions, requested);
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
                if (site.targets.contains(id) || !data.canConnect(id, site.owner, stage, rules)) return failure(source, "unavailable");
                if (site.targets.size() >= StellarEvolutionRuntime.connectionLimit(research, rules, stage)) site.targets.clear();
                site.targets.add(id);
                data.setDirty();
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
                return success(source, "created", id);
            }
            default -> throw new IllegalArgumentException(operation);
        }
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

    static boolean upgrade(ServerPlayer player, StarLifterControllerMachine machine,
                                   StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                   int stage, BlockPos part) {
        return upgradeParts(player, machine, site, research, stage, java.util.List.of(part), 1) != 0;
    }

    private static int upgradeParts(ServerPlayer player, StarLifterControllerMachine machine,
                                    StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                    int stage, java.util.List<BlockPos> parts, int requested) {
        if (!StellarEvolutionSavedData.canMutate()) return 0;
        var level = player.serverLevel();
        var data = StellarEvolutionSavedData.get(level.getServer());
        try (var journal = new StellarPortJournal()) {
            int upgraded = 0;
            for (var part : parts) {
                if (upgradePart(player, machine, site, research, stage, part, journal) && ++upgraded == requested) break;
            }
            if (upgraded != 0) data.commit(level, StellarEvolutionSavedData.Commit.UPGRADE, journal);
            return upgraded;
        } catch (RuntimeException failure) {
            throw data.abort(level, StellarEvolutionSavedData.Commit.UPGRADE, failure);
        }
    }

    private static boolean upgradePart(ServerPlayer player, StarLifterControllerMachine machine,
                                       StellarEvolutionSavedData.Site site, StellarEvolutionProgress research,
                                       int stage, BlockPos part, StellarPortJournal journal) {
        var level = player.serverLevel();
        if (!level.hasChunkAt(part) || !level.mayInteract(player, part)) return false;
        boolean controller = machine.getPos().equals(part);
        char symbol = StarLifterStructure.symbolAt(machine.getPos(), machine.getFrontFacing(), part);
        if (StarLifterStructure.role(symbol) == null) return false;
        var state = level.getBlockState(part);
        if (!controller && (!state.hasProperty(StellarTierBlock.TIER) || !StarLifterStructure.matches(symbol, state))) return false;
        int tier = controller ? site.controllerTier : state.getValue(StellarTierBlock.TIER);
        if (tier >= 4 || research.level("fabrication_" + (tier + 1)) == 0
                || StellarEvolutionConfig.current().stages().get(stage).tier() < tier) return false;
        var material = upgradeMaterial(tier);
        var inventory = player.getInventory();
        for (var stack : inventory.items) {
            if (!stack.is(material)) continue;
            if (!controller && !level.setBlock(part, state.setValue(StellarTierBlock.TIER, tier + 1), 3)) return false;
            int count = stack.getCount();
            journal.watchUpgrade(player, controller ? null : part, () -> {
                stack.setCount(count);
                inventory.setChanged();
                if (controller) {
                    site.controllerTier = tier;
                    machine.synchronizeMaterialTier(level);
                } else {
                    level.setBlock(part, state, 3);
                }
                machine.evolution().structureChanged();
            });
            if (controller) {
                site.controllerTier = tier + 1;
                machine.synchronizeMaterialTier(level);
            }
            stack.shrink(1);
            inventory.setChanged();
            machine.evolution().structureChanged();
            return true;
        }
        return false;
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
