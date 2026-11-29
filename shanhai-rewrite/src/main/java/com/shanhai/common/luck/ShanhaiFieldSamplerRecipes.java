package com.shanhai.common.luck;

import com.gregtechceu.gtceu.api.capability.recipe.IRecipeCapabilityHolder;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * <b>功能一</b>：概率场采样器放进机器的「额外挂载槽」⇒ <b>概率消耗 0% / 概率产出 100%</b>。
 *
 * <h2>一、我们改的是什么（用户 2026-11-29 已拍板选 B）</h2>
 * <pre>
 *   概率消耗锁 0%  =  <b>把这个 Content 从配方副本里整条删掉</b>（不是 chance=0）
 *                    理由（取证结论）：{@code copy.chance=0} 只让 {@code fillContent(simulated=false)} 跳过不扣料，
 *                    但 {@code matchRecipeInput} 走 {@code isSimulate=TRUE}，其 simulated 分支
 *                    {@code contentList.add(cont.content)} <b>不看概率全要</b> ⇒ 物品仍须在库存里。
 *   概率产出 100%  =  {@code copy.chance = copy.maxChance}（让 {@code getRecipeOutputChance} 走
 *                    {@code chance>=maxChance} 直通分支、根本不掷点）
 * </pre>
 *
 * <h2>二、改的是<b>副本</b>（绝不改原件）</h2>
 * 每一次都 {@code recipe.copy()} 之后在副本上动 {@code inputs}/{@code outputs}。
 * 原件是配方注册表里的那一份、被整个整合包共享 —— 动它就是"全球所有机器都变凶"。
 * <b>与原位一致时返回入参本身</b>（连副本都不建）⇒ 没放采样器的机器开销为 0、行为逐位不变。
 *
 * <h2>三、生效位置（与上游 gtladditions「终焉曲折量子波动矩阵」同一层）</h2>
 * 上游改的是 {@code Content.chance}/{@code Content.maxChance}，作用在<b>配方匹配/装配阶段</b>的副本上；
 * 本条也落在同一层：候选配方集被"换成本副本"之后，后续的
 * {@code checkRecipe} → {@code calculateParallel} → {@code multipleRecipe} → {@code getRecipeOutputChance}
 * → {@code handleRecipeInput} → {@code buildFinalNormalRecipe} 全部吃的是副本
 * ⇒ 既不影响并行计算（被删掉的概率输入不再限制并行），也在扣料之前生效。
 *
 * <h2>四、门槛与范围</h2>
 * 门槛 = 额外挂载槽里<b>数量 ≥ 1</b>（不是 64；判据见 {@link ShanhaiLuckState#hasSampler(IRecipeCapabilityHolder)}）。
 * 范围 = <b>那台机器自己的配方</b>：判据入参就是"正在跑这条配方的那台机器"。
 *
 * <h2>五、有意不做的两件事</h2>
 * <ol>
 *   <li><b>不碰 {@code ChanceBoostFunction}</b>（那是只读接口，上游也只读它）；</li>
 *   <li><b>不碰 {@code getMaxParallel}</b>（并行数由输入量/输出空间决定，概率输入被删掉之后
 *       并行自然会被放开，不需要额外改上限）。</li>
 * </ol>
 */
public final class ShanhaiFieldSamplerRecipes {

    private ShanhaiFieldSamplerRecipes() {
    }

    /** 这台机器上采样器生不生效（唯一判据入口）。 */
    public static boolean active(IRecipeCapabilityHolder holder) {
        return holder != null && ShanhaiLuckState.hasSampler(holder);
    }

    /**
     * 只去掉概率输入 —— 给 {@code checkRecipe}（配方<b>匹配</b>）用。
     *
     * <p>为什么匹配阶段也要去掉：{@code matchRecipeInput} 在 simulate 模式下<b>不看概率、全要</b>
     * ⇒ 不改的话"料不齐"会让这条配方<b>根本不被列进候选</b>（玩家会看到"没有配方"）。
     */
    public static GTRecipe forMatch(GTRecipe recipe, IRecipeCapabilityHolder holder) {
        if (recipe == null || !active(holder)) {
            return recipe;
        }
        return stripChancedInputs(recipe);
    }

    /**
     * 去掉概率输入 + 把概率产出拉满 —— 给"进候选集/扣料/产出"用。
     *
     * <p>顺序无所谓（两张表互不影响），但**必须在 {@code getRecipeOutputChance} 之前**：
     * 抓概率的那一抽在 {@code IParallelLogic#getRecipeOutputChance} 里就已经掷过了，
     * 掷输的产出会从副本里<b>被删掉</b>；那时再把 chance 拉满就晚了。
     */
    public static GTRecipe forDeduction(GTRecipe recipe, IRecipeCapabilityHolder holder) {
        if (recipe == null || !active(holder)) {
            return recipe;
        }
        return forceFullOutputs(stripChancedInputs(recipe));
    }

    /**
     * 把整个候选集换成副本（{@code lookupRecipeSet} 的出口用）。
     *
     * <p>一条都不需要改时<b>返回入参本身</b>（不新建 Set、不改类型）⇒ 未放采样器时逐位不变。
     */
    public static Set<GTRecipe> rewriteCandidates(IRecipeCapabilityHolder holder, Set<GTRecipe> in) {
        if (in == null || in.isEmpty() || !active(holder)) {
            return in;
        }
        Set<GTRecipe> out = null;
        int index = 0;
        for (GTRecipe recipe : in) {
            final GTRecipe rewritten = forDeduction(recipe, holder);
            if (out == null) {
                if (rewritten == recipe) {
                    index++;
                    continue;
                }
                // 第一次真的需要改：把前面的原样搬过去（保序 —— 上游按迭代顺序逐条扣料）
                out = new LinkedHashSet<>(Math.max(16, in.size() * 2));
                int k = 0;
                for (GTRecipe keep : in) {
                    if (k++ >= index) {
                        break;
                    }
                    out.add(keep);
                }
            }
            out.add(rewritten == null ? recipe : rewritten);
            index++;
        }
        return out == null ? in : out;
    }

    // ================================================================ 两张表的具体改写

    /**
     * 把 {@code inputs} 里 {@code 0 &lt; chance &lt; maxChance} 的 Content <b>整条删掉</b>。
     *
     * <p>🔴 <b>{@code chance == 0} 的一条都不动</b>：GTCEu 里 chance=0 的 Content 语义是
     * "永不消耗/永不产出"（上游那台矩阵机干脆把它丢掉），把它当成"概率输入"删掉、
     * 或者把输出的 chance=0 拉成 100%，都等于<b>凭空改配方</b>（后者直接就是凭空造物）。
     * 本条只处理"真的在掷点"的那一档：{@code 0 < chance < maxChance}。
     *
     * @return 同一个实例（没有概率输入）/ 一个新副本（有被删的）
     */
    public static GTRecipe stripChancedInputs(GTRecipe recipe) {
        if (recipe == null || !hasChancedInputs(recipe)) {
            return recipe;
        }
        final GTRecipe copy = recipe.copy();
        for (Map.Entry<RecipeCapability<?>, List<Content>> entry : copy.inputs.entrySet()) {
            final List<Content> contents = entry.getValue();
            if (contents == null || contents.isEmpty()) {
                continue;
            }
            final List<Content> kept = new ArrayList<>(contents.size());
            for (Content content : contents) {
                if (isChanced(content)) {
                    continue;           // 概率输入 ⇒ 丢掉（既不要求匹配、也不参与扣料）
                }
                kept.add(content);      // 100% / chance=0 的都留着
            }
            if (kept.size() != contents.size()) {
                // 只换【副本】这张 map 里的那一项；原件的 map 是另一个 HashMap（GTRecipe#copyContents 新建）
                entry.setValue(kept);
            }
        }
        return copy;
    }

    /**
     * 把 {@code outputs} 里每一个 {@code 0 &lt; chance &lt; maxChance} 的 Content 的 {@code chance}
     * 写成 {@code maxChance}（= 必出）。
     *
     * <p>🔴 这里是<b>逐个 Content 换成新实例</b>再改值，而不是直接在 {@code copy.outputs} 里就地改字段：
     * 万一将来 GTCEu 的 {@code copy()} 改成共享 Content 实例，就地改就会把<b>原件</b>一起改掉
     * （原件是注册表里那一份、全整合包共享）。换成新实例是"无论如何都安全"的写法。
     *
     * @return 同一个实例（本来就是满概率）/ 一个新副本
     */
    public static GTRecipe forceFullOutputs(GTRecipe recipe) {
        if (recipe == null || !hasChancedOutputs(recipe)) {
            return recipe;
        }
        final GTRecipe copy = recipe.copy();
        for (Map.Entry<RecipeCapability<?>, List<Content>> entry : copy.outputs.entrySet()) {
            final List<Content> contents = entry.getValue();
            if (contents == null || contents.isEmpty()) {
                continue;
            }
            boolean changed = false;
            final List<Content> replaced = new ArrayList<>(contents.size());
            for (Content content : contents) {
                if (!isChanced(content)) {
                    replaced.add(content);
                    continue;
                }
                final Content full = content.copy(entry.getKey(), null);
                full.chance = full.maxChance;
                replaced.add(full);
                changed = true;
            }
            if (changed) {
                entry.setValue(replaced);
            }
        }
        return copy;
    }

    /** 这一条是不是"真的在掷点"（{@code 0 < chance < maxChance}）；{@code chance == 0} 不算。 */
    public static boolean isChanced(Content content) {
        return content != null && content.chance > 0 && content.chance < content.maxChance;
    }

    /** 这条配方有没有概率输入（{@code 0 < chance < maxChance}）。 */
    public static boolean hasChancedInputs(GTRecipe recipe) {
        return hasChanced(recipe == null ? null : recipe.inputs);
    }

    /** 这条配方有没有概率产出。 */
    public static boolean hasChancedOutputs(GTRecipe recipe) {
        return hasChanced(recipe == null ? null : recipe.outputs);
    }

    private static boolean hasChanced(Map<RecipeCapability<?>, List<Content>> table) {
        if (table == null || table.isEmpty()) {
            return false;
        }
        for (List<Content> contents : table.values()) {
            if (contents == null) {
                continue;
            }
            for (Content content : contents) {
                if (isChanced(content)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 一行可 grep 的读数（日志用）。 */
    public static String describe(GTRecipe recipe) {
        if (recipe == null) {
            return "<null>";
        }
        return "id=" + recipe.id
                + " inputs=" + countChanced(recipe.inputs)
                + " outputs=" + countChanced(recipe.outputs);
    }

    private static int countChanced(Map<RecipeCapability<?>, List<Content>> table) {
        int n = 0;
        if (table == null) {
            return 0;
        }
        for (List<Content> contents : table.values()) {
            if (contents == null) {
                continue;
            }
            for (Content content : contents) {
                if (isChanced(content)) {
                    n++;
                }
            }
        }
        return n;
    }
}
