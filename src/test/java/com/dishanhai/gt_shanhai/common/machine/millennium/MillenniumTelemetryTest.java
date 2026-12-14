package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic.Status;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.IntStream;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumTelemetryTest {
    private static final ResourceLocation WATER = new ResourceLocation("minecraft", "water");
    private static final ResourceLocation IRON = new ResourceLocation("minecraft", "iron_ingot");
    private static final ResourceLocation BUS = new ResourceLocation("gt_shanhai", "millennium_input_bus");
    private static final BlockPos POS = new BlockPos(-4, 80, 99);

    @Test
    void enablingDoesNotMeanRunningAndAConflictingPairIsNotAReceipt() {
        assertEquals("unformed", phase(false, true, Status.WORKING));
        assertEquals("idle", phase(true, true, Status.IDLE));
        assertEquals("working", phase(true, true, Status.WORKING));
        assertEquals("waiting", phase(true, true, Status.WAITING));
        assertEquals("suspended", phase(true, false, Status.SUSPEND));
        assertEquals("pending", phase(true, true, Status.SUSPEND));
        assertEquals("pending", phase(true, false, Status.WORKING));
    }

    @Test
    void zeroAndUnavailableRemainDistinctWithAnInvalidatedStructure() {
        roundTrip(new Snapshot(42, false, false, "unformed", 1, false, null, List.of(),
                -1, -1, -1, null, POS, false, List.of(), false, true), 128);
        roundTrip(new Snapshot(43, true, true, "idle", 0, true, null, List.of(),
                0, 0, 0, null, null, false, List.of(), false, true), 128);
    }

    @Test
    void aFullProgressPaidBatchCanWaitWithEmptyButLockedOutputAndAnotherSelectedMode() {
        var inputs = List.of(new Flow("fluid", WATER, 4_000L, 0), new Flow("item", IRON, 7L, -1));
        var job = new Job(new ResourceLocation("gt_shanhai", "millennium_synthesis/test"), 1,
                100, 100, 0, inputs, List.of(new Flow("fluid", WATER, 2_000L, -1)));
        var port = new Port(POS, BUS, Direction.DOWN, 5, List.of("item_in", "fluid_out"), true,
                List.of(new Slot("item", false, 0, IRON, 7L, 64),
                        new Slot("fluid", true, 0, null, 0, 1L << 35, WATER)),
                -1, -1, -1, -1);
        var state = new Snapshot(5_000_000_000L, true, true, "waiting", 0, true,
                job, List.of(job), 24, 256, 8_388_608L, Component.translatable("gt_shanhai.millennium.ui.readings.waiting"),
                null, false, List.of(port), true, true);
        roundTrip(state, 1024);
    }

    @Test
    void eightLargeNativeBusesRemainBoundedAndKeepSlotPositions() {
        var slots = IntStream.range(0, 100).mapToObj(i ->
                new Slot("item", false, i, i % 2 == 0 ? IRON : null, i % 2 == 0 ? 64 : 0, 64)).toList();
        var ports = IntStream.range(0, 8).mapToObj(i -> new Port(POS.above(i), BUS, Direction.NORTH, 9,
                List.of("item_in"), true, slots, -1, -1, -1, -1)).toList();
        roundTrip(new Snapshot(100, true, false, "suspended", 0, true, null, List.of(),
                0, 0, 0, null, null, false, ports, true, true), 8192);
    }

    private static void roundTrip(Snapshot state, int bound) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MillenniumTelemetry.write(buf, state);
            assertTrue(buf.readableBytes() < bound);
            assertEquals(state, MillenniumTelemetry.read(buf));
            assertEquals(0, buf.readableBytes());
        } finally {
            buf.release();
        }
    }
}
