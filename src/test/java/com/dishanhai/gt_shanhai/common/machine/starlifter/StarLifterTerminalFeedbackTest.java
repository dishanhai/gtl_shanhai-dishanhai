package com.dishanhai.gt_shanhai.common.machine.starlifter;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command.*;
import static org.junit.jupiter.api.Assertions.*;

class StarLifterTerminalFeedbackTest {
    @Test
    void onlyMatchingServerAcknowledgementsMakeAResultSound() {
        var sync = new StarLifterTerminalSync(null);
        var replies = new ArrayList<StarLifterTerminalSync.Response>();
        sync.onFeedback(replies::add);
        assertFalse(sync.submit(WORK, true));

        var state = new CompoundTag();
        state.put("status", new CompoundTag());
        var input = new FriendlyByteBuf(Unpooled.buffer());
        try {
            sync.readInitialData(input.writeNbt(state));
        } finally {
            input.release();
        }

        assertTrue(sync.submit(WORK, true));
        assertFalse(sync.submit(WORK, false));
        int work = sync.response(WORK).request();
        acknowledge(sync, WORK, work - 1, "action.rejected");
        assertTrue(replies.isEmpty());
        acknowledge(sync, WORK, work, "action.applied");
        acknowledge(sync, WORK, work, "action.applied");
        assertTrue(sync.response(WORK).successful());

        assertTrue(sync.reactivate(sync.group("cost")));
        int refill = sync.response(REACTIVATE).request();
        acknowledge(sync, REACTIVATE, refill, "capture.changed");
        assertFalse(sync.response(REACTIVATE).successful());
        assertEquals(List.of(WORK, REACTIVATE), replies.stream().map(StarLifterTerminalSync.Response::command).toList());
        assertEquals(List.of("action.applied", "capture.changed"), replies.stream().map(StarLifterTerminalSync.Response::message).toList());
    }

    @Test
    void reactivationUsesTheDisplayedQuoteAndRejectsReloads() {
        var sync = new StarLifterTerminalSync(null);
        var messages = new ArrayList<String>();
        sync.onFeedback(response -> messages.add(response.message()));

        var oldQuote = new CompoundTag();
        oldQuote.putLong("capacity", 100);
        var newQuote = new CompoundTag();
        newQuote.putLong("capacity", 200);
        var state = new CompoundTag();
        state.put("status", new CompoundTag());
        state.put("cost", oldQuote);
        var data = new FriendlyByteBuf(Unpooled.buffer());
        try {
            sync.readInitialData(data.writeNbt(state));
            var shown = sync.group("cost");
            data.clear();
            state.put("cost", newQuote);
            sync.readUpdateInfo(0, data.writeNbt(state));

            assertFalse(sync.reactivate(shown));
            assertEquals(List.of("capture.changed"), messages);
            assertTrue(sync.reactivate(sync.group("cost")));
            assertFalse(StarLifterTerminalSync.matchesCaptureQuote(oldQuote.hashCode(), oldQuote, newQuote));
            assertFalse(StarLifterTerminalSync.matchesCaptureQuote(oldQuote.hashCode(), newQuote, newQuote));
            assertTrue(StarLifterTerminalSync.matchesCaptureQuote(newQuote.hashCode(), newQuote, newQuote));
        } finally {
            data.release();
        }
    }

    @Test
    void terminalControlAvailabilityFollowsTheServerPermission() {
        var sync = new StarLifterTerminalSync(null);
        assertFalse(sync.controlsAllowed());
        var state = new CompoundTag();
        var status = new CompoundTag();
        state.put("status", status);
        var evolution = new CompoundTag();
        state.put("evolution", evolution);
        var data = new FriendlyByteBuf(Unpooled.buffer());
        try {
            sync.readInitialData(data.writeNbt(state));
            assertTrue(sync.controlsAllowed());
            evolution.putInt("stage", 0);
            data.clear();
            sync.readUpdateInfo(0, data.writeNbt(state));
            assertFalse(sync.controlsAllowed());

            status.putBoolean("canControl", true);
            data.clear();
            sync.readUpdateInfo(0, data.writeNbt(state));
            assertTrue(sync.controlsAllowed());
            status.putBoolean("canControl", false);
            evolution.putBoolean("canManage", true);
            data.clear();
            sync.readUpdateInfo(0, data.writeNbt(state));
            assertFalse(sync.controlsAllowed());
        } finally {
            data.release();
        }
    }

    private static void acknowledge(StarLifterTerminalSync sync, StarLifterTerminalSync.Command command,
                                    int request, String message) {
        var b = new FriendlyByteBuf(Unpooled.buffer());
        try {
            b.writeEnum(command);
            b.writeVarInt(request);
            b.writeUtf(message);
            sync.readUpdateInfo(1, b);
        } finally {
            b.release();
        }
    }
    @Test
    void recipeParallelShowsWideAndZeroValuesWithoutChangingClassicFallback() {
        var recipe = new CompoundTag();
        recipe.putInt("parallel", Integer.MAX_VALUE);
        assertEquals(Integer.MAX_VALUE, StarLifterTerminalSync.displayedParallel(recipe));
        recipe.putLong("harvestParallel", Long.MAX_VALUE);
        assertEquals(Long.MAX_VALUE, StarLifterTerminalSync.displayedParallel(recipe));
        recipe.putLong("harvestParallel", 0);
        assertEquals(0, StarLifterTerminalSync.displayedParallel(recipe));
        assertEquals(1,
                StarLifterTerminalSync.displayedParallel(new CompoundTag()));
    }
}
