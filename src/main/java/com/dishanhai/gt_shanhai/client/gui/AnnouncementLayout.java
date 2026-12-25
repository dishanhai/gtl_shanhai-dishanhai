package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiButton;
import com.dishanhai.sh_better_ui.client.gui.search.SearchField;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Shared coordinates for the printed columns, their scissor rectangles and hit areas. */
public record AnnouncementLayout(Bounds page, int rail) {
    public enum Mode { WIDE, COMPACT, NARROW }

    public static AnnouncementLayout of(Bounds page) {
        // SHCLIB exposes a permanent outline above 436 usable pixels. Otherwise it opens a picker.
        int rail = page.width() < 452 ? 0 : Math.clamp(page.width() * 265 / 1000, 136, 170);
        return new AnnouncementLayout(page, rail);
    }

    public static Mode mode(Bounds page) {
        if (page.width() >= 452) return Mode.WIDE;
        if (page.width() >= 352) return Mode.COMPACT;
        return Mode.NARROW;
    }

    public Mode mode() {
        return mode(page);
    }

    public static AnnouncementLayout forReader(UiScreen screen) {
        if (!AnnouncementEdition.reader(screen) || screen.context().preferences().highContrast()) return null;
        return of(AnnouncementPrint.layout(screen.width, screen.height));
    }

    public Bounds body(Bounds original) {
        if (rail == 0) return original;
        int left = page.x() + rail + 16;
        int spare = Math.max(0, page.right() - left - 8 - 260);
        int end = Math.min(22, spare / 4);
        return new Bounds(left, original.y(), Math.max(1, page.right() - left - 8 - end), Math.max(0, original.height() - 5));
    }

    public Bounds outline(Bounds original) {
        if (rail == 0) return original;
        int offset = original.height() >= 62 ? 30 : 0;
        return new Bounds(page.x() + 9, original.y() + offset, rail - 17,
                Math.max(0, original.height() - offset - 4));
    }

    public static boolean hasSearch(UiScreen screen) {
        for (var item : screen.children()) if (item instanceof SearchField<?>) return true;
        return false;
    }

    void arrange(UiScreen screen) {
        if (!hasSearch(screen)) return;
        var actions = new ArrayList<UiButton>();
        boolean footer = false;
        int headerX = page.x() + rail;
        int lift = Math.clamp((page.y() - 8) / 2, 0, 10);
        for (var item : screen.children()) {
            if (item instanceof SearchField<?> search) {
                search.setY(search.getY() - lift);
                if (rail != 0) {
                    search.setX(page.x() + 15);
                    search.setWidth(rail - 30);
                }
                footer = true;
            } else if (item instanceof UiButton button) {
                if (footer) actions.add(button);
                else {
                    button.setY(button.getY() - lift);
                    if (rail != 0) {
                        button.setX(headerX);
                        button.setWidth(Math.min(button.getWidth(), 88));
                        headerX += button.getWidth() + 4;
                    }
                }
            }
        }
        if (!actions.isEmpty()) arrangeFooter(actions);
    }

    private void arrangeFooter(List<UiButton> actions) {
        // The first action closes the reader. Preserve its location at the end of the row.
        UiButton close = actions.getFirst();
        int left = page.x() + (rail == 0 ? 8 : 15);
        int right = page.right() - (left - page.x());
        int width = Math.min(close.getWidth(), 78);
        var font = Minecraft.getInstance().font;
        int needed = width;
        for (var button : actions) {
            if (button == close) continue;
            if (button.getY() != close.getY()) return;
            needed += font.width(button.getMessage()) + 39;
        }
        if (needed > right - left) return;
        close.setWidth(width);
        close.setX(right - width);
        for (var button : actions) {
            if (button == close) continue;
            button.setX(left);
            button.setWidth(font.width(button.getMessage()) + 33);
            left += button.getWidth() + 6;
        }
    }

    public void drawMargins(UiScreen screen, UiFrame frame) {
        var gui = frame.graphics();
        int top = page.y() + 58;
        int bottom = page.bottom();
        for (var item : screen.children()) {
            if (item instanceof UiButton button && button.isSelected()) {
                bottom = button.getY() - 4;
                break;
            }
        }
        if (bottom <= top) return;
        if (rail > 0 && bottom - top >= 64) {
            gui.fill(page.x() + rail, top, page.x() + rail + 1, bottom, 0x4bd9c39f);
            var font = Minecraft.getInstance().font;
            var label = Component.translatable("sh_common_lib.announcement.outline");
            int x = page.x() + 15;
            gui.drawString(font, label, x, top + 14, 0xffd4c9b7, false);
            int rule = x + font.width(label) + 8;
            AnnouncementEdition.drawStatus(screen, frame, rule, page.x() + rail - 14, top + 14);
        }
        gui.fill(page.x(), bottom, page.right(), bottom + 1, 0x55e9d3ae);
    }
}
