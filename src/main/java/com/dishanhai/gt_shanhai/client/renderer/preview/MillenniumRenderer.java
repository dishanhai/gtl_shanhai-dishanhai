package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumGlass;
import com.dishanhai.gt_shanhai.client.gui.terminal.StellarTerminalVisibility;
import com.dishanhai.gt_shanhai.client.renderer.StellarLoadView;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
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
import net.minecraft.world.phys.AABB;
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
    // Index zero is the isolated photosphere.
    // Core, four assembly stages, then the four individual shell views.
    private static final VertexBuffer[] hulls = new VertexBuffer[2 * TRANSFORMS.size() + 1];
    private static VertexBuffer halo, quietHalo, worldHalo, receiverHalo, chart;
    private static final MillenniumRain RAIN = new MillenniumRain();
    private static final MillenniumIrradiance LIGHTS = new MillenniumIrradiance();
    private static final VertexBuffer[] simpleLayers = new VertexBuffer[TRANSFORMS.size() + 2];

    private MillenniumRenderer() {}

    public static void refresh(MillenniumWorld.Installation site) {
        MillenniumScaffold.forget(site.controller());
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
        MillenniumDeck.register(event);
        MillenniumScaffold.register(event);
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
        MillenniumScaffold.release();
        MillenniumDeck.release();
        MillenniumLight.resetProbe();
        MillenniumConstruction.reset();
    }

    static void release() {
        MillenniumLight.release();
        MillenniumScaffold.release();
        MillenniumBloom.release();
        MillenniumInterference.release();
        MillenniumRingRenderer.release();
        MillenniumDeck.release();
        MillenniumSky.release();
        MillenniumMiniatureRenderer.release();
        for (int i = 0; i < hulls.length; i++) {
            if (hulls[i] != null) hulls[i].close();
            hulls[i] = null;
        }
        if (receiverHalo != null) receiverHalo.close();
        receiverHalo = null;
        if (chart != null) chart.close();
        chart = null;
        if (halo != null) halo.close();
        if (quietHalo != null) quietHalo.close();
        if (worldHalo != null) worldHalo.close();
        worldHalo = null;
        quietHalo = null;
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

    static int meshIndex(int grade, int isolatedPart) {
        if (isolatedPart == 6) return 0;
        if (isolatedPart > 0 && isolatedPart <= TRANSFORMS.size()) return TRANSFORMS.size() + isolatedPart;
        return Math.min(grade, TRANSFORMS.size());
    }

    private static VertexBuffer prepare(int layers) {
        if (hulls[layers] != null) return hulls[layers];
        bindWorldTiles();
        return hulls[layers] = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR, out -> {
            var sink = sink(out, true);
            if (layers == 0) {
                MillenniumMesh.emitCore(sink);
                return;
            }
            var panels = shader.getUniform("Fabrication") == null ? sink : MillenniumAssembly.plates(sink);
            if (layers > TRANSFORMS.size()) {
                MillenniumMesh.emitLayer(panels, layers - TRANSFORMS.size() - 1);
                return;
            }
            MillenniumMesh.emitOpaque(panels, layers);
            if (layers < TRANSFORMS.size()) return;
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

    private static VertexBuffer haloBuffer(boolean withFlux, boolean shelter, int layers) {
        boolean receivers = withFlux && layers < TRANSFORMS.size();
        var buffer = receivers ? receiverHalo : withFlux ? worldHalo : shelter ? quietHalo : halo;
        if (buffer != null) return buffer;
        buffer = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_TEX_COLOR, out -> {
            for (int i = 0; i < 4; i++) {
                int x = i == 0 || i == 3 ? -1 : 1, y = i < 2 ? -1 : 1;
                out.vertex(x, y, 0).uv(x, y).color(6, 6, 0, 255).endVertex();
            }
            if (receivers) {
                MillenniumFlux.emitReceivers(sink(out, true), false);
                return;
            }
            if (withFlux) MillenniumFlux.emit(sink(out, true));
            if (shelter && shader.getUniform("Forming") != null) MillenniumFlux.emitBands(sink(out, true));
            if (withFlux && hasEscorts()) MillenniumFlux.emitHarvest(sink(out, true));
            if (shelter) MillenniumShelter.emit(sink(out, true));
            if (shelter && hasBarrier()) MillenniumShelter.emitBarrier(sink(out, true));
        });
        if (receivers) receiverHalo = buffer;
        else if (withFlux) worldHalo = buffer;
        else if (shelter) quietHalo = buffer;
        else halo = buffer;
        return buffer;
    }

    /** The terminal owns this colour/depth target and has already drawn its sky, never the GUI. */
    static void drawObservation(StarLifterRenderer.WorldView view, MillenniumWorld.Installation site,
                                RenderTarget preview, double tick, boolean reduced, boolean detail, boolean working,
                                int opticalTarget, Vector3f contact, float wave, float glint,
                                float[] weight, float[] phase, boolean design) {
        int isolatedPart = opticalTarget > 10 ? opticalTarget - 10 : 0;
        var offset = site.center().subtract(view.eye());
        var heading = new Matrix4f().rotationY((float) Math.toRadians(site.heading()));
        // Sample before translating to the installation. A design has a studio light and no
        // local weather. A live observation shares the actual sky, materials and water film.
        var lighting = design ? MillenniumLight.fixed(new Vector4f(-.36f, .76f, .54f, .86f))
                : siteLight(worldLight(view), view, site, reduced);
        if (!design && usesProbe()) {
            lighting = lighting.withProbe(view, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        }
        boolean bloom = detail && canBloom(lighting) && MillenniumBloom.TERMINAL.begin(preview);
        var pose = view.pose();
        pose.pushPose();
        try {
            pose.translate(offset.x, offset.y, offset.z);
            if (shader != null) {
                shader.safeGetUniform("Observation").set(working ? 2f : 1f, (float) opticalTarget);
                shader.safeGetUniform("WorkbenchPart").set((float) isolatedPart);
                shader.safeGetUniform("Contact").set(contact.x, contact.y, contact.z, wave);
                shader.safeGetUniform("Glint").set(glint);
                route(shader, weight, phase);
            }
            var build = design ? new MillenniumConstruction(site.work(), 1, tick, 0, 0)
                    : MillenniumConstruction.sample(site, tick, reduced, true);
            drawModel(view, heading, tick, reduced, lighting, detail, offset.length(),
                    bloom ? SurfacePass.BLOOM : SurfacePass.SOLID, 0, preview, weight, phase, build, isolatedPart,
                    StellarLoad.NONE, design ? 0 : site.pulseStyle());
            if (isolatedPart == 0 && !site.work().shielded()) MillenniumFlux.drawFlares(pose.last().pose(), view.projection(), tick, reduced);
        } finally {
            if (shader != null) {
                shader.safeGetUniform("Observation").set(0f, 0f);
                shader.safeGetUniform("WorkbenchPart").set(0f);
                shader.safeGetUniform("Contact").set(0f, 0f, 0f, 1f);
                shader.safeGetUniform("Glint").set(0f);
                route(shader, null, null);
            }
            pose.popPose();
            if (bloom) MillenniumBloom.TERMINAL.finish(preview);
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
        // The terminal already renders its own colour/depth scene. Keep weather and construction
        // clocks in sync, but don't shade and diffuse a second copy behind the opaque blit.
        if (StellarTerminalVisibility.coversWorld()) {
            for (var site : sites) {
                if (site.work().building()) MillenniumConstruction.sample(site, geometryTick(view, site),
                        UiPreferences.configured().reducedMotion(), false);
            }
            return;
        }
        draw(view, sites, worldLight(view));
    }

    private static MillenniumLight worldLight(StarLifterRenderer.WorldView view) {
        float partial = (float) (view.gameTick() - Math.floor(view.gameTick()));
        return MillenniumLight.world(Minecraft.getInstance().level, view.pose().last().pose(), partial);
    }

    private static MillenniumLight siteLight(MillenniumLight lighting, StarLifterRenderer.WorldView view,
                                              MillenniumWorld.Installation site, boolean reduced) {
        double time = ShanhaiClientClock.frozen() ? Minecraft.getInstance().level.getGameTime() : view.gameTick();
        return lighting.withRain(RAIN.cycle(site, time, reduced));
    }

    private static boolean usesProbe() {
        return MillenniumRingRenderer.usesProbe() || shader != null && shader.getUniform("ProbeSky") != null;
    }

    private static boolean canBloom(MillenniumLight lighting) {
        return shader != null && lighting.extended() && !UiPreferences.configured().highContrast();
    }

    private static void draw(StarLifterRenderer.WorldView view, List<MillenniumWorld.Installation> sites,
                             MillenniumLight lighting) {
        // Only start the private colour target after culling. All visible installations share it.
        var target = Minecraft.getInstance().getMainRenderTarget();
        boolean eligible = canBloom(lighting);
        boolean bloom = false;
        boolean rendered = false;
        boolean sampled = false;
        LIGHTS.clear();
        boolean reduced = UiPreferences.configured().reducedMotion();
        try {
            for (var site : sites) {
                var offset = site.center().subtract(view.eye());
                if (offset.lengthSqr() > 512 * 512) continue;
                boolean world = lighting.extended();
                // Include the staging positions beyond both inclined belts, even before they take contact.
                var bounds = site.bounds();
                if (world) {
                    double reach = site.work().target() == 6 ? 208 : MillenniumFixtures.EXTENT;
                    bounds = bounds.inflate(Math.max(0, reach - bounds.getXsize() * .5),
                            site.work().target() == 6 ? Math.max(0, reach - bounds.getYsize() * .5) : 0,
                            Math.max(0, reach - bounds.getZsize() * .5));
                }
                boolean visible = view.frustum().isVisible(bounds);
                // A receiver may still be visible when the installation is behind the camera.
                if (!visible) {
                    int diameter = 2 * MillenniumIrradiance.REACH;
                    if (!(eligible || bloom) || !view.frustum().isVisible(
                            AABB.ofSize(site.center(), diameter, diameter, diameter))) continue;
                }
                if (!sampled && lighting.worldSpace() && usesProbe()) {
                    lighting = lighting.withProbe(view, view.eye());
                    sampled = true;
                }
                if (eligible) {
                    eligible = false;
                    bloom = MillenniumBloom.WORLD.begin(target);
                }
                double tick = geometryTick(view, site);
                if (bloom) LIGHTS.add(site, offset, tick, reduced);
                if (!visible) continue;
                rendered = true;
                var pose = view.pose();
                pose.pushPose();
                try {
                    pose.translate(offset.x, offset.y, offset.z);
                    var transform = new Matrix4f().rotationY((float) Math.toRadians(site.heading()));
                    double distance = offset.length();
                    double extent = world ? MillenniumFixtures.EXTENT : MillenniumRing.RADIUS + 1;
                    boolean compositeFog = view.afterShaderPack() && view.fogEnd() > view.fogStart()
                            && distance + extent > view.fogStart();
                    boolean detail = world && MillenniumFixtures.detailed(offset.x, offset.y, offset.z);
                    var pass = compositeFog ? (bloom ? SurfacePass.RADIANCE : SurfacePass.FOG)
                            : (bloom ? SurfacePass.BLOOM : SurfacePass.SOLID);
                    var siteLight = siteLight(lighting, view, site, reduced);
                    drawModel(view, transform, tick, reduced, siteLight, detail, distance, pass, 0, null, null, null,
                            MillenniumConstruction.sample(site, tick, reduced, false), 0,
                            StellarLoadView.sample(Minecraft.getInstance().level, site.controller()), site.pulseStyle());
                    if (!site.work().shielded()) MillenniumFlux.drawFlares(pose.last().pose(), view.projection(), tick, reduced);
                    if (world && site.work().grade() >= 5) MillenniumMiniatureRenderer.drawDisplays(view, transform, tick, reduced, pass);
                } finally {
                    pose.popPose();
                }
            }
        } finally {
            if (bloom) MillenniumBloom.WORLD.finishWorld(target, view, lighting, LIGHTS, rendered);
        }
        // Draw translucent fields against the finished opaque depth, after HDR compositing.
        if (!rendered) return;
        for (var site : sites) {
            var floor = site.platformBounds();
            boolean deck = floor != null && view.frustum().isVisible(floor);
            boolean scaffold = site.work().grade() < 4 && view.frustum().isVisible(site.bounds());
            if (!deck && !scaffold) continue;
            var offset = site.center().subtract(view.eye());
            if (offset.lengthSqr() > 512 * 512) continue;
            var pose = view.pose();
            pose.pushPose();
            try {
                pose.translate(offset.x, offset.y, offset.z);
                if (scaffold) MillenniumScaffold.draw(view, site, reduced);
                if (deck) MillenniumDeck.draw(view, site, reduced);
            } finally {
                pose.popPose();
            }
        }
    }

    // Model-only entry point. A miniature never traverses installations or renders another display.
    static void drawModel(StarLifterRenderer.WorldView view, Matrix4f transform, double tick, boolean reduced,
                          Vector4f worldSun, boolean detail, double distance, SurfacePass pass, int texture) {
        drawModel(view, transform, tick, reduced, MillenniumLight.fixed(worldSun), detail, distance, pass, texture,
                null, null, null, MillenniumConstruction.DISPLAY, 0, StellarLoad.NONE, 0);
    }

    // Peak at the same world tick as the receiver. Neither the rotor nor the recipe clock is shared.
    static float dispatchPhase(StellarLoad load, double worldTick, boolean reduced) {
        if (reduced || load.transferByte() == 0) return 0f;
        return (float) (worldTick % StellarLoad.PULSE_TICKS / StellarLoad.PULSE_TICKS);
    }

    static int chartSource(int style, int index) {
        int code = (style & 31) - 1;
        if (code < 0 || code >= 27 || index < 0 || index > 2) return -1;
        return code / (index == 0 ? 9 : index == 1 ? 3 : 1) % 3;
    }

    // A resource pack can replace either shader stage. Require both before submitting chart geometry.
    private static VertexBuffer projection(int style) {
        if (chartSource(style, 0) < 0 || shader.getUniform("PulseRadius") == null
                || shader.getUniform("PulseChart") == null) return null;
        if (chart == null) chart = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_TEX_COLOR,
                out -> MillenniumFlux.emitChart(sink(out, true)));
        shader.safeGetUniform("PulseRadius").set(MillenniumRing.RADIUS + 2.5f);
        shader.safeGetUniform("PulseChart").set((float) chartSource(style, 0), (float) chartSource(style, 1),
                (float) chartSource(style, 2), UiPreferences.configured().highContrast() ? 1f : 0f);
        return chart;
    }

    private static void drawModel(StarLifterRenderer.WorldView view, Matrix4f transform, double tick, boolean reduced,
                                  MillenniumLight lighting, boolean detail, double distance, SurfacePass pass, int texture,
                                  RenderTarget preview, float[] weight, float[] phase, MillenniumConstruction build,
                                  int isolatedPart, StellarLoad load, int pulseStyle) {
        boolean isolated = isolatedPart != 0;
        boolean spectrum = (pulseStyle & 32) != 0;
        if (pass == SurfacePass.FOG) {
            MillenniumRingRenderer.draw(view, transform, tick, reduced, SurfacePass.DEPTH, lighting, detail,
                    preview != null, weight, phase, build, spectrum);
        }
        int grade = build.work().grade();
        if (useSimpleModel(grade, isolatedPart, shader != null,
                shader != null && (grade >= 5 || shader.getUniform("Construction") != null),
                isolated && shader != null && shader.getUniform("WorkbenchPart") != null)) {
            if (!isolated) MillenniumRingRenderer.draw(view, transform, tick, reduced, pass, lighting, detail,
                    preview != null, weight, phase, build, spectrum);
            drawSimple(view, transform, tick, grade, isolatedPart);
            return;
        }
        int layers = meshIndex(build.panelGrade(preview != null), isolatedPart);
        var shells = prepare(layers);
        build.bind(shader);
        shader.safeGetUniform("PulsePalette").set(spectrum ? 1f : 0f, (pulseStyle & 64) != 0 ? 1f : 0f);
        // The same program draws loading, previews and multiple sites. Always replace all four lanes.
        double worldTick = load.transferByte() > 0 && ShanhaiClientClock.frozen() ? Math.floor(view.gameTick()) : view.gameTick();
        shader.safeGetUniform("WorldLoad").set(load.generation(), load.computation(), load.synthesis(),
                load.transferLight(worldTick, reduced));
        shader.safeGetUniform("DispatchPhase").set(dispatchPhase(load, worldTick, reduced));
        shader.safeGetUniform("Forming").set(build.work().forming());
        shader.safeGetUniform("Fabrication").set(reduced ? -1f : build.work().running() ? 1f : 0f);
        var rotation = new Matrix4f();
        for (int i = 0; i < TRANSFORMS.size(); i++) {
            var layer = MillenniumGeometry.LAYERS.get(i);
            shader.safeGetUniform(TRANSFORMS.get(i)).set(rotation.set(transform).rotate(layer.orientation(build.tick(i + 1, tick))));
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
        shader.safeGetUniform("BarrierRadius").set(extended && build.work().shielded() ? MillenniumGeometry.CAGE_RADIUS : 0f);
        shader.safeGetUniform("Fade").set(view.fogStart(), view.fogEnd(), (float) view.fogShape(),
                pass.solid() ? 0f : 1f);
        shader.safeGetUniform("Mist").set(view.fogColor());
        boolean flux = !reduced && extended && shader.getUniform("StationAxis") != null;
        var light = (!isolated || isolatedPart == 6) && distance > MillenniumGeometry.CORE_RADIUS
                ? haloBuffer(flux && !isolated, shelter && layers == TRANSFORMS.size() && !isolated, layers) : null;
        // With no private colour target, all batches must agree on the nearest surface
        // before any of them fades into the shader pack's sky.
        if (pass == SurfacePass.FOG) drawSite(view, shells, null, null, SurfacePass.DEPTH, texture);
        if (!isolated) MillenniumRingRenderer.draw(view, transform, tick, reduced, pass, lighting, detail,
                preview != null, weight, phase, build, spectrum);
        drawSite(view, shells, light, isolated ? null : projection(pulseStyle), pass, texture);
        if (!isolated && shelter && build.work().grade() >= 5 && light != null && !reduced && !UiPreferences.configured().highContrast()) {
            var lensTarget = preview == null ? Minecraft.getInstance().getMainRenderTarget() : preview;
            var bloom = preview == null ? MillenniumBloom.WORLD : MillenniumBloom.TERMINAL;
            bloom.lenses.submit(lensTarget, view.pose().last().pose(), view.projection(), rotation,
                    orbitalTick, pass == SurfacePass.BLOOM || pass == SurfacePass.RADIANCE);
        }
    }

    private static void drawSite(StarLifterRenderer.WorldView view, VertexBuffer shells, VertexBuffer light, VertexBuffer projection,
                                 SurfacePass pass, int texture) {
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
            if (light != null || projection != null) {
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
                    if (light != null) {
                        light.bind();
                        light.draw();
                    }
                    if (projection != null) {
                        projection.bind();
                        projection.draw();
                    }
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
            draw(surface, null, null, null);
        }

        void draw(VertexBuffer surface, Matrix4f view, Matrix4f projection, ShaderInstance fallback) {
            if (solid()) {
                drawBound(surface, view, projection, fallback);
                return;
            }
            if (this == DEPTH) {
                RenderSystem.colorMask(false, false, false, false);
                try {
                    drawBound(surface, view, projection, fallback);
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
                drawBound(surface, view, projection, fallback);
            } finally {
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableBlend();
                if (this == FOG) {
                    RenderSystem.depthMask(true);
                    RenderSystem.depthFunc(GL11.GL_LEQUAL);
                }
            }
        }
        private static void drawBound(VertexBuffer surface, Matrix4f view, Matrix4f projection, ShaderInstance fallback) {
            if (fallback == null) surface.draw();
            else surface.drawWithShader(view, projection, fallback);
        }
    }

    static boolean useSimpleModel(int grade, int part, boolean shader, boolean construction, boolean canIsolate) {
        return !shader || grade < 5 && !construction || part != 0 && !canIsolate;
    }

    static int simpleLayerMask(int grade, int part) {
        int shells = Math.min(grade, TRANSFORMS.size());
        if (part == 0) return ((1 << shells) - 1) | (1 << TRANSFORMS.size()); // whole, with cage
        if (part == 6) return 1 << (TRANSFORMS.size() + 1); // photosphere without the cage
        return part > 0 && part <= shells ? 1 << (part - 1) : 0;
    }

    static void emitSimpleLayer(MillenniumMesh.Sink out, int layer) {
        if (layer > TRANSFORMS.size()) MillenniumMesh.emitCore(out);
        else MillenniumMesh.emitLayer(out, layer);
    }

    /** A broken/older pack still shows the chosen real mesh instead of the whole assembly. */
    private static void drawSimple(StarLifterRenderer.WorldView view, Matrix4f heading, double tick, int grade, int part) {
        SURFACE.setupRenderState();
        try {
            var base = new Matrix4f(view.pose().last().pose()).mul(heading);
            var pose = new Matrix4f();
            int mask = simpleLayerMask(grade, part);
            for (int i = 0; i < simpleLayers.length; i++) {
                if ((mask & (1 << i)) == 0) continue;
                if (simpleLayers[i] == null) {
                    int layer = i;
                    simpleLayers[i] = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES,
                            DefaultVertexFormat.POSITION_COLOR, out -> emitSimpleLayer(sink(out, false), layer));
                }
                pose.set(base);
                if (i < TRANSFORMS.size()) pose.rotate(MillenniumGeometry.LAYERS.get(i).orientation(tick));
                else if (i == TRANSFORMS.size()) pose.rotate(MillenniumGeometry.cageOrientation(tick));
                simpleLayers[i].bind();
                simpleLayers[i].drawWithShader(pose, view.projection(),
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
