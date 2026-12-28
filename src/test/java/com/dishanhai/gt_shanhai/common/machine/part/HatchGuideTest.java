package com.dishanhai.gt_shanhai.common.machine.part;

import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide.Kind;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class HatchGuideTest {
    private static final String BLOCK = "block.gt_shanhai.";
    private static final Set<String> DEDICATED = Set.of(
            "millennium_research_hatch", "millennium_fuel_hatch", "millennium_transmitter");
    private static final List<String> TIERS = List.of("ulv_", "lv_", "mv_", "hv_", "ev_", "iv_", "luv_", "zpm_",
            "uv_", "uhv_", "uev_", "uiv_", "uxv_", "opv_", "");
    private static final Pattern FORMAT = Pattern.compile("%%|%(?:([1-9][0-9]*)\\$)?s|%");

    // Keep the expected registrations independent of HatchGuide. MAX has no prefix in both families.
    private static Map<String, Kind> expected() {
        var ids = new HashMap<String, Kind>();
        ids.put("big_tag_filter_stock_bus", Kind.TAG);
        ids.put("me_requestable_input_bus", Kind.BUS);
        ids.put("me_requestable_input_hatch", Kind.FLUID);
        ids.put("input_dual_hatch", Kind.DUAL);
        ids.put("me_stellar_stock_part_machine", Kind.STOCK);
        ids.put("recipe_thread_hatch", Kind.THREAD);
        ids.put("maintenance_hatch", Kind.HUB);
        ids.put("cosmic_clean_gravity_maintenance_hatch", Kind.CLEAN);
        ids.put("me_disk_hatch", Kind.DISK);
        ids.put("self_synthesis_chamber", Kind.SYNTHESIS);
        ids.put("recipe_type_pattern_buffer", Kind.PATTERN);
        ids.put("recipe_type_pattern_buffer_proxy", Kind.PROXY);
        ids.put("reliable_me_async_output_buffer", Kind.PHASE);
        ids.put("me_starrail_output_matrix", Kind.RAIL);
        ids.put("logical_compute_hatch", Kind.COMPUTE);
        ids.put("divergence_engine", Kind.DIVERGENCE);
        ids.put("super_parallel_core", Kind.PARALLEL);
        ids.put("cloud_pattern_library_ae_core", Kind.CLOUD);
        ids.put("millennium_miner_hatch", Kind.MINER);
        for (var prefix : TIERS) {
            ids.put(prefix + "programmable_hatch", Kind.PROGRAM);
            if (!prefix.equals("ulv_")) ids.put(prefix + "overclock_hatch", Kind.OVERCLOCK);
        }
        return ids;
    }

    @Test
    void allSharedHatchesHaveTheirActualRoleAndTier() {
        var ids = expected();
        assertEquals(48, ids.size());
        ids.forEach((path, kind) -> {
            var guide = HatchGuide.find(new ResourceLocation("gt_shanhai", path));
            assertNotNull(guide, path);
            assertEquals(kind, guide.kind(), path);
            if (kind == Kind.PROGRAM || kind == Kind.OVERCLOCK) {
                String suffix = kind == Kind.PROGRAM ? "programmable_hatch" : "overclock_hatch";
                assertEquals(TIERS.indexOf(path.substring(0, path.length() - suffix.length())), guide.tier(), path);
            }
            assertNull(HatchGuide.find(new ResourceLocation("gtceu", path)), path);
        });
    }

    @Test
    void dedicatedDossiersControllersRetiredIdsAndUnregisteredVariantsStayUntouched() throws IOException {
        for (String path : DEDICATED) assertNull(HatchGuide.find(new ResourceLocation("gt_shanhai", path)), path);
        for (String path : List.of("cloud_pattern_library", "millennium_stars", "millennium_miner_board",
                "star_lifter_interface", "millennium_reagent_hatch", "millennium_product_hatch", "millennium_input_bus",
                "millennium_dynamo", "millennium_output_bus", "ulv_overclock_hatch", "max_programmable_hatch",
                "max_overclock_hatch", "luv_fake_programmable_hatch", "other_overclock_hatch", "lv_overclock_hatch_old")) {
            assertNull(HatchGuide.find(new ResourceLocation("gt_shanhai", path)), path);
        }
        var ids = expected();
        for (var key : language("en_us").keySet()) {
            if (!key.startsWith(BLOCK)) continue;
            String path = key.substring(BLOCK.length());
            if (!path.contains(".") && !ids.containsKey(path)) {
                assertNull(HatchGuide.find(new ResourceLocation("gt_shanhai", path)), key);
            }
        }
    }

    @Test
    void allNamesAndSharedReadoutsAreLocalizedWithMatchingArguments() throws IOException {
        var names = new ArrayList<>(expected().keySet());
        names.addAll(DEDICATED);
        assertEquals(51, names.size());
        var baseline = labels("zh_cn", names);
        assertFalse(baseline.isEmpty(), "Missing gt_shanhai.hatch translations");
        for (String locale : List.of("zh_tw", "en_us")) {
            var translated = labels(locale, names);
            assertEquals(baseline.keySet(), translated.keySet(), locale);
            baseline.forEach((key, slots) -> assertEquals(slots, translated.get(key), locale + " " + key));
        }
    }

    @Test
    void nativeLinesSupplyEveryTranslatedArgumentInAllThreeLanguages() throws IOException {
        var languages = Map.of("zh_cn", language("zh_cn"), "zh_tw", language("zh_tw"), "en_us", language("en_us"));
        var ids = expected();
        assertEquals(48, ids.size());
        ids.forEach((path, kind) -> {
            var guide = HatchGuide.find(new ResourceLocation("gt_shanhai", path));
            assertNotNull(guide, path);
            var lines = guide.nativeLines();
            assertFalse(lines.isEmpty(), path);
            var keys = new HashSet<String>();
            for (var line : lines) {
                var contents = assertInstanceOf(TranslatableContents.class, line.getContents(), path);
                String key = contents.getKey();
                assertTrue(keys.add(key), path + " duplicate line " + key);
                var supplied = IntStream.rangeClosed(1, contents.getArgs().length).boxed().toList();
                languages.forEach((locale, lang) -> assertEquals(supplied, slots(lang, locale, key),
                        path + " " + locale + " " + key));
            }
            // A dropped line would otherwise pass even with all three translations missing.
            switch (kind) {
                case THREAD -> requireKeys(keys, "gt_shanhai.recipe_threads.hatch.tooltip.", "0", "1", "2", "3", "4", "5", "6");
                case STOCK -> requireKeys(keys, "gt_shanhai.machine.me_stellar_stock_part_machine.tooltip.", "0", "1", "2", "3");
                case CLOUD -> requireKeys(keys, "gt_shanhai.cloud.ae_core.tooltip.", "network", "owner", "role");
                case MINER -> requireKeys(keys, "gt_shanhai.millennium_miner_hatch.", "use", "control", "power");
                case HUB -> requireKeys(keys, "gt_shanhai.hatch.inscription.", "hub");
                case COMPUTE -> requireKeys(keys, "gt_shanhai.hatch.inscription.", "compute");
                case DIVERGENCE -> requireKeys(keys, "gt_shanhai.hatch.inscription.", "divergence");
                default -> {}
            }
        });
    }

    private static void requireKeys(Set<String> keys, String prefix, String... suffixes) {
        for (String suffix : suffixes) assertTrue(keys.contains(prefix + suffix), prefix + suffix);
    }

    private static JsonObject language(String locale) throws IOException {
        var path = Path.of("src/main/resources/assets/gt_shanhai/lang", locale + ".json");
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }

    private static Map<String, List<Integer>> labels(String locale, List<String> names) throws IOException {
        var lang = language(locale);
        for (var name : names) translation(lang, locale, BLOCK + name);
        for (String key : List.of("config.jade.plugin_gt_shanhai.hatch", "tooltip.gt_shanhai.attribution.added",
                "tooltip.gt_shanhai.attribution.modified", HatchGuide.TEXT + "action.free", HatchGuide.TEXT + "action.blocked")) {
            assertEquals(List.of(), slots(lang, locale, key), locale + " " + key);
        }
        var result = new TreeMap<String, List<Integer>>();
        for (var key : lang.keySet()) {
            if (!key.startsWith("gt_shanhai.hatch.")) continue;
            result.put(key, slots(lang, locale, key));
        }
        return result;
    }

    private static List<Integer> slots(JsonObject lang, String locale, String key) {
        var matcher = FORMAT.matcher(translation(lang, locale, key));
        var slots = new ArrayList<Integer>();
        int next = 1;
        while (matcher.find()) {
            assertNotEquals("%", matcher.group(), locale + " " + key);
            if (!matcher.group().equals("%%")) {
                slots.add(matcher.group(1) == null ? next++ : Integer.parseInt(matcher.group(1)));
            }
        }
        slots.sort(Integer::compareTo);
        return slots;
    }

    private static String translation(JsonObject lang, String locale, String key) {
        var value = lang.get(key);
        var where = locale + " " + key;
        assertNotNull(value, where);
        assertTrue(value.isJsonPrimitive() && value.getAsJsonPrimitive().isString(), where);
        String text = value.getAsString();
        assertFalse(text.isBlank() || text.equals(key) || text.contains("\uFFFD"), where);
        return text;
    }
}
