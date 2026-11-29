package com.shanhai.common.diag;

import com.shanhai.ShanhaiMod;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 山海重构 · <b>「性能探针」的公共窗口计数器（{@code [SHANHAI-PERF]}）</b>。
 *
 * <h2>它是什么</h2>
 * 一张 {@code slot → 计数/耗时} 的表 ＋ 一个<b>固定 30 秒窗</b>的守护线程。
 * 到点只打<b>一行</b>汇总（把所有非空 slot 串在同一行里），然后把窗口计数清零、总量保留。
 *
 * <h2>🔴 限流纪律（本工程血账，逐条对应）</h2>
 * <ol>
 *   <li><b>绝不用「和上一次的值不同才打」</b> —— 输入交替时它恒成立
 *       （历史事故：90,840 行 / 53 MB 日志把服务端拖死）。这里的限流只有两种：
 *       <b>固定时间窗</b>（本类的 {@link #WINDOW_MS}）与 <b>位掩码式一次性</b>（{@link #once(String)}）。</li>
 *   <li><b>限流检查放在「写」之后</b>：本类<b>不挡任何业务日志</b>，它只<b>额外</b>打汇总行
 *       （没有任何一条业务日志因为本类而少写）⇒ 「这条信息事后还能不能查到」永远是"能"。</li>
 *   <li><b>落盘量与事件频率成正比</b>：本类每 30 秒最多 1 行（外加每个 ticker 各自 ≤1 行 / 30 s）。
 *       不会出现"公共入口调得越勤、日志写得越多"。</li>
 *   <li>所有入口都包 {@code try/catch(Throwable)}：探针自己坏了也必须静默，<b>绝不许把游戏/服务端拖下水</b>。</li>
 * </ol>
 *
 * <h2>怎么用</h2>
 * <pre>
 *   ShanhaiPerfWindow.ensureTimer("editor");            // 懒启动（幂等）
 *   ShanhaiPerfWindow.call("jei_getRecipes");           // 记一次调用
 *   ShanhaiPerfWindow.add("jei_getRecipes", nanos, 12); // 记一次调用 + 耗时 + 返回条数
 *   if (ShanhaiPerfWindow.once("ae_air_key_first")) { …只打一行… }   // 位掩码式一次性
 *   ShanhaiPerfWindow.ticker(() -> …每窗一次…);          // 注册 30 秒一次的细分汇总
 * </pre>
 *
 * <h2>⚠️ 它是只读的</h2>
 * 不读也不写任何游戏状态；只有几颗 {@link AtomicLong} 与一行日志。
 */
public final class ShanhaiPerfWindow {

    /** 可 grep 的统一前缀。 */
    public static final String PREFIX = "[SHANHAI-PERF]";

    /** 固定窗口：30 秒（用户拍板：探针默认开但极低频）。 */
    public static final long WINDOW_MS = 30_000L;

    /** 一个统计槽（窗口内累加，flush 时读取并清零）。 */
    private static final class Slot {
        final AtomicLong calls = new AtomicLong();
        final AtomicLong items = new AtomicLong();
        final AtomicLong nanos = new AtomicLong();
        final AtomicLong maxNanos = new AtomicLong();
        final AtomicLong totalCalls = new AtomicLong();
        final AtomicLong totalNanos = new AtomicLong();

        void reset() {
            calls.set(0L);
            items.set(0L);
            nanos.set(0L);
            maxNanos.set(0L);
        }
    }

    private static final Map<String, Slot> SLOTS = new ConcurrentHashMap<>();
    /** 位掩码式"只此一次"（键是固定字面量，数量由代码决定，不会随输入增长）。 */
    private static final Set<String> ONCE = ConcurrentHashMap.newKeySet();
    /** 每窗额外跑一次的细分汇总（每个注册者自己负责"≤1 行 / 窗"）。 */
    private static final List<Runnable> TICKERS = new CopyOnWriteArrayList<>();

    private static final AtomicBoolean TIMER_STARTED = new AtomicBoolean(false);
    private static volatile ScheduledExecutorService timer;
    private static volatile long startedAtMs = -1L;
    private static volatile long windows = 0L;

    private ShanhaiPerfWindow() {}

    // ------------------------------------------------------------------ 启动

    /**
     * 懒启动窗口线程（幂等）。{@code why} 只是把"谁先把它叫起来的"留在日志里。
     */
    public static void ensureTimer(String why) {
        if (timer != null) {
            return;
        }
        if (!TIMER_STARTED.compareAndSet(false, true)) {
            return;
        }
        try {
            startedAtMs = System.currentTimeMillis();
            final ScheduledExecutorService svc = Executors.newSingleThreadScheduledExecutor(r -> {
                final Thread t = new Thread(r, "shanhai-perf-window");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            });
            svc.scheduleAtFixedRate(() -> {
                try {
                    flush();
                } catch (Throwable ignored) {
                    // 探针自己坏了必须静默
                }
            }, WINDOW_MS, WINDOW_MS, TimeUnit.MILLISECONDS);
            timer = svc;
            ShanhaiMod.LOGGER.info("{} probe_online window_ms={} why={} （只读：只打汇总行，不挡任何业务日志）",
                    PREFIX, WINDOW_MS, why == null ? "(none)" : why);
        } catch (Throwable t) {
            // 起不来就退回"没有探针"，绝不重试、绝不抛
            ShanhaiMod.LOGGER.warn("{} probe_start_failed err={} ⇒ 本轮没有窗口汇总行", PREFIX, t.toString());
        }
    }

    // ------------------------------------------------------------------ 记数

    private static Slot slot(String name) {
        Slot s = SLOTS.get(name);
        if (s != null) {
            return s;
        }
        return SLOTS.computeIfAbsent(name, k -> new Slot());
    }

    /** 记一次调用（无耗时口径）。 */
    public static void call(String name) {
        try {
            final Slot s = slot(name);
            s.calls.incrementAndGet();
            s.totalCalls.incrementAndGet();
        } catch (Throwable ignored) {
        }
    }

    /** 记一次调用 + 耗时（纳秒）+ 本次处理条数。 */
    public static void add(String name, long nanos, long items) {
        try {
            final Slot s = slot(name);
            s.calls.incrementAndGet();
            s.totalCalls.incrementAndGet();
            if (items > 0L) {
                s.items.addAndGet(items);
            }
            if (nanos > 0L) {
                s.nanos.addAndGet(nanos);
            }
            s.totalNanos.addAndGet(Math.max(0L, nanos));
            long prev;
            do {
                prev = s.maxNanos.get();
                if (nanos <= prev) {
                    break;
                }
            } while (!s.maxNanos.compareAndSet(prev, nanos));
        } catch (Throwable ignored) {
        }
    }

    /**
     * 位掩码式"只此一次"：第一次返回 {@code true}，之后恒 {@code false}。
     *
     * <p>🔴 刻意<b>不</b>提供"值和上次不同才打"的形态（那是 90,840 行事故的成因）。
     */
    public static boolean once(String key) {
        return ONCE.add(key);
    }

    /** 注册一个"每窗跑一次"的细分汇总（注册者自己保证 ≤1 行 / 窗）。 */
    public static void ticker(Runnable r) {
        if (r != null) {
            TICKERS.add(r);
        }
    }

    /** 窗口已经跑了几个（只读，供自证用）。 */
    public static long windows() {
        return windows;
    }

    // ------------------------------------------------------------------ 汇总

    private static void flush() {
        windows++;
        for (Runnable r : TICKERS) {
            try {
                r.run();
            } catch (Throwable ignored) {
            }
        }
        final StringBuilder sb = new StringBuilder(512);
        for (Map.Entry<String, Slot> e : SLOTS.entrySet()) {
            final Slot s = e.getValue();
            final long calls = s.calls.getAndSet(0L);
            if (calls <= 0L) {
                s.reset();
                continue;
            }
            final long items = s.items.getAndSet(0L);
            final long nanos = s.nanos.getAndSet(0L);
            final long maxNanos = s.maxNanos.getAndSet(0L);
            s.reset();
            if (sb.length() > 0) {
                sb.append(' ');
            }
            sb.append('[').append(e.getKey())
                    .append(" calls=").append(calls);
            if (items > 0L) {
                sb.append(" items=").append(items);
            }
            sb.append(" total_ms=").append(nanos / 1_000_000L)
                    .append(" max_ms=").append(maxNanos / 1_000_000L)
                    .append(']');
        }
        if (sb.length() == 0) {
            return;
        }
        ShanhaiMod.LOGGER.info("{} win={}s windows={} {} （口径：固定 30s 窗，窗口计数清零、累计值不在此行）",
                PREFIX, WINDOW_MS / 1000L, windows, sb);
    }

    /** 开局到现在（毫秒），探针没起过则 -1。 */
    public static long uptimeMs() {
        final long s = startedAtMs;
        return s < 0L ? -1L : (System.currentTimeMillis() - s);
    }
}
