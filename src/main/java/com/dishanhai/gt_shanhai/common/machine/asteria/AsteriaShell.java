package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import com.dishanhai.gt_shanhai.network.AsteriaSyncPacket;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import com.dishanhai.gt_shanhai.network.StellarLoadPacket;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Main-thread, bounded verification of the moving cells. The local GT pattern owns the stationary ports. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class AsteriaShell {
    private static final Map<AsteriaMachine, Scan> SCANS = new ConcurrentHashMap<>();
    private static final Map<Level, List<AsteriaLayout>> ACTIVE = new ConcurrentHashMap<>();

    private AsteriaShell() {}

    private static final class Scan {
        final ServerLevel level;
        final AsteriaMachine machine;
        final AsteriaLayout layout;
        final LongOpenHashSet chunks;
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        volatile boolean ready;
        int index;
        boolean blocked;
        boolean unloaded;
        AsteriaSyncPacket published;
        int lastBroadcast;
        boolean lit;

        Scan(ServerLevel level, AsteriaMachine machine) {
            this.level = level;
            this.machine = machine;
            layout = AsteriaLayout.at(machine.getPos(), machine.getFrontFacing());
            chunks = layout.chunks();
        }

        void reset() {
            ready = false;
            index = 0;
            blocked = false;
            unloaded = false;
            remove();
            if (machine.isFormed() && !machine.isInValid()) machine.invalidateShell();
        }

        void advance() {
            if (machine.isInValid()) return;
            if (layout.front() != machine.getFrontFacing()) {
                reset();
                watch(machine);
                return;
            }
            if (!ready) {
                blocked = false;
                unloaded = false;
                int y = layout.center().getY();
                if (y - 151 < level.getMinBuildHeight() || y + 151 >= level.getMaxBuildHeight()) return;
                // Only read loaded chunks. A missing block is retried in place. Removal and unload
                // callbacks invalidate the checked prefix even before a site has fully formed.
                int limit = Math.min(index + 8192, AsteriaLayout.SHELL);
                while (index < limit) {
                    int material = layout.locate(index, cursor);
                    var chunk = level.getChunkSource().getChunkNow(cursor.getX() >> 4, cursor.getZ() >> 4);
                    if (chunk == null || !(chunk.getBlockState(cursor).getBlock() instanceof AsteriaBlock block)
                            || block.material() != material) {
                        blocked = true;
                        unloaded = chunk == null;
                        return;
                    }
                    index++;
                }
                ready = index == AsteriaLayout.SHELL;
            }
            if (ready && machine.isFormed()) publish();
            else remove();
        }

        void publish() {
            if (!ready) return;
            int duration = Math.max(0, machine.miningDuration());
            int progress = Math.clamp(machine.miningProgress(), 0, duration);
            boolean working = progress < duration && machine.miningWorking();
            var packet = new AsteriaSyncPacket(level.dimension().location(), machine.getPos(), layout.front(),
                    machine.miningTicks(), progress, duration, working, machine.lastCompletionTick());
            if (packet.equals(published)) return;
            if (published == null) show(level, layout, true);
            AsteriaPlatform.rotate(level, layout, packet.ticks());
            boolean intermediate = working && published != null && published.working() && duration == published.duration()
                    && packet.completion() == published.completion() && progress >= published.progress()
                    && progress - lastBroadcast < Math.clamp(duration / 60, 1, 4);
            published = packet;
            if (intermediate) {
                // Only observers close enough for contact need the intermediate physics poses.
                for (var player : level.players()) {
                    if (layout.center().closerToCenterThan(player.position(), 192))
                        ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
                }
                return;
            }
            lastBroadcast = progress;
            send(packet);
        }

        void remove() {
            machine.effects.clear();
            lit = false;
            if (published == null) return;
            published = null;
            show(level, layout, false);
            send(new AsteriaSyncPacket(level.dimension().location(), layout.controller(), null, 0, 0, 0, false, -1));
        }

        void send(AsteriaSyncPacket packet) {
            ShanhaiNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
        }
    }

    public static void show(Level level, AsteriaLayout layout, boolean moving) {
        if (!level.isClientSide) AsteriaPlatform.show(level, layout, moving);
        ACTIVE.compute(level, (key, current) -> {
            var updated = new java.util.ArrayList<>(current == null ? List.<AsteriaLayout>of() : current);
            updated.removeIf(existing -> existing.controller().equals(layout.controller()));
            if (moving) updated.add(layout);
            return updated.isEmpty() ? null : List.copyOf(updated);
        });
    }

    public static boolean hidden(Level level, BlockPos pos, BlockState state) {
        return replaced(level, pos, state, false);
    }

    static boolean moving(Level level, BlockPos pos, BlockState state) {
        return replaced(level, pos, state, true);
    }

    private static boolean replaced(Level level, BlockPos pos, BlockState state, boolean movingOnly) {
        if (!(state.getBlock() instanceof AsteriaBlock block)) return false;
        for (var layout : ACTIVE.getOrDefault(level, List.of())) {
            if (layout.material(pos) == block.material() && (!movingOnly || !layout.bridge(pos))) return true;
        }
        return false;
    }

    static void watch(AsteriaMachine machine) {
        if (machine.getLevel() instanceof ServerLevel server)
            SCANS.put(machine, new Scan(server, machine));
    }

    static void unwatch(AsteriaMachine machine) {
        var scan = SCANS.remove(machine);
        if (scan != null) scan.remove();
    }

    static boolean check(AsteriaMachine machine) {
        var scan = SCANS.get(machine);
        return scan != null && scan.ready && scan.layout.front() == machine.getFrontFacing();
    }

    record Inspection(int checked, int chunks, BlockPos fault, boolean unloaded) {}

    /** Reuse the last verification result. Opening the menu must not scan or load the rings. */
    static Inspection inspect(AsteriaMachine machine) {
        var scan = SCANS.get(machine);
        if (scan == null || scan.layout.front() != machine.getFrontFacing()) return new Inspection(0, 0, null, false);
        return new Inspection(scan.index, scan.chunks.size(), scan.blocked ? scan.cursor.immutable() : null, scan.unloaded);
    }

    static void formed(AsteriaMachine machine) {
        var scan = SCANS.get(machine);
        if (scan != null && scan.level.getServer().isSameThread()) scan.publish();
    }

    static void detached(AsteriaMachine machine) {
        var scan = SCANS.get(machine);
        if (scan != null && scan.level.getServer().isSameThread()) scan.remove();
    }

    static void changed(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel)) return;
        for (Scan scan : SCANS.values()) {
            if (scan.level == level && scan.index > 0 && scan.layout.material(pos) >= 0) scan.reset();
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.level.isClientSide()) return;
        for (Scan scan : SCANS.values()) if (scan.level == event.level) scan.advance();
    }

    @SubscribeEvent
    public static void publishLoads(TickEvent.ServerTickEvent event) {
        if (SCANS.isEmpty() || !StellarLoadPacket.due(event)) return;
        for (var scan : SCANS.values()) {
            if (scan.level.getServer() != event.getServer() || scan.published == null) continue;
            var load = scan.machine.effects.drain();
            if (scan.lit || load != StellarLoad.NONE) StellarLoadPacket.send(scan.level, scan.layout.controller(), load);
            scan.lit = load != StellarLoad.NONE;
        }
    }

    @SubscribeEvent
    public static void chunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel server)) return;
        for (Scan scan : SCANS.values()) {
            if (scan.level == server && scan.index > 0 && scan.chunks.contains(event.getChunk().getPos().toLong()))
                scan.reset();
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) {
            SCANS.values().removeIf(scan -> scan.level == level);
            ACTIVE.remove(level);
            AsteriaPlatform.unload(level);
        }
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) { sync(event); }
    @SubscribeEvent public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) { sync(event); }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) { sync(event); }

    private static void sync(PlayerEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        for (var scan : SCANS.values()) {
            if (scan.level == player.serverLevel() && scan.published != null)
                ShanhaiNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), scan.published);
        }
    }
}
