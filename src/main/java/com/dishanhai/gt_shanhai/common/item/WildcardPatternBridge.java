package com.dishanhai.gt_shanhai.common.item;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.ModList;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.function.Predicate;

/** 可选调用 GTLCore 的通配符样板兼容实现，避免直接依赖 wildcard_pattern 模组类。 */
public final class WildcardPatternBridge {

    private static final Logger LOG = LoggerFactory.getLogger("gt_shanhai:wildcard_pattern");
    private static final String MOD_ID = "wildcard_pattern";
    private static final String COMPAT_CLASS = "org.gtlcore.gtlcore.integration.wildcard.WildcardPatternCompatImpl";
    private static final String WILDCARD_PACKAGE = "org.leodreamer.wildcard_pattern.wildcard.";

    private static boolean initialized;
    private static volatile boolean available;
    private static Method isWildcardPatternMethod;
    private static Method openPattern;
    private static Method modernGenerate;
    private static Method readFilters;
    private static Method readComponents;
    private static Method applyComponent;
    private static Object inputSide;
    private static Object outputSide;

    private WildcardPatternBridge() {}

    public static boolean isAvailable() {
        initialize();
        return available;
    }

    public static boolean isWildcardPattern(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !isAvailable()) return false;
        try {
            return Boolean.TRUE.equals(isWildcardPatternMethod.invoke(null, stack));
        } catch (ReflectiveOperationException | LinkageError e) {
            disable(e);
            return false;
        }
    }

    public static List<IPatternDetails> expandPatterns(ItemStack stack, Level level) {
        List<IPatternDetails> patterns = new ArrayList<>();
        Iterator<IPatternDetails> candidates = iterateExpansion(stack, level);
        while (candidates.hasNext()) {
            IPatternDetails pattern = candidates.next();
            if (pattern != null) patterns.add(pattern);
        }
        return patterns;
    }

    /** Each step examines one registered material. Parse the mother's components once for the whole scan. */
    public static Iterator<IPatternDetails> iterateExpansion(ItemStack stack, Level level) {
        if (!isWildcardPattern(stack) || level == null) return Collections.emptyIterator();
        try {
            Object logic = openPattern.invoke(null, stack);
            if (modernGenerate != null) {
                // 0.2.x owns its material blacklist and item data migration. Never re-encode it as 0.1.x.
                @SuppressWarnings("unchecked")
                var stream = (java.util.stream.Stream<IPatternDetails>) modernGenerate.invoke(logic, level);
                return stream.iterator();
            }
            @SuppressWarnings("unchecked")
            List<Predicate<Material>> filters = (List<Predicate<Material>>) readFilters.invoke(logic);
            List<?> inputs = (List<?>) readComponents.invoke(logic, inputSide);
            List<?> outputs = (List<?>) readComponents.invoke(logic, outputSide);
            if (inputs.isEmpty() || outputs.isEmpty()) return Collections.emptyIterator();
            return GTCEuAPI.materialManager.getRegisteredMaterials().stream()
                    .map(material -> encodeCandidate(filters, inputs, outputs, material, level)).iterator();
        } catch (ReflectiveOperationException | LinkageError e) {
            disable(e);
            return Collections.emptyIterator();
        }
    }

    private static IPatternDetails encodeCandidate(List<Predicate<Material>> filters, List<?> inputs,
            List<?> outputs, Material material, Level level) {
        if (!available) return null;
        for (Predicate<Material> filter : filters) if (!filter.test(material)) return null;
        try {
            GenericStack[] in = resolveComponents(inputs, material);
            if (in == null) return null;
            GenericStack[] out = resolveComponents(outputs, material);
            if (out == null) return null;
            return PatternDetailsHelper.decodePattern(PatternDetailsHelper.encodeProcessingPattern(in, out), level);
        } catch (ReflectiveOperationException | LinkageError e) {
            disable(e);
            return null;
        }
    }

    private static GenericStack[] resolveComponents(List<?> components, Material material)
            throws ReflectiveOperationException {
        GenericStack[] stacks = new GenericStack[components.size()];
        for (int i = 0; i < stacks.length; i++) {
            stacks[i] = (GenericStack) applyComponent.invoke(components.get(i), material);
            if (stacks[i] == null) return null;
        }
        return stacks;
    }

    private static synchronized void initialize() {
        if (initialized) return;
        initialized = true;
        if (!ModList.get().isLoaded(MOD_ID)) return;
        try {
            Class<?> compat = Class.forName(COMPAT_CLASS);
            Class<?> logic = Class.forName(WILDCARD_PACKAGE + "WildcardPatternLogic");
            isWildcardPatternMethod = compat.getDeclaredMethod("isWildcardPattern", ItemStack.class);
            isWildcardPatternMethod.setAccessible(true);
            openPattern = logic.getMethod("on", ItemStack.class);
            try {
                // The 0.2.x format has getData() instead of the legacy per-side accessor.
                logic.getMethod("getData");
                modernGenerate = logic.getMethod("generateAllPatterns", Level.class);
                available = true;
                return;
            } catch (NoSuchMethodException legacy) {
                // 0.1.x: keep one material per scheduler step, including rejected candidates.
            }
            Class<?> side = Class.forName(WILDCARD_PACKAGE + "WildcardPatternLogic$IO");
            Class<?> component = Class.forName(WILDCARD_PACKAGE + "feature.IWildcardIOComponent");
            readFilters = logic.getMethod("getFilterComponents");
            readComponents = logic.getMethod("getIOComponents", side);
            applyComponent = component.getMethod("apply", Material.class);
            inputSide = side.getField("IN").get(null);
            outputSide = side.getField("OUT").get(null);
            available = true;
        } catch (ReflectiveOperationException | LinkageError e) {
            disable(e);
        }
    }

    private static synchronized void disable(Throwable error) {
        LOG.warn("GTLCore 通配符样板桥接失效，星律通配符槽将停用", error);
        available = false;
    }
}
