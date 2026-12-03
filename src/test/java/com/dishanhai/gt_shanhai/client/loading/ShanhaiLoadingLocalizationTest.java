package com.dishanhai.gt_shanhai.client.loading;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import static org.junit.jupiter.api.Assertions.*;

/** 山海：載入介面的固定文案必須在語言資源中，避免固定繁體中文。 */
class ShanhaiLoadingLocalizationTest {
    @Test void bilingualWordmarksMatchTheCanonicalNames() throws Exception {
        var root = Path.of("src/main/resources/assets/gt_shanhai/lang");
        var english = JsonParser.parseString(Files.readString(root.resolve("en_us.json"))).getAsJsonObject();
        var chinese = JsonParser.parseString(Files.readString(root.resolve("zh_cn.json"))).getAsJsonObject();
        for (String organization : new String[]{"uug", "uuhi"}) {
            String key = "gt_shanhai.engineering.organization." + organization;
            assertEquals(english.get(key), chinese.get(key + ".secondary"));
            assertEquals(chinese.get(key), english.get(key + ".secondary"));
        }
        assertEquals(english.get("gt_shanhai.uuhi.name"), chinese.get("gt_shanhai.star_lifter.jade.boot.wordmark"));
        assertEquals(english.get("gt_shanhai.uuhi.name"), chinese.get("gt_shanhai.star_lifter.dossier.brand_english"));
    }

    @Test void startupAtlasCoversBuiltInLoadingTranslations() throws Exception {
        var resources = Path.of("src/main/resources/assets/gt_shanhai");
        String glyphs = JsonParser.parseString(Files.readString(resources.resolve("textures/gui/loading/shanhai_loading_font.json")))
                .getAsJsonObject().get("characters").getAsString();
        var startupKeys = new HashSet<>(Set.of("gt_shanhai.humanistic.message.future.short",
                "gt_shanhai.engineering.organization.uug", "gt_shanhai.engineering.organization.uug.secondary"));
        var culture = JsonParser.parseString(Files.readString(resources.resolve("culture/catalog.json"))).getAsJsonObject();
        culture.getAsJsonObject("loading").getAsJsonArray("forge").forEach(key -> startupKeys.add(key.getAsString()));
        for (String locale : new String[]{"zh_cn", "zh_tw", "en_us"}) {
            var language = JsonParser.parseString(Files.readString(resources.resolve("lang/" + locale + ".json"))).getAsJsonObject();
            for (String key : startupKeys) assertTrue(language.has(key), locale + ": " + key);
            for (var entry : language.entrySet()) {
                String key = entry.getKey();
                boolean loadingLabel = key.startsWith("gui.gt_shanhai.loading.") && !key.contains(".report.")
                        && !key.contains(".kind.") && !key.contains(".outcome.");
                if (!loadingLabel && !startupKeys.contains(key)) continue;
                entry.getValue().getAsString().codePoints().filter(c -> !Character.isWhitespace(c)).forEach(c ->
                        assertTrue(glyphs.indexOf(c) >= 0, () -> locale + ": " + key + ": " + Character.toString(c)));
            }
        }
    }

    @Test void reportAndLoadingUiDoNotEmbedChineseLabels() throws Exception {
        for (String name : new String[]{"ShanhaiLoadingReportScreen", "ShanhaiLoadingClient", "ShanhaiLoadingRenderer"}) {
            String source = Files.readString(Path.of("src/main/java/com/dishanhai/gt_shanhai/client/loading/" + name + ".java"));
            // 日誌可保留開發者診斷文字；介面字串不能固定語言。
            source = source.replaceAll("(?m)^.*LogManager.*$", "");
            assertFalse(Pattern.compile("\"[^\"\\r\\n]*\\p{IsHan}[^\"\\r\\n]*\"").matcher(source).find(), name);
        }
    }

    @Test void loadingKeysHaveMatchingTranslationsAndPlaceholders() throws Exception {
        var root = Path.of("src/main/resources/assets/gt_shanhai/lang");
        var en = JsonParser.parseString(Files.readString(root.resolve("en_us.json"))).getAsJsonObject();
        for (String locale : new String[]{"zh_cn"}) {
            var translated = JsonParser.parseString(Files.readString(root.resolve(locale + ".json"))).getAsJsonObject();
            for (var entry : en.entrySet()) {
                if (!entry.getKey().startsWith("gui.gt_shanhai.loading.")) continue;
                assertTrue(translated.has(entry.getKey()), locale + ": " + entry.getKey());
                assertEquals(entry.getValue().getAsString().chars().filter(c -> c == '%').count(),
                        translated.get(entry.getKey()).getAsString().chars().filter(c -> c == '%').count(), entry.getKey());
            }
        }
    }
}
