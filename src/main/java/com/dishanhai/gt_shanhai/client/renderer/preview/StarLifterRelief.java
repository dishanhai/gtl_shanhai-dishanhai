package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.google.gson.JsonParser;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The vanilla block models and fixture mesh share the quads generated from the pixel recess profiles. */
public final class StarLifterRelief {
    public record Quad(Vec3 normal, List<Vec3> vertices) {
        public boolean wall() { return normal.z == 0; }
    }

    private static final class Profiles {
        private static final Map<String, List<Quad>> QUADS = load();
    }

    private StarLifterRelief() {}

    public static List<Quad> quads(String profile) {
        return Profiles.QUADS.get(profile);
    }

    public static double scale(int tier) {
        return .50 + .25 * (tier - 2);
    }

    /** Bake the same recess profile onto a GT machine face, retaining its original model rotation. */
    public static List<BakedQuad> bakePanel(BakedQuad source, TextureAtlasSprite sprite, String profile, int tier) {
        int[] data = source.getVertices();
        int stride = data.length / 4;
        var original = source.getSprite();
        float sizeU = original.getU1() - original.getU0(), sizeV = original.getV1() - original.getV0();
        float u0 = (Float.intBitsToFloat(data[4]) - original.getU0()) / sizeU;
        float v0 = (Float.intBitsToFloat(data[5]) - original.getV0()) / sizeV;
        float u1 = (Float.intBitsToFloat(data[stride + 4]) - original.getU0()) / sizeU - u0;
        float v1 = (Float.intBitsToFloat(data[stride + 5]) - original.getV0()) / sizeV - v0;
        float u2 = (Float.intBitsToFloat(data[2 * stride + 4]) - original.getU0()) / sizeU - u0;
        float v2 = (Float.intBitsToFloat(data[2 * stride + 5]) - original.getV0()) / sizeV - v0;
        var first = position(data, 0);
        var edge1 = position(data, stride).subtract(first);
        var edge2 = position(data, 2 * stride).subtract(first);
        double determinant = u1 * v2 - u2 * v1;
        var right = edge1.scale(v2).subtract(edge2.scale(v1)).scale(1 / determinant);
        var down = edge2.scale(u1).subtract(edge1.scale(u2)).scale(1 / determinant);
        var origin = first.subtract(right.scale(u0)).subtract(down.scale(v0));
        var outside = source.getDirection();
        var normal = new Vec3(outside.getStepX(), outside.getStepY(), outside.getStepZ());
        boolean flipped = right.cross(down).dot(normal) > 0;
        var shape = quads(profile);
        var result = new ArrayList<BakedQuad>(shape.size());
        for (var quad : shape) {
            int[] vertices = data.clone();
            var axis = quad.normal();
            var shade = right.scale(axis.x).add(down.scale(axis.y)).add(normal.scale(axis.z));
            var side = Direction.getNearest(shade.x, shade.y, shade.z);
            int packed = (side.getStepX() * 127 & 255) | (side.getStepY() * 127 & 255) << 8
                    | (side.getStepZ() * 127 & 255) << 16;
            for (int i = 0; i < 4; i++) {
                var uv = quad.vertices().get(flipped ? (4 - i) % 4 : i);
                var point = origin.add(right.scale(uv.x / 16)).add(down.scale(uv.y / 16))
                        .subtract(normal.scale(uv.z * scale(tier) / 16));
                int vertex = i * stride;
                vertices[vertex] = Float.floatToRawIntBits((float) point.x);
                vertices[vertex + 1] = Float.floatToRawIntBits((float) point.y);
                vertices[vertex + 2] = Float.floatToRawIntBits((float) point.z);
                vertices[vertex + 4] = Float.floatToRawIntBits(sprite.getU(quad.wall() ? .5 : uv.x));
                vertices[vertex + 5] = Float.floatToRawIntBits(sprite.getV(quad.wall() ? .5 : uv.y));
                vertices[vertex + 7] = vertices[vertex + 7] & 0xff000000 | packed;
            }
            result.add(new BakedQuad(vertices, source.getTintIndex(), side, sprite, source.isShade(), source.hasAmbientOcclusion()));
        }
        return List.copyOf(result);
    }

    private static Vec3 position(int[] data, int first) {
        return new Vec3(Float.intBitsToFloat(data[first]), Float.intBitsToFloat(data[first + 1]),
                Float.intBitsToFloat(data[first + 2]));
    }

    private static Map<String, List<Quad>> load() {
        try (var input = StarLifterRelief.class.getResourceAsStream("/assets/gt_shanhai/star_lifter_relief.json");
             var reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
            var profiles = new HashMap<String, List<Quad>>();
            for (var entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
                var quads = new ArrayList<Quad>();
                for (var element : entry.getValue().getAsJsonArray()) {
                    var values = element.getAsJsonArray();
                    var normal = new Vec3(values.get(0).getAsInt(), values.get(1).getAsInt(), values.get(2).getAsInt());
                    var vertices = new ArrayList<Vec3>(4);
                    for (int i = 3; i < 15; i += 3) {
                        vertices.add(new Vec3(values.get(i).getAsInt(), values.get(i + 1).getAsInt(), values.get(i + 2).getAsInt()));
                    }
                    // U runs right, V down and Z into the panel. Orient the quad toward its empty side.
                    var cross = vertices.get(1).subtract(vertices.get(0)).cross(vertices.get(2).subtract(vertices.get(0)));
                    if (cross.dot(normal.multiply(1, 1, -1)) < 0) {
                        Collections.swap(vertices, 1, 3);
                    }
                    quads.add(new Quad(normal, List.copyOf(vertices)));
                }
                profiles.put(entry.getKey(), List.copyOf(quads));
            }
            return Map.copyOf(profiles);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }
}
