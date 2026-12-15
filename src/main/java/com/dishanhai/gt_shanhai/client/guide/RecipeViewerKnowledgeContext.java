package com.dishanhai.gt_shanhai.client.guide;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.uge.ContextKey;
import com.dishanhai.uge.GuideId;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Optional viewer APIs are resolved once. Their overlays retain ownership of input and tooltips. */
public final class RecipeViewerKnowledgeContext {
    private static Emi emi;
    private static EmiBounds emiBounds;

    private RecipeViewerKnowledgeContext() {}

    static void addRecipeKey(Set<ContextKey> keys, ResourceLocation id) {
        var target = GuideId.fromExternal(id.getNamespace(), id.getPath());
        if (target != null) keys.add(new ContextKey("recipe", target));
    }

    static void addRecipeType(Set<ContextKey> keys, ResourceLocation type) {
        if (com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.recipeArchive(type) != null) {
            addRecipeKey(keys, type);
        }
    }

    static void register() {
        register("emi", () -> {
            emi = new Emi();
            try {
                emiBounds = new EmiBounds();
            } catch (ReflectiveOperationException | LinkageError error) {
                GTDishanhaiMod.LOGGER.debug("EMI sidebar geometry is unavailable", error);
            }
            return emi;
        });
        register("roughlyenoughitems", Rei::new);
    }

    public static boolean ownsEmiTooltip(Screen screen, int x, int y) {
        if (emi == null) return false;
        var target = emi.read(() -> emi.resolve(screen, x, y));
        return target != null && target.getKeys().stream()
                .anyMatch(key -> key.getTarget().getNamespace().equals(GTDishanhaiMod.MOD_ID));
    }

    public static List<Rect> emiExclusions() {
        if (emiBounds == null) return List.of();
        try {
            return emiBounds.visiblePanels();
        } catch (ReflectiveOperationException | LinkageError error) {
            emiBounds = null;
            GTDishanhaiMod.LOGGER.debug("EMI sidebar geometry is unavailable", error);
            return List.of();
        }
    }

    private static final class EmiBounds {
        private final Object[] sides;
        private final Method panel, visible, bounds, x, y, width, height;

        private EmiBounds() throws ReflectiveOperationException {
            var sideClass = Class.forName("dev.emi.emi.config.SidebarSide");
            sides = Arrays.stream(sideClass.getEnumConstants()).filter(side -> !((Enum<?>) side).name().equals("NONE")).toArray();
            panel = Class.forName("dev.emi.emi.screen.EmiScreenManager").getMethod("getPanelFor", sideClass);
            visible = panel.getReturnType().getMethod("isVisible");
            bounds = panel.getReturnType().getMethod("getBounds");
            var type = bounds.getReturnType();
            x = type.getMethod("x");
            y = type.getMethod("y");
            width = type.getMethod("width");
            height = type.getMethod("height");
        }

        private List<Rect> visiblePanels() throws ReflectiveOperationException {
            var result = new ArrayList<Rect>(sides.length);
            for (Object side : sides) {
                Object entry = panel.invoke(null, side);
                if (entry == null || !(boolean) visible.invoke(entry)) continue;
                Object rect = bounds.invoke(entry);
                if (rect == null) continue;
                int w = (int) width.invoke(rect), h = (int) height.invoke(rect);
                if (w > 0 && h > 0) result.add(new Rect((int) x.invoke(rect), (int) y.invoke(rect), w, h));
            }
            return result;
        }
    }

    private static void register(String mod, Factory factory) {
        if (!ModList.get().isLoaded(mod)) return;
        try {
            var viewer = factory.create();
            GuideContextApi.registerContextResolver(GuideContextApi.Source.HOVERED, (screen, x, y) ->
                    viewer.read(() -> viewer.resolve(screen, x, y)));
            KnowledgeAccess.setRecipeSearchFocus(() -> Boolean.TRUE.equals(viewer.read(viewer::searchFocused)));
        } catch (ReflectiveOperationException | LinkageError error) {
            GTDishanhaiMod.LOGGER.warn("UKN cannot bind the {} recipe viewer API", mod, error);
        }
    }

    private interface Query<T> { T get() throws ReflectiveOperationException; }
    private interface Factory { Viewer create() throws ReflectiveOperationException; }

    private abstract static class Viewer {
        private boolean available = true;

        final <T> T read(Query<T> query) {
            if (!available) return null;
            try {
                return query.get();
            } catch (ReflectiveOperationException | LinkageError error) {
                available = false;
                GTDishanhaiMod.LOGGER.warn("UKN lost the {} recipe viewer API", getClass().getSimpleName(), error);
                return null;
            }
        }

        abstract GuideContextApi.Target resolve(Screen screen, int x, int y) throws ReflectiveOperationException;
        abstract boolean searchFocused() throws ReflectiveOperationException;
    }

    private static final class Emi extends Viewer {
        private final Method hovered = Class.forName("dev.emi.emi.api.EmiApi").getMethod("getHoveredStack", int.class, int.class, boolean.class);
        private final Method focused = hovered.getDeclaringClass().getMethod("isSearchFocused");
        private final Method ingredient = hovered.getReturnType().getMethod("getStack");
        private final Method recipe = hovered.getReturnType().getMethod("getRecipeContext");
        private final Method variants = ingredient.getReturnType().getMethod("getEmiStacks");
        private final Method item = Class.forName("dev.emi.emi.api.stack.EmiStack").getMethod("getItemStack");
        private final Method recipeId = recipe.getReturnType().getMethod("getId");
        private final Method backing = recipe.getReturnType().getMethod("getBackingRecipe");

        Emi() throws ReflectiveOperationException {}

        @Override boolean searchFocused() throws ReflectiveOperationException { return (boolean) focused.invoke(null); }

        @Override GuideContextApi.Target resolve(Screen screen, int x, int y) throws ReflectiveOperationException {
            if (screen == null) return null;
            Object interaction = hovered.invoke(null, x, y, false);
            var stacks = (List<?>) variants.invoke(ingredient.invoke(interaction));
            var activeRecipe = recipe.invoke(interaction);
            if (stacks.isEmpty() && activeRecipe == null) return null;
            GuideContextApi.Target target = stacks.size() == 1
                    ? KnowledgeAccess.item((ItemStack) item.invoke(stacks.getFirst()), this) : null;
            if (activeRecipe == null) return target == null ? empty(this) : target;
            var nativeRecipe = (net.minecraft.world.item.crafting.Recipe<?>) backing.invoke(activeRecipe);
            var id = nativeRecipe == null ? (ResourceLocation) recipeId.invoke(activeRecipe) : nativeRecipe.getId();
            if (id == null) return target == null ? empty(this) : target;
            Set<ContextKey> keys = new LinkedHashSet<>();
            if (target != null) keys.addAll(target.getKeys());
            addRecipeKey(keys, id);
            if (nativeRecipe instanceof com.gregtechceu.gtceu.api.recipe.GTRecipe gt) addRecipeType(keys, gt.recipeType.registryName);
            return new GuideContextApi.Target(target == null ? Component.literal(id.toString()) : target.getName(),
                    keys, target == null ? id : target.getIdentity(), GuideContextApi.Type.RECIPE_VIEW);
        }
    }

    private static final class Rei extends Viewer {
        private final Method registry = Class.forName("me.shedaniel.rei.api.client.registry.screen.ScreenRegistry").getMethod("getInstance");
        private final java.lang.reflect.Constructor<?> point = Class.forName("me.shedaniel.math.Point").getConstructor(int.class, int.class);
        private final Method hovered = registry.getReturnType().getMethod("getFocusedStack", Screen.class, point.getDeclaringClass());
        private final Method entryValue = hovered.getReturnType().getMethod("getValue");
        private final Method isEmpty = hovered.getReturnType().getMethod("isEmpty");
        private final Method runtime = Class.forName("me.shedaniel.rei.api.client.REIRuntime").getMethod("getInstance");
        private final Method overlayVisible = runtime.getReturnType().getMethod("isOverlayVisible");
        private final Method search = runtime.getReturnType().getMethod("getSearchTextField");

        Rei() throws ReflectiveOperationException {}

        @Override boolean searchFocused() throws ReflectiveOperationException {
            var rei = runtime.invoke(null);
            return (boolean) overlayVisible.invoke(rei) && search.invoke(rei) instanceof net.minecraft.client.gui.components.events.GuiEventListener field
                    && field.isFocused();
        }

        @Override GuideContextApi.Target resolve(Screen screen, int x, int y) throws ReflectiveOperationException {
            if (screen == null) return null;
            var entry = hovered.invoke(registry.invoke(null), screen, point.newInstance(x, y));
            if (entry == null || (boolean) isEmpty.invoke(entry)) return null;
            return entryValue.invoke(entry) instanceof ItemStack stack ? KnowledgeAccess.item(stack, this) : empty(this);
        }
    }

    private static GuideContextApi.Target empty(Object token) {
        return new GuideContextApi.Target(Component.empty(), Set.of(), token, GuideContextApi.Type.RECIPE_VIEW);
    }
}
