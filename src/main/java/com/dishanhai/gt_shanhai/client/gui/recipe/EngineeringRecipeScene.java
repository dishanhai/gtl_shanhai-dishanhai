package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;

/** The recipe viewer owns one visible scene, even when it replaces its screen or its recipe layouts. */
public final class EngineeringRecipeScene {
    public static final int IDENTITY_HEIGHT = 49;
    private static final int COMPACT_IDENTITY_HEIGHT = 15;
    private static final RecipeSceneMotion PAGE = new RecipeSceneMotion();
    private static final Component STANDARD = Component.translatable(EngineeringRecipeTheme.TEXT + "standard");
    private static boolean whiteModel, reduced, fullscreen;
    private static GuiGraphics pageGraphics;
    private static GTRecipe recipe;
    private static ResourceLocation recipeId;
    private static EngineeringRecipeTheme activeTheme;
    private static int guiWidth, guiHeight, pixelWidth, pixelHeight;
    private static int destination = -1;
    private static Identity identity;
    private static long last;
    private static float load, centerX, centerY;

    private record Identity(EngineeringRecipeTheme theme, Language language, int available, boolean compact,
                            FormattedCharSequence[] lines) {}

    public record IdentityPlacement(int y, boolean compact) {
        public static IdentityPlacement inGaps(int above, int firstRecipe, int lastRecipe, int below) {
            int topGap = firstRecipe - above - 10;
            int bottomGap = below - lastRecipe - 10;
            if (topGap >= IDENTITY_HEIGHT) return new IdentityPlacement(above + 5, false);
            if (bottomGap >= IDENTITY_HEIGHT) return new IdentityPlacement(lastRecipe + 5, false);
            if (topGap >= COMPACT_IDENTITY_HEIGHT) return new IdentityPlacement(above + 5, true);
            if (bottomGap >= COMPACT_IDENTITY_HEIGHT) return new IdentityPlacement(lastRecipe + 5, true);
            return null;
        }

        /** Three collection cards can leave only an 18-unit footer at GUI scale 3. */
        public static IdentityPlacement asteria(int above, int firstRecipe, int lastRecipe, int below) {
            var regular = inGaps(above, firstRecipe, lastRecipe, below);
            if (regular != null) return regular;
            int top = firstRecipe - above;
            int bottom = below - lastRecipe;
            if (Math.max(top, bottom) < COMPACT_IDENTITY_HEIGHT + 2) return null;
            int y = top >= bottom ? above + (top - COMPACT_IDENTITY_HEIGHT) / 2
                    : lastRecipe + (bottom - COMPACT_IDENTITY_HEIGHT) / 2;
            return new IdentityPlacement(y, true);
        }
    }

    private EngineeringRecipeScene() {}

    public static Rect2i millenniumPreview(int width, int height, int w, int h) {
        int x = Math.clamp(Math.round(.73f * width) - w / 2, 0, Math.max(0, width - w - 10));
        int y = Math.clamp((height - h) / 2 + 20, 0, Math.max(0, height - h - 5));
        return new Rect2i(x, y, w, h);
    }

    /** Leave the stellar cutaway on the right and keep the recipe below the department header. */
    public static Rect2i spectrumPreview(int width, int height, int header, int w, int h) {
        int x = Math.max(0, (width - w) / 6);
        int y = header + Math.max(0, (height - header - h) / 2);
        return new Rect2i(x, y, w, h);
    }

    public static boolean whiteModel() { return whiteModel; }

    public static void toggleModel() { whiteModel = !whiteModel; }

    public static Component modelAction() {
        return Component.translatable(EngineeringRecipeTheme.TEXT + (whiteModel ? "show_kerr" : "show_white"));
    }

    public static boolean isPage(GuiGraphics graphics) { return pageGraphics == graphics; }

    public static void transferTo(boolean full) { destination = full ? 1 : 0; }

    static RecipeSceneMotion motion(GuiGraphics graphics, RecipeSceneMotion nested) { return isPage(graphics) ? PAGE : nested; }

    static boolean reduced(GuiGraphics graphics) { return isPage(graphics) ? reduced : UiPreferences.configured().reducedMotion(); }

    public static float recipeLoad(GTRecipe recipe) {
        if (recipe == null) return 0;
        double absolute = Math.max(Math.abs((double) RecipeHelper.getInputEUt(recipe)),
                Math.abs((double) RecipeHelper.getOutputEUt(recipe)));
        return (float) Math.clamp(Math.log1p(absolute) / 23.0, 0, 1);
    }

    public static void page(GuiGraphics graphics, EngineeringRecipeTheme theme, GTRecipe displayed,
                            int mouseX, int mouseY, boolean full, Rect2i maskA, Rect2i maskB) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        if (width <= 0 || height <= 0) return;
        var window = Minecraft.getInstance().getWindow();
        long now = ShBetterUiApi.motion().nowMs();
        boolean transfer = last != 0 && full != fullscreen && destination == (full ? 1 : 0);
        destination = -1;
        boolean opening = last == 0 || now - last >= 1600 && !transfer;
        boolean changingRecipe = !java.util.Objects.equals(recipeId, displayed == null ? null : displayed.id);
        theme = theme.model(whiteModel);
        String stage = opening ? "EngineeringRecipe.Open" : full != fullscreen ? "EngineeringRecipe.Mode"
                : changingRecipe || activeTheme != theme ? "EngineeringRecipe.Switch"
                : width != guiWidth || height != guiHeight || pixelWidth != window.getWidth() || pixelHeight != window.getHeight()
                ? "EngineeringRecipe.Resize" : "EngineeringRecipe.Steady";
        if (displayed != recipe) {
            recipe = displayed;
            recipeId = recipe == null ? null : recipe.id;
            load = recipeLoad(displayed);
        }
        float x = Math.clamp(mouseX * 2f / width - 1, -1, 1);
        float y = Math.clamp(mouseY * 2f / height - 1, -1, 1);
        pageGraphics = graphics;
        reduced = UiPreferences.configured().reducedMotion();
        PAGE.sample(now, theme.scene(), recipeId, reduced, x, y, load, transfer);
        float subjectX = .65f, subjectY = .52f;
        if ((EngineeringRecipeTheme.isMillennium(theme.scene()) || theme.asteria() && maskB == null) && maskA != null) {
            subjectX = maskA.getX() * .5f / width;
            subjectY = full ? .53f : .5f;
        } else if (!full && maskA != null) {
            // JEI draws its ingredient list over the right margin. Use the left margin for the shell.
            subjectX = Math.clamp((maskA.getX() + maskA.getWidth()) / (float) width + .055f, .57f, .79f);
            subjectY = .54f;
        } else if (full && maskA != null && maskB != null) {
            subjectX = Math.clamp((maskB.getX() + maskB.getWidth() * .55f) / width, .48f, .66f);
            int contentBottom = Math.max(maskA.getY() + maskA.getHeight(), maskB.getY() + maskB.getHeight());
            subjectY = Math.clamp((contentBottom + height) / (2f * height), .54f, .76f);
        }
        float steer = opening || reduced ? 1 : (float) -Math.expm1(-Math.min(60, now - last) / 155.0);
        centerX += (subjectX - centerX) * steer;
        centerY += (subjectY - centerY) * steer;
        last = now;
        fullscreen = full;
        activeTheme = theme;
        guiWidth = width;
        guiHeight = height;
        pixelWidth = window.getWidth();
        pixelHeight = window.getHeight();
        EngineeringRecipePass.draw(graphics, 0, 0, width, height, PAGE, centerX, centerY, maskA, maskB, true, stage);
    }

    public static void endPage() { pageGraphics = null; }

    public static void identity(GuiGraphics graphics, EngineeringRecipeTheme theme, int x, int y, int width, boolean compact) {
        if (width < 32) return;
        theme = theme.model(whiteModel);
        float reveal = PAGE.identity();
        if (reveal < .02f) return;
        var brand = theme.brand();
        int icon = compact ? 15 : brand == null ? 28 : 19;
        int ink = opacity(brand == null ? theme.accent() : brand.getHighlight(), reveal);
        int subdued = opacity(brand == null ? 0xe0e6e3 : brand.getInk(), PAGE.data());
        if (brand == null && compact) {
            var font = Minecraft.getInstance().font;
            var name = theme.classification();
            int split = x + 25 + font.width(name);
            TerminalIcons.drawIfPresent(graphics, theme.symbol(), x, y, 15, ink);
            graphics.drawString(font, fit(font, Language.getInstance(), name, width - 19), x + 19, y + 3, ink, false);
            if (split + 12 < x + width) {
                graphics.fill(split, y + 3, split + 1, y + 11, opacity(theme.accent(), .43f * reveal));
                graphics.drawString(font, fit(font, Language.getInstance(), theme.subtitle(), x + width - split - 7),
                        split + 7, y + 3, opacity(0xb6c7dc, PAGE.data()), false);
            }
            return;
        } else if (brand == null) {
            if (!compact) {
                graphics.fill(x, y + 7, x + width, y + 41, opacity(0x0b192d, .56f * reveal));
                graphics.fill(x, y + 7, x + 1, y + 41, ink);
            }
            TerminalIcons.drawIfPresent(graphics, theme.symbol(), x + (compact ? 0 : 5),
                    y + (compact ? 0 : 10), icon, ink);
        } else {
            if (!com.dishanhai.gt_shanhai.client.gui.guixu.GuixuVisual.processIcon(graphics, theme.scene(),
                    reduced ? 0 : PAGE.getPhase() * 64.0, x, y, icon, icon)) {
                BrandClient.drawAnimated(graphics, brand, x, y, icon, reveal, .92f * reveal);
            }
            if (!compact) BrandClient.drawAnimated(graphics, BrandRegistry.GROUP, x, y + 21, 19, reveal, .92f * reveal);
        }
        int offset = compact ? 18 : brand == null ? 38 : 25;
        if (width <= offset) return;
        int available = width - offset;
        var font = Minecraft.getInstance().font;
        var language = Language.getInstance();
        if (identity == null || identity.theme != theme || identity.available != available
                || identity.language != language || identity.compact != compact) {
            var labels = identityLines(theme, compact);
            var lines = new FormattedCharSequence[labels.length];
            for (int i = 0; i < lines.length; i++) lines[i] = fit(font, language, labels[i], available);
            identity = new Identity(theme, language, available, compact, lines);
        }
        for (int i = 0; i < identity.lines.length; i++) {
            int color = i == 0 ? ink : subdued;
            int lineY = compact ? 3 : brand == null ? 14 + i * 12 : i * 10;
            if (color >>> 24 > 4) graphics.drawString(font, identity.lines[i], x + offset, y + lineY, color, true);
        }
    }

    static Component[] identityLines(EngineeringRecipeTheme theme, boolean compact) {
        var brand = theme.brand();
        var archive = Component.literal(theme.archive());
        if (brand == null) {
            var name = theme.classification();
            if (compact) return new Component[]{name.copy().append(" · ").append(theme.subtitle())};
            if (theme.asteria()) return new Component[]{name, theme.subtitle()};
            return new Component[]{name.copy().append("  /  ").append(Component.translatable(
                    "gt_shanhai.millennium.ui.shell.context_" +
                            (theme.scene() == EngineeringRecipeTheme.MILLENNIUM_GENERATION ? "generation" : "synthesis"))), theme.subtitle()};
        }
        return compact ? new Component[]{archive}
                : new Component[]{brand.affiliation(), Component.literal(brand.getEn()), BrandRegistry.GROUP.label(),
                archive, theme.classification().copy().append(" / ").append(STANDARD)};
    }

    public static Component identityTooltip(EngineeringRecipeTheme theme) {
        theme = theme.model(whiteModel);
        var brand = theme.brand();
        if (brand == null) return theme.classification().copy().append("\n").append(theme.archive()).append("\n").append(theme.subtitle());
        return brand.affiliation().copy().append(" / ").append(brand.getEn()).append("\n")
                .append(BrandRegistry.GROUP.label()).append("\n")
                .append(theme.archive()).append(" / ").append(theme.classification());
    }

    static FormattedCharSequence fit(Font font, Language language, Component text, int width) {
        if (font.width(text) <= width) return text.getVisualOrderText();
        var ellipsis = FormattedText.of("…");
        var prefix = font.substrByWidth(text, Math.max(0, width - font.width(ellipsis)));
        return language.getVisualOrder(FormattedText.composite(prefix, ellipsis));
    }

    static int opacity(int rgb, float alpha) { return rgb | Math.round(Math.clamp(alpha, 0, 1) * 255) << 24; }
}
