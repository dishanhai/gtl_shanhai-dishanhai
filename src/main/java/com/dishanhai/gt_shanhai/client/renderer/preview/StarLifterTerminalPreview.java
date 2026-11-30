package com.dishanhai.gt_shanhai.client.renderer.preview;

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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL13.GL_MULTISAMPLE;
import static org.lwjgl.opengl.GL33.glBindSampler;

/** Reuses the world meshes and effects in an isolated render target. */
public final class StarLifterTerminalPreview {
    private static final Storage INLINE = new Storage(), FULLSCREEN = new Storage(), ARCHIVE = new Storage();
    private static final float[] CLEAR_COLOR = {0, 0, 0, 0}, CLEAR_DEPTH = {1};
    private static ShaderInstance composite, observation;
    private static Storage presented;
    private static int activeWidth, activeHeight, textureLimit, sampleLimit;
    private static VertexBuffer fixed;
    private static View rendered;
    private static float renderedAspect;
    private static int hovered = -1;
    private static final Matrix4f CAMERA = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final Matrix4f PERSPECTIVE = new Matrix4f();
    private static final Matrix4f PROJECT_FAULT = new Matrix4f();
    private static final Matrix4f INVERSE = new Matrix4f();

    public record View(float yaw, float pitch, float zoom, float panX, float panY, float heading,
                       double ticks, int ring, boolean isolate, float stellar, float transport, StarLifterMotion quality,
                       StarLifterVisualState visual, double ringTicks, double gameTick,
                       float fitSpan, float light, float bootExposure, float bootScan, float fieldOfView,
                       float selection, float selectionSweep, float engineering, float projectionMix,
                       StarLifterInstallation installation, int materialTier, float explosion) {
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
        boolean perspective() { return projectionMix > 0 && fieldOfView > 0; }
        float ringOffset(int index) { return (index - (StarLifterGeometry.RINGS.size() - 1) / 2f) * explosion * .61f; }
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
        TextureTarget target;
        int requestedSamples;

        boolean fits(int width, int height, int count) {
            return target != null && target.width >= width && target.height >= height && requestedSamples == count;
        }

        void reserve(int width, int height, int count) {
            if (target != null) {
                width = Math.max(width, target.width);
                height = Math.max(height, target.height);
                target.destroyBuffers();
            }
            samples.resize(width, height, count);
            target = new TextureTarget(width, height, !samples.multisampled(), Minecraft.ON_OSX);
            target.setFilterMode(GL_LINEAR);
            requestedSamples = count;
        }

        void close() {
            if (target == null) return;
            target.destroyBuffers();
            samples.close();
            target = null;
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

    private static void draw(GuiGraphics graphics, float x, float y, float w, float h, View view, Vec3 fault,
                             float mx, float my, Storage storage, float reserveWidth, float reserveHeight,
                             float qualityWidth, float qualityHeight) {
        graphics.flush();
        var window = Minecraft.getInstance().getWindow();
        double densityX = (double) window.getWidth() / window.getGuiScaledWidth();
        double densityY = (double) window.getHeight() / window.getGuiScaledHeight();
        if (textureLimit == 0) {
            textureLimit = glGetInteger(GL_MAX_TEXTURE_SIZE);
            sampleLimit = glGetInteger(GL_MAX_SAMPLES);
        }
        double budgetPixels = qualityWidth * densityX * qualityHeight * densityY;
        float scale = switch (view.quality) {
            case MINIMAL -> storage == ARCHIVE ? 1 : .8f;
            case FULL -> (float) Math.clamp(Math.sqrt(8_294_400d / budgetPixels), 1, 2);
            default -> 1;
        };
        int desiredWidth = pixels(w, densityX * scale), desiredHeight = pixels(h, densityY * scale);
        int storageWidth = pixels(Math.max(w, reserveWidth), densityX * scale);
        int storageHeight = pixels(Math.max(h, reserveHeight), densityY * scale);
        int desiredSamples = scale != 1 || storage == ARCHIVE && view.quality == StarLifterMotion.MINIMAL ? 0
                : Math.min(budgetPixels > 2_400_000 ? 0 : budgetPixels > 1_000_000 ? 2 : 4, sampleLimit);
        boolean allocate = !storage.fits(storageWidth, storageHeight, desiredSamples);
        float aspect = w / h;
        boolean viewChanged = !view.equals(rendered) || aspect != renderedAspect;
        if (viewChanged) {
            project(view, aspect, CAMERA, PROJECTION);
            INVERSE.set(PROJECTION).mul(CAMERA).invert();
        }
        int hit;
        try (var profile = profile("HitTest")) {
            hit = pick(view, mx, my);
        }
        if (viewChanged || hit != hovered || allocate || presented != storage
                || activeWidth != desiredWidth || activeHeight != desiredHeight) {
            hovered = hit;
            try (var profile = StarLifterProfile.begin("UIPreview", true)) {
                render(view, storage, profile, desiredWidth, desiredHeight,
                        allocate ? storageWidth : 0, storageHeight, desiredSamples);
            }
            presented = storage;
            rendered = view;
            renderedAspect = aspect;
        }
        try (var profile = StarLifterProfile.begin("StarLifterUI.Composite", true)) {
            drawRetained(graphics, x, y, w, h, 1);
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

    static void project(View view, float aspect, Matrix4f camera, Matrix4f projection) {
        float span = view.fitSpan / view.zoom;
        float distance = 4;
        projection.setOrtho(-span * aspect, span * aspect, -span, span, 2, 6);
        if (view.perspective()) {
            double tangent = Math.tan(view.fieldOfView * .5);
            double halfAngle = Math.atan(tangent * Math.min(1, aspect));
            float radius = Envelope.RADIUS;
            float perspectiveDistance = Math.max((float) StarLifterGeometry.STAR_RADIUS + .035f,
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
    }

    private static int pixels(float logical, double density) {
        return Math.clamp((int) Math.round(logical * density), 1, textureLimit);
    }

    public static int pick(float x, float y) {
        return rendered == null ? -1 : pick(rendered, x, y);
    }

    public record GuidePart(int ring, StarLifterGeometry.Surface surface) {}

    public static GuidePart pickGuidePart(float x, float y) {
        var hit = rendered == null ? null : hit(rendered, x, y);
        return hit == null ? null : new GuidePart(hit.ring(), hit.surface());
    }

    /** Project baked mesh positions and retain a position only when its surface is the nearest ray hit. */
    public static Vector3f guideAnchor(GuidePart part) {
        if (rendered == null || rendered.starOnly() || part.ring() < 0 || part.ring() >= StarLifterGeometry.RINGS.size()
                || rendered.isolate() && part.ring() != rendered.ring()) return null;
        var ring = StarLifterGeometry.RINGS.get(part.ring()).orientation(rendered.ringTicks());
        var heading = new Quaternionf().rotateY((float) Math.toRadians(rendered.heading()));
        for (var point : StarLifterRingPicking.anchors(part.ring(), part.surface())) {
            var world = heading.transform(ring.transform(new Vector3f(point)).add(0, rendered.ringOffset(part.ring()), 0));
            var projected = PROJECTION.transformProject(CAMERA.transformPosition(new Vector3f(world)));
            float x = (projected.x + 1) * .5f, y = (1 - projected.y) * .5f;
            if (x < .04f || x > .96f || y < .05f || y > .95f || Math.abs(projected.z) > 1) continue;
            var origin = INVERSE.transformProject(new Vector3f(2 * x - 1, 1 - 2 * y, -1));
            var hit = hit(rendered, x, y);
            if (hit != null && hit.ring() == part.ring() && hit.surface() == part.surface()
                    && Math.abs(hit.distance() - origin.distance(world)) < .012f) return new Vector3f(x, y, rendered.zoom());
        }
        return null;
    }

    private static int pick(View view, float x, float y) {
        var hit = hit(view, x, y);
        return hit == null ? -1 : hit.ring();
    }

    private static StarLifterRingPicking.Hit hit(View view, float x, float y) {
        if (view.starOnly() || x < 0 || x >= 1 || y < 0 || y >= 1) return null;
        var origin = INVERSE.transformProject(new Vector3f(2 * x - 1, 1 - 2 * y, -1));
        var end = INVERSE.transformProject(new Vector3f(2 * x - 1, 1 - 2 * y, 1));
        return StarLifterRingPicking.hit(origin, end.sub(origin).normalize(), view);
    }

    private static void render(View view, Storage storage, StarLifterProfile profile,
                               int width, int height, int allocateWidth, int allocateHeight, int desiredSamples) {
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
            if (width < target.width || height < target.height) RenderSystem.enableScissor(0, 0, width, height);
            glClearBufferfv(GL_COLOR, 0, CLEAR_COLOR);
            glClearBufferfv(GL_DEPTH, 0, CLEAR_DEPTH);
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
            StarLifterRenderer.drawTerminal(CAMERA, PROJECTION, view, hovered, quality, fixed, profile,
                    StarLifterEffects.Activity.at(view.visual, view.gameTick, view.ringTicks, view.installation), observation, samples);
            if (samples.multisampled()) {
                RenderSystem.colorMask(true, true, true, true);
                samples.resolve(target.frameBufferId, width, height);
            }
            if (allocateWidth != 0) StarLifterProfile.previewStorage(width, height, target.width, target.height,
                    samples.samples(), samples.mipLevels(), width * (long) height,
                    target.width * (long) target.height * (samples.multisampled() ? 4 : 8)
                            + samples.attachmentBytes(target.width, target.height));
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
        boolean managedSampler = StarLifterPreviewSamples.hasSamplerObjects();
        int sampler = managedSampler ? glGetIntegeri(org.lwjgl.opengl.GL33.GL_SAMPLER_BINDING, 0) : 0;
        try {
            RenderSystem.setShader(() -> composite == null ? GameRenderer.getPositionTexColorShader() : composite);
            RenderSystem.setShaderTexture(0, target.getColorTextureId());
            if (sampler != 0) glBindSampler(0, 0);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL_ONE, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            var matrix = graphics.pose().last().pose();
            var buffer = Tesselator.getInstance().getBuilder();
            float u = (float) activeWidth / target.width, v = (float) activeHeight / target.height;
            if (composite != null) composite.safeGetUniform("ActiveUV").set(u, v);
            int exposure = Math.round(opacity * 255);
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buffer.vertex(matrix, x, y + h, 0).uv(0, 0).color(exposure, exposure, exposure, exposure).endVertex();
            buffer.vertex(matrix, x + w, y + h, 0).uv(u, 0).color(exposure, exposure, exposure, exposure).endVertex();
            buffer.vertex(matrix, x + w, y, 0).uv(u, v).color(exposure, exposure, exposure, exposure).endVertex();
            buffer.vertex(matrix, x, y, 0).uv(0, v).color(exposure, exposure, exposure, exposure).endVertex();
            BufferUploader.drawWithShader(buffer.end());
        } finally {
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, texture);
            if (sampler != 0) glBindSampler(0, sampler);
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
        if (ARCHIVE.target == null) return;
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        try {
            ARCHIVE.close();
        } finally {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
        }
        if (presented == ARCHIVE) {
            presented = null;
            rendered = null;
        }
    }
}
