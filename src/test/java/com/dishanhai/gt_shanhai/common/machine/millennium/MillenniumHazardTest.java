package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.network.MillenniumHazardPacket;
import com.google.gson.JsonParser;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumHazard.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumHazardTest {
    private static AABB at(double x) {
        return new AABB(x, -.9, -.3, x + .6, .9, .3);
    }

    private static AABB point(Vector3fc p) {
        return AABB.ofSize(new Vec3(p.x(), p.y(), p.z()), .6, 1.8, .6);
    }

    @Test
    void onlyThePlayersNearestSurfaceCountsAndTheWarningGetsABuffer() {
        var flares = new MillenniumFlares();
        flares.sample(0);
        var work = MillenniumWork.idle(1, "off");
        assertFalse(near(at(24.001), Vec3.ZERO));
        assertTrue(near(at(24), Vec3.ZERO));
        assertEquals(0, damage(work, at(24), flares));
        assertEquals(0, damage(work, at(16), flares));
        assertEquals(16, damage(work, at(15.999), flares));
        assertEquals(16, damage(work, at(12), flares));
        var center = new Vec3(30_000_000, 210, -30_000_000);
        assertTrue(near(at(24).move(center), center));
        assertFalse(near(at(24.001).move(center), center));
    }

    @Test
    void directContactOutranksHeatAndShieldStartsOnlyAtCompletion() {
        var flares = new MillenniumFlares();
        flares.sample(0);
        var overlap = point(flares.point(1, 16));
        var outside = point(flares.point(0, 16));
        assertTrue(overlap.distanceToSqr(Vec3.ZERO) < 16 * 16);
        assertTrue(outside.distanceToSqr(Vec3.ZERO) > 16 * 16);
        for (int grade = 1; grade <= 6; grade++) {
            var work = MillenniumWork.idle(grade, "off");
            assertEquals(grade < 4 ? 32 : 0, damage(work, outside, flares));
            assertEquals(grade < 4 ? 32 : 0, damage(work, overlap, flares));
            assertEquals(grade < 4 ? 16 : 0, damage(work, at(14), flares));
        }
        for (String state : List.of("running", "paused", "blocked", "offline")) {
            var incomplete = new MillenniumWork(3, 4, "g4", 59, 60, state, 6, "", 0, "off");
            assertEquals(32, damage(incomplete, outside, flares));
        }
    }

    @Test
    void creativeLethalityUsesTheSameStrictBoundaryAndCommittedShield() {
        var center = new Vec3(120, 90, -45);
        for (int grade = 1; grade <= 6; grade++) {
            var work = MillenniumWork.idle(grade, "off");
            assertEquals(grade < 4, lethal(work, at(15.999).move(center), center));
            assertFalse(lethal(work, at(16).move(center), center));
            assertFalse(lethal(work, at(12).move(center).move(0, 13, 0), center));
        }
        var flares = new MillenniumFlares();
        flares.sample(0);
        for (String state : List.of("running", "paused", "blocked", "offline", "material")) {
            boolean missing = state.equals("material");
            var order = new MillenniumWork(3, 4, "g4", 59, 60, state, 6, missing ? "rim" : "", missing ? 1 : 0, "off");
            assertTrue(lethal(order, point(flares.point(1, 16)), Vec3.ZERO));
            assertFalse(lethal(order, point(flares.point(0, 16)), Vec3.ZERO));
        }
    }

    @Test
    void segmentHitsIncludeBothEndCapsButExcludeTheCornersOfAnInflatedBox() {
        var box = new AABB(-.5, -.5, -.5, .5, .5, .5);
        assertTrue(MillenniumFlares.touches(box, new Vector3f(-2, 0, 0), new Vector3f(2, 0, 0)));
        // Use zero for the tangent plane: adding .5f to the float radius rounds the contact outside the box.
        var below = box.move(0, -.5, 0);
        var edge = new Vector3f(0, MillenniumFlares.RADIUS, 0);
        var far = new Vector3f(0, 2, 0);
        assertTrue(MillenniumFlares.touches(below, edge, far));
        assertTrue(MillenniumFlares.touches(below, far, edge));
        assertFalse(MillenniumFlares.touches(below, new Vector3f(0, Math.nextUp(MillenniumFlares.RADIUS), 0), far));
        assertFalse(MillenniumFlares.touches(box, new Vector3f(-2, .85f, .85f), new Vector3f(2, .85f, .85f)));
        assertFalse(MillenniumFlares.touches(box, new Vector3f(-2, .97f, 0), new Vector3f(2, .97f, 0)));
    }

    @Test
    void peaksStayWithinTheWarningZoneAndRejoinAfterOneCycle() {
        var paths = new MillenniumFlares();
        paths.sample(0);
        var initial = new Vector3f(paths.point(0, 16));
        for (int tick = 0; tick < 2400; tick += 11) {
            paths.sample(tick);
            for (int loop = 0; loop < MillenniumFlares.LOOPS; loop++) {
                assertTrue(paths.point(loop, 0).length() < MillenniumGeometry.CORE_RADIUS);
                assertTrue(paths.point(loop, MillenniumFlares.SEGMENTS).length() < MillenniumGeometry.CORE_RADIUS);
                for (int i = 0; i <= MillenniumFlares.SEGMENTS; i++) {
                    assertTrue(paths.point(loop, i).length() + MillenniumFlares.RADIUS < 24);
                }
            }
        }
        assertNotEquals(initial, paths.point(0, 16));
        paths.sample(2400);
        assertEquals(initial, paths.point(0, 16));
    }

    @Test
    void twentyTicksSeparateImpactsWithoutRoundingToWorldSeconds() {
        assertTrue(ready(null, 0));
        for (int i = 0; i < 20; i++) assertFalse(ready(39L, 39L + i));
        assertTrue(ready(39L, 59));
        assertTrue(ready(39L, 0));
    }

    @Test
    void personalReceiptPreservesPartialHealthLossAndRejectsInvalidValues() {
        var dim = new ResourceLocation("minecraft", "overworld");
        for (boolean flare : List.of(true, false)) {
            var receipt = new MillenniumHazardPacket(dim, BlockPos.ZERO, 87, flare, 3.75f);
            var out = new FriendlyByteBuf(Unpooled.buffer());
            try {
                receipt.encode(out);
                assertEquals(receipt, new MillenniumHazardPacket(out));
                assertFalse(out.isReadable());
                assertThrows(IndexOutOfBoundsException.class, () -> new MillenniumHazardPacket(out));
            } finally {
                out.release();
            }
        }
        for (float loss : new float[] {-1, Float.NaN, Float.POSITIVE_INFINITY}) {
            assertThrows(IllegalArgumentException.class, () -> new MillenniumHazardPacket(dim, BlockPos.ZERO, 87, false, loss));
        }
    }

    @Test
    void damageTypesUseOrdinaryArmorAndTheirOwnDeathMessages() throws Exception {
        var root = Path.of("src/main/resources");
        for (String name : List.of("millennium_core", "millennium_flare")) {
            var type = root.resolve("data/gt_shanhai/damage_type/" + name + ".json");
            var data = JsonParser.parseString(Files.readString(type)).getAsJsonObject();
            assertEquals("never", data.get("scaling").getAsString());
            assertEquals("gt_shanhai." + name, data.get("message_id").getAsString());
            for (String lang : List.of("zh_cn", "zh_tw", "en_us")) {
                var path = root.resolve("assets/gt_shanhai/lang/" + lang + ".json");
                var text = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                String key = "death.attack.gt_shanhai." + name;
                assertTrue(text.get(key).getAsString().contains("%1$s"));
                assertTrue(text.get(key + ".player").getAsString().contains("%2$s"));
            }
        }
        var lethal = root.resolve("data/gt_shanhai/damage_type/millennium_core_lethal.json");
        var data = JsonParser.parseString(Files.readString(lethal)).getAsJsonObject();
        assertEquals("gt_shanhai.millennium_core", data.get("message_id").getAsString());
        assertEquals("never", data.get("scaling").getAsString());
        for (String tag : List.of("armor", "invulnerability", "cooldown", "effects")) {
            var path = root.resolve("data/minecraft/tags/damage_type/bypasses_" + tag + ".json");
            var bypass = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            assertFalse(bypass.get("replace").getAsBoolean());
            var values = new java.util.ArrayList<String>();
            bypass.getAsJsonArray("values").forEach(v -> values.add(v.getAsString()));
            assertTrue(values.contains("gt_shanhai:millennium_core_lethal"));
            assertFalse(values.contains("gt_shanhai:millennium_core"));
            assertFalse(values.contains("gt_shanhai:millennium_flare"));
        }
    }
}
