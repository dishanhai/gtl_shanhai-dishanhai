package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.integration.jade.provider.StellarJadeProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

@Pseudo
@Mixin(targets = "com.gregtechceu.gtceu.integration.jade.provider.RecipeOutputProvider", remap = false)
public abstract class StellarJadeRecipeOutputMixin {
    @Inject(method = "addTooltip", at = @At("HEAD"), cancellable = true, require = 0)
    private void gtShanhai$skipAdaptedBatch(CompoundTag tag, ITooltip tooltip, Player player, BlockAccessor block,
                                           BlockEntity entity, IPluginConfig config, CallbackInfo ci) {
        if (StellarJadeProvider.usesStructuredRecipeOutput(block, config, tag)) ci.cancel();
    }
}
