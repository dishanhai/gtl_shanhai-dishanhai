package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.search.SearchField;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keep the native caret and hit coordinates. Only center the unframed line vertically. */
@Mixin(value = SearchField.class, remap = false)
abstract class AnnouncementSearchMixin {
    @WrapOperation(method = {"renderWidget", "m_87963_"}, at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_better_ui/client/gui/search/SearchField;renderInput(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"), require = 0)
    private void gtShanhai$search(SearchField<?> field, GuiGraphics gui, int mx, int my, float tick, Operation<Void> draw) {
        var mc = Minecraft.getInstance();
        if (!(mc.screen instanceof UiScreen page) || !AnnouncementEdition.owns(page)
                || page.context().preferences().highContrast() || !page.children().contains(field)) {
            draw.call(field, gui, mx, my, tick);
            return;
        }
        int x = field.getX(), y = field.getY() + field.getHeight() - 1;
        gui.fill(x, y, x + field.getWidth(), y + 1, field.isFocused() ? AnnouncementEdition.CLAY : 0xff988e80);
        gui.pose().pushPose();
        try {
            gui.pose().translate(0, (field.getHeight() - 8) / 2, 0);
            if (!field.isFocused() && field.getValue().isEmpty()) {
                var hint = Component.translatable(AnnouncementEdition.reader(page)
                        ? "sh_common_lib.announcement.search_document" : "sh_common_lib.announcement.search_history");
                gui.drawString(mc.font, mc.font.substrByWidth(hint, field.getInnerWidth()).getString(),
                        x, field.getY(), 0xffcec6b8, false);
            } else draw.call(field, gui, mx, my, tick);
        } finally {
            gui.pose().popPose();
        }
    }
}
