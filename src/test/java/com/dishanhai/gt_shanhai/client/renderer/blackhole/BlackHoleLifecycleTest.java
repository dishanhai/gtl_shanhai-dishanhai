package com.dishanhai.gt_shanhai.client.renderer.blackhole;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BlackHoleLifecycleTest {
    private final Object world = new Object();

    @AfterEach
    void reset() {
        BlackHoleTuning.setCenter(null);
        BlackHoleTuning.setHostKerrSpin(20);
    }

    private void feed(long controller, double z, float radius, boolean lens, int spin) {
        BlackHoleTuning.setHostRadiusBlocks(radius);
        BlackHoleTuning.setHostLensEnabled(lens);
        BlackHoleTuning.setHostCenter(world, controller, new double[]{0, 64, z});
        BlackHoleTuning.setHostKerrSpin(spin);
    }

    private void finish(Object level) {
        BlackHoleTuning.finishHostFrame(level, 0, 64, 0, 0, 0, 1);
    }

    @Test
    void nearestForwardHostKeepsAllItsOpticsRegardlessOfSubmissionOrder() {
        for (boolean reverse : new boolean[]{false, true}) {
            BlackHoleTuning.beginHostFrame(world);
            if (reverse) feed(9, 32, 8, false, 75);
            feed(5, 16, 3, true, 30);
            if (!reverse) feed(9, 32, 8, false, 75);
            feed(2, -4, 1, false, 60);
            // An unrelated unformed controller clears the last global center during its own callback.
            BlackHoleTuning.clearHostCenter();
            finish(world);
            assertEquals(5, BlackHoleTuning.hostCenterControllerPos());
            assertArrayEquals(new double[]{0, 64, 16}, BlackHoleTuning.centerOverride());
            assertEquals(3f, BlackHoleTuning.hostRadiusBlocks());
            assertEquals(Boolean.TRUE, BlackHoleTuning.hostLensEnabled());
            assertEquals(BlackHoleLensSpec.kerrParameters(BlackHoleLensSpec.KERR_SPIN + 10 * .003),
                    BlackHoleTuning.kerrParameters());
        }
    }

    @Test
    void equalDistanceUsesControllerAndAWithdrawnCandidateCannotReturn() {
        for (boolean remove : new boolean[]{false, true}) {
            BlackHoleTuning.beginHostFrame(world);
            feed(1, 16, 2, true, 20);
            feed(17, 16, 7, false, 20);
            BlackHoleTuning.clearHostCenter(new Object(), 1);
            if (remove) BlackHoleTuning.clearHostCenter(world, 1);
            finish(world);
            assertEquals(remove ? 17 : 1, BlackHoleTuning.hostCenterControllerPos());
            assertEquals(remove ? 7f : 2f, BlackHoleTuning.hostRadiusBlocks());
        }
    }

    @Test
    void staleFrameCannotCrossWorldOrPersistThroughAnEmptyFrame() {
        BlackHoleTuning.beginHostFrame(world);
        feed(4, 12, 3, true, 20);
        finish(new Object());
        assertFalse(BlackHoleTuning.hasHostCenter());
        BlackHoleTuning.beginHostFrame(world);
        feed(4, 12, 3, true, 20);
        finish(world);
        assertTrue(BlackHoleTuning.hasHostCenter());
        BlackHoleTuning.beginHostFrame(world);
        finish(world);
        assertFalse(BlackHoleTuning.hasHostCenter());
        assertFalse(BlackHoleTuning.hasHostRadiusBlocks());
        assertFalse(BlackHoleTuning.hasHostLensEnabled());
    }

    @Test
    void manualTakeoverDropsPendingOpticsAtIdenticalCoordinates() {
        BlackHoleTuning.beginHostFrame(world);
        feed(4, 12, 3, true, 20);
        double[] manual = {0, 64, 12};
        BlackHoleTuning.setCenter(manual);
        finish(world);
        assertArrayEquals(manual, BlackHoleTuning.centerOverride());
        assertFalse(BlackHoleTuning.hasHostCenter());
        assertFalse(BlackHoleTuning.hasHostRadiusBlocks());
        assertFalse(BlackHoleTuning.hasHostLensEnabled());
    }

    @Test
    void failedTextureSetupReclaimsOnlyUncommittedNamesExactlyOnce() {
        var deleted = new ArrayList<Integer>();
        assertThrows(IllegalStateException.class, () -> new PendingTexture(0, deleted::add));
        assertThrows(IllegalArgumentException.class, () -> {
            try (var candidate = new PendingTexture(11, deleted::add)) {
                assertEquals(11, candidate.id());
                throw new IllegalArgumentException("simulated attachment failure");
            }
        });
        try (var adopted = new PendingTexture(12, deleted::add)) {
            assertEquals(12, adopted.commit());
        }
        var rejected = new PendingTexture(13, deleted::add);
        rejected.close();
        rejected.close();
        assertEquals(List.of(11, 13), deleted);
    }
}
