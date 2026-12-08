package com.dishanhai.gt_shanhai.api.machine;

import com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI;
import com.dishanhai.gt_shanhai.common.item.PatternSlotScopedRecipe;
import com.dishanhai.gt_shanhai.common.item.RecipeTypePatternSearchHelper;
import com.dishanhai.gt_shanhai.common.item.RecipeTypeSharedSearchSets;
import com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.trait.MachineTrait;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;
import com.gtladd.gtladditions.api.machine.logic.GTLAddMultipleWirelessRecipesLogic;
import com.gtladd.gtladditions.common.data.ParallelData;
import com.gtladd.gtladditions.utils.recipe.RecipeCalculationHelper;
import it.unimi.dsi.fastutil.longs.LongBooleanPair;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * 多配方类型选择集配方逻辑（薄层）。
 * <p>
 * <b>主要职责</b>：把 GTLAdd 原生"单一 {@code getRecipeType()} 搜索"扩展为"遍历玩家选中的多个
 * 配方类型搜索"，并补齐本覆写绕过父类 RETURN Mixin 后缺失的星律槽位候选合并。
 * <p>
 * GTLCore 原生查找仍负责普通候选；星律槽位副本由山海显式追加。副本存在时移除同一真实配方的
 * 未分槽候选，避免相同配方 ID 的多张 AE 主产物样板重新争抢第一个槽；副本解析失败时保留原始候选回退。
 * <p>
 * <b>只缓存"配方集合"（哪些配方是候选），绝不缓存数量/并行/扣料</b>：数量类结果每轮 calculateParallels
 * 实算、buildFinal* 每轮重验扣料，杜绝"缓存上一次配方数量"造成的扣料错配、串产、卡产（历史教训
 * ERR-20260711 系列）。集合缓存只为省掉每配方周期对大型 AE 输入列表的重复物化搜索（火花实测热点
 * ExportOnlyAEItemList.getContents），短窗口 + 选择集变更即失效。
 */
public class SelectableRecipeTypeSetRecipeLogic extends GTLAddMultipleWirelessRecipesLogic {

    // 配方集合短缓存：只缓存"哪些配方是候选"，绝不缓存数量/并行/扣料。命中可省掉每配方周期
    // （~10t 一次的 onRecipeFinish 接续）对大型 AE 输入列表的 getContents() 物化重搜。
    // 三道保险确保缓存绝不"控死"配方：
    //   1) 短窗口自愈——超时必重搜；默认 1 秒，稳定的原初系逻辑可单独覆写；
    //   2) 空结果不缓存——机器空转/缺料时永远实时搜索，料一到立刻开工，杜绝"缓存空集守死不启动"；
    //   3) 选择集变更即时失效（invalidateLookupSetCache）+ 锁定态直接绕过。
    // 数量/扣料仍每周期实时算；模块门控由模块物品/数量变化即时失效（见 calculateParallels /
    // buildFinalWirelessRecipe / 模块 refreshModuleConditionContext），
    // 故缓存最坏只造成"网络新出现的可用配方延迟至对应逻辑的缓存窗口后才被拾取"，
    // 不可能卡产/重复/串产/控死。
    private static final long DEFAULT_LOOKUP_CACHE_TICKS = 20L;
    private long cachedLookupTick = Long.MIN_VALUE;
    private Set<GTRecipe> cachedLookupRecipes;
    private long stellarLastAllocatedParallel;

    // 按配方类型拆分的子缓存 + 稳态自适应退避：解决"选中多个配方类型时，每次真正重搜（整集缓存过期/
    // 结果变化）都要对每个选中类型各调一次昂贵的 type.getLookup().getRecipeIterator()"的开销。
    // 每个类型独立记录自己的候选集与过期窗口——未变化的类型不必跟着"某一个类型的候选变了"陪绑重搜。
    // 窗口本身会退避：连续 STABLE_HITS_TO_GROW 次重搜结果都和上次完全一致（同一批 GTRecipe），
    // 说明这个类型的候选面处于稳态，窗口翻倍（封顶 MAX_LOOKUP_CACHE_TICKS）；结果一变或本次为空
    // 立刻打回基础窗口，绝不让"退避到很久之后才重搜"发生在候选面真的在变化的类型上。
    // 与整集缓存的关系：只是整集缓存 miss 后、逐类型重搜阶段的加速层，不改变整集缓存本身的任何
    // 失效触发点（选择集变更 invalidateLookupSetCache 会连同这里一起清空；calculateParallels 因
    // 材料不足触发的失效同样会清空——完整保留"材料不足时必须能快速重搜命中空集"这条已验证过的
    // 保险，退避只发生在"持续稳定产出"的路径上，不会重现 307μs→761μs 那次回归）。
    private static final long MAX_LOOKUP_CACHE_TICKS = 200L;
    private static final int STABLE_HITS_TO_GROW = 2;

    static final class TypeCacheEntry {
        long cachedTick = Long.MIN_VALUE;
        long cacheWindow = DEFAULT_LOOKUP_CACHE_TICKS;
        int stableHits = 0;
        Set<GTRecipe> recipes = Collections.emptySet();

        boolean canReuse(long tick, boolean scopedDispatch) {
            return (scopedDispatch || !recipes.isEmpty()) && cachedTick != Long.MIN_VALUE
                    && tick >= cachedTick && tick - cachedTick < cacheWindow;
        }
    }

    private final Map<GTRecipeType, TypeCacheEntry> perTypeLookupCache = new HashMap<>();
    private TypeSearchRound typeSearchRound;
    private boolean scopedPatternDispatch;
    private long lookupRecipeRevision;
    private long cachedMarkedRecipeTick = Long.MIN_VALUE;
    private Set<GTRecipe> cachedMarkedRecipes = Collections.emptySet();
    // merged 缓存按 (base 实例, marked 实例) 身份对命中，而非 tick 键：
    // marked 集合实例在 revision 未变时是稳定的（见 collectActiveMarkedPatternRecipes 的实例复用），
    // 两个输入都没换实例时合并结果必然不变——跨 tick 直接复用，消除每 tick 的 ShadowKey 解码+全量复制。
    private Set<GTRecipe> cachedMergedLookupMarked;
    private Set<GTRecipe> cachedMergedLookupBase;
    private Set<GTRecipe> cachedMergedLookupRecipes;

    // 空结果退避：候选集为空（通常是缺料/无有效样板）时，spark 实测每 5 tick 一次的全量
    // getRecipeIterator 重搜（AE 内容物化+dive 全子树枚举）是空闲模块的最大稳态开销。
    // 在退避窗口内直接返回空集不重搜；任何仓室内容变化（GTCEu 在 handler 变更时回调
    // updateTickSubscription，见 WorkableMultiblockMachine 的 addChangedListener 注册）、
    // 选择集变化、模块等级变化都会立即解除退避——"料一到立刻开工"的原有保证不变，
    // 只有"什么都没变的空转机器"被降频。默认 0（普通机器行为完全不变），稳态模块覆写窗口。
    private long emptyLookupUntilTick = Long.MIN_VALUE;

    // 樣板倉內部槽的數量波動會每 tick 觸發 updateTickSubscription。若每次都清掉非空候選，
    // 原初模塊的 200 tick 集合快取永遠打不中，searchSelectedRecipeTypes → getRecipeIterator
    // 就變成 spark 裡 getGTRecipe 的主體（實測約 0.68% 伺服器執行緒）。
    // 雜訊窗口內只保留「配方是誰」；電路／1 格選擇槽的物品種類一變仍立刻整表失效。
    // 數量、並行、扣料仍每輪實算。預設關閉，代理執行者等動態機器維持「內容一變就重搜」。
    private static final long CONTENT_NOISE_HOLD_TICKS = 20L;
    private long lastContentNotifyTick = Long.MIN_VALUE;
    private long cachedSelectorFingerprint = Long.MIN_VALUE;
    private boolean selectorFingerprintReady;

    public SelectableRecipeTypeSetRecipeLogic(SelectableRecipeTypeSetMachine machine) {
        super(machine);
    }

    public SelectableRecipeTypeSetRecipeLogic(SelectableRecipeTypeSetMachine machine,
                                              Predicate<IRecipeLogicMachine> beforeWorking) {
        super(machine, beforeWorking);
    }

    @Override
    public SelectableRecipeTypeSetMachine getMachine() {
        return (SelectableRecipeTypeSetMachine) super.getMachine();
    }

    /**
     * 选择集变更回调：立即失效配方集合缓存（否则被取消选择的类型在缓存窗口内仍可能被执行——控死风险）。
     * 不打断正在运行的配方（多配方逻辑 setup 前已真实扣输入、finish 才出货，interruptRecipe 会让已扣输入蒸发），
     * 新选择在下一轮 lookup 立即生效。锁定配方的清理由机器侧 refreshRecipeTypeSelection 负责。
     */
    public void onRecipeTypeSelectionChanged() {
        invalidateLookupSetCache();
    }

    /** 立即清空配方集合缓存。选择集变更、模块等级变化等"候选集合可能变化"的时机必须调用。 */
    protected void invalidateLookupSetCache() {
        cachedLookupTick = Long.MIN_VALUE;
        cachedLookupRecipes = null;
        perTypeLookupCache.clear();
        typeSearchRound = null;
        scopedPatternDispatch = false;
        cachedMarkedRecipeTick = Long.MIN_VALUE;
        cachedMarkedRecipes = Collections.emptySet();
        cachedMergedLookupMarked = null;
        cachedMergedLookupBase = null;
        cachedMergedLookupRecipes = null;
        emptyLookupUntilTick = Long.MIN_VALUE;
    }

    /** 强匹配派单只改变指定类型及其共享搜索组；不同派单的失效范围累积到下一次查找。 */
    protected final void invalidateLookupForPatternDispatch(@Nullable GTRecipeType type) {
        var machine = getMachine();
        GTRecipeType[] lookupTypes = getLookupRecipeTypes(machine);
        if (type == null || type.registryName == null || isLock() || lookupTypes == null
                || lookupTypes.length > recipeTypeSearchLimitPerTick()) {
            invalidateLookupSetCache();
        } else {
            String dispatchTypeId = type.registryName.toString();
            perTypeLookupCache.keySet().removeIf(candidate -> candidate == type || candidate.registryName != null
                    && RecipeTypeSharedSearchSets.isShared(dispatchTypeId, candidate.registryName.toString()));
            cachedLookupRecipes = null;
            scopedPatternDispatch = true;
            cachedMarkedRecipeTick = Long.MIN_VALUE;
            emptyLookupUntilTick = Long.MIN_VALUE;
        }
        RecipeTypePatternSearchHelper.invalidateActiveMarkedRecipeCache(machine);
    }

    /** 空结果退避窗口（tick）。默认 0 = 不退避（与历史行为一致）；稳态机器可覆写。 */
    protected long getEmptyLookupBackoffTicks() {
        return 0L;
    }

    /**
     * 穩態原初模塊覆寫為 true。預設 false：代理執行者等內容一變就必須重搜，
     * 否則會守著已耗盡的候選反覆 getMaxParallel（307μs → 761μs 那次回歸）。
     */
    protected boolean protectLookupCacheFromContentNoise() {
        return false;
    }

    /**
     * GTCEu 在任何输入/输出仓内容变化时回调本方法（WorkableMultiblockMachine 对每个 handler
     * addChangedListener 注册）。
     * 預設整表失效，電路配方立刻重搜。穩態機器改走雜訊窗口，避免樣板倉每 tick 的數量通知
     * 把 getRecipeIterator 打回來。
     */
    @Override
    public void updateTickSubscription() {
        if (!protectLookupCacheFromContentNoise()) {
            invalidateLookupSetCache();
        } else {
            noteNoisyHandlerContentsChanged();
        }
        super.updateTickSubscription();
    }

    /**
     * 選擇器（電路、1 格輸入的物品種類、選中配方類型）變了：立刻清候選。
     * 只是數量波動：保留新鮮候選。加工中收到連續通知時，由查詢窗口控制候選過期；
     * 安靜後的新通知和空轉時的通知仍可在 {@link #CONTENT_NOISE_HOLD_TICKS} 後刷新舊候選。
     * 空結果退避只在「安靜超過 1 tick 後的第一次通知」解除，連續 AE 通知不會把空轉機器叫醒到每 5 tick 重搜。
     */
    private void noteNoisyHandlerContentsChanged() {
        SelectableRecipeTypeSetMachine machine = getMachine();
        long tick = machine.getOffsetTimer();
        long selector = currentSelectorFingerprint(machine);
        if (!selectorFingerprintReady) {
            cachedSelectorFingerprint = selector;
            selectorFingerprintReady = true;
        } else if (selector != cachedSelectorFingerprint) {
            cachedSelectorFingerprint = selector;
            invalidateLookupSetCache();
            lastContentNotifyTick = tick;
            return;
        }

        boolean freshNonEmpty = cachedLookupRecipes != null
                && !cachedLookupRecipes.isEmpty()
                && tick - cachedLookupTick >= 0
                && tick - cachedLookupTick < CONTENT_NOISE_HOLD_TICKS;
        boolean risingEdge = lastContentNotifyTick == Long.MIN_VALUE || tick - lastContentNotifyTick > 1L;
        lastContentNotifyTick = tick;
        if (freshNonEmpty || !risingEdge && isWorking()) {
            return;
        }
        if (risingEdge) {
            emptyLookupUntilTick = Long.MIN_VALUE;
        }
        if (cachedLookupRecipes != null && !cachedLookupRecipes.isEmpty()) {
            invalidateLookupSetCache();
        }
    }

    private long currentSelectorFingerprint(SelectableRecipeTypeSetMachine machine) {
        long hash = 0x9E3779B97F4A7C15L;
        GTRecipeType[] types = machine.getRecipeTypes();
        hash = hash * 31L + types.length;
        for (int i = 0; i < types.length; i++) {
            GTRecipeType type = types[i];
            hash = hash * 31L + (type == null || type.registryName == null ? 0 : type.registryName.hashCode());
        }
        hash = mixOneSlotHandlers(hash, machine.getTraits());
        List<IMultiPart> parts = machine.getParts();
        for (int i = 0; i < parts.size(); i++) {
            hash = mixOneSlotHandlers(hash, parts.get(i).self().getTraits());
        }
        return hash;
    }

    private static long mixOneSlotHandlers(long hash, List<MachineTrait> traits) {
        for (int t = 0; t < traits.size(); t++) {
            MachineTrait trait = traits.get(t);
            if (!(trait instanceof NotifiableItemStackHandler items) || items.getSlots() != 1) {
                continue;
            }
            hash = mixSelectorStack(hash, items.getStackInSlot(0));
        }
        return hash;
    }

    private static long mixSelectorStack(long hash, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return hash * 31L;
        }
        hash = hash * 31L + Item.getId(stack.getItem());
        if (IntCircuitBehaviour.isIntegratedCircuit(stack)) {
            hash = hash * 31L + IntCircuitBehaviour.getCircuitConfiguration(stack);
        }
        return hash;
    }

    /**
     * 非空候选集合的缓存时窗。普通选择集机器保持 20 tick；稳定运行的原初系逻辑可单独延长，
     * 不影响代理执行者等动态目标机器。
     */
    protected long getLookupCacheTicks() {
        return DEFAULT_LOOKUP_CACHE_TICKS;
    }

    protected long getMaxLookupCacheTicks() {
        return MAX_LOOKUP_CACHE_TICKS;
    }

    /**
     * 候选集合非空但本轮算不出可运行并行时，普通选择集机器继续清缓存：这能让代理执行者等动态输入机器
     * 快速回到实时搜索。稳定原初模块会覆写为 false，避免 100x 倍率场景把配方类型候选缓存反复打掉。
     */
    protected boolean shouldInvalidateLookupCacheWhenNoRunnableRecipe() {
        return true;
    }

    @Override
    public boolean checkMatchedRecipeAvailable(GTRecipe recipe) {
        if (recipe == null || recipe.recipeType == null || !isRecipeTypeSelected(recipe.recipeType)) {
            return false;
        }
        return super.checkMatchedRecipeAvailable(recipe);
    }

    @Override
    protected boolean checkRecipe(GTRecipe recipe) {
        return recipe != null && recipe.recipeType != null
                && isRecipeTypeSelected(recipe.recipeType)
                && super.checkRecipe(recipe);
    }

    /**
     * 唯一必要的覆写：把原生"单一 getRecipeType() 搜索"扩展为"遍历玩家选中的多个配方类型"。
     * 逐类型走原生 {@code getLookup().getRecipeIterator} —— GTLCore 的 GTRecipeLookupMixin 会在此处
     * 自动把样板总成已激活/已缓存的发配槽内容并入搜索，样板配方的发现与执行全程原生，本类不插手。
     * <p>
     * 结果集走短缓存（三道保险见字段注释），只缓存"候选是谁"、不缓存数量：锁定态绕过、空结果不缓存、
     * 超窗自愈；再叠加 {@link #calculateParallels()} 的"算不出可运行配方就立即失效缓存"——保证机器绝不会
     * 守着陈旧候选集空转。具体时窗由 {@link #getLookupCacheTicks()} 决定。
     */
    @Override
    protected Set<GTRecipe> lookupRecipeIterator() {
        SelectableRecipeTypeSetMachine machine = getMachine();
        GTRecipeType[] lookupTypes = getLookupRecipeTypes(machine);
        if (lookupTypes == null || lookupTypes.length == 0) {
            return Collections.emptySet();
        }
        if (isLock()) {
            typeSearchRound = null;
            return lookupLockedRecipe();
        }
        long tick = machine.getOffsetTimer();
        long recipeRevision = DShanhaiRecipeModifierAPI.getRecipeRevision();
        if (scopedPatternDispatch && recipeRevision != lookupRecipeRevision) {
            invalidateLookupSetCache();
        }
        // 空结果退避窗口内不重搜：仓室内容一有变化 updateTickSubscription 立即解除（见字段注释）。
        if (tick < emptyLookupUntilTick) {
            return Collections.emptySet();
        }
        long cacheTicks = getLookupCacheTicks();
        // 保险①短窗口自愈 + 保险②空结果不缓存（cachedLookupRecipes 非空才可能命中）
        if (cachedLookupRecipes != null
                && cacheTicks > 0L
                && tick - cachedLookupTick >= 0 && tick - cachedLookupTick < cacheTicks) {
            return mergeMarkedPatternRecipesCached(machine, cachedLookupRecipes);
        }
        Set<GTRecipe> recipes = searchRecipeTypes(machine, lookupTypes, scopedPatternDispatch);
        if (recipes == null) {
            onRecipeTypeSearchYield();
            return Collections.emptySet();
        }
        if (scopedPatternDispatch && cachedMergedLookupBase != null && cachedMergedLookupBase.equals(recipes)) {
            recipes = cachedMergedLookupBase;
        }
        scopedPatternDispatch = false;
        lookupRecipeRevision = recipeRevision;
        Set<GTRecipe> merged = mergeMarkedPatternRecipesCached(machine, recipes);
        if (merged.isEmpty()) {
            // 空结果不写缓存：机器空转/缺料时永远实时搜索，料一到立刻开工，杜绝"缓存空集守死不启动"。
            // 稳态机器（getEmptyLookupBackoffTicks>0）例外：进入事件驱动退避，内容变化即恢复实时搜索。
            invalidateLookupSetCache();
            long backoff = getEmptyLookupBackoffTicks();
            if (backoff > 0L) {
                emptyLookupUntilTick = tick + backoff;
            }
            return merged;
        }
        if (recipes.isEmpty()) {
            // 次要输出样板可能让未作用域基础候选被第一输出指纹拒绝，但 active scoped 槽仍是有效候选。
            // 原初模块保留逐类型记录供下次明确派单复用，普通查找仍即时重查空基础集。
            if (protectLookupCacheFromContentNoise()) {
                cachedLookupRecipes = null;
            } else {
                invalidateLookupSetCache();
            }
            return merged;
        }
        cachedLookupTick = tick;
        cachedLookupRecipes = recipes;
        return merged;
    }

    private Set<GTRecipe> mergeMarkedPatternRecipesCached(SelectableRecipeTypeSetMachine machine, Set<GTRecipe> base) {
        Set<GTRecipe> marked = collectActiveMarkedPatternRecipesCached(machine);
        // (base, marked) 两个输入实例都没变 → 合并结果必然不变，跨 tick 复用（marked 实例在
        // revision 未变时由 collectActiveMarkedPatternRecipes 保持稳定）。
        if (base == cachedMergedLookupBase && marked == cachedMergedLookupMarked
                && cachedMergedLookupRecipes != null) {
            return cachedMergedLookupRecipes;
        }
        Set<GTRecipe> merged = mergeMarkedPatternRecipes(base, marked);
        cachedMergedLookupBase = base;
        cachedMergedLookupMarked = marked;
        cachedMergedLookupRecipes = merged;
        return merged;
    }

    private Set<GTRecipe> mergeMarkedPatternRecipes(Set<GTRecipe> base, Set<GTRecipe> marked) {
        if (marked.isEmpty()) {
            return base;
        }
        ObjectOpenHashSet<PatternSlotScopedRecipe.ShadowKey> shadowedRecipeKeys =
                new ObjectOpenHashSet<>(marked.size());
        for (GTRecipe scoped : marked) {
            PatternSlotScopedRecipe.ShadowKey key = PatternSlotScopedRecipe.shadowKeyForScoped(scoped);
            if (key != null) {
                shadowedRecipeKeys.add(key);
            }
        }
        LinkedHashSet<GTRecipe> merged = new LinkedHashSet<>();
        if (base != null) {
            for (GTRecipe candidate : base) {
                if (!shadowedRecipeKeys.contains(PatternSlotScopedRecipe.unscopedShadowKey(candidate))) {
                    merged.add(candidate);
                }
            }
        }
        merged.addAll(marked);
        return merged;
    }

    private Set<GTRecipe> collectActiveMarkedPatternRecipesCached(SelectableRecipeTypeSetMachine machine) {
        long tick = machine.getOffsetTimer();
        if (tick == cachedMarkedRecipeTick) {
            return cachedMarkedRecipes;
        }
        Set<GTRecipe> marked = RecipeTypePatternSearchHelper.collectActiveMarkedPatternRecipes(machine);
        cachedMarkedRecipeTick = tick;
        cachedMarkedRecipes = marked == null ? Collections.emptySet() : marked;
        return cachedMarkedRecipes;
    }

    protected GTRecipeType[] getLookupRecipeTypes(SelectableRecipeTypeSetMachine machine) {
        return machine.getRecipeTypes();
    }

    protected int recipeTypeSearchLimitPerTick() { return Integer.MAX_VALUE; }

    protected void onRecipeTypeSearchYield() {}

    @Nullable
    private Set<GTRecipe> searchRecipeTypes(SelectableRecipeTypeSetMachine machine, GTRecipeType[] types,
                                           boolean scopedDispatch) {
        long tick = machine.getOffsetTimer();
        int limit = recipeTypeSearchLimitPerTick();
        if (types.length > limit) {
            if (typeSearchRound == null || !Arrays.equals(typeSearchRound.types, types)) {
                typeSearchRound = new TypeSearchRound(types);
            }
            Set<GTRecipe> result = typeSearchRound.advance(tick, limit, type ->
                    type == null ? Collections.emptySet() : searchOneRecipeTypeCached(type, machine, tick, false));
            if (result != null) typeSearchRound = null;
            return result;
        }
        typeSearchRound = null;
        Set<GTRecipe> recipes = new ObjectOpenHashSet<>();
        for (GTRecipeType type : types) {
            if (type == null) {
                continue;
            }
            recipes.addAll(searchOneRecipeTypeCached(type, machine, tick, scopedDispatch));
        }
        return recipes;
    }

    /** 保留整輪候選，讓優先順序能比較所有配方類型。 */
    static final class TypeSearchRound {
        private final GTRecipeType[] types;
        private final Set<GTRecipe> recipes = new ObjectOpenHashSet<>();
        private int nextType;
        private long lastTick = Long.MIN_VALUE;

        TypeSearchRound(GTRecipeType[] types) {
            this.types = types.clone();
        }

        @Nullable
        Set<GTRecipe> advance(long tick, int limit, Function<GTRecipeType, Set<GTRecipe>> search) {
            if (tick == lastTick) return null;
            lastTick = tick;
            int end = nextType + Math.min(limit, types.length - nextType);
            while (nextType < end) {
                recipes.addAll(search.apply(types[nextType++]));
            }
            return nextType == types.length ? recipes : null;
        }
    }

    /**
     * 单个配方类型的子缓存查找 + 稳态自适应退避，详见字段注释。命中直接返回上次候选集，
     * 不命中才真正调用一次 {@code type.getLookup().getRecipeIterator()}。
     */
    private Set<GTRecipe> searchOneRecipeTypeCached(GTRecipeType type, SelectableRecipeTypeSetMachine machine, long tick,
                                                  boolean scopedDispatch) {
        TypeCacheEntry entry = perTypeLookupCache.get(type);
        if (entry != null && entry.canReuse(tick, scopedDispatch)) {
            return entry.recipes;
        }
        Set<GTRecipe> found = new ObjectOpenHashSet<>();
        Iterator<GTRecipe> iterator = type.getLookup().getRecipeIterator(machine, this::checkRecipe);
        if (iterator != null) {
            while (iterator.hasNext()) {
                GTRecipe recipe = iterator.next();
                if (recipe != null) {
                    found.add(recipe);
                }
            }
        }
        if (QuantumDiagnostics.ENABLED
                && "gtceu:nightmare_crafting".equals(type.registryName == null ? null : type.registryName.toString())) {
            boolean isCapMachine = machine instanceof org.gtlcore.gtlcore.api.machine.trait.IRecipeCapabilityMachine;
            int mePartCount = -1;
            if (isCapMachine) {
                mePartCount = ((org.gtlcore.gtlcore.api.machine.trait.IRecipeCapabilityMachine) machine)
                        .getMEPatternRecipeHandleParts().size();
            }
            QuantumDiagnostics.hit("selectableSet.nightmareCraftingLookup",
                    "machine=" + machine.getClass().getName() + " isCapMachine=" + isCapMachine
                            + " mePatternHandlePartCount=" + mePartCount + " foundCount=" + found.size());
        }
        if (entry == null) {
            entry = new TypeCacheEntry();
            perTypeLookupCache.put(type, entry);
        }
        if (found.isEmpty()) {
            // 普通查找不复用空结果；明确来自其他类型的派单可以复用本类型最近的空结果。
            entry.cachedTick = tick;
            entry.cacheWindow = DEFAULT_LOOKUP_CACHE_TICKS;
            entry.stableHits = 0;
            entry.recipes = Collections.emptySet();
            return entry.recipes;
        }
        if (found.equals(entry.recipes)) {
            entry.stableHits++;
            if (entry.stableHits >= STABLE_HITS_TO_GROW) {
                entry.cacheWindow = Math.min(getMaxLookupCacheTicks(), entry.cacheWindow * 2);
                entry.stableHits = 0;
            }
        } else {
            // 候选集变了：说明这个类型的可选面并不稳定，打回基础窗口重新起算退避。
            entry.stableHits = 0;
            entry.cacheWindow = DEFAULT_LOOKUP_CACHE_TICKS;
        }
        entry.cachedTick = tick;
        entry.recipes = found;
        return entry.recipes;
    }

    private Set<GTRecipe> lookupLockedRecipe() {
        GTRecipe locked = getLockRecipe();
        if (locked == null) {
            locked = findFirstSelectedRecipe();
            setLockRecipe(locked);
        } else if (locked.recipeType == null || !isRecipeTypeSelected(locked.recipeType)) {
            setLockRecipe(null);
            locked = findFirstSelectedRecipe();
            setLockRecipe(locked);
        } else if (!checkRecipe(locked)) {
            return Collections.emptySet();
        }
        return locked == null ? Collections.emptySet() : Collections.singleton(locked);
    }

    private GTRecipe findFirstSelectedRecipe() {
        for (GTRecipeType type : getMachine().getRecipeTypes()) {
            if (type == null) {
                continue;
            }
            GTRecipe recipe = type.getLookup().find(getMachine(), this::checkRecipe);
            if (recipe != null) {
                return recipe;
            }
        }
        return null;
    }

    /**
     * 沿用与父类同构的并行分配，但<b>去掉一切缓存</b>：每轮基于当前实时 lookup 结果与机器并行上限实算。
     * 保留本覆写（而非退回父类）是因为 {@link #getTotalParallelLimit()} 用的是消费机器自身可覆写的
     * {@code getRecipeLogicMaxParallel()}——代理执行者等有专属并行公式，父类版本读不到。
     */
    @Override
    @Nullable
    protected ParallelData calculateParallels() {
        stellarLastAllocatedParallel = 0L;
        Set<GTRecipe> recipes = com.dishanhai.gt_shanhai.common.machine.thread.RecipeThreadPriority.select(this, this::lookupRecipeIterator);
        if (recipes.isEmpty()) {
            invalidateLookupSetCache();
            return null;
        }
        long totalParallel = getTotalParallelLimit();
        if (totalParallel <= 0L) {
            invalidateLookupSetCache();
            return null;
        }
        ParallelData allocation = RecipeCalculationHelper.INSTANCE.calculateParallelsWithFairAllocation(
                recipes, totalParallel, recipe -> LongBooleanPair.of(getMaxParallel(recipe, totalParallel), true));
        if (allocation == null) {
            // 实测回归：材料不足时若不失效 SET 缓存，会让机器在整个 20-tick 窗口内反复对同一批
            // （可能很大的）候选 GTRecipe 逐个 getMaxParallel() 校验，比"偶尔全量重搜、多数情况下
            // 直接命中空集快速返回"更贵——曾尝试去掉这里的失效，代理执行者延迟从 307μs 涨到 761μs，
            // 已还原。缓存里的候选这轮全部并行为 0（料耗尽等）→ 机器要闲置：立即失效缓存，
            // 下轮重新实时搜索，避免守着已耗尽的陈旧候选集空转（控死保险）。
            if (shouldInvalidateLookupCacheWhenNoRunnableRecipe()) {
                invalidateLookupSetCache();
            }
            return null;
        }
        for (long amount : allocation.getParallels()) {
            long positive = Math.max(0L, amount);
            stellarLastAllocatedParallel = positive > Long.MAX_VALUE - stellarLastAllocatedParallel
                    ? Long.MAX_VALUE : stellarLastAllocatedParallel + positive;
        }
        return allocation;
    }

    /** 山海星律告警只讀觀測：沿用本邏輯（包括子類）的實際容量公式。 */
    public long gtShanhai$getStuckWatchParallelLimit() {
        return getTotalParallelLimit();
    }

    public long gtShanhai$getLastAllocatedParallel() {
        return stellarLastAllocatedParallel;
    }

    protected long getTotalParallelLimit() {
        return saturatedMultiply(getMachine().getRecipeLogicMaxParallel(), getLogicThreadMultiplier());
    }

    protected long getLogicThreadMultiplier() {
        return Math.max(1L, (long) getMultipleThreads());
    }

    protected static long saturatedMultiply(long a, long b) {
        if (a <= 0 || b <= 0) {
            return 0L;
        }
        if (a > Long.MAX_VALUE / b) {
            return Long.MAX_VALUE;
        }
        return a * b;
    }

    private boolean isRecipeTypeSelected(GTRecipeType type) {
        if (type == null) {
            return false;
        }
        SelectableRecipeTypeSetMachine machine = getMachine();
        // 星律共享搜索集：与任一选中类型同组的配方类型视为选中——只放宽虚拟样板候选；
        // 原生 lookup 候选本就只来自选中类型，精确判断先行、共享集兜底，热路径零额外开销。
        return machine.isRecipeTypeSelected(type)
                || RecipeTypeSharedSearchSets.isSharedWithAny(type, machine.getSelectedRecipeTypes());
    }
}
