package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumRing;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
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
    private static VertexBuffer shells, halo;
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
        MillenniumRingRenderer.register(event);
        MillenniumSky.register(event);
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_stars"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Millennium Stars shader unavailable, using vanilla vertex colours", error);
        }
    }

    static void release() {
        MillenniumRingRenderer.release();
        MillenniumSky.release();
        if (shells != null) shells.close();
        if (halo != null) halo.close();
        shells = null;
        halo = null;
        for (int i = 0; i < simpleLayers.length; i++) {
            if (simpleLayers[i] != null) simpleLayers[i].close();
            simpleLayers[i] = null;
        }
    }

    private static void prepare() {
        if (shells != null) return;
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        for (int i = 0; i < MATERIALS.size(); i++) {
            var sprite = atlas.apply(new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/millennium_" + MATERIALS.get(i)));
            shader.safeGetUniform("Tile" + i).set(sprite.getU0(), sprite.getV0(), sprite.getU1(), sprite.getV1());
        }
        shells = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR, out -> {
            var sink = sink(out, true);
            for (int i = 0; i <= TRANSFORMS.size(); i++) MillenniumMesh.emitLayer(sink, i);
        });
        halo = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_TEX_COLOR, out -> {
            for (int i = 0; i < 4; i++) {
                int x = i == 0 || i == 3 ? -1 : 1, y = i < 2 ? -1 : 1;
                out.vertex(x, y, 0).uv(x, y).color(6, 6, 0, 255).endVertex();
            }
        });
    }

    /** Only a private observation draw may light a picked shell or show recipe activity. */
    static void draw(StarLifterRenderer.WorldView view, List<MillenniumWorld.Installation> sites,
                     boolean working, int pickedLayer) {
        if (shader == null) {
            draw(view, sites);
            return;
        }
        var observation = shader.safeGetUniform("Observation");
        try {
            observation.set(working ? 2f : 1f, pickedLayer + 1f);
            draw(view, sites);
        } finally {
            observation.set(0f, 0f);
        }
    }

    static void draw(StarLifterRenderer.WorldView view, List<MillenniumWorld.Installation> sites) {
        for (var site : sites) {
            var offset = site.center().subtract(view.eye());
            if (offset.lengthSqr() > 512 * 512 || !view.frustum().isVisible(site.bounds())) continue;
            // The camera interpolates the previous and current contact poses. A paused world holds the latter.
            double now = ShanhaiClientClock.frozen() ? Minecraft.getInstance().level.getGameTime() : view.gameTick() - 1.;
            double tick = Math.max(0., now - site.startTick());
            boolean reduced = UiPreferences.configured().reducedMotion();
            var pose = view.pose();
            pose.pushPose();
            try {
                pose.translate(offset.x, offset.y, offset.z);
                var transform = new Matrix4f().rotationY((float) Math.toRadians(site.heading()));
                double distance = offset.length();
                boolean compositeFog = view.afterShaderPack() && view.fogEnd() > view.fogStart()
                        && distance + MillenniumRing.RADIUS + 1 > view.fogStart();
                MillenniumRingRenderer.draw(view, transform, tick, reduced, compositeFog);
                if (shader == null) {
                    drawSimple(view, transform, tick);
                    continue;
                }
                prepare();
                var rotation = new Matrix4f();
                for (int i = 0; i < TRANSFORMS.size(); i++) {
                    var layer = MillenniumGeometry.LAYERS.get(i);
                    shader.safeGetUniform(TRANSFORMS.get(i)).set(rotation.set(transform).rotate(layer.orientation(tick)));
                }
                shader.safeGetUniform("Cage").set(rotation.set(transform).rotate(MillenniumGeometry.cageOrientation(tick)));
                shader.safeGetUniform("Phase").set(reduced ? 0f : (float) (Math.TAU * (tick % 2400) / 2400));
                shader.safeGetUniform("StarRadius").set(MillenniumGeometry.CORE_RADIUS);
                shader.safeGetUniform("Fade").set(view.fogStart(), view.fogEnd(), (float) view.fogShape(),
                        compositeFog ? 1f : 0f);
                shader.safeGetUniform("Mist").set(view.fogColor());
                drawSite(view, distance > MillenniumGeometry.CORE_RADIUS, compositeFog);
            } finally {
                pose.popPose();
            }
        }
    }

    private static void drawSite(StarLifterRenderer.WorldView view, boolean showHalo, boolean compositeFog) {
        SURFACE.setupRenderState();
        int sampler = -1;
        try {
            int atlas = RenderSystem.getShaderTexture(0);
            sampler = StarLifterMaterialRender.bindWorldAtlas(atlas);
            shader.setSampler("Sampler0", atlas);
            shader.MODEL_VIEW_MATRIX.set(view.pose().last().pose());
            shader.PROJECTION_MATRIX.set(view.projection());
            shader.apply();
            shells.bind();
            if (compositeFog) drawFoggedSurface(shells);
            else shells.draw();
            if (showHalo) {
                // Apply additive light only after binding the opaque shader, preserving scene depth.
                RenderSystem.depthMask(false);
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
                try {
                    halo.bind();
                    halo.draw();
                } finally {
                    RenderSystem.depthMask(true);
                    RenderSystem.disableBlend();
                    RenderSystem.defaultBlendFunc();
                }
            }
        } finally {
            shader.clear();
            if (sampler >= 0) GL33.glBindSampler(0, sampler);
            VertexBuffer.unbind();
            SURFACE.clearRenderState();
        }
    }

    /** Fade just the closest surface into the sky already drawn by the shader pack. */
    static void drawFoggedSurface(VertexBuffer surface) {
        RenderSystem.colorMask(false, false, false, false);
        try {
            surface.draw();
        } finally {
            RenderSystem.colorMask(true, true, true, true);
        }
        RenderSystem.depthFunc(GL11.GL_EQUAL);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
        try {
            surface.draw();
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
        }
    }

    /** Even with a broken resource pack, moving collision surfaces must remain visible. */
    private static void drawSimple(StarLifterRenderer.WorldView view, Matrix4f heading, double tick) {
        SURFACE.setupRenderState();
        try {
            var base = new Matrix4f(view.pose().last().pose()).mul(heading);
            var pose = new Matrix4f();
            for (int i = 0; i < simpleLayers.length; i++) {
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
