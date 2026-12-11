package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Read-only floor-plan view of the same decoded sealed archive used by construction. */
public record OrbitalCoreSection(int deckY, Footprint floor, List<Footprint> walls, List<Bay> bays,
                                 Footprint gallery, List<OrbitalTerminalTopology.Part> anchors, Entrance entrance) {
    public record Footprint(int minX, int minZ, int maxX, int maxZ) {
        public boolean contains(int x, int z) { return x >= minX && x <= maxX && z >= minZ && z <= maxZ; }

        /** Rotate occupied cells (inclusive) before projecting their outlines. */
        public Footprint oriented(OrbitalOrientation facing) {
            BlockPos a = facing.rotate(new BlockPos(minX, 0, minZ));
            BlockPos b = facing.rotate(new BlockPos(maxX, 0, maxZ));
            return new Footprint(Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()),
                    Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()));
        }
    }
    public record Bay(String id, boolean planned, Footprint area) {}
    public record Entrance(Direction outward, Footprint opening) {
        public Direction worldDirection(OrbitalOrientation facing) { return facing.rotation().rotate(outward); }
    }

    private static class Sealed {
        static final CompletableFuture<OrbitalCoreSection> SECTION = CompletableFuture.supplyAsync(() ->
                read(ChaosConstruction.orbitalStructure(OrbitalLayout.SEALED), OrbitalTerminalTopology.parts(true)));
    }

    public static CompletableFuture<OrbitalCoreSection> request() { return Sealed.SECTION; }

    static OrbitalCoreSection read(ChaosStructure archive, List<OrbitalTerminalTopology.Part> anchors) {
        var controller = anchors.stream().filter(p -> p.id().equals("controller")).findFirst().orElseThrow();
        int deck = controller.offset().getY();
        // The plan cuts at head height above the walkable deck, not through its low guard rail.
        int cut = deck + 2;
        Range floor = new Range(), gallery = new Range();
        var wallCells = new ArrayList<BlockPos>();
        var doorways = new LinkedHashMap<String, Range>();
        var bayRanges = new LinkedHashMap<String, Range>();
        for (var section : archive.sections) {
            for (int entry : section.entries()) {
                String module = archive.parts[ChaosStructure.Section.part(entry)];
                boolean wall = module.startsWith("core_enclosure_");
                boolean doorway = module.startsWith("core_") && module.endsWith("_access_air");
                boolean bay = module.startsWith("core_installed_C") || module.startsWith("core_reserved_R");
                if (!wall && !doorway && !bay && !module.equals("core_hall_workfloor")
                        && !module.equals("raised_observation_gallery")) continue;
                var p = ChaosStructure.position(BlockPos.ZERO, section, entry);
                boolean solid = ChaosStructure.Section.material(entry) != 0;
                if (solid && (module.equals("core_hall_workfloor") || module.equals("core_enclosure_floor_seal")) && p.getY() == deck - 1) floor.add(p);
                if (solid && wall && p.getY() == cut) wallCells.add(p);
                if (!solid && doorway && p.getY() == cut) doorways.computeIfAbsent(module, k -> new Range()).add(p);
                if (solid && bay && p.getY() == deck) bayRanges.computeIfAbsent(module, k -> new Range()).add(p);
                if (solid && module.equals("raised_observation_gallery")) gallery.add(p);
            }
        }
        var footprint = floor.footprint();
        if (footprint == null || wallCells.isEmpty()) return null;
        var bays = bayRanges.entrySet().stream().map(e -> {
            String code = e.getKey().substring(e.getKey().lastIndexOf('_') + 1);
            return new Bay(code.substring(0, 1) + Integer.parseInt(code.substring(1)), code.startsWith("C"), e.getValue().footprint());
        }).sorted(java.util.Comparator.comparing(Bay::id)).toList();
        var deckAnchors = anchors.stream().filter(p -> p.offset().getY() == deck
                && footprint.contains(p.offset().getX(), p.offset().getZ())).toList();
        var opening = doorways.size() == 1 ? doorways.values().iterator().next().footprint() : null;
        return new OrbitalCoreSection(deck, footprint, wallRuns(wallCells), bays, gallery.footprint(),
                deckAnchors, entrance(footprint, opening));
    }

    /** A door is directional only when geometry places its opening on exactly one exterior edge. */
    static Entrance entrance(Footprint floor, Footprint opening) {
        if (opening == null || !floor.contains(opening.minX, opening.minZ)
                || !floor.contains(opening.maxX, opening.maxZ)) return null;
        Direction facing = null;
        for (Direction candidate : Direction.Plane.HORIZONTAL) {
            boolean edge = switch (candidate) {
                case EAST -> opening.minX == floor.maxX;
                case WEST -> opening.maxX == floor.minX;
                case SOUTH -> opening.minZ == floor.maxZ;
                case NORTH -> opening.maxZ == floor.minZ;
                default -> false;
            };
            if (!edge) continue;
            if (facing != null) return null;
            facing = candidate;
        }
        return facing == null ? null : new Entrance(facing, opening);
    }

    private static List<Footprint> wallRuns(List<BlockPos> cells) {
        cells.sort(java.util.Comparator.comparingInt((BlockPos p) -> p.getZ()).thenComparingInt(p -> p.getX()));
        var result = new ArrayList<Footprint>();
        int x0 = cells.getFirst().getX(), x1 = x0, z = cells.getFirst().getZ();
        for (var p : cells) {
            if (p.getZ() != z || p.getX() > x1 + 1) {
                result.add(new Footprint(x0, z, x1, z));
                x0 = p.getX();
                z = p.getZ();
            }
            x1 = p.getX();
        }
        result.add(new Footprint(x0, z, x1, z));
        return List.copyOf(result);
    }

    private static final class Range {
        private int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE;
        private int x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        void add(BlockPos p) {
            x0 = Math.min(x0, p.getX()); z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX()); z1 = Math.max(z1, p.getZ());
        }
        Footprint footprint() { return x0 <= x1 ? new Footprint(x0, z0, x1, z1) : null; }
    }
}
