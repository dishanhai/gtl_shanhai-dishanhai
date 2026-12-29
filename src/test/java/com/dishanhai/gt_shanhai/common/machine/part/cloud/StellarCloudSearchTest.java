package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static com.dishanhai.gt_shanhai.common.machine.part.cloud.StellarCloudSearch.*;
import static org.junit.jupiter.api.Assertions.*;

class StellarCloudSearchTest {
    private static final UUID FIRST = new UUID(0, 1), DIRECT = new UUID(0, 2), LAST = new UUID(0, 3);
    private static final List<Component> IRON = List.of(Component.literal("铁锭"));

    @Test void outOfOrderRepliesCannotMoveAnEarlierOriginalBehindALiteralMatch() {
        var search = new StellarCloudSearch();
        search.reset("td", true);
        search.check(FIRST, Collections.nCopies(MAX_NAMES, IRON.getFirst()));
        search.found(DIRECT);
        search.check(LAST, IRON);
        var first = search.poll(1);
        assertEquals(MAX_NAMES, first.names().size());
        assertNull(search.poll(1));
        var second = search.poll(2);
        search.accept(match(second));
        search.advance(3);
        assertTrue(search.results().isEmpty());
        search.accept(new Answer(first.id(), Long.MIN_VALUE));
        search.advance(4);
        assertEquals(List.of(FIRST, DIRECT, LAST), search.results());
        assertFalse(search.pending());
    }

    @Test void partialNamesCanSpanBatchesWithoutDroppingAnOriginalOrRepeatingItsUuid() {
        var search = new StellarCloudSearch();
        search.reset("td", true);
        search.check(FIRST, Collections.nCopies(MAX_NAMES + 1, IRON.getFirst()));
        var first = search.poll(1);
        var second = search.poll(2);
        search.accept(new Answer(first.id(), 0));
        search.advance(3);
        assertTrue(search.pending());
        assertEquals(1, second.names().size());
        search.accept(new Answer(second.id(), 2)); // Outside this batch.
        search.advance(4);
        assertTrue(search.pending());
        search.accept(match(second));
        search.accept(match(second));
        search.advance(5);
        assertEquals(List.of(FIRST), search.results());
    }

    @Test void replacingQueryFilterOrCatalogInvalidatesRepliesAndDoesNotReplenishTheTick() {
        var search = new StellarCloudSearch();
        search.reset("td", true);
        search.check(FIRST, IRON);
        var stale = search.poll(7);
        search.reset("td", true);
        search.check(LAST, IRON);
        assertNull(search.poll(7));
        var current = search.poll(8);
        assertNotEquals(stale.id(), current.id());
        search.accept(match(stale));
        search.advance(9);
        assertTrue(search.pending());
        assertTrue(search.results().isEmpty());
        search.accept(match(current));
        search.advance(10);
        assertEquals(List.of(LAST), search.results());
        search.reset("", false);
        assertTrue(search.results().isEmpty());
        assertFalse(search.pending());
    }

    @Test void missingReplyFallsBackToLiteralResultsAndOldClientsNeverWait() {
        var search = new StellarCloudSearch();
        search.reset("td", true);
        search.check(FIRST, IRON);
        search.found(DIRECT);
        var stale = search.poll(1);
        search.advance(100);
        assertTrue(search.pending());
        search.advance(101);
        search.accept(match(stale));
        search.check(LAST, IRON);
        assertFalse(search.pending());
        assertEquals(List.of(DIRECT), search.results());
        search.reset("td", false);
        search.check(FIRST, IRON);
        search.found(LAST);
        assertNull(search.poll(102));
        assertFalse(search.pending());
        assertEquals(List.of(LAST), search.results());
    }

    @Test void stalledNetworkCannotCreateAnUnboundedBacklog() {
        var search = new StellarCloudSearch();
        search.reset("td", true);
        for (int i = 0; i < 512; i++) search.check(new UUID(1, i), IRON);
        assertTrue(search.full());
        for (int tick = 1; tick <= 8; tick++) assertNotNull(search.poll(tick));
        assertNull(search.poll(9));
        search.advance(101);
        assertFalse(search.full());
        assertFalse(search.pending());
    }

    @Test void namesRetainLocalizedArgumentsButNeverSendStylePayloads() {
        var search = new StellarCloudSearch();
        search.reset("td", true);
        var child = Component.literal("铁锭").withStyle(style -> style.withInsertion("private"));
        var title = Component.translatableWithFallback("gt_shanhai.test.missing", "%s", child)
                .append(child).withStyle(style -> style.withInsertion("private"));
        search.check(FIRST, List.of(title, Component.literal("铁".repeat(1200))));
        var batch = search.poll(1);
        assertEquals(2, batch.names().size());
        assertEquals("铁锭铁锭", batch.names().getFirst().getString());
        assertFalse(Component.Serializer.toJson(batch.names().getFirst()).contains("private"));
        assertTrue(Component.Serializer.toJson(batch.names().getLast()).length() <= MAX_NAME);
        assertEquals(1, match(batch).matches());
    }
}
