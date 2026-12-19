package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 固定托底在主机坐标系内。横向轮廓按 1/16 格取样，高度与模型平面保持一致。 */
public final class MillenniumPlatform {
    public static final double CENTER = MillenniumGeometry.CONTROLLER_OFFSET + 1.5;
    public static final double RX = 7.75, RZ = 11.5;
    public static final double LEVEL = -7.75;
    public static final double TOP = LEVEL + .53;
    public static final double BOTTOM = TOP - .163;
    private static final double EPSILON = 1e-7;

    private MillenniumPlatform() {}

    public static boolean visible(MillenniumWork work) {
        return !work.hasRingAssembly() && (work.target() != 5 || work.constructionFront() <= .33f);
    }

    // 东西与南北各共用一份局部形状。安装快照只平移坐标，方向变更或卸载无需维护第二份世界索引。
    private static final class Mesh {
        static final VoxelShape EAST = bake(false);
        static final VoxelShape SOUTH = bake(true);
    }

    static VoxelShape shape(MillenniumWorld.Installation site) {
        if (!visible(site.work())) return Shapes.empty();
        var front = site.front();
        var center = site.center();
        var local = front.getAxis() == Direction.Axis.X ? Mesh.EAST : Mesh.SOUTH;
        return local.move(center.x + CENTER * front.getStepX(), center.y, center.z + CENTER * front.getStepZ());
    }

    private static double[] edges(double radius) {
        int half = (int) Math.ceil((radius + .5) * 16);
        var points = new double[2 * half + 1];
        for (int i = -half; i <= half; ++i) points[i + half] = i / 16.;
        return points;
    }

    private static VoxelShape bake(boolean swap) {
        double[] xs = edges(swap ? RZ : RX), zs = edges(swap ? RX : RZ);
        double[] ys = {LEVEL - .635, LEVEL - .605, LEVEL - .55, LEVEL - .155, LEVEL - .095,
                LEVEL + .105, LEVEL + .215, BOTTOM, TOP, LEVEL + .55, LEVEL + .635};
        var cells = new BitSetDiscreteVoxelShape(xs.length - 1, ys.length - 1, zs.length - 1);
        for (int i = 0; i < xs.length - 1; i++) for (int k = 0; k < zs.length - 1; k++) {
            double x = (swap ? zs[k] : xs[i]) + 1. / 32;
            double z = (swap ? xs[i] : zs[k]) + 1. / 32;
            double r = Math.sqrt(x * x / (RX * RX) + z * z / (RZ * RZ));
            // 内场只有薄板，外圈另有承重梁和最外侧的发光箍。
            if (r <= 1.) cells.fill(i, 7, k);
            if (r < .78 || r > 1.07) continue;
            double radius = Math.hypot(x, z) / r;
            double distance = radius * (r - 1.);
            if (distance >= -.099 * radius - .495 && distance <= 0.)
                for (int j = 1; j < 7; j++) cells.fill(i, j, k);
            if (distance > 0. && distance <= .17)
                for (int j = 3; j < 5; j++) cells.fill(i, j, k);

            // 十二个径向卡扣，梁、铜壳及灯带各自保留上下面，不能把椭圆四角封成方形。
            double step = Math.TAU / 12.;
            double a = Math.rint(Math.atan2(z / RZ, x / RX) / step) * step;
            double dx = RX * Math.cos(a), dz = RZ * Math.sin(a);
            double length = Math.hypot(dx, dz);
            double along = (x * dx + z * dz) / length;
            if (along >= .81 * length && along <= length && Math.abs(x * dz - z * dx) <= .285 * length)
                for (int j = 0; j < ys.length - 1; j++) cells.fill(i, j, k);
            double offset = Math.max(Math.abs(x - dx), Math.abs(z - dz));
            if (offset <= .34) {
                for (int j = 2; j < 9; j++) cells.fill(i, j, k);
            } else if (offset <= .37) {
                for (int j = 4; j < 6; j++) cells.fill(i, j, k);
            }
        }
        return new ArrayVoxelShape(cells, xs, ys, zs) {};
    }

    public static VoxelShape collision(MillenniumWorld.Installation site, AABB query) {
        var deck = site.platform;
        return !deck.isEmpty() && deck.bounds().intersects(query)
                && Shapes.joinIsNotEmpty(deck, Shapes.create(query), BooleanOp.AND) ? deck : Shapes.empty();
    }

    public static boolean touches(MillenniumWorld.Installation site, Entity entity) {
        return entity instanceof Player player && player.isAlive() && !player.noPhysics && !player.isSpectator()
                && !player.isPassenger() && !player.getAbilities().flying && !player.isFallFlying() && player.onGround()
                && MillenniumWorld.installations(player.level()).contains(site) && supports(site, player.getBoundingBox());
    }

    static boolean supports(MillenniumWorld.Installation site, AABB body) {
        var deck = site.platform;
        if (deck.isEmpty()) return false;
        var bounds = deck.bounds();
        if (!bounds.intersects(body.expandTowards(0, -.001, 0)) || body.minY < bounds.minY) return false;
        // 从最高卡扣上方试落。若脚印跨过高低两面，只承认实际先命中的上表面。
        double lift = bounds.maxY + .001 - body.minY;
        return Math.abs(deck.collide(Direction.Axis.Y, body.move(0, lift, 0), -lift - .001) + lift) <= EPSILON;
    }
}
