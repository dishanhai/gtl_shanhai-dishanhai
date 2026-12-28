// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Either;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftTooltipTest {
    @Test
    void adjacentStacksOfTheSamePartStartOnTheirOwnFirstPage() {
        var alloy = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "heliolift_alloy");
        var previous = new SeriesTooltipPages.Hover(null, alloy, false, false, new Rect(176, 134, 18, 18));
        var same = new SeriesTooltipPages.Hover(null, alloy, false, false, new Rect(176, 134, 18, 18));
        var next = new SeriesTooltipPages.Hover(null, alloy, false, false, new Rect(194, 134, 18, 18));
        assertEquals(1, same.pageAfter(previous, 1, 2));
        assertEquals(1, same.pageAfter(previous, 2, 2));
        assertEquals(0, same.pageAfter(null, 1, 2));
        assertEquals(0, next.pageAfter(previous, 1, 2));
    }

    @ParameterizedTest
    @ValueSource(ints = {177, 195})
    void tallLeftPagesClearTheInventoryToolbar(int slotX) {
        var viewport = TooltipSurface.viewport(480, 270);
        var toolbar = new Rect(0, 0, 70, 53);
        var jei = new Rect(328, 0, 152, 270);
        var slot = new Rect(slotX, 134, 18, 18);
        var layout = HelioliftTooltip.SlotLayout.of(slot, viewport, List.of(toolbar, jei));
        int reserved = SeriesTooltipPages.topClearance(layout.area(), slot, 140, 360, layout.exclusions());
        assertEquals(51, reserved);
        var page = layout.place(viewport, 140, layout.area().height() - reserved);
        assertEquals(0, page.intersection(toolbar));
        assertEquals(0, page.intersection(slot));
        assertEquals(0, page.intersection(jei));
        assertEquals(55, page.y());
    }

    @ParameterizedTest
    @ValueSource(ints = {480, 320})
    void inventorySlotsStayVisibleWithRecipeSidebars(int width) {
        int height = width == 480 ? 270 : 240;
        var viewport = TooltipSurface.viewport(width, height);
        int left = (width - 176) / 2, right = left + 176;
        var ingredients = new Rect(right, 0, width - right, height);
        var bookmarks = new Rect(0, 0, left, height);
        var base = TooltipTheme.material(TooltipTypes.Density.ENGINEERING, 0xfffedcba, false);
        for (var panels : List.of(List.of(ingredients), List.of(bookmarks), List.of(ingredients, bookmarks))) {
            for (int column = 0; column < 9; column++) {
                var slot = new Rect(left + 7 + column * 18, (height - 166) / 2 + 83, 18, 18);
                var layout = HelioliftTooltip.SlotLayout.of(slot, viewport, panels);
                var theme = layout.fit(base);
                int available = SeriesTooltips.width(theme, width);
                assertTrue(available >= 64);
                assertTrue(HelioliftTooltip.badgeSize(available) >= 18);
                if (column == 0 && panels.contains(ingredients)) {
                    assertEquals(26, HelioliftTooltip.badgeSize(available));
                    assertTrue(available >= HelioliftTooltip.gridWidth(36), "three standard quantities should fit");
                }
                for (int rows : new int[]{110, 161, viewport.height()}) {
                    var bounds = layout.place(viewport, theme.maximumWidth(), rows);
                    assertEquals(0, bounds.intersection(slot), slot.toString());
                    assertEquals((long) rows * theme.maximumWidth(), bounds.intersection(viewport));
                    for (var panel : panels) assertEquals(0, bounds.intersection(panel));
                }
            }
        }
    }

    @Test
    void fullWidthAndOversizeNativeImagesArePreserved() {
        var viewport = TooltipSurface.viewport(960, 540);
        var base = TooltipTheme.material(TooltipTypes.Density.ENGINEERING, 0xfffedcba, true);
        var slot = new Rect(424, 262, 18, 18);
        var layout = HelioliftTooltip.SlotLayout.of(slot, viewport, List.of(new Rect(570, 0, 390, 540)));
        assertSame(base, layout.fit(base));
        assertEquals(26, HelioliftTooltip.badgeSize(SeriesTooltips.width(base, 960)));
        var image = layout.place(viewport, 600, 120);
        assertEquals(600, image.width());
        assertEquals(0, image.intersection(slot));
        assertEquals(600L * 120, image.intersection(viewport));
    }

    @Test
    void quantityGridReservesTheWidestLabelAndOnlyTwoGutters() {
        assertEquals(130, HelioliftTooltip.gridWidth(36));
        assertTrue(HelioliftTooltip.gridWidth(38) <= 137);
        assertTrue(HelioliftTooltip.gridWidth(39) > 137);
        for (int label = 16; label <= 52; label++) {
            int width = HelioliftTooltip.gridWidth(label);
            assertEquals(3 * (label + 6) + 2 * 2, width);
        }
    }

    @Test
    void shortCardsHugTheWidestRowWithoutForcingLongNamesPastTheSlot() {
        var theme = TooltipTheme.material(TooltipTypes.Density.ENGINEERING, 0xffb9ccf6, false);
        int limit = 274;
        int badge = HelioliftTooltip.badgeSize(limit);
        assertEquals(148, HelioliftTooltip.contentWidth(limit, theme, 67, badge, 148));
        assertEquals(140 + 6 + badge, HelioliftTooltip.contentWidth(limit, theme, 140, badge, 90));
        assertEquals(140, HelioliftTooltip.contentWidth(limit, theme, 140, 0, 90));
        assertEquals(theme.minimumWidth() - 2 * theme.padding(),
                HelioliftTooltip.contentWidth(limit, theme, 46, badge, 42));
        assertEquals(limit, HelioliftTooltip.contentWidth(limit, theme, 59, badge, 650));
        for (int max : List.of(64, 88, 114, 115, 136, 170, 206)) {
            int icon = HelioliftTooltip.badgeSize(max);
            assertEquals(max, HelioliftTooltip.contentWidth(max, theme, 8192, icon, 50));
            assertTrue(max - icon - 6 >= 40);
        }
    }

    private static Set<String> parts() {
        var materials = new HashSet<String>();
        for (Tier tier : Tier.values()) {
            var layout = HelioliftLayout.of(tier);
            for (int i = 0; i < layout.size(); i++) materials.add(layout.material(i));
        }
        assertEquals(18, materials.size());
        return materials;
    }

    @ParameterizedTest
    @EnumSource(Tier.class)
    void blueprintCountsIncludeAllPanelsAndOmitOtherLightStrips(Tier tier) {
        var layout = HelioliftLayout.of(tier);
        var totals = new HashMap<String, Integer>();
        for (int i = 0; i < layout.size(); i++) totals.merge(layout.material(i), 1, Integer::sum);
        int sum = 0;
        for (String part : parts()) {
            int count = HelioliftTooltip.count(part, tier);
            assertEquals(totals.getOrDefault(part, 0), count, part);
            sum += count;
        }
        assertEquals(layout.size(), sum);
        assertEquals(0, HelioliftTooltip.count("missing", tier));
    }

    @Test
    void stationQuantitiesIncludeEveryDeckAndBayPanelWithoutCountingTheControllerTwice() {
        for (var layout : List.of(HelioliftLayout.unified(), HelioliftLayout.expanded())) {
            var counts = new HashMap<String, Integer>();
            for (int i = 0; i < layout.buildSize(); i++) counts.merge(layout.material(i), 1, Integer::sum);
            for (String part : parts())
                assertEquals(counts.getOrDefault(part, 0), HelioliftTooltip.count(part, layout), part);
            assertEquals(layout.buildSize(), parts().stream().mapToInt(part -> HelioliftTooltip.count(part, layout)).sum());
        }
    }

    @Test
    void onlyTheThreeLightStripsAreModelSpecific() {
        int shared = 0;
        for (String part : parts()) {
            var type = HelioliftTooltip.specificTier(part);
            switch (part) {
                case "amber" -> assertEquals(Tier.STANDARD, type);
                case "ice" -> assertEquals(Tier.AB, type);
                case "violet" -> assertEquals(Tier.O, type);
                default -> {
                    assertNull(type);
                    for (Tier tier : Tier.values()) assertTrue(HelioliftTooltip.count(part, tier) > 0);
                    shared++;
                }
            }
        }
        assertEquals(15, shared);
    }

    @Test
    void everyMaterialHasItsOwnLocalizedDescription() throws IOException {
        var parts = parts();
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var json = JsonParser.parseString(Files.readString(Path.of(
                    "src/main/resources/assets/gt_shanhai/lang", locale + ".json"))).getAsJsonObject();
            var lines = new HashSet<String>();
            for (String part : parts) {
                String key = SeriesTooltipContent.translationKey(HelioliftTooltip.description(part));
                assertTrue(json.has(key), locale + " " + key);
                String text = json.get(key).getAsString();
                assertFalse(text.isBlank(), key);
                assertTrue(lines.add(text), key);
            }
            for (String key : List.of("all", "only", "compare", "blocks", "unused", "use", "bind_use")) {
                var value = json.get("gt_shanhai.heliolift.tooltip." + key);
                assertNotNull(value, locale + " " + key);
                assertFalse(value.getAsString().isBlank());
                assertEquals(Set.of("only", "compare", "use").contains(key) ? 1 : 0,
                        value.getAsString().split("%1\\$s", -1).length - 1, locale + " " + key);
            }
        }
    }

    @Test
    void nativeRowsRetainNamesCommandsAndThirdPartyImagesInOrder() {
        var name = Component.literal("Custom name");
        var command = Component.translatable("gt_shanhai.heliolift.tip");
        var foreign = new TooltipComponent() {};
        var credit = Component.literal("Credit");
        var rows = new ArrayList<Either<FormattedText, TooltipComponent>>(List.of(
                Either.left(name), Either.left(command), Either.right(foreign), Either.left(credit)));
        var additions = List.<Either<FormattedText, TooltipComponent>>of(Either.left(HelioliftTooltip.description("flare")));
        HelioliftTooltip.insert(rows, null, additions);
        assertSame(name, rows.getFirst().left().orElseThrow());
        assertSame(additions.getFirst(), rows.get(1));
        assertSame(command, rows.get(2).left().orElseThrow());
        assertSame(foreign, rows.get(3).right().orElseThrow());
        assertSame(credit, rows.get(4).left().orElseThrow());
        var custom = new TooltipComponent() {};
        HelioliftTooltip.insert(rows, custom, List.of());
        assertSame(custom, rows.getFirst().right().orElseThrow());
        assertSame(command, rows.get(2).left().orElseThrow());
        assertSame(foreign, rows.get(3).right().orElseThrow());
        assertSame(credit, rows.get(4).left().orElseThrow());
    }
}
