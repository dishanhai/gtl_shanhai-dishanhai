// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.ChangelogClientEvents;
import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_common_lib.api.client.announcement.FullscreenAnnouncements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FullscreenAnnouncements.class, remap = false)
public abstract class ShanhaiAnnouncementBackgroundMixin {
    @Inject(method = "drawPanel", at = @At("HEAD"), remap = false, require = 0)
    private static void gtShanhai$drawBackground(UiScreen screen, UiFrame frame, CallbackInfo ci) {
        ChangelogClientEvents.renderBackground(screen, frame);
    }
}
