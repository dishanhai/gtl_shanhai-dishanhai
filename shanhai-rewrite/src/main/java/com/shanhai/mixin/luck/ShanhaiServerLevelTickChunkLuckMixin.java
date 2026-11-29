package com.shanhai.mixin.luck;

import com.shanhai.common.luck.ShanhaiLuckAim;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * <b>作物（①）与雷（②）在 {@code ServerLevel#tickChunk} 上的注入点。</b>
 *
 * <h2>🔴 为什么不是 {@code @Redirect}（2026-11-29 实测定案）</h2>
 * 整合包里的 {@code Radium}（社区名 {@code lithium}，jar 名 {@code radium-*.jar}）在同一个方法上挂了三个
 * {@code @Redirect}，占的正是我们要动的两个调用点：
 * <pre>
 *   lithium.mixins.json:alloc.chunk_random.ServerWorldMixin
 *     ->@Redirect::redirectTickGetRandomPosInChunk(SL;IIII)BlockPos   ← getBlockRandomPos
 *     ->@Redirect::redirectBlockStateTick(BlockState;SL;BlockPos;RS)V  ← BlockState#randomTick
 *     ->@Redirect::redirectFluidStateTick
 * </pre>
 * 它的 {@code injectors.defaultRequire = 1}（三个注解体里也没覆写 {@code require}）⇒
 * <b>抢赢 = 它注入失败 = 它抛 {@code InjectionError} = 服务端启动直接崩</b>。
 * 2026-11-29 把 {@code @Mixin} 的 priority 提到 1500 试过一次，日志立刻变成
 * {@code Skipping lithium...} + {@code Critical injection failure: Redirector redirectBlockStateTick}
 * + 崩在 {@code Bootstrap → GameData.<clinit>} —— <b>这条路是结构性死路，别再试</b>。
 *
 * <h2>✅ 现在的做法：{@code @Inject(shift = BEFORE)} + 改 LCG 状态</h2>
 * 取证证实两件好事：① Radium 和原版读的是<b>同一份 {@code Level.randValue}</b>
 * （两侧字节码偏移 2/10 逐条同构）；② 它<b>只占调用点</b>。
 * ⇒ 在调用之前把 LCG 摆好，<b>谁去算都会算出目标格</b>，返回值一个字节不用改。
 * 数学与验证见 {@link com.shanhai.common.luck.ShanhaiLcgAim}（真 Java 验到 100 万次全中）。
 *
 * <p>🔑 <b>顺序为什么天然安全</b>：{@code shift = BEFORE} 的语义就是"插在那条 INVOKE 之前"，
 * 而 {@code @Redirect} 是把那条 INVOKE 换成自己的 handler 调用 ⇒ 最终字节码必定是
 * 「我们的代码 → handler 调用」，<b>改状态在先</b>。
 * 2026-11-29 已用 {@code javap} 在导出类里验到：{@code shanhai$probeU1InjectBeforePick}
 * 出现 2 次（定义 + 调用）⇒ 共存成立。
 *
 * <h2>删掉即回原版</h2>
 * 没有预约时两个 handler 都<b>直接 return、一个字节都不写</b> ⇒ 行为与原版逐位相同。
 * ⚠️ 本类只改<b>随机数</b>：没有 {@code setBlock}、没有 {@code spawnEntity}、没有改 NBT。
 * 落雷的最终落点仍由原版 {@code findLightningTargetAround} 决定（避雷针/柱内生物优先是<b>非随机</b>规则，
 * 按取证结论"接受 vanilla 解算优先"，不掺手）。
 *
 * <h2>⚠️ 生长判定不在本类</h2>
 * 那个调用点也被 Radium 占着，且它需要换 {@code RandomSource} 实参而不是改 LCG 状态
 * （{@code randomTick} 用的是 {@code Level.random}，不是 {@code randValue}）⇒
 * 落在 {@link ShanhaiBlockStateTickLuckMixin}（注 {@code BlockBehaviour.BlockStateBase}，
 * 取证确认 Radium 三个 target 里<b>没有</b>它 ⇒ 零冲突）。
 */
@Mixin(ServerLevel.class)
public abstract class ShanhaiServerLevelTickChunkLuckMixin {

    /** 这一趟 tick 的是哪个 chunk（给"没有玩家参数"的注入点做 O(1) 命中用）。 */
    @Inject(method = "tickChunk", at = @At("HEAD"), require = 0)
    private void shanhai$beginChunk(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        ShanhaiLuckAim.beginChunk(chunk);
    }

    @Inject(method = "tickChunk", at = @At("RETURN"), require = 0)
    private void shanhai$endChunk(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        ShanhaiLuckAim.endChunk();
    }

    // ================================================================ ② 雷门

    /**
     * 雷门：{@code this.random.nextInt(100000) == 0}。
     *
     * <p>这一处 <b>Radium 没占</b>（它三个 target 里没有这个 {@code nextInt}）⇒ {@code @Redirect} 能正常挂上。
     * 2026-11-29 用 {@code javap} 验过：{@code shanhai$lightningGate} 出现 2 次（定义 + 调用）。
     *
     * <p>🟢 <b>{@code ordinal = 0} 已二次确认</b>：反编译源码 {@code ServerLevel.java:408} 逐字
     * {@code if (flag && this.isThundering() && this.random.nextInt(100000) == 0)} ——
     * 它是 {@code tickChunk} 里最早的那一处 {@code nextInt}；方法里另一处是 {@code :433} 的
     * {@code nextInt(16)}（冰/雪），ordinal 1。
     *
     * <p>语义：<b>先让原生抽掉</b>再把返回值改成 0 ⇒ {@code Level.random} 的序列逐位不变，
     * 被改的只是"这一次算不算命中"。
     */
    @Redirect(method = "tickChunk",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextInt(I)I", ordinal = 0),
            require = 0)
    private int shanhai$lightningGate(RandomSource random, int bound) {
        final int real = random.nextInt(bound);      // ★ 先消耗：这一抽照原生走
        if (bound != 100000) {
            // 万一 ordinal 判错（挂到了别处）⇒ 立刻原样放行，绝不动别人的抽取
            return real;
        }
        final ServerLevel self = (ServerLevel) (Object) this;
        return ShanhaiLuckAim.lightningGateHit(self) ? 0 : real;
    }

    // ================================================================ ② 雷落点基座（A 路线）

    /**
     * 雷落点基座：{@code getBlockRandomPos(i, 0, j, 15)}（{@code tickChunk} 里 ordinal=0 的那一处）。
     *
     * <p>{@code y} 基座是常量 <b>0</b> ⇒ 完全不需要 {@code @Local}。
     * 落雷的 y 本来就不重要（原版紧接着 {@code findLightningTargetAround} 从基座向上找高度图）。
     */
    @Inject(method = "tickChunk",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerLevel;getBlockRandomPos(IIII)Lnet/minecraft/core/BlockPos;",
                    ordinal = 0,
                    shift = At.Shift.BEFORE),
            require = 0)
    private void shanhai$aimLightningBase(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        final ServerLevel self = (ServerLevel) (Object) this;
        final int baseX = chunk.getPos().getMinBlockX();
        final int baseZ = chunk.getPos().getMinBlockZ();
        final Integer value = ShanhaiLuckAim.lightningBaseRandValue(self, baseX, baseZ);
        if (value != null) {
            ((ShanhaiLevelRandomAccessor) (Object) self).shanhai$setRandValue(value);
        }
    }

    // ================================================================ ① 随机刻选点（A 路线）

    /**
     * 随机刻选点：{@code getBlockRandomPos(i, k1, j, 15)}（{@code tickChunk} 里 ordinal=2 的那一处）。
     *
     * <p>y 基座 {@code k1} 是局部变量。想按序号抓局部变量太脆，而本工程用的 Sponge Mixin 0.8.5
     * <b>没有可用的 {@code @Local}</b>（2026-11-29 编译期报"找不到符号"验证过）⇒
     * 改成由 {@link #shanhai$captureSectionBaseY} 在上游那个 {@code SectionPos.sectionToBlockCoord}
     * 静态调用处顺手记进 ThreadLocal，这里读出来。两步都是 public API，没有硬编码序号。
     */
    @Inject(method = "tickChunk",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerLevel;getBlockRandomPos(IIII)Lnet/minecraft/core/BlockPos;",
                    ordinal = 2,
                    shift = At.Shift.BEFORE),
            require = 0)
    private void shanhai$aimCropPick(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        final Integer baseY = ShanhaiLuckAim.currentSectionBaseY();
        if (baseY == null) {
            return;                       // 没记到 ⇒ 宁可不改，也不拿错的基座去摆（会落到别的格）
        }
        final ServerLevel self = (ServerLevel) (Object) this;
        final Integer value = ShanhaiLuckAim.cropPickRandValue(self,
                chunk.getPos().getMinBlockX(), baseY, chunk.getPos().getMinBlockZ());
        if (value != null) {
            ((ShanhaiLevelRandomAccessor) (Object) self).shanhai$setRandValue(value);
        }
    }

    /**
     * 记下"当前 section 的 y 基座"——把 {@code SectionPos.sectionToBlockCoord(j1)} 的返回值
     * <b>原样返回</b>，只顺手记一笔。
     *
     * <p>那个调用在 {@code tickChunk} 里只有一处（源码 {@code :474}），所以记下的必然是当前 section。
     *
     * <p>🔴 <b>handler 为什么不能是 {@code static}</b>（2026-11-29 实测报错过）：
     * {@code @Redirect} 的 handler 的 {@code static} 修饰符要跟<b>被注入的那个方法</b>
     * （这里是 {@code tickChunk}，实例方法）一致，<b>不是</b>跟被重定向的那个调用
     * （{@code SectionPos.sectionToBlockCoord}，静态）一致。
     * 写成 {@code static} 会判
     * 「{@code 'static' modifier of handler method does not match target}」，并且这是
     * {@code InvalidInjectionException} ⇒ <b>整个 mixin apply failed</b>。
     */
    @Redirect(method = "tickChunk",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/core/SectionPos;sectionToBlockCoord(I)I"),
            require = 0)
    private int shanhai$captureSectionBaseY(int sectionY) {
        final int baseY = SectionPos.sectionToBlockCoord(sectionY);
        ShanhaiLuckAim.noteSectionBaseY(baseY);
        return baseY;
    }
}
