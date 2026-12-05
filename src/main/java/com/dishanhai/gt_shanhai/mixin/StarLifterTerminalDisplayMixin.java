package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ModularUIGuiContainer.class, remap = false)
abstract class StarLifterTerminalDisplayMixin {
    @WrapMethod(method = {"removed", "m_7861_"}, remap = false)
    private void shanhai$suspendDuringRecipeLookup(Operation<Void> original) {
        if (!StarLifterTerminalDisplay.suspendsRemoval((Screen) (Object) this)) original.call();
    }

    @WrapOperation(method = {"render", "m_88315_"}, at = {
            @At(value = "INVOKE", target = "Lcom/lowdragmc/lowdraglib/gui/modular/ModularUIGuiContainer;renderBackground(Lnet/minecraft/client/gui/GuiGraphics;)V"),
            @At(value = "INVOKE", target = "Lcom/lowdragmc/lowdraglib/gui/modular/ModularUIGuiContainer;m_280273_(Lnet/minecraft/client/gui/GuiGraphics;)V")
    }, remap = false)
    private void shanhai$keepFullscreenBackdropOutsideProjection(ModularUIGuiContainer screen, GuiGraphics graphics,
                                                                  Operation<Void> original) {
        // The workbench owns the entire backdrop while the native container retains its slots.
        if (!StarLifterTerminalDisplay.isActive(screen)) original.call(screen, graphics);
    }

    @WrapOperation(method = {"render", "m_88315_"}, at = @At(value = "INVOKE",
            target = "Lcom/lowdragmc/lowdraglib/LDLib;isEmiLoaded()Z"), remap = false, require = 0)
    private boolean shanhai$hideEmiForTerminal(Operation<Boolean> original) {
        return !StarLifterTerminalDisplay.hidesRecipeOverlays((Screen) (Object) this) && original.call();
    }

    @WrapMethod(method = {"mouseClicked", "m_6375_"}, remap = false)
    private boolean shanhai$terminalPress(double x, double y, int button, Operation<Boolean> original) {
        var screen = (Screen) (Object) this;
        return StarLifterTerminalDisplay.press(screen, x, y, button)
                || StarLifterTerminalDisplay.blocksBootPointer(screen, x, y, button)
                || original.call(x, y, button);
    }

    @WrapMethod(method = {"mouseReleased", "m_6348_"}, remap = false)
    private boolean shanhai$terminalRelease(double x, double y, int button, Operation<Boolean> original) {
        var screen = (Screen) (Object) this;
        return StarLifterTerminalDisplay.release(screen, x, y, button)
                || StarLifterTerminalDisplay.blocksBootPointer(screen, x, y, button)
                || original.call(x, y, button);
    }

    @WrapMethod(method = {"mouseDragged", "m_7979_"}, remap = false)
    private boolean shanhai$terminalDrag(double x, double y, int button, double dx, double dy, Operation<Boolean> original) {
        var screen = (Screen) (Object) this;
        return StarLifterTerminalDisplay.drag(screen, x, y, button, dx, dy)
                || StarLifterTerminalDisplay.bootLocked(screen) || original.call(x, y, button, dx, dy);
    }

    @WrapMethod(method = {"mouseScrolled", "m_6050_"}, remap = false)
    private boolean shanhai$terminalScroll(double x, double y, double delta, Operation<Boolean> original) {
        var screen = (Screen) (Object) this;
        return StarLifterTerminalDisplay.scroll(screen, x, y, delta)
                || StarLifterTerminalDisplay.bootScroll(screen, x, y, delta) || original.call(x, y, delta);
    }

    @WrapMethod(method = {"keyPressed", "m_7933_"}, remap = false)
    private boolean shanhai$leaveTerminalFullscreen(int key, int scan, int modifiers, Operation<Boolean> original) {
        var screen = (Screen) (Object) this;
        return StarLifterTerminalDisplay.key(screen, key, scan, modifiers)
                || StarLifterTerminalDisplay.bootKey(screen, key)
                || original.call(key, scan, modifiers);
    }

    @WrapMethod(method = {"charTyped", "m_5534_"}, remap = false)
    private boolean shanhai$terminalText(char codePoint, int modifiers, Operation<Boolean> original) {
        var screen = (Screen) (Object) this;
        return StarLifterTerminalDisplay.typed(screen, codePoint, modifiers)
                || StarLifterTerminalDisplay.bootLocked(screen) || original.call(codePoint, modifiers);
    }
}
