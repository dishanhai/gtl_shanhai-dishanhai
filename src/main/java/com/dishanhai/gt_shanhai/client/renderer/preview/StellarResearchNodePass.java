package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.google.common.collect.ImmutableMap;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.ByteBuffer;

import static org.lwjgl.opengl.ARBInstancedArrays.glVertexAttribDivisorARB;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL31.glDrawArraysInstanced;
import static org.lwjgl.opengl.GL33.glVertexAttribDivisor;
import static org.lwjgl.system.MemoryUtil.*;

/** One SVG tile or overview mark per instance. The vertex shader generates the shared quad. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StellarResearchNodePass implements AutoCloseable {
    private static final int STRIDE = 4 * Float.BYTES + 4;
    // ShaderInstance binds names from VertexFormat. The VAO below defines the actual divisors and data types.
    private static final VertexFormat ATTRIBUTES = new VertexFormat(ImmutableMap.of(
            "InstanceGeometry", DefaultVertexFormat.ELEMENT_POSITION, "InstanceTint", DefaultVertexFormat.ELEMENT_COLOR));
    private static ShaderInstance shader;
    private final Matrix4f modelView = new Matrix4f();
    private ByteBuffer instances;
    private int vao, instanceBuffer;

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_research_nodes"),
                    ATTRIBUTES), ready -> shader = ready);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Unable to load the research node instance shader", failure);
        }
    }

    public boolean available() {
        var caps = GL.getCapabilities();
        return shader != null && (caps.OpenGL33 || caps.GL_ARB_instanced_arrays);
    }

    public void add(double x, double y, double extent, int tile, int tint) {
        if (instances == null) instances = memAlloc(256 * STRIDE);
        else if (instances.remaining() < STRIDE) instances = memRealloc(instances, instances.capacity() * 2);
        instances.putFloat((float) x).putFloat((float) y).putFloat((float) extent).putFloat(tile);
        instances.put((byte) (tint >> 16)).put((byte) (tint >> 8)).put((byte) tint).put((byte) (tint >>> 24));
    }

    public void draw(GuiGraphics graphics, int atlas) {
        if (instances == null || instances.position() == 0) return;
        graphics.flush();
        BufferUploader.reset();
        var active = shader;
        int count = instances.position() / STRIDE;
        boolean blend = glIsEnabled(GL_BLEND);
        int srcRgb = glGetInteger(GL_BLEND_SRC_RGB);
        int dstRgb = glGetInteger(GL_BLEND_DST_RGB);
        int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA);
        int dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        int previousBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        try (var profile = StarLifterProfile.begin("StarLifterUI.ResearchNodes", true)) {
            if (vao == 0) initialize();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, instanceBuffer);
            glBufferData(GL_ARRAY_BUFFER, instances.capacity(), GL_STREAM_DRAW);
            glBufferSubData(GL_ARRAY_BUFFER, 0, instances.flip());
            active.setSampler("Sampler0", atlas);
            active.MODEL_VIEW_MATRIX.set(modelView.set(RenderSystem.getModelViewMatrix()).mul(graphics.pose().last().pose()));
            active.PROJECTION_MATRIX.set(RenderSystem.getProjectionMatrix());
            active.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
            active.apply();
            // GUI batches can change this state independently of ShaderInstance's last blend mode.
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
            glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, count);
            StarLifterProfile.draw(profile, 1, count * 4, count * STRIDE);
        } finally {
            active.clear();
            glBindVertexArray(0);
            glBindBuffer(GL_ARRAY_BUFFER, previousBuffer);
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            if (!blend) RenderSystem.disableBlend();
            instances.clear();
        }
    }

    private void initialize() {
        vao = glGenVertexArrays();
        instanceBuffer = glGenBuffers();
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, instanceBuffer);
        glEnableVertexAttribArray(0);
        glVertexAttribPointer(0, 4, GL_FLOAT, false, STRIDE, 0);
        glEnableVertexAttribArray(1);
        glVertexAttribPointer(1, 4, GL_UNSIGNED_BYTE, true, STRIDE, 4L * Float.BYTES);
        for (int attribute = 0; attribute < 2; attribute++) {
            if (GL.getCapabilities().OpenGL33) glVertexAttribDivisor(attribute, 1);
            else glVertexAttribDivisorARB(attribute, 1);
        }
    }

    @Override
    public void close() {
        if (vao == 0 && instances == null) return;
        glDeleteVertexArrays(vao);
        glDeleteBuffers(instanceBuffer);
        memFree(instances);
        vao = instanceBuffer = 0;
        instances = null;
    }
}
