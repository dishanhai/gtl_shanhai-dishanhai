package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.ShanhaiKeyMappings;
import com.dishanhai.gt_shanhai.client.gui.starlifter.StarLifterHudCache;
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarHudPanel;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterHudTarget;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterHudTelemetry.State;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarBatchReceipt;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarPlasmaSpectrum;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarHudMode;
import com.dishanhai.gt_shanhai.integration.jei.AdaptiveRecipePreview;
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock;
import com.dishanhai.sh_better_ui.client.visual.RichTextComponents;
import com.dishanhai.sh_better_ui.kernel.api.UiId;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.fml.ModList;
import snownee.jade.JadeClient;
import snownee.jade.api.Accessor;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.Identifiers;
import snownee.jade.api.callback.JadeBeforeRenderCallback;
import snownee.jade.api.callback.JadeBeforeRenderCallback.ColorSetting;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.ui.Element;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;
import snownee.jade.impl.ObjectDataCenter;
import snownee.jade.impl.Tooltip;
import snownee.jade.impl.ui.TextElement;
import snownee.jade.overlay.OverlayRenderer;
import snownee.jade.overlay.TooltipRenderer;
import snownee.jade.overlay.WailaTickHandler;
import snownee.jade.util.ClientProxy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

/** Adapter for the Jade 11 tooltip, icon, and background callbacks. */
public final class StellarJadeProvider implements IBlockComponentProvider {
    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "stellar_jade");
    private static final ResourceLocation WORKABLE = new ResourceLocation("gtceu", "workable_provider");
    private static final ResourceLocation RECIPE = new ResourceLocation("gtceu", "recipe_logic_provider");
    private static final ResourceLocation STRUCTURE = new ResourceLocation("gtceu", "multiblock_structure");
    private static final ResourceLocation CONTROL = new ResourceLocation("gtceu", "controllable_provider");
    private static final ResourceLocation RECIPE_OUTPUT = new ResourceLocation("gtceu", "recipe_output_info");
    private static final ResourceLocation MACHINE_DIAGNOSTIC = new ResourceLocation("gtl_enhancedcore", "machine_diagnostic");
    private static final String TEXT = "gt_shanhai.star_lifter.jade.";
    private static final int NAVIGATION = 11;
    private static final UiId CAPTION_TEXT = UiId.parse("gt_shanhai:jade/caption");
    private static final LinkedHashMap<CaptionKey, NativeRichTextBlock> CAPTIONS = new LinkedHashMap<>(32, .75f, true);
    private static Language captionLanguage;
    private static Font captionFont;

    private record CaptionKey(Component text, int width) {}

    private final StellarHudPanel panel = new StellarHudPanel();
    private float lastScale = 1;
    private float lastOpacity;
    private int lastX, lastY, lastWidth, lastHeight;
    private PanelElement lastPanel;
    private Screen recipeScreen;
    private StarLifterHudCache.Target pageTarget;
    private GTRecipe pageRecipe;
    private GTRecipe spectrumSource;
    private StellarPlasmaSpectrum.Group spectrumStage;
    private GTRecipe spectrumPreview;
    private CompoundTag receiptTag;
    private StellarBatchReceipt lastReceipt;
    private StellarRecipeGrid.Settled settledOutputs;
    private int page;
    private boolean pageDetails;
    private boolean drewBackground;

    private StellarJadeProvider() {}

    public static void register(IWailaClientRegistration registration) {
        try {
            IWailaClientRegistration.class.getMethod("addBeforeRenderCallback", int.class, JadeBeforeRenderCallback.class);
            var provider = new StellarJadeProvider();
            registration.addConfig(UID, true);
            registration.addBeforeRenderCallback(100, provider::background);
            registration.addTooltipCollectedCallback(100, provider::collect);
            registration.registerBlockIcon(provider, Block.class);
            MinecraftForge.EVENT_BUS.addListener(provider::levelUnloaded);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, provider::clientTick);
            MinecraftForge.EVENT_BUS.addListener(provider::beginGui);
            MinecraftForge.EVENT_BUS.addListener(provider::finishGui);
        } catch (NoSuchMethodException | LinkageError incompatible) {
            GTDishanhaiMod.LOGGER.warn("Stellar Jade HUD requires the Jade 11 overlay callbacks", incompatible);
        }
    }

    @Override
    public ResourceLocation getUid() { return UID; }

    @Override
    public int getDefaultPriority() { return 100; }

    @Override
    public IElement getIcon(BlockAccessor accessor, IPluginConfig config, IElement original) {
        if (enabled(config) && target(accessor) != null) return IElementHelper.get().spacer(0, 0);
        return original;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        // Replacements run after Jade collects the contributors and tags their elements.
    }

    private void collect(ITooltip tooltip, Accessor<?> accessor) {
        var config = IWailaConfig.get();
        var plugins = config.getPlugin();
        if (!enabled(plugins) || !(accessor instanceof BlockAccessor block)) return;
        var target = target(block);
        if (target == null) return;
        var overlay = config.getOverlay();
        var client = Minecraft.getInstance();
        var window = client.getWindow();
        var detailsKey = JadeClient.showDetails.getTranslatedKeyMessage();
        var mode = StellarHudMode.current();
        boolean detailed = accessor.showDetails() || mode == StellarHudMode.ENGINEERING;
        var sample = StarLifterHudCache.snapshot(target, ShBetterUiApi.motion().nowMs());
        GTRecipe recipe = target.role() == StarLifterHudTarget.CORE && sample.recipe() != null
                && target.level().getRecipeManager().byKey(sample.recipe()).orElse(null) instanceof GTRecipe active ? active : null;
        var evolution = block.getServerData().getCompound(StellarEvolutionJadeProvider.DATA);
        if (recipe != null && StellarPlasmaSpectrum.ID.equals(recipe.id)) {
            var stage = StellarPlasmaSpectrum.unlocked(evolution.getInt("operating"));
            if (stage != spectrumStage || recipe != spectrumSource) {
                spectrumPreview = stage == null ? null : StellarPlasmaSpectrum.project(recipe, stage);
                spectrumSource = recipe;
                spectrumStage = stage;
            }
            recipe = spectrumPreview;
        }
        var payload = evolution.getCompound(StellarEvolutionJadeProvider.HARVEST);
        if (!payload.equals(receiptTag)) {
            receiptTag = payload;
            lastReceipt = StellarBatchReceipt.read(payload);
            settledOutputs = lastReceipt == null ? null : new StellarRecipeGrid.Settled(lastReceipt.outputs());
        }
        var receipt = recipe != null && lastReceipt != null && recipe.id.equals(lastReceipt.recipe()) ? lastReceipt : null;
        var batch = target.role() == StarLifterHudTarget.CORE && plugins.get(RECIPE_OUTPUT) ? batch(block) : null;
        if (!target.equals(pageTarget) || pageRecipe != recipe || pageDetails != detailed) {
            page = 0;
            pageTarget = target;
            pageRecipe = recipe;
            pageDetails = detailed;
        }
        // Jade 11's DistanceProvider tags both distance and position with its own UID.
        boolean nativeCoreCoordinates = target.role() == StarLifterHudTarget.CORE
                && plugins.get(Identifiers.CORE_COORDINATES)
                && !(plugins.get(Identifiers.CORE_REL_COORDINATES) && Screen.hasControlDown())
                && !tooltip.get(Identifiers.CORE_DISTANCE).isEmpty();
        tooltip.remove(Identifiers.CORE_OBJECT_NAME);
        tooltip.remove(Identifiers.CORE_MOD_NAME);
        // The stellar panel already presents the registered department in its header.
        tooltip.remove(PrimordialJadeIdentity.ID);
        if (target.role() == StarLifterHudTarget.CORE) {
            if (sample.formed() || sample.state() == State.UNFORMED) tooltip.remove(STRUCTURE);
            if (sample.state() == State.OFFLINE) tooltip.remove(CONTROL);
            if (detailed && sample.recipe() != null) tooltip.remove(RECIPE);
            if (sample.duration() > 0 && mode != StellarHudMode.MINIMAL) {
                tooltip.remove(WORKABLE);
                tooltip.remove(Identifiers.UNIVERSAL_PROGRESS);
            }
        }
        if (batch != null) tooltip.remove(RECIPE_OUTPUT);
        var nativeTooltip = (Tooltip) tooltip;
        if (target.role() == StarLifterHudTarget.CORE
                && evolution.contains("harvestId")) {
            removeLegacyRecipeWarning(nativeTooltip);
        }
        var renderer = new TooltipRenderer(new Tooltip(), true);
        renderer.setPaddingFromTheme(overlay.getTheme());
        var budget = StellarJadeLayout.measure(window.getGuiScaledWidth(), window.getGuiScaledHeight(),
                overlay.getOverlayScale(), renderer.getPadding(1) + renderer.getPadding(3) + 5,
                renderer.getPadding(0) + renderer.getPadding(2) + 3,
                ShanhaiUiClientConfig.stellarHudMaxWidth(), ShanhaiUiClientConfig.stellarHudMaxHeight());
        boolean hasSection = detailed || recipe != null || batch != null || !tooltip.isEmpty();
        // At unusually large GUI/Jade scales keep the compact template and fit it as one unit.
        int layoutHeight = Math.max(hasSection ? 118 : 77, budget.height());
        int bodyBudget = layoutHeight - NAVIGATION - (hasSection ? 40 : 0);
        int width = panel.configure(target, accessor.showDetails(), overlay.shouldShowIcon(), overlay.getAnimation(),
                detailsKey, mode, nativeCoreCoordinates, budget.width(), bodyBudget);
        panel.fields(StellarJadeTelemetry.adapt(block, target.role(), sample, tooltip, plugins));
        Component device = accessor.getPickedResult().isEmpty()
                ? block.getBlock().getName() : accessor.getPickedResult().getHoverName();
        int height = panel.prepare(target, device);
        int sectionHeight = layoutHeight - height - NAVIGATION;
        var sections = new ArrayList<Pages>();
        if (!sample.formed()) addCompatibilityPages(sections, nativeTooltip.lines, width, sectionHeight);
        if (detailed) {
            int rows = Math.max(1, (sectionHeight - StellarJadeLayout.SECTION_HEADER) / StellarJadeLayout.LINE);
            addEngineeringPages(sections, rows, false);
            addEngineeringPages(sections, rows, true);
            if (panel.hasTrend()) sections.add(new Pages(1, index -> new TrendPage()));
        }
        if (receipt != null) {
            addOutputSummary(sections, settledOutputs, "recipe_settled_outputs", width, sectionHeight);
        } else if (batch != null) {
            addOutputSummary(sections, batch, "recipe_batch_outputs", width, sectionHeight);
        } else if (recipe != null) {
            addOutputSummary(sections, StellarRecipeGrid.entries(recipe, true), "recipe_outputs", width, sectionHeight);
        }
        if (detailed && recipe != null) addInputPages(sections, StellarRecipeGrid.entries(recipe, false), width, sectionHeight);
        if (sample.formed()) addCompatibilityPages(sections, nativeTooltip.lines, width, sectionHeight);
        int count = sections.stream().mapToInt(Pages::count).sum();
        page = Math.clamp(page, 0, Math.max(0, count - 1));
        boolean preview = recipe != null && ModList.get().isLoaded("jei") && AdaptiveRecipePreview.available();
        Component navigation = count > 1 ? text("page", key(ShanhaiKeyMappings.STELLAR_PREVIOUS_PAGE),
                key(ShanhaiKeyMappings.STELLAR_NEXT_PAGE), page + 1, count)
                : !detailed ? text("details_hint", detailsKey) : Component.empty();
        Component previewHint = preview ? text(receipt == null ? "recipe_preview_key" : "recipe_settled_key",
                key(ShanhaiKeyMappings.STELLAR_RECIPE_PREVIEW)) : Component.empty();
        var section = sectionAt(sections, page);
        if (section instanceof RecipePage grid) section = grid.prepare(client.font, width, detailed,
                Locale.forLanguageTag(client.getLanguageManager().getSelected().replace('_', '-')));
        nativeTooltip.lines.clear();
        tooltip.add(new PanelElement(panel, target, block, device, recipe, receipt, preview, count, width, height,
                panel.bootHeight(), section, client.font, navigation, previewHint, budget));
    }

    private static void removeLegacyRecipeWarning(Tooltip tooltip) {
        tooltip.lines.removeIf(line -> {
            var left = line.getAlignedElements(IElement.Align.LEFT);
            boolean removed = left.removeIf(element -> element instanceof TextElement text
                    && isLegacyRecipeWarning(element.getTag(), text.text));
            return removed && left.isEmpty() && line.getAlignedElements(IElement.Align.RIGHT).isEmpty();
        });
    }

    static boolean isLegacyRecipeWarning(ResourceLocation provider, FormattedText text) {
        return MACHINE_DIAGNOSTIC.equals(provider)
                && text instanceof Component component
                && component.getContents() instanceof TranslatableContents translated
                && translated.getKey().equals("gtl_enhancedcore.diagnostic.no_recipe");
    }

    private void addEngineeringPages(List<Pages> sections, int rows, boolean diagnostics) {
        int size = panel.detailRows(diagnostics);
        if (size > 0) sections.add(new Pages(StellarJadeLayout.pages(size, rows),
                index -> new EngineeringPage(index * rows, Math.min(rows, size - index * rows), diagnostics)));
    }

    private static Section sectionAt(List<Pages> groups, int page) {
        for (var group : groups) {
            if (page < group.count) return group.get.apply(page);
            page -= group.count;
        }
        return null;
    }

    private static void addInputPages(List<Pages> sections, StellarRecipeGrid.Entries entries, int width, int height) {
        if (entries.size() == 0) return;
        int columns = width < 200 ? 1 : 3;
        int rows = Math.max(1, (height - RecipePage.HEADER) / StellarRecipeGrid.CELL_HEIGHT);
        int capacity = columns * rows;
        sections.add(new Pages(StellarJadeLayout.pages(entries.size(), capacity), index -> {
            int start = index * capacity;
            return new RecipePage(entries, "recipe_inputs", start, Math.min(capacity, entries.size() - start), columns, false, null);
        }));
    }

    private static void addOutputSummary(List<Pages> sections, StellarRecipeGrid.Entries entries, String title,
                                         int width, int height) {
        if (entries.size() == 0) return;
        int columns = width >= 168 ? 3 : width >= 124 ? 2 : 1;
        int rows = Math.max(1, (height - RecipePage.HEADER) / StellarRecipeGrid.CELL_HEIGHT);
        int count = Math.min(entries.size(), Math.min(columns * rows, ShanhaiUiClientConfig.stellarHudSummary()));
        sections.add(new Pages(1, index -> new RecipePage(entries, title, 0, count, columns, true, null)));
    }

    private static void addCompatibilityPages(List<Pages> sections, List<Tooltip.Line> lines, int width, int height) {
        int available = Math.max(10, height - StellarJadeLayout.SECTION_HEADER);
        var pages = new ArrayList<CompatibilityPage>();
        var rows = new ArrayList<NativeRow>();
        int used = 0;
        for (var line : lines) {
            var size = line.getSize();
            if (size.y <= 0) continue;
            float scale = Math.min(1, Math.min((width - 12) / Math.max(1, size.x), available / size.y));
            int rowHeight = Math.max(1, (int) Math.ceil(size.y * scale));
            if (!rows.isEmpty() && used + rowHeight > available) {
                pages.add(new CompatibilityPage(List.copyOf(rows), used));
                rows.clear();
                used = 0;
            }
            rows.add(new NativeRow(line, scale, rowHeight));
            used += rowHeight;
        }
        if (!rows.isEmpty()) pages.add(new CompatibilityPage(List.copyOf(rows), used));
        if (!pages.isEmpty()) sections.add(new Pages(pages.size(), pages::get));
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(TEXT + key, args);
    }

    private static Component key(KeyMapping key) {
        return key == null || key.isUnbound() ? text("key_unbound") : key.getTranslatedKeyMessage();
    }

    /** The optional GT client hook skips only its already adapted batch payload. */
    public static boolean usesStructuredRecipeOutput(BlockAccessor accessor, IPluginConfig config, CompoundTag data) {
        var target = target(accessor);
        return target != null && target.role() == StarLifterHudTarget.CORE && enabled(config) && hasBatch(data);
    }

    private static boolean hasBatch(CompoundTag data) {
        return data.getBoolean("Working") && (data.contains("OutputItems", Tag.TAG_LIST) || data.contains("OutputFluids", Tag.TAG_LIST));
    }

    private static StellarRecipeGrid.Batch batch(BlockAccessor block) {
        var provider = block.getServerData().getCompound(RECIPE_OUTPUT.toString());
        var direction = block.getSide();
        var data = direction == null ? provider.getCompound("null") : provider.getCompound(direction.getSerializedName());
        if (data.isEmpty()) data = provider.getCompound("null");
        return hasBatch(data) ? new StellarRecipeGrid.Batch(data.getList("OutputItems", Tag.TAG_COMPOUND),
                data.getList("OutputFluids", Tag.TAG_COMPOUND)) : null;
    }

    private boolean background(ITooltip tooltip, Rect2i rect, GuiGraphics graphics, Accessor<?> accessor,
                               ColorSetting color) {
        if (tooltip.isEmpty()) {
            lostIfDeparted(accessor);
            return false;
        }
        var firstLine = tooltip.get(0, IElement.Align.LEFT);
        if (firstLine.isEmpty() || !(firstLine.get(0) instanceof PanelElement element)
                || !panel.hasTarget(element.target)) {
            lostIfDeparted(accessor);
            return false;
        }
        long now = ShBetterUiApi.motion().nowMs();
        boolean current = element.accessor == accessor && OverlayRenderer.shouldShow();
        if (current) panel.visible(element.target, now, OverlayRenderer.alpha);
        else if (overlayEnabled() && lookingAtStellar(accessor)) panel.handoff(now, 1);
        else panel.lost(now, 1);
        // 11.13 registers the background callback without finalizing its dispatch list. The before-render
        // hook runs before Jade applies the morphed rectangle and its actual scale.
        var renderer = WailaTickHandler.instance().tooltipRenderer;
        if (renderer != null && renderer.getTooltip() == tooltip) {
            lastScale = renderer.getRealScale();
            var window = Minecraft.getInstance().getWindow();
            var measured = renderer.getRealRect();
            // The morph may still contain dimensions from the preceding vanilla tooltip.
            int footprintWidth = Math.max(measured.getWidth(), Math.min(rect.getWidth(),
                    Math.round(element.budget.width() * lastScale) + 10));
            int footprintHeight = Math.max(measured.getHeight(), Math.min(rect.getHeight(),
                    Math.round(element.budget.height() * lastScale) + 10));
            int x = StellarJadeLayout.x(rect.getX(), footprintWidth, window.getGuiScaledWidth());
            int y = StellarJadeLayout.y(rect.getY(), footprintWidth, footprintHeight,
                    window.getGuiScaledWidth(), window.getGuiScaledHeight(), x);
            rect.setX(x);
            rect.setY(y);
            rect.setWidth(footprintWidth);
            rect.setHeight(footprintHeight);
        }
        float opacity = ShanhaiUiClientConfig.stellarHudBackground();
        if (ShanhaiUiClientConfig.stellarHudAdaptiveMaterial() && element.light > 10) {
            opacity += (1 - opacity) * (element.light - 10) * .11f;
        }
        int width = Math.round(rect.getWidth() / lastScale), height = Math.round(rect.getHeight() / lastScale);
        drawBackground(graphics, rect.getX(), rect.getY(), width, height, opacity);
        drewBackground = true;
        if (current) {
            lastPanel = element;
            lastX = rect.getX();
            lastY = rect.getY();
            lastWidth = width;
            lastHeight = height;
            lastOpacity = opacity;
        }
        color.alpha = 0;
        return false;
    }

    private void drawBackground(GuiGraphics graphics, int x, int y, int width, int height, float opacity) {
        var pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(x, y, Minecraft.getInstance().screen == null ? 1 : 100);
            pose.scale(lastScale, lastScale, 1);
            panel.background(graphics, width, height, opacity);
        } finally {
            pose.popPose();
        }
    }

    private static boolean enabled(IPluginConfig config) {
        return Minecraft.getInstance().isRunning() && StellarHudMode.current() != StellarHudMode.ORIGINAL && config.get(UID);
    }

    private void levelUnloaded(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) {
            panel.reset();
            lastPanel = null;
            pageTarget = null;
            pageRecipe = null;
            recipeScreen = null;
            page = 0;
        }
    }

    private void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        int changePage = clicks(ShanhaiKeyMappings.STELLAR_NEXT_PAGE) - clicks(ShanhaiKeyMappings.STELLAR_PREVIOUS_PAGE);
        boolean open = clicks(ShanhaiKeyMappings.STELLAR_RECIPE_PREVIEW) > 0;
        var client = Minecraft.getInstance();
        if (recipeScreen != null) {
            if (client.screen == recipeScreen) {
                panel.suspendForRecipe(ShBetterUiApi.motion().nowMs());
                return;
            }
            recipeScreen = null;
        }
        var displayed = lastPanel;
        if (displayed != null && client.screen == null && !client.options.hideGui && overlayEnabled()
                && OverlayRenderer.shouldShow() && ObjectDataCenter.get() instanceof BlockAccessor current
                && displayed.target.equals(target(current))) {
            if (changePage != 0 && displayed.pages > 1) page = Math.floorMod(page + changePage, displayed.pages);
            if (open && displayed.preview && displayed.recipe.getId().equals(
                    StarLifterHudCache.snapshot(displayed.target, ShBetterUiApi.motion().nowMs()).recipe())) {
                var origin = panel.spatialMotion() ? new Rect2i(lastX, lastY, lastWidth, lastHeight) : null;
                recipeScreen = AdaptiveRecipePreview.openStellar(displayed.recipe, displayed.receipt, displayed.device, origin);
                if (recipeScreen != null) {
                    panel.suspendForRecipe(ShBetterUiApi.motion().nowMs());
                    return;
                }
            }
        }
        if (!panel.tracking()) {
            lastPanel = null;
            return;
        }
        if (client.level == null || client.options.hideGui || client.getOverlay() != null
                || !ClientProxy.shouldShowWithOverlay(client, client.screen) || !overlayEnabled()
                || WailaTickHandler.instance().tooltipRenderer != null && !OverlayRenderer.shouldShow()
                || !lookingAtStellar(ObjectDataCenter.get())) {
            panel.idle(ShBetterUiApi.motion().nowMs());
            if (!panel.tracking()) lastPanel = null;
        }
    }

    private static int clicks(KeyMapping mapping) {
        int count = 0;
        if (mapping != null) while (mapping.consumeClick()) count++;
        return count;
    }

    private void beginGui(RenderGuiEvent.Pre event) { drewBackground = false; }

    private void lostIfDeparted(Accessor<?> accessor) {
        if (panel.tracking() && (!overlayEnabled() || !lookingAtStellar(accessor))) {
            panel.idle(ShBetterUiApi.motion().nowMs());
        }
    }

    private void finishGui(RenderGuiEvent.Post event) {
        var client = Minecraft.getInstance();
        var previous = lastPanel;
        // Jade can stop dispatching a departed tooltip before the terminal's close has finished.
        if (drewBackground || previous == null || !previous.rendered || client.options.hideGui || client.screen != null
                || client.getOverlay() != null || client.hitResult == null || client.hitResult.getType() != HitResult.Type.MISS
                || !overlayEnabled() || !panel.hasTarget(previous.target)) return;
        panel.idle(ShBetterUiApi.motion().nowMs());
        if (!panel.closing()) return;
        var gui = event.getGuiGraphics();
        drawBackground(gui, lastX, lastY, lastWidth, lastHeight, lastOpacity);
        var pose = gui.pose();
        pose.pushPose();
        try {
            pose.translate(lastX, lastY, 2);
            pose.scale(lastScale, lastScale, 1);
            previous.drawPanel(gui, previous.x, previous.y);
        } finally {
            pose.popPose();
        }
    }

    private static boolean overlayEnabled() {
        var config = IWailaConfig.get();
        var general = config.getGeneral();
        return enabled(config.getPlugin()) && general.getDisplayBlocks() && general.shouldDisplayTooltip()
                && (general.getDisplayMode() != IWailaConfig.DisplayMode.HOLD_KEY || JadeClient.showOverlay.isDown());
    }

    private static boolean lookingAtStellar(Accessor<?> accessor) {
        if (accessor instanceof BlockAccessor block) {
            return !block.isFakeBlock() && block.getLevel() instanceof ClientLevel
                    && StarLifterHudTarget.forClientBlock(block.getBlock(), block.getBlockEntity()) != null;
        }
        // A target-change tick can clear Jade's accessor before the replacement tooltip is collected.
        if (accessor != null) return false;
        var client = Minecraft.getInstance();
        if (client.level == null || !(client.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return false;
        var pos = hit.getBlockPos();
        return StarLifterHudTarget.forClientBlock(client.level.getBlockState(pos).getBlock(), client.level.getBlockEntity(pos)) != null;
    }

    private static StarLifterHudCache.Target target(BlockAccessor accessor) {
        if (accessor.isFakeBlock() || !(accessor.getLevel() instanceof ClientLevel level)) return null;
        var entity = accessor.getBlockEntity();
        var role = StarLifterHudTarget.forClientBlock(accessor.getBlock(), entity);
        return role == null ? null : new StarLifterHudCache.Target(level, accessor.getPosition(), accessor.getBlockState(), entity, role);
    }

    private interface Section {
        int height();
        void draw(StellarHudPanel panel, GuiGraphics gui, Font font, int x, int y, int width);
        default String message() { return ""; }
    }

    private record Pages(int count, IntFunction<Section> get) {}

    private record EngineeringPage(int first, int count, boolean diagnostics) implements Section {
        @Override public int height() { return StellarJadeLayout.SECTION_HEADER + count * StellarJadeLayout.LINE; }

        @Override
        public void draw(StellarHudPanel panel, GuiGraphics gui, Font font, int x, int y, int width) {
            caption(gui, font, text(diagnostics ? "diagnostics_page" : "engineering_page"), x, y, width);
            panel.drawEngineering(gui, x, y + StellarJadeLayout.SECTION_HEADER, first, count, diagnostics);
        }
    }

    private record TrendPage() implements Section {
        @Override public int height() { return StellarJadeLayout.SECTION_HEADER + 16; }

        @Override
        public void draw(StellarHudPanel panel, GuiGraphics gui, Font font, int x, int y, int width) {
            caption(gui, font, text("reserve"), x, y, width);
            panel.drawTrend(gui, x, y + StellarJadeLayout.SECTION_HEADER);
        }
    }

    private record RecipePage(StellarRecipeGrid.Entries entries, String title, int first, int count, int columns,
                              boolean summary, StellarRecipeGrid.Cell[] cells) implements Section {
        static final int HEADER = 21;

        RecipePage prepare(Font font, int width, boolean detailed, Locale locale) {
            return new RecipePage(entries, title, first, count, columns, summary,
                    StellarRecipeGrid.page(entries, first, count, (width - 12) / columns, detailed, font, locale, summary));
        }

        @Override public int height() { return HEADER + Math.ceilDiv(count, columns) * StellarRecipeGrid.CELL_HEIGHT; }

        @Override
        public void draw(StellarHudPanel panel, GuiGraphics gui, Font font, int x, int y, int width) {
            caption(gui, font, text(title, entries.itemCount(), entries.fluidCount()),
                    x, y, width);
            if (first + count < entries.size()) {
                line(gui, font, text("recipe_remaining", entries.size() - first - count), x + 6, y + 11, width - 12, 0xff9bb4c8);
            }
            for (int i = 0; i < cells.length; i++) {
                cells[i].render(gui, font, x + 6 + i % columns * ((width - 12) / columns),
                        y + HEADER + i / columns * StellarRecipeGrid.CELL_HEIGHT);
            }
        }

        @Override
        public String message() {
            var description = new StringBuilder(text(title, entries.itemCount(), entries.fluidCount()).getString());
            for (var cell : cells) description.append(". ").append(cell.narration());
            return description.toString();
        }
    }

    private record NativeRow(Tooltip.Line line, float scale, int height) {}

    private record CompatibilityPage(List<NativeRow> rows, int rowsHeight) implements Section {
        @Override public int height() { return StellarJadeLayout.SECTION_HEADER + rowsHeight; }

        @Override
        public void draw(StellarHudPanel panel, GuiGraphics gui, Font font, int x, int y, int width) {
            caption(gui, font, text("compatibility_page"), x, y, width);
            int rowY = y + StellarJadeLayout.SECTION_HEADER;
            for (var row : rows) {
                var pose = gui.pose();
                pose.pushPose();
                try {
                    pose.translate(x + 6, rowY, 0);
                    pose.scale(row.scale, row.scale, 1);
                    row.line.render(gui, 0, 0, (width - 12) / row.scale, row.height / row.scale);
                } finally {
                    pose.popPose();
                }
                rowY += row.height;
            }
        }

        @Override
        public String message() {
            var description = new StringBuilder();
            for (var row : rows) {
                for (var alignment : IElement.Align.values()) {
                    for (var element : row.line.getAlignedElements(alignment)) {
                        var message = element.getCachedMessage();
                        if (message != null && !message.isEmpty()) description.append(". ").append(message);
                    }
                }
            }
            return description.toString();
        }
    }

    private static void caption(GuiGraphics gui, Font font, Component caption, int x, int y, int width) {
        line(gui, font, caption, x + 6, y + 1, width - 12, 0xff98d7f3);
    }

    private static void line(GuiGraphics gui, Font font, Component text, int x, int y, int space, int color) {
        if (space <= 0) return;
        var language = Language.getInstance();
        if (captionLanguage != language || captionFont != font) {
            CAPTIONS.clear();
            captionLanguage = language;
            captionFont = font;
        }
        var key = new CaptionKey(text, space);
        var block = CAPTIONS.get(key);
        if (block == null) {
            var glyphs = language.getVisualOrder(font.substrByWidth(text, space));
            block = NativeRichTextBlock.prepare(RichTextComponents.resolve(CAPTION_TEXT, glyphs), font, space);
            if (CAPTIONS.size() >= 128) CAPTIONS.remove(CAPTIONS.keySet().iterator().next());
            CAPTIONS.put(key, block);
        }
        if (!block.layout().lines().isEmpty()) block.drawLine(gui, 0, x, y, color);
    }

    private static final class PanelElement extends Element {
        private final StellarHudPanel panel;
        private final StarLifterHudCache.Target target;
        private final BlockAccessor accessor;
        private final Component device, navigation, previewHint;
        private final GTRecipe recipe;
        private final StellarBatchReceipt receipt;
        private final boolean preview;
        private final Section section;
        private final Font font;
        private final StellarJadeLayout budget;
        private final int width, panelHeight, bootHeight, pages;
        private final int light;
        private final float fitScale;
        private float x, y;
        private boolean rendered;

        PanelElement(StellarHudPanel panel, StarLifterHudCache.Target target, BlockAccessor accessor, Component device,
                     GTRecipe recipe, StellarBatchReceipt receipt, boolean preview, int pages, int width, int height, int bootHeight, Section section,
                     Font font, Component navigation, Component previewHint, StellarJadeLayout budget) {
            this.panel = panel;
            this.target = target;
            this.accessor = accessor;
            this.device = device;
            this.recipe = recipe;
            this.receipt = receipt;
            this.preview = preview;
            this.pages = pages;
            this.width = width;
            panelHeight = height;
            this.bootHeight = bootHeight;
            this.section = section;
            this.font = font;
            this.navigation = navigation;
            this.previewHint = previewHint;
            this.budget = budget;
            var side = accessor.getSide();
            this.light = target.level().getMaxLocalRawBrightness(side == null ? target.pos() : target.pos().relative(side));
            int fullHeight = height + (section == null ? 0 : section.height()) + NAVIGATION;
            fitScale = Math.min(1, Math.min((float) budget.width() / width, (float) budget.height() / fullHeight));
            size = new Vec2((float) Math.ceil(width * fitScale), (float) Math.ceil(fullHeight * fitScale));
            tag(UID);
        }

        @Override
        public Vec2 getSize() { return size; }

        @Override
        public String getMessage() {
            return panel.hasTarget(target) ? panel.narration() + (section == null ? "" : ". " + section.message()) : "";
        }

        @Override
        public void render(GuiGraphics graphics, float x, float y, float right, float bottom) {
            this.x = x;
            this.y = y;
            rendered = true;
            if (panel.hasTarget(target)) drawPanel(graphics, x, y);
        }

        void drawPanel(GuiGraphics graphics, float x, float y) {
            var pose = graphics.pose();
            pose.pushPose();
            try {
                pose.translate(x, y, 0);
                if (fitScale < 1) pose.scale(fitScale, fitScale, 1);
                panel.draw(graphics, 0, 0, panelHeight, bootHeight);
                int footer = panelHeight;
                if (section != null) {
                    if (!panel.departing()) section.draw(panel, graphics, font, 0, footer, width);
                    footer += section.height();
                }
                if (!panel.departing()) {
                    int right = preview ? Math.min(width / 2, font.width(previewHint)) : 0;
                    line(graphics, font, navigation, 6, footer + 1, width - 12 - right, 0xffa5b9cb);
                    if (preview) line(graphics, font, previewHint, width - right - 6, footer + 1, right, 0xffa5b9cb);
                }
            } finally {
                pose.popPose();
            }
        }
    }
}
