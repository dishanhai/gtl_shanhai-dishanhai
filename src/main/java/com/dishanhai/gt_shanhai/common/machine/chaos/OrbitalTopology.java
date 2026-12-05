// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class OrbitalTopology {
    private static final class Blueprint {
        private static final OrbitalTopology TOPOLOGY = load();

        private static OrbitalTopology load() {
            try {
                return new OrbitalTopology();
            } catch (IOException failure) {
                throw new java.io.UncheckedIOException(failure);
            }
        }
    }

    static BlockPos controllerOffset() {
        return Blueprint.TOPOLOGY.anchors.get("controller").offset();
    }

    final Map<String, Anchor> anchors;
    final int matrices;
    private final List<Marker> markers;
    private final Map<String, Marker> telemetryModules;

    private enum Group { CONTROLLER, CORE, EXTRACTOR, NODE, SHELL, CLUSTER, CAPTURE, DECOMPOSER, RING, FACILITY }

    private record Marker(Anchor anchor, Group group, int bit) {
        static Marker read(String name, Anchor anchor) {
            String[] parts = name.split("_");
            return switch (parts[0]) {
                case "controller" -> new Marker(anchor, Group.CONTROLLER, 0);
                case "microcosm" -> new Marker(anchor, Group.CORE, 0);
                case "extractor" -> new Marker(anchor, Group.EXTRACTOR,
                        2 * Character.digit(parts[1].charAt(0), 10) + (parts[1].charAt(1) == 'p' ? 1 : 0));
                case "node" -> new Marker(anchor, Group.NODE, Integer.parseInt(parts[1]));
                case "shell" -> new Marker(anchor, Group.SHELL,
                        8 * Integer.parseInt(parts[1]) + Integer.parseInt(parts[2]));
                case "cluster" -> new Marker(anchor, Group.CLUSTER,
                        16 * (Integer.parseInt(parts[1]) - 1) + (parts[2].equals("+1") ? 8 : 0)
                                + Integer.parseInt(parts[3]));
                case "capture" -> new Marker(anchor, Group.CAPTURE, Integer.parseInt(parts[1]));
                case "decomposer" -> new Marker(anchor, Group.DECOMPOSER, Integer.parseInt(parts[1]));
                case "ring" -> new Marker(anchor, Group.RING, Integer.parseInt(parts[1]));
                case "facility" -> new Marker(anchor, Group.FACILITY, 0);
                default -> throw new IllegalArgumentException("Unknown marker group " + name);
            };
        }
    }

    record Availability(int controller, int core, int extractors, int nodes, int shell, int clusters,
                        int capture, int rings, Anchor fault) {
        static final Availability NONE = new Availability(0, 0, 0, 0, 0, 0, 0, 0, null);
    }

    record Anchor(BlockPos offset, ResourceLocation block, String module, int matrices) {
        boolean present(ServerLevel level, BlockPos origin) {
            BlockPos position = origin.offset(offset);
            return level.hasChunkAt(position) && matches(level, position);
        }

        boolean matches(ServerLevel level, BlockPos position) {
            return block.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(position).getBlock()));
        }
    }

    OrbitalTopology() throws IOException {
        var anchors = new LinkedHashMap<String, Anchor>();
        var markers = new ArrayList<Marker>();
        var path = "/assets/gt_shanhai/chaos/orbital-anchors.tsv";
        var stream = OrbitalTopology.class.getResourceAsStream(path);
        if (stream == null) throw new IOException("Missing " + path);
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] fields = line.split("\t", -1);
                var offset = new BlockPos(Integer.parseInt(fields[1]), Integer.parseInt(fields[2]),
                        Integer.parseInt(fields[3]));
                var anchor = new Anchor(offset, new ResourceLocation(fields[4]), fields[5], Integer.parseInt(fields[6]));
                anchors.put(fields[0], anchor);
                markers.add(Marker.read(fields[0], anchor));
            }
        } catch (RuntimeException failure) {
            throw new IOException("Invalid orbital topology", failure);
        }
        this.anchors = Map.copyOf(anchors);
        this.markers = List.copyOf(markers);
        var modules = new LinkedHashMap<String, Marker>();
        for (Marker marker : markers) {
            switch (marker.group()) {
                case CLUSTER, NODE, SHELL, EXTRACTOR, CAPTURE -> modules.put(marker.anchor().module(), marker);
                default -> { }
            }
        }
        telemetryModules = Map.copyOf(modules);
        matrices = anchors.entrySet().stream().filter(row -> row.getKey().startsWith("cluster_"))
                .mapToInt(row -> row.getValue().matrices()).sum();
        if (anchors.size() != 86 || matrices == 0 || !anchors.keySet().containsAll(
                Set.of("controller", "facility_relay", "facility_data", "facility_samples"))) {
            throw new IOException("Incomplete orbital topology");
        }
    }

    Boolean moduleActive(String module, OrbitalControllerBlockEntity.VisualState state) {
        Marker marker = telemetryModules.get(module);
        if (marker == null) return null;
        int mask = switch (marker.group()) {
            case CLUSTER -> state.computing() ? state.clusterMask() : 0;
            case NODE -> state.dysonNodeMask();
            case SHELL -> state.dysonActive();
            case EXTRACTOR -> state.energized() && state.stage() >= 3 ? state.extractorMask() : 0;
            case CAPTURE -> state.captureWorkingMask();
            default -> 0;
        };
        return (mask & (1 << marker.bit())) != 0;
    }

    Availability availability(ServerLevel level, BlockPos origin) {
        int[] masks = new int[Group.values().length];
        Anchor fault = null;
        for (Marker marker : markers) {
            Anchor anchor = marker.anchor();
            BlockPos position = origin.offset(anchor.offset());
            if (!level.hasChunkAt(position)) continue;
            if (anchor.matches(level, position)) {
                masks[marker.group().ordinal()] |= 1 << marker.bit();
            } else if (fault == null) {
                fault = anchor;
            }
        }
        return new Availability(masks[Group.CONTROLLER.ordinal()], masks[Group.CORE.ordinal()],
                masks[Group.EXTRACTOR.ordinal()], masks[Group.NODE.ordinal()], masks[Group.SHELL.ordinal()],
                masks[Group.CLUSTER.ordinal()], masks[Group.CAPTURE.ordinal()] & masks[Group.DECOMPOSER.ordinal()],
                masks[Group.RING.ordinal()], fault);
    }
}
