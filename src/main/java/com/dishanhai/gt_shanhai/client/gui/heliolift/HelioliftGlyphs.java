package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarShaderInput;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalGlyphs;
import com.dishanhai.gt_shanhai.integration.jei.RecipeButtonSvgMesh;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static com.dishanhai.gt_shanhai.integration.jei.RecipeButtonSvgMesh.VIEW_SIZE;
import static org.lwjgl.opengl.GL32C.*;

/** One GUI quad per symbol. The texture stores exact stroke endpoints, independent of GUI scale. */
final class HelioliftGlyphs {
    private static final String NAME = "heliolift_glyph";
    private static final Map<String, Glyph> GLYPHS = glyphs();
    private static ShaderInstance shader;

    private HelioliftGlyphs() {}

    private record Glyph(int row, String path, float radius, float[] lines) {}

    private static Map<String, Glyph> glyphs() {
        var result = new HashMap<String, Glyph>();
        for (String name : new String[]{"overview", "link", "layers", "star", "knowledge", "navigation",
                "status_orbit", "fit", "play", "pause", "render", "reset", "close", "workbench_panels",
                "diagnostic", "ring", "immersion", "chart", "fullscreen", "restore", "locate", "orthographic",
                "archive", "mode"}) {
            String path = "/assets/gt_shanhai/textures/gui/star_lifter/" + name + ".svg";
            try {
                result.put(name, stroke(result.size(), path));
            } catch (RuntimeException failure) {
                GTDishanhaiMod.LOGGER.warn("Unavailable Heliolift symbol {}", path, failure);
            }
        }
        float a = 10f / 3, b = VIEW_SIZE - a;
        result.put("plus", new Glyph(result.size(), null, 2f / 3, new float[]{a, 8, b, 8, 8, a, 8, b}));
        result.put("minus", new Glyph(result.size(), null, 2f / 3, new float[]{a, 8, b, 8}));
        float left = 8f / 3, right = VIEW_SIZE - left;
        result.put("previous", new Glyph(result.size(), null, 1.7f / 3,
                new float[]{left, 8, right, 8, left, 8, left + 4, 4, left, 8, left + 4, 12}));
        result.put("next", new Glyph(result.size(), null, 1.7f / 3,
                new float[]{left, 8, right, 8, right, 8, right - 4, 4, right, 8, right - 4, 12}));
        return Map.copyOf(result);
    }

    private static Glyph stroke(int row, String path) {
        var mesh = RecipeButtonSvgMesh.loadResource(path);
        float[] lines = new float[mesh.quads().size() * 4];
        int n = 0;
        float radius = 0;
        for (var q : mesh.quads()) {
            // The shared tessellator repeats A at D for cap triangles. The remaining quads
            // contain a and b across one endpoint, c and d across the other.
            if (q.a().equals(q.d())) continue;
            if (n == 0) radius = .5f * (float) Math.hypot(q.a().x() - q.b().x(), q.a().y() - q.b().y());
            lines[n++] = (q.a().x() + q.b().x()) * .5f;
            lines[n++] = (q.a().y() + q.b().y()) * .5f;
            lines[n++] = (q.c().x() + q.d().x()) * .5f;
            lines[n++] = (q.c().y() + q.d().y()) * .5f;
        }
        if (n == 0) throw new IllegalArgumentException("No stroke segments in " + path);
        return new Glyph(row, path, radius, Arrays.copyOf(lines, n));
    }

    record Table(int width, int height, float[] data) {}

    static Table table() {
        int width = 1 + GLYPHS.values().stream().mapToInt(g -> g.lines.length / 4).max().orElseThrow();
        float[] data = new float[width * GLYPHS.size() * 4];
        for (var glyph : GLYPHS.values()) {
            int start = 4 * width * glyph.row;
            data[start] = glyph.lines.length / 4;
            data[start + 1] = glyph.radius;
            System.arraycopy(glyph.lines, 0, data, start + 4, glyph.lines.length);
        }
        return new Table(width, GLYPHS.size(), data);
    }

    static void register(RegisterShadersEvent event) {
        shader = null;
        // A pack can leave the GLSL uniform intact but remove the binding from the JSON.
        var json = ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "shaders/core/" + NAME + ".json");
        try (var reader = event.getResourceProvider().openAsReader(json)) {
            var samplers = GsonHelper.getAsJsonArray(GsonHelper.parse(reader), "samplers");
            if (samplers.size() != 1 || !"Sampler0".equals(GsonHelper.getAsString(samplers.get(0).getAsJsonObject(), "name"))) {
                throw new IOException("Expected a single Sampler0");
            }
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Invalid Heliolift glyph sampler, using outline meshes", failure);
            return;
        }
        HelioliftArt.register(event, NAME, DefaultVertexFormat.POSITION_COLOR_TEX, HelioliftGlyphs::accept);
    }

    static boolean compatible(int id) {
        if (glGetProgrami(id, GL_LINK_STATUS) == GL_FALSE) return false;
        int sampler = glGetUniformIndices(id, "Sampler0");
        return sampler != GL_INVALID_INDEX
                && glGetActiveUniformsi(id, sampler, GL_UNIFORM_TYPE) == GL_SAMPLER_2D
                && glGetActiveUniformsi(id, sampler, GL_UNIFORM_SIZE) == 1
                && glGetAttribLocation(id, "Position") == 0 && glGetAttribLocation(id, "Color") == 1
                && glGetAttribLocation(id, "UV0") == 2;
    }

    private static void accept(ShaderInstance candidate) {
        try {
            if (!compatible(candidate.getId()) || !StellarShaderInput.acceptsDraw(candidate)) {
                GTDishanhaiMod.LOGGER.warn("Incompatible Heliolift glyph shader, using outline meshes");
                return;
            }
            var textures = Minecraft.getInstance().getTextureManager();
            if (!(textures.getTexture(Layer.STROKES, null) instanceof Lines)) {
                var lines = new Lines();
                try {
                    upload(lines.getId());
                    textures.register(Layer.STROKES, lines);
                } catch (RuntimeException failure) {
                    lines.releaseId();
                    throw failure;
                }
            }
            shader = candidate;
        } catch (RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Cannot prepare Heliolift glyphs, using outline meshes", failure);
        }
    }

    private static final class Lines extends AbstractTexture {
        @Override
        public void load(ResourceManager manager) {
            // Only built-in outlines feed this texture. TextureManager retains it on resource reload.
        }
    }

    static void upload(int texture) {
        var table = table();
        int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (var ignored = new TextureUnpack2D()) {
            glBindTexture(GL_TEXTURE_2D, texture);
            // Keep the single level complete even under a caller's mipmapped sampler.
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, table.width, table.height, 0, GL_RGBA, GL_FLOAT, table.data);
            if (glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH) != table.width) {
                throw new IllegalStateException("Could not upload Heliolift strokes");
            }
        } finally {
            glBindTexture(GL_TEXTURE_2D, bound);
        }
    }

    // ShaderInstance.clear unbinds the real texture. The shader slot is a separate Forge value.
    static final class BatchTexture implements AutoCloseable {
        private final int active = GlStateManager._getActiveTexture();
        private final int slot = RenderSystem.getShaderTexture(0);
        private final int bound;

        BatchTexture() {
            RenderSystem.activeTexture(GL_TEXTURE0);
            bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        }

        @Override public void close() {
            RenderSystem.activeTexture(GL_TEXTURE0);
            RenderSystem.bindTexture(bound);
            RenderSystem.setShaderTexture(0, slot);
            RenderSystem.activeTexture(active);
        }
    }

    private static final class Layer extends RenderType {
        private static final ResourceLocation STROKES = ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, NAME);
        private static final RenderType TYPE = new Layer(create(NAME, DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS, 2048, false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(NO_DEPTH_TEST)
                        .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false)));

        private Layer(RenderType pass) {
            super(NAME, pass.format(), pass.mode(), pass.bufferSize(), false, false,
                    pass::setupRenderState, pass::clearRenderState);
        }

        @Override
        public void end(BufferBuilder buffer, VertexSorting sorting) {
            if (!buffer.building()) return;
            // Capture once at submission. RenderType.end skips its clear callback on failure.
            try (var ignored = new BatchTexture()) {
                RenderSystem.setShaderTexture(0, STROKES);
                super.end(buffer, sorting);
            }
        }
    }

    static boolean draw(GuiGraphics g, String name, int x, int y, int size, int argb) {
        var glyph = GLYPHS.get(name);
        if (glyph == null) return false;
        if (size <= 0 || (argb >>> 24) == 0) return true;
        if (shader == null) {
            if (glyph.path != null) {
                StarLifterTerminalGlyphs.drawResource(g, glyph.path, x, y, size, size, argb, 0);
            } else {
                drawSign(g, glyph, x, y, size, argb);
            }
            return true;
        }
        var m = g.pose().last().pose();
        var out = g.bufferSource().getBuffer(Layer.TYPE);
        float u = glyph.row * (2f * VIEW_SIZE);
        out.vertex(m, x, y, 0).color(argb).uv(u, 0).endVertex();
        out.vertex(m, x, y + size, 0).color(argb).uv(u, VIEW_SIZE).endVertex();
        out.vertex(m, x + size, y + size, 0).color(argb).uv(u + VIEW_SIZE, VIEW_SIZE).endVertex();
        out.vertex(m, x + size, y, 0).color(argb).uv(u + VIEW_SIZE, 0).endVertex();
        return true;
    }

    private static void drawSign(GuiGraphics g, Glyph glyph, int x, int y, int size, int argb) {
        float scale = (float) size / VIEW_SIZE;
        var m = new Matrix4f(g.pose().last().pose()).translate(x, y, 0).scale(scale, scale, 1);
        var out = g.bufferSource().getBuffer(RenderType.gui());
        float[] lines = glyph.lines;
        for (int i = 0; i < lines.length; i += 4) {
            float ax = lines[i], ay = lines[i + 1], bx = lines[i + 2], by = lines[i + 3];
            float k = glyph.radius / (float) Math.hypot(bx - ax, by - ay);
            float nx = (ay - by) * k, ny = (bx - ax) * k;
            out.vertex(m, ax - nx, ay - ny, 0).color(argb).endVertex();
            out.vertex(m, ax + nx, ay + ny, 0).color(argb).endVertex();
            out.vertex(m, bx + nx, by + ny, 0).color(argb).endVertex();
            out.vertex(m, bx - nx, by - ny, 0).color(argb).endVertex();
        }
    }
}
