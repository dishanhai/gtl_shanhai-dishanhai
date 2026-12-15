package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MillenniumCollisionTest {
    private static final long EPOCH = 90_000_000L;
    private static final BlockPos CONTROLLER = new BlockPos(-3_250_120, 165, 17_396_029);

    @Test
    void earlyActivationPacketHoldsTheInitialPlateAndCageWithoutPushing() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        // 外壳第一块板的边缘。倒转五刻会让此点落入板缝。
        var offset = new Vector3f(28.81038f, -74.08248f, 88.20865f);
        var plate = site.center().add(new Vec3(offset));
        var edge = MillenniumGeometry.CAGE.getFirst();
        var strut = site.center().add(new Vec3(new Vector3f(edge.from()).lerp(edge.to(), .5f)));
        for (var point : List.of(plate, strut)) {
            assertTrue(blocked(site, point, 0));
            assertTrue(blocked(site, point, -5));
            assertNull(MillenniumCollision.sweep(site, EPOCH - 5, cube(point)));
        }
        float turn = (float) (Math.TAU * 5 / MillenniumGeometry.LAYERS.getFirst().period());
        var seam = site.center().add(new Vec3(offset.rotateZ(turn)));
        assertFalse(blocked(site, seam, -5));
        assertFalse(blocked(site, seam, 0));
        assertTrue(blocked(site, seam, 5));
    }

    @Test
    void onlyClientPredictionUsesTheRenderersFreezeClock() throws IOException {
        // 反射解析注解默认值会初始化 Forge 总线，普通单测没有 ModLauncher 环境。
        var client = readClass(MillenniumWorld.ClientPrediction.class);
        var subscriber = client.visibleAnnotations.stream()
                .filter(a -> a.desc.equals("Lnet/minecraftforge/fml/common/Mod$EventBusSubscriber;"))
                .findFirst().orElseThrow();
        int index = subscriber.values.indexOf("value");
        assertTrue(index >= 0);
        var sides = (List<?>) subscriber.values.get(index + 1);
        assertEquals(1, sides.size());
        assertArrayEquals(new String[]{"Lnet/minecraftforge/api/distmarker/Dist;", "CLIENT"}, (String[]) sides.getFirst());
        assertTrue(checksClientClock(client));
        assertFalse(checksClientClock(readClass(MillenniumWorld.class)));
    }

    private static ClassNode readClass(Class<?> subscriber) throws IOException {
        var node = new ClassNode();
        try (var input = subscriber.getResourceAsStream("/" + subscriber.getName().replace('.', '/') + ".class")) {
            assertNotNull(input);
            new ClassReader(input).accept(node, ClassReader.SKIP_DEBUG);
        }
        return node;
    }

    private static boolean checksClientClock(ClassNode node) {
        var handler = node.methods.stream().filter(method -> method.name.equals("moveContacts")).findFirst().orElseThrow();
        for (var instruction : handler.instructions) {
            if (instruction instanceof MethodInsnNode call && call.owner.endsWith("/ShanhaiClientClock")
                    && call.name.equals("frozen")) return true;
        }
        return false;
    }

    @Test
    void eachShellMovesFromItsRestingPlaceIntoItsOwnOpening() {
        for (var front : List.of(Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH)) {
            var site = new MillenniumWorld.Installation(CONTROLLER, front, EPOCH);
            for (var layer : MillenniumGeometry.LAYERS) {
                var pole = layer.panels().stream().min(Comparator.comparingDouble(p -> p.normal().y())).orElseThrow();
                var inside = pole.center().fma(-.5f * pole.thickness(), pole.normal());
                int half = Math.abs(layer.period()) / 2;
                Vec3 rest = world(site, layer, inside, 0);
                Vec3 turned = world(site, layer, inside, half);
                assertTrue(blocked(site, rest, 0));
                assertFalse(blocked(site, turned, 0));
                assertFalse(blocked(site, rest, half));
                assertTrue(blocked(site, turned, half));
                assertTrue(blocked(site, rest, half * 2));
            }
        }
    }

    @Test
    void hexagonsAndPentagonsHaveSolidFacesButOpenSeams() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.NORTH, EPOCH);
        for (var layer : MillenniumGeometry.LAYERS) {
            int time = 173;
            for (var panel : layer.panels()) {
                Vec3 mid = world(site, layer, panel.center().fma(-.5f * panel.thickness(), panel.normal()), time);
                assertTrue(blocked(site, mid, time));
            }
            var a = layer.panels().getFirst();
            var b = layer.panels().stream().filter(p -> p != a)
                    .max(Comparator.comparingDouble(p -> a.normal().dot(p.normal()))).orElseThrow();
            var edge = new Vector3f(a.normal()).add(b.normal());
            edge.mul((a.center().length() - .5f * a.thickness()) / edge.dot(a.normal()));
            assertFalse(blocked(site, world(site, layer, edge, time), time));
        }
    }

    @Test
    void bevelLeavesTheCutCornerClearButStillBlocksBelowItsSlope() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.NORTH, EPOCH);
        for (var layer : MillenniumGeometry.LAYERS) {
            for (var panel : layer.panels()) {
                var corner = panel.corners().getFirst();
                var edge = new Vector3f(corner).lerp(panel.corners().get(1), .5f);
                for (var point : List.of(corner, edge)) {
                    // 外缘至平顶的 1/4 处，斜面深度恰为倒角深度的 3/4。
                    var p = new Vector3f(point).lerp(panel.center(), .25f * MillenniumGeometry.BEVEL_INSET);
                    var clear = new Vector3f(p).fma(-.25f * MillenniumGeometry.BEVEL_DEPTH, panel.normal());
                    var solid = new Vector3f(p).fma(-MillenniumGeometry.BEVEL_DEPTH, panel.normal());
                    for (int tick : new int[]{0, 173}) {
                        var air = world(site, layer, clear, tick);
                        assertFalse(blocked(site, air, tick));
                        assertNull(MillenniumCollision.sweep(site, EPOCH + tick, cube(air)));
                        assertTrue(blocked(site, world(site, layer, solid, tick), tick));
                    }
                }
            }
        }
    }

    @Test
    void nativeMovementStopsOnEitherSideOfThePlate() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        var layer = MillenniumGeometry.LAYERS.getFirst();
        var panel = layer.panels().stream().min(Comparator.comparingDouble(p -> p.normal().y())).orElseThrow();
        var outside = world(site, layer, panel.center(), 0);
        var inside = world(site, layer, panel.center().fma(-panel.thickness(), panel.normal()), 0);
        var up = cube(outside.add(0, -2, 0));
        var down = cube(inside.add(0, 2, 0));
        var front = MillenniumCollision.shape(site, EPOCH, up.expandTowards(0, 3, 0));
        var back = MillenniumCollision.shape(site, EPOCH, down.expandTowards(0, -3, 0));
        assertEquals(1.975, front.collide(Direction.Axis.Y, up, 3), .25);
        assertEquals(-1.975, back.collide(Direction.Axis.Y, down, -3), .25);
    }

    @Test
    void playerStopsAtTheTrueFacetAcrossAllFourLayers() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        int tick = 133;
        int checks = 0;
        for (var layer : MillenniumGeometry.LAYERS) {
            for (var panel : layer.panels()) {
                var n = new Vec3(new Vector3f(panel.normal()).rotate(layer.orientation(tick)));
                var mid = world(site, layer, panel.center(), tick);
                double support = .3 * (Math.abs(n.x) + Math.abs(n.z)) + .9 * Math.abs(n.y);
                for (var direction : Direction.values()) {
                    Vec3 axis = Vec3.atLowerCornerOf(direction.getNormal());
                    double projected = axis.dot(n);
                    if (projected < .59) continue;
                    var body = AABB.ofSize(mid.add(axis.scale(1 + support / projected)), .6, 1.8, .6);
                    var surface = MillenniumCollision.shape(site, EPOCH + tick, body.expandTowards(axis.scale(-2)));
                    int sign = -direction.getAxisDirection().getStep();
                    double allowed = surface.collide(direction.getAxis(), body, 2 * sign);
                    assertEquals(sign, allowed, .0001);
                    var stopped = body.move(axis.scale(-Math.abs(allowed)));
                    assertEquals(0., surface.collide(direction.getAxis(), stopped, sign * .25), 1e-6);
                    assertEquals(-sign * .25, surface.collide(direction.getAxis(), stopped, -sign * .25), 1e-6);
                    checks++;
                }
            }
        }
        assertTrue(checks > 600);
    }

    @Test
    void fastTravelClipsAtTheDiamondStrutAndCanBackOut() {
        for (var front : Direction.Plane.HORIZONTAL) {
            var site = new MillenniumWorld.Installation(CONTROLLER, front, EPOCH);
            for (int tick : new int[]{0, 182, 337}) {
                var rotation = new Quaternionf().rotationY((float) Math.toRadians(site.heading()))
                        .mul(MillenniumGeometry.cageOrientation(tick));
                var strut = MillenniumGeometry.CAGE.getFirst();
                var mid = new Vector3f(strut.from()).lerp(strut.to(), .5f).rotate(rotation);
                var out = Direction.getNearest(mid.x, mid.y, mid.z);
                Vec3 axis = Vec3.atLowerCornerOf(out.getNormal());
                var body = AABB.ofSize(site.center().add(new Vec3(mid)).add(axis.scale(4)), .1, .1, .1);
                var surface = MillenniumCollision.shape(site, EPOCH + tick, body.expandTowards(axis.scale(-8)));
                int sign = -out.getAxisDirection().getStep();
                double travel = Math.abs(surface.collide(out.getAxis(), body, 8 * sign));
                assertTrue(travel > 3 && travel < 4);
                var hit = body.move(axis.scale(-travel));
                assertTrue(MillenniumCollision.shape(site, EPOCH + tick, hit.move(axis.scale(.0002))).isEmpty());
                var inside = hit.move(axis.scale(-.0002));
                assertFalse(MillenniumCollision.shape(site, EPOCH + tick, inside).isEmpty());
                assertEquals(0., surface.collide(out.getAxis(), inside, 2 * sign), 1e-6);
                assertEquals(-sign, surface.collide(out.getAxis(), inside, -sign), 1e-6);
            }
        }
    }

    @Test
    void nativeMovementStopsAtTheStarButItsHaloAndLayerGapsStayClear() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.WEST, EPOCH);
        Vec3 center = site.center();
        double radius = MillenniumGeometry.CORE_RADIUS;
        assertTrue(blocked(site, center, 600));
        assertTrue(blocked(site, center.add(0, radius - .15, 0), 600));
        assertFalse(blocked(site, center.add(0, radius + .15, 0), 600));
        assertFalse(blocked(site, center.add(0, 0, MillenniumGeometry.CAGE_RADIUS), 600));
        var layers = MillenniumGeometry.LAYERS;
        for (int i = 1; i < layers.size(); i++) {
            double gap = .5 * (layers.get(i - 1).radius() + layers.get(i).radius());
            for (var axis : Direction.values()) {
                assertFalse(blocked(site, center.relative(axis, gap), 600));
            }
        }
        var body = new AABB(center.add(-.3, radius + 1.5, -.3), center.add(.3, radius + 3.3, .3));
        var shape = MillenniumCollision.shape(site, EPOCH, body.expandTowards(0, -3, 0));
        assertEquals(-1.5, shape.collide(Direction.Axis.Y, body, -3), .125);
    }

    @Test
    void boatRestsOnTheStarEvenWhenTheVehiclePacketMissesItsSurface() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        var body = boat(site, 6.375, 4.25, 10.375);
        // 专服实测：原版扫描的八格都是空气，正常重力会被体素顶面拦住。
        assertTrue(MillenniumCollision.shape(site, EPOCH, body.expandTowards(0, -1e-6, 0)).isEmpty());
        var ground = MillenniumCollision.shape(site, EPOCH, body.expandTowards(0, -.04F, 0));
        assertEquals(0, ground.collide(Direction.Axis.Y, body, -.04F), 1e-7);
        assertTrue(MillenniumCollision.supportsBoat(List.of(site), EPOCH, body));
        assertFalse(MillenniumCollision.supportsBoat(List.of(), EPOCH, body));
        assertFalse(MillenniumCollision.supportsBoat(List.of(site), EPOCH - 1, body));
        assertFalse(MillenniumCollision.supportsBoat(List.of(site), EPOCH, body.move(1000, 0, 0)));
    }

    @Test
    void nearbySurfacesAndPenetrationDoNotSupportBoats() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        var sites = List.of(site);
        var body = boat(site, 6.375, 4.25, 10.375);
        var gap = body.move(0, 1. / 256, 0);
        var ground = MillenniumCollision.shape(site, EPOCH, gap.expandTowards(0, -.04F, 0));
        assertEquals(-1. / 256, ground.collide(Direction.Axis.Y, gap, -.04F), 1e-7);
        for (var near : List.of(gap, body.move(0, 1. / 64, 0), body.move(0, .25, 0),
                body.move(0, 0, 1. / 32), boat(site, 6.375, -4.8125, 10.375),
                boat(site, 3.28125, .1875, 12.46875), body.move(0, -.0625, 0))) {
            var wide = near.inflate(.0625).expandTowards(0, -.55, 0);
            assertFalse(MillenniumCollision.shape(site, EPOCH, wide).isEmpty());
            assertFalse(MillenniumCollision.supportsBoat(sites, EPOCH, near), near.toString());
        }
        assertFalse(MillenniumCollision.supportsBoat(sites, EPOCH, boat(site, 18, 0, 0)));
    }

    @Test
    void onlyTheCurrentPanelPoseCanCarryABoat() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        var sites = List.of(site);
        var body = boat(site, 57, 103.8125, 15.875);
        assertFalse(MillenniumCollision.supportsBoat(sites, EPOCH + 80, body));
        assertTrue(MillenniumCollision.supportsBoat(sites, EPOCH + 155, body));
        assertFalse(MillenniumCollision.supportsBoat(sites, EPOCH + 155, body.move(0, .25, 0)));
        assertFalse(MillenniumCollision.supportsBoat(sites, EPOCH + 80, body));
    }

    private static AABB boat(MillenniumWorld.Installation site, double x, double y, double z) {
        return AABB.ofSize(site.center().add(x, y + .28125, z), 1.375, .5625, 1.375);
    }

    @Test
    void ignitionPushesBodiesOutOfThePreviouslyHollowStarAndStopsAtTheSurface() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        for (Vec3 initial : List.of(Vec3.ZERO, new Vec3(0, 0, 7), new Vec3(-3, 4, 0), new Vec3(0, -.12, 0))) {
            var body = AABB.ofSize(site.center().add(initial), .9, .9, .9);
            assertNull(MillenniumCollision.sweep(site, EPOCH - 1, body));
            for (int tick = 0; tick < 30; tick++) {
                var push = MillenniumCollision.sweep(site, EPOCH + tick, body);
                if (push == null) break;
                var offset = push.offset();
                assertTrue(offset.length() > 0 && offset.length() <= .650001);
                if (initial.equals(Vec3.ZERO)) assertEquals(1, offset.normalize().x, 1e-6);
                else assertTrue(offset.dot(initial) > 0);
                body = body.move(offset);
            }
            double radius = MillenniumGeometry.CORE_RADIUS;
            assertEquals(radius, Math.sqrt(body.distanceToSqr(site.center())), .002);
            assertTrue(MillenniumCollision.shape(site, EPOCH + 30, body).isEmpty());
            assertNull(MillenniumCollision.sweep(site, EPOCH + 31, body));
        }
    }

    @Test
    void rotatingEdgePushesAStationaryBodyWithoutDraggingItAlongTheFace() {
        for (var front : List.of(Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH)) {
            var site = new MillenniumWorld.Installation(CONTROLLER, front, EPOCH);
            var turn = new Quaternionf().rotationY((float) Math.toRadians(site.heading()));
            // 对应实机探针，外层开口在第 134 刻扫到这个静止的 0.9 格实体。
            var offset = new Vector3f(56.925f, 102.46f, 15.863f).rotate(turn);
            var body = AABB.ofSize(site.center().add(new Vec3(offset)), .9, .9, .9);
            var above = body.move(0, 4, 0);
            var path = above.expandTowards(0, -8, 0);
            assertEquals(-8, MillenniumCollision.shape(site, EPOCH + 80, path).collide(Direction.Axis.Y, above, -8));
            assertTrue(MillenniumCollision.shape(site, EPOCH + 155, path).collide(Direction.Axis.Y, above, -8) > -5);
            assertNull(MillenniumCollision.sweep(site, EPOCH + 133, body));
            var initial = body.getCenter();
            for (int tick = 134; tick < 144; tick++) {
                var motion = MillenniumCollision.sweep(site, EPOCH + tick, body);
                assertNotNull(motion);
                Vec3 push = motion.offset();
                assertTrue(push.length() > .01 && push.length() < .65);
                if (tick == 134) {
                    var normal = new Vector3f(-.758f, .585f, -.288f).rotate(turn);
                    assertTrue(push.normalize().dot(new Vec3(normal)) > .999);
                }
                body = body.move(push);
                assertTrue(MillenniumCollision.shape(site, EPOCH + tick, body).isEmpty());
            }
            assertTrue(initial.distanceTo(body.getCenter()) > 4);
        }
    }

    @Test
    void cageUsesTheRenderedDiamondSectionAtEveryHeadingAndPhase() {
        for (var front : List.of(Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH)) {
            var site = new MillenniumWorld.Installation(CONTROLLER, front, EPOCH);
            for (int tick : new int[]{0, 95, 187, 12345}) {
                var rotation = new Quaternionf().rotationY((float) Math.toRadians(site.heading()))
                        .mul(MillenniumGeometry.cageOrientation(tick));
                for (var edge : MillenniumGeometry.CAGE) {
                    var mid = new Vector3f(edge.from()).lerp(edge.to(), .5f).rotate(rotation);
                    var center = site.center().add(new Vec3(mid));
                    Vec3 u = new Vec3(edge.u().rotate(rotation));
                    Vec3 v = new Vec3(edge.v().rotate(rotation));
                    assertTrue(blocked(site, center, tick));
                    assertTrue(blocked(site, center.add(u.scale(.92)), tick));
                    assertFalse(blocked(site, center.add(v.scale(1.25)), tick));
                    // 在外接圆内、菱形截面外，不能把杆当作实心圆柱。
                    assertFalse(blocked(site, center.add(u.add(v).scale(.67)), tick));
                }
            }
        }
    }

    @Test
    void cageRodBlocksMovementButItsOpenCellAndDistantEntitiesAreUntouched() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        for (int tick = 185; tick <= 190; tick++) {
            var rod = AABB.ofSize(site.center().add(28, 4.07, .28), .9, .9, .9);
            var hole = AABB.ofSize(site.center().add(28, 0, 5), .9, .9, .9);
            var bar = MillenniumCollision.shape(site, EPOCH + tick, rod.expandTowards(-10, 0, 0));
            assertEquals(-4, bar.collide(Direction.Axis.X, rod, -10), .1);
            var clear = MillenniumCollision.shape(site, EPOCH + tick, hole.expandTowards(-10, 0, 0));
            assertEquals(-10, clear.collide(Direction.Axis.X, hole, -10));
            assertNull(MillenniumCollision.sweep(site, EPOCH + tick, hole.move(-5, 0, 0)));
            assertNull(MillenniumCollision.sweep(site, EPOCH + tick, hole.move(1000, 0, 0)));
        }
    }

    @Test
    void movingStrutPushesTheLeadingSideAndLeavesTheFormerGapClear() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        var body = AABB.ofSize(site.center().add(23.1845, 4.0686, .2825), .18, .18, .18);
        assertNull(MillenniumCollision.sweep(site, EPOCH + 182, body));
        var motion = MillenniumCollision.sweep(site, EPOCH + 183, body);
        assertNotNull(motion);
        assertTrue(motion.offset().z < 0);
        assertTrue(MillenniumCollision.shape(site, EPOCH + 183, body.move(motion.offset())).isEmpty());
        assertTrue(MillenniumCollision.shape(site, EPOCH + 193, body).isEmpty());
    }

    @Test
    void neighbouringInnerPanelsDeflectThePushAlongTheirSeam() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        var box = AABB.ofSize(site.center().add(-23.800356, 31.454834, -10.923327), .6, 1.8, .6);
        assertTrue(MillenniumCollision.shape(site, EPOCH + 152, box).isEmpty());
        assertFalse(MillenniumCollision.shape(site, EPOCH + 153, box).isEmpty());
        var motion = MillenniumCollision.sweep(site, EPOCH + 153, box);
        assertNotNull(motion);
        assertTrue(MillenniumCollision.shape(site, EPOCH + 153, box.move(motion.offset())).isEmpty());
    }

    @Test
    void worldSizedQueryIsClippedAndRetainsTheSpaceBetweenShells() {
        var site = new MillenniumWorld.Installation(CONTROLLER, Direction.EAST, EPOCH);
        var shape = MillenniumCollision.shape(site, EPOCH, site.bounds().inflate(1_000_000));
        assertFalse(shape.isEmpty());
        assertEquals(shape.bounds(), site.bounds().intersect(shape.bounds()));
        assertTrue(Shapes.joinIsNotEmpty(shape, Shapes.create(cube(site.center())), BooleanOp.AND));
        var layers = MillenniumGeometry.LAYERS;
        double gap = .5 * (layers.getFirst().radius() + layers.get(1).radius());
        assertFalse(Shapes.joinIsNotEmpty(shape, Shapes.create(cube(site.center().add(gap, 0, 0))), BooleanOp.AND));
        assertTrue(shape.bounds().getXsize() > layers.getFirst().radius());
        assertFalse(blocked(site, Vec3.atCenterOf(CONTROLLER), 0));
    }

    private static AABB cube(Vec3 center) { return new AABB(center, center).inflate(.025); }

    private static boolean blocked(MillenniumWorld.Installation site, Vec3 point, int elapsed) {
        return !MillenniumCollision.shape(site, EPOCH + elapsed, cube(point)).isEmpty();
    }

    private static Vec3 world(MillenniumWorld.Installation site, MillenniumGeometry.Layer layer, Vector3f point, int elapsed) {
        var orientation = new Quaternionf().rotationY((float) Math.toRadians(site.heading())).mul(layer.orientation(elapsed));
        return site.center().add(new Vec3(orientation.transform(point, new Vector3f())));
    }
}
