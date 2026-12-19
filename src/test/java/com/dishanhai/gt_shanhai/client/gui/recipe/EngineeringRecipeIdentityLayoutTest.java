package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeScene.IdentityPlacement;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EngineeringRecipeIdentityLayoutTest {
    @Test
    void spectrumCardFitsBelowTheStellarHeaderAndLeavesRoomOnTheRight() {
        int header = 32 + EngineeringRecipeScene.IDENTITY_HEIGHT;
        for (int width : new int[]{320, 480, 640, 960}) {
            for (int height : new int[]{240, 300, 400, 600}) {
                var card = EngineeringRecipeScene.spectrumPreview(width, height, header, 246, 156);
                assertTrue(card.getX() > 0 && card.getX() + card.getWidth() < width);
                assertTrue(card.getY() >= header && card.getY() + card.getHeight() <= height);
                assertTrue(card.getX() + card.getWidth() / 2 < width / 2);
            }
        }
    }

    @Test
    void millenniumConstructionKeepsItsOwnArchiveAndAssemblyLineEvenAfterViewingAWhiteHole() {
        var theme = EngineeringRecipeTheme.millenniumEngineering(new ResourceLocation("gtceu", "millennium_engineering"));
        assertEquals("ITC-GX-009", theme.archive());
        assertSame(BrandRegistry.HORIZON, theme.brand());
        assertEquals(Component.translatable("gt_shanhai.guixu.archive.recipe.millennium"), theme.classification());
        assertTrue(EngineeringRecipeTheme.isMillennium(theme.scene()));
        assertFalse(theme.millennium(), "Only the main machine uses the compact recipe layout");
        assertFalse(theme.customProgress());
        assertFalse(theme.offersWhiteModel());
        assertSame(theme, theme.model(false));
        assertSame(theme, theme.model(true));
    }

    @Test
    void millenniumUsesTheDeviceAndRealCategoryInsteadOfAnUnassignedArchive() {
        var name = Component.translatable("block.gt_shanhai.millennium_stars");
        var basis = Component.translatable("gt_shanhai.millennium.dossier.recipe_basis");
        for (String type : new String[]{"millennium_generation", "millennium_synthesis"}) {
            var id = new ResourceLocation("gtceu", type);
            String process = type.substring("millennium_".length());
            int scene = process.equals("generation") ? 8 : 9;
            var theme = EngineeringRecipeTheme.millennium(scene, id);
            assertTrue(theme.millennium());
            assertEquals(scene, theme.scene());
            for (int previous = 0; previous <= 7; previous++) assertFalse(EngineeringRecipeTheme.isMillennium(previous));
            assertNull(theme.brand());
            assertSame(theme, theme.model(true));
            var compact = EngineeringRecipeScene.identityLines(theme, true);
            assertArrayEquals(new Component[]{name.copy().append(" · ").append(basis)}, compact);
            var full = EngineeringRecipeScene.identityLines(theme, false);
            assertEquals(name.copy().append("  /  ").append(Component.translatable(
                    "gt_shanhai.millennium.ui.shell.context_" + process)), full[0]);
            assertEquals(basis, full[1]);
            assertTrue(EngineeringRecipeScene.identityTooltip(theme).getString().contains(id.toString()));
        }
    }

    @Test
    void previewLeavesTheCutawayClearAndTheRecipeBelowTheTopBar() {
        for (int width : new int[]{320, 426, 640, 1280, 1920}) {
            for (int height : new int[]{240, 400, 800}) {
                var card = EngineeringRecipeScene.millenniumPreview(width, height, 198, 102);
                assertTrue(card.getX() >= 100);
                assertTrue(card.getX() + card.getWidth() <= width - 10);
                assertTrue(card.getY() - 23 > 30);
                assertTrue(card.getY() + card.getHeight() <= height - 5);
                if (width >= 640) assertTrue(card.getX() > width / 2);
            }
        }
    }

    @Test
    void fitsBelowNavigationInTheReportedGuiScaleFourLayout() {
        assertEquals(new IdentityPlacement(82, false), IdentityPlacement.inGaps(77, 151, 310, 388));
    }

    @Test
    void usesTheSpaceBelowTheLastRecipeWhenTheHeaderGapIsSmall() {
        assertEquals(new IdentityPlacement(315, false), IdentityPlacement.inGaps(77, 97, 310, 388));
    }

    @Test
    void usesTheCompactIdentityInAShortGap() {
        assertEquals(new IdentityPlacement(82, true), IdentityPlacement.inGaps(77, 103, 371, 388));
    }

    @Test
    void leavesTheControlsClearWhenRecipesFillThePanel() {
        assertNull(IdentityPlacement.inGaps(77, 84, 381, 388));
    }
}
