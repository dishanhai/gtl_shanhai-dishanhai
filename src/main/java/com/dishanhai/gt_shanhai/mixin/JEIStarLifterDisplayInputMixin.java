package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay;
import mezz.jei.gui.input.UserInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "mezz.jei.gui.input.ClientInputHandler", remap = false)
abstract class JEIStarLifterDisplayInputMixin {
    @Inject(method = {"onGuiMouseClicked", "onGuiMouseReleased", "onKeyboardKeyPressedPre", "onKeyboardKeyPressedPost"},
            at = @At("HEAD"), cancellable = true)
    private void shanhai$skipHiddenOverlay(Screen screen, UserInput input, CallbackInfoReturnable<Boolean> cir) {
        if (StarLifterTerminalDisplay.hidesRecipeOverlays(screen)) cir.setReturnValue(false);
    }

    @Inject(method = "onGuiMouseDragged", at = @At("HEAD"), cancellable = true)
    private void shanhai$skipHiddenDrag(Screen screen, double x, double y, int button, double dx, double dy,
            CallbackInfoReturnable<Boolean> cir) {
        if (StarLifterTerminalDisplay.hidesRecipeOverlays(screen)) cir.setReturnValue(false);
    }

    @Inject(method = "onGuiMouseScroll", at = @At("HEAD"), cancellable = true)
    private void shanhai$skipHiddenScroll(double x, double y, double delta, CallbackInfoReturnable<Boolean> cir) {
        if (StarLifterTerminalDisplay.hidesRecipeOverlays(Minecraft.getInstance().screen)) cir.setReturnValue(false);
    }
}
