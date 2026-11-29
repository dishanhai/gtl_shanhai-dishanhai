package com.shanhai.client.render.blackhole.kerr;

/**
 * 山海重构 · 克尔渲染件用到的<b>两个 JDK 20/21 才有的 API 的等价实现</b>（本工程 `--release 17`）。
 *
 * <h2>为什么必须有这个类（不是"顺手抽个工具"）</h2>
 * 上游那份代码用 JDK 21 编译，里面用了两个<b>在 Java 17 里不存在</b>的平台 API：
 * <ul>
 *   <li>{@code Math.clamp(double,double,double)} —— <b>Java 21</b> 才加（{@code JDK-8301226}）；</li>
 *   <li>{@code Float.float16ToFloat(short)} —— <b>Java 20</b> 才加（{@code JDK-8281294}）。</li>
 * </ul>
 * 本工程的 {@code build.gradle} 写死 {@code options.release = 17}（编译用 JDK 21 toolchain、
 * 但只准用 17 的 API 面）⇒ 直接用那两个 API 会得到
 * {@code 错误: 找不到符号 / 符号: 方法 clamp(double,double,double) 位置: 类 Math}。
 * 实测：把上游文件原样搬进来后 {@code javac --release 17} 报 16 处这种错（12 处 clamp + 4 处 half16）。
 *
 * <h2>语义必须与 JDK 版本一致（这一节是判据，别改）</h2>
 * <ul>
 *   <li>{@code clamp}：{@code Math.min(hi, Math.max(lo, value))} —— 与 JDK 21 的
 *       {@code Math.clamp} 在 {@code lo < hi} 时<b>逐位一致</b>；{@code NaN} 入参得 {@code NaN}
 *       （两个 min/max 都会把它传出去），这也是 JDK 的行为。
 *       所有调用点传的都是常量区间（{@code lo < hi} 恒成立），所以不需要 JDK 那条
 *       "min > max 抛 IllegalArgumentException" 的分支 —— 但这里仍然写了，免得以后有人
 *       拿变量进来时静默变成"永远返回 hi"。</li>
 *   <li>{@code halfToFloat}：IEEE 754 binary16 → binary32。四种情形（±0 / 次正规 / 正规 / inf·NaN）
 *       逐个展开，不是"乘个 65536 糊过去"。</li>
 * </ul>
 *
 * <p>⚠️ <b>这是本移植唯一一处"改了上游的写法"</b>（除 package / 资源命名空间 / 类型名 / 机器类适配
 * 之外）。改动是<b>纯语法映身</b>：调用点只是把 {@code Math.clamp(} 换成 {@code KerrMath.clamp(}、
 * {@code Float.float16ToFloat(} 换成 {@code KerrMath.halfToFloat(}，参数一个都没动。
 */
final class KerrMath {

    private KerrMath() {}

    /** {@code Math.clamp(double,double,double)}（Java 21）的等价实现。 */
    static double clamp(double value, double min, double max) {
        if (!(min < max)) {
            if (min == max) {
                return min;
            }
            throw new IllegalArgumentException("min > max: " + min + " > " + max);
        }
        return Math.min(max, Math.max(min, value));
    }

    /** {@code Math.clamp(float,float,float)}（Java 21）的等价实现。 */
    static float clamp(float value, float min, float max) {
        if (!(min < max)) {
            if (min == max) {
                return min;
            }
            throw new IllegalArgumentException("min > max: " + min + " > " + max);
        }
        return Math.min(max, Math.max(min, value));
    }

    /** {@code Math.clamp(int,int,int)}（Java 21）的等价实现。 */
    static int clamp(int value, int min, int max) {
        if (min > max) {
            throw new IllegalArgumentException("min > max: " + min + " > " + max);
        }
        return Math.min(max, Math.max(min, value));
    }

    /**
     * {@code Float.float16ToFloat(short)}（Java 20）的等价实现：IEEE 754 binary16 → binary32。
     *
     * <p>用法唯一一处：{@code CompactHdrPostProcessing.pollMeter} 从 RGBA16F 的
     * {@code glGetTexImage} 回读里解出<b>半精度</b>的 alpha（自动曝光的测光值）。
     * 阶段一（只有克尔/我们两态，白洞不接渲染）这条路径不会走到，
     * 但<b>必须编译得过、且真被走到时数是对的</b> —— 所以按规范逐情形实现，不做近似。
     */
    static float halfToFloat(short halfBits) {
        final int bits = halfBits & 0xFFFF;
        final int sign = bits >>> 15;
        final int exponent = (bits >>> 10) & 0x1F;
        final int mantissa = bits & 0x3FF;
        final int out;
        if (exponent == 0) {
            if (mantissa == 0) {
                out = sign << 31;                                   // ±0
            } else {
                // 次正规：把它规格化（找最高位，指数随左移次数下移）
                //
                // 🔴 这里的 113（= 127 − 14）是<b>手算核对过</b>的，别"顺手简化"成 127−15：
                //    binary16 次正规值 = m × 2^-10 × 2^-14 = m × 2^-24（m ∈ 1..1023）。
                //    左移 shift 次让 bit10 置位后，m 的最高位在 (10 − shift) ⇒ 值 = 1.f × 2^(10−shift−24)
                //    ⇒ 指数域 = (10 − shift − 24) + 127 = 113 − shift。
                //    实测对照（改前是 112 − shift，<b>整整差一倍</b>）：
                //      0x0001 → 应为 2^-24 = 5.9604645e-8（改前给 2.9802322e-8 ✗）
                //      0x03FF → 应为 6.0975552e-5（改前给 3.0487776e-5 ✗）
                int mant = mantissa;
                int shift = 0;
                while ((mant & 0x400) == 0) {
                    mant <<= 1;
                    shift++;
                }
                mant &= 0x3FF;
                out = (sign << 31) | ((113 - shift) << 23) | (mant << 13);
            }
        } else if (exponent == 0x1F) {
            out = (sign << 31) | 0x7F800000 | (mantissa << 13);      // ±inf / NaN（保尾数）
        } else {
            out = (sign << 31) | ((exponent - 15 + 127) << 23) | (mantissa << 13);
        }
        return Float.intBitsToFloat(out);
    }
}
