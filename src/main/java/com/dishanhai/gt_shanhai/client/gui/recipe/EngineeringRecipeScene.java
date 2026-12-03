package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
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
    }

    private EngineeringRecipeScene() {}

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
        if (!full && maskA != null) {
            // Compose the subject along the right-hand edge of the card stack.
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
        int icon = compact ? 15 : 19;
        if (!com.dishanhai.gt_shanhai.client.gui.guixu.GuixuVisual.processIcon(graphics, theme.scene(),
                reduced ? 0 : PAGE.getPhase() * 64.0, x, y, icon, icon)) {
            BrandClient.drawAnimated(graphics, brand, x, y, icon, reveal, .92f * reveal);
        }
        if (!compact) BrandClient.drawAnimated(graphics, BrandRegistry.GROUP, x, y + 21, 19, reveal, .92f * reveal);
        int offset = compact ? 18 : 25;
        if (width <= offset) return;
        int available = width - offset;
        var font = Minecraft.getInstance().font;
        var language = Language.getInstance();
        if (identity == null || identity.theme != theme || identity.available != available
                || identity.language != language || identity.compact != compact) {
            var archive = Component.literal(theme.archive());
            FormattedCharSequence[] lines = compact ? new FormattedCharSequence[]{fit(font, language, archive, available)}
                    : new FormattedCharSequence[]{fit(font, language, brand.affiliation(), available),
                    fit(font, language, Component.literal(brand.getEn()), available),
                    fit(font, language, BrandRegistry.GROUP.label(), available),
                    fit(font, language, archive, available),
                    fit(font, language, theme.classification().copy().append(" / ").append(STANDARD), available)};
            identity = new Identity(theme, language, available, compact, lines);
        }
        int ink = opacity(brand.getHighlight(), reveal);
        int subdued = opacity(brand.getInk(), PAGE.data());
        for (int i = 0; i < identity.lines.length; i++) {
            int color = i == 0 ? ink : subdued;
            if (color >>> 24 > 4) graphics.drawString(font, identity.lines[i], x + offset, y + (compact ? 3 : i * 10), color, true);
        }
    }

    public static Component identityTooltip(EngineeringRecipeTheme theme) {
        theme = theme.model(whiteModel);
        var brand = theme.brand();
        return brand.affiliation().copy().append(" / ").append(brand.getEn()).append("\n")
                .append(BrandRegistry.GROUP.label()).append("\n")
                .append(theme.archive()).append(" / ").append(theme.classification());
    }

    private static FormattedCharSequence fit(Font font, Language language, Component text, int width) {
        if (font.width(text) <= width) return text.getVisualOrderText();
        var ellipsis = FormattedText.of("…");
        var prefix = font.substrByWidth(text, Math.max(0, width - font.width(ellipsis)));
        return language.getVisualOrder(FormattedText.composite(prefix, ellipsis));
    }

    static int opacity(int rgb, float alpha) { return rgb | Math.round(Math.clamp(alpha, 0, 1) * 255) << 24; }
}
