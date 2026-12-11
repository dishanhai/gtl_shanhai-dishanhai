package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.api.structure.GTStructure;
import com.dishanhai.gt_shanhai.api.structure.GTStructureResources;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.BlockPos;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.world.level.ChunkPos;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;

final class ChaosStructure {
    static final int CLEARANCE = 9;
    private static final int MAGIC = 0x43545331;
    private static final int MAX_ARCHIVE_SIZE = 32 * 1024 * 1024;

    record Section(int stage, int x, int y, int z, int[] entries) {
        static int cell(int entry) { return entry & 0xfff; }
        static int material(int entry) { return (entry >>> 12) & 0xff; }
        static int part(int entry) { return entry >>> 20; }
    }

    record SectionKey(int x, int y, int z) {}

    static BlockPos position(BlockPos origin, Section section, int entry) {
        return position(origin, section, entry, OrbitalOrientation.NORTH);
    }

    static BlockPos position(BlockPos origin, Section section, int entry, OrbitalOrientation orientation) {
        int local = Section.cell(entry);
        int x = section.x() * 16 + (local & 15), y = section.y() * 16 + (local >> 8), z = section.z() * 16 + (local >> 4 & 15);
        return orientation.world(origin,x,y,z);
    }

    List<ChunkPos> requiredChunks(BlockPos origin) {
        return requiredChunks(origin, OrbitalOrientation.NORTH);
    }

    List<ChunkPos> requiredChunks(BlockPos origin, OrbitalOrientation orientation) {
        var chunks = new LongOpenHashSet();
        if (orientation != OrbitalOrientation.NORTH) {
            for (var entry : footprint.entrySet()) {
                var section = entry.getKey();
                int[] rows = entry.getValue();
                for (int z = 0; z < rows.length; z++) {
                    for (int bits = rows[z]; bits != 0; bits &= bits - 1) {
                        var world = orientation.world(origin, section.getMinBlockX() + Integer.numberOfTrailingZeros(bits),
                                0, section.getMinBlockZ() + z);
                        chunks.add(ChunkPos.asLong(world.getX() >> 4, world.getZ() >> 4));
                    }
                }
            }
            return chunks.longStream().mapToObj(ChunkPos::new).toList();
        }
        int baseX = origin.getX() >> 4, baseZ = origin.getZ() >> 4;
        int splitX = (1 << (16 - (origin.getX() & 15))) - 1;
        int splitZ = 16 - (origin.getZ() & 15);
        for (var entry : footprint.entrySet()) {
            var offset = entry.getKey();
            int x = baseX + offset.x, z = baseZ + offset.z;
            int lower = 0, upper = 0;
            int[] rows = entry.getValue();
            for (int row = 0; row < splitZ; row++) lower |= rows[row];
            for (int row = splitZ; row < rows.length; row++) upper |= rows[row];
            if ((lower & splitX) != 0) chunks.add(ChunkPos.asLong(x, z));
            if ((lower & ~splitX) != 0) chunks.add(ChunkPos.asLong(x + 1, z));
            if ((upper & splitX) != 0) chunks.add(ChunkPos.asLong(x, z + 1));
            if ((upper & ~splitX) != 0) chunks.add(ChunkPos.asLong(x + 1, z + 1));
        }
        return chunks.longStream().mapToObj(ChunkPos::new).toList();
    }

    private record GroupKey(int stage, int x, int y, int z) {}

    final int radius;
    final String[] palette;
    final String[] parts;
    final List<Section> sections;
    final Map<SectionKey, List<Section>> index;
    private final Map<ChunkPos, int[]> footprint;

    private ChaosStructure(int radius, String[] palette, String[] parts, List<Section> sections) {
        this.radius = radius;
        this.palette = palette;
        this.parts = parts;
        this.sections = List.copyOf(sections);
        var indexed = new HashMap<SectionKey, List<Section>>();
        for (Section section : sections)
            indexed.computeIfAbsent(new SectionKey(section.x, section.y, section.z), ignored -> new ArrayList<>()).add(section);
        indexed.replaceAll((key, value) -> List.copyOf(value));
        this.index = Map.copyOf(indexed);
        var columns = new HashMap<ChunkPos, int[]>();
        for (var section : sections) {
            int[] rows = columns.computeIfAbsent(new ChunkPos(section.x, section.z), unused -> new int[16]);
            for (int entry : section.entries) {
                int cell = Section.cell(entry);
                rows[cell >> 4 & 15] |= 1 << (cell & 15);
            }
        }
        footprint = Map.copyOf(columns);
    }

    static ChaosStructure load(String size) throws IOException {
        var layout = OrbitalLayout.find(size);
        if (layout != null) {
            var grid = GTStructureResources.load(layout.resource, null);
            var metadata = grid.metadata();
            var offset = metadata.getAsJsonArray("origin");
            var controller = metadata.getAsJsonArray("controller");
            if (offset == null || controller == null || offset.size() != 3 || controller.size() != 3)
                throw new IOException("Orbital GTBSS controller metadata missing");
            var anchor = new BlockPos(exactInt(controller.get(0), "controller.x") - exactInt(offset.get(0), "origin.x"),
                    exactInt(controller.get(1), "controller.y") - exactInt(offset.get(1), "origin.y"),
                    exactInt(controller.get(2), "controller.z") - exactInt(offset.get(2), "origin.z"));
            if (!anchor.equals(layout.controller())) throw new IOException("Orbital anchor does not match " + layout.resource);
            return readOrbitalGrid(grid);
        }
        var packed = ChaosResources.member(ChaosResources.preset(size));
        if (packed.isPresent()) return read(new ByteArrayInputStream(ChaosResources.restoreStructure(packed.get())));
        String resource = "/assets/gt_shanhai/chaos/" + size + ".cts";
        try (InputStream input = ChaosStructure.class.getResourceAsStream(resource)) {
            if (input == null) throw new IOException("Missing " + resource);
            return read(input);
        }
    }

    /**
     * GTBSS preserves the predicate grid. Link it to the sparse stage/section order used by construction.
     */
    static ChaosStructure readOrbitalGrid(GTStructure grid) throws IOException {
        var metadata = grid.metadata();
        var origin = metadata.getAsJsonArray("origin");
        if (origin == null || origin.size() != 3) throw new IOException("Missing orbital GTBSS origin");
        int[] dimensions = {grid.width(), grid.height(), grid.depth()};
        var offsets = new int[3];
        int radius = 0;
        for (int axis = 0; axis < dimensions.length; axis++) {
            offsets[axis] = exactInt(origin.get(axis), "origin");
            if (offsets[axis] < 0 || offsets[axis] >= dimensions[axis])
                throw new IOException("Orbital GTBSS origin is outside the grid");
            radius = Math.max(radius, Math.max(offsets[axis], dimensions[axis] - 1 - offsets[axis]));
        }
        if (radius < 1 || radius > 256 || exactInt(metadata.get("DataVersion"), "DataVersion") != 3465)
            throw new IOException("Invalid orbital GTBSS dimensions or data version");

        var predicates = metadata.getAsJsonObject("predicates");
        var blocks = metadata.getAsJsonObject("palette");
        if (predicates == null || blocks == null) throw new IOException("Missing orbital GTBSS predicates or palette");

        var stages = new byte[Character.MAX_VALUE + 1];
        var entries = new int[stages.length];
        var materials = new LinkedHashMap<String, Integer>();
        var parts = new LinkedHashMap<String, Integer>();
        for (var definition : predicates.entrySet()) {
            String symbol = definition.getKey();
            if (symbol.length() != 1 || !definition.getValue().isJsonObject())
                throw new IOException("Invalid orbital GTBSS predicate symbol");
            var predicate = definition.getValue().getAsJsonObject();
            var type = string(predicate, "type");
            int stage = type.equals("any") ? 0 : exactInt(predicate.get("stage"), "stage");
            int material = 0;
            switch (type) {
                case "any" -> {
                    if (blocks.has(symbol)) throw new IOException("Orbital wildcard has a block state");
                }
                case "air" -> {
                    if (stage != CLEARANCE || !blockState(blocks, symbol).equals("minecraft:air"))
                        throw new IOException("Invalid orbital air predicate");
                }
                case "block" -> {
                    String state = blockState(blocks, symbol);
                    if (stage < 1 || stage >= CLEARANCE || state.equals("minecraft:air"))
                        throw new IOException("Invalid orbital block predicate");
                    material = materials.computeIfAbsent(state, ignored -> materials.size() + 1);
                }
                default -> throw new IOException("Unknown orbital predicate " + type);
            }
            int part = stage == 0 ? 0 : parts.computeIfAbsent(string(predicate, "module"), ignored -> parts.size());
            if (material > 255 || part > 4095) throw new IOException("Orbital GTBSS palette exceeds construction limits");
            int index = symbol.charAt(0);
            // -1 distinguishes explicitly ignored cells from a missing predicate.
            stages[index] = (byte) (stage == 0 ? -1 : stage);
            entries[index] = material << 12 | part << 20;
        }

        var groups = new TreeMap<GroupKey, IntArrayList>(Comparator.comparingInt(GroupKey::stage)
                .thenComparingInt(GroupKey::x).thenComparingInt(GroupKey::z).thenComparingInt(GroupKey::y));
        for (int z = 0; z < grid.depth(); z++) {
            int worldZ = z - offsets[2];
            for (int y = 0; y < grid.height(); y++) {
                int worldY = y - offsets[1];
                String row = grid.row(z, y);
                for (int x = 0; x < row.length(); x++) {
                    char symbol = row.charAt(x);
                    int stage = stages[symbol];
                    if (stage == -1) continue;
                    if (stage == 0) throw new IOException("Missing orbital predicate for symbol " + symbol);
                    int worldX = x - offsets[0];
                    int cell = (worldY & 15) << 8 | (worldZ & 15) << 4 | (worldX & 15);
                    var group = new GroupKey(stage, worldX >> 4, worldY >> 4, worldZ >> 4);
                    groups.computeIfAbsent(group, ignored -> new IntArrayList()).add(entries[symbol] | cell);
                }
            }
        }
        var sections = new ArrayList<Section>(groups.size());
        for (var entry : groups.entrySet()) {
            var group = entry.getKey();
            var cells = entry.getValue();
            cells.unstableSort((int a, int b) -> Integer.compare(Section.cell(a), Section.cell(b)));
            sections.add(new Section(group.stage, group.x, group.y, group.z, cells.toIntArray()));
        }
        if (sections.isEmpty()) throw new IOException("Empty orbital GTBSS construction");
        return new ChaosStructure(radius, materials.keySet().toArray(String[]::new),
                parts.keySet().toArray(String[]::new), sections);
    }

    private static String blockState(JsonObject palette, String symbol) throws IOException {
        var value = palette.get(symbol);
        if (value == null || !value.isJsonObject()) throw new IOException("Missing orbital block state " + symbol);
        var block = value.getAsJsonObject();
        String name = string(block, "Name");
        var properties = block.get("Properties");
        if (properties == null) return name;
        if (!properties.isJsonObject()) throw new IOException("Invalid orbital block state properties");
        var pairs = new StringJoiner(",", name + "[", "]");
        for (String key : properties.getAsJsonObject().keySet())
            pairs.add(key + "=" + string(properties.getAsJsonObject(), key));
        return pairs.toString();
    }

    private static String string(JsonObject object, String key) throws IOException {
        var value = object.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()
                || value.getAsString().isBlank())
            throw new IOException("Invalid orbital GTBSS string " + key);
        return value.getAsString();
    }

    private static int exactInt(JsonElement value, String key) throws IOException {
        if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
            try {
                return value.getAsBigDecimal().intValueExact();
            } catch (ArithmeticException error) {
                throw new IOException("Invalid orbital GTBSS integer " + key, error);
            }
        }
        throw new IOException("Missing orbital GTBSS integer " + key);
    }

    static ChaosStructure read(InputStream input) throws IOException {
        var probe = new PushbackInputStream(input, 2);
        byte[] prefix = probe.readNBytes(2);
        probe.unread(prefix);
        boolean gzip = prefix.length == 2 && prefix[0] == (byte) 0x1f && prefix[1] == (byte) 0x8b;
        try (InputStream contents = gzip ? new GZIPInputStream(probe) : probe) {
            byte[] bytes = contents.readNBytes(MAX_ARCHIVE_SIZE + 1);
            if (bytes.length <= 32 || bytes.length > MAX_ARCHIVE_SIZE) throw new IOException("Invalid CTS length");
            int length = bytes.length - 32;
            try {
                MessageDigest sha = MessageDigest.getInstance("SHA-256");
                sha.update(bytes, 0, length);
                if (!MessageDigest.isEqual(sha.digest(), Arrays.copyOfRange(bytes, length, bytes.length)))
                    throw new IOException("CTS checksum mismatch");
            } catch (NoSuchAlgorithmException impossible) {
                throw new AssertionError(impossible);
            }
            return decode(new DataInputStream(new ByteArrayInputStream(bytes, 0, length)));
        }
    }

    private static ChaosStructure decode(DataInputStream reader) throws IOException {
        if (reader.readInt() != MAGIC) throw new IOException("Unsupported CTS format");
        int radius = reader.readUnsignedShort();
        if (radius < 1 || radius > 256 || reader.readInt() != 3465) throw new IOException("Invalid CTS dimensions or data version");
        String[] palette = readStrings(reader, 255);
        String[] parts = readStrings(reader, 4096);
        int count = reader.readInt();
        if (count < 1 || count > 100_000) throw new IOException("Invalid CTS section count");
        List<Section> sections = new ArrayList<>(count);
        var used = new HashMap<SectionKey, java.util.BitSet>();
        for (int i = 0; i < count; i++) {
            int stage = reader.readUnsignedByte();
            int x = reader.readShort(), y = reader.readShort(), z = reader.readShort();
            int size = reader.readUnsignedShort();
            if (stage < 1 || stage > CLEARANCE || size < 1 || size > 4096) throw new IOException("Invalid CTS group");
            int[] entries = new int[size];
            var sectionCells = used.computeIfAbsent(new SectionKey(x, y, z), key -> new java.util.BitSet(4096));
            for (int j = 0; j < size; j++) {
                int cell = reader.readUnsignedShort(), material = reader.readUnsignedByte(), part = reader.readUnsignedShort();
                if (cell >= 4096 || material > palette.length || part >= parts.length || (material == 0) != (stage == CLEARANCE)
                        || !within(x, cell & 15, radius) || !within(y, cell >> 8, radius)
                        || !within(z, (cell >> 4) & 15, radius) || sectionCells.get(cell))
                    throw new IOException("Invalid or duplicate CTS cell");
                sectionCells.set(cell);
                entries[j] = cell | material << 12 | part << 20;
            }
            sections.add(new Section(stage, x, y, z, entries));
        }
        if (reader.read() != -1) throw new IOException("Unexpected trailing CTS data");
        return new ChaosStructure(radius, palette, parts, sections);
    }

    private static boolean within(int section, int cell, int radius) {
        return Math.abs(section * 16 + cell) <= radius;
    }

    private static String[] readStrings(DataInputStream reader, int max) throws IOException {
        int count = reader.readUnsignedShort();
        if (count < 1 || count > max) throw new IOException("Invalid CTS string count");
        var strings = new String[count];
        for (int i = 0; i < count; i++) {
            int length = reader.readUnsignedShort();
            if (length < 1 || length > 1024) throw new IOException("Invalid CTS string length");
            byte[] bytes = reader.readNBytes(length);
            if (bytes.length != length) throw new IOException("Truncated CTS string");
            strings[i] = new String(bytes, StandardCharsets.UTF_8);
        }
        return strings;
    }
}
