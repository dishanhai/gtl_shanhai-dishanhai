package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumRenderer.SurfacePass;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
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
    private static VertexBuffer rotor, station, nearFixtures, farFixtures, poles;
    private static final VertexBuffer[] belts = new VertexBuffer[2];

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

    static void release() {
        if (station != null) station.close();
        if (rotor != null) rotor.close();
        if (nearFixtures != null) nearFixtures.close();
        if (farFixtures != null) farFixtures.close();
        if (poles != null) poles.close();
        nearFixtures = farFixtures = poles = null;
        station = null;
        rotor = null;
        for (int i = 0; i < belts.length; i++) {
            if (belts[i] != null) belts[i].close();
            belts[i] = null;
        }
    }

    static void draw(StarLifterRenderer.WorldView view, Matrix4f heading, double tick, boolean reduced,
                     SurfacePass pass, MillenniumLight lighting, boolean detail) {
        draw(view, heading, tick, reduced, pass, lighting, detail, false, null, null, false);
    }

    static void draw(StarLifterRenderer.WorldView view, Matrix4f heading, double tick, boolean reduced,
                     SurfacePass pass, MillenniumLight lighting, boolean detail, boolean preview, float[] weight, float[] phase,
                     boolean inclined) {
        if (shader == null && pass == SurfacePass.DEPTH) return;
        SURFACE.setupRenderState();
        int sampler = -1;
        try {
            if (station == null) station = mesh(MillenniumMesh::emitStation);
            if (rotor == null) rotor = mesh(out -> {
                for (var piece : MillenniumRing.ROTOR) MillenniumMesh.emitRing(out, piece);
            });
            var base = new Matrix4f(view.pose().last().pose()).mul(heading);
            var spin = new Matrix4f(base).rotate(MillenniumRing.orientation(tick));
            if (shader != null) {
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
                shader.safeGetUniform("Sweep").set(reduced ? 0f : (float) (Math.TAU * (tick % 120) / 120));
                shader.safeGetUniform("Fade").set(view.fogStart(), view.fogEnd(), (float) view.fogShape(),
                        pass.solid() ? 0f : 1f);
                shader.safeGetUniform("Mist").set(view.fogColor());
                shader.PROJECTION_MATRIX.set(view.projection());
            }
            // Older packs can override either shader stage. Never send their shaders unposed local models.
            boolean fixtures = shader != null && (preview || lighting.extended())
                    && shader.getUniform("FixtureMotion") != null && shader.getUniform("FixturePulse") != null;
            if (fixtures) {
                shader.safeGetUniform("FixtureMotion").set(MillenniumFixtures.phase(tick, reduced), reduced ? -1f : 1f);
                shader.safeGetUniform("FixturePulse").set(reduced ? 0f : 1f);
            }
            drawBatch(station, base, view.projection(), pass);
            if (fixtures) {
                var buffer = fixtures(detail);
                buffer.bind();
                pass.draw(buffer);
            }
            drawBatch(rotor, spin, view.projection(), pass);
            if (inclined) {
                installedVi(view.projection(), base, spin, tick, pass);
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

    private static void installedVi(Matrix4f projection, Matrix4f base, Matrix4f scratch, double tick, SurfacePass pass) {
        for (int i = 0; i < belts.length; i++) {
            if (belts[i] == null) {
                int index = i;
                belts[i] = mesh(out -> {
                    for (var piece : MillenniumOrbit.belt(index)) MillenniumMesh.emitRing(out, piece);
                });
            }
            drawBatch(belts[i], scratch.set(base).rotate(MillenniumOrbit.orientation(i, tick)), projection, pass);
        }
        if (poles == null) poles = mesh(MillenniumPoles::emit);
        drawBatch(poles, scratch.set(base).translate(0, MillenniumPoles.HEIGHT, 0).scale(MillenniumPoles.SCALE), projection, pass);
        drawBatch(poles, scratch.set(base).rotateZ((float) Math.PI).translate(0, MillenniumPoles.HEIGHT, 0)
                .scale(MillenniumPoles.SCALE), projection, pass);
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
                    out -> MillenniumFixtures.emit(MillenniumRenderer.sink(out, true), detail));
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
