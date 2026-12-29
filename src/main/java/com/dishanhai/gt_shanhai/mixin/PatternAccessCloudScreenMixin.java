package com.dishanhai.gt_shanhai.mixin;

import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.style.ScreenStyle;
import appeng.menu.AEBaseMenu;
import appeng.menu.implementations.PatternAccessTermMenu;
import com.dishanhai.gt_shanhai.client.gui.terminal.PatternAccessCloudButton;
import com.dishanhai.gt_shanhai.network.StellarCloudTerminalNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** AE2 and ExtendedAE share the menu hierarchy but use different terminal screens. */
@Mixin(value = AEBaseScreen.class, remap = false)
public abstract class PatternAccessCloudScreenMixin {
    @Shadow
    protected abstract <B extends Button> B addToLeftToolbar(B button);

    @Inject(method = "<init>(Lappeng/menu/AEBaseMenu;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/network/chat/Component;Lappeng/client/gui/style/ScreenStyle;)V",
            at = @At("TAIL"), remap = false)
    private void gtShanhai$addCloudLibrary(AEBaseMenu menu, Inventory inventory, Component title,
            ScreenStyle style, CallbackInfo ci) {
        if (!(menu instanceof PatternAccessTermMenu terminal)) return;
        var listener = Minecraft.getInstance().getConnection();
        if (listener == null || !StellarCloudTerminalNetwork.supported(listener.getConnection())) return;
        addToLeftToolbar(new PatternAccessCloudButton(terminal));
    }
}
