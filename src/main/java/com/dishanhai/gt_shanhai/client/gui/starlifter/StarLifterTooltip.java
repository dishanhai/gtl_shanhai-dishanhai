package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.client.loading.BrandLoading;
import com.mojang.datafixers.util.Either;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.DShanhaiAttributionAPI;
import com.dishanhai.gt_shanhai.client.ShanhaiKeyMappings;
import com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips;
import com.dishanhai.gt_shanhai.client.gui.chaos.ChaosWorkbenchScreen;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipInput;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTierBlock;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion;
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation;
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.gui.starlifter.StarLifterDossier.*;
import static com.dishanhai.gt_shanhai.client.gui.starlifter.StarLifterDossierArt.smooth;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StarLifterTooltip {
    private static final StarLifterTooltip TOOLTIP = new StarLifterTooltip();
    private static final int MARGIN = 5, LIGHT = 0xF000F0, CACHE_SIZE = 108;
    private static final int VIEW_MIN_WIDTH = 72, VIEW_MIN_HEIGHT = 104;
    private static final long EXIT_MS = 105, FOLD_MS = 145, SWAP_MS = 175, WARM_MS = 850;
    private static final class SourceMod {
        static final String NAME = ModList.get().getModContainerById(GTDishanhaiMod.MOD_ID)
                .map(mod -> mod.getModInfo().getDisplayName()).orElse(GTDishanhaiMod.MOD_ID);
    }

    private enum State { HIDDEN, ENTERING, ACTIVE, PAGE_TRANSITION, ITEM_TRANSITION, EXITING }
    private record LayoutKey(Font font, Language language, int width, int height,
                             StarLifterTooltipProfile profile, int tier, int attribution, int footerHeight, Controls controls) {}
    private static final class Layer {
        final InterruptibleAnimation opacity = track();
        final InterruptibleAnimation offset = track();
        StarLifterDossier dossier;
        List<FormattedCharSequence> footer = List.of();
        int mode, page;
        float alpha, y;
        long started;
        int duration;
    }

    private final StarLifterDossierArt art = new StarLifterDossierArt();
    private final MillenniumTooltipArt millenniumArt = new MillenniumTooltipArt(art);
    private final InterruptibleAnimation opacity = track(), width = track(), height = track();
    private final Layer[] layers = {new Layer(), new Layer(), new Layer(), new Layer()};
    private final int[] pages = new int[3];
    private final LinkedHashMap<LayoutKey, StarLifterDossier> layouts = new LinkedHashMap<>(CACHE_SIZE, .75f, true);
    private final LayoutWarmup warmup = new LayoutWarmup();
    private Layer active;
    private StarLifterDossier dossier;
    private State lifecycle = State.HIDDEN;
    private Screen owner;
    private boolean shown, foreign, contrast, reportedFailure;
    private TooltipPositionResolver.Side side;
    private List<Rect> exclusions = List.of();
    private Rect anchor, hoveredBounds;
    private int x, y, hoverX, hoverY, viewWidth, viewHeight, mode, direction, quality;
    private int bootDuration, startAccent, targetAccent;
    private long epoch, lastSeen, changedAt, pressedAt, accentChangedAt;
    private long frame, lastTooltipFrame;
    private int pressedIcon;
    private ItemStack gatheredStack = ItemStack.EMPTY;
    private boolean gatheredHasComponent;
    private final List<FormattedText> gatheredFooter = new ArrayList<>();
    private List<FormattedText> wrappedFooterSource = List.of();
    private List<FormattedCharSequence> wrappedFooter = List.of();
    private Font wrappedFont;
    private int wrappedWidth;
    private int attribution;

    private static InterruptibleAnimation track() {
        return ShBetterUiApi.motion().animation(Spring.PANEL, 0);
    }

    private static void to(InterruptibleAnimation value, float target, long now, long duration) {
        if (duration == 0) value.snapTo(target);
        else if (target != value.target()) {
            value.blendTo(target, now, 0, duration, InterruptibleAnimation.BlendCurve.SMOOTHSTEP);
        }
    }

    @SubscribeEvent
    public static void beginFrame(TickEvent.RenderTickEvent event) {
        var tooltip = TOOLTIP;
        if (event.phase == TickEvent.Phase.START) {
            tooltip.frame++;
            tooltip.shown = false;
            tooltip.foreign = false;
        } else if (!tooltip.shown) {
            tooltip.warmOneLayout();
        }
    }

    public static void tooltip(RenderTooltipEvent.Pre event) {
        var tooltip = TOOLTIP;
        var stack = event.getItemStack();
        var profile = profile(stack);
        if (profile == null) {
            if (!stack.isEmpty() && tooltip.owner != null) tooltip.foreign = true;
            return;
        }
        var screen = Minecraft.getInstance().screen;
        boolean gathered = tooltip.gatheredStack == stack;
        boolean nativeContent = gathered && tooltip.gatheredHasComponent || stack.hasCustomHoverName()
                || Minecraft.getInstance().options.advancedItemTooltips;
        tooltip.gatheredStack = ItemStack.EMPTY;
        if (nativeContent || screen == null || !Minecraft.getInstance().isWindowActive()
                || !ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().themed()
                || ShanhaiUiClientConfig.tooltipDensity() != TooltipTypes.Density.ENGINEERING
                || event.getScreenWidth() < VIEW_MIN_WIDTH
                || event.getScreenHeight() < VIEW_MIN_HEIGHT || !tooltip.art.ready()) {
            tooltip.foreign = true;
            return;
        }
        try (var measurement = StarLifterProfile.begin("StarLifterTooltip", true)) {
            if (tooltip.show(event, screen, profile, gathered ? tooltip.attribution : 0,
                    gathered ? tooltip.gatheredFooter : List.of(), measurement)) event.setCanceled(true);
        } catch (RuntimeException error) {
            tooltip.hide();
            if (!tooltip.reportedFailure) {
                tooltip.reportedFailure = true;
                GTDishanhaiMod.LOGGER.warn("Falling back to the native engineering tooltip", error);
            }
        }
    }

    public static boolean hasDossier(ItemStack stack) { return profile(stack) != null; }

    private static StarLifterTooltipProfile profile(ItemStack stack) {
        return stack.isEmpty() ? null : StarLifterTooltipProfile.find(ForgeRegistries.ITEMS.getKey(stack.getItem()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void nativeContent(RenderTooltipEvent.GatherComponents event) {
        var stack = event.getItemStack();
        var profile = profile(stack);
        if (profile == null) return;
        boolean terminal = profile == StarLifterTooltipProfile.TERMINAL;
        var tooltip = TOOLTIP;
        tooltip.gatheredStack = stack;
        tooltip.gatheredHasComponent = false;
        tooltip.attribution = 0;
        tooltip.gatheredFooter.clear();
        var elements = event.getTooltipElements();
        if (tooltip.art.waiting()) {
            elements.add(Either.left(Component.translatable("gui.gt_shanhai.loading.brand.illustrations")));
            elements.add(Either.right(BrandLoading.TooltipWait.ENGINEERING));
            tooltip.gatheredHasComponent = true;
            return;
        }
        for (int i = 0; i < elements.size(); i++) {
            var text = elements.get(i).left().orElse(null);
            if (text == null) {
                tooltip.gatheredHasComponent = true;
                return;
            }
            if (i == 0) continue;
            if (text instanceof Component line && line.getContents() instanceof TranslatableContents localized
                    && localized.getKey().equals("gt_shanhai.brand.affiliation")
                    && Arrays.asList(localized.getArgs()).contains(BrandRegistry.STELLAR.getCode())) {
                if (terminal) tooltip.gatheredFooter.add(terminalAffiliation().withStyle(line.getStyle()));
                continue;
            }
            if (owned(profile, text)) continue;
            String visible = ChatFormatting.stripFormatting(text.getString());
            if (visible == null || visible.isBlank() || visible.equals(SourceMod.NAME)) continue;
            if (visible.equals(DShanhaiAttributionAPI.addedText())) {
                tooltip.attribution = 1;
            } else if (visible.equals(DShanhaiAttributionAPI.modifiedText())) {
                tooltip.attribution = 2;
            } else {
                tooltip.gatheredFooter.add(text);
            }
        }
    }

    private static boolean owned(StarLifterTooltipProfile profile, FormattedText text) {
        if (text instanceof Component component && component.getContents() instanceof TranslatableContents localized) {
            String key = localized.getKey();
            if (profile.millennium()) return MillenniumDossier.replaces(profile, key);
            if (key.startsWith("gt_shanhai.star_lifter.") || key.startsWith("block.gt_shanhai.star_lifter_")
                    || key.startsWith("gt_shanhai.engineering.") || key.equals("gt_shanhai.uuhi.signature")
                    || key.startsWith(StarLifterTooltipProfile.RESONANCE_TEXT)) return true;
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void afterScreen(ScreenEvent.Render.Post event) {
        var tooltip = TOOLTIP;
        if (tooltip.owner != event.getScreen() || tooltip.shown || tooltip.lifecycle == State.HIDDEN) return;
        // Recipe viewers may submit their overlay after this listener. Wait for a missed render tick.
        if (tooltip.frame - tooltip.lastTooltipFrame <= 1) return;
        long now = ShBetterUiApi.motion().nowMs();
        if (tooltip.foreign || tooltip.quality == 0
                || Math.abs(event.getMouseX() - tooltip.hoverX) + Math.abs(event.getMouseY() - tooltip.hoverY) > 8) {
            tooltip.hide();
            return;
        }
        tooltip.lifecycle = State.EXITING;
        to(tooltip.opacity, 0, now, EXIT_MS);
        if (tooltip.opacity.sample(now) < .018f) {
            tooltip.hide();
        } else {
            try (var measurement = StarLifterProfile.begin("StarLifterTooltip.Exit", true)) {
                tooltip.draw(event.getGuiGraphics(), now, measurement);
            }
        }
    }

    @SubscribeEvent
    public static void screenClosing(ScreenEvent.Closing event) {
        if (TOOLTIP.owner == event.getScreen()) {
            TOOLTIP.hide();
            TOOLTIP.owner = null;
            TOOLTIP.dossier = null;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pageKeys(ScreenEvent.KeyPressed.Pre event) {
        var tooltip = TOOLTIP;
        var key = InputConstants.getKey(event.getKeyCode(), event.getScanCode());
        var previous = ShanhaiKeyMappings.TOOLTIP_PREVIOUS_PAGE;
        var next = ShanhaiKeyMappings.TOOLTIP_NEXT_PAGE;
        int step = matchesPageKey(previous, key) ? -1 : matchesPageKey(next, key) ? 1 : 0;
        if (step == 0) return;
        int mode = state(SeriesTooltipInput.details(), SeriesTooltipInput.topology());
        if (!tooltip.canPage(event.getScreen(), mode)) return;
        if (tooltip.turnPage(mode, step, step < 0 ? CONTROL_TILE : CONTROL_TILE + 1)) event.setCanceled(true);
    }

    private static boolean matchesPageKey(KeyMapping binding, InputConstants.Key key) {
        if (binding == null || binding.isUnbound()) return false;
        // Shift and Ctrl switch the dossier's content layer and remain held while paging.
        return binding.getKeyModifier() == KeyModifier.NONE
                ? binding.getKey().equals(key) && binding.getKeyConflictContext().isActive()
                : binding.isActiveAndMatches(key);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void pageWheel(ScreenEvent.MouseScrolled.Pre event) {
        var tooltip = TOOLTIP;
        double delta = event.getScrollDelta();
        if (delta == 0 || !SeriesTooltipInput.detailsHeld() || !wheelAllowed(event.getScreen())
                || !tooltip.canPage(event.getScreen(), ENGINEERING)) return;
        if (tooltip.turnPage(ENGINEERING, delta > 0 ? -1 : 1, CONTROL_TILE + 2)) event.setCanceled(true);
    }

    private boolean canPage(Screen screen, int requestedMode) {
        var client = Minecraft.getInstance();
        if (owner != screen || active == null || foreign || !client.isWindowActive()
                || client.mouseHandler.isLeftPressed() || lifecycle == State.HIDDEN || lifecycle == State.EXITING
                || frame - lastTooltipFrame > 1 || dossier.pages[requestedMode].length <= 1
                || com.dishanhai.gt_shanhai.client.gui.TooltipNumberDetails.isActive(screen)) return false;
        var window = client.getWindow();
        int pointerX = (int) (client.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        int pointerY = (int) (client.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        return hoveredBounds.intersection(new Rect(pointerX, pointerY, 1, 1)) > 0;
    }

    private static boolean wheelAllowed(Screen screen) {
        return screen instanceof AbstractContainerScreen<?> container
                && screen.getClass().getName().startsWith("net.minecraft.")
                && !ModList.get().isLoaded("emi") && !ModList.get().isLoaded("roughlyenoughitems")
                && container.getSlotUnderMouse() != null && container.getMenu().getCarried().isEmpty();
    }

    private static Controls controls(boolean wheel) {
        var previous = ShanhaiKeyMappings.TOOLTIP_PREVIOUS_PAGE;
        var next = ShanhaiKeyMappings.TOOLTIP_NEXT_PAGE;
        if (previous == null || next == null) return Controls.defaults();
        var details = ShanhaiKeyMappings.SERIES_TOOLTIP_DETAILS;
        var research = ShanhaiKeyMappings.SERIES_TOOLTIP_TOPOLOGY;
        return new Controls(previous.isUnbound() ? "" : previous.getTranslatedKeyMessage().getString(), previous.isDefault(),
                next.isUnbound() ? "" : next.getTranslatedKeyMessage().getString(), next.isDefault(), wheel,
                details != null && details.isUnbound() ? "" : SeriesTooltipInput.detailsKey().getString(),
                research != null && research.isUnbound() ? "" : SeriesTooltipInput.topologyKey().getString(),
                ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().defaultDetails());
    }

    private boolean turnPage(int requestedMode, int step, int icon) {
        int previous = pages[requestedMode];
        int next = Mth.clamp(previous + step, 0, dossier.pages[requestedMode].length - 1);
        if (next == previous) return false;
        pages[requestedMode] = next;
        pressedAt = ShBetterUiApi.motion().nowMs();
        pressedIcon = icon;
        direction = step;
        return true;
    }

    static int state(boolean shift, boolean ctrl) {
        return shift ? ENGINEERING : ctrl ? PROJECT : OVERVIEW;
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class DossierResources {
        @SubscribeEvent
        public static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(TOOLTIP.art::trackedReload);
            event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
                TOOLTIP.layouts.clear();
                TOOLTIP.warmup.reset();
                TOOLTIP.dossier = null;
                TOOLTIP.wrappedFooterSource = List.of();
                TOOLTIP.wrappedFooter = List.of();
                TOOLTIP.hide();
            });
        }

        @SubscribeEvent
        public static void registerShader(RegisterShadersEvent event) {
            try {
                StarLifterTooltipSky.register(event);
            } catch (IOException | RuntimeException failure) {
                GTDishanhaiMod.LOGGER.warn("Unable to load the Star Lifter tooltip sky shader", failure);
            }
        }
    }

    private static int layoutWidth(int width, StarLifterTooltipProfile profile) {
        int preferred = profile.controller() ? 290 : 268;
        return Math.min(Math.min(preferred, ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().width()), width - 2 * MARGIN);
    }

    private static int layoutHeight(int height) {
        int readingHeight = Math.min(356, Math.max(156, height * 2 / 3));
        return Math.min(readingHeight, height - 2 * MARGIN - 3);
    }

    private StarLifterDossier layout(Font font, int width, int height, StarLifterTooltipProfile profile,
                                     int tier, int attribution, int footerHeight, Controls controls) {
        var key = new LayoutKey(font, Language.getInstance(), width, height, profile, tier, attribution, footerHeight, controls);
        var cached = layouts.get(key);
        try (var ignored = StarLifterProfile.begin(cached == null ? "StarLifterTooltip.CacheMiss" : "StarLifterTooltip.CacheHit", false)) {
            if (cached != null) return cached;
            var locale = Minecraft.getInstance().getLanguageManager().getSelected();
            var built = new StarLifterDossier(font, width, height, locale, profile, tier, art.reference, attribution, footerHeight, controls);
            if (layouts.size() >= CACHE_SIZE) layouts.pollFirstEntry();
            layouts.put(key, built);
            return built;
        }
    }

    /** Only speculative layout uses this cursor. A hovered item always goes through show(). */
    static final class LayoutWarmup {
        private static final StarLifterTooltipProfile[] PROFILES = StarLifterTooltipProfile.values();
        private int width, height, index;

        void reset() {
            index = 0;
        }

        StarLifterTooltipProfile next(Class<? extends Screen> screen, int width, int height) {
            // A Chaos resize must not consume or rewind the inventory's warmup budget.
            if (screen == ChaosWorkbenchScreen.class || width < VIEW_MIN_WIDTH || height < VIEW_MIN_HEIGHT) return null;
            if (this.width != width || this.height != height) {
                this.width = width;
                this.height = height;
                reset();
            }
            return index < PROFILES.length ? PROFILES[index++] : null;
        }
    }

    private void warmOneLayout() {
        var mc = Minecraft.getInstance();
        var screen = mc.screen;
        if (screen == null || !art.ready()) return;
        var profile = warmup.next(screen.getClass(), screen.width, screen.height);
        if (profile == null) return;
        String source = DShanhaiAttributionAPI.isEnabled() ? DShanhaiAttributionAPI.resolveMode(profile.item.toString()) : null;
        int attribution = "added".equals(source) ? 1 : "modified".equals(source) ? 2 : 0;
        layout(mc.font, layoutWidth(screen.width, profile), layoutHeight(screen.height),
                profile, profile.tiered() ? 1 : 0,
                attribution, 0, controls(false));
    }

    private boolean show(RenderTooltipEvent.Pre event, Screen screen, StarLifterTooltipProfile profile, int attribution,
                         List<FormattedText> footer, StarLifterProfile measurement) {
        long now = ShBetterUiApi.motion().nowMs();
        int requestedMode = state(SeriesTooltipInput.details(), SeriesTooltipInput.topology());
        viewWidth = event.getScreenWidth();
        viewHeight = event.getScreenHeight();
        int nextWidth = layoutWidth(viewWidth, profile), availableHeight = layoutHeight(viewHeight);
        exclusions = ShanhaiTooltips.exclusions(screen, viewWidth, viewHeight);
        anchor = new Rect(event.getX(), event.getY(), 1, 1);
        Rect hoveredSlot = null;
        if (screen instanceof AbstractContainerScreen<?> container && container.getSlotUnderMouse() != null) {
            var slot = container.getSlotUnderMouse();
            var box = new Rect(container.getGuiLeft() + slot.x, container.getGuiTop() + slot.y, 16, 16);
            if (box.intersection(anchor) > 0) {
                hoveredSlot = box;
                var contents = new Rect(container.getGuiLeft(), container.getGuiTop(), container.getXSize(), container.getYSize());
                anchor = new Rect(contents.x(), box.y(), contents.width(), box.height());
                int leftWidth = contents.x() - 12 - MARGIN;
                int rightWidth = viewWidth - contents.right() - 12 - MARGIN;
                var leftLane = new Rect(MARGIN, 0, Math.max(0, leftWidth), viewHeight);
                var rightLane = new Rect(contents.right() + 12, 0, Math.max(0, rightWidth), viewHeight);
                for (var exclusion : exclusions) {
                    if (leftLane.intersection(exclusion) > 0) leftWidth = Math.min(leftWidth, exclusion.x() - MARGIN);
                    if (rightLane.intersection(exclusion) > 0) rightWidth = Math.min(rightWidth, exclusion.x() - rightLane.x());
                }
                int lane = Math.max(leftWidth, rightWidth);
                if (lane >= 168) nextWidth = Math.min(nextWidth, lane);
                var obstacles = new ArrayList<>(exclusions);
                obstacles.add(contents);
                exclusions = obstacles;
            }
        }
        var font = event.getFont();
        if (!footer.isEmpty() && (wrappedWidth != nextWidth || wrappedFont != font || !wrappedFooterSource.equals(footer))) {
            wrappedFooterSource = List.copyOf(footer);
            wrappedWidth = nextWidth;
            wrappedFont = font;
            var lines = new ArrayList<FormattedCharSequence>();
            for (var text : footer) lines.addAll(font.split(text, nextWidth - 2 * PAD));
            wrappedFooter = lines;
        }
        var footerLines = footer.isEmpty() ? List.<FormattedCharSequence>of() : wrappedFooter;
        int footerHeight = footerLines.size() * (font.lineHeight + 2);
        int tier = profile.tiered() ? StellarTierBlock.itemTier(event.getItemStack()) : 0;
        Controls controls = controls(wheelAllowed(screen));
        boolean sameItem = dossier != null && dossier.profile == profile && dossier.tier == tier;
        boolean cold = owner != screen || dossier == null || frame - lastTooltipFrame > 1 && now - lastSeen > WARM_MS;
        if (!sameItem || dossier.width != nextWidth || dossier.viewportHeight != availableHeight
                || dossier.font != font || dossier.language != Language.getInstance()
                || dossier.attribution != attribution || dossier.footerHeight != footerHeight || !dossier.controls.equals(controls)) {
            dossier = layout(font, nextWidth, availableHeight, profile, tier, attribution, footerHeight, controls);
        }
        if (!dossier.canRead(requestedMode)) {
            foreign = true;
            return false;
        }

        var scope = ShBetterUiApi.themes().global();
        var preferences = UiPreferences.configured().withTheme(scope);
        var seriesOptions = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        quality = preferences.reducedMotion() || BrandLoading.reducedMotion()
                || !seriesOptions.animated(false) ? 0 : switch (StarLifterMotion.current()) {
            case FULL -> scope.preferences().lowPerformance() ? 1 : 3;
            case STANDARD -> scope.preferences().lowPerformance() ? 1 : 2;
            case MINIMAL -> 1;
            case REDUCED -> 0;
        };
        contrast = preferences.highContrast();
        boolean hidden = lifecycle == State.HIDDEN;
        if (cold || !sameItem) Arrays.fill(pages, 0);
        if (cold) {
            hide();
            epoch = now;
            bootDuration = quality == 0 || !seriesOptions.entrance() ? 0 : ShanhaiUiClientConfig.starLifterTooltipBoot();
            startAccent = targetAccent = profile.accent;
        } else if (!sameItem && now - epoch < bootDuration) {
            bootDuration = Math.min(bootDuration, (int) (now - epoch) + 90);
        }
        owner = screen;
        int previousMode = mode;
        mode = requestedMode;
        pages[mode] = Math.min(pages[mode], dossier.pages[mode].length - 1);
        int finalHeight = dossier.pages[mode][pages[mode]].height();
        int extraWidth = profile.millennium() ? 0 : mode == ENGINEERING ? 18 : mode == PROJECT ? 10 : 0;
        long transitionDuration = quality == 0 || cold || hidden ? 0 : sameItem ? FOLD_MS : SWAP_MS;
        if (sameItem && active != null && active.mode == mode && active.page == pages[mode]) {
            active.dossier = dossier;
        } else {
            int step = previousMode == mode ? direction : Integer.compare(mode, previousMode);
            retarget(now, cold, hidden, sameItem, step == 0 ? 1 : step, transitionDuration);
        }
        active.footer = footerLines;
        to(width, Math.min(viewWidth - 2 * MARGIN, dossier.width + extraWidth), now, transitionDuration);
        to(height, finalHeight, now, quality == 0 || cold || hidden ? 0 : FOLD_MS);
        if (lifecycle == State.EXITING) lifecycle = State.ACTIVE;
        if (quality == 0 || lifecycle == State.ENTERING && now - epoch >= bootDuration
                || lifecycle != State.ENTERING && now - changedAt >= SWAP_MS) lifecycle = State.ACTIVE;
        if (opacity.target() != 1) opacity.snapTo(1);
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        hoverX = (int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        hoverY = (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        hoveredBounds = hoveredSlot == null ? new Rect(hoverX, hoverY, 1, 1) : hoveredSlot;
        if (hidden || cold || !sameItem) side = null;
        shown = true;
        foreign = false;
        lastSeen = now;
        lastTooltipFrame = frame;
        draw(event.getGraphics(), now, measurement);
        return true;
    }

    private void retarget(long now, boolean cold, boolean hidden, boolean sameItem, int step, long duration) {
        changedAt = now;
        lifecycle = cold ? State.ENTERING : !sameItem ? State.ITEM_TRANSITION : State.PAGE_TRANSITION;
        if (targetAccent != dossier.profile.accent) {
            startAccent = accent(now);
            targetAccent = dossier.profile.accent;
            accentChangedAt = now;
        }
        Layer next = null, weakest = null;
        float minimum = Float.POSITIVE_INFINITY;
        for (var candidate : layers) {
            if (candidate.dossier == dossier && candidate.mode == mode && candidate.page == pages[mode]) next = candidate;
            float amount = candidate.opacity.sample(now);
            if (candidate != active && amount < minimum) {
                minimum = amount;
                weakest = candidate;
            }
        }
        if (next == null) {
            next = weakest;
            next.dossier = dossier;
            next.mode = mode;
            next.page = pages[mode];
            next.started = sameItem && active != null ? active.started : now;
            next.duration = sameItem && active != null ? active.duration : cold ? bootDuration : hidden ? 85 : 165;
            next.opacity.snapTo(0);
            next.offset.snapTo(duration == 0 ? 0 : step * 5);
        }
        active = next;
        for (var layer : layers) {
            to(layer.opacity, layer == next ? 1 : 0, now, duration);
            to(layer.offset, layer == next ? 0 : -step * 5, now, duration);
        }
    }

    private void draw(GuiGraphics gui, long now, StarLifterProfile measurement) {
        float alpha = opacity.sample(now);
        if (alpha < .018f || active == null) return;
        float w = Math.min(viewWidth - 2 * MARGIN, width.sample(now));
        float h = Math.min(viewHeight - 2 * MARGIN, height.sample(now));
        int boundsWidth = Math.round(w), boundsHeight = Math.round(h);
        var viewport = TooltipSurface.viewport(viewWidth, viewHeight);
        var where = TooltipPositionResolver.resolve(viewport, anchor, boundsWidth, boundsHeight, exclusions, side);
        if (dossier.profile.millennium()) where = MillenniumDossier.avoidSlot(viewport, where, hoveredBounds);
        side = where.side();
        x = where.bounds().x();
        y = where.bounds().y();
        float time = quality == 0 ? 0 : (now - epoch) * .001f;
        int accent = accent(now);
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        int sourceRgb = blend ? GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB) : 0;
        int destinationRgb = blend ? GL11.glGetInteger(GL14.GL_BLEND_DST_RGB) : 0;
        int sourceAlpha = blend ? GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA) : 0;
        int destinationAlpha = blend ? GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA) : 0;
        var shader = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        gui.enableScissor(x, y, x + boundsWidth, y + boundsHeight);
        gui.pose().pushPose();
        gui.pose().translate(x, y, 400);
        try {
            gui.flush();
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            var base = ShanhaiTooltips.material(TooltipTypes.ARCHIVE, 0xff000000 | accent, viewWidth, viewHeight);
            boolean millennium = dossier.profile.millennium();
            var material = new TooltipTheme(contrast ? 0xff080a13 : millennium ? 0xed0f1717 : 0xfc0a0c19,
                    contrast ? 0xff697b94 : millennium ? 0x4774827d : 0x38423f59, 0, base.shadow(), 0, base.title(), base.body(),
                    base.secondary(), base.muted(), base.good(), base.warning(), base.fault(), base.border(),
                    base.cut(), base.padding(), base.gap(), base.minimumWidth(), base.maximumWidth(),
                    base.enterMs(), base.exitMs());
            TooltipSurface.panel(gui, new Rect(0, 0, boundsWidth, boundsHeight), material, alpha);
            gui.flush();
            var seriesOptions = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
            boolean proxy = seriesOptions.themed() && seriesOptions.proxy();
            boolean controller = dossier.profile.controller();
            boolean drewSky = !millennium && quality >= 2 && StarLifterTooltipSky.draw(gui, w, h, alpha, time,
                    Mth.clamp((hoverX - x - w / 2) * .024f, -3, 3),
                    Mth.clamp((hoverY - y - h / 2) * .024f, -3, 3), accent, quality, proxy && dossier.preview, contrast);
            art.begin(gui);
            boolean frameEnabled = seriesOptions.themed() && seriesOptions.frame();
            if (millennium) {
                millenniumArt.glass(w, h, alpha, frameEnabled, contrast);
            } else {
                if (proxy && dossier.preview && !controller) art.headerLight(w, accent, alpha, contrast);
                if (frameEnabled) art.frame(w, h, alpha, time, quality, 1, accent, controller);
            }
            Layer readable = active;
            float project = 0;
            for (var layer : layers) {
                layer.alpha = layer.opacity.sample(now) * alpha;
                layer.y = layer.offset.sample(now);
                if (layer.mode == PROJECT && layer.dossier != null
                        && layer.dossier.profile == StarLifterTooltipProfile.CONTROLLER) {
                    project = Math.max(project, layer.alpha / alpha);
                }
            }
            if (proxy && dossier.profile == StarLifterTooltipProfile.CONTROLLER && dossier.preview && w >= dossier.width - 26) {
                art.controllerPreview(w - 45, 25, time, quality, alpha, project);
            }
            for (var layer : layers) {
                if (layer.alpha > readable.alpha) readable = layer;
                if (layer.alpha < .025f) continue;
                float reveal = componentPhase(layer, now);
                if (layer.dossier.profile.millennium()) {
                    if (proxy && layer.dossier.preview && w >= layer.dossier.width - 26) {
                        millenniumArt.preview(layer.dossier.profile, time, quality, layer.alpha, layer.mode);
                    }
                } else if (layer.dossier.profile.tiered() && proxy && layer.dossier.preview && w >= layer.dossier.width - 26) {
                    art.componentPreview(layer.dossier.profile, w - 40, 31, reveal, time, quality, layer.alpha,
                            layer.mode, layer.page);
                }
                drawDecorations(layer, w, h, now);
            }
            int vertices = art.end();
            if (!readable.dossier.profile.millennium()) {
                BrandClient.drawAnimated(gui, BrandRegistry.STELLAR, PAD + 1, 9, 12, 1f, alpha);
            }
            StarLifterProfile.draw(measurement, 1 + (drewSky ? 1 : 0) + (vertices > 0 ? 1 : 0),
                    vertices + (drewSky ? 4 : 0), vertices * 24 + (drewSky ? 80 : 0));
            // Geometry can overlap during the crossfade. Use one legible text layer while the ink changes.
            drawContent(gui, readable, h, now, alpha, proxy);
            gui.flush();
        } finally {
            gui.pose().popPose();
            gui.disableScissor();
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.setShader(() -> shader);
            if (blend) {
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(sourceRgb, destinationRgb, sourceAlpha, destinationAlpha);
            } else {
                RenderSystem.disableBlend();
            }
            if (depth) RenderSystem.enableDepthTest();
            else RenderSystem.disableDepthTest();
        }
    }

    private void drawDecorations(Layer layer, float w, float h, long now) {
        var page = layer.dossier.pages[layer.mode][layer.page];
        boolean millennium = layer.dossier.profile.millennium();
        for (var span : page.spans()) {
            float y = span.y() + layer.y;
            if (y < HEADER - 2 || y + 10 > h - 5) continue;
            float alpha = layer.alpha * dataPhase(span.y(), now);
            if (millennium && span.color() == MillenniumTooltipArt.CAUTION && span.text() != null) {
                art.rect(PAD - 2, y - 1, PAD - 1, y + 9, MillenniumTooltipArt.CAUTION, alpha);
            } else if (span.color() == CORE && span.icon() != 0 && layer.mode != OVERVIEW) {
                art.rect(PAD - 2, y - 1, Math.min(w, layer.dossier.width) - PAD, y + 10,
                        layer.dossier.profile.accent, alpha * .10f);
                art.line(PAD - 2, y, PAD - 2, y + 9, 1.35f, layer.dossier.profile.accent, alpha * .68f);
            }
            if (span.icon() > MATERIAL_MARK) {
                for (int i = 0; i < span.icon() - MATERIAL_MARK; i++) {
                    int x = span.x() + i * 2;
                    art.rect(x, y + 5 - i, x + 1, y + 8, span.color(), alpha);
                }
            } else if (span.icon() != 0) {
                art.sprite(span.icon(), span.x(), y, span.iconSize(), span.iconSize(), span.color(), .85f * alpha);
            }
            if (span.heading() && !millennium) {
                float reveal = smooth(bootPhase(now, 105, 240));
                art.line(PAD, y + 10, PAD + (Math.min(w, layer.dossier.width) - 2 * PAD) * reveal,
                        y + 10, 1, layer.dossier.profile.accent, alpha * .52f);
            }
        }
        float footer = page.footerY() + layer.y;
        if (footer <= h - 8) {
            if (millennium) {
                art.rect(2, footer - 4, w - 2, h - 2, MillenniumTooltipArt.JADE, layer.alpha * .06f);
            } else {
                art.line(PAD, footer - 3, Math.min(w, layer.dossier.width) - PAD, footer - 3, 1,
                        VIOLET, layer.alpha * .5f);
            }
            for (var span : page.footer()) {
                int size = span.iconSize();
                float y = span.y() + layer.y;
                if (span.icon() == 0 || y + size > h - 4) continue;
                boolean pressed = span.icon() == pressedIcon && now - pressedAt <= 130;
                art.sprite(span.icon(), span.x(), y, size, size, pressed ? GOLD : BLUE,
                        layer.alpha * (pressed ? 1 : .82f));
            }
        }
    }

    private void drawContent(GuiGraphics gui, Layer layer, float h, long now, float alpha, boolean proxy) {
        var layout = layer.dossier;
        float ink = Math.max(layer.alpha, alpha * .72f);
        float identityAlpha = lifecycle == State.ITEM_TRANSITION ? ink : alpha;
        var pose = gui.pose();
        pose.pushPose();
        boolean millennium = layout.profile.millennium();
        int left = millennium && proxy && layout.preview ? MillenniumTooltipArt.TITLE_X : PAD + 2;
        pose.translate(left, millennium ? 20 : 25, 0);
        pose.scale(layout.titleScale, layout.titleScale, 1);
        write(gui, layout.font, layout.titleText, 0, 0,
                millennium ? MillenniumTooltipArt.PEARL : layout.profile.accent, identityAlpha);
        pose.popPose();
        if (millennium) {
            write(gui, layout.font, layout.wordmark, left, 7, MillenniumTooltipArt.COPPER, identityAlpha);
            write(gui, layout.font, layout.subtitle, left, 39, layout.profile.accent, identityAlpha);
        } else {
            write(gui, layout.font, layout.wordmark, PAD + 14, 11, contrast ? 0xF6F2EE : GOLD, alpha);
            write(gui, layout.font, layout.subtitle, PAD + 2, 39, BODY, identityAlpha);
            write(gui, layout.font, layout.label, PAD + 2, 50, MUTED, identityAlpha);
        }
        var page = layout.pages[layer.mode][layer.page];
        for (var span : page.spans()) drawSpan(gui, layout.font, span, layer.y,
                ink * dataPhase(span.y(), now), h - 5);
        for (var span : page.footer()) drawSpan(gui, layout.font, span, layer.y, ink, h - 4);
        float footerY = page.metadataY() + layer.y;
        for (var line : layer.footer) {
            if (footerY + layout.font.lineHeight > h - 4) break;
            write(gui, layout.font, line, PAD, footerY, MUTED, ink);
            footerY += layout.font.lineHeight + 2;
        }
    }

    private float bootPhase(long now, int from, int to) {
        if (quality == 0 || bootDuration == 0) return 1;
        float time = (now - epoch) * 310f / bootDuration;
        return Mth.clamp((time - from) / (to - from), 0, 1);
    }

    private float componentPhase(Layer layer, long now) {
        if (quality == 0 || layer.duration == 0) return 1;
        float travel = (now - layer.started) / (float) layer.duration;
        return Mth.clamp((travel - .16f) / .59f, 0, 1);
    }

    private float dataPhase(int y, long now) {
        int delay = Math.min(64, Math.max(0, y - HEADER) / 2);
        return .80f + .20f * smooth(bootPhase(now, 95 + delay, 180 + delay));
    }

    private void drawSpan(GuiGraphics gui, Font font, Span span, float offset, float alpha, float clip) {
        float y = span.y() + offset;
        if (span.text() == null || y < HEADER - 2 || y + font.lineHeight > clip) return;
        int color = contrast && (span.color() == MUTED || span.color() == BODY) ? 0xe0e7f2 : span.color();
        if (dossier.profile.millennium() && !contrast) color = switch (color) {
            case BODY -> 0xCDD8D3;
            case MUTED -> 0x9CB3AE;
            case BLUE, VIOLET -> MillenniumTooltipArt.JADE;
            case GOLD -> MillenniumTooltipArt.COPPER;
            default -> color;
        };
        write(gui, font, span.text(), span.x(), y, color, alpha);
    }

    private static void write(GuiGraphics gui, Font font, FormattedCharSequence text, float x, float y, int rgb, float alpha) {
        int a = Math.round(alpha * 255);
        if (a < 5) return;
        font.drawInBatch(text, x, y, a << 24 | rgb & 0xffffff, false, gui.pose().last().pose(),
                gui.bufferSource(), Font.DisplayMode.NORMAL, 0, LIGHT);
    }

    private static int mix(int a, int b, float t) {
        return Math.round(Mth.lerp(t, a >> 16 & 255, b >> 16 & 255)) << 16
                | Math.round(Mth.lerp(t, a >> 8 & 255, b >> 8 & 255)) << 8
                | Math.round(Mth.lerp(t, a & 255, b & 255));
    }

    private int accent(long now) {
        return quality == 0 ? targetAccent
                : mix(startAccent, targetAccent, smooth((now - accentChangedAt) / (float) SWAP_MS));
    }

    private void hide() {
        lifecycle = State.HIDDEN;
        active = null;
        opacity.snapTo(0);
        for (var layer : layers) {
            layer.opacity.snapTo(0);
            layer.dossier = null;
        }
    }
}
