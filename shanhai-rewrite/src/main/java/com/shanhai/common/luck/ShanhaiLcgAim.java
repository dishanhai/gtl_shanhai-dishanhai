package com.shanhai.common.luck;

/**
 * <b>把 {@code Level#randValue} 摆成"下一次 {@code getBlockRandomPos} 正好落到目标格"的纯算术核。</b>
 *
 * <h2>为什么要从"改返回值"改成"改 LCG 状态"</h2>
 * 整合包里的 {@code Radium}（社区名 {@code lithium}）在 {@code ServerLevel#tickChunk} 上挂了三个
 * {@code @Redirect}，占掉的正是我们要动的两个调用点
 * （{@code getBlockRandomPos} 的 ordinal 0 与 ordinal 2、{@code BlockState#randomTick}）。
 * 它的 {@code injectors.defaultRequire = 1} ⇒ <b>抢赢它就是让它注入失败 ⇒ 它抛
 * {@code InjectionError} ⇒ 服务端启动直接崩</b>（2026-11-29 实测过一次，撤回）。
 *
 * <p>而取证同时证实了两件好事：
 * <ol>
 *   <li><b>它和原版读的是同一份 {@code Level.randValue}</b> —— 两侧字节码偏移 2/10 逐条同构
 *       （{@code getfield f_46435_} → {@code *3} → {@code +1013904223} → {@code putfield}），
 *       它只是把 {@code new BlockPos} 换成复用实例；</li>
 *   <li><b>它只占了"调用点"，被调用方是空的</b>。</li>
 * </ol>
 * ⇒ 所以根本不用抢注入点：<b>在调用之前把 LCG 状态摆好，谁去算都会算出目标格</b>，
 * 返回值我们一个字节都不碰。这也正好满足用户那条硬约束「只改随机数」。
 *
 * <h2>数学（都来自反编译源码 {@code Level.java:913-917}，不是猜的）</h2>
 * <pre>
 *   protected int randValue = RandomSource.create().nextInt();                       // L92
 *
 *   public BlockPos getBlockRandomPos(int x, int y, int z, int mask) {
 *       this.randValue = this.randValue * 3 + 1013904223;                            // L914
 *       int i = this.randValue >> 2;                                                 // L915 算术右移
 *       return new BlockPos(x + (i &amp; 15), y + (i >> 16 &amp; mask), z + (i >> 8 &amp; 15));  // L916
 *   }
 * </pre>
 * 反解用 3 在 mod 2³² 下的乘法逆元 {@code 0xAAAAAAAB}（{@code 3 × 0xAAAAAAAB = 0x200000001 ≡ 1}）。
 * 坐标只依赖 {@code i} 的低 20 bit，而 {@code randValue >> 2 == i} 对每个 {@code i} 有 4 个解
 * （低 2 位不同）⇒ 取低 2 位为 0 的那个即可。
 *
 * <h2>验证（{@code temp\luck-lcg\LcgVerify.java}，真 Java int32 语义）</h2>
 * <table border="1">
 *   <tr><th>命题</th><th>结果</th></tr>
 *   <tr><td>{@code inv(fwd(v)) == v}，100 万随机 int</td><td>1000000 / 1000000</td></tr>
 *   <tr><td>边界值 0 / 1 / −1 / {@code MIN_VALUE} / {@code MAX_VALUE} / 12345 / −12345</td><td>8 / 8</td></tr>
 *   <tr><td>{@code solve → fwd → 坐标 == 目标}，100 万随机</td><td>1000000 / 1000000</td></tr>
 *   <tr><td>反解出的 v 为负数（13.4 万样本，算术右移）</td><td>失败 0</td></tr>
 * </table>
 *
 * <p>⚠️ <b>这个类只 import {@code java.*}</b>（与 {@code ShanhaiHeatGate} 同款），
 * 可以脱离 MC 单独 {@code javac} 跑，好做离线自证。
 */
public final class ShanhaiLcgAim {

    /** 3 在 mod 2³² 下的乘法逆元。 */
    private static final int INV3 = 0xAAAAAAAB;

    /** 原版那一行的常数项。 */
    private static final int ADDEND = 1013904223;

    private ShanhaiLcgAim() {
    }

    /** 正向一步：{@code randValue = randValue * 3 + 1013904223}（Java int 自动回绕）。 */
    public static int fwd(int v) {
        return v * 3 + ADDEND;
    }

    /** 反解一步：给定"下一次 {@code fwd} 之后的值"，求"这一次 {@code fwd} 之前的值"。 */
    public static int inv(int vAfter) {
        return (vAfter - ADDEND) * INV3;
    }

    /**
     * 构造一个 {@code randValue}，使得<b>下一次</b> {@code getBlockRandomPos} 落在
     * {@code (x+dx, y+dy, z+dz)}。
     *
     * @param dx 相对 x 的偏移，<b>必须在 0..15</b>
     * @param dy 相对 y 的偏移，<b>必须在 0..15</b>
     * @param dz 相对 z 的偏移，<b>必须在 0..15</b>
     */
    public static int solve(int dx, int dy, int dz) {
        final int i = (dx & 15) | ((dz & 15) << 8) | ((dy & 15) << 16);
        return inv(i << 2);
    }

    /**
     * 由"基座 + 目标绝对坐标"直接算 {@code randValue}。
     *
     * @return {@code null} 表示目标不在基座覆盖的 16×16×16 范围内 ——
     *         <b>调用方必须据此跳过</b>，不许硬摆一个会落到别处的值。
     */
    public static Integer solveFor(int baseX, int baseY, int baseZ,
                                   int targetX, int targetY, int targetZ) {
        final int dx = targetX - baseX;
        final int dy = targetY - baseY;
        final int dz = targetZ - baseZ;
        if (!inRange16(dx) || !inRange16(dy) || !inRange16(dz)) {
            return null;
        }
        return solve(dx, dy, dz);
    }

    /** {@code v} 是否落在 {@code [0, 15]}（写成位运算，负数和 ≥16 一次判掉）。 */
    public static boolean inRange16(int v) {
        return (v & ~15) == 0;
    }

    /**
     * 离线自检（不依赖 MC）。
     *
     * @return 空串 = 通过；否则是失败原因
     */
    public static String selfTest() {
        // 1) inv ∘ fwd == id（含边界与负数）
        final int[] edges = {0, 1, -1, Integer.MIN_VALUE, Integer.MAX_VALUE, 12345, -12345, ADDEND};
        for (int v : edges) {
            if (inv(fwd(v)) != v) {
                return "inv(fwd(" + v + ")) != " + v;
            }
        }
        int seed = 0x5EED1234;
        for (int n = 0; n < 20000; n++) {
            seed = seed * 1103515245 + 12345;
            final int v = seed;
            if (inv(fwd(v)) != v) {
                return "inv(fwd(seed)) != seed at n=" + n;
            }
        }
        // 2) solve → fwd → 坐标 == 目标
        for (int dx = 0; dx < 16; dx++) {
            for (int dy = 0; dy < 16; dy++) {
                for (int dz = 0; dz < 16; dz++) {
                    final int x = -512 + dx;
                    final int y = 64 + dy;
                    final int z = 1024 + dz;
                    final Integer raw = solveFor(-512, 64, 1024, x, y, z);
                    if (raw == null) {
                        return "solveFor returned null for in-range " + dx + "," + dy + "," + dz;
                    }
                    final int vp = fwd(raw);
                    final int i = vp >> 2;
                    final int gx = -512 + (i & 15);
                    final int gy = 64 + (i >> 16 & 15);
                    final int gz = 1024 + (i >> 8 & 15);
                    if (gx != x || gy != y || gz != z) {
                        return "solve miss: want " + x + "," + y + "," + z
                                + " got " + gx + "," + gy + "," + gz;
                    }
                }
            }
        }
        // 3) 越界必须返回 null（不许硬算）
        if (solveFor(0, 0, 0, 16, 0, 0) != null) {
            return "solveFor accepted dx=16 (out of range)";
        }
        if (solveFor(0, 0, 0, -1, 0, 0) != null) {
            return "solveFor accepted dx=-1 (out of range)";
        }
        if (solveFor(0, 0, 0, 0, 16, 0) != null) {
            return "solveFor accepted dy=16 (out of range)";
        }
        if (!inRange16(0) || !inRange16(15) || inRange16(16) || inRange16(-1)) {
            return "inRange16 wrong";
        }
        return "";
    }
}
