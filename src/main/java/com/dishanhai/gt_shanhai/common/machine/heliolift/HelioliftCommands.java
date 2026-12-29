package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.item.terminal.ShanhaiStructureBuildHeightValidator;
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Result;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTerminalConstruction.Debit;
import com.dishanhai.gt_shanhai.common.time.ShanhaiWorldClock;
import com.dishanhai.gt_shanhai.common.time.replay.ShanhaiReplayGate;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.rcon.RconConsoleSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Result.*;

/** Operator commands and paid terminal builds share the same non-persistent placement checks. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HelioliftCommands {
    private static final String KEY = "gt_shanhai.heliolift.command.";
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final Map<ServerLevel, HelioliftCommands> ACTIVE = new IdentityHashMap<>();
    // A placement listener can cancel the job before harvesting and replacing a panel.
    private static final Map<ServerLevel, Debit> WRITING = new IdentityHashMap<>();
    private final CommandSourceStack source;
    private final ServerLevel level;
    private final HelioliftConstruction plan;
    private final HelioliftTerminalConstruction terminal;

    private HelioliftCommands(CommandSourceStack source, HelioliftConstruction plan, HelioliftTerminalConstruction terminal) {
        this.source = source;
        this.level = source.getLevel();
        this.plan = plan;
        this.terminal = terminal;
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var command = Commands.literal("heliolift").requires(source -> source.hasPermission(2));
        for (String action : List.of("check", "build")) {
            var branch = Commands.literal(action);
            for (var tier : HelioliftLayout.Tier.values()) {
                branch.then(Commands.literal(id(tier)).then(Commands.argument("center", BlockPosArgument.blockPos())
                        .executes(ctx -> start(ctx.getSource(), action, tier, BlockPosArgument.getBlockPos(ctx, "center")))));
            }
            for (String variant : List.of("unified", "expanded")) {
                branch.then(Commands.literal(variant).then(Commands.argument("center", BlockPosArgument.blockPos())
                        .executes(ctx -> {
                            var source = ctx.getSource();
                            var center = BlockPosArgument.getBlockPos(ctx, "center");
                            if (!authorized(source)) return failed(source, DENIED, center, 0);
                            return start(source, action, variant.equals("unified") ? HelioliftLayout.unified()
                                    : HelioliftLayout.expanded(), center, null);
                        })));
            }
            command.then(branch);
        }
        command.then(Commands.literal("status").executes(ctx -> status(ctx.getSource(), false)));
        command.then(Commands.literal("cancel").executes(ctx -> status(ctx.getSource(), true)));
        event.getDispatcher().register(command);
    }

    private static String id(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    private static int failed(CommandSourceStack source, Result reason, BlockPos pos, int placed) {
        source.sendFailure(text("failed", text("reason." + id(reason)), pos.toShortString(), placed));
        return 0;
    }

    private static boolean authorized(CommandSourceStack source) {
        if (!source.hasPermission(2)) return false;
        // /execute as must not turn a player or a command block into a console placement.
        if (source.source instanceof ServerPlayer player) {
            return source.getEntity() == player && player.serverLevel() == source.getLevel()
                    && player.isAlive() && player.connection != null && player.connection.isAcceptingMessages()
                    && source.getServer().getPlayerList().getPlayer(player.getUUID()) == player
                    && player.hasPermissions(2) && player.mayBuild();
        }
        return source.getEntity() == null
                && (source.source == source.getServer() || source.source instanceof RconConsoleSource);
    }

    private static boolean inside(ServerLevel level, BlockPos pos) {
        var border = level.getWorldBorder();
        return level.isInWorldBounds(pos)
                && pos.getX() >= border.getMinX() && pos.getX() + 1 <= border.getMaxX()
                && pos.getZ() >= border.getMinZ() && pos.getZ() + 1 <= border.getMaxZ();
    }

    private static int start(CommandSourceStack source, String action, HelioliftLayout.Tier tier, BlockPos center) {
        if (!authorized(source)) return failed(source, DENIED, center, 0);
        return start(source, action, HelioliftLayout.of(tier), center, null);
    }

    public static boolean buildFromTerminal(ServerPlayer player, HelioliftControllerMachine machine, ItemStack tool) {
        return buildFromTerminal(player, machine, tool, installed -> true);
    }

    /** A true return queues the job. The server asks once after the site scan, before any placement. */
    public static boolean buildFromTerminal(ServerPlayer player, HelioliftControllerMachine machine, ItemStack tool,
                                            Predicate<BitSet> afterScan) {
        var terminal = new HelioliftTerminalConstruction(player, machine, tool, afterScan);
        if (!terminal.allowed()) {
            player.sendSystemMessage(text("reason.denied"));
            return false;
        }
        var layout = machine.constructionLayout();
        return start(player.createCommandSourceStack(), "build", layout,
                machine.getPos().subtract(layout.controller()), terminal) == 1;
    }

    private static int start(CommandSourceStack source, String action, HelioliftLayout layout, BlockPos center,
                             HelioliftTerminalConstruction terminal) {
        var tier = layout.tier();
        var level = source.getLevel();
        if (ACTIVE.containsKey(level)) {
            source.sendFailure(terminal == null ? text("busy")
                    : Component.translatable("gt_shanhai.heliolift.terminal.busy"));
            return 0;
        }
        int low = tier.minCenterY(level.getMinBuildHeight());
        int high = tier.maxCenterY(terminal == null ? level.getMaxBuildHeight()
                : ShanhaiStructureBuildHeightValidator.effectiveMaxBuildHeight(level.getMaxBuildHeight()));
        if (low > high) {
            source.sendFailure(text("too_tall", id(tier), tier.height()));
            return 0;
        }
        if (center.getY() < low || center.getY() > high) {
            source.sendFailure(text("height", id(tier), low, high));
            return 0;
        }
        if (!inside(level, center)) return failed(source, BOUNDS, center, 0);
        if (ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode())) return failed(source, FROZEN, center, 0);
        HelioliftConstruction plan;
        try {
            plan = new HelioliftConstruction(layout, center, action.equals("build"));
        } catch (RuntimeException e) {
            GTDishanhaiMod.LOGGER.warn("Failed to load Heliolift layout {}", tier, e);
            return failed(source, ERROR, center, 0);
        }
        ACTIVE.put(level, new HelioliftCommands(source, plan, terminal));
        source.sendSuccess(() -> terminal == null ? text("start", action, id(tier), center.toShortString(), plan.blocks())
                : Component.translatable("gt_shanhai.heliolift.terminal.start",
                        Component.translatable(layout.universal() ? "block.gt_shanhai.heliolift_controller"
                                : "gt_shanhai.heliolift.ui.tier." + id(tier))), false);
        return 1;
    }

    private static int status(CommandSourceStack source, boolean cancel) {
        if (!authorized(source)) return failed(source, DENIED, BlockPos.containing(source.getPosition()), 0);
        var job = ACTIVE.get(source.getLevel());
        if (job == null) {
            source.sendFailure(text("idle"));
            return 0;
        }
        var plan = job.plan;
        if (cancel) {
            ACTIVE.remove(job.level);
            var receipt = text("cancelled", plan.placed());
            source.sendSuccess(() -> receipt, false);
            if (source.source != job.source.source) job.source.sendFailure(receipt);
        } else {
            source.sendSuccess(() -> text("status", id(plan.layout.tier()), plan.center.toShortString(),
                    text("phase." + id(plan.phase())), plan.progress(), plan.total(), plan.placed()), false);
        }
        return 1;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()) return;
        var jobs = List.copyOf(ACTIVE.values());
        for (var job : jobs) {
            if (job.level.getServer() != event.getServer() || ACTIVE.get(job.level) != job) continue;
            try {
                job.advance(jobs.size());
            } catch (RuntimeException e) {
                GTDishanhaiMod.LOGGER.warn("Heliolift stopped at {}", job.plan.position(), e);
                job.abort(ERROR);
            }
        }
    }

    private boolean authorized() {
        return terminal == null ? authorized(source) : terminal.allowed() && validController(loaded(plan.controller));
    }

    private boolean ready() {
        if (ACTIVE.get(level) != this) return false;
        if (plan.failure() != null) {
            abort(plan.failure());
            return false;
        }
        if (!authorized()) {
            abort(DENIED);
            return false;
        }
        if (ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode())) {
            abort(FROZEN);
            return false;
        }
        return true;
    }

    private void advance(int jobs) {
        if (!ready()) return;
        boolean scanning = plan.phase() == HelioliftConstruction.Phase.SCAN;
        long start = System.nanoTime(), budget = 4_000_000L / jobs;
        plan.batch(this::visit, jobs, () -> System.nanoTime() - start >= budget || ACTIVE.get(level) != this);
        if (plan.failure() != null) {
            abort(plan.failure());
        } else if (terminal != null && scanning && plan.phase() == HelioliftConstruction.Phase.PLACE) {
            if (ready() && !terminal.afterScan(plan)) ACTIVE.remove(level, this);
        } else if (plan.complete() && ACTIVE.remove(level, this)) {
            String tier = id(plan.layout.tier()), center = plan.center.toShortString();
            int total = plan.blocks();
            source.sendSuccess(() -> plan.build ? text("done", tier, center, plan.placed(), total)
                    : text("checked", tier, center, plan.existing(), total - plan.existing()), false);
        }
    }

    private void abort(Result reason) {
        if (ACTIVE.remove(level, this)) {
            Result failure = plan.failure() == null ? reason : plan.failure();
            if (terminal == null) failed(source, failure, plan.position(), plan.placed());
            else terminal.stopped(text("reason." + id(failure)), plan);
        }
    }

    static void changed(ServerLevel level, BlockPos pos) {
        var debit = WRITING.get(level);
        if (debit != null) debit.changed(pos);
        var job = ACTIVE.get(level);
        if (job != null) job.plan.changed(pos);
    }

    @SubscribeEvent
    public static void unloadChunk(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var job = ACTIVE.get(level);
            if (job != null) job.plan.unloaded(event.getChunk().getPos().toLong());
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var job = ACTIVE.get(level);
            if (job != null) job.abort(UNLOADED);
        }
    }

    @SubscribeEvent
    public static void stopping(ServerStoppingEvent event) {
        ACTIVE.keySet().removeIf(level -> level.getServer() == event.getServer());
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        stopPlayer(event);
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        stopPlayer(event);
    }

    private static void stopPlayer(PlayerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || ACTIVE.isEmpty()) return;
        for (var job : List.copyOf(ACTIVE.values())) {
            if (job.source.getPlayer() == player) job.abort(DENIED);
        }
    }

    private LevelChunk loaded(BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    private static boolean isAir(BlockState state) {
        return state.is(Blocks.AIR) || state.is(Blocks.CAVE_AIR) || state.is(Blocks.VOID_AIR);
    }

    static Result clearance(int index, BlockState state, boolean vacant) {
        if (vacant && isAir(state)) return PRESENT;
        if (index == HelioliftConstruction.BAY_PATH) return OCCUPIED;
        return index == HelioliftConstruction.WALKWAY_PATH ? WALKWAY : PATH;
    }

    private Result visit(BlockPos pos, int index, boolean write) {
        if (!inside(level, pos)) return BOUNDS;
        LevelChunk chunk = loaded(pos);
        if (chunk == null) return UNLOADED;
        BlockState current = chunk.getBlockState(pos);
        boolean vacant = chunk.getBlockEntities().get(pos) == null && chunk.getBlockEntityNbt(pos) == null
                && current.getFluidState().isEmpty();
        if (index < 0) return clearance(index, current, vacant);
        boolean air = isAir(current);
        boolean controller = index == plan.layout.buildSize();
        BlockState expected = controller
                ? (plan.layout.universal() ? HelioliftControllerMachine.universal()
                        : HelioliftControllerMachine.definition(plan.layout.tier())).getBlock().defaultBlockState()
                : HelioliftBlocks.state(plan.layout, index);
        if (controller && current.is(expected.getBlock())) return validController(chunk) ? PRESENT : OCCUPIED;
        if (controller && terminal != null) return CHANGED;
        if (plan.layout.hatch(index) && HelioliftHatches.accepts(current, plan.layout.universal())) {
            var entity = chunk.getBlockEntities().get(pos);
            return entity instanceof IMachineBlockEntity && !entity.isRemoved() && entity.getLevel() == level
                    && entity.getBlockState() == current && chunk.getBlockEntityNbt(pos) == null ? PRESENT : OCCUPIED;
        }
        boolean anchor = index == plan.layout.anchorIndex();
        if (current == expected && !anchor) return vacant ? PRESENT : OCCUPIED;
        boolean restore = anchor && current == expected;
        if (restore && validAnchor(chunk, pos, expected)) return PRESENT;
        // A pasted Blueprint has an ordinary flare at the pole. Only this exact state can be promoted.
        boolean promote = anchor && current == expected.getBlock().defaultBlockState();
        if (!vacant || !air && !promote && !restore) return OCCUPIED;
        if (!mayEdit(pos, expected)) return DENIED;
        if (!level.isUnobstructed(expected, pos, CollisionContext.empty())) return OCCUPIED;
        if (restore || promote) {
            // A pasted lens is already paid. Only the final check may upgrade it in place.
            if (plan.phase() == HelioliftConstruction.Phase.SCAN) return PENDING_ANCHOR;
            if (restore ? !plan.mayRestoreAnchor() : !plan.mayPromoteAnchor()) return CHANGED;
        } else if (!write) return AVAILABLE;
        if (terminal != null && air) {
            return terminal.place(expected, debit -> place(chunk, pos, current, expected, index, debit));
        }
        return place(chunk, pos, current, expected, index, null);
    }

    private boolean mayEdit(BlockPos pos, BlockState expected) {
        var player = source.getPlayer();
        return player == null || MachineEditAccess.allowed(player, pos)
                && player.mayUseItemAt(pos, Direction.UP, new ItemStack(expected.getBlock()));
    }

    private boolean validController(LevelChunk chunk) {
        var host = HelioliftControllerMachine.loaded(chunk, plan.controller, plan.layout);
        return host != null && host.unified() == plan.layout.universal();
    }

    private static boolean validAnchor(LevelChunk chunk, BlockPos pos, BlockState expected) {
        return chunk.getBlockEntities().get(pos) instanceof HelioliftAnchorEntity anchor
                && anchor.getType() == HelioliftBlocks.ANCHOR.get() && !anchor.isRemoved()
                && anchor.getBlockPos().equals(pos) && anchor.getLevel() == chunk.getLevel()
                && anchor.getBlockState() == expected && chunk.getBlockEntityNbt(pos) == null;
    }

    private Result place(LevelChunk chunk, BlockPos pos, BlockState before, BlockState expected, int index,
                         Debit debit) {
        boolean anchor = index == plan.layout.anchorIndex();
        boolean controller = index == plan.layout.buildSize();
        if (level.captureBlockSnapshots || level.restoringBlockSnapshots || ACTIVE.get(level) != this
                || plan.failure() != null || !authorized()) return DENIED;
        if (ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode())) return FROZEN;
        if (debit != null) {
            if (!inside(level, pos) || !mayEdit(pos, expected)) return DENIED;
            if (!level.isUnobstructed(expected, pos, CollisionContext.empty())) return OCCUPIED;
        }
        if (loaded(pos) != chunk || chunk.getBlockState(pos) != before
                || chunk.getBlockEntities().containsKey(pos) || chunk.getBlockEntityNbt(pos) != null) return CHANGED;
        if (before == expected) {
            // A snapshot would itself create the missing entity via Level.getBlockEntity(IMMEDIATE).
            // This repair changes no blocks and must not count as a new placement.
            if (!anchor || !plan.mayRestoreAnchor()) return CHANGED;
            var restored = HelioliftBlocks.ANCHOR.create(pos, expected);
            if (restored == null) return ERROR;
            chunk.addAndRegisterBlockEntity(restored);
            if (chunk.getBlockEntities().get(pos) != restored || !validAnchor(chunk, pos, expected)) return CHANGED;
            level.blockEntityChanged(pos);
            level.sendBlockUpdated(pos, before, expected, Block.UPDATE_CLIENTS);
            return PRESENT;
        }
        var snapshot = BlockSnapshot.create(level.dimension(), level, pos, FLAGS);
        BlockEntity created = null;
        boolean installed = false, accepted = false;
        try {
            if (debit != null) {
                if (WRITING.putIfAbsent(level, debit) != null) return DENIED;
                debit.beginWrite(pos);
            }
            if (!level.setBlock(pos, expected, FLAGS)) return CHANGED;
            created = chunk.getBlockEntities().get(pos);
            installed = true;
            if (ForgeEventFactory.onBlockPlace(source.getPlayer(), snapshot, Direction.UP)) return DENIED;
            if (!authorized() || !inside(level, pos) || !mayEdit(pos, expected)) return DENIED;
            if (ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode())) return FROZEN;
            if (plan.failure() != null || ACTIVE.get(level) != this || debit != null && !debit.ownsPlacement()
                    || loaded(pos) != chunk || chunk.getBlockState(pos) != expected
                    || chunk.getBlockEntities().get(pos) != created || chunk.getBlockEntityNbt(pos) != null) return CHANGED;
            if (anchor && !validAnchor(chunk, pos, expected)) return CHANGED;
            if (controller && !validController(chunk)) return CHANGED;
            if (!anchor && !controller && created != null) return CHANGED;
            // The GT block does not receive HelioliftPart.onRemove if a placement listener removes it.
            if (anchor) {
                if (!validController(loaded(plan.controller))) {
                    plan.changed(plan.controller);
                    return CHANGED;
                }
                var clearance = plan.recheckClearance(this::visit);
                if (clearance != PRESENT) return clearance;
            }
            accepted = true;
            return PLACED;
        } finally {
            if (debit != null) WRITING.remove(level, debit);
            // Roll back only this just-vetoed placement. Never clear an earlier batch or a listener's edit.
            if (installed && !accepted && (debit == null || debit.ownsPlacement())
                    && loaded(pos) == chunk && chunk.getBlockState(pos) == expected
                    && chunk.getBlockEntities().get(pos) == created && chunk.getBlockEntityNbt(pos) == null
                    && (created == null || anchor && created instanceof HelioliftAnchorEntity
                        || controller && created instanceof IMachineBlockEntity holder
                            && holder.getMetaMachine() instanceof HelioliftControllerMachine)) {
                boolean restored = level.setBlock(pos, before, FLAGS);
                if (debit != null && restored && loaded(pos) == chunk && chunk.getBlockState(pos) == before
                        && !chunk.getBlockEntities().containsKey(pos) && chunk.getBlockEntityNbt(pos) == null) {
                    debit.rolledBack();
                }
            }
        }
    }
}
