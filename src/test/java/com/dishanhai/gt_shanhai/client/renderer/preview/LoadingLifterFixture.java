package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraftforge.client.event.RegisterShadersEvent;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Optional;
import java.util.function.Consumer;

import static org.lwjgl.opengl.GL33C.glFinish;

/** Owns the game shaders and shared meshes for one loading probe's OpenGL context. */
public final class LoadingLifterFixture implements AutoCloseable {
    private final ArrayList<Pair<ShaderInstance, Consumer<ShaderInstance>>> shaders = new ArrayList<>();
    private final VertexBuffer[] rings;
    private final StarLifterLoadingRenderer.Assets assets;
    private DynamicTexture atlas, sprites;
    private VertexBuffer sphere;

    public LoadingLifterFixture() throws IOException {
        VanillaTestBootstrap.initialize();
        var config = CommentedConfig.inMemory();
        ShanhaiUiClientConfig.SPEC.correct(config);
        ShanhaiUiClientConfig.SPEC.setConfig(config);
        rings = new VertexBuffer[StarLifterGeometry.RINGS.size()];
        try (var pack = new PathPackResources("Loading Star Lifter probe", Path.of("."), true)) {
            ResourceProvider resources = id -> {
                var source = LoadingLifterFixture.class.getResource("/assets/" + id.getNamespace() + "/" + id.getPath());
                return source == null ? Optional.empty() : Optional.of(new Resource(pack, source::openStream));
            };
            var event = new RegisterShadersEvent(resources, shaders);
            StarLifterEffects.registerShader(event);
            int beforeRig = shaders.size();
            StarLifterRig.register(event);
            if (shaders.size() == beforeRig) throw new IOException("Star Lifter rig shader unavailable");
            StarLifterStreams.register(event);
            StarLifterTerminalPreview.register(event);
            shaders.forEach(entry -> entry.getSecond().accept(entry.getFirst()));
            if (!StarLifterEffects.hasPlasma() || !StarLifterStreams.available()
                    || StarLifterTerminalPreview.materialShader() == null) {
                throw new IOException("Star Lifter plasma, streams or material shader unavailable");
            }
            atlas = StarLifterMaterialGpuProbe.atlas();
            sprites = StarLifterMaterialGpuProbe.sprites();
            sphere = StarLifterEffects.bakeSurface();
            for (int i = 0; i < rings.length; i++) rings[i] = StellarSpectrumGpuProbe.mesh(i);
            StarLifterTerminalPreview.fixedMesh();
            RenderSystem.setShaderFogStart(1_000_000f);
            RenderSystem.setShaderFogEnd(2_000_000f);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            assets = new StarLifterLoadingRenderer.Assets(atlas.getId(), sprites.getId(), sphere, rings);
        } catch (IOException | RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    public StarLifterLoadingRenderer.Assets assets() {
        return assets;
    }

    @Override public void close() {
        glFinish();
        for (var ring : rings) if (ring != null) ring.close();
        if (sphere != null) sphere.close();
        if (sprites != null) sprites.close();
        if (atlas != null) atlas.close();
        for (int i = 0; i < 4; i++) StarLifterProfile.startFrame();
        StarLifterProfile.finish();
        StarLifterTerminalPreview.release();
        StarLifterMaterialRender.release();
        StarLifterRig.release();
        StarLifterStreams.release();
        StarLifterEffects.release();
        shaders.forEach(entry -> entry.getFirst().close());
    }
}
