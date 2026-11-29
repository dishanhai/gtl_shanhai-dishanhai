package com.dishanhai.gt_shanhai.api.structure;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** GTBSS compiler and reader. Depends on Gson and the JDK only. */
public final class GTStructureBinary {
    public static final String EXTENSION = ".gtstructure.bin";
    public static final int VERSION = 1;
    public static final int ABI = 1;
    public static final int MAX_SOURCE_BYTES = 64 * 1024 * 1024;
    private static final int MAX_SECTION_BYTES = MAX_SOURCE_BYTES;
    static final int MAX_BINARY_BYTES = 2 * MAX_SECTION_BYTES + 2048;
    private static final int MAX_AXIS = 65536;
    private static final int MAX_ROWS = 1 << 20;
    private static final long MAX_POSITIONS = 64L * 1024 * 1024;
    private static final int MAX_METADATA_BYTES = 1024 * 1024;
    private static final int METADATA = 1, GRID = 2, REGION_GRID = 3;
    private static final int MAX_REGIONS = 32768;
    private static final int RAW = 0, PACKED = 1, RLE = 2, SPARSE = 3, BITMAP = 4;
    private static final int MAGIC = 0x53425447; // GTBS

    private GTStructureBinary() {}

    public enum Compression { NONE, DEFLATE, AUTO }

    public static byte[] fingerprint(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public static GTStructure parse(byte[] source) throws IOException {
        if (source.length > MAX_SOURCE_BYTES) throw invalid("JSON byte budget");
        return parse(new InputStreamReader(new ByteArrayInputStream(source), StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)));
    }

    // Stream the grid so a second DOM copy of millions of cell symbols is never needed.
    public static GTStructure parse(Reader source) throws IOException {
        var json = new JsonReader(source);
        var metadata = new JsonObject();
        var rows = new HashMap<String, String>();
        var uniqueLayers = new HashMap<List<String>, List<String>>();
        var layers = new ArrayList<List<String>>();
        int width = 0, height = 0;
        long chars = 0, uniqueRowBytes = 0, uniqueLayerBytes = 0;
        boolean sawGrid = false;
        try {
            json.beginObject();
            while (json.hasNext()) {
                String key = json.nextName();
                if (!key.equals("aisles")) {
                    if (metadata.has(key)) throw invalid("duplicate field at " + json.getPath());
                    metadata.add(key, JsonParser.parseReader(json));
                    continue;
                }
                if (sawGrid) throw invalid("duplicate aisles");
                sawGrid = true;
                json.beginArray();
                while (json.hasNext()) {
                    var layer = new ArrayList<String>();
                    json.beginArray();
                    while (json.hasNext()) {
                        String path = json.getPath();
                        if (json.peek() != JsonToken.STRING) throw invalid("expected row string at " + path);
                        String row = json.nextString();
                        if (width == 0) width = row.length();
                        if (width == 0 || width > MAX_AXIS || row.length() != width)
                            throw invalid("incorrect row width at " + path);
                        chars += row.length();
                        if (chars > MAX_POSITIONS || layer.size() >= MAX_AXIS
                                || (long) layers.size() * height + layer.size() >= MAX_ROWS) {
                            throw invalid("grid budget at " + path);
                        }
                        String existing = rows.putIfAbsent(row, row);
                        if (existing == null) uniqueRowBytes += 48L + width * 2L;
                        layer.add(existing == null ? row : existing);
                    }
                    json.endArray();
                    if (layers.isEmpty()) height = layer.size();
                    if (height == 0 || layer.size() != height || layers.size() >= MAX_AXIS) {
                        throw invalid("incorrect layer height at z=" + layers.size());
                    }
                    List<String> immutable = List.copyOf(layer);
                    List<String> existing = uniqueLayers.putIfAbsent(immutable, immutable);
                    if (existing == null) uniqueLayerBytes += 32L + 8L * height;
                    layers.add(existing == null ? immutable : existing);
                }
                json.endArray();
            }
            json.endObject();
            if (json.peek() != JsonToken.END_DOCUMENT) throw invalid("trailing JSON");
            byte[] metadataBytes = metadata.toString().getBytes(StandardCharsets.UTF_8);
            if (metadataBytes.length > MAX_METADATA_BYTES) throw invalid("metadata byte budget");
            verifyDimensions(metadata, width, height, layers.size());
            return new GTStructure(metadata, layers, width,
                    metadataBytes.length * 4L + uniqueRowBytes + uniqueLayerBytes + 8L * layers.size());
        } catch (RuntimeException error) {
            throw new IOException("Invalid structure JSON at " + json.getPath(), error);
        }
    }

    public static byte[] compile(byte[] source) throws IOException {
        return encode(parse(source), fingerprint(source), Compression.AUTO);
    }

    public static byte[] encode(GTStructure layout, byte[] fingerprint, Compression compression) {
        if (fingerprint.length != 32) throw new IllegalArgumentException("Expected SHA-256 source fingerprint");
        byte[] metadata = layout.metadataForEncoding().toString().getBytes(StandardCharsets.UTF_8);
        var sections = List.of(section(METADATA, metadata, compression),
                section(GRID, encodeGrid(layout), compression));
        var header = new Writer();
        header.littleInt(MAGIC);
        header.write(VERSION);
        header.write(ABI);
        header.write(0); // Required feature flags
        header.writeBytes(fingerprint);
        header.varInt(sections.size());
        for (var section : sections) {
            header.write(section.id);
            header.write(section.codec);
            header.varInt(section.plainLength);
            header.varInt(section.bytes.length);
        }
        for (var section : sections) header.writeBytes(section.bytes);
        byte[] body = header.toByteArray();
        header.littleInt(checksum(body, body.length));
        return header.toByteArray();
    }

    public static GTStructure decode(byte[] bytes, byte[] expectedFingerprint) throws IOException {
        if (bytes.length < 44 || bytes.length > MAX_BINARY_BYTES) throw invalid("file size");
        var input = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (input.getInt() != MAGIC || octet(input) != VERSION || octet(input) != ABI || octet(input) != 0) {
            throw invalid("magic, format, ABI or features");
        }
        byte[] fingerprint = new byte[32];
        input.get(fingerprint);
        if (expectedFingerprint != null && !Arrays.equals(fingerprint, expectedFingerprint)) {
            throw invalid("source fingerprint mismatch");
        }
        int limit = bytes.length - Integer.BYTES;
        if (input.getInt(limit) != checksum(bytes, limit)) throw invalid("checksum mismatch");
        input.limit(limit);
        int count = bounded(input, 32, "section count");
        int[] ids = new int[count], codecs = new int[count], plain = new int[count], stored = new int[count];
        for (int i = 0; i < count; i++) {
            ids[i] = octet(input);
            codecs[i] = octet(input);
            plain[i] = bounded(input, MAX_SECTION_BYTES, "expanded section size");
            stored[i] = bounded(input, MAX_SECTION_BYTES, "stored section size");
        }
        ByteBuffer grid = null;
        boolean regional = false;
        JsonObject metadata = null;
        int metadataLength = 0;
        for (int i = 0; i < count; i++) {
            if (stored[i] > input.remaining()) throw invalid("truncated section");
            var data = input.slice(input.position(), stored[i]).order(ByteOrder.LITTLE_ENDIAN);
            input.position(input.position() + stored[i]);
            if (ids[i] == METADATA && metadata == null && plain[i] <= MAX_METADATA_BYTES) {
                var decoded = decompress(data, plain[i], codecs[i]);
                try {
                    String text = StandardCharsets.UTF_8.newDecoder().decode(decoded).toString();
                    metadata = JsonParser.parseString(text).getAsJsonObject();
                } catch (RuntimeException error) {
                    throw new IOException("Invalid GTBSS metadata", error);
                }
                metadataLength = plain[i];
            } else if ((ids[i] == GRID || ids[i] == REGION_GRID) && grid == null) {
                grid = decompress(data, plain[i], codecs[i]);
                regional = ids[i] == REGION_GRID;
            } else if ((ids[i] & 128) == 0) {
                throw invalid("unknown, duplicate or oversized required section");
            }
        }
        if (input.hasRemaining() || metadata == null || grid == null) throw invalid("section directory");
        return decodeGrid(grid, metadata, metadataLength, regional);
    }

    private static byte[] encodeGrid(GTStructure layout) {
        var rowIds = new LinkedHashMap<String, Integer>();
        var layerIds = new LinkedHashMap<List<String>, Integer>();
        var palette = new TreeSet<Character>();
        for (int z = 0; z < layout.depth(); z++) {
            var layer = layout.layer(z);
            if (layerIds.putIfAbsent(layer, layerIds.size()) != null) continue;
            for (String row : layer) {
                if (rowIds.putIfAbsent(row, rowIds.size()) != null) continue;
                for (int x = 0; x < row.length(); x++) palette.add(row.charAt(x));
            }
        }
        int[] symbols = new int[65536];
        var out = new Writer();
        out.varInt(layout.width());
        out.varInt(layout.height());
        out.varInt(layout.depth());
        out.varInt(palette.size());
        int id = 0;
        for (char symbol : palette) {
            symbols[symbol] = id++;
            out.write(symbol);
            out.write(symbol >>> 8);
        }
        int bits = bitsFor(palette.size());
        out.varInt(rowIds.size());
        var indexes = new int[layout.width()];
        var frequencies = new int[palette.size()];
        for (String row : rowIds.keySet()) {
            for (int x = 0; x < row.length(); x++) {
                indexes[x] = symbols[row.charAt(x)];
                frequencies[indexes[x]]++;
            }
            writeRow(out, indexes, frequencies, bits);
            for (int index : indexes) frequencies[index] = 0;
        }
        out.varInt(layerIds.size());
        int[] rowRefs = new int[layout.height()];
        for (var layer : layerIds.keySet()) {
            for (int y = 0; y < rowRefs.length; y++) rowRefs[y] = rowIds.get(layer.get(y));
            writeReferences(out, rowRefs, rowIds.size());
        }
        int[] layerRefs = new int[layout.depth()];
        for (int z = 0; z < layerRefs.length; z++) layerRefs[z] = layerIds.get(layout.layer(z));
        writeReferences(out, layerRefs, layerIds.size());
        return out.toByteArray();
    }

    private static void writeRow(Writer out, int[] values, int[] frequencies, int bits) {
        int defaultId = values[0];
        for (int index : values) {
            if (frequencies[index] > frequencies[defaultId]) defaultId = index;
        }
        var packed = new Writer();
        packed.write(bits == 8 ? RAW : frequencies.length == 2 ? BITMAP : PACKED);
        writePacked(packed, values, bits);
        var best = smaller(packed, runs(values));
        int changes = values.length - frequencies[defaultId];
        if (changes < values.length / 2) {
            var sparse = new Writer();
            sparse.write(SPARSE);
            sparse.varInt(defaultId);
            sparse.varInt(changes);
            int previous = -1;
            for (int x = 0; x < values.length; x++) {
                if (values[x] == defaultId) continue;
                sparse.varInt(x - previous);
                sparse.varInt(values[x]);
                previous = x;
            }
            best = smaller(best, sparse);
        }
        out.writeBytes(best.toByteArray());
    }

    private static void writeReferences(Writer out, int[] values, int count) {
        var packed = new Writer();
        packed.write(PACKED);
        writePacked(packed, values, bitsFor(count));
        out.writeBytes(smaller(packed, runs(values)).toByteArray());
    }

    private static Writer runs(int[] values) {
        var rle = new Writer();
        rle.write(RLE);
        int start = 0;
        while (start < values.length) {
            int end = start + 1;
            while (end < values.length && values[start] == values[end]) end++;
            rle.varInt(end - start);
            rle.varInt(values[start]);
            start = end;
        }
        return rle;
    }

    private static Writer smaller(Writer first, Writer second) {
        return second.size() < first.size() ? second : first;
    }

    private static int bitsFor(int count) {
        return Integer.SIZE - Integer.numberOfLeadingZeros(count - 1);
    }

    private static void writePacked(Writer out, int[] values, int bits) {
        if (bits == 0) return;
        int pending = 0, size = 0;
        for (int value : values) {
            pending |= value << size;
            size += bits;
            while (size >= 8) {
                out.write(pending);
                pending >>>= 8;
                size -= 8;
            }
        }
        if (size != 0) out.write(pending);
    }

    private static GTStructure decodeGrid(ByteBuffer in, JsonObject metadata, int metadataLength,
            boolean regional) throws IOException {
        int width = positive(in, MAX_AXIS, "width"), height = positive(in, MAX_AXIS, "height");
        int depth = positive(in, MAX_AXIS, "depth");
        if ((long) height * depth > MAX_ROWS || (long) width * height * depth > MAX_POSITIONS)
            throw invalid("grid budget");
        verifyDimensions(metadata, width, height, depth);
        int count = positive(in, 65536, "palette size");
        var palette = new char[count];
        for (int i = 0; i < count; i++) {
            palette[i] = (char) (octet(in) | octet(in) << 8);
            if (i > 0 && palette[i - 1] >= palette[i]) throw invalid("palette order");
        }
        int regionWidth = regional ? positive(in, 32, "region width") : 1;
        char[] regions = regional ? readRegions(in, palette, regionWidth) : null;
        int regionsPerRow = (width + regionWidth - 1) / regionWidth;
        int rowCount = positive(in, height * depth, "row dictionary size");
        var rows = new String[rowCount];
        var chars = new char[width];
        var values = new int[regional ? regionsPerRow : width];
        for (int i = 0; i < rowCount; i++) {
            if (regions == null) {
                readValues(in, values, count, true);
                for (int x = 0; x < width; x++) chars[x] = palette[values[x]];
            } else {
                readValues(in, values, regions.length / regionWidth, false);
                for (int tile = 0; tile < regionsPerRow; tile++) {
                    int x = tile * regionWidth;
                    System.arraycopy(regions, values[tile] * regionWidth, chars, x,
                            Math.min(regionWidth, width - x));
                }
            }
            rows[i] = new String(chars);
        }
        int layerCount = positive(in, depth, "layer dictionary size");
        var uniqueLayers = new ArrayList<List<String>>(layerCount);
        var rowRefs = new int[height];
        for (int i = 0; i < layerCount; i++) {
            readValues(in, rowRefs, rowCount, false);
            var layer = new String[height];
            for (int y = 0; y < height; y++) layer[y] = rows[rowRefs[y]];
            uniqueLayers.add(List.of(layer));
        }
        var layerRefs = new int[depth];
        readValues(in, layerRefs, layerCount, false);
        var layers = new ArrayList<List<String>>(depth);
        for (int ref : layerRefs) layers.add(uniqueLayers.get(ref));
        if (in.hasRemaining()) throw invalid("trailing grid bytes");
        return new GTStructure(metadata, layers, width,
                4L * metadataLength + rowCount * (48L + width * 2L)
                        + layerCount * (32L + height * 8L) + depth * 8L);
    }

    private static char[] readRegions(ByteBuffer in, char[] palette, int width) throws IOException {
        int regionCount = positive(in, MAX_REGIONS, "region dictionary size");
        char[] regions = new char[regionCount * width];
        int bits = bitsFor(palette.length);
        int[] values = new int[width];
        for (int i = 0; i < regions.length; i += width) {
            readPacked(in, values, palette.length, bits);
            for (int x = 0; x < width; x++) regions[i + x] = palette[values[x]];
        }
        return regions;
    }

    private static void readValues(ByteBuffer in, int[] values, int count, boolean row) throws IOException {
        switch (octet(in)) {
            case RAW -> {
                if (!row || count > 256) throw invalid("raw palette size");
                for (int x = 0; x < values.length; x++) values[x] = checkedId(octet(in), count);
            }
            case PACKED -> readPacked(in, values, count, bitsFor(count));
            case BITMAP -> {
                if (!row || count != 2) throw invalid("bitmap palette size");
                readPacked(in, values, count, 1);
            }
            case RLE -> {
                int x = 0;
                while (x < values.length) {
                    int end = x + positive(in, values.length - x, "run length");
                    Arrays.fill(values, x, end, bounded(in, count - 1, "run index"));
                    x = end;
                }
            }
            case SPARSE -> {
                if (!row) throw invalid("sparse reference array");
                Arrays.fill(values, bounded(in, count - 1, "sparse default index"));
                int changed = bounded(in, values.length, "sparse count");
                int x = -1;
                for (int i = 0; i < changed; i++) {
                    x += positive(in, values.length - 1 - x, "sparse delta");
                    values[x] = bounded(in, count - 1, "sparse index");
                }
            }
            default -> throw invalid("unknown grid encoding");
        }
    }

    private static void readPacked(ByteBuffer in, int[] values, int count, int bits) throws IOException {
        int pending = 0, size = 0, mask = (1 << bits) - 1;
        for (int x = 0; x < values.length; x++) {
            while (size < bits) {
                pending |= octet(in) << size;
                size += 8;
            }
            values[x] = checkedId(pending & mask, count);
            size -= bits;
            pending >>>= bits;
        }
        if (pending != 0) throw invalid("nonzero bit padding");
    }

    private static void verifyDimensions(JsonObject metadata, int width, int height, int depth) throws IOException {
        try {
            var size = metadata.getAsJsonArray("size");
            if (metadata.has("aisles") || metadata.get("format_version").getAsBigDecimal().intValueExact() != 1
                    || size.size() != 3 || width <= 0 || height <= 0 || depth <= 0
                    || size.get(0).getAsBigDecimal().intValueExact() != width
                    || size.get(1).getAsBigDecimal().intValueExact() != height
                    || size.get(2).getAsBigDecimal().intValueExact() != depth) throw invalid("version or size mismatch");
        } catch (RuntimeException error) {
            throw new IOException("Invalid structure format_version or size", error);
        }
    }

    private record Section(int id, int codec, int plainLength, byte[] bytes) {}

    private static Section section(int id, byte[] bytes, Compression compression) {
        if (compression != Compression.NONE) {
            byte[] compressed = deflate(bytes, compression == Compression.AUTO ? Deflater.BEST_SPEED : Deflater.BEST_COMPRESSION);
            if (compression == Compression.DEFLATE || compressed.length + 32 < bytes.length)
                return new Section(id, 1, bytes.length, compressed);
        }
        return new Section(id, 0, bytes.length, bytes);
    }

    static byte[] deflate(byte[] bytes, int level) {
        var deflater = new Deflater(level, true);
        try {
            deflater.setInput(bytes);
            deflater.finish();
            var out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer));
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private static ByteBuffer decompress(ByteBuffer input, int length, int codec) throws IOException {
        if (codec == 0 && input.remaining() == length) return input;
        if (codec != 1) throw invalid("section compression");
        var inflater = new Inflater(true);
        try {
            inflater.setInput(input);
            byte[] output = new byte[length];
            int written = inflater.inflate(output);
            if (written != length || !inflater.finished() || input.hasRemaining()) throw invalid("compressed section length");
            return ByteBuffer.wrap(output).order(ByteOrder.LITTLE_ENDIAN);
        } catch (DataFormatException error) {
            throw new IOException("Invalid GTBSS Deflate section", error);
        } finally {
            inflater.end();
        }
    }

    private static int checksum(byte[] bytes, int length) {
        var crc = new CRC32();
        crc.update(bytes, 0, length);
        return (int) crc.getValue();
    }

    private static int octet(ByteBuffer in) throws IOException {
        if (!in.hasRemaining()) throw invalid("truncated input");
        return in.get() & 255;
    }

    private static int positive(ByteBuffer in, int max, String field) throws IOException {
        int value = bounded(in, max, field);
        if (value == 0) throw invalid(field);
        return value;
    }

    private static int bounded(ByteBuffer in, int max, String field) throws IOException {
        long value = 0;
        for (int shift = 0; shift <= 28; shift += 7) {
            int next = octet(in);
            value |= (long) (next & 127) << shift;
            if ((next & 128) == 0) {
                if (value > max || (shift > 0 && next == 0)) throw invalid(field);
                return (int) value;
            }
        }
        throw invalid(field);
    }

    private static int checkedId(int id, int count) throws IOException {
        if (id >= count) throw invalid("palette or dictionary index");
        return id;
    }

    private static IOException invalid(String reason) {
        return new IOException("Invalid GTBSS: " + reason);
    }

    private static final class Writer extends ByteArrayOutputStream {
        void varInt(int value) {
            while (value > 127) {
                write(value | 128);
                value >>>= 7;
            }
            write(value);
        }

        void littleInt(int value) {
            for (int shift = 0; shift < 32; shift += 8) write(value >>> shift);
        }

    }
}
