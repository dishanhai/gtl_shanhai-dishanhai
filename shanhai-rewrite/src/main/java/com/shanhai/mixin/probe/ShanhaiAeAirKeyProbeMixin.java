package com.shanhai.mixin.probe;

import appeng.api.stacks.AEItemKey;

import com.shanhai.common.diag.ShanhaiAeAirKeyProbe;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 山海重构 · <b>只读探针：抓住"谁造了 AE2 的 {@code minecraft:air} key / 谁在读它"</b>。
 *
 * <h2>为什么必须用栈，而不是"看代码猜"</h2>
 * 本工程的铁律：<b>不许拿名字当判据</b>。怀疑某个调用点"看起来像"不算证据；
 * 这里在 AE2 自己的<b>写入点/读取点</b>插桩，打<b>运行期真实栈</b>（每类只打一次）。
 *
 * <h2>注入点（全部来自 {@code javap -c} 实证，不是猜）</h2>
 * <pre>
 *   AEItemKey.of(ItemLike)               RETURN   ← 唯一没有空栈保护的两个工厂之一
 *   AEItemKey.of(ItemLike, CompoundTag)  RETURN   ← 另一个
 *   AEItemKey.getReadOnlyStack()         HEAD     ← 刷 ERROR 的那一点（每调一次刷一次）
 * </pre>
 * 三者都在 {@code appeng.api.stacks.AEItemKey}（AE2 不经 MC 混淆 ⇒ {@code remap = false}）。
 *
 * <h2>🔴 只读 + 不拖崩</h2>
 * <ul>
 *   <li>不改返回值、不改参数（{@code getReadOnlyStack} 的插点连 {@code cancellable} 都没开）；</li>
 *   <li>{@code require = 0}：AE2 版本变了、方法签名对不上 ⇒ <b>静默不生效</b>，绝不打崩启动；</li>
 *   <li>注册在 {@code shanhai.probe.mixin.json}（{@code "required": false}），
 *       目标 mod 没装时那类永不加载 ⇒ 连失败都不会发生；</li>
 *   <li>热路径的判定被压到"一次字段比较"（{@code key.getItem() != Items.AIR} 直接 return）。</li>
 * </ul>
 * <p>判据 = 日志里出现 {@code [SHANHAI-PERF] ae_air_key_probe_online}（挂上了）
 * 与 {@code ae_air_key_created} / {@code ae_air_key_read}（真抓到的那一条栈）。
 */
@Mixin(value = AEItemKey.class, remap = false)
public class ShanhaiAeAirKeyProbeMixin {

    @Inject(method = "of(Lnet/minecraft/world/level/ItemLike;)Lappeng/api/stacks/AEItemKey;",
            at = @At("RETURN"), require = 0)
    private static void shanhai$probeOfItemLike(ItemLike itemLike, CallbackInfoReturnable<AEItemKey> cir) {
        try {
            ShanhaiAeAirKeyProbe.onCreated(cir.getReturnValue(), "of(ItemLike)");
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = "of(Lnet/minecraft/world/level/ItemLike;Lnet/minecraft/nbt/CompoundTag;)Lappeng/api/stacks/AEItemKey;",
            at = @At("RETURN"), require = 0)
    private static void shanhai$probeOfItemLikeTag(ItemLike itemLike, CompoundTag tag,
                                                   CallbackInfoReturnable<AEItemKey> cir) {
        try {
            ShanhaiAeAirKeyProbe.onCreated(cir.getReturnValue(), "of(ItemLike,CompoundTag)");
        } catch (Throwable ignored) {
        }
    }

    /**
     * 🔴 2026-11-29 修：这里原本写成 {@code CallbackInfo ci}，而目标方法是
     * {@code getReadOnlyStack()Lnet/minecraft/world/item/ItemStack;} —— <b>有返回值</b>
     * ⇒ Mixin 在运行期直接抛
     * {@code InvalidInjectionException: Invalid descriptor on …->@Inject::shanhai$probeReadOnlyStack(...)}
     * 并记一条 {@code Mixin apply failed}（冒烟里就是这条）。
     *
     * <p>🔴 <b>{@code require = 0} 压不住签名不匹配</b> —— 它只压"找不到注入点"。
     * 方法签名对不上属于<b>描述符非法</b>，无论 {@code require} 是几都会报。
     * ⇒ 有返回值的目标方法，{@code @Inject} 一律要用 {@link CallbackInfoReturnable}。
     */
    @Inject(method = "getReadOnlyStack()Lnet/minecraft/world/item/ItemStack;",
            at = @At("HEAD"), require = 0)
    private void shanhai$probeReadOnlyStack(CallbackInfoReturnable<ItemStack> cir) {
        try {
            ShanhaiAeAirKeyProbe.onReadOnlyStack((AEItemKey) (Object) this);
        } catch (Throwable ignored) {
        }
    }
}
