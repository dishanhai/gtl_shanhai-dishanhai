package com.shanhai.mixin.probe;

import com.shanhai.common.diag.ShanhaiJeiQueryProbe;

import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.library.recipes.PluginManager;
import mezz.jei.library.recipes.collect.RecipeTypeData;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.stream.Stream;

/**
 * 山海重构 · <b>只读性能探针：「JEI 每次配方查询花了多少毫秒、返回多少条」</b>。
 *
 * <h2>为什么挂在 JEI 的这个方法上</h2>
 * 用户报「用配方编辑器时 JEI 非常卡、卡的时候点查看配方都点不开」。
 * 「点查看配方」在 JEI 里最终只有一条路：
 * <pre>
 *   RecipesGui / RecipeGuiLogic → RecipeLookup → RecipeManagerInternal#getRecipesStream
 *       → PluginManager#getRecipes(RecipeTypeData, IFocusGroup, boolean)   ← 本 mixin
 * </pre>
 * 先例（同工程、已实机验证过的注入点）：{@code ShanhaiJeiRecipeOrderMixin} 注的就是同一个方法。
 *
 * <h2>🔴 只读纪律</h2>
 * <ul>
 *   <li>{@code HEAD} 只写一个线程本地的 {@code nanoTime}；{@code RETURN} 只把返回的流包一层
 *       {@code peek} 打点 ⇒ <b>元素、顺序、短路语义、物化时机一个都没动</b>；</li>
 *   <li>本 mixin 不认识 JEI 之外的任何类，也不写 JEI 的任何字段；</li>
 *   <li>{@code require = 0} 且整段包 {@code try/catch}：<b>探针坏了 = 静默等于不存在</b>，
 *       绝不让"加了个探针"变成"JEI 打不开"（本工程血账：探针不许把宿主拖下水）；</li>
 *   <li>打进日志的行由 {@link ShanhaiJeiQueryProbe} 统一做 <b>30 秒固定窗</b>汇总（每窗最多一行）。</li>
 * </ul>
 *
 * <p>⚠️ 注册位置：{@code shanhai.probe.mixin.json}（{@code "required": false}）。
 * 该配置里所有 mixin 的 {@code defaultRequire = 0} ⇒ 目标方法名/描述符对不上时
 * 只是"这条插点没生效"，不会打崩启动。判据 = 日志里有没有 {@code [SHANHAI-PERF] jei_getRecipes_probe_online}。
 */
@Mixin(value = PluginManager.class, remap = false)
public class ShanhaiJeiQueryProbeMixin {

    /** 目标方法描述符（写全：同名重载有三个，只写名字会一次匹配到 3 个）。 */
    private static final String TARGET =
            "getRecipes(Lmezz/jei/library/recipes/collect/RecipeTypeData;Lmezz/jei/api/recipe/IFocusGroup;Z)Ljava/util/stream/Stream;";

    @Inject(method = TARGET, at = @At("HEAD"), require = 0)
    private void shanhai$perfQueryHead(RecipeTypeData<?> recipeTypeData, IFocusGroup focusGroup,
                                       boolean includeHidden, CallbackInfoReturnable<Stream<?>> cir) {
        try {
            ShanhaiJeiQueryProbe.begin();
        } catch (Throwable ignored) {
        }
    }

    @Inject(method = TARGET, at = @At("RETURN"), cancellable = true, require = 0)
    private void shanhai$perfQueryReturn(RecipeTypeData<?> recipeTypeData, IFocusGroup focusGroup,
                                         boolean includeHidden, CallbackInfoReturnable<Stream<?>> cir) {
        try {
            final Stream<?> in = cir.getReturnValue();
            if (in == null || recipeTypeData == null) {
                return;
            }
            Object uid = null;
            try {
                uid = recipeTypeData.getRecipeCategory().getRecipeType().getUid();
            } catch (Throwable ignored) {
                // 取不到 uid 不影响计时
            }
            final boolean focused = focusGroup != null && !focusGroup.isEmpty();
            final Stream<?> wrapped = ShanhaiJeiQueryProbe.wrap(in, uid, focused);
            if (wrapped != null && wrapped != in) {
                cir.setReturnValue(wrapped);
            }
        } catch (Throwable ignored) {
        }
    }
}
