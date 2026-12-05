package com.dishanhai.gt_shanhai.client.renderer;

import com.mojang.blaze3d.shaders.BlendMode;
import com.mojang.blaze3d.systems.RenderSystem;

import static org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA;
import static org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
import static org.lwjgl.opengl.GL14.GL_FUNC_ADD;

public final class VanillaSkyBlend {
    private static final BlendMode OPAQUE = new BlendMode();
    // Both vanilla position_tex and position declare these factors in 1.20.1.
    private static final BlendMode SKY_SHADER = new BlendMode(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_FUNC_ADD);

    private VanillaSkyBlend() {}

    public static void prepareCelestialSprites() {
        // BlendMode only changes its cached declaration on an opacity transition.
        // Prime the cache before LevelRenderer supplies the additive sprite factors.
        OPAQUE.apply();
        SKY_SHADER.apply();
        RenderSystem.defaultBlendFunc();
    }
}
