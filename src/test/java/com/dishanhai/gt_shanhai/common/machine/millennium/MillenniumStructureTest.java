package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.api.structure.GTStructureResources;
import com.dishanhai.gt_shanhai.network.MillenniumSyncPacket;
import com.google.gson.JsonArray;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumStructureTest {
    private static final BlockPos MACHINE = new BlockPos(-67, 165, 1023);

    @Test
    void builtinTemplateMatchesTheExactBuilderSaveUsedToCompileThePattern() throws Exception {
        var grid = GTStructureResources.load(new ResourceLocation("gt_shanhai", "millennium_stars"));
        try (var file = getClass().getResourceAsStream("/data/gt_shanhai/structures/millennium_stars.nbt")) {
            assertNotNull(file);
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(file.readAllBytes());
            assertEquals(grid.metadata().get("source_sha256").getAsString(), HexFormat.of().formatHex(hash));
        }
    }

    @Test
    void loadingSceneUsesTheFixedCabinFromTheBuilderTemplate() throws Exception {
        var grid = GTStructureResources.load(new ResourceLocation("gt_shanhai", "millennium_stars"));
        var anchor = pos(grid.metadata().getAsJsonArray("controller"));
        var file = java.nio.file.Path.of("src/main/resources/assets/gt_shanhai/shaders/loading/millennium_stars/dock.json");
        var layers = new com.google.gson.Gson().fromJson(java.nio.file.Files.readString(file), String[][].class);
        int total = 0;
        assertEquals(6, layers.length);
        for (int d = 0; d < layers.length; d++) {
            assertEquals(13, layers[d].length);
            for (int y = 0; y < 13; y++) {
                assertEquals(13, layers[d][y].length());
                for (int z = 0; z < 13; z++) {
                    char symbol = grid.row(anchor.getZ() + z - 6, anchor.getY() + y - 6).charAt(anchor.getX() - d);
                    assertEquals(symbol == ' ' ? '.' : symbol, layers[d][y].charAt(z));
                    if (symbol != ' ') total++;
                }
            }
        }
        assertEquals(398, total);
    }

    @Test
    void everyFacingMapsTheCompiledGridAndRefreshesOnlyMovableSections() {
        var grid = GTStructureResources.load(new ResourceLocation("gt_shanhai", "millennium_stars"));
        var meta = grid.metadata();
        var controller = pos(meta.getAsJsonArray("controller"));
        var center = pos(meta.getAsJsonArray("center"));
        assertEquals(center.east(MillenniumGeometry.CONTROLLER_OFFSET), controller);
        for (var front : Direction.Plane.HORIZONTAL) {
            var site = new MillenniumWorld.Installation(MACHINE, front, 17L);
            assertEquals(Vec3.atCenterOf(MACHINE.relative(front.getOpposite(), MillenniumGeometry.CONTROLLER_OFFSET)),
                    site.center());
            assertEquals(2 * (MillenniumGeometry.SWEEP_RADIUS + 2), site.bounds().getYsize());
            assertTrue(site.bounds().getXsize() > 2 * MillenniumRing.RADIUS);
            assertEquals(site.bounds().getXsize(), site.bounds().getZsize());
            // 赤道环的粗包围盒包含接口，精确碰撞和结构隐藏都必须绕开主机。
            assertFalse(MillenniumStructure.moving(MillenniumStructure.symbolAt(MACHINE, front, MACHINE)));
            assertTrue(MillenniumCollision.shape(site, 17L, new net.minecraft.world.phys.AABB(MACHINE)).isEmpty());
            assertEquals('~', MillenniumStructure.symbolAt(MACHINE, front, MACHINE));
            var panel = List.of("KLM", "N~O", "PQP");
            for (int row = 0; row < 3; row++) {
                for (int column = 0; column < 3; column++) {
                    var pos = MACHINE.above(1 - row).relative(front.getClockWise(), 1 - column);
                    char symbol = MillenniumStructure.symbolAt(MACHINE, front, pos);
                    assertEquals(panel.get(row).charAt(column), symbol);
                    assertEquals(symbol != '~', MillenniumStructure.port(symbol));
                    assertEquals("east", meta.getAsJsonObject("palette").getAsJsonObject(String.valueOf(symbol))
                            .getAsJsonObject("Properties").get("facing").getAsString());
                }
            }
            assertEquals('.', MillenniumStructure.symbolAt(MACHINE, front, MACHINE.relative(front)));
            assertEquals(' ', MillenniumStructure.symbolAt(MACHINE, front, MACHINE.relative(front, 2)));
            var expected = new LongOpenHashSet();
            var requiredChunks = new LongOpenHashSet();
            var counts = new HashMap<Character, Integer>();
            for (int z = 0; z < grid.depth(); z++) {
                for (int y = 0; y < grid.height(); y++) {
                    String row = grid.row(z, y);
                    for (int x = 0; x < row.length(); x++) {
                        char symbol = row.charAt(x);
                        if (symbol == ' ') continue;
                        counts.merge(symbol, 1, Integer::sum);
                        var world = MACHINE.relative(front, x - controller.getX()).above(y - controller.getY())
                                .relative(front.getClockWise(), z - controller.getZ());
                        requiredChunks.add(ChunkPos.asLong(world));
                        assertEquals(symbol, MillenniumStructure.symbolAt(MACHINE, front, world));
                        if ("BCDEFGHI".indexOf(symbol) >= 0) {
                            assertTrue(MillenniumStructure.moving(symbol));
                            assertTrue(site.bounds().contains(Vec3.atCenterOf(world)));
                            // Even the furthest corner of a unit block stays inside the rotating envelope.
                            double dx = Math.abs(x - center.getX()) + .5;
                            double dy = Math.abs(y - center.getY()) + .5;
                            double dz = Math.abs(z - center.getZ()) + .5;
                            assertTrue(dx * dx + dy * dy + dz * dz <=
                                    MillenniumGeometry.SWEEP_RADIUS * MillenniumGeometry.SWEEP_RADIUS);
                            expected.add(SectionPos.asLong(world));
                        } else {
                            assertFalse(MillenniumStructure.moving(symbol));
                            assertTrue("J~.".indexOf(symbol) >= 0 || MillenniumStructure.port(symbol));
                            assertTrue(x - center.getX() - .5 > MillenniumGeometry.SWEEP_RADIUS);
                        }
                    }
                }
            }
            assertEquals(1, counts.remove('~'));
            assertEquals(1, counts.remove('.'));
            assertEquals(16, counts.size());
            assertEquals(389, counts.get('J'));
            assertEquals(2, counts.get('P'));
            counts.forEach((symbol, count) -> assertEquals(count.intValue(),
                    meta.getAsJsonObject("counts").get(symbol.toString()).getAsInt()));
            var actual = new LongOpenHashSet();
            site.forEachShellSection(section -> assertTrue(actual.add(section), "duplicate dirty section"));
            assertEquals(expected, actual, front.toString());
            var indexed = MillenniumStructure.requiredChunks(MACHINE, front);
            assertEquals(requiredChunks.size(), indexed.length);
            assertEquals(requiredChunks, new LongOpenHashSet(indexed), front.toString());
        }
    }

    private static BlockPos pos(JsonArray position) {
        return new BlockPos(position.get(0).getAsInt(), position.get(1).getAsInt(), position.get(2).getAsInt());
    }

    @Test
    void sweptEnvelopeMustFitTheActualDimension() {
        var overworld = LevelHeightAccessor.create(-64, 384);
        int min = overworld.getMinBuildHeight() + MillenniumGeometry.SWEEP_RADIUS;
        int max = overworld.getMaxBuildHeight() - 1 - MillenniumGeometry.SWEEP_RADIUS;
        assertFalse(MillenniumStructure.fitsHeight(overworld, min - 1));
        assertTrue(MillenniumStructure.fitsHeight(overworld, min));
        assertTrue(MillenniumStructure.fitsHeight(overworld, max));
        assertFalse(MillenniumStructure.fitsHeight(overworld, max + 1));
        var shallow = LevelHeightAccessor.create(0, 128);
        assertFalse(MillenniumStructure.fitsHeight(shallow, 64));
        var exact = LevelHeightAccessor.create(0, 2 * MillenniumGeometry.SWEEP_RADIUS + 1);
        assertTrue(MillenniumStructure.fitsHeight(exact, MillenniumGeometry.SWEEP_RADIUS));
    }

    @Test
    void placementAndRemovalPacketsPreserveTheClockAndRejectVerticalAxes() {
        var dimension = new ResourceLocation("minecraft", "the_end");
        for (Direction front : Direction.Plane.HORIZONTAL) {
            roundTrip(new MillenniumSyncPacket(dimension, MACHINE, front, 7_000_000_000L));
        }
        roundTrip(new MillenniumSyncPacket(dimension, MACHINE, null, -1L));
        assertThrows(IllegalArgumentException.class, () ->
                roundTrip(new MillenniumSyncPacket(dimension, MACHINE, Direction.UP, 0L)));
    }

    private static void roundTrip(MillenniumSyncPacket packet) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buffer);
            assertEquals(packet, new MillenniumSyncPacket(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }
}
