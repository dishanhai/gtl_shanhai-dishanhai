package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleFunction;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumLatitude.*;

/** 读取渲染使用的凸板和旋转时刻，在移动查询附近求实体体素。 */
public final class MillenniumCollision {
    // 外壳最快处每刻移动 0.63 格，赤道环不超过 0.51 格，光笼杆小于 0.4 格。
    private static final double MAX_SWEEP = .65;
    private static final Vector3d[] AXES = {new Vector3d(1, 0, 0), new Vector3d(0, 1, 0), new Vector3d(0, 0, 1)};
    private static final Shell STATION = new Shell((elapsed, offset) -> new Quaternionf(),
            MillenniumRing.STATION.stream().map(Hull::new).toList(), 124, MillenniumRing.RADIUS + .1, MillenniumRing.HALF_HEIGHT);
    private static final Shell ROTOR = new Shell(MillenniumRing::orientation,
            MillenniumRing.ROTOR.stream().map(Hull::new).toList(), 130, MillenniumRing.RADIUS, MillenniumRing.HALF_HEIGHT);
    private static final List<Shell> SHELLS = shells();
    private static final ThreadLocal<Push> PUSHING = new ThreadLocal<>();

    private static List<Shell> shells() {
        var result = new ArrayList<Shell>();
        for (var layer : MillenniumGeometry.LAYERS) {
            double inner = layer.panels().stream().mapToDouble(p -> p.center().length() - p.thickness()).min().orElseThrow();
            double outer = layer.panels().stream().flatMap(p -> p.corners().stream()).mapToDouble(v -> v.length()).max().orElseThrow();
            result.add(new Shell(layer::orientation, layer.panels().stream().map(Hull::new).toList(), inner, outer));
        }
        var rods = MillenniumGeometry.CAGE.stream().map(Hull::new).toList();
        double inside = rods.stream().mapToDouble(h -> h.center.length()).min().orElseThrow();
        result.add(new Shell(MillenniumGeometry::cageOrientation, rods, inside - MillenniumGeometry.STRUT_RADIUS,
                MillenniumGeometry.CAGE_RADIUS + MillenniumGeometry.STRUT_RADIUS));
        result.add(STATION);
        result.add(ROTOR);
        result.add(Shell.latitude(0));
        result.add(Shell.latitude(SEGMENTS));
        result.add(Shell.belt(0));
        result.add(Shell.belt(1));
        return List.copyOf(result);
    }

    private static boolean present(int index, MillenniumWork work) {
        // Outermost first, permanent cage, original ring assembly, then inclined belts.
        return index < 4 ? index < work.shellCount() : index == 4 ||
                (index < 9 ? work.hasRingAssembly() : work.hasInclinedBelts());
    }

    private MillenniumCollision() {}

    /** 船的移动包只下探 1e-6 格。按 Boat.floatBoat 的实际重力试落，只有原地被托住才算承重。 */
    public static boolean supportsBoat(List<MillenniumWorld.Installation> sites, long gameTime, AABB body) {
        double drop = -.04F;
        boolean supported = false;
        for (var site : sites) {
            if (gameTime < site.startTick() || !site.bounds().intersects(body)) continue;
            if (!MillenniumPlatform.collision(site, body).isEmpty()) return false;
            if (MillenniumPlatform.supports(site, body)) supported = true;
            var surface = shape(site, gameTime, body.expandTowards(0, drop, 0), null, false);
            if (surface.isEmpty()) continue;
            // 保留船体原有足迹，侧擦、头顶接触、已经穿入和仍可下落都不能提供支撑。
            if (Shapes.joinIsNotEmpty(surface, Shapes.create(body), BooleanOp.AND)) return false;
            if (Math.abs(surface.collide(Direction.Axis.Y, body, drop)) <= 1e-7) supported = true;
        }
        return supported;
    }

    public static VoxelShape shape(MillenniumWorld.Installation site, long gameTime, AABB query) {
        return shape(site, gameTime, query, null);
    }

    public static VoxelShape shape(MillenniumWorld.Installation site, long gameTime, AABB query, @Nullable Entity entity) {
        // Boat's gravity probe and the vehicle packet must agree on the same stepped support.
        return shape(site, gameTime, query, entity, !(entity instanceof Boat));
    }

    private static VoxelShape shape(MillenniumWorld.Installation site, long gameTime, AABB query,
                                    @Nullable Entity entity, boolean precise) {
        if (!site.bounds().intersects(query)) return Shapes.empty();
        Vec3 center = site.center();
        AABB local = query.intersect(site.bounds()).move(-center.x, -center.y, -center.z);
        double near2 = local.distanceToSqr(Vec3.ZERO);
        double far2 = farSquared(local);
        Push push = entity == null ? null : PUSHING.get();
        if (push != null && (push.entity != entity || push.site != site)) push = null;
        Grid grid = null;
        if (near2 < square(MillenniumGeometry.CORE_RADIUS) && (push == null || !push.motion.core)) {
            if (far2 <= square(MillenniumGeometry.CORE_RADIUS)) return Shapes.create(query);
            grid = new Grid(local);
            grid.core();
        }
        // Keep vanilla's voxel representation for occupancy, the core and broad area queries.
        // For movement against solid pieces retain only the convex candidates already accepted below.
        boolean retain = precise && grid == null && local.getSize() <= 16;
        List<Surface> surfaces = null;
        Vec3 mid = local.getCenter();
        double halfDiagonal = halfDiagonal(local);
        for (int i = 0; i < SHELLS.size(); i++) {
            if (!present(i, site.work())) continue;
            Shell shell = SHELLS.get(i);
            if (!shell.intersects(local, near2, far2)) continue;
            var rotation = shell.rotation(site, gameTime, false);
            var point = rotation.transformTranspose(mid.x, mid.y, mid.z, new Vector3d());
            for (Hull hull : shell.candidates(point, halfDiagonal)) {
                if (point.distanceSquared(hull.center) > square(halfDiagonal + hull.radius)) continue;
                if (push != null && push.motion.contacts.contains(hull)) continue;
                // 用真实查询框先排除分离件，避免格点外扩让已脱离的实体再次被判入侵。
                if (!new Sweep(local, rotation, rotation).overlap(hull)) continue;
                if (grid == null) grid = new Grid(local);
                grid.panel(hull, rotation);
                if (retain) {
                    if (surfaces == null) surfaces = new ArrayList<>(2);
                    surfaces.add(new Surface(hull, rotation));
                }
            }
        }
        if (grid == null || grid.cells.isEmpty()) return Shapes.empty();
        return surfaces == null ? grid.shape(center) : new ContactShape(grid, center, surfaces);
    }

    private static double square(double value) { return value * value; }

    private static double halfDiagonal(AABB box) {
        return .5 * Math.sqrt(square(box.getXsize()) + square(box.getYsize()) + square(box.getZsize()));
    }

    private static double farSquared(AABB box) {
        return Math.max(square(box.minX), square(box.maxX)) + Math.max(square(box.minY), square(box.maxY))
                + Math.max(square(box.minZ), square(box.maxZ));
    }

    private record Push(MillenniumWorld.Installation site, Entity entity, Motion motion) {}

    static void push(MillenniumWorld.Installation site, long gameTime, Entity entity) {
        var motion = sweep(site, gameTime, entity.getBoundingBox());
        if (motion == null) return;
        Vec3 delta = motion.offset;
        Push previous = PUSHING.get();
        PUSHING.set(new Push(site, entity, motion));
        try {
            // 已侵入的体素也会拦截离开它的运动。仅本次推出跳过接触件，保留其它板、实体和地形。
            boolean supported = entity.onGround();
            entity.move(MoverType.SHULKER, delta);
            if (supported && delta.y >= 0) entity.setOnGround(true);
        } finally {
            if (previous == null) PUSHING.remove();
            else PUSHING.set(previous);
        }
    }

    static final class Motion {
        private final List<Hull> contacts = new ArrayList<>(2);
        private boolean core;
        private Vector3d firstNormal;
        private Vec3 offset = Vec3.ZERO;

        Vec3 offset() { return offset; }

        // 停机时星核内部中空。启机后沿球心到包围盒最近点的法线推出，直到整个包围盒脱离球面。
        private static Motion fromCore(AABB box, double distance) {
            var motion = new Motion();
            motion.core = true;
            if (distance > 0) {
                motion.firstNormal = new Vector3d(Mth.clamp(0, box.minX, box.maxX), Mth.clamp(0, box.minY, box.maxY),
                        Mth.clamp(0, box.minZ, box.maxZ)).div(distance);
            } else {
                // 包围盒包含球心时，选择距离最近的面。严格居中时固定向 +X，避免数值噪声改向。
                double x = Math.max(box.minX, -box.maxX);
                double y = Math.max(box.minY, -box.maxY);
                double z = Math.max(box.minZ, -box.maxZ);
                if (box.getCenter().lengthSqr() < 1e-12) motion.firstNormal = AXES[0];
                else if (x >= y && x >= z) motion.firstNormal = new Vector3d(x == box.minX ? 1 : -1, 0, 0);
                else if (y >= z) motion.firstNormal = new Vector3d(0, y == box.minY ? 1 : -1, 0);
                else motion.firstNormal = new Vector3d(0, 0, z == box.minZ ? 1 : -1);
            }
            motion.correct(motion.firstNormal, Math.min(MAX_SWEEP, MillenniumGeometry.CORE_RADIUS - distance + .001));
            return motion;
        }

        private void add(Hull hull, Plane hit) {
            contacts.add(hull);
            correct(hit.normal, hit.limit - hit.normal.dot(offset.x, offset.y, offset.z));
            if (firstNormal == null) firstNormal = hit.normal;
        }

        // 窄缝的另一侧限制推出方向。保留已解出的第一接触面间距，沿其切面滑出。
        private void correct(Vector3d normal, double left) {
            if (left <= 0) return;
            if (firstNormal != null) {
                double dot = firstNormal.dot(normal);
                if (dot < 0) {
                    if (dot <= -.99999) return;
                    normal = new Vector3d(normal).fma(-dot, firstNormal);
                    left /= 1 - dot * dot;
                }
            }
            offset = offset.add(left * normal.x, left * normal.y, left * normal.z);
        }
    }

    /** 只补偿接触法线方向的位移，不把实体绑定到旋转层。 */
    static @Nullable Motion sweep(MillenniumWorld.Installation site, long gameTime, AABB box) {
        if (gameTime < site.startTick() || !site.bounds().intersects(box)) return null;
        Vec3 center = site.center();
        var local = box.move(-center.x, -center.y, -center.z);
        double near2 = local.distanceToSqr(Vec3.ZERO), far2 = farSquared(local);
        Vec3 mid = local.getCenter();
        double maxMove = site.work().hasInclinedBelts() && far2 > square(155) ? 1.2 : MAX_SWEEP;
        double extent = halfDiagonal(local) + maxMove;
        Motion motion = near2 < square(MillenniumGeometry.CORE_RADIUS) ? Motion.fromCore(local, Math.sqrt(near2)) : null;
        for (int i = 0; i < SHELLS.size(); i++) {
            if (!present(i, site.work())) continue;
            Shell shell = SHELLS.get(i);
            if (!shell.intersects(local, near2, far2)) continue;
            var current = shell.rotation(site, gameTime, false);
            var previous = shell.elevation == 0 ? shell.rotation(site, gameTime, true) : current;
            var point = current.transformTranspose(mid.x, mid.y, mid.z, new Vector3d());
            var candidates = shell.candidates(point, extent);
            for (Hull hull : candidates) {
                if (point.distanceSquared(hull.center) > square(extent + hull.radius)) continue;
                var hit = new Sweep(local, previous, current).contact(hull, shell.elevation != 0 || i >= 9);
                if (hit == null) continue;
                if (motion == null) motion = new Motion();
                motion.add(hull, hit);
            }
            if (motion == null) continue;
            for (Hull hull : candidates) {
                if (point.distanceSquared(hull.center) > square(extent + hull.radius) || motion.contacts.contains(hull)) continue;
                var limit = new Sweep(local.move(motion.offset), current, current).contact(hull, shell.elevation != 0 || i >= 9);
                if (limit != null) motion.correct(limit.normal, limit.limit);
            }
            if (shell == ROTOR && motion.offset.horizontalDistanceSqr() > 0) {
                // A closing plate can leave less than one body width at the receiving shoe.
                // Exit over the nearer deck instead of pushing the passenger through the fixed support.
                var fixed = STATION.rotation(site, gameTime, false);
                for (var stop : STATION.hulls) {
                    if (motion.contacts.contains(stop)) continue;
                    if (new Sweep(local.move(motion.offset), fixed, fixed).contact(stop, false) == null) continue;
                    double half = 0;
                    for (var hit : motion.contacts) half = Math.max(half, hit.thickness * .5);
                    motion.offset = new Vec3(0, mid.y < 0 ? -half - local.maxY - .001 : half - local.minY + .001, 0);
                    break;
                }
            }
        }
        if (motion != null && motion.offset.lengthSqr() > square(maxMove))
            motion.offset = motion.offset.normalize().scale(maxMove);
        return motion;
    }

    @FunctionalInterface
    private interface Pose {
        Quaternionf at(double elapsed, double offset);
    }

    private record Shell(Pose pose, List<Hull> hulls, double inner, double outer, double halfHeight, double elevation) {
        Shell(Pose pose, List<Hull> hulls, double inner, double outer, double halfHeight) {
            this(pose, hulls, inner, outer, halfHeight, 0);
        }

        Shell(DoubleFunction<Quaternionf> orientation, List<Hull> hulls, double inner, double outer) {
            this((elapsed, offset) -> orientation.apply(elapsed + offset), hulls, inner, outer, outer);
        }

        static Shell belt(int index) {
            double r = MillenniumOrbit.radius(index);
            return new Shell(elapsed -> MillenniumOrbit.orientation(index, elapsed),
                    MillenniumOrbit.belt(index).stream().map(Hull::new).toList(),
                    (r - MillenniumOrbit.HALF_WIDTH) * Math.cos(Math.PI / MillenniumOrbit.SEGMENTS) - .001,
                    Math.hypot(r + MillenniumOrbit.HALF_WIDTH, MillenniumOrbit.HALF_HEIGHT) + .001);
        }

        static Shell latitude(int start) {
            var ring = SECTIONS.subList(start, start + SEGMENTS);
            var hulls = new ArrayList<Hull>(2 * SEGMENTS);
            for (var segment : ring) hulls.add(new Hull(segment));
            // 重复引用让跨零度的候选区间仍是一次连续切片。窄相检测只看一圈以内。
            for (int i = 0; i < SEGMENTS; i++) hulls.add(hulls.get(i));
            double minRadius = (RADIUS - HALF_WIDTH) * Math.cos(Math.PI / SEGMENTS);
            return new Shell((elapsed, offset) -> new Quaternionf(), List.copyOf(hulls),
                    Math.hypot(minRadius, HEIGHT - HALF_HEIGHT) - .0001,
                    Math.hypot(RADIUS + HALF_WIDTH, HEIGHT + HALF_HEIGHT) + .0001,
                    HALF_HEIGHT, ring.getFirst().top().getFirst().y() - HALF_HEIGHT);
        }

        boolean intersects(AABB box, double near2, double far2) {
            return box.minY < elevation + halfHeight && box.maxY > elevation - halfHeight
                    && far2 >= square(inner) && near2 <= square(outer);
        }

        List<Hull> candidates(Vector3d point, double reach) {
            if (elevation == 0) return hulls;
            // 从轴心向查询包围球作切线，只检查投影夹角内的纬环段。
            double radius = Math.sqrt(square(point.x) + square(point.z));
            if (radius <= reach) return hulls.subList(0, SEGMENTS);
            double step = Math.TAU / SEGMENTS;
            double angle = Math.atan2(-point.z, point.x);
            double spread = Math.asin(reach / radius) + 1e-6;
            int low = Mth.floor((angle - spread) / step);
            int high = Mth.ceil((angle + spread) / step);
            int first = Math.floorMod(low, SEGMENTS);
            return hulls.subList(first, first + high - low);
        }

        Matrix3d rotation(MillenniumWorld.Installation site, long gameTime, boolean previous) {
            // 客户端可能先收到成型包，再校准世界时间。此间与画面一样保持初始相位。
            long elapsed = Math.max(0L, gameTime - site.startTick());
            var rotation = new Quaternionf().rotationY((float) Math.toRadians(site.heading()))
                    .mul(pose.at(elapsed, previous && elapsed > 0 ? -1 : 0));
            // Preserve a horizontal plane's height even at exact voxel boundaries.
            return new Matrix3d().rotation(new Quaterniond(rotation).normalize());
        }
    }

    /** 板内满足 normal · p <= limit。旋转与平移前先算好板面、背面和侧壁。 */
    private record Plane(Vector3d normal, double limit) {}

    private static double minimum(AABB box, Vector3d n) {
        return n.x * (n.x >= 0 ? box.minX : box.maxX) + n.y * (n.y >= 0 ? box.minY : box.maxY)
                + n.z * (n.z >= 0 ? box.minZ : box.maxZ);
    }

    private static final class Hull {
        final Vector3d center;
        final double radius, thickness;
        final Plane[] planes;
        final Vector3d[] front, edges;
        final @Nullable Vector3d bevelCenter;

        Hull(MillenniumGeometry.Panel panel) {
            this(new Vector3d(panel.center()).fma(-.5 * panel.thickness(), new Vector3d(panel.normal())),
                    new Vector3d(panel.normal()).normalize(), panel.thickness(),
                    panel.corners().stream().map(Vector3d::new).toArray(Vector3d[]::new), true);
        }

        Hull(MillenniumRing.Piece piece) {
            this(new Vector3d(piece.center()), new Vector3d(0, 1, 0), piece.height(),
                    piece.top().stream().map(Vector3d::new).toArray(Vector3d[]::new), false);
        }

        Hull(MillenniumLatitude.Segment segment) {
            this(new Vector3d(segment.top().get(0)).lerp(new Vector3d(segment.top().get(2)), .5).sub(0, HALF_HEIGHT, 0),
                    new Vector3d(0, 1, 0), 2 * HALF_HEIGHT,
                    segment.top().stream().map(Vector3d::new).toArray(Vector3d[]::new), false);
        }

        Hull(MillenniumGeometry.Strut rod) {
            this(new Vector3d(rod.from()).add(rod.to()).mul(.5), new Vector3d(rod.to()).sub(rod.from()).normalize(),
                    rod.from().distance(rod.to()), new Vector3d[]{new Vector3d(rod.to()).add(rod.u()),
                            new Vector3d(rod.to()).add(rod.v()), new Vector3d(rod.to()).sub(rod.u()),
                            new Vector3d(rod.to()).sub(rod.v())}, false);
        }

        private Hull(Vector3d center, Vector3d normal, double thickness, Vector3d[] front, boolean beveled) {
            this.center = center;
            this.front = front;
            this.thickness = thickness;
            int count = front.length;
            int bevels = beveled ? count : 0;
            edges = new Vector3d[count + 1 + bevels];
            planes = new Plane[count + 2 + bevels];
            bevelCenter = beveled ? new Vector3d(center).fma(.5 * thickness, normal) : null;
            double depth = normal.dot(front[0]);
            planes[0] = new Plane(normal, depth);
            planes[1] = new Plane(new Vector3d(normal).negate(), thickness - depth);
            edges[count] = normal;
            double max = 0;
            for (int i = 0; i < count; ++i) {
                edges[i] = new Vector3d(front[(i + 1) % count]).sub(front[i]).normalize();
                var side = edges[i].cross(normal, new Vector3d()).normalize();
                planes[i + 2] = new Plane(side, side.dot(front[i]));
                if (bevelCenter != null) {
                    // 外缘下沉、平顶内缩。两圈边互相平行，每角只新增一条斜棱和一个倒角平面。
                    var rim = new Vector3d(front[i]).fma(-MillenniumGeometry.BEVEL_DEPTH, normal);
                    var slope = new Vector3d(front[i]).lerp(bevelCenter, MillenniumGeometry.BEVEL_INSET).sub(rim).normalize();
                    edges[count + 1 + i] = slope;
                    var bevel = edges[i].cross(slope, new Vector3d()).normalize();
                    planes[count + 2 + i] = new Plane(bevel, bevel.dot(rim));
                }
                var back = new Vector3d(front[i]).fma(-thickness, normal);
                max = Math.max(max, Math.max(center.distanceSquared(front[i]), center.distanceSquared(back)));
            }
            radius = Math.sqrt(max);
        }

        double support(Vector3d axis) {
            // 背面、外缘和平顶都由同一圈顶点平移或向中心等比内缩，最远点的角标不变。
            double limit = Double.NEGATIVE_INFINITY;
            for (var vertex : front) limit = Math.max(limit, axis.dot(vertex));
            double axial = axis.dot(planes[0].normal);
            if (axial <= 0) return limit - thickness * axial;
            if (bevelCenter == null) return limit;
            double top = limit + MillenniumGeometry.BEVEL_INSET * (axis.dot(bevelCenter) - limit);
            return Math.max(top, limit - MillenniumGeometry.BEVEL_DEPTH * axial);
        }
    }

    /** 每刻转角小于 0.76°。对分离轴间距作一刻的线性裁剪，取最后进入的面，避免薄杆把实体推向背面。 */
    private static final class Sweep {
        final AABB box;
        final Matrix3d before, now;
        final Vector3d normal = new Vector3d(), a = new Vector3d(), b = new Vector3d(), local = new Vector3d();
        double enter = -1, exit = 1, distance = Double.POSITIVE_INFINITY;
        private Direction.Axis travelAxis;
        private double travel;
        private double closest = Double.NEGATIVE_INFINITY, escape;

        Sweep(AABB box, Matrix3d before, Matrix3d now) {
            this.box = box;
            this.before = before;
            this.now = now;
        }

        // A translating AABB and a fixed convex prism have a linear separation on every SAT axis.
        // Reuse the exact same face / edge axes as the rotating-piece solver.
        double allowed(Hull hull, Direction.Axis axis, double delta) {
            travelAxis = axis;
            travel = delta;
            if (!overlap(hull)) return delta;
            // If the rotor already entered the body, allow sliding and escape but no further penetration.
            if (enter < 0) return escape < -1e-7 ? 0 : delta;
            return delta * enter;
        }

        @Nullable Plane contact(Hull hull, boolean latitude) {
            if (!overlap(hull) || distance <= 0) return null;
            if (latitude) {
                // 启机时实体可能跨过两片的接缝。共用的端面仅用于分离检测，不可沿端面把实体推向相邻段。
                distance = Double.POSITIVE_INFINITY;
                for (int i = 0; i < hull.planes.length; i++) {
                    if (i == 2 || i == 4) continue;
                    var plane = hull.planes[i];
                    now.transform(plane.normal, b);
                    double depth = plane.limit - minimum(box, b);
                    if (depth < distance) {
                        normal.set(b);
                        distance = depth;
                    }
                }
            }
            return new Plane(normal, distance + .001);
        }

        private boolean overlap(Hull hull) {
            for (Plane plane : hull.planes) {
                before.transform(plane.normal, a);
                now.transform(plane.normal, b);
                if (!clip(minimum(box, a) - plane.limit, minimum(box, b) - plane.limit)) return false;
            }
            // 还要排除实体轴和棱边叉积上的分离，否则板角或杆旁经过的实体会被误推。
            for (var axis : AXES) {
                a.set(axis);
                b.set(axis);
                if (!project(hull)) return false;
                for (var edge : hull.edges) {
                    before.transform(edge, a).cross(axis);
                    now.transform(edge, b).cross(axis);
                    if (a.lengthSquared() < 1e-10 || b.lengthSquared() < 1e-10) continue;
                    a.normalize();
                    b.normalize();
                    if (!project(hull)) return false;
                }
            }
            return true;
        }

        private boolean project(Hull hull) {
            for (int i = 0; i < 2; ++i) {
                double next = minimum(box, b) - hull.support(now.transformTranspose(b, local));
                double old = before == now ? next : minimum(box, a) - hull.support(before.transformTranspose(a, local));
                if (!clip(old, next)) return false;
                a.negate();
                b.negate();
            }
            return true;
        }

        private boolean clip(double old, double next) {
            if (travelAxis != null) {
                // Match vanilla contact tolerance at large coordinates and on tangential slides.
                if (Math.abs(old) < 1e-7) old = 0;
                next = old + travel * travelAxis.choose(b.x, b.y, b.z);
                if (old > closest) {
                    closest = old;
                    escape = next - old;
                }
                if (Math.abs(next) < 1e-7) next = 0;
            }
            if (old >= 0 && next >= 0) return false;
            if (next >= 0) exit = Math.min(exit, old / (old - next));
            double time = old < 0 ? -1 : old / (old - next);
            if (time > enter || time == enter && -next < distance) {
                enter = time;
                normal.set(b);
                distance = -next;
            }
            return enter < exit;
        }
    }

    private record Surface(Hull hull, Matrix3d pose) {}

    /** Native shape operations still see a voxel shape. Axis movement stops at the actual mesh. */
    private static final class ContactShape extends ArrayVoxelShape {
        private final Vec3 center;
        private final List<Surface> surfaces;

        ContactShape(Grid grid, Vec3 center, List<Surface> surfaces) {
            super(grid.cells, grid.x.coordinates(center.x), grid.y.coordinates(center.y), grid.z.coordinates(center.z));
            this.center = center;
            this.surfaces = surfaces;
        }

        @Override
        public double collide(Direction.Axis axis, AABB box, double delta) {
            var local = box.move(-center.x, -center.y, -center.z);
            for (Surface surface : surfaces) {
                if (Math.abs(delta) < 1e-7) return 0;
                delta = new Sweep(local, surface.pose, surface.pose).allowed(surface.hull, axis, delta);
            }
            return delta;
        }
    }

    private record Axis(int low, int high, double step) {
        Axis(double from, double to, double step) { this(Mth.floor(from / step), Mth.ceil(to / step), step); }
        int first(double min) { return Math.max(low, Mth.floor(min / step)); }
        int end(double max) { return Math.min(high, Mth.ceil(max / step)); }
        double middle(int cell) { return (cell + .5) * step; }
        double[] coordinates(double origin) {
            double[] result = new double[high - low + 1];
            for (int i = low; i <= high; i++) result[i - low] = origin + i * step;
            return result;
        }
    }

    /** 格点对齐到星核，查询位置改变时表面不会跟随实体滑动。每座装置只向移动求解器提交一个形状。 */
    private static final class Grid {
        final Axis x, y, z;
        final BitSetDiscreteVoxelShape cells;

        Grid(AABB box) {
            // 近身移动用 1/16 格，细杆和小探针用 1/32 格。大范围探测限制位图与裁剪量。
            double step = box.getSize() < .5 || farSquared(box) < square(32) ? .03125 : .0625;
            while ((box.getXsize() / step + 2) * (box.getYsize() / step + 2) * (box.getZsize() / step + 2)
                    > 8 * 1024 * 1024) step *= 2;
            x = new Axis(box.minX, box.maxX, step);
            y = new Axis(box.minY, box.maxY, step);
            z = new Axis(box.minZ, box.maxZ, step);
            cells = new BitSetDiscreteVoxelShape(x.high - x.low, y.high - y.low, z.high - z.low);
        }

        void core() {
            double r = MillenniumGeometry.CORE_RADIUS;
            for (int i = x.first(-r), endX = x.end(r); i < endX; i++) {
                double dx = Math.max(0, Math.abs(x.middle(i)) - .5 * x.step);
                for (int j = y.first(-r), endY = y.end(r); j < endY; j++) {
                    double dy = Math.max(0, Math.abs(y.middle(j)) - .5 * y.step);
                    double dz2 = r * r - dx * dx - dy * dy;
                    if (dz2 <= 0) continue;
                    double dz = Math.sqrt(dz2);
                    column(i, j, -dz, dz);
                }
            }
        }

        void panel(Hull hull, Matrix3d rotation) {
            var center = rotation.transform(hull.center, new Vector3d());
            double r = hull.radius;
            int fromX = x.first(center.x - r), endX = x.end(center.x + r);
            int fromY = y.first(center.y - r), endY = y.end(center.y + r);
            double fromZ = Math.max(center.z - r, z.low * z.step), endZ = Math.min(center.z + r, z.high * z.step);
            if (fromX >= endX || fromY >= endY || fromZ >= endZ) return;
            Plane[] planes = new Plane[hull.planes.length];
            for (int k = 0; k < planes.length; k++) {
                var plane = hull.planes[k];
                var n = rotation.transform(plane.normal, new Vector3d());
                // 每列有宽度，按 XY 截面对法线的投影放宽约束，避免斜板漏碰撞。
                planes[k] = new Plane(n, plane.limit + .5 * x.step * (Math.abs(n.x) + Math.abs(n.y)));
            }
            for (int i = fromX; i < endX; i++) {
                for (int j = fromY; j < endY; j++) {
                    double lo = fromZ, hi = endZ;
                    for (Plane p : planes) {
                        var n = p.normal;
                        double limit = p.limit - n.x * x.middle(i) - n.y * y.middle(j);
                        if (n.z > 0) hi = Math.min(hi, limit / n.z);
                        else if (n.z < 0) lo = Math.max(lo, limit / n.z);
                        // Touching the cell boundary alone does not occupy the layer above a flat surface.
                        else if (limit <= 1e-10) hi = lo;
                        if (hi <= lo) break;
                    }
                    if (lo < hi) column(i, j, lo, hi);
                }
            }
        }

        void column(int i, int j, double from, double to) {
            for (int k = z.first(from), endZ = z.end(to); k < endZ; k++) cells.fill(i - x.low, j - y.low, k - z.low);
        }

        VoxelShape shape(Vec3 center) {
            return new ArrayVoxelShape(cells, x.coordinates(center.x), y.coordinates(center.y), z.coordinates(center.z)) {};
        }
    }
}
