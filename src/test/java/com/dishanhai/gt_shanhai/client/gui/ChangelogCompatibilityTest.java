// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementCatalog;
import com.dishanhai.sh_common_lib.api.client.announcement.FullscreenAnnouncements;
import com.dishanhai.sh_common_lib.api.ulk.markdown.Markdown;
import com.dishanhai.sh_common_lib.api.ulk.markdown.MarkdownDocument.Details;
import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.lang.reflect.Modifier;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChangelogCompatibilityTest {
    @TempDir
    Path directory;

    @Test
    void sharedAnnouncementStillExposesThePanelRenderHook() throws Exception {
        var method = FullscreenAnnouncements.class.getDeclaredMethod("drawPanel", UiScreen.class, UiFrame.class);
        assertTrue(Modifier.isStatic(method.getModifiers()));
        assertEquals(void.class, method.getReturnType());
    }

    @Test
    void skyLeavesRoomForTheOutlineAndCompactControls() {
        assertEquals(new Bounds(8, 8, 344, 234), AnnouncementPrint.layout(360, 250));
        assertEquals(new Bounds(32, 34, 576, 358), AnnouncementPrint.layout(640, 400));
        for (int width = 280; width <= 960; width++) {
            for (int height : List.of(180, 240, 270, 320, 400, 720, 1080)) {
                var panel = AnnouncementPrint.layout(width, height);
                assertTrue(panel.x() >= 8 && panel.right() <= width - 8);
                assertTrue(panel.width() <= 640);
                assertTrue(panel.width() >= Math.min(452, width - 16));
                assertEquals(height - 8, panel.bottom());
                assertTrue(panel.height() >= Math.min(270, height - 16));
                if (height <= 280) assertEquals(8, panel.y());
            }
        }
    }

    @Test
    void columnsKeepSearchAndOutlineClearOfTheReadingMeasure() {
        for (int width = 280; width <= 960; width++) {
            var panel = AnnouncementPrint.layout(width, 400);
            var grid = AnnouncementLayout.of(panel);
            for (int height : List.of(0, 40, 62, 120, 246)) {
                var original = new Bounds(panel.x() + 8, panel.y() + 60, panel.width() - 16, height);
                var body = grid.body(original);
                assertTrue(body.x() >= original.x() && body.right() <= original.right());
                assertTrue(body.width() >= Math.min(260, original.width()));
                if (grid.rail() == 0) assertEquals(original, body);
                else {
                    var outline = grid.outline(original);
                    assertTrue(outline.right() + 12 <= body.x());
                    assertTrue(outline.bottom() <= original.bottom());
                    assertTrue(grid.rail() + 18 + 88 < panel.width());
                    if (height >= 62) assertTrue(outline.y() >= original.y() + 28);
                }
            }
        }
    }

    @Test
    void starfieldReaderGivesTheOutlineAndTheTextSeparateMeasures() {
        var wide = AnnouncementLayout.of(AnnouncementPrint.layout(640, 400));
        var viewport = new Bounds(40, 94, 560, 264);
        assertEquals(152, wide.rail());
        assertEquals(new Bounds(41, 124, 135, 230), wide.outline(viewport));
        assertEquals(new Bounds(200, 94, 378, 259), wide.body(viewport));
        assertEquals(0, AnnouncementLayout.of(new Bounds(0, 0, 451, 300)).rail());
        assertTrue(AnnouncementLayout.of(new Bounds(0, 0, 452, 300)).rail() > 0);
    }

    @Test
    void progressOnlyReachesOneHundredAtTheBottom() {
        assertEquals(100, AnnouncementEdition.percent(0, 0));
        assertEquals(0, AnnouncementEdition.percent(-10, 600));
        assertEquals(50, AnnouncementEdition.percent(300, 600));
        assertEquals(99, AnnouncementEdition.percent(599, 600));
        assertEquals(100, AnnouncementEdition.percent(600, 600));
        assertEquals(100, AnnouncementEdition.percent(700, 600));
    }

    @Test
    void editorialReaderSelectsSemanticLayoutModes() {
        assertEquals(AnnouncementLayout.Mode.NARROW, AnnouncementLayout.mode(new Bounds(0, 0, 351, 300)));
        assertEquals(AnnouncementLayout.Mode.COMPACT, AnnouncementLayout.mode(new Bounds(0, 0, 352, 300)));
        assertEquals(AnnouncementLayout.Mode.COMPACT, AnnouncementLayout.mode(new Bounds(0, 0, 451, 300)));
        assertEquals(AnnouncementLayout.Mode.WIDE, AnnouncementLayout.mode(new Bounds(0, 0, 452, 300)));
    }

    @Test
    void onlyTheFivePointZeroIssueGetsTheSpecialSky() {
        assertTrue(AnnouncementEdition.special("5.0.0"));
        assertTrue(AnnouncementEdition.special("5.0"));
        for (String other : List.of("", "4.9.5", "5.0.1", "5.1.0", "5.0.0-test", "6.0.0")) {
            assertFalse(AnnouncementEdition.special(other));
        }
    }

    @Test
    void illustrationSettlesAndReducedMotionStartsOnTheSameFinalFrame() {
        assertEquals(0f, AnnouncementPrint.phase(-1, false));
        assertEquals(0f, AnnouncementPrint.phase(99, false));
        assertTrue(AnnouncementPrint.phase(300, false) > 0f);
        float end = AnnouncementPrint.phase(700, false);
        assertEquals(7f / 48f, end);
        for (long elapsed : new long[]{0, 99, 100, 450, 700, 800, 4800, Long.MAX_VALUE}) {
            assertEquals(end, AnnouncementPrint.phase(elapsed, true));
            assertEquals(1f, AnnouncementPrint.progress(elapsed, true));
            if (elapsed >= 700) assertEquals(end, AnnouncementPrint.phase(elapsed, false));
        }
        assertEquals(0f, AnnouncementPrint.progress(0, false));
        assertEquals(3f / 7f, AnnouncementPrint.progress(225, false));
        assertEquals(1f, AnnouncementPrint.progress(525, false));
        assertEquals(1f, AnnouncementPrint.progress(Long.MAX_VALUE, false));
    }

    @Test
    void inkAndAccentMeetBodyContrastAtNight() {
        double night = luminance(AnnouncementEdition.NIGHT);
        for (int color : new int[]{AnnouncementEdition.INK, AnnouncementEdition.CLAY}) {
            assertTrue((luminance(color) + .05) / (night + .05) >= 4.5);
        }
    }

    private static double luminance(int color) {
        return .2126 * linear(color >> 16) + .7152 * linear(color >> 8) + .0722 * linear(color);
    }

    private static double linear(int value) {
        double v = (value & 255) / 255.;
        return v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4);
    }

    @Test
    void upgradePreservesHistoryAndPresentsBothLanguages() throws Exception {
        for (String version : List.of("4.9.4", "4.9.5", "5.0.0")) {
            var file = Path.of("config/gt_shanhai/changelog/Update-" + version + ".md");
            Files.copy(file, directory.resolve(file.getFileName()));
        }
        Files.writeString(directory.resolve("changelog_seen.txt"), "4.9.5");
        var catalog = new AnnouncementCatalog(directory);
        var documents = catalog.documents();
        assertEquals(List.of("5.0.0", "4.9.5", "4.9.4"),
                documents.stream().map(AnnouncementCatalog.Document::version).toList());
        for (var doc : documents.subList(0, 2)) {
            assertTrue(doc.enabled());
            assertTrue(doc.hasEnglish());
            assertEquals(4, doc.links().size());
            assertTrue(doc.title(false).endsWith("更新公告"));
            assertTrue(doc.title(true).endsWith("Release Notes"));
            assertFalse(doc.body(false).contains("<!-- lang:en -->"));
            if (doc.version().equals("5.0.0")) {
                assertFalse(doc.body(true).contains("<summary>English release notes</summary>"));
                assertEquals(List.of("Full dependency versions and environment", "Sponsorship timeline, roster, and contributors"),
                        Markdown.parse(doc.body(true)).blocks().stream()
                                .filter(Details.class::isInstance).map(Details.class::cast)
                                .map(details -> details.summary().plainText()).toList());
            } else assertFalse(doc.body(true).contains("</details>"));
        }
        assertTrue(documents.get(0).body(false).contains("铂定向解构"));
        assertTrue(documents.get(0).body(true).contains("Targeted Platinum"));
        assertTrue(documents.get(1).body(false).contains("归墟事件视界稳定矩阵"));
        assertTrue(documents.get(1).body(true).contains("Event Horizon Stabilization Matrix"));
        assertEquals("4.9.5", catalog.seenVersion());
        assertTrue(catalog.markSeen(documents.get(0)));
        assertEquals("5.0.0", new AnnouncementCatalog(directory).seenVersion());
    }

    @Test
    void readsExistingBilingualChangelog() throws Exception {
        var source = Path.of("config/gt_shanhai/changelog/Update-4.9.1.md");
        Files.copy(source, directory.resolve(source.getFileName()));
        var document = new AnnouncementCatalog(directory).documents().get(0);

        assertEquals("4.9.1", document.version());
        assertEquals("gt_shanhai 4.9.1 更新公告", document.title(false));
        assertEquals("gt_shanhai 4.9.1 Release Notes", document.title(true));
        assertTrue(document.body(false).contains("## 联机兼容"));
        assertTrue(document.body(true).contains("## Multiplayer Compatibility"));
        assertFalse(document.body(true).contains("</details>"));
        assertEquals(7, document.links().size());
        assertTrue(document.links().get(0).label(true).contains("GitHub Repository"));
    }

    @Test
    void sortsByFileVersionAndReusesExistingSeenFile() throws Exception {
        Files.writeString(directory.resolve("Update-4.9.0.md"), "# Old");
        Path nested = Files.createDirectory(directory.resolve("history"));
        Path latest = nested.resolve("Update-4.10.0.md");
        Files.writeString(latest, "---\nversion: current\nenabled: false\n---\n# New");
        Path seen = directory.resolve("changelog_seen.txt");
        Files.writeString(seen, "4.9.0\n");

        var catalog = new AnnouncementCatalog(directory);
        var document = catalog.documents().get(0);
        assertEquals("current", document.version());
        assertFalse(document.enabled());
        assertEquals("4.9.0", catalog.seenVersion());

        assertTrue(catalog.markSeen(document));
        assertEquals("current", Files.readString(seen));
        assertEquals("current", new AnnouncementCatalog(directory).seenVersion());
    }
}
