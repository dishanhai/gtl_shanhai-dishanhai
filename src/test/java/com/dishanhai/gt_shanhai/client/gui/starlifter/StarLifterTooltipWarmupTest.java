package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.client.gui.chaos.ChaosWorkbenchScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StarLifterTooltipWarmupTest {
    @Test
    void chaosResizesNeverPrimeOrRewindAnInventoryInProgress() {
        var cursor = new StarLifterTooltip.LayoutWarmup();
        assertSame(StarLifterTooltipProfile.CONTROLLER, cursor.next(InventoryScreen.class, 720, 450));
        for (int width : new int[] {720, 320, 500, 720, 320}) {
            for (int frame = 0; frame < 20; ++frame) {
                assertNull(cursor.next(ChaosWorkbenchScreen.class, width, width == 320 ? 240 : 450));
            }
        }
        assertSame(StarLifterTooltipProfile.BEAM, cursor.next(InventoryScreen.class, 720, 450));
    }

    @Test
    void returningWithNewGeometryWarmsEachProfileExactlyOnce() {
        var cursor = new StarLifterTooltip.LayoutWarmup();
        cursor.next(InventoryScreen.class, 720, 450);
        assertNull(cursor.next(ChaosWorkbenchScreen.class, 320, 240));
        for (var profile : StarLifterTooltipProfile.values()) {
            assertSame(profile, cursor.next(InventoryScreen.class, 320, 240));
        }
        assertNull(cursor.next(InventoryScreen.class, 320, 240));
        assertNull(cursor.next(ChaosWorkbenchScreen.class, 720, 450));
        assertNull(cursor.next(InventoryScreen.class, 320, 240));
    }

    @Test
    void reloadRestartsTheCursorOnlyOnEligibleFrames() {
        var cursor = new StarLifterTooltip.LayoutWarmup();
        cursor.next(InventoryScreen.class, 320, 240);
        cursor.reset();
        assertNull(cursor.next(ChaosWorkbenchScreen.class, 320, 240));
        assertNull(cursor.next(InventoryScreen.class, 71, 240));
        assertNull(cursor.next(InventoryScreen.class, 320, 103));
        assertSame(StarLifterTooltipProfile.CONTROLLER, cursor.next(InventoryScreen.class, 320, 240));
    }
}
