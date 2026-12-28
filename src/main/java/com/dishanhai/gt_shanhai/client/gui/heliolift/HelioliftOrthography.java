package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarShaderInput;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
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
import net.minecraftforge.client.event.RegisterShadersEvent;

import java.util.List;

import static org.lwjgl.opengl.GL32C.*;

/** Two local construction drawings per layout. A ray contains every part on it, including hidden ones. */
final class HelioliftOrthography {
    private static final String NAME = "heliolift_section";
    private static final ResourceLocation MAP = ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, NAME);
    private static ShaderInstance shader;
    private static boolean ready;

    private HelioliftOrthography() {}

    static void register(RegisterShadersEvent event) {
        ready = false;
        shader = null;
        HelioliftArt.register(event, NAME, DefaultVertexFormat.POSITION_COLOR_TEX, candidate -> {
            // Both use exactly one sampler2D, the same vertex layout and the two GUI matrices.
            if (StellarShaderInput.acceptsDraw(candidate) && HelioliftGlyphs.compatible(candidate.getId())) {
                shader = candidate;
            } else GTDishanhaiMod.LOGGER.warn("Incompatible Heliolift projection shader, keeping part counts");
        });
    }

    record Sheet(int side, int rows, float[] cells) {
        // Resolve layouts only when the atlas is needed. All three O layouts share a tier.
        private static final List<HelioliftLayout> LAYOUTS = List.of(
                HelioliftLayout.of(Tier.STANDARD), HelioliftLayout.of(Tier.AB), HelioliftLayout.of(Tier.O),
                HelioliftLayout.unified(), HelioliftLayout.expanded());

        private void include(int index, int depth, int material) {
            // R stores every material on the ray. G/B store the nearest face. A counts occupied cells.
            int offset = index * 4;
            cells[offset] = (int) cells[offset] | (1 << material);
            if (cells[offset + 3] == 0 || depth > cells[offset + 1]) {
                cells[offset + 1] = depth;
                cells[offset + 2] = material;
            }
            cells[offset + 3]++;
        }
    }

    static int row(HelioliftLayout layout) {
        return Sheet.LAYOUTS.indexOf(layout);
    }

    static Sheet sheet() {
        int side = 0;
        for (var layout : Sheet.LAYOUTS) {
            side = Math.max(side, Math.max(HelioliftMesh.width(layout), Math.max(layout.buildDepth(), layout.tier().height())));
        }
        int rows = Sheet.LAYOUTS.size();
        var sheet = new Sheet(side, rows, new float[2 * side * side * rows * 4]);
        for (var layout : Sheet.LAYOUTS) {
            int middle = side * row(layout) + side / 2;
            int size = HelioliftMesh.size(layout);
            for (int i = 0; i < size; i++) {
                int x = side / 2 + layout.x(i);
                int front = (middle - layout.y(i)) * 2 * side + x;
                int plan = (middle + layout.z(i)) * 2 * side + side + x;
                int material = HelioliftMesh.id(layout.material(i));
                sheet.include(front, layout.z(i), material);
                sheet.include(plan, layout.y(i), material);
            }
        }
        return sheet;
    }

    private static final class Drawings extends AbstractTexture {
        @Override public void load(ResourceManager manager) {
            // Built solely from the immutable layout. TextureManager retains this on resource reload.
        }
    }

    static void upload(int texture, Sheet sheet) {
        int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (var ignored = new TextureUnpack2D()) {
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            int width = 2 * sheet.side;
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, width, sheet.side * sheet.rows, 0,
                    GL_RGBA, GL_FLOAT, sheet.cells);
            if (glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH) != width) {
                throw new IllegalStateException("Could not upload Heliolift projections");
            }
        } finally {
            glBindTexture(GL_TEXTURE_2D, bound);
        }
    }

    private static void prepare() {
        var textures = Minecraft.getInstance().getTextureManager();
        if (!(textures.getTexture(MAP, null) instanceof Drawings)) {
            var drawings = new Drawings();
            try {
                upload(drawings.getId(), sheet());
                textures.register(MAP, drawings);
            } catch (RuntimeException failure) {
                drawings.releaseId();
                throw failure;
            }
        }
        ready = true;
    }

    static boolean draw(GuiGraphics g, int x, int y, int side, int pitch, HelioliftLayout layout, String part, boolean high) {
        if (shader == null) return false;
        if (!ready) {
            try {
                prepare();
            } catch (RuntimeException failure) {
                shader = null;
                GTDishanhaiMod.LOGGER.warn("Cannot prepare Heliolift projections, keeping part counts", failure);
                return false;
            }
        }
        int row = row(layout);
        if (row < 0) return false;
        int material = HelioliftMesh.id(part);
        for (int view = 0; view < 2; view++) {
            HelioliftInstrument.quad(g, Layer.TYPE, x + view * pitch, y, side, side, 1,
                    row, HelioliftMesh.width(layout), material, view | (high ? 2 : 0));
        }
        return true;
    }

    private static final class Layer extends RenderType {
        private static final RenderType TYPE = new Layer(create(NAME, DefaultVertexFormat.POSITION_COLOR_TEX,
                VertexFormat.Mode.QUADS, 256, false, false, CompositeState.builder()
                        .setShaderState(new ShaderStateShard(() -> shader))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(NO_DEPTH_TEST)
                        .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false)));

        private Layer(RenderType pass) {
            super(NAME, pass.format(), pass.mode(), pass.bufferSize(), false, false,
                    pass::setupRenderState, pass::clearRenderState);
        }

        @Override public void end(BufferBuilder buffer, VertexSorting sorting) {
            if (!buffer.building()) return;
            try (var ignored = new HelioliftGlyphs.BatchTexture()) {
                RenderSystem.setShaderTexture(0, MAP);
                super.end(buffer, sorting);
            }
        }
    }
}
