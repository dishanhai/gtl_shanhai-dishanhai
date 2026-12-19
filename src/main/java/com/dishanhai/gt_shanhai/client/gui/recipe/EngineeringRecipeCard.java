package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks;
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.integration.GTRecipeWidget;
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
import org.joml.Matrix4f;

import java.util.List;

import static com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeScene.opacity;

/** Paints the existing LDLib widgets in place and keeps its ingredient render and input contracts. */
public final class EngineeringRecipeCard implements IGuiTexture {
    private static final int[] CORNER_X = {0, 1, 2, 2, 1, 0, -1, -1};
    private static final int[] CORNER_Y = {-1, -1, 0, 1, 2, 2, 1, 0};
    private static final float[] CUT_X = {1, -1, 0, 0, -1, 1, 0, 0};
    private static final float[] CUT_Y = {0, 0, 1, -1, 0, 0, -1, 1};

    private enum Port {
        ITEM_INPUT(0xa6b8d0), ITEM_OUTPUT(0xe8b77a), CATALYST(0xbeb1fb),
        FLUID_INPUT(0x52d8e2), FLUID_OUTPUT(0x82e6bc), ENERGY(0xffd995);

        final int color;

        Port(int color) { this.color = color; }
    }

    private final EngineeringRecipeTheme theme;
    private final GTRecipe recipe;
    private final float load;
    private final boolean pageBackground;
    private final RecipeSceneMotion nested = new RecipeSceneMotion();
    private int routeStart, routeEnd, sourceY, destinationY;
    private GTRecipeWidget mining;

    private EngineeringRecipeCard(EngineeringRecipeTheme theme, GTRecipe recipe, boolean pageBackground) {
        this.theme = theme;
        this.recipe = recipe;
        load = EngineeringRecipeScene.recipeLoad(recipe);
        this.pageBackground = pageBackground;
    }

    public static void apply(GTRecipe recipe, WidgetGroup root, LabelWidget voltage) {
        apply(recipe, root, voltage, EngineeringRecipeTheme.forType(recipe.recipeType), false);
    }

    public static void apply(GTRecipe recipe, WidgetGroup root, LabelWidget voltage, EngineeringRecipeTheme theme,
                             boolean pageBackground) {
        if (theme == null) return;
        if (theme.millennium() && MillenniumRecipeCard.attach(theme, recipe, root)) return;
        var skin = root.getBackgroundTexture() instanceof EngineeringRecipeCard current && current.theme == theme
                ? current : new EngineeringRecipeCard(theme, recipe, pageBackground);
        if (theme.asteria() && root instanceof GTRecipeWidget gt) skin.mining = gt;
        root.setBackground(skin);
        if (!root.widgets.isEmpty() && root.widgets.getFirst() instanceof WidgetGroup template) {
            template.setBackground(IGuiTexture.EMPTY);
        }
        for (var widget : root.widgets) {
            if (!(widget instanceof LabelWidget label)) continue;
            if (skin.mining == null) label.setTextColor(0xffdce6ef).setDropShadow(true);
            else skin.miningLabel(label);
        }
        // Use pane edges for clipped scrolling grids. For ordinary RTUIs use the outside edges of actual I/O slots.
        int in = Integer.MIN_VALUE, out = Integer.MAX_VALUE, inY = 0, outY = 0;
        Widget inputPane = null, outputPane = null;
        for (var widget : root.getWidgetsByType(Widget.class)) {
            IngredientIO io;
            if (widget instanceof ProgressWidget progress) {
                if (theme.customProgress()) {
                    progress.setProgressTexture(theme.asteria() ? new MiningTransfer(root, progress, skin)
                            : new RouteArrow(progress, theme.scene()));
                }
                continue;
            } else if (widget instanceof SlotWidget slot) {
                io = slot.getIngredientIO();
                slot.setBackgroundTexture(skin.slot(slot, io, false));
            } else if (widget instanceof TankWidget tank) {
                io = tank.getIngredientIO();
                tank.setBackground(skin.slot(tank, io, true));
            } else {
                if ("adaptive_inputs".equals(widget.getId())) inputPane = widget;
                if ("adaptive_outputs".equals(widget.getId())) outputPane = widget;
                continue;
            }
            widget.setHoverTexture(IGuiTexture.EMPTY);
            int x = widget.getPositionX() - root.getPositionX();
            int y = widget.getPositionY() - root.getPositionY() + widget.getSizeHeight() / 2;
            if (io == IngredientIO.INPUT && x + widget.getSizeWidth() > in) {
                in = x + widget.getSizeWidth();
                inY = y;
            } else if (io == IngredientIO.OUTPUT && x < out) {
                out = x;
                outY = y;
            }
        }
        if (inputPane != null) {
            in = inputPane.getPositionX() - root.getPositionX() + inputPane.getSizeWidth();
            inY = inputPane.getPositionY() - root.getPositionY() + 20;
        }
        if (outputPane != null) {
            out = outputPane.getPositionX() - root.getPositionX();
            outY = outputPane.getPositionY() - root.getPositionY() + 20;
        }
        if (voltage == null) {
            // A fullscreen reflow may replace panes. Its existing voltage face is already attached to the label.
            for (var widget : root.widgets) {
                if (widget instanceof LabelWidget label && label.getBackgroundTexture() instanceof SlotFace face
                        && face.port == Port.ENERGY) voltage = label;
            }
        }
        if (voltage != null && skin.mining == null) {
            voltage.setTextColor(0xffffe0a6).setDropShadow(true);
            voltage.setBackground(new SlotFace(skin, voltage, Port.ENERGY, false));
        }
        skin.routeStart = in;
        skin.routeEnd = in == Integer.MIN_VALUE || out == Integer.MAX_VALUE ? in : out;
        skin.sourceY = inY;
        skin.destinationY = outY;
    }

    // Native cards get their GT labels after setRecipeWidget. The JEI-only collection
    // wrapper styles an already built GTRecipeWidget, including its original OC button.
    public void miningReadings(List<LabelWidget> readings, LabelWidget voltage) {
        if (mining == null) return;
        readings.forEach(this::miningLabel);
        if (voltage != null) miningLabel(voltage);
    }

    private void miningLabel(LabelWidget label) {
        if (label.getSelfPositionX() > mining.getSizeWidth() / 2
                && label.getSelfPositionY() == mining.getSizeHeight() - GTRecipeWidget.LINE_HEIGHT) {
            label.setDropShadow(false).setBackground((g, mx, my, x, y, w, h) -> {
                var v = g.bufferSource().getBuffer(RenderType.gui());
                rect(v, g.pose().last().pose(), x - 2, y - 1, x + w + 2, y + h, voltageBase(mining.getTier()));
            });
            return;
        }
        int color = switch (label.getSelfPositionY() - mining.getYOffset()) {
            case 0 -> 0xfff4f7ff;
            case GTRecipeWidget.LINE_HEIGHT -> 0xffbdcde3;
            case 2 * GTRecipeWidget.LINE_HEIGHT -> 0xffffd89b;
            default -> 0xff000000 | theme.accent();
        };
        label.setTextColor(color).setDropShadow(false);
    }

    // Keep GT's tier colour and italic overclock styling. Dark red UHV needs a light ground.
    static int voltageBase(int tier) {
        return switch (tier) {
            case GTValues.ULV, GTValues.EV, GTValues.IV, GTValues.UHV, GTValues.OpV -> 0xfff1f5ff;
            default -> 0xff030711;
        };
    }

    private record MiningTransfer(WidgetGroup root, ProgressWidget widget, EngineeringRecipeCard skin) implements IGuiTexture {
        @Override
        public void draw(GuiGraphics g, int mx, int my, float x, float y, int width, int height) {
            int side = Math.min(width, height) - 3;
            if (side < 1) return;
            var theme = skin.theme;
            int accent = theme.accent();
            var symbol = theme.scene() == EngineeringRecipeTheme.ASTERIA_MINING ? "asteria/mine" : "asteria/ring";
            TerminalIcons.drawIfPresent(g, symbol, Math.round(x + (width - side) * .5f),
                    Math.round(y + (height - side) * .5f) - 1, side, 0xff000000 | accent);
            boolean reduced = EngineeringRecipeScene.reduced(g);
            float phase = reduced ? 1f : (float) Math.clamp(widget.getLastProgressValue(), 0.0, 1.0);
            var v = g.bufferSource().getBuffer(RenderType.gui());
            var m = g.pose().last().pose();
            if (skin.routeEnd > skin.routeStart) {
                float cy = y + height * .5f - 1;
                miningArrow(v, m, root.getPositionX() + skin.routeStart + 2, x - 2, cy, accent);
                miningArrow(v, m, x + width + 2, root.getPositionX() + skin.routeEnd - 2, cy, accent);
            }
            rect(v, m, x, y + height - 1, x + width, y + height, opacity(accent, .26f));
            rect(v, m, x, y + height - 1, x + width * phase, y + height, 0xff000000 | accent);
        }
    }

    static void miningArrow(VertexConsumer v, Matrix4f m, float left, float right, float cy, int accent) {
        if (right - left < 6) return;
        rect(v, m, left, cy - .5f, right - 1, cy + .5f, opacity(accent, .65f));
        for (int i = 0; i < 3; i++) {
            float height = .6f + i;
            rect(v, m, right - i - 1, cy - height, right - i, cy + height, 0xff000000 | accent);
        }
    }

    private record RouteArrow(ProgressWidget widget, int scene) implements IGuiTexture {
        @Override
        public void draw(GuiGraphics graphics, int mouseX, int mouseY, float x, float y, int width, int height) {
            float side = Math.min(width, height);
            float left = x + (width - side) / 2, top = y + (height - side) / 2;
            if (com.dishanhai.gt_shanhai.client.gui.guixu.GuixuVisual.processIcon(graphics, scene,
                    EngineeringRecipeScene.reduced(graphics) ? 0 : widget.getLastProgressValue() * 2,
                    Math.round(left), Math.round(top), Math.round(side), Math.round(side))) return;
            EngineeringMarks.OMEGA_TRANSFER.draw(graphics, left, top, side, 1, .42f);
            EngineeringMarks.OMEGA_TRANSFER.draw(graphics, left, top, side, (float) widget.getLastProgressValue(), 1f);
        }
    }

    private SlotFace slot(Widget widget, IngredientIO io, boolean fluid) {
        var port = io == IngredientIO.CATALYST || io == IngredientIO.RENDER_ONLY && !fluid ? Port.CATALYST
                : io == IngredientIO.OUTPUT ? fluid ? Port.FLUID_OUTPUT : Port.ITEM_OUTPUT
                : fluid ? Port.FLUID_INPUT : Port.ITEM_INPUT;
        return new SlotFace(this, widget, port, fluid);
    }

    @Override
    public void draw(GuiGraphics graphics, int mouseX, int mouseY, float x, float y, int width, int height) {
        if (width <= 0 || height <= 0) return;
        boolean page = EngineeringRecipeScene.isPage(graphics);
        if (!page) {
            nested.sample(com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion().nowMs(), theme.scene(), recipe.id,
                    EngineeringRecipeScene.reduced(graphics), 0, 0, load);
            if (!pageBackground) EngineeringRecipePass.draw(graphics, Math.round(x), Math.round(y), width, height, nested,
                    .72f, .57f, null, null, false, "EngineeringRecipe.Embedded");
        }
        var matrix = graphics.pose().last().pose();
        var vertices = graphics.bufferSource().getBuffer(RenderType.gui());
        var motion = EngineeringRecipeScene.motion(graphics, nested);
        boolean primordial = theme == EngineeringRecipeTheme.PRIMORDIAL;
        int panel = primordial ? (page ? 0x46100e0c : 0x69100e0c) : (page ? 0x31101a2c : 0x84101a2c);
        if (mining != null && !pageBackground) {
            // The template and text height vary between native survey recipes and inherited GTL recipes.
            float split = y + Math.clamp(mining.getYOffset() - 5, 0, height);
            boolean contrast = UiPreferences.configured().highContrast();
            int accent = theme.accent();
            int tray = theme.scene() == EngineeringRecipeTheme.ASTERIA_MINING ? 0x961f2444 : 0x962c2730;
            rect(vertices, matrix, x, y, x + width, split, contrast ? 0xff101828 : tray);
            rect(vertices, matrix, x, split, x + width, y + height, contrast ? 0xff030711 : 0xbb040a14);
            rect(vertices, matrix, x, split, x + width, split + .6f, opacity(accent, contrast ? .85f : .38f));
            rect(vertices, matrix, x, y, x + 1, split, 0xff000000 | accent);
            graphics.flush();
            return;
        }
        if (!pageBackground) rect(vertices, matrix, x, y, x + width, y + height, panel);
        if (routeEnd > routeStart + 5) {
            float alpha = .26f + .51f * motion.slots();
            float ax = x + routeStart, bx = x + routeEnd, ay = y + Math.max(2, Math.min(sourceY, destinationY) - 9);
            float limit = ax + (bx - ax) * (.25f + .75f * motion.slots());
            int ink = opacity(primordial ? 0xe2c58b : 0x6ab4cc, alpha);
            rect(vertices, matrix, ax, ay, limit, ay + .65f, ink);
            rect(vertices, matrix, ax, ay, ax + .65f, y + sourceY, ink);
            if (limit >= bx - .1f) rect(vertices, matrix, bx - .65f, ay, bx, y + destinationY, ink);
            if (!EngineeringRecipeScene.reduced(graphics)) {
                float travel = (float) ((motion.getPhase() * 24) % 1);
                float pulse = ax + travel * (limit - ax);
                rect(vertices, matrix, Math.max(ax, pulse - 2), ay, Math.min(limit, pulse + 2), ay + 1,
                        opacity(primordial ? 0xe0f1ff : 0xb3ecf4, alpha));
            }
        }
        // LDLib draws fluids immediately. Submit the card once before its child widgets.
        if (!pageBackground) graphics.flush();
    }

    private record SlotFace(EngineeringRecipeCard skin, Widget widget, Port port, boolean fluid) implements IGuiTexture {
        @Override
        public void draw(GuiGraphics graphics, int mouseX, int mouseY, float x, float y, int width, int height) {
            if (width < 5 || height < 5) return;
            boolean hover = port != Port.ENERGY && widget.isMouseOverElement(mouseX, mouseY);
            boolean pressed = hover && Minecraft.getInstance().mouseHandler.isLeftPressed();
            var vertices = graphics.bufferSource().getBuffer(RenderType.gui());
            var matrix = graphics.pose().last().pose();
            var motion = EngineeringRecipeScene.motion(graphics, skin.nested);
            float reveal = motion.slots(), pulse = motion.pulse();
            float strength = hover ? pressed ? 1 : .89f : .36f + .19f * reveal + .18f * pulse;
            int edge = opacity(port.color, strength);
            float rail = 2.5f + 3 * reveal;
            if (fluid) {
                fluidRim(vertices, matrix, x, y, width, height, port == Port.FLUID_OUTPUT, rail, edge);
                return;
            }
            float inset = .6f;
            x += inset;
            y += inset;
            float right = x + width - 2 * inset, bottom = y + height - 2 * inset;
            float cut = port == Port.ENERGY ? 1.3f : 2.15f;
            boolean primordial = skin.theme == EngineeringRecipeTheme.PRIMORDIAL;
            int base = primordial ? (pressed ? 0xd14a3822 : hover ? 0xc532291c : 0xc5100e0c)
                    : (pressed ? 0xd1344963 : hover ? 0xb5203852 : 0xb30b1728);
            rect(vertices, matrix, x, y + cut, right, bottom - cut, base);
            rect(vertices, matrix, x + cut, y + .5f, right - cut, y + cut, base);
            rect(vertices, matrix, x + cut, bottom - cut, right - cut, bottom - .5f, base);
            int feather = opacity(port.color, 0);
            for (int i = 0; i < 8; i++) {
                int j = (i + 1) & 7;
                point(vertices, matrix, x, y, right, bottom, i, cut, 0, feather);
                point(vertices, matrix, x, y, right, bottom, i, cut, .85f, edge);
                point(vertices, matrix, x, y, right, bottom, j, cut, .85f, edge);
                point(vertices, matrix, x, y, right, bottom, j, cut, 0, feather);
            }
            if (port == Port.ITEM_OUTPUT || port == Port.ENERGY) {
                rect(vertices, matrix, right - cut - rail, bottom - 1.3f, right - cut, bottom - .45f, edge);
            } else {
                rect(vertices, matrix, x + cut, y + .45f, x + cut + rail, y + 1.3f, edge);
            }
            if (port == Port.CATALYST) rect(vertices, matrix, right - cut - rail, y + .45f, right - cut, y + 1.3f, edge);
        }
    }

    // TankWidget reserves exactly one unit around the sprite. Even a delayed GUI batch
    // must leave the contents, amount and hover overlay untouched.
    static void fluidRim(VertexConsumer vertices, Matrix4f m, float x, float y, int width, int height,
                         boolean output, float rail, int edge) {
        float r = x + width, b = y + height;
        rect(vertices, m, x + 1, y, r - 1, y + 1, edge);
        rect(vertices, m, x + 1, b - 1, r - 1, b, edge);
        rect(vertices, m, x, y + 1, x + 1, b - 1, edge);
        rect(vertices, m, r - 1, y + 1, r, b - 1, edge);
        rail = Math.min(rail, width - 3);
        if (output) rect(vertices, m, r - 2 - rail, b - 1, r - 2, b, edge);
        else rect(vertices, m, x + 2, y, x + 2 + rail, y + 1, edge);
    }

    private static void point(VertexConsumer vertices, Matrix4f m, float x, float y, float right, float bottom,
                              int corner, float cut, float inset, int ink) {
        int cx = CORNER_X[corner], cy = CORNER_Y[corner];
        vertex(vertices, m, (cx <= 0 ? x + inset : right - inset) + CUT_X[corner] * cut,
                (cy <= 0 ? y + inset : bottom - inset) + CUT_Y[corner] * cut, ink);
    }

    private static void rect(VertexConsumer vertices, Matrix4f matrix, float x, float y, float right, float bottom, int ink) {
        vertex(vertices, matrix, x, y, ink);
        vertex(vertices, matrix, x, bottom, ink);
        vertex(vertices, matrix, right, bottom, ink);
        vertex(vertices, matrix, right, y, ink);
    }

    private static void vertex(VertexConsumer vertices, Matrix4f matrix, float x, float y, int ink) {
        vertices.vertex(matrix, x, y, 0).color((ink >> 16) & 255, (ink >> 8) & 255, ink & 255, ink >>> 24).endVertex();
    }
}
