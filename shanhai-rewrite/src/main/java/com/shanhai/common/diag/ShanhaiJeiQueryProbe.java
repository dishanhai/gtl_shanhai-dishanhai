package com.shanhai.common.diag;

import com.shanhai.ShanhaiMod;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/**
 * 山海重构 · <b>「JEI 配方查询耗时」探针（{@code [SHANHAI-PERF] jei_getRecipes}）</b>。
 *
 * <h2>量的是哪一段</h2>
 * 挂点 = {@code mezz.jei.library.recipes.PluginManager#getRecipes(RecipeTypeData, IFocusGroup, boolean)}
 * （见 {@code ShanhaiJeiQueryProbeMixin}）。用户说的「点查看配方点不开」走的就是这里：
 * JEI 的 {@code RecipeLookup} / 分类页 / 收藏夹最终都汇到这一个方法。
 *
 * <h2>三段时间，分开量（不合并成一个数）</h2>
 * <ol>
 *   <li>{@code body_ms} = {@code HEAD → RETURN} 的同步段（倒排表查找、插件聚合）。</li>
 *   <li>{@code pull_*} = <b>流的实际拉取</b>：第一个元素到最后一个元素的跨度（{@code peek} 打点）。
 *       JEI 用 {@code toList()} 物化 ⇒ 这段就是"列表真的被算出来"的耗时。</li>
 *   <li>{@code items} = 本次返回/被拉取的条数（条数本身就是卡顿的一个因子）。</li>
 * </ol>
 *
 * <h2>🔴 为什么用 {@code peek} 而不是把流提前 {@code toList()}</h2>
 * 提前物化 = <b>改行为</b>（本来可能只取前 N 条，物化就把 6.9 万条全算一遍），这是探针的禁区。
 * {@code peek} 只在元素流过时打一个时间戳，<b>不改变元素、不改变顺序、不改变短路语义</b>。
 * ⚠️ 已知口径限制：若调用方只做 {@code count()} 这类可跳过元素的终止操作，
 * 某些 JDK 优化可能少拉元素 ⇒ {@code items} 是"至少流过这么多"，不是精确总数（行内已标 `items>=`）。
 *
 * <h2>限流</h2>
 * 固定 30 秒窗：每窗<b>一行</b>（含窗口内最慢那一次的 uid/ms）。不写"和上次不同才打"的形态。
 */
public final class ShanhaiJeiQueryProbe {

    /** 每窗最多缓存多少次调用的明细（超过就只算总数，不排队、不涨内存）。 */
    private static final int MAX_PENDING = 512;

    private static final BlockingQueue<Rec> PENDING = new ArrayBlockingQueue<>(MAX_PENDING);

    private static final AtomicBoolean STARTED = new AtomicBoolean(false);

    private static final AtomicLong wins = new AtomicLong();
    private static final AtomicLong totalCalls = new AtomicLong();
    private static final AtomicLong totalItems = new AtomicLong();

    /** HEAD 的时间戳（线程本地：JEI 的调用都在渲染线程，但不假设）。 */
    private static final ThreadLocal<long[]> HEAD = ThreadLocal.withInitial(() -> new long[1]);

    /** 一次查询的明细（只在被 {@code peek} 打点时写，最后被窗口线程消费）。 */
    private static final class Rec {
        final String uid;
        final boolean focused;
        final long bodyNanos;
        long count;
        long firstNanos = -1L;
        long lastNanos = -1L;

        Rec(String uid, boolean focused, long bodyNanos) {
            this.uid = uid;
            this.focused = focused;
            this.bodyNanos = bodyNanos;
        }

        void touch(long t) {
            if (firstNanos < 0L) {
                firstNanos = t;
            }
            lastNanos = t;
            count++;
        }

        long pullNanos() {
            return firstNanos < 0L ? 0L : Math.max(0L, lastNanos - firstNanos);
        }
    }

    private ShanhaiJeiQueryProbe() {}

    /** 目标方法 HEAD 调一次：记下起点。 */
    public static void begin() {
        try {
            HEAD.get()[0] = System.nanoTime();
        } catch (Throwable ignored) {
        }
    }

    /**
     * 目标方法 RETURN 调一次：量的同时把流包一层只读计时器。
     *
     * @return 原样返回（包装失败/无需包装时返回 {@code in} 本身，行为与"没有本探针"完全一致）
     */
    public static Stream<?> wrap(Stream<?> in, Object uid, boolean focused) {
        try {
            if (in == null) {
                return in;
            }
            ensureStarted();
            final long[] head = HEAD.get();
            final long t0 = head[0];
            head[0] = 0L;
            final long bodyNanos = t0 == 0L ? 0L : Math.max(0L, System.nanoTime() - t0);
            final Rec rec = new Rec(uid == null ? "(unknown)" : String.valueOf(uid), focused, bodyNanos);
            // 队列满 ⇒ 只丢明细（不阻塞、不抛），窗口汇总仍按"这次调用"记数
            if (!PENDING.offer(rec)) {
                wins.incrementAndGet();
            }
            @SuppressWarnings("unchecked")
            final Stream<Object> raw = (Stream<Object>) in;
            return raw.peek(o -> {
                try {
                    rec.touch(System.nanoTime());
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable t) {
            return in;
        }
    }

    private static void ensureStarted() {
        if (!STARTED.compareAndSet(false, true)) {
            return;
        }
        try {
            ShanhaiPerfWindow.ensureTimer("jei_getRecipes");
            ShanhaiLogIoProbe.start("jei_getRecipes");
            ShanhaiPerfWindow.ticker(ShanhaiJeiQueryProbe::flushWindow);
            ShanhaiMod.LOGGER.info("{} jei_getRecipes_probe_online target=mezz.jei.library.recipes.PluginManager#getRecipes"
                    + " （只读：peek 打点，不物化、不改顺序、不改短路）", ShanhaiPerfWindow.PREFIX);
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.warn("{} jei_getRecipes_probe_start_failed err={}",
                    ShanhaiPerfWindow.PREFIX, t.toString());
        }
    }

    /** 每窗一次（由 {@link ShanhaiPerfWindow} 的窗口线程调）。 */
    private static void flushWindow() {
        final List<Rec> recs = new ArrayList<>();
        PENDING.drainTo(recs);
        if (recs.isEmpty()) {
            return;
        }
        long calls = 0L;
        long items = 0L;
        long bodyTotal = 0L;
        long bodyMax = 0L;
        long pullTotal = 0L;
        long pullMax = 0L;
        long focusedCalls = 0L;
        Rec slowest = null;
        long slowestPull = -1L;
        for (Rec r : recs) {
            calls++;
            items += r.count;
            bodyTotal += r.bodyNanos;
            bodyMax = Math.max(bodyMax, r.bodyNanos);
            final long pull = r.pullNanos();
            pullTotal += pull;
            pullMax = Math.max(pullMax, pull);
            if (r.focused) {
                focusedCalls++;
            }
            if (pull > slowestPull) {
                slowestPull = pull;
                slowest = r;
            }
        }
        totalCalls.addAndGet(calls);
        totalItems.addAndGet(items);
        wins.incrementAndGet();
        ShanhaiMod.LOGGER.info("{} jei_getRecipes win={}s windows={} calls={} items>={} body_total_ms={} body_max_ms={} "
                        + "pull_total_ms={} pull_max_ms={} focused_calls={} slowest_uid={} slowest_items={} "
                        + "（口径：body=HEAD→RETURN 同步段；pull=首元素→末元素跨度；items>= 见类注释的限制）",
                ShanhaiPerfWindow.PREFIX, ShanhaiPerfWindow.WINDOW_MS / 1000L, wins.get(), calls, items,
                bodyTotal / 1_000_000L, bodyMax / 1_000_000L, pullTotal / 1_000_000L, pullMax / 1_000_000L,
                focusedCalls, slowest == null ? "(none)" : slowest.uid, slowest == null ? 0L : slowest.count);
    }

    /** 累计调用数（自证用）。 */
    public static long totalCalls() {
        return totalCalls.get();
    }
}
