package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI;
import it.unimi.dsi.fastutil.ints.Int2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.loading.FMLPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import static com.dishanhai.gt_shanhai.mixin.RecipeThreadTimingMixinCompatibilityTest.read;
import static org.junit.jupiter.api.Assertions.*;

class PatternCacheReloadTest {
    private final Map<Map<String, Object>, Map<String, Object>> saved = new java.util.IdentityHashMap<>();
    private final Owner owner = new Owner();
    private AtomicLong revisionCounter;
    private long previousRevision;

    @BeforeAll static void paths() {
        FMLPaths.loadAbsolutePaths(Path.of("build", "test-game-dir"));
    }

    @BeforeEach void isolateRules() throws Exception {
        var revision = DShanhaiRecipeModifierAPI.class.getDeclaredField("PATTERN_CACHE_REVISION");
        revision.setAccessible(true);
        revisionCounter = (AtomicLong) revision.get(null);
        previousRevision = revisionCounter.getAndSet(0);
        for (String name : List.of("JS_MODIFIERS", "STRIP_RULES", "REPLACE_RULES", "DELETE_RULES")) {
            Map<String, Object> rules = rules(name);
            saved.put(rules, new LinkedHashMap<>(rules));
            rules.clear();
        }
    }

    @AfterEach void restoreRules() {
        DShanhaiRecipeModifierAPI.unregisterPatternCacheOwner(owner);
        revisionCounter.set(previousRevision);
        saved.forEach((rules, contents) -> {
            rules.clear();
            rules.putAll(contents);
        });
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> rules(String name) throws Exception {
        var field = DShanhaiRecipeModifierAPI.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Map<String, Object>) field.get(null);
    }

    @Test void registerAfterDecodeInvalidatesOnlyRecipeMatches() throws Exception {
        rules("STRIP_RULES").put("gtceu:assembler", List.of(
                new DShanhaiRecipeModifierAPI.StripEntry("minecraft:stone", true, false, "")));
        long revision = DShanhaiRecipeModifierAPI.getPatternCacheRevision();
        DShanhaiRecipeModifierAPI.registerPatternCacheOwner(owner);

        assertCircuits();
        assertEquals(revision, owner.gtShanhai$recipeCacheRevision);
        assertEquals(0, owner.rebuilds, "Core already decoded the installed patterns");
        assertMatchesInvalidated();
        assertTrue(owner.removed.isEmpty(), "Loading must not resolve remote proxies before they are ready");
        assertEquals(revision, DShanhaiRecipeModifierAPI.getPatternCacheRevision());
    }

    @Test void unmodifiedLoadPreservesValidCachesAndAcknowledgesTheCurrentRevision() {
        DShanhaiRecipeModifierAPI.registerPatternCacheOwner(owner);
        assertEquals(DShanhaiRecipeModifierAPI.getPatternCacheRevision(), owner.gtShanhai$recipeCacheRevision);
        assertTrue(owner.cacheRecipe[0]);
        assertEquals(2, owner.recipeMultipleCacheMap.size());
        assertFalse(owner.internalInventory[0].cache.items.isEmpty());
        assertTrue(owner.removed.isEmpty());
        assertCircuits();
    }

    @Test void registeringTheSameLoadedOwnerTwiceDoesNotDuplicateLiveRefreshes() throws Exception {
        DShanhaiRecipeModifierAPI.registerPatternCacheOwner(owner);
        rules("STRIP_RULES").put("gtceu:assembler", List.of(
                new DShanhaiRecipeModifierAPI.StripEntry("minecraft:stone", true, false, "")));
        DShanhaiRecipeModifierAPI.registerPatternCacheOwner(owner);
        assertMatchesInvalidated();
        assertCircuits();
        assertEquals(0, owner.rebuilds);
        DShanhaiRecipeModifierAPI.invalidatePatternCaches("rule-change");
        assertEquals(1, owner.rebuilds);
        assertCircuits();
    }

    @Test void unloadedBufferMissedARecipeReloadWithoutAnyScriptRules() {
        DShanhaiRecipeModifierAPI.registerPatternCacheOwner(owner);
        DShanhaiRecipeModifierAPI.unregisterPatternCacheOwner(owner);
        DShanhaiRecipeModifierAPI.invalidateRecipeCaches("datapack-reload", Set.of());
        assertTrue(owner.cacheRecipe[0]);

        DShanhaiRecipeModifierAPI.registerPatternCacheOwner(owner);
        assertMatchesInvalidated();
        assertCircuits();
        assertTrue(owner.removed.isEmpty());
        assertEquals(0, owner.rebuilds);
        assertEquals(1, owner.gtShanhai$recipeCacheRevision);
    }

    @Test void liveReloadInvalidatesOnceWithoutErasingAnInflightVirtualCircuit() {
        DShanhaiRecipeModifierAPI.registerPatternCacheOwner(owner);
        DShanhaiRecipeModifierAPI.runPatternCacheInvalidationBatch("reload", () -> {
            DShanhaiRecipeModifierAPI.invalidatePatternCaches("datapack-reload");
            DShanhaiRecipeModifierAPI.invalidatePatternCaches("rule-change");
        });
        assertCircuits();
        assertMatchesInvalidated();
        assertTrue(owner.removed.isEmpty(), "Batch refresh must not resolve remote proxies per slot");
        assertEquals(1, owner.rebuilds);
        assertEquals(DShanhaiRecipeModifierAPI.getPatternCacheRevision(), owner.gtShanhai$recipeCacheRevision);
    }

    private void assertCircuits() {
        assertArrayEquals(new int[]{7, 0, -1}, java.util.Arrays.stream(owner.internalInventory)
                .mapToInt(slot -> slot.cache.circuit).toArray());
        for (Slot slot : owner.internalInventory) {
            assertSame(slot.cache.originalStack, slot.cache.stack);
        }
    }

    private void assertMatchesInvalidated() {
        assertArrayEquals(new boolean[3], owner.cacheRecipe);
        assertTrue(owner.recipeMultipleCacheMap.isEmpty());
        for (Slot slot : owner.internalInventory) {
            assertTrue(slot.cache.items.isEmpty());
            assertTrue(slot.cache.fluids.isEmpty());
        }
    }

    @Test void deployedCoreAndAddStillUseTheSlotCircuitAndLocalIndices() throws Exception {
        String part = "org/gtlcore/gtlcore/common/machine/multiblock/part/ae/MEPatternBufferPartMachine";
        String cache = "org/gtlcore/gtlcore/integration/ae2/handler/SlotCacheManager";
        var core = read(part);
        var manager = read(cache);
        var add = read("com/gtladd/gtladditions/common/machine/multiblock/part/MESuperPatternBufferPartMachine");
        assertEquals(part, add.superName);
        for (String name : List.of("itemBestMatchCache", "fluidBestMatchCache")) {
            assertTrue(manager.fields.stream().anyMatch(f -> f.name.equals(name)
                    && f.desc.equals("Lit/unimi/dsi/fastutil/objects/Object2ObjectMap;")), name);
        }
        assertTrue(core.fields.stream().anyMatch(f -> f.name.equals("cacheRecipe") && f.desc.equals("[Z")));
        assertTrue(core.fields.stream().anyMatch(f -> f.name.equals("recipeMultipleCacheMap")
                && f.desc.equals("Lit/unimi/dsi/fastutil/ints/Int2ReferenceMap;")));
        assertTrue(core.fields.stream().anyMatch(f -> f.name.equals("patternCircuitConfigs") && f.desc.equals("[I")));
        var internal = read(part + "Base$InternalSlot");
        assertTrue(internal.fields.stream().anyMatch(f -> f.name.equals("slotIndex") && f.desc.equals("I")));
        assertTrue(manager.methods.stream().anyMatch(m -> m.name.equals("setCircuitCache") && m.desc.equals("(I)V")));
        assertTrue(manager.methods.stream().anyMatch(m -> m.name.equals("clearCircuitCache") && m.desc.equals("()V")));
        var slot = read(add.name + "$SuperPatternBufferInternalSlot");
        assertTrue(slot.methods.stream().filter(m -> m.name.equals("handleItemInternal")).anyMatch(m ->
                java.util.Arrays.stream(m.instructions.toArray()).anyMatch(i -> i instanceof MethodInsnNode call
                        && call.owner.equals(cache) && call.name.equals("getCircuitCache") && call.desc.equals("()I"))));
    }

    @Test void coreRebuildsTheMachineSideSlotIndexDuringUpdate() throws Exception {
        var machine = read("org/gtlcore/gtlcore/mixin/gtm/api/machine/WorkableMultiblockMachineMixin");
        assertTrue(machine.fields.stream().anyMatch(f -> f.name.equals("recipeHandleMap")
                && f.desc.equals("Lit/unimi/dsi/fastutil/objects/Object2ObjectMap;")));
        var part = read("com/gregtechceu/gtceu/api/machine/multiblock/part/MultiblockPartMachine");
        assertTrue(part.fields.stream().anyMatch(f -> f.name.equals("controllerPositions")
                && f.desc.equals("Ljava/util/Set;")));
        var handle = read("org/gtlcore/gtlcore/api/machine/trait/MEPatternRecipeHandlePart");
        assertCalls(handle, "restoreMachineCache", "clear");
        assertCalls(handle, "restoreMachineCache", "getSlot2RecipesCache");
        assertCalls(machine, "upDate", "rebuildRecipeHandleParts");
        assertCalls(machine, "rebuildRecipeHandleParts", "handleMETraitPart");
        assertCalls(machine, "handleMETraitPart", "restoreMachineCache");
    }

    private static void assertCalls(ClassNode type, String method, String callee) {
        assertTrue(type.methods.stream().filter(m -> m.name.equals(method)).anyMatch(m ->
                java.util.Arrays.stream(m.instructions.toArray()).anyMatch(i ->
                        i instanceof MethodInsnNode call && call.name.equals(callee))), method + " -> " + callee);
    }

    private static final class Owner {
        private final Slot[] internalInventory = {new Slot(7), new Slot(0), new Slot(-1)};
        private final boolean[] cacheRecipe = {true, false, false};
        private final Int2ReferenceOpenHashMap<String> recipeMultipleCacheMap = new Int2ReferenceOpenHashMap<>();
        private final List<Integer> removed = new ArrayList<>();
        private long gtShanhai$recipeCacheRevision = Long.MIN_VALUE;
        private int rebuilds;

        Owner() {
            recipeMultipleCacheMap.put(0, "full");
            recipeMultipleCacheMap.put(1, "partial");
        }

        private void removeSlotFromGTRecipeCache(int slot) {
            cacheRecipe[slot] = false;
            recipeMultipleCacheMap.remove(slot);
            removed.add(slot);
        }

        private void refreshAllByProduct() { rebuilds++; }
    }

    private static final class Slot {
        private final Cache cache;
        Slot(int circuit) { cache = new Cache(circuit); }
        private Cache getCacheManager() { return cache; }
    }

    private static final class Cache implements SlotCacheManagerAccessor {
        private final Object2ObjectMap<String, String> items = new Object2ObjectOpenHashMap<>();
        private final Object2ObjectMap<String, String> fluids = new Object2ObjectOpenHashMap<>();
        private final Object originalStack;
        private Object stack;
        private int circuit;

        Cache(int circuit) {
            items.put("ore", "iron");
            fluids.put("liquid", "water");
            this.circuit = circuit;
            this.stack = this.originalStack = circuit < 0 ? null : new Object();
        }

        public void clearAllCaches() {
            items.clear();
            fluids.clear();
            circuit = -1;
            stack = null;
        }

        public Object2ObjectMap<?, ?> gtShanhai$getItemBestMatchCache() { return items; }
        public Object2ObjectMap<?, ?> gtShanhai$getFluidBestMatchCache() { return fluids; }
        public void gtShanhai$setCircuitCacheRaw(int value) { circuit = value; }
        public void gtShanhai$setCircuitStackRaw(ItemStack value) { stack = value; }
    }
}
