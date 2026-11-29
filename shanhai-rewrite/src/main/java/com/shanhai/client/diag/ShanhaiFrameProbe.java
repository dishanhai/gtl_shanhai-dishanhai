package com.shanhai.client.diag;

import com.shanhai.common.recipe.editor.ShanhaiDragStats;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 山海重构 · <b>客户端长帧探针（只读）</b> —— 用来验证用户 2026-11-29 的判断：
 * <i>「拖动物品有时候没反应，我倾向于卡顿导致的，因为这个问题是更新 add 和 core 才出现的」</i>。
 *
 * <h2>为什么需要它</h2>
 * 已有的探针只量得到 <b>「打开编辑器（1.09 s）」</b> 与 <b>「配方重载建指纹（1.58 s）」</b> 这两拍，
 * 用户说这两处他能接受；他要说的是 <b>拖动那一刻</b>。
 * 而 {@code SHANHAI-DRAG} 的读数是 {@code phantom_calls=916 / drop_accepts=4}
 * （落点建了 1,696 个、{@code drop_rejects=0}）—— 落点存在也没被拒绝，却落不下去。
 *
 * <p>如果原因是卡顿，机制是这样的：<b>鼠标松开那一拍被拖后几十／几百毫秒</b> ⇒
 * JEI 拿到的指针位置已经不是用户以为的那个点 ⇒ 判"这里没有落点" ⇒ 表现为「拖了没反应」。
 * 那么日志里应当看到：<b>拖拽期间的帧间隔显著大于非拖拽期间</b>。
 * 反过来，如果两者分布一样，就可以<b>排除</b>卡顿、回来查事件链。
 *
 * <h2>读数口径（每 30 秒一行）</h2>
 * <pre>
 *   frame_stats win=30s frames=… drag_frames=… idle_frames=…
 *     drag_p50_ms=… drag_p95_ms=… drag_max_ms=…   idle_p50_ms=… idle_p95_ms=… idle_max_ms=…
 *     long_frames_drag=… long_frames_idle=…
 * </pre>
 * · {@code drag_*} = 这一帧内 {@link ShanhaiDragStats} 的落点计数<b>在增长</b>（= JEI 正在问落点 = 正在拖）
 * · {@code long} 阈值 = 100 ms（正常 60 fps ≈ 16.7 ms，100 ms 已是明显卡顿）
 * · 百分比用最近 256 帧的环形缓冲现算，<b>不排序整窗</b>（避免探针自己变成开销）
 *
 * <h2>红线</h2>
 * <ul>
 *   <li><b>只读</b>：不改任何状态、不取消事件；</li>
 *   <li><b>不刷屏</b>：每 30 秒最多一行；长帧不逐条打（否则卡顿时日志本身把 IO 拖死 —— 本工程有过 90,840 行的血账）；</li>
 *   <li>整个方法体 try/catch 兜住，<b>绝不影响渲染</b>。</li>
 * </ul>
 */
@Mod.EventBusSubscriber(value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ShanhaiFrameProbe {

    /** 30 秒一个统计窗。 */
    private static final long WINDOW_NS = 30_000_000_000L;
    /** 长帧阈值（毫秒）。 */
    private static final long LONG_FRAME_MS = 100L;
    /** 环形缓冲容量（只用来算 p50/p95/max，不存全窗）。 */
    private static final int RING = 256;

    private static long lastFrameNs = 0L;
    private static long windowStartNs = 0L;
    private static int lastDragTotal = 0;

    private static final int[] dragRing = new int[RING];
    private static final int[] idleRing = new int[RING];
    private static int dragRingAt = 0;
    private static int idleRingAt = 0;

    private static int frames = 0;
    private static int dragFrames = 0;
    private static int idleFrames = 0;
    private static int longDrag = 0;
    private static int longIdle = 0;

    private ShanhaiFrameProbe() {}

    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            tick();
        } catch (Throwable ignored) {
            // 探针绝不允许影响渲染
        }
    }

    private static void tick() {
        final long now = System.nanoTime();
        if (lastFrameNs == 0L) {
            lastFrameNs = now;
            windowStartNs = now;
            lastDragTotal = safeDragTotal();
            return;
        }
        final long dtMs = (now - lastFrameNs) / 1_000_000L;
        lastFrameNs = now;

        // 这一帧是否处于"拖拽中"：落点计数比上一帧大 ⇒ JEI 正在问落点
        final int dragNow = safeDragTotal();
        final boolean dragging = dragNow > lastDragTotal;
        lastDragTotal = dragNow;

        frames++;
        final int clamped = (int) Math.min(dtMs, Integer.MAX_VALUE);
        if (dragging) {
            dragFrames++;
            dragRing[dragRingAt++ % RING] = clamped;
            if (dtMs >= LONG_FRAME_MS) {
                longDrag++;
            }
        } else {
            idleFrames++;
            idleRing[idleRingAt++ % RING] = clamped;
            if (dtMs >= LONG_FRAME_MS) {
                longIdle++;
            }
        }

        if (now - windowStartNs >= WINDOW_NS) {
            report();
            windowStartNs = now;
        }
    }

    /** 落点计数（拿不到就当 0，不让探针抛异常）。 */
    private static int safeDragTotal() {
        try {
            return ShanhaiDragStats.phantomTargetTotal();
        } catch (Throwable t) {
            return 0;
        }
    }

    private static void report() {
        if (frames <= 0) {
            return;
        }
        final Percentiles d = Percentiles.of(dragRing, Math.min(dragRingAt, RING));
        final Percentiles i = Percentiles.of(idleRing, Math.min(idleRingAt, RING));
        com.shanhai.ShanhaiMod.LOGGER.info(
                "[SHANHAI-PERF] frame_stats win=30s frames={} drag_frames={} idle_frames={} "
                        + "drag_p50_ms={} drag_p95_ms={} drag_max_ms={} "
                        + "idle_p50_ms={} idle_p95_ms={} idle_max_ms={} "
                        + "long_frames_drag={} long_frames_idle={} long_threshold_ms={} "
                        + "（口径：拖拽中=落点计数比上一帧增长；百分比取最近 {} 帧；这条只为验证"
                        + "「拖不动是否由卡顿引起」——若 drag_* 明显大于 idle_* 则成立，否则回来查事件链）",
                frames, dragFrames, idleFrames,
                d.p50, d.p95, d.max,
                i.p50, i.p95, i.max,
                longDrag, longIdle, LONG_FRAME_MS, RING);
        // 换窗清零
        frames = 0;
        dragFrames = 0;
        idleFrames = 0;
        longDrag = 0;
        longIdle = 0;
        dragRingAt = 0;
        idleRingAt = 0;
    }

    /** 只算 p50 / p95 / max 的小结构（不排序整窗，靠拷贝到临时数组后排序，容量上限 256）。 */
    private static final class Percentiles {
        final int p50;
        final int p95;
        final int max;

        private Percentiles(int p50, int p95, int max) {
            this.p50 = p50;
            this.p95 = p95;
            this.max = max;
        }

        static Percentiles of(int[] ring, int count) {
            if (count <= 0) {
                return new Percentiles(0, 0, 0);
            }
            final int n = Math.min(count, ring.length);
            final int[] tmp = new int[n];
            System.arraycopy(ring, 0, tmp, 0, n);
            java.util.Arrays.sort(tmp);
            final int p50 = tmp[Math.min(n - 1, (int) Math.round(0.50 * (n - 1)))];
            final int p95 = tmp[Math.min(n - 1, (int) Math.round(0.95 * (n - 1)))];
            return new Percentiles(p50, p95, tmp[n - 1]);
        }
    }
}
