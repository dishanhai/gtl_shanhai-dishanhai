package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.api.pack.TextAssetPack;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.Action;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftTerminalLabelsTest {
    private static final String PREFIX = "gt_shanhai.heliolift.ui.";
    private static final Pattern FORMAT = Pattern.compile("%%|%[1-9][0-9]*\\$s|%");
    private static final List<String> CONTROLS = List.of(
            "title", "terminal", "instrument", "navigation", "toggleNavigation", "drawer",
            "tier.standard", "tier.ab", "tier.o", "pathTitle", "position", "matched", "scanning", "checkAir",
            "noAfter", "status.clear", "status.lens", "status.blocked", "status.unloaded", "pending", "unmounted",
            "close", "orbit", "orbitOn", "orbitOff", "still", "hide", "show", "reset", "zoomIn", "zoomOut",
            "preview.open", "preview.leave", "preview.keys", "preview.fine", "preview.beam",
            "locatePart", "opticalView", "parts", "yaw", "pitch", "orientation", "front", "top",
            "drag", "rescan", "inProgress", "toPlan", "prev", "next", "sky.auto", "sky.clouds", "sky.arcs",
            "sky.grid", "sky.bands", "sky.limb", "sky.flux", "sky.shell", "sky.focus", "sky.wind",
            "sky.button", "sky.open", "sky.leave", "sky.save", "sky.cancel",
            "sky.retry", "sky.saveHint", "sky.motionHint", "sky.still", "sky.moving", "sky.global");

    @Test
    void everyLocaleCoversTheSameTerminalAndArguments() throws IOException {
        var base = labels("zh_cn");
        for (String locale : List.of("zh_tw", "en_us")) {
            var translated = labels(locale);
            assertEquals(base.keySet(), translated.keySet(), locale);
            base.forEach((key, slots) -> assertEquals(slots, translated.get(key), locale + " " + key));
        }

        // Check the call sites' contracts even when the same mistake occurs in all three translations.
        for (String page : List.of("site", "paths", "plan", "stars", "theory")) {
            for (String section : List.of("tab.", "nav.", "head.")) {
                assertEquals(List.of(), base.get(section + page), section + page);
            }
        }
        for (String key : CONTROLS) assertEquals(List.of(), base.get(key), key);
        for (String key : List.of("open", "preview", "sky.title", "sky.follow", "sky.preview", "sky.current",
                "preview.match", "preview.overview", "preview.detail", "preview.section",
                "preview.short.match", "preview.short.overview", "preview.short.detail", "preview.short.section",
                "local", "spectral", "unknown", "unloaded", "expected", "pathName", "checkEnd", "interval",
                "pathFocus", "inspectPath")) {
            assertEquals(List.of("%1$s"), base.get(key), key);
        }
        assertEquals(List.of("%1$s"), base.get("projections"));
        for (String key : List.of("mismatch", "channel", "cell", "part", "partCount", "partGuide", "sample")) {
            assertEquals(List.of("%1$s", "%2$s"), base.get(key), key);
        }
        assertEquals(List.of("%1$s", "%2$s", "%3$s"), base.get("values"), "values");
        assertEquals(List.of("%1$s", "%2$s", "%3$s", "%4$s"), base.get("industrial.tree.capacityWork"));
        assertEquals(List.of("%1$s", "%2$s", "%3$s"), base.get("industrial.tree.group"));
        assertEquals(List.of("%1$s", "%2$s", "%3$s"), base.get("industrial.pace.times"));
        for (String source : List.of("BASE", "MILLENNIUM", "HARVESTER", "BOTH")) {
            assertEquals(List.of("%1$s"), base.get("industrial.pace." + source), source);
        }
    }

    @Test
    void everyWriteHasAnExplicitLabelAndEveryInvoiceUsesTheExpectedArguments() throws IOException {
        for (String locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var ui = labels(locale);
            assertEquals(List.of(), ui.get("production.source.refresh"));
            for (var action : Action.values()) {
                if (action == Action.VIEW) continue;
                String key = "industrial." + (action.extended() ? "control." : "") + "action." + action.name();
                assertEquals(List.of(), ui.get(key), locale + " " + key);
            }
            var counts = List.of(List.of("legacy", "retry", "resume", "pauseExport", "pauseBuild", "relink"),
                    List.of("export", "unfinished", "classicStock"),
                    List.of("switches", "construction", "paid", "held", "waiting", "delivered", "editCap", "cap"),
                    List.of("limits", "editTarget", "build"), List.of("bill"));
            var slots = new ArrayList<String>();
            for (var group : counts) {
                for (String key : group)
                    assertEquals(slots, ui.get("industrial.control." + key), locale + " " + key);
                slots.add("%" + (slots.size() + 1) + "$s");
            }
        }
    }

    @Test
    void readOnlyProductionSignalsAndTheirParameterCounts() throws IOException {
        var base = labels("zh_cn");
        var formats = new TreeMap<String, Integer>();
        for (String key : List.of("source.paidAt", "source.sampleAt", "source.received", "step.BUILD", "step.WORK",
                "step.paidTicks", "industry.progress", "product.room", "job.number", "site.revision",
                "unit.jobs", "unit.credits", "unit.slots", "unit.items",
                "build.resume", "path.localAge", "unit.jobs.one", "unit.slots.one",
                "unit.credits.one", "unit.items.one")) {
            formats.put("production." + key, 1);
        }
        for (String key : List.of("source.switch", "receipt.CONFIRMED", "product.need", "site.identity",
                "job.slot")) {
            formats.put("production." + key, 2);
        }
        for (String key : List.of("job.location")) {
            formats.put("production." + key, 3);
        }
        var remaining = new ArrayList<>(formats.keySet());
        base.forEach((key, slots) -> {
            if (!key.startsWith("production.")) return;
            var expected = new ArrayList<String>();
            for (int i = 1; i <= formats.getOrDefault(key, 0); i++) expected.add("%" + i + "$s");
            assertEquals(expected, slots, key);
            remaining.remove(key);
        });
        assertTrue(remaining.isEmpty(), remaining.toString());
        for (var limit : com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftStatus.Limit.values()) {
            var key = HelioliftProductionReadout.Companion.limitKey(limit);
            assertTrue(base.containsKey("production." + key), key);
        }
    }

    private static Map<String, List<String>> labels(String locale) throws IOException {
        var result = new TreeMap<String, List<String>>();
        var script = Pattern.compile(locale.equals("en_us") ? "[A-Za-z]" : "\\p{IsHan}");
        // This also reads lang.bin when the build has packed the original JSON resources.
        try (var stream = TextAssetPack.openBuiltin("lang/" + locale + ".json")) {
            assertNotNull(stream, locale);
            var root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var entry : root.entrySet()) {
                if (!entry.getKey().startsWith(PREFIX)) continue;
                String key = entry.getKey().substring(PREFIX.length());
                String where = locale + " " + entry.getKey();
                var value = entry.getValue();
                assertTrue(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString(), where);
                String text = value.getAsString();
                assertFalse(text.isBlank() || text.contains(PREFIX) || text.contains("\uFFFD"), where);
                if (CONTROLS.contains(key) || key.startsWith("tab.") || key.startsWith("nav.") || key.startsWith("head.")
                        || key.startsWith("industrial.control.") || key.startsWith("production.industry.")) {
                    assertTrue(script.matcher(text).find(), where + " missing localized label");
                }
                var slots = new ArrayList<String>();
                var tokens = FORMAT.matcher(text);
                while (tokens.find()) {
                    assertNotEquals("%", tokens.group(), where + " malformed format " + text);
                    if (!tokens.group().equals("%%")) slots.add(tokens.group());
                }
                // Translations can reorder arguments, but must preserve each index and its multiplicity.
                slots.sort(String::compareTo);
                result.put(key, slots);
            }
        }
        return result;
    }
}
