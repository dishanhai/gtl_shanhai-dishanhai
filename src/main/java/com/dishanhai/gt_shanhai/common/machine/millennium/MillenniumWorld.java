package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.time.ShanhaiWorldClock;
import com.dishanhai.gt_shanhai.common.time.replay.ShanhaiReplayGate;
import com.dishanhai.gt_shanhai.network.MillenniumSyncPacket;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import com.dishanhai.gt_shanhai.network.StellarLoadPacket;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import it.unimi.dsi.fastutil.longs.LongConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;

/** The controller persists the clock. Only currently validated, running sites belong here. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class MillenniumWorld {
    // Separate level instances also keep the two logical sides of an integrated server apart.
    private static final Map<Level, List<Installation>> ACTIVE = new ConcurrentHashMap<>();

    private MillenniumWorld() {}

    public static final class Installation {
        private static final int HEIGHT = 2 * (MillenniumGeometry.SWEEP_RADIUS + 2);
        private static final int WIDTH = 2 * (Mth.ceil(MillenniumRing.RADIUS) + 1);
        private final BlockPos controller;
        private final Direction front;
        private final long startTick;
        private final Vec3 center;
        private final float heading;
        private final AABB bounds;
        private final MillenniumWork work;
        private final int pulseStyle;
        final VoxelShape platform;

        public Installation(BlockPos controller, Direction front, long startTick) {
            this(controller, front, startTick, MillenniumWork.idle(5, "off"));
        }

        public Installation(BlockPos controller, Direction front, long startTick, MillenniumWork work) {
            this(controller, front, startTick, work, 0);
        }

        public Installation(BlockPos controller, Direction front, long startTick, MillenniumWork work, int pulseStyle) {
            this.pulseStyle = pulseStyle;
            this.work = work;
            this.controller = controller.immutable();
            this.front = front;
            this.startTick = startTick;
            this.center = Vec3.atCenterOf(controller.relative(front, -MillenniumGeometry.CONTROLLER_OFFSET));
            this.heading = Mth.wrapDegrees(Direction.EAST.toYRot() - front.toYRot());
            double envelope = 2 * MillenniumOrbit.REACH;
            this.bounds = work.target() == 6 ? AABB.ofSize(center, envelope, envelope, envelope)
                    : AABB.ofSize(center, WIDTH, HEIGHT, WIDTH);
            this.platform = MillenniumPlatform.shape(this);
        }

        public BlockPos controller() { return controller; }
        public Direction front() { return front; }
        public long startTick() { return startTick; }
        public Vec3 center() { return center; }
        public float heading() { return heading; }
        public AABB bounds() { return bounds; }
        @Nullable public AABB platformBounds() { return platform.isEmpty() ? null : platform.bounds(); }
        public MillenniumWork work() { return work; }
        public int pulseStyle() { return pulseStyle; }

        public void forEachShellSection(LongConsumer visitor) {
            MillenniumStructure.forEachShellSection(controller, front, visitor);
        }

        /** Template positions and symbols only. Manual and creative placements can extend beyond the research target. */
        public void forEachUnfinishedCell(ObjIntConsumer<BlockPos> visitor) {
            for (int grade = work.grade() + 1; grade <= 4; grade++) {
                for (var cell : MillenniumStructure.additions(grade)) {
                    visitor.accept(cell.world(controller, front), cell.symbol());
                }
            }
        }
    }

    public static List<Installation> installations(Level level) {
        return ACTIVE.getOrDefault(level, List.of());
    }

    @SubscribeEvent
    public static void moveContacts(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide) return;
        Level level = event.level;
        var sites = installations(level);
        // Forge still posts the level event when the replay clock cancels a world tick.
        if (sites.isEmpty() || ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode())) return;
        long tick = level.getGameTime();
        for (var site : sites) {
            if (level instanceof ServerLevel server) {
                MillenniumHazard.tick(server, site, tick);
                if (site.work.busy() && server.hasChunkAt(site.controller)
                        && MetaMachine.getMachine(server, site.controller) instanceof MillenniumControllerMachine controller) {
                    controller.tickResearch(server);
                }
            }
            for (Entity entity : level.getEntities((Entity) null, site.bounds, MillenniumWorld::movable)) {
                MillenniumCollision.push(site, tick, entity);
            }
        }
    }

    /** Run after all dimensions, including the normal-priority Star Harvester transfer commit. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mine(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ACTIVE.isEmpty()
                || ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode())) return;
        forEachLoaded(event.getServer(), (level, controller) -> controller.mining().tick(level));
    }

    static void forEachLoaded(MinecraftServer server, BiConsumer<ServerLevel, MillenniumControllerMachine> action) {
        for (var level : server.getAllLevels()) {
            for (var site : installations(level)) {
                if (level.hasChunkAt(site.controller)
                        && MetaMachine.getMachine(level, site.controller) instanceof MillenniumControllerMachine controller)
                    action.accept(level, controller);
            }
        }
    }

    @SubscribeEvent
    public static void publishLoads(TickEvent.ServerTickEvent event) {
        if (ACTIVE.isEmpty() || !StellarLoadPacket.due(event)) return;
        for (var level : event.getServer().getAllLevels()) {
            for (var site : installations(level)) {
                if (level.hasChunkAt(site.controller)
                        && MetaMachine.getMachine(level, site.controller) instanceof MillenniumControllerMachine controller)
                    controller.publishLoad(level);
            }
        }
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
    public static final class ClientPrediction {
        @SubscribeEvent
        public static void moveContacts(TickEvent.LevelTickEvent event) {
            if (event.phase != TickEvent.Phase.END || !event.level.isClientSide) return;
            var sites = installations(event.level);
            // 和画面、客户端世界时钟一样，单机暂停不能等到镜像包抵达才停止预测。
            if (sites.isEmpty() || ShanhaiClientClock.frozen()) return;
            var player = Minecraft.getInstance().player;
            if (player == null || player.level() != event.level || player.isSpectator()) return;
            Entity controlled = player.getRootVehicle();
            if (!controlled.isControlledByLocalInstance() || !movable(controlled)) return;
            long tick = event.level.getGameTime();
            for (var site : sites) {
                if (site.bounds.intersects(controlled.getBoundingBox())) {
                    MillenniumCollision.push(site, tick, controlled);
                }
            }
        }
    }

    private static boolean movable(Entity entity) {
        return !entity.noPhysics && entity.isAlive() && !entity.isSpectator() && !entity.isPassenger()
                && entity.getPistonPushReaction() != PushReaction.IGNORE;
    }

    public static boolean isReplaced(Level level, BlockPos pos) {
        return isReplaced(level, pos, level.getBlockState(pos));
    }

    public static boolean isReplaced(Level level, BlockPos pos, BlockState state) {
        for (var site : installations(level)) {
            if (!site.bounds.contains(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5)) continue;
            // Until certification the new layer consists of ordinary, visible, collidable paid blocks.
            char expected = MillenniumStructure.symbolAt(site.controller, site.front, pos, site.work.grade());
            // Leave a misplaced shell block visible and selectable so the obstruction can be cleared.
            if (MillenniumStructure.moving(expected) && MillenniumStructure.matches(expected, state)) return true;
        }
        return false;
    }

    static void publish(ServerLevel level, BlockPos controller, @Nullable Direction front, long startTick, MillenniumWork work,
                        int pulseStyle) {
        var packet = new MillenniumSyncPacket(level.dimension().location(), controller, front, startTick, work, pulseStyle);
        if (apply(level, packet, ignored -> {})) {
            ShanhaiNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
        }
    }

    /** Writers run on their logical main thread. Chunk mesh workers read immutable snapshots. */
    public static boolean apply(Level level, MillenniumSyncPacket packet, Consumer<Installation> refresh) {
        if (!packet.dimension().equals(level.dimension().location())) return false;
        var current = installations(level);
        Installation old = null;
        for (var site : current) {
            if (site.controller.equals(packet.controller())) {
                old = site;
                break;
            }
        }
        if (old == null ? packet.front() == null
                : old.front == packet.front() && old.startTick == packet.startTick() && old.work.equals(packet.work())
                && old.pulseStyle == packet.pulseStyle()) return false;
        var next = packet.front() == null ? null : new Installation(packet.controller(), packet.front(), packet.startTick(),
                packet.work(), packet.pulseStyle());
        var updated = new ArrayList<>(current);
        if (old != null) updated.remove(old);
        if (next != null) updated.add(next);
        if (updated.isEmpty()) ACTIVE.remove(level);
        else ACTIVE.put(level, List.copyOf(updated));
        if (old == null || next == null || old.front != next.front) {
            if (old != null) refresh.accept(old);
            if (next != null) refresh.accept(next);
        } else if (old.work.grade() != next.work.grade()) refresh.accept(next);
        return true;
    }

    @SubscribeEvent
    public static void unloadChunk(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        // Ordinary shell blocks have no GT part entity to notify the controller about an unload.
        var index = MultiblockWorldSavedData.getOrCreate(level);
        var affected = index.chunkPosMapping.get(event.getChunk().getPos());
        if (affected == null) return;
        for (var state : List.copyOf(affected)) {
            if (state.lastController instanceof MillenniumControllerMachine machine && machine.isFormed()
                    && machine.getMultiblockState() == state && !machine.isInValid()) machine.onPartUnload();
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) ACTIVE.remove(level);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) { sync(event); }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) { sync(event); }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) { sync(event); }

    private static void sync(PlayerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var level = player.serverLevel();
        for (var site : installations(level)) {
            ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new MillenniumSyncPacket(level.dimension().location(), site.controller, site.front, site.startTick, site.work,
                            site.pulseStyle));
        }
    }
}
