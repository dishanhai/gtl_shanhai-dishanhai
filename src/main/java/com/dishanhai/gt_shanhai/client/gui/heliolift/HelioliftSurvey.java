package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftOptics;
import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftRenderer;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftAnchorEntity;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftBlocks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftHatches;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPart;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Client-thread observations of existing chunks. No block entity creation or chunk tickets. */
public final class HelioliftSurvey {
    private HelioliftSurvey() {}

    /** The polar lens always identifies the original optics, even on a larger universal structure. */
    public record Site(BlockPos anchor, BlockPos center, HelioliftLayout layout, HelioliftLayout structure) {
        public Site {
            anchor = anchor.immutable();
            center = center.immutable();
            if (layout != HelioliftLayout.of(structure.tier())) throw new IllegalArgumentException("Wrong optics");
            if (!center.offset(layout.anchor()).equals(anchor)) throw new IllegalArgumentException("Misplaced anchor");
        }

        public Site(BlockPos anchor, BlockPos center, HelioliftLayout structure) {
            this(anchor, center, HelioliftLayout.of(structure.tier()), structure);
        }

        Site(BlockPos anchor, HelioliftLayout layout) {
            this(anchor, anchor.subtract(layout.anchor()), layout);
        }

        boolean includes(BlockPos target, @Nullable String material) {
            int index = structure.findBuild(target.subtract(center));
            return material == null ? structure.hatch(index) : index >= 0 && structure.material(index).equals(material);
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

    /** Only inspect existing GT holders. A registered hatch block alone does not prove a machine exists. */
    private static boolean hatch(LevelChunk chunk, BlockPos pos, BlockState state, boolean unified) {
        if (!HelioliftHatches.accepts(state, unified) || chunk.getBlockEntityNbt(pos) != null) return false;
        var entity = chunk.getBlockEntities().get(pos);
        return entity instanceof IMachineBlockEntity holder && !entity.isRemoved()
                && entity.getLevel() == chunk.getLevel() && pos.equals(entity.getBlockPos())
                && entity.getBlockState().is(state.getBlock())
                && holder.getMetaMachine() instanceof IMultiPart part && part.self().getHolder() == holder
                && part.self().getDefinition().getBlock() == state.getBlock()
                && entity.getType() == part.self().getDefinition().getBlockEntityType();
    }

    private static HelioliftLayout universal(ClientLevel level, BlockPos center) {
        var core = HelioliftLayout.unified();
        var key = center.offset(core.dockKey());
        var chunk = loaded(level, key);
        return chunk != null && chunk.getBlockState(key).is(HelioliftBlocks.get("port"))
                ? HelioliftLayout.expanded() : core;
    }

    /** Resolve only the pole belonging to this exact host. Do not choose a nearby overlapping shell. */
    @Nullable
    public static Site controllerSite(ClientLevel level, BlockPos pos, HelioliftControllerMachine machine) {
        var layout = machine.layout();
        if (HelioliftControllerMachine.loaded(loaded(level, pos), pos, layout) != machine) return null;
        var center = pos.subtract(layout.controller());
        var pole = center.offset(layout.anchor());
        // A short view distance can leave the polar chunk outside a player's view of the universal host.
        // Once the chunk is present its actual anchor always wins, including a missing or invalid anchor.
        if (machine.unified() && loaded(level, pole) == null)
            return reportedController(HelioliftRenderer.tracked(level), center, layout);
        var entity = anchor(level, pole);
        return entity != null && entity.layout() == layout
                && entity.getBlockState() == HelioliftBlocks.state(layout, layout.anchorIndex())
                ? new Site(pole, center, machine.unified() ? universal(level, center) : layout) : null;
    }

    @Nullable
    static Site reportedController(Map<BlockPos, HelioliftLayout> formations, BlockPos center, HelioliftLayout optics) {
        var grid = formations.get(center);
        if (grid == null || !grid.universal() || grid.tier() != optics.tier()) return null;
        return new Site(center.offset(optics.anchor()), center, optics, grid);
    }

    @Nullable
    private static Site panelSite(ClientLevel level, HelioliftAnchorEntity pole, BlockPos target,
                                  @Nullable String material) {
        var optics = pole.layout();
        if (optics == null) return null;
        var center = pole.getBlockPos().subtract(optics.anchor());
        var grid = optics;
        if (optics.tier() == HelioliftLayout.Tier.O) {
            var host = center.offset(optics.controller());
            var chunk = loaded(level, host);
            var state = chunk == null ? null : chunk.getBlockState(host);
            if (state == null || !state.is(HelioliftControllerMachine.definition(optics.tier()).getBlock())) {
                // A distant bay can be in view without the host chunk. A missing key must not hide a partial bay.
                var full = HelioliftLayout.expanded();
                int index = full.findBuild(target.subtract(center));
                if (index >= full.dockStart()) grid = full;
                else if (index >= optics.buildSize() || state != null && state.is(HelioliftControllerMachine.universal().getBlock()))
                    grid = universal(level, center);
            }
        }
        var site = new Site(pole.getBlockPos(), center, optics, grid);
        return site.includes(target, material) ? site : null;
    }

    /** A replacement panel of the right material still belongs to the site. Scan reports the panel error. */
    @Nullable
    public static Site locate(ClientLevel level, BlockPos target) {
        var chunk = loaded(level, target);
        if (chunk == null) return null;
        var state = chunk.getBlockState(target);
        String material = state.getBlock() instanceof HelioliftPart part ? part.material() : null;
        if (material == null && !hatch(chunk, target, state, true)) return null;
        var direct = anchor(level, target);
        if (direct != null) return panelSite(level, direct, target, material);

        // The client already indexes loaded poles. Do not walk every block entity in a 17 x 17 chunk square.
        Site fallback = null;
        for (var pole : HelioliftAnchorEntity.clientAnchors()) {
            if (pole.getLevel() != level || pole.isRemoved()) continue;
            // All structure offsets fit in signed bytes and the pole lies on the centre axis.
            var pos = pole.getBlockPos();
            int dx = target.getX() - pos.getX(), dz = target.getZ() - pos.getZ();
            if (dx != (byte) dx || dz != (byte) dz || anchor(level, pos) != pole) continue;
            var site = panelSite(level, pole, target, material);
            if (site == null || material == null && !HelioliftHatches.accepts(state, site.structure().universal())) continue;
            if (pole.mounted()) return site;
            if (fallback == null) fallback = site;
        }
        return fallback;
    }

    /** A player at the rim may not track either the host or the polar chunk. Use synchronized geometry
     * only for locating the terminal, never to stand in for a loaded anchor, a block check or permission. */
    @Nullable
    public static Site locateForTerminal(ClientLevel level, BlockPos target) {
        var local = locate(level, target);
        if (local != null && (local.layout().tier() != HelioliftLayout.Tier.O
                || loaded(level, local.center().offset(local.layout().controller())) != null)) return local;
        var chunk = loaded(level, target);
        if (chunk == null || !(chunk.getBlockState(target).getBlock() instanceof HelioliftPart part)) return local;
        var hinted = reported(HelioliftRenderer.tracked(level), target, part.material());
        if (hinted == null) return local;
        if (local != null) return local.anchor().equals(hinted.anchor()) ? hinted : local;
        if (loaded(level, hinted.anchor()) != null) return null;
        var grid = hinted.structure();
        var host = hinted.center().offset(grid.controller());
        var hostChunk = loaded(level, host);
        if (hostChunk != null) {
            var definition = grid.universal() ? HelioliftControllerMachine.universal()
                    : HelioliftControllerMachine.definition(grid.tier());
            if (!hostChunk.getBlockState(host).is(definition.getBlock())) return null;
        }
        return hinted;
    }

    @Nullable
    static Site reported(Map<BlockPos, HelioliftLayout> formations, BlockPos target, String material) {
        Site found = null;
        for (var entry : formations.entrySet()) {
            var grid = entry.getValue();
            var center = entry.getKey();
            int index = grid.findBuild(target.subtract(center));
            if (index < 0 || !grid.material(index).equals(material)) continue;
            if (found != null) return null;
            found = new Site(center.offset(grid.anchor()), center, grid);
        }
        return found;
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

    /** A bounded pass over the installed structure. Unseen chunks are never counted as damage. */
    public static final class Scan {
        enum Cell { MATCH, HATCH, MISMATCH, UNLOADED, AIR }
        @FunctionalInterface
        interface Check {
            Cell visit(BlockPos pos, int index);
        }

        private final Site site;
        private final HelioliftLayout envelope;
        private HelioliftLayout structure;
        private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        private int previousCursor, cursor, unloaded, mismatched, hatches;
        private int dry, firstDry;
        private boolean occupied, unknownBay;
        @Nullable private BlockPos issue;
        @Nullable private String expected;

        public Scan(Site site) {
            this.site = site;
            this.structure = site.structure();
            this.envelope = structure.universal() ? HelioliftLayout.expanded() : structure;
        }

        public HelioliftLayout structure() { return structure; }
        // If bay chunks are missing, report the whole region as surveyed or unknown without inventing
        // an installed bay in the client model. Fully verified empty bays do not add to the solid count.
        private boolean surveyBays() { return structure == envelope || unknownBay; }
        public int total() {
            if (!envelope.universal()) return envelope.size();
            return (surveyBays() ? envelope : structure).buildSize() + 1;
        }
        private int passSize() { return envelope.universal() ? envelope.buildSize() + 1 : envelope.size(); }
        public boolean complete() { return cursor == passSize(); }

        // Annex cells revisit the equator, and the reported total can change as bays are discovered.
        // Move across the fixed visit range in thirds of a tick so high FPS can reuse the shell.
        float sweepLayer(float partialTick) {
            int step = Math.clamp((int) (partialTick * 3), 0, 3);
            float visited = previousCursor + (cursor - previousCursor) * step / 3f;
            return (2f * visited / passSize() - 1f) * (.59f * envelope.tier().height());
        }

        public int checked() { return surveyBays() ? cursor : cursor - dry; }
        public int matched() { return checked() - unloaded - mismatched; }
        public int unloaded() { return unloaded; }
        public int hatches() { return hatches; }
        public boolean bayKnown() { return complete() && (occupied || !unknownBay); }
        public int mismatched() { return mismatched; }
        @Nullable public BlockPos issue() { return issue; }
        @Nullable public String expected() { return expected; }

        public void advance(ClientLevel level, int budget) {
            if (budget <= 0 || complete()) return;
            advance(budget, (pos, index) -> {
                var chunk = loaded(level, pos);
                if (chunk == null) return Cell.UNLOADED;
                if (index == envelope.buildSize()) {
                    return HelioliftControllerMachine.loaded(chunk, pos, envelope) != null ? Cell.MATCH : Cell.MISMATCH;
                }
                var state = chunk.getBlockState(pos);
                if (index >= envelope.dockStart() && state.isAir() && state.getFluidState().isEmpty()) return Cell.AIR;
                if (state != HelioliftBlocks.state(envelope, index)) {
                    return envelope.hatch(index) && hatch(chunk, pos, state, envelope.universal())
                            ? Cell.HATCH : Cell.MISMATCH;
                }
                if (index == envelope.anchorIndex() && anchor(level, pos) == null) return Cell.MISMATCH;
                return Cell.MATCH;
            });
        }

        private void position(int index) {
            if (index == envelope.buildSize()) probe.setWithOffset(site.center(), envelope.controller());
            else probe.setWithOffset(site.center(), envelope.x(index), envelope.y(index), envelope.z(index));
        }

        private void mismatch(int index, int count) {
            if (mismatched == 0) {
                position(index);
                issue = probe.immutable();
                expected = index == envelope.buildSize() ? "controller" : envelope.material(index);
            }
            mismatched += count;
        }

        void advance(int budget, Check check) {
            if (budget <= 0 || complete()) return;
            previousCursor = cursor;
            while (budget-- > 0 && !complete()) {
                int index = cursor;
                position(index);
                var cell = check.visit(probe, index);
                // The GT pattern requires either two complete bays or nothing, including the key.
                // Examine the entire optional region even if the key was broken after construction.
                if (index >= envelope.dockStart() && index < envelope.buildSize() && !occupied) {
                    if (cell == Cell.AIR) {
                        if (dry++ == 0) firstDry = index;
                    } else if (cell == Cell.UNLOADED) {
                        unknownBay = true;
                    } else {
                        occupied = true;
                        structure = envelope;
                        if (dry > 0) mismatch(firstDry, dry);
                    }
                }
                if (cell == Cell.HATCH) hatches++;
                else if (cell == Cell.UNLOADED) unloaded++;
                else if (cell == Cell.MISMATCH || cell == Cell.AIR && occupied) mismatch(index, 1);
                cursor++;
                if (cursor == envelope.buildSize() && envelope.universal() && !occupied && !unknownBay)
                    structure = HelioliftLayout.unified();
            }
        }
    }
}
