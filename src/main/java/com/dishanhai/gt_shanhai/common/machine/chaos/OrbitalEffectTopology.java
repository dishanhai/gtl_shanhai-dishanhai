// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.zip.GZIPInputStream;

/** Immutable effect geometry from the same final voxels as the orbital construction archive. */
public final class OrbitalEffectTopology {
    private static final String RESOURCE = "/assets/gt_shanhai/chaos/orbital-effects.json.gz";

    public enum Kind {
        MICROCOSM_CENTER, MICROCOSM_BOUNDARY, CONFINEMENT_AXIS, ENERGY_EXTRACTION_PORT,
        CAUSAL_RING_PATH, COMPUTATION_RING_PATH, EXPANSION_RING_PATH,
        DYSON_NODE_CENTER, DYSON_NODE_PORT, DYSON_SHELL_SURFACE, COMPUTE_CLUSTER,
        DATA_BUS_SEGMENT, ENERGY_DUCT_SEGMENT, MATTER_DUCT_SEGMENT, MATTER_CAPTURE_INTAKE,
        MATTER_CAPTURE_STAGE, MATTER_DECOMPOSITION_PORT, CONTROLLER
    }

    public record Port(Kind network, BlockPos cell, Direction facing) {}

    public record Anchor(String id, int sector, int index, Vec3 position, Vec3 normal, AABB bounds,
                         double aperture, boolean powered, List<Port> ports) {
        public Vec3 tangent() {
            Vec3 up = Math.abs(normal.y) > 0.9 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
            return up.cross(normal).normalize();
        }

        public Vec3 bitangent() { return normal.cross(tangent()); }
    }

    public static final class Path {
        private final String id;
        private final int sector;
        private final int index;
        private final int lane;
        private final Vec3 normal;
        private final String source;
        private final String target;
        private final boolean powered;
        private final double offset;
        private final List<Vec3> points;
        private final AABB bounds;
        private final double[] distances;
        private final double[] clearance;

        private Path(JsonArray row) {
            id = row.get(1).getAsString();
            sector = row.get(2).getAsInt();
            index = row.get(3).getAsInt();
            lane = row.get(4).getAsInt();
            normal = vector(row.get(6).getAsJsonArray()).normalize();
            source = row.get(7).getAsString();
            target = row.get(8).getAsString();
            powered = row.get(9).getAsBoolean();
            offset = row.get(10).getAsDouble();

            JsonArray samples = row.get(5).getAsJsonArray();
            JsonArray radii = row.get(11).getAsJsonArray();
            if (samples.size() < 2 || !radii.isEmpty() && radii.size() != samples.size()) {
                throw new IllegalArgumentException("Invalid path samples for " + id);
            }
            var positions = new ArrayList<Vec3>(samples.size());
            distances = new double[samples.size()];
            clearance = new double[radii.size()];
            double radius = 0;
            AABB extent = null;
            for (int i = 0; i < samples.size(); i++) {
                Vec3 pos = vector(samples.get(i).getAsJsonArray());
                if (i > 0) {
                    double step = pos.distanceTo(positions.getLast());
                    if (!(step > 0)) throw new IllegalArgumentException("Duplicate samples for " + id);
                    distances[i] = distances[i - 1] + step;
                }
                positions.add(pos);
                AABB point = new AABB(pos, pos);
                extent = extent == null ? point : extent.minmax(point);
                if (!radii.isEmpty()) {
                    clearance[i] = radii.get(i).getAsDouble();
                    radius = Math.max(radius, clearance[i]);
                }
            }
            points = List.copyOf(positions);
            bounds = extent.inflate(radius);
        }

        public String id() { return id; }
        public int sector() { return sector; }
        public int index() { return index; }
        public int lane() { return lane; }
        public Vec3 normal() { return normal; }
        public String source() { return source; }
        public String target() { return target; }
        public boolean powered() { return powered; }
        public double offset() { return offset; }
        public List<Vec3> points() { return points; }
        public AABB bounds() { return bounds; }
        public double length() { return distances[distances.length - 1]; }

        /** The next vertex in travel order, with distances clamped to either endpoint. */
        public double nextSampleDistance(double distance, boolean forward) {
            int index = Arrays.binarySearch(distances, distance);
            int next = index >= 0 ? index + (forward ? 1 : -1) : -index - (forward ? 1 : 2);
            return distances[Math.clamp(next, 0, distances.length - 1)];
        }

        public Vec3 sample(double distance) {
            int end = nextPoint(distance);
            return points.get(end - 1).lerp(points.get(end), positionInSegment(distance, end));
        }

        /** Allocation-free sampling for renderers that keep a scratch vector. */
        public void sample(double distance, Vector3f out) {
            int end = nextPoint(distance);
            Vec3 a = points.get(end - 1);
            Vec3 b = points.get(end);
            double t = positionInSegment(distance, end);
            out.set((float) (a.x + (b.x - a.x) * t), (float) (a.y + (b.y - a.y) * t),
                    (float) (a.z + (b.z - a.z) * t));
        }

        /** The conservative radius for motion perpendicular to the path's normal. */
        public double clearance(double distance) {
            if (clearance.length == 0) return 0;
            int end = nextPoint(distance);
            double t = positionInSegment(distance, end);
            return clearance[end - 1] + (clearance[end] - clearance[end - 1]) * t;
        }

        private int nextPoint(double distance) {
            int index = Arrays.binarySearch(distances, distance);
            if (index < 0) index = -index - 1;
            return Math.min(Math.max(1, index), distances.length - 1);
        }

        private double positionInSegment(double distance, int end) {
            double fraction = (distance - distances[end - 1]) / (distances[end] - distances[end - 1]);
            return Math.max(0, Math.min(1, fraction));
        }
    }

    public record Surface(String id, int sector, int index, String material, Vec3 position,
                          Direction normal, float phase) {}

    /** Same mirror-then-rotate order as a Minecraft structure template, around its source core. */
    public record Placement(BlockPos origin, Rotation rotation, Mirror mirror) {
        public Vec3 direction(Vec3 value) {
            double x = mirror == Mirror.FRONT_BACK ? -value.x : value.x;
            double z = mirror == Mirror.LEFT_RIGHT ? -value.z : value.z;
            return switch (rotation) {
                case NONE -> new Vec3(x, value.y, z);
                case CLOCKWISE_90 -> new Vec3(-z, value.y, x);
                case CLOCKWISE_180 -> new Vec3(-x, value.y, -z);
                case COUNTERCLOCKWISE_90 -> new Vec3(z, value.y, -x);
            };
        }

        public Vec3 toWorld(Vec3 local) {
            return direction(local).add(origin.getX() + 0.5, origin.getY() + 0.5, origin.getZ() + 0.5);
        }

        public AABB toWorld(AABB local) {
            return new AABB(toWorld(new Vec3(local.minX, local.minY, local.minZ)),
                    toWorld(new Vec3(local.maxX, local.maxY, local.maxZ)));
        }
    }

    private final Map<Kind, List<Anchor>> anchors;
    private final Map<Kind, List<Path>> paths;
    private final Map<Kind, List<Surface>> surfaces;

    private OrbitalEffectTopology(Map<Kind, List<Anchor>> anchors, Map<Kind, List<Path>> paths,
                                  Map<Kind, List<Surface>> surfaces) {
        this.anchors = immutable(anchors);
        this.paths = immutable(paths);
        this.surfaces = immutable(surfaces);
    }

    private static class Shared {
        static final OrbitalEffectTopology TOPOLOGY = load();
    }

    public static OrbitalEffectTopology get() { return Shared.TOPOLOGY; }
    public List<Anchor> anchors(Kind kind) { return anchors.getOrDefault(kind, List.of()); }
    public List<Path> paths(Kind kind) { return paths.getOrDefault(kind, List.of()); }
    public List<Surface> surfaces(Kind kind) { return surfaces.getOrDefault(kind, List.of()); }

    private static <T> Map<Kind, List<T>> immutable(Map<Kind, List<T>> source) {
        source.replaceAll((kind, group) -> List.copyOf(group));
        return Map.copyOf(source);
    }

    private static OrbitalEffectTopology load() {
        try {
            var packed = ChaosResources.member(ChaosResources.TOPOLOGY);
            if (packed.isPresent()) return readPacked(packed.get());
            try (var source = OrbitalEffectTopology.class.getResourceAsStream(RESOURCE)) {
                if (source == null) throw new IOException("Missing " + RESOURCE);
                return readLegacy(source);
            }
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Could not read Chaos Computation effect topology", e);
        }
    }

    static OrbitalEffectTopology readLegacy(InputStream source) throws IOException {
        try (var reader = new JsonReader(new InputStreamReader(new GZIPInputStream(source), StandardCharsets.US_ASCII))) {
            return read(reader, null);
        }
    }

    static OrbitalEffectTopology readPacked(byte[] data) throws IOException {
        var columns = ChaosResources.fields(data, 14);
        try (var reader = new JsonReader(new InputStreamReader(columns[0], StandardCharsets.US_ASCII))) {
            return read(reader, columns);
        }
    }

    private static OrbitalEffectTopology read(JsonReader reader, DataInputStream[] columns) throws IOException {
        reader.beginObject();
        if (!reader.nextName().equals("version") || reader.nextInt() != 1) {
            throw new IOException("Unsupported effect topology format");
        }
        var anchors = new EnumMap<Kind, List<Anchor>>(Kind.class);
        var paths = new EnumMap<Kind, List<Path>>(Kind.class);
        var surfaces = new EnumMap<Kind, List<Surface>>(Kind.class);
        beginRows(reader, "anchors");
        while (reader.hasNext()) {
            var row = JsonParser.parseReader(reader).getAsJsonArray();
            var ports = new ArrayList<Port>();
            for (var connector : row.get(8).getAsJsonArray()) {
                var port = connector.getAsJsonArray();
                var cell = port.get(1).getAsJsonArray();
                ports.add(new Port(kind(port), new BlockPos(cell.get(0).getAsInt(), cell.get(1).getAsInt(),
                        cell.get(2).getAsInt()), Direction.byName(port.get(2).getAsString())));
            }
            var bounds = row.get(6).getAsJsonArray();
            anchors.computeIfAbsent(kind(row), ignored -> new ArrayList<>()).add(new Anchor(row.get(1).getAsString(),
                    row.get(2).getAsInt(), row.get(3).getAsInt(), vector(row.get(4).getAsJsonArray()),
                    vector(row.get(5).getAsJsonArray()).normalize(), new AABB(bounds.get(0).getAsDouble(),
                    bounds.get(1).getAsDouble(), bounds.get(2).getAsDouble(), bounds.get(3).getAsDouble(),
                    bounds.get(4).getAsDouble(), bounds.get(5).getAsDouble()), row.get(7).getAsDouble(),
                    row.get(9).getAsBoolean(), List.copyOf(ports)));
        }
        reader.endArray();
        beginRows(reader, "paths");
        while (reader.hasNext()) {
            var row = JsonParser.parseReader(reader).getAsJsonArray();
            if (columns != null) row.set(5, packedPoints(columns));
            paths.computeIfAbsent(kind(row), ignored -> new ArrayList<>()).add(new Path(row));
        }
        reader.endArray();
        if (columns != null) {
            reader.endObject();
            ChaosResources.exhausted(columns[1], columns[2], columns[3], columns[4]);
            readPackedSurfaces(columns, surfaces);
            return new OrbitalEffectTopology(anchors, paths, surfaces);
        }
        beginRows(reader, "surfaces");
        var labels = new HashMap<String, String>();
        while (reader.hasNext()) {
            reader.beginArray();
            Kind kind = Kind.valueOf(reader.nextString());
            String id = labels.computeIfAbsent(reader.nextString(), Function.identity());
            int sector = reader.nextInt();
            int index = reader.nextInt();
            String material = labels.computeIfAbsent(reader.nextString(), Function.identity());
            reader.beginArray();
            Vec3 point = new Vec3(reader.nextDouble(), reader.nextDouble(), reader.nextDouble());
            reader.endArray();
            Direction normal = Direction.byName(reader.nextString());
            float phase = (float) reader.nextDouble();
            reader.endArray();
            surfaces.computeIfAbsent(kind, ignored -> new ArrayList<>()).add(
                    new Surface(id, sector, index, material, point, normal, phase));
        }
        reader.endArray();
        reader.endObject();
        return new OrbitalEffectTopology(anchors, paths, surfaces);
    }


    private static JsonArray packedPoints(DataInputStream[] columns) throws IOException {
        int count = ChaosResources.integer(columns[1]);
        if (count < 2 || count > 100_000) throw new IOException("Invalid Chaos path length");
        var points = new JsonArray(count);
        int[] previous = new int[3];
        for (int point = 0; point < count; point++) {
            var vector = new JsonArray(3);
            for (int axis = 0; axis < 3; axis++) {
                previous[axis] += ChaosResources.delta(columns[2 + axis]);
                vector.add(previous[axis] / 100000.0);
            }
            points.add(vector);
        }
        return points;
    }

    private record SurfaceLabel(Kind kind, String id, int sector, int index, String material, Direction face) {}

    private static void readPackedSurfaces(DataInputStream[] columns, Map<Kind, List<Surface>> surfaces) throws IOException {
        var table = JsonParser.parseReader(new InputStreamReader(columns[5], StandardCharsets.US_ASCII)).getAsJsonArray();
        var rows = table.get(0).getAsJsonArray();
        var labels = new SurfaceLabel[rows.size()];
        for (int i = 0; i < labels.length; i++) {
            var row = rows.get(i).getAsJsonArray();
            labels[i] = new SurfaceLabel(kind(row), row.get(1).getAsString(), row.get(2).getAsInt(), row.get(3).getAsInt(),
                    row.get(4).getAsString(), Direction.byName(row.get(5).getAsString()));
        }
        var values = table.get(1).getAsJsonArray();
        int[] offsets = new int[values.size()];
        for (int i = 0; i < offsets.length; i++) offsets[i] = values.get(i).getAsInt();
        int count = table.get(2).getAsInt();
        int[] cell = new int[3];
        double[] position = new double[3];
        var exceptions = columns[13];
        int exception = exceptions.available() > 0 ? ChaosResources.integer(exceptions) : count;
        for (int i = 0; i < count; i++) {
            var label = labels[ChaosResources.integer(columns[6])];
            for (int axis = 0; axis < 3; axis++) {
                cell[axis] += ChaosResources.delta(columns[7 + axis]);
                int offset = offsets[ChaosResources.integer(columns[10 + axis])];
                position[axis] = (cell[axis] * 100000L + offset) / 100000.0;
            }
            int phase;
            if (i == exception) {
                phase = ChaosResources.integer(exceptions);
                exception = exceptions.available() > 0 ? i + 1 + ChaosResources.integer(exceptions) : count;
            } else {
                phase = predictedPhase(label, cell);
            }
            var point = new Vec3(position[0], position[1], position[2]);
            surfaces.computeIfAbsent(label.kind, ignored -> new ArrayList<>()).add(new Surface(label.id, label.sector,
                    label.index, label.material, point, label.face, (float) (phase / 100000.0)));
        }
        ChaosResources.exhausted(Arrays.copyOfRange(columns, 6, columns.length));
    }

    // The binary format fixes this predictor; exceptions retain the source JSON phase.
    private static int predictedPhase(SurfaceLabel label, int[] cell) {
        int x = cell[0], y = cell[1], z = cell[2];
        if (label.kind != Kind.DYSON_SHELL_SURFACE) {
            int phase = (x * 73856093 ^ y * 19349663 ^ z * 83492791) & 1023;
            return (int) Math.rint(phase * 100000.0 / 1024);
        }
        int radial = x * label.face.getStepX() + y * label.face.getStepY() + z * label.face.getStepZ();
        double phase = y * .014 + StrictMath.atan2(z, x) * .45 + label.sector * .113 + (radial < 0 ? .15 : 0);
        return (int) Math.rint((phase - Math.floor(phase)) * 100000.0);
    }

    private static void beginRows(JsonReader reader, String name) throws IOException {
        if (!reader.nextName().equals(name)) throw new IOException("Expected effect topology field " + name);
        reader.beginArray();
    }

    private static Kind kind(JsonArray row) { return Kind.valueOf(row.get(0).getAsString()); }

    private static Vec3 vector(JsonArray row) {
        return new Vec3(row.get(0).getAsDouble(), row.get(1).getAsDouble(), row.get(2).getAsDouble());
    }
}
