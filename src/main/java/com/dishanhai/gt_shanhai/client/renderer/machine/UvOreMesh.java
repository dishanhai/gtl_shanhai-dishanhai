package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Shared lathed parts. Each strip revolves around local Z, in Minecraft block units. */
final class UvOreMesh {
    private static final double TURN = 2 * Math.PI;
    // The high byte selects the material in uv_ore_line.fsh. The render pass stays opaque.
    private static final int BASALT = 0x20304359, STEEL = 0x20728ba3, SILVER = 0x20c4d6dd;
    private static final int BRONZE = 0x20de934b, INLAY = 0x9040ddd4, GEM = 0xf025aee3;
    private static final UvOreMesh STATOR = stator();
    private static final UvOreMesh IRIS = iris();
    private static final UvOreMesh GIMBAL = gimbal();
    private static final UvOreMesh CRYSTAL = crystal();
    private static final UvOreMesh DRUM = drum();
    private static final UvOreMesh SCREW = screw();
    private static final UvOreMesh PUMP = pump();
    private static final UvOreMesh IMPELLER = impeller();

    private record Point(float x, float y, float z) {}
    private record Face(Point a, Point b, Point c, Point d, int color) {}
    private final List<Face> faces = new ArrayList<>();

    private UvOreMesh() {}

    static void collector(VertexConsumer vertices, Matrix4f base, float phase, int surface) {
        STATOR.draw(vertices, base, surface);
        IRIS.draw(vertices, new Matrix4f(base).rotateZ(phase * .5f), surface);
        GIMBAL.draw(vertices, new Matrix4f(base).rotateZ(-phase * .35f).rotateY(.57f), surface);
        CRYSTAL.draw(vertices, new Matrix4f(base).rotateX((float) (-Math.PI / 2)).rotateZ(phase), surface);
    }

    static void mill(VertexConsumer vertices, Matrix4f base, float phase, int surface) {
        for (int side = -1; side <= 1; side += 2) {
            var axis = new Matrix4f(base).translate(4 * side, 0, 0).rotateX((float) (-Math.PI / 2));
            DRUM.draw(vertices, axis, surface);
            // Mirroring the flight and its rotation keeps both screws feeding downwards.
            SCREW.draw(vertices, axis.scale(side, 1, 1).rotateZ(phase), surface);
        }
        // The settling column has its own shallow recess in front of the glass.
        var drive = new Matrix4f(base).translate(0, -1, 2);
        PUMP.draw(vertices, drive, surface);
        IMPELLER.draw(vertices, drive.rotateZ(-phase * 1.5f), surface);
    }

    private static UvOreMesh stator() {
        var mesh = new UvOreMesh();
        mesh.band(3.13, 3.47, -.82, .82, 32, BASALT);
        for (int sign : new int[]{-1, 1}) {
            mesh.band(3.19, 3.42, sign * .83 - .055, sign * .83 + .055, 32, SILVER);
            mesh.band(3.08, 3.14, sign * .69 - .08, sign * .69 + .08, 32, INLAY);
        }
        for (int i = 0; i < 8; i++) {
            double angle = i * TURN / 8;
            // The four diagonal lugs seat directly in the winding.
            double radius = i % 2 == 0 ? 3.44 : 3.65;
            if (i % 2 == 0) {
                mesh.sector(angle - .095, angle + .095, 3.40, 4.55, -.42, .42, BASALT);
                mesh.sector(angle - .113, angle + .113, 3.82, 4.10, -.51, .51, STEEL);
                mesh.sector(angle - .080, angle + .080, 3.87, 4.05, .51, .56, BRONZE);
            }
            mesh.sector(angle - .105, angle + .105, 3.04, radius, -.97, .97, STEEL);
            mesh.sector(angle - .046, angle + .046, 3.08, 3.39, .975, 1.02, BRONZE);
        }
        return mesh;
    }

    private static UvOreMesh iris() {
        var mesh = new UvOreMesh();
        mesh.band(2.69, 2.98, -.33, .33, 32, BRONZE);
        for (int i = 0; i < 16; i++) {
            double a = i * TURN / 16;
            mesh.sector(a + .017, a + .374, 2.55, 3.01, -.48, .48, i % 2 == 0 ? SILVER : STEEL);
            mesh.sector(a + .058, a + .33, 2.68, 2.89, .482, .53, BASALT);
            mesh.sector(a + .09, a + .29, 2.74, 2.81, .531, .55, INLAY);
        }
        return mesh;
    }

    private static UvOreMesh gimbal() {
        var mesh = new UvOreMesh();
        mesh.band(2.13, 2.31, -.14, .14, 32, BRONZE);
        mesh.band(2.08, 2.14, -.04, .04, 32, INLAY);
        for (int i = 0; i < 4; i++) {
            double a = TURN * i / 4;
            mesh.sector(a - .14, a + .14, 2.02, 2.4, -.21, .21, BASALT);
            mesh.sector(a - .06, a + .06, 2.07, 2.34, .22, .26, SILVER);
        }
        return mesh;
    }

    private static UvOreMesh crystal() {
        var mesh = new UvOreMesh();
        for (int i = 0; i < 6; i++) {
            double a = i * TURN / 6, b = (i + 1) * TURN / 6;
            for (int side : new int[]{-1, 1}) {
                Point tip = point(0, a, side * 1.94);
                mesh.faces.add(new Face(point(1.04, a, side * .49), point(1.04, b, side * .49),
                        tip, tip, GEM));
            }
            mesh.skin(a, b, 1.04, -.49, 1.04, .49, GEM);
        }
        mesh.band(1.04, 1.13, -.104, .104, 6, BASALT);
        mesh.band(1.13, 1.16, -.035, .035, 6, BRONZE);
        return mesh;
    }

    private static UvOreMesh pump() {
        var mesh = new UvOreMesh();
        mesh.band(.01, 1.41, -.48, -.26, 24, BASALT);
        mesh.band(1.22, 1.42, -.27, .22, 24, STEEL);
        mesh.band(1.24, 1.32, .22, .27, 24, BRONZE);
        mesh.band(.74, .99, -.25, -.2, 24, INLAY);
        for (int i = 0; i < 4; i++) {
            double a = i * TURN / 4;
            mesh.sector(a - .21, a + .21, 1.34, i % 2 == 0 ? 1.54 : 2.06, -.34, .1, BASALT);
            mesh.sector(a - .12, a + .12, 1.25, 1.47, .11, .32, SILVER);
        }
        return mesh;
    }

    private static UvOreMesh impeller() {
        var mesh = new UvOreMesh();
        mesh.band(0, .47, -.22, .29, 12, BRONZE);
        mesh.band(0, .32, .29, .39, 6, STEEL);
        for (int i = 0; i < 8; i++) {
            double a = TURN * i / 8;
            mesh.faces.add(new Face(point(.4, a, .17), point(.4, a + .55, -.1),
                    point(1.16, a + .94, -.12), point(1.16, a + .45, .13), SILVER));
            mesh.faces.add(new Face(point(.4, a, .17), point(1.16, a + .45, .13),
                    point(1.16, a + .45, .035), point(.4, a, .065), STEEL));
        }
        return mesh;
    }

    private static UvOreMesh drum() {
        var mesh = new UvOreMesh();
        mesh.band(.02, .72, -2.99, 2.99, 16, BASALT);
        mesh.band(.71, .77, -2.17, 2.17, 16, INLAY);
        for (int side : new int[]{-1, 1}) {
            double z = 2.67 * side;
            mesh.band(.71, 1.42, z - .31, z + .31, 16, STEEL);
            mesh.band(1.41, 1.46, z - .09, z + .09, 16, BRONZE);
            mesh.band(.7, 1.08, 2.25 * side - .10, 2.25 * side + .10, 16, SILVER);
            for (int j = 0; j < 8; j++) {
                double a = j * TURN / 8;
                mesh.sector(a - .12, a + .12, 1.38, 1.48, z - .2, z + .2, BASALT);
            }
        }
        return mesh;
    }

    private static UvOreMesh screw() {
        var mesh = new UvOreMesh();
        for (int j = 0; j < 8; j++) {
            double a = TURN * j / 8;
            mesh.sector(a + .06, a + TURN / 8 - .06, .74, .86, -2.17, 2.17, BASALT);
        }
        // Continuous helical web with a thicker replaceable cutting edge.
        for (int j = 0; j < 60; j++) {
            double a = TURN * j / 20, b = TURN * (j + 1) / 20;
            double z = -2 + j / 15.0, end = -2 + (j + 1) / 15.0;
            for (int sign : new int[]{-1, 1}) {
                double dz = sign * .12;
                mesh.faces.add(new Face(point(.76, a, z + dz), point(.76, b, end + dz),
                        point(1.39, b, end + dz), point(1.39, a, z + dz), STEEL));
            }
            mesh.faces.add(new Face(point(1.39, a, z - .12), point(1.39, b, end - .12),
                    point(1.39, b, end + .12), point(1.39, a, z + .12), j % 5 == 0 ? BRONZE : SILVER));
            if (j % 5 == 0) mesh.sector(a, b, 1.29, 1.45, z - .15, z + .20, BRONZE);
        }
        return mesh;
    }

    private static Point point(double radius, double angle, double z) {
        return new Point((float) (Math.cos(angle) * radius), (float) (Math.sin(angle) * radius), (float) z);
    }

    private void skin(double a, double b, double r0, double z0, double r1, double z1, int color) {
        faces.add(new Face(point(r0, a, z0), point(r0, b, z0), point(r1, b, z1), point(r1, a, z1), color));
    }

    private void sector(double a, double b, double inner, double outer, double lo, double hi, int color) {
        sleeve(a, b, inner, outer, lo, hi, color);
        for (double angle : new double[]{a, b}) {
            faces.add(new Face(point(inner, angle, lo), point(outer, angle, lo),
                    point(outer, angle, hi), point(inner, angle, hi), color));
        }
    }

    private void band(double inner, double outer, double lo, double hi, int count, int color) {
        for (int i = 0; i < count; i++) {
            sleeve(i * TURN / count, (i + 1) * TURN / count, inner, outer, lo, hi, color);
        }
    }

    private void sleeve(double a, double b, double inner, double outer, double lo, double hi, int color) {
        skin(a, b, outer, lo, outer, hi, color);
        skin(a, b, inner, lo, inner, hi, color);
        skin(a, b, inner, lo, outer, lo, color);
        skin(a, b, inner, hi, outer, hi, color);
    }

    private void draw(VertexConsumer out, Matrix4f transform, int u) {
        for (Face face : faces) {
            vertex(out, transform, face.a, u, 0, face.color);
            vertex(out, transform, face.b, u + 1, 0, face.color);
            vertex(out, transform, face.c, u + 1, 1, face.color);
            vertex(out, transform, face.d, u, 1, face.color);
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f transform, Point point, int u, int v, int color) {
        out.vertex(transform, point.x, point.y, point.z).uv(u, v).color(color).endVertex();
    }
}
