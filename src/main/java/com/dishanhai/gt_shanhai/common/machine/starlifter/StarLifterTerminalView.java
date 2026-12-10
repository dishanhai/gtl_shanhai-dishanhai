package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.client.ShanhaiKeyMappings;
import com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips;
import com.dishanhai.gt_shanhai.client.gui.TooltipNumberDetails;
import com.dishanhai.sh_better_ui.client.gui.tooltip.NumericValue;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipContent;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSession;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.mojang.blaze3d.platform.InputConstants;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.client.culture.TerminalPersonality;
import com.dishanhai.gt_shanhai.client.personnel.PersonnelArchiveRoute;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks;
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringTooltip;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview;
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarBackgroundRenderer;
import com.dishanhai.gt_shanhai.client.loading.BrandLoading;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterVisual;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterEntrance;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterLight;
import com.dishanhai.gt_shanhai.integration.jei.AdaptiveRecipeUI;
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation;
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.client.gui.layout.AlignmentFrame;
import com.dishanhai.sh_better_ui.client.gui.layout.AlignmentGeometry.Rect;
import com.dishanhai.sh_better_ui.client.gui.layout.AlignmentLayout;
import com.dishanhai.sh_better_ui.client.gui.layout.PixelAlignment;
import com.dishanhai.sh_better_ui.kernel.api.motion.SelectionIndicator;
import com.dishanhai.sh_better_ui.kernel.api.layout.SmoothVerticalScroll;
import com.dishanhai.sh_better_ui.kernel.api.layout.VerticalScroll;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeTypeCategory;
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup;
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup;
import com.lowdragmc.lowdraglib.utils.Position;
import com.lowdragmc.lowdraglib.LDLib;
import com.lowdragmc.lowdraglib.jei.JEIPlugin;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IClickableIngredient;
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography;
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.math.BigInteger;

import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminal.*;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSync.Command.*;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSounds.*;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.*;
import static com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion;
import static com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP;

public final class StarLifterTerminalView extends WidgetGroup {
    private final TerminalTypography letters = new TerminalTypography();
    private static final int BASE = 0x9f080e17, WELL = SPACE, PANEL = SURFACE, BRIGHT = INK, ALERT = FAULT;
    private static final EngineeringCatalog.Product CONTROLLER =
            EngineeringCatalog.product(new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter"));
    private static final Component CONTROLLER_PLATE = EngineeringTooltip.plate(CONTROLLER);
    private static final Component ARCHIVE = Component.translatable(EngineeringCatalog.TEXT + "archive");
    private static final String[] PAGES = {"overview", "star", "extraction", "link", "diagnostic", "power", "render",
            "research", "engineering", "legacy", "network", "capture"};
    private static final int RESEARCH = 7, ENGINEERING = 8, LEGACY = 9, NETWORK = 10, CAPTURE_SUPPLY = 11;
    private static final Box CAPTURE_PANEL = new Box(5, 46, 266, 68);
    private static final Box PREVIEW = new Box(5, 46, 145, 68);
    private static final Box DETAIL = new Box(154, 46, 117, 68);
    private static final Box RESEARCH_ENTRY = new Box(159, 49, 107, 16);
    private static final int NAV_Y = 27, NAV_HEIGHT = 18;
    private static final int TOOLBAR_HEIGHT = 14;
    private static final int IMMERSIVE_WIDTH = WIDTH - 10, IMMERSIVE_HEIGHT = 104;

    private final StarLifterControllerMachine machine;
    private final StarLifterTerminalSync sync;
    private final Frame frame;
    private final StarLifterBootLog bootLog = new StarLifterBootLog();
    private final StellarBrandBoot brandBoot = new StellarBrandBoot();
    private final TerminalPersonality personality = new TerminalPersonality();
    private final StellarOperatingHistory operatingHistory;
    private final StellarTerminalHistory telemetry = new StellarTerminalHistory();
    private final RecipeScroll recipeScroll = new RecipeScroll();
    private final StellarEvolutionPages evolutionPages;
    private final StellarResearchCanvas researchCanvas;
    private final StellarResearchWorkspace researchWorkspace;
    private final List<Action> actions = new ArrayList<>();
    private final StarLifterCamera camera = new StarLifterCamera();
    private final StarLifterCamera.Pose[] cameraHistory = new StarLifterCamera.Pose[PAGES.length];
    private final AlignmentLayout layout = new AlignmentLayout(new Rect(0, 0, WIDTH, HEIGHT));
    private final AlignmentLayout.Node contentLayout = layout.node("content", AlignmentFrame.box(new Rect(0, 0, WIDTH, HEIGHT)));
    private final AlignmentLayout.Node previewLayout = layout.node("preview", contentLayout, AlignmentFrame.box(PREVIEW.rect()));
    private final SelectionIndicator selection = new SelectionIndicator();
    private final PageLayer[] layers = new PageLayer[PAGES.length];
    private final InterruptibleAnimation viewportWidth = motion().animation(Spring.PANEL, PREVIEW.w);
    private final InterruptibleAnimation viewportX = motion().animation(Spring.PANEL, PREVIEW.x);
    private final InterruptibleAnimation viewportPresence = motion().animation(Spring.PANEL, 1);
    private final InterruptibleAnimation immersiveMotion = motion().animation(Spring.PANEL, 0);
    private final InterruptibleAnimation stellarFraming = motion().animation(Spring.PANEL, 0);
    private final InterruptibleAnimation transportFraming = motion().animation(Spring.PANEL, 0);
    private final InterruptibleAnimation batchFeedback = motion().animation(Spring.PANEL, 0);
    private final InterruptibleAnimation progress = motion().animation(Spring.PANEL, 0);
    private final InterruptibleAnimation connection = motion().animation(Spring.PANEL, 0);
    private final InterruptibleAnimation ringEmphasis = motion().animation(Spring.PANEL, 0);
    private final InterruptibleAnimation engineering = motion().animation(Spring.PANEL, 0);
    private final InterruptibleAnimation toolsReveal = motion().animation(Spring.PANEL, 0);
    private final InterruptibleAnimation statusFade = motion().animation(Spring.HOVER, 1);
    private final StellarBackgroundRenderer background = new StellarBackgroundRenderer();
    private final InterruptibleAnimation transparency = motion().animation(Spring.PANEL, 0);
    private final com.dishanhai.sh_better_ui.client.gui.scaled.SpringTable<Box> feedback = motion().springTable(Spring.HOVER);
    private final VerticalScroll diagnosticScroll = new VerticalScroll();
    private final SmoothVerticalScroll diagnosticMotion = new SmoothVerticalScroll(diagnosticScroll);
    private final VerticalScroll recipeOffset = new VerticalScroll();
    private final SmoothVerticalScroll recipeMotion = new SmoothVerticalScroll(recipeOffset);
    private GTRecipe displayedRecipe;
    private boolean showItems = true, showFluids = true;
    private int statusFrom = MUTED, statusTarget = MUTED;
    private double sceneTime;
    private BigInteger reserveAmount = BigInteger.ZERO, accessibleReserve = BigInteger.ZERO, energyPerJob = BigInteger.ZERO;
    private String exactReserve = "", exactAccessible = "", exactEnergyPerJob = "";
    private Hit tooltip;
    private int page, ring = -1;
    private boolean observedLegacy, hasLegacy;
    private Box focus, preview = PREVIEW, zoomSlider;
    private final StellarPlasmaSpectrum.Selection plasma = new StellarPlasmaSpectrum.Selection();

    StellarPlasmaSpectrum.Selection plasmaSelection() { return plasma; }
    private Action pressed;
    private AlignmentLayout.View previewBounds;
    private double lastGuiScale;
    private Rect lastViewport;
    private int pointerX, pointerY, actionShift, contentGrowth;
    private boolean paused, stellarOnly = true, locateFault, outgoing, reduced;
    private int captureOrigin;
    private Box captureFocus;
    private boolean isolateRing, independentTime, exploded, transparent;
    private boolean immersive, cameraMenu, compactNavigation;
    private InventoryBay inventoryBeforeImmersion;
    private float opening = 1, fitSpan = 1.47f;
    private boolean zoomFocused;
    private float zoomBeforeDrag = Float.NaN;
    private float opacity = 1;
    private long now;
    private final TooltipSession hoverTip = new TooltipSession();
    private net.minecraft.client.gui.screens.Screen tooltipOwner;
    private double modelTick, modelOffset, modelRingTick;
    private double modelGameTick;
    private long modelStart = Long.MIN_VALUE;
    private long observationFrame;
    private long lastRingClick = Long.MIN_VALUE;
    private boolean modelMoving;
    private GTRecipe progressRecipe;
    private long completedBatches = -1;
    private int progressValue, progressTotal;
    private int scannedRing = -1;
    private long ringScanStart;
    private boolean previewDrawn;
    private boolean observedConnection;
    private boolean observedFault, previousFault;
    private long linkActivatedAt = Long.MIN_VALUE;
    private final String controllerName;

    StarLifterTerminalView(StarLifterControllerMachine machine, StarLifterTerminalSync sync, Frame frame) {
        super(0, 0, WIDTH, HEIGHT);
        this.machine = machine;
        controllerName = "controller:" + machine.getPos().asLong();
        this.sync = sync;
        this.frame = frame;
        operatingHistory = StellarOperatingHistory.of(machine);
        evolutionPages = new StellarEvolutionPages(sync, new StellarEvolutionPages.Host() {
            public void panel(GuiGraphics g, int x, int y, int width, int height) {
                StarLifterTerminalView.this.panel(g, new Box(x, y, width, height));
            }
            public void line(GuiGraphics g, Component text, int x, int y, int width, int color) {
                StarLifterTerminalView.this.line(g, text, x, y, width, color);
            }
            public void button(int x, int y, int width, int height, Component text, int color,
                               boolean selected, boolean enabled, Runnable action) {
                add(new Box(x, y, width, height), "text", text, color, selected, enabled, null, action);
            }
            public void tooltip(int x, int y, int width, int height, Component text) {
                tooltip = new Hit(new Box(x, y, width, height), text);
            }
            public void openEngineering() { select(ENGINEERING); }
            public void openResearchWorkspace() { StarLifterTerminalView.this.openResearchWorkspace(false); }
            public void replayResearchWorkspace() { StarLifterTerminalView.this.openResearchWorkspace(true); }
            public void playSubmit() { SUBMIT.play(); }
        });
        researchCanvas = evolutionPages.getCanvas();
        researchWorkspace = new StellarResearchWorkspace(sync, researchCanvas, this, this::openResearchReference);
        frame.attach(this);
        sync.onFeedback(response -> {
            if (StellarResearchOverlay.isActive(Minecraft.getInstance().screen)) {
                researchWorkspace.researchFeedback(response);
            } else if (response.successful() && response.command() == StarLifterTerminalSync.Command.EVOLUTION_UPGRADE) {
                TREE_UPGRADE.play();
            } else {
                (response.successful() ? SUCCESS : REJECT).play();
            }
        });
        for (int i = 0; i < layers.length; i++) {
            layers[i] = new PageLayer(motion().animation(Spring.PANEL, i == 0 ? 1 : 0), motion().animation(Spring.PANEL, 0));
        }
        setClientSideWidget();
        recipeScroll.setClientSideWidget();
        recipeScroll.setXScrollBarHeight(3).setYScrollBarWidth(3);
        recipeScroll.setVisible(false).setActive(false);
        addWidget(recipeScroll);
    }

    private record Box(int x, int y, int w, int h) {
        boolean contains(double px, double py) { return px >= x && px < x + w && py >= y && py < y + h; }
        Box translate(int dx, int dy) { return new Box(x + dx, y + dy, w, h); }
        Rect rect() { return new Rect(x, y, w, h); }
        static Box pixels(Rect rect) {
            int x = (int) Math.round(rect.x()), y = (int) Math.round(rect.y());
            return new Box(x, y, (int) Math.round(rect.right()) - x, (int) Math.round(rect.bottom()) - y);
        }
    }

    private record Action(Box box, Box anchor, String icon, Component text, int color, boolean selected, boolean enabled,
                          float opacity, Component feedback, StarLifterTerminalSounds cue, Runnable run,
                          boolean pending, boolean pinned) {
        Action(Box box, Box anchor, String icon, Component text, int color, boolean selected, boolean enabled,
               float opacity, Component feedback, StarLifterTerminalSounds cue, Runnable run) {
            this(box, anchor, icon, text, color, selected, enabled, opacity, feedback, cue, run, false, false);
        }

        void activate() {
            if (cue != null) cue.play();
            run.run();
        }
    }
    private record MetricValue(Component label, BigInteger amount, Component unit) {
        NumericValue numeric() { return NumericValue.measured(label, amount, unit); }
    }

    private record Hit(Box box, Component text, TooltipTypes.Type type, List<MetricValue> values) {
        Hit(Box box, Component text) { this(box, text, TooltipTypes.ACTION); }
        Hit(Box box, Component text, TooltipTypes.Type type) { this(box, text, type, List.of()); }
    }
    private record PageLayer(InterruptibleAnimation opacity, InterruptibleAnimation x) {}

    private static final class RecipeScroll extends DraggableScrollableWidgetGroup {
        RecipeScroll() { super(10, 86, 162, 27); }
        int contentHeight() { return maxHeight; }

        @Override public Object getXEIIngredientOverMouse(double x, double y) {
            return isVisible() && isActive() && isMouseOverElement(x, y) ? super.getXEIIngredientOverMouse(x, y) : null;
        }
    }

    @Override
    public void drawInBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int ox = getPosition().x, oy = getPosition().y;
        int mx = mouseX - ox, my = mouseY - oy;
        pointerX = mx;
        pointerY = my;
        now = motion().nowMs();
        var level = Minecraft.getInstance().level;
        sceneTime = frameTick(partialTick);
        reduced = reducedMotion();
        opening = frame.entrance(now);
        boolean minimal = StarLifterMotion.current() == StarLifterMotion.MINIMAL;
        try (var profile = StarLifterTerminalPreview.profile("Animation")) {
            try (var cameraProfile = StarLifterTerminalPreview.profile("Camera")) {
                if (!StarLifterFullscreen.isReturning(Minecraft.getInstance().screen)) camera.advance(now, reduced || minimal);
            }
            contentGrowth = frame.inventorySpace();
            layoutPreview();
            diagnosticMotion.advance(now, reduced);
            if (page == 2) {
                int height = 27 + contentGrowth;
                if (recipeScroll.getSize().height != height) recipeScroll.setSize(162, height);
                recipeOffset.resize(recipeScroll.contentHeight(), height - 3);
                if (recipeMotion.advance(now, reduced)) recipeScroll.setScrollYOffset((int) Math.round(recipeOffset.offset()));
            }
            feedback.sweep(now);
        }
        actions.clear();
        tooltip = null;
        zoomSlider = null;
        var status = sync.group("status");
        long batches = sync.group("progress").getLong("completed");
        if (completedBatches >= 0 && batches > completedBatches) {
            batchFeedback.snapTo(1);
            batchFeedback.blendTo(0, now, 0, 400, SMOOTHSTEP);
        }
        if (sync.ready()) completedBatches = batches;
        boolean formed = status.getBoolean("formed");
        if (sync.ready()) {
            var evolution = sync.group("evolution");
            boolean legacyNow = evolution.getBoolean("legacy");
            if (observedLegacy && !hasLegacy && legacyNow && !immersive
                    && !StellarResearchOverlay.isActive(Minecraft.getInstance().screen)) {
                if (!openResearchWorkspace(true)) {
                    select(LEGACY);
                    if (evolution.getBoolean("legacyOmega")) evolutionPages.startLegacy(now);
                }
            }
            rememberLegacy(legacyNow);
            if (evolution.contains("stage")) evolutionPages.observeStage(evolution.getInt("stage"), evolution.getInt("operating"), now);
        }
        boolean depleted = sync.group("reserve").getBoolean("depleted");
        var structure = sync.group("structure");
        boolean structureFault = structure.contains("pos") || structure.getBoolean("unloaded");
        var visual = readVisual(status);
        boolean fault = structureFault || depleted || visual.mode() == StarLifterVisualState.Mode.FAULT;
        if (sync.ready()) {
            if (observedFault && fault && !previousFault) REJECT.play();
            previousFault = fault;
            observedFault = true;
        }
        String link = sync.group("link").getString("state");
        updateConnection(link);
        g.pose().pushPose();
        try {
            g.pose().translate(ox, oy, 0);
            previewDrawn = false;
            boolean fullBoot = frame.fullEntrance();
            if (opening > .31f) {
                float surface = phase(opening, .31f, .79f);
                int left = Mth.lerpInt(surface, 120, 0);
                int top = Mth.lerpInt(surface, 57, 0);
                fill(g, new Box(left, top, WIDTH - left * 2, HEIGHT - top * 2),
                        Math.round(159 * surface) << 24 | BASE & 0xffffff);
            }
            float title = frame.minimalEntrance() ? 1 : fullBoot ? phase(opening, .045f, .18f) : phase(opening, .19f, .56f);
            if (title > 0) {
                g.enableScissor(ox + 5, oy + 4, ox + 6 + Math.round(148 * title), oy + 29);
                try {
                    BrandClient.draw(g, BrandRegistry.GROUP, 5, 8, 10);
                    BrandClient.draw(g, BrandRegistry.STAR_HARVESTER, 16, 8, 10);
                    line(g, t("title"), 27, 6, 121, GOLD, Role.TITLE, 12);
                    if (!immersive) line(g, CONTROLLER_PLATE, 27, 18, 121, MUTED);
                    g.flush();
                } finally {
                    g.disableScissor();
                }
            }
            Component state = terminalStatus(status, sceneTime);
            float skip = fullBoot ? phase(opening, .018f, .085f) * (1 - phase(opening, .89f, 1)) : 0;
            opacity = fullBoot ? phase(opening, .755f, .93f) : phase(opening, .29f, .58f);
            int stateInk = stateColor(visual, fault);
            StarLifterTerminalGlyphs.draw(g, "status_orbit", 151, 5, 10, tint(stateInk),
                    reduced || paused ? 0 : (float) (visual.ringTicks(sceneTime) % 720) * .008726646f);
            if (visual.resonance()) StarLifterTerminalGlyphs.draw(g, "link", 151, 17, 9, tint(VIOLET));
            line(g, state, 165, 6, 83, stateInk);
            if (!immersive && sync.ready()) {
                opacity = fullBoot ? phase(opening, .80f, .96f) : phase(opening, .37f, .68f);
                line(g, t("link." + link), 165, 18, 83, visual.resonance() ? VIOLET : MUTED);
            }
            var statusLabel = new Box(151, 4, 97, 13);
            if (statusLabel.contains(pointerX, pointerY)) {
                var reason = workbenchReason();
                tooltip = new Hit(statusLabel, reason == null ? state : reason, TooltipTypes.STATUS);
            }
            opacity = 1;
            float immersion = immersiveMotion.sample(now, reduced);
            float navReveal = frame.minimalEntrance() ? 1 : fullBoot ? phase(opening, .74f, .92f) : phase(opening, .20f, .63f);
            int navPage = navigationPage(page);
            float selectedReveal = navPhase(navReveal, navPage);
            int navTop = NAV_Y - Math.round(immersion * 44);
            int navCount = 0;
            if (immersion < .98f) {
                for (int i = 0; i < RESEARCH; i++) {
                    int target = i;
                    float entry = navPhase(navReveal, i);
                    if (entry <= .01f) continue;
                    var anchor = new Box(5 + 38 * i, NAV_Y, 36, NAV_HEIGHT);
                    actions.add(new Action(new Box(anchor.x, navTop + navOffset(entry), 36, NAV_HEIGHT),
                            anchor, PAGES[i], t("page." + PAGES[i]),
                            color(i), navPage == i, !immersive && entry >= .20f, entry,
                            null, page == i ? null : NAVIGATE, () -> select(target)));
                    navCount++;
                }
                selection.target(5 + 38 * navPage, 36, now, reduced || minimal);
                selection.advance(now);
            }
            if (skip > .01f) {
                var anchor = new Box(246, 4, 24, 13);
                actions.add(new Action(anchor.translate(0, Math.round((1 - skip) * 3)), anchor,
                        "play", t("boot.skip"), MUTED, false, skip >= .20f, skip, null, CLOSE, this::interruptEntrance));
            }
            float presence = viewportPresence.sample(now, reduced || minimal);
            if (presence > 0 && Minecraft.getInstance().screen == getGui().getModularUIGui()) viewport(g, partialTick, presence);
            recipeScroll.setVisible(false).setActive(false);
            g.enableScissor(ox + 5, oy + 46, ox + 271, oy + 115 + contentGrowth);
            try {
                boolean snap = reduced || minimal;
                float reveal = frame.minimalEntrance() ? opening : fullBoot ? phase(opening, .79f, .98f) : phase(opening, .36f, .83f);
                float room = 1 - immersion;
                if (room > .01f && reveal > .01f) {
                    for (int i = 0; i < layers.length; i++) {
                        if (i == page) continue;
                        var layer = layers[i];
                        float alpha = layer.opacity.sample(now, snap);
                        if (alpha > .01f) drawPage(g, i, alpha * room * reveal, layer.x.sample(now, snap), true);
                    }
                    var active = layers[page];
                    float panelShift = (page == 2 ? -1 : 1) * (Math.round((1 - reveal) * 35) + Math.round(immersion * 44));
                    float detailOpacity = active.opacity.sample(now, snap) * room * reveal;
                    float detailShift = active.x.sample(now, snap) + panelShift;
                    drawPage(g, page, detailOpacity, detailShift, immersive);
                    if (page == 2 && !plasma.open && !immersive && detailOpacity > .75f) {
                        recipeScroll.setSelfPosition(new Position(10 + Math.round(detailShift), 86));
                        recipeScroll.setVisible(true).setActive(!frame.locksEntrance());
                    }
                    if (page != LEGACY) evolutionPages.promotion(g, now, reduced || minimal || reveal < .95f);
                }
            } finally {
                g.disableScissor();
            }
            if (opening < 1 && (fullBoot || frame.quickEntrance()) && frame.bootElapsed(now) >= 0) {
                drawBoot(g, ox, oy, fullBoot);
            }
            if (!immersive && navReveal >= .85f) {
                var screen = getGui().getModularUIGui();
                boolean fullscreen = StarLifterTerminalDisplay.isActive(screen);
                if (skip <= .01f) {
                    add(new Box(251, 4, 19, 11), "fullscreen",
                            t(fullscreen ? "display.restore" : "display.maximize"), CYAN, fullscreen,
                            fullscreen ? CLOSE : OPEN, () -> StarLifterTerminalDisplay.toggle(screen, frame));
                }
                add(new Box(251, 16, 19, 11), "archive", ARCHIVE, CYAN, false, OPEN,
                        () -> openResearchReference(null));
            }
            float toolbar = fullBoot ? phase(opening, .81f, .99f) : phase(opening, .37f, .73f);
            if (isPreviewPage(page) && toolbar > .01f) {
                opacity = toolbar;
                cameraToolbar(g);
                opacity = 1;
            }
            float footerReveal = fullBoot ? phase(opening, .845f, 1) : phase(opening, .47f, .92f);
            int footer = 121 + contentGrowth + Math.round((1 - footerReveal) * 10);
            if (immersive) {
                add(new Box(182, 15, 88, 12), "fullscreen", t("preview.exit"), CYAN, true, CLOSE, this::toggleImmersive);
            } else if (footerReveal > .05f) {
                opacity = footerReveal;
                g.fill(5, footer - 4, 271, footer - 3, tint(RULE));
                command(new Box(5, footer, 83, 15), "power", t(status.getBoolean("work") ? "action.pause_harvest" : "action.resume_harvest"),
                        status.getBoolean("work"), WORK, status.getBoolean("work") || formed);
                boolean recipesAvailable = recipesAvailable();
                add(new Box(91, footer, 84, 15), "recipe", t("action.recipes"), MUTED, false, recipesAvailable,
                        Component.translatable(recipesAvailable ? "gt_shanhai.tooltip.action.recipe"
                                : "gt_shanhai.tooltip.action.recipe_unavailable"), OPEN, StarLifterTerminalView::openRecipes);
                add(new Box(178, footer, 74, 15), "diagnostic",
                        structureFault ? t("diagnostic.faults", 1) : t("action.diagnostics"),
                        structureFault ? ALERT : MUTED, page == 4, true,
                        Component.translatable("gt_shanhai.tooltip.action.diagnostics"),
                        page == 4 ? null : NAVIGATE, () -> select(4));
                var bay = frame.inventoryBay();
                add(new Box(255, footer, 16, 15), "inventory", t(switch (bay) {
                    case EXPANDED -> "inventory.show_hotbar";
                    case HOTBAR -> "inventory.collapse";
                    case COLLAPSED -> "inventory.expand";
                }), CYAN, bay != InventoryBay.COLLAPSED, bay == InventoryBay.COLLAPSED ? OPEN : CLOSE, frame::toggleInventory);
            }
            try (var profile = StarLifterTerminalPreview.profile("ControlsAndGlyphs")) {
                for (int i = 0; i < actions.size(); i++) {
                    var action = actions.get(i);
                    opacity = action.opacity;
                    drawAction(g, action, mx, my, i < navCount);
                }
            }
            opacity = selectedReveal;
            if (navCount > 0) fill(g, new Box((int) Math.round(selection.y()),
                    navTop + navOffset(selectedReveal) + NAV_HEIGHT - 1,
                    Math.round((float) selection.height() * selectedReveal), 1), color(page));
        } finally {
            opacity = 1;
            g.pose().popPose();
        }
        super.drawInBackground(g, mouseX, mouseY, partialTick);
    }

    private static float navPhase(float reveal, int index) {
        return phase(reveal, index * .07f, .52f + index * .07f);
    }

    private static int navOffset(float reveal) { return Math.round((1 - reveal) * 5); }

    private void layoutPreview() {
        float x = viewportX.sample(now, reduced), width = viewportWidth.sample(now, reduced);
        float immersion = immersiveMotion.sample(now, reduced);
        float growth = frame.inventoryExtent();
        width += overviewExpansion(growth) * layers[0].opacity.sample(now,
                reduced || StarLifterMotion.current() == StarLifterMotion.MINIMAL);
        float extent = frame.minimalEntrance() ? 1 : phase(opening, .07f, .58f);
        float left = Mth.lerp(immersion, x, 5), top = Mth.lerp(immersion, 46, 29);
        float w = Mth.lerp(immersion, width, IMMERSIVE_WIDTH);
        float h = Mth.lerp(immersion, PREVIEW.h, IMMERSIVE_HEIGHT) + growth - TOOLBAR_HEIGHT;
        Rect viewRect;
        if (frame.fullEntrance() && opening < 1) {
            float establish = phase(opening, .05f, .20f), dock = phase(opening, .755f, .99f);
            viewRect = new Rect(Mth.lerp(dock, Mth.lerp(establish, 120, 175), left),
                    Mth.lerp(dock, Mth.lerp(establish, 60, 29), top),
                    Mth.lerp(dock, Mth.lerp(establish, 36, 96), w),
                    Mth.lerp(dock, Mth.lerp(establish, 27, 61), h));
        } else {
            viewRect = new Rect(Mth.lerp(extent, 120, left), Mth.lerp(extent, 60, top),
                    Mth.lerp(extent, 36, w), Mth.lerp(extent, 27, h));
        }
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        if (viewRect.equals(lastViewport) && guiScale == lastGuiScale) return;
        lastViewport = viewRect;
        lastGuiScale = guiScale;
        var content = new Rect(0, 0, WIDTH, HEIGHT + contentGrowth);
        layout.screen(content);
        contentLayout.update(AlignmentFrame.box(content).withClip(content));
        previewLayout.update(AlignmentFrame.box(viewRect));
        layout.resolve(now, reduced);
        var pixels = new PixelAlignment(guiScale);
        previewBounds = previewLayout.current(pixels);
        preview = Box.pixels(previewBounds.renderBounds());
    }

    private void drawBoot(GuiGraphics g, int ox, int oy, boolean full) {
        int elapsed = frame.bootElapsed(now);
        try (var profile = StarLifterTerminalPreview.profile("BootLog")) {
            if (frame.playingBoot()) bootLog.sample(sync, elapsed, StarLifterVisual.PREVIEW.enabled(), previewDrawn, modelTick, now, full);
            float alpha = frame.bootOpacity(now);
            if (full) {
                int shift = Math.round(17 * phase(opening, .73f, .82f));
                g.pose().pushPose();
                try {
                    g.pose().translate(0, shift, 0);
                    bootLog.draw(g, ox, oy + shift, alpha * (1 - phase(opening, .87f, .97f)), now);
                } finally {
                    g.pose().popPose();
                }
                bootLog.drawOrbit(g, 177, 94, 90, alpha);
                bootLog.drawResonance(g, 175, 94, 96, alpha);
            }
            bootLog.drawSummary(g, alpha * (full ? 1 - phase(opening, .976f, 1) : 1), !full, opening);
            if (full) brandBoot.submit(ox, oy, (float) elapsed / StarLifterBootTimeline.DURATION,
                    alpha, sync, this::interruptEntrance);
        }
    }

    private float overviewExpansion(float growth) {
        return Math.min(39, growth * .45f);
    }

    private int overviewExpansion() { return Math.round(overviewExpansion(contentGrowth)); }

    private boolean overPreview(double x, double y) {
        return previewBounds != null && previewBounds.hitTest(x, y);
    }

    private void drawZoomSlider(GuiGraphics g, int left, int right, int top) {
        var slider = new Box(left, top + 3, right - left, 8);
        if (opacity >= .20f) zoomSlider = slider;
        int y = slider.y + 2;
        float ratio = (float) (Math.log(camera.zoom() / StarLifterCamera.MIN_ZOOM)
                / Math.log(StarLifterCamera.MAX_ZOOM / StarLifterCamera.MIN_ZOOM));
        int x = slider.x + Math.round(ratio * (slider.w - 1));
        fill(g, slider, 0xcc14182a);
        g.fill(slider.x, y, slider.x + slider.w, y + 1, tint(RULE));
        g.fill(slider.x, y, x + 1, y + 1, tint(CYAN));
        g.fill(x - 1, slider.y, x + 2, slider.y + slider.h, tint(zoomFocused ? GOLD : CYAN));
        if (zoomSlider != null && slider.contains(pointerX, pointerY)) {
            tooltip = new Hit(slider, t("preview.zoom", Math.round(camera.zoom() * 100)), TooltipTypes.VALUE);
        }
    }

    private void dragZoom(double x) {
        float ratio = Mth.clamp((float) (x - zoomSlider.x) / (zoomSlider.w - 1), 0, 1);
        camera.setZoom((float) (StarLifterCamera.MIN_ZOOM
                * Math.pow(StarLifterCamera.MAX_ZOOM / StarLifterCamera.MIN_ZOOM, ratio)), motion().nowMs());
    }

    private void drawPage(GuiGraphics g, int target, float alpha, float shift, boolean old) {
        outgoing = old;
        opacity = alpha;
        actionShift = Math.round(shift);
        g.pose().pushPose();
        try {
            g.pose().translate(shift, 0, 0);
            switch (target) {
                case 0 -> overview(g);
                case 1 -> stellar(g);
                case 2 -> extraction(g);
                case 3 -> resonance(g);
                case 4 -> diagnostic(g);
                case 5 -> controls(g);
                case 6 -> visuals(g);
                case RESEARCH -> research(g);
                case LEGACY -> {
                    if (!outgoing) evolutionPages.legacy(g, contentGrowth, pointerX, pointerY, now, reduced);
                }
                case NETWORK -> {
                    if (!outgoing) evolutionPages.network(g, contentGrowth, pointerX, pointerY);
                }
                case CAPTURE_SUPPLY -> captureSupply(g);
                default -> throw new IllegalStateException();
            }
        } finally {
            g.pose().popPose();
            actionShift = 0;
            opacity = 1;
            outgoing = false;
        }
    }

    static boolean reducedMotion() {
        return StarLifterMotion.current() == StarLifterMotion.REDUCED
                || !StarLifterVisual.TERMINAL_MOTION.enabled() || UiPreferences.configured().reducedMotion()
                || BrandLoading.reducedMotion();
    }

    private static Component operationState(CompoundTag status, StarLifterLifecycle.Stage stage) {
        return switch (stage) {
            case STANDBY, ACTIVE -> t("state." + status.getString("state"));
            case HIGH_LOAD -> t("state.high_load");
            case DEPLETED -> t("state.depleted");
            default -> t("lifecycle." + stage.name().toLowerCase(Locale.ROOT));
        };
    }

    private static StarLifterVisualState readVisual(CompoundTag status) {
        return StarLifterVisualState.load(status);
    }

    private void overview(GuiGraphics g) {
        int left = 154 + overviewExpansion(), x = left + 6, width = 265 - x;
        var detail = new Box(left, 46, 271 - left, 68 + contentGrowth);
        panel(g, detail);
        line(g, t("overview.telemetry"), x, 51, width, CYAN);
        if (sync.recipe() != null) {
            drawBatchReadout(g, x, 63, width);
        } else {
            line(g, fullObservationStatus(sceneTime), x, 65, width, MUTED);
        }
        line(g, recipeName(), x, 104, width, MUTED);
        float completed = batchFeedback.sample(now);
        if (completed > 0) fill(g, new Box(x, 75, width, 2), Math.round(completed * 145) << 24 | (GOLD & 0xffffff));
        if (contentGrowth >= 26 && sync.ready()) {
            drawReserve(g, x, 116, width);
            add(new Box(x, 132, width, 13), "archive", t("overview.events"), CYAN, false, OPEN, this::openEventLog);
            if (contentGrowth >= 38) drawLatestEvent(g, x, 149, width);
        }
        reasonTooltip(detail);
    }

    private int stateColor(StarLifterVisualState visual, boolean fault) {
        int target = !sync.ready() ? MUTED : fault ? ALERT : accent(visual.stage(sceneTime));
        float blend = statusFade.sample(now, reduced);
        if (target != statusTarget) {
            statusFrom = blendColor(statusFrom, statusTarget, blend);
            statusTarget = target;
            statusFade.snapTo(0);
            statusFade.blendTo(1, now, 0, 180, SMOOTHSTEP);
            blend = reduced ? 1 : 0;
        }
        return blendColor(statusFrom, statusTarget, blend);
    }

    private void drawBatchReadout(GuiGraphics g, int x, int y, int width) {
        double ratio = progressRatio();
        int permille = (int) Math.round(ratio * 1000);
        metric(g, new Box(x, y, width, 10), Component.literal(permille / 10 + "." + permille % 10 + "%"),
                progressLabel(), BRIGHT);
        progress(g, new Box(x, y + 12, width, 3), ratio, CYAN);
        if (sync.group("evolution").contains("stage")) {
            if (!exactEnergyPerJob.isEmpty()) metric(g, new Box(x, y + 19, width, 10),
                    t("overview.job_energy", compact(energyPerJob)), t("overview.job_energy", exactEnergyPerJob), GOLD);
        } else if (sync.recipe() != null) {
            long energy = RecipeHelper.getInputEUt(sync.recipe());
            if (energy > 0) metric(g, new Box(x, y + 19, width, 10), t("recipe.energy", compact(BigInteger.valueOf(energy))),
                    t("recipe.energy", Long.toString(energy)), GOLD);
        }
        var recipe = sync.group("recipe");
        long parallel = StarLifterTerminalSync.displayedParallel(recipe);
        String caption = recipe.contains("harvestParallel") ? "overview.last_parallel" : "recipe.parallel";
        if (parallel > 0) metric(g, new Box(x, y + 30, width, 10), t(caption, compact(BigInteger.valueOf(parallel))),
                    t(caption, Long.toString(parallel)), BRIGHT);
    }

    private void drawReserve(GuiGraphics g, int x, int y, int width) {
        var evolution = sync.group("evolution");
        long capacity = sync.group("cost").getLong("capacity");
        double ratio;
        if (!exactAccessible.isEmpty()) {
            drawAccessibleReserve(g, new Box(x, y, width, 10));
            ratio = evolution.getInt("accessibleReservePermille") / 1000.0;
        } else {
            valueMetric(g, new Box(x, y, width, 10), t("overview.reserve", compact(reserveAmount)),
                    List.of(reserveValue("reserve", reserveAmount, Component.empty())));
            ratio = capacity > 0 ? reserveAmount.doubleValue() / capacity : 0;
        }
        progress(g, new Box(x, y + 12, width, 3), ratio, GOLD);
    }

    private void drawAccessibleReserve(GuiGraphics g, Box box) {
        Component unit = Component.translatable("gt_shanhai.tooltip.reserve_unit");
        Component summary = exactAccessible.isEmpty() ? t("sync") : t("evolution.network.accessible", compact(accessibleReserve));
        valueMetric(g, box, summary, List.of(
                reserveValue("accessible", exactAccessible.isEmpty() ? null : accessibleReserve, unit),
                reserveValue("reserve", exactReserve.isEmpty() ? null : reserveAmount, unit)));
    }

    private void valueMetric(GuiGraphics g, Box box, Component summary, List<MetricValue> values) {
        line(g, summary, box.x, box.y, box.w, GOLD, Role.FIGURE, box.h);
        Box hit = box.translate(actionShift, 0);
        if (!outgoing && hit.contains(pointerX, pointerY)) tooltip = new Hit(hit, null, TooltipTypes.VALUE, values);
    }

    private static MetricValue reserveValue(String label, BigInteger value, Component unit) {
        return new MetricValue(Component.translatable("gt_shanhai.tooltip." + label), value, unit);
    }

    private void metric(GuiGraphics g, Box box, Component value, Component exact, int color) {
        line(g, value, box.x, box.y, box.w, color, Role.FIGURE, box.h);
        var hit = box.translate(actionShift, 0);
        if (!outgoing && hit.contains(pointerX, pointerY)) tooltip = new Hit(hit, exact);
    }

    private void drawLatestEvent(GuiGraphics g, int x, int y, int width) {
        var event = operatingHistory.latest();
        if (event != null) line(g, event.getText(), x, y, width, MUTED);
    }

    private void stellar(GuiGraphics g) {
        panel(g, DETAIL);
        var evolution = sync.group("evolution");
        if (evolution.contains("stage")) {
            stellarEvolution(g, evolution);
            return;
        }
        var reserve = sync.group("reserve");
        var label = t("evolution.entry.enable");
        if (evolution.getBoolean("canActivate")) {
            command(RESEARCH_ENTRY, "star", label, true, EVOLUTION_ACTIVATE, true);
            line(g, t("capture.reserve"), 160, 68, 105, GOLD);
        } else {
            String blocker = evolution.getString("activationBlocker");
            if (blocker.isEmpty()) blocker = sync.ready() ? "unavailable" : "sync";
            add(RESEARCH_ENTRY, "star", label, MUTED, false, false, null, null);
            line(g, t("evolution.entry." + blocker), 160, 68, 105, sync.ready() ? GOLD : MUTED);
        }
        long available = reserve.getLong("remaining"), capacity = sync.group("cost").getLong("capacity");
        progress(g, new Box(160, 82, 105, 3), capacity > 0 ? available / (double) capacity : 0, GOLD);
        line(g, t("capture.ticks", available, capacity), 160, 88, 105, BRIGHT);
        captureEntry(new Box(159, 99, 107, 13));
        var level = Minecraft.getInstance().level;
        var visual = readVisual(sync.group("status"));
        float retained = visual.reserveFraction(modelStart == Long.MIN_VALUE && level != null ? level.getGameTime() : modelGameTick);
        long radius = Math.round(StarLifterGeometry.STAR_RADIUS * StarLifterGeometry.DEFAULT_RADIUS
                * StarLifterGeometry.photosphereScale(retained));
        if (!outgoing && preview.contains(pointerX, pointerY)) {
            tooltip = new Hit(preview, t("capture.chart_hint",
                    radius, StarLifterGeometry.DEFAULT_RADIUS), TooltipTypes.TELEMETRY);
        }
    }

    private void captureEntry(Box box) {
        add(box, "power", t("capture.supply"), captureBlocked() ? ALERT : GOLD, false, true,
                captureBlocked() ? StellarCaptureSupply.recoveryHint(sync.evolvedCapture())
                        : t("capture.supply"),
                OPEN, () -> {
                    if (!frame.checkInventoryIdle()) return;
                    captureOrigin = page;
                    captureFocus = box;
                    select(CAPTURE_SUPPLY);
                    focus = new Box(11, 99, 89, 13);
                });
    }

    private void closeCaptureSupply() {
        select(captureOrigin);
        focus = captureFocus;
    }

    private void captureSupply(GuiGraphics g) {
        panel(g, CAPTURE_PANEL);
        if (outgoing) return;
        var supply = StellarCaptureSupply.read(sync, Minecraft.getInstance().player.getInventory());
        line(g, t("capture.supply"), 11, 51, 93, GOLD);
        for (int i = 0; i < supply.materials().size(); i++) {
            var material = supply.materials().get(i);
            var stack = new ItemStack(material.item());
            int x = 12 + i % 4 * 23, y = 62 + i / 4 * 18;
            g.renderItem(stack, x, y);
            g.renderItemDecorations(font(), stack, x, y, Integer.toString(material.required()));
            if (material.missing()) fill(g, new Box(x, y + 15, 16, 1), ALERT);
            var hit = new Box(x, y, 17, 17).translate(actionShift, 0);
            if (hit.contains(pointerX, pointerY)) tooltip = new Hit(hit, material.description(), TooltipTypes.STATUS);
        }

        var response = sync.response(REACTIVATE);
        String blocker = supply.blocker();
        Component status = t(response != null ? response.message() : blocker.isEmpty() ? "capture.available" : blocker);
        int color = response == null ? blocker.isEmpty() ? CYAN : GOLD
                : response.pending() ? GOLD : response.successful() ? CYAN : ALERT;
        var detail = Component.empty().append(status);
        if (!blocker.equals("sync")) detail.append("\n").append(supply.instructions());
        var rows = letters.wrap(font(), detail, 153);
        for (int i = 0; i < Math.min(4, rows.size()); i++) {
            letters.row(g, font(), rows.get(i), 111, 51 + 10 * i, tint(i == 0 ? color : BRIGHT));
        }
        var hint = new Box(109, 49, 156, 42).translate(actionShift, 0);
        if (hint.contains(pointerX, pointerY)) tooltip = new Hit(hint, detail, TooltipTypes.STATUS);

        add(new Box(11, 99, 89, 13), "text", Component.translatable("gui.back"), CYAN, false, CLOSE, this::closeCaptureSupply);
        if (supply.evolution()) {
            add(new Box(111, 99, 154, 13), "link", t("evolution.network.title"), CYAN, false, true,
                    supply.instructions(), NAVIGATE, () -> select(NETWORK));
        } else {
            command(new Box(111, 99, 154, 13), "power", t("capture.pay"), false,
                    REACTIVATE, blocker.isEmpty(), supply.quote(), status);
        }
    }

    private void stellarEvolution(GuiGraphics g, CompoundTag state) {
        add(RESEARCH_ENTRY, "fullscreen", t("evolution.entry.open"), CYAN, true, null, () -> openResearchWorkspace(false));
        line(g, t("evolution.stage", StellarEvolutionCommands.stageName(state.getInt("stage")),
                StellarEvolutionCommands.stageName(state.getInt("operating"))), 160, 68, 105, CYAN);
        if (!exactAccessible.isEmpty()) drawAccessibleReserve(g, new Box(160, 78, 105, 10));
        evolutionAmount(g, t("evolution.entry.stats", state.getString("research"), state.getLong("parallel")), 88, BRIGHT);
        add(new Box(159, 98, 53, 13), "text", t("evolution.tree.title"), CYAN, false, NAVIGATE, () -> select(RESEARCH));
        add(new Box(215, 98, 51, 13), "text", t("evolution.engineering.title"), GOLD, false, NAVIGATE, () -> select(ENGINEERING));
        add(new Box(8, 46, 72, 11), "text", t("evolution.network.title"), CYAN,
                false, NAVIGATE, () -> select(NETWORK));
        add(new Box(8, 58, 72, 11), "text", t("evolution.orientation.entry"), GOLD,
                false, NAVIGATE, this::openOrientation);
        captureEntry(new Box(83, 58, 68, 11));
        if (state.getBoolean("legacy")) {
            add(new Box(83, 46, 65, 11), "text", Component.translatable(StellarLegacy.TEXT + "archive"), GOLD,
                    false, NAVIGATE, () -> select(LEGACY));
        }
    }

    private void research(GuiGraphics g) {
        if (!outgoing) evolutionPages.research(g, getPosition().x, getPosition().y, actionShift, contentGrowth, pointerX, pointerY);
    }

    ResearchArea researchDock() {
        var workbench = StarLifterTerminalDisplay.researchDock(Minecraft.getInstance().screen);
        if (workbench != null) return workbench;
        var position = getPosition();
        var entry = RESEARCH_ENTRY.translate(position.x + actionShift, position.y);
        var area = entry.rect();
        return new ResearchArea(area.x(), area.y(), area.right(), area.bottom());
    }

    void researchObservedLegacy() {
        // The fullscreen workbench observes legacy updates while the dock's render event is suppressed.
        rememberLegacy(true);
    }

    void refreshEvolutionSubscription() {
        var screen = getGui().getModularUIGui();
        var workbench = StarLifterTerminalDisplay.workbench(screen);
        if (StellarResearchOverlay.isActive(screen)) sync.evolutionPage(1);
        else if (workbench != null) sync.evolutionPage(workbench.showsStellarNetwork() ? 4 : 0);
        else sync.evolutionPage(page >= RESEARCH && page <= NETWORK ? page - RESEARCH + 1 : 0);
    }

    private void rememberLegacy(boolean claimed) {
        observedLegacy = true;
        hasLegacy = claimed;
    }

    boolean openResearchWorkspace(boolean replay) {
        if (!frame.checkInventoryIdle()) return false;
        var screen = getGui().getModularUIGui();
        var controller = new StellarResearchOverlay.Controller(Minecraft.getInstance().level.dimension(), machine.getPos());
        if (!StellarResearchOverlay.open(screen, this, researchWorkspace, controller, replay)) return false;
        interruptEntrance();
        return true;
    }

    void openCertification(String id) {
        if (openResearchWorkspace(false)) researchWorkspace.openCertification(id);
    }

    void openResearchReference(String anchor) {
        if (!frame.checkInventoryIdle()) return;
        StellarEngineeringArchive.open(sync, CONTROLLER, operatingHistory, anchor, () -> {
            if (openResearchWorkspace(false)) researchWorkspace.resumeFromKnowledge();
        }, this::openOrientation);
    }

    void openEventLog() {
        if (!frame.checkInventoryIdle()) return;
        StellarEngineeringArchive.openRecords(sync, CONTROLLER, operatingHistory);
    }

    private void openPersonnelRoute(ResourceLocation dimension) {
        var target = PersonnelArchiveRoute.forTerminal(dimension, machine.getPos());
        if (target == null || !frame.checkInventoryIdle() || Minecraft.getInstance().screen != getGui().getModularUIGui()) {
            return;
        }
        if (target.getKind().equals("terminal")) {
            PersonnelArchiveRoute.consume(target);
        } else if (target.getKind().equals("archive")) {
            PersonnelArchiveRoute.consume(target);
            openEventLog();
        } else if (openResearchWorkspace(false)) {
            PersonnelArchiveRoute.consume(target);
            if (target.getKind().equals("training")) researchWorkspace.openOrientation();
            else if (target.getKind().equals("certification")) researchWorkspace.openCertification(target.getNode());
            else if (!target.getNode().isEmpty()) researchWorkspace.focusTrainingNode(target.getNode());
        }
    }

    void openOrientation() {
        if (openResearchWorkspace(false)) researchWorkspace.openOrientation();
    }

    void openWorkbenchIngredient(ItemStack item, com.lowdragmc.lowdraglib.side.fluid.FluidStack fluid, boolean source) {
        if (!frame.checkInventoryIdle() || !recipesAvailable()) return;
        var jei = JEIPlugin.jeiRuntime;
        var role = source ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT;
        if (item != null) {
            jei.getRecipesGui().show(jei.getJeiHelpers().getFocusFactory().createFocus(role,
                    mezz.jei.api.constants.VanillaTypes.ITEM_STACK, item));
        } else if (fluid != null) {
            var helper = jei.getJeiHelpers().getPlatformFluidHelper();
            showWorkbenchFluid(jei, helper, fluid, role);
        }
    }

    private static <T> void showWorkbenchFluid(mezz.jei.api.runtime.IJeiRuntime jei, mezz.jei.api.helpers.IPlatformFluidHelper<T> helper,
                                                 com.lowdragmc.lowdraglib.side.fluid.FluidStack fluid, RecipeIngredientRole role) {
        jei.getRecipesGui().show(jei.getJeiHelpers().getFocusFactory().createFocus(role, helper.getFluidIngredientType(),
                helper.create(fluid.getFluid(), fluid.getAmount(), fluid.getTag())));
    }

    void focusCertification(StarLifterCamera observer, CompoundTag position, ResearchArea bounds) {
        var aspect = (float) (bounds.getWidth() / bounds.getHeight());
        observer.aim(observer.yaw(), observer.pitch(), 1.55f, faultPoint(position),
                aspect, StarLifterTerminalPreview.fitSpan(aspect, 0), motion().nowMs());
    }

    void drawCertificationPreview(GuiGraphics graphics, StarLifterCamera observer, ResearchArea bounds, int ring,
                                  CompoundTag position, int mouseX, int mouseY) {
        if (!sync.ready() || !StarLifterVisual.PREVIEW.enabled()) return;
        now = motion().nowMs();
        reduced = reducedMotion();
        var aspect = (float) (bounds.getWidth() / bounds.getHeight());
        var view = observation(0, observer, ring, ring >= 0, 0, 0, StarLifterTerminalPreview.fitSpan(aspect, 0),
                1, 1, Minecraft.getInstance().options.fov().get() * Mth.DEG_TO_RAD, 1, ring >= 0 ? 1 : 0);
        var fault = position == null ? null : faultPoint(position);
        float width = (float) bounds.getWidth(), height = (float) bounds.getHeight();
        StarLifterTerminalPreview.draw(graphics, (float) bounds.getLeft(), (float) bounds.getTop(), width, height,
                view, fault, (float) ((mouseX - bounds.getLeft()) / width), (float) ((mouseY - bounds.getTop()) / height),
                true, width, height, width, height);
    }

    private void evolutionAmount(GuiGraphics g, Component text, int y, int color) {
        var bounds = new Box(160, y, 105, 10);
        line(g, text, bounds.x(), bounds.y(), bounds.w(), color);
        if (!outgoing && bounds.contains(pointerX, pointerY)) tooltip = new Hit(bounds, text);
    }

    private void extraction(GuiGraphics g) {
        if (plasma.open) {
            plasmaPanel(g);
            return;
        }
        add(new Box(178, 48, 92, 13), "text", t("plasma.title"), VIOLET, false, OPEN,
                () -> plasma.show(sync.group("evolution")));
        panel(g, new Box(5, 46, 171, 68 + contentGrowth));
        var evolution = sync.group("evolution");
        var portWarnings = new ArrayList<Component>();
        if (evolution.getBoolean("missingFluidHatch")) portWarnings.add(t("recipe.missing_fluid_hatch"));
        if (evolution.getBoolean("missingItemBus")) portWarnings.add(t("recipe.missing_item_bus"));
        if (evolution.getBoolean("missingEnergyHatch")) portWarnings.add(t("recipe.missing_energy_hatch"));
        if (!portWarnings.isEmpty()) {
            line(g, t("recipe.missing_ports"), 11, 50, 160, ALERT);
            int visible = sync.recipe() == null ? portWarnings.size() : 1;
            for (int i = 0; i < visible; i++) {
                var row = new Box(11, 65 + i * 12, 160, 12);
                var warning = portWarnings.get(i);
                line(g, warning, row.x, row.y, row.w, MUTED);
                var area = row.translate(actionShift, 0);
                if (!outgoing && area.contains(pointerX, pointerY)) {
                    var details = Component.empty();
                    for (var cause : portWarnings) {
                        if (details.getSiblings().size() > 0) details.append("\n");
                        details.append(cause);
                    }
                    tooltip = new Hit(area, details);
                }
            }
            if (sync.recipe() == null) return;
        }
        int duration = evolution.getInt("harvestDuration");
        if (portWarnings.isEmpty() && duration > 0) {
            String name = evolution.getString("harvestName");
            var id = ResourceLocation.tryParse(evolution.getString("harvestId"));
            var spectrum = StellarPlasmaSpectrum.entry(id);
            var recipe = spectrum != null ? spectrum.label() : name.isEmpty() ? Component.literal(evolution.getString("harvestId")) : Component.translatable(name);
            line(g, recipe, 11, 50, 160, CYAN);
            if (evolution.getBoolean("catalystMismatch")) {
                var warning = t("recipe.catalyst_mismatch");
                var row = new Box(11, 65, 160, 12);
                line(g, warning, row.x, row.y, row.w, ALERT);
                var area = row.translate(actionShift, 0);
                if (!outgoing && area.contains(pointerX, pointerY)) tooltip = new Hit(area, warning);
            } else {
                int current = evolution.getInt("progress");
                line(g, t("recipe.progress", current, duration, Math.max(0, duration - current)), 11, 61, 160, MUTED);
            }
        } else if (portWarnings.isEmpty()) {
            line(g, recipeName(), 11, 50, 160, CYAN);
            if (sync.recipe() != null) line(g, progressLabel(), 11, 61, 160, MUTED);
        }
        if (sync.recipe() == null) {
            line(g, t("recipe.hint"), 11, 85, 160, MUTED);
        } else {
            progress(g, new Box(10, 71, 160, 2), progressRatio(), CYAN);
            add(new Box(10, 75, 63, 11), "text", t("recipe.filter_items"), GOLD, showItems, ADJUST, () -> {
                showItems = !showItems;
                if (!showItems) showFluids = true;
                refreshRecipe(sync.recipe());
            });
            add(new Box(107, 75, 63, 11), "text", t("recipe.filter_fluids"), CYAN, showFluids, ADJUST, () -> {
                showFluids = !showFluids;
                if (!showFluids) showItems = true;
                refreshRecipe(sync.recipe());
            });
            add(new Box(82, 74, 16, 12), "star", t("recipe.collection_core"), GOLD, false, OPEN,
                    () -> openResearchReference("process"));
            int ink = sync.group("status").getString("state").equals("working") ? CYAN : MUTED;
            fill(g, new Box(74, 80, 8, 1), ink);
            fill(g, new Box(99, 80, 7, 1), ink);
        }
        reasonTooltip(new Box(5, 46, 171, 24));
    }

    private void plasmaPanel(GuiGraphics g) {
        var state = sync.group("evolution");
        var target = plasma.target();
        var response = sync.response(EVOLUTION_RECIPE);
        boolean managing = state.getBoolean("canManage") && sync.ready() && (response == null || !response.pending());
        panel(g, new Box(5, 46, 266, 68 + contentGrowth));
        line(g, t("plasma.title"), 11, 48, 165, VIOLET);
        add(new Box(214, 46, 50, 11), "text", Component.translatable("gui.back"), MUTED, false, CLOSE, () -> plasma.open = false);
        add(new Box(11, 59, 17, 11), "text", Component.literal("<"), CYAN, false, ADJUST, () -> plasma.changeGroup(-1));
        line(g, plasma.group().label(), 32, 61, 166, CYAN);
        add(new Box(203, 59, 17, 11), "text", Component.literal(">"), CYAN, false, ADJUST, () -> plasma.changeGroup(1));
        line(g, Component.literal(plasma.position() + "/" + plasma.size()), 226, 61, 37, MUTED);
        add(new Box(11, 73, 17, 11), "text", Component.literal("<"), CYAN, false, ADJUST, () -> plasma.changeTarget(-1));
        line(g, target.label(), 32, 75, 166, plasma.available(state) ? BRIGHT : MUTED);
        add(new Box(203, 73, 17, 11), "text", Component.literal(">"), CYAN, false, ADJUST, () -> plasma.changeTarget(1));
        var nameArea = new Box(30, 72, 170, 13).translate(actionShift, 0);
        if (!outgoing && nameArea.contains(pointerX, pointerY)) tooltip = new Hit(nameArea, target.label());
        var queued = state.getString("plasmaQueued");
        line(g, queued.isEmpty() ? t("plasma.active", StellarPlasmaSpectrum.name(state.getString("harvestId")))
                : t("plasma.queued", StellarPlasmaSpectrum.name(queued)), 11, 88, 166, BRIGHT);
        var detail = plasma.detail(sync.group("plasmaCatalog"));
        line(g, response != null && !response.successful() ? t(response.message()) : detail, 11, 101, 166, MUTED);
        if (state.getInt("harvestDuration") > 0) progress(g, new Box(11, 111, 160, 2),
                Mth.clamp((float) state.getInt("progress") / state.getInt("harvestDuration"), 0f, 1f), VIOLET);
        add(new Box(179, 86, 85, 12), "text", t("plasma.apply"), VIOLET, false, managing && plasma.available(state),
                plasma.available(state) ? t("plasma.switch_help") : detail,
                SUBMIT, () -> sync.submit(EVOLUTION_RECIPE, true, target.recipe().toString(), 1, 0));
        add(new Box(179, 101, 85, 12), "text", t("plasma.restore"), CYAN, false, managing,
                t("plasma.switch_help"), SUBMIT, () -> sync.submit(EVOLUTION_RECIPE, true, StellarHarvestRecipe.ID.toString(), 1, 0));
    }

    private void resonance(GuiGraphics g) {
        var link = sync.group("link");
        int left = Math.min(156, preview.x + preview.w + 4);
        panel(g, new Box(left, 46, 271 - left, 68));
        fill(g, new Box(left + 5, 72, 239 - left, 1), RULE);
        float strength = Mth.clamp(connection.sample(now, reduced), 0, 1);
        int node = (left + 228) / 2;
        int coreX = node + 11;
        int extent = Math.round((228 - node) * strength);
        fill(g, new Box(coreX - extent, 72, 2 * extent, 1), 0xff7d67b1);
        long age = linkActivatedAt == Long.MIN_VALUE ? Long.MAX_VALUE : now - linkActivatedAt;
        if (!reduced && age < 560 && connection.target() == 1) {
            int reach = Math.round(extent * phase(age / 560f, 0, 1));
            int color = Math.round(235 * (1 - age / 560f)) << 24 | 0xd9c0ff;
            fill(g, new Box(coreX - reach - 2, 71, 4, 3), color);
            fill(g, new Box(coreX + reach - 2, 71, 4, 3), color);
        }
        for (int x : new int[]{node, 228}) {
            fill(g, new Box(x, 60, 23, 23), WELL);
            int border = blendColor(RULE, x == node ? VIOLET : 0xff8d77ba, strength);
            g.renderOutline(x, 60, 23, 23, tint(border));
        }
        if (!outgoing) {
            g.renderItem(new ItemStack(GTDishanhaiMod.STELLAR_ABYSS_RESONANCE_CORE.get()), node + 3, 63);
            g.renderItem(new ItemStack(DShanhaiMachines.GUIXU_VISION_CORE.getItem()), 231, 63);
        }
        line(g, t("link.guixu"), 189, 49, 78, VIOLET);
        line(g, sync.ready() ? t("link." + link.getString("state")) : t("sync"), left + 5, 88, 260 - left, VIOLET);
        if (link.contains("dimension")) {
            var target = BlockPos.of(link.getLong("pos"));
            line(g, t("link.address", link.getString("dimension"), target.toShortString()), left + 5, 100, 260 - left, MUTED);
        } else {
            line(g, t("link.hint"), left + 5, 100, 260 - left, MUTED);
        }
        if (!outgoing && new Box(node, 60, 23, 23).contains(pointerX, pointerY)) {
            tooltip = new Hit(new Box(node, 60, 23, 23), t("link.hint"));
        }
        if (!outgoing && link.contains("host") && new Box(228, 60, 23, 23).contains(pointerX, pointerY)) {
            tooltip = new Hit(new Box(228, 60, 23, 23), t("link.host",
                    BlockPos.of(link.getLong("host")).toShortString(),
                    t(link.getBoolean("hostFormed") ? "state.formed" : "state.unformed")));
        }
    }

    private void updateConnection(String state) {
        if (!sync.ready()) return;
        boolean connected = "online".equals(state) || "working".equals(state);
        if (!observedConnection) {
            observedConnection = true;
            connection.snapTo(connected ? 1 : 0);
        } else if (connection.target() != (connected ? 1 : 0)) {
            linkActivatedAt = connected ? now : Long.MIN_VALUE;
            connection.animateTo(connected ? 1 : 0, now);
            if (connected) ENABLE.play();
        }
    }

    private void diagnostic(GuiGraphics g) {
        var structure = sync.group("structure");
        panel(g, DETAIL);
        line(g, t("diagnostic.title"), 160, 51, 105, CYAN);
        reasonTooltip(new Box(154, 46, 117, 15));
        if (captureBlocked()) captureEntry(new Box(8, 46, 142, 11));
        if (structure.contains("pos")) {
            var position = BlockPos.of(structure.getLong("pos"));
            add(new Box(158, 61, 108, 12), "locate", Component.literal(position.toShortString()), ALERT, false, FOCUS,
                    () -> {
                        var role = structure.getString("role");
                        var evolution = sync.group("evolution");
                        if (evolution.contains("stage")) {
                            int suggestedStage = evolution.getInt("stage") + (evolution.contains("nextTechnology") ? 1 : 0);
                            var certification = role.isEmpty() ? "cert_foundation" : "cert_" + role + "_" + suggestedStage;
                            openCertification(certification);
                        } else {
                            Minecraft.getInstance().keyboardHandler.setClipboard(position.toShortString());
                            locateFault = true;
                            focusFault(structure);
                        }
                    });
            if (structure.getBoolean("unloaded")) line(g, t("diagnostic.unloaded"), 160, 76, 105, ALERT);
            else {
                if (structure.contains("expected")) {
                    line(g, t("diagnostic.expected", structure.getBoolean("port") ? t("diagnostic.port")
                            : Component.translatable(structure.getString("expected"))), 160, 75, 105, MUTED);
                }
                line(g, t("diagnostic.actual", Component.translatable(structure.getString("actual"))), 160, 86, 105, MUTED);
            }
            add(new Box(159, 98, 106, 13), "locate", t("diagnostic.locate"), ALERT, locateFault, locateFault ? CLOSE : FOCUS, () -> {
                locateFault = !locateFault;
                if (locateFault) focusFault(structure);
                else resetCamera();
            });
        } else if (structure.getBoolean("unloaded")) {
            line(g, t("diagnostic.unloaded"), 160, 63, 105, ALERT);
        } else {
            var counts = structure.getIntArray("parts");
            var lines = new ArrayList<Component>();
            for (int i = 0; i < counts.length; i++) {
                if (counts[i] > 0) lines.add(t("diagnostic." + StarLifterTerminalSync.ABILITY_KEYS[i], counts[i]));
            }
            if (lines.isEmpty()) lines.add(t(sync.group("status").getBoolean("formed")
                    ? "diagnostic.empty" : "diagnostic.pending"));
            showRows(g, lines, DETAIL, 63, 4);
        }
    }

    private void focusFault(CompoundTag structure) {
        camera.aim(camera.yaw(), camera.pitch(), 1.55f, faultPoint(structure),
                (float) preview.w / preview.h, fitSpan, motion().nowMs());
    }

    private void controls(GuiGraphics g) {
        panel(g, new Box(5, 46, 266, 68));
        var status = sync.group("status");
        command(new Box(10, 52, 256, 14), "overview",
                t("control.toggle", t("control.show"), t(status.getBoolean("show") ? "on" : "off")),
                status.getBoolean("show"), SHOW, true);
        captureEntry(new Box(10, 72, 256, 14));
        line(g, Component.translatable("gtceu.recipe_type.stellar_deconstruction"), 12, 96, 252, GOLD);
    }

    private void visuals(GuiGraphics g) {
        panel(g, new Box(5, 46, 266, 68));
        var options = StarLifterVisual.values();
        for (int i = 0; i < options.length; i++) {
            var option = options[i];
            boolean enabled = option.enabled();
            var text = t("visual." + option.name().toLowerCase(Locale.ROOT));
            add(new Box(10 + 129 * (i / 3), 48 + 11 * (i % 3), 126, 10), "render",
                    t("control.toggle", text, t(enabled ? "on" : "off")),
                    enabled ? CYAN : MUTED, enabled, toggle(!enabled), option::toggle);
        }
        var quality = StarLifterMotion.current();
        add(new Box(10, 81, 126, 10), "render", t("motion.quality", t("motion." + configKey(quality))),
                CYAN, false, ADJUST, quality::cycle);
        var light = StarLifterLight.current();
        add(new Box(139, 81, 126, 10), "star", t("preview.light", t("preview.light." + configKey(light))),
                CYAN, false, ADJUST, light::cycle);
        var boot = StarLifterEntrance.current();
        add(new Box(10, 92, 126, 10), "play", t("boot.mode", t("boot." + configKey(boot))), CYAN, false, ADJUST, boot::cycle);
        add(new Box(139, 92, 126, 10), "play", t("boot.replay"), CYAN, false, !reduced, null, () -> {
            select(0);
            frame.startEntrance(true);
        });
        add(new Box(10, 103, 126, 10), "render", t("nav.compact"), MUTED, compactNavigation, toggle(!compactNavigation),
                () -> compactNavigation = !compactNavigation);
        add(new Box(139, 103, 126, 10), "power", Component.translatable(EngineeringCatalog.TEXT + "sound.volume",
                        Math.round(100 * ShanhaiUiClientConfig.engineeringVolume())), CYAN, false, null,
                ShanhaiUiClientConfig::cycleEngineeringVolume);
    }

    private static String configKey(Enum<?> option) { return option.name().toLowerCase(Locale.ROOT); }

    private void viewport(GuiGraphics g, float partial, float presence) {
        float frameAlpha = phase(opening, .06f, .44f) * presence;
        fill(g, preview, Math.round(51 * frameAlpha) << 24 | 0x0b0e1d);
        if (page == 1) {
            // An opaque, muted stroke keeps the tessellated joins from accumulating opacity.
            StarLifterTerminalGlyphs.draw(g, "chart", preview.x + (preview.w - 66) / 2, preview.y + 1,
                    66, 0xff313d57);
        }
        // The fullscreen layer supplies the sole live model until it docks here.
        boolean returning = StarLifterFullscreen.isReturning(Minecraft.getInstance().screen);
        if (!returning && !sync.ready() && isPreviewPage(page)) {
            BrandLoading.draw(g, page == 0 ? BrandLoading.Style.ORBITAL
                            : page == 1 ? BrandLoading.Style.STELLAR_RESONANCE : BrandLoading.Style.MEGASTRUCTURE,
                    page == 1 ? BrandLoading.Theme.STELLAR : BrandLoading.Theme.ENGINEERING,
                    preview.x + preview.w / 4, preview.y + 4, preview.w / 2, Math.max(1, preview.h - 21),
                    BrandLoading.UNKNOWN, presence, reduced, now);
            line(g, t("sync"), preview.x + 8, preview.y + preview.h - 12, preview.w - 16, MUTED);
        } else if (!returning && StarLifterVisual.PREVIEW.enabled()) {
            float stellar = stellarFraming.sample(now, reduced);
            fitSpan = StarLifterTerminalPreview.fitSpan((float) preview.w / preview.h, stellar);
            boolean initializing = frame.fullEntrance() && opening < 1;
            float exposure = initializing ? phase(opening, .20f, .30f) : phase(opening, .05f, .72f);
            float scan = initializing ? opening : 1;
            var view = observation(partial, camera, scannedRing, isolateRing && page == 0,
                    stellar, transportFraming.sample(now, reduced), fitSpan, exposure * presence, scan, 0, 0, -1);
            var structure = sync.group("structure");
            Vec3 fault = page == 4 && structure.contains("pos") ? faultPoint(structure) : null;
            var bounds = previewBounds.renderBounds();
            float x = isPreviewPage(page) ? (float) ((pointerX - bounds.x()) / bounds.width()) : -1;
            float y = (float) ((pointerY - bounds.y()) / bounds.height());
            if (exposure > 0) {
                float growth = Math.max(frame.inventoryExtent(), frame.inventoryTarget());
                float reserveWidth = immersive ? IMMERSIVE_WIDTH : PREVIEW.w + overviewExpansion(growth);
                float reserveHeight = Math.max((immersive ? IMMERSIVE_HEIGHT : PREVIEW.h) + frame.inventoryTarget(),
                        Mth.lerp(immersiveMotion.value(), PREVIEW.h, IMMERSIVE_HEIGHT) + frame.inventoryExtent())
                        - TOOLBAR_HEIGHT;
                StarLifterTerminalPreview.draw(g, (float) bounds.x(), (float) bounds.y(), (float) bounds.width(),
                        (float) bounds.height(), view, fault, x, y, false, reserveWidth, reserveHeight,
                        IMMERSIVE_WIDTH, IMMERSIVE_HEIGHT + frame.inventoryHeight() - TOOLBAR_HEIGHT);
                if (!initializing && (page == 0 || page == 4) && overPreview(pointerX, pointerY) && !cameraMenu) {
                    drawRingAnnotation(g, x, y);
                }
                if (!initializing && (view.installation() == null || view.installation().materials() == null)) {
                    line(g, Component.translatable("gt_shanhai.star_lifter.material.preview",
                                    StellarMaterialTier.of(view.materialTier()).title()),
                            preview.x + 7, preview.y + preview.h - 11, preview.w - 14, MUTED);
                }
                previewDrawn = true;
            }
        } else if (!returning && isPreviewPage(page)) {
            opacity = phase(opening, .40f, .69f) * presence;
            line(g, t(sync.ready() ? "visual.preview_off" : "sync"), preview.x + 8, preview.y + preview.h / 2 - 4,
                    preview.w - 16, MUTED);
            opacity = 1;
        }
        int toolbarHeight = frame.fullEntrance() ? Math.round(TOOLBAR_HEIGHT * phase(opening, .81f, .99f)) : TOOLBAR_HEIGHT;
        g.renderOutline(preview.x, preview.y, preview.w, preview.h + toolbarHeight,
                Math.round(255 * frameAlpha) << 24 | RULE & 0xffffff);
    }

    private void drawRingAnnotation(GuiGraphics graphics, float x, float y) {
        var part = StarLifterTerminalPreview.pickGuidePart(x, y);
        if (part == null) return;
        var projected = StarLifterTerminalPreview.guideAnchor(part);
        if (projected == null) return;
        var text = t("preview.ring", part.ring() + 1);
        int width = Math.min(preview.w - 8, font().width(text) + 8);
        int anchorX = preview.x + Math.round(projected.x * preview.w);
        int anchorY = preview.y + Math.round(projected.y * preview.h);
        int left = projected.x > .5f ? preview.x + 4 : preview.x + preview.w - 4 - width;
        int top = projected.y > .5f ? preview.y + 5 : preview.y + preview.h - 18;
        int edge = projected.x > .5f ? left + width : left;
        graphics.vLine(anchorX, Math.min(top + 6, anchorY), Math.max(top + 6, anchorY), GOLD);
        graphics.hLine(Math.min(edge, anchorX), Math.max(edge, anchorX), top + 6, GOLD);
        fill(graphics, new Box(left, top, width, 13), SURFACE);
        line(graphics, text, left + 4, top + 3, width - 8, GOLD);
    }

    private StarLifterTerminalPreview.View observation(float partial, StarLifterCamera observer, int observedRing,
                                                       boolean isolated, float stellar, float transport,
                                                       float span, float exposure, float scan, float fieldOfView,
                                                       float projectionMix, float selectionOverride) {
        var status = sync.group("status");
        var visual = readVisual(status);
        var level = Minecraft.getInstance().level;
        long start = sync.ready() ? status.getLong("start") : -1;
        var installed = level == null || start < 0 ? null : StarLifterWorld.findController(level, controllerName, start);
        if (installed != null) visual = installed.visual();
        double worldTick = level == null ? modelGameTick : level.getGameTime() + (double) partial;
        boolean animate = StarLifterVisual.PREVIEW_MOTION.enabled() && !paused && !reduced;
        if (level != null && (animate || observationFrame == 0)) modelGameTick = worldTick;
        if (animate && start >= 0 && level != null) {
            double clock = worldTick - start;
            if (independentTime) {
                if (observationFrame != 0 && modelMoving) modelTick += Math.min(100, now - observationFrame) * .02;
            } else {
                if (modelStart != Long.MIN_VALUE && (modelStart != start || !modelMoving)) modelOffset = modelTick - clock;
                modelTick = clock + modelOffset;
            }
            modelRingTick = independentTime ? modelTick
                    : installed == null ? visual.ringTicks(modelGameTick) : installed.ringTicks(modelGameTick);
            modelStart = start;
            modelMoving = true;
        } else {
            modelMoving = false;
        }
        observationFrame = now;
        return new StarLifterTerminalPreview.View(observer.yaw(), observer.pitch(), observer.zoom(), observer.panX(), observer.panY(),
                sync.ready() ? status.getFloat("heading") : StarLifterStructure.heading(machine.getFrontFacing()),
                modelTick, observedRing, isolated, stellar, transport, StarLifterMotion.current(),
                visual, modelRingTick, modelGameTick, span,
                StarLifterLight.current().exposure, exposure, scan, fieldOfView,
                selectionOverride >= 0 ? selectionOverride : Mth.clamp(ringEmphasis.sample(now, reduced), 0, 1),
                reduced || paused ? 1 : Mth.clamp((now - ringScanStart) / 820f, 0, 1),
                Mth.clamp(engineering.sample(now, reduced), 0, 1) * (1 - projectionMix), projectionMix, installed, 1,
                observer == camera && exploded && (page == 0 || page == 4) && projectionMix == 0 ? 1 : 0,
                observer == camera ? Mth.clamp(transparency.sample(now, reduced), 0, 1) : 0);
    }

    StarLifterTerminalPreview.View fullObservation(float partial, StarLifterCamera observer, int observedRing,
                                                    float blend, float aspect, float emphasis) {
        now = motion().nowMs();
        reduced = reducedMotion();
        float fieldOfView = Minecraft.getInstance().options.fov().get() * Mth.DEG_TO_RAD;
        float stellar = stellarFraming.value() * (1 - blend);
        return observation(partial, observer, observedRing, isolateRing && blend < .01f,
                stellar, transportFraming.value() * (1 - blend), StarLifterTerminalPreview.fitSpan(aspect, stellar),
                1, 1, fieldOfView, blend, emphasis);
    }

    StarLifterTerminalPreview.View workbenchObservation(float partial, StarLifterCamera observer, int selectedRing,
                                                        boolean stellarOnly, boolean isolated, float aspect) {
        now = motion().nowMs();
        reduced = reducedMotion();
        float stellar = stellarOnly ? 1 : 0;
        return observation(partial, observer, selectedRing, isolated, stellar, 0,
                StarLifterTerminalPreview.fitSpan(aspect, stellar), 1, 1, 0, 0, selectedRing < 0 ? 0 : 1);
    }

    StarLifterTerminalSync workbenchSync() { return sync; }
    TerminalPersonality workbenchPersonality() { return personality; }
    Component workbenchDevice() { return CONTROLLER_PLATE; }
    BigInteger workbenchReserve() { return reserveAmount; }
    BigInteger workbenchAccessible() { return accessibleReserve; }
    BigInteger workbenchEnergy() { return energyPerJob; }
    Component workbenchLatestEvent() {
        var event = operatingHistory.latest();
        return event == null ? null : event.getText();
    }
    Component workbenchRecipeName() { return recipeName(); }
    void workbenchProgressHistory(GuiGraphics graphics, int x, int y, int width, int height) {
        telemetry.draw(graphics, x, y, width, height, CYAN);
    }
    long workbenchPeakParallel() { return telemetry.peakParallel(); }
    boolean workbenchHasProgressSamples() { return telemetry.hasSamples(); }
    Vec3 workbenchFault(CompoundTag structure) { return faultPoint(structure); }
    boolean captureBlocked() {
        return sync.ready() && sync.group("status").getBoolean("formed") && sync.group("reserve").getBoolean("depleted");
    }

    Component workbenchReason() { return joinWorkbenchReasons(workbenchReasons()); }

    @javax.annotation.Nullable static Component joinWorkbenchReasons(List<Component> reasons) {
        if (reasons.isEmpty()) return null;
        var joined = Component.empty();
        for (var reason : reasons) {
            if (!joined.getSiblings().isEmpty()) joined.append("\n");
            joined.append(reason);
        }
        return joined;
    }

    List<Component> workbenchReasons() {
        var status = sync.group("status");
        if (!sync.ready() || !status.getBoolean("formed")) return List.of();
        var evolution = sync.group("evolution");
        var reasons = new ArrayList<Component>();
        if (captureBlocked()) reasons.add(StellarCaptureSupply.recoveryHint(sync.evolvedCapture()));
        if (evolution.getBoolean("missingEnergyHatch")) reasons.add(t("recipe.missing_energy_hatch"));
        if (evolution.getBoolean("missingFluidHatch")) reasons.add(t("recipe.missing_fluid_hatch"));
        if (evolution.getBoolean("missingItemBus")) reasons.add(t("recipe.missing_item_bus"));
        if (evolution.getBoolean("catalystMismatch")) reasons.add(t("recipe.catalyst_mismatch"));
        if (status.getBoolean("work")) {
            String blocker = status.getString("captureBlocker");
            boolean detailed = switch (blocker) {
                case "energy" -> evolution.getBoolean("missingEnergyHatch");
                case "input" -> evolution.getBoolean("missingFluidHatch") || evolution.getBoolean("missingItemBus");
                default -> false;
            };
            var limit = detailed ? null : StellarCaptureSupply.currentLimitHint(blocker);
            if (limit != null && !reasons.contains(limit)) reasons.add(limit);
            if (reasons.isEmpty()) {
                var legacy = legacySettlementHint(status, evolution);
                if (legacy != null) reasons.add(legacy);
            }
        }
        if (reasons.isEmpty()) {
            var json = status.getString("reason");
            if (!json.isEmpty()) {
                var reason = Component.Serializer.fromJson(json);
                if (reason != null) reasons.add(reason);
            }
        }
        return reasons;
    }

    Rect observationBounds() {
        var rect = previewBounds.renderBounds();
        return new Rect(rect.x() + getPosition().x, rect.y() + getPosition().y, rect.width(), rect.height());
    }
    StarLifterCamera.Pose observationPose() { return camera.pose(); }
    void holdObservation(long time) { camera.cancel(time); }
    void restoreObservation(StarLifterCamera.Pose pose, long time) {
        camera.cancel(time);
        camera.restore(pose, time, true);
    }
    int observationRing() { return page == 0 || page == 4 ? ring : -1; }

    static double frameTick(float partialTick) {
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime() + (double) partialTick;
    }

    Component fullObservationStatus(double tick) {
        return terminalStatus(sync.group("status"), tick);
    }

    private Component terminalStatus(CompoundTag status, double tick) {
        if (!sync.ready()) return t("sync");
        if (!status.getBoolean("formed")) {
            return t(sync.group("structure").getBoolean("unloaded") ? "diagnostic.unloaded" : "state.unformed");
        }
        var stage = readVisual(status).stage(tick);
        if (stage == StarLifterLifecycle.Stage.EMERGENCY || stage == StarLifterLifecycle.Stage.OVERLOAD
                || stage == StarLifterLifecycle.Stage.SHUTDOWN) return operationState(status, stage);
        var evolution = sync.group("evolution");
        if (sync.evolvedCapture()) {
            if (captureBlocked()) return t("capture.network_short");
            if (!status.getBoolean("work")) return t("state.stopped");
            if (!status.getString("captureBlocker").isEmpty() || evolution.getBoolean("missingEnergyHatch")
                    || evolution.getBoolean("missingFluidHatch") || evolution.getBoolean("missingItemBus")
                    || evolution.getBoolean("catalystMismatch")
                    || !status.contains("captureBlocker") && awaitingSettlement(evolution)) {
                return t("state.waiting");
            }
            return operationState(status, stage);
        }
        return sync.group("reserve").getBoolean("depleted") ? t("state.depleted")
                : !status.getBoolean("work") ? t("state.stopped") : operationState(status, stage);
    }

    @javax.annotation.Nullable static Component legacySettlementHint(CompoundTag status, CompoundTag evolution) {
        // A current snapshot with an empty blocker is not a repeat of the previous failed settlement.
        if (status.contains("captureBlocker") || !awaitingSettlement(evolution)) return null;
        if (evolution.getLong("parallel") == 0) {
            switch (evolution.getString("limit")) {
                case "input", "output", "energy", "reserve", "sequence", "budget", "capacity":
                    return t("recipe.last_settlement_limit", Component.translatable("gt_shanhai.star_lifter.evolution.limit."
                            + evolution.getString("limit")));
            }
        }
        return t("recipe.awaiting_settlement");
    }

    private static boolean awaitingSettlement(CompoundTag evolution) {
        int duration = evolution.getInt("harvestDuration");
        return duration > 0 && evolution.getInt("progress") >= duration;
    }

    boolean observationPaused() { return paused; }
    void toggleObservationPause() { paused = !paused; }

    void drawBackground(GuiGraphics g, int x, int y, int width, int height, int mx, int my, float partial,
                        float opening, float alpha) {
        var status = sync.group("status");
        var level = Minecraft.getInstance().level;
        double tick = level == null ? 0 : level.getGameTime() + (double) partial;
        var scene = opening < .88f ? StellarBackgroundRenderer.Page.BOOT
                : page == 4 || page == ENGINEERING ? StellarBackgroundRenderer.Page.CERTIFICATION
                : page == RESEARCH ? StellarBackgroundRenderer.Page.RESEARCH
                : isPreviewPage(page) && StarLifterVisual.PREVIEW.enabled() ? StellarBackgroundRenderer.Page.TERMINAL_MONITOR
                : StellarBackgroundRenderer.Page.TERMINAL;
        // The monitor rail and the operating readout are laid out in container coordinates.
        float panelX = x + 154 + overviewExpansion(frame.inventorySpace());
        var readable = new StellarBackgroundRenderer.Readable(panelX, y + 44, x + width, y + 120 + frame.inventorySpace());
        var structure = sync.group("structure");
        background.locateFault(structure.contains("pos") && !structure.getBoolean("unloaded") ? faultPoint(structure) : null);
        background.draw(g, x, y, width, height, mx, my, scene, readVisual(status), tick, status.getFloat("heading"),
                opening, alpha, reducedMotion(), cameraMenu ? .82f : 0, StellarBackgroundRenderer.ALL, 4, readable);
    }

    boolean beginDeparture(float bootProgress) {
        if (previewBounds == null) return false;
        var bounds = new StarLifterTerminalDeparture.Bounds(frame.getPosition().x, frame.getPosition().y,
                frame.getSize().width, frame.getSize().height);
        var viewport = new StarLifterTerminalDeparture.Bounds(getPosition().x + preview.x, getPosition().y + preview.y,
                preview.w, preview.h);
        var brand = bootProgress < .85f ? new StarLifterTerminalDeparture.Brand(
                brandBoot, sync, getPosition().x, getPosition().y, bootProgress) : null;
        return StarLifterTerminalDeparture.begin(bounds, viewport, previewDrawn, brand, readVisual(sync.group("status")));
    }

    void closeMotion() {
        background.close();
        brandBoot.releaseBackground();
        researchWorkspace.dispose();
        camera.close();
        for (var layer : layers) {
            layer.x.close();
            layer.opacity.close();
        }
        for (var track : new InterruptibleAnimation[]{viewportWidth, viewportX, viewportPresence, immersiveMotion, stellarFraming,
                transportFraming, batchFeedback, progress, connection, ringEmphasis, engineering, toolsReveal,
                statusFade, transparency}) {
            track.close();
        }
        feedback.clear();
    }

    private Vec3 faultPoint(CompoundTag structure) {
        return Vec3.atCenterOf(BlockPos.of(structure.getLong("pos")))
                .subtract(StarLifterStructure.center(machine.getPos(), machine.getFrontFacing()))
                .scale(1.0 / StarLifterGeometry.DEFAULT_RADIUS);
    }

    private void cameraToolbar(GuiGraphics g) {
        int x = preview.x + 2, y = preview.y + preview.h, right = preview.x + preview.w - 2;
        boolean active = StarLifterVisual.PREVIEW.enabled() && sync.ready();
        fill(g, new Box(x - 1, y, preview.w - 2, TOOLBAR_HEIGHT - 1), 0xe6192037);
        add(new Box(x, y + 1, 12, 12), "fit", t("preview.fit"), CYAN, false, active, FOCUS,
                () -> camera.fit(motion().nowMs()));
        add(new Box(x + 13, y + 1, 12, 12), paused ? "play" : "pause",
                t(paused ? "preview.play" : "preview.pause"), MUTED, paused, active, toggle(paused),
                () -> paused = !paused);
        add(new Box(x + 26, y + 1, 12, 12), "star", t("preview.focus_star"), GOLD, page == 1 && stellarOnly, active, FOCUS,
                this::focusStar);
        add(new Box(x + 39, y + 1, 12, 12), "render", t("preview.tools"), MUTED, cameraMenu, active, cameraMenu ? CLOSE : OPEN,
                () -> cameraMenu = !cameraMenu);
        if (preview.w >= 125) {
            add(new Box(x + 52, y + 1, 12, 12), "orthographic", t(immersive ? "preview.exit" : "preview.immersive"),
                    CYAN, immersive, active, immersive ? CLOSE : OPEN, this::toggleImmersive);
            x += 13;
        }
        if (preview.w >= 137) {
            add(new Box(x + 52, y + 1, 12, 12), "fullscreen", t("fullscreen.open"), CYAN, false, active && frame.canHideInventory(), OPEN, this::openFullscreen);
            x += 13;
        }
        if (!active) return;
        if (right - 29 > x + 55) drawZoomSlider(g, x + 54, right - 29, y);
        var percent = new Box(right - 27, y + 1, 27, 12);
        var value = t("preview.percent", Math.round(camera.zoom() * 100));
        add(percent, "text", value, CYAN, false, ADJUST,
                () -> camera.resetZoom(motion().nowMs()));
        if (toolsReveal.target() != (cameraMenu ? 1 : 0)) toolsReveal.animateTo(cameraMenu ? 1 : 0, now);
        float reveal = Mth.clamp(toolsReveal.sample(now, reduced), 0, 1);
        if (reveal > .02f) cameraMenu(g, preview.x + 2, y, reveal);
    }

    private void cameraMenu(GuiGraphics g, int x, int bottom, float reveal) {
        int width = Math.min(140, preview.w - 4), columns = Math.max(1, width / 14);
        int height = Math.round(29 * reveal);
        int y = bottom - height;
        fill(g, new Box(x, y, width, height), 0xf0182036);
        if (!cameraMenu || height < 28) return;
        cameraOption(x, y, columns, 0, "reset", t("preview.reset"), false, true, ADJUST, this::resetCamera);
        cameraOption(x, y, columns, 1, "ring", ring < 0 ? t("preview.rings") : t("preview.ring", ring + 1),
                ring >= 0, page == 0 || page == 4, FOCUS, () -> setRing((ring + 2) % 5 - 1));
        cameraOption(x, y, columns, 2, "locate", t("preview.focus_ring", ring + 1), false, ring >= 0, FOCUS, this::focusRing);
        cameraOption(x, y, columns, 3, "extraction", t("preview.isolate_ring"), isolateRing, ring >= 0 && page == 0, toggle(!isolateRing),
                () -> isolateRing = !isolateRing);
        cameraOption(x, y, columns, 4, "orthographic", t("preview.top"), false, true, FOCUS, this::topView);
        cameraOption(x, y, columns, 5, "cabin", t("preview.cabin"), false, true, FOCUS, this::focusCabin);
        cameraOption(x, y, columns, 6, "overview", t("preview.orbit"), camera.orbit(), !reduced, toggle(!camera.orbit()),
                () -> camera.toggleOrbit(motion().nowMs()));
        cameraOption(x, y, columns, 7, "clock", t(independentTime ? "preview.clock_local" : "preview.clock_world"),
                independentTime, true, ADJUST, () -> {
                    independentTime = !independentTime;
                    modelMoving = false;
                });
        cameraOption(x, y, columns, 8, "orthographic", t(immersive ? "preview.exit" : "preview.immersive"),
                immersive, true, immersive ? CLOSE : OPEN, this::toggleImmersive);
        cameraOption(x, y, columns, 9, "chart", t(stellarOnly ? "preview.system" : "preview.surface"),
                stellarOnly, page == 1, FOCUS, () -> {
                    stellarOnly = !stellarOnly;
                    setFraming(motion().nowMs());
                });
        cameraOption(x, y, columns, 10, "fullscreen", t("fullscreen.open"), false, frame.canHideInventory(), OPEN, this::openFullscreen);
        if (columns * 2 > 11) {
            cameraOption(x, y, columns, 11, "components", t("preview.exploded"), exploded, page == 0 || page == 4,
                    ADJUST, () -> {
                        exploded = !exploded;
                        setFraming(motion().nowMs());
                    });
        }
        if (columns * 2 > 12) {
            cameraOption(x, y, columns, 12, "chart", t("preview.transparent"), transparent, page == 0 || page == 4,
                    ADJUST, () -> {
                        transparent = !transparent;
                        setFraming(motion().nowMs());
                    });
        }
    }

    private void openFullscreen() {
        if (!frame.checkInventoryIdle()) return;
        interruptEntrance();
        cameraMenu = false;
        StarLifterFullscreen.open(getGui().getModularUIGui(), this);
    }

    private void cameraOption(int x, int y, int columns, int index, String icon, Component name,
                              boolean selected, boolean enabled, StarLifterTerminalSounds cue, Runnable operation) {
        add(new Box(x + (index % columns) * 14 + 1, y + (index / columns) * 14 + 1, 12, 12),
                icon, name, CYAN, selected, enabled, cue, operation);
    }

    @Override
    public void updateScreen() {
        var level = Minecraft.getInstance().level;
        if (sync.ready() && level != null) {
            operatingHistory.observe(level.getGameTime(), sync.group("status"), sync.group("structure"),
                    sync.group("link"), sync.group("evolution"), sync.group("progress"), sync.group("evolutionResearch"));
            var progress = sync.group("progress");
            var recipe = sync.group("recipe");
            var status = sync.group("status");
            // A configured duration with no active job is not an observed zero-percent cycle.
            boolean measured = status.getBoolean("formed") && ("working".equals(status.getString("state")) || progress.getInt("current") > 0)
                    && sync.lastServerPacket() > 0 && net.minecraft.Util.getMillis() - sync.lastServerPacket() < 5_000;
            telemetry.observe(level.getGameTime(), progress.getInt("current"), measured ? progress.getInt("total") : 0,
                    sync.recipe() == null ? 0 : StarLifterTerminalSync.displayedParallel(recipe));
            var evolution = sync.group("evolution");
            String remaining = evolution.getString("remaining");
            if (!remaining.equals(exactReserve)) {
                exactReserve = remaining;
                if (!remaining.isEmpty()) reserveAmount = new BigInteger(remaining);
            }
            if (remaining.isEmpty()) {
                long amount = sync.group("reserve").getLong("remaining");
                if (reserveAmount.longValue() != amount || reserveAmount.bitLength() > 63) reserveAmount = BigInteger.valueOf(amount);
            }
            String accessible = evolution.getString("accessible");
            if (!accessible.equals(exactAccessible)) {
                exactAccessible = accessible;
                accessibleReserve = accessible.isEmpty() ? BigInteger.ZERO : new BigInteger(accessible);
            }
            String cost = evolution.getString("energyPerJob");
            if (!cost.equals(exactEnergyPerJob)) {
                exactEnergyPerJob = cost;
                energyPerJob = cost.isEmpty() ? BigInteger.ZERO : new BigInteger(cost);
            }
        }
        super.updateScreen();
        sync.tickFeedback();
        GTRecipe current = sync.recipe();
        if (page == 2 && current != displayedRecipe) refreshRecipe(current);
        if (sync.ready() && level != null) openPersonnelRoute(level.dimension().location());
    }

    private void refreshRecipe(GTRecipe recipe) {
        int position = recipeScroll.getScrollYOffset();
        recipeScroll.clearAllWidgets();
        if (recipe != null) recipeScroll.addWidget(AdaptiveRecipeUI.terminalResources(recipe, 158, showItems, showFluids));
        displayedRecipe = recipe;
        recipeScroll.setScrollYOffset(position);
        recipeOffset.resize(recipeScroll.contentHeight(), recipeScroll.getSize().height);
        recipeOffset.scrollTo(recipeScroll.getScrollYOffset());
        recipeMotion.synchronize();
    }

    static boolean recipesAvailable() {
        return LDLib.isJeiLoaded() && JEIPlugin.jeiRuntime != null;
    }

    static void openRecipes() {
        if (recipesAvailable()) {
            JEIPlugin.jeiRuntime.getRecipesGui().showTypes(List.of(GTRecipeTypeCategory.TYPES.apply(DShanhaiRecipeTypes.STELLAR_DECONSTRUCTION)));
        }
    }

    @Override
    public void drawInForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.drawInForeground(graphics, mouseX, mouseY, partialTicks);
        pointerX = mouseX - getPosition().x;
        pointerY = mouseY - getPosition().y;
        int hovered = hit(pointerX, pointerY);
        Hit active = activeTooltip(pointerX, pointerY, hovered);
        var cultureHint = personality.hover(terminalEmblem(pointerX, pointerY), now);
        if (active == null && cultureHint != null) active = new Hit(new Box(6, 5, 17, 17), cultureHint);
        var client = Minecraft.getInstance();
        if (tooltipOwner != client.screen || !client.isWindowActive() || frame.locksEntrance()) {
            hoverTip.clear();
            tooltipOwner = client.screen;
            if (!client.isWindowActive() || frame.locksEntrance()) return;
        }
        boolean reducedTooltip = reduced || !ShanhaiUiClientConfig.tooltipAnimation();
        if (active == null || client.mouseHandler.isLeftPressed()) {
            hoverTip.hide(graphics, now, reducedTooltip);
            return;
        }
        Hit tip = active;
        Box box = tip.box;
        var anchor = new TooltipPositionResolver.Rect(getPosition().x + box.x, getPosition().y + box.y, box.w, box.h);
        var binding = ShanhaiKeyMappings.TOOLTIP_VALUE_DETAILS;
        Component key = binding == null || binding.isUnbound() ? null : binding.getTranslatedKeyMessage();
        var series = com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog.STELLAR;
        var style = com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog.style(series);
        var material = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().themed()
                ? com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltips.material(style, tip.type, graphics.guiWidth(), graphics.guiHeight())
                : ShanhaiTooltips.material(tip.type, TooltipSurface.NEUTRAL_ACCENT, graphics.guiWidth(), graphics.guiHeight());
        var obstacles = new ArrayList<>(ShanhaiTooltips.exclusions(client.screen, graphics.guiWidth(), graphics.guiHeight()));
        obstacles.add(new TooltipPositionResolver.Rect(mouseX, mouseY, 1, 1));
        try (var profile = StarLifterTerminalPreview.profile("Tooltip")) {
            if (!hoverTip.show(graphics, font(), box, List.of(tip, key == null ? "" : key), () -> tooltipBlocks(tip, key),
                    anchor, obstacles, material, now, 300, reducedTooltip)) {
                var lines = new java.util.ArrayList<Component>();
                if (tip.text != null) lines.add(tip.text);
                for (MetricValue metric : tip.values) {
                    lines.add(metric.amount == null ? Component.translatable("gt_shanhai.tooltip.missing_value", metric.label)
                            : metric.label.copy().append(" ").append(metric.amount.toString()).append(" ").append(metric.unit));
                }
                if (!lines.isEmpty()) graphics.renderComponentTooltip(font(), lines, mouseX, mouseY);
            }
        }
    }

    private Hit activeTooltip(double x, double y, int hovered) {
        Hit info = tooltip != null && tooltip.box.contains(x, y) ? tooltip : null;
        if (hovered < 0 || page >= RESEARCH && info != null) return info;
        var action = actions.get(hovered);
        Component text = action.feedback == null ? action.text : action.feedback;
        return new Hit(action.box, text, action.enabled ? TooltipTypes.ACTION : TooltipTypes.STATUS);
    }

    private static List<? extends TooltipContent.Block> tooltipBlocks(Hit tip, Component detailsKey) {
        var blocks = new java.util.ArrayList<TooltipContent.Block>();
        if (tip.text != null) blocks.add(new TooltipContent.Text(tip.text, TooltipContent.Role.DESCRIPTION));
        for (MetricValue metric : tip.values) {
            blocks.add(metric.amount != null ? metric.numeric() : new TooltipContent.Text(
                    Component.translatable("gt_shanhai.tooltip.missing_value", metric.label), TooltipContent.Role.STATUS));
        }
        if (detailsKey != null && tip.values.stream().anyMatch(metric -> metric.amount != null)) {
            blocks.add(new TooltipContent.Keycap(Component.translatable("gt_shanhai.tooltip.exact_value_key", detailsKey)));
        }
        return blocks;
    }

    private boolean openExactValue(double x, double y) {
        if (frame.locksEntrance() || !sync.ready()) return false;
        Hit tip = activeTooltip(x, y, hit(x, y));
        if (tip == null) return false;
        var values = tip.values.stream().filter(metric -> metric.amount != null).map(MetricValue::numeric).toList();
        if (values.isEmpty()) return false;
        var client = Minecraft.getInstance();
        TooltipNumberDetails.open(client.screen, values);
        return true;
    }

    boolean overBootSkip(double x, double y) {
        return actions.stream().anyMatch(action -> action.enabled && action.text.equals(t("boot.skip"))
                && action.box.contains(x - getPosition().x, y - getPosition().y));
    }

    void scrollBoot(double x, double y, double delta) {
        if (frame.fullEntrance() && frame.playingBoot()) {
            bootLog.scroll(x - getPosition().x, y - getPosition().y, delta, motion().nowMs());
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double x = mouseX - getPosition().x, y = mouseY - getPosition().y;
        var binding = ShanhaiKeyMappings.TOOLTIP_VALUE_DETAILS;
        if (binding != null && binding.isActiveAndMatches(InputConstants.Type.MOUSE.getOrCreate(button))
                && openExactValue(x, y)) return true;
        if (button == 0 && terminalEmblem(x, y)) {
            personality.press(motion().nowMs());
            return true;
        }
        zoomFocused = button == 0 && zoomSlider != null && zoomSlider.contains(x, y);
        if (zoomFocused) {
            interruptEntrance();
            zoomBeforeDrag = camera.zoom();
            focus = null;
            dragZoom(x);
            return true;
        }
        int hit = hit(x, y);
        if (button == 0 && hit >= 0) {
            var action = actions.get(hit);
            if (action.enabled) {
                focus = action.anchor;
                pressed = action;
            } else {
                String control = action.text.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text
                        ? text.getKey() : action.icon;
                personality.disabled("panel:" + page + ":" + control + ":" + action.anchor.x + ":" + action.anchor.y,
                        motion().nowMs());
            }
            return true;
        }
        focus = null;
        cameraMenu = false;
        if (page == RESEARCH && researchCanvas.click(x, y, button)) return true;
        if ((button == 0 || button == 2) && isPreviewPage(page) && overPreview(x, y)
                && StarLifterVisual.PREVIEW.enabled()) {
            interruptEntrance();
            camera.begin(button, motion().nowMs());
            return true;
        }
        if (button == 0 && page == 2 && recipeScroll.isActive() && recipeScroll.isMouseOverElement(mouseX, mouseY)
                && net.minecraft.client.gui.screens.Screen.hasShiftDown()) {
            openResearchReference("process");
            return true;
        }
        if ((button == 0 || button == 1) && page == 2 && recipeScroll.isActive()
                && recipeScroll.isMouseOverElement(mouseX, mouseY) && LDLib.isJeiLoaded()
                && JEIPlugin.jeiRuntime != null
                && recipeScroll.getXEIIngredientOverMouse(mouseX, mouseY) instanceof IClickableIngredient<?> ingredient) {
            OPEN.play();
            var jei = JEIPlugin.jeiRuntime;
            jei.getRecipesGui().show(jei.getJeiHelpers().getFocusFactory()
                    .createFocus(button == 0 ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT, ingredient.getTypedIngredient()));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private boolean terminalEmblem(double x, double y) {
        return opening >= .95f && !frame.locksEntrance() && x >= 6 && x < 23 && y >= 5 && y < 22;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (page == RESEARCH && researchCanvas.drag(button, dx, dy)) return true;
        if (button == 0 && !Float.isNaN(zoomBeforeDrag) && zoomSlider != null) {
            dragZoom(mouseX - getPosition().x);
            return true;
        }
        if (!camera.owns(button)) return super.mouseDragged(mouseX, mouseY, button, dx, dy);
        camera.drag(dx, dy, preview.w, preview.h, motion().nowMs());
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (page == RESEARCH && researchCanvas.release(mouseX - getPosition().x, mouseY - getPosition().y, button)) return true;
        if (button == 0 && !Float.isNaN(zoomBeforeDrag)) {
            zoomBeforeDrag = Float.NaN;
            ADJUST.play();
            return true;
        }
        if (camera.owns(button)) {
            double x = mouseX - getPosition().x, y = mouseY - getPosition().y;
            if (camera.release(motion().nowMs()) && overPreview(x, y) && (page == 0 || page == 4)) {
                var bounds = previewBounds.renderBounds();
                int hit = StarLifterTerminalPreview.pick((float) ((x - bounds.x()) / bounds.width()),
                        (float) ((y - bounds.y()) / bounds.height()));
                if (hit >= 0) {
                    FOCUS.play();
                    long time = motion().nowMs();
                    if (hit == ring && lastRingClick != Long.MIN_VALUE && time - lastRingClick <= 350) {
                        focusRing();
                        lastRingClick = Long.MIN_VALUE;
                    } else {
                        if (hit != ring) setRing(hit);
                        lastRingClick = time;
                    }
                }
            }
            return true;
        }
        if (button == 0 && pressed != null) {
            int selected = hit(mouseX - getPosition().x, mouseY - getPosition().y);
            Action prior = pressed;
            pressed = null;
            if (selected >= 0) {
                var action = actions.get(selected);
                if (action.anchor.equals(prior.anchor) && action.enabled) {
                    interruptEntrance();
                    (prior.pinned ? prior : action).activate();
                }
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseWheelMove(double mouseX, double mouseY, double delta) {
        double x = mouseX - getPosition().x, y = mouseY - getPosition().y;
        if (page == RESEARCH && researchCanvas.wheel(x, y, delta)) return true;
        if (page == LEGACY && evolutionPages.scrollLegacy(x, y, delta)) return true;
        if (opening < 1 && frame.fullEntrance() && frame.playingBoot() && bootLog.scroll(x, y, delta, motion().nowMs())) return true;
        if (isPreviewPage(page) && overPreview(x, y) && StarLifterVisual.PREVIEW.enabled()) {
            interruptEntrance();
            var bounds = previewBounds.renderBounds();
            camera.wheel(delta, (x - bounds.x()) / bounds.width() - .5,
                    (y - bounds.y()) / bounds.height() - .5, motion().nowMs());
            return true;
        }
        if (page == 4 && DETAIL.contains(x, y)) {
            diagnosticMotion.scrollBy(-delta * 12, motion().nowMs(), reduced);
            return true;
        }
        if (page == 2 && recipeScroll.isActive() && recipeScroll.isMouseOverElement(mouseX, mouseY) && recipeOffset.maxOffset() > 0) {
            if (Math.abs(recipeOffset.offset() - recipeScroll.getScrollYOffset()) > 1) {
                recipeOffset.scrollTo(recipeScroll.getScrollYOffset());
                recipeMotion.synchronize();
            }
            recipeMotion.scrollBy(-delta * 13, motion().nowMs(), reduced);
            if (reduced) recipeScroll.setScrollYOffset((int) Math.round(recipeOffset.offset()));
            return true;
        }
        return super.mouseWheelMove(mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        var binding = ShanhaiKeyMappings.TOOLTIP_VALUE_DETAILS;
        if (binding != null && binding.isActiveAndMatches(InputConstants.getKey(key, scan))
                && openExactValue(pointerX, pointerY)) return true;
        if (page == RESEARCH && researchCanvas.key(key, scan, modifiers)) return true;
        if (page == CAPTURE_SUPPLY && key == GLFW.GLFW_KEY_ESCAPE) {
            closeCaptureSupply();
            CLOSE.play();
            return true;
        }
        if (page == LEGACY && key == GLFW.GLFW_KEY_ESCAPE && evolutionPages.skipLegacy()) return true;
        if (key == GLFW.GLFW_KEY_ESCAPE && evolutionPages.skipPromotion(now)) return true;
        if (key == GLFW.GLFW_KEY_ESCAPE && cameraMenu) {
            cameraMenu = false;
            CLOSE.play();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && immersive && Float.isNaN(zoomBeforeDrag)) {
            toggleImmersive();
            CLOSE.play();
            return true;
        }
        if (zoomFocused) {
            if (key == GLFW.GLFW_KEY_ESCAPE && !Float.isNaN(zoomBeforeDrag)) {
                camera.setZoom(zoomBeforeDrag, motion().nowMs());
                zoomBeforeDrag = Float.NaN;
                return true;
            }
            if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
                ADJUST.play();
                camera.setZoom(camera.zoom() + (key == GLFW.GLFW_KEY_LEFT ? -.05f : .05f), motion().nowMs());
                return true;
            }
        }
        if (key == GLFW.GLFW_KEY_TAB && !actions.isEmpty()) {
            zoomFocused = false;
            int step = (modifiers & GLFW.GLFW_MOD_SHIFT) != 0 ? -1 : 1;
            int start = actionIndex(focus);
            if (start < 0 && step < 0) start = 0;
            for (int i = 1; i <= actions.size(); i++) {
                var action = actions.get(Math.floorMod(start + i * step, actions.size()));
                if (action.enabled) {
                    focus = action.anchor;
                    break;
                }
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE) {
            int focused = actionIndex(focus);
            if (focused >= 0 && actions.get(focused).enabled) {
                interruptEntrance();
                actions.get(focused).activate();
                return true;
            }
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return page == RESEARCH && researchCanvas.typed(codePoint, modifiers) || super.charTyped(codePoint, modifiers);
    }

    private void select(int target) {
        if (target == ENGINEERING) {
            openCertification("");
            return;
        }
        if (target == page) return;
        long time = motion().nowMs();
        int direction = Integer.compare(target, page);
        var previous = layers[page];
        previous.x.blendTo(-direction * 6, time, 0, 180, SMOOTHSTEP);
        previous.opacity.blendTo(0, time, 0, 180, SMOOTHSTEP);
        var incoming = layers[target];
        if (incoming.opacity.sample(time, reduced) <= .01f) incoming.x.snapTo(direction * 6);
        incoming.x.blendTo(0, time, 0, 180, SMOOTHSTEP);
        incoming.opacity.blendTo(1, time, 0, 180, SMOOTHSTEP);
        interruptEntrance();
        camera.cancel(time);
        cameraHistory[page] = camera.pose();
        if (page == RESEARCH) researchCanvas.close();
        page = target;
        refreshEvolutionSubscription();
        cameraMenu = false;
        focus = new Box(5 + 38 * navigationPage(target), NAV_Y, 36, NAV_HEIGHT);
        pressed = null;
        actions.clear();
        zoomFocused = false;
        zoomBeforeDrag = Float.NaN;
        viewportWidth.animateTo(target == 2 ? 91 : target == 3 ? 102 : PREVIEW.w, time);
        viewportX.animateTo(target == 2 ? 180 : 5, time);
        float visible = isPreviewPage(target) ? 1 : 0;
        if (viewportPresence.target() != visible) viewportPresence.blendTo(visible, time, 0, 180, SMOOTHSTEP);
        if (cameraHistory[target] != null) camera.restore(cameraHistory[target], time, reduced);
        setFraming(time);
        recipeScroll.setVisible(false).setActive(false);
    }

    private static boolean isPreviewPage(int target) { return target <= 4; }

    private static int navigationPage(int target) {
        return target == ENGINEERING ? 4 : target >= RESEARCH ? 1 : target;
    }

    private void setFraming(long time) {
        stellarFraming.animateTo(page == 1 && stellarOnly ? 1 : 0, time);
        transportFraming.animateTo(page == 2 ? 1 : 0, time);
        engineering.animateTo(page == 4 ? 1 : 0, time);
        transparency.animateTo(transparent && (page == 0 || page == 4) ? 1 : 0, time);
        ringEmphasis.animateTo((page == 0 || page == 4) && ring >= 0 ? 1 : 0, time);
    }

    private void resetCamera() {
        camera.reset(motion().nowMs());
    }

    void startBoot(long time, boolean full) {
        bootLog.start();
        if (full) camera.enter(time);
    }

    void cancelBootCamera() { camera.cancel(motion().nowMs()); }

    private void interruptEntrance() {
        if (frame.skipEntrance()) camera.cancel(motion().nowMs());
    }

    private void toggleImmersive() {
        if (!immersive) {
            inventoryBeforeImmersion = frame.inventoryBay();
            if (!frame.setInventoryBay(InventoryBay.COLLAPSED, false)) return;
        } else if (!frame.setInventoryBay(inventoryBeforeImmersion, false)) {
            return;
        }
        immersive = !immersive;
        immersiveMotion.animateTo(immersive ? 1 : 0, motion().nowMs());
        recipeScroll.setVisible(!immersive && page == 2).setActive(!immersive && page == 2);
        cameraMenu = false;
    }

    private void focusStar() {
        camera.aim(camera.yaw(), camera.pitch(), 2.05f, Vec3.ZERO, 1, fitSpan, motion().nowMs());
    }

    private void topView() {
        camera.aim(0, 1.55f, 1, Vec3.ZERO, 1, fitSpan, motion().nowMs());
    }

    private void focusCabin() {
        if (page == 1 && stellarOnly) {
            stellarOnly = false;
            setFraming(motion().nowMs());
        }
        isolateRing = false;
        float heading = sync.group("status").getFloat("heading") * Mth.DEG_TO_RAD;
        camera.aim((float) (-Math.PI / 2) - heading, .24f, 3,
                StarLifterStructure.controlAnchor().yRot(heading), (float) preview.w / preview.h,
                StarLifterTerminalPreview.fitSpan((float) preview.w / preview.h, 0), motion().nowMs());
    }

    private void setRing(int target) {
        ring = target;
        if (ring < 0) isolateRing = false;
        else {
            scannedRing = target;
            restartRingScan();
        }
        ringEmphasis.animateTo(ring < 0 ? 0 : 1, motion().nowMs());
    }

    void restartRingScan() { ringScanStart = motion().nowMs(); }

    private void focusRing() {
        var normal = StarLifterGeometry.RINGS.get(ring).orientation(modelRingTick).transform(new org.joml.Vector3f(0, 1, 0));
        new org.joml.Quaternionf().rotateY(sync.group("status").getFloat("heading") * Mth.DEG_TO_RAD).transform(normal);
        if (normal.z < 0) normal.negate();
        float yaw = (float) Math.atan2(-normal.x, normal.z);
        float pitch = Mth.clamp((float) Math.asin(normal.y), -1.53f, 1.53f);
        camera.aim(yaw, pitch, 1.15f, Vec3.ZERO, 1, fitSpan, motion().nowMs());
    }

    private void showRows(GuiGraphics g, List<Component> rows, Box box, int firstY, int visible) {
        diagnosticScroll.resize(rows.size() * 11, visible * 11);
        int offset = (int) Math.round(diagnosticScroll.offset());
        int first = offset / 11;
        int x = getPosition().x + actionShift, y = getPosition().y;
        g.enableScissor(x + box.x, y + firstY, x + box.x + box.w, y + firstY + visible * 11);
        try {
            for (int i = first; i < Math.min(rows.size(), first + visible + 1); i++) {
                line(g, rows.get(i), box.x + 6, firstY + i * 11 - offset, box.w - 15, MUTED);
            }
            if (diagnosticScroll.maxOffset() > 0) {
                int height = visible * 11;
                fill(g, new Box(box.x + box.w - 5, firstY + diagnosticScroll.thumbTop(height), 2,
                        diagnosticScroll.thumbHeight(height)), MUTED);
            }
        } finally {
            g.disableScissor();
        }
    }

    private void reasonTooltip(Box box) {
        box = box.translate(actionShift, 0);
        if (!outgoing && tooltip == null && box.contains(pointerX, pointerY)) {
            var reason = workbenchReason();
            if (reason != null) tooltip = new Hit(box, reason, TooltipTypes.DIAGNOSTIC);
        }
    }

    private Component recipeName() {
        GTRecipe active = sync.recipe();
        var spectrum = StellarPlasmaSpectrum.entry(ResourceLocation.tryParse(sync.group("evolution").getString("harvestId")));
        if (spectrum != null) return spectrum.label();
        if (active != null && active.data.contains("channel")) {
            return Component.translatable(active.data.getString("channel"));
        }
        var recipe = sync.group("recipe");
        if (!recipe.contains("id")) return t("recipe.none");
        var id = ResourceLocation.tryParse(recipe.getString("id"));
        return Component.literal(id == null ? recipe.getString("id") : id.getPath().replace('_', ' '));
    }

    private Component progressLabel() {
        var data = sync.group("progress");
        int current = data.getInt("current"), total = data.getInt("total");
        return total <= 0 ? t("recipe.no_progress") : t("recipe.progress", current, total, Math.max(0, total - current));
    }

    private double progressRatio() {
        var data = sync.group("progress");
        int current = data.getInt("current"), total = data.getInt("total");
        var recipe = sync.recipe();
        boolean running = sync.group("status").getString("state").equals("working");
        float fraction = total <= 0 ? 0 : Mth.clamp((float) current / total, 0, 1);
        if (!running || recipe != progressRecipe || total != progressTotal || current < progressValue) {
            progress.snapTo(fraction);
        } else if (current != progressValue) {
            progress.blendTo(fraction, now, 0, 145, SMOOTHSTEP);
        }
        if (current != progressValue || total != progressTotal || recipe != progressRecipe) {
            progressValue = current;
            progressTotal = total;
            progressRecipe = recipe;
        }
        return Math.min(fraction, progress.sample(now, reduced));
    }

    private void add(Box box, String icon, Component text, int color, boolean selected, StarLifterTerminalSounds cue, Runnable run) {
        add(box, icon, text, color, selected, true, cue, run);
    }

    private void add(Box box, String icon, Component text, int color, boolean selected, boolean enabled,
                     StarLifterTerminalSounds cue, Runnable run) {
        add(box, icon, text, color, selected, enabled, null, cue, run);
    }

    private void add(Box box, String icon, Component text, int color, boolean selected, boolean enabled,
                     Component hint, StarLifterTerminalSounds cue, Runnable run) {
        if (!outgoing) actions.add(new Action(box.translate(actionShift, 0), anchor(box), icon, text, color,
                selected, enabled && opacity >= .20f, opacity, hint, cue, run));
    }

    private void command(Box box, String icon, Component label, boolean selected,
                         StarLifterTerminalSync.Command command, boolean available) {
        command(box, icon, label, selected, command, available, null, null);
    }

    private void command(Box box, String icon, Component label, boolean selected,
                         StarLifterTerminalSync.Command command, boolean available, CompoundTag quote, Component detail) {
        if (outgoing) return;
        var response = sync.response(command);
        boolean pending = response != null && response.pending();
        Component status = response == null ? null : t(response.message());
        boolean readOnly = sync.ready() && (command == WORK || command == SHOW) && !sync.controlsAllowed();
        boolean enabled = available && sync.ready() && !pending && !readOnly;
        int color = readOnly ? MUTED : response == null ? CYAN : pending ? GOLD : response.successful() ? CYAN : ALERT;
        Component hint = detail != null ? detail : readOnly ? t("action.read_only") : status;
        if (!sync.ready()) hint = t("sync");
        else if (!available && hint == null) hint = fullObservationStatus(sceneTime);
        else if (command == WORK && hint == null) hint = Component.translatable(selected
                ? "gt_shanhai.tooltip.action.pause" : "gt_shanhai.tooltip.action.resume");
        actions.add(new Action(box.translate(actionShift, 0), anchor(box), icon, quote != null || status == null ? label : status, color, selected,
                enabled && opacity >= .20f, opacity, hint, null, () -> {
                    if (quote == null ? sync.submit(command, !selected) : sync.reactivate(quote)) SUBMIT.play();
                }, pending, quote != null));
    }

    private Box anchor(Box box) {
        return box.y == 121 + contentGrowth ? box.translate(0, -contentGrowth) : box;
    }

    private int actionIndex(Box box) {
        if (box == null) return -1;
        for (int i = 0; i < actions.size(); i++) {
            if (actions.get(i).anchor.equals(box)) return i;
        }
        return -1;
    }

    private int hit(double x, double y) {
        for (int i = actions.size() - 1; i >= 0; i--) {
            if (actions.get(i).box.contains(x, y)) return i;
        }
        return -1;
    }

    private void drawAction(GuiGraphics g, Action action, int mx, int my, boolean nav) {
        Box box = action.box;
        boolean hover = action.enabled && box.contains(mx, my);
        boolean down = hover && pressed != null && action.anchor.equals(pressed.anchor);
        int base = action.selected ? CHROME : PANEL;
        float emphasis = reduced ? (hover ? 1 : 0) : feedback.follow(action.anchor, hover ? 1 : 0, now);
        fill(g, box, down ? HOVER : blendColor(base, HOVER, emphasis));
        if (action.selected && !nav) g.fill(box.x, box.y + box.h - 1, box.x + box.w, box.y + box.h, tint(action.color));
        if (action.anchor.equals(focus)) g.renderOutline(box.x, box.y, box.w, box.h, tint(action.color));
        if (action.pending) BrandLoading.draw(g, BrandLoading.Style.INLINE, BrandLoading.Theme.ENGINEERING,
                box.x + 2, box.y + box.h - 1, box.w - 4, 1, BrandLoading.UNKNOWN, action.opacity, reduced, now);
        if (nav) {
            int side = compactNavigation ? 12 : 7;
            StarLifterTerminalGlyphs.draw(g, action.icon, box.x + (box.w - side) / 2,
                    box.y + (compactNavigation ? 3 : 1) + (down ? 1 : -Math.round(emphasis)), side, tint(action.color));
            if (action.icon.equals("diagnostic") && statusTarget == ALERT) {
                fill(g, new Box(box.x + box.w - 6, box.y + 3, 2, 2), ALERT);
            }
            if (!compactNavigation) {
                var label = t("nav." + action.icon);
                line(g, label, box.x + Math.max(2, (box.w - font().width(label)) / 2), box.y + 9, box.w - 4, BRIGHT);
            }
            return;
        }
        if ("text".equals(action.icon)) {
            line(g, action.text, box.x + 2, box.y + 2, box.w - 3, action.color, Role.ACTION, Math.min(11, box.h - 3));
            return;
        }
        int icon = box.h - 4;
        boolean iconsOnly = box.w < 40;
        StarLifterTerminalGlyphs.draw(g, action.icon, box.x + (iconsOnly ? (box.w - icon) / 2 : 3),
                box.y + 2, icon, tint(action.enabled || action.feedback != null ? action.color : MUTED));
        if (action.enabled && (down || emphasis > .02f)) drawActionFeedback(g, action, emphasis, down);
        if (!iconsOnly) line(g, action.text, box.x + box.h + 1, box.y + (box.h - 8) / 2, box.w - box.h - 4,
                action.enabled ? BRIGHT : MUTED);
    }

    private void drawActionFeedback(GuiGraphics g, Action action, float emphasis, boolean down) {
        var b = action.box;
        int length = Math.max(1, Math.round((b.w - 4) * (down ? .92f : emphasis * .7f)));
        int center = b.x + b.w / 2;
        int color = tint(Math.round(down ? 220 : 128 * emphasis) << 24 | action.color & 0xffffff);
        switch (action.icon) {
            case "power", "star" -> {
                int left = b.x + 2;
                int extent = Math.max(2, b.h - 4);
                g.renderOutline(left, b.y + 2, extent, extent, color);
                g.fill(left, b.y + 1, left + Math.min(extent, length), b.y + 2, color);
            }
            case "diagnostic", "locate" -> {
                int scan = Mth.lerpInt(emphasis, b.y + 2, b.y + b.h - 2);
                g.fill(b.x + 2, scan, b.x + 2 + length, scan + 1, color);
            }
            case "fullscreen", "orthographic" -> {
                g.fill(b.x, b.y, b.x + Math.min(length, 4), b.y + 1, color);
                g.fill(b.x + b.w - Math.min(length, 4), b.y + b.h - 1, b.x + b.w, b.y + b.h, color);
            }
            case "inventory" -> {
                for (int i = -1; i <= 1; i++) {
                    int x = center + i * Math.max(2, length / 3);
                    g.fill(x, b.y + b.h - 2, x + 1, b.y + b.h - 1, color);
                }
            }
            case "recipe", "play", "pause", "reset", "fit", "render" ->
                    g.fill(b.x + 2, b.y + b.h - 2, b.x + 2 + length, b.y + b.h - 1, color);
            default -> { }
        }
    }

    private static int blendColor(int from, int to, float ratio) {
        return 0xff000000 | Mth.lerpInt(ratio, from >> 16 & 255, to >> 16 & 255) << 16
                | Mth.lerpInt(ratio, from >> 8 & 255, to >> 8 & 255) << 8
                | Mth.lerpInt(ratio, from & 255, to & 255);
    }

    private void line(GuiGraphics g, Component text, int x, int y, int width, int color) {
        line(g,text,x,y,width,color,Role.BODY,10);
    }

    private void line(GuiGraphics g, Component text, int x, int y, int width, int color, Role role, int slot) {
        if (opacity < .03f || width <= 0) return;
        int em = role.em(getSize().width, getSize().height, slot);
        if (letters.draw(g,font(),text,x,y,width,em,tint(color),role)) {
            var box = new Box(x + actionShift, y, width, 10);
            if (!outgoing && box.contains(pointerX, pointerY)) tooltip = new Hit(box, text);
        }
    }

    private void progress(GuiGraphics g, Box box, double fraction, int color) {
        fill(g, box, RULE);
        int length = (int) Math.round(Mth.clamp(fraction, 0, 1) * box.w);
        g.fill(box.x, box.y, box.x + length, box.y + box.h, tint(color));
        if (color == CYAN && length > 3 && !reduced && !paused
                && sync.group("status").getString("state").equals("working")) {
            int lead = Math.min(length, (int) ((now % 1000) * (length + 9) / 1000));
            int tail = Math.max(0, lead - 8);
            if (tail < lead) g.fill(box.x + tail, box.y, box.x + lead, box.y + box.h, tint(0xffe2fcff));
        }
    }

    private void panel(GuiGraphics g, Box box) {
        fill(g, box, PANEL);
        g.renderOutline(box.x, box.y, box.w, box.h, tint(RULE));
    }

    private void fill(GuiGraphics g, Box box, int color) {
        g.fill(box.x, box.y, box.x + box.w, box.y + box.h, tint(color));
    }

    private int tint(int color) {
        return color & 0xffffff | Math.round((color >>> 24) * opacity) << 24;
    }

    private static int color(int page) {
        return page <= 1 ? GOLD : page == 3 ? VIOLET : CYAN;
    }

    private static net.minecraft.client.gui.Font font() { return Minecraft.getInstance().font; }

    private static Component t(String key, Object... args) { return Component.translatable(TEXT + key, args); }

}
