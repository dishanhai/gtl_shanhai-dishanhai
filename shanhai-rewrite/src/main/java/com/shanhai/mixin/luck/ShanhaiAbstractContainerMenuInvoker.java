package com.shanhai.mixin.luck;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 拿到 {@link AbstractContainerMenu#addDataSlot(DataSlot)}（{@code protected}）。
 *
 * <h2>为什么不能用 {@code @Shadow}（2026-11-29 冒烟实测）</h2>
 * {@code addDataSlot} 定义在 <b>父类 {@code AbstractContainerMenu}</b>，而 {@code @Shadow}
 * <b>只能 shadow 目标类自己的方法</b> ⇒ 在 {@code @Mixin(EnchantmentMenu.class)} 里写
 * {@code @Shadow protected abstract DataSlot addDataSlot(...)} 会被判
 * 「{@code @Shadow method addDataSlot ... was not located in the target class}」，
 * 整个 {@code ShanhaiEnchantmentMenuLuckMixin} <b>apply failed</b>（附魔那条功能整体失效）。
 *
 * <h2>为什么也不能直接 {@code this.addDataSlot(...)}</h2>
 * mixin 类在<b>编译期并不继承</b>目标类 ⇒ {@code this} 上找不到那个方法，编译不过。
 *
 * <h2>所以：{@code @Invoker} 接口 + 强转 {@code this}</h2>
 * 运行时 {@code this} 就是 {@code EnchantmentMenu} 实例（{@code AbstractContainerMenu} 的子类），
 * 而本接口被 mixin 注入到 {@code AbstractContainerMenu} ⇒ 强转成立、方法可调。
 */
@Mixin(AbstractContainerMenu.class)
public interface ShanhaiAbstractContainerMenuInvoker {

    @Invoker("addDataSlot")
    DataSlot shanhai$invokeAddDataSlot(DataSlot slot);
}
