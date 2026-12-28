package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.network.HelioliftFormation.Bounds;
import com.dishanhai.gt_shanhai.network.HelioliftFormation.Shape;
import com.dishanhai.gt_shanhai.network.HelioliftFormation.Update;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.ResourceLocationException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** Exercise the production wire types without bringing up the Forge channel or a client level. */
class HelioliftFormationTest {
    private static final ResourceLocation DIMENSION = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "orbit/a");
    private static final BlockPos CENTER = new BlockPos(-257, -32, -16);

    // Protocol v1 ordinals and inclusive block offsets. The eastern GT platform extends
    // beyond the original HLL1 box for the first two sizes.
    private static Stream<Arguments> layouts() {
        return Stream.of(
                Arguments.of(Shape.STANDARD, 1, HelioliftLayout.of(HelioliftLayout.Tier.STANDARD), -63, 65, 63),
                Arguments.of(Shape.AB, 2, HelioliftLayout.of(HelioliftLayout.Tier.AB), -77, 78, 72),
                Arguments.of(Shape.O, 3, HelioliftLayout.of(HelioliftLayout.Tier.O), -92, 92, 86),
                Arguments.of(Shape.UNIFIED, 4, HelioliftLayout.unified(), -116, 116, 116),
                Arguments.of(Shape.EXPANDED, 5, HelioliftLayout.expanded(), -116, 116, 116));
    }

    @ParameterizedTest @MethodSource("layouts")
    void formationAndWithdrawalAddressTheSameStar(Shape shape, int id, HelioliftLayout layout) {
        assertEquals(shape, Shape.of(layout));
        var formed = roundTrip(new Update(DIMENSION, CENTER, Shape.of(layout)), id);
        assertSame(layout, formed.shape().layout());
        var removed = roundTrip(new Update(formed.dimension(), formed.center(), Shape.NONE), 0);
        assertEquals(formed.center(), removed.center());
        assertEquals(formed.dimension(), removed.dimension());
        assertNull(removed.shape().layout());
    }

    private static Update roundTrip(Update update, int id) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            update.write(buf);
            assertEquals(update.dimension().toString(), buf.readUtf());
            assertEquals(update.center().asLong(), buf.readLong());
            assertEquals(id, buf.readVarInt());
            assertFalse(buf.isReadable());
            buf.readerIndex(0);
            var decoded = Update.read(buf);
            assertEquals(update, decoded);
            assertFalse(buf.isReadable());
            return decoded;
        } finally {
            buf.release();
        }
    }

    @ParameterizedTest @MethodSource("layouts")
    void watchesEveryEdgeChunkIncludingTheEasternPlatform(Shape shape, int id, HelioliftLayout layout,
                                                          int west, int east, int zRadius) {
        for (int edge : new int[]{-17, -16, -1, 0, 15, 16}) {
            var center = new BlockPos(edge - east, 76, edge - zRadius);
            var bounds = Bounds.of(center, layout);
            int left = Math.floorDiv(center.getX() + west, 16);
            int top = Math.floorDiv(center.getZ() - zRadius, 16);
            int last = Math.floorDiv(edge, 16);
            assertEquals(new Bounds(left, top, last, last), bounds);
            assertTrue(bounds.contains(new ChunkPos(left, top)));
            assertTrue(bounds.contains(new ChunkPos(last, last)));
            assertTrue(bounds.contains(new ChunkPos(center.offset(layout.controller()))));
            assertTrue(bounds.contains(new ChunkPos(center.offset(layout.anchor()))));
            assertFalse(bounds.contains(new ChunkPos(left - 1, last)));
            assertFalse(bounds.contains(new ChunkPos(left, top - 1)));
            assertFalse(bounds.contains(new ChunkPos(last + 1, top)));
            assertFalse(bounds.contains(new ChunkPos(last, last + 1)));
        }
    }

    @Test void freezesMutableCoordinatesAndRejectsAliasedOrOutOfWorldPositions() {
        var cursor = new BlockPos.MutableBlockPos(-30_000_000, -2048, 30_000_000);
        var first = new Update(DIMENSION, cursor, Shape.NONE);
        cursor.set(30_000_000, 2047, -30_000_000);
        assertEquals(new BlockPos(-30_000_000, -2048, 30_000_000), roundTrip(first, 0).center());
        roundTrip(new Update(DIMENSION, cursor, Shape.NONE), 0);
        for (int outside : new int[]{Integer.MIN_VALUE, -30_000_001, 30_000_001, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> new Update(DIMENSION,
                    new BlockPos(outside, 0, 0), Shape.O));
            assertThrows(IllegalArgumentException.class, () -> new Update(DIMENSION,
                    new BlockPos(0, 0, outside), Shape.O));
        }
        for (int y : new int[]{-2049, 2048}) {
            assertThrows(IllegalArgumentException.class, () -> new Update(DIMENSION,
                    new BlockPos(0, y, 0), Shape.NONE));
        }
    }

    @Test void rejectsTruncationSuffixesUnknownShapesAndInvalidPackedCenters() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            new Update(DIMENSION, CENTER, Shape.EXPANDED).write(buf);
            for (int length = 0; length < buf.writerIndex(); length++) {
                var partial = new FriendlyByteBuf(buf.slice(0, length));
                assertRejected(partial, "prefix length " + length);
            }
            buf.writeByte(0);
            assertThrows(IllegalArgumentException.class, () -> Update.read(buf));
            for (int id : new int[]{-1, 6, 255}) {
                buf.clear();
                buf.writeResourceLocation(DIMENSION).writeBlockPos(CENTER).writeVarInt(id);
                assertRejected(buf, "unknown shape " + id);
            }
            buf.clear();
            buf.writeResourceLocation(DIMENSION).writeBlockPos(new BlockPos(0, 20, -30_000_001)).writeVarInt(0);
            assertThrows(IllegalArgumentException.class, () -> Update.read(buf));
        } finally {
            buf.release();
        }
    }

    private static void assertRejected(FriendlyByteBuf input, String description) {
        // A truncated Minecraft field and an invalid value within a complete frame are
        // reported by different layers of FriendlyByteBuf and the formation decoder.
        var failure = assertThrows(RuntimeException.class, () -> Update.read(input), description);
        assertTrue(failure instanceof IndexOutOfBoundsException || failure instanceof DecoderException
                || failure instanceof IllegalArgumentException, failure::toString);
    }

    @Test void rejectsMalformedAndOversizedDimensionKeys() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buf.writeUtf("bad key:orbit").writeBlockPos(CENTER).writeVarInt(1);
            assertThrows(ResourceLocationException.class, () -> Update.read(buf));
            buf.clear();
            buf.writeVarInt(Integer.MAX_VALUE);
            assertThrows(DecoderException.class, () -> Update.read(buf));
        } finally {
            buf.release();
        }
    }
}
