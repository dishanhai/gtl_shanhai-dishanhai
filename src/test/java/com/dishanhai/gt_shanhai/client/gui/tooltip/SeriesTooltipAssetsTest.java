// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesRegistry;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock;
import com.google.gson.JsonParser;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import org.junit.jupiter.api.Test;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class SeriesTooltipAssetsTest {
    @Test
    void everyRegisteredChaosDeviceHasAnIndependentSource() throws Exception {
        var sources = new HashSet<String>();
        var levels = java.util.EnumSet.noneOf(SeriesTooltipCatalog.Level.class);
        for (var device : ChaosDeviceBlock.Device.values()) {
            String path = "tooltip/" + SeriesTooltipCatalog.chaosArt(device) + ".svg";
            try (var input = resource(path)) {
                var svg = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                assertTrue(sources.add(svg.replaceFirst("<title>[^<]+</title>", "")), path);
                assertTrue(svg.contains("data-flow=") || svg.contains("data-spin=")
                        || svg.contains("data-slide-x=") || svg.contains("data-slide-y="), path);
            }
            checkVector(path);
            levels.add(SeriesTooltipCatalog.chaosLevel(device));
        }
        assertEquals(28, sources.size());
        assertEquals(java.util.EnumSet.of(SeriesTooltipCatalog.Level.T1, SeriesTooltipCatalog.Level.T2,
                SeriesTooltipCatalog.Level.T3), levels);
    }

    @Test
    void seriesAndHorizonModesUseDistinctVectorAssets() throws Exception {
        for (var series : SeriesRegistry.INSTANCE.getDefinitions()) {
            var style = SeriesTooltipCatalog.style(series);
            checkVector("tooltip/" + style.path() + "/series.svg");
            checkVector("tooltip/" + style.backgroundArt() + ".svg");
        }
        for (String key : List.of("star_harvester/capture", "guixu/black", "guixu/white", "guixu/kerr",
                "aetherphase/fold", "aetherphase/structure", "aetherphase/transfer")) {
            checkVector("tooltip/" + key + ".svg");
        }
    }

    @Test
    void overflowKeepsForeignRowsAtomicAndInOrder() {
        var title = new Row(12);
        var text = new Row(9);
        var image = new Row(26);
        var finalText = new Row(9);
        List<ClientTooltipComponent> rows = List.of(title, text, image, finalText);
        assertEquals(List.of(List.of(text), List.of(image), List.of(finalText)), SeriesTooltipPages.partition(rows, 27));
        assertEquals(List.of(List.of(text, image), List.of(finalText)), SeriesTooltipPages.partition(rows, 35));
        assertTrue(SeriesTooltipPages.partition(rows, 25).isEmpty());
    }

    @Test
    void tallTooltipLeavesRoomForRegisteredTopControls() {
        var view = new Rect(4, 4, 352, 202);
        var anchor = new Rect(144, 178, 1, 1);
        var sidebar = new Rect(0, 0, 70, 50);
        var ingredients = new Rect(270, 0, 90, 210);
        assertEquals(48, SeriesTooltipPages.topClearance(view, anchor, 268, 211, List.of(sidebar, ingredients)));
        assertEquals(0, SeriesTooltipPages.topClearance(view, anchor, 160, 40, List.of(sidebar, ingredients)));
    }

    private record Row(int height) implements ClientTooltipComponent {
        @Override public int getHeight() { return height; }
        @Override public int getWidth(Font font) { return 0; }
    }

    @Test
    void localesShareKeysAndSubstitutionCounts() throws Exception {
        var expected = new java.util.HashMap<String, Integer>();
        for (String language : List.of("en_us", "zh_cn", "zh_tw")) {
            // The production build compiles language JSON into the text archive.
            try (var input = Files.newInputStream(Path.of("src/main/resources/assets/gt_shanhai/lang", language + ".json"))) {
                var json = JsonParser.parseString(new String(input.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                var keys = new java.util.HashMap<String, Integer>();
                for (var entry : json.entrySet()) {
                    if (!entry.getKey().startsWith(SeriesTooltipCatalog.TEXT)) continue;
                    int slots = entry.getValue().getAsString().split("%s", -1).length - 1;
                    keys.put(entry.getKey(), slots);
                }
                if (expected.isEmpty()) expected.putAll(keys);
                assertEquals(expected, keys, language);
            }
        }
        assertTrue(expected.size() >= 30);
    }

    private static InputStream resource(String path) {
        var stream = SeriesTooltipAssetsTest.class.getResourceAsStream("/assets/gt_shanhai/" + path);
        assertNotNull(stream, path);
        return stream;
    }

    private static void checkVector(String path) throws Exception {
        try (var input = resource(path)) {
            byte[] bytes = input.readAllBytes();
            var svg = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new java.io.ByteArrayInputStream(bytes)).getDocumentElement();
            assertEquals("0 0 64 48", svg.getAttribute("viewBox"), path);
            // A background can put every shape in one animated group.
            assertTrue(List.of("polyline", "polygon", "circle", "ellipse", "rect").stream()
                    .anyMatch(tag -> svg.getElementsByTagName(tag).getLength() > 0), path);
            assertDoesNotThrow(() -> { SeriesTooltipArt.parse(new java.io.ByteArrayInputStream(bytes)); }, path);
        }
    }
}
