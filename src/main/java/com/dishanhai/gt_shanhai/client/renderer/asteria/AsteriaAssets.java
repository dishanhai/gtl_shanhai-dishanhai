package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.EnumMap;
import java.util.zip.GZIPInputStream;

/** Read in the resource preparation phase. No zip inflation or meshing on the render thread. */
record AsteriaAssets(AsteriaBody body, EnumMap<Part, int[]> faces, EnumMap<Part, Integer> lights) {
    enum Part {
        EQUATOR("equator"), OBLIQUE("oblique"), CAPTURE("capture"), ASTEROID("asteroid"), GLASS("equator_glass"),
        BRIDGE("bridge"), WINDOWS("windows");

        final String name;
        Part(String name) { this.name = name; }
    }

    static ResourceLocation asset(String path) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, "asteria/" + path);
    }

    static AsteriaAssets load(ResourceProvider resources) throws IOException {
        AsteriaBody body;
        try (var input = open(resources, "depletion")) {
            body = AsteriaBody.read(input);
        }
        var faces = new EnumMap<Part, int[]>(Part.class);
        var lights = new EnumMap<Part, Integer>(Part.class);
        for (Part part : Part.values()) {
            try (var input = open(resources, part.name)) {
                int[] data = readFaces(input);
                // The asteroid's chronological order drives the draw cutoff. Never partition it.
                if (part != Part.ASTEROID) lights.put(part, groupEmitters(data));
                faces.put(part, data);
            }
        }
        return new AsteriaAssets(body, faces, lights);
    }

    // Reuse the existing face texture for the small, depth-tested glow pass. No second mesh or screen copy.
    static int groupEmitters(int[] words) {
        int first = 0;
        for (int i = 0; i < words.length; i += 4) {
            switch (words[i + 1] & 255) {
                case 2, 10, 15, 18, 30 -> {
                    for (int k = 0; k < 4; k++) {
                        int word = words[i+k];
                        words[i+k] = words[first+k];
                        words[first+k] = word;
                    }
                    first += 4;
                }
            }
        }
        return first / 4;
    }

    private static DataInputStream open(ResourceProvider resources, String name) throws IOException {
        var source = resources.open(asset(name + ".bin.gz"));
        try {
            return new DataInputStream(new BufferedInputStream(new GZIPInputStream(source)));
        } catch (IOException ex) {
            source.close();
            throw ex;
        }
    }

    // Each 16-byte big-endian face becomes a single RGBA32UI texel, independent of the host byte order.
    static int[] readFaces(DataInputStream input) throws IOException {
        int magic = input.readInt(), count = input.readInt();
        if (magic != 0x41535231 || count <= 0 || count > 512_000)
            throw new IOException("Invalid ASTERIA mesh header");
        int[] words = new int[count * 4];
        for (int offset = 0; offset < words.length; offset += 4) {
            words[offset] = input.readInt();
            int face = words[offset + 1] = input.readInt();
            int tile = words[offset + 2] = input.readInt();
            int span = words[offset + 3] = input.readInt();
            if ((face & 255) > 31 || (face >> 8 & 255) >= 6 || (tile >>> 16) > 16368 ||
                    (span >>> 16) >= (span & 65535)) throw new IOException("Invalid ASTERIA face data");
        }
        if (input.read() != -1) throw new IOException("Trailing ASTERIA face data");
        return words;
    }
}
