package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.opengl.ARBInstancedArrays.glVertexAttribDivisorARB;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.glEnableVertexAttribArray;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL31.glDrawArraysInstanced;
import static org.lwjgl.opengl.GL33.glVertexAttribDivisor;

/** Depth-tested finish on actual stationary blocks. The chunk model still owns depth and the base texture. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class MillenniumScaffold {
    private static final Map<BlockPos, MillenniumScaffold> SITES = new HashMap<>();
    private static ShaderInstance shader;
    private static IntBuffer staging;
    private final MillenniumScaffoldCells cells;
    private int vao, buffer;

    private MillenniumScaffold(MillenniumWorld.Installation site) {
        cells = new MillenniumScaffoldCells(site);
    }

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_scaffold"),
                    DefaultVertexFormat.POSITION), program -> shader = program);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Millennium construction shader unavailable, keeping original blocks", error);
        }
    }

    public static void blockChanged(ClientLevel level, BlockPos pos) {
        if (!SITES.isEmpty() && level == Minecraft.getInstance().level) invalidate(ChunkPos.asLong(pos));
    }

    @SubscribeEvent
    public static void load(ChunkEvent.Load event) { chunkChanged(event); }

    @SubscribeEvent
    public static void unload(ChunkEvent.Unload event) { chunkChanged(event); }

    private static void chunkChanged(ChunkEvent event) {
        if (event.getLevel() instanceof ClientLevel level && level == Minecraft.getInstance().level) {
            invalidate(event.getChunk().getPos().toLong());
        }
    }

    private static void invalidate(long column) {
        for (var site : SITES.values()) site.cells.invalidate(column);
    }

    static void forget(BlockPos controller) {
        var removed = SITES.remove(controller);
        if (removed != null) removed.close();
    }

    static void release() {
        for (var site : SITES.values()) site.close();
        SITES.clear();
        staging = null;
    }

    private void close() {
        if (vao == 0) return;
        glDeleteVertexArrays(vao);
        glDeleteBuffers(buffer);
    }

    static float sweep(MillenniumWork work, double tick, boolean reduced) {
        return work.building() && work.running() && !reduced ? (float) ((tick % 80.) / 80.) : 0f;
    }

    static void draw(StarLifterRenderer.WorldView view, MillenniumWorld.Installation site, boolean reduced) {
        var level = Minecraft.getInstance().level;
        if (shader == null || level == null || site.work().grade() >= 4) return;
        var caps = GL.getCapabilities();
        if (!caps.OpenGL33 && !caps.GL_ARB_instanced_arrays) return;
        var batch = SITES.get(site.controller());
        if (batch == null) {
            batch = new MillenniumScaffold(site);
            SITES.put(site.controller(), batch);
        }
        boolean changed = batch.cells.update(level);
        if (batch.cells.count() == 0) return;
        try (var profile = StarLifterProfile.begin("Millennium.Scaffold", true)) {
            BufferUploader.reset();
            if (changed) batch.upload();
            var work = site.work();
            shader.MODEL_VIEW_MATRIX.set(view.pose().last().pose());
            shader.PROJECTION_MATRIX.set(view.projection());
            shader.safeGetUniform("Assembly").set(sweep(work, MillenniumRenderer.geometryTick(view, site), reduced),
                    work.building() && work.running() && !reduced ? 1f : 0f,
                    work.building() && work.state().equals("material") ? 1f : 0f, work.forming());
            shader.safeGetUniform("Fade").set(view.fogStart(), view.fogEnd());
            shader.apply();
            try {
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL_LEQUAL);
                RenderSystem.depthMask(false);
                RenderSystem.enableCull();
                RenderSystem.enablePolygonOffset();
                RenderSystem.polygonOffset(-1f, -1f);
                RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ZERO, GL_ONE);
                glBindVertexArray(batch.vao);
                glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 14, batch.cells.count());
                StarLifterProfile.draw(profile, 1, 14 * batch.cells.count(), changed ? 4 * batch.cells.count() : 0);
            } finally {
                glBindVertexArray(0);
                shader.clear();
                RenderSystem.polygonOffset(0f, 0f);
                RenderSystem.disablePolygonOffset();
                RenderSystem.depthMask(true);
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableBlend();
            }
        }
    }

    // One packed integer per matching block, including its material. No per-frame mesh uploads.
    private void upload() {
        if (staging == null || staging.capacity() < cells.capacity()) staging = BufferUtils.createIntBuffer(cells.capacity());
        int previous = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        try {
            if (vao == 0) {
                vao = glGenVertexArrays();
                buffer = glGenBuffers();
                glBindVertexArray(vao);
                glBindBuffer(GL_ARRAY_BUFFER, buffer);
                glEnableVertexAttribArray(0);
                glVertexAttribIPointer(0, 1, GL_UNSIGNED_INT, Integer.BYTES, 0L);
                if (GL.getCapabilities().OpenGL33) glVertexAttribDivisor(0, 1);
                else glVertexAttribDivisorARB(0, 1);
            } else {
                glBindBuffer(GL_ARRAY_BUFFER, buffer);
            }
            glBufferData(GL_ARRAY_BUFFER, cells.write(staging), GL_DYNAMIC_DRAW);
        } finally {
            glBindVertexArray(0);
            glBindBuffer(GL_ARRAY_BUFFER, previous);
        }
    }
}
