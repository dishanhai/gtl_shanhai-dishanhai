package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry.Point;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry.Surface;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.util.Locale;

import static org.lwjgl.opengl.GL33C.*;

/** One immutable vertex buffer and one mipmapped material array for the four installed ring designs. */
final class StarHarvesterMesh implements AutoCloseable {
    private static final int TILE = 16;
    private static final int STRIDE = 10;
    private final int[] ends = new int[StarLifterGeometry.RINGS.size()];
    private int vao, vertices, materials;

    int texture() { return materials; }

    void allocate(StarHarvesterPass.Source source) throws IOException {
        var mesh = new FloatArrayList();
        for (int i = 0; i < ends.length; i++) {
            int ring = i;
            StarLifterGeometry.ring(ring, (surface, a, b, c, d) -> quad(mesh, surface, ring, a, b, c, d));
            ends[i] = mesh.size() / STRIDE;
        }
        vao = glGenVertexArrays();
        vertices = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, vertices);
        var data = MemoryUtil.memAllocFloat(mesh.size());
        try {
            data.put(mesh.elements(), 0, mesh.size()).flip();
            glBufferData(GL_ARRAY_BUFFER, data, GL_STATIC_DRAW);
        } finally {
            MemoryUtil.memFree(data);
        }
        attribute(0, 3, 0);
        attribute(1, 3, 3);
        attribute(2, 2, 6);
        attribute(3, 2, 8);
        uploadMaterials(source);
    }

    private void uploadMaterials(StarHarvesterPass.Source source) throws IOException {
        int slices = Surface.STELLAR.ordinal();
        var data = MemoryUtil.memAlloc(TILE * TILE * slices * 4);
        try {
            for (int i = 0; i < slices; i++) {
                String name = Surface.values()[i].name().toLowerCase(Locale.ROOT);
                try (var input = source.open("textures/block/star_lifter/" + name + ".png")) {
                    var image = ImageIO.read(input);
                    if (image == null || image.getWidth() < 1 || image.getHeight() < image.getWidth()) {
                        throw new IOException("Invalid Star Harvester material: " + name);
                    }
                    int size = image.getWidth();
                    for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
                        int argb = image.getRGB(x * size / TILE, size - 1 - y * size / TILE);
                        data.put((byte) (argb >> 16)).put((byte) (argb >> 8)).put((byte) argb).put((byte) (argb >> 24));
                    }
                }
            }
            data.flip();
            materials = glGenTextures();
            glBindTexture(GL_TEXTURE_2D_ARRAY, materials);
            uploadArray(data, slices);
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR);
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D_ARRAY, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glGenerateMipmap(GL_TEXTURE_2D_ARRAY);
        } finally {
            MemoryUtil.memFree(data);
        }
    }

    private static void uploadArray(java.nio.ByteBuffer data, int slices) {
        withTightPixels(() -> glTexImage3D(GL_TEXTURE_2D_ARRAY, 0, GL_SRGB8_ALPHA8,
                TILE, TILE, slices, 0, GL_RGBA, GL_UNSIGNED_BYTE, data));
    }

    static void withTightPixels(Runnable upload) {
        // Minecraft atlas and glyph uploads can leave strides and offsets for a different image.
        int[] names = {GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_IMAGE_HEIGHT,
                GL_UNPACK_SKIP_PIXELS, GL_UNPACK_SKIP_ROWS, GL_UNPACK_SKIP_IMAGES};
        int[] previous = new int[names.length];
        for (int i = 0; i < names.length; i++) previous[i] = glGetInteger(names[i]);
        try {
            for (int i = 0; i < names.length; i++) glPixelStorei(names[i], i == 0 ? 1 : 0);
            upload.run();
        } finally {
            for (int i = 0; i < names.length; i++) glPixelStorei(names[i], previous[i]);
        }
    }

    void draw(int rings) {
        glBindVertexArray(vao);
        glDrawArrays(GL_TRIANGLES, 0, ends[rings - 1]);
    }

    private static void attribute(int index, int count, int offset) {
        glEnableVertexAttribArray(index);
        glVertexAttribPointer(index, count, GL_FLOAT, false, STRIDE * Float.BYTES, (long) offset * Float.BYTES);
    }

    private static void quad(FloatArrayList out, Surface surface, int ring, Point a, Point b, Point c, Point d) {
        double ax = b.x() - a.x(), ay = b.y() - a.y(), az = b.z() - a.z();
        double bx = c.x() - a.x(), by = c.y() - a.y(), bz = c.z() - a.z();
        double x = ay*bz - az*by, y = az*bx - ax*bz, z = ax*by - ay*bx;
        double length = Math.sqrt(x*x + y*y + z*z);
        if (length < 1e-10) return;
        float nx = (float) (x/length), ny = (float) (y/length), nz = (float) (z/length);
        put(out, a, nx, ny, nz, 0, 0, surface, ring);
        put(out, b, nx, ny, nz, 1, 0, surface, ring);
        put(out, c, nx, ny, nz, 1, 1, surface, ring);
        put(out, a, nx, ny, nz, 0, 0, surface, ring);
        put(out, c, nx, ny, nz, 1, 1, surface, ring);
        put(out, d, nx, ny, nz, 0, 1, surface, ring);
    }

    private static void put(FloatArrayList out, Point p, float nx, float ny, float nz,
                            float u, float v, Surface surface, int ring) {
        out.add((float) p.x()); out.add((float) p.y()); out.add((float) p.z());
        out.add(nx); out.add(ny); out.add(nz);
        out.add(u); out.add(v); out.add(surface.ordinal()); out.add(ring);
    }

    @Override
    public void close() {
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vertices);
        glDeleteTextures(materials);
        vao = vertices = materials = 0;
    }
}
