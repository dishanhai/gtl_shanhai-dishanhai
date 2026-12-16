package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.joml.Vector3f;

/** 六座径向稳定器共用光笼姿态。局部 +Z 从投射口指向尾盖，长度坐标从星心量起。 */
final class MillenniumStabilizers {
    private static final int ARMOR = 23, SILVER = 24, COPPER = 25, LIGHT = 26, GRAPHITE = 28;
    private static final int SIDES = 18;

    // 从前镜片沿剖面走到背面的凹腔。各截面的材质用于连接前一圈。
    private record Ring(float z, float radius, int finish) {}
    private static final Ring[] BODY = {
            new Ring(24.50f, .44f, LIGHT),
            new Ring(24.56f, .50f, GRAPHITE),
            new Ring(24.45f, .56f, COPPER),
            new Ring(24.45f, .61f, SILVER),
            new Ring(24.69f, .71f, GRAPHITE),
            new Ring(24.69f, .79f, LIGHT),
            new Ring(24.53f, .86f, ARMOR),
            new Ring(24.51f, .92f, SILVER),
            new Ring(24.63f, .96f, COPPER),
            new Ring(24.82f, 1.15f, ARMOR),
            new Ring(24.89f, 1.21f, SILVER),
            new Ring(25.37f, 1.21f, ARMOR),
            new Ring(25.48f, 1.09f, GRAPHITE),
            new Ring(25.56f, 1.09f, LIGHT),
            new Ring(25.79f, .88f, SILVER),
            new Ring(25.86f, .86f, GRAPHITE),
            new Ring(25.94f, 1.13f, COPPER),
            new Ring(26.12f, 1.13f, COPPER),
            new Ring(26.18f, .88f, GRAPHITE),
            new Ring(26.27f, .88f, GRAPHITE),
            new Ring(26.33f, 1.13f, COPPER),
            new Ring(26.51f, 1.13f, COPPER),
            new Ring(26.57f, .88f, GRAPHITE),
            new Ring(26.66f, .88f, GRAPHITE),
            new Ring(26.72f, 1.13f, COPPER),
            new Ring(26.90f, 1.13f, COPPER),
            new Ring(26.96f, .88f, GRAPHITE),
            new Ring(27.05f, .88f, GRAPHITE),
            new Ring(27.11f, 1.13f, COPPER),
            new Ring(27.29f, 1.13f, COPPER),
            new Ring(27.35f, 1.03f, GRAPHITE),
            new Ring(27.45f, 1.03f, LIGHT),
            new Ring(27.54f, 1.31f, SILVER),
            new Ring(27.95f, 1.31f, ARMOR),
            new Ring(28.07f, 1.15f, GRAPHITE),
            new Ring(28.17f, 1.15f, COPPER),
            new Ring(28.68f, .96f, ARMOR),
            new Ring(28.77f, 1.01f, SILVER),
            new Ring(29.12f, 1.01f, GRAPHITE),
            new Ring(29.45f, .88f, ARMOR),
            new Ring(29.50f, .79f, SILVER),
            new Ring(29.50f, .72f, COPPER),
            new Ring(29.13f, .60f, GRAPHITE),
            new Ring(29.13f, .49f, LIGHT),
            new Ring(29.31f, .39f, SILVER),
            new Ring(29.35f, .31f, ARMOR)
    };

    // 护圈的截面以半径向右、轴向向上逆时针排列。第一项控制回到起点的内壁。
    private static final Ring[] SHROUD = {
            new Ring(24.94f, 1.88f, GRAPHITE), new Ring(24.94f, 2.12f, ARMOR),
            new Ring(25.01f, 2.20f, SILVER), new Ring(25.24f, 2.20f, ARMOR),
            new Ring(25.30f, 2.20f, LIGHT), new Ring(25.40f, 2.13f, ARMOR),
            new Ring(25.46f, 1.93f, COPPER), new Ring(25.38f, 1.82f, GRAPHITE)
    };
    private static final Ring[] CROWN = {
            new Ring(28.34f, 1.86f, GRAPHITE), new Ring(28.34f, 2.11f, COPPER),
            new Ring(28.43f, 2.20f, ARMOR), new Ring(28.73f, 2.20f, ARMOR),
            new Ring(28.81f, 2.14f, SILVER), new Ring(28.81f, 1.99f, ARMOR),
            new Ring(28.81f, 1.92f, LIGHT), new Ring(28.70f, 1.86f, GRAPHITE)
    };

    // 沿局部轴从小到大排列。半高沿半径，半宽沿切向。
    private record Section(float z, float radius, float height, float width) {}

    private MillenniumStabilizers() {}

    static void emit(MillenniumMesh.Sink out) {
        for (int axis = 0; axis < 6; axis++) {
            var unit = new Projector(out, axis);
            unit.body();
            for (int i = 0; i < 3; i++) {
                double a = Math.TAU * i / 3;
                unit.arc(SHROUD, a + Math.PI / 3, 98, 6);
                unit.arc(CROWN, a, 88, 5);
                unit.claw(a);
                unit.radiator(a + Math.PI / 3);
            }
        }
    }

    private record Projector(MillenniumMesh.Sink out, int axis) {
        void body() {
            Vector3f[] previous = null;
            for (Ring ring : BODY) {
                var points = new Vector3f[SIDES];
                for (int i = 0; i < SIDES; i++) {
                    double a = Math.TAU * i / SIDES;
                    points[i] = new Vector3f(ring.radius * (float) Math.cos(a), ring.radius * (float) Math.sin(a), ring.z);
                }
                if (previous == null) {
                    cap(points, ring, true);
                } else {
                    for (int i = 0; i < SIDES; i++) {
                        int j = (i + 1) % SIDES;
                        quad(previous[i], previous[j], points[j], points[i], ring.finish, 190, 0, 1);
                    }
                }
                previous = points;
            }
            cap(previous, BODY[BODY.length - 1], false);
        }

        void cap(Vector3f[] points, Ring ring, boolean front) {
            var center = new Vector3f(0, 0, ring.z);
            int material = front ? LIGHT : GRAPHITE;
            for (int i = 0; i < SIDES; i++) {
                int j = (i + 1) % SIDES;
                var a = points[front ? j : i];
                var b = points[front ? i : j];
                vertex(center, .5f, .5f, material, 255);
                vertex(a, .5f + .5f * a.x / ring.radius, .5f + .5f * a.y / ring.radius, material, 255);
                vertex(b, .5f + .5f * b.x / ring.radius, .5f + .5f * b.y / ring.radius, material, 255);
            }
        }

        void arc(Ring[] profile, double angle, double degrees, int steps) {
            Vector3f[] last = null;
            for (int i = 0; i <= steps; i++) {
                double a = angle + Math.toRadians(degrees) * ((double) i / steps - .5);
                float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                var slice = new Vector3f[profile.length];
                for (int j = 0; j < profile.length; j++) {
                    var r = profile[j];
                    slice[j] = new Vector3f(cos * r.radius, sin * r.radius, r.z);
                }
                if (last == null) {
                    close(slice, false, GRAPHITE);
                } else {
                    for (int j = 0; j < profile.length; j++) {
                        int k = (j + 1) % profile.length;
                        quad(last[j], slice[j], slice[k], last[k], profile[k].finish, 128,
                                (i - 1f) / steps, (float) i / steps);
                    }
                }
                last = slice;
            }
            close(last, true, GRAPHITE);
        }

        void claw(double angle) {
            // 三个接点朝向光笼，渐扩的爪臂折入前座。连接光束按此角度和半径投射。
            rail(angle, 0, COPPER, SILVER, LIGHT,
                    new Section(24.46f, 1.65f, .09f, .115f),
                    new Section(24.55f, 1.65f, .15f, .18f),
                    new Section(24.92f, 1.74f, .16f, .19f),
                    new Section(25.10f, 1.69f, .17f, .20f),
                    new Section(25.47f, 1.10f, .16f, .23f));
            rail(angle, 0, ARMOR, SILVER, GRAPHITE,
                    new Section(25.06f, 1.64f, .12f, .21f),
                    new Section(25.37f, 1.81f, .16f, .25f),
                    new Section(25.72f, 1.66f, .12f, .16f),
                    new Section(27.74f, 1.56f, .12f, .16f),
                    new Section(28.24f, 1.98f, .14f, .21f),
                    new Section(28.55f, 2.00f, .13f, .21f));
            // 侧向铜母线和脊背细灯与主体线圈之间留出可透视的间隙。
            for (float side : new float[]{-.16f, .16f}) {
                rail(angle, side, COPPER, 0, GRAPHITE,
                        new Section(25.54f, 1.56f, .057f, .042f),
                        new Section(27.78f, 1.45f, .057f, .042f));
            }
            rail(angle, 0, LIGHT, 0, LIGHT,
                    new Section(25.80f, 1.78f, .022f, .049f),
                    new Section(27.63f, 1.69f, .022f, .049f));
            rail(angle, 0, GRAPHITE, COPPER, SILVER,
                    new Section(27.57f, 1.16f, .13f, .19f),
                    new Section(27.87f, 1.58f, .10f, .19f));
            // 尾部的内外两道支撑之间是散热通道。
            for (float side : new float[]{-.32f, .32f}) {
                rail(angle, side, ARMOR, 0, SILVER,
                        new Section(28.36f, 1.87f, .14f, .06f),
                        new Section(29.02f, 1.04f, .10f, .06f));
            }
        }

        void radiator(double angle) {
            // 错开前后护圈的缺口。每个散热器有三片薄翅和两道收边的斜梁。
            for (float side : new float[]{-.23f, .23f}) {
                rail(angle, side, ARMOR, SILVER, GRAPHITE,
                        new Section(26.95f, 1.15f, .07f, .065f),
                        new Section(27.56f, 1.93f, .13f, .092f),
                        new Section(28.09f, 2.34f, .11f, .090f),
                        new Section(29.24f, 2.44f, .08f, .070f));
            }
            for (int i = 0; i < 3; i++) {
                rail(angle, 0, GRAPHITE, 0, i == 2 ? COPPER : ARMOR,
                        new Section(27.29f + i * .11f, 1.11f + i * .21f, .06f, .17f),
                        new Section(28.04f, 1.37f + i * .32f, .06f, .17f),
                        new Section(29.08f, 1.42f + i * .37f, .042f, .17f));
            }
            rail(angle, 0, ARMOR, COPPER, SILVER,
                    new Section(28.11f, 2.29f, .085f, .19f),
                    new Section(29.16f, 2.45f, .10f, .25f),
                    new Section(29.35f, 2.43f, .047f, .18f));
            rail(angle, 0, LIGHT, 0, GRAPHITE,
                    new Section(28.35f, 2.408f, .022f, .069f),
                    new Section(29.04f, 2.53f, .022f, .069f));
            // 前环内沿的斜撑与弧段之间有窄缝。
            for (float side : new float[]{-.20f, .20f}) {
                rail(angle, side, ARMOR, 0, COPPER,
                        new Section(25.02f, 1.85f, .13f, .064f),
                        new Section(25.53f, 1.04f, .095f, .064f));
            }
        }

        // 对齐到局部径向的截面。倒角沿每一道折线连续，不给相邻截面重复封口。
        void rail(double angle, float tangent, int finish, int bevel, int end, Section... path) {
            float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
            int sides = bevel == 0 ? 4 : 8;
            Vector3f[] previous = null;
            for (Section s : path) {
                var slice = new Vector3f[sides];
                for (int i = 0; i < sides; i++) {
                    int corner = i * 4 / sides;
                    float x = corner == 1 || corner == 2 ? 1 : -1;
                    float y = corner < 2 ? -1 : 1;
                    if (bevel != 0) {
                        if ((i + corner) % 2 == 0) y *= .68f;
                        else x *= .68f;
                    }
                    float r = s.radius + x * s.height, t = tangent + y * s.width;
                    slice[i] = new Vector3f(cos * r - sin * t, sin * r + cos * t, s.z);
                }
                if (previous == null) {
                    close(slice, true, end);
                } else {
                    for (int i = 0; i < sides; i++) {
                        int j = (i + 1) % sides;
                        int material = bevel != 0 && i % 2 == 0 ? bevel : finish;
                        quad(previous[i], previous[j], slice[j], slice[i], material, 128, 0, 1);
                    }
                }
                previous = slice;
            }
            close(previous, false, end);
        }

        void close(Vector3f[] points, boolean reverse, int material) {
            int edge = material == LIGHT ? 128 : 255;
            for (int i = 1; i < points.length - 1; i++) {
                endVertex(points, 0, material, edge);
                endVertex(points, reverse ? i + 1 : i, material, edge);
                endVertex(points, reverse ? i : i + 1, material, edge);
            }
        }

        void endVertex(Vector3f[] points, int index, int material, int edge) {
            double angle = Math.TAU * index / points.length;
            vertex(points[index], .5f + .5f * (float) Math.cos(angle),
                    .5f + .5f * (float) Math.sin(angle), material, edge);
        }

        void quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int material, int intensity, float u0, float u1) {
            int edge = material == LIGHT ? intensity : 255;
            vertex(a, u0, 0, material, edge);
            vertex(b, u1, 0, material, edge);
            vertex(c, u1, 1, material, edge);
            vertex(a, u0, 0, material, edge);
            vertex(c, u1, 1, material, edge);
            vertex(d, u0, 1, material, edge);
        }

        void vertex(Vector3f point, float u, float v, int material, int edge) {
            // 循环置换坐标并同时翻转两轴，保持六个方向的外法线绕序。
            float x = axis % 2 == 0 ? point.x : -point.x;
            float z = axis % 2 == 0 ? point.z : -point.z;
            switch (axis / 2) {
                case 0 -> out.put(z, x, point.y, u, v, 11, material, axis, edge, 0);
                case 1 -> out.put(point.y, z, x, u, v, 11, material, axis, edge, 0);
                case 2 -> out.put(x, point.y, z, u, v, 11, material, axis, edge, 0);
            }
        }
    }
}
