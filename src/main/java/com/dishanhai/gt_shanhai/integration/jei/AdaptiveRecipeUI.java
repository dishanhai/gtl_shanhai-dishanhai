package com.dishanhai.gt_shanhai.integration.jei;

// Author: dishanhai

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarBatchReceipt;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarPlasmaSpectrum;
import com.google.common.collect.HashBasedTable;
import com.google.common.collect.ImmutableTable;
import com.google.common.collect.Table;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.gregtechceu.gtceu.api.recipe.ui.GTRecipeTypeUI;
import com.gregtechceu.gtceu.common.recipe.condition.ResearchCondition;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.lowdragmc.lowdraglib.gui.texture.ColorRectTexture;
import com.lowdragmc.lowdraglib.gui.texture.ProgressTexture;
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.ProgressWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.TankWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.util.Mth;
import net.minecraft.world.item.crafting.Ingredient;

import java.math.BigInteger;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Fills the two I/O regions declared by an RTUI, keeping each ingredient registered with JEI. */
public final class AdaptiveRecipeUI {
    static final String TEXT = "gt_shanhai.adaptive_recipe_ui.";
    private static final String CARD = "shanhai_adaptive_recipe";
    private static final String INPUTS = "adaptive_inputs";
    private static final String OUTPUTS = "adaptive_outputs";
    private static final int SLOT_SIZE = 18;
    private static final int SCROLLBAR_WIDTH = 4;
    private static final int HEADING_HEIGHT = 11;

    private AdaptiveRecipeUI() {}

    public static void populate(GTRecipe recipe, Table<IO, RecipeCapability<?>, List<Content>> contents,
                                WidgetGroup card) {
        Widget inputs = child(card, INPUTS);
        Widget outputs = child(card, OUTPUTS);
        if (inputs == null && outputs == null) return;
        boolean centered = "adaptive_centered".equals(card.getId());
        card.setId(CARD);
        if (inputs != null) populatePane(recipe, contents, card, inputs, IO.IN);
        if (outputs != null) populatePane(recipe, contents, card, outputs, IO.OUT);
        if (centered && inputs != null && outputs != null) centerPanes(card, inputs, outputs);
        if (StellarPlasmaSpectrum.ID.equals(recipe.id) && inputs != null && outputs != null
                && recipe.getOutputContents(FluidRecipeCapability.CAP).size() == 35) {
            spectrumStages(recipe, card);
        }
    }

    /** Keep all products searchable in one JEI recipe. GT's own amounts and power describe the full batch. */
    private static void spectrumStages(GTRecipe recipe, WidgetGroup card) {
        var in = (WidgetGroup) child(card, INPUTS);
        var out = (WidgetGroup) child(card, OUTPUTS);
        if (in == null || out == null) return;
        var groups = StellarPlasmaSpectrum.Group.values();
        int[] totals = new int[groups.length];
        var products = recipe.getOutputContents(FluidRecipeCapability.CAP);
        var slots = out.getWidgetsByType(TankWidget.class);
        for (int i = 0; i < Math.min(products.size(), slots.size()); i++) {
            var variants = FluidRecipeCapability.CAP.of(products.get(i).content).getStacks();
            if (variants.length != 1) continue;
            var group = StellarPlasmaSpectrum.firstStage(BuiltInRegistries.FLUID.getKey(variants[0].getFluid()));
            for (int n = group.ordinal(); n < totals.length; n++) totals[n]++;
            slots.get(i).setHoverTooltips(Component.translatable(TEXT + "spectrum.unlock", group.stageName()));
        }
        var fluids = recipe.getInputContents(FluidRecipeCapability.CAP);
        var tanks = in.getWidgetsByType(TankWidget.class);
        for (int i = 0; i < Math.min(fluids.size(), tanks.size()); i++) {
            var raw = FluidRecipeCapability.CAP.of(fluids.get(i).content);
            var variants = raw.getStacks();
            if (variants.length != 1 || !StellarPlasmaSpectrum.RAW.equals(BuiltInRegistries.FLUID.getKey(variants[0].getFluid()))) continue;
            var details = new ArrayList<Component>();
            int y = in.getSizeHeight() + 3;
            for (var group : groups) {
                var amount = group.requiredRaw(raw.getAmount());
                var seconds = java.math.BigDecimal.valueOf(group.duration(recipe.duration))
                        .divide(java.math.BigDecimal.valueOf(20)).stripTrailingZeros().toPlainString();
                var detail = Component.translatable(TEXT + "spectrum.batch", group.stageName(), totals[group.ordinal()],
                        amount, seconds, group.power(RecipeHelper.getInputEUt(recipe)));
                details.add(detail);
                var values = List.of(group.stageName(), compactAmount(BigInteger.valueOf(amount), true),
                        seconds + "s", "×" + totals[group.ordinal()]);
                int[] columns = {0, 20, 48, 68};
                for (int column = 0; column < columns.length; column++) {
                    int x = columns[column];
                    in.addWidget(new LabelWidget(x, y, Component.literal(values.get(column)))
                            .setTextColor(x == 0 ? 0xfff2d79c : 0xffdce6ef).setDropShadow(true).setHoverTooltips(detail));
                }
                y += 10;
            }
            in.setSize(in.getSizeWidth(), y);
            tanks.get(i).setHoverTooltips(details.toArray(Component[]::new));
            break;
        }
    }

    /** The mixed intake spans two rows. Centre each pane on the same transfer axis. */
    static void centerPanes(WidgetGroup card, Widget inputs, Widget outputs) {
        var in = child(card, INPUTS);
        var out = child(card, OUTPUTS);
        if (in == null || out == null) return;
        in.addSelfPosition(0, Math.max(0, inputs.getSizeHeight() - in.getSizeHeight()) / 2);
        out.addSelfPosition(0, Math.max(0, outputs.getSizeHeight() - out.getSizeHeight()) / 2);
        var progress = child(card, "progress");
        if (progress != null) progress.setSelfPositionY((card.getSizeHeight() - progress.getSizeHeight()) / 2);
    }

    /** The machine terminal supplies the outer scrolling viewport and the collection core. */
    public static WidgetGroup terminalResources(GTRecipe recipe, int width, boolean showItems, boolean showFluids) {
        int paneWidth = (width - 16) / 2;
        var resources = new WidgetGroup(0, 0, width, 0);
        var contents = HashBasedTable.<IO, RecipeCapability<?>, List<Content>>create();
        for (var io : List.of(IO.IN, IO.OUT)) {
            int x = io == IO.IN ? 0 : width - paneWidth;
            int columns = Math.max(1, (paneWidth - SCROLLBAR_WIDTH) / SLOT_SIZE);
            var items = showItems ? combinedContents(recipe, io, ItemRecipeCapability.CAP) : List.<Content>of();
            var fluids = showFluids ? combinedContents(recipe, io, FluidRecipeCapability.CAP) : List.<Content>of();
            int itemHeight = sectionHeight(items.size(), columns), fluidHeight = sectionHeight(fluids.size(), columns);
            if (itemHeight + fluidHeight == 0) continue;
            String direction = io == IO.IN ? "_in" : "_out";
            var pane = new WidgetGroup(x, 0, paneWidth, itemHeight + fluidHeight);
            resources.setSize(width, Math.max(resources.getSizeHeight(), pane.getSizeHeight()));
            addSection(recipe, contents, pane, io, ItemRecipeCapability.CAP, items, items.size(), columns, 0,
                    itemHeight, "item" + direction, 0xffefc686, List.of(), true);
            addSection(recipe, contents, pane, io, FluidRecipeCapability.CAP, fluids, fluids.size(), columns, itemHeight,
                    fluidHeight, "fluid" + direction, 0xff80dbe9, List.of(), true);
            resources.addWidget(pane);
        }
        return resources;
    }

    static boolean hasAdaptiveCard(Widget widget) {
        return widget instanceof WidgetGroup root && child(root, CARD) instanceof WidgetGroup;
    }

    static Rect2i[] previewPanes(WidgetGroup root) {
        var card = (WidgetGroup) child(root, CARD);
        var panes = new ArrayList<Rect2i>(2);
        for (Widget pane : card.widgets) {
            if (INPUTS.equals(pane.getId()) || OUTPUTS.equals(pane.getId())) panes.add(new Rect2i(
                    pane.getPositionX(), pane.getPositionY(), pane.getSizeWidth(), pane.getSizeHeight()));
        }
        return panes.toArray(Rect2i[]::new);
    }

    static void expand(WidgetGroup root, GTRecipe recipe, int width, int height, int headerHeight,
                       StellarBatchReceipt receipt) {
        var card = (WidgetGroup) child(root, CARD);
        var inputs = child(card, INPUTS);
        var outputs = child(card, OUTPUTS);
        var progress = child(card, "progress");
        int oldWidth = root.getSizeWidth();
        int contentGrowth = height - root.getSizeHeight() - headerHeight;
        int contentHeight = card.getSizeHeight() + contentGrowth;
        int margin = 10;
        int inputWidth = Math.min(130, Math.max(62, width / 5));
        int gap = progress == null ? 12 : progress.getSizeWidth() + 16;
        int outputsX = inputs == null ? margin : margin + inputWidth + gap;
        int paneHeight = contentHeight - 2 * margin;
        root.setSelfPosition(0, 0);
        root.setSize(width, height);
        card.setSelfPosition(0, headerHeight);
        card.setSize(width, contentHeight);
        for (Widget footer : List.copyOf(root.widgets)) {
            if (footer == card) continue;
            if (receipt != null) {
                root.removeWidget(footer);
                continue;
            }
            if (footer.getSelfPositionX() >= oldWidth / 2) footer.addSelfPosition(width - oldWidth, 0);
            footer.addSelfPosition(0, contentGrowth + headerHeight);
        }
        if (progress != null) {
            int progressX = inputs == null || outputs == null ? width - margin - progress.getSizeWidth() : margin + inputWidth + 8;
            int firstSlotCenterY = margin + HEADING_HEIGHT + SLOT_SIZE / 2;
            progress.setSelfPosition(progressX, firstSlotCenterY - progress.getSizeHeight() / 2);
        }
        var contents = HashBasedTable.<IO, RecipeCapability<?>, List<Content>>create();
        // The fullscreen rebuild runs after GTRecipeWidget.addSlots, so it must restore GT's
        // own content overlays (8,192 mB -> 8.2 B). Settled batches supply their own amounts.
        boolean restoreOverlays = receipt == null && millennium(recipe);
        if (inputs != null) {
            card.removeWidget(inputs);
            int availableWidth = outputs == null ? width - 2 * margin - gap : inputWidth;
            addPane(recipe, contents, card, new Widget(margin, margin, availableWidth, paneHeight).setId(INPUTS),
                    IO.IN, receipt, restoreOverlays);
        }
        if (outputs != null) {
            card.removeWidget(outputs);
            int availableWidth = width - margin - outputsX - (inputs == null && progress != null ? gap : 0);
            addPane(recipe, contents, card, new Widget(outputsX, margin, availableWidth, paneHeight).setId(OUTPUTS),
                    IO.OUT, receipt, restoreOverlays);
        }
    }

    private static boolean millennium(GTRecipe recipe) {
        return recipe.recipeType == DShanhaiRecipeTypes.MILLENNIUM_GENERATION
                || recipe.recipeType == DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS;
    }

    private static Widget child(WidgetGroup group, String id) {
        for (Widget child : group.widgets) {
            if (id.equals(child.getId())) return child;
        }
        return null;
    }

    private static void populatePane(GTRecipe recipe, Table<IO, RecipeCapability<?>, List<Content>> contents,
                                     WidgetGroup card, Widget anchor, IO io) {
        card.removeWidget(anchor);
        addPane(recipe, contents, card, anchor, io, null, false);
    }

    private static void addPane(GTRecipe recipe, Table<IO, RecipeCapability<?>, List<Content>> contents,
                                WidgetGroup card, Widget anchor, IO io, StellarBatchReceipt receipt, boolean restoreOverlays) {
        var items = combinedContents(recipe, io, ItemRecipeCapability.CAP);
        var fluids = combinedContents(recipe, io, FluidRecipeCapability.CAP);
        List<BigInteger> itemAmounts = List.of(), fluidAmounts = List.of();
        if (receipt != null) {
            var amounts = io == IO.IN ? receipt.inputs() : receipt.outputs();
            var itemSlots = new ArrayList<Content>();
            var counts = new ArrayList<BigInteger>();
            if (io == IO.IN) {
                for (var catalyst : items) {
                    if (catalyst.chance == 0) {
                        itemSlots.add(catalyst);
                        counts.add(null);
                    }
                }
            }
            var fluidSlots = new ArrayList<Content>();
            var volumes = new ArrayList<BigInteger>();
            for (var entry : amounts.entrySet()) {
                if (entry.getKey() instanceof AEItemKey item) {
                    itemSlots.add(new Content(Ingredient.of(item.toStack(1)), 1, 1, 0, null, null));
                    counts.add(entry.getValue());
                } else if (entry.getKey() instanceof AEFluidKey key) {
                    var fluid = key.toStack(1);
                    fluidSlots.add(new Content(FluidIngredient.of(FluidStack.create(fluid.getFluid(), 1, fluid.getTag())),
                            1, 1, 0, null, null));
                    volumes.add(entry.getValue());
                }
            }
            items = itemSlots;
            fluids = fluidSlots;
            itemAmounts = counts;
            fluidAmounts = volumes;
        }
        boolean research = io == IO.IN && recipe.recipeType.isHasResearchSlot() && ConfigHolder.INSTANCE.machines.enableResearch
                && recipe.conditions.stream().anyMatch(ResearchCondition.class::isInstance);
        int itemSlots = items.size() + (research ? 1 : 0);
        if (itemSlots == 0 && fluids.isEmpty()) {
            if (io == IO.OUT && recipe.recipeType == DShanhaiRecipeTypes.MILLENNIUM_GENERATION) {
                addGenerationOutput(card, anchor, recipe);
            }
            return;
        }

        int columns = Math.max(1, (anchor.getSizeWidth() - SCROLLBAR_WIDTH) / SLOT_SIZE);
        int itemHeight = sectionHeight(itemSlots, columns);
        int fluidHeight = sectionHeight(fluids.size(), columns);
        int available = anchor.getSizeHeight();
        int itemViewport = Math.min(itemHeight, available);
        if (itemHeight > 0 && fluidHeight > 0 && itemHeight + fluidHeight > available) {
            int rows = (available - 2 * HEADING_HEIGHT) / SLOT_SIZE;
            int itemRows = Math.max(1, Math.min(rows - 1, Math.ceilDiv(rows * 2, 3)));
            int preferred = HEADING_HEIGHT + itemRows * SLOT_SIZE;
            itemViewport = Math.min(itemHeight, Math.max(preferred, available - fluidHeight));
        }
        int fluidViewport = Math.min(fluidHeight, available - itemViewport);
        var pane = new WidgetGroup(anchor.getSelfPosition().x, anchor.getSelfPosition().y,
                anchor.getSizeWidth(), itemViewport + fluidViewport);
        pane.setId(anchor.getId());
        card.addWidget(pane);

        String direction = io == IO.IN ? "_in" : "_out";
        addSection(recipe, contents, pane, io, ItemRecipeCapability.CAP, items, itemSlots, columns, 0, itemViewport,
                "item" + direction, 0xfff2d79c, itemAmounts, restoreOverlays);
        addSection(recipe, contents, pane, io, FluidRecipeCapability.CAP, fluids, fluids.size(), columns,
                itemViewport, fluidViewport, "fluid" + direction, 0xffa5eafa, fluidAmounts, restoreOverlays);
    }

    /** Show the recipe's EU rate or the minimum CWU rating at the compute unlock, never a fake ingredient. */
    private static void addGenerationOutput(WidgetGroup card, Widget anchor, GTRecipe recipe) {
        long power = RecipeHelper.getOutputEUt(recipe);
        boolean compute = power == 0 && MillenniumControllerMachine.isCompute(recipe.id);
        var fuel = power == 0 && !compute ? MillenniumFuel.standardRecipe(recipe) : null;
        boolean wireless = fuel != null && fuel.wireless();
        if (!compute && !wireless && power <= 0) return;
        var pane = new WidgetGroup(anchor.getSelfPositionX(), anchor.getSelfPositionY(),
                anchor.getSizeWidth(), HEADING_HEIGHT + SLOT_SIZE);
        pane.setId(OUTPUTS);
        long rate = compute ? MillenniumTech.before("c1").research("c1").cwu(false) : power;
        String prefix = compute ? "≥" : "";
        String units = compute ? "gt_shanhai.millennium.ui.work.cwu" : "gt_shanhai.millennium.ui.work.eut";
        var heading = Component.translatable(wireless ? "gt_shanhai.production.wirelessGrid"
                : compute ? "gt_shanhai.millennium.compute.output"
                : "gt_shanhai.millennium.ui.work.generated");
        var exact = Component.translatable(units, wireless ? MillenniumFuel.format(fuel.rate("standard"))
                : prefix + NumberFormat.getIntegerInstance(Locale.ROOT).format(rate));
        var value = wireless || Minecraft.getInstance().font.width(exact) + 4 <= pane.getSizeWidth() ? exact :
                Component.translatable(units, prefix + compactAmount(BigInteger.valueOf(rate), false));
        pane.addWidget(new LabelWidget(4, 0, heading).setTextColor(0xfff2d79c).setDropShadow(true));
        pane.addWidget(new LabelWidget(4, HEADING_HEIGHT + 4, value).setTextColor(0xffffe0a6).setDropShadow(true)
                .setHoverTooltips(exact, Component.translatable(wireless ? "gt_shanhai.production.wirelessOwner"
                        : compute ? "gt_shanhai.millennium.ui.work.compute_note"
                        : "gt_shanhai.millennium.ui.work.power_note")));
        card.addWidget(pane);
    }

    public static List<Content> combinedContents(GTRecipe recipe, IO io, RecipeCapability<?> capability) {
        var normal = io == IO.IN ? recipe.getInputContents(capability) : recipe.getOutputContents(capability);
        var recurring = (io == IO.IN ? recipe.tickInputs : recipe.tickOutputs).getOrDefault(capability, List.of());
        if (recurring.isEmpty()) return normal;
        var merged = new ArrayList<Content>(normal.size() + recurring.size());
        merged.addAll(normal);
        merged.addAll(recurring);
        return merged;
    }

    static int sectionHeight(int count, int columns) {
        return count == 0 ? 0 : HEADING_HEIGHT + Math.ceilDiv(count, columns) * SLOT_SIZE;
    }

    private static void addSection(GTRecipe recipe, Table<IO, RecipeCapability<?>, List<Content>> contents,
                                   WidgetGroup pane, IO io, RecipeCapability<?> capability, List<Content> entries,
                                   int totalSlots, int columns, int y, int height, String heading, int color,
                                   List<BigInteger> amounts, boolean standalone) {
        if (totalSlots == 0) return;
        contents.put(io, capability, entries);
        var storage = capability.createXEIContainer(capability.createXEIContainerContents(entries, recipe, io));
        var holder = new GTRecipeTypeUI.RecipeHolder(ProgressWidget.JEIProgress,
                ImmutableTable.of(io, capability, storage), recipe.data, recipe.conditions, false, false);
        int fixedSlots = (io == IO.IN ? recipe.getInputContents(capability) : recipe.getOutputContents(capability)).size();
        pane.addWidget(new LabelWidget(0, y, Component.translatable(TEXT + heading))
                .setTextColor(color).setDropShadow(true));
        int bodyHeight = ((height - HEADING_HEIGHT) / SLOT_SIZE) * SLOT_SIZE;
        int bodyY = y + HEADING_HEIGHT;
        WidgetGroup body;
        int overflow = sectionHeight(totalSlots, columns) - HEADING_HEIGHT - bodyHeight;
        if (overflow > 0) {
            var scroll = new ScrollViewport(bodyY, pane.getSizeWidth(), bodyHeight, overflow);
            scroll.setYScrollBarWidth(SCROLLBAR_WIDTH)
                    .setYBarStyle(new ColorRectTexture(0x70445a70), new ColorRectTexture(0xff86a9c2));
            body = scroll;
        } else {
            body = new WidgetGroup(0, bodyY, pane.getSizeWidth(), bodyHeight);
        }
        body.setId("adaptive_" + heading);
        pane.addWidget(body);
        for (int start = 0; start < totalSlots; start += columns) {
            int slots = Math.min(columns, totalSlots - start);
            var row = new WidgetGroup(0, (start / columns) * SLOT_SIZE, slots * SLOT_SIZE, SLOT_SIZE);
            for (int column = 0; column < slots; column++) {
                int index = start + column;
                var amount = index < amounts.size() ? amounts.get(index) : null;
                Widget slot = capability == ItemRecipeCapability.CAP ? new ItemSlot(body, amount) : fluidSlot(body, amount);
                slot.setId(capability.slotName(io, index));
                slot.setSelfPosition(column * SLOT_SIZE, 0);
                var entry = standalone && index < entries.size() ? entries.get(index) : null;
                capability.applyWidgetInfo(slot, index, true, io, holder, recipe.recipeType, recipe, entry, storage);
                if (entry != null) slot.setOverlay(entry.createOverlay(index >= fixedSlots));
                if (slot instanceof TankWidget tank && millennium(recipe)) tank.setShowAmount(false);
                if (amount != null) {
                    var number = NumberFormat.getIntegerInstance().format(amount);
                    if (slot instanceof ItemSlot item) {
                        item.setOnAddedTooltips((widget, tooltips) -> tooltips.add(Component.literal("×" + number)));
                    } else if (slot instanceof TankWidget tank) {
                        tank.setShowAmount(false);
                        tank.setOnAddedTooltips((widget, tooltips) -> tooltips.add(Component.literal(number + " mB")));
                    }
                }
                row.addWidget(slot);
            }
            body.addWidget(row);
        }
    }

    private static TankWidget fluidSlot(WidgetGroup pane, BigInteger amount) {
        var label = compactAmount(amount, true);
        var slot = new TankWidget() {
            @Override
            public boolean isMouseOverElement(double x, double y) {
                return inside(pane, x, y) && super.isMouseOverElement(x, y);
            }

            @Override
            public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                super.drawInBackground(graphics, mouseX, mouseY, partialTick);
                drawAmount(this, graphics, label);
            }
        };
        slot.initTemplate();
        slot.setFillDirection(ProgressTexture.FillDirection.ALWAYS_FULL);
        slot.setBackground(GuiTextures.FLUID_SLOT);
        return slot;
    }

    private static boolean inside(WidgetGroup pane, double x, double y) {
        return Widget.isMouseOver(pane.getPositionX(), pane.getPositionY(), pane.getSizeWidth(), pane.getSizeHeight(), x, y);
    }

    public static boolean usesCompactCount(Widget widget) {
        return widget instanceof ItemSlot;
    }

    private static String compactAmount(BigInteger amount, boolean fluid) {
        if (amount == null) return null;
        var display = fluid ? new java.math.BigDecimal(amount, 3) : amount;
        var format = NumberFormat.getCompactNumberInstance(Locale.ROOT, NumberFormat.Style.SHORT);
        format.setMaximumFractionDigits(1);
        String formatted = amount.bitLength() > 50 ? new java.text.DecimalFormat("0.0E0").format(display) : format.format(display);
        return fluid ? formatted + "B" : formatted;
    }

    private static void drawAmount(Widget slot, GuiGraphics graphics, String label) {
        if (label == null) return;
        var font = Minecraft.getInstance().font;
        int width = font.width(label);
        float scale = Math.min(.75f, 16f / Math.max(1, width));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(slot.getPositionX() + 17 - width * scale, slot.getPositionY() + 17 - font.lineHeight * scale, 200);
        pose.scale(scale, scale, 1);
        graphics.drawString(font, label, 0, 0, 0xffffffff);
        pose.popPose();
    }

    private static final class ItemSlot extends SlotWidget {
        private final WidgetGroup pane;
        private final String amount;

        ItemSlot(WidgetGroup pane, BigInteger amount) {
            this.pane = pane;
            this.amount = compactAmount(amount, false);
            initTemplate();
            setBackgroundTexture(GuiTextures.SLOT);
        }

        @Override
        public boolean isMouseOverElement(double x, double y) {
            return inside(pane, x, y) && super.isMouseOverElement(x, y);
        }

        @Override
        public void drawInBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            super.drawInBackground(graphics, mouseX, mouseY, partialTick);
            drawAmount(this, graphics, amount);
        }
    }

    static final class ScrollViewport extends DraggableScrollableWidgetGroup {
        private final int overflow;

        ScrollViewport(int y, int width, int height, int overflow) {
            super(0, y, width, height);
            this.overflow = overflow;
        }

        @Override
        public boolean mouseWheelMove(double x, double y, double delta) {
            if (delta == 0 || !inside(this, x, y)) return false;
            int step = delta > 0 ? -SLOT_SIZE : SLOT_SIZE;
            setScrollYOffset(Mth.clamp(getScrollYOffset() + step, 0, overflow));
            return true;
        }

        @Override
        public boolean mouseReleased(double x, double y, int button) {
            boolean handled = super.mouseReleased(x, y, button);
            if (handled) setScrollYOffset((getScrollYOffset() + SLOT_SIZE / 2) / SLOT_SIZE * SLOT_SIZE);
            return handled;
        }
    }
}
