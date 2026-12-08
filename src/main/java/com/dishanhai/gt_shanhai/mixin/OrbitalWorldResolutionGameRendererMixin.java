// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalWorldResolution;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = GameRenderer.class, remap = false)
public abstract class OrbitalWorldResolutionGameRendererMixin {
    @Group(name = "orbitalWorldRender", min = 1, max = 1)
    @WrapOperation(method = "render(FJZ)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V",
            remap = false), require = 0, remap = false)
    private void shanhai$renderWorldNamed(GameRenderer renderer, float partialTick, long finishNanoTime,
                                         PoseStack pose, Operation<Void> original) {
        shanhai$renderWorld(renderer, partialTick, finishNanoTime, pose, original);
    }

    @Group(name = "orbitalWorldRender", min = 1, max = 1)
    @WrapOperation(method = "m_109093_(FJZ)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;m_109089_(FJLcom/mojang/blaze3d/vertex/PoseStack;)V",
            remap = false), require = 0, remap = false)
    private void shanhai$renderWorldSrg(GameRenderer renderer, float partialTick, long finishNanoTime,
                                       PoseStack pose, Operation<Void> original) {
        shanhai$renderWorld(renderer, partialTick, finishNanoTime, pose, original);
    }

    private static void shanhai$renderWorld(GameRenderer renderer, float partialTick, long finishNanoTime,
                                             PoseStack pose, Operation<Void> original) {
        try (var ignored = StarLifterProfile.begin("Chaos.World3D", true)) {
            boolean scoped = OrbitalWorldResolution.begin(renderer);
            boolean completed = false;
            try {
                original.call(renderer, partialTick, finishNanoTime, pose);
                completed = true;
            } finally {
                if (scoped) OrbitalWorldResolution.end(completed);
            }
        }
    }

    // Wrap the clear itself so other world hooks injected before it still draw into the same world target.
    @WrapOperation(method = {"renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V",
            "m_109089_(FJLcom/mojang/blaze3d/vertex/PoseStack;)V"}, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V", remap = false), remap = false)
    private void shanhai$presentBeforeHand(int mask, boolean onOsx, Operation<Void> original) {
        OrbitalWorldResolution.present();
        original.call(mask, onOsx);
    }

    @Inject(method = {"close()V", "reloadShaders(Lnet/minecraft/server/packs/resources/ResourceProvider;)V",
            "m_172767_(Lnet/minecraft/server/packs/resources/ResourceProvider;)V"}, at = @At("HEAD"), remap = false)
    private void shanhai$releaseWorldTarget(CallbackInfo ci) {
        OrbitalWorldResolution.release();
    }
}
