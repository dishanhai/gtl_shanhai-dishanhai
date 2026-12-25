package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumRenderer.SurfacePass;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumLatitude;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrbit;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL33;

import java.io.IOException;
import java.util.function.Consumer;

/** 固定接口用局部原点朝向。活动板只绕星心的 Y 轴旋转，顶点与服务端接触面共用。 */
final class MillenniumRingRenderer {
    private static final RenderType SURFACE = RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS);
    private static ShaderInstance shader;
    private static VertexBuffer rotor, station, nearFixtures, farFixtures;
    private static VertexBuffer cabin, cradle, field, poles, fallbackPoles;
    private static final VertexBuffer[] fleets = new VertexBuffer[12], orbits = new VertexBuffer[2];

    private MillenniumRingRenderer() {}

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_ring"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> {
                if (loaded.MODEL_VIEW_MATRIX != null && loaded.PROJECTION_MATRIX != null) shader = loaded;
                else GTDishanhaiMod.LOGGER.warn("Millennium ring matrices unavailable, using vanilla vertex colours");
            });
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Millennium ring shader unavailable, using vanilla vertex colours", error);
        }
    }

    static boolean usesProbe() {
        return shader != null && shader.getUniform("ProbeSky") != null;
    }

    static void release() {
        close(fleets);
        close(orbits);
        if (cabin != null) cabin.close();
        if (cradle != null) cradle.close();
        if (field != null) field.close();
        if (poles != null) poles.close();
        if (fallbackPoles != null) fallbackPoles.close();
        cabin = cradle = field = poles = fallbackPoles = null;
        if (station != null) station.close();
        if (rotor != null) rotor.close();
        if (nearFixtures != null) nearFixtures.close();
        if (farFixtures != null) farFixtures.close();
        nearFixtures = farFixtures = null;
        station = null;
        rotor = null;
    }

    private static void close(VertexBuffer[] meshes) {
        for (int i = 0; i < meshes.length; i++) {
            if (meshes[i] != null) meshes[i].close();
            meshes[i] = null;
        }
    }

    static void draw(StarLifterRenderer.WorldView view, Matrix4f heading, double tick, boolean reduced,
                     SurfacePass pass, MillenniumLight lighting, boolean detail, boolean preview, float[] weight, float[] phase,
                     MillenniumConstruction build, boolean spectrum) {
        int grade = build.work().grade();
        if (shader == null && pass == SurfacePass.DEPTH) {
            if (poleFallback(grade, false)) {
                SURFACE.setupRenderState();
                try {
                    drawFallbackPoles(new Matrix4f(view.pose().last().pose()).mul(heading), view.projection(), pass);
                } finally {
                    VertexBuffer.unbind();
                    SURFACE.clearRenderState();
                }
            }
            return;
        }
        boolean staged = shader != null && shader.getUniform("Construction") != null && shader.getUniform("Fleet") != null;
        boolean belt = staged ? build.visible(5) : build.work().grade() >= 5;
        boolean live = staged && (preview || lighting.extended());
        boolean support = MillenniumCradle.visible(build, staged);
        if (!belt && !live && !support) return;
        SURFACE.setupRenderState();
        int sampler = -1;
        try {
            if (belt && station == null) station = mesh(out -> {
                for (var piece : MillenniumRing.STATION) MillenniumAssembly.ring(out, piece);
                MillenniumLatitudeMesh.emit(out, true);
            });
            if (belt && rotor == null) rotor = mesh(out -> {
                for (var piece : MillenniumRing.ROTOR) MillenniumAssembly.ring(out, piece);
            });
            var base = new Matrix4f(view.pose().last().pose()).mul(heading);
            double beltTick = build.tick(5, tick);
            if (shader != null) {
                build.bind(shader);
                if (live) bindFleet(build);
                int atlas = RenderSystem.getShaderTexture(0);
                sampler = StarLifterMaterialRender.bindWorldAtlas(atlas);
                shader.setSampler("Sampler0", atlas);
                lighting.bind(shader);
                if (weight != null) MillenniumRenderer.route(shader, weight, phase);
                // Reference the stationary controller, independent of the rotor's periodic re-indexing.
                shader.safeGetUniform("TrackAxis").set(base.m00(), base.m01(), base.m02());
                var outer = MillenniumGeometry.LAYERS.getFirst();
                var shade = new Matrix4f(base).rotate(outer.orientation(tick));
                shader.safeGetUniform("RingShade").set(shade.m10(), shade.m11(), shade.m12(), outer.radius());
                shader.safeGetUniform("RingEast").set(shade.m00(), shade.m01(), shade.m02());
                shader.safeGetUniform("Sweep").set(reduced ? 0f : MillenniumConduit.sweep(tick));
                shader.safeGetUniform("PulseSpectrum").set(spectrum ? 1f : 0f);
                shader.safeGetUniform("Fade").set(view.fogStart(), view.fogEnd(), (float) view.fogShape(),
                        pass.solid() ? 0f : 1f);
                shader.safeGetUniform("Mist").set(view.fogColor());
                shader.PROJECTION_MATRIX.set(view.projection());
            }
            // Older packs can override either shader stage. Never send their shaders unposed local models.
            boolean fixtures = shader != null && (preview || lighting.extended())
                    && shader.getUniform("FixtureMotion") != null && shader.getUniform("FixturePulse") != null;
            boolean polar = live && fixtures && shader.getUniform("Polar") != null && shader.getUniform("PolarWave") != null;
            double orbitTick = build.tick(6, tick);
            float clock = MillenniumPoles.phase(orbitTick, "s".equals(build.work().profile()), reduced);
            if (polar) {
                // Both tilted tracks need true world up for reflections. The south deck flips only its own model.
                shader.safeGetUniform("PolarWave").set(clock * 36, base.m10(), base.m11(), base.m12());
            }
            if (fixtures) {
                shader.safeGetUniform("FixtureMotion").set(MillenniumFixtures.phase(beltTick, reduced), reduced ? -1f : 1f);
                shader.safeGetUniform("FixturePulse").set(reduced ? 0f : 1f);
            }
            // The fixed footing is shared by the real controller and its terminal replica.
            // In an old shader pack, keep the whole support until the finished belt takes over.
            if (support) {
                if (cradle == null) cradle = mesh(MillenniumCradle::emit);
                drawBatch(cradle, base, view.projection(), pass);
            }
            if (belt) {
                drawBatch(station, base, view.projection(), pass);
                if (fixtures) {
                    var buffer = fixtures(detail);
                    buffer.bind();
                    pass.draw(buffer);
                }
                var spin = new Matrix4f(base).rotate(MillenniumRing.orientation(beltTick));
                drawBatch(rotor, spin, view.projection(), pass);
            }
            if (staged ? build.visible(6) : build.work().grade() >= 6) {
                for (int i = 0; i < orbits.length; i++) {
                    int ring = i;
                    if (orbits[i] == null) orbits[i] = mesh(out -> {
                        if (staged) MillenniumOrbitMesh.emit(out, ring);
                        else MillenniumOrbit.belt(ring).forEach(piece -> MillenniumMesh.emitRing(out, piece));
                    });
                    var tilt = MillenniumOrbit.orientation(i, orbitTick);
                    drawBatch(orbits[i], new Matrix4f(base).rotate(tilt), view.projection(), pass);
                }
                if (polar) {
                    if (poles == null) poles = mesh(MillenniumPoles::emit);
                    for (int end = 1; end >= -1; end -= 2) {
                        shader.safeGetUniform("Polar").set(clock, MillenniumPoles.HEIGHT * end,
                                MillenniumPoles.SCALE, reduced ? -1f : build.work().building() ? build.field() : 1f);
                        drawBatch(poles, base, view.projection(), pass);
                    }
                } else if (poleFallback(grade, polar)) {
                    drawFallbackPoles(base, view.projection(), pass);
                }
            }
            if (live && fixtures) {
                if (preview) {
                    if (cabin == null) cabin = mesh(MillenniumFixtures::emitCabin);
                    drawBatch(cabin, base, view.projection(), pass);
                }
                // Patrol does not stop while an unfinished ring is held at its last committed pose.
                shader.safeGetUniform("FixtureMotion").set(MillenniumFixtures.phase(tick, reduced), reduced ? -1f : 1f);
                int fleet = (grade - 1) * 2 + (detail ? 1 : 0);
                if (fleets[fleet] == null) fleets[fleet] = mesh(out -> MillenniumFleet.emit(out, grade, detail));
                drawBatch(fleets[fleet], base, view.projection(), pass);
                if (build.field() > 0) {
                    if (field == null) field = mesh(MillenniumField::emit);
                    RenderSystem.disableCull();
                    try {
                        drawBatch(field, base, view.projection(), pass);
                    } finally {
                        RenderSystem.enableCull();
                    }
                }
            }
        } finally {
            if (shader != null) {
                if (weight != null) MillenniumRenderer.route(shader, null, null);
                shader.clear();
            }
            if (sampler >= 0) GL33.glBindSampler(0, sampler);
            VertexBuffer.unbind();
            SURFACE.clearRenderState();
        }
    }

    static boolean poleFallback(int grade, boolean polarAvailable) {
        return grade == 6 && !polarAvailable;
    }

    private static void drawFallbackPoles(Matrix4f base, Matrix4f projection, SurfacePass pass) {
        var vanilla = GameRenderer.getPositionColorShader();
        if (vanilla == null) return;
        if (fallbackPoles == null) {
            fallbackPoles = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR,
                    out -> MillenniumPoles.emitFallback(MillenniumRenderer.sink(out, false)));
        }
        var mount = new Matrix4f();
        for (int end = 1; end >= -1; end -= 2) {
            mount.set(base);
            if (end < 0) mount.rotateZ((float) Math.PI);
            mount.translate(0, MillenniumPoles.HEIGHT, 0).scale(MillenniumPoles.SCALE);
            fallbackPoles.bind();
            pass.draw(fallbackPoles, mount, projection, vanilla);
        }
    }

    private static void bindFleet(MillenniumConstruction build) {
        int target = build.work().target();
        float radius = MillenniumLatitude.RADIUS, height = MillenniumLatitude.HEIGHT;
        var first = new Matrix4f();
        if (target <= 4) {
            var layer = MillenniumGeometry.LAYERS.get(target - 1);
            radius = layer.radius();
            first.rotate(layer.orientation(build.pose()));
        } else if (target == 6) {
            radius = MillenniumOrbit.radius(0);
            height = MillenniumOrbit.radius(1);
            first.rotate(MillenniumOrbit.orientation(0, build.pose()));
            shader.safeGetUniform("WorkB").set(new Matrix4f().rotate(MillenniumOrbit.orientation(1, build.pose())));
        }
        shader.safeGetUniform("WorkA").set(first);
        shader.safeGetUniform("Fleet").set(build.flight(), build.field(), radius, height);
    }

    private static void drawBatch(VertexBuffer buffer, Matrix4f pose, Matrix4f projection, SurfacePass pass) {
        buffer.bind();
        if (shader == null) {
            buffer.drawWithShader(pose, projection, GameRenderer.getPositionColorShader());
            return;
        }
        shader.MODEL_VIEW_MATRIX.set(pose);
        shader.apply();
        pass.draw(buffer);
    }

    private static VertexBuffer fixtures(boolean detail) {
        var mesh = detail ? nearFixtures : farFixtures;
        if (mesh == null) {
            mesh = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR,
                    out -> MillenniumFixtures.emitStation(MillenniumRenderer.sink(out, true), detail));
            if (detail) nearFixtures = mesh;
            else farFixtures = mesh;
        }
        return mesh;
    }

    private static VertexBuffer mesh(Consumer<MillenniumMesh.Sink> emit) {
        if (shader != null) {
            var tile = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/millennium_rim"));
            shader.safeGetUniform("Frame").set(tile.getU0(), tile.getV0(), tile.getU1(), tile.getV1());
        }
        return StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES,
                shader == null ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_TEX_COLOR,
                out -> emit.accept(MillenniumRenderer.sink(out, shader != null)));
    }
}
