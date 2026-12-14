package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumMesh;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import com.google.gson.Gson;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.io.IOException;

import static org.lwjgl.opengl.GL33C.*;

/** A world-independent vertex buffer and a mipmapped atlas of the native 16-pixel sprites. */
final class MillenniumLoadingMesh implements AutoCloseable {
    private static final int STRIDE = 9;
    private static final int TILE = 16;
    private static final String SYMBOLS = "JKLMNOPQ~";
    private static final String[] PANEL = {"dock", "input_bus", "dynamo", "output_bus", "fuel_hatch",
            "product_hatch", "transmitter", "reagent_hatch", "stars"};
    private static final String[] REGIONS = {"Tiles[0]", "Tiles[1]", "Tiles[2]", "Tiles[3]", "Tiles[4]",
            "Tiles[5]", "Tiles[6]", "Tiles[7]", "Tiles[8]"};
    private final int[] ticks = new int[MillenniumMesh.MATERIALS.size() + PANEL.length];
    private final int[] frames = new int[ticks.length];
    private int vao, vertices, atlas, atlasRows;
    private int cage, core, halo, station, rotor, cabin, end;

    void allocate(StarHarvesterPass.Source source) throws IOException {
        var data = new FloatArrayList(900_000);
        MillenniumMesh.Sink sink = (x, y, z, u, v, layer, material, seed, edge, color) -> {
            data.add((float) x);
            data.add((float) y);
            data.add((float) z);
            data.add(u);
            data.add(v);
            data.add(layer / 255f);
            data.add(material / 255f);
            data.add(seed / 255f);
            data.add(edge / 255f);
        };
        for (int layer = 0; layer < MillenniumGeometry.LAYERS.size(); layer++) MillenniumMesh.emitLayer(sink, layer);
        cage = data.size() / STRIDE;
        MillenniumMesh.emitCage(sink);
        core = data.size() / STRIDE;
        MillenniumMesh.emitCore(sink);
        halo = data.size() / STRIDE;
        for (int i = 0; i < 4; i++) {
            int x = i == 0 || i == 3 ? -1 : 1, y = i < 2 ? -1 : 1;
            sink.put(x, y, 0, x, y, 6, 6, 0, 255, 0);
        }
        station = data.size() / STRIDE;
        for (var piece : MillenniumRing.STATION) MillenniumMesh.emitRing(sink, piece);
        rotor = data.size() / STRIDE;
        for (var piece : MillenniumRing.ROTOR) MillenniumMesh.emitRing(sink, piece);
        cabin = data.size() / STRIDE;
        emitCabin(sink, new Gson().fromJson(source.read(MillenniumLoadingPass.SHADERS + "dock.json"), String[][].class));
        end = data.size() / STRIDE;
        vao = glGenVertexArrays();
        vertices = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vertices);
        data.trim();
        glBufferData(GL_ARRAY_BUFFER, data.elements(), GL_STATIC_DRAW);
        attribute(0, 3, 0);
        attribute(1, 2, 3);
        attribute(2, 4, 5);
        loadSprites(source);
    }

    // The loading page has no chunk renderer. Only expose faces adjacent to air in the Builder crop.
    private static void emitCabin(MillenniumMesh.Sink sink, String[][] layers) {
        int[][] normals = {{1,0,0}, {-1,0,0}, {0,1,0}, {0,-1,0}, {0,0,1}, {0,0,-1}};
        int[] corners = {0,1,2,0,2,3};
        for (int d = 0; d < layers.length; d++) for (int y = 0; y < 13; y++) for (int z = 0; z < 13; z++) {
            int tile = SYMBOLS.indexOf(layers[d][y].charAt(z));
            if (tile < 0) continue;
            for (int[] n : normals) {
                int a = d - n[0], b = y + n[1], c = z + n[2];
                if (a >= 0 && a < layers.length && b >= 0 && b < 13 && c >= 0 && c < 13
                        && layers[a][b].charAt(c) != '.') continue;
                for (int corner : corners) {
                    int u = corner == 1 || corner == 2 ? 1 : 0, v = corner >= 2 ? 1 : 0;
                    double s = u - .5, t = .5 - v;
                    // East-facing front. Increasing +Z goes to the left on the panel.
                    sink.put(MillenniumGeometry.CONTROLLER_OFFSET - d + .5 * n[0] + (n[0] == 0 ? s : 0),
                            y - 6 + .5 * n[1] + (n[1] == 0 ? t : 0), z - 6 + .5 * n[2] - n[0] * s + n[1] * t,
                            u, v, n[0] == 1 ? tile : 0, 0, 0, 255, 0);
                }
            }
        }
    }

    private static void attribute(int slot, int size, int offset) {
        glEnableVertexAttribArray(slot);
        glVertexAttribPointer(slot, size, GL_FLOAT, false, STRIDE * Float.BYTES, (long) offset * Float.BYTES);
    }

    private void loadSprites(StarHarvesterPass.Source source) throws IOException {
        var images = new java.awt.image.BufferedImage[ticks.length];
        for (int tile = 0; tile < images.length; tile++) {
            int n = MillenniumMesh.MATERIALS.size();
            String name = tile < n ? MillenniumMesh.MATERIALS.get(tile) : PANEL[tile - n];
            String path = "textures/block/millennium_" + name + ".png";
            try (var in = source.open(path)) {
                var image = ImageIO.read(in);
                if (image == null || image.getWidth() != TILE || image.getHeight() % TILE != 0) {
                    throw new IOException("Invalid loading sprite " + path);
                }
                images[tile] = image;
                frames[tile] = image.getHeight() / TILE;
                atlasRows = Math.max(atlasRows, frames[tile]);
                ticks[tile] = frames[tile] == 1 ? 1 : Math.max(1, JsonParser.parseString(source.read(path + ".mcmeta"))
                        .getAsJsonObject().getAsJsonObject("animation").get("frametime").getAsInt());
            }
        }
        int width = TILE * images.length, height = TILE * atlasRows;
        var pixels = MemoryUtil.memAlloc(width * height * 4);
        try {
            for (int y = 0; y < height; y++) for (var image : images) for (int x = 0; x < TILE; x++) {
                int rgb = image.getRGB(x, y % image.getHeight());
                pixels.put((byte) (rgb >> 16)).put((byte) (rgb >> 8)).put((byte) rgb).put((byte) (rgb >>> 24));
            }
            pixels.flip();
            atlas = glGenTextures();
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, atlas);
            StarHarvesterMesh.withTightPixels(() ->
                    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, pixels));
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 4);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST_MIPMAP_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glGenerateMipmap(GL_TEXTURE_2D);
        } finally {
            MemoryUtil.memFree(pixels);
        }
    }

    void bind() {
        glBindVertexArray(vao);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_2D, atlas);
    }

    void sprite(StarHarvesterPass.Program program, String name, int tile, int time) {
        int frame = time / ticks[tile] % frames[tile];
        float w = 1f / frames.length, h = 1f / atlasRows;
        program.f4(name, tile * w, frame * h, (tile + 1) * w, (frame + 1) * h);
    }

    void plates() { glDrawArrays(GL_TRIANGLES, 0, cage); }
    void cage() { glDrawArrays(GL_TRIANGLES, cage, core - cage); }
    void core() { glDrawArrays(GL_TRIANGLES, core, halo - core); }
    void halo() { glDrawArrays(GL_TRIANGLE_FAN, halo, 4); }
    void station() { glDrawArrays(GL_TRIANGLES, station, rotor - station); }
    void rotor() { glDrawArrays(GL_TRIANGLES, rotor, cabin - rotor); }

    void cabin(StarHarvesterPass.Program shader, int time) {
        for (int i = 0; i < REGIONS.length; i++) sprite(shader, REGIONS[i], MillenniumMesh.MATERIALS.size() + i, time);
        glDrawArrays(GL_TRIANGLES, cabin, end - cabin);
    }

    @Override public void close() {
        glDeleteBuffers(vertices);
        glDeleteVertexArrays(vao);
        glDeleteTextures(atlas);
    }
}
