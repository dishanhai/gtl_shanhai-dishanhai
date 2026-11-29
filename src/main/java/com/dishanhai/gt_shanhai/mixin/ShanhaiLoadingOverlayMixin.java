package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingClient;
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingState.Phase;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraftforge.client.loading.ForgeLoadingOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.Optional;

/** 山海：保留 Forge 完成與錯誤回呼，只在原生繪製後接管視覺。 */
@Mixin(value = ForgeLoadingOverlay.class, remap = false)
public abstract class ShanhaiLoadingOverlayMixin {
    @Shadow @Final private ReloadInstance reload;
    @Shadow private long fadeOutStart;
    @Unique private Phase shanhai$phase = Phase.LOADING;

    @ModifyArg(method = {"render", "m_88315_"}, at = @At(value = "INVOKE",
            target = "Ljava/util/function/Consumer;accept(Ljava/lang/Object;)V"), index = 0, remap = false)
    private Object shanhai$captureResult(Object argument) {
        shanhai$phase = ((Optional<?>) argument).isPresent() ? Phase.FAILED : Phase.COMPLETED;
        return argument;
    }

    @Inject(method = {"render", "m_88315_"}, at = @At("RETURN"), remap = false)
    private void shanhai$startup(GuiGraphics graphics, int mouseX, int mouseY, float tick, CallbackInfo ci) {
        ShanhaiLoadingClient.renderReloadOverlay(this, graphics, reload, shanhai$phase, fadeOutStart, false);
    }
}
