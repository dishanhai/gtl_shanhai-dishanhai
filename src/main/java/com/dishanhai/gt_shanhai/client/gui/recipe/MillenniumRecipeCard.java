package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech;
import com.dishanhai.gt_shanhai.common.recipe.MillenniumFusionRecipes;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.ingredient.FluidIngredient;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.widget.LabelWidget;
import com.lowdragmc.lowdraglib.gui.widget.ProgressWidget;
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget;
import com.lowdragmc.lowdraglib.gui.widget.TankWidget;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.jei.IngredientIO;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.crafting.Ingredient;
import org.joml.Matrix4f;

import java.math.BigInteger;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeScene.opacity;
import static com.dishanhai.gt_shanhai.client.gui.terminal.ProductionDeskKt.count;
import static com.dishanhai.gt_shanhai.client.gui.terminal.ProductionDeskKt.gateText;

/** One compact instrument per recipe. JEI still owns the actual slots and their tooltips. */
public final class MillenniumRecipeCard implements IGuiTexture {
    private static final int HEADER = 26;
    private static final int FOOTER = 19;
    private static final int TRANSFER_X = 75;
    private static final int METER_X = 94;
    private static final int ICE = 0xff94e4ff;
    private static final String WORK = "gt_shanhai.millennium.ui.work.";
    private static final String PLAN = "gt_shanhai.production.";
    private final boolean generator;
    private final boolean computation;
    private final int accent;
    private final Component title;
    private final MillenniumFuel fuel;
    private FormattedCharSequence heading;
    private FormattedCharSequence gate, destination, rate, capacity, total, intake;
    private int clockX;
    private int outputX;

    private MillenniumRecipeCard(EngineeringRecipeTheme theme, GTRecipe recipe) {
        generator = theme.scene() == EngineeringRecipeTheme.MILLENNIUM_GENERATION;
        accent = theme.accent();
        title = material(recipe, generator, theme.classification());
        fuel = generator ? MillenniumFuel.standardRecipe(recipe) : null;
        computation = generator && MillenniumControllerMachine.isCompute(recipe.id);
    }

    private boolean instrument() { return fuel != null || computation; }

    private static Component material(GTRecipe recipe, boolean generator, Component fallback) {
        var items = generator ? recipe.getInputContents(ItemRecipeCapability.CAP)
                : recipe.getOutputContents(ItemRecipeCapability.CAP);
        if (items.size() == 1 && items.getFirst().content instanceof Ingredient ingredient) {
            var stacks = ingredient.getItems();
            if (stacks.length == 1) return stacks[0].getHoverName();
        }
        var fluids = generator ? recipe.getInputContents(FluidRecipeCapability.CAP)
                : recipe.getOutputContents(FluidRecipeCapability.CAP);
        if ((fluids.size() == 1 || !generator && !fluids.isEmpty() && MillenniumFusionRecipes.isBatch(recipe))
                && fluids.getFirst().content instanceof FluidIngredient ingredient) {
            var stacks = ingredient.getStacks();
            if (stacks.length == 1) return stacks[0].getDisplayName();
        }
        return fallback;
    }

    static boolean attach(EngineeringRecipeTheme theme, GTRecipe recipe, WidgetGroup root) {
        if (root.getBackgroundTexture() instanceof MillenniumRecipeCard) return true;
        if (root.widgets.isEmpty() || !(root.widgets.getFirst() instanceof WidgetGroup card)
                || !"shanhai_adaptive_recipe".equals(card.getId()) || RecipeHelper.getInputEUt(recipe) > 0
                || !recipe.conditions.isEmpty() || root.getSizeHeight() < card.getSizeHeight() + HEADER) return false;
        var skin = new MillenniumRecipeCard(theme, recipe);
        root.setBackground(skin);
        int footer = skin.instrument() ? FOOTER : 0;
        card.setSelfPositionY(HEADER + (root.getSizeHeight() - HEADER - footer - card.getSizeHeight()) / 2);
        card.setBackground(IGuiTexture.EMPTY);
        for (var child : card.widgets) {
            if (child instanceof ProgressWidget progress && "progress".equals(progress.getId())) {
                progress.setSelfPositionX((skin.instrument() ? TRANSFER_X : card.getSizeWidth() / 2)
                        - progress.getSizeWidth() / 2);
                progress.setProgressTexture(new Transfer(progress, skin.accent, skin.generator));
            } else if (child instanceof WidgetGroup pane) {
                boolean output = "adaptive_outputs".equals(pane.getId());
                if (!output && !"adaptive_inputs".equals(pane.getId())) continue;
                if (output && skin.instrument()) {
                    // Keep the adaptive fallback for foreign recipes, but draw our two meters together.
                    pane.setVisible(false).setActive(false);
                    continue;
                }
                int axis = skin.instrument() ? 35 : output ? card.getSizeWidth() - (skin.generator ? 48 : 45) : 45;
                pane.setSelfPositionX(axis - pane.getSizeWidth() / 2);
                if (skin.instrument()) pane.addSelfPosition(0, -6);
                if (output) skin.outputX = axis;
                for (var part : pane.widgets) {
                    if (part instanceof LabelWidget label) {
                        label.setSelfPositionX((pane.getSizeWidth() - label.getSizeWidth()) / 2);
                        label.setDropShadow(false).setTextColor(output ? 0xff000000 | skin.accent : 0xffc9daee);
                    } else if (part instanceof WidgetGroup rows) {
                        for (Widget row : rows.widgets) {
                            row.setSelfPositionX((rows.getSizeWidth() - row.getSizeWidth()) / 2);
                        }
                    }
                }
                if (output && skin.generator) pane.addSelfPosition(0, -6);
            }
        }
        for (var widget : card.getWidgetsByType(Widget.class)) {
            if (widget instanceof SlotWidget slot) {
                slot.setBackgroundTexture(skin.rim(slot, slot.getIngredientIO(), false));
            } else if (widget instanceof TankWidget tank) {
                tank.setBackground(skin.rim(tank, tank.getIngredientIO(), true));
            } else continue;
            widget.setHoverTexture(IGuiTexture.EMPTY);
        }
        return true;
    }

    /** GT initializes these after building the template. Keep its formatting and hidden-duration semantics. */
    public void placeReadings(WidgetGroup root, List<LabelWidget> readings) {
        int width = root.getSizeWidth();
        int energyLines = generator && outputX > 0 && readings.size() >= 2 ? 2 : 0;
        if (instrument()) {
            energyLines = fuel != null && !fuel.wireless() ? Math.min(2, readings.size()) : 0;
            for (int i = 0; i < energyLines; i++) readings.get(readings.size() - 1 - i).setVisible(false).setActive(false);
            placeMeters(root);
        } else if (energyLines == 2) {
            var total = readings.get(readings.size() - 2);
            readings.getLast().setVisible(false).setActive(false);
            // Leave the developer's recipe-ID button (last 18 units) unobstructed.
            total.setSelfPosition(Math.min(outputX - total.getSizeWidth() / 2, width - 20 - total.getSizeWidth()),
                    (HEADER + root.getSizeHeight()) / 2 + 12);
            total.setTextColor(0xffc2d2e9).setDropShadow(false);
        }
        if (readings.size() > energyLines) {
            var duration = readings.getFirst();
            clockX = width - duration.getSizeWidth() - 25;
            duration.setSelfPosition(clockX + 14, 9);
            duration.setTextColor(0xffe3ecfa).setDropShadow(false);
        }
        var font = Minecraft.getInstance().font;
        int available = Math.max(1, (clockX == 0 ? width - 9 : clockX - 6) - 31);
        heading = EngineeringRecipeScene.fit(font, net.minecraft.locale.Language.getInstance(), title, available);
        if (font.width(title) > available) root.addWidget(new Widget(30, 6, available, 15).setHoverTooltips(title));
    }

    private static FormattedCharSequence fit(Component text, int width) {
        return EngineeringRecipeScene.fit(Minecraft.getInstance().font, net.minecraft.locale.Language.getInstance(), text, width);
    }

    private void placeMeters(WidgetGroup root) {
        int width = root.getSizeWidth(), bottom = root.getSizeHeight() - FOOTER;
        int span = width - METER_X - 6;
        var details = computation ? new Component[] {
                Component.translatable(PLAN + "computeGate", Component.translatable("gt_shanhai.millennium.ui.research.node.c1")),
                Component.translatable(PLAN + "computeCost"), Component.translatable(WORK + "compute_note")
        } : fuelReadings(fuel);
        var cwu = computation ? MillenniumTech.before("c1").research("c1").cwu(false) : fuel.minimumCwu();
        var reading = Component.translatable(PLAN + "cwuOutput", count(cwu));
        capacity = fit(reading, span);
        destination = fit(Component.translatable(computation ? "gt_shanhai.millennium.compute.output"
                : fuel.wireless() ? PLAN + "wirelessGrid" : WORK + "generated"), span);
        intake = fit(Component.translatable(!computation && fuel.rod() ? PLAN + "rodCount" : WORK + "fluid",
                count(computation ? 4096 : fuel.amount())), 64);
        if (!computation) {
            rate = fit(Component.translatable(WORK + "eut", MillenniumFuel.format(fuel.rate("standard"))), span);
            total = fit(Component.translatable("gtceu.recipe.total", compactBatch(fuel)), span);
        }
        gate = fit(details[0], width - 51);
        root.addWidget(new Widget(7, bottom, width - 27, FOOTER - 1).setHoverTooltips(details));
        int mid = (HEADER + bottom) / 2;
        root.addWidget(new Widget(METER_X, mid - 26, span, 26).setHoverTooltips(details));
        root.addWidget(new Widget(METER_X, mid, span, 26).setHoverTooltips(reading,
                Component.translatable(WORK + "compute_note"),
                computation ? details[0] : Component.translatable(PLAN + "cwuFactor", fuel.tier())));
    }

    private static String compactBatch(MillenniumFuel fuel) {
        if (fuel.wireless()) return batchEnergy(fuel);
        return java.math.BigDecimal.valueOf(fuel.power("standard") * fuel.ticks(), 9)
                .setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "G";
    }

    private static String batchEnergy(MillenniumFuel fuel) {
        return MillenniumFuel.format(fuel.rate("standard").multiply(BigInteger.valueOf(fuel.ticks())));
    }

    static Component[] fuelReadings(MillenniumFuel fuel) {
        var tips = new java.util.ArrayList<>(List.of(
                gateText(fuel),
                Component.translatable("gt_shanhai.production.fuelRate",
                        MillenniumFuel.format(fuel.rate("standard")), count(fuel.ticks())),
                Component.translatable("gt_shanhai.production.batchEU", batchEnergy(fuel)),
                Component.translatable("gt_shanhai.production.researchStandard",
                        fuel.researchWeight(), fuel.researchPoints("standard")),
                Component.translatable("gt_shanhai.production.researchCarry", MillenniumTech.UNITS_PER_POINT),
                Component.translatable(PLAN + "cwuFactor", fuel.tier()),
                Component.translatable(fuel.rod() ? PLAN + "rodInput" : fuel.wireless()
                        ? PLAN + "wirelessOwner" : WORK + "power_note")));
        if (fuel.wireless()) {
            if (fuel.rod()) tips.add(Component.translatable(PLAN + "wirelessOwner"));
            tips.add(Component.translatable(PLAN + "manualSteps"));
        }
        return tips.toArray(Component[]::new);
    }

    @Override
    public void draw(GuiGraphics g, int mx, int my, float x, float y, int width, int height) {
        var v = g.bufferSource().getBuffer(RenderType.gui());
        var m = g.pose().last().pose();
        float r = x + width, b = y + height, mid = y + (HEADER + height) * .5f;
        boolean contrast = UiPreferences.configured().highContrast();
        int edge = opacity(accent, contrast ? .98f : .48f);
        int base = contrast ? 0xff060c17 : 0xbc071221;
        int top = contrast ? 0xff142337 : generator ? 0xeb312627 : 0xe3192849;
        // Cut the two opposing corners along the slope of the map's orbital plane.
        quad(v,m,x,y+7,x,y+HEADER,r,y+HEADER,r,y,top);
        quad(v,m,x,y+7,r,y,x+7,y,x+7,y,top);
        quad(v,m,x,y+HEADER,x,b,r-7,b,r,y+HEADER,base);
        quad(v,m,r,y+HEADER,r-7,b,r,b-7,r,b-7,base);
        line(v,m,x,y+7,x+7,y,.95f,0xff000000 | accent);
        line(v,m,x+7,y,r,y,.55f,edge);
        line(v,m,x,y+7,x,b,.55f,edge);
        line(v,m,x,b,r-7,b,.55f,edge);
        line(v,m,r-7,b,r,b-7,.95f,0xff000000 | accent);
        line(v,m,r,b-7,r,y,.55f,edge);
        line(v,m,x,y+HEADER,r,y+HEADER,.55f,opacity(accent,.37f));
        line(v,m,x+7,y,x+33,y,1.05f,0xff000000 | accent);
        if (instrument()) {
            mid = y + (HEADER + height - FOOTER) * .5f;
            float foot = b - FOOTER;
            quad(v,m,x,foot,x,b,r-7,b,r-7,foot,opacity(accent, .055f));
            line(v,m,x,foot,r,foot,.55f,edge);
            if (!computation) {
                for (int i = 0; i < 4; i++) {
                    float px = x + 10 + i * 4;
                    line(v,m,px,foot+13,px+2,foot+6,2,opacity(accent, i < fuel.tier() ? 1 : .23f));
                }
                line(v,m,x+METER_X,mid,r-7,mid,.5f,opacity(0x91d9ff,.35f));
            }
        }
        float cx = x + (instrument() ? TRANSFER_X : width * .5f);
        for (int side = -1; side <= 1; side += 2) {
            float end = cx + side * (instrument() ? 17 : generator && side > 0 ? 18 : 29);
            line(v,m,cx + side*13,mid,end,mid,.6f,edge);
            line(v,m,end,mid-1.5f,end,mid+1.5f,.9f,edge);
        }
        // The SVG atlas uses an immediate batch. Finish this card's translucent fill first.
        g.flush();
        TerminalIcons.drawIfPresent(g, computation ? "millennium/c1" : generator ? "millennium/g2" : "millennium/s1",
                Math.round(x)+9, Math.round(y)+5, 16, 0xff000000 | accent);
        if (heading != null) g.drawString(Minecraft.getInstance().font, heading, Math.round(x)+30, Math.round(y)+9,
                0xff000000 | accent, false);
        if (clockX > 0) TerminalIcons.drawIfPresent(g, "millennium/clock", Math.round(x)+clockX,
                Math.round(y)+7, 12, 0xffb6c9e1);
        if (gate != null) {
            var font = Minecraft.getInstance().font;
            int left = Math.round(x), cy = Math.round(mid), axis = left + (width + METER_X - 6) / 2;
            int gold = 0xff000000 | accent;
            g.drawString(font, gate, left + (computation ? 10 : 30), Math.round(b)-14, computation ? ICE : gold, false);
            g.drawString(font, intake, left+35-font.width(intake)/2, cy+13, 0xffd9ecff, false);
            g.drawString(font, destination, axis-font.width(destination)/2, cy-(computation ? 13 : 24), gold, false);
            if (!computation) {
                g.drawString(font, rate, axis-font.width(rate)/2, cy-12, 0xffffebbc, false);
                g.drawString(font, total, axis-font.width(total)/2, cy+16, 0xffbecfe6, false);
            }
            g.drawString(font, capacity, axis-font.width(capacity)/2, cy+4, ICE, false);
        }
    }

    private IGuiTexture rim(Widget slot, IngredientIO io, boolean fluid) {
        int tint = io == IngredientIO.OUTPUT ? accent : fluid ? 0x91d9ff : 0xf2d799;
        return (g, mx, my, x, y, width, height) -> {
            boolean hover = slot.isMouseOverElement(mx, my);
            boolean down = hover && Minecraft.getInstance().mouseHandler.isLeftPressed();
            int color = opacity(down ? 0xffffff : tint, hover ? 1f : .78f);
            var v = g.bufferSource().getBuffer(RenderType.gui());
            var m = g.pose().last().pose();
            float r = x + width, b = y + height;
            // LDLib draws the fluid immediately, before this GUI batch is submitted.
            // Keep its entire one-pixel-inset sprite area free of buffered geometry.
            line(v,m,x,y+.5f,r,y+.5f,1,color);
            line(v,m,x,b-.5f,r,b-.5f,1,color);
            line(v,m,x+.5f,y+1,x+.5f,b-1,1,color);
            line(v,m,r-.5f,y+1,r-.5f,b-1,1,color);
            if (!fluid) {
                quad(v,m,x+1,y+1,x+1,b-1,r-1,b-1,r-1,y+1,down ? 0xff465b82 : hover ? 0xff213957 : 0xff091124);
            }
            for (int i = 0; i < 2; i++) {
                float dir = 1 - 2 * i;
                float sx = i == 0 ? x : r, sy = i == 0 ? y : b;
                line(v,m,sx,sy,sx+dir*4,sy,1.5f,0xff000000 | tint);
                line(v,m,sx,sy,sx,sy+dir*4,1.5f,0xff000000 | tint);
            }
        };
    }

    private record Transfer(ProgressWidget widget, int accent, boolean generator) implements IGuiTexture {
        @Override
        public void draw(GuiGraphics g, int mx, int my, float x, float y, int width, int height) {
            var v = g.bufferSource().getBuffer(RenderType.gui());
            var m = g.pose().last().pose();
            float cx = x + width * .5f, cy = y + height * .5f;
            double phase = EngineeringRecipeScene.reduced(g) ? .75 : widget.getLastProgressValue();
            for (int k = 0; k < 32; k++) {
                double a = k * Math.TAU / 32, b = (k + 1) * Math.TAU / 32;
                float u = (float) Math.cos(a), w = (float) Math.sin(a);
                float s = (float) Math.cos(b), t = (float) Math.sin(b);
                boolean powered = k < phase * 32;
                int color = opacity(accent, powered ? .95f : .30f);
                line(v,m,cx+w*11,cy-u*11,cx+t*11,cy-s*11, powered ? 1 : .58f, color);
            }
            for (int side = -1; side <= 1; side += 2) {
                float lead = generator ? 0 : side * 3.5f;
                line(v,m,cx-6,cy+lead,cx-1,cy,1.25f,opacity(accent,.95f));
                line(v,m,cx+1,cy+side*4,cx+5.5f,cy,1.6f,0xfff4faff);
            }
            line(v,m,cx-1,cy,cx+5,cy,1.4f,0xfff4faff);
        }
    }

    private static void line(VertexConsumer v, Matrix4f m, float x, float y, float r, float b, float width, int color) {
        float dx = r-x, dy = b-y;
        float k = width * .5f / (float) Math.sqrt(dx*dx + dy*dy);
        float a = k*dy, c = k*dx;
        quad(v,m,x+a,y-c,x-a,y+c,r-a,b+c,r+a,b-c,color);
    }

    private static void quad(VertexConsumer v, Matrix4f m, float ax, float ay, float bx, float by,
                             float cx, float cy, float dx, float dy, int ink) {
        int r = (ink >> 16) & 255, g = (ink >> 8) & 255, b = ink & 255, a = ink >>> 24;
        v.vertex(m, ax, ay, 0).color(r,g,b,a).endVertex();
        v.vertex(m, bx, by, 0).color(r,g,b,a).endVertex();
        v.vertex(m, cx, cy, 0).color(r,g,b,a).endVertex();
        v.vertex(m, dx, dy, 0).color(r,g,b,a).endVertex();
    }
}
