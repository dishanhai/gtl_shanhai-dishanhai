package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import static org.lwjgl.opengl.GL33.*;

/** 日月与板面查询图由球壳和星环共用。世界方向仅随视图变换，不跟随控制器或转子。 */
record MillenniumLight(Vector4f sun, Vector4f skyAxis, int moonPhase, MillenniumRain.Cycle rain, Matrix4f probe) {
    private static final ResourceLocation SUN = new ResourceLocation("minecraft", "textures/environment/sun.png");
    private static final ResourceLocation MOON = new ResourceLocation("minecraft", "textures/environment/moon_phases.png");
    private static int panels, facets;
    private static final MillenniumEnvironment ENVIRONMENT = new MillenniumEnvironment();

    MillenniumLight withProbe(StarLifterRenderer.WorldView view, Vec3 observer) {
        return new MillenniumLight(sun, skyAxis, moonPhase, rain,
                ENVIRONMENT.update(Minecraft.getInstance().level, view, observer));
    }

    static void resetProbe() {
        ENVIRONMENT.reset();
    }

    static MillenniumLight world(ClientLevel level, Matrix4f view, float partial) {
        boolean sky = level.dimensionType().hasSkyLight()
                && level.effects().skyType() == DimensionSpecialEffects.SkyType.NORMAL;
        return sky(view, level.getSunAngle(partial), sky, level.getRainLevel(partial),
                level.getThunderLevel(partial), level.getMoonPhase(), level.getMoonBrightness());
    }

    static MillenniumLight sky(Matrix4f view, float angle, boolean sky, float rain, float thunder,
                               int phase, float moonBrightness) {
        // LevelRenderer.renderSky rotates around Y by -90 degrees, then X by the day angle.
        float elevation = (float) Math.cos(angle);
        var direction = view.transformDirection(new Vector3f(-(float) Math.sin(angle), elevation, 0)).normalize();
        var discU = view.transformDirection(new Vector3f(0, 0, 1)).normalize();
        float transmission = sky ? (1f - rain) * (1f - .5f * thunder) : 0f;
        float day = Math.clamp(4f * elevation, 0f, 1f) * transmission;
        float moon = Math.clamp(-4f * elevation, 0f, 1f) * transmission * moonBrightness;
        return new MillenniumLight(new Vector4f(direction, day), new Vector4f(discU, moon), phase, null, null);
    }

    static MillenniumLight fixed(Vector4f key) {
        return new MillenniumLight(key, new Vector4f(0f), 0, null, null);
    }

    MillenniumLight withRain(MillenniumRain.Cycle cycle) {
        return cycle == null ? this : new MillenniumLight(sun, skyAxis, moonPhase, cycle, probe);
    }

    boolean extended() {
        // Match inWorld() in GLSL. Only the directionless fallback uses simplified materials.
        return sun.x * sun.x + sun.y * sun.y + sun.z * sun.z > .5f;
    }

    boolean worldSpace() {
        // An exhibit has a key light but uses scaled coordinates. Only a real sky carries the world axis.
        return extended() && skyAxis.lengthSquared() > .5f;
    }

    private static void wetness(ShaderInstance program, String name, Vector4f value) {
        var water = program.getUniform(name);
        if (water != null) {
            if (value == null) water.set(0f, 0f, 0f, 0f);
            else water.set(value.x, value.y, value.z, value.w);
        }
    }

    void bindEnvironment(ShaderInstance program, Matrix4f basis) {
        ENVIRONMENT.bind(program, worldSpace(), basis);
    }

    void bind(ShaderInstance program) {
        bindEnvironment(program, probe);
        program.safeGetUniform("WorldSun").set(sun.x, sun.y, sun.z, sun.w);
        wetness(program, "RainCycle", rain == null ? null : rain.shell());
        wetness(program, "RainRing", rain == null ? null : rain.ring());
        wetness(program, "RainInner", rain == null ? null : rain.inner());
        if (program.getUniform("SkyAxis") == null) return;
        program.safeGetUniform("SkyAxis").set(skyAxis.x, skyAxis.y, skyAxis.z, skyAxis.w);
        program.safeGetUniform("MoonPhase").set((float) moonPhase);
        // The two bodies are antipodal. At most one disc can be above the horizon.
        boolean visible = skyAxis.w > 0 || (sun.w > 0 && skyAxis.lengthSquared() > .5f);
        program.setSampler("CelestialMap", visible
                ? Minecraft.getInstance().getTextureManager().getTexture(skyAxis.w > 0 ? MOON : SUN) : null);
        if (extended() && panels == 0) panels = upload(false);
        program.setSampler("PanelMap", extended() ? panels : null);
    }

    void bindShells(ShaderInstance program) {
        bind(program);
        if (extended() && facets == 0) facets = upload(true);
        program.setSampler("FacetMap", extended() ? facets : null);
    }

    private static int upload(boolean geometry) {
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        int texture = GlStateManager._genTexture();
        boolean complete = false;
        try (var unpack = new TextureUnpack2D()) {
            RenderSystem.bindTexture(texture);
            if (geometry) {
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
                int size = MillenniumFacetMap.SIZE;
                var data = MillenniumFacetMap.pixels();
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, size, data.length / (4 * size), 0, GL_RGBA, GL_FLOAT, data);
            } else {
                int size = MillenniumPanelMap.SIZE;
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, size, size, 0, GL_RGBA, GL_UNSIGNED_BYTE,
                        MillenniumPanelMap.pixels());
                glGenerateMipmap(GL_TEXTURE_2D);
            }
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, geometry ? GL_NEAREST : GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, geometry ? GL_NEAREST : GL_LINEAR_MIPMAP_LINEAR);
            complete = true;
            return texture;
        } finally {
            RenderSystem.bindTexture(previous);
            if (!complete) GlStateManager._deleteTexture(texture);
        }
    }

    static void release() {
        ENVIRONMENT.release();
        if (panels != 0) GlStateManager._deleteTexture(panels);
        if (facets != 0) GlStateManager._deleteTexture(facets);
        panels = facets = 0;
    }
}
