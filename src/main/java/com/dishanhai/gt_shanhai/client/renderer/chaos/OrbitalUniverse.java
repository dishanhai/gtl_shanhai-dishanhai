// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleLensRenderer;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterRefraction;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30.GL_R8;
import static org.lwjgl.opengl.GL30.GL_RGBA32F;
import static org.lwjgl.opengl.GL31.glDrawArraysInstanced;
import static org.lwjgl.opengl.GL32.GL_PROGRAM_POINT_SIZE;

/** Renders a cached local universe during the opaque world pass, before hands and overlays. */
final class OrbitalUniverse implements AutoCloseable {
    private static final float RADIUS = OrbitalCosmicScene.RADIUS;
    private static final float CLOCK_PERIOD = 18_000f;
    private static final int[] VOLUME_STEPS = {64, 48, 34, 24, 18};
    static final int VOLUME = 1, WEB = 2, GALAXIES = 4, STARS = 8, BOUNDARY = 16, DENSITY = 32, SAMPLES = 64,
            TRANSMISSION = 128, NEBULA = 256;
    private static final AABB FIELD_BOUNDS = new AABB(-RADIUS, -RADIUS, -RADIUS, RADIUS, RADIUS, RADIUS);
    static final int ALL_LAYERS = VOLUME | WEB | GALAXIES | STARS | BOUNDARY;
    private static final int ALL_EXTRACTORS = 0x3f;
    private static final long QUALITY_TRANSITION_NS = 220_000_000;
    private static final BufferBuilder UPLOAD = new BufferBuilder(256 * 1024);
    private static ShaderInstance starShader, volumeShader, boundaryShader, galaxyShader, resolveShader;
    private static final OrbitalVolumeTarget VOLUME_TARGET = new OrbitalVolumeTarget();
    private static Mesh quad;

    private CompletableFuture<OrbitalCosmicScene> pending;
    private final Matrix4f clip = new Matrix4f(), inverseClip = new Matrix4f();
    private final int[] textures = new int[4];
    private Points stars, background, web;
    private int densityTexture, occupiedTexture, orbitTexture, galaxyCount;
    private int qualityTarget = -1;
    private float qualityStart;
    private long qualityChanged;

    OrbitalUniverse(long seed) {
        pending = CompletableFuture.supplyAsync(() -> new OrbitalCosmicScene(seed), Util.backgroundExecutor())
                .exceptionally(failure -> {
                    GTDishanhaiMod.LOGGER.warn("Could not generate the Chaos Computation universe", failure);
                    return null;
                });
    }

    static void registerShaders(RegisterShadersEvent event) throws IOException {
        starShader = volumeShader = boundaryShader = galaxyShader = resolveShader = null;
        OrbitalHdr.shader(null);
        OrbitalCaptureVolume.shader(null);
        register(event, "chaos_boundary", DefaultVertexFormat.POSITION, shader -> boundaryShader = shader);
        register(event, "chaos_stars", DefaultVertexFormat.POSITION_COLOR_TEX, shader -> starShader = shader);
        register(event, "chaos_cosmic_volume", DefaultVertexFormat.POSITION, shader -> volumeShader = shader);
        register(event, "chaos_volume_resolve", DefaultVertexFormat.POSITION, shader -> resolveShader = shader);
        register(event, "chaos_capture", DefaultVertexFormat.POSITION, OrbitalCaptureVolume::shader);
        register(event, "chaos_galaxies", DefaultVertexFormat.POSITION, shader -> galaxyShader = shader);
        register(event, "chaos_composite", DefaultVertexFormat.POSITION, OrbitalHdr::shader);
    }

    private static void register(RegisterShadersEvent event, String name, VertexFormat format,
                                 Consumer<ShaderInstance> setter) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, name), format), setter);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Could not load Chaos Computation shader {}", name, failure);
        }
    }

    static void clearShared() {
        if (quad != null) quad.close();
        quad = null;
        OrbitalCaptureVolume.close();
        VOLUME_TARGET.close();
        OrbitalHdr.close();
    }

    static boolean trustedWorldDepth() {
        // The optional pack can be installed without ever opening the black-hole renderer.
        boolean shaderPackActive = BlackHoleIris.update(BlackHoleLensRenderer.upcomingFrameSerial());
        return !shaderPackActive && !BlackHoleIris.reflectionBroken();
    }

    /** Renders to an explicitly bound offscreen color/depth target. */
    void draw(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
              float boundaryStrength, float extraction) {
        draw(target, pose, detail, time, intensity, boundaryStrength, extraction, ALL_EXTRACTORS);
    }

    void draw(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
              float boundaryStrength, float extraction, int extractorMask) {
        draw(target, pose, detail, time, intensity, boundaryStrength, extraction, extractorMask, true);
    }

    private void draw(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
                      float boundaryStrength, float extraction, int extractorMask, boolean capture) {
        draw(target, pose, detail, time, intensity, boundaryStrength, extraction, extractorMask, capture, ALL_LAYERS);
    }

    void draw(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
              float boundaryStrength, float extraction, int extractorMask, boolean capture, int layers) {
        if (intensity <= 0 && boundaryStrength <= 0) return;
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm", true)) {
            drawScene(target, pose, Math.max(0, Math.min(detail, VOLUME_STEPS.length - 1)),
                    time % CLOCK_PERIOD, intensity, boundaryStrength, extraction, extractorMask, capture, layers);
        }
    }

    private void drawScene(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
                           float boundaryStrength, float extraction, int extractorMask, boolean capture, int layers) {
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        clip.set(projection).mul(pose);
        var region = ScreenRegion.project(clip, FIELD_BOUNDS, target);
        if (!region.visible()) return;
        boolean linear = OrbitalHdr.active();
        boolean visibleVolume = false;
        inverseClip.set(clip).invert();
        int activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
        for (int i = 0; i < textures.length; i++) {
            RenderSystem.activeTexture(GL_TEXTURE0 + i);
            textures[i] = glGetInteger(GL_TEXTURE_BINDING_2D);
        }
        RenderSystem.activeTexture(GL_TEXTURE0);
        try {
            if (intensity > .001f && ready()) {
                float quality = quality(detail);
                float pixels = target.viewHeight * Math.abs(projection.m11()) * .5f;
                float radiusPixels = RADIUS * pixels / Math.max(RADIUS, -pose.m32());
                float volumeWeight = Math.clamp((radiusPixels - 3) / 9, 0, 1);
                boolean volumes = (layers & (VOLUME | DENSITY | SAMPLES | TRANSMISSION | NEBULA)) != 0
                        && volumeShader != null && volumeWeight > 0;
                boolean depth = false;
                if (capture && volumeShader != null && (volumes || (layers & GALAXIES) != 0)) {
                    try (var profile = StarLifterProfile.begin("Chaos.Microcosm.DepthSnapshot", true)) {
                        depth = region.sampleDepth(target, volumeShader, linear, galaxyShader, resolveShader);
                    }
                }
                if (depth && volumes) {
                    float budget = Math.min(quality, 3.999f);
                    int lower = (int) budget;
                    int steps = Math.round(VOLUME_STEPS[lower] + (VOLUME_STEPS[lower + 1] - VOLUME_STEPS[lower])
                            * (budget - lower));
                    drawVolume(target, region, steps, time, intensity * volumeWeight, linear, layers, detail);
                    visibleVolume = true;
                }
                if ((layers & GALAXIES) != 0 && galaxyShader != null) {
                    drawGalaxies(target, pose, projection, quality, time, intensity, pixels, linear, depth);
                }
                float tier = 4 - quality;
                if (starShader != null && (layers & (STARS | WEB)) != 0) {
                    boolean pointSize = glIsEnabled(GL_PROGRAM_POINT_SIZE);
                    if (!pointSize) glEnable(GL_PROGRAM_POINT_SIZE);
                    try {
                        starShader.setSampler("GalaxyFrames", orbitTexture);
                        starShader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
                        starShader.safeGetUniform("Viewport").set((float) target.viewWidth, (float) target.viewHeight);
                        if ((layers & WEB) != 0) drawPoints("Chaos.Microcosm.CosmicWeb", web, pose, projection, tier,
                                time, intensity * (visibleVolume ? 1 - .64f * volumeWeight : 1f), pixels);
                        if ((layers & STARS) != 0 && focusedGalaxy < 0)
                            drawPoints("Chaos.Microcosm.DistantBackground", background, pose, projection,
                                    tier, time, intensity, pixels);
                        if ((layers & STARS) != 0) drawPoints("Chaos.Microcosm.SecondaryStars", stars, pose, projection,
                                tier, time, intensity, pixels);
                    } finally {
                        if (!pointSize) glDisable(GL_PROGRAM_POINT_SIZE);
                    }
                }
            }
            if ((layers & BOUNDARY) != 0 && boundaryShader != null && boundaryStrength > .001f) {
                try (var profile = StarLifterProfile.begin("Chaos.Microcosm.Boundary", true)) {
                    region.configure(target, boundaryShader, clip, inverseClip.set(clip).invert());
                    boundaryShader.safeGetUniform("Field").set(time, boundaryStrength, extraction, RADIUS);
                    boundaryShader.safeGetUniform("ExtractorMask").set(extractorMask);
                    boundaryShader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
                    drawFieldQuad(boundaryShader, false);
                    StarLifterProfile.draw(profile, 1, 4, 0);
                }
            }
        } finally {
            VertexBuffer.unbind();
            for (int i = 0; i < textures.length; i++) {
                RenderSystem.activeTexture(GL_TEXTURE0 + i);
                RenderSystem.bindTexture(textures[i]);
            }
            RenderSystem.activeTexture(activeTexture);
        }
    }

    private float quality(int detail) {
        long now = System.nanoTime();
        if (qualityTarget < 0) {
            qualityTarget = detail;
            qualityStart = detail;
            qualityChanged = now;
            return detail;
        }
        float t = Math.min(1, (now - qualityChanged) / (float) QUALITY_TRANSITION_NS);
        float fade = t * t * (3 - 2 * t);
        float current = qualityStart + (qualityTarget - qualityStart) * fade;
        if (qualityTarget != detail) {
            qualityTarget = detail;
            qualityStart = current;
            qualityChanged = now;
        }
        return current;
    }

    private boolean ready() {
        if (stars != null) return true;
        OrbitalCosmicScene scene = pending == null ? null : pending.getNow(null);
        if (scene == null) return false;
        StarLifterProfile.workerDuration("Chaos.Microcosm.SceneGeneration", scene.generationNanos);
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.ResourceAllocation", false)) {
            densityTexture = uploadDensity(scene);
            occupiedTexture = uploadOccupancy(scene);
            orbitTexture = uploadOrbits(scene);
            galaxyCount = scene.galaxies.size();
            web = uploadPoints(scene.web);
            stars = uploadPoints(java.util.Arrays.stream(scene.stars).filter(p -> p.galaxy() >= 0)
                    .toArray(OrbitalCosmicScene.Point[]::new));
            background = uploadPoints(java.util.Arrays.stream(scene.stars).filter(p -> p.galaxy() < 0)
                    .toArray(OrbitalCosmicScene.Point[]::new));
            int pointCount = scene.stars.length + scene.web.length;
            int upload = scene.atlas.length + scene.occupied.length + galaxyCount * 7 * 16
                    + pointCount * DefaultVertexFormat.POSITION_COLOR_TEX.getVertexSize();
            StarLifterProfile.draw(profile, 0, pointCount, upload);
            pending = null;
        }
        return true;
    }

    // Diagnostic selection uses the same frame texture, shaders, and draw path as the site.
    private int focusedGalaxy = -1;

    void focusGalaxy(int index) { focusedGalaxy = index; }

    boolean uploaded() { return stars != null; }

    private void drawVolume(RenderTarget target, ScreenRegion region, int steps, float time,
                            float intensity, boolean linear, int layers, int detail) {
        if (region.area() > 700_000) steps = Math.min(steps, 40);
        if (region.area() > 1_500_000) steps = Math.min(steps, 30);
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.NebulaVolume", true)) {
            volumeShader.setSampler("DensityAtlas", densityTexture);
            volumeShader.setSampler("OccupiedBricks", occupiedTexture);
            region.configure(target, volumeShader, clip, inverseClip.set(clip).invert());
            volumeShader.safeGetUniform("Field").set(time, intensity, 0, 0);
            volumeShader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
            volumeShader.safeGetUniform("VolumeDiagnostic").set((layers & SAMPLES) != 0 ? 2 : (layers & DENSITY) != 0 ? 1
                    : (layers & TRANSMISSION) != 0 ? 3 : (layers & NEBULA) != 0 ? 4 : 0);
            volumeShader.safeGetUniform("March").set(steps, RADIUS, OrbitalCosmicScene.LAYERS, OrbitalCosmicScene.COLUMNS);
            boolean scaled = detail > 0 && region.area() >= 18_000 && resolveShader != null
                    && (layers & (DENSITY | SAMPLES | TRANSMISSION | NEBULA)) == 0;
            if (scaled) {
                VOLUME_TARGET.draw(target, region, volumeShader, resolveShader, clip, inverseClip);
            } else {
                volumeShader.safeGetUniform("VolumeGrid").set(0f, 0f, 1f, 1f);
                drawFieldQuad(volumeShader, true);
            }
            StarLifterProfile.draw(profile, 1, 4, 0);
            StarLifterProfile.effectCounts(profile, steps, 0);
        }
    }

    static void drawFieldQuad(ShaderInstance shader, boolean volume) {
        drawFieldQuad(shader, volume, OrbitalHdr.active());
    }

    static void drawFieldQuad(ShaderInstance shader, boolean volume, boolean opticalAlpha) {
        ensureQuad();
        quad.buffer.bind();
        shader.apply();
        try {
            if (volume) {
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE,
                        GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        opticalAlpha ? GlStateManager.SourceFactor.ONE : GlStateManager.SourceFactor.ZERO,
                        opticalAlpha ? GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA : GlStateManager.DestFactor.ONE);
            } else additiveBlend();
            quad.buffer.draw();
        } finally {
            shader.clear();
            VertexBuffer.unbind();
            additiveBlend();
        }
    }

    record ScreenRegion(int left, int bottom, int right, int top) {
        static ScreenRegion project(Matrix4f clip, AABB bounds, RenderTarget target) {
            float minX = 1, minY = 1, maxX = -1, maxY = -1;
            var projected = new Vector4f();
            int width = target.viewWidth, height = target.viewHeight;
            for (int i = 0; i < 8; i++) {
                clip.transform(projected.set((float) ((i & 1) == 0 ? bounds.minX : bounds.maxX),
                        (float) ((i & 2) == 0 ? bounds.minY : bounds.maxY),
                        (float) ((i & 4) == 0 ? bounds.minZ : bounds.maxZ), 1));
                if (projected.w <= .01f) return new ScreenRegion(0, 0, width, height);
                float x = projected.x / projected.w, y = projected.y / projected.w;
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
            }
            return new ScreenRegion(Math.max(0, (int) Math.floor((minX * .5f + .5f) * width) - 3),
                    Math.max(0, (int) Math.floor((minY * .5f + .5f) * height) - 3),
                    Math.min(width, (int) Math.ceil((maxX * .5f + .5f) * width) + 3),
                    Math.min(height, (int) Math.ceil((maxY * .5f + .5f) * height) + 3));
        }

        boolean visible() { return right - left >= 2 && top - bottom >= 2; }
        long area() { return (long) (right - left) * (top - bottom); }

        void configure(RenderTarget target, ShaderInstance shader, Matrix4f clip, Matrix4f inverse) {
            float width = target.viewWidth, height = target.viewHeight;
            shader.safeGetUniform("LocalToClip").set(clip);
            shader.safeGetUniform("ClipToLocal").set(inverse);
            shader.safeGetUniform("ClipRect").set(2 * left / width - 1, 2 * bottom / height - 1,
                    2 * right / width - 1, 2 * top / height - 1);
            shader.safeGetUniform("Viewport").set(width, height);
        }

        boolean sampleDepth(RenderTarget target, ShaderInstance shader, boolean linear, ShaderInstance... additional) {
            if (linear) OrbitalHdr.restoreWorld(target);
            try {
                return StarLifterRefraction.sampleDepthRegion(target, left, bottom, right, top, shader, additional);
            } finally {
                if (linear) GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, OrbitalHdr.target());
            }
        }
    }

    private static void ensureQuad() {
        if (quad != null) return;
        quad = mesh(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION, buffer -> {
            buffer.vertex(0, 0, 0).endVertex();
            buffer.vertex(1, 0, 0).endVertex();
            buffer.vertex(1, 1, 0).endVertex();
            buffer.vertex(0, 1, 0).endVertex();
        });
    }

    private void drawGalaxies(RenderTarget target, Matrix4f pose, Matrix4f projection, float quality,
                              float time, float strength, float pixels, boolean linear, boolean depth) {
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.GalaxyInstances", true)) {
            ensureQuad();
            clip.set(projection).mul(pose);
            galaxyShader.setSampler("GalaxyFrames", orbitTexture);
            galaxyShader.safeGetUniform("GalaxyFocus").set(focusedGalaxy);
            galaxyShader.safeGetUniform("LocalToClip").set(clip);
            galaxyShader.safeGetUniform("ClipToLocal").set(inverseClip.set(clip).invert());
            galaxyShader.safeGetUniform("Viewport").set((float) target.viewWidth, (float) target.viewHeight);
            galaxyShader.safeGetUniform("GalaxyMotion").set(time, strength, pixels, quality);
            galaxyShader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
            galaxyShader.safeGetUniform("HasSceneDepth").set(depth ? 1 : 0);
            galaxyShader.setSampler("DensityAtlas", densityTexture);
            galaxyShader.safeGetUniform("CosmicField").set(RADIUS, OrbitalCosmicScene.LAYERS,
                    OrbitalCosmicScene.COLUMNS, strength);
            galaxyShader.MODEL_VIEW_MATRIX.set(pose);
            galaxyShader.PROJECTION_MATRIX.set(projection);
            quad.buffer.bind();
            int count = focusedGalaxy < 0 ? galaxyCount : 1;
            try {
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                        GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
                if (profile == null) {
                    drawGalaxyBatch(count, 0);
                } else {
                    // Time the real fragment LOD paths separately on SHDT sample frames.
                    // Both draws visit the instance vertices, but their fragment sets are disjoint.
                    try (var high = StarLifterProfile.begin("Chaos.Microcosm.ResolvedGalaxies", true)) {
                        drawGalaxyBatch(count, 1);
                        StarLifterProfile.draw(high, 1, count * 4, 0);
                    }
                    try (var low = StarLifterProfile.begin("Chaos.Microcosm.OtherGalaxies", true)) {
                        drawGalaxyBatch(count, 2);
                        StarLifterProfile.draw(low, 1, count * 4, 0);
                    }
                }
            } finally {
                galaxyShader.clear();
                additiveBlend();
            }
            StarLifterProfile.draw(profile, 2, count * 8, 0);
            StarLifterProfile.effectCounts(profile, count, 0);
        }
    }

    private static void drawGalaxyBatch(int count, int lodPass) {
        galaxyShader.safeGetUniform("LodPass").set(lodPass);
        galaxyShader.apply();
        glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, count);
    }

    private static void additiveBlend() {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
    }

    private void drawPoints(String stage, Points points, Matrix4f view, Matrix4f projection, float tier,
                            float time, float strength, float pixels) {
        int count = points.counts[(int) Math.ceil(tier)];
        if (count == 0) return;
        try (var profile = StarLifterProfile.begin(stage, true)) {
            starShader.safeGetUniform("Motion").set(time, strength, pixels, RADIUS);
            starShader.safeGetUniform("DetailTier").set(tier);
            starShader.safeGetUniform("GalaxyFocus").set(focusedGalaxy);
            starShader.MODEL_VIEW_MATRIX.set(view);
            starShader.PROJECTION_MATRIX.set(projection);
            points.mesh.buffer.bind();
            starShader.apply();
            try {
                glDrawArrays(GL_POINTS, 0, count);
            } finally {
                starShader.clear();
            }
            StarLifterProfile.draw(profile, 1, count, 0);
            StarLifterProfile.effectCounts(profile, 0, count);
        }
    }

    private static Points uploadPoints(OrbitalCosmicScene.Point[] points) {
        int[] counts = new int[5];
        var mesh = mesh(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR_TEX, buffer -> {
            for (var point : points) {
                int color = point.color();
                var p = point.position();
                buffer.vertex(p.x, p.y, p.z)
                        .color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (point.opacity() * 255))
                        .uv(point.galaxy() + 1 + point.tier() / 16f, point.size()).endVertex();
                for (int tier = point.tier(); tier < counts.length; tier++) counts[tier]++;
            }
        });
        return new Points(mesh, counts);
    }

    private static int uploadDensity(OrbitalCosmicScene scene) {
        int tex = GlStateManager._genTexture();
        var image = MemoryUtil.memAlloc(scene.atlas.length);
        try (var ignored = new TextureUnpack2D()) {
            image.put(scene.atlas).flip();
            texture(tex, GL_LINEAR);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, OrbitalCosmicScene.LAYERS * OrbitalCosmicScene.COLUMNS,
                    OrbitalCosmicScene.LAYERS * OrbitalCosmicScene.ROWS, 0, GL_RGBA, GL_UNSIGNED_BYTE, image);
        } finally {
            MemoryUtil.memFree(image);
        }
        return tex;
    }

    private static int uploadOccupancy(OrbitalCosmicScene scene) {
        int tex = GlStateManager._genTexture();
        var image = MemoryUtil.memAlloc(scene.occupied.length);
        int side = OrbitalCosmicScene.BRICKS;
        int columns = OrbitalCosmicScene.BRICK_COLUMNS;
        try (var ignored = new TextureUnpack2D()) {
            image.put(scene.occupied).flip();
            texture(tex, GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_R8, side * columns, side * side / columns,
                    0, org.lwjgl.opengl.GL11.GL_RED, GL_UNSIGNED_BYTE, image);
        } finally {
            MemoryUtil.memFree(image);
        }
        return tex;
    }

    private static int uploadOrbits(OrbitalCosmicScene scene) {
        int tex = GlStateManager._genTexture();
        var frames = MemoryUtil.memAllocFloat(scene.galaxies.size() * 7 * 4);
        try (var ignored = new TextureUnpack2D()) {
            for (var galaxy : scene.galaxies) {
                var p = galaxy.center();
                frames.put(p.x).put(p.y).put(p.z).put(galaxy.radius());
            }
            for (var galaxy : scene.galaxies) {
                var axis = galaxy.axis();
                frames.put(axis.x).put(axis.y).put(axis.z).put(galaxy.angularSpeed());
            }
            var axis = new Vector3f();
            for (var galaxy : scene.galaxies) {
                galaxy.orientation().transform(axis.set(1, 0, 0));
                frames.put(axis.x).put(axis.y).put(axis.z).put(0);
            }
            for (var galaxy : scene.galaxies) {
                galaxy.orientation().transform(axis.set(0, 0, 1));
                frames.put(axis.x).put(axis.y).put(axis.z).put(0);
            }
            for (var galaxy : scene.galaxies) {
                frames.put(galaxy.type().ordinal()).put(galaxy.thickness()).put(galaxy.arms()).put(galaxy.winding());
            }
            int index = 0;
            for (var galaxy : scene.galaxies) {
                frames.put(galaxy.angularSpeed()).put(galaxy.dust()).put(galaxy.disturbance())
                        .put((index++ * 2.399963f) % ((float) Math.PI * 2));
            }
            for (var galaxy : scene.galaxies) {
                int tint = OrbitalCosmicScene.palette(galaxy.color());
                frames.put(linear(tint >> 16 & 255)).put(linear(tint >> 8 & 255)).put(linear(tint & 255))
                        .put(galaxy.luminosity());
            }
            frames.flip();
            texture(tex, GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, scene.galaxies.size(), 7, 0, GL_RGBA, GL_FLOAT, frames);
        } finally {
            MemoryUtil.memFree(frames);
        }
        return tex;
    }

    private static float linear(int channel) {
        float value = channel / 255f;
        return value <= .04045f ? value / 12.92f : (float) Math.pow((value + .055f) / 1.055f, 2.4);
    }

    private static void texture(int name, int filter) {
        RenderSystem.bindTexture(name);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    private static Mesh mesh(VertexFormat.Mode mode, VertexFormat format, Consumer<BufferBuilder> emit) {
        UPLOAD.begin(mode, format);
        emit.accept(UPLOAD);
        var data = UPLOAD.end();
        int count = data.drawState().vertexCount();
        var buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        try {
            buffer.upload(data);
        } catch (RuntimeException failure) {
            buffer.close();
            throw failure;
        } finally {
            VertexBuffer.unbind();
        }
        return new Mesh(buffer, count);
    }

    private record Mesh(VertexBuffer buffer, int count) implements AutoCloseable {
        void draw(Matrix4f pose, Matrix4f projection, ShaderInstance shader) {
            buffer.bind();
            buffer.drawWithShader(pose, projection, shader);
        }

        @Override public void close() { buffer.close(); }
    }

    private record Points(Mesh mesh, int[] counts) {}

    @Override
    public void close() {
        if (pending != null) pending.cancel(false);
        pending = null;
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.ResourceRelease", false)) {
            if (stars != null) stars.mesh.close();
            if (web != null) web.mesh.close();
            if (background != null) background.mesh.close();
            if (densityTexture != 0) GlStateManager._deleteTexture(densityTexture);
            if (occupiedTexture != 0) GlStateManager._deleteTexture(occupiedTexture);
            if (orbitTexture != 0) GlStateManager._deleteTexture(orbitTexture);
            stars = web = background = null;
            densityTexture = occupiedTexture = orbitTexture = 0;
        }
    }
}
