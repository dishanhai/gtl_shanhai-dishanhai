// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.mixin.buildinggadgets;

import com.direwolf20.buildinggadgets2.common.blockentities.RenderBlockBE;
import com.direwolf20.buildinggadgets2.setup.Registration;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(
   value = {RenderBlockBE.class},
   remap = false,
   priority = 900
)
public class RenderBlockBEMixin extends BlockEntity {
   public RenderBlockBEMixin(BlockPos pos, BlockState state) {
      super((BlockEntityType)Registration.RenderBlock_BE.get(), pos, state);
   }

   @Inject(
      remap = false,
      method = {"tickServer"},
      at = {@At("TAIL")}
   )
   private void tickServerMixin(CallbackInfo ci) {
      if (this.level != null) {
         BlockEntity blockEntity = this.level.getBlockEntity(this.getBlockPos());
         if (blockEntity != null) {
            blockEntity.clearRemoved();
         }
      }
   }
}
