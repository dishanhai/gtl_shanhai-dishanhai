package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry.Point;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialLayout;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterStructure;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInnerLatchBlock;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StarLifterMotion;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.Locale;
import java.util.Objects;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL13.GL_MULTISAMPLE;

/** Reuses the world meshes and effects in an isolated render target. */
public final class StarLifterTerminalPreview {
    private static final int MAX_PREVIEW_PIXELS = 3840 * 2160;
    private static final Storage INLINE = new Storage(), FULLSCREEN = new Storage(), ARCHIVE = new Storage();
    private static final RadiusScene LIVE_RADIUS = new RadiusScene(), ARCHIVE_RADIUS = new RadiusScene();
    private static final boolean STELLAR_DEBUG = Boolean.getBoolean("gt_shanhai.stellar.debug");
    private static final boolean FIXED_CAMERA = Boolean.getBoolean("gt_shanhai.stellar.fixedCamera");
    private static final boolean FIXED_EXPOSURE = Boolean.getBoolean("gt_shanhai.stellar.fixedExposure");
    private static final float[] CLEAR_COLOR = {0, 0, 0, 0}, CLEAR_DEPTH = {1};
    private static final int[] WORKBENCH_VIEWPORT = new int[4];
    private static ShaderInstance composite, observation;
    private static Storage presented;
    private static int activeWidth, activeHeight, textureLimit, sampleLimit;
    private static VertexBuffer fixed;
    private static View rendered;
    private static StellarRadiusController.Overrides renderedOverrides;
    private static float renderedAspect;
    private static long renderedCoronaRevision;
    private static int hovered = -1;
    private static final Matrix4f CAMERA = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f PERSPECTIVE = new Matrix4f();
    private static final Matrix4f PROJECT_FAULT = new Matrix4f();
    private static final Matrix4f INVERSE = new Matrix4f();
    private static final int[] SWEEP_COLORS = {0x683fe1d5, 0x7096bdff, 0x68d4a6ff, 0x68efbd7f};

    public record View(float yaw, float pitch, float zoom, float panX, float panY, float heading,
                       double ticks, int ring, boolean isolate, float stellar, float transport, StarLifterMotion quality,
                       StarLifterVisualState visual, double ringTicks, double gameTick,
                       float fitSpan, float light, float bootExposure, float bootScan, float fieldOfView,
                       float selection, float selectionSweep, float engineering, float projectionMix,
                       StarLifterInstallation installation, int materialTier, float explosion, float transparency) {
        public View(float yaw, float pitch, float zoom, float panX, float panY, float heading,
                    double ticks, int ring, boolean isolate, float stellar, float transport, StarLifterMotion quality,
                    StarLifterVisualState visual, double ringTicks, double gameTick, float fitSpan, float light,
                    float bootExposure, float bootScan, float fieldOfView, float selection, float selectionSweep,
                    float engineering, float projectionMix, StarLifterInstallation installation, int materialTier,
                    float explosion) {
            this(yaw, pitch, zoom, panX, panY, heading, ticks, ring, isolate, stellar, transport, quality, visual,
                    ringTicks, gameTick, fitSpan, light, bootExposure, bootScan, fieldOfView, selection, selectionSweep,
                    engineering, projectionMix, installation, materialTier, explosion, 0);
        }
        public View(float yaw, float pitch, float zoom, float panX, float panY, float heading,
                    double ticks, int ring, boolean isolate, float stellar, float transport, StarLifterMotion quality,
                    StarLifterVisualState visual, double ringTicks, double gameTick, float fitSpan, float light,
                    float bootExposure, float bootScan, float fieldOfView, float selection, float selectionSweep,
                    float engineering, float projectionMix, StarLifterInstallation installation, int materialTier) {
            this(yaw, pitch, zoom, panX, panY, heading, ticks, ring, isolate, stellar, transport, quality, visual,
                    ringTicks, gameTick, fitSpan, light, bootExposure, bootScan, fieldOfView, selection, selectionSweep,
                    engineering, projectionMix, installation, materialTier, 0);
        }
        public View(float yaw, float pitch, float zoom, float panX, float panY, float heading,
                    double ticks, int ring, boolean isolate, float stellar, float transport, StarLifterMotion quality,
                    StarLifterVisualState visual, double ringTicks, double gameTick,
                    float fitSpan, float light, float bootExposure, float bootScan, float fieldOfView,
                    float selection, float selectionSweep, float engineering, float projectionMix) {
            this(yaw, pitch, zoom, panX, panY, heading, ticks, ring, isolate, stellar, transport, quality, visual, ringTicks,
                    gameTick, fitSpan, light, bootExposure, bootScan, fieldOfView, selection, selectionSweep, engineering,
                    projectionMix, null, 1);
        }

        boolean starOnly() { return stellar >= .995f; }
        boolean separated() { return explosion > 0 && !isolate && !starOnly(); }
        boolean perspective() { return !separated() && projectionMix > 0 && fieldOfView > 0; }

        Vector3f ringCenter(int index, Vector3f center) {
            if (!separated()) return center.zero();
            float spacing = Envelope.RADIUS + .10f;
            // Arrange the rings in the image plane, then express their centers in model coordinates.
            center.set(index % 2 == 0 ? -spacing : spacing, index < 2 ? spacing : -spacing, 0)
                    .rotateX(FIXED_CAMERA ? -.44f : -pitch)
                    .rotateY(FIXED_CAMERA ? .42f : -yaw)
                    .rotateY((float) Math.toRadians(-heading));
            return center;
        }

        float structureRadius() {
            return Envelope.RADIUS + (separated() ? (float) Math.sqrt(2) * (Envelope.RADIUS + .10f) : 0);
        }

        public View structurePresentation(boolean standard, float separation, float translucent) {
            if (!standard && separation == 0 && translucent == 0) return this;
            return new View(yaw, pitch, zoom, panX, panY, heading, ticks, ring, isolate, stellar, transport, quality,
                    visual, ringTicks, gameTick, fitSpan, light, bootExposure, bootScan,
                    fieldOfView, selection, selectionSweep, engineering, projectionMix, standard ? null : installation,
                    standard ? visual.engineeringTier() : materialTier, separation, translucent);
        }

        public View workbench(float yaw, float pitch, float zoom, float panX, float panY, float stellar,
                              float exposure, float perspective, View clock,
                              StarLifterMotion quality) {
            return new View(yaw, pitch, zoom, panX, panY, heading, clock.ticks, ring, isolate, stellar,
                    transport, quality, visual, clock.ringTicks, clock.gameTick, fitSpan, light, exposure, bootScan,
                    .67f, selection, selectionSweep, engineering, perspective,
                    installation, materialTier, explosion, transparency);
        }

        View inspectTime(View frozen, int steps) {
            return new View(yaw, pitch, zoom, panX, panY, heading, frozen.ticks + steps, ring, isolate, stellar,
                    transport, quality, frozen.visual, frozen.ringTicks + steps, frozen.gameTick + steps,
                    fitSpan, light, bootExposure, bootScan, fieldOfView, selection, selectionSweep, engineering,
                    projectionMix, installation, materialTier, explosion, transparency);
        }
    }

    private StarLifterTerminalPreview() {}

    @FunctionalInterface
    public interface ArchiveEquipmentMesh {
        void quad(int tier, StarLifterGeometry.Surface surface, Point a, Point b, Point c, Point d);
    }

    public static void archiveEquipment(int ring, ArchiveEquipmentMesh mesh) {
        StarLifterRig.archiveEquipment(ring, mesh);
    }

    public static boolean archiveReady() {
        return observation != null;
    }

    private static final class Storage {
        final StarLifterPreviewSamples samples = new StarLifterPreviewSamples();
        final StellarTargetRetry retry = new StellarTargetRetry();
        TextureTarget target;
        StellarHdr hdr;
        StellarRadiusController.Snapshot radius;
        double lastMeterTick = Double.NaN;
        float stellarSize = 1;
        boolean bloom = true, certifiedRings;
        int requestedSamples, lastWidth, lastHeight;
        Allocation workbenchRequest;

        boolean fits(int width, int height, int count) {
            return target != null && target.width >= width && target.height >= height && requestedSamples == count
                    && (hdr != null) == (composite != null && observation != null);
        }

        void reserve(int width, int height, int count) {
            if (target != null) {
                width = Math.max(width, target.width);
                height = Math.max(height, target.height);
                target.destroyBuffers();
                target = null;
            }
            boolean linear = composite != null && observation != null;
            samples.resize(width, height, count, linear);
            if (linear) {
                if (hdr == null) hdr = new StellarHdr(Minecraft.getInstance().getResourceManager());
                target = StellarHdr.createTarget(width, height, !samples.multisampled());
            } else {
                if (hdr != null) hdr.close();
                hdr = null;
                target = new TextureTarget(1, 1, !samples.multisampled(), Minecraft.ON_OSX);
                if (width != 1 || height != 1) target.resize(width, height, Minecraft.ON_OSX);
                target.setFilterMode(GL_LINEAR);
            }
            requestedSamples = count;
            lastWidth = lastHeight = 0;
        }

        void close() {
            if (target != null) target.destroyBuffers();
            samples.close();
            if (hdr != null) hdr.close();
            hdr = null;
            target = null;
            radius = null;
            lastMeterTick = Double.NaN;
            workbenchRequest = null;
        }
    }

    private record Allocation(int width, int height, int samples, boolean hdr) {}

    private static final class RadiusScene {
        private StarLifterInstallation installation;
        private StellarRadiusController controller = new StellarRadiusController();

        StellarRadiusController.Snapshot sample(View view, StellarRadiusController.Overrides overrides) {
            if (view.installation != installation) {
                installation = view.installation;
                controller = new StellarRadiusController();
            }
            return controller.sample(view.visual.spectrum(), view.visual.engineeringTier(), view.gameTick, overrides);
        }

        void reset() {
            installation = null;
            controller = new StellarRadiusController();
        }
    }

    private static final class Envelope {
        static final float RADIUS = measure();

        private static float measure() {
            var outer = StarLifterGeometry.RINGS.get(StarLifterGeometry.OUTER_RING);
            double[] max = {outer.outerLimit() * outer.outerLimit() + outer.height() * outer.height()};
            StarLifterStructure.forEachFixedPreviewBlock((x, y, z, symbol) -> {
                double nx = (Math.abs(x) + .5) / StarLifterGeometry.DEFAULT_RADIUS;
                double ny = (Math.abs(y) + .5) / StarLifterGeometry.DEFAULT_RADIUS;
                double nz = (Math.abs(z) + .5) / StarLifterGeometry.DEFAULT_RADIUS;
                max[0] = Math.max(max[0], nx * nx + ny * ny + nz * nz);
            });
            return (float) Math.sqrt(max[0]);
        }
    }

    public static float fitSpan(float aspect, float stellar) {
        return Mth.lerp(stellar, Envelope.RADIUS / .89f, .65f) / Math.min(1, aspect);
    }

    /** Fit the real photosphere from the previous frame; do not resample the surface or undo the user's size setting. */
    public static float studyZoom(float aspect, int workWidth, int workHeight, int canvasHeight) {
        if (FULLSCREEN.radius == null || FULLSCREEN.stellarSize <= 0 || canvasHeight <= 0) return 2.35f;
        float radius = FULLSCREEN.radius.photosphereRadius() / FULLSCREEN.stellarSize;
        return fitStudy(fitSpan(aspect, 0), radius, workWidth, workHeight, canvasHeight);
    }

    static float fitStudy(float span, float radius, int workWidth, int workHeight, int canvasHeight) {
        return radius > 0 && canvasHeight > 0 ? Mth.clamp(span * Math.min(.55f * workWidth, .67f * workHeight) /
                (radius * canvasHeight), 1.4f, 5.2f) : 2.35f;
    }

    static void register(RegisterShadersEvent event) {
        composite = null;
        observation = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter_terminal_composite"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), shader -> composite = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter_observation"),
                    DefaultVertexFormat.NEW_ENTITY), shader -> observation = shader);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("摘星者预览合成着色器加载失败", error);
        }
    }

    static ShaderInstance materialShader() { return observation; }
    static ShaderInstance compositeShader() { return composite; }

    public static StarLifterProfile profile(String stage) {
        return StarLifterProfile.begin("StarLifterUI." + stage, false);
    }

    public static void draw(GuiGraphics graphics, float x, float y, float w, float h, View view, Vec3 fault,
                            float mx, float my, boolean fullscreen, float reserveWidth, float reserveHeight,
                            float qualityWidth, float qualityHeight) {
        draw(graphics, x, y, w, h, view, fault, mx, my, fullscreen ? FULLSCREEN : INLINE,
                reserveWidth, reserveHeight, qualityWidth, qualityHeight);
    }

    public static void drawArchive(GuiGraphics graphics, float x, float y, float w, float h, View view, float mx, float my) {
        draw(graphics, x, y, w, h, view, null, mx, my, ARCHIVE, w, h, w, h);
    }

    public static void drawArchive(GuiGraphics graphics, float x, float y, float w, float h,
                                   View view, float mx, float my, float reserveWidth, float reserveHeight) {
        draw(graphics, x, y, w, h, view, null, mx, my, ARCHIVE,
                reserveWidth, reserveHeight, reserveWidth, reserveHeight);
    }

    /** The scene and its model must share a raster. The sky budget still controls MSAA and glass. */
    public static int sceneBudget(boolean showModel, int backgroundBudget) {
        return showModel ? MAX_PREVIEW_PIXELS : backgroundBudget;
    }

    public static void drawWorkbench(GuiGraphics graphics, int width, int height, View view, Vec3 fault,
                                     float mx, float my, int budget, float stellarSize, boolean bloom) {
        drawWorkbench(graphics, width, height, view, fault, mx, my, budget, stellarSize, bloom, view.installation() != null);
    }

    public static void drawWorkbench(GuiGraphics graphics, int width, int height, View view, Vec3 fault,
                                     float mx, float my, int budget, float stellarSize, boolean bloom,
                                     boolean certifiedRings) {
        draw(graphics, 0, 0, width, height, view, fault, mx, my, FULLSCREEN,
                width, height, width, height, budget, stellarSize, bloom, certifiedRings);
    }

    public static void drawWorkbenchDiagnostics(GuiGraphics graphics, int x, int y, int width, int height) {
        if (STELLAR_DEBUG && presented == FULLSCREEN && rendered != null && FULLSCREEN.radius != null) {
            drawDiagnosticLabel(graphics, x, y, x + width, y + height, rendered, FULLSCREEN.radius, true);
        }
    }

    public static void drawStudyBackdrop(GuiGraphics graphics, int width, int height, StarLifterVisualState state,
                                         float heading, double tick, boolean still) {
        float span = fitSpan((float) width / height, 0) * .88f;
        double visualTick = still ? state.since() + (double) StarLifterVisualState.STARTUP_TICKS : tick;
        var view = new View(.48f, .34f, 1, .16f, -.04f, heading, still ? 0 : tick,
                -1, false, .24f, 0, StarLifterMotion.MINIMAL, state, still ? 0 : state.ringTicks(tick), visualTick,
                span, 1, .23f, 1, 0, 0, 1, 0, 0);
        draw(graphics, 0, 0, width, height, view, null, -1, -1, ARCHIVE,
                width, height, width, height, 480_000, 1, false, false);
    }

    private static void draw(GuiGraphics graphics, float x, float y, float w, float h, View view, Vec3 fault,
                             float mx, float my, Storage storage, float reserveWidth, float reserveHeight,
                             float qualityWidth, float qualityHeight) {
        draw(graphics, x, y, w, h, view, fault, mx, my, storage, reserveWidth, reserveHeight,
                qualityWidth, qualityHeight, 0, 1, true, false);
    }

    private static void draw(GuiGraphics graphics, float x, float y, float w, float h, View view, Vec3 fault,
                             float mx, float my, Storage storage, float reserveWidth, float reserveHeight,
                             float qualityWidth, float qualityHeight, int budget, float stellarSize, boolean bloom, boolean certifiedRings) {
        graphics.flush();
        var minecraft = Minecraft.getInstance();
        var window = minecraft.getWindow();
        boolean workbench = storage == FULLSCREEN && budget > 0;
        if (workbench) glGetIntegerv(GL_VIEWPORT, WORKBENCH_VIEWPORT);
        double densityX = TerminalViewport.pixelsPerGuiUnit(workbench ? WORKBENCH_VIEWPORT[2] : window.getWidth(), window.getGuiScaledWidth());
        double densityY = TerminalViewport.pixelsPerGuiUnit(workbench ? WORKBENCH_VIEWPORT[3] : window.getHeight(), window.getGuiScaledHeight());
        if (textureLimit == 0) {
            textureLimit = glGetInteger(GL_MAX_TEXTURE_SIZE);
            sampleLimit = glGetInteger(GL_MAX_SAMPLES);
        }
        double budgetPixels = qualityWidth * densityX * qualityHeight * densityY;
        float scale = workbench ? 1 : switch (view.quality) {
            case MINIMAL -> storage == ARCHIVE ? 1 : .8f;
            case FULL -> (float) Math.clamp(Math.sqrt(MAX_PREVIEW_PIXELS / budgetPixels), 1, 2);
            default -> 1;
        };
        if (budget > 0) scale = (float) StellarSceneGlass.pixelScale(qualityWidth * densityX, qualityHeight * densityY,
                sceneBudget(workbench, budget));
        int desiredWidth = pixels(w, densityX * scale), desiredHeight = pixels(h, densityY * scale);
        int storageWidth = pixels(Math.max(w, reserveWidth), densityX * scale);
        int storageHeight = pixels(Math.max(h, reserveHeight), densityY * scale);
        int desiredSamples = budget > 0 ? budgetedSamples(view.quality, budget, desiredWidth * (long) desiredHeight, sampleLimit)
                : scale != 1 || storage == ARCHIVE && view.quality == StarLifterMotion.MINIMAL ? 0
                : Math.min(budgetPixels > 2_400_000 ? 0 : budgetPixels > 1_000_000 ? 2 : 4, sampleLimit);
        boolean workbenchAllocated = false;
        if (workbench) {
            var request = new Allocation(storageWidth, storageHeight, desiredSamples, composite != null && observation != null);
            long now = Util.getMillis();
            workbenchAllocated = storage.retry.due(!request.equals(storage.workbenchRequest), storage.target != null, now);
            if (workbenchAllocated) {
                closeStorage(storage);
                boolean ready = reserveWorkbench(storage, request.width, request.height, request.samples)
                        || reserveWorkbench(storage, Math.max(1, request.width / 2), Math.max(1, request.height / 2), 0);
                storage.retry.result(ready, now);
                storage.workbenchRequest = request;
            }
            if (storage.target == null) {
                hovered = -1;
                return;
            }
            desiredWidth = Math.min(desiredWidth, storage.target.width);
            desiredHeight = Math.min(desiredHeight, storage.target.height);
        } else {
            storage.workbenchRequest = null;
        }
        boolean allocate = !workbench && !storage.fits(storageWidth, storageHeight, desiredSamples);
        float aspect = w / h;
        view = CoronaInspector.previewTime(view);
        long coronaRevision = CoronaInspector.revision();
        boolean viewChanged = !view.equals(rendered) || aspect != renderedAspect || renderedCoronaRevision != coronaRevision;
        var overrides = STELLAR_DEBUG ? StarLifterRenderer.stellarDebugOverrides() : StellarRadiusController.Overrides.DEFAULT;
        if (viewChanged) {
            project(view, aspect, CAMERA, PROJECTION);
            INVERSE.set(PROJECTION).mul(CAMERA).invert();
        }
        boolean radiusChanged = viewChanged || !Objects.equals(overrides, renderedOverrides)
                || storage.stellarSize != stellarSize || storage.bloom != bloom
                || presented != storage || storage.radius == null;
        var radiusScene = storage == ARCHIVE ? ARCHIVE_RADIUS : LIVE_RADIUS;
        var rawRadius = radiusChanged ? radiusScene.sample(view, overrides).withDisplayScale(stellarSize) : null;
        float reserveScale = StarLifterGeometry.photosphereScale(view.visual.reserveFraction(view.gameTick));
        float photosphere = rawRadius == null ? storage.radius.photosphereRadius() : rawRadius.photosphereRadius() * reserveScale;
        int hit;
        try (var profile = profile("HitTest")) {
            hit = pick(view, mx, my, photosphere);
        }
        if (radiusChanged || certifiedRings != storage.certifiedRings || hit != hovered || allocate || workbenchAllocated || activeWidth != desiredWidth || activeHeight != desiredHeight) {
            hovered = hit;
            try (var profile = StarLifterProfile.begin("UIPreview", true)) {
                if (rawRadius == null) rawRadius = radiusScene.sample(view, overrides).withDisplayScale(stellarSize);
                storage.stellarSize = stellarSize;
                storage.bloom = bloom;
                storage.certifiedRings = certifiedRings;
                render(view, storage, profile, rawRadius, desiredWidth, desiredHeight,
                        allocate ? storageWidth : 0, storageHeight, desiredSamples, workbenchAllocated, workbench);
            }
            presented = storage;
            rendered = view;
            renderedOverrides = overrides;
            renderedAspect = aspect;
            renderedCoronaRevision = coronaRevision;
        }
        drawRetained(graphics, x, y, w, h, 1);
        if (STELLAR_DEBUG && storage.radius != null) {
            drawDiagnostics(graphics, x, y, w, h, view, storage.radius);
            if (budget == 0) {
                drawDiagnosticLabel(graphics, Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h),
                        view, storage.radius, false);
            }
        }
        if (fault != null) {
            var screen = PROJECT_FAULT.set(PROJECTION).mul(CAMERA)
                    .transformProject(new Vector3f((float) fault.x, (float) fault.y, (float) fault.z));
            int px = Math.round(x + (screen.x + 1) * .5f * w);
            int py = Math.round(y + (1 - screen.y) * .5f * h);
            if (px > x + 4 && px < x + w - 4 && py > y + 4 && py < y + h - 4) {
                graphics.renderOutline(px - 3, py - 3, 7, 7, 0xffffad92);
                graphics.fill(px, py, px + 1, py + 1, 0xffffad92);
            }
        }
    }

    private static boolean reserveWorkbench(Storage storage, int width, int height, int samples) {
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int texture = glGetInteger(GL_TEXTURE_BINDING_2D), unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        glGetIntegerv(GL_VIEWPORT, WORKBENCH_VIEWPORT);
        try {
            if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            storage.reserve(width, height, samples);
            return true;
        } catch (RuntimeException failure) {
            storage.close();
            GTDishanhaiMod.LOGGER.warn("Could not allocate stellar preview at {}x{}", width, height, failure);
            return false;
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            GlStateManager._bindTexture(texture);
            if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
            RenderSystem.viewport(WORKBENCH_VIEWPORT[0], WORKBENCH_VIEWPORT[1], WORKBENCH_VIEWPORT[2], WORKBENCH_VIEWPORT[3]);
        }
    }

    static int budgetedSamples(StarLifterMotion quality, int pixelBudget, long pixels, int sampleLimit) {
        int requested = switch (quality) {
            case FULL -> 4;
            case STANDARD -> 2;
            default -> 0;
        };
        // Preserve the previous MSAA attachment budget at native resolution.
        long sampleBudget = (long) pixelBudget * requested;
        if (requested == 4 && sampleLimit >= 4 && pixels * 4 <= sampleBudget) return 4;
        return requested >= 2 && sampleLimit >= 2 && pixels * 2 <= sampleBudget ? 2 : 0;
    }

    static void project(View view, float aspect, Matrix4f camera, Matrix4f projection) {
        float fit = view.separated() ? (2 * Envelope.RADIUS + .18f) * Math.max(1, 1 / aspect) : view.fitSpan;
        if (FIXED_CAMERA) {
            float span = view.separated() ? fit : fitSpan(aspect, 0);
            projection.setOrtho(-span * aspect, span * aspect, -span, span, 2, 6);
            camera.translation(0, 0, -4).rotate(ROTATION.rotationX(.44f).rotateY(-.42f));
            CoronaInspector.camera(camera, projection);
            return;
        }
        float span = fit / view.zoom;
        float distance = 4;
        projection.setOrtho(-span * aspect, span * aspect, -span, span, 2, 6);
        if (view.perspective()) {
            double tangent = Math.tan(view.fieldOfView * .5);
            double halfAngle = Math.atan(tangent * Math.min(1, aspect));
            float radius = Envelope.RADIUS;
            float perspectiveDistance = Math.max(StellarRadiusController.geometry().maxSafeRadius() + .035f,
                    (float) (radius / (Math.sin(halfAngle) * .83 * view.zoom)));
            distance = Mth.lerp(view.projectionMix, distance, perspectiveDistance);
            PERSPECTIVE.setPerspective(view.fieldOfView, aspect, Math.max(.045f, distance - radius * 1.4f),
                    distance + radius * 2.4f);
            // The focal plane is at Z = -distance in view space.
            projection.m32(distance * projection.m22());
            // Keep clip-space W = 1 at the focal plane for both projections before mixing.
            PERSPECTIVE.m00(PERSPECTIVE.m00() / distance).m11(PERSPECTIVE.m11() / distance)
                    .m22(PERSPECTIVE.m22() / distance).m23(PERSPECTIVE.m23() / distance)
                    .m32(PERSPECTIVE.m32() / distance);
            projection.lerp(PERSPECTIVE, view.projectionMix);
            span = Mth.lerp(view.projectionMix, span, (float) (distance * tangent));
        }
        camera.translation(view.panX * span * aspect * 2, -view.panY * span * 2, -distance)
                .rotate(ROTATION.rotationX(view.pitch).rotateY(view.yaw));
        CoronaInspector.camera(camera, projection);
    }

    private static int pixels(float logical, double density) {
        return Math.clamp((int) Math.round(logical * density), 1, textureLimit);
    }

    private static void drawDiagnostics(GuiGraphics graphics, float x, float y, float w, float h, View view,
                                        StellarRadiusController.Snapshot radius) {
        int left = Math.round(x), right = Math.round(x + w), top = Math.round(y), bottom = Math.round(y + h);
        if (right - left < 32 || bottom - top < 20) return;
        graphics.enableScissor(left, top, right, bottom);
        try {
            graphics.flush();
            var previous = RenderSystem.getShader();
            boolean depth = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND);
            int srcRgb = glGetInteger(GL_BLEND_SRC_RGB), dstRgb = glGetInteger(GL_BLEND_DST_RGB);
            int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
            try {
                RenderSystem.disableDepthTest();
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                var buffer = Tesselator.getInstance().getBuilder();
                buffer.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
                var screen = new Matrix4f(PROJECTION).mul(CAMERA);
                var gui = graphics.pose().last().pose();
                var cameraX = CAMERA.positiveX(new Vector3f());
                var cameraY = CAMERA.positiveY(new Vector3f());
                var centerX = x + .5f * w;
                var centerY = y + .5f * h;
                outline(buffer, gui, screen, centerX, centerY, w, h, cameraX, cameraY,
                        radius.photosphereRadius(), 0xddffe5a0);
                outline(buffer, gui, screen, centerX, centerY, w, h, cameraX, cameraY,
                        radius.maxSafeRadius(), 0xdb62ffd3);
                outline(buffer, gui, screen, centerX, centerY, w, h, cameraX, cameraY,
                        radius.coronaRadius(), 0xd48a99ff);
                outline(buffer, gui, screen, centerX, centerY, w, h, cameraX, cameraY,
                        radius.radiationRadius(), 0xa066afff);
                var heading = new Quaternionf().rotationY((float) Math.toRadians(view.heading));
                var sweeps = StellarRadiusController.geometry().rings();
                for (int i = 0; i < StarLifterGeometry.RINGS.size(); i++) {
                    var ring = StarLifterGeometry.RINGS.get(i);
                    var swept = sweeps.get(i);
                    int samples = ring.spatialPeriod() == 0 ? 1 : 6;
                    for (int sample = 0; sample < samples; sample++) {
                        var rotation = new Quaternionf(heading).mul(ring.orientation((double) ring.spatialPeriod() * sample / samples));
                        var axisA = rotation.transform(new Vector3f(1, 0, 0));
                        var axisB = rotation.transform(new Vector3f(0, 0, 1));
                        outline(buffer, gui, screen, centerX, centerY, w, h, axisA, axisB, swept.inner(), SWEEP_COLORS[i]);
                        outline(buffer, gui, screen, centerX, centerY, w, h, axisA, axisB, swept.outer(), SWEEP_COLORS[i]);
                    }
                }
                BufferUploader.drawWithShader(buffer.end());
            } finally {
                if (depth) RenderSystem.enableDepthTest();
                if (!blend) RenderSystem.disableBlend();
                RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
                RenderSystem.setShader(() -> previous);
            }
        } finally {
            graphics.disableScissor();
        }
    }

    private static void drawDiagnosticLabel(GuiGraphics graphics, int left, int top, int right, int bottom,
                                            View view, StellarRadiusController.Snapshot radius, boolean bottomAligned) {
        if (right - left < 32 || bottom - top < 20) return;
        float units = view.installation == null ? StarLifterGeometry.DEFAULT_RADIUS : view.installation.radius();
        var font = Minecraft.getInstance().font;
        var text = Component.translatable("gt_shanhai.star_lifter.spectrum.diagnostics",
                distance(radius.photosphereRadius(), units), distance(radius.targetRadius(), units),
                distance(radius.maxSafeRadius(), units), Math.round(radius.occupancy() * 100),
                distance(radius.coronaRadius(), units), distance(radius.radiationRadius(), units),
                Math.round(radius.transitionProgress() * 100));
        var lines = font.split(text, right - left - 12);
        int height = 4 + font.lineHeight * lines.size();
        if (height + 4 > bottom - top) return;
        int labelTop = bottomAligned ? bottom - height - 2 : top + 2;
        graphics.fill(left + 2, labelTop, right - 2, labelTop + height, 0xcf080e1d);
        int baseline = labelTop + 2;
        for (var line : lines) {
            graphics.drawString(font, line, left + 6, baseline, 0xffe4f2ff, false);
            baseline += font.lineHeight;
        }
    }

    private static String distance(double value, float units) {
        return String.format(Locale.ROOT, "%.2f", value * units);
    }

    private static void outline(BufferBuilder buffer, Matrix4f gui, Matrix4f projection,
                                float x, float y, float w, float h, Vector3f a, Vector3f b, double radius, int color) {
        var previous = projection.transformProject(new Vector3f(a).mul((float) radius));
        var point = new Vector3f();
        for (int i = 1; i <= 48; i++) {
            double angle = i * Math.TAU / 48.0;
            point.set(a).mul((float) (radius * Math.cos(angle))).fma((float) (radius * Math.sin(angle)), b);
            projection.transformProject(point);
            buffer.vertex(gui, x + .5f * w * previous.x, y - .5f * h * previous.y, 0).color(color).endVertex();
            buffer.vertex(gui, x + .5f * w * point.x, y - .5f * h * point.y, 0).color(color).endVertex();
            previous.set(point);
        }
    }

    public static int pick(float x, float y) {
        return rendered == null ? -1 : pick(rendered, x, y, presented.radius.photosphereRadius());
    }

    public record GuidePart(int ring, StarLifterGeometry.Surface surface) {}

    public static GuidePart pickGuidePart(float x, float y) {
        var hit = rendered == null ? null : hit(rendered, x, y, presented.radius.photosphereRadius());
        return hit == null ? null : new GuidePart(hit.ring(), hit.surface());
    }

    /** The nearest visible workbench target from the matrices of the image actually displayed. */
    public static GuidePart pickWorkbenchTarget(float x, float y) {
        if (presented != FULLSCREEN || rendered == null || !inside(x, y)) return null;
        try (var profile = profile("WorkbenchTarget")) {
            var origin = rayPoint(x, y, -1);
            var hit = StarLifterRingPicking.target(origin, rayPoint(x, y, 1).sub(origin).normalize(), rendered,
                    presented.radius.photosphereRadius());
            return hit == null ? null : new GuidePart(hit.ring(), hit.surface());
        }
    }

    /** The view that was actually presented, never the ordinary terminal's previous camera. */
    public static View workbenchView() { return presented == FULLSCREEN ? rendered : null; }

    /** A bounded world-anchored label: prefer the previous visible mesh point; try two spread alternatives.
     * The caller owns cursors per terminal. An occluded point is discarded, never drawn through geometry. */
    public static Vector3f workbenchRingAnchor(int ring, int[] cursors) {
        if (workbenchView() == null || rendered.starOnly() || ring < 0 || ring >= cursors.length ||
                rendered.isolate() && ring != rendered.ring()) return null;
        var part = new GuidePart(ring, StarLifterGeometry.Surface.BEAM);
        var anchors = StarLifterRingPicking.anchors(ring, part.surface());
        if (anchors.isEmpty()) return null;
        var orientation = StarLifterGeometry.RINGS.get(ring).orientation(rendered.ringTicks());
        var heading = new Quaternionf().rotateY((float) Math.toRadians(rendered.heading()));
        var center = rendered.ringCenter(ring, new Vector3f());
        for (int attempt = 0; attempt < 3; attempt++) {
            int index = Math.floorMod(cursors[ring], anchors.size());
            var world = heading.transform(orientation.transform(new Vector3f(anchors.get(index))).add(center));
            var projected = PROJECTION.transformProject(CAMERA.transformPosition(new Vector3f(world)));
            float x = (projected.x + 1) * .5f, y = (1 - projected.y) * .5f;
            if (inside(x, y) && Math.abs(projected.z) < 1) {
                var origin = rayPoint(x,y,-1);
                var hit = hit(rendered, x, y, presented.radius.photosphereRadius());
                if (hit != null && hit.ring() == ring && hit.surface() == part.surface()
                        && Math.abs(hit.distance() - origin.distance(world)) < .012f) return projected.set(x,y,projected.z);
            }
            cursors[ring] = (index + Math.max(1, anchors.size() / 7) + 1) % anchors.size();
        }
        return null;
    }

    public static Vector3f workbenchStellarCenter() {
        if (presented != FULLSCREEN || rendered == null) return null;
        var point = PROJECTION.transformProject(CAMERA.transformPosition(new Vector3f()));
        return point.set((point.x + 1) * .5f, (1 - point.y) * .5f, point.z);
    }

    /** Upper-right rectangle corner of the projected photosphere in normalized GUI coordinates.
     * Independent horizontal and vertical extents, not a fictitious point on its surface. */
    public static Vector3f workbenchStellarUpperRight() {
        if (workbenchView() == null || FULLSCREEN.radius == null) return null;
        var p = CAMERA.transformPosition(new Vector3f());
        float r = FULLSCREEN.radius.photosphereRadius();
        // Include perspective expansion of a spherical silhouette at close range.
        float d = -p.z;
        if (rendered.perspective() && d > r) r *= 1f / (float) Math.sqrt(1f - (r * r) / (d * d));
        PROJECTION.transformProject(p.add(r, r, 0));
        return p.set((p.x + 1) * .5f, (1 - p.y) * .5f, p.z);
    }

    /** Project baked mesh positions and retain a position only when its surface is the nearest ray hit. */
    public static Vector3f guideAnchor(GuidePart part) {
        if (rendered == null || rendered.starOnly() || part.ring() < 0 || part.ring() >= StarLifterGeometry.RINGS.size()
                || rendered.isolate() && part.ring() != rendered.ring()) return null;
        var ring = StarLifterGeometry.RINGS.get(part.ring()).orientation(rendered.ringTicks());
        var heading = new Quaternionf().rotateY((float) Math.toRadians(rendered.heading()));
        for (var point : StarLifterRingPicking.anchors(part.ring(), part.surface())) {
            var world = heading.transform(ring.transform(new Vector3f(point)).add(rendered.ringCenter(part.ring(), new Vector3f())));
            var projected = PROJECTION.transformProject(CAMERA.transformPosition(new Vector3f(world)));
            float x = (projected.x + 1) * .5f, y = (1 - projected.y) * .5f;
            if (x < .04f || x > .96f || y < .05f || y > .95f || Math.abs(projected.z) > 1) continue;
            var origin = INVERSE.transformProject(new Vector3f(2 * x - 1, 1 - 2 * y, -1));
            var hit = hit(rendered, x, y, presented.radius.photosphereRadius());
            if (hit != null && hit.ring() == part.ring() && hit.surface() == part.surface()
                    && Math.abs(hit.distance() - origin.distance(world)) < .012f) return new Vector3f(x, y, rendered.zoom());
        }
        return null;
    }

    private static int pick(View view, float x, float y, float photosphereRadius) {
        var hit = hit(view, x, y, photosphereRadius);
        return hit == null ? -1 : hit.ring();
    }

    private static StarLifterRingPicking.Hit hit(View view, float x, float y, float photosphereRadius) {
        if (view.starOnly() || !inside(x, y)) return null;
        var origin = rayPoint(x, y, -1);
        return StarLifterRingPicking.hit(origin, rayPoint(x, y, 1).sub(origin).normalize(), view, photosphereRadius);
    }

    private static boolean inside(float x, float y) {
        return x >= 0 && x < 1 && y >= 0 && y < 1;
    }

    private static Vector3f rayPoint(float x, float y, float depth) {
        return INVERSE.transformProject(new Vector3f(2 * x - 1, 1 - 2 * y, depth));
    }

    private static void render(View view, Storage storage, StarLifterProfile profile,
                               StellarRadiusController.Snapshot radius,
                               int width, int height, int allocateWidth, int allocateHeight, int desiredSamples, boolean workbenchAllocated, boolean workbench) {
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        int[] colorWrite = new int[4];
        glGetIntegerv(GL_COLOR_WRITEMASK, colorWrite);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST), depth = glIsEnabled(GL_DEPTH_TEST);
        int[] clip = scissor ? new int[4] : null;
        if (clip != null) glGetIntegerv(GL_SCISSOR_BOX, clip);
        boolean blend = glIsEnabled(GL_BLEND), cull = glIsEnabled(GL_CULL_FACE);
        boolean multisample = glIsEnabled(GL_MULTISAMPLE);
        boolean depthWrite = glGetBoolean(GL_DEPTH_WRITEMASK);
        int depthFunc = glGetInteger(GL_DEPTH_FUNC);
        int srcRgb = glGetInteger(GL_BLEND_SRC_RGB), dstRgb = glGetInteger(GL_BLEND_DST_RGB);
        int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        var shader = RenderSystem.getShader();
        int[] textures = {RenderSystem.getShaderTexture(0), RenderSystem.getShaderTexture(1), RenderSystem.getShaderTexture(2)};
        var shaderColor = RenderSystem.getShaderColor().clone();
        float fogStart = RenderSystem.getShaderFogStart();
        var previousProjection = RenderSystem.getProjectionMatrix();
        var previousSorting = RenderSystem.getVertexSorting();
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        try {
            if (scissor) RenderSystem.disableScissor();
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            if (allocateWidth != 0) {
                storage.reserve(allocateWidth, allocateHeight, desiredSamples);
                StarLifterProfile.framebuffer(profile);
            }
            var target = storage.target;
            var samples = storage.samples;
            boolean resizeActive = storage.lastWidth != width || storage.lastHeight != height;
            storage.lastWidth = width;
            storage.lastHeight = height;
            activeWidth = width;
            activeHeight = height;
            if (!view.starOnly() && !view.isolate) fixedMesh();
            if (samples.multisampled()) {
                samples.bind();
                if (!multisample) glEnable(GL_MULTISAMPLE);
            } else {
                target.bindWrite(false);
            }
            RenderSystem.viewport(0, 0, width, height);
            if (resizeActive) {
                // Pixels outside the retained viewport are part of the bloom texture and must stay clear.
                glClearBufferfv(GL_COLOR, 0, CLEAR_COLOR);
                glClearBufferfv(GL_DEPTH, 0, CLEAR_DEPTH);
            }
            if (width < target.width || height < target.height) RenderSystem.enableScissor(0, 0, width, height);
            if (!resizeActive) {
                glClearBufferfv(GL_COLOR, 0, CLEAR_COLOR);
                glClearBufferfv(GL_DEPTH, 0, CLEAR_DEPTH);
            }
            // The shared effect batches read RenderSystem's matrices as well as their local pose.
            modelView.last().pose().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(PROJECTION, VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.setShaderFogStart(Float.MAX_VALUE);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            var quality = switch (view.quality) {
                case FULL -> StarLifterStreams.Quality.NEAR;
                case STANDARD -> StarLifterStreams.Quality.MEDIUM;
                case MINIMAL, REDUCED -> StarLifterStreams.Quality.FAR;
            };
            var activity = StarLifterEffects.Activity.at(view.visual, view.gameTick, view.ringTicks, view.installation)
                    .withRadius(radius);
            storage.radius = activity.radius();
            try (var linear = storage.hdr == null ? null : StellarHdr.beginLinear()) {
                StarLifterRenderer.drawTerminal(CAMERA, PROJECTION, view, hovered, quality, fixed, profile,
                        activity, observation, samples, workbench && storage.certifiedRings);
            }
            RenderSystem.disableScissor();
            RenderSystem.colorMask(true, true, true, true);
            if (samples.multisampled()) {
                samples.resolve(target.frameBufferId, resizeActive ? target.width : width, resizeActive ? target.height : height);
            }
            if (storage.hdr != null) {
                // Use game time so pause keeps both shape and exposure fixed.
                double delta = (view.gameTick - storage.lastMeterTick) / 20.0;
                storage.lastMeterTick = view.gameTick;
                RenderSystem.disableDepthTest();
                RenderSystem.disableCull();
                RenderSystem.disableBlend();
                float exposure = CoronaInspector.exposure > 0 ? CoronaInspector.exposure : 1;
                storage.hdr.prepare(target, exposure, delta, storage != ARCHIVE && !FIXED_EXPOSURE && CoronaInspector.exposure == 0,
                        CoronaInspector.bloom && storage.bloom && view.quality != StarLifterMotion.MINIMAL);
            }
            if (allocateWidth != 0 || workbenchAllocated) StarLifterProfile.previewStorage(width, height, target.width, target.height,
                    samples.samples(), samples.mipLevels(), width * (long) height,
                    target.width * (long) target.height * ((storage.hdr != null ? 8 : 4) + (samples.multisampled() ? 0 : 4))
                            + samples.attachmentBytes(target.width, target.height)
                            + (storage.hdr == null ? 0 : storage.hdr.storageBytes()));
        } finally {
            modelView.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(previousProjection, previousSorting);
            RenderSystem.setShaderFogStart(fogStart);
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (clip != null) RenderSystem.enableScissor(clip[0], clip[1], clip[2], clip[3]);
            else RenderSystem.disableScissor();
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            if (!multisample && glIsEnabled(GL_MULTISAMPLE)) glDisable(GL_MULTISAMPLE);
            RenderSystem.colorMask(colorWrite[0] != 0, colorWrite[1] != 0, colorWrite[2] != 0, colorWrite[3] != 0);
            RenderSystem.depthMask(depthWrite);
            RenderSystem.depthFunc(depthFunc);
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            RenderSystem.setShader(() -> shader);
            for (int i = 0; i < textures.length; i++) RenderSystem.setShaderTexture(i, textures[i]);
            RenderSystem.setShaderColor(shaderColor[0], shaderColor[1], shaderColor[2], shaderColor[3]);
        }
    }

    private static final org.joml.Quaternionf ROTATION = new org.joml.Quaternionf();

    public static void drawRetained(GuiGraphics graphics, float x, float y, float w, float h, float opacity) {
        if (presented == null || opacity <= 0) return;
        opacity *= rendered.bootExposure;
        var target = presented.target;
        graphics.flush();
        boolean blend = glIsEnabled(GL_BLEND);
        boolean depth = glIsEnabled(GL_DEPTH_TEST);
        boolean depthWrite = glGetBoolean(GL_DEPTH_WRITEMASK);
        int srcRgb = glGetInteger(GL_BLEND_SRC_RGB), dstRgb = glGetInteger(GL_BLEND_DST_RGB);
        int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        var shader = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        try (var profile = StarLifterProfile.begin("StarLifterUI.Composite", true);
             var samplers = StellarHdr.SamplerScope.clear()) {
            RenderSystem.setShader(() -> composite == null ? GameRenderer.getPositionTexColorShader() : composite);
            RenderSystem.setShaderTexture(0, target.getColorTextureId());
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            var matrix = graphics.pose().last().pose();
            var buffer = Tesselator.getInstance().getBuilder();
            float u = (float) activeWidth / target.width, v = (float) activeHeight / target.height;
            if (composite != null) {
                composite.safeGetUniform("ActiveUV").set(u, v);
                if (presented.hdr != null) {
                    presented.hdr.configure(composite, target);
                } else {
                    composite.setSampler("Bloom", target.getColorTextureId());
                    composite.safeGetUniform("HdrOptions").set(0, 0, 0);
                }
            }
            int exposure = Math.round(opacity * 255);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buffer.vertex(matrix, x, y + h, 0).uv(0, 0).color(exposure, exposure, exposure, exposure).endVertex();
            buffer.vertex(matrix, x + w, y + h, 0).uv(u, 0).color(exposure, exposure, exposure, exposure).endVertex();
            buffer.vertex(matrix, x + w, y, 0).uv(u, v).color(exposure, exposure, exposure, exposure).endVertex();
            buffer.vertex(matrix, x, y, 0).uv(0, v).color(exposure, exposure, exposure, exposure).endVertex();
            BufferUploader.drawWithShader(buffer.end());
            StarLifterProfile.draw(profile, 1, 4, 0);
        } finally {
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.depthMask(depthWrite);
            if (depth) RenderSystem.enableDepthTest();
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (!blend) RenderSystem.disableBlend();
        }
    }

    static VertexBuffer fixedMesh() {
        if (fixed == null) fixed = StarLifterRenderer.uploadMesh(DefaultVertexFormat.NEW_ENTITY, StarLifterTerminalPreview::writeFixed);
        return fixed;
    }

    private static void writeFixed(BufferBuilder builder) {
        var faces = Direction.values();
        for (var cell : StarLifterMaterialLayout.fixtures()) {
            var pos = cell.pos();
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            char symbol = cell.symbol();
            double width = symbol == 'M' ? 2 * StarLifterInnerLatchBlock.HALF_WIDTH : 1;
            for (var face : faces) {
                char neighbor = StarLifterStructure.previewSymbol(x + face.getStepX(), y + face.getStepY(),
                        z + face.getStepZ());
                if (StarLifterStructure.isFixedPreviewBlock(neighbor)
                        && (face.getAxis().isVertical() || symbol != 'M' && neighbor != 'M')) continue;
                var normal = new Vec3(face.getStepX(), face.getStepY(), face.getStepZ());
                var right = face.getAxis().isVertical() ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0).cross(normal);
                var up = normal.cross(right);
                int links = connection(pos, right, face, symbol) | connection(pos, right.scale(-1), face, symbol) << 1
                        | connection(pos, up, face, symbol) << 2 | connection(pos, up.scale(-1), face, symbol) << 3;
                var center = new Vec3(x, y, z).add(normal.multiply(width, 1, width).scale(.5));
                int role = fixtureArt(symbol, face);
                int detail = Math.min(cell.distance(), 127) << 9 | links << 5 | role;
                String profile = face.getAxis().isVertical() ? (symbol == 'M' ? "latch_cap" : "cap")
                        : role == 13 ? "armor" : StarLifterMaterialRender.product(role);
                for (var quad : StarLifterRelief.quads(profile)) {
                    var axis = quad.normal();
                    var shade = normal.scale(axis.z).add(right.scale(axis.x)).subtract(up.scale(axis.y));
                    int relief = 16 | face.get3DDataValue() | (quad.wall() ? 8 : 0);
                    for (var vertex : quad.vertices()) {
                        float u = (float) vertex.x / 16, v = (float) vertex.y / 16;
                        var point = center.add(right.scale(u - .5)).add(up.scale(.5 - v));
                        fixedVertex(builder, point, quad.wall() ? .03125f : u, quad.wall() ? .03125f : v,
                                shade, cell.slot(), detail, (int) vertex.z, relief);
                    }
                }
            }
        }
    }

    private static int fixtureArt(char symbol, Direction face) {
        // The template is authored facing east.
        if (symbol == '~') return switch (face) {
            case EAST -> 12;
            case UP -> 14;
            case DOWN -> 15;
            default -> 13;
        };
        char product = Character.toUpperCase(symbol);
        if (face.getAxis().isHorizontal()) return product - 'B';
        return switch (product) {
            case 'B' -> 22;
            case 'F' -> 18;
            case 'J' -> 24;
            case 'K' -> face == Direction.UP ? 16 : 17;
            case 'M' -> 23;
            default -> product - 'B';
        };
    }

    private static int connection(net.minecraft.core.BlockPos pos, Vec3 side, Direction face, char symbol) {
        var other = pos.offset((int) side.x, (int) side.y, (int) side.z);
        char adjacent = StarLifterStructure.previewSymbol(other.getX(), other.getY(), other.getZ());
        boolean neighbor = StarLifterStructure.isFixedPreviewBlock(adjacent);
        if (side.y == 0 && (symbol == 'M' || adjacent == 'M')) return 0;
        var above = other.relative(face);
        boolean inset = StarLifterStructure.isFixedPreviewBlock(StarLifterStructure.previewSymbol(above.getX(), above.getY(), above.getZ()));
        // When there is no coplanar face, a bus can fold onto the adjacent exposed face.
        boolean routedEdge = symbol == '~' || symbol == 'J' || symbol == 'K' || symbol == 'L'
                || Character.toUpperCase(symbol) == 'F';
        return (neighbor ? !inset : inset || routedEdge) ? 1 : 0;
    }

    private static void fixedVertex(BufferBuilder builder, Vec3 pos, float u, float v, Vec3 normal, int slot, int detail,
                                    int depth, int relief) {
        var point = point(pos);
        builder.vertex(point.x(), point.y(), point.z()).color(210, 210, 210, 255).uv(u, v).overlayCoords(slot, detail)
                .uv2(depth, relief).normal((float) normal.x, (float) normal.y, (float) normal.z).endVertex();
    }

    private static Point point(Vec3 p) {
        double scale = 1.0 / StarLifterGeometry.DEFAULT_RADIUS;
        return new Point(p.x * scale, p.y * scale, p.z * scale);
    }

    static void release() {
        closeFrame();
        closeArchive();
        if (fixed != null) fixed.close();
        fixed = null;
    }

    public static void closeFrame() {
        if (INLINE.target == null && FULLSCREEN.target == null) return;
        LIVE_RADIUS.reset();
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            INLINE.close();
            FULLSCREEN.close();
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
        }
        presented = null;
        rendered = null;
    }

    public static void closeArchive() {
        ARCHIVE_RADIUS.reset();
        closeStorage(ARCHIVE);
    }

    public static void closeFullscreen() {
        closeStorage(FULLSCREEN);
    }

    private static void closeStorage(Storage storage) {
        if (storage.target == null && storage.workbenchRequest == null) return;
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            storage.close();
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
        }
        if (presented == storage) {
            presented = null;
            rendered = null;
        }
    }
}
