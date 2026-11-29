package com.shanhai.mixin.luck;

import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 读写 {@link Level#randValue}（{@code protected int}，随机刻/落雷选点用的那个后门 LCG 状态）。
 *
 * <h2>为什么必须挂在 {@code Level} 上，不能挂 {@code ServerLevel}</h2>
 * {@code randValue} 与 {@code getBlockRandomPos(IIII)} 都<b>声明在 {@code Level} 上</b>
 * （{@code Level.java:92} / {@code :913}），{@code ServerLevel} 只是继承。
 * 而 {@code @Shadow} / {@code @Accessor} <b>只对目标类自己的成员生效</b>
 * ⇒ 在 {@code @Mixin(ServerLevel.class)} 里取不到它（2026-11-29 踩过同族的
 * 「{@code @Shadow method addDataSlot ... was not located」）。
 *
 * <h2>为什么用 {@code @Accessor} 而不是反射</h2>
 * 这个字段<b>每次选点都要读一次</b>（{@code tickChunk} 的随机刻循环里 up to 每区块每 tick 若干次），
 * 反射每次都要查字段表；而且混淆后名字会变。{@code @Accessor} 由注解处理器走 refmap，生产环境同样有效。
 *
 * <h2>用法</h2>
 * <pre>
 *   ((ShanhaiLevelRandomAccessor) (Object) serverLevel).shanhai$setRandValue(v);
 * </pre>
 * 运行时 {@code this} 就是 {@code ServerLevel}（{@code Level} 的子类），强转成立。
 */
@Mixin(Level.class)
public interface ShanhaiLevelRandomAccessor {

    @Accessor("randValue")
    int shanhai$getRandValue();

    @Accessor("randValue")
    void shanhai$setRandValue(int value);
}
