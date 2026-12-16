package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Function;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumRain.Exposure.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumRainTest {
    private static final MillenniumWorld.Installation SITE = site(Direction.EAST, 0);
    private static final Vec3 ABOVE = SITE.center().add(0, 150, 0);
    private final MillenniumRain weather = new MillenniumRain();

    private static MillenniumWorld.Installation site(Direction front, long start) {
        var controller = new BlockPos(0, 120, 0).relative(front, MillenniumGeometry.CONTROLLER_OFFSET);
        return new MillenniumWorld.Installation(controller, front, start);
    }

    @Test
    void loadedMainRingCanGetRainWithTheCenterChunkMissing() {
        var eye = SITE.center().add(0, 5, 137);
        weather.update(List.of(SITE), eye, 80, .75f,
                pos -> pos.getZ() >= 128 ? RAIN : UNLOADED);
        var cycle = weather.cycle(SITE, 80, false);
        assertEquals(.75f, cycle.ring().x);
        assertTrue(cycle.ring().y > 0);
        assertEquals(0, cycle.ring().z);
        assertEquals(0, cycle.shell().x);
        assertEquals(0, cycle.shell().w);
    }

    @Test
    void dockOpeningUsesARealSocketInEveryHeading() {
        for (var front : List.of(Direction.NORTH, Direction.WEST, Direction.SOUTH, Direction.EAST)) {
            var site = site(front, 0);
            var eye = Vec3.atCenterOf(site.controller());
            weather.update(List.of(site), eye, 10, 1, pos -> {
                int ahead = pos.getX() * front.getStepX() + pos.getZ() * front.getStepZ();
                int right = pos.getZ() * front.getStepX() - pos.getX() * front.getStepZ();
                return ahead > 125 && Math.abs(right) > 13 && Math.abs(right) < 30 ? RAIN : DRY;
            });
            assertEquals(1, weather.cycle(site, 10, false).ring().x);
        }
    }

    @Test
    void highSnowAndLowRoofLeaveMiddleLayersInTheRain() {
        weather.update(List.of(SITE), ABOVE, 10, 1, pos -> pos.getY() > 210 || pos.getY() < 160 ? DRY : RAIN);
        var cycle = weather.cycle(SITE, 10, false);
        assertEquals(0, cycle.shell().x);
        assertEquals(0, cycle.shell().w);
        assertEquals(1, cycle.inner().x);
        assertEquals(1, cycle.inner().z);
        assertEquals(0, cycle.ring().x);
        assertEquals(1, cycle.ring().z);
    }

    @Test
    void aLoadedDrySectorDoesNotBorrowRainOrStandingWaterFromAcrossTheRing() {
        Function<BlockPos, MillenniumRain.Exposure> climate = pos -> pos.getZ() > 125 ? RAIN : DRY;
        var south = SITE.center().add(0, 2, 136);
        var north = SITE.center().add(0, 2, -136);
        weather.update(List.of(SITE), south, 1, 1, climate);
        weather.update(List.of(SITE), north, 120, 1, climate);
        var dry = weather.cycle(SITE, 120, false);
        assertEquals(0, dry.ring().x);
        assertEquals(0, dry.ring().y);
        weather.update(List.of(SITE), south, 121, 1, climate);
        assertEquals(1, weather.cycle(SITE, 121, false).ring().y);
    }

    @Test
    void resyncDoesNotEraseOrDoubleCountWaterOnTheSameLevel() {
        var sites = List.of(SITE);
        weather.update(sites, ABOVE, 2000, 1, pos -> RAIN);
        weather.update(sites, ABOVE, 2119, 1, pos -> RAIN);
        weather.update(sites, ABOVE, 2179, 0, pos -> DRY);
        for (int tick : new int[]{2177, 2178, 2179}) {
            weather.update(sites, ABOVE, tick, 0, pos -> DRY);
            var film = weather.cycle(SITE, tick, false);
            assertNotNull(film);
            assertEquals(.75f, film.shell().y, 1e-5f);
            assertEquals(.75f, film.ring().y, 1e-5f);
        }
        weather.update(sites, ABOVE, 2239, 0, pos -> DRY);
        assertEquals(.5f, weather.cycle(SITE, 2239, false).ring().y, 1e-5f);
        weather.reset();
        assertNull(weather.cycle(SITE, 2239, false));
    }

    @Test
    void correctedRotorClockPreservesWaterUntilItDrainsOrTheSiteDisappears() {
        for (int tick = 2000; tick < 2120; tick++) {
            var replacement = site(Direction.EAST, tick - (tick % 2 == 0 ? 161 : 1301));
            weather.update(List.of(replacement), ABOVE, tick, 1, pos -> RAIN);
        }
        assertEquals(1, weather.cycle(SITE, 2119, true).shell().y, .00001f);
        assertEquals(0, weather.cycle(SITE, 2119, true).shell().z);
        weather.update(List.of(SITE), ABOVE, 2119, 1, pos -> RAIN);
        weather.update(List.of(SITE), ABOVE, 2239, 0, pos -> fail("No terrain queries in dry weather"));
        var half = weather.cycle(SITE, 2239, false);
        assertEquals(.5, half.shell().y, .00001);
        assertEquals(0, half.shell().x);
        assertEquals(0, half.shell().w);
        weather.update(List.of(SITE), ABOVE, 2359, 0, pos -> DRY);
        assertNull(weather.cycle(SITE, 2359, false));
        weather.update(List.of(SITE), ABOVE, 2360, 1, pos -> RAIN);
        weather.update(List.of(), ABOVE, 2360, 1, pos -> RAIN);
        assertNull(weather.cycle(SITE, 2360, false));
    }
}
