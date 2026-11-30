package com.dishanhai.gt_shanhai.client.loading;

import java.util.ArrayDeque;
import java.util.List;

/** Bounded observations from the loading entry points. Consecutive equal observations share a row. */
final class ShanhaiLoadingJournal {
    static final int CAPACITY = 128;
    private final ArrayDeque<Entry> entries = new ArrayDeque<>();

    synchronized void clear() { entries.clear(); }

    synchronized void record(long elapsed, Kind kind, String task, String detail) {
        task = limit(task, 256);
        detail = limit(detail, 2048);
        var last = entries.peekLast();
        if (last != null && last.kind() == kind && last.task().equals(task) && last.detail().equals(detail)) {
            entries.removeLast();
            entries.addLast(new Entry(last.elapsed(), kind, task, detail,
                    last.repeats() == Integer.MAX_VALUE ? last.repeats() : last.repeats() + 1));
        } else {
            if (entries.size() >= CAPACITY) entries.removeFirst();
            entries.addLast(new Entry(Math.max(0, elapsed), kind, task, detail, 1));
        }
    }

    void task(long elapsed, ShanhaiLoadingState.Task before, ShanhaiLoadingState.Task now) {
        if (now.equals(before)) return;
        if (before != null && before.done() == now.done() && now.total() > 0 && before.total() == now.total()
                && (long) before.current() * 10 / before.total() == (long) now.current() * 10 / now.total()) return;
        String reading = now.total() > 0 ? now.current() + " / " + now.total() : "";
        String detail = now.detail().isBlank() ? reading : reading.isEmpty() ? now.detail() : reading + " · " + now.detail();
        record(elapsed, now.done() ? Kind.READY : before == null ? Kind.INIT : Kind.SYNC, now.label(), detail);
    }

    void failure(long elapsed, String task, Throwable error) {
        StringBuilder detail = new StringBuilder(limit(error.toString(), 512));
        var trace = error.getStackTrace();
        for (int i = 0; i < Math.min(trace.length, 12); i++) detail.append("\n\tat ").append(trace[i]);
        record(elapsed, Kind.ERROR, task, detail.toString());
    }

    synchronized List<Entry> snapshot() { return List.copyOf(entries); }

    static Kind kind(ShanhaiLoadingState.Phase phase) {
        return phase == ShanhaiLoadingState.Phase.COMPLETED ? Kind.READY
                : phase == ShanhaiLoadingState.Phase.FAILED ? Kind.ERROR : Kind.WARN;
    }

    private static String limit(String value, int length) {
        if (value.length() <= length) return value;
        int end = Character.isHighSurrogate(value.charAt(length - 1)) ? length - 1 : length;
        return value.substring(0, end) + "…";
    }

    enum Kind { INIT, SYNC, READY, WARN, ERROR }
    record Entry(long elapsed, Kind kind, String task, String detail, int repeats) {
        String raw() {
            return elapsed + " ms [" + kind + "] " + task + (detail.isBlank() ? "" : "  " + detail)
                    + (repeats == 1 ? "" : " ×" + repeats);
        }
    }
}
