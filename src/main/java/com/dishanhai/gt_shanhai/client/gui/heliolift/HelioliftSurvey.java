package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftOptics;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAnchorEntity;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftBlocks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;

/** Client-thread observations of existing chunks. No renderer, block entity creation or chunk tickets. */
public final class HelioliftSurvey {
    private static final int REACH = Arrays.stream(HelioliftLayout.Tier.values())
            .mapToInt(t -> Math.ceilDiv(Math.max(t.width(), t.depth()) / 2, 16)).max().orElseThrow();
    private static final Map<ClientLevel, Nearby> CACHE = new WeakHashMap<>();

    private HelioliftSurvey() {}

    public record Site(BlockPos anchor, BlockPos center, HelioliftLayout layout) {
        public Site {
            anchor = anchor.immutable();
            center = center.immutable();
            if (!center.offset(layout.anchor()).equals(anchor)) throw new IllegalArgumentException("Misplaced anchor");
        }

        Site(BlockPos anchor, HelioliftLayout layout) {
            this(anchor, anchor.subtract(layout.anchor()), layout);
        }

        boolean includes(BlockPos target, String material) {
            int index = layout.findBuild(target.subtract(center));
            return index >= 0 && layout.material(index).equals(material);
        }
    }

    public enum Status { CLEAR, BLOCKED, LENS, UNLOADED }
    public record Channel(Status status, @Nullable BlockPos issue) {}
    public record Reading(boolean mounted, List<Channel> channels, int clear, int unknown) {
        public Reading {
            channels = List.copyOf(channels);
        }
    }

    @Nullable
    private static LevelChunk loaded(ClientLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
    }

    @Nullable
    private static HelioliftAnchorEntity anchor(ClientLevel level, BlockPos pos) {
        var chunk = loaded(level, pos);
        if (chunk == null || !(chunk.getBlockEntities().get(pos) instanceof HelioliftAnchorEntity entity)
                || entity.isRemoved() || entity.getLevel() != level || !pos.equals(entity.getBlockPos())
                || chunk.getBlockState(pos) != entity.getBlockState() || entity.layout() == null) return null;
        return entity;
    }

    /** Resolve only the pole belonging to this exact host. Do not choose a nearby overlapping shell. */
    @Nullable
    public static Site controllerSite(ClientLevel level, BlockPos pos, HelioliftControllerMachine machine) {
        var layout = machine.layout();
        if (HelioliftControllerMachine.loaded(loaded(level, pos), pos, layout) != machine) return null;
        var center = pos.subtract(layout.controller());
        var pole = center.offset(layout.anchor());
        var entity = anchor(level, pole);
        return entity != null && entity.layout() == layout
                && entity.getBlockState() == HelioliftBlocks.state(layout, layout.anchorIndex())
                ? new Site(pole, center, layout) : null;
    }

    // Only retain positions, never a level, a chunk or a block entity via the weak map's values.
    private record Nearby(int x, int z, long tick, List<BlockPos> anchors) {
        static Nearby collect(ClientLevel level, int x, int z, long tick) {
            var anchors = new ArrayList<BlockPos>();
            for (int cx = x - REACH; cx <= x + REACH; cx++) {
                for (int cz = z - REACH; cz <= z + REACH; cz++) {
                    var chunk = level.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) continue;
                    for (var entity : chunk.getBlockEntities().values()) {
                        if (entity instanceof HelioliftAnchorEntity) anchors.add(entity.getBlockPos().immutable());
                    }
                }
            }
            return new Nearby(x, z, tick, anchors);
        }

        @Nullable
        Site find(ClientLevel level, BlockPos target, String material, boolean allowUnmounted) {
            Site fallback = null;
            for (var pos : anchors) {
                var entity = anchor(level, pos);
                if (entity == null) continue;
                var site = new Site(pos, entity.layout());
                if (!site.includes(target, material)) continue;
                // Two neighboring rings can share a panel. Prefer a supported assembly.
                if (entity.mounted()) return site;
                if (fallback == null && allowUnmounted) fallback = site;
            }
            return fallback;
        }

        boolean fresh(int cx, int cz, long now) {
            return cx == x && cz == z && now >= tick && now - tick < 5;
        }
    }

    /** A replacement panel of the right material still belongs to the site. Scan reports the panel error. */
    @Nullable
    public static Site locate(ClientLevel level, BlockPos target) {
        var chunk = loaded(level, target);
        if (chunk == null || !(chunk.getBlockState(target).getBlock() instanceof HelioliftPart part)) return null;
        var direct = anchor(level, target);
        if (direct != null) return new Site(target, direct.layout());

        int x = target.getX() >> 4, z = target.getZ() >> 4;
        long tick = level.getGameTime();
        String material = part.material();
        var nearby = CACHE.get(level);
        if (nearby != null) {
            // Refresh misses and unsupported hits so a newly loaded neighbor can take precedence.
            boolean fresh = nearby.fresh(x, z, tick);
            var site = nearby.find(level, target, material, fresh);
            if (site != null || fresh) return site;
        }
        nearby = Nearby.collect(level, x, z, tick);
        CACHE.put(level, nearby);
        return nearby.find(level, target, material, true);
    }

    public static Reading read(ClientLevel level, Site site) {
        var entity = anchor(level, site.anchor());
        boolean mounted = entity != null && entity.layout() == site.layout() && entity.mounted();
        var lens = HelioliftBlocks.get("flare");
        var probe = new BlockPos.MutableBlockPos();
        // ClientLevel.hasChunkAt always returns true, even for the empty fallback chunk.
        return read(site, mounted,
                cell -> level.isLoaded(probe.setWithOffset(site.center(), cell)),
                cell -> level.getBlockState(probe.setWithOffset(site.center(), cell)).is(lens),
                cell -> {
                    var state = level.getBlockState(probe.setWithOffset(site.center(), cell));
                    return state.isAir() && state.getFluidState().isEmpty();
                });
    }

    // Predicates take blueprint offsets. Diagnostics always point at absolute world positions.
    static Reading read(Site site, boolean mounted, Predicate<BlockPos> loaded,
                        Predicate<BlockPos> lens, Predicate<BlockPos> air) {
        if (!mounted) {
            int count = site.layout().beams().size();
            var unknown = new Channel(Status.UNLOADED, site.anchor());
            return new Reading(false, Collections.nCopies(count, unknown), 0, count);
        }
        var endpoints = loaded.and(lens);
        var path = loaded.and(air);
        var channels = new ArrayList<Channel>(site.layout().beams().size());
        int clear = 0, unknown = 0;
        for (var beam : site.layout().beams()) {
            var cell = HelioliftOptics.firstIssue(beam, endpoints, path);
            if (cell == null) {
                channels.add(new Channel(Status.CLEAR, null));
                clear++;
                continue;
            }
            Status status;
            if (!loaded.test(cell)) {
                status = Status.UNLOADED;
                unknown++;
            } else if (cell.equals(beam.source()) || cell.equals(beam.sink())) {
                status = Status.LENS;
            } else {
                status = Status.BLOCKED;
            }
            channels.add(new Channel(status, site.center().offset(cell)));
        }
        return new Reading(mounted, channels, clear, unknown);
    }

    /** A bounded pass over solid blueprint cells. Unseen chunks are never counted as damage. */
    public static final class Scan {
        enum Cell { MATCH, MISMATCH, UNLOADED }
        @FunctionalInterface
        interface Check {
            Cell visit(BlockPos pos, int index);
        }

        private final Site site;
        private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        private int previousCursor, checked, unloaded, mismatched;
        @Nullable private BlockPos issue;
        @Nullable private String expected;

        public Scan(Site site) { this.site = site; }

        public int checked() { return checked; }
        public int matched() { return checked - unloaded - mismatched; }
        public int unloaded() { return unloaded; }
        public int mismatched() { return mismatched; }
        @Nullable public BlockPos issue() { return issue; }
        @Nullable public String expected() { return expected; }

        // Interpolate the last real batch in thirds of a tick so high FPS can reuse the shell.
        float sweepLayer(float partialTick) {
            int step = Math.clamp((int) (partialTick * 3), 0, 3);
            float visited = previousCursor + (checked - previousCursor) * step / 3f;
            return (2f * visited / site.layout().size() - 1f) * (.59f * site.layout().tier().height());
        }

        public void advance(ClientLevel level, int budget) {
            var layout = site.layout();
            advance(budget, (pos, index) -> {
                var chunk = loaded(level, pos);
                if (chunk == null) return Cell.UNLOADED;
                if (chunk.getBlockState(pos) != HelioliftBlocks.state(layout, index)) return Cell.MISMATCH;
                if (index == layout.anchorIndex() && anchor(level, pos) == null) return Cell.MISMATCH;
                return Cell.MATCH;
            });
        }

        void advance(int budget, Check check) {
            var layout = site.layout();
            if (budget <= 0 || checked >= layout.size()) return;
            previousCursor = checked;
            while (budget > 0 && checked < layout.size()) {
                probe.setWithOffset(site.center(), layout.x(checked), layout.y(checked), layout.z(checked));
                switch (check.visit(probe, checked)) {
                    case UNLOADED -> unloaded++;
                    case MISMATCH -> {
                        if (mismatched++ == 0) {
                            issue = probe.immutable();
                            expected = layout.material(checked);
                        }
                    }
                    case MATCH -> {}
                }
                checked++;
                budget--;
            }
        }
    }
}
