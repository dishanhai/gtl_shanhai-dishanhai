package com.shanhai.mixin.luck;

import com.shanhai.common.luck.ShanhaiLuckDurability;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.DigDurabilityEnchantment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * <b>④ 耐久</b>：让"附魔了耐久"的物品在<b>背包里有采样器且模式 = ③</b> 时不再掉耐久。
 *
 * <h2>一、注入点是哪一个随机判定（取证报告 §2.4）</h2>
 * <pre>
 *   ItemStack#hurt(int, RandomSource, ServerPlayer)
 *     :  int i = EnchantmentHelper.getItemEnchantmentLevel(UNBREAKING, this);
 *     :  for (k = 0; i &gt; 0 &amp;&amp; k &lt; amount; ++k)
 *     :     if (DigDurabilityEnchantment.shouldIgnoreDurabilityDrop(this, i, random)) ++j;   ← 就是这一处
 * </pre>
 * {@code shouldIgnoreDurabilityDrop} 内部（javap 逐步）：
 * <pre>
 *   0: getItem / 4: instanceof ArmorItem / 7: ifeq 24
 *   10: RandomSource.nextFloat() … 22: iconst_0; ireturn      ← 盔甲：60% 直接"要掉耐久"
 *   24: iload_1; 26: iconst_1; 27: iadd; 28: nextInt(I)        ← 抽 2
 * </pre>
 *
 * <h2>二、为什么选"拦判定返回值"（方案 a）而不是去改那两抽（方案 b）</h2>
 * 方案 b 会让<b>盔甲分支必然多耗一抽</b>（原本 {@code nextFloat<0.6} 提前 return，强制进入后还要再抽一次
 * {@code nextInt}）⇒ 改动的是<b>该实体后续整条随机流</b>。
 * 方案 a 是"<b>先跑完原生判定（把该抽的抽完）再返回 true</b>"⇒ <b>零随机扰动</b>。
 * 代价（如实写进报告）：严格说它改的是"随机判定的布尔结果"，比"改随机数"差一层。
 *
 * <h2>三、玩家从哪来</h2>
 * 判定本身是<b>静态方法、没有实体参数</b>，但上游那一层就带着持有者：
 * {@code hurtAndBreak(int, T entity, Consumer<T>)} 的 HEAD 把 {@code entity} 记进线程内上下文，
 * 判定处再问"当前是不是一个带采样器的玩家"（{@link ShanhaiLuckDurability#active()}）。
 */
@Mixin(ItemStack.class)
public abstract class ShanhaiItemStackLuckMixin {

    /** 进 {@code hurtAndBreak}：记下"当前是谁在掉耐久"。 */
    @Inject(method = "hurtAndBreak", at = @At("HEAD"), require = 0)
    private void shanhai$enterHurtAndBreak(int amount, LivingEntity entity, Consumer<LivingEntity> onBroken,
                                           CallbackInfo ci) {
        ShanhaiLuckDurability.enter(entity);
    }

    /** 出 {@code hurtAndBreak}：清空（深度计数，最外层才清）。 */
    @Inject(method = "hurtAndBreak", at = @At("RETURN"), require = 0)
    private void shanhai$exitHurtAndBreak(int amount, LivingEntity entity, Consumer<LivingEntity> onBroken,
                                          CallbackInfo ci) {
        ShanhaiLuckDurability.exit();
    }

    /**
     * 拦 {@code shouldIgnoreDurabilityDrop} 的<b>返回值</b>。
     *
     * <p>★ 顺序是硬的：<b>先</b>调原生（把该抽的随机数抽掉）<b>再</b>决定返回什么。
     * 反过来的话整条随机流会错位（这正是方案 b 的病根）。
     */
    @Redirect(method = "hurt",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/enchantment/DigDurabilityEnchantment;shouldIgnoreDurabilityDrop(Lnet/minecraft/world/item/ItemStack;ILnet/minecraft/util/RandomSource;)Z"),
            require = 0)
    private boolean shanhai$ignoreDurability(ItemStack stack, int unbreakingLevel, RandomSource random) {
        final boolean real = DigDurabilityEnchantment.shouldIgnoreDurabilityDrop(stack, unbreakingLevel, random);
        return ShanhaiLuckDurability.active() || real;
    }
}
