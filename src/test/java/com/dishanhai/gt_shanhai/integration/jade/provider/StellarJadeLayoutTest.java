package com.dishanhai.gt_shanhai.integration.jade.provider;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StellarJadeLayoutTest {
    @Test
    void productionOutputPageIsSharedByTheJadePreviewAndFullscreen() throws Exception {
        var source = java.nio.file.Files.readString(java.nio.file.Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/integration/jade/provider/StellarJadeProvider.java"));
        assertTrue(source.contains("addOutputSummary(sections,"));
        assertFalse(source.contains("addRecipePages(sections, batch,"));
        assertTrue(source.contains("openStellar(displayed.recipe, displayed.receipt,"));
    }

    @Test
    void hidesOnlyTheLegacyRecipeWarningForEvolution() {
        var diagnostic = new ResourceLocation("gtl_enhancedcore", "machine_diagnostic");
        var noRecipe = Component.translatable("gtl_enhancedcore.diagnostic.no_recipe");

        assertTrue(StellarJadeProvider.isLegacyRecipeWarning(diagnostic, noRecipe));
        assertFalse(StellarJadeProvider.isLegacyRecipeWarning(diagnostic,
                Component.translatable("gtl_enhancedcore.diagnostic.energy")));
        assertFalse(StellarJadeProvider.isLegacyRecipeWarning(new ResourceLocation("gt_shanhai", "stellar_evolution"), noRecipe));
    }

    @Test
    void limitsBothDimensionsInGameGuiCoordinates() {
        for (int[] viewport : new int[][]{{426, 240}, {960, 540}, {1280, 720}, {1720, 720}, {1920, 1080}}) {
            for (float scale : new float[]{0.75f, 1, 1.5f, 2}) {
                var bounds = StellarJadeLayout.measure(viewport[0], viewport[1], scale, 8, 6, .46, .44);
                assertTrue((bounds.width() + 8) * scale <= (viewport[0] - 10) * .46);
                assertTrue((bounds.height() + 6) * scale <= (viewport[1] - 57) * .44);
            }
        }
    }

    @Test
    void keepsAnchorsWhenSafeAndAvoidsCrosshairAndSurvivalHud() {
        assertEquals(5, StellarJadeLayout.x(-40, 100, 426));
        assertEquals(321, StellarJadeLayout.x(400, 100, 426));
        assertEquals(14, StellarJadeLayout.y(14, 100, 80, 426, 240, 100));
        assertEquals(35, StellarJadeLayout.y(75, 100, 80, 426, 240, 175));
        assertEquals(108, StellarJadeLayout.y(212, 100, 80, 426, 240, 15));
    }

    @Test
    void everyRecipeIndexOccursOnOneBoundedPage() {
        for (int ingredients : new int[]{1, 6, 32, 64, 128, 256, 1024}) {
            for (int perPage : new int[]{1, 3, 6, 8, 9, 15}) {
                int collected = 0;
                int pages = StellarJadeLayout.pages(ingredients, perPage);
                for (int page = 0; page < pages; page++) {
                    int first = page * perPage;
                    assertEquals(collected, first);
                    int size = Math.min(perPage, ingredients - first);
                    assertTrue(size > 0 && size <= perPage);
                    collected += size;
                }
                assertEquals(ingredients, collected);
            }
        }
    }

    @Test
    void aLargeRecipeResolvesOnlyTheSelectedVisibleCellsInOrder() {
        var resolved = new ArrayList<Integer>();
        var ingredients = new StellarRecipeGrid.Entries() {
            @Override public int itemCount() { return 1000; }
            @Override public int fluidCount() { return 24; }

            @Override
            public StellarRecipeGrid.Cell cell(int index, boolean detailed, Font font, int width, NumberFormat numbers) {
                resolved.add(index);
                return null;
            }
        };
        int perPage = 9;
        int last = (StellarJadeLayout.pages(ingredients.size(), perPage) - 1) * perPage;
        StellarRecipeGrid.page(ingredients, last, ingredients.size() - last, 80, true, null, Locale.ROOT, false);
        assertEquals(List.of(1017, 1018, 1019, 1020, 1021, 1022, 1023), resolved);

        resolved.clear();
        StellarRecipeGrid.page(ingredients, 0, 3, 80, false, null, Locale.ROOT, true);
        assertEquals(List.of(0, 1, 1000), resolved);
    }
}
