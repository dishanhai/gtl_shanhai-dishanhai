package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.scaled.DarkModeTheme;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiButton;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Keep the reader's secondary actions on the page surface until interaction. */
@Mixin(value = UiButton.class, remap = false)
abstract class AnnouncementButtonMixin {
    @WrapWithCondition(method = {"renderWidget", "m_87963_"}, at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_better_ui/client/gui/scaled/DarkModeTheme;button(" +
            "Lnet/minecraft/client/gui/GuiGraphics;IIIILcom/dishanhai/sh_better_ui/client/gui/scaled/DarkModeTheme$State;" +
            "ZZFZLcom/dishanhai/sh_better_ui/client/gui/scaled/ThemeButtonStyle$Paint;Ljava/lang/Runnable;)V"),
            require = 0, remap = false)
    private boolean gtShanhai$buttonSurface(GuiGraphics gui, int x, int y, int width, int height,
            DarkModeTheme.State state, boolean primary, boolean selected, float emphasis, boolean showSelectionMarker,
            @Coerce Object paint, Runnable content) {
        if (primary || selected || state.highContrast() || !(Minecraft.getInstance().screen instanceof UiScreen page)
                || !AnnouncementEdition.reader(page) || !page.children().contains(this)) return true;

        // SHBUI samples the press immediately and respects reduced motion on release.
        if (state.hover() > 0 || state.press() > 0 || state.focused()) {
            int fill = state.press() > 0 ? 0xff503325 : 0xff242933;
            ShBetterUiApi.materials().roundedRect(gui, x, y, width, height, 3, state.focused() ? 1 : 0,
                    AnnouncementEdition.CLAY, fill);
        }
        content.run();
        return false;
    }
}
