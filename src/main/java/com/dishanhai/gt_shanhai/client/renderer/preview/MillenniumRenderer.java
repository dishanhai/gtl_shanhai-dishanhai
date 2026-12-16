package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumGlass;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL33;

import java.io.IOException;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumMesh.MATERIALS;
import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumMesh.TRANSFORMS;

/** 四层壳、光笼和星核共用静态顶点，帧间只更新各层矩阵、相位与视图。 */
public final class MillenniumRenderer {
    private static final RenderType SURFACE = RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS);
    private static ShaderInstance shader;
    private static VertexBuffer shells, halo, quietHalo, worldHalo;
    private static final MillenniumRain RAIN = new MillenniumRain();
    private static final VertexBuffer[] simpleLayers = new VertexBuffer[TRANSFORMS.size() + 1];

    private MillenniumRenderer() {}

    public static void refresh(MillenniumWorld.Installation site) {
        var client = Minecraft.getInstance();
        site.forEachShellSection(section -> {
            int x = SectionPos.x(section), z = SectionPos.z(section);
            if (client.level != null && client.level.hasChunk(x, z)) {
                client.levelRenderer.setSectionDirty(x, SectionPos.y(section), z);
            }
        });
    }

    static void register(RegisterShadersEvent event) {
        // A shader-only reload also resets the atlas rectangle uniforms.
        release();
        MillenniumBloom.register(event);
        MillenniumInterference.register(event);
        MillenniumRingRenderer.register(event);
        MillenniumSky.register(event);
        MillenniumGlass.register(event);
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_stars"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Millennium Stars shader unavailable, using vanilla vertex colours", error);
        }
    }

    static void resetRain() {
        RAIN.reset();
    }

    static void release() {
        MillenniumLight.release();
        MillenniumBloom.release();
        MillenniumInterference.release();
        MillenniumRingRenderer.release();
        MillenniumSky.release();
        MillenniumMiniatureRenderer.release();
        if (shells != null) shells.close();
        if (halo != null) halo.close();
        if (quietHalo != null) quietHalo.close();
        if (worldHalo != null) worldHalo.close();
        worldHalo = null;
        quietHalo = null;
        shells = null;
        halo = null;
        for (int i = 0; i < simpleLayers.length; i++) {
            if (simpleLayers[i] != null) simpleLayers[i].close();
            simpleLayers[i] = null;
        }
    }

    private static void bindWorldTiles() {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        for (int i = 0; i < MATERIALS.size(); i++) {
            var sprite = atlas.apply(new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/millennium_" + MATERIALS.get(i)));
            shader.safeGetUniform("Tile" + i).set(sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
        }
    }

    private static void prepare() {
        if (shells != null) return;
        bindWorldTiles();
        shells = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR, out -> {
            var sink = sink(out, true);
            MillenniumMesh.emitOpaque(sink);
            // A resource pack may still supply the previous shader. Never draw untransformed collectors.
            if (shader.getUniform("Swarm") != null) MillenniumSwarm.emit(sink);
            if (hasEscorts()) MillenniumSwarm.emitEscorts(sink);
            if (hasBarrier()) MillenniumStabilizers.emit(sink);
        });
    }

    private static boolean hasEscorts() {
        return shader.getUniform("SwarmA") != null && shader.getUniform("SwarmB") != null
                && shader.getUniform("Swarm") != null;
    }

    // Either shader stage can be overridden independently by a resource pack.
    private static boolean hasShelter() {
        return shader.getUniform("ShelterOrbit") != null && shader.getUniform("ShelterPulse") != null;
    }

    private static boolean hasBarrier() {
        return shader.getUniform("BarrierRadius") != null && shader.getUniform("RainCycle") != null;
    }

    private static VertexBuffer haloBuffer(boolean withFlux, boolean shelter) {
        var buffer = withFlux ? worldHalo : shelter ? quietHalo : halo;
        if (buffer != null) return buffer;
        buffer = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_TEX_COLOR, out -> {
            for (int i = 0; i < 4; i++) {
                int x = i == 0 || i == 3 ? -1 : 1, y = i < 2 ? -1 : 1;
                out.vertex(x, y, 0).uv(x, y).color(6, 6, 0, 255).endVertex();
            }
            if (withFlux) MillenniumFlux.emit(sink(out, true));
            if (withFlux && hasEscorts()) MillenniumFlux.emitHarvest(sink(out, true));
            if (shelter) MillenniumShelter.emit(sink(out, true));
            if (shelter && hasBarrier()) MillenniumShelter.emitBarrier(sink(out, true));
        });
        if (withFlux) worldHalo = buffer;
        else if (shelter) quietHalo = buffer;
        else halo = buffer;
        return buffer;
    }

    /** The terminal owns this colour/depth target and has already drawn its sky, never the GUI. */
    static void drawObservation(StarLifterRenderer.WorldView view, MillenniumWorld.Installation site,
                                RenderTarget preview, double tick, boolean reduced, boolean detail, boolean working,
                                int opticalTarget, Vector3f contact, float wave, float glint,
                                float[] weight, float[] phase) {
        var offset = site.center().subtract(view.eye());
        var heading = new Matrix4f().rotationY((float) Math.toRadians(site.heading()));
        var pose = view.pose();
        pose.pushPose();
        try {
            pose.translate(offset.x, offset.y, offset.z);
            if (shader != null) {
                shader.safeGetUniform("Observation").set(working ? 2f : 1f, (float) opticalTarget);
                shader.safeGetUniform("Contact").set(contact.x, contact.y, contact.z, wave);
                shader.safeGetUniform("Glint").set(glint);
                route(shader, weight, phase);
            }
            drawModel(view, heading, tick, reduced, MillenniumLight.fixed(new Vector4f(0, 0, 0, 1)), detail, offset.length(),
                    SurfacePass.SOLID, 0, preview, weight, phase, site.work());
            if (!site.work().shielded()) MillenniumFlux.drawFlares(pose.last().pose(), view.projection(), tick, reduced);
        } finally {
            if (shader != null) {
                shader.safeGetUniform("Observation").set(0f, 0f);
                shader.safeGetUniform("Contact").set(0f, 0f, 0f, 1f);
                shader.safeGetUniform("Glint").set(0f);
                route(shader, null, null);
            }
            pose.popPose();
        }
    }

    // Uniform lanes are ordered exactly like MillenniumOpsPage. The world and the loading view
    // never supply a route. The two programs consume the same envelope without another draw pass.
    static void route(ShaderInstance program, float[] weight, float[] phase) {
        routeVector(program, "PageLightA", weight, 0, 0f);
        routeVector(program, "PageLightB", weight, 4, 0f);
        routeVector(program, "PageTimeA", phase, 0, 1f);
        routeVector(program, "PageTimeB", phase, 4, 1f);
    }

    private static void routeVector(ShaderInstance program, String name, float[] values, int start, float fallback) {
        var u = program.getUniform(name);
        if (u == null) return;
        if (values == null) u.set(fallback, fallback, fallback, fallback);
        else u.set(values[start], values[start + 1], values[start + 2], values[start + 3]);
    }

    // The camera interpolates the previous and current contact poses. A paused world holds the latter.
    static double geometryTick(StarLifterRenderer.WorldView view, MillenniumWorld.Installation site) {
        double now = ShanhaiClientClock.frozen() ? Minecraft.getInstance().level.getGameTime() : view.gameTick() - 1.;
        return Math.max(0., now - site.startTick());
    }

    static void draw(StarLifterRenderer.WorldView view, List<MillenniumWorld.Installation> sites) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        RAIN.update(level, sites, view.eye());
        if (sites.isEmpty()) return;
        float partial = (float) (view.gameTick() - Math.floor(view.gameTick()));
        draw(view, sites, MillenniumLight.world(level, view.pose().last().pose(), partial));
    }

    private static void draw(StarLifterRenderer.WorldView view, List<MillenniumWorld.Installation> sites,
                             MillenniumLight lighting) {
        // Only start the private colour target after culling. All visible installations share it.
        var target = Minecraft.getInstance().getMainRenderTarget();
        boolean eligible = shader != null && lighting.extended()
                && !UiPreferences.configured().highContrast();
        boolean bloom = false;
        try {
            for (var site : sites) {
                var offset = site.center().subtract(view.eye());
                if (offset.lengthSqr() > 512 * 512) continue;
                boolean world = lighting.extended();
                // Only the world pass has extended wings. Do not expand the contact query or the terminal.
                var bounds = site.bounds();
                if (world) {
                    double extra = MillenniumFixtures.EXTENT - bounds.getXsize() * .5;
                    bounds = bounds.inflate(extra, 0, extra);
                }
                if (!view.frustum().isVisible(bounds)) continue;
                if (eligible) {
                    eligible = false;
                    bloom = MillenniumBloom.begin(target);
                }
                double tick = geometryTick(view, site);
                boolean reduced = UiPreferences.configured().reducedMotion();
                var pose = view.pose();
                pose.pushPose();
                try {
                    pose.translate(offset.x, offset.y, offset.z);
                    var transform = new Matrix4f().rotationY((float) Math.toRadians(site.heading()));
                    double distance = offset.length();
                    double extent = world ? MillenniumFixtures.EXTENT : site.bounds().getXsize() * .5;
                    boolean compositeFog = view.afterShaderPack() && view.fogEnd() > view.fogStart()
                            && distance + extent > view.fogStart();
                    boolean detail = world && MillenniumFixtures.detailed(offset.x, offset.y, offset.z);
                    var pass = compositeFog ? (bloom ? SurfacePass.RADIANCE : SurfacePass.FOG)
                            : (bloom ? SurfacePass.BLOOM : SurfacePass.SOLID);
                    double time = ShanhaiClientClock.frozen() ? Minecraft.getInstance().level.getGameTime() : view.gameTick();
                    var siteLight = lighting.withRain(RAIN.cycle(site, time, reduced));
                    drawModel(view, transform, tick, reduced, siteLight, detail, distance, pass, 0, null, null, null, site.work());
                    if (!site.work().shielded()) {
                        long contactTick = Math.max(0, Minecraft.getInstance().level.getGameTime() - site.startTick());
                        MillenniumFlux.drawFlares(pose.last().pose(), view.projection(), contactTick, reduced);
                    }
                    if (world) MillenniumMiniatureRenderer.drawDisplays(view, transform, tick, reduced, pass);
                } finally {
                    pose.popPose();
                }
            }
        } finally {
            if (bloom) {
                try {
                    MillenniumBloom.finish(target);
                    MillenniumInterference.resolve(target);
                } finally {
                    MillenniumInterference.clear();
                }
            }
        }
    }

    // Model-only entry point. A miniature never traverses installations or renders another display.
    static void drawModel(StarLifterRenderer.WorldView view, Matrix4f transform, double tick, boolean reduced,
                          Vector4f worldSun, boolean detail, double distance, SurfacePass pass, int texture) {
        drawModel(view, transform, tick, reduced, MillenniumLight.fixed(worldSun), detail, distance, pass, texture, null, null, null, null);
    }

    private static void drawModel(StarLifterRenderer.WorldView view, Matrix4f transform, double tick, boolean reduced,
                                  MillenniumLight lighting, boolean detail, double distance, SurfacePass pass, int texture,
                                  RenderTarget preview, float[] weight, float[] phase, MillenniumWork work) {
        int builtShells = work == null ? TRANSFORMS.size() : work.shellCount();
        boolean rings = work == null || work.hasRingAssembly();
        boolean inclined = work != null && work.hasInclinedBelts();
        if (rings && pass == SurfacePass.FOG) {
            MillenniumRingRenderer.draw(view, transform, tick, reduced, SurfacePass.DEPTH, lighting, detail, false, null, null, inclined);
        }
        if (shader == null || builtShells < TRANSFORMS.size() && shader.getUniform("BuiltShells") == null) {
            if (rings) MillenniumRingRenderer.draw(view, transform, tick, reduced, pass, lighting, detail, false, null, null, inclined);
            drawSimple(view, transform, tick, builtShells);
            return;
        }
        prepare();
        shader.safeGetUniform("BuiltShells").set(builtShells);
        shader.safeGetUniform("RingAssembly").set(rings ? 1 : 0);
        var rotation = new Matrix4f();
        for (int i = 0; i < TRANSFORMS.size(); i++) {
            var layer = MillenniumGeometry.LAYERS.get(i);
            shader.safeGetUniform(TRANSFORMS.get(i)).set(rotation.set(transform).rotate(layer.orientation(tick)));
        }
        shader.safeGetUniform("Cage").set(rotation.set(transform).rotate(MillenniumGeometry.cageOrientation(tick)));
        double orbitalTick = reduced ? 0. : tick;
        boolean world = lighting.extended();
        boolean extended = world || preview != null;
        boolean shelter = extended && hasShelter();
        shader.safeGetUniform("Swarm").set(MillenniumSwarm.orbit(rotation.set(transform), orbitalTick));
        if (hasEscorts()) {
            shader.safeGetUniform("SwarmA").set(MillenniumSwarm.escort(rotation.set(transform), orbitalTick, 1));
            shader.safeGetUniform("SwarmB").set(MillenniumSwarm.escort(rotation.set(transform), orbitalTick, 2));
        }
        if (shelter) {
            shader.safeGetUniform("ShelterOrbit").set(MillenniumShelter.orbit(rotation.set(transform), orbitalTick));
            shader.safeGetUniform("ShelterPulse").set(reduced ? 0f : 1f);
        }
        shader.safeGetUniform("Phase").set(reduced ? 0f : (float) (Math.TAU * (tick % 2400) / 2400));
        lighting.bindShells(shader);
        shader.safeGetUniform("StationAxis").set(transform.m00(), transform.m02());
        shader.safeGetUniform("StarRadius").set(MillenniumGeometry.CORE_RADIUS);
        shader.safeGetUniform("BarrierRadius").set(world && texture == 0 && preview == null
                && (work == null || work.shielded()) ? MillenniumGeometry.CAGE_RADIUS : 0f);
        shader.safeGetUniform("Fade").set(view.fogStart(), view.fogEnd(), (float) view.fogShape(),
                pass.solid() ? 0f : 1f);
        shader.safeGetUniform("Mist").set(view.fogColor());
        boolean flux = !reduced && extended && shader.getUniform("StationAxis") != null;
        var light = distance > MillenniumGeometry.CORE_RADIUS ? haloBuffer(flux, shelter) : null;
        // With no private colour target, all batches must agree on the nearest surface
        // before any of them fades into the shader pack's sky.
        if (pass == SurfacePass.FOG) drawSite(view, null, SurfacePass.DEPTH, texture);
        if (rings) MillenniumRingRenderer.draw(view, transform, tick, reduced, pass, lighting, detail,
                preview != null, weight, phase, inclined);
        drawSite(view, light, pass, texture);
        if (shelter && light != null && !reduced && !UiPreferences.configured().highContrast()) {
            var lensTarget = preview == null ? Minecraft.getInstance().getMainRenderTarget() : preview;
            MillenniumInterference.submit(lensTarget, view.pose().last().pose(), view.projection(), rotation,
                    orbitalTick, pass == SurfacePass.BLOOM || pass == SurfacePass.RADIANCE);
        }
    }

    private static void drawSite(StarLifterRenderer.WorldView view, VertexBuffer light, SurfacePass pass, int texture) {
        SURFACE.setupRenderState();
        int sampler = -1;
        try {
            int atlas = RenderSystem.getShaderTexture(0);
            if (texture == 0) {
                sampler = StarLifterMaterialRender.bindWorldAtlas(atlas);
            } else {
                MillenniumMiniatureRenderer.bindTiles(shader);
            }
            shader.setSampler("Sampler0", texture == 0 ? atlas : texture);
            shader.MODEL_VIEW_MATRIX.set(view.pose().last().pose());
            shader.PROJECTION_MATRIX.set(view.projection());
            shader.apply();
            shells.bind();
            pass.draw(shells);
            if (light != null) {
                // Light has zero alpha. The transparent shields use premultiplied colour in the
                // same batch. Only the private bloom target needs coverage for the sky resolve.
                RenderSystem.depthMask(false);
                RenderSystem.enableBlend();
                if (light == halo || !hasShelter()) {
                    RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
                } else {
                    boolean coverage = pass == SurfacePass.BLOOM || pass == SurfacePass.RADIANCE;
                    RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA,
                            coverage ? GL11.GL_ONE : GL11.GL_ZERO, coverage ? GL11.GL_ONE_MINUS_SRC_ALPHA : GL11.GL_ONE);
                }
                try {
                    light.bind();
                    light.draw();
                } finally {
                    RenderSystem.depthMask(true);
                    RenderSystem.disableBlend();
                    RenderSystem.defaultBlendFunc();
                }
            }
        } finally {
            shader.clear();
            if (texture != 0) bindWorldTiles();
            if (sampler >= 0) GL33.glBindSampler(0, sampler);
            VertexBuffer.unbind();
            SURFACE.clearRenderState();
        }
    }

    enum SurfacePass {
        SOLID, DEPTH, FOG, RADIANCE, BLOOM;

        boolean solid() {
            return this == SOLID || this == BLOOM;
        }

        void draw(VertexBuffer surface) {
            if (solid()) {
                surface.draw();
                return;
            }
            if (this == DEPTH) {
                RenderSystem.colorMask(false, false, false, false);
                try {
                    surface.draw();
                } finally {
                    RenderSystem.colorMask(true, true, true, true);
                }
                return;
            }
            RenderSystem.enableBlend();
            if (this == RADIANCE) {
                // Store just the nearest premultiplied surface. Bloom resolves it against the sky once.
                RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
            } else {
                RenderSystem.depthFunc(GL11.GL_EQUAL);
                RenderSystem.depthMask(false);
                RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            }
            try {
                surface.draw();
            } finally {
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableBlend();
                if (this == FOG) {
                    RenderSystem.depthMask(true);
                    RenderSystem.depthFunc(GL11.GL_LEQUAL);
                }
            }
        }
    }

    /** Even with a broken resource pack, moving collision surfaces must remain visible. */
    private static void drawSimple(StarLifterRenderer.WorldView view, Matrix4f heading, double tick, int builtShells) {
        SURFACE.setupRenderState();
        try {
            var base = new Matrix4f(view.pose().last().pose()).mul(heading);
            var pose = new Matrix4f();
            for (int i = 0; i < simpleLayers.length; i++) {
                if (i >= builtShells && i < TRANSFORMS.size()) continue;
                if (simpleLayers[i] == null) {
                    int layer = i;
                    simpleLayers[i] = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES,
                            DefaultVertexFormat.POSITION_COLOR, out -> MillenniumMesh.emitLayer(sink(out, false), layer));
                }
                var rotation = i == TRANSFORMS.size() ? MillenniumGeometry.cageOrientation(tick)
                        : MillenniumGeometry.LAYERS.get(i).orientation(tick);
                simpleLayers[i].bind();
                simpleLayers[i].drawWithShader(pose.set(base).rotate(rotation), view.projection(),
                        GameRenderer.getPositionColorShader());
            }
        } finally {
            VertexBuffer.unbind();
            SURFACE.clearRenderState();
        }
    }

    static MillenniumMesh.Sink sink(BufferBuilder out, boolean textured) {
        if (!textured) return (x, y, z, u, v, layer, material, seed, edge, color) ->
                out.vertex(x, y, z).color(color).endVertex();
        return (x, y, z, u, v, layer, material, seed, edge, color) ->
                out.vertex(x, y, z).uv(u, v).color(layer, material, seed, edge).endVertex();
    }
}
