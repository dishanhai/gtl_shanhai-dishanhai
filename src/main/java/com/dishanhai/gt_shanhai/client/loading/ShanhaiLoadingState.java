package com.dishanhai.gt_shanhai.client.loading;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.LongSupplier;

/** 山海：不依賴遊戲註冊表的載入會話，工作執行緒只提交資料。 */
public final class ShanhaiLoadingState {
    public enum Phase {
        IDLE, INITIALIZING, LOADING, SYNCHRONIZING, FINALIZING, COMPLETED, FAILED, CANCELLED;

        public boolean waiting() {
            return this == INITIALIZING || this == LOADING || this == SYNCHRONIZING || this == FINALIZING;
        }
    }

    private final LinkedHashMap<String, Task> tasks = new LinkedHashMap<>();
    private final ShanhaiLoadingJournal journal = new ShanhaiLoadingJournal();
    private final LongSupplier clock;
    private long session;
    private long started;
    private long finished = -1;
    private Phase phase = Phase.IDLE;
    private List<Task> taskView = List.of();
    private Task stageTask;
    private boolean dirty;

    public ShanhaiLoadingState() { this(() -> System.nanoTime() / 1_000_000); }
    ShanhaiLoadingState(LongSupplier clock) { this.clock = clock; }
    ShanhaiLoadingJournal journal() { return journal; }

    public synchronized long begin(long now) {
        session++;
        started = now;
        finished = -1;
        phase = Phase.INITIALIZING;
        tasks.clear();
        journal.clear();
        dirty = true;
        return session;
    }

    public synchronized long session() { return session; }
    public synchronized boolean active() { return phase.waiting(); }

    public synchronized void phase(Phase next) {
        if (phase.waiting() && next.waiting()) phase = next;
    }

    public synchronized void update(String key, String label, String detail, int current, int total) {
        update(session, key, label, detail, current, total);
    }

    public synchronized void update(long owner, String key, String label, String detail, int current, int total) {
        if (!phase.waiting() || owner != session) return;
        int count = total > 0 ? Math.min(Math.max(0, current), total) : Math.max(0, current);
        put(key, label, detail, count, total > 0 ? total : -1, false);
    }

    public synchronized void complete(long owner, String key, String label, String detail, int count) {
        if (!phase.waiting() || owner != session) return;
        put(key, label, detail, Math.max(0, count), count < 0 ? -1 : count, true);
    }

    private void put(String key, String label, String detail, int current, int total, boolean done) {
        var previous = tasks.get(key);
        if (previous != null && done == previous.done() && current == previous.current()
                && total == previous.total() && label.equals(previous.label()) && detail.equals(previous.detail())) return;
        long observed = Math.max(0, clock.getAsLong() - started);
        var timed = new Task(key, label, detail, current, total, done,
                previous == null ? observed : previous.firstObservedMs(), observed);
        tasks.put(key, timed);
        journal.task(observed, previous, timed);
        dirty = true;
    }

    public synchronized void completeExisting(long owner, String key) {
        if (!phase.waiting() || owner != session) return;
        Task task = tasks.get(key);
        if (task != null && !task.done()) {
            put(key, task.label(), task.detail(), task.total() > 0 ? task.total() : task.current(), task.total(), true);
        }
    }

    public synchronized void finish(long now) {
        end(now, Phase.COMPLETED);
    }

    public synchronized void end(long now, Phase result) {
        if (!phase.waiting() || result.waiting() || result == Phase.IDLE) return;
        phase = result;
        finished = now;
        journal.record(now - started, ShanhaiLoadingJournal.kind(result), result.name(), "");
    }

    public synchronized void reset() {
        session++;
        phase = Phase.IDLE;
        finished = -1;
        tasks.clear();
        journal.clear();
        dirty = true;
    }

    public synchronized Frame snapshot(long now, boolean reduceMotion) {
        float opacity = phase.waiting() ? 1f : phase != Phase.COMPLETED || reduceMotion ? 0f
                : Math.max(0f, Math.min(1f, 1f - (now - finished) / 350f));
        if (dirty) {
            taskView = List.copyOf(tasks.values());
            stageTask = selectStage(taskView);
            dirty = false;
        }
        return new Frame(session, phase, Math.max(0, (finished >= 0 ? finished : now) - started), opacity, taskView, stageTask);
    }

    private static Task selectStage(List<Task> tasks) {
        Task selected = null;
        int highest = -1;
        for (Task task : tasks) {
            if (task.done()) continue;
            int priority = switch (task.key()) {
                case "chunks", "terrain" -> 3;
                case "sync", "structures", "recipes" -> 2;
                case "data", "connect" -> 1;
                default -> 0;
            };
            if (priority > highest) {
                highest = priority;
                selected = task;
            }
        }
        return selected;
    }

    public record Task(String key, String label, String detail, int current, int total, boolean done,
                       long firstObservedMs, long lastChangedMs) {
        public Task(String key, String label, String detail, int current, int total, boolean done) {
            this(key, label, detail, current, total, done, 0, 0);
        }

        public Task(String label, String detail, int current, int total, boolean done) {
            this(label, label, detail, current, total, done);
        }

        public float fraction() { return done ? 1f : total <= 0 ? -1f : Math.max(0f, Math.min(1f, (float) current / total)); }
    }

    public record Frame(long sessionId, Phase phase, long elapsedMs, float opacity, List<Task> tasks, Task stageTask) {
        public Frame(Phase phase, long elapsedMs, float opacity, List<Task> tasks) {
            this(0, phase, elapsedMs, opacity, tasks, selectStage(tasks));
        }

        public Frame(boolean active, long elapsedMs, float opacity, List<Task> tasks) {
            this(active ? Phase.LOADING : Phase.IDLE, elapsedMs, opacity, tasks);
        }

        public boolean active() { return phase.waiting(); }

        /** The active stage's own measuring unit. World work has no declared overall total. */
        public float stageFraction() {
            if (phase == Phase.COMPLETED) return 1;
            return active() && stageTask != null ? stageTask.fraction() : -1;
        }

        public long stageElapsedMs() { return stageTask == null ? 0 : Math.max(0, elapsedMs - stageTask.firstObservedMs()); }

        /** Weighted count ratio. Unknown active work leaves the aggregate indeterminate. */
        public float fraction() {
            long current = 0, total = 0;
            for (Task task : tasks) {
                if (task.total() <= 0) {
                    if (!task.done()) return -1;
                    continue;
                }
                total += task.total();
                current += task.done() ? task.total() : task.current();
            }
            return total == 0 ? -1 : (float) ((double) current / total);
        }
    }
}
