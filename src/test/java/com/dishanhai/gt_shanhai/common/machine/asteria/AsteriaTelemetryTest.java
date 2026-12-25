package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic.Status;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Collections;

import static com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaTelemetry.*;
import static org.junit.jupiter.api.Assertions.*;

class AsteriaTelemetryTest {
    private static final ResourceLocation RECIPE = new ResourceLocation("gt_shanhai", "asteria_mining/platinum_core");

    @Test
    void receiptsAreNewestFirstAndSurviveReloadWithoutInventingLegacyHistory() {
        var saved = new CompoundTag();
        assertTrue(Receipt.load(null).isEmpty());
        assertTrue(Receipt.load(saved).isEmpty());
        for (int i = 1; i <= 12; i++) {
            var previous = saved;
            saved = new Receipt(i, RECIPE, 0, 480, 8_388_608L).prependTo(previous);
            assertEquals(Math.min(8, i - 1), Receipt.load(previous).size());
        }
        var history = Receipt.load(saved.copy());
        assertEquals(List.of(12L, 11L, 10L, 9L, 8L, 7L, 6L, 5L), history.stream().map(Receipt::tick).toList());
        assertEquals(new Receipt(12, RECIPE, 0, 480, 8_388_608L), history.get(0));
    }

    @Test
    void malformedHistoryNeverBecomesAnAcknowledgement() {
        var saved = new CompoundTag();
        for (int i = 0; i < 7; i++) saved = new Receipt(i, RECIPE, 1, 45, 1L << 38).prependTo(saved);
        var rows = saved.getList("Batches", Tag.TAG_COMPOUND);
        rows.getCompound(0).remove("Tick");
        rows.getCompound(1).putByte("Mode", (byte) 7);
        rows.getCompound(2).putString("Recipe", "gt:BAD");
        rows.getCompound(3).putInt("Duration", 0);
        rows.getCompound(4).putLong("EUt", -1);
        rows.getCompound(5).putString("Recipe", "gt:" + "x".repeat(300));
        assertEquals(List.of(new Receipt(0, RECIPE, 1, 45, 1L << 38)), Receipt.load(saved));
    }

    @Test
    void requestContainsOnlySequenceRevisionAndAClosedOperation() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (int op = 0; op < 6 + AsteriaResearch.NODES.size(); op++) {
                var command = new Request(op + 1, 5, op);
                command.write(buf);
                assertEquals(command, Request.read(buf));
                assertFalse(buf.isReadable());
            }
            for (var bad : List.of(new Request(0, 2, 1), new Request(1, -5, 1),
                    new Request(1, 2, 6 + AsteriaResearch.NODES.size()), new Request(1, 2, 255))) {
                bad.write(buf);
                assertNull(Request.read(buf));
            }
            buf.writeLong(1);
            assertNull(Request.read(buf));
            buf.writeShort(1);
            assertNull(Request.read(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    void afterRequiresAPaidBatchAndAChainedBatchInvalidatesThePreviousDecision() {
        var paid = new Controls(true, true, false, true, 0, 222);
        assertTrue(paid.allows("after"));
        assertTrue(paid.allows("pause"));
        assertTrue(paid.allows("miner"));
        assertFalse(paid.allows("core"));
        assertFalse(paid.allows("resume"));
        assertFalse(paid.allows("cancel"));
        assertFalse(paid.allows("unknown"));
        assertNotEquals(paid, new Controls(true, true, false, true, 0, 542));
        assertFalse(new Controls(true, true, false, false, 0, 222).allows("after"));
        assertFalse(new Controls(false, true, false, true, 0, 222).allows("after"));
        var pending = new Controls(true, false, true, true, 1, 222);
        assertFalse(pending.allows("after"));
        assertTrue(pending.allows("resume"));
        assertTrue(pending.allows("cancel"));
        assertTrue(pending.allows("core"));
    }

    @Test
    void unformedDoesNotReportAWorkingMachineOrDiscardTheFirstMissingChunk() {
        assertEquals("unformed", phase(false, Status.WORKING));
        assertEquals("working", phase(true, Status.WORKING));
        assertEquals("idle", phase(true, Status.IDLE));
        assertEquals("suspended", phase(true, Status.SUSPEND));
        assertEquals("waiting", phase(true, Status.WAITING));
        var snapshot = new Snapshot(100, false, true, false, false, "unformed", 1, Direction.EAST,
                800L, -1, null, null, List.of(), List.of(), 0, false,
                8_192, 210, new BlockPos(63, 46, -5), true, new Parallel(0, 1, 0, 0, 0));
        roundTrip(snapshot, true);
    }

    @Test
    void rejectOversizedWireHistoryInsteadOfTreatingItAsLocalDeliveries() {
        var history = Collections.nCopies(9, new Receipt(324, RECIPE, 0, 480, 8_388_608));
        var state = new Snapshot(345, true, true, false, false, "idle", 0, Direction.WEST, 480, 8_388_608,
                null, null, List.of(), history, 0, false, AsteriaLayout.SHELL, 210, null, false, new Parallel(0, 1, 0, 0, 0));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            AsteriaTelemetry.write(buf, state, true);
            assertThrows(DecoderException.class, () -> AsteriaTelemetry.read(buf, List.of()));
        } finally {
            buf.release();
        }
    }

    @Test
    void paidModeSurvivesNextModeSelectionAndFullProgressStillHasNoDelivery() {
        var item = new ResourceLocation("gtceu", "programmed_circuit");
        var job = new Job(RECIPE, 0, 480, 480, 8_388_608,
                List.of(new Flow("item", item, 1, false, 5),
                        new Flow("fluid", new ResourceLocation("gtceu", "lubricant"), 4_000, true)),
                List.of(new Flow("item", new ResourceLocation("gtceu", "raw_platinum"), 1L << 33, true)));
        var state = new Snapshot(5_000_000_000L, true, true, true, true, "waiting", 1, Direction.SOUTH,
                32_485L, 8_388_608L, Component.translatable("gt_shanhai.multiblock.asteria.output_full"), job,
                List.of(job), List.of(new Receipt(4_999_999_000L, RECIPE, 0, 480, 8_388_608)),
                4, true, AsteriaLayout.SHELL, 210, null, false,
                new Parallel(64, 16, Long.MAX_VALUE, Long.MAX_VALUE / 2, Long.MAX_VALUE - 1));
        assertEquals(Long.MAX_VALUE / 2, state.parallel().capacity());
        assertTrue(roundTrip(state, true) > roundTrip(state, false));
    }

    private static int roundTrip(Snapshot state, boolean sendCatalog) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            AsteriaTelemetry.write(buf, state, sendCatalog);
            int bytes = buf.readableBytes();
            assertTrue(bytes < 1024);
            assertEquals(state, AsteriaTelemetry.read(buf, sendCatalog ? List.of() : state.recipes()));
            assertFalse(buf.isReadable());
            return bytes;
        } finally {
            buf.release();
        }
    }
}
