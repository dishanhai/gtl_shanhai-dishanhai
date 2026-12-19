package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3d;
import org.joml.Vector3d;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/** The bill of materials is hollow. ASC1 preserves the solid R5 hulls and windows. */
final class AsteriaCollision {
    private static final int HEIGHT = 303, DEPTH = 301;
    private static final short[][] ROWS = load();
    private final Vec3 center;
    final AABB bounds;
    final long ticks;
    private final Ring main, inclined;

    AsteriaCollision(AsteriaLayout layout, long ticks) {
        this.ticks = ticks;
        center = Vec3.atCenterOf(layout.center());
        bounds = AABB.ofSize(center, 350, 350, 350);
        var front = layout.front();
        int x = front.getStepX(), z = front.getStepZ();
        var facing = new Matrix3d(z, 0, -x, 0, 1, 0, x, 0, z);
        // Reduce before converting a persisted long to a floating point tick.
        main = new Ring(0, new Matrix3d(facing).rotateY(AsteriaRotation.yaw(ticks % 3600)));
        inclined = new Ring(1, facing.mul(new Matrix3d(AsteriaRotation.oblique(AsteriaRotation.orbit(ticks % 1440)))));
    }

    private static DataInputStream open() throws IOException {
        String path = "/data/gt_shanhai/asteria/collision.bin";
        var original = AsteriaCollision.class.getResourceAsStream(path + ".gz");
        if (original != null) return AsteriaTable.original(original);
        var packed = AsteriaCollision.class.getResourceAsStream(path + ".xz");
        if (packed == null) throw new IOException("Missing ASC1 hulls");
        return AsteriaTable.unpack(packed);
    }

    private static short[][] load() {
        var rows = new short[2 * DEPTH * HEIGHT][];
        try (var input = open()) {
            int magic = input.readInt(), count = input.readInt();
            if (magic != 0x41534331 || count != 85979) throw new IOException("Invalid ASC1 header");
            int previous = -1, size = 0;
            var spans = new short[2 * 257];
            for (int i = 0; i < count; i++) {
                int code = input.readUnsignedShort(), z = code & 511, part = code >> 9;
                int y = input.readShort() + 151;
                short start = input.readShort(), end = input.readShort();
                int row = (part * DEPTH + z) * HEIGHT + y;
                if (part > 1 || z >= DEPTH || y < 0 || y >= HEIGHT || row < previous
                        || start < -128 || end > 128 || start > end) throw new IOException("Invalid ASC1 span");
                if (row != previous) {
                    if (previous >= 0) rows[previous] = java.util.Arrays.copyOf(spans, size);
                    previous = row;
                    size = 0;
                }
                if (size > 0 && start <= spans[size - 1]) throw new IOException("Overlapping ASC1 spans");
                spans[size++] = start;
                spans[size++] = end;
            }
            rows[previous] = java.util.Arrays.copyOf(spans, size);
            if (input.read() != -1) throw new IOException("Trailing ASC1 bytes");
            return rows;
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    List<VoxelShape> append(AABB query, List<VoxelShape> existing) {
        if (!bounds.intersects(query)) return existing;
        var local = query.move(-center.x, -center.y, -center.z);
        double near = local.distanceToSqr(Vec3.ZERO);
        double far = squaredMax(local.minX, local.maxX) + squaredMax(local.minY, local.maxY)
                + squaredMax(local.minZ, local.maxZ);
        // R5 block center radii are 86.58–129.54 and 136.75–172.45. Include rotated box corners.
        if (near < 132 * 132 && far > 84 * 84 && local.minY < 31 && local.maxY > -15)
            existing = main.append(query, local, existing);
        if (near < 175 * 175 && far > 135 * 135)
            existing = inclined.append(query, local, existing);
        return existing;
    }

    private static double squaredMax(double min, double max) {
        return Math.max(min * min, max * max);
    }

    private final class Ring {
        final int part;
        final Matrix3d rotation;
        final double hx, hy, hz;

        Ring(int part, Matrix3d r) {
            this.part = part;
            rotation = r;
            hx = .5 * (Math.abs(r.m00) + Math.abs(r.m10) + Math.abs(r.m20));
            hy = .5 * (Math.abs(r.m01) + Math.abs(r.m11) + Math.abs(r.m21));
            hz = .5 * (Math.abs(r.m02) + Math.abs(r.m12) + Math.abs(r.m22));
        }

        List<VoxelShape> append(AABB query, AABB local, List<VoxelShape> existing) {
            // Project the swept entity box back to the original sparse rows. Only nearby cells are transformed.
            var m = local.getCenter();
            var p = rotation.transformTranspose(m.x, m.y, m.z, new Vector3d());
            double dx = local.getXsize() * .5 + hx, dy = local.getYsize() * .5 + hy, dz = local.getZsize() * .5 + hz;
            double rx = reach(rotation.m00, rotation.m01, rotation.m02, dx, dy, dz);
            double ry = reach(rotation.m10, rotation.m11, rotation.m12, dx, dy, dz);
            double rz = reach(rotation.m20, rotation.m21, rotation.m22, dx, dy, dz);
            int x0 = (int) Math.ceil(p.x - rx), x1 = (int) Math.floor(p.x + rx);
            int y0 = Math.max(-151, (int) Math.ceil(p.y - ry)), y1 = Math.min(151, (int) Math.floor(p.y + ry));
            int z0 = Math.max(-150, (int) Math.ceil(p.z - rz)), z1 = Math.min(150, (int) Math.floor(p.z + rz));
            List<VoxelShape> result = null;
            for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) {
                var row = ROWS[(part * DEPTH + z + 150) * HEIGHT + y + 151];
                if (row == null) continue;
                for (int i = 0; i < row.length && row[i] <= x1; i += 2) {
                    int end = Math.min(x1, row[i + 1]);
                    for (int x = Math.max(x0, row[i]); x <= end; x++) {
                        rotation.transform(x, y, z, p).add(center.x, center.y, center.z);
                        if (!query.intersects(p.x - hx, p.y - hy, p.z - hz, p.x + hx, p.y + hy, p.z + hz)) continue;
                        if (result == null) result = new ArrayList<>(existing);
                        result.add(Shapes.box(p.x - hx, p.y - hy, p.z - hz, p.x + hx, p.y + hy, p.z + hz));
                    }
                }
            }
            return result == null ? existing : result;
        }

        private static double reach(double a, double b, double c, double dx, double dy, double dz) {
            // Match the single-precision rotation of the rendered oblique ring.
            return Math.abs(a * dx) + Math.abs(b * dy) + Math.abs(c * dz) + .0001;
        }
    }

    /** Move against the old snapshot before publishing the next one. Terrain and other machines still clip motion. */
    void pushContacts(Level level) {
        for (Entity entity : level.getEntities((Entity) null, bounds, e -> !e.noPhysics && e.isAlive()
                && !e.isSpectator() && !e.isPassenger() && e.getPistonPushReaction() != PushReaction.IGNORE
                && (!level.isClientSide || e.isControlledByLocalInstance()))) {
            var delta = displacement(entity.getBoundingBox());
            if (delta != Vec3.ZERO) entity.move(MoverType.SHULKER, delta);
        }
    }

    Vec3 displacement(AABB body) {
        var hits = append(body, List.of());
        if (hits.isEmpty()) return Vec3.ZERO;
        Vec3 best = separate(body, hits, .78);
        if (best != Vec3.ZERO) return best;
        // A concave corner can require two short movements. Resolve one face of the
        // first contact, then re-query all neighbours at that position for the other axis.
        double limit = .78;
        var first = hits.getFirst().bounds();
        for (int i = 0; i < 6; i++) {
            double gap = penetration(body, first, i);
            if (gap >= limit) continue;
            Vec3 step = shift(i, gap);
            var moved = body.move(step);
            var rest = append(moved, List.of());
            Vec3 second = rest.isEmpty() ? Vec3.ZERO : separate(moved, rest, limit);
            if (!rest.isEmpty() && second == Vec3.ZERO) continue;
            Vec3 delta = step.add(second);
            if (delta.length() < limit) {
                limit = delta.length();
                best = delta;
            }
        }
        return best;
    }

    private static double penetration(AABB body, AABB box, int face) {
        return switch (face) {
            case 0 -> box.maxY - body.minY;
            case 1 -> body.maxY - box.minY;
            case 2 -> box.maxX - body.minX;
            case 3 -> body.maxX - box.minX;
            case 4 -> box.maxZ - body.minZ;
            default -> body.maxZ - box.minZ;
        };
    }

    private static Vec3 shift(int i, double depth) {
        double d = (depth + 1e-6) * (i % 2 == 0 ? 1 : -1);
        return i < 2 ? new Vec3(0, d, 0) : i < 4 ? new Vec3(d, 0, 0) : new Vec3(0, 0, d);
    }

    private Vec3 separate(AABB body, List<VoxelShape> hits, double limit) {
        double[] depth = new double[6];
        for (var hit : hits) {
            var box = hit.bounds();
            for (int i = 0; i < 6; i++) depth[i] = Math.max(depth[i], penetration(body, box, i));
        }
        // The fastest rim travels 0.76 blocks per tick. Never teleport a trapped entity through a wall.
        Vec3 best = Vec3.ZERO;
        for (int i = 0; i < depth.length; i++) {
            if (depth[i] >= limit) continue;
            Vec3 shift = shift(i, depth[i]);
            if (append(body.move(shift), List.of()).isEmpty()) {
                limit = depth[i];
                best = shift;
            }
        }
        return best;
    }
}
