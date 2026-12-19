package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaLayout;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTable;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.EnumMap;

/** Read in the resource preparation phase. No zip inflation or meshing on the render thread. */
record AsteriaAssets(AsteriaBody body, EnumMap<Part, int[]> faces, EnumMap<Part, Integer> lights,
                     int worldBridgeFaces, AsteriaFaceRanges.Ring equator, AsteriaFaceRanges.Ring oblique,
                     AsteriaFaceRanges.Ore ore) {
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
        int worldBridgeFaces = 0;
        for (Part part : Part.values()) {
            try (var input = open(resources, part.name)) {
                int[] data = readFaces(input);
                if (part == Part.BRIDGE) worldBridgeFaces = groupBridgeShell(data);
                // Only structural parts share an emitter prefix with the glow pass.
                if (part != Part.ASTEROID)
                    lights.put(part, groupEmitters(data, part == Part.BRIDGE ? worldBridgeFaces : data.length / 4));
                faces.put(part, data);
            }
        }
        return new AsteriaAssets(body, faces, lights, worldBridgeFaces,
                new AsteriaFaceRanges.Ring(faces.get(Part.EQUATOR), lights.get(Part.EQUATOR)),
                new AsteriaFaceRanges.Ring(faces.get(Part.OBLIQUE), lights.get(Part.OBLIQUE)),
                new AsteriaFaceRanges.Ore(faces.get(Part.ASTEROID)));
    }

    // The world draws the real blocks at the panel. Standalone views include the decorative faces
    // at the end of the same buffer. Keep them out of the emitter pass as well.
    static int groupBridgeShell(int[] words) {
        int firstPanel = 0;
        for (int i = 0; i < words.length; i += 4) {
            if (AsteriaLayout.isPanelCell(words[i] >> 16, (short) words[i], words[i + 1] >> 16)) continue;
            swapFace(words, firstPanel, i);
            firstPanel += 4;
        }
        return firstPanel / 4;
    }

    private static void swapFace(int[] words, int first, int i) {
        if (first == i) return;
        for (int k = 0; k < 4; k++) {
            int word = words[i+k];
            words[i+k] = words[first+k];
            words[first+k] = word;
        }
    }

    // Reuse the existing face texture for the small, depth-tested glow pass. No second mesh or screen copy.
    static int groupEmitters(int[] words, int count) {
        int first = 0;
        for (int i = 0; i < count * 4; i += 4) {
            switch (words[i + 1] & 255) {
                case 2, 10, 15, 18, 30 -> {
                    swapFace(words, first, i);
                    first += 4;
                }
            }
        }
        return first / 4;
    }

    private static DataInputStream open(ResourceProvider resources, String name) throws IOException {
        var original = resources.getResource(asset(name + ".bin.gz"));
        if (original.isPresent()) return AsteriaTable.original(original.get().open());
        return AsteriaTable.unpack(resources.open(asset(name + ".bin.xz")));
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
