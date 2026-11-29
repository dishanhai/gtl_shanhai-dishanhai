// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.jade;

import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.integration.jade.provider.CapabilityBlockProvider;
import com.shanhai.integration.ahatch.GTMAdvancedHatch;
import com.shanhai.integration.ahatch.api.IBatchable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

public class BatchableProvider extends CapabilityBlockProvider<Boolean> {
   protected BatchableProvider() {
      super(GTMAdvancedHatch.id("batchable_provider"));
   }

   @Nullable
   protected Boolean getCapability(Level level, BlockPos pos, @Nullable Direction side) {
      return level.getBlockEntity(pos) instanceof MetaMachineBlockEntity metaMachineBlockEntity && metaMachineBlockEntity.getMetaMachine() instanceof IBatchable ib
         ? ib.isBatchEnable()
         : null;
   }

   protected void write(CompoundTag data, Boolean capability) {
      data.putBoolean("batch_enable", capability);
   }

   protected void addTooltip(CompoundTag capData, ITooltip tooltip, Player player, BlockAccessor block, BlockEntity blockEntity, IPluginConfig config) {
      if (blockEntity instanceof MetaMachineBlockEntity metaMachineBlockEntity) {
         MetaMachine metaMachine = metaMachineBlockEntity.getMetaMachine();
         if (metaMachine instanceof IBatchable) {
            tooltip.add(
               Component.translatable("gtmadvancedhatch.gui.batch")
                  .append(
                     Component.translatable(capData.getBoolean("batch_enable") ? "gtmadvancedhatch.gui.universe.yes" : "gtmadvancedhatch.gui.universe.no")
                        .setStyle(Style.EMPTY.withColor(ChatFormatting.AQUA))
                  )
            );
         }
      }
   }
}
