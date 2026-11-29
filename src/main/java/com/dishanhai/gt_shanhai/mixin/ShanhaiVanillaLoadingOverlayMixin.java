package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingClient;
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingState.Phase;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;
import java.util.function.Consumer;

/** Forge uses this overlay when its separate early window is disabled. */
@Mixin(value = LoadingOverlay.class, remap = false)
public abstract class ShanhaiVanillaLoadingOverlayMixin {
    @Unique private ReloadInstance shanhai$reload;
    @Unique private boolean shanhai$fadeIn;
    @Unique private long shanhai$finishedAt = -1;
    @Unique private Phase shanhai$result = Phase.LOADING;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void shanhai$observe(Minecraft minecraft, ReloadInstance reload, Consumer<Optional<Throwable>> finish,
                                 boolean fadeIn, CallbackInfo ci) {
        shanhai$reload = reload;
        shanhai$fadeIn = fadeIn;
    }

    @ModifyArg(method = {"render", "m_88315_"}, at = @At(value = "INVOKE",
            target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"), index = 0, remap = false)
    private Object shanhai$captureResult(Object argument) {
        if (shanhai$finishedAt < 0) shanhai$finishedAt = Util.getMillis();
        shanhai$result = ((Optional<?>) argument).isPresent() ? Phase.FAILED : Phase.COMPLETED;
        return argument;
    }

    @Inject(method = {"render", "m_88315_"}, at = @At("RETURN"), remap = false)
    private void shanhai$brand(GuiGraphics graphics, int mouseX, int mouseY, float tick, CallbackInfo ci) {
        ShanhaiLoadingClient.renderReloadOverlay(this, graphics, shanhai$reload, shanhai$result, shanhai$finishedAt, shanhai$fadeIn);
    }
}
