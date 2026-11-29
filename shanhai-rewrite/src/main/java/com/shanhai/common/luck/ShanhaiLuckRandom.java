package com.shanhai.common.luck;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;

/**
 * <b>改随机数的代理源</b>：每一次抽取都<b>先让原生源真抽一次</b>（消耗掉），
 * 再把返回值换成"让判定通过"的那一个。
 *
 * <h2>为什么用代理而不是改 {@code Level.random} 的状态</h2>
 * <ol>
 *   <li><b>先消耗 ⇒ 随机流逐位不变</b>：{@code Level.random} 是整层共享的单实例，
 *       一旦 {@code setSeed} 或跳抽，冰/雪、刷怪、天气全部跟着变。这里一次都没有跳过抽取。</li>
 *   <li><b>只在"那一格、那一 tick"生效</b>：本对象只由
 *       {@link ShanhaiLuckAim#growthRandom} 在命中预约时创建，并且只交给
 *       {@code BlockState#randomTick(level, pos, random)} 的那一个实参
 *       ⇒ 同一 tick 里其它方块拿到的仍然是原生源。</li>
 *   <li><b>删掉即回原版</b>：不注入时 {@code growthRandom} 直接返回入参本身。</li>
 * </ol>
 *
 * <h2>返回值为什么这么定</h2>
 * <pre>
 *   nextInt(bound)    → 0     作物/竹子/可可/浆果/地狱疣 的判据都是 nextInt(n) == 0
 *   nextDouble()      → 0.0   海带/藤蔓 的判据是 nextDouble() &lt; growPerTickProbability
 *   nextBoolean()     → true  兜底（1.20.1 这些作物里没有用它做生长判定）
 *   其余              → 0 / 0.0 / 0L（同样先消耗）
 * </pre>
 * ⚠️ 本类<a>不</a>保证"只影响生长判定"：目标的 {@code randomTick} 里若还有别的抽取
 * （例如 {@code StemBlock} 抽方向），那些也会拿到 0。这是"用一次代理换掉整段随机"的
 * 已知代价，写在实现报告里（见「没把握的」一节）。
 */
public final class ShanhaiLuckRandom implements RandomSource {

    private final RandomSource real;

    public ShanhaiLuckRandom(RandomSource real) {
        this.real = real;
    }

    /** 被代理的原生源（诊断用）。 */
    public RandomSource unwrap() {
        return this.real;
    }

    @Override
    public RandomSource fork() {
        return this.real.fork();
    }

    @Override
    public PositionalRandomFactory forkPositional() {
        return this.real.forkPositional();
    }

    @Override
    public void setSeed(long seed) {
        this.real.setSeed(seed);
    }

    @Override
    public int nextInt() {
        this.real.nextInt();
        return 0;
    }

    @Override
    public int nextInt(int bound) {
        this.real.nextInt(bound);
        return 0;
    }

    @Override
    public long nextLong() {
        this.real.nextLong();
        return 0L;
    }

    @Override
    public boolean nextBoolean() {
        this.real.nextBoolean();
        return true;
    }

    @Override
    public float nextFloat() {
        this.real.nextFloat();
        return 0.0F;
    }

    @Override
    public double nextDouble() {
        this.real.nextDouble();
        return 0.0D;
    }

    @Override
    public double nextGaussian() {
        this.real.nextGaussian();
        return 0.0D;
    }

    @Override
    public void consumeCount(int count) {
        this.real.consumeCount(count);
    }

    @Override
    public String toString() {
        return "ShanhaiLuckRandom[" + this.real + "]";
    }
}
