package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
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
import java.util.List;

/** 固定接口用局部原点朝向。活动板只绕星心的 Y 轴旋转，顶点与服务端接触面共用。 */
final class MillenniumRingRenderer {
    private static final RenderType SURFACE = RenderType.entitySolid(InventoryMenu.BLOCK_ATLAS);
    private static ShaderInstance shader;
    private static VertexBuffer rotor, station;

    private MillenniumRingRenderer() {}

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_ring"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Millennium ring shader unavailable, using vanilla vertex colours", error);
        }
    }

    static void release() {
        if (station != null) station.close();
        if (rotor != null) rotor.close();
        station = null;
        rotor = null;
    }

    static void draw(StarLifterRenderer.WorldView view, Matrix4f heading, double tick, boolean reduced, boolean compositeFog) {
        SURFACE.setupRenderState();
        int sampler = -1;
        try {
            if (station == null) station = mesh(MillenniumRing.STATION);
            if (rotor == null) rotor = mesh(MillenniumRing.ROTOR);
            var base = new Matrix4f(view.pose().last().pose()).mul(heading);
            var spin = new Matrix4f(base).rotate(MillenniumRing.orientation(tick));
            if (shader != null) {
                int atlas = RenderSystem.getShaderTexture(0);
                sampler = StarLifterMaterialRender.bindWorldAtlas(atlas);
                shader.setSampler("Sampler0", atlas);
                shader.safeGetUniform("Sweep").set(reduced ? 0f : (float) (Math.TAU * (tick % 120) / 120));
                shader.safeGetUniform("Fade").set(view.fogStart(), view.fogEnd(), (float) view.fogShape(),
                        compositeFog ? 1f : 0f);
                shader.safeGetUniform("Mist").set(view.fogColor());
                shader.PROJECTION_MATRIX.set(view.projection());
            }
            drawBatch(station, base, view.projection(), compositeFog);
            drawBatch(rotor, spin, view.projection(), compositeFog);
        } finally {
            if (shader != null) shader.clear();
            if (sampler >= 0) GL33.glBindSampler(0, sampler);
            VertexBuffer.unbind();
            SURFACE.clearRenderState();
        }
    }

    private static void drawBatch(VertexBuffer buffer, Matrix4f pose, Matrix4f projection, boolean compositeFog) {
        buffer.bind();
        if (shader == null) {
            buffer.drawWithShader(pose, projection, GameRenderer.getPositionColorShader());
            return;
        }
        shader.MODEL_VIEW_MATRIX.set(pose);
        shader.apply();
        if (compositeFog) MillenniumRenderer.drawFoggedSurface(buffer);
        else buffer.draw();
    }

    private static VertexBuffer mesh(List<MillenniumRing.Piece> pieces) {
        if (shader != null) {
            var tile = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/millennium_rim"));
            shader.safeGetUniform("Frame").set(tile.getU0(), tile.getV0(), tile.getU1(), tile.getV1());
        }
        return StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES,
                shader == null ? DefaultVertexFormat.POSITION_COLOR : DefaultVertexFormat.POSITION_TEX_COLOR, out -> {
                    var sink = MillenniumRenderer.sink(out, shader != null);
                    for (var piece : pieces) MillenniumMesh.emitRing(sink, piece);
                });
    }
}
