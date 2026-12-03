package com.dishanhai.gt_shanhai.api.pack;

import com.google.gson.JsonObject;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** The native resource names are reconstructed in memory; no text files are extracted to disk. */
public final class TextAssetBinary {
    public static final int LANG = 0x47544c31; // GTL1
    public static final int MARKDOWN = 0x47544d31; // GTM1
    public static final int CATALOG = 0x47544331; // GTC1
    public static final int CULTURE_EVENTS = 0x47544531; // GTE1
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final int MAX_KEYS = 100_000;

    private TextAssetBinary() {}

    public static Map<String, byte[]> read(InputStream source, int format) throws IOException {
        var in = new DataInputStream(source);
        if (in.readInt() != format) throw new IOException("Invalid GTSH text archive header");
        int count = count(in, 4096);
        var assets = new LinkedHashMap<String, byte[]>();
        if (format == MARKDOWN || format == CATALOG || format == CULTURE_EVENTS) {
            for (int i = 0; i < count; i++) {
                var path = string(in);
                if (assets.putIfAbsent(path, bytes(in, false)) != null)
                    throw new IOException("Duplicate archived resource: " + path);
            }
        } else if (format == LANG) {
            var paths = new String[count];
            var tables = new JsonObject[count];
            for (int i = 0; i < count; i++) {
                paths[i] = string(in);
                tables[i] = new JsonObject();
            }
            int keys = count(in, MAX_KEYS);
            for (int k = 0; k < keys; k++) {
                String key = string(in);
                for (var lang : tables) {
                    var value = bytes(in, true);
                    if (value != null) lang.addProperty(key, new String(value, StandardCharsets.UTF_8));
                }
            }
            for (int i = 0; i < count; i++) {
                if (assets.putIfAbsent(paths[i], tables[i].toString().getBytes(StandardCharsets.UTF_8)) != null)
                    throw new IOException("Duplicate archived language: " + paths[i]);
            }
        } else throw new IOException("Unsupported GTSH text archive");
        if (in.read() != -1) throw new IOException("Trailing bytes in GTSH text archive");
        return Map.copyOf(assets);
    }

    private static int count(DataInputStream in, int limit) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > limit) throw new IOException("Invalid text archive count: " + n);
        return n;
    }

    private static String string(DataInputStream in) throws IOException {
        return new String(bytes(in, false), StandardCharsets.UTF_8);
    }

    private static byte[] bytes(DataInputStream in, boolean nullable) throws IOException {
        int len = in.readInt();
        if (nullable && len == -1) return null;
        if (len < 0 || len > MAX_BYTES) throw new IOException("Invalid text archive entry length: " + len);
        byte[] bytes = in.readNBytes(len);
        if (bytes.length != len) throw new EOFException("Truncated text archive entry");
        return bytes;
    }

    public static void writeString(DataOutputStream out, String value) throws IOException {
        writeBytes(out, value == null ? null : value.getBytes(StandardCharsets.UTF_8));
    }

    public static void writeBytes(DataOutputStream out, byte[] bytes) throws IOException {
        out.writeInt(bytes == null ? -1 : bytes.length);
        if (bytes != null) out.write(bytes);
    }
}
