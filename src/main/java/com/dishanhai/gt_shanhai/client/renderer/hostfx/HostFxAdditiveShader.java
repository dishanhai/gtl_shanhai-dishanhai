package com.dishanhai.gt_shanhai.client.renderer.hostfx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

import java.io.IOException;

import static org.lwjgl.opengl.GL11.GL_ONE;
import static org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL14.GL_FUNC_ADD;

final class HostFxAdditiveShader extends ShaderInstance {
    HostFxAdditiveShader(ResourceProvider resources, ResourceLocation id, VertexFormat format) throws IOException {
        super(resources, id, format);
    }

    @Override
    public void apply() {
        // Keep the JSON blend mode equal to vanilla position_tex. Caching a different
        // translucent mode can make vanilla overwrite the sun and moon's additive blend.
        super.apply();
        RenderSystem.enableBlend();
        RenderSystem.blendEquation(GL_FUNC_ADD);
        RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE, GL_SRC_ALPHA, GL_ONE);
    }
}
