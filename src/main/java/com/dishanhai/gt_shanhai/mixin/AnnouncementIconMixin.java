package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.gt_shanhai.client.gui.AnnouncementPrint;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicIcon;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GraphicIcon.class, remap = false)
abstract class AnnouncementIconMixin {
    @Inject(method = "draw(Lnet/minecraft/client/gui/GuiGraphics;IIIILcom/dishanhai/sh_better_ui/client/gui/scaled/UiPreferences;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void gtShanhai$ink(GuiGraphics gui, int x, int y, int scale, int argb, UiPreferences prefs, CallbackInfo ci) {
        if (Minecraft.getInstance().screen instanceof UiScreen page && AnnouncementEdition.owns(page)
                && AnnouncementPrint.drawIcon(page, (GraphicIcon) (Object) this, gui, x, y, scale, argb, prefs)) {
            ci.cancel();
        }
    }
}
