package com.dishanhai.gt_shanhai.api;

import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.dishanhai.gt_shanhai.common.recipe.RecipeOriginalSnapshotStore;
import com.dishanhai.gt_shanhai.common.machine.part.RecipeTypePatternBufferPartMachine;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService;
import com.dishanhai.gt_shanhai.common.recipe.EmbeddedRecipeResources;
import com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeBase;
import com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeEditorOps;
import com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeFingerprint;
import com.dishanhai.gt_shanhai.mixin.SlotCacheManagerAccessor;
import com.google.gson.JsonParser;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;

import it.unimi.dsi.fastutil.ints.Int2ReferenceMap;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeCapabilityMachine;
import org.gtlcore.gtlcore.api.machine.trait.MEPatternRecipeHandlePart;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferProxyPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

/**
 * 配方修饰器注册中心 — 供 KubeJS 注册 + 命令系统使用的运行时配方修改引擎。
 */
public class DShanhaiRecipeModifierAPI {

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("RecipeModAPI");

    private static final List<WeakReference<Object>> PATTERN_CACHE_OWNERS = new CopyOnWriteArrayList<>();
    private static final AtomicLong PATTERN_CACHE_REVISION = new AtomicLong();
    private static final Map<String, AtomicLong> RECIPE_TYPE_REVISIONS = new ConcurrentHashMap<>();
    private static final Object PATTERN_CACHE_INVALIDATION_BATCH_LOCK = new Object();
    private static int patternCacheInvalidationBatchDepth;
    private static boolean patternCacheInvalidationBatchDirty;
    private static String patternCacheInvalidationBatchReason;
    private static final Map<String, Field> FIELD_LOOKUP_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Method> METHOD_LOOKUP_CACHE = new ConcurrentHashMap<>();

    /** IDs shipped in this GTSH build; pack scripts need not register them again. */
    public static boolean hasMigratedKubeJsRecipe(String recipeId) {
        return EmbeddedRecipeResources.migratedKubeJsRecipeIds().contains(recipeId);
    }

    /** Updates one live recipe using the same persistent override as the in-game editor. */
    public static ShanhaiRecipeEditorOps.Result patchRecipe(String typeId, String recipeId, String json) {
        var server = liveRecipeServer();
        var recipe = RecipeRebuildService.editableOf(typeId, recipeId);
        if (recipe == null && typeId != null && typeId.equals(RecipeRebuildService.captureLive(typeId, recipeId))) {
            recipe = RecipeRebuildService.editableOf(typeId, recipeId);
        }
        var base = ShanhaiRecipeBase.from(recipe);
        if (base == null) throw new IllegalArgumentException("Unknown GT recipe: " + typeId + " / " + recipeId);
        var edit = new ShanhaiRecipeEditorOps.Edit(patchedRecipeBase(base, json), ShanhaiRecipeFingerprint.of(base));
        return new ShanhaiRecipeEditorOps(RecipeRebuildService.defaultOverrideStore()).commit(edit, server);
    }

    static ShanhaiRecipeBase patchedRecipeBase(ShanhaiRecipeBase base, String json) {
        var payload = base.payloadJson();
        var patch = JsonParser.parseString(json).getAsJsonObject();
        if (patch.size() == 0) throw new IllegalArgumentException("Empty recipe patch");
        for (var field : patch.entrySet()) {
            var value = field.getValue();
            boolean valid = switch (field.getKey()) {
                case "duration" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                        && value.getAsBigDecimal().intValueExact() > 0;
                case "eut" -> value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                        && value.getAsBigDecimal().longValueExact() > 0;
                case "inputs", "outputs" -> value.isJsonObject();
                case "conditions" -> value.isJsonArray();
                default -> false;
            };
            if (!valid) {
                throw new IllegalArgumentException("Invalid recipe patch field: " + field.getKey());
            }
            payload.add(field.getKey(), value);
        }
        return ShanhaiRecipeBase.fromPayload(payload);
    }

    /** Clears the live editor override and reapplies the current datapack and script baseline. */
    public static ShanhaiRecipeEditorOps.Result clearRecipePatch(String typeId, String recipeId) {
        var server = liveRecipeServer();
        return new ShanhaiRecipeEditorOps(RecipeRebuildService.defaultOverrideStore()).rollback(typeId, recipeId, server);
    }

    private static MinecraftServer liveRecipeServer() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null || !server.isSameThread()) {
            throw new IllegalStateException("Recipe patches must run on the active server thread");
        }
        return server;
    }

    // ====== JS 回调 ======

    @FunctionalInterface
    public interface JSRecipeModifier {
        Object apply(Object machine, Object recipe);
    }

    private static final Map<String, List<JSRecipeModifier>> JS_MODIFIERS = new LinkedHashMap<>();

    /**
     * 已经写入 GTRecipeLookup 的规则副本，避免后续 lookup/机器路径重复套用静态规则。
     *
     * <p>按配方类型分组，用 {@link IdentityHashMap} 做标识比较。{@code GTRecipe.equals}
     * 只比较 recipeId，若以配方对象本身作键，任何同 id 的新副本都会被误判成 canonical，
     * 重建时的 strip/replace 就会整批失效。</p>
     */
    private static final Map<String, Set<GTRecipe>> CANONICAL_LOOKUP_RECIPES =
            new ConcurrentHashMap<>();

    public static void register(String recipeTypeId, JSRecipeModifier modifier) {
        if (recipeTypeId == null || modifier == null) return;
        JS_MODIFIERS.computeIfAbsent(recipeTypeId, k -> new CopyOnWriteArrayList<>()).add(modifier);
        DShanhaiRuntimeRecipeCache.clear();
        LOG.info("已注册 JS 修饰器: {}", recipeTypeId);
    }

    public static boolean hasRuntimeRecipeModifiers(String recipeTypeId) {
        return !JS_MODIFIERS.getOrDefault(recipeTypeId, Collections.emptyList()).isEmpty()
                || !STRIP_RULES.getOrDefault(recipeTypeId, Collections.emptyList()).isEmpty()
                || !REPLACE_RULES.getOrDefault(recipeTypeId, Collections.emptyList()).isEmpty();
    }

    public static boolean hasRuntimeStripRules(String recipeTypeId) {
        return !STRIP_RULES.getOrDefault(recipeTypeId, Collections.emptyList()).isEmpty();
    }

    public static boolean hasRuntimeStripOrReplaceRules(String recipeTypeId) {
        return !STRIP_RULES.getOrDefault(recipeTypeId, Collections.emptyList()).isEmpty()
                || !REPLACE_RULES.getOrDefault(recipeTypeId, Collections.emptyList()).isEmpty();
    }

    public static boolean hasRuntimeJSModifiers(String recipeTypeId) {
        return !JS_MODIFIERS.getOrDefault(recipeTypeId, Collections.emptyList()).isEmpty();
    }

    public static boolean canUseRuntimeRecipeCache(String recipeTypeId) {
        return JS_MODIFIERS.getOrDefault(recipeTypeId, Collections.emptyList()).isEmpty();
    }

    // ====== 内置替换器（命令系统用） ======

    public static class ReplaceEntry {
        public final String oldItem;
        public final String newItem;
        public final boolean oldIsFluid;
        public final boolean newIsFluid;
        public final String recipeId;
        public final int count;
        public final int circuitNumber; // -1=非电路, 0-32=电路号

        /** 物品→物品（无数量指定） */
        public ReplaceEntry(String oldItem, String newItem, boolean oldIsFluid, boolean newIsFluid, String recipeId) {
            this(oldItem, newItem, oldIsFluid, newIsFluid, recipeId, 0, -1);
        }

        /** 物品→物品（带数量） */
        public ReplaceEntry(String oldItem, String newItem, boolean oldIsFluid, boolean newIsFluid, String recipeId, int count) {
            this(oldItem, newItem, oldIsFluid, newIsFluid, recipeId, count, -1);
        }

        /** 物品→电路 */
        public ReplaceEntry(String oldItem, int circuitNumber, String recipeId) {
            this(oldItem, "gtceu:programmed_circuit", false, false, recipeId, 0, circuitNumber);
        }

        /** 完整构造器 */
        public ReplaceEntry(String oldItem, String newItem, boolean oldIsFluid, boolean newIsFluid, String recipeId, int count, int circuitNumber) {
            this.oldItem = oldItem;
            this.newItem = newItem;
            this.oldIsFluid = oldIsFluid;
            this.newIsFluid = newIsFluid;
            this.recipeId = recipeId;
            this.count = count;
            this.circuitNumber = circuitNumber;
        }
    }

    private static boolean sameReplaceRule(ReplaceEntry a, ReplaceEntry b) {
        return a != null && b != null
                && Objects.equals(a.oldItem, b.oldItem)
                && Objects.equals(a.newItem, b.newItem)
                && a.oldIsFluid == b.oldIsFluid
                && a.newIsFluid == b.newIsFluid
                && Objects.equals(a.recipeId, b.recipeId)
                && a.count == b.count
                && a.circuitNumber == b.circuitNumber;
    }

    private static final Map<String, List<ReplaceEntry>> REPLACE_RULES = new LinkedHashMap<>();

    /** 注册替换规则 */
    public static void addReplaceRule(String recipeTypeId, ReplaceEntry rule) {
        List<ReplaceEntry> rules = REPLACE_RULES.computeIfAbsent(recipeTypeId, k -> new CopyOnWriteArrayList<>());
        for (ReplaceEntry existing : rules) {
            if (sameReplaceRule(existing, rule)) return;
        }
        rules.add(rule);
        if (!LOADING_REPLACE.get() && !LOADING_PRESET_BATCH.get()) {
            saveReplaceRules();
            if (!deferRuleRebuild(recipeTypeId)) rebuildLookup(recipeTypeId);
        }
        LOG.info("已注册替换规则 [{}]: {}→{} ({}=>{})",
                recipeTypeId, rule.oldItem, rule.newItem,
                rule.oldIsFluid ? "流体" : "物品", rule.newIsFluid ? "流体" : "物品");
    }

    private static final ThreadLocal<Boolean> LOADING_REPLACE = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> LOADING_STRIP   = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Integer> RULE_BATCH_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Set<String>> RULE_BATCH_TYPES =
            ThreadLocal.withInitial(LinkedHashSet::new);

    /** 获取替换规则列表 */
    public static List<ReplaceEntry> getReplaceRules(String recipeTypeId) {
        return REPLACE_RULES.getOrDefault(recipeTypeId, Collections.emptyList());
    }

    /** 移除指定配方类型的所有替换规则 */
    public static boolean removeReplaceRules(String recipeTypeId) {
        var old = REPLACE_RULES.remove(recipeTypeId);
        if (old != null) {
            saveReplaceRules();
            // 规则已清空，从不可变快照统一重建
            if (!deferRuleRebuild(recipeTypeId)) rebuildLookup(recipeTypeId);
        }
        return old != null;
    }

    // ====== 内置删除器-按ID（命令系统用） ======

    public static class DeleteEntry {
        public final String recipeRegex; // 配方 ID 正则
        public DeleteEntry(String recipeRegex) { this.recipeRegex = recipeRegex; }
    }

    private static final Map<String, List<DeleteEntry>> DELETE_RULES = new LinkedHashMap<>();

    /** 注册删除规则 */
    public static void addDeleteRule(String recipeTypeId, DeleteEntry rule) {
        List<DeleteEntry> rules = DELETE_RULES.computeIfAbsent(recipeTypeId, k -> new CopyOnWriteArrayList<>());
        for (DeleteEntry existing : rules) {
            if (existing.recipeRegex.equals(rule.recipeRegex)) return;
        }
        rules.add(rule);
        if (!LOADING_DELETE.get() && !LOADING_PRESET_BATCH.get()) {
            saveDeleteRules();
            if (!deferRuleRebuild(recipeTypeId)) rebuildLookup(recipeTypeId);
        }
    }

    /** 获取删除规则列表 */
    public static List<DeleteEntry> getDeleteRules(String recipeTypeId) {
        return DELETE_RULES.getOrDefault(recipeTypeId, Collections.emptyList());
    }

    /** 移除指定配方类型的所有删除规则 */
    public static boolean removeDeleteRules(String recipeTypeId) {
        var old = DELETE_RULES.remove(recipeTypeId);
        if (old != null) {
            saveDeleteRules();
            if (!deferRuleRebuild(recipeTypeId)) rebuildLookup(recipeTypeId);
        }
        return old != null;
    }

    /**
     * 按配方 ID 正则删除配方并注册为持久化规则。
     * 只统计命中数量，实际删除交给统一重建，避免绕过双表写回。
     * @return 删除数量
     */
    public static int deleteRecipesById(String recipeTypeId, String recipeRegex) {
        if (recipeTypeId == null || recipeRegex == null) return 0;
        Pattern p = Pattern.compile(recipeRegex);
        int deleted = 0;
        for (GTRecipe recipe : snapshotRecipes(recipeTypeId)) {
            String rid = recipe.getId() != null ? recipe.getId().toString() : "";
            if (p.matcher(rid).find()) deleted++;
        }
        if (deleted > 0) {
            addDeleteRule(recipeTypeId, new DeleteEntry(recipeRegex));
        }
        LOG.info("[DeleteById] {} regex=[{}] → 删除 {} 个配方", recipeTypeId, recipeRegex, deleted);
        return deleted;
    }

    /** 不可变快照的副本；类型还没有快照时返回空列表。 */
    private static List<GTRecipe> snapshotRecipes(String recipeTypeId) {
        List<GTRecipe> originals =
                com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.originalsOfType(recipeTypeId);
        List<GTRecipe> copies = new ArrayList<>(originals.size());
        for (GTRecipe recipe : originals) {
            if (recipe != null) copies.add(recipe.copy());
        }
        return copies;
    }

    private static final ThreadLocal<Boolean> LOADING_DELETE = ThreadLocal.withInitial(() -> false);

    // ====== 内置剥离器（命令系统用） ======

    public static class StripEntry {
        public final String targetItem;  // 物品/流体 ID
        public final boolean isInput;    // true=输入, false=输出
        public final boolean isFluid;    // true=流体, false=物品
        public final String recipeId;    // 可选，为空则匹配所有

        public StripEntry(String targetItem, boolean isInput, boolean isFluid, String recipeId) {
            this.targetItem = targetItem;
            this.isInput = isInput;
            this.isFluid = isFluid;
            this.recipeId = recipeId;
        }
    }

    private static boolean sameStripRule(StripEntry a, StripEntry b) {
        return a != null && b != null
                && Objects.equals(a.targetItem, b.targetItem)
                && a.isInput == b.isInput
                && a.isFluid == b.isFluid
                && Objects.equals(a.recipeId, b.recipeId);
    }

    private static final Map<String, List<StripEntry>> STRIP_RULES = new LinkedHashMap<>();

    /** 临时禁用 BranchStripMixin，防止 updateLookupRecipes 缓存原始配方时被污染 */
    public static final ThreadLocal<Boolean> SUPPRESS_GET_RECIPES_STRIP = ThreadLocal.withInitial(() -> false);

    /** 注册剥离规则 */
    public static void addStripRule(String recipeTypeId, StripEntry rule) {
        List<StripEntry> rules = STRIP_RULES.computeIfAbsent(recipeTypeId, k -> new CopyOnWriteArrayList<>());
        for (StripEntry existing : rules) {
            if (sameStripRule(existing, rule)) return;
        }
        rules.add(rule);
        if (!LOADING_STRIP.get() && !LOADING_PRESET_BATCH.get()) {
            saveStripRules();
            if (!deferRuleRebuild(recipeTypeId)) rebuildLookup(recipeTypeId);
        }
        LOG.info("已注册剥离规则 [{}]: {} {} {} {}", recipeTypeId,
                rule.isFluid ? "流体" : "物品", rule.isInput ? "输入" : "输出",
                rule.targetItem, rule.recipeId.isEmpty() ? "(全部)" : rule.recipeId);
    }

    /** 移除剥离规则（按目标物品） */
    public static boolean removeStripRule(String recipeTypeId, String targetItem) {
        var list = STRIP_RULES.get(recipeTypeId);
        if (list == null) return false;
        boolean removed = list.removeIf(r -> r.targetItem.equals(targetItem));
        if (list.isEmpty()) STRIP_RULES.remove(recipeTypeId);
        if (removed) {
            saveStripRules();
            if (!deferRuleRebuild(recipeTypeId)) rebuildLookup(recipeTypeId);
        }
        return removed;
    }

    /** 移除指定配方类型的所有剥离规则 */
    public static boolean removeStripRules(String recipeTypeId) {
        var old = STRIP_RULES.remove(recipeTypeId);
        if (old != null) {
            saveStripRules();
            if (!deferRuleRebuild(recipeTypeId)) rebuildLookup(recipeTypeId);
        }
        return old != null;
    }

    /** 获取剥离规则列表 */
    public static List<StripEntry> getStripRules(String recipeTypeId) {
        return STRIP_RULES.getOrDefault(recipeTypeId, Collections.emptyList());
    }

    /** 获取所有剥离规则摘要 */
    public static Map<String, List<StripEntry>> getAllStripRules() {
        return Collections.unmodifiableMap(STRIP_RULES);
    }

    /** 触发模板重建（规则变更时调用），统一走 RecipeRebuildService。 */
    private static void rebuildLookup(String recipeTypeId) {
        com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.rebuildType(
                recipeTypeId,
                com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.RebuildReason.RULE_CHANGED);
    }

    /**
     * 批量注册规则时只重建一次。规则容器与 lookup 写回都留在伺服器執行緒，
     * 避免每條規則各跑一次整類重建。
     */
    public static void runRuleBatch(Runnable action) {
        if (action == null) return;
        RULE_BATCH_DEPTH.set(RULE_BATCH_DEPTH.get() + 1);
        try {
            action.run();
        } finally {
            int depth = RULE_BATCH_DEPTH.get() - 1;
            RULE_BATCH_DEPTH.set(depth);
            if (depth > 0) return;
            Set<String> types = new LinkedHashSet<>(RULE_BATCH_TYPES.get());
            RULE_BATCH_TYPES.get().clear();
            saveStripRules();
            saveReplaceRules();
            saveDeleteRules();
            if (types.isEmpty()) return;
            // 一個批次只做一輪失效、一輪重建、一個同步包
            runPatternCacheInvalidationBatch("rule-batch", () -> {
                for (String typeId : types) {
                    com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.rebuildType(
                            typeId,
                            com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.RebuildReason.RULE_CHANGED,
                            false);
                }
            });
            com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.notifyTypes(types);
        }
    }

    /** 規則批次內只記錄待重建類型，由 {@link #runRuleBatch} 統一收尾。 */
    private static boolean deferRuleRebuild(String recipeTypeId) {
        if (RULE_BATCH_DEPTH.get() <= 0) return false;
        if (recipeTypeId != null && !recipeTypeId.isEmpty()) RULE_BATCH_TYPES.get().add(recipeTypeId);
        return true;
    }

    // ====== 核心调用 ======

    /**
     * 仅应用剥离规则，不需要机器上下文。
     * 供 RecipeIterator.next() 等无机器场景使用。
     */
    public static void applyStripByType(GTRecipe recipe) {
        if (recipe == null || recipe.recipeType == null) return;
        if (isCanonicalLookupRecipe(recipe)) return;
        String typeId = recipe.recipeType.registryName.toString();
        var stripList = STRIP_RULES.get(typeId);
        if (stripList == null) return;
        String recipeId = recipe.getId() != null ? recipe.getId().toString() : "";
        for (StripEntry rule : stripList) {
            if (!rule.recipeId.isEmpty()) {
                boolean idMatch = recipeId.equals(rule.recipeId) || recipeId.contains(rule.recipeId);
                if (!idMatch) continue;
            }
            applyStrip(recipe, rule);
        }
    }

    /** 供 BranchStripMixin 调用的实时替换——对单个配方应用替换规则 */
    public static void applyReplaceByType(GTRecipe recipe) {
        if (recipe == null || recipe.recipeType == null) return;
        if (isCanonicalLookupRecipe(recipe)) return;
        String typeId = recipe.recipeType.registryName.toString();
        var replaceList = REPLACE_RULES.get(typeId);
        if (replaceList == null || replaceList.isEmpty()) return;
        String rid = recipe.getId() != null ? recipe.getId().toString() : "";
        for (ReplaceEntry rule : replaceList) {
            if (!rule.recipeId.isEmpty()) {
                if (!matchesRecipeId(rid, rule.recipeId)) continue;
            }
            replaceInMap(recipe.inputs, rule.oldItem, rule.newItem, rule.oldIsFluid, rule.count, rule.circuitNumber);
            replaceInMap(recipe.outputs, rule.oldItem, rule.newItem, rule.oldIsFluid, rule.count, rule.circuitNumber);
            replaceInMap(recipe.tickInputs, rule.oldItem, rule.newItem, rule.oldIsFluid, rule.count, rule.circuitNumber);
            replaceInMap(recipe.tickOutputs, rule.oldItem, rule.newItem, rule.oldIsFluid, rule.count, rule.circuitNumber);
        }
    }

    public static GTRecipe applyFromRecipe(MetaMachine machine, GTRecipe recipe) {
        if (recipe == null || recipe.recipeType == null) return recipe;
        String typeId = recipe.recipeType.registryName.toString();
        LOG.debug("[ModAPI] applyFromRecipe called: type={}, machine={}", typeId, machine.getClass().getSimpleName());
        return apply(typeId, machine, recipe);
    }

    public static GTRecipe apply(String recipeTypeId, MetaMachine machine, GTRecipe recipe) {
        if (recipe == null) return null;
        LOG.debug("[ModAPI] apply: type={}, rules={}", recipeTypeId,
                STRIP_RULES.getOrDefault(recipeTypeId, Collections.emptyList()).size());

        // 1. 应用 JS 修饰器
        var jsList = JS_MODIFIERS.get(recipeTypeId);
        if (jsList != null) {
            Object current = recipe;
            for (JSRecipeModifier mod : jsList) {
                try {
                    current = mod.apply(machine, current);
                    if (current == null) return null;
                } catch (Exception e) {
                    LOG.warn("JS 修饰器执行失败 [{}]: {}", recipeTypeId, e.getMessage());
                }
            }
            if (!(current instanceof GTRecipe r)) return recipe;
            recipe = r;
        }

        // lookup 已经写入规则副本时只保留 JS 修饰器，避免替换链重复执行。
        if (!isCanonicalLookupRecipe(recipe)) {
            applyStripByType(recipe);
            applyReplaceByType(recipe);
        }

        return recipe;
    }

    private static void applyStrip(GTRecipe recipe, StripEntry rule) {
        RecipeCapability<?> cap = rule.isFluid ? FluidRecipeCapability.CAP : ItemRecipeCapability.CAP;
        Map<RecipeCapability<?>, List<Content>>[] targets;
        if (rule.isInput) {
            targets = new Map[]{recipe.inputs, recipe.tickInputs};
        } else {
            targets = new Map[]{recipe.outputs, recipe.tickOutputs};
        }
        for (Map<RecipeCapability<?>, List<Content>> target : targets) {
            var contents = target.get(cap);
            if (contents == null) continue;

        // 部分配方的 List 是 Guava ImmutableList，不可变
        List<Content> mutable;
        if (contents instanceof com.google.common.collect.ImmutableCollection) {
            mutable = new java.util.ArrayList<>(contents);
            target.put(cap, mutable);
        } else {
            mutable = contents;
        }

        int before = mutable.size();
        mutable.removeIf(content -> {
            if (rule.isFluid) {
                if (content.content instanceof com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient fi) {
                    return matchesFluidIngredient(fi, rule.targetItem);
                }
                if (content.content instanceof com.lowdragmc.lowdraglib.side.fluid.FluidStack fs) {
                    return matchesFluid(fs, rule.targetItem);
                }
                return false;
            }
            // 物品剥离
            if (content.content instanceof SizedIngredient si) {
                return matchesItemIngredient(si, rule.targetItem);
            }
            if (content.content instanceof ItemStack is) {
                return matchesItem(is, rule.targetItem);
            }
            return false;
        });
        int removed = before - mutable.size();
        if (removed > 0) {
            LOG.debug("[ModAPI] 已剥离 {} 个条目 [{}] from {} (recipeId={})",
                    removed, rule.targetItem, rule.isInput ? "输入" : "输出", rule.recipeId);
        } else if (before > 0) {
            LOG.debug("[ModAPI] 未匹配到剥离目标 [{}] in {} (items count={})",
                    rule.targetItem, rule.isInput ? "输入" : "输出", before);
        }
        }
    }

    private static boolean matchesItem(ItemStack stack, String target) {
        target = normalizeTarget(target);
        var id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null) return false;
        String idStr = id.toString();
        if (idStr.equals(target) || idStr.contains(target)) return true;
        String name = stack.getHoverName().getString();
        return name.contains(target);
    }

    private static boolean matchesFluid(com.lowdragmc.lowdraglib.side.fluid.FluidStack stack, String target) {
        target = normalizeTarget(target);
        var id = net.minecraftforge.registries.ForgeRegistries.FLUIDS.getKey(stack.getFluid());
        if (id == null) return false;
        return id.toString().equals(target) || id.toString().contains(target);
    }

    /** 检查 FluidIngredient 是否匹配目标（支持 #tag 和精确流体ID） */
    private static boolean matchesFluidIngredient(
            com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient fi, String target) {
        target = normalizeTarget(target);
        if (target.startsWith("#")) {
            String tagId = target.substring(1); // "forge:gases"
            if (fi.values != null) {
                for (var v : fi.values) {
                    if (v instanceof com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient.TagValue tv) {
                        var tag = tv.getTag();
                        if (tag != null && tag.location().toString().equals(tagId)) return true;
                    }
                }
            }
            return false;
        }
        // Exact fluid ID match
        var stacks = fi.getStacks();
        for (var stack : stacks) {
            if (stack != null && matchesFluid(stack, target)) return true;
        }
        return false;
    }

    /** 检查 SizedIngredient 是否匹配目标（支持 #tag 和精确物品ID） */
    private static boolean matchesItemIngredient(SizedIngredient si, String target) {
        target = normalizeTarget(target);
        if (target.startsWith("#")) {
            String tagId = target.substring(1);
            var stacks = si.getItems();
            for (var stack : stacks) {
                for (var tag : stack.getTags().toList()) {
                    if (tag.location().toString().equals(tagId)) return true;
                }
            }
            return false;
        }
        var stacks = si.getItems();
        for (var stack : stacks) {
            if (stack != null && matchesItem(stack, target)) return true;
        }
        return false;
    }

    /** 配方ID匹配：支持从JEI复制的完整ID(gtceu:nano_forge/vibranium_nanoswarm)或仅配方名 */
    private static boolean matchesRecipeId(String actualRecipeId, String filter) {
        if (filter.isEmpty()) return true;
        if (actualRecipeId.equals(filter)) return true;
        if (actualRecipeId.endsWith("/" + filter)) return true;
        return actualRecipeId.contains(filter);
    }

    /** 兼容配置中误写的外层单引号/双引号，例如 "'#forge:gases'"。 */
    private static String normalizeTarget(String target) {
        if (target == null) return "";
        String value = target.trim();
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '\'' && last == '\'') || (first == '"' && last == '"')) {
                value = value.substring(1, value.length() - 1).trim();
            }
        }
        return value;
    }

    // ====== 配方删除（统一走规则 + 重建） ======

    /**
     * 从指定配方类型中删除包含 targetItem 的配方，可选重加去掉了 targetItem 的版本。
     *
     * <p>不直接改写 lookup：命中配方转成持久化规则（删除正则或剥离规则），
     * 由 {@code RecipeRebuildService} 统一重建，雙表與快照才不會脱節。</p>
     * @return 命中的配方数量
     */
    public static int deleteRecipes(String recipeTypeId, String targetItem, boolean reAdd) {
        List<GTRecipe> matched = new ArrayList<>();
        for (GTRecipe recipe : snapshotRecipes(recipeTypeId)) {
            if (hasInputItem(recipe, targetItem)) matched.add(recipe);
        }
        if (matched.isEmpty()) {
            LOG.info("[ModAPI] {} 无包含 {} 的配方", recipeTypeId, targetItem);
            return 0;
        }
        runRuleBatch(() -> {
            for (GTRecipe recipe : matched) {
                if (recipe.getId() == null) continue;
                String recipeId = recipe.getId().toString();
                if (reAdd) {
                    addStripRule(recipeTypeId, new StripEntry(targetItem, true, false, recipeId));
                } else {
                    addDeleteRule(recipeTypeId, new DeleteEntry(Pattern.quote(recipeId)));
                }
            }
        });
        LOG.info("[ModAPI] 删除规则已登记: {} 个配方 [{}] from {}, 模式={}",
                matched.size(), targetItem, recipeTypeId, reAdd ? "剥离输入" : "整条删除");
        return matched.size();
    }

    private static boolean hasInputItem(GTRecipe recipe, String targetItem) {
        if (recipe == null) return false;
        var items = recipe.inputs.get(ItemRecipeCapability.CAP);
        if (items == null) return false;
        for (Content content : items) {
            if (content == null) continue;
            if (content.content instanceof SizedIngredient si) {
                var stacks = si.getItems();
                if (stacks.length > 0 && matchesItem(stacks[0], targetItem)) return true;
            } else if (content.content instanceof ItemStack is && matchesItem(is, targetItem)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 统计一次替换规则会命中多少个配方。
     *
     * <p>实际修改由 {@link #addReplaceRule} 登记的规则完成并统一重建；
     * 这里只从不可变快照统计数量，不再就地改写活 lookup。</p>
     */
    public static int replaceInRecipes(String recipeTypeId, String oldItem, String newItem,
                                        boolean oldIsFluid, boolean newIsFluid, Boolean forceNotConsumable, int newItemCount, int circuitNumber,
                                        String filterRecipeId) {
        if (recipeTypeId == null || oldItem == null) return 0;
        String filter = filterRecipeId == null ? "" : filterRecipeId;
        int count = 0;
        for (GTRecipe recipe : snapshotRecipes(recipeTypeId)) {
            if (recipe.getId() != null && !filter.isEmpty()
                    && !matchesRecipeId(recipe.getId().toString(), filter)) {
                continue;
            }
            if (containsContent(recipe, oldItem, oldIsFluid)) count++;
        }
        LOG.info("[ModAPI] 替换规则命中: {} -> {} in {} ({} 个配方)", oldItem, newItem, recipeTypeId, count);
        return count;
    }

    private static boolean containsContent(GTRecipe recipe, String targetItem, boolean isFluid) {
        if (recipe == null) return false;
        return containsContent(recipe.inputs, targetItem, isFluid)
                || containsContent(recipe.outputs, targetItem, isFluid)
                || containsContent(recipe.tickInputs, targetItem, isFluid)
                || containsContent(recipe.tickOutputs, targetItem, isFluid);
    }

    private static boolean containsContent(
            Map<RecipeCapability<?>, List<Content>> table, String targetItem, boolean isFluid) {
        if (table == null) return false;
        RecipeCapability<?> cap = isFluid ? FluidRecipeCapability.CAP : ItemRecipeCapability.CAP;
        var contents = table.get(cap);
        if (contents == null) return false;
        for (Content content : contents) {
            if (content == null || content.content == null) continue;
            if (isFluid) {
                if (content.content instanceof com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient fi
                        && matchesFluidIngredient(fi, targetItem)) return true;
                if (content.content instanceof com.lowdragmc.lowdraglib.side.fluid.FluidStack fs
                        && matchesFluid(fs, targetItem)) return true;
            } else {
                if (content.content instanceof SizedIngredient si
                        && matchesItemIngredient(si, targetItem)) return true;
                if (content.content instanceof ItemStack is && matchesItem(is, targetItem)) return true;
            }
        }
        return false;
    }

    /** 自动扫描注册表，配对 raw_X→X_ingot/dust，批量替换 */
    /** 批量精确替换——传入旧ID数组和新ID数组，一对一对改 */
    public static int replaceBatch(String recipeTypeId, String[] oldItems, String[] newItems) {
        if (oldItems == null || newItems == null || oldItems.length != newItems.length) return 0;
        java.util.Map<Pattern, String> patterns = new java.util.LinkedHashMap<>();
        for (int i = 0; i < oldItems.length; i++)
            patterns.put(Pattern.compile(Pattern.quote(oldItems[i])), newItems[i]);
        if (patterns.isEmpty()) return 0;
        int total = applyContentTransform(recipeTypeId, "replaceBatch", copy -> {
            boolean found = false;
            for (var entry : patterns.entrySet()) {
                Pattern p = entry.getKey();
                String newId = entry.getValue();
                found |= replacePatternInMap(copy.inputs, copy, p, newId);
                found |= replacePatternInMap(copy.outputs, copy, p, newId);
                found |= replacePatternInMap(copy.tickInputs, copy, p, newId);
                found |= replacePatternInMap(copy.tickOutputs, copy, p, newId);
            }
            return found;
        });
        LOG.info("[RepBatch] {} 完成: {} 条配方已转写为覆写", recipeTypeId, total);
        return total;
    }

    public static int replaceAllRawOres(String recipeTypeId) {
        java.util.Map<String, String> map = new java.util.LinkedHashMap<>();
        String[] SUFFIXES = {"_ingot", "_dust", "_gem", ""}; // 递减：ingot>dust>gem>裸名
        for (var e : net.minecraftforge.registries.ForgeRegistries.ITEMS.getEntries()) {
            String key = e.getKey().location().toString();
            int slash = key.indexOf('/');
            if (slash < 0) continue;
            String ns = key.substring(0, slash);
            String path = key.substring(slash + 1);
            if (!path.startsWith("raw_")) continue;
            String base = path.substring(4); // 去掉 raw_ 前缀
            // 尝试每种后缀，找到存在的就停
            for (String suf : SUFFIXES) {
                String target = ns + ":" + base + suf;
                if (suf.isEmpty()) target = ns + ":" + base; // 裸名
                if (net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(new ResourceLocation(target))) {
                    map.put(key, target);
                    break;
                }
            }
        }
        map.put("gtceu:raw_nether_quartz", "minecraft:quartz");
        if (map.isEmpty()) return 0;

        // 预编译所有映射的Pattern
        java.util.Map<Pattern, String> patterns = new java.util.LinkedHashMap<>();
        for (var entry : map.entrySet())
            patterns.put(Pattern.compile(Pattern.quote(entry.getKey())), entry.getValue());

        int total = applyContentTransform(recipeTypeId, "replaceAllRawOres", copy -> {
            boolean found = false;
            for (var entry : patterns.entrySet()) {
                Pattern p = entry.getKey();
                String newId = entry.getValue();
                found |= replacePatternInMap(copy.inputs, copy, p, newId);
                found |= replacePatternInMap(copy.outputs, copy, p, newId);
                found |= replacePatternInMap(copy.tickInputs, copy, p, newId);
                found |= replacePatternInMap(copy.tickOutputs, copy, p, newId);
            }
            return found;
        });
        LOG.info("[RawOreRep] {} 完成: {} 条配方已转写为覆写", recipeTypeId, total);
        return total;
    }

    public static int replacePatternRecipes(String recipeTypeId, String oldRegex, String newPattern) {
        Pattern oldPat = Pattern.compile(oldRegex);
        int count = applyContentTransform(recipeTypeId, "replacePatternRecipes", copy -> {
            boolean found = false;
            found |= replacePatternInMap(copy.inputs, copy, oldPat, newPattern);
            found |= replacePatternInMap(copy.outputs, copy, oldPat, newPattern);
            found |= replacePatternInMap(copy.tickInputs, copy, oldPat, newPattern);
            found |= replacePatternInMap(copy.tickOutputs, copy, oldPat, newPattern);
            return found;
        });
        LOG.info("[ModAPI] 模式替换: {} regex=[{}]->[{}] ({} 条配方)", recipeTypeId, oldRegex, newPattern, count);
        return count;
    }

    /**
     * 内容级变换统一入口：从不可变快照取副本、变换、写成编辑覆写，再做一次统一重建。
     *
     * <p>旧实现直接改写活 lookup，既不会写原版表，也会在下次重建时被快照覆盖。
     * 写成覆写后规则、重建、双表与客户端同步都回到同一条主路径。</p>
     */
    private static int applyContentTransform(
            String recipeTypeId, String reason,
            java.util.function.Function<GTRecipe, Boolean> transform) {
        if (recipeTypeId == null || recipeTypeId.isEmpty() || transform == null) return 0;
        com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeOverrideStore store =
                new com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeOverrideStore(
                        com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.ensureParent(
                                com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.recipeOverrides()));
        Map<com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeBase, String> payloads =
                new LinkedHashMap<>();
        for (GTRecipe snapshot : com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService
                .originalsOfType(recipeTypeId)) {
            if (snapshot == null || snapshot.getId() == null) continue;
            GTRecipe copy = snapshot.copy();
            isolateContentList(copy.inputs, ItemRecipeCapability.CAP);
            isolateContentList(copy.inputs, FluidRecipeCapability.CAP);
            isolateContentList(copy.outputs, ItemRecipeCapability.CAP);
            isolateContentList(copy.outputs, FluidRecipeCapability.CAP);
            isolateContentList(copy.tickInputs, ItemRecipeCapability.CAP);
            isolateContentList(copy.tickInputs, FluidRecipeCapability.CAP);
            isolateContentList(copy.tickOutputs, ItemRecipeCapability.CAP);
            isolateContentList(copy.tickOutputs, FluidRecipeCapability.CAP);
            if (!Boolean.TRUE.equals(transform.apply(copy))) continue;
            com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeBase original =
                    com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeBase.from(snapshot);
            com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeBase edited =
                    com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeBase.from(copy);
            if (original == null || edited == null) continue;
            payloads.put(edited,
                    com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeFingerprint.of(original));
        }
        if (payloads.isEmpty()) return 0;
        try {
            store.putAll(payloads, "shanhai-" + reason);
        } catch (java.io.IOException e) {
            LOG.warn("[ModAPI] 写入覆写失败 ({}): {}", recipeTypeId, e.getMessage());
            return 0;
        }
        com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.rebuildType(
                recipeTypeId,
                com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.RebuildReason.RULE_CHANGED);
        return payloads.size();
    }

    private static void isolateContentList(Map<RecipeCapability<?>, List<Content>> map, RecipeCapability<?> cap) {
        var list = map.get(cap);
        if (list != null) map.put(cap, new ArrayList<>(list));
    }

    private static boolean replacePatternInMap(Map<RecipeCapability<?>, List<Content>> map, GTRecipe recipe,
                                                Pattern oldPat, String newPattern) {
        RecipeCapability<?> cap = ItemRecipeCapability.CAP;
        var contents = map.get(cap);
        boolean isFluid = false;
        if (contents == null) { cap = FluidRecipeCapability.CAP; contents = map.get(cap); isFluid = true; }
        if (contents == null) return false;

        boolean changed = false;
        List<Content> newList = new ArrayList<>();
        for (Content c : contents) {
            if (c == null || c.content == null) { newList.add(c); continue; }
            String id = isFluid ? getFluidId(c.content) : getItemId(c.content);
            if (id == null || id.isEmpty()) { newList.add(c); continue; }
            java.util.regex.Matcher m = oldPat.matcher(id);
            if (!m.find()) { newList.add(c); continue; }
            String newId = m.replaceAll(newPattern);
            if (newId.equals(id)) { newList.add(c); continue; }
            // 构建替换后的 Content
            Content newContent = buildReplacedContent(c, isFluid, newId);
            if (newContent != null) { newList.add(newContent); changed = true; }
            else { newList.add(c); }
        }
        if (changed) map.put(cap, newList);
        return changed;
    }

    private static String getItemId(Object content) {
        if (content instanceof SizedIngredient si) {
            var items = si.getItems();
            if (items.length > 0) {
                var key = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(items[0].getItem());
                return key != null ? key.toString() : null;
            }
        } else if (content instanceof ItemStack is) {
            var key = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(is.getItem());
            return key != null ? key.toString() : null;
        }
        return null;
    }

    private static String getFluidId(Object content) {
        if (content instanceof FluidIngredient fi) {
            var stacks = fi.getStacks();
            if (stacks.length > 0) {
                var key = net.minecraftforge.registries.ForgeRegistries.FLUIDS.getKey(stacks[0].getFluid());
                return key != null ? key.toString() : null;
            }
        }
        return null;
    }

    private static Content buildReplacedContent(Content original, boolean isFluid, String newId) {
        var res = new ResourceLocation(newId);
        if (isFluid) {
            if (original.content instanceof FluidIngredient fi) {
                var fluid = net.minecraftforge.registries.ForgeRegistries.FLUIDS.getValue(res);
                if (fluid != null) {
                    return new Content(FluidIngredient.of(FluidStack.create(fluid, fi.getAmount(), fi.getNbt())),
                            original.chance, original.maxChance, original.tierChanceBoost, original.slotName, original.uiName);
                }
            }
        } else {
            var item = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(res);
            if (item != null) {
                int cnt = 1;
                if (original.content instanceof SizedIngredient si) {
                    var items = si.getItems();
                    if (items.length > 0) cnt = items[0].getCount();
                } else if (original.content instanceof ItemStack is) {
                    cnt = is.getCount();
                }
                try {
                    return new Content(SizedIngredient.create(new ItemStack(item, cnt)),
                            original.chance, original.maxChance, original.tierChanceBoost, original.slotName, original.uiName);
                } catch (Exception ignored) {}
            }
        }
        return null;
    }

    private static boolean replaceInMap(Map<RecipeCapability<?>, List<Content>> map,
                                         String oldId, String newId, boolean isFluid, int newItemCount, int circuitNumber) {
        RecipeCapability<?> cap = isFluid ? FluidRecipeCapability.CAP : ItemRecipeCapability.CAP;
        var contents = map.get(cap);
        if (contents == null) return false;
        boolean changed = false;
        for (Content c : contents) {
            if (isFluid) {
                if (c.content instanceof com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient fi) {
                    if (matchesFluidIngredient(fi, oldId)) {
                        var newFluid = net.minecraftforge.registries.ForgeRegistries.FLUIDS.getValue(
                                new ResourceLocation(newId));
                        if (newFluid != null) {
                            long amount = newItemCount > 0 ? (long) newItemCount * 1000 : fi.getAmount();
                            fi.stacks[0] = com.lowdragmc.lowdraglib.side.fluid.FluidStack.create(
                                    newFluid, amount, fi.getNbt());
                            changed = true;
                        }
                    }
                }
            } else {
                if (c.content instanceof SizedIngredient si) {
                    if (matchesItemIngredient(si, oldId)) {
                        int count = newItemCount > 0 ? newItemCount : (si.getItems().length > 0 ? si.getItems()[0].getCount() : 1);
                        net.minecraft.world.item.ItemStack newStack;
                        if (circuitNumber >= 0) {
                            newStack = com.gregtechceu.gtceu.common.item.IntCircuitBehaviour.stack(circuitNumber);
                            newStack.setCount(count);
                        } else {
                            var newItem = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                                    new ResourceLocation(newId));
                            if (newItem == null) continue;
                            newStack = new net.minecraft.world.item.ItemStack(newItem, count);
                        }
                        try {
                            c.content = SizedIngredient.create(newStack);
                            changed = true;
                        } catch (Exception ignored) {}
                    }
                }
                if (c.content instanceof ItemStack is && matchesItem(is, oldId)) {
                    int count = newItemCount > 0 ? newItemCount : is.getCount();
                    net.minecraft.world.item.ItemStack newStack;
                    if (circuitNumber >= 0) {
                        newStack = com.gregtechceu.gtceu.common.item.IntCircuitBehaviour.stack(circuitNumber);
                        newStack.setCount(count);
                    } else {
                        var newItem = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                                new ResourceLocation(newId));
                        if (newItem == null) continue;
                        newStack = new net.minecraft.world.item.ItemStack(newItem, count);
                    }
                    c.content = newStack;
                    changed = true;
                }
                // GTCEu 自定义 Ingredient（模具、IntCircuit 等）
                if (c.content instanceof net.minecraft.world.item.crafting.Ingredient ing) {
                    var stacks = ing.getItems();
                    if (stacks.length > 0 && matchesItem(stacks[0], oldId)) {
                        int count = newItemCount > 0 ? newItemCount : stacks[0].getCount();
                        net.minecraft.world.item.ItemStack newStack;
                        if (circuitNumber >= 0) {
                            newStack = com.gregtechceu.gtceu.common.item.IntCircuitBehaviour.stack(circuitNumber);
                            newStack.setCount(count);
                        } else {
                            var newItem = net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                                    new ResourceLocation(newId));
                            if (newItem == null) continue;
                            newStack = new net.minecraft.world.item.ItemStack(newItem, count);
                        }
                        try {
                            c.content = SizedIngredient.create(newStack);
                            changed = true;
                        } catch (Exception ignored) {}
                    }
                }
            }
        }
        return changed;
    }

    public static int count(String recipeTypeId) {
        return JS_MODIFIERS.getOrDefault(recipeTypeId, Collections.emptyList()).size()
             + STRIP_RULES.getOrDefault(recipeTypeId, Collections.emptyList()).size();
    }

    // ====== 剥离规则应用到 Lookup 模板（ServerStartedEvent 调用） ======

    /** 运行期被“配方开关”禁用的配方快照，键为 recipeType|recipeId。 */
    private static final Map<String, GTRecipe> DISABLED_RECIPES = new LinkedHashMap<>();

    /** KubeJS 配方开关配置：键为完整配方 ID，false 表示禁用。 */
    private static final Map<String, Boolean> PERSISTED_RECIPE_TOGGLES = new LinkedHashMap<>();
    private static boolean LOADING_RECIPE_TOGGLES;

    /** addRecipe Mixin 的单一规则入口。返回 null 表示该配方被删除规则拦截。 */
    public static GTRecipe prepareLookupRecipe(GTRecipe recipe) {
        if (recipe == null || recipe.recipeType == null || recipe.recipeType.registryName == null) return recipe;
        if (SUPPRESS_LOOKUP_RECIPE_MODIFIERS.get()) return recipe;

        String typeId = recipe.recipeType.registryName.toString();
        if (!hasRuntimeStripOrReplaceRules(typeId) && !hasRuntimeDeleteRules(typeId)) return recipe;

        captureOriginalRecipe(typeId, recipe);
        GTRecipe copy = recipe.copy();
        applyStripByType(copy);
        applyReplaceByType(copy);
        if (matchesDeleteRule(typeId, copy)) {
            return null;
        }
        markCanonicalLookupRecipe(typeId, copy);
        return copy;
    }

    /** 标识比较的 canonical 集合，按类型隔离，重建该类型时整体替换。 */
    public static void markCanonicalLookupRecipe(String recipeTypeId, GTRecipe recipe) {
        if (recipeTypeId == null || recipeTypeId.isEmpty() || recipe == null) return;
        canonicalSet(recipeTypeId).add(recipe);
    }

    /** 用本次写回 lookup 的副本整体替换该类型的 canonical 标记。 */
    public static void replaceCanonicalLookupRecipes(String recipeTypeId, Iterable<? extends GTRecipe> recipes) {
        if (recipeTypeId == null || recipeTypeId.isEmpty()) return;
        Set<GTRecipe> marked = Collections.synchronizedSet(
                Collections.newSetFromMap(new IdentityHashMap<>()));
        if (recipes != null) {
            for (GTRecipe recipe : recipes) {
                if (recipe != null) marked.add(recipe);
            }
        }
        CANONICAL_LOOKUP_RECIPES.put(recipeTypeId, marked);
    }

    /** 增量刷新时追加本次写回的副本。 */
    public static void markCanonicalLookupRecipes(String recipeTypeId, Iterable<? extends GTRecipe> recipes) {
        if (recipeTypeId == null || recipeTypeId.isEmpty() || recipes == null) return;
        Set<GTRecipe> marked = canonicalSet(recipeTypeId);
        for (GTRecipe recipe : recipes) {
            if (recipe != null) marked.add(recipe);
        }
    }

    /** 增量刷新时摘掉被替换掉的旧副本，避免集合随着编辑次数一直增长。 */
    public static void unmarkCanonicalLookupRecipe(String recipeTypeId, String recipeId) {
        if (recipeTypeId == null || recipeTypeId.isEmpty() || recipeId == null || recipeId.isEmpty()) return;
        Set<GTRecipe> marked = CANONICAL_LOOKUP_RECIPES.get(recipeTypeId);
        if (marked == null) return;
        marked.removeIf(recipe -> recipe == null || recipe.getId() == null
                || recipeId.equals(recipe.getId().toString()));
    }

    private static Set<GTRecipe> canonicalSet(String recipeTypeId) {
        return CANONICAL_LOOKUP_RECIPES.computeIfAbsent(recipeTypeId, key ->
                Collections.synchronizedSet(Collections.newSetFromMap(new IdentityHashMap<>())));
    }

    public static boolean isCanonicalLookupRecipe(GTRecipe recipe) {
        if (recipe == null || recipe.recipeType == null || recipe.recipeType.registryName == null) return false;
        Set<GTRecipe> marked = CANONICAL_LOOKUP_RECIPES.get(recipe.recipeType.registryName.toString());
        return marked != null && marked.contains(recipe);
    }

    /**
     * 準備 JEI 顯示用配方。RecipeManager 內的原始 JSON 配方不改寫；只有命中
     * 山海規則的 GT 配方才建立副本。lookup 已寫回的 canonical 副本直接沿用，
     * 避免 JEI 再次套用同一條規則。
     */
    public static GTRecipe prepareJeiRecipe(GTRecipe recipe) {
        if (recipe == null || recipe.recipeType == null || recipe.recipeType.registryName == null) {
            return recipe;
        }
        String typeId = recipe.recipeType.registryName.toString();
        if (!hasRuntimeStripOrReplaceRules(typeId)) return recipe;
        if (isCanonicalLookupRecipe(recipe) && !hasRuntimeJSModifiers(typeId)) return recipe;
        GTRecipe copy = recipe.copy();
        applyStripByType(copy);
        applyReplaceByType(copy);
        return copy;
    }

    /**
     * KubeJS 重建 GTCEu lookup 时可能把同一 recipeId 的旧对象再次留下；只在运行时清掉旧索引，
     * 不触碰 RecipeManager 保存的源码配方。
     */
    public static void removeDuplicateLookupRecipe(GTRecipe recipe) {
        if (recipe == null || recipe.recipeType == null || recipe.recipeType.registryName == null
                || SUPPRESS_LOOKUP_RECIPE_MODIFIERS.get()) return;
        String typeId = recipe.recipeType.registryName.toString();
        if (!hasRuntimeStripOrReplaceRules(typeId) && !hasRuntimeDeleteRules(typeId)) return;
        String id = recipe.getId() != null ? recipe.getId().toString() : "";
        if (id.isEmpty()) return;

        var lookup = recipe.recipeType.getLookup();
        if (lookup == null || lookup.getLookup() == null) return;
        Map<String, GTRecipe> unique = new LinkedHashMap<>();
        final boolean[] found = new boolean[1];
        SUPPRESS_GET_RECIPES_STRIP.set(true);
        try {
            lookup.getLookup().getRecipes(true).forEach(existing -> {
                if (existing == null || existing.getId() == null) return;
                String existingId = existing.getId().toString();
                if (id.equals(existingId)) {
                    found[0] = true;
                } else {
                    unique.putIfAbsent(existingId, existing);
                }
            });
        } finally {
            SUPPRESS_GET_RECIPES_STRIP.set(false);
        }
        if (!found[0]) return;

        SUPPRESS_LOOKUP_RECIPE_MODIFIERS.set(true);
        try {
            lookup.removeAllRecipes();
            for (GTRecipe existing : unique.values()) RecipeRebuildService.addLookupRecipe(lookup, existing);
        } finally {
            SUPPRESS_LOOKUP_RECIPE_MODIFIERS.set(false);
        }
        LOG.info("[ModAPI] 移除 lookup 中旧配方: {} / {}，保留后续同 ID 版本", typeId, id);
    }

    /** 供 GTRecipeType.getRecipe 直接查询路径使用的唯一运行时配方。 */
    public static GTRecipe findLookupRecipeById(String recipeTypeId, String recipeId) {
        if (recipeTypeId == null || recipeId == null || recipeId.isEmpty()) return null;
        var type = GTRegistries.RECIPE_TYPES.get(new ResourceLocation(recipeTypeId));
        if (type == null || type.getLookup() == null || type.getLookup().getLookup() == null) return null;
        final GTRecipe[] found = new GTRecipe[1];
        SUPPRESS_GET_RECIPES_STRIP.set(true);
        try {
            type.getLookup().getLookup().getRecipes(true).forEach(recipe -> {
                if (found[0] == null && recipe != null && recipe.getId() != null) {
                    String id = recipe.getId().toString();
                    if (recipeId.equals(id) || recipeId.equals(recipe.getId().getPath())
                            || id.endsWith(":" + recipeId)) found[0] = recipe;
                }
            });
        } finally {
            SUPPRESS_GET_RECIPES_STRIP.set(false);
        }
        return found[0];
    }

    /** 在新版 GTRecipe lookup 中按完整 ID 或 path 查找配方类型。 */
    public static String findRecipeTypeById(String recipeId) {
        if (recipeId == null || recipeId.isEmpty()) return null;
        String wanted = recipeId.trim();
        for (var type : GTRegistries.RECIPE_TYPES) {
            if (type == null || type.registryName == null || type.getLookup() == null
                    || type.getLookup().getLookup() == null) continue;
            final boolean[] matched = new boolean[1];
            SUPPRESS_GET_RECIPES_STRIP.set(true);
            try {
                type.getLookup().getLookup().getRecipes(true).forEach(recipe -> {
                    if (recipe == null || recipe.getId() == null) return;
                    String id = recipe.getId().toString();
                    if (wanted.equals(id) || wanted.equals(recipe.getId().getPath())
                            || id.endsWith(":" + wanted)) matched[0] = true;
                });
            } finally {
                SUPPRESS_GET_RECIPES_STRIP.set(false);
            }
            if (matched[0]) return type.registryName.toString();
        }
        return null;
    }

    /**
     * 修改运行期 GTRecipe 的安全字段，并以完整 copy 重建 lookup。
     * 支持 duration、EUt/inputEUt、outputEUt、parallels、ocTier、isFuel。
     */
    public static boolean modifyRecipeField(String recipeTypeId, String recipeId, String field, String rawValue) {
        if (recipeTypeId == null || recipeId == null || field == null || rawValue == null) return false;
        GTRecipe current = findLookupRecipeById(recipeTypeId, recipeId);
        if (current == null) return false;
        GTRecipe copy = current.copy();
        String key = field.trim();
        String value = rawValue.trim();
        if ((value.length() >= 2) && ((value.charAt(0) == '\'' && value.charAt(value.length() - 1) == '\'')
                || (value.charAt(0) == '"' && value.charAt(value.length() - 1) == '"'))) {
            value = value.substring(1, value.length() - 1);
        }
        try {
            if ("duration".equalsIgnoreCase(key)) {
                copy.duration = Math.max(1, Integer.parseInt(value));
            } else if ("EUt".equalsIgnoreCase(key) || "inputEUt".equalsIgnoreCase(key)) {
                RecipeHelper.setInputEUt(copy, Long.parseLong(value));
            } else if ("outputEUt".equalsIgnoreCase(key)) {
                RecipeHelper.setOutputEUt(copy, Long.parseLong(value));
            } else if ("parallels".equalsIgnoreCase(key)) {
                copy.parallels = Math.max(1, Integer.parseInt(value));
            } else if ("ocTier".equalsIgnoreCase(key)) {
                copy.ocTier = Math.max(0, Integer.parseInt(value));
            } else if ("isFuel".equalsIgnoreCase(key)) {
                copy.isFuel = Boolean.parseBoolean(value);
            } else {
                LOG.warn("[ModAPI] 不支持的配方字段: {}", field);
                return false;
            }
            replaceLookupRecipe(recipeTypeId, current.getId().toString(), copy);
            return true;
        } catch (Exception e) {
            LOG.warn("[ModAPI] 修改配方字段失败 {} {}={}: {}", recipeTypeId, field, rawValue, e.getMessage());
            return false;
        }
    }

    private static void replaceLookupRecipe(String recipeTypeId, String recipeId, GTRecipe replacement) {
        var type = GTRegistries.RECIPE_TYPES.get(new ResourceLocation(recipeTypeId));
        if (type == null || type.getLookup() == null || type.getLookup().getLookup() == null) return;
        var lookup = type.getLookup();
        List<GTRecipe> recipes = new ArrayList<>();
        SUPPRESS_GET_RECIPES_STRIP.set(true);
        try {
            lookup.getLookup().getRecipes(true).forEach(recipe -> {
                if (recipe != null && recipe.getId() != null && recipeId.equals(recipe.getId().toString())) {
                    recipes.add(replacement);
                } else if (recipe != null) {
                    recipes.add(recipe);
                }
            });
            SUPPRESS_LOOKUP_RECIPE_MODIFIERS.set(true);
            lookup.removeAllRecipes();
            for (GTRecipe recipe : recipes) RecipeRebuildService.addLookupRecipe(lookup, recipe);
        } finally {
            SUPPRESS_LOOKUP_RECIPE_MODIFIERS.set(false);
            SUPPRESS_GET_RECIPES_STRIP.set(false);
        }
        DShanhaiRecipeModifierAPI.unmarkCanonicalLookupRecipe(recipeTypeId, recipeId);
        markCanonicalLookupRecipe(recipeTypeId, replacement);
        DShanhaiRecipeEngine.clearRecipeCache();
        DShanhaiGTRecipeQuery.resetCache();
        var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && replacement.getId() != null) {
            // 只写回这一条，不再用快照整类覆盖（否则刚改的字段会被还原）
            Map<ResourceLocation, net.minecraft.world.item.crafting.Recipe<?>> upserts =
                    new LinkedHashMap<>();
            upserts.put(replacement.getId(), replacement);
            com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiVanillaRecipeTable
                    .replaceEntries(server, recipeTypeId, upserts, Set.of());
        }
        com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeReverseIndex.invalidate();
        invalidateRecipeCaches("modifyRecipeField:" + recipeTypeId, Set.of(recipeTypeId));
        com.dishanhai.gt_shanhai.network.RecipeSyncPacket.syncRecipeToAll(recipeTypeId, recipeId);
    }

    /** 移除与该配方 ID 完全一致的删除规则（配方开关的启用路径使用）。 */
    private static boolean removeDeleteRuleExact(String recipeTypeId, String recipeId) {
        var rules = DELETE_RULES.get(recipeTypeId);
        if (rules == null || recipeId == null) return false;
        String quoted = Pattern.quote(recipeId);
        boolean removed = rules.removeIf(rule -> rule.recipeRegex.equals(quoted)
                || rule.recipeRegex.equals(recipeId));
        if (rules.isEmpty()) DELETE_RULES.remove(recipeTypeId);
        return removed;
    }

    /** 运行期切换配方：状态由持久化删除规则表达，改动后统一重建。 */
    public static boolean setRecipeEnabled(String recipeId, boolean enabled) {
        String typeId = findRecipeTypeById(recipeId);
        String disabledKey = null;
        if (typeId == null) {
            for (String key : DISABLED_RECIPES.keySet()) {
                if (key.endsWith("|" + recipeId) || key.endsWith(":" + recipeId)) {
                    typeId = key.substring(0, key.indexOf('|'));
                    disabledKey = key;
                    break;
                }
            }
        }
        if (typeId == null) return false;
        GTRecipe current = findLookupRecipeById(typeId, recipeId);
        String fullId = current != null && current.getId() != null ? current.getId().toString()
                : disabledKey != null ? disabledKey.substring(disabledKey.indexOf('|') + 1) : recipeId;
        String key = typeId + "|" + fullId;
        if (enabled) {
            GTRecipe saved = DISABLED_RECIPES.remove(key);
            removePersistedRecipeToggle(fullId);
            removeDeleteRuleExact(typeId, fullId);
            saveDeleteRules();
            saveRecipeTogglesIfNeeded();
            if (saved == null && current != null) return true;
            // 恢复由统一重建完成，保证 lookup 与原版表同步（批次内延后到批次收尾）
            if (!deferRuleRebuild(typeId)) rebuildLookup(typeId);
            DShanhaiRecipeEngine.clearRecipeCache();
            DShanhaiGTRecipeQuery.resetCache();
            return true;
        }
        if (current == null) {
            boolean alreadyDisabled = DISABLED_RECIPES.containsKey(key);
            if (alreadyDisabled) {
                PERSISTED_RECIPE_TOGGLES.put(fullId, Boolean.FALSE);
                saveRecipeTogglesIfNeeded();
            }
            return alreadyDisabled;
        }
        DISABLED_RECIPES.putIfAbsent(key, current.copy());
        removePersistedRecipeToggle(fullId);
        PERSISTED_RECIPE_TOGGLES.put(fullId, Boolean.FALSE);
        addDeleteRule(typeId, new DeleteEntry(Pattern.quote(fullId)));
        DShanhaiRecipeEngine.clearRecipeCache();
        DShanhaiGTRecipeQuery.resetCache();
        saveRecipeTogglesIfNeeded();
        return true;
    }

    /** Restore a single recipe by its full type and ID, including after a restart. */
    public static boolean restoreDisabledRecipe(String recipeTypeId, String recipeId) {
        if (recipeTypeId == null || recipeTypeId.isEmpty() || recipeId == null || recipeId.isEmpty()) return false;
        String key = recipeTypeId + "|" + recipeId;
        GTRecipe original = RecipeOriginalSnapshotStore.copyOf(recipeTypeId, recipeId);
        GTRecipe override = original == null ? RecipeRebuildService.editableOf(recipeTypeId, recipeId) : null;
        GTRecipe disabled = DISABLED_RECIPES.get(key);
        if (original == null && override == null && disabled == null) return false;
        List<String> patterns = getDeleteRules(recipeTypeId).stream().map(rule -> rule.recipeRegex).toList();
        boolean toggled = DISABLED_RECIPES.containsKey(key)
                || Boolean.FALSE.equals(PERSISTED_RECIPE_TOGGLES.get(recipeId));
        if (com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeRestoreRules.decide(
                recipeId, patterns, toggled)
                != com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeRestoreRules.Decision.RESTORE) {
            return false;
        }
        List<DeleteEntry> previousRules = new ArrayList<>(getDeleteRules(recipeTypeId));
        Map<String, Boolean> previousToggles = new LinkedHashMap<>(PERSISTED_RECIPE_TOGGLES);
        if (original == null && override == null) RecipeOriginalSnapshotStore.capture(recipeTypeId, disabled);
        DISABLED_RECIPES.remove(key);
        removePersistedRecipeToggle(recipeId);
        removeDeleteRuleExact(recipeTypeId, recipeId);
        var rulesJson = new com.google.gson.JsonObject();
        DELETE_RULES.forEach((type, entries) -> {
            var array = new com.google.gson.JsonArray();
            entries.forEach(entry -> array.add(entry.recipeRegex));
            rulesJson.add(type, array);
        });
        var togglesJson = new com.google.gson.JsonObject();
        PERSISTED_RECIPE_TOGGLES.forEach((id, value) -> togglesJson.addProperty(id, false));
        var persisted = com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeRestorePersistence.write(
                DELETE_FILE.toPath(), GSON.toJson(rulesJson).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                RECIPE_TOGGLE_FILE.toPath(), GSON.toJson(togglesJson).getBytes(java.nio.charset.StandardCharsets.UTF_8),
                DELETE_FILE.toPath().toAbsolutePath().getParent().resolve("restore-backups"));
        if (!persisted.ok()) {
            if (previousRules.isEmpty()) DELETE_RULES.remove(recipeTypeId);
            else DELETE_RULES.put(recipeTypeId, new CopyOnWriteArrayList<>(previousRules));
            PERSISTED_RECIPE_TOGGLES.clear();
            PERSISTED_RECIPE_TOGGLES.putAll(previousToggles);
            if (disabled != null) DISABLED_RECIPES.put(key, disabled);
            LOG.error("Recipe restore persistence failed: {} rollback_failures={}",
                    persisted.error(), persisted.rollbackFailures());
            return false;
        }
        if (!deferRuleRebuild(recipeTypeId)) rebuildLookup(recipeTypeId);
        DShanhaiRecipeEngine.clearRecipeCache();
        DShanhaiGTRecipeQuery.resetCache();
        return true;
    }

    public static boolean isRecipeEnabled(String recipeId) {
        String typeId = findRecipeTypeById(recipeId);
        if (typeId != null) return true;
        for (String key : DISABLED_RECIPES.keySet()) {
            if (key.endsWith("|" + recipeId) || key.endsWith(":" + recipeId)) return false;
        }
        return false;
    }

    public static List<String> getDisabledRecipeIds() {
        List<String> out = new ArrayList<>();
        for (String key : DISABLED_RECIPES.keySet()) out.add(key.substring(key.indexOf('|') + 1));
        return out;
    }

    public static void resetRecipeToggles() {
        List<GTRecipe> saved = new ArrayList<>(DISABLED_RECIPES.values());
        Set<String> affectedTypes = new LinkedHashSet<>();
        for (GTRecipe recipe : saved) {
            if (recipe == null || recipe.recipeType == null || recipe.recipeType.registryName == null
                    || recipe.getId() == null) continue;
            String typeId = recipe.recipeType.registryName.toString();
            affectedTypes.add(typeId);
            removeDeleteRuleExact(typeId, recipe.getId().toString());
        }
        DISABLED_RECIPES.clear();
        PERSISTED_RECIPE_TOGGLES.clear();
        saveRecipeTogglesIfNeeded();
        saveDeleteRules();
        for (String typeId : affectedTypes) rebuildLookup(typeId);
    }

    public static void clearOriginalSnapshot(String recipeTypeId) {
        if (!SUPPRESS_LOOKUP_RECIPE_MODIFIERS.get()) {
            RecipeOriginalSnapshotStore.clear(recipeTypeId);
        }
    }

    public static boolean hasRuntimeDeleteRules(String recipeTypeId) {
        return !DELETE_RULES.getOrDefault(recipeTypeId, Collections.emptyList()).isEmpty();
    }

    /** 覆寫檔中該類型涉及的所有配方 id（含被移除的來源配方）。 */
    public static Set<String> overrideRecipeIdsFor(String recipeTypeId) {
        if (recipeTypeId == null || recipeTypeId.isEmpty()) return Set.of();
        com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeOverrideStore store =
                new com.dishanhai.gt_shanhai.common.recipe.editor.ShanhaiRecipeOverrideStore(
                        com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.ensureParent(
                                com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.recipeOverrides()));
        Set<String> ids = new LinkedHashSet<>();
        for (var entry : store.entriesForType(recipeTypeId).values()) {
            if (entry == null) continue;
            if (entry.recipeId() != null && !entry.recipeId().isEmpty()) ids.add(entry.recipeId());
            if (!entry.keepOriginal() && entry.sourceRecipeId() != null
                    && !entry.sourceRecipeId().isEmpty()) {
                ids.add(entry.sourceRecipeId());
            }
        }
        return Collections.unmodifiableSet(ids);
    }

    /** 返回需要运行时重建/同步的配方类型，避免刷新时触碰普通全局 JEI 配方。 */
    public static Set<String> getRuntimeRuleTypeIds() {
        Set<String> types = new LinkedHashSet<>();
        types.addAll(STRIP_RULES.keySet());
        types.addAll(REPLACE_RULES.keySet());
        types.addAll(DELETE_RULES.keySet());
        return Collections.unmodifiableSet(types);
    }

    public static boolean isDeletedByRuntimeRule(String recipeTypeId, GTRecipe recipe) {
        return recipe != null && hasRuntimeDeleteRules(recipeTypeId) && matchesDeleteRule(recipeTypeId, recipe);
    }

    private static boolean matchesDeleteRule(String recipeTypeId, GTRecipe recipe) {
        String id = recipe.getId() != null ? recipe.getId().toString() : "";
        for (DeleteEntry rule : DELETE_RULES.getOrDefault(recipeTypeId, Collections.emptyList())) {
            if (Pattern.compile(rule.recipeRegex).matcher(id).find()) return true;
        }
        return false;
    }

    private static void captureOriginalRecipe(String recipeTypeId, GTRecipe recipe) {
        RecipeOriginalSnapshotStore.capture(recipeTypeId, recipe);
    }

    /** addRecipe 重建阶段关闭入口，防止重建副本再次触发 capture/规则套用。 */
    public static final ThreadLocal<Boolean> SUPPRESS_LOOKUP_RECIPE_MODIFIERS =
            ThreadLocal.withInitial(() -> false);

    /** 防止写回 lookup 时再次进入同一条重写。 */
    private static final ThreadLocal<Boolean> REAPPLYING_LOOKUP_RULES =
            ThreadLocal.withInitial(() -> false);

    /**
     * 用当前规则重建有规则的类型的模板。
     * 仅处理 STRIP_RULES + REPLACE_RULES 中出现的类型，不全量扫描缓存。
     */
    public static void updateAllLookupRecipes() {
        List<com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.RebuildReport> reports =
                com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.rebuildAll(
                        com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.RebuildReason.RELOAD);
        LOG.info("[ModAPI] 配方模板重建完成 (类型={}, 剥离={}, 替换={}, 删除={})",
                reports.size(), STRIP_RULES.size(), REPLACE_RULES.size(), DELETE_RULES.size());
    }

    // ====== 配置持久化 ======

    private static final java.io.File STRIP_FILE = com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.ensureParent(
            com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.stripRules()).toFile();
    private static final java.io.File REPLACE_FILE = com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.ensureParent(
            com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.replaceRules()).toFile();
    private static final java.io.File DELETE_FILE = com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.ensureParent(
            com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.deleteRules()).toFile();
    private static final java.io.File RECIPE_TOGGLE_FILE =
            new java.io.File(net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get().toFile(),
                    "kubejs/data/shanhai_recipe_load_config.json");
    private static final com.google.gson.Gson GSON = new com.google.gson.GsonBuilder().setPrettyPrinting().create();

    /** 从 KubeJS 数据目录读取配方开关。配方类型注册前只缓存配置，待 ServerAboutToStart 再应用。 */
    public static void loadRecipeToggles() {
        PERSISTED_RECIPE_TOGGLES.clear();
        if (!RECIPE_TOGGLE_FILE.exists()) return;
        LOADING_RECIPE_TOGGLES = true;
        try (var r = new java.io.FileReader(RECIPE_TOGGLE_FILE)) {
            var json = com.google.gson.JsonParser.parseReader(r);
            if (!json.isJsonObject()) return;
            for (var entry : json.getAsJsonObject().entrySet()) {
                if (entry.getValue() != null && entry.getValue().isJsonPrimitive()
                        && entry.getValue().getAsJsonPrimitive().isBoolean()
                        && !entry.getValue().getAsBoolean()) {
                    PERSISTED_RECIPE_TOGGLES.put(entry.getKey(), Boolean.FALSE);
                }
            }
            LOG.info("已加载配方开关配置: {} 个禁用配方", PERSISTED_RECIPE_TOGGLES.size());
        } catch (Exception e) {
            LOG.warn("加载配方开关配置失败: {}", e.getMessage());
        } finally {
            LOADING_RECIPE_TOGGLES = false;
        }
    }

    /** 在 GT 配方 lookup 完成后应用持久化的禁用状态。 */
    public static void applyPersistedRecipeToggles() {
        if (PERSISTED_RECIPE_TOGGLES.isEmpty()) return;
        List<String> recipeIds = new ArrayList<>(PERSISTED_RECIPE_TOGGLES.keySet());
        boolean previous = LOADING_RECIPE_TOGGLES;
        LOADING_RECIPE_TOGGLES = true;
        int applied = 0;
        try {
            // 逐条禁用会各触发一次整类重建，这里收拢成一个批次
            int[] counter = {0};
            runRuleBatch(() -> {
                for (String recipeId : recipeIds) {
                    if (setRecipeEnabled(recipeId, false)) counter[0]++;
                }
            });
            applied = counter[0];
        } finally {
            LOADING_RECIPE_TOGGLES = previous;
        }
        saveRecipeTogglesIfNeeded();
        LOG.info("已应用持久化配方开关: {}/{} 个禁用配方", applied, recipeIds.size());
    }

    private static void removePersistedRecipeToggle(String recipeId) {
        if (recipeId == null) return;
        PERSISTED_RECIPE_TOGGLES.remove(recipeId);
        int separator = recipeId.indexOf(':');
        if (separator >= 0) PERSISTED_RECIPE_TOGGLES.remove(recipeId.substring(separator + 1));
    }

    private static void saveRecipeTogglesIfNeeded() {
        if (LOADING_RECIPE_TOGGLES) return;
        try {
            java.io.File parent = RECIPE_TOGGLE_FILE.getParentFile();
            if (parent != null) parent.mkdirs();
            var obj = new com.google.gson.JsonObject();
            for (String recipeId : PERSISTED_RECIPE_TOGGLES.keySet()) {
                obj.addProperty(recipeId, false);
            }
            try (var w = new java.io.FileWriter(RECIPE_TOGGLE_FILE)) {
                GSON.toJson(obj, w);
            }
        } catch (Exception e) {
            LOG.warn("保存配方开关配置失败: {}", e.getMessage());
        }
    }

    /** 保存剥离规则到 config/gt_shanhai/recipe/strip_rules.json */
    public static void saveStripRules() {
        try {
            var obj = new com.google.gson.JsonObject();
            for (var entry : STRIP_RULES.entrySet()) {
                var arr = new com.google.gson.JsonArray();
                for (StripEntry rule : entry.getValue()) {
                    var r = new com.google.gson.JsonObject();
                    r.addProperty("item", rule.targetItem);
                    r.addProperty("input", rule.isInput);
                    r.addProperty("fluid", rule.isFluid);
                    r.addProperty("recipeId", rule.recipeId);
                    arr.add(r);
                }
                obj.add(entry.getKey(), arr);
            }
            try (var w = new java.io.FileWriter(STRIP_FILE)) {
                GSON.toJson(obj, w);
            }
        } catch (Exception e) {
            LOG.warn("保存剥离规则失败: {}", e.getMessage());
        }
    }

    /** 从 config/gt_shanhai/strip_rules.json 加载剥离规则 */
    public static void loadStripRules() {
        if (!STRIP_FILE.exists()) return;
        LOADING_STRIP.set(true);
        try (var r = new java.io.FileReader(STRIP_FILE)) {
            var obj = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
            for (var typeEntry : obj.entrySet()) {
                String typeId = typeEntry.getKey();
                var arr = typeEntry.getValue().getAsJsonArray();
                for (var el : arr) {
                    var ruleObj = el.getAsJsonObject();
                    String item = ruleObj.get("item").getAsString();
                    boolean input = ruleObj.get("input").getAsBoolean();
                    boolean fluid = ruleObj.get("fluid").getAsBoolean();
                    String recipeId = ruleObj.has("recipeId") ? ruleObj.get("recipeId").getAsString() : "";
                    addStripRule(typeId, new StripEntry(item, input, fluid, recipeId));
                }
            }
            LOG.info("已加载剥离规则: {} 个类型", obj.size());
        } catch (Exception e) {
            LOG.warn("加载剥离规则失败: {}", e.getMessage());
        } finally {
            LOADING_STRIP.set(false);
        }
    }

    /**
     * 从文件重载剥离 + 替换规则到内存。
     * 重载后立即重建 lookup 模板，确保运行中的配方与最新规则一致；完成后再同步 JEI。
     */
    public static void reloadStripRules() {
        STRIP_RULES.clear();
        REPLACE_RULES.clear();
        DELETE_RULES.clear();
        loadStripRules();
        loadReplaceRules();
        loadDeleteRules();
        loadActivePresets();
        reapplyPersistedLookupRules("command-reload");
        LOG.info("已从文件重新加载: 剥离={}, 替换={}, 删除={}", STRIP_RULES.size(), REPLACE_RULES.size(), DELETE_RULES.size());
    }

    /**
     * 把已经在内存里的剥离/替换/删除/编辑覆盖写进 GTCEu lookup。
     * JEI 会在读取时自行套规则，所以重开后界面仍是新配方；
     * GTCEu 在 RecipeManager.apply 末尾会用数据包原配方重建 lookup，必须在那之后再写一次。
     *
     * <p>这里只做一次全量重建：{@code rebuildAll} 自身已包含 strip/replace/delete/override，
     * 再叠加一次就是同一批类型被重建两轮、发两轮同步包。</p>
     */
    public static void reapplyPersistedLookupRules(String reason) {
        if (REAPPLYING_LOOKUP_RULES.get()) return;
        Set<String> typeIds =
                com.dishanhai.gt_shanhai.common.recipe.RecipeRebuildService.allTypeIds();
        if (typeIds.isEmpty()) return;
        REAPPLYING_LOOKUP_RULES.set(true);
        try {
            // 一次全量重建已含 strip/replace/delete/override 與雙表寫回，
            // 不再疊加 applyAllReplaceRules（那會把同一批類型重建第二輪）
            updateAllLookupRecipes();
            LOG.info("[ModAPI] 已把持久化规则写回 GTCEu 配方层 ({}, 类型={})", reason, typeIds.size());
        } finally {
            REAPPLYING_LOOKUP_RULES.set(false);
        }
    }

    public static void registerPatternCacheOwner(Object owner) {
        if (owner == null) return;
        PATTERN_CACHE_OWNERS.removeIf(ref -> ref.get() == null);
        for (WeakReference<Object> ref : PATTERN_CACHE_OWNERS) {
            Object existing = ref.get();
            if (existing == owner) {
                preparePatternCacheOwnerOnRegister(owner, "register-existing");
                return;
            }
        }
        PATTERN_CACHE_OWNERS.add(new WeakReference<>(owner));
        preparePatternCacheOwnerOnRegister(owner, "register-new");
    }

    public static void runPatternCacheInvalidationBatch(String reason, Runnable action) {
        if (action == null) return;
        beginPatternCacheInvalidationBatch(reason);
        try {
            action.run();
        } finally {
            endPatternCacheInvalidationBatch(reason);
        }
    }

    private static void beginPatternCacheInvalidationBatch(String reason) {
        synchronized (PATTERN_CACHE_INVALIDATION_BATCH_LOCK) {
            if (patternCacheInvalidationBatchDepth == 0) {
                patternCacheInvalidationBatchReason = reason;
                patternCacheInvalidationBatchDirty = false;
            }
            patternCacheInvalidationBatchDepth++;
        }
    }

    private static void endPatternCacheInvalidationBatch(String reason) {
        boolean shouldFlush = false;
        String flushReason = null;
        synchronized (PATTERN_CACHE_INVALIDATION_BATCH_LOCK) {
            if (patternCacheInvalidationBatchDepth <= 0) return;
            patternCacheInvalidationBatchDepth--;
            if (patternCacheInvalidationBatchDepth == 0) {
                shouldFlush = patternCacheInvalidationBatchDirty;
                flushReason = patternCacheInvalidationBatchReason != null ? patternCacheInvalidationBatchReason : reason;
                patternCacheInvalidationBatchDirty = false;
                patternCacheInvalidationBatchReason = null;
            }
        }
        if (shouldFlush) {
            invalidatePatternCaches("batch:" + flushReason);
        }
    }

    private static boolean deferPatternCacheInvalidation(String reason) {
        synchronized (PATTERN_CACHE_INVALIDATION_BATCH_LOCK) {
            if (patternCacheInvalidationBatchDepth <= 0) return false;
            patternCacheInvalidationBatchDirty = true;
            if (patternCacheInvalidationBatchReason == null) {
                patternCacheInvalidationBatchReason = reason;
            }
            return true;
        }
    }

    public static long getPatternCacheRevision() {
        return PATTERN_CACHE_REVISION.get();
    }

    public static long getRecipeRevision() {
        return PATTERN_CACHE_REVISION.get();
    }

    public static long getRecipeTypeRevision(String recipeTypeId) {
        if (recipeTypeId == null || recipeTypeId.isEmpty()) return 0L;
        AtomicLong revision = RECIPE_TYPE_REVISIONS.get(recipeTypeId);
        return revision == null ? 0L : revision.get();
    }

    public static void invalidateRecipeCaches(String reason, Set<String> typeIds) {
        if (typeIds != null) {
            for (String typeId : typeIds) {
                if (typeId != null && !typeId.isEmpty()) {
                    RECIPE_TYPE_REVISIONS
                            .computeIfAbsent(typeId, key -> new AtomicLong())
                            .incrementAndGet();
                }
            }
        }
        invalidatePatternCaches(reason);
    }

    public static boolean invalidatePatternCacheOwner(Object owner, String reason) {
        if (owner == null) return false;
        Set<IMultiController> controllers = Collections.newSetFromMap(new IdentityHashMap<>());
        boolean changed = clearPatternCacheOwner(owner, controllers);
        controllers.forEach(DShanhaiRecipeModifierAPI::refreshPatternController);
        if (changed) {
            LOG.info("[ModAPI] 已失效样板总成缓存: 单个 owner ({}, rev={})", reason, getPatternCacheRevision());
        }
        return changed;
    }

    private static void preparePatternCacheOwnerOnRegister(Object owner, String reason) {
        // Core 已按样板解码电路，虚拟电路也可能来自在途订单的 NBT。注册时不能重放换样板逻辑。
        // 区块离线时也可能发生无脚本的数据包刷新或同 ID 配方覆盖，旧索引没有持久化版本。
        boolean stale = getPatternCacheRevision() != 0 || hasRecipeModificationRules();
        boolean changed = stale && clearPatternCacheOwnerState(owner);
        syncPatternCacheOwnerRevision(owner);
        if (changed) {
            LOG.debug("[ModAPI] 已失效新加载样板总成的配方匹配缓存 ({})", reason);
        }
    }

    private static boolean hasRecipeModificationRules() {
        return !JS_MODIFIERS.isEmpty()
                || !STRIP_RULES.isEmpty()
                || !REPLACE_RULES.isEmpty()
                || !DELETE_RULES.isEmpty();
    }

    public static void unregisterPatternCacheOwner(Object owner) {
        if (owner == null) return;
        PATTERN_CACHE_OWNERS.removeIf(ref -> {
            Object existing = ref.get();
            return existing == null || existing == owner;
        });
    }

    public static void invalidatePatternCaches(String reason) {
        if (deferPatternCacheInvalidation(reason)) return;
        DShanhaiRuntimeRecipeCache.clear();
        long revision = PATTERN_CACHE_REVISION.incrementAndGet();
        int count = 0;
        Set<IMultiController> controllers = Collections.newSetFromMap(new IdentityHashMap<>());
        PATTERN_CACHE_OWNERS.removeIf(ref -> ref.get() == null);
        for (WeakReference<Object> ref : PATTERN_CACHE_OWNERS) {
            Object owner = ref.get();
            if (owner == null) continue;
            if (clearPatternCacheOwner(owner, controllers)) count++;
        }
        controllers.forEach(DShanhaiRecipeModifierAPI::refreshPatternController);
        if (count > 0) LOG.info("[ModAPI] 已失效样板总成缓存: {} 个 ({}, rev={})", count, reason, revision);
        else LOG.debug("[ModAPI] 配方缓存版本已更新: rev={} ({})", revision, reason);
    }

    private static boolean clearPatternCacheOwner(Object owner, Set<IMultiController> controllers) {
        if (owner instanceof MEPatternBufferPartMachine buffer && buffer.isInValid()) return false;
        boolean changed = clearPatternCacheOwnerState(owner);
        try {
            Method method = findMethod(owner.getClass(), "refreshAllByProduct");
            method.invoke(owner);
        } catch (ReflectiveOperationException ex) {
            LOG.warn("[ModAPI] 无法刷新样板总成 {}", owner.getClass().getName(), ex);
        }
        syncPatternCacheOwnerRevision(owner);
        if (owner instanceof MEPatternBufferPartMachine buffer) collectPatternControllers(buffer, controllers);
        return changed;
    }

    private static boolean clearPatternCacheOwnerState(Object owner) {
        boolean changed = false;
        try {
            boolean[] cached = (boolean[]) findField(owner.getClass(), "cacheRecipe").get(owner);
            var recipes = (Int2ReferenceMap<?>) findField(owner.getClass(), "recipeMultipleCacheMap").get(owner);
            // 包含未达到缓存上限的槽。逐槽通知会解析远端区块，甚至移除未就绪的绑定。
            changed = !recipes.isEmpty();
            recipes.clear();
            for (int slot = 0; slot < cached.length; slot++) {
                changed |= cached[slot];
                cached[slot] = false;
            }
        } catch (ReflectiveOperationException | ClassCastException ex) {
            LOG.warn("[ModAPI] 无法失效样板总成的配方索引 {}", owner.getClass().getName(), ex);
        }
        try {
            if (getInternalInventory(owner) instanceof Object[] slots) {
                for (Object slot : slots) changed |= clearSlotMatches(slot);
            }
        } catch (ReflectiveOperationException ex) {
            LOG.warn("[ModAPI] 无法失效样板总成的物品和流体匹配缓存 {}", owner.getClass().getName(), ex);
        }
        return changed;
    }

    private static void syncPatternCacheOwnerRevision(Object owner) {
        if (owner == null) return;
        try {
            Field revisionField = findField(owner.getClass(), "gtShanhai$recipeCacheRevision");
            revisionField.setLong(owner, getPatternCacheRevision());
        } catch (Exception ignored) {}
    }

    private static void collectPatternControllers(MEPatternBufferPartMachine owner, Set<IMultiController> controllers) {
        if (owner.isInValid() || !(owner.getLevel() instanceof ServerLevel level)
                || !level.hasChunkAt(owner.getPos()) || MetaMachine.getMachine(level, owner.getPos()) != owner) return;
        collectLoadedControllers(owner, level, controllers);
        for (BlockPos pos : owner.getBoundProxyPositions()) {
            if (level.hasChunkAt(pos) && MetaMachine.getMachine(level, pos) instanceof MEPatternBufferProxyPartMachine proxy
                    && owner.getPos().equals(proxy.getBufferPos())) {
                collectLoadedControllers(proxy, level, controllers);
            }
        }
    }

    // getControllers() 和 getProxies() 会尝试解析尚未加载的区块。仅访问当前已成型结构。
    private static void collectLoadedControllers(MultiblockPartMachine part, ServerLevel level,
                                                 Set<IMultiController> controllers) {
        if (!part.isFormed()) return;
        try {
            var positions = (Set<?>) findField(MultiblockPartMachine.class, "controllerPositions").get(part);
            for (Object entry : positions) {
                if (entry instanceof BlockPos pos && level.hasChunkAt(pos)
                        && MetaMachine.getMachine(level, pos) instanceof IMultiController controller) {
                    controllers.add(controller);
                }
            }
        } catch (ReflectiveOperationException | ClassCastException ex) {
            LOG.warn("[ModAPI] 无法读取样板总成的控制器位置 {}", part.getPos(), ex);
        }
    }

    /** 读档时只重建已有处理器的槽位索引。Core 的 upDate 还会追加物品及流体监听。 */
    public static void restoreLoadedPatternControllers(RecipeTypePatternBufferPartMachine owner) {
        Set<IMultiController> controllers = Collections.newSetFromMap(new IdentityHashMap<>());
        collectPatternControllers(owner, controllers);
        for (IMultiController controller : controllers) {
            if (!controller.isFormed() || controller instanceof PrimordialOmegaEngineModuleBase) continue;
            if (controller instanceof IRecipeCapabilityMachine machine) restorePatternHandles(machine);
            wakePatternController(controller);
        }
    }

    private static void refreshPatternController(IMultiController controller) {
        if (!controller.isFormed() || controller instanceof PrimordialOmegaEngineModuleBase) return;
        if (controller instanceof IRecipeCapabilityMachine machine) {
            // 复用 Core 已经订阅的处理器。只失效配方到处理器的索引，再从尚有效的槽位恢复。
            try {
                var handles = (Map<?, ?>) findField(WorkableMultiblockMachine.class, "recipeHandleMap").get(machine);
                handles.clear();
                restorePatternHandles(machine);
            } catch (ReflectiveOperationException | ClassCastException | IllegalArgumentException ex) {
                // 非标准控制器可能自行实现 IRecipeCapabilityMachine。
                LOG.debug("[ModAPI] 使用控制器自身的样板刷新入口 {}", controller.getClass().getName(), ex);
                machine.upDate();
            }
        }
        wakePatternController(controller);
    }

    private static void restorePatternHandles(IRecipeCapabilityMachine machine) {
        List<MEPatternRecipeHandlePart> parts = machine.getMEPatternRecipeHandleParts();
        if (parts == null) return;
        for (MEPatternRecipeHandlePart part : parts) {
            if (part != null) part.restoreMachineCache(machine::tryAddAndActiveRhp);
        }
    }

    private static void wakePatternController(IMultiController controller) {
        if (controller instanceof IRecipeLogicMachine machine && machine.getRecipeLogic() != null) {
            machine.getRecipeLogic().markLastRecipeDirty();
            machine.getRecipeLogic().updateTickSubscription();
        }
    }

    private static boolean clearSlotMatches(Object slot) throws ReflectiveOperationException {
        if (slot == null) return false;
        Object manager = findMethod(slot.getClass(), "getCacheManager").invoke(slot);
        if (!(manager instanceof SlotCacheManagerAccessor cache)) return false;
        // clearAllCaches 还会删除匹配必需的电路号和物品栈。它们由样板变更或虚拟订单收尾负责。
        var items = cache.gtShanhai$getItemBestMatchCache();
        var fluids = cache.gtShanhai$getFluidBestMatchCache();
        if (items.isEmpty() && fluids.isEmpty()) return false;
        items.clear();
        fluids.clear();
        return true;
    }

    private static Object getInternalInventory(Object owner) throws ReflectiveOperationException {
        try {
            return findMethod(owner.getClass(), "getInternalInventory").invoke(owner);
        } catch (ReflectiveOperationException ignored) {
            return findField(owner.getClass(), "internalInventory").get(owner);
        }
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        String cacheKey = type.getName() + '#' + name;
        Field cached = FIELD_LOOKUP_CACHE.get(cacheKey);
        if (cached != null) return cached;
        Class<?> current = type;
        while (current != null) {
            try {
                Field field = current.getDeclaredField(name);
                field.setAccessible(true);
                Field existing = FIELD_LOOKUP_CACHE.putIfAbsent(cacheKey, field);
                return existing != null ? existing : field;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... parameterTypes) throws NoSuchMethodException {
        String cacheKey = type.getName() + '#' + name + Arrays.toString(parameterTypes);
        Method cached = METHOD_LOOKUP_CACHE.get(cacheKey);
        if (cached != null) return cached;
        Class<?> current = type;
        while (current != null) {
            try {
                Method method = current.getDeclaredMethod(name, parameterTypes);
                method.setAccessible(true);
                Method existing = METHOD_LOOKUP_CACHE.putIfAbsent(cacheKey, method);
                return existing != null ? existing : method;
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchMethodException(name);
    }

    /** 持久化删除规则 */
    public static void saveDeleteRules() {
        try {
            var obj = new com.google.gson.JsonObject();
            for (var entry : DELETE_RULES.entrySet()) {
                var arr = new com.google.gson.JsonArray();
                for (DeleteEntry rule : entry.getValue()) {
                    arr.add(rule.recipeRegex);
                }
                obj.add(entry.getKey(), arr);
            }
            try (var w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(DELETE_FILE), java.nio.charset.StandardCharsets.UTF_8)) {
                GSON.toJson(obj, w);
            }
        } catch (Exception e) {
            LOG.warn("保存删除规则失败: {}", e.getMessage());
        }
    }

    /** 加载删除规则 */
    public static void loadDeleteRules() {
        if (!DELETE_FILE.exists()) return;
        LOADING_DELETE.set(true);
        try (var r = new java.io.InputStreamReader(new java.io.FileInputStream(DELETE_FILE), java.nio.charset.StandardCharsets.UTF_8)) {
            var obj = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
            for (var typeEntry : obj.entrySet()) {
                String typeId = typeEntry.getKey();
                var arr = typeEntry.getValue().getAsJsonArray();
                for (var el : arr) {
                    addDeleteRule(typeId, new DeleteEntry(el.getAsString()));
                }
            }
            LOG.info("已加载删除规则: {} 个类型", obj.size());
        } catch (Exception e) {
            LOG.warn("加载删除规则失败: {}", e.getMessage());
        } finally {
            LOADING_DELETE.remove();
        }
    }
    public static void saveReplaceRules() {
        try {
            var obj = new com.google.gson.JsonObject();
            for (var entry : REPLACE_RULES.entrySet()) {
                var arr = new com.google.gson.JsonArray();
                for (ReplaceEntry rule : entry.getValue()) {
                    var r = new com.google.gson.JsonObject();
                    r.addProperty("old", rule.oldItem);
                    r.addProperty("new", rule.newItem);
                    r.addProperty("oldFluid", rule.oldIsFluid);
                    r.addProperty("newFluid", rule.newIsFluid);
                    r.addProperty("recipeId", rule.recipeId);
                    if (rule.count > 0) r.addProperty("count", rule.count);
                    if (rule.circuitNumber >= 0) r.addProperty("circuit", rule.circuitNumber);
                    arr.add(r);
                }
                obj.add(entry.getKey(), arr);
            }
            try (var w = new java.io.FileWriter(REPLACE_FILE)) {
                GSON.toJson(obj, w);
            }
        } catch (Exception e) {
            LOG.warn("保存替换规则失败: {}", e.getMessage());
        }
    }

    /** 加载替换规则 */
    public static void loadReplaceRules() {
        if (!REPLACE_FILE.exists()) return;
        LOADING_REPLACE.set(true);
        try (var r = new java.io.FileReader(REPLACE_FILE)) {
            var obj = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
            for (var typeEntry : obj.entrySet()) {
                String typeId = typeEntry.getKey();
                var arr = typeEntry.getValue().getAsJsonArray();
                for (var el : arr) {
                    var ruleObj = el.getAsJsonObject();
                    String old = ruleObj.get("old").getAsString();
                    String newItem = ruleObj.get("new").getAsString();
                    boolean oldF = ruleObj.get("oldFluid").getAsBoolean();
                    boolean newF = ruleObj.get("newFluid").getAsBoolean();
                    String rid = ruleObj.has("recipeId") ? ruleObj.get("recipeId").getAsString() : "";
                    int cnt = ruleObj.has("count") ? ruleObj.get("count").getAsInt() : 0;
                    int circ = ruleObj.has("circuit") ? ruleObj.get("circuit").getAsInt() : -1;
                    if (circ >= 0) {
                        addReplaceRule(typeId, new ReplaceEntry(old, circ, rid));
                    } else {
                        addReplaceRule(typeId, new ReplaceEntry(old, newItem, oldF, newF, rid, cnt, -1));
                    }
                }
            }
            LOG.info("已加载替换规则: {} 个类型", obj.size());
        } catch (Exception e) {
            LOG.warn("加载替换规则失败: {}", e.getMessage());
        } finally {
            LOADING_REPLACE.remove();
        }
    }

    // ====== 预设系统 ======

    private static final java.io.File PRESET_DIR =
            com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.ensureDir(
                    com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.recipePresetsDir()).toFile();
    private static final java.io.File ACTIVE_PRESETS_FILE =
            com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.ensureParent(
                    com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths.activePresets()).toFile();
    private static final List<String> MIGRATION_PRESETS = Arrays.asList("太空采矿预设", "太空钻井预设");
    private static final ThreadLocal<Boolean> LOADING_PRESET_BATCH = ThreadLocal.withInitial(() -> false);

    /**
     * 啟動時恢復上次由命令載入的預設。舊版本沒有活動清單時，先遷移本任務的
     * 太空採礦與太空鑽井預設，避免每次重啟都要手動重新載入。
     */
    public static void loadActivePresets() {
        List<String> names = new ArrayList<>();
        boolean hasActiveFile = ACTIVE_PRESETS_FILE.exists();
        if (hasActiveFile) {
            try (var r = new java.io.FileReader(ACTIVE_PRESETS_FILE)) {
                var json = com.google.gson.JsonParser.parseReader(r);
                if (json.isJsonArray()) {
                    for (var el : json.getAsJsonArray()) {
                        if (el.isJsonPrimitive() && !el.getAsString().trim().isEmpty()) {
                            names.add(el.getAsString().trim());
                        }
                    }
                }
            } catch (Exception e) {
                LOG.warn("[Preset] 活动预设清单读取失败: {}", e.getMessage());
            }
        } else {
            names.addAll(MIGRATION_PRESETS);
        }
        if (names.isEmpty()) return;

        List<String> loadedNames = new ArrayList<>();
        LOADING_PRESET_BATCH.set(true);
        try {
            for (String name : names) {
                if (loadPreset(name, false, "")) loadedNames.add(name);
            }
        } finally {
            LOADING_PRESET_BATCH.set(false);
        }
        if (loadedNames.isEmpty()) return;
        saveStripRules();
        saveReplaceRules();
        saveDeleteRules();
        if (!hasActiveFile || loadedNames.size() != names.size()) saveActivePresets(loadedNames);
        LOG.info("[Preset] 启动恢复活动预设: {}", String.join(", ", loadedNames));
    }

    private static void rememberActivePreset(String presetName) {
        List<String> names = new ArrayList<>();
        if (ACTIVE_PRESETS_FILE.exists()) {
            try (var r = new java.io.FileReader(ACTIVE_PRESETS_FILE)) {
                var json = com.google.gson.JsonParser.parseReader(r);
                if (json.isJsonArray()) {
                    for (var el : json.getAsJsonArray()) {
                        if (el.isJsonPrimitive()) names.add(el.getAsString());
                    }
                }
            } catch (Exception e) {
                LOG.warn("[Preset] 活动预设清单读取失败: {}", e.getMessage());
            }
        }
        if (!names.contains(presetName)) names.add(presetName);
        saveActivePresets(names);
    }

    private static void saveActivePresets(List<String> names) {
        try {
            var arr = new com.google.gson.JsonArray();
            for (String name : names) arr.add(name);
            try (var w = new java.io.FileWriter(ACTIVE_PRESETS_FILE)) {
                GSON.toJson(arr, w);
            }
        } catch (Exception e) {
            LOG.warn("[Preset] 活动预设清单保存失败: {}", e.getMessage());
        }
    }

    /** 列出所有预设文件 */
    public static String[] listPresets() {
        if (!PRESET_DIR.exists()) return new String[0];
        var files = PRESET_DIR.list((d, n) -> n.endsWith(".json"));
        if (files == null) return new String[0];
        String[] names = new String[files.length];
        for (int i = 0; i < files.length; i++) {
            names[i] = files[i].replace(".json", "");
        }
        return names;
    }

    /** 删除预设文件 */
    public static boolean deletePreset(String presetName) {
        var file = new java.io.File(PRESET_DIR, presetName + ".json");
        if (!file.exists()) return false;
        boolean ok = file.delete();
        if (ok) LOG.info("[Preset] 已删除预设: {}", presetName);
        else LOG.warn("[Preset] 删除预设失败: {}", presetName);
        return ok;
    }

    /** 将当前规则导出为预设文件。指定 recipeType 仅导出该类型。ruleType: "strip"/"replace"/""=全部。
     *  @param force 为 false 时，文件已存在则拒绝覆盖 */
    public static boolean savePreset(String presetName, String recipeType, String ruleType, boolean force) {
        if (!PRESET_DIR.exists()) PRESET_DIR.mkdirs();
        var file = new java.io.File(PRESET_DIR, presetName + ".json");
        if (!force && file.exists()) {
            LOG.warn("[Preset] 预设已存在，使用 -f 覆盖: {}", presetName);
            return false;
        }
        var root = new com.google.gson.JsonObject();
        boolean saveStrip = ruleType.isEmpty() || "strip".equals(ruleType);
        boolean saveReplace = ruleType.isEmpty() || "replace".equals(ruleType);
        boolean saveDelete = ruleType.isEmpty() || "delete".equals(ruleType);
        boolean filterType = !recipeType.isEmpty();

        if (saveStrip && !STRIP_RULES.isEmpty()) {
            var stripObj = new com.google.gson.JsonObject();
            for (var entry : STRIP_RULES.entrySet()) {
                if (filterType && !entry.getKey().equals(recipeType)) continue;
                var arr = new com.google.gson.JsonArray();
                for (StripEntry rule : entry.getValue()) {
                    var r = new com.google.gson.JsonObject();
                    r.addProperty("item", rule.targetItem);
                    r.addProperty("input", rule.isInput);
                    r.addProperty("fluid", rule.isFluid);
                    r.addProperty("recipeId", rule.recipeId);
                    arr.add(r);
                }
                stripObj.add(entry.getKey(), arr);
            }
            if (stripObj.size() > 0) root.add("strip", stripObj);
        }

        if (saveReplace && !REPLACE_RULES.isEmpty()) {
            var replaceObj = new com.google.gson.JsonObject();
            for (var entry : REPLACE_RULES.entrySet()) {
                if (filterType && !entry.getKey().equals(recipeType)) continue;
                var arr = new com.google.gson.JsonArray();
                for (ReplaceEntry rule : entry.getValue()) {
                    var r = new com.google.gson.JsonObject();
                    r.addProperty("old", rule.oldItem);
                    r.addProperty("new", rule.newItem);
                    r.addProperty("oldFluid", rule.oldIsFluid);
                    r.addProperty("newFluid", rule.newIsFluid);
                    r.addProperty("recipeId", rule.recipeId);
                    if (rule.count > 0) r.addProperty("count", rule.count);
                    if (rule.circuitNumber >= 0) r.addProperty("circuit", rule.circuitNumber);
                    arr.add(r);
                }
                replaceObj.add(entry.getKey(), arr);
            }
            if (replaceObj.size() > 0) root.add("replace", replaceObj);
        }

        if (saveDelete && !DELETE_RULES.isEmpty()) {
            var deleteObj = new com.google.gson.JsonObject();
            for (var entry : DELETE_RULES.entrySet()) {
                if (filterType && !entry.getKey().equals(recipeType)) continue;
                var arr = new com.google.gson.JsonArray();
                for (DeleteEntry rule : entry.getValue()) {
                    arr.add(rule.recipeRegex);
                }
                deleteObj.add(entry.getKey(), arr);
            }
            if (deleteObj.size() > 0) root.add("delete", deleteObj);
        }

        if (root.size() == 0) {
            LOG.warn("[Preset] 无匹配规则可导出: type={} ruleType={}", recipeType, ruleType);
            return false;
        }

        try (var w = new java.io.FileWriter(file)) {
            GSON.toJson(root, w);
            LOG.info("[Preset] 已保存预设: {} (type={}, ruleType={})", presetName, recipeType, ruleType);
            return true;
        } catch (Exception e) {
            LOG.warn("[Preset] 保存预设失败: {}", e.getMessage());
            return false;
        }
    }

    /** 将全部规则导出为预设（不覆盖已存在文件） */
    public static boolean savePreset(String presetName) {
        return savePreset(presetName, "", "", false);
    }

    /** 将全部规则导出为预设 */
    public static boolean savePreset(String presetName, String recipeType, String ruleType) {
        return savePreset(presetName, recipeType, ruleType, false);
    }

    /** 加载预设。若 replace=true 则先清除现有规则再加载，否则追加。支持指定类型过滤。 */
    public static boolean loadPreset(String presetName, boolean replace, String recipeType) {
        var file = new java.io.File(PRESET_DIR, presetName + ".json");
        if (!file.exists()) {
            LOG.warn("[Preset] 预设文件不存在: {}", file.getPath());
            return false;
        }

        if (replace) {
            if (recipeType.isEmpty()) {
                STRIP_RULES.clear();
                REPLACE_RULES.clear();
            } else {
                STRIP_RULES.remove(recipeType);
                REPLACE_RULES.remove(recipeType);
            }
        }

        boolean filterType = !recipeType.isEmpty();
        try (var r = new java.io.FileReader(file)) {
            var root = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();

            if (root.has("strip")) {
                var stripObj = root.getAsJsonObject("strip");
                for (var typeEntry : stripObj.entrySet()) {
                    String typeId = typeEntry.getKey();
                    if (filterType && !typeId.equals(recipeType)) continue;
                    var arr = typeEntry.getValue().getAsJsonArray();
                    for (var el : arr) {
                        var ruleObj = el.getAsJsonObject();
                        String item = ruleObj.get("item").getAsString();
                        boolean input = ruleObj.get("input").getAsBoolean();
                        boolean fluid = ruleObj.get("fluid").getAsBoolean();
                        String rid = ruleObj.has("recipeId") ? ruleObj.get("recipeId").getAsString() : "";
                        addStripRule(typeId, new StripEntry(item, input, fluid, rid));
                    }
                }
            }

            if (root.has("replace")) {
                var replaceObj = root.getAsJsonObject("replace");
                for (var typeEntry : replaceObj.entrySet()) {
                    String typeId = typeEntry.getKey();
                    if (filterType && !typeId.equals(recipeType)) continue;
                    var arr = typeEntry.getValue().getAsJsonArray();
                    for (var el : arr) {
                        var ruleObj = el.getAsJsonObject();
                        String old = ruleObj.get("old").getAsString();
                        String newItem = ruleObj.get("new").getAsString();
                        boolean oldF = ruleObj.has("oldFluid") && ruleObj.get("oldFluid").getAsBoolean();
                        boolean newF = ruleObj.has("newFluid") && ruleObj.get("newFluid").getAsBoolean();
                        String rid = ruleObj.has("recipeId") ? ruleObj.get("recipeId").getAsString() : "";
                        if (ruleObj.has("circuit") && ruleObj.get("circuit").getAsInt() >= 0) {
                            addReplaceRule(typeId, new ReplaceEntry(old, ruleObj.get("circuit").getAsInt(), rid));
                        } else {
                            int cnt = ruleObj.has("count") ? ruleObj.get("count").getAsInt() : 0;
                            addReplaceRule(typeId, new ReplaceEntry(old, newItem, oldF, newF, rid, cnt, -1));
                        }
                    }
                }
            }

            if (root.has("delete")) {
                var deleteObj = root.getAsJsonObject("delete");
                for (var typeEntry : deleteObj.entrySet()) {
                    String typeId = typeEntry.getKey();
                    if (filterType && !typeId.equals(recipeType)) continue;
                    var arr = typeEntry.getValue().getAsJsonArray();
                    for (var el : arr) {
                        addDeleteRule(typeId, new DeleteEntry(el.getAsString()));
                    }
                }
            }

            if (!LOADING_PRESET_BATCH.get()) {
                rememberActivePreset(presetName);
                // rebuildAll 内部已包含同步包，这里不再叠加一次全量同步
                updateAllLookupRecipes();
            }
            LOG.info("[Preset] 已加载预设: {} (replace={}, type={})", presetName, replace, recipeType);
            return true;
        } catch (Exception e) {
            LOG.warn("[Preset] 加载预设失败 [{}]: {}", presetName, e.getMessage());
            return false;
        }
    }

    /** 追加式加载预设 */
    public static boolean loadPreset(String presetName) {
        return loadPreset(presetName, false, "");
    }

    // ====== 从 JS 侧同步配方修改到 GTCEu 注册表 ======

    /**
     * 从 GTCEu 注册表中移除指定配方并同步到客户端。
     * 配合 KubeJS 侧重新注册使用，确保 JS 侧的配方修改即时生效（样板总成等机器下次查找时看到新值）。
     *
     * @param recipeTypeId 配方类型 ID，如 "gtceu:assembler"
     * @param recipeId     配方 ID（完整命名空间形式），如 "dishanhai:my_recipe"
     * @return 是否成功找到并移除
     */
    public static boolean removeAndSync(String recipeTypeId, String recipeId) {
        if (recipeTypeId == null || recipeTypeId.isEmpty() || recipeId == null || recipeId.isEmpty()) {
            return false;
        }
        boolean exists = false;
        for (GTRecipe recipe : snapshotRecipes(recipeTypeId)) {
            if (recipe.getId() != null && recipe.getId().toString().equals(recipeId)) {
                exists = true;
                break;
            }
        }
        if (!exists) {
            LOG.warn("[ModAPI] removeAndSync: 未找到配方 {} (类型 {})", recipeId, recipeTypeId);
            return false;
        }
        // 移除通过持久化删除规则表达，由统一重建写回 lookup 与原版表
        addDeleteRule(recipeTypeId, new DeleteEntry(Pattern.quote(recipeId)));
        LOG.info("[ModAPI] removeAndSync: 已登记删除并重建配方 {} (类型 {})", recipeId, recipeTypeId);
        return true;
    }

    public static void clearAll() {
        Set<String> affectedTypes = new LinkedHashSet<>();
        affectedTypes.addAll(STRIP_RULES.keySet());
        affectedTypes.addAll(REPLACE_RULES.keySet());
        affectedTypes.addAll(DELETE_RULES.keySet());
        JS_MODIFIERS.clear();
        STRIP_RULES.clear();
        REPLACE_RULES.clear();
        DELETE_RULES.clear();
        saveStripRules();
        saveReplaceRules();
        saveDeleteRules();
        for (String typeId : affectedTypes) {
            rebuildLookup(typeId);
        }
        LOG.info("已清除所有配方修饰器、剥离规则、替换规则和删除规则");
    }

    private DShanhaiRecipeModifierAPI() {}
}
