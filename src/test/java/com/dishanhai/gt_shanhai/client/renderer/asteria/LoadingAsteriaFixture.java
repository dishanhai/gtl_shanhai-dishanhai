package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Optional;

import static org.lwjgl.opengl.GL33C.GL_TEXTURE_BINDING_2D;
import static org.lwjgl.opengl.GL33C.glGetInteger;

/** Real body, flux and atlas in the isolated loading probe, without a world or a texture manager. */
public final class LoadingAsteriaFixture implements AutoCloseable {
    private final Field assets = vacant(AsteriaRenderer.class, "assets");
    private final Field shader = vacant(AsteriaRenderer.class, "shader");
    private final Field glow = vacant(AsteriaFlux.class, "glow");
    private final Method release = AsteriaRenderer.class.getDeclaredMethod("release");
    private ShaderInstance bodyShader, fluxShader;
    private DynamicTexture atlas;
    private boolean closed;

    public LoadingAsteriaFixture() throws Exception {
        RenderSystem.assertOnRenderThread();
        release.setAccessible(true);
        try (var pack = new PathPackResources("Loading Asteria probe", Path.of("."), true)) {
            ResourceProvider resources = id -> {
                var source = LoadingAsteriaFixture.class.getResource("/assets/" + id.getNamespace() + "/" + id.getPath());
                return source == null ? Optional.empty() : Optional.of(new Resource(pack, source::openStream));
            };
            var geometry = AsteriaAssets.load(resources);
            bodyShader = new ShaderInstance(resources, new ResourceLocation(GTDishanhaiMod.MOD_ID, "asteria"),
                    DefaultVertexFormat.POSITION);
            fluxShader = new ShaderInstance(resources, new ResourceLocation(GTDishanhaiMod.MOD_ID, "asteria_flux"),
                    DefaultVertexFormat.POSITION_COLOR_TEX);
            int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
            try (var input = resources.open(AsteriaAssets.asset("atlas.png"))) {
                atlas = new DynamicTexture(NativeImage.read(input));
            } finally {
                GlStateManager._bindTexture(previous);
            }
            assets.set(null, geometry);
            shader.set(null, bodyShader);
            glow.set(null, fluxShader);
        } catch (Exception | Error failure) {
            try {
                close();
            } catch (Exception cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    private static Field vacant(Class<?> owner, String name) throws ReflectiveOperationException {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        if (field.get(null) != null) throw new IllegalStateException("Already initialized: " + field);
        return field;
    }

    public int atlas() {
        if (closed) throw new IllegalStateException("Asteria fixture closed");
        return atlas.getId();
    }

    @Override public void close() throws ReflectiveOperationException {
        if (closed) return;
        closed = true;
        try (var texture = atlas; var body = bodyShader; var flux = fluxShader) {
            glow.set(null, null);
            shader.set(null, null);
            assets.set(null, null);
            release.invoke(null);
        }
    }
}
