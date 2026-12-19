package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.asteria.AsteriaTerminal;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay;
import mezz.jei.common.Internal;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * JEI 异步启动被取消时，覆盖层可能比 Runtime 多存活一个渲染帧。
 */
@Mixin(targets = "mezz.jei.gui.events.GuiEventHandler", remap = false)
public class JEIGuiRuntimeGuardMixin {

    @Inject(method = "onDrawScreenPost", at = @At("HEAD"), cancellable = true, remap = false)
    private void gtShanhai$skipDrawWhenUnavailable(Screen screen, GuiGraphics graphics,
            int mouseX, int mouseY, CallbackInfo ci) {
        // Render.Post still runs for the GT host after the terminal cancels Render.Pre.
        if (AsteriaTerminal.hidesRecipeOverlays(screen)
                || StellarResearchOverlay.isActive(screen)
                || StarLifterTerminalDisplay.hidesRecipeOverlays(screen)
                || Internal.getOptionalJeiRuntime().isEmpty()) {
            ci.cancel();
        }
    }

    @Inject(method = "onDrawForeground", at = @At("HEAD"), cancellable = true, remap = false)
    private void gtShanhai$skipForegroundOverTerminal(AbstractContainerScreen<?> screen, GuiGraphics graphics,
            int mouseX, int mouseY, CallbackInfo ci) {
        if (StarLifterTerminalDisplay.hidesRecipeOverlays(screen)) ci.cancel();
    }
}
