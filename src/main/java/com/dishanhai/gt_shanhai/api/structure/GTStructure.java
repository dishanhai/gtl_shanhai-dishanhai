package com.dishanhai.gt_shanhai.api.structure;

import com.google.gson.JsonObject;

import java.util.List;

/** Immutable symbol grid. Equal rows and layers share storage. Axes are [z][y][x]. */
public final class GTStructure {
    private final JsonObject metadata;
    private final List<List<String>> layers;
    private final int width;
    private final long estimatedBytes;

    GTStructure(JsonObject metadata, List<List<String>> layers, int width, long estimatedBytes) {
        this.metadata = metadata;
        this.layers = List.copyOf(layers);
        this.width = width;
        this.estimatedBytes = estimatedBytes;
    }

    public JsonObject metadata() {
        return metadata.deepCopy();
    }

    JsonObject metadataForEncoding() {
        return metadata;
    }

    public int width() { return width; }
    public int height() { return layers.getFirst().size(); }
    public int depth() { return layers.size(); }
    public long positions() { return (long) width * height() * depth(); }
    long estimatedBytes() { return estimatedBytes; }

    public String row(int z, int y) {
        return layers.get(z).get(y);
    }

    List<String> layer(int z) {
        return layers.get(z);
    }

    public String[] aisle(int z) {
        return layers.get(z).toArray(String[]::new);
    }

    public String[][] aisles() {
        var result = new String[depth()][];
        for (int z = 0; z < result.length; z++) result[z] = aisle(z);
        return result;
    }
}
