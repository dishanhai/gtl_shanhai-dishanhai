package com.dishanhai.gt_shanhai.common.item;

import com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI;
import com.dishanhai.gt_shanhai.api.machine.SelectableRecipeTypeSetMachine;
import com.dishanhai.gt_shanhai.common.machine.part.ProgrammableHatchPartMachine;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.common.item.IntCircuitBehaviour;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.MEStorage;
import appeng.crafting.pattern.AEProcessingPattern;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeCapabilityMachine;
import org.gtlcore.gtlcore.api.machine.trait.MEPart.IMEPatternPartMachine;
import org.gtlcore.gtlcore.api.machine.trait.MEPatternRecipeHandlePart;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachine;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachineBase;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferProxyPartMachine;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToLongFunction;

public final class RecipeTypePatternSearchHelper {

    private static final Logger LOGGER = LogManager.getLogger(RecipeTypePatternSearchHelper.class);

    private RecipeTypePatternSearchHelper() {
    }

    // ===== 反射缓存 =====
    // 每个 Class 只走一次类层级搜索，后续 O(1) 命中。
    // Optional.empty() 表示"确认不存在该方法/字段"，避免重复扫描。
    private static final ConcurrentHashMap<Class<?>, ConcurrentHashMap<String, Optional<Method>>> METHOD_CACHE =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, ConcurrentHashMap<String, Optional<Field>>> FIELD_CACHE =
            new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Set<String>> REFLECTION_FAILURES_LOGGED =
            new ConcurrentHashMap<>();
    // findHandlerMachine 需要尝试 4 个混淆名，缓存每个 Class 哪个名字有效
    private static final ConcurrentHashMap<Class<?>, String> HANDLER_MACHINE_METHOD_CACHE =
            new ConcurrentHashMap<>();
    private static final String[] HANDLER_MACHINE_CANDIDATES =
            {"getMachine", "mo293getMachine", "mo292getMachine", "mo291getMachine"};

    // ===== 虚拟供料"这一单还剩多少预算"状态 =====
    // 样板 = 下一次单：每个槽位持有一个剩余预算（初始为配置 patternVirtualSupplyBatchParallel），
    // 每次 top-up 按本轮实际补进去的量扣减预算，预算耗尽才算这一单彻底完成，之后不再自动补，
    // 直到样板被取出（clearOrderFulfilled）才重置为满预算、开始下一单。
    // -1 表示尚未初始化（等价于满预算，首次访问时会写入具体值）。
    // 弱引用外层 key（buffer 实例）：方块卸载/破坏后随 GC 自然回收，不需要手动清理。
    private static final Map<MEPatternBufferPartMachineBase, long[]> ORDER_REMAINING_BUDGET_SLOTS =
            Collections.synchronizedMap(new WeakHashMap<>());

    // ===== 样板推断缓存 =====
    // key: buffer 实例（弱引用，随方块卸载自然回收）；value: slot -> (样板 ItemStack 身份哈希, 推断出的 GTRecipe)。
    // 槽位内容不变时 ItemStackHandler#getStackInSlot 返回同一引用，内容变化才会替换引用，
    // 用身份哈希判断即可安全复用，避免每次刷新都重新走 AE2 样板 NBT 解码 + 配方全量匹配
    // （同类问题见 PrimordialModuleRecipeLogic.peekRecipeCached，此处是它未覆盖到的另一条调用路径）。
    private static final Map<MEPatternBufferPartMachineBase, it.unimi.dsi.fastutil.ints.Int2ObjectMap<PatternPeekCacheEntry>>
            PATTERN_PEEK_CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    private static final class PatternPeekCacheEntry {
        final int stackIdentityHash;
        final GTRecipe recipe;
        PatternPeekCacheEntry(int stackIdentityHash, GTRecipe recipe) {
            this.stackIdentityHash = stackIdentityHash;
            this.recipe = recipe;
        }
    }

    private static GTRecipe peekRecipeCached(MEPatternBufferPartMachineBase buffer, int slot, ItemStack stack, Level level) {
        if (PatternRecipeTypeHelper.isRecipeLookupPending(stack)) return null;
        int stackHash = System.identityHashCode(stack);
        synchronized (PATTERN_PEEK_CACHE) {
            it.unimi.dsi.fastutil.ints.Int2ObjectMap<PatternPeekCacheEntry> slotCache = PATTERN_PEEK_CACHE.get(buffer);
            if (slotCache != null) {
                PatternPeekCacheEntry entry = slotCache.get(slot);
                if (entry != null && entry.stackIdentityHash == stackHash) {
                    return entry.recipe;
                }
            }
        }
        GTRecipe recipe = PatternRecipeTypeHelper.peekRecipe(stack, level);
        synchronized (PATTERN_PEEK_CACHE) {
            PATTERN_PEEK_CACHE.computeIfAbsent(buffer, b -> new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>())
                    .put(slot, new PatternPeekCacheEntry(stackHash, recipe));
        }
        return recipe;
    }

    // ===== 星律样板推断缓存（active/首配兜底共用）=====
    // key: buffer 实例（弱引用）；value: slot -> (样板身份哈希, 缓存时的配方规则版本号, 推断出的 GTRecipe)。
    // 与 peekRecipeCached 的区别：星律路径会写回 NBT（gtShanhai$getPatternRecipe 内部 ensureRecipe 写 TAG_RECIPE_TYPE），
    // 且必须感知 DShanhaiRecipeModifierAPI 的配方修改规则（剥离/替换/删除）运行期变化——规则一变，旧缓存的匹配结果
    // 可能不再是"当前"匹配到的配方，仅按样板身份哈希判断不够，还要比对 getPatternCacheRevision()。
    private static final Map<MEPatternBufferPartMachineBase, it.unimi.dsi.fastutil.ints.Int2ObjectMap<MarkedRecipeCacheEntry>>
            MARKED_RECIPE_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<IRecipeLogicMachine, ActiveMarkedRecipeCacheEntry> ACTIVE_MARKED_RECIPE_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<IRecipeLogicMachine, ActiveMarkedRecipeCacheEntry> ACTIVE_LOOKUP_MARKED_RECIPE_CACHE =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static long patternStateRevision;

    private static final class MarkedRecipeCacheEntry {
        final int stackIdentityHash;
        final long revision;
        final long inferenceInventoryFingerprint;
        final GTRecipe recipe;
        MarkedRecipeCacheEntry(int stackIdentityHash, long revision,
                long inferenceInventoryFingerprint, GTRecipe recipe) {
            this.stackIdentityHash = stackIdentityHash;
            this.revision = revision;
            this.inferenceInventoryFingerprint = inferenceInventoryFingerprint;
            this.recipe = recipe;
        }
    }

    private static final class ActiveMarkedRecipeCacheEntry {
        long tick;
        final long patternRevision;
        final long recipeRevision;
        final Set<GTRecipe> recipes;

        ActiveMarkedRecipeCacheEntry(long tick, long patternRevision, long recipeRevision, Set<GTRecipe> recipes) {
            this.tick = tick;
            this.patternRevision = patternRevision;
            this.recipeRevision = recipeRevision;
            this.recipes = recipes;
        }
    }

    /**
     * 星律 active 槽位路径（{@link #collectMarkedPatternRecipesFromMachine}）与首配兜底路径
     * （{@link #collectFirstSparkPatternRecipes}）共用的缓存入口——昂贵的样板反推调用
     * （AE2 样板 NBT 解码 + 配方全量匹配）只在缓存未命中时才触发一次。
     */
    private static GTRecipe getMarkedRecipeCached(MEPatternBufferPartMachineBase buffer,
            RecipeTypePatternSlotAccess access, int slot, GenericStack[] inferenceInputs,
            long sharedInferenceFingerprint) {
        if (PatternRecipeTypeHelper.isRecipeLookupPending(access.gtShanhai$getPatternStack(slot))) return null;
        long inferenceInventoryFingerprint =
                access.gtShanhai$getPatternInferenceFingerprint(slot, sharedInferenceFingerprint);
        int stackHash = System.identityHashCode(access.gtShanhai$getPatternStack(slot));
        long revision = DShanhaiRecipeModifierAPI.getPatternCacheRevision();
        synchronized (MARKED_RECIPE_CACHE) {
            it.unimi.dsi.fastutil.ints.Int2ObjectMap<MarkedRecipeCacheEntry> slotCache = MARKED_RECIPE_CACHE.get(buffer);
            if (slotCache != null) {
                MarkedRecipeCacheEntry entry = slotCache.get(slot);
                if (entry != null && entry.stackIdentityHash == stackHash && entry.revision == revision
                        && entry.inferenceInventoryFingerprint == inferenceInventoryFingerprint) {
                    return entry.recipe;
                }
            }
        }
        GTRecipe recipe = access.gtShanhai$getPatternRecipe(slot, inferenceInputs);
        if (recipe != null) {
            ResourceLocation dimensionId = buffer.getLevel() == null
                    ? null : buffer.getLevel().dimension().location();
            recipe = PatternSlotScopedRecipe.scope(recipe, dimensionId, buffer.getPos(), slot);
            var patternStack = access.gtShanhai$getPatternStack(slot);
            recipe = PatternSlotScopedRecipe.withPatternIdentity(recipe,
                    PatternRecipeTypeHelper.readRecipeId(patternStack),
                    PatternRecipeTypeHelper.readRecipeTypeId(patternStack));
        }
        synchronized (MARKED_RECIPE_CACHE) {
            MARKED_RECIPE_CACHE.computeIfAbsent(buffer, b -> new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>())
                    .put(slot, new MarkedRecipeCacheEntry(
                            stackHash, revision, inferenceInventoryFingerprint, recipe));
        }
        return recipe;
    }

    private static long fingerprintInferenceInputs(GenericStack[] inputs) {
        long hash = 1L;
        if (inputs == null) return hash;
        for (GenericStack input : inputs) {
            if (input == null || input.what() == null || input.amount() <= 0L) continue;
            hash = 31L * hash + input.what().hashCode();
            hash = 31L * hash + Long.hashCode(input.amount());
        }
        return hash;
    }

    /** 清理星律动态槽重建时的首配缓存和虚拟供料预算。 */
    public static void clearPatternState(MEPatternBufferPartMachineBase buffer) {
        if (buffer == null) return;
        synchronized (ORDER_REMAINING_BUDGET_SLOTS) {
            ORDER_REMAINING_BUDGET_SLOTS.remove(buffer);
        }
        synchronized (PATTERN_PEEK_CACHE) {
            PATTERN_PEEK_CACHE.remove(buffer);
        }
        synchronized (MARKED_RECIPE_CACHE) {
            MARKED_RECIPE_CACHE.remove(buffer);
        }
        invalidateActiveMarkedRecipeCache();
    }

    /** 样板槽内容变化时同步失效该槽，避免同 tick 清空并写回时旧订单预算继续沿用。 */
    public static void clearPatternSlotState(MEPatternBufferPartMachineBase buffer, int slot) {
        if (buffer == null || slot < 0) return;
        synchronized (ORDER_REMAINING_BUDGET_SLOTS) {
            long[] budgets = ORDER_REMAINING_BUDGET_SLOTS.get(buffer);
            if (budgets != null && slot < budgets.length) {
                budgets[slot] = -1L;
            }
        }
        synchronized (PATTERN_PEEK_CACHE) {
            it.unimi.dsi.fastutil.ints.Int2ObjectMap<PatternPeekCacheEntry> slotCache =
                    PATTERN_PEEK_CACHE.get(buffer);
            if (slotCache != null) slotCache.remove(slot);
        }
        synchronized (MARKED_RECIPE_CACHE) {
            it.unimi.dsi.fastutil.ints.Int2ObjectMap<MarkedRecipeCacheEntry> slotCache =
                    MARKED_RECIPE_CACHE.get(buffer);
            if (slotCache != null) slotCache.remove(slot);
        }
        invalidateActiveMarkedRecipeCache();
    }

    public static void invalidateActiveMarkedRecipeCache() {
        patternStateRevision++;
        synchronized (ACTIVE_MARKED_RECIPE_CACHE) {
            ACTIVE_MARKED_RECIPE_CACHE.clear();
        }
        synchronized (ACTIVE_LOOKUP_MARKED_RECIPE_CACHE) {
            ACTIVE_LOOKUP_MARKED_RECIPE_CACHE.clear();
        }
    }

    public static void invalidateActiveMarkedRecipeCache(IRecipeLogicMachine machine) {
        invalidateActiveMarkedRecipeCache(ACTIVE_MARKED_RECIPE_CACHE, machine);
        invalidateActiveMarkedRecipeCache(ACTIVE_LOOKUP_MARKED_RECIPE_CACHE, machine);
    }

    private static void invalidateActiveMarkedRecipeCache(Map<IRecipeLogicMachine, ActiveMarkedRecipeCacheEntry> cache,
                                                          IRecipeLogicMachine machine) {
        synchronized (cache) {
            ActiveMarkedRecipeCacheEntry entry = cache.get(machine);
            if (entry != null) entry.tick = Long.MIN_VALUE;
        }
    }

    public static Iterator<GTRecipe> searchRecipe(IRecipeLogicMachine machine) {
        if (machine == null) return Collections.emptyIterator();

        GTRecipeType forcedType = ProgrammableHatchPartMachine.getSelectedRecipeTypeFor(machine);
        GTRecipeType baseType = forcedType != null ? forcedType : machine.getRecipeType();
        Iterator<GTRecipe> baseIterator = searchType(baseType, machine);
        ProgrammableHatchPartMachine.logRecipeTypeRedirect(machine, forcedType, machine.getRecipeType());
        if (forcedType != null) {
            return baseIterator;
        }

        Set<GTRecipe> virtualRecipes = collectMarkedPatternRecipes(machine);
        if (virtualRecipes.isEmpty()) {
            return baseIterator;
        }
        return new AppendingRecipeIterator(baseIterator, virtualRecipes.iterator());
    }

    public static Set<GTRecipe> collectMarkedPatternRecipes(IRecipeLogicMachine machine) {
        return collectMarkedPatternRecipes(machine, true);
    }

    /** 仅收集 AE 已真实激活的样板槽，不扫描未下单槽位，也不主动从网络预填原料。 */
    public static Set<GTRecipe> collectActiveMarkedPatternRecipes(IRecipeLogicMachine machine) {
        return collectActiveMarkedPatternRecipes(machine, true);
    }

    /** 原生查找入口：修复电路的虚拟在场状态，但绝不从 ME 网络提取消耗性原料。 */
    public static Set<GTRecipe> collectActiveMarkedPatternRecipesForLookup(IRecipeLogicMachine machine) {
        return collectActiveMarkedPatternRecipes(machine, false);
    }

    private static Set<GTRecipe> collectActiveMarkedPatternRecipes(IRecipeLogicMachine machine,
            boolean allowConsumableTopUp) {
        if (!(machine instanceof MetaMachine metaMachine)) {
            return collectMarkedPatternRecipes(machine, false, allowConsumableTopUp);
        }
        // 查找与原有主动执行路径分开缓存，避免同 tick 的调用顺序改变修复/补料行为。
        Map<IRecipeLogicMachine, ActiveMarkedRecipeCacheEntry> cache = allowConsumableTopUp
                ? ACTIVE_MARKED_RECIPE_CACHE : ACTIVE_LOOKUP_MARKED_RECIPE_CACHE;
        long tick = metaMachine.getOffsetTimer();
        long recipeRevision = DShanhaiRecipeModifierAPI.getPatternCacheRevision();
        long currentPatternRevision = patternStateRevision;
        synchronized (cache) {
            ActiveMarkedRecipeCacheEntry cached = cache.get(machine);
            if (cached != null
                    && cached.tick == tick
                    && cached.patternRevision == currentPatternRevision
                    && cached.recipeRevision == recipeRevision) {
                return cached.recipes;
            }
        }
        Set<GTRecipe> recipes = collectMarkedPatternRecipes(machine, false, allowConsumableTopUp);
        synchronized (cache) {
            // 实例稳定化：重建结果与上一轮内容相同时复用旧实例——下游 merged 缓存按实例身份
            // 判断"输入没变"，实例稳定才能让它跨 tick 命中，消除每 tick 的合并复制。
            ActiveMarkedRecipeCacheEntry prev = cache.get(machine);
            if (prev != null && recipes.equals(prev.recipes)) {
                recipes = prev.recipes;
            }
            cache.put(machine, new ActiveMarkedRecipeCacheEntry(
                    tick, currentPatternRevision, recipeRevision, recipes));
        }
        return recipes;
    }

    private static Set<GTRecipe> collectMarkedPatternRecipes(IRecipeLogicMachine machine, boolean includeFirstSpark) {
        return collectMarkedPatternRecipes(machine, includeFirstSpark, true);
    }

    private static Set<GTRecipe> collectMarkedPatternRecipes(IRecipeLogicMachine machine, boolean includeFirstSpark,
            boolean allowConsumableTopUp) {
        LinkedHashSet<GTRecipe> result = new LinkedHashSet<>();
        if (!(machine instanceof IRecipeCapabilityMachine capabilityMachine)) return result;

        List<MEPatternRecipeHandlePart> parts = capabilityMachine.getMEPatternRecipeHandleParts();
        boolean scannedRecipeHandlers = false;
        if (parts != null && !parts.isEmpty()) {
            for (MEPatternRecipeHandlePart part : parts) {
                if (part == null) continue;
                Object[] handlers = part.getMERecipeHandlers();
                if (handlers == null) continue;
                for (Object handler : handlers) {
                    scannedRecipeHandlers = true;
                    collectMarkedPatternRecipesFromHandler(machine, capabilityMachine, handler, result,
                            includeFirstSpark, allowConsumableTopUp);
                }
            }
        }
        if (!includeFirstSpark && scannedRecipeHandlers) {
            return applyRecipeTypeSwitch(machine, result);
        }
        collectMarkedPatternRecipesFromParts(machine, capabilityMachine, result, includeFirstSpark, allowConsumableTopUp);
        return applyRecipeTypeSwitch(machine, result);
    }

    /**
     * 原生 GTCEu/GTLCore 机器(不实现 IRecipeCapabilityMachine)的虚拟候选收集。
     * 只走 IMultiController#getParts() 从结构仓室扫星律样板总成,不依赖 handler 激活路径。
     * capabilityMachine 传 null:activatePatternRecipe 的 guard 会安全跳过供料注册,
     * 原生机器的供料由 mixin 侧手动 handleRecipeInput 完成,不需要 tryAddAndActiveMERhp。
     */
    public static Set<GTRecipe> collectNativeVirtualRecipes(IRecipeLogicMachine machine) {
        LinkedHashSet<GTRecipe> result = new LinkedHashSet<>();
        if (!(machine instanceof IMultiController controller)) return result;
        for (IMultiPart part : controller.getParts()) {
            if (part == null) continue;
            Object patternMachine = resolvePatternBuffer(part);
            if (patternMachine == null) continue;
            collectMarkedPatternRecipesFromMachine(machine, null, part, patternMachine,
                    readActiveSlots(patternMachine, patternMachine), result, true, true);
        }
        appendInactiveHostCachedRecipes(machine, result);
        return applyRecipeTypeSwitch(machine, result);
    }

    /**
     * GTLCore 的配方查找只搜 {@code getRecipeType()}（当前选中的那一个），
     * 并把样板缓存滤成 {@code recipe.recipeType == 查找类型}。
     * 大型切割机停在切割机时，车床样板因此进不了候选。
     * 这里把宿主拥有、但当前没选中的已缓存样板配方补进虚拟执行链。
     */
    private static void appendInactiveHostCachedRecipes(IRecipeLogicMachine machine, Set<GTRecipe> result) {
        if (!(machine instanceof IRecipeCapabilityMachine capabilityMachine)) return;
        if (machine instanceof SelectableRecipeTypeSetMachine) return;
        GTRecipeType active = machine.getRecipeType();
        List<MEPatternRecipeHandlePart> parts = capabilityMachine.getMEPatternRecipeHandleParts();
        if (parts == null || parts.isEmpty()) return;
        for (int i = 0; i < parts.size(); i++) {
            MEPatternRecipeHandlePart part = parts.get(i);
            if (part == null) continue;
            Set<GTRecipe> cached = part.getCachedGTRecipe();
            if (cached == null || cached.isEmpty()) continue;
            for (GTRecipe recipe : cached) {
                if (recipe == null || recipe.recipeType == null) continue;
                if (recipeTypeEquals(recipe.recipeType, active)) continue;
                result.add(recipe);
            }
        }
    }

    public static Set<GTRecipe> collectMarkedPatternRecipesFromBuffer(IRecipeLogicMachine machine, Object buffer) {
        LinkedHashSet<GTRecipe> result = new LinkedHashSet<>();
        IRecipeCapabilityMachine capabilityMachine = machine instanceof IRecipeCapabilityMachine
                ? (IRecipeCapabilityMachine) machine
                : null;
        collectMarkedPatternRecipesFromMachine(machine, capabilityMachine, buffer, buffer,
                readActiveSlots(buffer, buffer), result, true, true);
        return applyRecipeTypeSwitch(machine, result);
    }

    public static Set<GTRecipeType> collectDeclaredRecipeTypes(IRecipeLogicMachine machine) {
        LinkedHashSet<GTRecipeType> result = new LinkedHashSet<>();
        if (!(machine instanceof IRecipeCapabilityMachine capabilityMachine)) return result;

        List<MEPatternRecipeHandlePart> parts = capabilityMachine.getMEPatternRecipeHandleParts();
        if (parts == null || parts.isEmpty()) return result;

        for (MEPatternRecipeHandlePart part : parts) {
            if (part == null) continue;
            Object[] handlers = part.getMERecipeHandlers();
            if (handlers == null) continue;
            for (Object handler : handlers) {
                collectDeclaredRecipeTypesFromHandler(handler, result);
            }
        }
        return result;
    }

    private static void collectMarkedPatternRecipesFromHandler(IRecipeLogicMachine machine,
            IRecipeCapabilityMachine capabilityMachine, Object handler, Set<GTRecipe> result,
            boolean includeFirstSpark, boolean allowConsumableTopUp) {
        Object ownerMachine = findHandlerMachine(handler);
        Object patternMachine = resolvePatternBuffer(ownerMachine);
        collectMarkedPatternRecipesFromMachine(machine, capabilityMachine, ownerMachine,
                patternMachine, readActiveSlots(handler, patternMachine), result, includeFirstSpark, allowConsumableTopUp);
    }

    private static void collectMarkedPatternRecipesFromParts(IRecipeLogicMachine machine,
            IRecipeCapabilityMachine capabilityMachine, Set<GTRecipe> result, boolean includeFirstSpark,
            boolean allowConsumableTopUp) {
        if (!(machine instanceof IMultiController controller)) return;
        for (IMultiPart part : controller.getParts()) {
            if (part == null) continue;
            Object patternMachine = resolvePatternBuffer(part);
            Object slotSource = patternMachine == null ? part : patternMachine;
            collectMarkedPatternRecipesFromMachine(machine, capabilityMachine, part, patternMachine,
                    readActiveSlots(slotSource, patternMachine), result, includeFirstSpark, allowConsumableTopUp);
            if (includeFirstSpark) {
                collectPlainPatternRecipesFromPart(machine, capabilityMachine, part, result);
            }
        }
    }

    /**
     * 通用样板总成（GTLCore/GTLAdd 超级样板总成等，不实现 RecipeTypePatternSlotAccess 的样板）首配路径：
     * 这类样板既进不了上面的星律扫描（不是 RecipeTypePatternSlotAccess），其 getCachedGTRecipe 也是
     * "跑过一次才有内容"的懒缓存——此前只有 PrimordialModuleRecipeLogic.addPlainPatternRecipes 给"模块"
     * 补过这条路径；原始终焉引擎主机（PrimordialOmegaEngineRecipeLogic 直接继承本类的 lookupRecipeIterator，
     * 没有任何 merge 逻辑）和代理执行者完全没有等价能力，挂超级样板总成的配方永远进不了候选池
  d（2026-07-11 补齐，ERR-20260711-003 同批问题）。直接只读解码样板物品本身，按本机当前选中的
     * 配方类型过滤，激活链与星律路径一致；AE2 网络没有对应物料时 activatePatternRecipe 会自然跳过。
     */
    private static void collectPlainPatternRecipesFromPart(IRecipeLogicMachine machine,
            IRecipeCapabilityMachine capabilityMachine, Object part, Set<GTRecipe> result) {
        if (!allowCheatVirtualExecution()) return;
        if (part instanceof RecipeTypePatternSlotAccess) return; // 星律走专属路径，不重复处理
        if (!(part instanceof MEPatternBufferPartMachine buffer)) return;
        var level = buffer.getLevel();
        var inventory = buffer.getPatternInventory();
        if (level == null || inventory == null) return;
        int slotCount = inventory.getSlots();
        for (int slot = 0; slot < slotCount; slot++) {
            var stack = inventory.getStackInSlot(slot);
            if (stack.isEmpty()) {
                clearOrderFulfilled(buffer, slot); // 样板被取出：这一单彻底结束，下次放样板算新单
                continue;
            }
            GTRecipe recipe = peekRecipeCached(buffer, slot, stack, level);
            if (recipe == null || !isSelectedOnMachine(machine, recipe.recipeType)
                    || !hostAllowsVirtualRecipeType(machine, recipe.recipeType)) continue;
            topUpVirtualSupply(machine, buffer, slot, stack, recipe);
            activatePatternRecipe(capabilityMachine, buffer, recipe, slot);
            result.add(recipe);
        }
    }

    private static boolean isSelectedOnMachine(IRecipeLogicMachine machine, GTRecipeType type) {
        if (type == null) return false;
        if (machine instanceof SelectableRecipeTypeSetMachine selectable) {
            // 星律共享搜索集：与任一选中类型同组的配方类型视为选中（如选中大型化反时放行化反样板）
            return selectable.isRecipeTypeSelected(type)
                    || RecipeTypeSharedSearchSets.isSharedWithAny(type, selectable.getSelectedRecipeTypes());
        }
        return true;
    }

    /** 山海：雲端發布與本地配方搜尋共用同一個宿主准入判斷。 */
    public static boolean hostAllowsVirtualRecipeType(IRecipeLogicMachine machine, GTRecipeType recipeType) {
        if (DShanhaiConfig.COMMON.recipeTypePatternAllowUnsupportedHostRecipeTypes.get()) return true;
        if (machine == null || recipeType == null) return false;
        GTRecipeType[] hostTypes = machine.getRecipeTypes();
        if (hostTypes == null) return false;
        for (GTRecipeType hostType : hostTypes) {
            if (recipeTypeEquals(hostType, recipeType)) return true;
        }
        // 星律共享搜索集：与宿主任一类型同组的虚拟配方类型放行（按组授权，不同于全放开的兼容开关）
        return RecipeTypeSharedSearchSets.isSharedWithAny(recipeType, hostTypes);
    }

    private static void collectMarkedPatternRecipesFromMachine(IRecipeLogicMachine machine,
            IRecipeCapabilityMachine capabilityMachine, Object ownerMachine, Object patternMachine,
            int[] activeSlots, Set<GTRecipe> result, boolean includeFirstSpark, boolean allowConsumableTopUp) {
        if (!(patternMachine instanceof RecipeTypePatternSlotAccess access)
                || !(patternMachine instanceof MEPatternBufferPartMachineBase buffer)) {
            return;
        }
        if (!includeFirstSpark && (activeSlots == null || activeSlots.length == 0)) {
            return;
        }
        GenericStack[] inferenceInputs = access.gtShanhai$getPatternInferenceInputs();
        long inferenceInventoryFingerprint = fingerprintInferenceInputs(inferenceInputs);
        if (com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.ENABLED
                && activeSlots != null && activeSlots.length > 0) {
            com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.hit("patternSearch.activeSlots",
                    "buffer=" + buffer.getClass().getSimpleName() + "@" + Integer.toHexString(System.identityHashCode(buffer))
                            + " activeSlots=" + java.util.Arrays.toString(activeSlots));
        }
        if (activeSlots != null) {
            for (int slot : activeSlots) {
                GTRecipe recipe = getMarkedRecipeCached(
                        buffer, access, slot, inferenceInputs, inferenceInventoryFingerprint);
                boolean hostAllows = recipe != null && hostAllowsVirtualRecipeType(machine, recipe.recipeType);
                if (recipe == null || !access.gtShanhai$slotAllowsRecipe(slot, recipe) || !hostAllows) {
                    if (com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.ENABLED) {
                        com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.hit("patternSearch.activeSlot.skipped",
                                "slot=" + slot + " recipeNull=" + (recipe == null)
                                        + " allowsRecipe=" + (recipe != null && access.gtShanhai$slotAllowsRecipe(slot, recipe))
                                        + " hostAllowsType=" + hostAllows);
                    }
                    continue;
                }
                Object internalSlot = invokeWithInt(buffer, "getInternalSlot", slot);
                if (activeSlotNeedsCircuitRepair(internalSlot, recipe)) {
                    ItemStack patternStack = access.gtShanhai$getPatternStack(slot);
                    if (allowConsumableTopUp) {
                        topUpVirtualSupply(machine, buffer, slot, patternStack, recipe);
                    } else {
                        topUpVirtualSupply(machine, buffer, slot, patternStack, recipe, false);
                    }
                }
                activatePatternRecipe(capabilityMachine, ownerMachine, recipe, slot);
                result.add(recipe);
            }
        }
        if (includeFirstSpark) {
            collectFirstSparkPatternRecipes(machine, capabilityMachine, ownerMachine, patternMachine, access,
                    activeSlots, result, inferenceInputs, inferenceInventoryFingerprint);
        }
    }

    /**
     * 首配路径兜底：GTLCore 原生 InternalSlot.isActive() 要求 AE2 真的把一次合成任务推送进该槽位后才为 true，
     * getActiveSlots() 才会包含它——星律样板总成从未被真实 AE2 合成请求命中过时，这个条件永远不满足，
     * 上面的 activeSlots 分支永远拿不到候选（鸡生蛋，与 ERR-20260710-001 同一类问题）。此前只在
     * PrimordialModuleRecipeLogic.addPlainPatternRecipes 里给"非星律"样板总成补过首配路径，星律样板总成
     * 自身这条路径从未修（2026-07-11 补齐）。直接只读解码样板物品本身、按槽位规则校验后走同一激活链，
     * AE2 网络没有对应物料时 activatePatternRecipe 内部 handleRecipe 会返回负数自然跳过，不会绕过真实供料校验。
     */
    private static void collectFirstSparkPatternRecipes(IRecipeLogicMachine machine,
            IRecipeCapabilityMachine capabilityMachine, Object ownerMachine, Object patternMachine,
            RecipeTypePatternSlotAccess access, int[] activeSlots, Set<GTRecipe> result,
            GenericStack[] inferenceInputs, long inferenceInventoryFingerprint) {
        if (!allowCheatVirtualExecution()) return;
        if (!(patternMachine instanceof MEPatternBufferPartMachineBase buffer)) return;
        int slotCount = access.gtShanhai$getPatternSlotCount();
        for (int slot = 0; slot < slotCount; slot++) {
            if (containsSlot(activeSlots, slot)) continue; // 真实 AE2 下单已激活，走既有分支，不碰虚拟下单状态
            ItemStack patternStack = access.gtShanhai$getPatternStack(slot);
            if (patternStack.isEmpty()) {
                clearOrderFulfilled(buffer, slot); // 样板被取出：这一单彻底结束，下次放样板算新单
                continue;
            }
            GTRecipe recipe = getMarkedRecipeCached(
                    buffer, access, slot, inferenceInputs, inferenceInventoryFingerprint);
            if (recipe != null && access.gtShanhai$slotAllowsRecipe(slot, recipe)
                    && hostAllowsVirtualRecipeType(machine, recipe.recipeType)) {
                topUpVirtualSupply(machine, buffer, slot, patternStack, recipe);
                activatePatternRecipe(capabilityMachine, ownerMachine, recipe, slot);
                result.add(recipe);
            }
        }
    }

    /**
     * 虚拟供料批量预填：消耗性输入的发配量按"这一单"的剩余预算（见
     * {@link #ORDER_REMAINING_BUDGET_SLOTS}）、AE 网络真实库存和宿主本体并行共同夹限。不能把
     * GTLCore 基类的 {@code Integer.MAX_VALUE} 默认并行当成可用量，否则普通样板会一次灌入
     * 远超宿主实际能力的输入并被合并执行。
     * <p>
     * <b>不消耗输入只建立虚拟在场目标</b>：供应器目标、编程电路和配方 {@code chance==0} 输入都不进入
     * {@link MEStorage#extract}。每槽只保留一份带虚拟身份的目标，供模拟匹配和电路缓存使用；不能按
     * {@code achievable} 批量抽入真实库存，否则订单结束后会留下没有虚拟身份、无法剥离的催化剂。
     * <p>
     * <b>补料时机</b>：只在"消耗性输入已全部耗尽"时补一轮（见 {@link #hasConsumableStock}）。不能像
     * 早先那样"整槽 itemInventory/fluidInventory 皆空才补"——因为催化剂被扣料层保护而常驻，槽位永远
     * 非空，那样消耗性耗尽后也永远补不上，反而把机器卡死。先对每个消耗性输入 SIMULATE 探测网络真实
     * 可提取量，取瓶颈换算批量，再统一 MODULATE 提取写入 InternalSlot。
     * 正常 AE {@code pushPattern} 已填入的消耗性库存只补 Presence 后直接返回，不得按宿主并行裁切。
     * <p>
     * <b>预算制"这一单"</b>：消耗性批量按剩余预算扣减，预算耗尽才算这一单彻底完成、不再自动补，
     * 避免像 ERR-20260711-006 那样变成停不下来的自动重下单循环。网络暂时没货或本轮未提取到消耗性
     * 货物时不扣减预算，允许下一轮重试。样板被取出（见调用点 {@code clearOrderFulfilled}）时预算
     * 重置，下次放样板算新的一单。
     */
    private static void topUpVirtualSupply(IRecipeLogicMachine machine, MEPatternBufferPartMachineBase buffer, int slot, ItemStack patternStack,
            GTRecipe recipe) {
        topUpVirtualSupply(machine, buffer, slot, patternStack, recipe, true);
    }

    private static void topUpVirtualSupply(IRecipeLogicMachine machine, MEPatternBufferPartMachineBase buffer, int slot, ItemStack patternStack,
            GTRecipe recipe, boolean allowConsumableTopUp) {
        if (patternStack == null || patternStack.isEmpty()) return;
        Level level = buffer.getLevel();
        if (level == null) return;

        // InternalSlot 是 GTLCore 的 protected 内部类型：星律实例走宿主子类桥接接口直调
        // （类体内部访问 protected 类型合法，见 RecipeTypePatternSlotAccess 桥接方法）；
        // 非本模组的通用/超级样板总成保留反射兜底，以 Object 传递。
        RecipeTypePatternSlotAccess bridge =
                buffer instanceof RecipeTypePatternSlotAccess access ? access : null;
        Object internalSlot = null;
        Object2LongMap<AEItemKey> itemInventory;
        Object2LongMap<AEFluidKey> fluidInventory;
        boolean consumableStockPresent;
        if (bridge != null) {
            itemInventory = bridge.gtShanhai$getSlotItemInventory(slot);
            fluidInventory = bridge.gtShanhai$getSlotFluidInventory(slot);
            if (itemInventory == null || fluidInventory == null) return;
            consumableStockPresent = inventoryHasConsumable(itemInventory, recipe)
                    || inventoryHasConsumable(fluidInventory, recipe);
        } else {
            internalSlot = invokeWithInt(buffer, "getInternalSlot", slot);
            if (internalSlot == null) return;
            itemInventory = castItemInventory(invokeNoArg(internalSlot, "getItemInventory"));
            fluidInventory = castFluidInventory(invokeNoArg(internalSlot, "getFluidInventory"));
            if (itemInventory == null || fluidInventory == null) return;
            consumableStockPresent = inventoryHasConsumable(itemInventory, recipe)
                    || inventoryHasConsumable(fluidInventory, recipe);
        }
        long remainingBudget = getRemainingBudget(buffer, slot);
        if (allowConsumableTopUp) {
            if (!consumableStockPresent && remainingBudget <= 0) return;
        }

        IPatternDetails details;
        try {
            details = PatternDetailsHelper.decodePattern(patternStack, level);
        } catch (RuntimeException ignored) {
            return;
        }
        if (!(details instanceof AEProcessingPattern pattern)) return;
        GenericStack[] inputs = pattern.getSparseInputs();
        if (inputs == null || inputs.length == 0) return;

        GenericStack[] presenceTargets = new GenericStack[inputs.length];
        IPatternDetails.IInput[] planningInputs = details.getInputs();
        boolean hasPresence = VirtualPatternEncodingHelper.containsPresenceInput(planningInputs);
        for (int i = 0; i < inputs.length; i++) {
            GenericStack in = inputs[i];
            if (in == null || in.amount() <= 0) continue;
            GenericStack presenceTarget = VirtualPatternEncodingHelper.resolveVirtualTargetForPatternInput(in, recipe);
            if (presenceTarget == null && recipe != null && isPureCatalyst(recipe, in.what())) {
                presenceTarget = new GenericStack(in.what(), Math.max(1L, in.amount()));
            }
            presenceTargets[i] = presenceTarget;
            if (presenceTarget != null && (!hasPresence || recipe != null && isPureCatalyst(recipe, in.what()))
                    && buffer instanceof VirtualPatternBufferMachineAccess access) {
                access.gtShanhai$addVirtualTargetToSlot(slot, presenceTarget.what(),
                        Math.max(1L, presenceTarget.amount()));
            }
        }
        if (hasPresence && buffer instanceof VirtualPatternBufferMachineAccess access) {
            for (IPatternDetails.IInput input : planningInputs) {
                if (!VirtualPatternEncodingHelper.isPresenceInput(input)) continue;
                GenericStack template = input.getPossibleInputs()[0];
                access.gtShanhai$addVirtualTargetToSlot(slot, template.what(), input.getMultiplier());
            }
        }
        if (consumableStockPresent) {
            return;
        }
        if (!allowConsumableTopUp) return;

        long hostParallelLimit = resolveHostParallelLimit(machine);
        IGrid grid = buffer.getGrid();
        if (grid == null) return;
        Object actionSourceObj = readField(buffer, "actionSource");
        if (!(actionSourceObj instanceof IActionSource actionSource)) return;
        MEStorage storage = grid.getStorageService().getInventory();
        Object2LongMap<AEKey> consumableInputs = hasPresence
                ? collectPhysicalPlanningInputs(planningInputs, recipe)
                : mergeConsumableInputs(inputs, presenceTargets);
        long achievable = resolveVirtualSupplyParallel(consumableInputs,
                Math.min(remainingBudget, hostParallelLimit),
                key -> storage.extract(key, Long.MAX_VALUE, Actionable.SIMULATE, actionSource));

        if (achievable <= 0) return;
        boolean consumableExtracted = false;
        for (Object2LongMap.Entry<AEKey> input : consumableInputs.object2LongEntrySet()) {
            long want = saturatedMultiply(input.getLongValue(), achievable);
            long extracted = storage.extract(input.getKey(), want, Actionable.MODULATE, actionSource);
            if (extracted > 0) {
                if (bridge != null) {
                    bridge.gtShanhai$addToSlot(slot, input.getKey(), extracted);
                } else {
                    invokeAdd(internalSlot, input.getKey(), extracted);
                }
                consumableExtracted = true;
            }
        }
        if (consumableExtracted) {
            decrementBudget(buffer, slot, achievable); // 这一单预算扣减，耗尽前允许下一轮继续补
        }
    }

    /** 山海：同一 AEKey 的消耗需求先相加；單份需求超出 long 時拒絕本輪供料。 */
    static Object2LongMap<AEKey> mergeConsumableInputs(GenericStack[] inputs, GenericStack[] presenceTargets) {
        Object2LongMap<AEKey> merged = new Object2LongOpenHashMap<>();
        for (int i = 0; i < inputs.length; i++) {
            GenericStack input = inputs[i];
            if (input == null || input.amount() <= 0 || presenceTargets[i] != null) continue;
            long previous = merged.getLong(input.what());
            if (previous > Long.MAX_VALUE - input.amount()) return null;
            merged.put(input.what(), previous + input.amount());
        }
        return merged;
    }

    private static Object2LongMap<AEKey> collectPhysicalPlanningInputs(IPatternDetails.IInput[] inputs, GTRecipe recipe) {
        Object2LongMap<AEKey> result = new Object2LongOpenHashMap<>();
        for (IPatternDetails.IInput input : inputs) {
            if (VirtualPatternEncodingHelper.isPresenceInput(input)) continue;
            GenericStack template = input.getPossibleInputs()[0];
            AEKey key = template.what();
            if (recipe != null && isPureCatalyst(recipe, key)) continue;
            long previous = result.getLong(key);
            long amount = input.getMultiplier();
            if (previous > Long.MAX_VALUE - amount) return null;
            result.put(key, previous + amount);
        }
        return result;
    }

    /** 模擬與實際抽取共用合併需求，避免重複輸入各自占用同一份網路庫存。 */
    static long resolveVirtualSupplyParallel(Object2LongMap<AEKey> consumableInputs, long limit,
            ToLongFunction<AEKey> availableAmount) {
        if (consumableInputs == null || consumableInputs.isEmpty() || limit <= 0) return 0L;
        long achievable = limit;
        for (Object2LongMap.Entry<AEKey> input : consumableInputs.object2LongEntrySet()) {
            long available = Math.max(0L, availableAmount.applyAsLong(input.getKey()));
            achievable = Math.min(achievable, available / input.getLongValue());
            if (achievable == 0L) return 0L;
        }
        return achievable;
    }

    static long resolveHostParallelLimit(Object machine) {
        if (machine == null) return 1L;

        long limit = normalizeExplicitHostParallelLimit(resolvePositiveLong(invokeNoArg(machine, "getRecipeLogicMaxParallel")));
        if (limit > 0L) return limit;

        limit = normalizeFallbackHostParallelLimit(resolvePositiveLong(invokeNoArg(machine, "getMaxParallel")));
        if (limit > 0L) return limit;

        return 1L;
    }

    private static long normalizeExplicitHostParallelLimit(long limit) {
        if (limit <= 0L) return -1L;
        if (limit >= Integer.MAX_VALUE) return -1L;
        return limit;
    }

    private static long normalizeFallbackHostParallelLimit(long limit) {
        if (limit <= 0L) return -1L;
        if (limit >= Integer.MAX_VALUE) return 1L;
        return limit;
    }

    private static long resolvePositiveLong(Object value) {
        if (value instanceof Number number) {
            return Math.max(0L, number.longValue());
        }
        return -1L;
    }

    @SuppressWarnings("unchecked")
    private static Object2LongMap<AEItemKey> castItemInventory(Object inventory) {
        return inventory instanceof Object2LongMap ? (Object2LongMap<AEItemKey>) inventory : null;
    }

    @SuppressWarnings("unchecked")
    private static Object2LongMap<AEFluidKey> castFluidInventory(Object inventory) {
        return inventory instanceof Object2LongMap ? (Object2LongMap<AEFluidKey>) inventory : null;
    }

    @SuppressWarnings("unchecked")
    private static boolean activeSlotNeedsCircuitRepair(Object internalSlot, GTRecipe recipe) {
        if (internalSlot == null || recipe == null) return false;
        int requiredCircuit = findRecipeCircuitConfiguration(recipe);
        if (requiredCircuit <= 0) return false;

        Object cacheManager = invokeNoArg(internalSlot, "getCacheManager");
        Object cachedValue = invokeNoArg(cacheManager, "getCircuitCache");
        int cachedCircuit = cachedValue instanceof Number number ? number.intValue() : -1;
        Object itemInventoryObject = invokeNoArg(internalSlot, "getItemInventory");
        if (!(itemInventoryObject instanceof Object2LongOpenHashMap<?> rawItemInventory)) return true;
        Object2LongOpenHashMap<AEItemKey> itemInventory =
                (Object2LongOpenHashMap<AEItemKey>) rawItemInventory;
        AEItemKey circuitKey = AEItemKey.of(IntCircuitBehaviour.stack(requiredCircuit));
        long internalAmount = itemInventory.getLong(circuitKey);
        long catalystAmount = getStoredAmount(invokeNoArg(internalSlot, "getItemCatalystInventory"), circuitKey);
        int virtualCircuit = VirtualPatternBufferSlotState.getVirtualCircuit(itemInventory);
        return cachedCircuit != requiredCircuit || virtualCircuit != requiredCircuit
                || (internalAmount <= 0L && catalystAmount <= 0L);
    }

    private static int findRecipeCircuitConfiguration(GTRecipe recipe) {
        for (Content content : recipe.getInputContents(
                com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability.CAP)) {
            if (!(content.getContent() instanceof Ingredient ingredient)) continue;
            for (ItemStack stack : ingredient.getItems()) {
                if (stack != null && !stack.isEmpty() && IntCircuitBehaviour.isIntegratedCircuit(stack)) {
                    return IntCircuitBehaviour.getCircuitConfiguration(stack);
                }
            }
        }
        return -1;
    }

    private static long getStoredAmount(Object inventory, AEItemKey key) {
        if (!(inventory instanceof Object2LongMap<?> map) || key == null) return 0L;
        for (Object2LongMap.Entry<?> entry : map.object2LongEntrySet()) {
            if (key.equals(entry.getKey())) return entry.getLongValue();
        }
        return 0L;
    }

    /**
     * 检查槽内是否还有真实耗材。允许同一 AEKey 同时匹配催化剂和耗材。
     */
    private static boolean hasConsumableStock(Object internalSlot, GTRecipe recipe) {
        if (inventoryHasConsumable(invokeNoArg(internalSlot, "getItemInventory"), recipe)) return true;
        return inventoryHasConsumable(invokeNoArg(internalSlot, "getFluidInventory"), recipe);
    }

    private static boolean inventoryHasConsumable(Object inventoryObj, GTRecipe recipe) {
        if (!(inventoryObj instanceof it.unimi.dsi.fastutil.objects.Object2LongMap<?> map)) return false;
        for (it.unimi.dsi.fastutil.objects.Object2LongMap.Entry<?> entry : map.object2LongEntrySet()) {
            if (entry.getKey() instanceof AEKey key
                    && entry.getLongValue() > virtualAmount(map, key)
                    && !(recipe != null && isPureCatalyst(recipe, key))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断某个 AE 样板输入在已匹配的 {@code recipe} 里是否对应 {@code Content.chance==0}（GTCEu
     * "不消耗"标记）的输入——这类输入只要求"在场"，不该被当作消耗性物料参与批量估算。
     */
    @SuppressWarnings("unchecked")
    private static long virtualAmount(Object2LongMap<?> map, AEKey key) {
        if (map instanceof Object2LongOpenHashMap<?> inventory) {
            return VirtualPatternBufferSlotState.getVirtualTargets((Object2LongOpenHashMap<AEKey>) inventory)
                    .getLong(key);
        }
        return 0L;
    }

    private static boolean isPureCatalyst(GTRecipe recipe, AEKey key) {
        boolean catalyst = false;
        if (key instanceof appeng.api.stacks.AEItemKey itemKey) {
            for (Content content : recipe.getInputContents(
                    com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability.CAP)) {
                if (content.content instanceof net.minecraft.world.item.crafting.Ingredient ingredient
                        && itemKey.matches(ingredient)) {
                    if (content.chance > 0) return false;
                    catalyst = true;
                }
            }
        } else if (key instanceof appeng.api.stacks.AEFluidKey fluidKey) {
            for (Content content : recipe.getInputContents(
                    com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability.CAP)) {
                if (content.content instanceof com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient ingredient
                        && org.gtlcore.gtlcore.integration.ae2.AEUtils.testFluidIngredient(ingredient, fluidKey)) {
                    if (content.chance > 0) return false;
                    catalyst = true;
                }
            }
        }
        return catalyst;
    }

    private static long getRemainingBudget(MEPatternBufferPartMachineBase buffer, int slot) {
        long[] budgets = ORDER_REMAINING_BUDGET_SLOTS.get(buffer);
        if (budgets == null || slot < 0 || slot >= budgets.length || budgets[slot] == -1L) {
            return DShanhaiConfig.COMMON.patternVirtualSupplyBatchParallel.get(); // 尚未初始化，等价满预算
        }
        return budgets[slot];
    }

    private static void decrementBudget(MEPatternBufferPartMachineBase buffer, int slot, long amount) {
        if (slot < 0 || amount <= 0) return;
        synchronized (ORDER_REMAINING_BUDGET_SLOTS) {
            long[] budgets = ORDER_REMAINING_BUDGET_SLOTS.get(buffer);
            if (budgets == null || slot >= budgets.length) {
                long[] grown = new long[Math.max(slot + 1, budgets == null ? 0 : budgets.length)];
                java.util.Arrays.fill(grown, -1L);
                if (budgets != null) {
                    System.arraycopy(budgets, 0, grown, 0, budgets.length);
                }
                budgets = grown;
                ORDER_REMAINING_BUDGET_SLOTS.put(buffer, budgets);
            }
            long current = budgets[slot] == -1L
                    ? DShanhaiConfig.COMMON.patternVirtualSupplyBatchParallel.get()
                    : budgets[slot];
            budgets[slot] = Math.max(0L, current - amount);
        }
    }

    private static void clearOrderFulfilled(MEPatternBufferPartMachineBase buffer, int slot) {
        long[] budgets = ORDER_REMAINING_BUDGET_SLOTS.get(buffer);
        if (budgets != null && slot >= 0 && slot < budgets.length) {
            budgets[slot] = -1L; // 重置为未初始化，下次 top-up 视为满预算的新一单
        }
    }

    private static long saturatedMultiply(long a, long b) {
        if (a <= 0 || b <= 0) return 0L;
        if (a > Long.MAX_VALUE / b) return Long.MAX_VALUE;
        return a * b;
    }

    /**
     * 带缓存的单 int 参数方法调用。与 {@link #invokeNoArg} 同款缓存策略，key 额外带 "(int)" 后缀
     * 避免跟无参方法同名时撞缓存。用于 {@code MEPatternBufferPartMachineBase#getInternalSlot(int)}
     * 这类 protected 且带参的访问器。
     */
    private static Object invokeWithInt(Object target, String methodName, int arg) {
        if (target == null) return null;
        String cacheKey = methodName + "(int)";
        Method method = findMethod(target.getClass(), cacheKey, methodName, int.class);
        if (method == null) return null;
        try {
            return method.invoke(target, arg);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            warnReflectionFailure(target.getClass(), "method:" + cacheKey, exception);
            return null;
        }
    }

    /**
     * 带缓存的 {@code add(AEKey, long)} 调用。同款缓存策略，key 固定 "add(AEKey,long)"。
     * 用于把真实从无线 ME 网络提取出的物料写回 InternalSlot 的内部计数（不产生任何新增物品，
     * 调用前必须已经用 {@link MEStorage#extract} 的 {@code Actionable.MODULATE} 真实提取过等量）。
     */
    private static void invokeAdd(Object target, AEKey key, long amount) {
        if (target == null) return;
        String cacheKey = "add(AEKey,long)";
        Method method = findMethod(target.getClass(), cacheKey, "add", AEKey.class, long.class);
        if (method == null) return;
        try {
            method.invoke(target, key, amount);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            warnReflectionFailure(target.getClass(), "method:" + cacheKey, exception);
        }
    }

    private static boolean containsSlot(int[] slots, int slot) {
        if (slots == null) return false;
        for (int s : slots) {
            if (s == slot) return true;
        }
        return false;
    }

    private static Object resolvePatternBuffer(Object ownerMachine) {
        if (ownerMachine instanceof RecipeTypePatternSlotAccess) return ownerMachine;
        if (ownerMachine instanceof MEPatternBufferProxyPartMachine proxy) {
            return proxy.getBuffer();
        }
        return null;
    }

    private static void activatePatternRecipe(IRecipeCapabilityMachine capabilityMachine, Object ownerMachine,
            GTRecipe recipe, int slot) {
        boolean guardFail = capabilityMachine == null || recipe == null || !(ownerMachine instanceof IMEPatternPartMachine);
        if (guardFail) {
            if (com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.ENABLED) {
                com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.hit("patternSearch.activate.guardFail",
                        "slot=" + slot + " capabilityMachineNull=" + (capabilityMachine == null)
                                + " recipeNull=" + (recipe == null)
                                + " ownerMachine=" + (ownerMachine == null ? "null" : ownerMachine.getClass().getName())
                                + " recipeId=" + (recipe == null ? "?" : recipe.getId()));
            }
            return;
        }
        MEPatternRecipeHandlePart handlePart = MEPatternRecipeHandlePart.of((IMEPatternPartMachine) ownerMachine);
        handlePart.setLastRecipe2Slot(recipe, slot);
        int handledSlot = handlePart.handleRecipe(recipe, copyRecipeContents(recipe.inputs), true, false);
        if (handledSlot != slot) {
            if (com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.ENABLED) {
                com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.hit("patternSearch.activate.handleRecipeRejected",
                        "slot=" + slot + " handledSlot=" + handledSlot + " recipeId=" + recipe.getId()
                                + " ownerMachine=" + ownerMachine.getClass().getName());
            }
            return;
        }
        ((IMEPatternPartMachine) ownerMachine).getMETrait().setSlotCacheRecipe(slot, recipe);
        capabilityMachine.tryAddAndActiveMERhp(handlePart, recipe, slot);
        if (com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.ENABLED) {
            com.dishanhai.gt_shanhai.common.ae2.quantum.QuantumDiagnostics.hit("patternSearch.activate.success",
                    "slot=" + slot + " handledSlot=" + handledSlot + " recipeId=" + recipe.getId());
        }
    }

    /**
     * 供外部逻辑（原始终焉引擎模块的通用样板路径等）按配方激活样板供料：
     * 注册样板总成的 handle part 到宿主机器并绑定配方槽位，与星律虚拟路径同一激活链。
     */
    public static void activatePatternRecipeFor(IRecipeCapabilityMachine capabilityMachine, Object ownerMachine,
            GTRecipe recipe, int slot) {
        activatePatternRecipe(capabilityMachine, ownerMachine, recipe, slot);
    }

    private static Reference2ObjectMap<RecipeCapability<?>, List<Object>> copyRecipeContents(
            Map<RecipeCapability<?>, List<Content>> contents) {
        Reference2ObjectMap<RecipeCapability<?>, List<Object>> copied = new Reference2ObjectOpenHashMap<>();
        if (contents == null || contents.isEmpty()) return copied;
        for (Map.Entry<RecipeCapability<?>, List<Content>> entry : contents.entrySet()) {
            List<Object> values = new ObjectArrayList<>();
            List<Content> contentList = entry.getValue();
            if (contentList != null) {
                for (Content content : contentList) {
                    if (content != null) {
                        values.add(content.getContent());
                    }
                }
            }
            copied.put(entry.getKey(), values);
        }
        return copied;
    }

    private static Set<GTRecipe> applyRecipeTypeSwitch(IRecipeLogicMachine machine, Set<GTRecipe> recipes) {
        if (machine == null || recipes == null || recipes.isEmpty()) return recipes;

        DShanhaiConfig.ConfigValues.RecipeTypePatternSwitchMode mode =
                DShanhaiConfig.COMMON.recipeTypePatternSwitchMode.get();

        // 严格模式：必须有山海可编程仓随主机成型并成功把宿主切到样板类型才放行；
        // 无可编程仓或宿主无法切换时，虚拟样板不参与执行（保留旧语义，要求样板类型唯一）。
        if (mode == DShanhaiConfig.ConfigValues.RecipeTypePatternSwitchMode.PROGRAMMABLE_HATCH_REQUIRED) {
            GTRecipeType target = getUniqueRecipeType(recipes);
            if (target == null) return Collections.emptySet();
            return ProgrammableHatchPartMachine.switchRecipeTypeFor(machine, target, true)
                    ? recipes
                    : Collections.emptySet();
        }

        // 虚拟模式不切换宿主 activeRecipeType，但默认仍以宿主当前实际配方类型集合为安全边界。
        // 只有显式开启兼容配置，才保留完整 GTRecipe 跨类型直跑的旧行为。
        if (DShanhaiConfig.COMMON.recipeTypePatternAllowUnsupportedHostRecipeTypes.get()) {
            return recipes;
        }
        return retainHostSupportedRecipes(machine, recipes);
    }

    private static Set<GTRecipe> retainHostSupportedRecipes(IRecipeLogicMachine machine, Set<GTRecipe> recipes) {
        GTRecipeType[] hostTypes = machine.getRecipeTypes();
        if (hostTypes == null || hostTypes.length == 0) return Collections.emptySet();

        LinkedHashSet<GTRecipe> supported = new LinkedHashSet<>();
        for (GTRecipe recipe : recipes) {
            if (recipe == null || recipe.recipeType == null) continue;
            boolean allowed = false;
            for (GTRecipeType hostType : hostTypes) {
                if (recipeTypeEquals(hostType, recipe.recipeType)) {
                    allowed = true;
                    break;
                }
            }
            // 星律共享搜索集：与宿主任一类型同组的配方同样保留
            if (allowed || RecipeTypeSharedSearchSets.isSharedWithAny(recipe.recipeType, hostTypes)) {
                supported.add(recipe);
            }
        }
        return supported;
    }

    private static GTRecipeType getUniqueRecipeType(Set<GTRecipe> recipes) {
        GTRecipeType target = null;
        for (GTRecipe recipe : recipes) {
            if (recipe == null || recipe.recipeType == null) continue;
            if (target == null) {
                target = recipe.recipeType;
                continue;
            }
            if (!recipeTypeEquals(target, recipe.recipeType)) {
                return null;
            }
        }
        return target;
    }

    private static void collectDeclaredRecipeTypesFromHandler(Object handler, Set<GTRecipeType> result) {
        Object machine = resolvePatternBuffer(findHandlerMachine(handler));
        if (!(machine instanceof RecipeTypePatternSlotAccess access)
                || !(machine instanceof MEPatternBufferPartMachineBase)) {
            return;
        }

        int[] activeSlots = readActiveSlots(handler, machine);
        if (activeSlots == null || activeSlots.length == 0) return;
        for (int slot : activeSlots) {
            GTRecipeType type = PatternRecipeTypeHelper.resolveRecipeType(access.gtShanhai$getPatternRecipeTypeId(slot));
            if (type != null) {
                result.add(type);
            }
        }
    }

    private static Object findHandlerMachine(Object handler) {
        Object current = unwrapProxyHandler(handler);
        if (current == null) return null;
        // 缓存命中：直接调已知有效的方法名
        String cached = HANDLER_MACHINE_METHOD_CACHE.get(current.getClass());
        if (cached != null) {
            return invokeNoArg(current, cached);
        }
        // 首次：尝试候选列表，记录哪个成功
        for (String name : HANDLER_MACHINE_CANDIDATES) {
            Object machine = invokeNoArg(current, name);
            if (machine != null) {
                HANDLER_MACHINE_METHOD_CACHE.put(current.getClass(), name);
                return machine;
            }
        }
        return null;
    }

    private static int[] readActiveSlots(Object handler, Object patternMachine) {
        if (patternMachine instanceof RecipeTypePatternSlotAccess access) {
            int[] direct = access.gtShanhai$getActiveSlots();
            if (direct != null) return direct;
        }
        return readActiveSlots(handler);
    }

    private static int[] readActiveSlots(Object handler) {
        Object activeSlots = invokeNoArg(handler, "getActiveSlots");
        return activeSlots instanceof int[] ? (int[]) activeSlots : new int[0];
    }

    private static Object unwrapProxyHandler(Object handler) {
        Object current = handler;
        for (int i = 0; i < 4; i++) {
            Object next = readField(current, "handler");
            if (next == null || next == current) return current;
            current = next;
        }
        return current;
    }

    /**
     * 带缓存的字段读取。第一次走类层级搜索并缓存 Field；
     * 后续调用直接取缓存，Optional.empty() 表示已确认不存在。
     */
    private static Object readField(Object target, String fieldName) {
        if (target == null) return null;
        Field field = findField(target.getClass(), fieldName);
        if (field == null) return null;
        try {
            return field.get(target);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            warnReflectionFailure(target.getClass(), "field:" + fieldName, exception);
            return null;
        }
    }

    private static Field findField(Class<?> startClass, String fieldName) {
        ConcurrentHashMap<String, Optional<Field>> classCache =
                FIELD_CACHE.computeIfAbsent(startClass, k -> new ConcurrentHashMap<>());
        Optional<Field> cached = classCache.get(fieldName);
        if (cached != null) return cached.orElse(null);
        Class<?> type = startClass;
        while (type != null) {
            try {
                Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                classCache.put(fieldName, Optional.of(field));
                return field;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (RuntimeException exception) {
                warnReflectionFailure(startClass, "field:" + fieldName, exception);
                return null;
            }
        }
        classCache.put(fieldName, Optional.empty());
        return null;
    }

    /**
     * 带缓存的无参方法调用。第一次走类层级搜索并缓存 Method；
     * 后续调用直接取缓存，Optional.empty() 表示已确认不存在。
     */
    private static Object invokeNoArg(Object target, String methodName) {
        if (target == null) return null;
        Method method = findMethod(target.getClass(), methodName, methodName);
        if (method == null) return null;
        try {
            return method.invoke(target);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            warnReflectionFailure(target.getClass(), "method:" + methodName, exception);
            return null;
        }
    }

    private static Method findMethod(Class<?> startClass, String cacheKey, String methodName,
            Class<?>... parameterTypes) {
        ConcurrentHashMap<String, Optional<Method>> classCache =
                METHOD_CACHE.computeIfAbsent(startClass, k -> new ConcurrentHashMap<>());
        Optional<Method> cached = classCache.get(cacheKey);
        if (cached != null) return cached.orElse(null);
        Class<?> type = startClass;
        while (type != null) {
            try {
                Method method = type.getDeclaredMethod(methodName, parameterTypes);
                method.setAccessible(true);
                classCache.put(cacheKey, Optional.of(method));
                return method;
            } catch (NoSuchMethodException ignored) {
                type = type.getSuperclass();
            } catch (RuntimeException exception) {
                warnReflectionFailure(startClass, "method:" + cacheKey, exception);
                return null;
            }
        }
        classCache.put(cacheKey, Optional.empty());
        return null;
    }

    private static void warnReflectionFailure(Class<?> type, String member, Exception exception) {
        if (REFLECTION_FAILURES_LOGGED.computeIfAbsent(type, k -> ConcurrentHashMap.newKeySet()).add(member)) {
            LOGGER.warn("[PatternSearch] 反射存取 {}#{} 失败，后续仍将重试", type.getName(), member, exception);
        }
    }

    private static Iterator<GTRecipe> searchType(GTRecipeType type, IRecipeLogicMachine machine) {
        if (type == null || machine == null) return Collections.emptyIterator();
        Iterator<GTRecipe> iterator = type.searchRecipe(machine);
        return iterator == null ? Collections.emptyIterator() : iterator;
    }

    private static boolean recipeTypeEquals(GTRecipeType left, GTRecipeType right) {
        return left == right || (left != null && right != null && left.registryName != null
                && left.registryName.equals(right.registryName));
    }

    private static boolean allowCheatVirtualExecution() {
        return DShanhaiConfig.COMMON.recipeTypePatternAllowCheatVirtualExecution.get();
    }

    private static final class AppendingRecipeIterator implements Iterator<GTRecipe> {

        private final Iterator<GTRecipe> extraRecipes;
        private Iterator<GTRecipe> current;

        private AppendingRecipeIterator(Iterator<GTRecipe> baseIterator, Iterator<GTRecipe> extraRecipes) {
            this.current = baseIterator == null ? Collections.emptyIterator() : baseIterator;
            this.extraRecipes = extraRecipes == null ? Collections.emptyIterator() : extraRecipes;
        }

        @Override
        public boolean hasNext() {
            if (current.hasNext()) {
                return true;
            }
            return extraRecipes.hasNext();
        }

        @Override
        public GTRecipe next() {
            if (current.hasNext()) {
                return current.next();
            }
            if (extraRecipes.hasNext()) {
                return extraRecipes.next();
            }
            throw new NoSuchElementException();
        }
    }
}
