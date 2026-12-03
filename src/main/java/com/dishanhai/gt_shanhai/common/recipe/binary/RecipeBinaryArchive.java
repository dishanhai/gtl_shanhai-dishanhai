package com.dishanhai.gt_shanhai.common.recipe.binary;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.internal.LazilyParsedNumber;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;

/** Registry-independent archive, shared by the build tool and loader. */
public final class RecipeBinaryArchive {
    public static final int MAX_ARCHIVE = 16 * 1024 * 1024;
    public static final int MAX_SOURCE_CHARS = 128 * 1024;
    private static final int MAGIC = 0x47545242; // GTRB
    private static final int VERSION = 1;
    private static final int HEADER = 24;
    private static final int DIGEST = 32;
    private static final int ENTRY = 6 * Integer.BYTES + DIGEST;
    private static final int MAX_RECORDS = 32_768;
    private static final int MAX_STRINGS = 131_072;
    private static final int MAX_STRING_BYTES = 16_384;
    private static final int MAX_NODES = 16_384;
    private static final int MAX_DEPTH = 32;

    private final ByteBuffer bytes;
    private final String[] strings;
    private final Map<String, Record> records;

    private RecipeBinaryArchive(ByteBuffer bytes, String[] strings, Map<String, Record> records) {
        this.bytes = bytes;
        this.strings = strings;
        this.records = records;
    }

    public record Source(String id, String origin, String serializer, String machineType, byte[] digest, JsonObject json) {}
    public record Record(String id, String origin, String serializer, String machineType, byte[] digest, int start, int end) {
        public boolean matches(byte[] candidate) { return Arrays.equals(digest, candidate); }
    }

    public Record find(String id) { return records.get(id); }
    public int size() { return records.size(); }
    public java.util.Collection<Record> records() { return records.values(); }

    public JsonObject read(Record record) throws IOException {
        ByteBuffer input = bytes.duplicate().position(record.start()).limit(record.end());
        JsonElement tree = readValue(input, 0, new int[]{MAX_NODES});
        if (input.hasRemaining() || !(tree instanceof JsonObject object)) throw invalid("record payload");
        return object;
    }

    public void verify() throws IOException {
        for (Record record : records.values()) read(record);
    }

    public static byte[] fingerprint(String source) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public static byte[] readBytes(InputStream input) throws IOException {
        byte[] bytes = input.readNBytes(MAX_ARCHIVE + 1);
        if (bytes.length > MAX_ARCHIVE) throw invalid("archive size");
        return bytes;
    }

    public static RecipeBinaryArchive decode(byte[] encoded, String version) throws IOException {
        return decode(encoded, version, RecipeBinaryArchive::checksum);
    }

    public static RecipeBinaryArchive decode(byte[] encoded, String version, Checksum checksum) throws IOException {
        if (encoded.length < HEADER + 4 || encoded.length > MAX_ARCHIVE) throw invalid("archive size");
        ByteBuffer file = ByteBuffer.wrap(encoded).asReadOnlyBuffer();
        if (file.getInt() != MAGIC || file.getInt() != VERSION) throw invalid("protocol version");
        int directory = file.getInt();
        int payload = file.getInt();
        int count = file.getInt();
        int poolCount = file.getInt();
        int end = encoded.length - Integer.BYTES;
        if (directory < HEADER || directory > end || count < 0 || count > MAX_RECORDS
                || payload != directory + count * ENTRY || payload > end || poolCount < 1 || poolCount > MAX_STRINGS
                || poolCount > (directory - HEADER) / 2) throw invalid("section directory");
        if (checksum.value(encoded, end) != file.getInt(end)) throw invalid("checksum");

        String[] strings = new String[poolCount];
        file.limit(directory);
        var utf8 = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT);
        for (int index = 0; index < strings.length; index++) {
            int size = readIndex(file, MAX_STRING_BYTES + 1);
            if (size > file.remaining()) throw invalid("string size");
            ByteBuffer slice = file.slice().limit(size);
            strings[index] = utf8.decode(slice).toString();
            file.position(file.position() + size);
        }
        if (file.hasRemaining()) throw invalid("string pool boundary");
        if (!strings[0].equals(version)) throw invalid("adapter/dependency version");

        file.limit(end);
        int next = payload;
        Map<String, Record> records = new HashMap<>();
        for (int index = 0; index < count; index++) {
            String id = poolEntry(strings, file.getInt());
            String source = poolEntry(strings, file.getInt());
            String serializer = poolEntry(strings, file.getInt());
            String machineType = poolEntry(strings, file.getInt());
            int start = file.getInt();
            int length = file.getInt();
            byte[] digest = new byte[DIGEST];
            file.get(digest);
            if (start != next || length < 1 || length > end - start) throw invalid("record offset/length");
            next = start + length;
            if (records.put(id, new Record(id, source, serializer, machineType, digest, start, next)) != null) {
                throw invalid("duplicate recipe ID");
            }
        }
        if (next != end) throw invalid("payload boundary");
        return new RecipeBinaryArchive(file, strings, records);
    }

    public static byte[] encode(Map<String, Source> sources, String version) throws IOException {
        return encode(sources, version, RecipeBinaryArchive::checksum);
    }

    public static byte[] encode(Map<String, Source> sources, String version, Checksum checksum) throws IOException {
        if (sources.size() > MAX_RECORDS) throw invalid("record count");
        Map<String, Integer> pool = new LinkedHashMap<>();
        poolIndex(pool, version);
        var directory = new ByteArrayOutputStream();
        var offsets = new DataOutputStream(directory);
        var payload = new ByteArrayOutputStream();
        for (Source source : new TreeMap<>(sources).values()) {
            offsets.writeInt(poolIndex(pool, source.id()));
            offsets.writeInt(poolIndex(pool, source.origin()));
            offsets.writeInt(poolIndex(pool, source.serializer()));
            offsets.writeInt(poolIndex(pool, source.machineType()));
            int start = payload.size();
            writeValue(payload, pool, source.json(), 0, new int[]{MAX_NODES});
            offsets.writeInt(start);
            offsets.writeInt(payload.size() - start);
            if (source.digest().length != DIGEST || payload.size() > MAX_ARCHIVE) throw invalid("payload budget");
            offsets.write(source.digest());
        }
        var strings = new ByteArrayOutputStream();
        var utf8 = StandardCharsets.UTF_8.newEncoder();
        for (String string : pool.keySet()) {
            if (!utf8.canEncode(string)) throw invalid("invalid UTF-16 string");
            byte[] bytes = string.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_STRING_BYTES || strings.size() > MAX_ARCHIVE - bytes.length - 5) throw invalid("string budget");
            writeIndex(strings, bytes.length);
            strings.writeBytes(bytes);
        }
        int directoryStart = HEADER + strings.size();
        int payloadStart = directoryStart + directory.size();
        int total = payloadStart + payload.size() + Integer.BYTES;
        if (total > MAX_ARCHIVE) throw invalid("archive size");

        var file = new ByteArrayOutputStream(total);
        var output = new DataOutputStream(file);
        output.writeInt(MAGIC);
        output.writeInt(VERSION);
        output.writeInt(directoryStart);
        output.writeInt(payloadStart);
        output.writeInt(sources.size());
        output.writeInt(pool.size());
        strings.writeTo(file);
        ByteBuffer entries = ByteBuffer.wrap(directory.toByteArray());
        for (int index = 0; index < sources.size(); index++) {
            for (int field = 0; field < 4; field++) output.writeInt(entries.getInt());
            output.writeInt(payloadStart + entries.getInt());
            output.writeInt(entries.getInt());
            file.write(entries.array(), entries.position(), DIGEST);
            entries.position(entries.position() + DIGEST);
        }
        payload.writeTo(file);
        output.writeInt(checksum.value(file.toByteArray(), file.size()));
        return file.toByteArray();
    }

    @FunctionalInterface
    public interface Checksum {
        int value(byte[] bytes, int end);
    }

    public static int checksum(byte[] bytes, int end) {
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, end);
        return (int) crc.getValue();
    }

    private JsonElement readValue(ByteBuffer input, int depth, int[] budget) throws IOException {
        if (depth > MAX_DEPTH || --budget[0] < 0 || !input.hasRemaining()) throw invalid("JSON tree budget");
        return switch (input.get()) {
            case 0 -> JsonNull.INSTANCE;
            case 1 -> new JsonPrimitive(false);
            case 2 -> new JsonPrimitive(true);
            case 3 -> new JsonPrimitive(strings[readIndex(input, strings.length)]);
            case 4 -> new JsonPrimitive(new LazilyParsedNumber(strings[readIndex(input, strings.length)]));
            case 5 -> {
                int size = readIndex(input, Math.min(budget[0], input.remaining()) + 1);
                var array = new JsonArray(size);
                for (int index = 0; index < size; index++) array.add(readValue(input, depth + 1, budget));
                yield array;
            }
            case 6 -> {
                int size = readIndex(input, Math.min(budget[0], input.remaining() / 2) + 1);
                var object = new JsonObject();
                for (int index = 0; index < size; index++) {
                    String key = strings[readIndex(input, strings.length)];
                    if (object.has(key)) throw invalid("duplicate JSON key");
                    object.add(key, readValue(input, depth + 1, budget));
                }
                yield object;
            }
            default -> throw invalid("JSON token");
        };
    }

    private static void writeValue(ByteArrayOutputStream output, Map<String, Integer> pool, JsonElement value,
                                   int depth, int[] budget) throws IOException {
        if (depth > MAX_DEPTH || --budget[0] < 0) throw invalid("JSON tree budget");
        switch (value) {
            case JsonNull ignored -> output.write(0);
            case JsonPrimitive primitive -> {
                if (primitive.isBoolean()) {
                    output.write(primitive.getAsBoolean() ? 2 : 1);
                } else {
                    output.write(primitive.isString() ? 3 : 4);
                    writeIndex(output, poolIndex(pool, primitive.getAsString()));
                }
            }
            case JsonArray array -> {
                output.write(5);
                writeIndex(output, array.size());
                for (JsonElement child : array) writeValue(output, pool, child, depth + 1, budget);
            }
            case JsonObject object -> {
                output.write(6);
                writeIndex(output, object.size());
                for (var child : object.entrySet()) {
                    writeIndex(output, poolIndex(pool, child.getKey()));
                    writeValue(output, pool, child.getValue(), depth + 1, budget);
                }
            }
            default -> throw invalid("JSON token");
        }
    }

    private static void writeIndex(ByteArrayOutputStream output, int value) {
        while (value >= 128) {
            output.write((value & 127) | 128);
            value >>>= 7;
        }
        output.write(value);
    }

    private static int readIndex(ByteBuffer file, int limit) throws IOException {
        int value = 0;
        for (int shift = 0; shift <= 14 && file.hasRemaining(); shift += 7) {
            int next = file.get() & 255;
            value |= (next & 127) << shift;
            if (next < 128) {
                if (value >= limit) throw invalid("index/count range");
                return value;
            }
        }
        throw invalid("truncated/overlong index");
    }

    private static int poolIndex(Map<String, Integer> pool, String value) throws IOException {
        Integer existing = pool.get(value);
        if (existing != null) return existing;
        int index = pool.size();
        if (index >= MAX_STRINGS || value.length() > MAX_STRING_BYTES) throw invalid("string pool budget");
        pool.put(value, index);
        return index;
    }

    private static String poolEntry(String[] pool, int index) throws IOException {
        if (index < 0 || index >= pool.length) throw invalid("directory string index");
        return pool[index];
    }

    private static IOException invalid(String reason) { return new IOException("GTRB: " + reason); }
}
