package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.mojang.blaze3d.shaders.Uniform;
import net.minecraft.client.renderer.ShaderInstance;

import static org.lwjgl.opengl.GL31C.*;

/** The JSON allocates storage while the linked program determines what is actually read.
 * Check both on reload, before a terminal can be the first screen to draw an incompatible pack. */
public enum StellarShaderInput {
    INT(Uniform.UT_INT1, 1, GL_INT),
    FLOAT(Uniform.UT_FLOAT1, 1, GL_FLOAT),
    VEC2(Uniform.UT_FLOAT2, 2, GL_FLOAT_VEC2),
    VEC3(Uniform.UT_FLOAT3, 3, GL_FLOAT_VEC3),
    VEC4(Uniform.UT_FLOAT4, 4, GL_FLOAT_VEC4),
    MAT3(Uniform.UT_MAT3, 9, GL_FLOAT_MAT3),
    MAT4(Uniform.UT_MAT4, 16, GL_FLOAT_MAT4);

    private final int type, count, glType;

    StellarShaderInput(int type, int count, int glType) {
        this.type = type;
        this.count = count;
        this.glType = glType;
    }

    public boolean required(ShaderInstance program, String... names) {
        return check(program, false, names);
    }

    boolean optional(ShaderInstance program, String... names) {
        return check(program, true, names);
    }

    private boolean check(ShaderInstance program, boolean optional, String[] names) {
        int id = program.getId();
        for (String name : names) {
            Uniform parameter = program.getUniform(name);
            if (parameter == null && optional) continue;
            if (parameter == null || parameter.getType() != type || parameter.getCount() != count) return false;
            int index = glGetUniformIndices(id, name);
            if (index == GL_INVALID_INDEX || glGetActiveUniformsi(id, index, GL_UNIFORM_TYPE) != glType
                    || glGetActiveUniformsi(id, index, GL_UNIFORM_SIZE) != 1) return false;
        }
        return true;
    }

    /** VertexBuffer fills these by name even when a resource pack added them to a custom program. */
    public static boolean acceptsDraw(ShaderInstance program) {
        return glGetProgrami(program.getId(), GL_LINK_STATUS) != GL_FALSE
                && MAT4.required(program, "ModelViewMat", "ProjMat")
                && MAT4.optional(program, "TextureMat")
                && MAT3.optional(program, "IViewRotMat")
                && VEC4.optional(program, "ColorModulator", "FogColor")
                && VEC3.optional(program, "Light0_Direction", "Light1_Direction", "ChunkOffset")
                && VEC2.optional(program, "ScreenSize")
                && FLOAT.optional(program, "GlintAlpha", "FogStart", "FogEnd", "LineWidth", "GameTime")
                && INT.optional(program, "FogShape");
    }
}
