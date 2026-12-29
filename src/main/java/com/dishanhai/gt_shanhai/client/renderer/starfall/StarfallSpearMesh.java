package com.dishanhai.gt_shanhai.client.renderer.starfall;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterMeshUpload;
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.StringTokenizer;

/** Indexed CPU copy in source units. Only the four texture batches expand to triangle lists on upload. */
final class StarfallSpearMesh implements AutoCloseable {
    private static final ResourceLocation MODEL = ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID,
            "models/obj/starfall_spear/starfall_spear.obj");
    // Shader ABI: material, motion (zero means stationary), paired obelisk bank.
    private static final List<String> MATERIALS = List.of("main", "ring", "obelisk_core", "obelisk_hull",
            "graphite", "steel", "silver", "ice", "band", "edge", "beacon");
    private static final List<String> MOTIONS = List.of("orbit_0", "orbit_1", "orbit_2", "orbit_3",
            "orbit_4", "orbit_5", "focus_0", "focus_1");
    private static final List<ResourceLocation> TEXTURES = MATERIALS.stream().limit(4)
            .map(name -> ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID,
                    "textures/block/multiblock/starfall_spear/" + name + ".png")).toList();
    // Bound replacement packs to 5 MiB of positions/UVs and 6 MiB of packed triangle indices.
    private static final int MAX_POINTS = 1 << 18, MAX_TRIANGLES = 1 << 19;
    private final float[] positions, uv;
    private final int[][] batches;
    private VertexBuffer[] buffers;

    private StarfallSpearMesh(FloatArrayList positions, FloatArrayList uv, IntArrayList[] batches) {
        this.positions = positions.toFloatArray();
        this.uv = uv.toFloatArray();
        this.batches = new int[batches.length][];
        for (int i = 0; i < batches.length; i++) this.batches[i] = batches[i].toIntArray();
    }

    // The loading target shares the immutable OBJ data and owns its own GPU upload.
    StarfallSpearMesh(StarfallSpearMesh source) {
        positions = source.positions;
        uv = source.uv;
        batches = source.batches;
    }

    static StarfallSpearMesh load(ResourceManager resources) throws IOException {
        // Check PNG headers without duplicating the texture manager's pixel decode or touching GL.
        for (var texture : TEXTURES) {
            try (var header = new DataInputStream(resources.open(texture))) {
                if (header.readLong() != 0x89504E470D0A1A0AL || header.readInt() != 13
                        || header.readInt() != 0x49484452) throw new IOException("Invalid PNG: " + texture);
                int width = header.readInt(), height = header.readInt();
                if (width <= 0 || width > 8192 || height <= 0 || height > 8192)
                    throw new IOException("Invalid PNG dimensions: " + texture);
            }
        }
        try (var reader = resources.openAsReader(MODEL)) {
            return parse(reader);
        }
    }

    static StarfallSpearMesh parse(BufferedReader reader) throws IOException {
        var positions = new FloatArrayList();
        var uv = new FloatArrayList();
        var batches = new IntArrayList[TEXTURES.size()];
        for (int i = 0; i < batches.length; i++) batches[i] = new IntArrayList();
        int lineNumber = 0, material = -1, motion = 0, bank = 0, triangles = 0;
        try {
            for (String line; (line = reader.readLine()) != null;) {
                if (++lineNumber > 1_200_000 || line.length() > 1024)
                    throw new IllegalArgumentException("OBJ exceeds size limits");
                int comment = line.indexOf('#');
                var words = new StringTokenizer(comment < 0 ? line : line.substring(0, comment));
                if (!words.hasMoreTokens()) continue;
                switch (words.nextToken()) {
                    case "mtllib" -> words.nextToken(); // Material names are local to the shader.
                    case "o" -> {
                        String object = words.nextToken();
                        motion = MOTIONS.indexOf(object) + 1;
                        bank = obeliskBank(object);
                    }
                    case "usemtl" -> {
                        material = MATERIALS.indexOf(words.nextToken());
                        if (material < 0) throw new IllegalArgumentException("Unknown material");
                    }
                    case "v" -> {
                        if (positions.size() >= MAX_POINTS * 3) throw new IllegalArgumentException("Too many positions");
                        positions.add(coordinate(words));
                        positions.add(coordinate(words));
                        positions.add(coordinate(words));
                    }
                    case "vt" -> {
                        if (uv.size() >= MAX_POINTS * 2) throw new IllegalArgumentException("Too many UVs");
                        uv.add(coordinate(words));
                        uv.add(1f - coordinate(words));
                    }
                    case "f" -> {
                        if (material < 0) throw new IllegalArgumentException("Face without material");
                        if (++triangles > MAX_TRIANGLES) throw new IllegalArgumentException("Too many triangles");
                        // Procedural colours don't sample the texture and share the first draw call.
                        var batch = batches[material < batches.length ? material : 0];
                        int count = Math.min(positions.size() / 3, uv.size() / 2);
                        for (int i = 0; i < 3; i++) {
                            int index = index(words.nextToken(), count);
                            batch.add((index << 10) | (bank << 8) | (motion << 4) | material);
                        }
                    }
                    default -> throw new IllegalArgumentException("Unexpected OBJ directive");
                }
                if (words.hasMoreTokens()) throw new IllegalArgumentException("Unexpected trailing fields");
            }
        } catch (IllegalArgumentException | NoSuchElementException failure) {
            throw new IOException(MODEL + " at line " + lineNumber + ": " + failure.getMessage(), failure);
        }
        if (triangles == 0 || positions.size() / 3 != uv.size() / 2)
            throw new IOException("Missing triangles or unmatched UVs in " + MODEL);
        return new StarfallSpearMesh(positions, uv, batches);
    }

    private static int obeliskBank(String object) {
        if (!object.startsWith("obelisk_core_") && !object.startsWith("obelisk_hull_")) return 0;
        int prefix = "obelisk_core_".length();
        if (object.length() != prefix + 1) return 0;
        int index = object.charAt(prefix) - '0';
        return index >= 0 && index < StarfallSpearLayout.AXES.size()
                ? obeliskBank(StarfallSpearLayout.AXES.get(index)) : 0;
    }

    /** Stabiliser, then three diametrically opposed pairs. Jets and their hulls share this index. */
    static int obeliskBank(StarfallSpearLayout.Axis axis) {
        if (axis.primary()) return 0;
        if (axis.roll() == 0) return 2;
        return axis.yaw() * axis.roll() > 0 ? 1 : 3;
    }

    private static float coordinate(StringTokenizer words) {
        float value = Float.parseFloat(words.nextToken());
        if (!Float.isFinite(value) || Math.abs(value) > 16384) throw new IllegalArgumentException("Invalid coordinate");
        return value;
    }

    private static int index(String token, int count) {
        int slash = token.indexOf('/');
        if (slash < 1) throw new IllegalArgumentException("Expected position/UV");
        int position = Integer.parseInt(token, 0, slash, 10);
        if (position < 1 || position > count || Integer.parseInt(token, slash + 1, token.length(), 10) != position)
            throw new IllegalArgumentException("Invalid position/UV index");
        return position - 1;
    }

    void write(int texture, BufferBuilder out) {
        for (int packed : batches[texture]) {
            int index = packed >>> 10, p = index * 3, t = index * 2;
            out.vertex(positions[p], positions[p + 1], positions[p + 2])
                    .color(packed & 15, (packed >>> 4) & 15, (packed >>> 8) & 3, 255).uv(uv[t], uv[t + 1]).endVertex();
        }
    }

    private void upload() {
        buffers = new VertexBuffer[batches.length];
        try {
            for (int i = 0; i < batches.length; i++) {
                if (batches[i].length == 0) continue;
                int texture = i;
                buffers[i] = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES,
                        DefaultVertexFormat.POSITION_COLOR_TEX, out -> write(texture, out));
            }
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    void draw(Matrix4f pose, Matrix4f projection, ShaderInstance shader) {
        RenderSystem.assertOnRenderThread();
        if (buffers == null) upload();
        try {
            for (int i = 0; i < buffers.length; i++) {
                if (buffers[i] == null) continue;
                RenderSystem.setShaderTexture(0, TEXTURES.get(i));
                buffers[i].bind();
                buffers[i].drawWithShader(pose, projection, shader);
            }
        } finally {
            VertexBuffer.unbind();
        }
    }

    @Override public void close() {
        if (buffers == null) return;
        RenderSystem.assertOnRenderThread();
        for (var buffer : buffers) if (buffer != null) buffer.close();
        buffers = null;
    }
}
