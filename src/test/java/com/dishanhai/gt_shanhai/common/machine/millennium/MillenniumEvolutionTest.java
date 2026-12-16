package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.network.MillenniumSyncPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumEvolutionTest {
    private final UUID owner = UUID.randomUUID();
    private final MillenniumTransfers bank = new MillenniumTransfers();

    private MillenniumArchive empty() { return new MillenniumArchive(() -> {}, () -> bank); }
    private CompoundTag disk(MillenniumArchive host) {
        var tag = new CompoundTag();
        host.save(tag);
        return tag;
    }

    private MillenniumArchive seed() {
        var host = empty();
        var tag = disk(host);
        var data = tag.getCompound(MillenniumArchive.ROOT);
        data.putUUID("Owner", owner);
        data.put("Current", new MillenniumTech(0, 612, 199, "off", 0,
                new MillenniumTech.Jobs(4, 4, 4, 4, 0, 1)).save());
        host.load(tag);
        return host;
    }

    @Test void threeBranchesInMixedOrderUseExactlySixGradesAndSixHundredTicks() {
        var host = seed();
        int elapsed = 0;
        var order = List.of("c1", "s1", "g1", "g3", "c3", "s2", "c2", "c4", "g2", "s3", "g4", "s4", "x");
        int[] grades = {1, 2, 2, 2, 3, 3, 3, 4, 4, 4, 5, 5, 5, 6};
        for (int i = 0; i < order.size(); i++) {
            var node = order.get(i);
            var before = host.current();
            assertEquals("accepted", host.apply(owner, "write", "research", node, before.revision()));
            assertEquals("stale", host.apply(owner, "write", "research", node, before.revision()));
            var job = host.work();
            assertEquals(grades[i], job.grade());
            assertEquals(grades[i+1], job.target());
            assertEquals(i % 3 == 0 ? i < 9 ? 60 : i == 9 ? 80 : 100 : 30, job.duration());
            int size = job.building() ? MillenniumStructure.additions(job.target()).size() : 0;
            for (int t = 0; t < job.duration(); t++) {
                assertFalse(host.current().has(node));
                assertEquals(before.points(), host.current().points());
                assertEquals(grades[i] >= 4, host.work().shielded());
                assertEquals(job.building() ? (float)t / job.duration() : 0f, host.work().forming());
                int end = MillenniumAssembly.end(size, job.duration(), t, host.cursor());
                assertTrue(end - host.cursor() <= 842);
                assertEquals(t + 1 == job.duration(), host.advance(end));
                elapsed++;
            }
            assertEquals(grades[i+1], host.work().grade());
            assertFalse(host.work().busy());
            assertEquals(0f, host.work().forming());
            assertTrue(host.current().has(node));
        }
        assertEquals(600, elapsed);
        assertEquals(0, host.current().points());
        assertEquals("success", host.apply(owner, "write", "tune", "c", host.current().revision()));
        assertEquals("c", host.work().profile());
    }

    @Test void committedGradeAloneControlsSolidSurfacesAndTheShield() {
        for (int grade = 1; grade <= 6; grade++) {
            var installed = MillenniumWork.idle(grade, "off");
            assertEquals(Math.min(4, grade), installed.shellCount());
            assertEquals(grade >= 4, installed.shielded());
            assertEquals(grade >= 5, installed.hasRingAssembly());
            assertEquals(grade == 6, installed.hasInclinedBelts());
        }
        var unfinished = new MillenniumWork(5, 6, "x", 99, 100, "paused", 13, "", 0, "off");
        assertTrue(unfinished.building());
        assertTrue(unfinished.hasRingAssembly());
        assertFalse(unfinished.hasInclinedBelts());
        assertTrue(unfinished.shielded());
    }

    @Test void committedStockAndProgressSurvivePauseUnloadShortageAndTransfer() {
        var host = seed();
        host.begin("helium");
        assertEquals("accepted", host.apply(owner, "write", "research", "g1", 0));
        for (int t = 0; t < 12; t++) host.advance(50_491 * (t + 1) / 60);
        var job = host.work();
        host.working();
        host.finish(true);
        assertEquals("denied", host.apply(UUID.randomUUID(), "write", "pause", "g1", 1));
        assertEquals("invalid", host.apply(owner, "write", "pause", "s1", 1));
        assertEquals("paused", host.apply(owner, "write", "pause", "g1", 1));
        assertFalse(host.advance(0));
        assertEquals("accepted", host.apply(owner, "write", "resume", "g1", 2));
        assertEquals(job, host.work());
        host.hold("offline", host.cursor(), "", 0);
        host.load(disk(host));
        assertFalse(host.advance(0));
        host.online();
        String item = MillenniumWork.materials(2).keySet().iterator().next();
        host.hold("material", 10_250, item, 1);
        var copy = empty();
        copy.load(disk(host));
        assertEquals(10_250, copy.cursor());
        assertEquals(12, copy.work().ticks());
        assertEquals(item, copy.work().missing());
        assertEquals("accepted", copy.apply(owner, "write", "resume", "g1", 3));
        copy.hold("blocked", 10_251, "", 0);
        assertFalse(copy.advance(0));
        var ticket = new CompoundTag();
        copy.saveDrop(ticket);
        copy.removed(false);
        var moved = empty();
        assertTrue(moved.loadDrop(ticket));
        assertFalse(empty().loadDrop(ticket));
        assertEquals(0, moved.cursor());
        assertEquals(12, moved.work().ticks());
        assertEquals("paused", moved.work().state());
        assertEquals("accepted", moved.apply(owner, "write", "resume", "g1", 4));
        assertEquals(job.id(), moved.work().id());
        for (int t = 12; t < 60; t++) moved.advance(50_491 * (t + 1) / 60);
        assertEquals(601, moved.current().points());
        assertEquals(0, moved.current().carry());
        assertEquals(5, moved.current().count("he"));
        assertEquals(2, moved.current().count("tx"));
        assertTrue(moved.current().has("g1"));
        assertFalse(moved.advance(0));
    }

    @Test void mismatchedOrdersFailClosedAndRoundTripVerbatim() {
        var host = seed();
        host.apply(owner, "write", "research", "g1", 0);
        for (String key : List.of("Cost", "Ticks", "Cursor", "Remaining", "Id", "State", "Missing", "Node", "Future")) {
            var save = disk(host);
            var job = save.getCompound(MillenniumArchive.ROOT).getCompound("Order");
            job.putInt(key, -1);
            var restored = empty();
            restored.load(save);
            assertEquals("damaged", restored.access(owner, true, true));
            assertFalse(restored.work().busy());
            assertEquals(save, disk(restored));
        }
    }

    @Test void preUpgradeWholeSitesKeepTheRingAndNeverPayAgain() {
        var host = empty();
        host.load(new CompoundTag(), true);
        assertEquals(5, host.work().grade());
        var data = disk(seed());
        var archive = data.getCompound(MillenniumArchive.ROOT);
        archive.putInt("Schema", 1);
        archive.remove("LegacyRing");
        host.load(data, true);
        host.load(disk(host));
        assertEquals("accepted", host.apply(owner, "write", "research", "g1", 0));
        assertEquals(30, host.work().duration());
        assertFalse(host.work().building());
        assertTrue(host.work().shielded());
        assertEquals(5, host.work().grade());
    }

    @Test void shellsMatchEverySourceCellAndNeverBillTheCoreOrDock() {
        int[] sizes = {0, 0, 50491, 24947, 11822};
        for (int grade = 2; grade <= 4; grade++) {
            var layer = MillenniumStructure.additions(grade);
            assertEquals(sizes[grade], layer.size());
            var costs = new HashMap<String, Integer>();
            for (var cell : layer) {
                costs.merge(cell.name(), 1, Integer::sum);
                for (var front : Direction.Plane.HORIZONTAL) {
                    var pos = cell.world(BlockPos.ZERO, front);
                    assertEquals(cell.symbol(), MillenniumStructure.symbolAt(BlockPos.ZERO, front, pos, grade));
                    assertEquals(' ', MillenniumStructure.symbolAt(BlockPos.ZERO, front, pos, grade - 1));
                }
            }
            assertEquals(costs, MillenniumWork.materials(grade));
        }
        for (int grade : List.of(1, 5, 6)) assertTrue(MillenniumWork.materials(grade).isEmpty());
    }

    @Test void interruptedOrderTravelsWithTheWorldClock() {
        var packet = new MillenniumSyncPacket(new ResourceLocation("minecraft:overworld"), BlockPos.ZERO,
                Direction.SOUTH, 8123456789L, new MillenniumWork(5, 6, "x", 71, 100, "paused", 39, "", 0, "off"));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            assertEquals(packet, new MillenniumSyncPacket(buf));
            assertFalse(buf.isReadable());
        } finally { buf.release(); }
    }

    @Test void worldSyncPreservesEveryStellarFrontHoldAndTuningWithoutAClientClock() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (int grade = 1; grade < 6; grade++) {
                int period = grade < 4 ? 60 : grade == 4 ? 80 : 100;
                for (String state : List.of("running", "paused", "blocked", "offline", "material")) {
                    boolean missing = state.equals("material");
                    if (missing && grade >= 4) continue;
                    var order = new MillenniumWork(grade, grade + 1, grade == 5 ? "x" : "g1",
                            period - 1, period, state, 11, missing ? "gt_shanhai:millennium_rim" : "", missing ? 8 : 0, "off");
                    new MillenniumSyncPacket(new ResourceLocation("minecraft:overworld"), BlockPos.ZERO,
                            Direction.WEST, 1024, order).encode(buffer);
                    var remote = new MillenniumSyncPacket(buffer).work();
                    assertEquals(order, remote);
                    assertEquals(1f - 1f / period, remote.forming(), 1e-6);
                    assertEquals(grade >= 4, remote.shielded());
                    assertFalse(buffer.isReadable());
                    buffer.clear();
                }
            }
            for (String profile : List.of("off", "g", "c", "s")) {
                var job = MillenniumWork.idle(6, profile);
                job.write(buffer);
                assertEquals(job, MillenniumWork.read(buffer));
                assertFalse(buffer.isReadable());
                buffer.clear();
            }
        } finally { buffer.release(); }
    }

    @Test void plannedSurfacesCannotPushUntilCommissioned() {
        for (int grade = 1; grade <= 6; grade++) {
            var site = new MillenniumWorld.Installation(BlockPos.ZERO, Direction.EAST, 0, MillenniumWork.idle(grade, "off"));
            for (int layer = 0; layer < 4; layer++) {
                var model = MillenniumGeometry.LAYERS.get(layer);
                var p = model.orientation(0).transform(model.panels().getFirst().center());
                var box = AABB.ofSize(site.center().add(p.x, p.y, p.z), .4, .4, .4);
                assertEquals(grade > layer, !MillenniumCollision.shape(site, 0, box).isEmpty());
            }
            for (int ring = 0; ring <= 1; ring++) {
                var p = MillenniumOrbit.orientation(ring, 90).transform(new Vector3f(MillenniumOrbit.radius(ring), 0, 0));
                var box = AABB.ofSize(site.center().add(new Vec3(p)), .2, .2, .2);
                assertEquals(grade == 6, !MillenniumCollision.shape(site, 90, box).isEmpty());
            }
            var box = AABB.ofSize(site.center().add(120, 42, 0), .4, .4, .4);
            assertEquals(grade >= 5, !MillenniumCollision.shape(site, 0, box).isEmpty());
        }
    }
}
