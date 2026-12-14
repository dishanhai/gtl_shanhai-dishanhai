package com.dishanhai.gt_shanhai.client.gui.millennium;

import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic.Status;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

import static com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumReadingsKt.millenniumInk;
import static com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumReadingsKt.millenniumPhase;
import static com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumReadingsKt.millenniumReportArea;
import static com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumReadingsKt.millenniumReportHeading;
import static com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumReadingsKt.millenniumReportOffset;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumReadingsTest {
    @Test
    void aCachedGtPanelDoesNotImplyFreshTelemetry() {
        for (String state : new String[] {"pending", "unavailable"})
            assertEquals("unsynced_report", millenniumReportHeading(state));
        for (String state : new String[] {"unformed", "idle", "suspended", "working"})
            assertEquals("report", millenniumReportHeading(state));
        assertEquals("waiting_report", millenniumReportHeading("waiting"));
    }

    @Test
    void foldedGtSheetStaysInsideDataWorkspaceWithoutCoveringNavigationOrChrome() {
        for (int w : new int[] {320, 360, 480, 525, 640, 720, 960, 1440}) {
            for (int h : new int[] {240, 270, 280, 360, 450, 480, 540, 900}) {
                var a = new MillenniumLayout(w, h);
                // Only data pages show this sheet; the separate observation details never share it.
                WorkbenchArea workspace = a.getWorkspace(), sheet = millenniumReportArea(workspace);
                assertTrue(workspace.contains(sheet));
                assertTrue(sheet.getY() >= workspace.getY() + workspace.getHeight()/2
                        + .2 * Math.min(workspace.getWidth(), workspace.getHeight()));
                assertTrue(sheet.getHeight() >= 48);
                assertFalse(sheet.overlaps(a.getSky()));
                assertFalse(sheet.overlaps(a.getNavigation()) || sheet.overlaps(a.getDock()) || sheet.overlaps(a.getBar()));
            }
        }
    }

    @Test
    void wideRowsExposeEveryGlyphIncludingTheFinalUnitWithoutMovingShortRows() {
        for (int width : new int[] {250, 258, 424}) {
            for (int row : new int[] {1, width - 1, width, width + 1, 777, 8192}) {
                int visibleUntil = 0;
                for (int pan = 0; pan < row + width; pan += width / 2) {
                    int start = millenniumReportOffset(row, width, pan);
                    assertTrue(start <= visibleUntil);
                    if (row <= width) assertEquals(0, start);
                    visibleUntil = Math.min(row, start + width);
                }
                assertEquals(row, visibleUntil);
            }
        }
    }

    @Test
    void shellAndStoredBatchAloneDoNotMeanProduction() {
        for (Status status : Status.values()) {
            assertEquals("unformed", millenniumPhase(false, false, status));
            assertEquals("unformed", millenniumPhase(false, true, status));
            if (status != Status.SUSPEND) assertEquals("pending", millenniumPhase(true, false, status));
        }
        assertEquals("pending", millenniumPhase(true, true, null));
        assertEquals("pending", millenniumPhase(true, false, null));
        assertEquals("pending", millenniumPhase(true, true, Status.SUSPEND));
        assertEquals("suspended", millenniumPhase(true, false, Status.SUSPEND));
        assertEquals("idle", millenniumPhase(true, true, Status.IDLE));
        assertEquals("working", millenniumPhase(true, true, Status.WORKING));
        assertEquals("waiting", millenniumPhase(true, true, Status.WAITING));
    }

    @Test
    void themedReportDoesNotReformatNumbersIconsOrHoverText() {
        var detail = Component.literal("0 / 256 CWU/t");
        var style = Style.EMPTY.withFont(new ResourceLocation("gt_shanhai", "test"))
                .withColor(0x33ffff).withBold(true).withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, detail));
        var raw = "0 / 256 CWU/t · 9223372036854775807 EU/t · \uD83C\uDF1F";
        var row = millenniumInk(FormattedCharSequence.forward(raw, style));
        var out = new StringBuilder();
        assertTrue(row.accept((index, ink, point) -> {
            assertEquals(out.length(), index);
            assertEquals(style.getFont(), ink.getFont());
            assertEquals(style.isBold(), ink.isBold());
            assertSame(detail, ink.getHoverEvent().getValue(HoverEvent.Action.SHOW_TEXT));
            assertNotEquals(style.getColor(), ink.getColor());
            out.appendCodePoint(point);
            return true;
        }));
        assertEquals(raw, out.toString());
        assertFalse(row.accept((index, ink, point) -> false));
    }
}
