package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearMachine;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import it.unimi.dsi.fastutil.longs.Long2CharOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiPredicate;

/** Only replace construction cells after the controller has drawn the assembled model. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StarfallSpearShell {
    public static final int VIEW_DISTANCE = 512;
    private static final Index INDEX = new Index();
    private static long clientTick;

    private StarfallSpearShell() {}

    public static void display(ClientLevel level, BlockPos controller, Direction facing, boolean visible) {
        if (level != Minecraft.getInstance().level) return;
        INDEX.display(level, controller, facing, visible, clientTick);
    }

    static StarfallSpearOptics.Rotor rotor(ClientLevel level, BlockPos controller) {
        var site = level == INDEX.view.owner ? INDEX.active.get(controller) : null;
        return site == null ? null : site.rotor;
    }

    /** Called by the terrain mesher. No world or registry lookups on the worker thread. */
    public static boolean hidden(BlockGetter level, BlockPos pos, char role) {
        return INDEX.view.hidden(level, pos, role);
    }

    public static void clear() {
        var game = Minecraft.getInstance();
        if (game.isSameThread()) INDEX.clear();
        else game.execute(INDEX::clear);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel level && INDEX.view.owner == level) INDEX.discard();
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || INDEX.view.owner == null) return;
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level != INDEX.view.owner) {
            INDEX.discard();
            return;
        }
        if (INDEX.view.sites.length == 0 || game.isPaused()) return;
        INDEX.sweep(++clientTick, game.gameRenderer.getMainCamera().getPosition(), (pos, facing) -> {
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            var entity = chunk == null ? null : chunk.getBlockEntities().get(pos);
            return entity instanceof IMachineBlockEntity holder && !entity.isRemoved()
                    && holder.getMetaMachine() instanceof StarfallSpearMachine machine
                    && machine.isFormed() && machine.getFrontFacing() == facing;
        });
    }

    // Coalesce changes and wait for a live terrain renderer. During reload the old
    // Embeddium section manager may already be gone even though the level is still present.
    @SubscribeEvent
    public static void refresh(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || INDEX.dirty.isEmpty()) return;
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level == null || level != INDEX.view.owner) return;
        var it = INDEX.dirty.iterator();
        while (it.hasNext()) {
            long id = it.nextLong();
            int x = SectionPos.x(id), y = SectionPos.y(id), z = SectionPos.z(id);
            if (y >= level.getMinSection() && y < level.getMaxSection() && level.getChunkSource().getChunkNow(x, z) != null)
                game.levelRenderer.setSectionDirty(x, y, z);
        }
        INDEX.dirty.clear();
    }

    private static final class Site {
        final BlockPos controller;
        final Direction facing;
        final StarfallSpearOptics.Rotor rotor = new StarfallSpearOptics.Rotor();
        final Long2CharOpenHashMap cells = new Long2CharOpenHashMap();
        final LongOpenHashSet sections = new LongOpenHashSet();
        long lastDraw; // client thread only

        Site(BlockPos controller, Direction facing) {
            this.controller = controller.immutable();
            this.facing = facing;
            var right = facing.getClockWise();
            var back = facing.getOpposite();
            StarfallSpearLayout.forEach((x, y, z, role) -> {
                if (role == '~') return;
                int wx = controller.getX() + right.getStepX() * x + back.getStepX() * z;
                int wy = controller.getY() + y;
                int wz = controller.getZ() + right.getStepZ() * x + back.getStepZ() * z;
                cells.put(BlockPos.asLong(wx, wy, wz), role);
                sections.add(SectionPos.asLong(wx >> 4, wy >> 4, wz >> 4));
            });
        }
    }

    record View(BlockGetter owner, Site[] sites) {
        static final View EMPTY = new View(null, new Site[0]);

        boolean hidden(BlockGetter level, BlockPos pos, char role) {
            if (level != owner || role == 0) return false;
            for (var site : sites) if (site.cells.get(pos.asLong()) == role) return true;
            return false;
        }
    }

    /** Single writer. Only membership or orientation changes publish new geometry to mesh workers. */
    static final class Index {
        private final Map<BlockPos, Site> active = new HashMap<>();
        final LongOpenHashSet dirty = new LongOpenHashSet();
        volatile View view = View.EMPTY;

        void display(BlockGetter level, BlockPos controller, Direction facing, boolean visible, long now) {
            if (view.owner != level) {
                if (!visible) return;
                discard();
            }
            var previous = active.get(controller);
            if (visible && facing.getAxis().isHorizontal()) {
                if (previous != null && previous.facing == facing) {
                    previous.lastDraw = now;
                    return;
                }
                var next = new Site(controller, facing);
                next.lastDraw = now;
                active.put(next.controller, next);
                dirty.addAll(next.sections);
            } else if (previous == null) return;
            else active.remove(controller);
            if (previous != null) dirty.addAll(previous.sections);
            view = new View(level, active.values().toArray(Site[]::new));
        }

        void sweep(long now, Vec3 eye, BiPredicate<BlockPos, Direction> formed) {
            for (var site : view.sites) {
                // A renderer that stops submitting altogether cannot call display(false).
                if (now - site.lastDraw > 20 || !site.controller.closerToCenterThan(eye, VIEW_DISTANCE)
                        || !formed.test(site.controller, site.facing))
                    display(view.owner, site.controller, site.facing, false, now);
            }
        }

        void clear() {
            if (active.isEmpty()) return;
            for (var site : view.sites) dirty.addAll(site.sections);
            active.clear();
            view = new View(view.owner, View.EMPTY.sites);
        }

        void discard() {
            active.clear();
            dirty.clear();
            view = View.EMPTY;
        }
    }
}
