package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.gt_shanhai.client.gui.AnnouncementPrint;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiDotBackground;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UiDotBackground.class, remap = false)
abstract class AnnouncementSkyMixin {
    // Replace the theme pass before viewport clipping, including the shared settings page.
    @Inject(method = "renderThemed", at = @At("HEAD"), cancellable = true, require = 0)
    private void gtShanhai$sky(Screen owner, GuiGraphics gui, int width, int height,
                               UiPreferences prefs, boolean pointer, CallbackInfo ci) {
        if (!(owner instanceof UiScreen page) || !AnnouncementEdition.owns(page)) return;
        var configs = AnnouncementPresetAccess.gtShanhai$configs();
        Object preset = configs == null ? null : configs.get(AnnouncementPresetAccess.gtShanhai$preset());
        int mode = preset instanceof Enum<?> choice ? switch (choice.name()) {
            case "CLEAR" -> 2;
            case "SOLID" -> 3;
            default -> 1;
        } : 1;
        AnnouncementPrint.draw(page, gui, width, height, prefs, mode);
        ci.cancel();
    }
}
