package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.world.phys.Vec3;

import java.util.BitSet;

/** Emit only exposed construction panels. No world lookups or baked model dependencies. */
final class HelioliftMesh {
    private HelioliftMesh() {}

    // Legacy drawings stop at HLL1. Unified stations also show the landing, collar and installed bays.
    static int size(HelioliftLayout layout) {
        return layout.universal() ? layout.buildSize() : layout.size();
    }

    static int width(HelioliftLayout layout) {
        return layout.universal() ? layout.buildWidth() : layout.tier().width();
    }

    // RGB bytes encode material, face normal and panel finish. Id 18 is a camera-facing light ribbon.
    static int id(String material) {
        return switch (material) {
            case "frame" -> 0;
            case "armor" -> 1;
            case "nickel" -> 2;
            case "fins" -> 3;
            case "claret" -> 4;
            case "circuit" -> 5;
            case "red" -> 6;
            case "flare" -> 7;
            case "port" -> 8;
            case "night" -> 9;
            case "indigo" -> 10;
            case "rim" -> 11;
            case "violet" -> 12;
            case "ice" -> 13;
            case "amber" -> 14;
            case "node" -> 15;
            case "graphite" -> 16;
            case "alloy" -> 17;
            default -> throw new IllegalArgumentException("Unknown Heliolift panel " + material);
        };
    }

    private static final int[] STEP = {1, -1, 256, -256, 65536, -65536};

    private static int key(HelioliftLayout layout, int i) {
        return (layout.x(i) + 128) | ((layout.y(i) + 128) << 8) | ((layout.z(i) + 128) << 16);
    }

    static void emit(HelioliftLayout layout, BufferBuilder b) {
        // Even the outer bays stop at ±116, leaving room for one neighbour on each packed byte.
        int size = size(layout);
        var occupied = new BitSet(1 << 24);
        for (int i = 0; i < size; i++) occupied.set(key(layout, i));
        for (int i = 0; i < size; i++) {
            int key = key(layout, i), material = id(layout.material(i)), panel = layout.panel(i);
            for (int face = 0; face < 6; face++) {
                if (occupied.get(key + STEP[face])) continue;
                float shift = (face & 1) == 0 ? .5f : -.5f;
                for (int corner = 0; corner < 4; corner++) {
                    float u = (corner == 1 || corner == 2) ? .5f : -.5f, v = corner < 2 ? -.5f : .5f;
                    int axis = face / 2;
                    float x = axis == 0 ? shift : u;
                    float y = axis == 1 ? shift : axis == 0 ? u : v;
                    float z = axis == 2 ? shift : v;
                    b.vertex(layout.x(i) + x, layout.y(i) + y, layout.z(i) + z)
                            .color(material, face, panel, 255).uv(u, v).endVertex();
                }
            }
        }
        for (int i = 0; i < layout.beams().size(); i++) {
            var beam = layout.beams().get(i);
            ribbon(b, beam.start(), i, 0, -1);
            ribbon(b, beam.end(), i, 1, -1);
            ribbon(b, beam.end(), i, 1, 1);
            ribbon(b, beam.start(), i, 0, 1);
        }
    }

    private static void ribbon(BufferBuilder b, Vec3 p, int index, float u, float v) {
        b.vertex(p.x, p.y, p.z).color(18, index, 0, 255).uv(u, v).endVertex();
    }
}
