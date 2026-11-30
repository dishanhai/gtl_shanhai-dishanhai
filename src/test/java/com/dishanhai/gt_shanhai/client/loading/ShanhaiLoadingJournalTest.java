package com.dishanhai.gt_shanhai.client.loading;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShanhaiLoadingJournalTest {
    @Test
    void coalescesSamplesAndBoundsDiagnosticRetention() {
        var journal = new ShanhaiLoadingJournal();
        for (int i = 0; i < 300; i++) journal.record(i, ShanhaiLoadingJournal.Kind.SYNC, "任务", "α");
        assertEquals(1, journal.snapshot().size());
        assertEquals(300, journal.snapshot().getFirst().repeats());

        for (int i = 0; i < 300; i++) journal.record(i, ShanhaiLoadingJournal.Kind.SYNC, "任务", "α " + i);
        var entries = journal.snapshot();
        assertEquals(ShanhaiLoadingJournal.CAPACITY, entries.size());
        assertEquals(172, entries.getFirst().elapsed());
        assertTrue(entries.getLast().raw().endsWith("α 299"));

        journal.failure(301, "图集", new IllegalStateException("test failure"));
        var error = journal.snapshot().getLast();
        assertEquals(ShanhaiLoadingJournal.Kind.ERROR, error.kind());
        assertTrue(error.raw().contains("test failure"));
        assertTrue(error.detail().length() <= 2049);
    }

    @Test
    void recordsRealTransitionsWithoutRepublishingIdenticalTaskViews() {
        var clock = new AtomicLong(900);
        var state = new ShanhaiLoadingState(clock::get);
        long session = state.begin(clock.get());
        state.update(session, "terrain", "区块", "生成", 0, 100);
        var first = state.snapshot(clock.get(), false).tasks();
        clock.addAndGet(20);
        state.update(session, "terrain", "区块", "生成", 0, 100);
        assertSame(first, state.snapshot(clock.get(), false).tasks());
        state.update(session, "terrain", "区块", "生成", 1, 100);
        assertEquals(1, state.journal().snapshot().size());
        state.update(session, "terrain", "区块", "生成", 10, 100);
        assertEquals(20, state.journal().snapshot().getLast().elapsed());
        state.completeExisting(session, "terrain");
        assertEquals(ShanhaiLoadingJournal.Kind.READY, state.journal().snapshot().getLast().kind());
    }
}
