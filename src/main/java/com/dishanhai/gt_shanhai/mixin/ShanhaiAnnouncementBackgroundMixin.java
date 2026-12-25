// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.gt_shanhai.client.gui.AnnouncementLayout;
import com.dishanhai.gt_shanhai.client.gui.AnnouncementPrint;
import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiStyle;
import com.dishanhai.sh_better_ui.client.gui.search.SearchField;
import com.dishanhai.sh_better_ui.client.gui.search.SearchIndex;
import com.dishanhai.sh_common_lib.api.client.announcement.FullscreenAnnouncements;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = FullscreenAnnouncements.class, remap = false)
public abstract class ShanhaiAnnouncementBackgroundMixin {
    @WrapOperation(method = "searchField", at = @At(value = "NEW",
            target = "com/dishanhai/sh_better_ui/client/gui/search/SearchField"), require = 0)
    private static SearchField<Object> gtShanhai$search(Font font, int x, int y, int width, int height,
            SearchIndex<Object> index, Operation<SearchField<Object>> original, UiScreen screen) {
        if (!AnnouncementEdition.owns(screen) || screen.context().preferences().highContrast()) {
            return original.call(font, x, y, width, height, index);
        }
        var field = new SearchField<>(font, x, y, width, height, index, UiStyle.DEFAULT, AnnouncementEdition.preferences(screen));
        field.setBordered(false);
        return field;
    }

    @ModifyReturnValue(method = "panel", at = @At("RETURN"), require = 0)
    private static Bounds gtShanhai$column(Bounds original, UiScreen screen) {
        if (!AnnouncementEdition.owns(screen) || screen.context().preferences().highContrast()) return original;
        var page = AnnouncementPrint.layout(screen.width, screen.height);
        if (AnnouncementEdition.reader(screen)) return page;
        if (!AnnouncementEdition.history(screen)) return original;
        int space = Math.clamp(page.height() - 160, 0, 58);
        return new Bounds(page.x(), page.y() + space, page.width(), page.height() - space);
    }

    @WrapOperation(method = "drawPanel", at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementAppearance;drawPanel(Lcom/dishanhai/sh_better_ui/client/api/UiFrame;Lcom/dishanhai/sh_better_ui/client/gui/display/GraphicDisplayLayout$Bounds;)V"),
            require = 0)
    private static void gtShanhai$paper(UiFrame frame, Bounds panel, Operation<Void> draw, UiScreen screen) {
        if (!AnnouncementEdition.owns(screen) || frame.preferences().highContrast()
                || (AnnouncementEdition.reader(screen) && !AnnouncementLayout.hasSearch(screen))) {
            draw.call(frame, panel);
            return;
        }
        boolean article = AnnouncementEdition.reader(screen) && panel.height() > 100;
        var sheet = article ? new Bounds(panel.x(), panel.y() + 58, panel.width(), panel.height() - 58) : panel;
        draw.call(frame, sheet);
        if (article) {
            AnnouncementLayout.of(panel).drawMargins(screen, frame);
            int y = sheet.y();
            frame.graphics().fill(sheet.x(), y, sheet.right(), y + 1, 0xff72685d);
            int width = Math.round(sheet.width() * AnnouncementEdition.progress(screen) / 100f);
            if (width > 0) frame.graphics().fill(sheet.x(), y, sheet.x() + width, y + 1, AnnouncementEdition.CLAY);
        }
    }
}
