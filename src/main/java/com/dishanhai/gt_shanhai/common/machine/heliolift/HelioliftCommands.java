package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Result;
import com.dishanhai.gt_shanhai.common.time.ShanhaiWorldClock;
import com.dishanhai.gt_shanhai.common.time.replay.ShanhaiReplayGate;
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

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftConstruction.Result.*;

/** Operator-only placement of the decorative structure. Jobs are server-thread local, never persisted. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HelioliftCommands {
    private static final String KEY = "gt_shanhai.heliolift.command.";
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final Map<ServerLevel, HelioliftCommands> ACTIVE = new IdentityHashMap<>();
    private final CommandSourceStack source;
    private final ServerLevel level;
    private final HelioliftConstruction plan;

    private HelioliftCommands(CommandSourceStack source, HelioliftConstruction plan) {
        this.source = source;
        this.level = source.getLevel();
        this.plan = plan;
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
        var level = source.getLevel();
        if (!authorized(source)) return failed(source, DENIED, center, 0);
        if (ACTIVE.containsKey(level)) {
            source.sendFailure(text("busy"));
            return 0;
        }
        int low = tier.minCenterY(level.getMinBuildHeight());
        int high = tier.maxCenterY(level.getMaxBuildHeight());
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
            plan = new HelioliftConstruction(HelioliftLayout.of(tier), center, action.equals("build"));
        } catch (RuntimeException e) {
            GTDishanhaiMod.LOGGER.warn("Failed to load Heliolift layout {}", tier, e);
            return failed(source, ERROR, center, 0);
        }
        ACTIVE.put(level, new HelioliftCommands(source, plan));
        source.sendSuccess(() -> text("start", action, id(tier), center.toShortString(), plan.layout.size()), false);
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

    private void advance(int jobs) {
        if (plan.failure() != null) {
            abort(plan.failure());
            return;
        }
        if (!authorized(source)) {
            abort(DENIED);
            return;
        }
        if (ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode())) {
            abort(FROZEN);
            return;
        }
        long start = System.nanoTime(), budget = 4_000_000L / jobs;
        plan.batch(this::visit, jobs, () -> System.nanoTime() - start >= budget || ACTIVE.get(level) != this);
        if (plan.failure() != null) {
            abort(plan.failure());
        } else if (plan.complete() && ACTIVE.remove(level, this)) {
            String tier = id(plan.layout.tier()), center = plan.center.toShortString();
            int total = plan.layout.size();
            source.sendSuccess(() -> plan.build ? text("done", tier, center, plan.placed(), total)
                    : text("checked", tier, center, plan.existing(), total - plan.existing()), false);
        }
    }

    private void abort(Result reason) {
        if (ACTIVE.remove(level, this)) {
            failed(source, plan.failure() == null ? reason : plan.failure(), plan.position(), plan.placed());
        }
    }

    static void changed(ServerLevel level, BlockPos pos) {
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

    private Result visit(BlockPos pos, int index, boolean write) {
        if (!inside(level, pos)) return BOUNDS;
        LevelChunk chunk = loaded(pos);
        if (chunk == null) return UNLOADED;
        BlockState current = chunk.getBlockState(pos);
        boolean air = current.is(Blocks.AIR) || current.is(Blocks.CAVE_AIR) || current.is(Blocks.VOID_AIR);
        boolean vacant = chunk.getBlockEntities().get(pos) == null && chunk.getBlockEntityNbt(pos) == null
                && current.getFluidState().isEmpty();
        if (index == HelioliftConstruction.BEAM_PATH) return air && vacant ? PRESENT : PATH;
        BlockState expected = HelioliftBlocks.state(plan.layout, index);
        boolean anchor = index == plan.layout.anchorIndex();
        if (current == expected && !anchor) return vacant ? PRESENT : OCCUPIED;
        boolean restore = anchor && current == expected;
        if (restore && validAnchor(chunk, pos, expected)) return PRESENT;
        // A pasted Blueprint has an ordinary flare at the pole. Only this exact state can be promoted.
        boolean promote = anchor && current == expected.getBlock().defaultBlockState();
        if (!vacant || !air && !promote && !restore) return OCCUPIED;
        var player = source.getPlayer();
        if (player != null && (!MachineEditAccess.allowed(player, pos)
                || !player.mayUseItemAt(pos, Direction.UP, new ItemStack(expected.getBlock())))) return DENIED;
        if (!level.isUnobstructed(expected, pos, CollisionContext.empty())) return OCCUPIED;
        if (restore ? !plan.mayRestoreAnchor() : !write) return AVAILABLE;
        return place(chunk, pos, current, expected, anchor);
    }

    private static boolean validAnchor(LevelChunk chunk, BlockPos pos, BlockState expected) {
        return chunk.getBlockEntities().get(pos) instanceof HelioliftAnchorEntity anchor
                && anchor.getType() == HelioliftBlocks.ANCHOR.get() && !anchor.isRemoved()
                && anchor.getBlockPos().equals(pos) && anchor.getLevel() == chunk.getLevel()
                && anchor.getBlockState() == expected && chunk.getBlockEntityNbt(pos) == null;
    }

    private Result place(LevelChunk chunk, BlockPos pos, BlockState before, BlockState expected, boolean anchor) {
        if (level.captureBlockSnapshots || level.restoringBlockSnapshots || ACTIVE.get(level) != this
                || plan.failure() != null || !authorized(source)) return DENIED;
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
        if (!level.setBlock(pos, expected, FLAGS)) return CHANGED;
        var created = chunk.getBlockEntities().get(pos);
        boolean accepted = false;
        try {
            if (ForgeEventFactory.onBlockPlace(source.getPlayer(), snapshot, Direction.UP)) return DENIED;
            if (plan.failure() != null || ACTIVE.get(level) != this || loaded(pos) != chunk || chunk.getBlockState(pos) != expected
                    || chunk.getBlockEntities().get(pos) != created || chunk.getBlockEntityNbt(pos) != null
                    || (anchor ? !validAnchor(chunk, pos, expected) : created != null)) return CHANGED;
            accepted = true;
            return PLACED;
        } finally {
            // Roll back only this just-vetoed placement. Never clear an earlier batch or a listener's edit.
            if (!accepted && loaded(pos) == chunk && chunk.getBlockState(pos) == expected
                    && chunk.getBlockEntities().get(pos) == created && chunk.getBlockEntityNbt(pos) == null
                    && (created == null || anchor && created instanceof HelioliftAnchorEntity)) {
                level.setBlock(pos, before, FLAGS);
            }
        }
    }
}
