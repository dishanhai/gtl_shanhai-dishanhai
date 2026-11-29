package com.shanhai.mixin.luck;

import com.shanhai.common.luck.ShanhaiLuckAim;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * <b>作物生长判定的那一半（③ 之前缺失的一环）。</b>
 *
 * <h2>为什么不能继续写在 {@code tickChunk} 上</h2>
 * 原来是在 {@code ServerLevel#tickChunk} 的 {@code BlockState#randomTick(...)} 调用点上做
 * {@code @Redirect}，但那个点被 {@code Radium} 的 {@code redirectBlockStateTick} 占着
 * （它 {@code require = 1}，抢赢就崩）⇒ 那条路在装了 Radium 的环境里<b>注定被 skip</b>。
 *
 * <h2>为什么 {@code BlockStateBase} 是安全锚点（取证结论）</h2>
 * Radium 只占<b>调用点</b>，而 {@code BlockBehaviour$BlockStateBase#randomTick(ServerLevel, BlockPos, RandomSource)}
 * 是<b>被调用方</b>，它的三个 target 里没有它；而且它自己<b>最终仍会调用</b>
 * {@code Block#randomTick(BlockState, ServerLevel, BlockPos, RandomSource)}
 * （javap 已确认方法体就是原版分发：{@code getBlock()} → {@code asState()} → {@code Block.m_213898_}）。
 * ⇒ 在这条边上做 {@code @Redirect} 与 Radium <b>零冲突</b>，且它在场时我们照样生效。
 *
 * <h2>为什么这里必须换 {@code RandomSource} 实参，而不是改 LCG 状态</h2>
 * 作物（小麦/胡萝卜/甘蔗…）的 {@code randomTick} 读的是 {@code Level.random}
 * （{@code this.random}），<b>不是</b> {@code Level.randValue} 那条后门 LCG
 * ⇒ 改 {@code randValue} 对它们无效。所以这里把实参换成
 * {@link com.shanhai.common.luck.ShanhaiLuckRandom} 代理源：<b>每一次抽取都先让原生真抽一次</b>，
 * 只把返回值改成"判定通过" ⇒ 随机流逐位不变，被改的只有"这一次算不算长"。
 *
 * <p>⚠️ 只对<b>预约过的目标格</b>生效；其余格拿到的是原样的 {@code random}（同一个对象引用）。
 * 删掉本类 ⇒ 行为回到原版。
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class ShanhaiBlockStateTickLuckMixin {

    /**
     * 拦 {@code BlockStateBase#randomTick} 里对 {@code Block#randomTick} 的调用，
     * 命中预约格时换掉第 4 个实参（随机源）。
     *
     * <p>handler 签名 = 被 {@code @Redirect} 的那个方法的参数（{@code Block} 是接收者）。
     */
    @Redirect(method = "randomTick",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/Block;randomTick(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"),
            require = 0)
    private void shanhai$growthRandom(Block block, BlockState state, ServerLevel level,
                                      BlockPos pos, RandomSource random) {
        final RandomSource use = ShanhaiLuckAim.growthRandom(level, pos, random);
        block.randomTick(state, level, pos, use);
    }
}
