package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import io.netty.buffer.Unpooled;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MillenniumOrderFrameTest {
    @Test void clientCanNameStageAndApprovedPlanButCannotPassQuantities() {
        var token = UUID.randomUUID();
        assertTrue(MillenniumTelemetry.validBuild(MillenniumBuildOrders.PREVIEW, 2, null));
        assertTrue(MillenniumTelemetry.validBuild(MillenniumBuildOrders.SUBMIT, 2, token));
        assertTrue(MillenniumTelemetry.validBuild(MillenniumBuildOrders.CREATIVE, 6, null));
        assertFalse(MillenniumTelemetry.validBuild(MillenniumBuildOrders.SUBMIT, 2, null));
        assertFalse(MillenniumTelemetry.validBuild(MillenniumBuildOrders.PREVIEW, 2, token));
        assertFalse(MillenniumTelemetry.validBuild(MillenniumBuildOrders.PREVIEW, 5, null));
        assertFalse(MillenniumTelemetry.validBuild(MillenniumBuildOrders.CREATIVE, 0, null));
        assertFalse(MillenniumTelemetry.validBuild(7, 2, null));
    }

    @Test void boundedServerReadbackPreservesReviewedRowsAndPlanFence() {
        var rows = List.<Component>of(Component.literal("Frame X 6287"), Component.literal("Authorised grid"));
        assertTrue(MillenniumOrderFrame.fits(rows));
        assertFalse(MillenniumOrderFrame.fits(Collections.nCopies(65, Component.empty())));
        assertFalse(MillenniumOrderFrame.fits(List.of(Component.literal("x".repeat(550)))));
        var frame = new MillenniumOrderFrame(2, "offer", UUID.randomUUID(), 1, 2, rows, List.of(), List.of());
        var bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            frame.write(bytes);
            assertEquals(frame, MillenniumOrderFrame.read(bytes));
            assertEquals(0, bytes.readableBytes());
        } finally { bytes.release(); }
    }

    @Test void perMenuSequenceRejectsRepeatedAndDelayedActionsBeforeCallingAnyService() {
        var orders = new MillenniumBuildOrders(null, unused -> fail());
        assertFalse(orders.accept(0));
        assertTrue(orders.accept(1));
        assertFalse(orders.accept(1));
        assertTrue(orders.accept(4));
        assertFalse(orders.accept(3));
        assertFalse(orders.accept(4));
    }

    @Test void shortagesStayBoundToActualPhaseAndSaturateEachObservedSource() {
        assertTrue(MillenniumBuildQuote.eligible(1, 2));
        assertTrue(MillenniumBuildQuote.eligible(1, 4));
        assertFalse(MillenniumBuildQuote.eligible(2, 2));
        assertFalse(MillenniumBuildQuote.eligible(4, 6));
        assertEquals(6_287, MillenniumBuildQuote.residual(6_287, 0));
        assertEquals(5_287, MillenniumBuildQuote.residual(6_287, 1_000));
        assertEquals(0, MillenniumBuildQuote.residual(5_287, Long.MAX_VALUE));
        assertEquals(6_287, MillenniumBuildQuote.residual(6_287, -1));
        long once = MillenniumBuildQuote.residual(6_287, 80); // physical inputs first
        once = MillenniumBuildQuote.residual(once, 4_000); // available in authorized network
        assertEquals(157, MillenniumBuildQuote.residual(once, 2_050)); // standalone pending outputs
    }
}
