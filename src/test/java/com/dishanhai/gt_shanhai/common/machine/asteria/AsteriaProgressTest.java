package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic.Status;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaProgress.*;
import static org.junit.jupiter.api.Assertions.*;

class AsteriaProgressTest {
    @Test
    void anEmptyPanelCannotAdmitOrResumeARecipeAfterHatchRemoval() {
        assertFalse(powered(0, 0));
        assertFalse(powered(0, 2_097_152));
        assertFalse(powered(2_097_152, 8_388_608));
        assertTrue(powered(8_388_608, 8_388_608));
        assertTrue(powered(8_388_608, 2_097_152));
        assertFalse(powered(8_388_608, -1));
    }

    @Test
    void sharesRealTicksWithoutQuantizingOrRunningAnIdleController() {
        assertFalse(working(true, Status.WORKING, 0, 0));
        for (int ticks : new int[]{0, 1, 100, 123_456_789, Integer.MAX_VALUE - 1}) {
            assertEquals(ticks, progress(ticks, Integer.MAX_VALUE));
            assertTrue(working(true, Status.WORKING, ticks, Integer.MAX_VALUE));
        }
    }

    @Test
    void waitingAndSuspensionKeepThePaidWorkButStopMining() {
        assertFalse(working(false, Status.WORKING, 197, 320));
        assertFalse(working(true, Status.SUSPEND, 197, 320));
        assertFalse(working(true, Status.WAITING, 197, 320));
        assertFalse(working(true, Status.IDLE, 197, 320));
        assertEquals(197, progress(197, 320));
        assertTrue(working(true, Status.WORKING, 197, 320));
    }

    @Test
    void aFullBatchWaitingForSpaceAndTheNextAdmissionAreDistinct() {
        assertFalse(working(true, Status.WAITING, 320, 320));
        assertFalse(working(true, Status.WORKING, 320, 320));
        assertEquals(320, progress(320, 320));
        assertEquals(0, progress(0, 640));
        assertTrue(working(true, Status.WORKING, 0, 640));
    }

    @Test
    void invalidDurationsAndOutOfRangeTicksDoNotWrap() {
        assertEquals(0, progress(80, -1));
        assertEquals(0, progress(80, 0));
        assertFalse(working(true, Status.WORKING, -1, 30));
        assertEquals(0, progress(-1, 30));
        assertEquals(30, progress(Integer.MAX_VALUE, 30));
    }

    @Test
    void onlyAcceptedWorkTicksAdvanceTheContinuousClock() {
        assertTrue(advanced(Status.WORKING, 0, 1));
        assertTrue(advanced(Status.WORKING, 319, 320));
        assertFalse(advanced(Status.WORKING, 320, 0));
        assertFalse(advanced(Status.WORKING, 20, 20));
        assertFalse(advanced(Status.WORKING, 20, 25));
        assertFalse(advanced(Status.WAITING, 10, 8));
        assertFalse(advanced(Status.WAITING, 0, 1));
        assertFalse(advanced(Status.SUSPEND, 22, 23));
    }
}
