package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Channel;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Reading;
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Status;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftJadeTest {
    private static final Channel CLEAR = new Channel(Status.CLEAR, null);
    private static final Channel UNLOADED = new Channel(Status.UNLOADED, new BlockPos(14, 100, -16));
    private static final String PREFIX = "gt_shanhai.heliolift.jade.";

    private static void message(Component component, String key, Object... args) {
        assertNotNull(component);
        var text = assertInstanceOf(TranslatableContents.class, component.getContents());
        assertEquals(PREFIX + key, text.getKey());
        assertArrayEquals(args, text.getArgs());
    }

    @Test
    void theDenominatorOnlyIncludesInspectedChannels() {
        var complete = new Reading(true, Collections.nCopies(6, CLEAR), 6, 0);
        message(HelioliftJadePanel.paths(complete), "paths", 6, 6);
        assertNull(HelioliftJadePanel.diagnostic(complete));
        var partial = new Reading(true, List.of(CLEAR, CLEAR, UNLOADED, CLEAR, CLEAR, CLEAR), 5, 1);
        message(HelioliftJadePanel.paths(partial), "partial", 5, 5, 1);
        message(HelioliftJadePanel.diagnostic(partial), "unloaded", UNLOADED.issue().toShortString());
        var unseen = Collections.nCopies(8, UNLOADED);
        message(HelioliftJadePanel.paths(new Reading(true, unseen, 0, 8)), "pending");
        var unmounted = new Reading(false, unseen, 0, 8);
        message(HelioliftJadePanel.paths(unmounted), "pending");
        // These entries point to the mount itself. They do not establish that its chunk is missing.
        assertNull(HelioliftJadePanel.diagnostic(unmounted));
    }

    @Test
    void reportTheFirstConfirmedProblemBeforeUnknowns() {
        var blocked = new Channel(Status.BLOCKED, new BlockPos(2, 94, 6));
        var lens = new Channel(Status.LENS, new BlockPos(-7, 81, 0));
        var reading = new Reading(true, List.of(UNLOADED, CLEAR, lens, blocked, CLEAR, CLEAR), 3, 1);
        message(HelioliftJadePanel.paths(reading), "partial", 3, 5, 1);
        message(HelioliftJadePanel.diagnostic(reading), "lens", lens.issue().toShortString());
        reading = new Reading(true, List.of(CLEAR, blocked, CLEAR, CLEAR, CLEAR, CLEAR), 5, 0);
        message(HelioliftJadePanel.diagnostic(reading), "blocked", blocked.issue().toShortString());
    }

    @Test
    void readyHandsDoNotRepeatConditionsAndEitherHandCanBlockUse() {
        assertNull(HelioliftJadePanel.requirement(false, false, false));
        message(HelioliftJadePanel.requirement(false, false, true), "stand");
        for (int mask = 1; mask <= 3; mask++) {
            boolean main = (mask & 1) != 0, off = (mask & 2) != 0;
            message(HelioliftJadePanel.requirement(main, off, false), "empty");
            message(HelioliftJadePanel.requirement(main, off, true), "empty_and_stand");
        }
        var rebound = Component.literal("Alt + R");
        for (boolean linked : List.of(true, false)) {
            var action = HelioliftJadePanel.action(linked, rebound);
            var text = assertInstanceOf(TranslatableContents.class, action.getContents());
            assertEquals("gt_shanhai.heliolift.ui." + (linked ? "open" : "preview"), text.getKey());
            assertArrayEquals(new Object[]{ rebound }, text.getArgs());
            message(HelioliftJadePanel.action(linked, null), "bind", Component.translatable("key.use"));
        }
    }

    @Test
    void budgetAccountsForTheIconAndTheActualJadeScale() {
        var wide = HelioliftJadePanel.measure(480, 290, 1, 8, true, true, false);
        assertTrue(wide.badge());
        assertEquals(96, wide.fit(70));
        assertEquals(124, wide.fit(123));
        assertEquals(wide.width(), wide.fit(512));
        assertTrue(HelioliftJadePanel.measure(320, 290, 1, 8, true, true, false).badge());
        var noIcon = HelioliftJadePanel.measure(480, 290, 1, 8, false, true, false);
        assertFalse(noIcon.badge());
        assertFalse(HelioliftJadePanel.measure(480, 290, 1, 8, true, false, false).badge());
        var narrow = HelioliftJadePanel.measure(480, 290, 1.7f, 8, true, true, false);
        assertTrue(narrow.usable());
        assertFalse(narrow.badge());
        assertFalse(HelioliftJadePanel.measure(320, 100, 2, 8, true, true, false).usable());
        for (int width : List.of(320, 427, 480, 960)) {
            for (float scale : List.of(.5f, 1f, 1.7f, 2f)) {
                for (boolean detailed : List.of(true, false)) {
                    var layout = HelioliftJadePanel.measure(width, 230, scale, 8, true, true, detailed);
                    int outer = layout.width() + 8 + 2 + (layout.badge() ? 3 : 19);
                    assertTrue(outer <= 230);
                    assertTrue(outer * scale <= width * .56f);
                    assertTrue(!layout.badge() || layout.usable());
                    assertTrue(layout.fit(145) <= layout.width());
                }
            }
        }
    }

    @Test
    void everyStatusAndActionHasATranslation() throws Exception {
        for (var locale : List.of("zh_cn", "zh_tw", "en_us")) {
            var path = Path.of("src/main/resources/assets/gt_shanhai/lang", locale + ".json");
            var keys = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            for (String status : List.of("unlinked", "mounted", "inspect", "paths", "partial", "pending",
                    "blocked", "lens", "unloaded", "anchor", "center", "stand", "empty", "empty_and_stand", "bind")) {
                assertTrue(keys.has(PREFIX + status), locale + " " + status);
                var value = keys.get(PREFIX + status).getAsString();
                assertFalse(value.isBlank());
                int count = switch (status) {
                    case "partial" -> 3;
                    case "paths" -> 2;
                    case "stand", "empty", "empty_and_stand", "unlinked", "pending" -> 0;
                    default -> 1;
                };
                for (int i = 1; i <= count; i++) {
                    assertTrue(value.contains("%" + i + "$s"), value);
                    value = value.replaceFirst("%" + i + "\\$s", "");
                }
                assertFalse(value.contains("%"), value);
            }
            assertTrue(keys.has("config.jade.plugin_gt_shanhai.heliolift"));
            for (String action : List.of("open", "preview")) {
                assertTrue(keys.get("gt_shanhai.heliolift.ui." + action).getAsString().contains("%1$s"));
            }
        }
    }
}
