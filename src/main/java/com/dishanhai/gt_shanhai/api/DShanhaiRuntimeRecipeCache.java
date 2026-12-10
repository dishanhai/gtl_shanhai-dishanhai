package com.dishanhai.gt_shanhai.api;

import com.gregtechceu.gtceu.api.capability.recipe.IRecipeCapabilityHolder;
import com.gregtechceu.gtceu.api.capability.recipe.IRecipeHandler;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Predicate;
import java.util.function.Supplier;

public final class DShanhaiRuntimeRecipeCache {

    static final int MAX_ENTRIES = 2048;
    static final long MAX_WEIGHT = 4L * 1024 * 1024;
    private static final LinkedHashMap<Key, CachedRecipe> CACHE = new LinkedHashMap<>(16, 0.75f, true);
    // A weight for retained key text and candidate references, not an estimate of the recipe objects themselves.
    private static long weight;

    // 运行期诊断计数器：仅在 DShanhaiConfig.COMMON.runtimeRecipeCacheDiagnostics 开启时自增，默认关闭不产生任何开销
    private static final LongAdder HIT_COUNT = new LongAdder();
    private static final LongAdder NEGATIVE_HIT_COUNT = new LongAdder();
    private static final LongAdder MISS_COUNT = new LongAdder();
    private static final LongAdder CLEAR_COUNT = new LongAdder();

    private DShanhaiRuntimeRecipeCache() {
    }

    private static boolean diagnosticsEnabled() {
        try {
            return com.dishanhai.gt_shanhai.config.DShanhaiConfig.COMMON.runtimeRecipeCacheDiagnostics.get();
        } catch (Throwable ignored) {
            // 配置尚未加载（启动早期/单元测试环境）时视为关闭，诊断开关绝不能反过来破坏缓存主流程
            return false;
        }
    }

    public static Key key(String recipeTypeId, IRecipeCapabilityHolder holder, String scope) {
        return new Key(recipeTypeId, itemFingerprint(holder), fluidFingerprint(holder),
                DShanhaiRecipeModifierAPI.getRecipeTypeRevision(recipeTypeId), scope);
    }

    public static boolean contains(Key key) {
        synchronized (CACHE) {
            return key != null && CACHE.containsKey(key);
        }
    }

    public static Optional<GTRecipe> get(Key key) {
        Optional<GTRecipe> cached = lookup(key);
        return cached == null ? Optional.empty() : cached;
    }

    /** null = cache miss, empty = cached negative lookup. Capture both atomically across eviction. */
    public static Optional<GTRecipe> lookup(Key key) {
        CachedRecipe cached = read(key);
        if (cached == null) return null;
        if (diagnosticsEnabled()) {
            if (cached.recipe == null) {
                NEGATIVE_HIT_COUNT.increment();
            } else {
                HIT_COUNT.increment();
            }
        }
        return Optional.ofNullable(cached.recipe);
    }

    public static void put(Key key, GTRecipe recipe) {
        if (key != null) {
            store(key, recipe, null);
        }
    }

    public static void putCandidates(Key key, List<GTRecipe> candidates) {
        if (key == null) {
            return;
        }
        store(key, null, copyCandidates(candidates));
    }

    private static List<GTRecipe> copyCandidates(List<GTRecipe> candidates) {
        List<GTRecipe> copy = new ArrayList<>();
        if (candidates != null) {
            for (GTRecipe recipe : candidates) {
                if (recipe != null) copy.add(recipe);
            }
        }
        return Collections.unmodifiableList(copy);
    }

    public static GTRecipe findFirstCandidate(Key key, Predicate<GTRecipe> predicate) {
        return findFirstCandidate(key, null, predicate);
    }

    public static GTRecipe findFirstCandidate(Key key, Supplier<List<GTRecipe>> load, Predicate<GTRecipe> predicate) {
        if (predicate == null) return null;
        CachedRecipe cached = read(key);
        List<GTRecipe> candidates;
        if (cached != null && cached.candidates != null) {
            candidates = cached.candidates;
            if (diagnosticsEnabled()) HIT_COUNT.increment();
        } else {
            if (load == null) return null;
            candidates = copyCandidates(load.get());
            store(key, null, candidates);
        }
        // Keep the snapshot even if evicted or too large to retain. Never run recipe code under the cache lock.
        for (GTRecipe recipe : candidates) {
            if (predicate.test(recipe)) return recipe;
        }
        return null;
    }

    private static CachedRecipe read(Key key) {
        synchronized (CACHE) {
            return CACHE.get(key);
        }
    }

    private static void store(Key key, GTRecipe recipe, List<GTRecipe> candidates) {
        if (key == null) return;
        long entryWeight = 128 + 2 * (length(key.recipeTypeId) + length(key.scope)
                + length(key.itemFingerprint) + length(key.fluidFingerprint))
                + (candidates == null ? 0 : 8L * candidates.size());
        synchronized (CACHE) {
            CachedRecipe previous = CACHE.remove(key);
            if (previous != null) weight -= previous.weight;
            if (entryWeight <= MAX_WEIGHT) {
                var oldest = CACHE.entrySet().iterator();
                while (CACHE.size() >= MAX_ENTRIES || weight + entryWeight > MAX_WEIGHT) {
                    weight -= oldest.next().getValue().weight;
                    oldest.remove();
                }
                CACHE.put(key, new CachedRecipe(recipe, candidates, entryWeight));
                weight += entryWeight;
            }
        }
        if (diagnosticsEnabled()) MISS_COUNT.increment();
    }

    private static long length(String value) {
        return value == null ? 0 : value.length();
    }

    public static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
            weight = 0;
        }
        if (diagnosticsEnabled()) {
            CLEAR_COUNT.increment();
        }
    }

    public static int size() {
        synchronized (CACHE) {
            return CACHE.size();
        }
    }

    /** 运行期诊断统计快照：仅在诊断开关开启时才有意义（关闭时计数器恒为 0，不产生统计开销）。 */
    public static Map<String, Long> getDiagnosticsStats() {
        Map<String, Long> stats = new LinkedHashMap<>();
        stats.put("hit", HIT_COUNT.sum());
        stats.put("negativeHit", NEGATIVE_HIT_COUNT.sum());
        stats.put("miss", MISS_COUNT.sum());
        stats.put("clear", CLEAR_COUNT.sum());
        stats.put("cacheSize", (long) size());
        return stats;
    }

    /** 清零诊断计数器（不清空缓存本身）。 */
    public static void resetDiagnosticsStats() {
        HIT_COUNT.reset();
        NEGATIVE_HIT_COUNT.reset();
        MISS_COUNT.reset();
        CLEAR_COUNT.reset();
    }

    private static String itemFingerprint(IRecipeCapabilityHolder holder) {
        return capabilityFingerprint(holder, "item");
    }

    private static String fluidFingerprint(IRecipeCapabilityHolder holder) {
        return capabilityFingerprint(holder, "fluid");
    }

    private static String capabilityFingerprint(IRecipeCapabilityHolder holder, String capabilityName) {
        if (holder == null || holder.getCapabilitiesProxy() == null) {
            return "";
        }
        List<String> values = new ArrayList<>();
        for (Map.Entry<RecipeCapability<?>, List<IRecipeHandler<?>>> entry : holder.getCapabilitiesProxy().row(IO.IN).entrySet()) {
            RecipeCapability<?> capability = entry.getKey();
            if (capability == null || !capability.isRecipeSearchFilter() || !capabilityName.equals(capability.name)) {
                continue;
            }
            List<IRecipeHandler<?>> handlers = entry.getValue();
            if (handlers == null) {
                continue;
            }
            for (IRecipeHandler<?> handler : handlers) {
                if (handler == null || handler.isProxy()) {
                    continue;
                }
                List<Object> contents = handler.getContents();
                if (contents == null) {
                    continue;
                }
                for (Object content : contents) {
                    values.add(contentFingerprint(content));
                }
            }
        }
        values.sort(String::compareTo);
        return String.join("|", values);
    }

    private static String contentFingerprint(Object content) {
        if (content instanceof ItemStack stack) {
            ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
            return "item:" + (id == null ? "unknown" : id) + ':' + stack.getCount() + ':' + tagHash(stack.getTag());
        }
        if (content instanceof FluidStack stack) {
            ResourceLocation id = ForgeRegistries.FLUIDS.getKey(stack.getFluid());
            return "fluid:" + (id == null ? "unknown" : id) + ':' + stack.getAmount() + ':' + tagHash(stack.getTag());
        }
        if (content == null) {
            return "null";
        }
        return content.getClass().getName() + ':' + content;
    }

    private static int tagHash(CompoundTag tag) {
        return tag == null ? 0 : tag.hashCode();
    }

    public static final class Key {
        private final String recipeTypeId;
        private final String itemFingerprint;
        private final String fluidFingerprint;
        private final long revision;
        private final String scope;

        private Key(String recipeTypeId, String itemFingerprint, String fluidFingerprint, long revision, String scope) {
            this.recipeTypeId = recipeTypeId;
            this.itemFingerprint = itemFingerprint;
            this.fluidFingerprint = fluidFingerprint;
            this.revision = revision;
            this.scope = scope;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof Key other)) return false;
            return revision == other.revision
                    && Objects.equals(recipeTypeId, other.recipeTypeId)
                    && Objects.equals(itemFingerprint, other.itemFingerprint)
                    && Objects.equals(fluidFingerprint, other.fluidFingerprint)
                    && Objects.equals(scope, other.scope);
        }

        @Override
        public int hashCode() {
            return Objects.hash(recipeTypeId, itemFingerprint, fluidFingerprint, revision, scope);
        }
    }

    private record CachedRecipe(GTRecipe recipe, List<GTRecipe> candidates, long weight) {}
}
