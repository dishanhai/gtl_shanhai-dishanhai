package com.dishanhai.gt_shanhai.api.structure;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/** Reversible adapter for GTNH's line/comma grid, including ragged rows and layers. */
public final class GTStructureMb {
    private static final char ROW_END = '\0', LAYER_END = '\1';
    private static final String FORMAT = "gt_shanhai:mb_v1";

    private GTStructureMb() {}

    static GTStructure parse(byte[] source) throws IOException {
        var lines = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(source)).toString().lines()
                .filter(line -> !line.isEmpty()).map(line -> line.split(",", -1)).toList();
        int height = lines.stream().mapToInt(layer -> layer.length).max().orElse(0);
        int width = Math.max(1, lines.stream().flatMap(Arrays::stream).mapToInt(String::length).max().orElse(0));
        if (height == 0 || height > 65536 || width > 65536 || lines.size() > 65536
                || (long) height * lines.size() > (1 << 20)
                || (long) height * width * lines.size() > 64L * 1024 * 1024)
            throw new IOException("Invalid MB grid dimensions");
        String absent = String.valueOf(LAYER_END).repeat(width);
        var rows = new HashMap<String, String>();
        var layers = new ArrayList<List<String>>(lines.size());
        for (String[] src : lines) {
            var layer = new ArrayList<String>(height);
            for (String row : src) {
                if (row.indexOf(ROW_END) >= 0 || row.indexOf(LAYER_END) >= 0)
                    throw new IOException("Reserved symbol in MB");
                layer.add(rows.computeIfAbsent(row, value ->
                        value + String.valueOf(ROW_END).repeat(width - value.length())));
            }
            while (layer.size() < height) layer.add(absent);
            layers.add(List.copyOf(layer));
        }
        var metadata = new JsonObject();
        metadata.addProperty("source_format", FORMAT);
        metadata.addProperty("format_version", 1);
        var size = new JsonArray();
        size.add(width);
        size.add(height);
        size.add(lines.size());
        metadata.add("size", size);
        return new GTStructure(metadata, layers, width, 0);
    }

    public static String[][] read(InputStream stream) throws IOException {
        return layers(GTStructureBinary.decode(GTStructureCache.read(stream, GTStructureBinary.MAX_BINARY_BYTES), null));
    }

    static String[][] layers(GTStructure structure) throws IOException {
        var metadata = structure.metadata();
        if (!metadata.has("source_format")
                || !FORMAT.equals(metadata.get("source_format").getAsString()))
            throw new IOException("Expected GTBSS MB grid");
        var output = new String[structure.depth()][];
        for (int z = 0; z < structure.depth(); z++) {
            var rows = new ArrayList<String>();
            for (int y = 0; y < structure.height(); y++) {
                String row = structure.row(z, y);
                if (row.charAt(0) == LAYER_END) break;
                int end = row.indexOf(ROW_END);
                rows.add(end < 0 ? row : row.substring(0, end));
            }
            output[z] = rows.toArray(String[]::new);
        }
        return output;
    }
}
