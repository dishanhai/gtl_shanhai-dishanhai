package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumMiniatureBlockEntity;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import static com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumMiniaturePose.*;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class MillenniumMiniatureRenderer implements BlockEntityRenderer<MillenniumMiniatureBlockEntity> {
    private static DynamicTexture tiles;

    @SubscribeEvent
    public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(DShanhaiBlocks.MILLENNIUM_MINIATURE_ENTITY.get(),
                context -> new MillenniumMiniatureRenderer());
    }

    @Override
    public int getViewDistance() {
        return 32;
    }

    @Override
    public void render(MillenniumMiniatureBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        var level = entity.getLevel();
        if (level == null || entity.isRemoved()) return;
        boolean reduced = UiPreferences.configured().reducedMotion();
        double time = level.getGameTime() + (ShanhaiClientClock.frozen() ? 0. : partialTick);
        double tick = entity.animationTick(reduced ? 0 : time);
        var center = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose())
                .translate(.5f, BLOCK_HEIGHT, .5f);
        draw(center, RenderSystem.getProjectionMatrix(), BLOCK_SCALE, tick, reduced,
                MillenniumRenderer.SurfacePass.SOLID, RenderSystem.getShaderFogStart(), RenderSystem.getShaderFogEnd(),
                RenderSystem.getShaderFogShape().getIndex(), RenderSystem.getShaderFogColor());
    }

    static void drawDisplays(StarLifterRenderer.WorldView view, Matrix4f heading, double tick,
                             boolean reduced, MillenniumRenderer.SurfacePass pass) {
        for (int side = -1; side <= 1; side += 2) {
            var center = socket(view.pose().last().pose(), heading, side);
            if (!visible(center, view.projection())) continue;
            draw(center, view.projection(), SOCKET_SCALE, reduced ? 0 : tick, reduced, pass,
                    view.fogStart(), view.fogEnd(), view.fogShape(), view.fogColor());
        }
    }

    private static float distanceSquared(Matrix4f pose) {
        return pose.m30() * pose.m30() + pose.m31() * pose.m31() + pose.m32() * pose.m32();
    }

    private static void draw(Matrix4f center, Matrix4f projection, float scale, double tick, boolean reduced,
                             MillenniumRenderer.SurfacePass pass, float start, float end, int shape, float[] fog) {
        var pose = new PoseStack();
        pose.last().pose().set(modelView(center, scale, tick));
        var view = new StarLifterRenderer.WorldView(Vec3.ZERO, null, pose, new Matrix4f(projection).scale(scale),
                tick, false, start / scale, end / scale, shape, fog);
        // The display has its own key light, independent of weather and the accelerated world clock.
        var key = center.transformDirection(new Vector3f(-.45f, .82f, .36f)).normalize();
        if (tiles == null) tiles = makeTiles();
        MillenniumRenderer.drawModel(view, new Matrix4f(), tick, reduced, new Vector4f(key, .86f),
                false, Math.sqrt(distanceSquared(center)) / scale, pass, tiles.getId());
    }

    // The world atlas advances independently of the model clock. Pin the six source frames once
    // so paused exhibits also stop blinking. Motion and energy flow still use the original shaders.
    private static DynamicTexture makeTiles() {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var image = new NativeImage(16 * MillenniumMesh.MATERIALS.size(), 16, false);
        try {
            for (int i = 0; i < MillenniumMesh.MATERIALS.size(); i++) {
                String name = "block/millennium_" + MillenniumMesh.MATERIALS.get(i);
                var sprite = atlas.apply(new ResourceLocation(GTDishanhaiMod.MOD_ID, name));
                var data = sprite.contents();
                int frame = data.getUniqueFrames().findFirst().orElse(0);
                for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    image.setPixelRGBA(16 * i + x, y, sprite.getPixelRGBA(frame, x * data.width() / 16, y * data.height() / 16));
                }
            }
            return new DynamicTexture(image);
        } catch (RuntimeException error) {
            image.close();
            throw error;
        }
    }

    static void bindTiles(ShaderInstance shader) {
        int count = MillenniumMesh.MATERIALS.size();
        for (int i = 0; i < count; i++) {
            shader.safeGetUniform("Tile" + i).set((float) i / count, 0f, (i + 1f) / count, 1f);
        }
    }

    static void release() {
        if (tiles != null) tiles.close();
        tiles = null;
    }
}
