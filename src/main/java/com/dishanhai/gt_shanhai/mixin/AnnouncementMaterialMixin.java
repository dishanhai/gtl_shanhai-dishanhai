package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementAppearance;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** GTSH prints its ink directly into the full-screen sky, including the appearance preview. */
@Mixin(value = AnnouncementAppearance.class, remap = false)
abstract class AnnouncementMaterialMixin {
    @Inject(method = "drawPanel", at = @At("HEAD"), cancellable = true, require = 0)
    private static void gtShanhai$noGlass(UiFrame frame, Bounds area, CallbackInfo ci) {
        if (Minecraft.getInstance().screen instanceof UiScreen page && AnnouncementEdition.owns(page)
                && !frame.preferences().highContrast()) ci.cancel();
    }
}
