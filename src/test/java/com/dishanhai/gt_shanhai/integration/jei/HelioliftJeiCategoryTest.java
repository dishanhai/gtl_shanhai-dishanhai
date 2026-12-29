package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades.Node;
import com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.Label;
import com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.Slot;
import com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.Use;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.crafting.Recipe;
import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import static com.dishanhai.gt_shanhai.integration.jei.HelioliftJeiPage.text;
import static org.junit.jupiter.api.Assertions.*;

class HelioliftJeiCategoryTest {
    private static HelioliftJeiPage page(String id) {
        return HelioliftJeiPage.of(Objects.requireNonNull(HelioliftRecipe.find(id)));
    }

    private static List<Slot> slots(HelioliftJeiPage page, Use use) {
        return page.slots().stream().filter(slot -> slot.use() == use).toList();
    }

    private static HelioliftJeiPage find(Map<Family, List<HelioliftJeiPage>> pages, String recipe) {
        return pages.values().stream().flatMap(List::stream)
                .filter(p -> p.recipe().id().equals(recipe)).findFirst().orElseThrow();
    }

    private static Slot slot(HelioliftJeiPage page, Use use, String id) {
        return slots(page, use).stream().filter(s -> s.id().toString().equals(id)).findFirst().orElseThrow();
    }

    @Test void fiveJeiOnlyCategoriesCoverTheCatalogueExactlyOnce() {
        var types = Arrays.stream(Family.values()).map(HelioliftJeiCategory::type).toList();
        assertEquals(5, types.stream().map(type -> type.getUid()).distinct().count());
        for (var type : types) {
            assertEquals("gt_shanhai", type.getUid().getNamespace());
            assertEquals(HelioliftJeiPage.class, type.getRecipeClass());
        }
        var sizes = Map.of(Family.SEPARATION, 13, Family.SMELTING, 16, Family.RECONSTRUCTION, 18,
                Family.CONFINEMENT, 9, Family.RING, 8);
        var seen = new HashSet<String>();
        for (var family : Family.values()) {
            var displayed = HelioliftJeiCategory.pages(family, slot -> true).stream()
                    .map(HelioliftJeiPage::recipe).toList();
            assertEquals(sizes.get(family), displayed.size(), family.name());
            assertEquals(HelioliftRecipe.all().stream().filter(r -> r.family() == family).toList(), displayed);
            for (var recipe : displayed) assertTrue(seen.add(recipe.id()), recipe.id());
        }
        assertEquals(64, seen.size());
    }

    @Test void onlySpecialtiesRequireTheUnifiedControllerAndKeepTheirMainBranchSeparateFromPrerequisites() {
        var specialties = Node.SPECIALTIES;
        assertEquals(14, specialties.size());
        for (int i = 0; i < specialties.size(); i++) {
            var branch = specialties.get(i);
            var prefix = branch.name().toLowerCase(Locale.ROOT);
            assertFalse(branch.main().specialty(), prefix);
            assertEquals(i < 10 ? List.of(prefix + "_a", prefix + "_b") : List.of(prefix + "_a"),
                    branch.recipes().stream().map(HelioliftRecipe::id).toList(), prefix);
        }
        int unified = 0;
        for (var recipe : HelioliftRecipe.all()) {
            var node = HelioliftUpgrades.nodeOf(recipe);
            var page = HelioliftJeiPage.of(recipe);
            var labels = page.labels().stream().map(Label::text).toList();
            if (node.specialty()) unified++;
            assertEquals(!HelioliftUpgrades.original(recipe.id()), labels.contains(text("unified")), recipe.id());
            assertEquals(node.specialty(), page.details().contains(text("route",
                    Component.translatable(node.main().key()))), recipe.id());
            assertEquals(node.specialty(), page.details().contains(text("unified_costs")), recipe.id());
            assertEquals(!node.specialty(), page.details().contains(text("costs")), recipe.id());
        }
        assertEquals(24, unified);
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
        int itemOutputs = 0, fluidOutputs = 0, calibrated = 0;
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
            if (!samples.isEmpty()) calibrated++;
            assertEquals(recipe.outputs().size(), outputs.size());
            assertEquals(separation ? 0 : outputs.size(), samples.size());
            for (int i = 0; i < outputs.size(); i++) {
                var product = recipe.outputs().get(i);
                var output = outputs.get(i);
                if (output.fluid()) fluidOutputs++;
                else itemOutputs++;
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
        assertEquals(123, itemOutputs);
        assertEquals(109, fluidOutputs);
        assertEquals(51, calibrated);
    }

    @Test void sampleHintsUseOnlyVisiblePrerequisitesAndMarkUnifiedOnlyDestinations() {
        var pages = new HashMap<String, HelioliftJeiPage>();
        HelioliftJeiCategory.pages(slot -> true).values().forEach(family ->
                family.forEach(page -> assertNull(pages.put(page.recipe().translationKey(), page))));
        assertEquals(64, pages.size());
        int samples = 0, reuse = 0, reserve = 0, unified = 0;
        for (var page : pages.values()) {
            var id = page.recipe().id();
            var original = HelioliftJeiPage.of(page.recipe());
            assertEquals(original.slots(), page.slots(), id);
            assertEquals(original.labels(), page.labels(), id);
            var here = HelioliftUpgrades.nodeOf(page.recipe());
            for (var slot : page.slots()) {
                var lines = page.tooltip(slot);
                assertEquals(HelioliftJeiPage.description(slot), lines.getFirst(), id);
                boolean sample = slot.use() == Use.SAMPLE;
                if (sample) {
                    samples++;
                    assertEquals(text("slot.external"), lines.get(1), id);
                }
                if (lines.size() == (sample ? 2 : 1)) continue;
                assertTrue(sample || slot.use() == Use.OUTPUT, id);
                assertEquals(sample ? 3 : 2, lines.size(), id);
                var hint = assertInstanceOf(TranslatableContents.class, lines.getLast().getContents());
                var name = assertInstanceOf(Component.class, hint.getArgs()[0]);
                var title = assertInstanceOf(TranslatableContents.class, name.getContents());
                var other = pages.get(title.getKey());
                assertNotNull(other, id);
                var there = HelioliftUpgrades.nodeOf(other.recipe());
                var producer = sample ? there : here;
                var consumer = sample ? here : there;
                var ancestors = EnumSet.noneOf(Node.class);
                var queue = new ArrayDeque<>(consumer.parents());
                while (!queue.isEmpty()) {
                    var next = queue.removeFirst();
                    if (ancestors.add(next)) queue.addAll(next.parents());
                }
                assertTrue(ancestors.contains(producer), id);
                assertTrue(producer.slots() <= consumer.slots(), id);
                assertFalse(producer.specialty() && !consumer.specialty(), id);
                boolean restricted = !here.specialty() && there.specialty();
                assertEquals(restricted, name.getSiblings().contains(text("unified")), id);
                if (restricted) unified++;
                var related = slot(other, sample ? Use.OUTPUT : Use.SAMPLE, slot.id().toString());
                assertEquals(slot.fluid(), related.fluid(), id);
                if (sample) {
                    reuse++;
                    assertTrue(related.amount() >= slot.amount(), id);
                    assertEquals(text("slot.reuse", name), lines.getLast(), id);
                } else {
                    reserve++;
                    var quantity = related.fluid() ? text("volume", "1,000") :
                            Component.translatable("gt_shanhai.heliolift.ui.production.unit.items", "64");
                    assertEquals(text("slot.reserve", name, quantity), lines.getLast(), id);
                }
            }
        }
        assertEquals(157, samples);
        assertEquals(92, reuse);
        assertEquals(84, reserve);
        assertEquals(35, unified);
    }

    @Test void reloadRecomputesCrossCategoryGuidanceWithoutChangingTheSampleOrInventingASource() {
        var complete = HelioliftJeiCategory.pages(slot -> true);
        var missing = HelioliftJeiCategory.pages(slot -> !slot.id().toString().equals("gtceu:white_dwarf_mtter"));
        var crystal = find(complete, "crystal_a");
        var seed = slot(crystal, Use.SAMPLE, "gtceu:spacetime");
        var dwarf = find(complete, "dwarf_matter");
        var reuse = text("slot.reuse", Component.translatable(dwarf.recipe().translationKey()));
        assertEquals(reuse, crystal.tooltip(seed).getLast());
        assertEquals(List.of(HelioliftJeiPage.description(seed), text("slot.external")),
                find(missing, "crystal_a").tooltip(seed));
        var late = find(complete, "cosmogenesis_a");
        var fluid = slot(late, Use.SAMPLE, "gtceu:spacetime");
        assertEquals(reuse, late.tooltip(fluid).getLast());
        var alternative = find(missing, "spacetime");
        assertEquals(text("slot.reuse", Component.translatable(alternative.recipe().translationKey())),
                find(missing, "cosmogenesis_a").tooltip(fluid).getLast());
        assertEquals(reuse, find(HelioliftJeiCategory.pages(slot -> true), "crystal_a").tooltip(seed).getLast());
    }

    @Test void everyProcessShowsItsNodeSlotThresholdAndAllDirectPrerequisites() {
        for (var recipe : HelioliftRecipe.all()) {
            var page = HelioliftJeiPage.of(recipe);
            var node = HelioliftUpgrades.nodeOf(recipe);
            var expected = text("node", Component.translatable(node.key()), node.slots());
            var required = node.parents().isEmpty() ? text("root") : text("parents",
                    ComponentUtils.formatList(node.parents(), parent -> Component.translatable(parent.key())));
            var visible = page.labels().stream().map(Label::text).toList();
            assertTrue(visible.containsAll(List.of(Component.translatable(node.key()),
                    text("threshold", node.slots()), required)), recipe.id());
            assertTrue(page.details().containsAll(List.of(expected, required)), recipe.id());
            assertEquals(!node.parents().isEmpty(), page.details().contains(text("complete")), recipe.id());
        }
    }

    @Test void narrowHeadersKeepBothEndsOfNamesAndNeverAbbreviateNumericValues() {
        var font = new StringSplitter((codePoint, style) -> codePoint < 128 ? 6f : 9f);
        var page = page("ion_sort_a");
        var title = page.labels().getFirst();
        assertTrue(title.abbreviate());
        assertEquals(Component.translatable(page.recipe().translationKey()), page.details().getFirst());
        for (var name : List.of("Ion sorting of the outer photosphere and the stellar atmosphere", "恒星光球物质分选".repeat(4) + "乙")) {
            var label = new Label(Component.literal(name), title.x(), title.y(), title.width(), true, true);
            var display = HelioliftJeiCategory.fitLabel(label, font);
            assertTrue(font.stringWidth(display) <= title.width() * 4 / 3);
            assertTrue(display.getString().startsWith(name.substring(0, 2)));
            assertTrue(display.getString().endsWith(name.substring(name.length() - 2)));
            assertEquals(name, label.text().getString());
        }
        var amount = new Label(Component.literal("32,000,000,000"), 0, 0, 40, false);
        assertSame(amount.text(), HelioliftJeiCategory.fitLabel(amount, font));
        for (var label : page.labels()) if (label.abbreviate()) {
            assertTrue(label.y() + 9 <= HelioliftJeiPage.HEADER_HEIGHT);
            assertNotEquals(text("threshold", HelioliftUpgrades.nodeOf(page.recipe()).slots()), label.text());
        }
    }

    @Test void unifiedRatesArePerGroupRegardlessOfLegacyShellAndAmplifyAtMax() {
        var supply = Map.of(1, text("supply", 1, "OpV"), 2, text("supply", 2, "OpV"),
                4, text("supply", 1, "MAX"), 8, text("supply", 2, "MAX"));
        for (var recipe : HelioliftRecipe.all()) {
            var page = HelioliftJeiPage.of(recipe);
            int beams = recipe.beams();
            var price = new HelioliftJeiPage.Quote(BigInteger.valueOf(503_316_480L * beams),
                    65_536_000L * beams, 16_384L * beams);
            assertEquals(price, page.quote(), recipe.id());
            assertEquals(price.water(), slots(page, Use.WATER).getFirst().amount(), recipe.id());
            var visible = page.labels().stream().map(HelioliftJeiPage.Label::text).toList();
            assertTrue(visible.contains(supply.get(beams)), recipe.id());
            assertTrue(visible.contains(text("duration", beams, 120)), recipe.id());
            assertTrue(page.details().contains(text("batch", supply.get(beams), beams, 120)), recipe.id());
            assertTrue(page.details().contains(text("links", 80, 60)), recipe.id());
        }
        assertEquals(1L << 28, slots(page("stellar_refining"), Use.OUTPUT).getFirst().amount());
        assertTrue(page("cosmic_torrent").details().contains(text("rates", "4,026,531,840", "131,072")));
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
                assertTrue(slot.y() - 1 >= HelioliftJeiPage.HEADER_HEIGHT, recipe.id());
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
