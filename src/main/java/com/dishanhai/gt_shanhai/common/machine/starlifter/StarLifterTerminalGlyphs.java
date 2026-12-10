package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.integration.jei.RecipeButtonSvgMesh;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Map;

public final class StarLifterTerminalGlyphs {
    private static final Map<String, RecipeButtonSvgMesh.IconMesh> ICONS = new HashMap<>();

    private StarLifterTerminalGlyphs() {}

    static void draw(GuiGraphics graphics, String name, int x, int y, int side, int color) {
        draw(graphics, name, x, y, side, color, 0);
    }

    static void draw(GuiGraphics graphics, String name, int x, int y, int side, int color, float angle) {
        draw(graphics, name, x, y, side, side, color, angle);
    }

    static void draw(GuiGraphics graphics, String name, int x, int y, int width, int height, int color, float angle) {
        drawResource(graphics, "/assets/gt_shanhai/textures/gui/star_lifter/" + name + ".svg", x, y, width, height, color, angle);
    }

    /** Batch immutable bundled engineering glyphs through the same tessellator in both terminals. */
    public static void drawResource(GuiGraphics graphics, String path, int x, int y, int width, int height, int color, float angle) {
        var mesh = ICONS.computeIfAbsent(path, RecipeButtonSvgMesh::loadResource);
        var matrix = new Matrix4f(graphics.pose().last().pose()).translate(x, y, 0)
                .scale((float) width / RecipeButtonSvgMesh.VIEW_SIZE, (float) height / RecipeButtonSvgMesh.VIEW_SIZE, 1);
        if (angle != 0) {
            float center = RecipeButtonSvgMesh.VIEW_SIZE / 2f;
            matrix.translate(center, center, 0).rotateZ(angle).translate(-center, -center, 0);
        }
        var vertices = graphics.bufferSource().getBuffer(RenderType.gui());
        for (var quad : mesh.quads()) {
            vertex(vertices, matrix, quad.a(), color);
            vertex(vertices, matrix, quad.b(), color);
            vertex(vertices, matrix, quad.c(), color);
            vertex(vertices, matrix, quad.d(), color);
        }
    }

    private static void vertex(VertexConsumer buffer, Matrix4f matrix, RecipeButtonSvgMesh.Point point, int color) {
        buffer.vertex(matrix, point.x(), point.y(), 0)
                .color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).endVertex();
    }
}
