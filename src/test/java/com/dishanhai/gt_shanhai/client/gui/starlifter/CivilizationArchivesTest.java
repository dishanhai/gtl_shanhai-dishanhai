package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.api.pack.TextAssetPack;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.gui.starlifter.CivilizationArchives.Gate.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class CivilizationArchivesTest {
    private static final List<String> CHAPTERS = List.of("01_overview", "02_eras", "03_history", "04_theories",
            "05_organizations", "06_protocols", "07_engineering", "08_frontier");

    @Test
    void bundledChaptersHaveUniqueIdsAndAllThreeTranslations() throws IOException {
        var codes = new HashSet<String>();
        var expectedKeys = new ArrayList<String>();
        for (var name : CHAPTERS) {
            var path = "engineering/civilization/" + name + ".json";
            try (var reader = resource(path)) {
                var chapter = CivilizationArchives.readChapter(new ResourceLocation("gt_shanhai", path), reader);
                expectedKeys.add(chapter.getTextKey());
                for (var entry : chapter.getEntries()) {
                    assertTrue(codes.add(entry.getCode()), entry.getCode());
                    expectedKeys.add(chapter.entryKey(entry));
                    expectedKeys.add(chapter.entryKey(entry) + ".body");
                }
            }
        }
        assertTrue(codes.containsAll(List.of("UU-CIV-FANTASIA", "UU-PΩ", "UU-P03-INHERITANCE", "UU-FR-IO")));
        expectedKeys.add(CivilizationArchives.TEXT + "tab");
        expectedKeys.add(CivilizationArchives.TEXT + "record");
        for (var status : CivilizationArchives.Status.values()) expectedKeys.add(CivilizationArchives.TEXT + "status." + status.getTextKey());
        for (var gate : CivilizationArchives.Gate.values()) {
            if (gate != PUBLIC) expectedKeys.add(CivilizationArchives.TEXT + "gate." + gate.getTextKey());
        }
        for (var locale : List.of("zh_cn", "zh_tw", "en_us")) {
            try (var reader = resource("lang/" + locale + ".json")) {
                var entries = JsonParser.parseReader(reader).getAsJsonObject();
                for (var key : expectedKeys) {
                    assertTrue(entries.has(key) && !entries.get(key).getAsString().isBlank(), locale + " / " + key);
                }
            }
        }
    }

    @Test
    void progressUsesIndependentEvidence() {
        assertTrue(PUBLIC.isOpen(false, false, false, false));
        assertFalse(FORMED.isOpen(false, false, true, true));
        assertTrue(FORMED.isOpen(true, false, false, false));
        assertTrue(FORMED.isOpen(false, true, false, false));
        assertFalse(EXTRACTED.isOpen(true, false, true, true));
        assertTrue(EXTRACTED.isOpen(false, true, false, false));
        assertFalse(LINKED.isOpen(true, true, false, true));
        assertTrue(LINKED.isOpen(true, true, true, false));
        assertFalse(LEGACY.isOpen(true, true, true, false));
        assertTrue(LEGACY.isOpen(false, false, false, true));
    }

    @Test
    void chapterReadRejectsBrokenRecordsAndDerivesPackScopedKeys() {
        var id = new ResourceLocation("example", "engineering/civilization/field_notes.json");
        var valid = """
                {"code":"EX-001", "key":"test_record", "status":"ARCHIVED", "gate":"FORMED"}
                """.strip();
        var chapter = CivilizationArchives.readChapter(id, new StringReader("{\"entries\":[" + valid + "]}"));
        assertEquals("example.civilization.chapter.field_notes", chapter.getTextKey());
        assertEquals("example.civilization.entry.test_record", chapter.entryKey(chapter.getEntries().getFirst()));
        assertThrows(IllegalArgumentException.class, () -> CivilizationArchives.readChapter(id,
                new StringReader("{\"entries\":[" + valid + "," + valid + "]}")));
        assertThrows(IllegalArgumentException.class, () -> CivilizationArchives.readChapter(id,
                new StringReader("{\"entries\":[" + valid.replace("FORMED", "UNKNOWN_GATE") + "]}")));
    }

    private InputStreamReader resource(String path) {
        var stream = path.startsWith("lang/") ? TextAssetPack.openBuiltin(path)
                : getClass().getResourceAsStream("/assets/gt_shanhai/" + path);
        assertNotNull(stream, path);
        return new InputStreamReader(stream, UTF_8);
    }
}
