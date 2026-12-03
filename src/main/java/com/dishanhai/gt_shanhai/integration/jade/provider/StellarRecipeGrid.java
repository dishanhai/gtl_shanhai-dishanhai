package com.dishanhai.gt_shanhai.integration.jade.provider;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ingredient.IntProviderIngredient;
import com.gregtechceu.gtceu.utils.GTUtil;
import com.lowdragmc.lowdraglib.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.math.BigInteger;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Indexed views of the synced recipe definition. Only the current page resolves icons or measures text. */
final class StellarRecipeGrid {
    static final int CELL_HEIGHT = 19;
    private static final String KEY = "gt_shanhai.star_lifter.jade.";
    private static final int INK = 0xffe2eef6, MUTED = 0xff9bb4c8;

    interface Entries {
        int itemCount();
        int fluidCount();
        default int size() { return itemCount() + fluidCount(); }
        Cell cell(int index, boolean detailed, Font font, int textWidth, NumberFormat numbers);
    }

    record Definition(List<Content> items, List<Content> tickItems, List<Content> fluids, List<Content> tickFluids) implements Entries {
        @Override public int itemCount() { return items.size() + tickItems.size(); }
        @Override public int fluidCount() { return fluids.size() + tickFluids.size(); }

        @Override
        public Cell cell(int index, boolean detailed, Font font, int textWidth, NumberFormat numbers) {
            boolean tick;
            Content entry;
            if (index < items.size()) {
                entry = items.get(index);
                tick = false;
            } else if ((index -= items.size()) < tickItems.size()) {
                entry = tickItems.get(index);
                tick = true;
            } else if ((index -= tickItems.size()) < fluids.size()) {
                entry = fluids.get(index);
                tick = false;
            } else {
                entry = tickFluids.get(index - fluids.size());
                tick = true;
            }
            ItemStack item = ItemStack.EMPTY;
            FluidStack fluid = FluidStack.empty();
            Component name;
            String count;
            if (entry.content instanceof FluidIngredient ingredient) {
                var stacks = ingredient.getStacks();
                if (stacks.length > 0) fluid = stacks[0];
                name = fluid.isEmpty() ? Component.translatable(KEY + "recipe_variant") : fluid.getDisplayName();
                count = numbers.format(ingredient.getAmount()) + " mB";
            } else {
                var ingredient = (Ingredient) entry.content;
                var stacks = ingredient.getItems();
                if (stacks.length > 0) item = stacks[0];
                name = stacks.length == 1 ? item.getHoverName()
                        : Component.translatable(KEY + "recipe_alternatives", stacks.length);
                if (ingredient instanceof IntProviderIngredient range) {
                    var provider = range.getCountProvider();
                    count = numbers.format(provider.getMinValue()) + "–" + numbers.format(provider.getMaxValue());
                } else {
                    count = "×" + numbers.format(item.getCount());
                }
            }
            if (tick) count += "/t";
            if (detailed && entry.maxChance > 0 && entry.chance < entry.maxChance) {
                count += " · " + entry.chance + "/" + entry.maxChance;
            }
            return cellWithText(font, textWidth, item, fluid, name, count);
        }
    }

    record Batch(ListTag items, ListTag fluids) implements Entries {
        @Override public int itemCount() { return items.size(); }
        @Override public int fluidCount() { return fluids.size(); }

        @Override
        public Cell cell(int index, boolean detailed, Font font, int textWidth, NumberFormat numbers) {
            if (index < items.size()) {
                var payload = items.getCompound(index);
                // GTL can encode Count as a long. The icon needs a single item even for very large batches.
                long amount = payload.getLong("Count");
                var icon = payload.copy();
                icon.putInt("Count", 1);
                var item = GTUtil.loadItemStack(icon);
                return cellWithText(font, textWidth, item, FluidStack.empty(), item.getHoverName(), "×" + numbers.format(amount));
            }
            var fluid = FluidStack.loadFromTag(fluids.getCompound(index - items.size()));
            return cellWithText(font, textWidth, ItemStack.EMPTY, fluid, fluid.getDisplayName(), numbers.format(fluid.getAmount()) + " mB");
        }
    }

    record Settled(List<Map.Entry<AEKey, BigInteger>> items,
                   List<Map.Entry<AEKey, BigInteger>> fluids) implements Entries {
        Settled(Map<AEKey, BigInteger> outputs) {
            this(outputs.entrySet().stream().filter(entry -> entry.getKey() instanceof AEItemKey).toList(),
                    outputs.entrySet().stream().filter(entry -> entry.getKey() instanceof AEFluidKey).toList());
        }

        @Override public int itemCount() { return items.size(); }
        @Override public int fluidCount() { return fluids.size(); }

        @Override
        public Cell cell(int index, boolean detailed, Font font, int textWidth, NumberFormat numbers) {
            if (index < items.size()) {
                var entry = items.get(index);
                var item = ((AEItemKey) entry.getKey()).toStack(1);
                return cellWithText(font, textWidth, item, FluidStack.empty(), item.getHoverName(),
                        "×" + numbers.format(entry.getValue()));
            }
            var entry = fluids.get(index - items.size());
            var stack = ((AEFluidKey) entry.getKey()).toStack(1);
            var fluid = FluidStack.create(stack.getFluid(), 1, stack.getTag());
            return cellWithText(font, textWidth, ItemStack.EMPTY, fluid, fluid.getDisplayName(),
                    numbers.format(entry.getValue()) + " mB");
        }
    }

    private static Cell cellWithText(Font font, int width, ItemStack item, FluidStack fluid, Component name, String count) {
        float countScale = Math.min(1f, (float) width / Math.max(1, font.width(count)));
        return new Cell(item, fluid, fit(font, name, width), count, countScale, name.getString() + " " + count);
    }

    static Entries entries(GTRecipe recipe, boolean output) {
        return output ? new Definition(recipe.getOutputContents(ItemRecipeCapability.CAP),
                recipe.getTickOutputContents(ItemRecipeCapability.CAP), recipe.getOutputContents(FluidRecipeCapability.CAP),
                recipe.getTickOutputContents(FluidRecipeCapability.CAP))
                : new Definition(recipe.getInputContents(ItemRecipeCapability.CAP), recipe.getTickInputContents(ItemRecipeCapability.CAP),
                recipe.getInputContents(FluidRecipeCapability.CAP), recipe.getTickInputContents(FluidRecipeCapability.CAP));
    }

    static Cell[] page(Entries entries, int first, int count, int cellWidth, boolean detailed, Font font, Locale locale,
                       boolean summary) {
        var cells = new Cell[count];
        var format = detailed ? NumberFormat.getIntegerInstance(locale)
                : NumberFormat.getCompactNumberInstance(Locale.ROOT, NumberFormat.Style.SHORT);
        if (!detailed) format.setMaximumFractionDigits(2);
        for (int i = 0; i < count; i++) {
            int index = first + i;
            // Reserve one slot for fluid when the item list fills the entire summary.
            if (summary && i == count - 1 && count > 1 && index < entries.itemCount() && entries.fluidCount() > 0) {
                index = entries.itemCount();
            }
            cells[i] = entries.cell(index, detailed, font, cellWidth - 20, format);
        }
        return cells;
    }

    private static String fit(Font font, Component value, int width) {
        String text = value.getString();
        return font.width(text) <= width ? text : font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    record Cell(ItemStack item, FluidStack fluid, String name, String count, float countScale, String narration) {
        void render(GuiGraphics gui, Font font, int x, int y) {
            if (!item.isEmpty()) gui.renderItem(item, x, y);
            if (!fluid.isEmpty()) DrawerHelper.drawFluidForGui(gui, fluid, fluid.getAmount(), x, y, 16, 16);
            gui.drawString(font, name, x + 18, y, INK, false);
            if (countScale >= 1) {
                gui.drawString(font, count, x + 18, y + 9, MUTED, false);
            } else {
                var pose = gui.pose();
                pose.pushPose();
                try {
                    pose.translate(x + 18, y + 9, 0);
                    pose.scale(countScale, countScale, 1);
                    gui.drawString(font, count, 0, 0, MUTED, false);
                } finally {
                    pose.popPose();
                }
            }
        }
    }
}
