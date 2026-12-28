package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import static com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftDockMesh.*;

/** CPU tessellation for the solid collar, service bays and control deck. */
final class HelioliftLightMesh {
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);
    private final BufferBuilder out;

    HelioliftLightMesh(BufferBuilder out) { this.out = out; }

    private void vertex(Vec3 p, Vec3 normal, int material, double u, double v) {
        out.vertex(p.x, p.y, p.z).color((int) (128 + 127 * normal.x), (int) (128 + 127 * normal.y),
                (int) (128 + 127 * normal.z), material).uv((float) u, (float) v).endVertex();
    }

    // Coordinates on an ordinary face are measured in blocks, independently of its orientation.
    private void face(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int material) {
        Vec3 ab = b.subtract(a), ad = d.subtract(a);
        var n = ab.cross(ad).normalize();
        double u = ab.length(), v = ad.length();
        vertex(a, n, material, 0, 0);
        vertex(b, n, material, u, 0);
        vertex(c, n, material, u, v);
        vertex(d, n, material, 0, v);
    }

    private void bar(Vec3 a, Vec3 b, double width, double height, int material) {
        Vec3 axis = b.subtract(a).normalize();
        Vec3 side = axis.cross(Math.abs(axis.y) > .95 ? new Vec3(a.x, 0, a.z) : Y).normalize();
        Vec3 up = side.cross(axis).scale(height * .5);
        side = side.scale(width * .5);
        var p = a.subtract(side).subtract(up);
        var q = a.add(side).subtract(up);
        var r = a.add(side).add(up);
        var s = a.subtract(side).add(up);
        var shift = b.subtract(a);
        var p1 = p.add(shift);
        var q1 = q.add(shift);
        var r1 = r.add(shift);
        var s1 = s.add(shift);
        face(p, p1, q1, q, material);
        face(q, q1, r1, r, material);
        face(r, r1, s1, s, material);
        face(s, s1, p1, p, material);
        face(p, q, r, s, material);
        face(s1, r1, q1, p1, material);
    }

    private void spar(Vec3 a, Vec3 b, double width, int material) {
        bar(a, b, width, width, material);
    }

    private static Vec3 polar(double radius, double y, double angle) {
        return new Vec3(radius * Math.cos(angle), y, radius * Math.sin(angle));
    }

    private void belt(double inner, double outer, double bottom, double top, int body, int sides) {
        final int count = 192;
        for (int i = 0; i < count; i++) {
            double a = Math.TAU * i / count, b = Math.TAU * ((i + 1) % count) / count;
            var p = polar(inner, bottom, a);
            var q = polar(outer, bottom, a);
            var r = polar(outer, top, a);
            var s = polar(inner, top, a);
            var p1 = polar(inner, bottom, b);
            var q1 = polar(outer, bottom, b);
            var r1 = polar(outer, top, b);
            var s1 = polar(inner, top, b);
            face(p, p1, q1, q, body);
            face(q, q1, r1, r, sides);
            face(r, r1, s1, s, body);
            face(s, s1, p1, p, sides);
        }
    }

    void collar() {
        // Keep the entire equatorial deck walkable at y=-2.5. Four narrow guides
        // above and below it follow the alloy and red tracks of the GT blueprint.
        belt(102.51, 111.49, -3.44, -2.50, ARMOR, FRAME);
        for (int side : new int[]{-1, 1}) {
            int rail = 107 + side * 3;
            int rim = rail + side;
            belt(rim - .40, rim + .40, -2.51, -1.61, CLARET, CLARET);
            belt(rim - .44, rim + .44, -1.96, -1.77, FRAME, RAIL);
            belt(rail - .48, rail + .48, 2.22, 3.42, FRAME, ARMOR);
            belt(rail - .36, rail + .36, 1.72, 2.22, DARK, RAIL);
            belt(rail - .48, rail + .48, -4.73, -3.42, FRAME, DARK);
            belt(rail - .39, rail + .39, -5.30, -4.73, DARK, RAIL);
            for (int i = 0; i < 48; i++) {
                double a = Math.TAU * i / 48, b = Math.TAU * (i + 1) / 48;
                bar(polar(rail, -2.53, a), polar(rail, 2.4, a), .65, .71, FRAME);
                spar(polar(rail, -2.2, a), polar(rail, 2.37, (a + b) * .5), .21, CLARET);
                spar(polar(rail, 2.37, (a + b) * .5), polar(rail, -2.2, b), .21, CLARET);
                spar(polar(rim, -1.65, a), polar(rim, -1.42, a), .44, BEACON);
            }
        }
        for (int i = 0; i < 12; i++) {
            double a = i * Math.TAU / 12;
            for (int sign : new int[]{-1, 1}) {
                double theta = a + sign * .017;
                for (int r : new int[]{103, 111}) {
                    bar(polar(r, -4.05, theta), polar(r, 4.05, theta), 1.1, 1.1, ARMOR);
                    bar(polar(r, -1.1, theta), polar(r, 1.1, theta), 1.31, 1.31, CLARET);
                    bar(polar(r, -.19, theta), polar(r, .19, theta), 1.37, 1.37, RAIL);
                }
                for (double y : new double[]{-4, 4}) {
                    bar(polar(102.52, y, theta), polar(111.48, y, theta), 1.04, .82, FRAME);
                    spar(polar(103, Math.copySign(2.6, y), theta), polar(105, y, theta), .51, CLARET);
                    spar(polar(111, Math.copySign(2.6, y), theta), polar(109, y, theta), .51, CLARET);
                }
                bar(polar(107, sign * 4.6, a - .021), polar(107, sign * 4.6, a + .021), 3.0, 1.46, DARK);
                for (int j = -3; j <= 3; j++) {
                    double thetaFin = a + .005 * j;
                    double y = sign * (6.4 - .29 * Math.abs(j));
                    bar(polar(107, sign * 5, thetaFin), polar(107, y, thetaFin), .33, 2.30, FIN);
                }
                bar(polar(105.93, sign * 5.67, a), polar(108.07, sign * 5.67, a), .44, .12, BEACON);
            }
        }
        for (int side : new int[]{-1, 1}) {
            // Both bridges terminate at solid five-wide ribs.
            plate(side * 102.54, side * 103.44, 1, 0, 2.45, 3.43, .41, DARK);
            for (int i = 0; i < 7; i++) {
                double y = -1.25 + i * .66;
                plate(side * 102.51, side * 102.57, y, 0, 1.36, .22, .17, i == 2 ? CLARET : FIN);
                if (i == 2 || i == 6) plate(side * 102.50, side * 102.52, y, 0, 1.02, .045, .04, RAIL);
            }
            bar(new Vec3(side * 90.5, -3, 0), new Vec3(side * 102.6, -3, 0), 4.9, 1, ARMOR);
            for (double z : new double[]{-2.16, 2.16}) {
                bar(new Vec3(side * 90.7, -3, z), new Vec3(side * 102.7, -3, z), .57, 1.1, FRAME);
                bar(new Vec3(side * 91.35, -2.44, z), new Vec3(side * 102.5, -2.44, z), .13, .04, RAIL);
            }
        }
    }

    // Extrude a clipped rectangle along X. Its facets are shared by hull plates, frames and ribs.
    private static Vec3[] section(double x, double y, double z, double w, double h, double cut) {
        return new Vec3[]{
                new Vec3(x, y + h, z - w + cut), new Vec3(x, y + h, z + w - cut),
                new Vec3(x, y + h - cut, z + w), new Vec3(x, y - h + cut, z + w),
                new Vec3(x, y - h, z + w - cut), new Vec3(x, y - h, z - w + cut),
                new Vec3(x, y - h + cut, z - w), new Vec3(x, y + h - cut, z - w)};
    }

    private void skin(Vec3[] a, Vec3[] b, int flat, int bevel) {
        for (int i = 0; i < 8; i++) {
            int next = (i + 1) % 8;
            face(a[i], b[i], b[next], a[next], (i & 1) == 0 ? flat : bevel);
        }
    }

    private void cap(Vec3[] p, int material) {
        // A single planar UV basis keeps panel seams straight across the bevel fan.
        for (int i = 1; i < 7; i += 2) {
            for (int j = 0; j < 4; j++) {
                var v = p[j == 0 ? 0 : i + j - 1];
                vertex(v, X, material, v.z - p[0].z, p[0].y - v.y);
            }
        }
    }

    private void plate(double x0, double x1, double y, double z, double w, double h, double cut, int material) {
        var a = section(x0, y, z, w, h, cut);
        var b = section(x1, y, z, w, h, cut);
        skin(a, b, material, material);
        cap(a, material);
        cap(b, material);
    }

    void bay(double z) {
        // Octagonal pressure shell, centred on the actual sealed bay. A dark recess
        // between each pair of ribs leaves space for the interrupted running lights.
        var rear = section(95.53, 16, z, 10.18, 7.18, 3.65);
        var a = section(96.57, 16, z, 11.04, 8.04, 4.12);
        var b = section(115.50, 16, z, 11.04, 8.04, 4.12);
        var front = section(116.08, 16, z, 10.42, 7.42, 3.76);
        skin(rear, a, FRAME, CLARET);
        skin(a, b, ARMOR, DARK);
        skin(b, front, FRAME, CLARET);
        cap(rear, DARK);
        cap(front, ARMOR);
        for (int x = 96; x <= 116; x += 5) {
            var shoulder = section(x - .40, 16, z, 10.86, 7.86, 4.04);
            var crown = section(x - .19, 16, z, 11.44, 8.44, 4.26);
            var other = section(x + .19, 16, z, 11.44, 8.44, 4.26);
            skin(shoulder, crown, FRAME, CLARET);
            skin(crown, other, CLARET, RAIL);
            skin(other, section(x + .40, 16, z, 10.86, 7.86, 4.04), FRAME, CLARET);
        }
        for (int sign : new int[]{-1, 1}) {
            for (int band = 0; band < 4; band++) {
                double x = 96.61 + 5 * band;
                for (int side : new int[]{-1, 1}) {
                    double sideZ = z + side * 11.10;
                    double y = 16 + sign * 2.90;
                    bar(new Vec3(x, y, sideZ), new Vec3(x + 3.78, y, sideZ), .30, 1.01, FIN);
                    bar(new Vec3(x, y, sideZ + .16 * side),
                            new Vec3(x + 2.84, y, sideZ + .16 * side), .051, .16, RAIL);
                    var end = new Vec3(x + 3.82, 16 + sign * 8.13, z + side * 4.4);
                    bar(end.add(-3.82, 0, 0), end, 3.75, .32, FIN);
                    var bevel = new Vec3(x + 3.68, 16 + sign * 6.05, z + side * 9.15);
                    spar(bevel.add(-3.46, 0, 0), bevel, .27, RAIL);
                    var latch = new Vec3(x + 1.03, 16 + sign * 1.21, z + side * 11.13);
                    bar(latch, latch.add(1.75, 0, 0), .39, .51, FRAME);
                    var pin = latch.add(.25, 0, side * .20);
                    bar(pin, pin.add(.36, 0, 0), .04, .17, BEACON);
                    var spine = new Vec3(x + .27, 16 + sign * 8.27, z + side * 1.61);
                    bar(spine, spine.add(3.21, 0, 0), 1.24, .33, CLARET);
                    bar(spine.add(.27, .16 * sign, 0), spine.add(2.96, .16 * sign, 0), .18, .06, RAIL);
                }
            }
            // Raised cheek guards and recessed horizontal banks leave 12 exposed round apertures.
            double row = 16 + sign * 2;
            plate(116.06, 116.22, row, z, 8.41, .86, .61, DARK);
            for (double divider : new double[]{-5.5, -2.5, 0, 2.5, 5.5}) {
                plate(116.21, 116.38, row, z + divider, .22, .77, .18, FRAME);
                plate(116.36, 116.42, row, z + divider, .11, .46, .08, CLARET);
            }
            plate(116.06, 116.31, row + sign * 1.75, z, 7.95, .46, .41, FRAME);
            plate(116.29, 116.36, row + sign * 1.75, z, 6.58, .09, .07, RAIL);
            plate(116.06, 116.35, 16, z + sign * 9.5, .67, 3.65, .64, FIN);
            plate(116.06, 116.38, 16 + sign * 5.73, z, 5.9, .96, .81, FIN);
            plate(95.51, 95.55, row, z, 7.31, 1.3, .6, FIN);
        }
        plate(116.07, 116.28, 16, z, 8.5, .51, .50, CLARET);
        plate(116.26, 116.32, 16, z, 7.34, .11, .09, RAIL);
        plate(116.30, 116.48, 16, z, .75, .4, .33, BEACON);
        plate(95.52, 95.55, 16, z, 7.9, .17, .12, RAIL);
        // A four-legged saddle on the outer guide, with the inspection gap left open.
        for (int s : new int[]{-1, 1}) {
            double x = 103 + 2 * s;
            for (int side : new int[]{-1, 1}) {
                double dz = side * 2.84;
                spar(new Vec3(x, 3.28, z + dz), new Vec3(x, 8.4, z + dz), .86, FRAME);
                spar(new Vec3(x, 3.95, z + dz), new Vec3(x, 7.89, z), .54, CLARET);
            }
            bar(new Vec3(x, 6, z - 3.38), new Vec3(x, 6, z + 3.38), .98, .48, RAIL);
        }
    }

    void landing(int x) {
        // HLR1 stops at x-.5. The tapered mount reaches back into that truss, but
        // everything in front of the face stays outside the three-block walkway.
        var foot = section(x - 1.72, 0, 0, 1.57, 1.53, .91);
        var flange = section(x - .44, 0, 0, 2.50, 2.46, .54);
        skin(foot, flange, DARK, CLARET);
        cap(foot, DARK);
        plate(x - .45, x + .16, 0, 0, 2.50, 2.47, .44, ARMOR);
        plate(x + .15, x + .28, 2, 0, 2.47, .47, .27, DARK);
        plate(x + .13, x + .24, 0, 0, 1.77, 1.34, .98, CLARET);
        plate(x + .22, x + .33, 0, 0, 1.56, 1.18, .91, FRAME);
        plate(x + .32, x + .38, 0, 0, 1.14, 1.05, .61, DARK);
        socket(new Vec3(x, 0, 0), false, CONSOLE);
        // A level walkable deck, dark undercarriage and a separate lower port bank.
        bar(new Vec3(x + .08, -1.981, 0), new Vec3(x + 2.55, -1.981, 0), 4.87, .957, ARMOR);
        plate(x + 2.50, x + 3.28, -2.08, 0, 2.47, .38, .21, DARK);
        for (int sign : new int[]{-1, 1}) {
            double z = sign * 2.22;
            bar(new Vec3(x + .23, -1.779, z), new Vec3(x + 2.58, -1.779, z), .51, .54, FRAME);
            bar(new Vec3(x + .36, -1.505, z), new Vec3(x + 2.43, -1.505, z), .12, .010, RAIL);
            spar(new Vec3(x + .25, -3.24, sign), new Vec3(x + 2.85, -2.31, sign), .43, FRAME);
            bar(new Vec3(x + .15, -2.85, sign), new Vec3(x + 2.29, -2.85, sign), .83, .70, FIN);
            plate(x + .16, x + .38, 0, z, .21, 1.27, .18, FIN);
            plate(x + .37, x + .42, 0, z, .09, .95, .08, RAIL);
            for (int side : new int[]{-1, 1}) {
                var a = new Vec3(x + .35, sign * .72, side * .93);
                var b = new Vec3(x + .35, sign * 1.29, side * 1.54);
                spar(a, b, .23, CLARET);
                spar(a.add(.13, 0, 0), b.add(.13, 0, 0), .04, BEACON);
            }
        }
    }

    void coupling(BlockPos p) {
        plate(p.getX() - .49, p.getX() + .19, p.getY(), p.getZ(), .47, .46, .20, CLARET);
        spar(Vec3.atLowerCornerOf(p).add(-.12, 0, -.38),
                Vec3.atLowerCornerOf(p).add(-.12, 0, -.65), .46, FRAME);
        socket(Vec3.atLowerCornerOf(p), false, EXPANSION);
    }

    void couplerSeat(BlockPos host, Direction outside) {
        Vec3 p = Vec3.atLowerCornerOf(host);
        Vec3 n = Vec3.atLowerCornerOf(outside.getNormal());
        Vec3 u = outside.getAxis() == Direction.Axis.Y ? Z : Y;
        // The optical shell recedes furthest behind the O star's two Z contacts.
        socket(p, n, u, n.cross(u), FIN, n.z == 0 ? 2.93 : 4.16);
    }

    void socket(Vec3 p, boolean vertical, int material) {
        socket(p, vertical ? Y : X, Z.reverse(), vertical ? X.reverse() : Y, material, 0);
    }

    private void socket(Vec3 p, Vec3 n, Vec3 u, Vec3 v, int material, double reach) {
        final int count = 16;
        // Flare the mounting cone, keeping the luminous lip inside the controller's hit face.
        boolean controller = material == CONSOLE;
        double scale = controller ? 1.23 : 1;
        double root = controller ? .93 : .455, lip = .402 * scale, aperture = .368 * scale;
        Vec3 back = p.add(n.scale(controller ? .36 : .12)), face = p.add(n.scale(.50));
        Vec3[] rim = new Vec3[count];
        for (int i = 0; i < count; i++) {
            double a = Math.TAU * i / count;
            rim[i] = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
        }
        if (reach > 0) {
            var base = p.subtract(n.scale(reach));
            var joint = p.subtract(n.scale(.49));
            var band = p.subtract(n.scale(.37));
            for (int i = 0; i < count; i++) {
                Vec3 r = rim[i], s = rim[(i + 1) % count];
                face(base.add(r.scale(.57)), base.add(s.scale(.57)), joint.add(s.scale(.38)),
                        joint.add(r.scale(.38)), (i & 3) == 0 ? CLARET : ARMOR);
                face(joint.add(r.scale(.38)), joint.add(s.scale(.38)), band.add(s.scale(.38)),
                        band.add(r.scale(.38)), RAIL);
                face(band.add(r.scale(.38)), band.add(s.scale(.38)), back.add(s.scale(root)),
                        back.add(r.scale(root)), FRAME);
            }
            for (int i = 1; i < count - 1; i += 2) {
                face(base.add(rim[0].scale(.57)), base.add(rim[i].scale(.57)),
                        base.add(rim[i + 1].scale(.57)), base.add(rim[i + 2].scale(.57)), DARK);
            }
        }
        for (int i = 0; i < count; i++) {
            Vec3 r = rim[i], s = rim[(i + 1) % count];
            face(back.add(r.scale(root)), back.add(s.scale(root)), face.add(s.scale(lip)),
                    face.add(r.scale(lip)), (i & 1) == 1 ? FRAME : CLARET);
            face(face.add(r.scale(lip)), face.add(s.scale(lip)), face.add(s.scale(aperture)),
                    face.add(r.scale(aperture)), (i & 3) == 0 ? BEACON : DARK);
        }
        // The central disc uses continuous signed UV coordinates across all 7 quads.
        for (int j = 1; j < 15; j += 2) {
            for (int k = 0; k < 4; k++) {
                var d = rim[k == 0 ? 0 : j + k - 1];
                vertex(face.add(d.scale(aperture)), n, material, d.dot(u), d.dot(v));
            }
        }
    }
}
