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
import java.util.function.Function;

final class OrbitalTopology {
    private static final class Blueprint {
        private static final OrbitalTopology TOPOLOGY = load(OrbitalLayout.LEGACY);
    }

    private static final class RiftBlueprint {
        private static final OrbitalTopology TOPOLOGY = load(OrbitalLayout.RIFT);
    }

    private static OrbitalTopology load(OrbitalLayout layout) {
        try {
            return new OrbitalTopology(layout);
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    static BlockPos controllerOffset() {
        return blueprint().anchors.get("controller").offset();
    }

    static OrbitalTopology blueprint() {
        return Blueprint.TOPOLOGY;
    }

    static OrbitalTopology blueprint(OrbitalLayout layout) {
        return layout.rift() ? RiftBlueprint.TOPOLOGY : Blueprint.TOPOLOGY;
    }

    final Map<String, Anchor> anchors;
    final int matrices;
    private final List<Marker> markers;
    private final Map<String, Marker> telemetryModules;
    private final Availability required;

    enum Group { EXTRACTOR, NODE, SHELL, CLUSTER, CAPTURE, DECOMPOSER, RING }

    record Marker(Anchor anchor, Group group, int bit) {
        static Marker read(String name, Anchor anchor) {
            String[] parts = name.split("_");
            return switch (parts[0]) {
                case "controller", "microcosm", "facility" -> null;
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
                default -> throw new IllegalArgumentException("Unknown marker group " + name);
            };
        }
    }

    record Availability(int extractors, int nodes, int shell, int clusters, int capture, int rings) {
        static final Availability NONE = new Availability(0, 0, 0, 0, 0, 0);
    }

    record Anchor(BlockPos offset, ResourceLocation block, String module, int matrices) {}

    OrbitalTopology() throws IOException { this(OrbitalLayout.LEGACY); }

    private OrbitalTopology(OrbitalLayout layout) throws IOException {
        var anchors = new LinkedHashMap<String, Anchor>();
        var markers = new ArrayList<Marker>();
        var path = "/assets/gt_shanhai/chaos/" + layout.anchors;
        var stream = OrbitalTopology.class.getResourceAsStream(path);
        if (stream == null) throw new IOException("Missing " + path);
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] fields = line.split("\t", -1);
                var offset = new BlockPos(Integer.parseInt(fields[1]), Integer.parseInt(fields[2]),
                        Integer.parseInt(fields[3]));
                var anchor = new Anchor(offset, new ResourceLocation(fields[4]), fields[5], Integer.parseInt(fields[6]));
                if (anchors.put(fields[0], anchor) != null) throw new IllegalArgumentException("Duplicate orbital anchor");
                var marker = Marker.read(fields[0], anchor);
                if (marker != null) markers.add(marker);
            }
        } catch (RuntimeException failure) {
            throw new IOException("Invalid orbital topology", failure);
        }
        this.anchors = Map.copyOf(anchors);
        this.markers = List.copyOf(markers);
        required = masks(marker -> true);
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
        if (anchors.size() != layout.anchorCount || matrices == 0 || !anchors.keySet().containsAll(
                Set.of("controller", "facility_relay", "facility_data", "facility_samples"))) {
            throw new IOException("Incomplete orbital topology");
        }
    }

    Boolean moduleActive(String module, OrbitalControllerBlockEntity.VisualState state) {
        Marker marker = telemetryModules.get(module);
        if (marker == null || state.rift() && marker.group() == Group.NODE) return null;
        int mask = switch (marker.group()) {
            case CLUSTER -> state.clusterWorkingMask();
            case NODE -> state.rift() ? 0 : state.dysonNodeMask();
            case SHELL -> state.dysonActive();
            case EXTRACTOR -> state.extractorWorkingMask();
            case CAPTURE -> state.captureWorkingMask();
            default -> 0;
        };
        return (mask & (1 << marker.bit())) != 0;
    }

    Availability availability(ServerLevel level, BlockPos origin, OrbitalOrientation orientation) {
        return availability(origin, orientation, pos -> level.hasChunkAt(pos)
                ? BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()) : null);
    }

    Availability availability(BlockPos origin, OrbitalOrientation orientation, Function<BlockPos, ResourceLocation> blockAt) {
        return masks(marker -> marker.anchor().block().equals(blockAt.apply(orientation.world(origin, marker.anchor().offset()))));
    }

    boolean complete(Availability available) {
        return required.equals(available);
    }

    private Availability masks(java.util.function.Predicate<Marker> present) {
        int[] masks = new int[Group.values().length];
        for (Marker marker : markers) {
            if (present.test(marker)) {
                masks[marker.group().ordinal()] |= 1 << marker.bit();
            }
        }
        return new Availability(masks[Group.EXTRACTOR.ordinal()], masks[Group.NODE.ordinal()],
                masks[Group.SHELL.ordinal()], masks[Group.CLUSTER.ordinal()],
                masks[Group.CAPTURE.ordinal()] & masks[Group.DECOMPOSER.ordinal()], masks[Group.RING.ordinal()]);
    }
}
