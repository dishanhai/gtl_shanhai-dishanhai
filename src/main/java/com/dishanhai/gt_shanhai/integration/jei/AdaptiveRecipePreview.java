package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.client.branding.BrandPlayback;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
// Author: dishanhai

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaArchive;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity;
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeCard;
import com.dishanhai.gt_shanhai.client.gui.recipe.MillenniumRecipeCard;
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeScene;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarBatchReceipt;
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeTheme;
import com.dishanhai.gt_shanhai.client.gui.starlifter.UuhiIdentity;
import com.dishanhai.gt_shanhai.client.loading.BrandLoading;
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeTypeCategory;
import com.gregtechceu.gtceu.integration.jei.multipage.MultiblockInfoWrapper;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.jei.JEIPlugin;
import com.mojang.blaze3d.platform.InputConstants;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.buttons.IButtonState;
import mezz.jei.api.gui.buttons.IIconButtonController;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.inputs.IJeiUserInput;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.advanced.IRecipeButtonControllerFactory;
import mezz.jei.api.registration.IAdvancedRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.gui.recipes.RecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.text.NumberFormat;
import java.util.Locale;

/** The fullscreen view has its own widgets and keeps the parent JEI page and scroll position. */
public final class AdaptiveRecipePreview extends Screen {
    private static final int HEADER_HEIGHT = 30;
    private final Screen parent;
    private GTRecipe recipe;
    private final GTRecipeType displayType;
    private final EngineeringRecipeTheme engineering;
    private final Component stellarDevice;
    private final StellarBatchReceipt receipt;
    private final BatchLabels batchLabels;
    private final Rect2i stellarOrigin;
    private final long openedAt;
    private GTRecipeWrapper wrapper;
    private IRecipeLayoutDrawable<GTRecipeWrapper> layout;
    private IJeiRuntime layoutRuntime;
    private boolean failed;
    private boolean showingReceipt;
    private Button retry;
    private final BrandRegistry.Brand recipeBrand;
    private final BrandPlayback brandMotion = new BrandPlayback(BrandPlayback.Use.ENGINEERING);
    private int buttonGutter;
    private Rect2i[] panes = {};

    private AdaptiveRecipePreview(Screen parent, GTRecipe recipe, GTRecipeType displayType, Component title, Component stellarDevice,
                                  Rect2i stellarOrigin, StellarBatchReceipt receipt) {
        super(title);
        this.parent = parent;
        this.recipe = recipe;
        this.displayType = displayType;
        engineering = EngineeringRecipeTheme.forType(displayType);
        recipeBrand = BrandRegistry.forRecipe(displayType.registryName);
        this.stellarDevice = stellarDevice;
        this.receipt = receipt;
        batchLabels = receipt == null ? null : BatchLabels.from(receipt);
        this.stellarOrigin = stellarOrigin;
        openedAt = stellarOrigin == null ? 0 : ShBetterUiApi.motion().nowMs();
        brandMotion.play(BrandLoading.now(), BrandLoading.reducedMotion() ? BrandPlayback.Motion.STATIC
                : BrandPlayback.Motion.FULL, 1);
    }

    public static boolean available() { return JEIPlugin.jeiRuntime != null; }

    public boolean returnsTo(Screen screen) { return parent == screen; }

    public static void refreshMining(IJeiRuntime runtime, String changedType, java.util.Set<String> ids) {
        if (Minecraft.getInstance().screen instanceof AdaptiveRecipePreview preview
                && AsteriaJeiView.affected(changedType, preview.displayType.registryName)
                && ids.contains(preview.recipe.id.toString())) preview.refreshLayout(runtime);
    }

    public static Screen openStellar(GTRecipe recipe, Component device, Rect2i origin) {
        return openStellar(recipe, null, device, origin);
    }

    public static Screen openStellar(GTRecipe recipe, StellarBatchReceipt receipt, Component device, Rect2i origin) {
        var client = Minecraft.getInstance();
        if (!available()) return null;
        var preview = new AdaptiveRecipePreview(client.screen, recipe, recipe.recipeType,
                Component.translatable("gt_shanhai.star_lifter.jade.recipe_preview_title"), device, origin, receipt);
        client.setScreen(preview);
        return preview;
    }

    public static void register(IAdvancedRegistration registration) {
        var icon = new RecipeButtonSvgIcon(RecipeButtonSvgMesh.loadResource(
                "/assets/gt_shanhai/textures/gui/star_lifter/fullscreen.svg"));
        registration.addRecipeButtonFactory(new PreviewFactory(icon));
        registration.addRecipeButtonFactory(new StructureFactory(icon));
        var model = new RecipeButtonSvgIcon(RecipeButtonSvgMesh.loadResource(
                "/assets/gt_shanhai/textures/gui/star_lifter/horizon_model.svg"));
        registration.addRecipeButtonFactory(new ModelFactory(model));
    }

    @Override
    protected void init() {
        int buttonWidth = Math.max(50, font.width(CommonComponents.GUI_DONE) + 16);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(width - buttonWidth - 8, 5, buttonWidth, 20).build());
        buttonGutter = buttonWidth + 14;
        if (engineering != null && engineering.offersWhiteModel()) {
            int modelWidth = Math.min(width / 2, Math.max(86, Math.max(font.width(modelLabel(false)), font.width(modelLabel(true))) + 14));
            addRenderableWidget(Button.builder(EngineeringRecipeScene.modelAction(), button -> {
                EngineeringRecipeScene.toggleModel();
                button.setMessage(EngineeringRecipeScene.modelAction());
            }).bounds(width - buttonGutter - modelWidth, 5, modelWidth, 20).build());
            buttonGutter += modelWidth + 5;
        }
        retry = addRenderableWidget(Button.builder(Component.translatable("gui.gt_shanhai.loading.brand.retry_preview"),
                button -> refreshLayout(JEIPlugin.jeiRuntime)).bounds((width - 120) / 2, height / 2 + 12, 120, 20).build());
        panes = new Rect2i[0];
        refreshLayout(JEIPlugin.jeiRuntime);
    }

    private void refreshLayout(IJeiRuntime runtime) {
        layoutRuntime = runtime;
        layout = null;
        wrapper = null;
        panes = new Rect2i[0];
        failed = false;
        retry.visible = false;
        if (runtime == null) return;
        try {
            if (displayType == DShanhaiRecipeTypes.ASTERIA_COLLECTION) {
                // Rebind by ID to the current runtime after a reload, including a local override or removal.
                var visible = runtime.getRecipeManager().createRecipeLookup(GTRecipeTypeCategory.TYPES.apply(displayType))
                        .get().filter(entry -> recipe.id.equals(entry.recipe.id)).findFirst();
                if (visible.isEmpty()) {
                    failed = true;
                    retry.visible = true;
                    return;
                }
                recipe = visible.get().recipe;
            }
            createLayout(runtime);
        } catch (RuntimeException failure) {
            failed = true;
            retry.visible = true;
            GTDishanhaiMod.LOGGER.warn("Unable to prepare fullscreen recipe {}", recipe.id, failure);
        }
    }

    private void createLayout(IJeiRuntime runtime) {
        var helpers = runtime.getJeiHelpers();
        wrapper = displayType == recipe.recipeType ? new GTRecipeWrapper(recipe) : new AsteriaJeiView.Card(recipe);
        var root = (WidgetGroup) wrapper.getWidget();
        boolean adaptive = AdaptiveRecipeUI.hasAdaptiveCard(root);
        showingReceipt = adaptive && receipt != null;
        boolean spectrum = displayType == DShanhaiRecipeTypes.STELLAR_PLASMA_SPECTROSCOPY;
        if (receipt == null && (spectrum || adaptive && root.getBackgroundTexture() instanceof MillenniumRecipeCard
                || engineering != null && engineering.asteria() && root.getSizeHeight() <= height - HEADER_HEIGHT - 5)) {
            // The whole two-row recipe fits. Move JEI's layout itself so every input stays registered
            // at its native size while the cutaway has the remaining viewport.
            layout = runtime.getRecipeManager().createRecipeLayoutDrawableOrShowError(
                    new GTRecipeTypeCategory(helpers, displayType), wrapper, helpers.getFocusFactory().getEmptyFocusGroup());
            var bounds = spectrum
                    ? EngineeringRecipeScene.spectrumPreview(width, height, headerHeight(), root.getSizeWidth(), root.getSizeHeight())
                    : EngineeringRecipeScene.millenniumPreview(width, height, root.getSizeWidth(), root.getSizeHeight());
            layout.setPosition(bounds.getX(), bounds.getY());
            panes = new Rect2i[]{bounds};
            return;
        }
        if (adaptive) {
            AdaptiveRecipeUI.expand(root, recipe, width, height, headerHeight(), receipt);
            panes = AdaptiveRecipeUI.previewPanes(root);
            EngineeringRecipeCard.apply(recipe, root, null, engineering, false);
        } else {
            int x = Math.max(0, (width - root.getSizeWidth()) / 2);
            int y = Math.max(headerHeight(), (height + headerHeight() - root.getSizeHeight()) / 2);
            root.setSelfPosition(x, y);
            panes = new Rect2i[]{new Rect2i(x, y, root.getSizeWidth(), root.getSizeHeight())};
        }
        var category = new GTRecipeTypeCategory(helpers, displayType) {
            @Override public int getWidth() { return width; }
            @Override public int getHeight() { return height; }
        };
        layout = runtime.getRecipeManager().createRecipeLayoutDrawableOrShowError(
                category, wrapper, helpers.getFocusFactory().getEmptyFocusGroup());
    }

    @Override
    public void tick() {
        if (layoutRuntime != JEIPlugin.jeiRuntime) refreshLayout(JEIPlugin.jeiRuntime);
        if (layout != null) layout.tick();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        try {
            if (engineering != null) EngineeringRecipeScene.page(graphics, engineering, recipe, mouseX, mouseY, true,
                    panes.length == 0 ? null : panes[0], panes.length < 2 ? null : panes[1]);
            renderForeground(graphics, mouseX, mouseY, partialTick);
        } finally {
            if (engineering != null) EngineeringRecipeScene.endPage();
        }
    }

    private int headerHeight() {
        if (engineering != null && (engineering.millennium() || engineering.asteria())) return HEADER_HEIGHT;
        if (engineering != null) return 32 + EngineeringRecipeScene.IDENTITY_HEIGHT;
        return recipeBrand == null ? HEADER_HEIGHT : HEADER_HEIGHT + 18;
    }

    private void renderForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (layout != null) layout.drawRecipe(graphics, mouseX, mouseY);
        else if (failed) {
            graphics.drawCenteredString(font, Component.translatable("gui.gt_shanhai.loading.brand.preview_failed"),
                    width / 2, height / 2, 0xfff15b65);
        } else {
            boolean reduced = com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences.configured().reducedMotion();
            long now = BrandLoading.now();
            for (var pane : panes) BrandLoading.skeleton(graphics, BrandLoading.Theme.ENGINEERING,
                    pane.getX(), pane.getY(), pane.getWidth(), pane.getHeight(), .8f, reduced, now);
            graphics.drawCenteredString(font, Component.translatable("gui.gt_shanhai.loading.brand.recipe_link"),
                    width / 2, height / 2, 0xffdce6ef);
            BrandLoading.draw(graphics, BrandLoading.Style.TERMINAL_LINK, BrandLoading.Theme.ENGINEERING,
                    width / 2 - 33, height / 2 + 14, 66, 10, BrandLoading.UNKNOWN, 1, reduced, now);
        }
        int header = headerHeight();
        boolean chart = engineering != null && (engineering.millennium() || engineering.asteria());
        graphics.fill(0, 0, width, header - 1, chart ? 0x89061526 : stellarDevice == null ? 0xb7111929 : 0xf5101d2a);
        graphics.fill(0, header - 1, width, header, chart ? 0x70000000 | engineering.accent() : stellarDevice == null ? 0xff485a73 : 0xff548dab);
        var heading = layout != null && showingReceipt ? batchLabels.title : getTitle();
        var title = Language.getInstance().getVisualOrder(font.substrByWidth(heading, Math.max(1, width - buttonGutter - 12)));
        graphics.drawString(font, title, 10, stellarDevice == null ? 11 : 4, 0xfff2f5fc);
        if (stellarDevice != null) {
            var identity = UuhiIdentity.wordmark(UuhiIdentity.Scale.MICRO).copy().append(" · ").append(stellarDevice);
            var name = Language.getInstance().getVisualOrder(font.substrByWidth(identity, Math.max(1, width - 90)));
            float progress = stellarOrigin == null || BrandLoading.reducedMotion()
                    || com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences.configured().reducedMotion() ? 1
                    : Math.clamp((ShBetterUiApi.motion().nowMs() - openedAt) / 180f, 0, 1);
            float blend = progress * progress * (3 - 2 * progress);
            int x = stellarOrigin == null ? 10 : Math.round(Mth.lerp(blend, stellarOrigin.getX() + 6, 10));
            int y = stellarOrigin == null ? 16 : Math.round(Mth.lerp(blend, stellarOrigin.getY() + 5, 16));
            graphics.drawString(font, name, x, y, 0xff9ecce5, false);
        }
        if (chart) {
            if (panes.length == 1 && panes[0].getY() - 23 > header) {
                var area = panes[0];
                EngineeringRecipeScene.identity(graphics, engineering, area.getX(), area.getY() - 23, area.getWidth(), true);
            }
        } else if (engineering != null) EngineeringRecipeScene.identity(graphics, engineering, 10, 28, width - 20, false);
        else if (recipeBrand != null) BrandClient.drawIdentity(graphics, recipeBrand, 10, HEADER_HEIGHT - 1,
                width - 20, brandMotion.progress(BrandLoading.now()));
        super.render(graphics, mouseX, mouseY, partialTick);
        if (layout != null && showingReceipt) {
            graphics.drawString(font, batchLabels.duration, 4, height - 23, 0xfff2f5fc);
            graphics.drawString(font, batchLabels.energy, 4, height - 13, 0xfff2f5fc);
        }
        if (layout != null) layout.drawOverlays(graphics, mouseX, mouseY);
    }

    private record BatchLabels(Component title, Component duration, Component energy) {
        static BatchLabels from(StellarBatchReceipt receipt) {
            var language = Minecraft.getInstance().getLanguageManager().getSelected();
            var numbers = NumberFormat.getNumberInstance(Locale.forLanguageTag(language.replace('_', '-')));
            return new BatchLabels(Component.translatable("gt_shanhai.star_lifter.jade.recipe_settled_title", numbers.format(receipt.parallel())),
                    Component.translatable("gtceu.recipe.duration", numbers.format(receipt.duration() / 20.0)),
                    Component.translatable("gtceu.recipe.total", numbers.format(receipt.energy())));
        }
    }

    // JEI translates the draw call and ingredient lookups. Raw LDLib events need the same origin.
    private double localX(double x) { return x - layout.getRect().getX(); }
    private double localY(double y) { return y - layout.getRect().getY(); }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        return layout != null && wrapper.mouseScrolled(localX(x), localY(y), delta) || super.mouseScrolled(x, y, delta);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        return super.mouseClicked(x, y, button) || layout != null && wrapper.mouseClicked(localX(x), localY(y), button);
    }

    @Override
    public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return super.mouseDragged(x, y, button, dx, dy)
                || layout != null && wrapper.mouseDragged(localX(x), localY(y), button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        return layout != null && wrapper.mouseReleased(localX(x), localY(y), button) || super.mouseReleased(x, y, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (super.keyPressed(keyCode, scanCode, modifiers)) return true;
        var runtime = layoutRuntime;
        if (layout == null || runtime == null) return false;
        var key = InputConstants.getKey(keyCode, scanCode);
        var mappings = runtime.getKeyMappings();
        var role = mappings.getShowRecipe().isActiveAndMatches(key) ? RecipeIngredientRole.OUTPUT
                : mappings.getShowUses().isActiveAndMatches(key) ? RecipeIngredientRole.INPUT : null;
        if (role != null) {
            var window = minecraft.getWindow();
            double x = minecraft.mouseHandler.xpos() * width / window.getScreenWidth();
            double y = minecraft.mouseHandler.ypos() * height / window.getScreenHeight();
            var ingredient = layout.getRecipeSlotUnderMouse(x, y).flatMap(slot -> slot.getDisplayedIngredient());
            if (ingredient.isPresent()) {
                onClose();
                runtime.getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory().createFocus(role, ingredient.get()));
                return true;
            }
        }
        return wrapper.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public void onClose() {
        if (engineering != null && parent instanceof RecipesGui) EngineeringRecipeScene.transferTo(false);
        minecraft.setScreen(parent);
    }

    private static Component modelLabel(boolean whiteModel) {
        return Component.translatable(EngineeringRecipeTheme.TEXT + (whiteModel ? "show_kerr" : "show_white"));
    }

    private record PreviewFactory(IDrawable icon) implements IRecipeButtonControllerFactory {
        @Override
        public <T> IIconButtonController createButtonController(IRecipeLayoutDrawable<T> layout) {
            if (!(layout.getRecipe() instanceof GTRecipeWrapper wrapper)) return null;
            var displayType = AsteriaJeiView.displayType(wrapper);
            if (EngineeringRecipeTheme.forType(displayType) == null
                    && BrandRegistry.forRecipe(wrapper.recipe.recipeType.registryName) == null
                    && !AdaptiveRecipeUI.hasAdaptiveCard(wrapper.getWidget())) return null;
            return new PreviewController(icon, wrapper.recipe, displayType, layout.getRecipeCategory().getTitle());
        }
    }

    private record PreviewController(IDrawable icon, GTRecipe recipe, GTRecipeType displayType, Component title) implements IIconButtonController {
        @Override public void initState(IButtonState state) { state.setIcon(icon); }

        @Override public boolean onPress(IJeiUserInput input) {
            if (!input.isSimulate()) {
                var minecraft = Minecraft.getInstance();
                if (EngineeringRecipeTheme.forType(displayType) != null && minecraft.screen instanceof RecipesGui) {
                    EngineeringRecipeScene.transferTo(true);
                }
                minecraft.setScreen(new AdaptiveRecipePreview(minecraft.screen, recipe, displayType, title, null, null, null));
            }
            return true;
        }

        @Override public void getTooltips(ITooltipBuilder tooltip) {
            tooltip.add(Component.translatable(AdaptiveRecipeUI.TEXT + "fullscreen"));
            var theme = EngineeringRecipeTheme.forType(displayType);
            if (theme != null) tooltip.add(EngineeringRecipeScene.identityTooltip(theme));
            else {
                var brand = BrandRegistry.forRecipe(recipe.recipeType.registryName);
                if (brand != null) tooltip.add(brand.affiliation());
            }
        }
    }

    private record StructureFactory(IDrawable icon) implements IRecipeButtonControllerFactory {
        @Override
        public <T> IIconButtonController createButtonController(IRecipeLayoutDrawable<T> layout) {
            if (!(layout.getRecipe() instanceof MultiblockInfoWrapper wrapper)
                    || !PrimordialIdentity.ENGINE.equals(wrapper.definition.getId())) return null;
            return new StructureController(icon);
        }
    }

    private record StructureController(IDrawable icon) implements IIconButtonController {
        @Override public void initState(IButtonState state) { state.setIcon(icon); }
        @Override public boolean onPress(IJeiUserInput input) {
            if (!input.isSimulate()) OmegaArchive.openStructure();
            return true;
        }
        @Override public void getTooltips(ITooltipBuilder tooltip) {
            tooltip.add(PrimordialIdentity.text("page.structure"));
            tooltip.add(PrimordialIdentity.designation());
        }
    }

    private record ModelFactory(IDrawable icon) implements IRecipeButtonControllerFactory {
        @Override public <T> IIconButtonController createButtonController(IRecipeLayoutDrawable<T> layout) {
            if (!(layout.getRecipe() instanceof GTRecipeWrapper wrapper)) return null;
            var theme = EngineeringRecipeTheme.forType(wrapper.recipe.recipeType);
            return theme != null && theme.offersWhiteModel() ? new ModelController(icon) : null;
        }
    }

    private record ModelController(IDrawable icon) implements IIconButtonController {
        @Override public void initState(IButtonState state) { state.setIcon(icon); }
        @Override public void updateState(IButtonState state) { state.setForcePressed(EngineeringRecipeScene.whiteModel()); }
        @Override public boolean onPress(IJeiUserInput input) {
            if (!input.isSimulate()) EngineeringRecipeScene.toggleModel();
            return true;
        }
        @Override public void getTooltips(ITooltipBuilder tooltip) {
            tooltip.add(EngineeringRecipeScene.modelAction());
        }
    }
}
