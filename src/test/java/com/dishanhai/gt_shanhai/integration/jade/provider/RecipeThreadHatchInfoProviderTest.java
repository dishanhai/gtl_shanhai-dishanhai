package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.dishanhai.gt_shanhai.integration.jade.provider.RecipeThreadHatchInfoProvider.*;
import static org.junit.jupiter.api.Assertions.*;

class RecipeThreadHatchInfoProviderTest {
    private static CompoundTag snapshot() {
        var sample = new CompoundTag();
        sample.putInt("running", 2);
        sample.putInt("waiting", 1);
        sample.putLong("reserved", 8L);
        sample.putLong("parallelCapacity", 16L);
        return sample;
    }

    private static CompoundTag aggregate(int owners, CompoundTag... snapshots) {
        var data = new CompoundTag();
        data.putBoolean("enabled", true);
        data.putLong("capacity", 16L);
        data.putInt("owners", owners);
        var samples = new Samples();
        for (var snapshot : snapshots) samples.add(snapshot);
        samples.writeTo(data);
        return data;
    }

    @Test
    void nativeAndExplicitlySharedPoolsKeepTheParallelRow() {
        var shared = snapshot();
        shared.putBoolean("independentRecipePools", false);
        var data = aggregate(2, snapshot(), shared);
        assertTrue(hasSharedPool(data));
        assertFalse(data.getBoolean("independent"));
        assertEquals(2, data.getInt("sampled"));
        assertEquals(16L, data.getLong("reserved"));
        assertEquals(32L, data.getLong("parallel"));
        assertTrue(rows(data).contains("gt_shanhai.recipe_threads.ui.parallel"));
    }

    @Test
    void anIndependentPoolKeepsActivityButSuppressesCombinedUtilizationInEitherOrder() {
        var own = snapshot();
        own.putBoolean("independentRecipePools", true);
        own.putLong("parallelCapacity", Long.MAX_VALUE);
        own.putLong("reserved", Long.MAX_VALUE);
        for (var data : List.of(aggregate(1, own), aggregate(2, own, snapshot()), aggregate(2, snapshot(), own))) {
            assertTrue(hasSamples(data));
            assertTrue(data.getBoolean("independent"));
            assertFalse(hasSharedPool(data));
            assertEquals(2L * data.getInt("owners"), data.getLong("running"));
            assertEquals(data.getInt("owners"), data.getLong("waiting"));
            assertEquals(Long.MAX_VALUE, data.getLong("reserved"));
            assertEquals(Long.MAX_VALUE, data.getLong("parallel"));
            var rows = rows(data);
            assertTrue(rows.contains("gt_shanhai.recipe_threads.ui.activity"));
            assertFalse(rows.contains("gt_shanhai.recipe_threads.ui.parallel"));
        }
    }

    @Test
    void invalidOrMissingSamplesCannotConfirmACombinedPool() {
        var invalid = snapshot();
        invalid.putBoolean("independentRecipePools", true);
        invalid.remove("running");
        var malformed = snapshot();
        malformed.putByte("independentRecipePools", (byte) 2);
        var empty = aggregate(3, null, invalid, malformed);
        assertEquals(0, empty.getInt("sampled"));
        assertFalse(empty.contains("parallel"));
        assertFalse(hasSamples(empty));
        assertFalse(hasSharedPool(empty));
        assertFalse(rows(empty).contains("gt_shanhai.recipe_threads.ui.activity"));
        var partial = aggregate(2, invalid, snapshot());
        assertEquals(1, partial.getInt("sampled"));
        assertTrue(hasSamples(partial));
        assertFalse(partial.getBoolean("independent"));
        assertFalse(hasSharedPool(partial));
        assertTrue(rows(partial).contains(HatchGuide.TEXT + "jade.partial"));
        assertFalse(rows(partial).contains("gt_shanhai.recipe_threads.ui.parallel"));
    }

    @Test
    void addingTheBaseBatchUsesTheSchedulersActualSaturationPoint() {
        assertFalse(unlimitedBoost(95L));
        assertFalse(unlimitedBoost(Long.MAX_VALUE - 2));
        assertTrue(unlimitedBoost(Long.MAX_VALUE - 1));
        assertTrue(unlimitedBoost(Long.MAX_VALUE));
    }

    @Test
    void legacyAndMalformedFieldsCannotConfirmAPoolForTheThemedPanel() {
        var data = aggregate(1, snapshot());
        data.putInt("independent", 0);
        assertFalse(hasSharedPool(data));
        data.remove("independent");
        assertFalse(hasSharedPool(data));
        data.remove("sampled");
        assertTrue(hasSamples(data));
        assertFalse(hasSharedPool(data));
        assertTrue(rows(data).contains("gt_shanhai.recipe_threads.ui.parallel"));
    }

    @Test
    void boosterIconRoundTripsOnlyTheRegisteredItemAndCount() {
        var stack = new ItemStack(Items.PAPER, 17);
        stack.getOrCreateTag().putString("private", "fixture");
        stack.setHoverName(Component.literal("custom name"));
        var icon = boosterIcon(stack);
        assertEquals(Set.of("id", "Count"), icon.getAllKeys());
        var restored = ItemStack.of(icon);
        assertTrue(restored.is(Items.PAPER));
        assertEquals(17, restored.getCount());
        assertFalse(restored.hasTag());
        assertEquals("fixture", stack.getTag().getString("private"));
        assertTrue(stack.hasCustomHoverName());
    }

    private static List<String> rows(CompoundTag data) {
        var root = new CompoundTag();
        root.put(getDataKey(), data);
        var keys = new ArrayList<String>();
        var element = proxy(IElement.class, (p, method, args) -> null);
        var helper = proxy(IElementHelper.class, (p, method, args) -> {
            if (method.getName().equals("text") && args[0] instanceof Component component
                    && component.getContents() instanceof TranslatableContents text) keys.add(text.getKey());
            return element;
        });
        var tooltip = proxy(ITooltip.class, (p, method, args) -> method.getName().equals("getElementHelper") ? helper : null);
        var accessor = proxy(BlockAccessor.class, (p, method, args) -> method.getName().equals("getServerData") ? root : null);
        INSTANCE.appendTooltip(tooltip, accessor, null);
        return keys;
    }

    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }
}
