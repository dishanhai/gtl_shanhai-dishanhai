package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeScene.IdentityPlacement;
import com.gregtechceu.gtceu.api.GTValues;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaRecipeThemeTest {
    @Test void bothAsteriaCategoriesUseDeviceIdentityAndKeepTheGtReadings() {
        var device = Component.translatable("block.gt_shanhai.asteria");
        for (String mode : new String[]{"mining", "collection"}) {
            int scene = mode.equals("mining") ? 10 : 11;
            var id = new ResourceLocation("gtceu", "asteria_" + mode);
            var category = Component.translatable("gtceu.asteria_" + mode);
            var theme = EngineeringRecipeTheme.asteria(scene, id);
            assertTrue(theme.asteria());
            assertEquals("asteria/ring", theme.symbol());
            assertTrue(theme.customProgress());
            assertFalse(theme.millennium());
            assertFalse(EngineeringRecipeTheme.isMillennium(scene));
            assertSame(theme, theme.model(true));
            assertNull(theme.brand());
            assertEquals(id.toString(), theme.archive());
            assertArrayEquals(new Component[]{device, category}, EngineeringRecipeScene.identityLines(theme, false));
            assertArrayEquals(new Component[]{device.copy().append(" · ").append(category)},
                    EngineeringRecipeScene.identityLines(theme, true));
            assertTrue(EngineeringRecipeScene.identityTooltip(theme).getString().contains(id.toString()));
        }
    }

    @Test void collectionUsesTheCompactFooterWithoutOverlappingJeiControlsOrCards() {
        // 1920 x 1200, GUI scale 3. Two mining cards or three collection cards.
        assertEquals(new IdentityPlacement(82, true), IdentityPlacement.asteria(77, 108, 351, 388));
        assertEquals(new IdentityPlacement(371, true), IdentityPlacement.asteria(77, 89, 370, 388));
        assertNull(IdentityPlacement.inGaps(77, 89, 370, 388), "Other machines keep their existing padding");
        for (int top = 0; top <= 75; top++) for (int bottom = 0; bottom <= 75; bottom++) {
            var layout = IdentityPlacement.asteria(77, 77 + top, 388 - bottom, 388);
            if (Math.max(top, bottom) < 17) {
                assertNull(layout);
                continue;
            }
            assertNotNull(layout);
            int end = layout.y() + (layout.compact() ? 15 : EngineeringRecipeScene.IDENTITY_HEIGHT);
            assertTrue(layout.y() > 77 && end < 388);
            assertTrue(end < 77 + top || layout.y() > 388 - bottom);
        }
    }

    @Test void transferArrowsOnlyOccupyTheGapBetweenNativeWidgets() {
        record Point(float x, float y) {}
        var points = new ArrayList<Point>();
        var vertices = (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                new Class<?>[]{VertexConsumer.class}, (proxy, method, args) -> {
                    if (method.getName().equals("vertex")) points.add(new Point((float) args[1], (float) args[2]));
                    return proxy;
                });
        for (int gap = -10; gap <= 32; gap++) {
            points.clear();
            float left = 48.5f, right = left + gap;
            EngineeringRecipeCard.miningArrow(vertices, new Matrix4f(), left, right, 22, 0xffcf88);
            assertEquals(gap < 6, points.isEmpty());
            assertEquals(0, points.size() % 4);
            assertTrue(points.stream().allMatch(p -> p.x >= left && p.x <= right && Math.abs(p.y - 22) < 3));
        }
    }

    @Test void darkRedAndGreenGtTiersRemainReadableAfterOverclocking() {
        assertContrast(GTValues.UHV, ChatFormatting.DARK_RED);
        assertContrast(GTValues.UEV, ChatFormatting.GREEN);
        assertContrast(GTValues.UIV, ChatFormatting.DARK_GREEN);
    }

    private static void assertContrast(int tier, ChatFormatting color) {
        double ink = luminance(color.getColor());
        double background = luminance(EngineeringRecipeCard.voltageBase(tier));
        assertTrue((Math.max(ink, background) + .05) / (Math.min(ink, background) + .05) >= 4.5);
    }

    private static double luminance(int rgb) {
        return .2126 * channel(rgb >> 16) + .7152 * channel(rgb >> 8) + .0722 * channel(rgb);
    }

    private static double channel(int value) {
        double s = (value & 255) / 255.;
        return s <= .04045 ? s / 12.92 : Math.pow((s + .055) / 1.055, 2.4);
    }
}
