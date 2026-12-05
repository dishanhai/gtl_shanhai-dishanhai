// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.joml.Intersectionf;
import org.joml.Vector3fc;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** The same authored triangles provide the GPU batch and the nearest visible mouse target. */
public final class ReposeMesh {
    private static final int STRIDE = 5;
    private static final int TRIANGLE = STRIDE * 3;

    private record Piece(int material, int object, float[] vertices,
                         float left, float bottom, float near, float right, float top, float far) {}

    private static final class Cabin {
        static final ReposeMesh MESH = load();
    }

    public static ReposeMesh cabin() { return Cabin.MESH; }

    private final Piece[] pieces;
    private final int vertexCount;

    private ReposeMesh(Piece[] pieces, int vertexCount) {
        this.pieces = pieces;
        this.vertexCount = vertexCount;
    }

    private static ReposeMesh load() {
        try (var input = com.dishanhai.gt_shanhai.api.pack.RuntimeAssetPack.openBinary("/assets/gt_shanhai/repose/cabin.mesh")) {
            if (input == null) throw new IOException("Missing cabin.mesh");
            var data = ByteBuffer.wrap(input.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            if (data.getInt() != 0x32535052) throw new IOException("Unexpected cabin mesh format");
            var pieces = new Piece[data.getInt()];
            int vertices = 0;
            for (int part = 0; part < pieces.length; part++) {
                int material = Byte.toUnsignedInt(data.get());
                int object = Byte.toUnsignedInt(data.get());
                int count = Short.toUnsignedInt(data.getShort());
                if (count == 0 || count % 3 != 0) throw new IOException("Invalid cabin triangle count");
                vertices += count;
                float[] points = new float[count * STRIDE];
                float left = Float.POSITIVE_INFINITY, bottom = left, near = left;
                float right = Float.NEGATIVE_INFINITY, top = right, far = right;
                for (int i = 0; i < points.length; i += STRIDE) {
                    float x = data.getShort() / 2048f, y = data.getShort() / 2048f, z = data.getShort() / 2048f;
                    points[i] = x;
                    points[i + 1] = y;
                    points[i + 2] = z;
                    points[i + 3] = material + data.getShort() / 32000f;
                    points[i + 4] = object + data.getShort() / 32000f;
                    left = Math.min(left, x); right = Math.max(right, x);
                    bottom = Math.min(bottom, y); top = Math.max(top, y);
                    near = Math.min(near, z); far = Math.max(far, z);
                }
                pieces[part] = new Piece(material, object, points, left, bottom, near, right, top, far);
            }
            if (data.hasRemaining()) throw new IOException("Trailing cabin mesh data");
            return new ReposeMesh(pieces, vertices);
        } catch (IOException error) {
            throw new IllegalStateException("Cannot open employee lounge geometry", error);
        }
    }

    VertexBuffer upload() {
        return StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX, buffer -> {
            for (var piece : pieces) {
                var p = piece.vertices;
                for (int i = 0; i < p.length; i += STRIDE) {
                    buffer.vertex(p[i], p[i + 1], p[i + 2]).uv(p[i + 3], p[i + 4]).endVertex();
                }
            }
        });
    }

    int vertexCount() { return vertexCount; }

    public int hit(Vector3fc eye, Vector3fc ray) {
        float nearest = Float.POSITIVE_INFINITY;
        int hit = 0;
        float ex = eye.x(), ey = eye.y(), ez = eye.z();
        float dx = ray.x(), dy = ray.y(), dz = ray.z();
        for (var piece : pieces) {
            // Pad planar bounds so a ray along a pane edge never divides 0 by 0 in a slab test.
            if (!Intersectionf.testRayAab(ex, ey, ez, dx, dy, dz,
                    piece.left - .001f, piece.bottom - .001f, piece.near - .001f,
                    piece.right + .001f, piece.top + .001f, piece.far + .001f)) continue;
            var p = piece.vertices;
            for (int i = 0; i < p.length; i += TRIANGLE) {
                float t = Intersectionf.intersectRayTriangle(ex, ey, ez, dx, dy, dz,
                        p[i], p[i + 1], p[i + 2], p[i + 5], p[i + 6], p[i + 7],
                        p[i + 10], p[i + 11], p[i + 12], .000001f);
                if (t > .08f && t < nearest) {
                    nearest = t;
                    hit = piece.object;
                }
            }
        }
        return hit;
    }
}
