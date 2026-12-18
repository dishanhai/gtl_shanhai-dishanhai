// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementCatalog;
import com.dishanhai.sh_common_lib.api.client.announcement.FullscreenAnnouncements;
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
    void illustrationKeepsClearOfHeadingSearchShortcutsAndBody() {
        assertNull(AnnouncementPrint.layout(new Bounds(0, 0, 640, 90), 160));
        assertNull(AnnouncementPrint.layout(new Bounds(0, 0, 240, 250), 160));
        assertEquals(20, AnnouncementPrint.layout(new Bounds(0, 0, 320, 250), 160).height());
        assertTrue(AnnouncementPrint.layout(new Bounds(0, 0, 624, 384), 160).height() > 20);
        for (int width = 180; width <= 640; width++) {
            var panel = new Bounds(23, 8, width, 384);
            for (int title : List.of(84, 160, 215, 400)) {
                var print = AnnouncementPrint.layout(panel, title);
                if (print == null) continue;
                assertTrue(print.x() >= panel.x() + 8 + title);
                assertTrue(print.right() <= panel.right() - 8);
                assertTrue(print.bottom() < panel.y() + 60);
                if (print.bottom() > panel.y() + 34) {
                    assertTrue(width >= 452);
                    assertTrue(print.x() >= panel.x() + 8 + 104);
                    assertTrue(print.right() < panel.right() - 8 - 214);
                }
            }
        }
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
            assertFalse(doc.body(true).contains("</details>"));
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
