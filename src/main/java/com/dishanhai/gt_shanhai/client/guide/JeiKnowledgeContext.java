package com.dishanhai.gt_shanhai.client.guide;

import com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin;
import com.dishanhai.gt_shanhai.client.personnel.PersonnelTraining;
import com.dishanhai.uge.ContextKey;
import com.dishanhai.uge.GuideId;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.inputs.RecipeSlotUnderMouse;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.gui.recipes.RecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.lang.ref.WeakReference;

/** Loaded from JEI's own plugin lifecycle, so the Forge knowledge client has no hard JEI dependency. */
public final class JeiKnowledgeContext {
    private static final Set<Item> observedRecipeInputs = new LinkedHashSet<>();
    private static final Set<String> PERSONNEL_RECIPE_STEPS = Set.of(
            "recipe_open", "recipe_input", "recipe_output", "recipe_source", "recipe_use");
    private static WeakReference<ClientLevel> recipeLevel = new WeakReference<>(null);
    private static Item recipeTarget;
    private static String recipeAttempt;

    private JeiKnowledgeContext() {}

    public static boolean hasEngineeringRecipe(Screen screen, int x, int y) {
        if (!(screen instanceof RecipesGui recipes)) return false;
        var layout = recipes.getRecipeLayoutUnderMouse(x, y).orElse(null);
        if (layout == null || !(layout.getRecipeLayout().getRecipe() instanceof GTRecipeWrapper wrapper)) return false;
        return com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.recipeArchive(wrapper.recipe.recipeType.registryName)
                != null;
    }

    public static void register() {
        GuideContextApi.registerContextResolver(GuideContextApi.Source.HOVERED, JeiKnowledgeContext::resolve);
        KnowledgeAccess.setRecipeSearchFocus(() -> {
            var runtime = ShanhaiJEIPlugin.getRuntime();
            return runtime != null && runtime.getIngredientListOverlay().hasKeyboardFocus();
        });
        PersonnelTraining.setRecipeOpener(JeiKnowledgeContext::openPersonnelRecipe);
        PersonnelTraining.setRecipeReadiness(() -> ShanhaiJEIPlugin.getRuntime() != null);
        MinecraftForge.EVENT_BUS.addListener(JeiKnowledgeContext::observePersonnelRecipe);
    }

    private static boolean openPersonnelRecipe() {
        var runtime = ShanhaiJEIPlugin.getRuntime();
        var target = PersonnelTraining.targetItem();
        if (runtime == null || target.isEmpty()) return false;
        var focuses = runtime.getJeiHelpers().getFocusFactory();
        runtime.getRecipesGui().show(focuses.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, target.copy()));
        return true;
    }

    private static void observePersonnelRecipe(ScreenEvent.Render.Post event) {
        var level = Minecraft.getInstance().level;
        if (level != recipeLevel.get()) {
            recipeLevel = new WeakReference<>(level);
            recipeTarget = null;
            observedRecipeInputs.clear();
        }
        if (!(event.getScreen() instanceof RecipesGui screen)) return;
        var step = PersonnelTraining.next();
        if (step == null || !PERSONNEL_RECIPE_STEPS.contains(step)) return;
        var target = PersonnelTraining.targetItem();
        if (target.isEmpty()) return;
        var attempt = PersonnelTraining.recipeAttempt();
        if (recipeTarget != target.getItem() || !Objects.equals(recipeAttempt, attempt)) {
            recipeTarget = target.getItem();
            recipeAttempt = attempt;
            observedRecipeInputs.clear();
        }
        var layout = screen.getRecipeLayoutUnderMouse(event.getMouseX(), event.getMouseY()).orElse(null);
        var screenArea = screen.getArea();
        if (layout != null) {
            var recipe = layout.getRecipeLayout();
            var slots = recipe.getRecipeSlotsView();
            boolean producesTarget = slots.getSlotViews(RecipeIngredientRole.OUTPUT).stream()
                    .flatMap(IRecipeSlotView::getItemStacks).anyMatch(stack -> stack.is(recipeTarget));
            var hit = recipe.getSlotUnderMouse(event.getMouseX(), event.getMouseY()).orElse(null);
            var hovered = hit == null ? null : hit.slot();
            boolean materialSource = step.equals("recipe_source") && slots.getSlotViews(RecipeIngredientRole.OUTPUT).stream()
                    .flatMap(IRecipeSlotView::getItemStacks).anyMatch(stack -> observedRecipeInputs.contains(stack.getItem()));
            boolean targetUse = step.equals("recipe_use") && slots.getSlotViews(RecipeIngredientRole.INPUT).stream()
                    .flatMap(IRecipeSlotView::getItemStacks).anyMatch(stack -> stack.is(recipeTarget));
            if (producesTarget) {
                PersonnelTraining.observe("recipe_open");
                if (hovered != null && hovered.getRole() == RecipeIngredientRole.INPUT && !hovered.isEmpty()) {
                    PersonnelTraining.observe("recipe_input");
                    if (observedRecipeInputs.size() < 32) {
                        hovered.getDisplayedItemStack().ifPresent(stack -> observedRecipeInputs.add(stack.getItem()));
                    }
                }
                if (hovered != null && hovered.getRole() == RecipeIngredientRole.OUTPUT
                        && hovered.getDisplayedItemStack().filter(stack -> stack.is(recipeTarget)).isPresent()) {
                    PersonnelTraining.observe("recipe_output");
                }
            } else if (materialSource || targetUse) {
                PersonnelTraining.observe(step);
            }
            if (producesTarget || materialSource || targetUse) {
                var slot = focusSlot(recipe, hit, step, producesTarget);
                if (slot == null) {
                    var area = recipe.getRect();
                    PersonnelTraining.focus(event.getGuiGraphics(), step, area.getX(), area.getY(), area.getWidth(), area.getHeight());
                } else {
                    var area = slot.slot().getRect();
                    PersonnelTraining.focus(event.getGuiGraphics(), step, area.getX() + slot.offset().x(),
                            area.getY() + slot.offset().y(), area.getWidth(), area.getHeight());
                }
                return;
            }
        }
        PersonnelTraining.focus(event.getGuiGraphics(), step, screenArea.getX(), screenArea.getY(),
                screenArea.getWidth(), screenArea.getHeight());
    }

    private static RecipeSlotUnderMouse focusSlot(IRecipeLayoutDrawable<?> recipe, RecipeSlotUnderMouse hovered,
                                                   String step, boolean producesTarget) {
        var role = switch (step) {
            case "recipe_input" -> RecipeIngredientRole.INPUT;
            case "recipe_output" -> RecipeIngredientRole.OUTPUT;
            case "recipe_source" -> producesTarget ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT;
            case "recipe_use" -> producesTarget ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT;
            default -> null;
        };
        if (role == null) return null;
        if (hovered != null && focusCandidate(hovered.slot(), role, step, producesTarget) && fullyVisible(recipe, hovered))
            return hovered;
        var area = recipe.getRect();
        for (var view : recipe.getRecipeSlotsView().getSlotViews(role)) {
            if (!(view instanceof IRecipeSlotDrawable slot) || !focusCandidate(view, role, step, producesTarget)) continue;
            var bounds = slot.getRect();
            // Slot views also include hidden and scroll-clipped slots. Only outline a slot JEI itself can hit.
            var hit = recipe.getSlotUnderMouse(area.getX() + bounds.getX() + bounds.getWidth() / 2.0,
                    area.getY() + bounds.getY() + bounds.getHeight() / 2.0).orElse(null);
            if (hit != null && hit.slot() == slot && fullyVisible(recipe, hit)) return hit;
        }
        return null;
    }

    private static boolean fullyVisible(IRecipeLayoutDrawable<?> recipe, RecipeSlotUnderMouse hit) {
        var rect = hit.slot().getRect();
        int x = hit.offset().x() + rect.getX(), y = hit.offset().y() + rect.getY();
        return hits(recipe, hit.slot(), x + .5, y + .5)
                && hits(recipe, hit.slot(), x + rect.getWidth() - .5, y + rect.getHeight() - .5);
    }

    private static boolean hits(IRecipeLayoutDrawable<?> recipe, IRecipeSlotDrawable slot, double x, double y) {
        return recipe.getSlotUnderMouse(x, y).map(RecipeSlotUnderMouse::slot).orElse(null) == slot;
    }

    private static boolean focusCandidate(IRecipeSlotView slot, RecipeIngredientRole role, String step, boolean producesTarget) {
        if (slot.getRole() != role || slot.isEmpty()) return false;
        if (step.equals("recipe_input") || step.equals("recipe_source") && producesTarget) return true;
        return slot.getDisplayedItemStack().filter(stack -> step.equals("recipe_source")
                ? observedRecipeInputs.contains(stack.getItem()) : stack.is(recipeTarget)).isPresent();
    }

    private static GuideContextApi.Target resolve(Screen screen, int mouseX, int mouseY) {
        var runtime = ShanhaiJEIPlugin.getRuntime();
        if (runtime == null || screen == null) return null;
        var list = runtime.getIngredientListOverlay();
        var overlay = list.isListDisplayed() ? list.getIngredientUnderMouse().orElse(null) : null;
        if (overlay == null) overlay = runtime.getBookmarkOverlay().getIngredientUnderMouse().orElse(null);
        if (overlay != null) return ingredient(overlay, overlay.getType());
        if (!(screen instanceof RecipesGui recipeScreen)) return null;

        var hovered = recipeScreen.getIngredientUnderMouse(mouseX, mouseY).findFirst().orElse(null);
        var layout = recipeScreen.getRecipeLayoutUnderMouse(mouseX, mouseY).orElse(null);
        if (layout == null && hovered == null) return null;
        var recipe = layout == null ? null : layout.getRecipeLayout().getRecipe();
        var subject = hovered == null ? null : ingredient(hovered.getTypedIngredient(), recipeScreen);
        ResourceLocation id = switch (recipe) {
            case GTRecipeWrapper wrapper -> wrapper.recipe.id;
            case Recipe<?> vanilla -> vanilla.getId();
            case null, default -> null;
        };
        if (id == null) return subject;
        var keys = new LinkedHashSet<ContextKey>();
        if (subject != null) keys.addAll(subject.getKeys());
        keys.add(new ContextKey("recipe", GuideId.parse(id.toString())));
        if (recipe instanceof GTRecipeWrapper wrapper) RecipeViewerKnowledgeContext.addRecipeType(keys, wrapper.recipe.recipeType.registryName);
        return new GuideContextApi.Target(subject == null ? Component.literal(id.toString()) : subject.getName(),
                keys, subject == null ? keys : subject.getIdentity(), GuideContextApi.Type.RECIPE_VIEW);
    }

    private static GuideContextApi.Target ingredient(ITypedIngredient<?> ingredient, Object token) {
        var item = ingredient.getItemStack().orElse(null);
        if (item != null) return KnowledgeAccess.item(item, token);
        if (ingredient.getIngredient() instanceof FluidStack fluid && !fluid.isEmpty()) {
            var id = ForgeRegistries.FLUIDS.getKey(fluid.getFluid());
            if (id != null) return new GuideContextApi.Target(fluid.getDisplayName(),
                    Set.of(new ContextKey("fluid", GuideId.parse(id.toString()))), id, GuideContextApi.Type.RECIPE_VIEW);
        }
        return new GuideContextApi.Target(Component.empty(), Set.of(), token);
    }
}
