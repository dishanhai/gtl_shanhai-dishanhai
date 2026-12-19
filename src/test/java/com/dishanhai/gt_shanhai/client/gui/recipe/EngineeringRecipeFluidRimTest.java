package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class EngineeringRecipeFluidRimTest {
    @Test void assemblyLineTanksLeaveTheWholeSpriteClearEvenIfTheRimDrawsLast() {
        // Both assembly templates place four 18x18 tanks at x=93, starting at y=4.
        for (int row = 0; row < 4; row++) {
            for (boolean output : new boolean[]{false, true}) {
                for (float rail : new float[]{2.5f, 5.5f}) checkRim(93, 4 + row * 18, output, rail);
            }
        }
    }

    private static void checkRim(int x, int y, boolean output, float rail) {
        record Point(float x, float y) {}
        var points = new ArrayList<Point>();
        var vertices = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (method.getName().equals("vertex")) points.add(new Point((float) args[1], (float) args[2]));
                    return proxy;
                });
        EngineeringRecipeCard.fluidRim(vertices, new Matrix4f(), x, y, 18, 18, output, rail, 0xff52d8e2);
        assertEquals(0, points.size() % 4);
        int sides = 0;
        for (int i = 0; i < points.size(); i += 4) {
            var quad = points.subList(i, i + 4);
            assertTrue(quad.stream().allMatch(p -> p.x >= x && p.x <= x + 18 && p.y >= y && p.y <= y + 18));
            if (quad.stream().allMatch(p -> p.x <= x + 1)) sides |= 1;
            else if (quad.stream().allMatch(p -> p.x >= x + 17)) sides |= 2;
            else if (quad.stream().allMatch(p -> p.y <= y + 1)) sides |= 4;
            else if (quad.stream().allMatch(p -> p.y >= y + 17)) sides |= 8;
            else fail("Buffered quad overlaps the 16x16 fluid sprite: " + quad);
        }
        assertEquals(15, sides);
    }
}
