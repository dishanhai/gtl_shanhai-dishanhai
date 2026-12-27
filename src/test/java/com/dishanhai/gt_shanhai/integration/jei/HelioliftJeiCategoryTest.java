package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.Slot;
import com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.Use;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.crafting.Recipe;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftJeiCategoryTest {
    @Test void controllersAdvertiseOnlyIndustrialFamiliesWithAnEligibleRecipe() {
        for (var tier : Tier.values()) {
            for (var family : Family.values()) {
                boolean extreme = family == Family.CONFINEMENT || family == Family.RING;
                assertEquals(!extreme || tier == Tier.O, HelioliftJeiCategory.supports(tier, family));
            }
        }
    }

    private static HelioliftJeiPage page(String id) {
        return HelioliftJeiPage.of(Objects.requireNonNull(HelioliftRecipe.find(id)));
    }

    private static List<Slot> slots(HelioliftJeiPage page, Use use) {
        return page.slots().stream().filter(slot -> slot.use() == use).toList();
    }

    @Test void fiveJeiOnlyCategoriesCoverTheCatalogueExactlyOnce() {
        var types = Arrays.stream(Family.values()).map(HelioliftJeiCategory::type).toList();
        assertEquals(5, types.stream().map(type -> type.getUid()).distinct().count());
        for (var type : types) {
            assertEquals("gt_shanhai", type.getUid().getNamespace());
            assertEquals(HelioliftJeiPage.class, type.getRecipeClass());
        }
        var displayed = Arrays.stream(Family.values()).flatMap(family ->
                HelioliftJeiCategory.pages(family, slot -> true).stream()).map(HelioliftJeiPage::recipe).toList();
        assertEquals(23, displayed.size());
        assertEquals(HelioliftRecipe.all(), displayed);
    }

    @Test void readOnlyPagesDoNotAdvertiseExecutableIdsToQuickEncoding() {
        var icon = new IDrawable() {
            @Override public int getWidth() { return 16; }
            @Override public int getHeight() { return 16; }
            @Override public void draw(GuiGraphics graphics, int x, int y) {}
        };
        assertFalse(Recipe.class.isAssignableFrom(HelioliftJeiPage.class));
        for (var family : Family.values()) {
            var category = new HelioliftJeiCategory(family, icon);
            for (var page : HelioliftJeiCategory.pages(family, slot -> true)) {
                assertNull(category.getRegistryName(page), page.recipe().id());
            }
        }
    }

    @Test void missingMaterialRemovesOnlyWholeAffectedPagesAndRecoversOnReload() {
        var complete = HelioliftJeiCategory.pages(Family.RECONSTRUCTION, slot -> true);
        var limited = HelioliftJeiCategory.pages(Family.RECONSTRUCTION,
                slot -> !slot.id().toString().equals("gtladditions:proto_halkonite"));
        assertEquals(complete.size() - 1, limited.size());
        assertFalse(limited.stream().anyMatch(page -> page.recipe().id().equals("dense_matter")));
        assertEquals(complete.size(), HelioliftJeiCategory.pages(Family.RECONSTRUCTION, slot -> true).size());
        assertTrue(HelioliftJeiCategory.pages(Family.RING, slot -> slot.use() != Use.WATER).isEmpty());
    }

    @Test void allProductsAreSearchableAndCalibrationIsSeparateFromOperatingCosts() {
        assertEquals(RecipeIngredientRole.INPUT, Use.WATER.role());
        assertEquals(RecipeIngredientRole.INPUT, Use.STABILIZER.role());
        assertEquals(RecipeIngredientRole.INPUT, Use.MATRIX.role());
        assertEquals(RecipeIngredientRole.INPUT, Use.SAMPLE.role());
        assertEquals(RecipeIngredientRole.CATALYST, Use.INSTALLED.role());
        assertEquals(RecipeIngredientRole.OUTPUT, Use.OUTPUT.role());
        for (var recipe : HelioliftRecipe.all()) {
            var page = HelioliftJeiPage.of(recipe);
            boolean separation = recipe.family() == Family.SEPARATION;
            assertEquals(1, slots(page, Use.WATER).size());
            assertEquals(HelioliftProgram.WATER, slots(page, Use.WATER).getFirst().id().toString());
            assertEquals(1, slots(page, Use.STABILIZER).size());
            assertEquals(separation ? 0 : 1, slots(page, Use.MATRIX).size());
            assertEquals(switch (recipe.family()) {
                case SEPARATION -> List.of();
                case RING -> List.of(HelioliftProgram.COIL, HelioliftProgram.SYNC);
                default -> List.of(HelioliftProgram.COIL);
            }, slots(page, Use.INSTALLED).stream().map(slot -> slot.id().toString()).toList());
            var outputs = slots(page, Use.OUTPUT);
            var samples = slots(page, Use.SAMPLE);
            assertEquals(recipe.outputs().size(), outputs.size());
            assertEquals(separation ? 0 : outputs.size(), samples.size());
            for (int i = 0; i < outputs.size(); i++) {
                var product = recipe.outputs().get(i);
                var output = outputs.get(i);
                assertEquals(product.id(), output.id().toString());
                assertEquals(product.amount(), output.amount());
                assertEquals(product.fluid(), output.fluid());
                // A shared unit or a shared "each" label is only valid for these homogeneous sets.
                assertEquals(outputs.getFirst().fluid(), output.fluid());
                if (separation) {
                    assertEquals(outputs.getFirst().amount(), output.amount());
                } else {
                    var sample = samples.get(i);
                    assertEquals(output.id(), sample.id());
                    assertEquals(output.fluid(), sample.fluid());
                    assertEquals(product.fluid() ? 1_000L : 64L, sample.amount());
                }
            }
        }
    }

    @Test void chargesArePerGroupAndScaleWithTheInstalledShell() {
        var reconstruction = page("stellar_refining");
        assertEquals(List.of(Tier.STANDARD, Tier.AB, Tier.O),
                reconstruction.quotes().stream().map(HelioliftJeiPage.Quote::tier).toList());
        assertEquals(List.of(8_192_000L, 32_768_000L, 131_072_000L),
                reconstruction.quotes().stream().map(HelioliftJeiPage.Quote::water).toList());
        assertEquals(8_192_000L, slots(reconstruction, Use.WATER).getFirst().amount());
        assertEquals(1L << 28, slots(reconstruction, Use.OUTPUT).getFirst().amount());
        var ring = page("cosmic_torrent");
        assertEquals(List.of(new HelioliftJeiPage.Quote(Tier.O, BigInteger.TEN.pow(32).multiply(BigInteger.valueOf(8)),
                524_288_000L, 131_072L)), ring.quotes());
    }

    @Test void exactFluidCountSurvivesBothTheVisibleRowAndTheTooltip() {
        var page = page("cosmic_torrent");
        var output = slots(page, Use.OUTPUT).getFirst();
        assertEquals(32_000_000_000L, output.amount());
        assertTrue(page.labels().stream().anyMatch(label -> label.text().equals(Component.literal("32,000,000,000"))));
        var tooltip = assertInstanceOf(TranslatableContents.class, HelioliftJeiPage.description(output).getContents());
        assertEquals("gt_shanhai.heliolift.jei.slot.output", tooltip.getKey());
        assertEquals(Component.translatable("gt_shanhai.heliolift.jei.volume", "32,000,000,000"), tooltip.getArgs()[0]);
    }

    @Test void allNativeSlotsIncludingTheLastRareEarthAreVisibleAndClearOfLabels() {
        assertEquals(17, slots(page("rare_earths"), Use.OUTPUT).size());
        for (var recipe : HelioliftRecipe.all()) {
            var page = HelioliftJeiPage.of(recipe);
            var occupied = new boolean[HelioliftJeiPage.height(recipe.family())][HelioliftJeiPage.WIDTH];
            for (var slot : page.slots()) {
                occupy(occupied, slot.x() - 1, slot.y() - 1, 18, 18, recipe.id());
            }
            for (var label : page.labels()) {
                occupy(occupied, label.x(), label.y(), label.width(), 9, recipe.id());
            }
        }
    }

    private static void occupy(boolean[][] occupied, int x, int y, int width, int height, String id) {
        assertTrue(x >= 0 && y >= 0 && x + width <= occupied[0].length && y + height <= occupied.length, id);
        for (int row = y; row < y + height; row++) {
            for (int column = x; column < x + width; column++) {
                assertFalse(occupied[row][column], id);
                occupied[row][column] = true;
            }
        }
    }
}
