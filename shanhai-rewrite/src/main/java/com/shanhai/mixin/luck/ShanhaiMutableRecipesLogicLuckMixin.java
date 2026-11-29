package com.shanhai.mixin.luck;

import com.gtladd.gtladditions.api.machine.logic.MutableRecipesLogic;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeCapabilityHolder;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.shanhai.common.luck.ShanhaiFieldSamplerRecipes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

/**
 * <b>功能一（机器侧概率改写）的模块半边</b>：把 gtladditions 的<b>候选配方集</b>换成"概率输入已删、概率产出拉满"的副本。
 *
 * <h2>为什么挂在这两个方法上（而不是模块自己的类里）</h2>
 * 归墟视界枢核（主机）那一半是 {@code PrimordialEngineRecipeLogic#lookupRecipeSet} 的返回值，
 * 而<b>模块</b>的候选集出口是 {@code PrimordialModuleRecipeLogic#lookupRecipeSet} ——
 * 那个文件不在本次允许改动的清单里，但它的 {@code shanhai$lookupRecipeSetInner()} 两个分支
 * <b>都调用 {@code super.lookupRecipeSet()}</b>（{@code :874} 与 {@code :878}）
 * ⇒ 在父类方法 RETURN 处动手，模块与主机（走父类那一支）一次覆盖。
 *
 * <h2>两个注入点各自解决什么</h2>
 * <ol>
 *   <li>{@code checkRecipe} HEAD 改<b>参数</b>：{@code matchRecipeInput} 在 simulate 模式下
 *       <b>不看概率、全要</b> ⇒ 不先把概率输入删掉，"料不齐"会让这条配方<b>根本进不了候选集</b>
 *       （玩家看到的是"没有配方"）。</li>
 *   <li>{@code lookupRecipeSet} RETURN 改<b>返回值</b>：候选集里的每一条换成副本，
 *       后续 {@code calculateParallel} → {@code multipleRecipe} → {@code getRecipeOutputChance}
 *       → {@code handleRecipeInput} → {@code buildFinalNormalRecipe} 全部吃副本
 *       ⇒ 概率输入既不限制并行、也不参与扣料，概率产出在<b>掷点之前</b>就已拉满。</li>
 * </ol>
 *
 * <h2>三条红线</h2>
 * <ol>
 *   <li><b>不改原件</b>：{@code ShanhaiFieldSamplerRecipes} 里每次都是 {@code recipe.copy()} 之后再动；</li>
 *   <li><b>没放采样器 ⇒ 逐位不变</b>：两个 handler 都先问 {@code active(machine)}，
 *       假时原样返回（连 {@code Set} 都不新建）；</li>
 *   <li><b>不碰 {@code ChanceBoostFunction} / 不碰 {@code getMaxParallel}</b>。</li>
 * </ol>
 * ⚠️ 本类 {@code require = 0} + 独立 {@code required:false} 配置：上游改 Kotlin 方法名时
 * 代价是"功能一在模块上不生效 + 一行 WARN"，不是把整合包打崩。
 */
@Mixin(value = MutableRecipesLogic.class, remap = false)
public abstract class ShanhaiMutableRecipesLogicLuckMixin {

    /** 这台机器（{@code MutableRecipesLogic<T>} 的 {@code getMachine()} 是 public）。 */
    private IRecipeCapabilityHolder shanhai$holder() {
        final IRecipeLogicMachine machine = ((MutableRecipesLogic<?>) (Object) this).getMachine();
        if (machine instanceof IRecipeCapabilityHolder) {
            return (IRecipeCapabilityHolder) machine;
        }
        return null;
    }

    /** ① 匹配阶段：先去掉概率输入（否则"料不齐"会被判成没配方）。 */
    @ModifyVariable(method = "checkRecipe", at = @At("HEAD"), argsOnly = true, require = 0)
    private GTRecipe shanhai$stripForMatch(GTRecipe recipe) {
        final IRecipeCapabilityHolder holder = this.shanhai$holder();
        return holder == null ? recipe : ShanhaiFieldSamplerRecipes.forMatch(recipe, holder);
    }

    /** ② 候选集出口：整集换成副本（概率输入删掉 + 概率产出拉满）。 */
    @Inject(method = "lookupRecipeSet", at = @At("RETURN"), cancellable = true, require = 0)
    private void shanhai$rewriteCandidates(CallbackInfoReturnable<Set<GTRecipe>> cir) {
        final IRecipeCapabilityHolder holder = this.shanhai$holder();
        if (holder == null) {
            return;
        }
        final Set<GTRecipe> in = cir.getReturnValue();
        final Set<GTRecipe> out = ShanhaiFieldSamplerRecipes.rewriteCandidates(holder, in);
        if (out != in) {
            cir.setReturnValue(out);
        }
    }
}
