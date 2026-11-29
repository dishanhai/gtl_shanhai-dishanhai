package com.shanhai.common.reality;

import com.mojang.blaze3d.systems.RenderSystem;
import com.shanhai.ShanhaiMod;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 🔎 <b>只读探针</b>：把 {@code RenderSystem} 的「着色器颜色」（核心着色器里的
 * {@code ColorModulator}）在指定绘制点的<b>之前 / 之后</b>各打一行，用来判定
 * "图标被整体乘了一个常数"到底发生在这条绘制线路的哪一段。
 *
 * <h2>1. 为什么读得到（不需要 mixin / 反射）</h2>
 * <p>{@code javap -p} 实测（forge 47.4.16 mapped_parchment，jar 里 {@code com/mojang/blaze3d/systems/RenderSystem.class}）：
 * <pre>
 *   public static float[] getShaderColor()          // 方法体 = assertOnRenderThread() + 返回静态字段 shaderColor
 *   private static void  _setShaderColor(float,float,float,float)   // 4 次 fastore 写的就是那个数组
 * </pre>
 * ⇒ 读得到；但<b>返回的是内部数组</b>（本仓库已有的同一个结论：{@code ShanhaiHoloMenuRenderer:3419}）
 * ⇒ 这里一律<b>先拷贝再比较</b>，并且它会 {@code assertOnRenderThread()} 抛异常 ⇒ 全部包在 try/catch 里，
 * 探针<b>绝不打断绘制</b>（取不到就回 {@code null}）。
 *
 * <h2>2. 开关（默认关）</h2>
 * <pre>
 *   -Dshanhai.iconProbe=true                # 必须显式开；不加 = 一行日志都没有、连字符串都不建
 *   -Dshanhai.iconProbeIntervalMs=1000       # 可选：同一个「调用点+阶段」两行之间的最小间隔，默认 1000ms
 * </pre>
 *
 * <h2>3. 为什么「之前 / 之后」有意义 —— 两条路的生效时刻不同</h2>
 * <ul>
 *   <li>{@code GuiGraphics#blit(int,int,int,int,int,TextureAtlasSprite)} ⇒ {@code innerBlit}
 *       （{@code DefaultVertexFormat.POSITION_TEX}，<b>没有逐顶点颜色</b>），方法末尾就
 *       {@code BufferUploader.drawWithShader(builder.end())} <b>立刻画</b>
 *       （{@code javap -c GuiGraphics#innerBlit} 偏移 165）
 *       ⇒ <b>调用那一刻的着色器颜色就是最终生效值</b>。</li>
 *   <li>{@code GuiGraphics#renderItem(...)} ⇒ 顶点写进 {@code BufferSource}，再由同一个方法里的
 *       {@code flush()}（{@code javap -c} 私有 {@code renderItem} 偏移 165-166）
 *       <b>当场 endBatch</b>（{@code flush()} = {@code disableDepthTest + endBatch + enableDepthTest}）
 *       ⇒ 生效值 = <b>flush 那一刻</b>的着色器颜色。</li>
 * </ul>
 * ⇒ 所以在 {@code blit} / {@code DrawerHelper.drawItemStack} 前后各打一行，就能看出
 * "这一段里颜色有没有被人改过"；再看 {@code shadercolor_changed} 那一行，就知道是<b>谁之后</b>变脏的。
 *
 * <h2>4. 行数</h2>
 * <p>每个「调用点 + 阶段」<b>每秒最多 1 行</b>（{@code iconProbeIntervalMs}）；{@code changed} 类日志也限流。
 */
public final class ShanhaiShaderColorProbe {

    /** 日志前缀：grep 这一个词就能把探针输出捞全。 */
    public static final String PREFIX = "[SHANHAI-SHADERCOLOR]";

    private static final boolean ENABLED = readFlag();
    private static final long INTERVAL_MS = readInterval();

    /** 限流表：key = 调用点|阶段，value = 上次打印的毫秒。 */
    private static final Map<String, Long> LAST_LOG = new HashMap<>(16);

    /** 上一次任何探针看到的颜色（拷贝），用于把"变化点"夹出来。 */
    private static final float[] LAST_SEEN = new float[]{Float.NaN, Float.NaN, Float.NaN, Float.NaN};
    private static boolean seenValid;
    private static boolean announced;

    private ShanhaiShaderColorProbe() {}

    /** 开关是否打开（关掉时调用点里连字符串都不要建）。 */
    public static boolean enabled() {
        return ENABLED;
    }

    private static boolean readFlag() {
        final String raw = System.getProperty("shanhai.iconProbe");
        if (raw == null) {
            return false;
        }
        final String v = raw.trim().toLowerCase(Locale.ROOT);
        return v.equals("true") || v.equals("1") || v.equals("yes") || v.equals("on");
    }

    private static long readInterval() {
        try {
            final String raw = System.getProperty("shanhai.iconProbeIntervalMs");
            if (raw != null) {
                final long v = Long.parseLong(raw.trim());
                if (v >= 0L) {
                    return v;
                }
            }
        } catch (Throwable ignored) {
            // 写错了就用默认值，不因为一个 -D 参数把日志系统搞崩
        }
        return 1000L;
    }

    /**
     * 当前着色器颜色的<b>拷贝</b>。
     *
     * @return 4 个 float；不在渲染线程 / 取不到 ⇒ {@code null}
     */
    public static float[] snapshot() {
        try {
            final float[] live = RenderSystem.getShaderColor();
            if (live == null || live.length < 4) {
                return null;
            }
            return new float[]{live[0], live[1], live[2], live[3]};
        } catch (Throwable t) {
            return null;
        }
    }

    /** {@code (0.5129,0.5129,0.5129,1.0000)} 这种一眼能读的写法。 */
    public static String fmt(float[] c) {
        if (c == null) {
            return "(unavailable)";
        }
        return String.format(Locale.ROOT, "(%.4f,%.4f,%.4f,%.4f)", c[0], c[1], c[2], c[3]);
    }

    /** 同一个「调用点|阶段」每秒最多放行 1 次。 */
    private static boolean due(String key) {
        final long now = System.currentTimeMillis();
        synchronized (LAST_LOG) {
            final Long last = LAST_LOG.get(key);
            if (last != null && now - last < INTERVAL_MS) {
                return false;
            }
            LAST_LOG.put(key, now);
            if (LAST_LOG.size() > 256) {
                LAST_LOG.clear();
                LAST_LOG.put(key, now);
            }
            return true;
        }
    }

    private static void announceOnce() {
        if (announced) {
            return;
        }
        announced = true;
        ShanhaiMod.LOGGER.info("{} probe_enabled -Dshanhai.iconProbe=true interval_ms={} now={} "
                        + "（每个调用点每秒最多 1 行；关掉 = 去掉那条 -D）",
                PREFIX, INTERVAL_MS, fmt(snapshot()));
    }

    /**
     * 打一行：{@code tag} = 调用点，{@code phase} = before / after / feed，{@code extra} = 补充信息。
     *
     * @param extra 允许为 {@code null}；<b>调用方在 {@link #enabled()} 为真时才构造</b>
     */
    public static void log(String tag, String phase, String extra) {
        if (!ENABLED || !due(tag + "|" + phase)) {
            return;
        }
        announceOnce();
        ShanhaiMod.LOGGER.info("{} {} phase={} shaderColor={} {}",
                PREFIX, tag, phase, fmt(snapshot()), extra == null ? "" : extra);
    }

    /** 同 {@link #log}，但补充信息是"哪个物品"（开关关掉时连物品 id 都不取）。 */
    public static void logItem(String tag, String phase, net.minecraft.world.item.ItemStack stack) {
        if (!ENABLED || !due(tag + "|" + phase)) {
            return;
        }
        String id = "(unknown)";
        try {
            id = String.valueOf(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()));
        } catch (Throwable ignored) {
            // 取不到 id 不影响这一行本身的价值
        }
        announceOnce();
        ShanhaiMod.LOGGER.info("{} {} phase={} item={} shaderColor={}",
                PREFIX, tag, phase, id, fmt(snapshot()));
    }

    /**
     * 只在颜色与「上一次任何探针看到的」不同时打一行 —— <b>用来把"谁把它改脏的"夹出来</b>：
     * 变化会记在<b>变化之后第一个调用的探针点</b>名下。
     */
    public static void logIfChanged(String tag, String extra) {
        if (!ENABLED) {
            return;
        }
        final float[] now = snapshot();
        if (now == null) {
            return;
        }
        final float[] before;
        synchronized (LAST_SEEN) {
            before = seenValid
                    ? new float[]{LAST_SEEN[0], LAST_SEEN[1], LAST_SEEN[2], LAST_SEEN[3]}
                    : null;
            System.arraycopy(now, 0, LAST_SEEN, 0, 4);
            seenValid = true;
        }
        if (!due("changed|" + tag)) {
            return;
        }
        announceOnce();
        if (before == null) {
            ShanhaiMod.LOGGER.info("{} shadercolor_baseline at={} value={} {}",
                    PREFIX, tag, fmt(now), extra == null ? "" : extra);
            return;
        }
        if (before[0] == now[0] && before[1] == now[1]
                && before[2] == now[2] && before[3] == now[3]) {
            return;
        }
        ShanhaiMod.LOGGER.warn("{} shadercolor_changed at={} from={} to={} {}",
                PREFIX, tag, fmt(before), fmt(now), extra == null ? "" : extra);
    }

    /**
     * 把一个 {@code DefaultVertexFormat.BLOCK} 打包的四边形的<b>逐顶点颜色</b>打出来
     * （顶点色在每顶点第 4 个 int = 偏移 12/13/14/15 那 4 个字节）。
     *
     * <p>为什么要打：{@code ItemRenderer#renderQuadList} 调的是
     * {@code putBulkData(Pose,BakedQuad,FFFFIIZ)} 且最后一个 {@code Z}=<b>true</b>
     * （{@code javap -c} 偏移 144-145 的 {@code iconst_1}）⇒ 它<b>真的会把顶点色乘进最终颜色</b>，
     * 所以"顶点色是不是白的"必须实测，不能只靠推断。
     *
     * @param vertices   打包后的四边形顶点
     * @param strideInts 每顶点几个 int（{@code BLOCK} = 8）
     * @param tintIndex  {@code BakedQuad#getTintIndex()}（-1 = 不 tint）
     */
    public static void logQuadColors(String tag, String what, int[] vertices, int strideInts, int tintIndex) {
        if (!ENABLED || !due(tag)) {
            return;
        }
        announceOnce();
        final StringBuilder sb = new StringBuilder(160);
        int n = 0;
        if (vertices != null && strideInts >= 4) {
            for (int base = 0; base + 3 < vertices.length; base += strideInts) {
                final int v = vertices[base + 3];
                if (n > 0) {
                    sb.append(' ');
                }
                sb.append(String.format(Locale.ROOT, "v%d=0x%08X(argb=%d,%d,%d,%d)",
                        n, v,
                        (v >>> 24) & 0xFF, (v >>> 16) & 0xFF, (v >>> 8) & 0xFF, v & 0xFF));
                n++;
            }
        }
        ShanhaiMod.LOGGER.info("{} quad_color {} stride_ints={} tint={} count={} shaderColor={} {}",
                PREFIX, tag, strideInts, tintIndex, n, fmt(snapshot()),
                what == null ? sb.toString() : (what + " | " + sb));
    }
}
