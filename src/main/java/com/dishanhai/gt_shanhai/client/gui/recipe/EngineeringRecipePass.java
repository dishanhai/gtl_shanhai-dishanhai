package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarAtlasUpload;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL33.*;

/** One resident sky atlas and one full-resolution composite shared by engineering recipe surfaces. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class EngineeringRecipePass {
    private static final int SKY_SIZE = 1536;
    private static final ResourceLocation SHELL = new ResourceLocation(GTDishanhaiMod.MOD_ID, "dynamic/millennium_recipe_shell");
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final String[] MASKS = {"MaskA", "MaskB"};
    private static ShaderInstance shader;
    private static TextureTarget sky;
    private static boolean baked;
    private static int queryStart, queryEnd, waitFrames, cadence;
    private static float targetQuality = 1, quality = 1;
    private static double averageGpu = .7;

    private EngineeringRecipePass() {}

    @SubscribeEvent
    public static void prepareShell(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new SimplePreparableReloadListener<int[]>() {
            @Override protected int[] prepare(ResourceManager resources, ProfilerFiller profiler) {
                byte[] rgba = MillenniumRecipeAtlas.bake();
                int[] argb = new int[rgba.length / 4];
                for (int i = 0, p = 0; i < argb.length; i++, p += 4) {
                    argb[i] = (rgba[p + 3] << 24) | ((rgba[p] & 255) << 16)
                            | ((rgba[p + 1] & 255) << 8) | (rgba[p + 2] & 255);
                }
                return argb;
            }

            @Override protected void apply(int[] argb, ResourceManager resources, ProfilerFiller profiler) {
                int size = MillenniumRecipeAtlas.SIZE;
                StellarAtlasUpload.register(Minecraft.getInstance().getTextureManager(), SHELL, size, size, argb);
            }
        });
    }

    public static void drawPrimordial(GuiGraphics graphics, int x, int y, int width, int height,
                                     RecipeSceneMotion motion, float centerX, float centerY) {
        draw(graphics, x, y, width, height, motion, centerX, centerY, null, null, true,
                "Primordial.Engineering");
    }

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        baked = false;
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "engineering_recipe"),
                    DefaultVertexFormat.POSITION_TEX), ready -> shader = ready);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Unable to load the engineering recipe shader", failure);
        }
    }

    static void draw(GuiGraphics graphics, int x, int y, int width, int height, RecipeSceneMotion motion,
                     float centerX, float centerY, Rect2i firstMask, Rect2i secondMask, boolean page, String stage) {
        if (width <= 0 || height <= 0) return;
        if (shader == null) {
            graphics.fill(x, y, x + width, y + height, motion.getSceneIds()[0] == 4 ? 0xff100e0c : 0xff090e1c);
            return;
        }
        boolean depth = glIsEnabled(GL_DEPTH_TEST);
        graphics.flush();
        var previous = RenderSystem.getShader();
        try (var profile = StarLifterProfile.begin(stage, true)) {
            RenderSystem.disableDepthTest();
            RenderSystem.setShader(EngineeringRecipePass::shader);
            var weights = motion.getWeights();
            var ids = motion.getSceneIds();
            boolean chart = false;
            for (int i = 0; i < ids.length; i++) {
                if (weights[i] <= .001f || ids[i] < 0 || ids[i] == 4) continue;
                chart |= EngineeringRecipeTheme.isMillennium(ids[i]);
                if (!baked) bake();
            }
            shader.setSampler("Shell", chart ? Minecraft.getInstance().getTextureManager().getTexture(SHELL).getId() : 0);
            shader.safeGetUniform("Bake").set(0);
            shader.safeGetUniform("SceneIds").set(ids[0], ids[1], ids[2], ids[3]);
            shader.safeGetUniform("Themes").set(weights[0], weights[1], weights[2], weights[3]);
            shader.safeGetUniform("Scene").set((float) width / height, (float) motion.getPhase(), motion.load(), quality);
            shader.safeGetUniform("Reveal").set(motion.sky(), motion.coordinates(), motion.structure(), motion.pulse());
            shader.safeGetUniform("PrimordialBoot").set(motion.bootProgress());
            shader.safeGetUniform("Camera").set(motion.getPointerX() * .024f, motion.getPointerY() * .018f, centerX, centerY);
            mask(0, firstMask, width, height);
            mask(1, secondMask, width, height);
            boolean timed = page && beginTiming();
            try {
                quad(graphics.pose().last().pose(), x, y, width, height);
                StarLifterProfile.draw(profile, 1, 4, 0);
            } finally {
                if (timed) glQueryCounter(queryEnd, GL_TIMESTAMP);
            }
        } finally {
            RenderSystem.setShader(() -> previous);
            if (depth) RenderSystem.enableDepthTest();
        }
    }

    private static ShaderInstance shader() { return shader; }

    private static void mask(int index, Rect2i rect, int width, int height) {
        var uniform = shader.safeGetUniform(MASKS[index]);
        if (rect == null) uniform.set(0f, 0f, 0f, 0f);
        else uniform.set(rect.getX() / (float) width, rect.getY() / (float) height,
                (rect.getX() + rect.getWidth()) / (float) width, (rect.getY() + rect.getHeight()) / (float) height);
    }

    private static void bake() {
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        try (var stack = MemoryStack.stackPush()) {
            var viewport = stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            if (scissor) glDisable(GL_SCISSOR_TEST);
            try {
                if (sky == null) {
                    sky = new TextureTarget(SKY_SIZE, SKY_SIZE, false, Minecraft.ON_OSX);
                    sky.setFilterMode(GL_LINEAR);
                }
                sky.bindWrite(true);
                // Bind a separate sampler during the bake, including after a resource reload.
                shader.setSampler("Sky", 0);
                shader.safeGetUniform("Bake").set(1);
                quad(IDENTITY, 0, 0, 1, 1);
                shader.setSampler("Sky", sky.getColorTextureId());
                baked = true;
            } finally {
                glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
                RenderSystem.viewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
                if (scissor) glEnable(GL_SCISSOR_TEST);
            }
        }
    }

    private static boolean beginTiming() {
        if (waitFrames > 0 && ++waitFrames > 3 && glGetQueryObjecti(queryEnd, GL_QUERY_RESULT_AVAILABLE) != 0) {
            double ms = (glGetQueryObjectui64(queryEnd, GL_QUERY_RESULT)
                    - glGetQueryObjectui64(queryStart, GL_QUERY_RESULT)) * 1e-6;
            averageGpu += (ms - averageGpu) * .30;
            if (averageGpu > 1.40) targetQuality = Math.max(0, targetQuality - .20f);
            if (averageGpu < .75) targetQuality = Math.min(1, targetQuality + .08f);
            waitFrames = 0;
        }
        quality += (targetQuality - quality) * .08f;
        if (quality < .005f) quality = 0;
        if (waitFrames != 0 || ++cadence % 12 != 1) return false;
        var capabilities = GL.getCapabilities();
        if (!capabilities.OpenGL33 && !capabilities.GL_ARB_timer_query) return false;
        if (queryStart == 0) {
            queryStart = glGenQueries();
            queryEnd = glGenQueries();
        }
        glQueryCounter(queryStart, GL_TIMESTAMP);
        waitFrames = 1;
        return true;
    }

    private static void quad(Matrix4f matrix, int x, int y, int width, int height) {
        var quad = Tesselator.getInstance().getBuilder();
        quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.vertex(matrix, x, y + height, 0).uv(0, 1).endVertex();
        quad.vertex(matrix, x + width, y + height, 0).uv(1, 1).endVertex();
        quad.vertex(matrix, x + width, y, 0).uv(1, 0).endVertex();
        quad.vertex(matrix, x, y, 0).uv(0, 0).endVertex();
        BufferUploader.drawWithShader(quad.end());
    }
}
