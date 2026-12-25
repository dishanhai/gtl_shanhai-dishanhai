package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.integration.jade.provider.PlayerInfoHudBounds;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiHudPanel;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Observe SHCLIB's final page placement. Do not resample its data or change its drawing. */
@Pseudo
@Mixin(targets = "com.dishanhai.sh_common_lib.client.hud.PlayerInfoHud", remap = false)
abstract class PlayerInfoHudBoundsMixin {
    @Inject(method = "render", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/dishanhai/sh_better_ui/client/gui/scaled/UiHudPanel;draw(" +
                    "Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;" +
                    "Lcom/dishanhai/sh_better_ui/client/gui/scaled/UiPreferences;IIF" +
                    "Lcom/dishanhai/sh_better_ui/kernel/api/UiId;)V"))
    private void gtShanhai$infoBounds(CallbackInfo ci, @Local UiHudPanel.Placement placement,
                                     @Local(ordinal = 0) int x, @Local(ordinal = 1) int y) {
        PlayerInfoHudBounds.record(x, y, placement.width(), placement.height());
    }
}
