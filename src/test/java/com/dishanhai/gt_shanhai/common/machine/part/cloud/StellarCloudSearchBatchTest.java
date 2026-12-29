package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudSearch.*;
import static org.junit.jupiter.api.Assertions.*;

class StellarCloudSearchBatchTest {
    @Test
    void namesKeepTheirTranslationKeysAndOrderUntilTheClientMatchesThem() {
        var item = Component.translatable("item.minecraft.iron_ingot");
        var batch = new Batch(1L << 40, "td", List.of(item, Component.literal("铁锭"), item));
        assertEquals(batch, roundTrip(batch));
    }

    @Test
    void fullPinyinInitialsAndLiteralQueriesKeepAllMatchingPositions() {
        List<Component> names = List.of(Component.literal("铁锭"), Component.literal("铁钉"),
                Component.literal("金锭"), Component.literal("铁锭"));
        for (String query : List.of("tieding", "TD", "TieDing")) {
            assertEquals(new Answer(7, 0b1011), match(roundTrip(new Batch(7, query, names))), query);
        }
        assertEquals(new Answer(8, 0b1001), match(new Batch(8, "铁锭", names)));
        assertEquals(new Answer(9, 0), match(new Batch(9, "chilun", names)));
    }

    @Test
    void lastOfSixtyFourNamesSurvivesTheSignedLongRoundTrip() {
        var names = new ArrayList<Component>(Collections.nCopies(64, Component.literal("铁锭")));
        names.set(63, Component.literal("齿轮"));
        var answer = match(roundTrip(new Batch(Long.MAX_VALUE, "chilun", names)));
        assertEquals(new Answer(Long.MAX_VALUE, Long.MIN_VALUE), answer);
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        try {
            writeAnswer(wire, answer);
            assertEquals(2 * Long.BYTES, wire.readableBytes());
            assertEquals(answer, readAnswer(wire));
            assertFalse(wire.isReadable());
        } finally {
            wire.release();
        }
    }

    @Test
    void neitherDirectionAcceptsNonpositiveBatchIds() {
        for (long id : new long[]{0, -1}) {
            reject(IllegalArgumentException.class, id, "td", 1, List.of("\"铁锭\""));
            var wire = new FriendlyByteBuf(Unpooled.buffer());
            try {
                wire.writeLong(id);
                wire.writeLong(1);
                assertThrows(IllegalArgumentException.class, () -> readAnswer(wire));
            } finally {
                wire.release();
            }
        }
    }

    @Test
    void invalidCountsNullNamesAndOversizedFieldsAreRejectedAtDecode() {
        for (int count : new int[]{-1, 0, 65}) {
            reject(IllegalArgumentException.class, 1, "td", count, List.of());
        }
        reject(IllegalArgumentException.class, 1, "td", 1, List.of("null"));
        reject(DecoderException.class, 1, "q".repeat(81), 1, List.of("\"铁锭\""));
        reject(DecoderException.class, 1, "td", 1, List.of("\"" + "铁".repeat(1023) + "\""));
    }

    @Test
    void jsonCharacterBudgetIncludesEveryNameAndAcceptsItsExactLimit() {
        int overhead = Component.Serializer.toJson(Component.literal("")).length();
        var name = Component.literal("铁".repeat(1024 - overhead));
        String json = Component.Serializer.toJson(name);
        assertEquals(1024, json.length());
        var batch = new Batch(1, "q".repeat(80), Collections.nCopies(8, name));
        assertEquals(batch, roundTrip(batch));
        var oversized = new ArrayList<>(Collections.nCopies(8, json));
        oversized.add("\"锭\"");
        reject(IllegalArgumentException.class, 1, "td", oversized.size(), oversized);
    }

    private static Batch roundTrip(Batch batch) {
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        try {
            writeBatch(wire, batch);
            Batch decoded = readBatch(wire);
            assertFalse(wire.isReadable());
            return decoded;
        } finally {
            wire.release();
        }
    }

    private static void reject(Class<? extends RuntimeException> error, long id, String query,
                               int count, List<String> rawNames) {
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        try {
            wire.writeLong(id);
            wire.writeUtf(query);
            wire.writeVarInt(count);
            rawNames.forEach(wire::writeUtf);
            assertThrows(error, () -> readBatch(wire));
        } finally {
            wire.release();
        }
    }
}
