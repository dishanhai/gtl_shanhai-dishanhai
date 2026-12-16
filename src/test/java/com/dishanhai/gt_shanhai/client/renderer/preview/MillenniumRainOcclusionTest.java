package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MillenniumRainOcclusionTest {
    private static final int Y = 120;
    private static final long START = 90_000_000;
    private final MillenniumRainOcclusion rain = new MillenniumRainOcclusion();
    private final MillenniumWorld.Installation site = site(0, Y, 0, Direction.EAST);

    private static MillenniumWorld.Installation site(int x, int y, int z, Direction front) {
        return new MillenniumWorld.Installation(new BlockPos(x, y, z).relative(front,
                MillenniumGeometry.CONTROLLER_OFFSET), front, START);
    }

    @Test
    void cageCapsRainThroughOpenShellsAndNeverLowersTheTerrain() {
        // At this phase every plate misses the centre column. Rain reaches the sphere.
        rain.prepare(List.of(site), START + 18, 0, Y + 24, 0);
        assertEquals(Y + 25, rain.clip(0, 0, Y + 14, Y + 34));
        assertEquals(Y + 28, rain.clip(0, 0, Y + 28, Y + 34));
        rain.prepare(List.of(site), START + 18, 0, Y - 12, 0);
        for (int z = -10; z <= 10; z++) for (int x = -10; x <= 10; x++) {
            assertEquals(Y - 2, rain.clip(x, z, Y - 22, Y - 2));
        }
    }

    @Test
    void movingShellClosesAndReopensTheSameColumn() {
        var sites = List.of(site);
        rain.prepare(sites, START, 95, 190, 0);
        assertEquals(180, rain.clip(95, 0, 180, 200));
        rain.prepare(sites, START + 300, 95, 190, 0);
        int roof = rain.clip(95, 0, 180, 200);
        assertTrue(roof >= 191 && roof <= 195);
        rain.prepare(sites, START + 300, 95, 190, 0);
        assertEquals(roof, rain.clip(95, 0, 180, 200));
        rain.prepare(sites, START + 800, 95, 190, 0);
        assertEquals(180, rain.clip(95, 0, 180, 200));
    }

    @Test
    void stabilizerProngCatchesRainBeyondTheCageWithoutFillingItsGaps() {
        rain.prepare(List.of(site), START, 26, Y, 0);
        assertEquals(122, rain.clip(25, 2, 110, 130));
        assertEquals(110, rain.clip(25, 3, 110, 130));
        assertEquals(110, rain.clip(26, 2, 110, 130));
    }

    @Test
    void futureSitesAndSitesOutsideTheRenderSphereDoNotBlockRain() {
        var sites = List.of(site);
        rain.prepare(sites, START - .25, 0, Y, 0);
        assertEquals(Y - 10, rain.clip(0, 0, Y - 10, Y + 10));
        rain.prepare(sites, START, .5, Y + .5 - 512, .5);
        assertEquals(Y - 502, rain.clip(0, 0, Y - 522, Y - 502));
        rain.prepare(sites, START, 1.5, Y + .5 - 512, .5);
        assertEquals(Y - 522, rain.clip(0, 0, Y - 522, Y - 502));
        rain.prepare(sites, START, .5, Y + 135, .5);
        assertEquals(Y + 125, rain.clip(0, 0, Y + 125, Y + 145));
    }

    @Test
    void rotorSlitsAndBothEdgesOfTheUpperLatitudeRemainOpen() {
        var sites = List.of(site);
        rain.prepare(sites, START, -135, Y, 0);
        assertEquals(110, rain.clip(-135, 0, 110, 130));
        rain.prepare(sites, START + 15, -135, Y, 0);
        assertEquals(122, rain.clip(-135, 0, 110, 130));
        assertEquals(122, rain.clip(-144, 0, 110, 130));
        assertEquals(110, rain.clip(-130, 0, 110, 130));
        rain.prepare(sites, START, 120, 160, 0);
        assertEquals(150, rain.clip(118, 0, 150, 170));
        for (int x = 119; x <= 121; x++) assertEquals(164, rain.clip(x, 0, 150, 170));
        assertEquals(150, rain.clip(122, 0, 150, 170));
    }

    @Test
    void highestSiteWinsAndRemovedOrDistantSitesLeaveNoMask() {
        int x = 21_000_001, z = -20_000_011;
        var lower = site(x, Y - 40, z, Direction.SOUTH);
        var upper = site(x, Y, z, Direction.SOUTH);
        rain.prepare(List.of(upper, lower), START + 15, x, Y, z - 135);
        assertEquals(122, rain.clip(x, z - 135, 110, 130));
        rain.prepare(List.of(site), START + 15, x, Y, z - 135);
        assertEquals(110, rain.clip(x, z - 135, 110, 130));
        rain.prepare(List.of(upper), START + 15, x, Y, z - 135);
        assertEquals(122, rain.clip(x, z - 135, 110, 130));
        rain.prepare(List.of(), START + 15, x, Y, z - 135);
        assertEquals(110, rain.clip(x, z - 135, 110, 130));
    }
}
