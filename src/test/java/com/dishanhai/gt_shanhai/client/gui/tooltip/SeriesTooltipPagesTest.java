package com.dishanhai.gt_shanhai.client.gui.tooltip;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipPages.Binding.*;
import static com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipPages.commands;
import static com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipPages.turn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

class SeriesTooltipPagesTest {
    @Test
    void commandsStayTogetherUntilTheyExceedTheAvailableWidth() {
        var previous = Component.literal("PgUp");
        var next = Component.literal("Mouse 4");
        var wide = commands(previous, next, 106, line -> 106);
        assertEquals(1, wide.size());
        assertCommand(wide.getFirst(), "page_keys", previous, next);
        var narrow = commands(previous, next, 105, line -> 106);
        assertEquals(2, narrow.size());
        assertCommand(narrow.getFirst(), "page_previous", previous);
        assertCommand(narrow.getLast(), "page_next", next);
    }

    @Test
    void onlyTheBoundKeyAppearsInTheCycleHint() {
        var key = Component.literal("Mouse 5");
        for (var hints : java.util.List.of(commands(key, null, 82, line -> 100),
                commands(null, key, 82, line -> 100))) {
            assertEquals(1, hints.size());
            assertCommand(hints.getFirst(), "page_cycle", key);
        }
        var unbound = commands(null, null, 82, line -> 100);
        assertEquals(1, unbound.size());
        assertCommand(unbound.getFirst(), "page_unbound");
    }

    private static void assertCommand(Component command, String suffix, Component... keys) {
        var text = assertInstanceOf(TranslatableContents.class, command.getContents());
        assertEquals("gt_shanhai.tooltip.series." + suffix, text.getKey());
        assertEquals(keys.length, text.getArgs().length);
        for (int i = 0; i < keys.length; i++) assertSame(keys[i], text.getArgs()[i]);
    }

    @Test
    void twoBindingsStopAtTheEnds() {
        assertEquals(0, turn(0, 3, PRESSED, IDLE));
        assertEquals(0, turn(1, 3, PRESSED, IDLE));
        assertEquals(2, turn(1, 3, IDLE, PRESSED));
        assertEquals(2, turn(2, 3, IDLE, PRESSED));
    }

    @ParameterizedTest
    @ValueSource(ints = {2, 3, 11})
    void eitherSingleBindingVisitsEveryPageAndReturnsToTheStart(int count) {
        int forward = 0, backward = 0;
        for (int step = 1; step <= count; step++) {
            forward = turn(forward, count, UNBOUND, PRESSED);
            backward = turn(backward, count, PRESSED, UNBOUND);
            assertEquals(step == count ? 0 : step, forward);
            assertEquals(count - step, backward);
        }
    }

    @Test
    void unboundAndUnrelatedPressesLeaveThePageAlone() {
        assertEquals(1, turn(1, 3, UNBOUND, UNBOUND));
        assertEquals(1, turn(1, 3, UNBOUND, IDLE));
        assertEquals(1, turn(1, 3, IDLE, UNBOUND));
        assertEquals(1, turn(1, 3, IDLE, IDLE));
        assertEquals(1, turn(1, 3, PRESSED, PRESSED));
        assertEquals(0, turn(0, 1, UNBOUND, PRESSED));
    }
}
