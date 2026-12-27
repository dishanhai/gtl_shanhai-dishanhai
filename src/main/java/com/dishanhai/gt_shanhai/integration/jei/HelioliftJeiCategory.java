package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import com.dishanhai.gt_shanhai.config.MultiblockRegistryConfig;
import com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.Label;
import com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.Slot;
import com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.Use;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import static com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.description;
import static com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.format;
import static com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.text;
import static com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.tier;

/** JEI-only pages. The server's Heliolift account is the sole execution path. */
final class HelioliftJeiCategory implements IRecipeCategory<HelioliftJeiPage> {
    private static final ResourceLocation COUPLER = new ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_lift_coupler");
    private static final ResourceLocation LENS = new ResourceLocation(GTDishanhaiMod.MOD_ID, "heliolift_flare");
    private final Family family;
    private final RecipeType<HelioliftJeiPage> type;
    private final IDrawable icon;

    HelioliftJeiCategory(Family family, IDrawable icon) {
        this.family = family;
        this.type = type(family);
        this.icon = icon;
    }

    static RecipeType<HelioliftJeiPage> type(Family family) {
        return RecipeType.create(GTDishanhaiMod.MOD_ID, "heliolift_" + family.name().toLowerCase(Locale.ROOT),
                HelioliftJeiPage.class);
    }

    static void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        for (var family : Family.values()) {
            var icon = switch (family) {
                case SEPARATION -> LENS;
                case SMELTING -> new ResourceLocation(HelioliftProgram.COIL);
                case RECONSTRUCTION -> new ResourceLocation(HelioliftProgram.MATRIX);
                case CONFINEMENT -> new ResourceLocation(HelioliftProgram.STABILIZER);
                case RING -> new ResourceLocation(HelioliftProgram.SYNC);
            };
            registration.addRecipeCategories(new HelioliftJeiCategory(family,
                    gui.createDrawableItemLike(BuiltInRegistries.ITEM.get(icon))));
        }
    }

    static void registerCatalysts(IRecipeCatalystRegistration registration) {
        for (var family : Family.values()) {
            for (var tier : Tier.values()) {
                var machine = HelioliftControllerMachine.definition(tier);
                if (supports(tier, family) && !MultiblockRegistryConfig.isDisabled(machine.getId())) {
                    registration.addRecipeCatalysts(type(family), machine.getBlock());
                }
            }
            registration.addRecipeCatalysts(type(family), BuiltInRegistries.ITEM.get(COUPLER),
                    BuiltInRegistries.ITEM.get(LENS));
        }
    }

    static boolean supports(Tier tier, Family family) {
        return HelioliftRecipe.all().stream()
                .anyMatch(recipe -> recipe.family() == family && tier.compareTo(recipe.minimum()) >= 0);
    }

    static void registerRecipes(IRecipeRegistration registration) {
        for (var family : Family.values()) {
            registration.addRecipes(type(family), pages(family, slot -> slot.fluid()
                    ? BuiltInRegistries.FLUID.containsKey(slot.id()) : BuiltInRegistries.ITEM.containsKey(slot.id())));
        }
    }

    static List<HelioliftJeiPage> pages(Family family, Predicate<Slot> registered) {
        return HelioliftRecipe.all().stream().filter(recipe -> recipe.family() == family)
                .map(HelioliftJeiPage::of)
                .filter(page -> page.slots().stream().allMatch(registered)).toList();
    }

    @Override public RecipeType<HelioliftJeiPage> getRecipeType() { return type; }
    @Override public Component getTitle() { return text("family." + family.name().toLowerCase(Locale.ROOT)); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return HelioliftJeiPage.WIDTH; }
    @Override public int getHeight() { return HelioliftJeiPage.height(family); }

    // Leave getRegistryName at JEI's null default for these pages. Quick encoding treats any
    // non-null recipe ID as an executable recipe, but these operations require the station ledger.
    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, HelioliftJeiPage page, IFocusGroup focuses) {
        for (var entry : page.slots()) {
            var slot = builder.addSlot(entry.use().role(), entry.x(), entry.y());
            // Forge stacks are int-sized. Keep JEI's native icon and focus, and label from the long
            // catalogue amounts instead of a tank renderer's truncated quantity or an item stack count.
            if (entry.fluid()) {
                slot.addFluidStack(BuiltInRegistries.FLUID.get(entry.id()), entry.amount());
            } else {
                int count = entry.use() == Use.OUTPUT ? 1 : Math.toIntExact(entry.amount());
                slot.addItemStack(new ItemStack(BuiltInRegistries.ITEM.get(entry.id()), count));
            }
            slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(description(entry)));
        }
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, HelioliftJeiPage page, IRecipeSlotsView slots,
                           double mouseX, double mouseY) {
        if (mouseX < 0 || mouseX >= getWidth() || mouseY < 0 || mouseY >= 38) return;
        tooltip.add(Component.translatable(page.recipe().translationKey()));
        tooltip.add(text("costs"));
        for (var quote : page.quotes()) {
            tooltip.add(text("quote", tier(quote.tier()), MillenniumFuel.format(quote.power()), format(quote.water())));
        }
    }

    private static void drawLabel(GuiGraphics graphics, Label label, int color) {
        var font = Minecraft.getInstance().font;
        float scale = Math.min(1f, label.width() / (float) Math.max(1, font.width(label.text())));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(label.x(), label.y() + (1 - scale) * font.lineHeight * .5f, 0);
        pose.scale(scale, scale, 1);
        graphics.drawString(font, label.text(), 0, 0, color, false);
        pose.popPose();
    }

    @Override
    public void draw(HelioliftJeiPage page, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        boolean contrast = UiPreferences.configured().highContrast();
        int edge = contrast ? EngineeringMarks.SILVER : 0xff7188aa;
        graphics.fill(0, 0, getWidth(), getHeight(), contrast ? 0xff000000 : EngineeringMarks.SPACE);
        graphics.fill(0, 0, getWidth(), 38, contrast ? 0xff11172a : EngineeringMarks.TITANIUM);
        graphics.fill(0, 0, 2, 38, 0xffbab5ef);
        for (var slot : page.slots()) {
            int x = slot.x(), y = slot.y();
            boolean hover = mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16;
            graphics.renderOutline(x - 1, y - 1, 18, 18, hover ? 0xffffffff : edge);
        }
        for (var label : page.labels()) {
            drawLabel(graphics, label, contrast ? 0xffffffff : label.heading() ? 0xffc6c4ff : EngineeringMarks.SILVER);
        }
    }
}
