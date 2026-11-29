// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api;

import com.gregtechceu.gtceu.api.item.component.IAddInformation;
import com.gregtechceu.gtceu.api.item.component.IInteractionItem;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class NetDataItemBehavior implements IInteractionItem, IAddInformation {
   public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltipComponents, TooltipFlag isAdvanced) {
      CompoundTag tag = stack.getOrCreateTag();
      if (tag.contains("adaptive_net_uuid")) {
         UUID uuid = tag.getUUID("adaptive_net_uuid");
         String name = tag.getString("adaptive_net_name");
         tooltipComponents.add(
            Component.literal("UUID: ").withStyle(ChatFormatting.GRAY).append(Component.literal(uuid.toString()).withStyle(ChatFormatting.YELLOW))
         );
         if (name.equals("everyone")) {
            tooltipComponents.add(
               Component.translatable("gtmadvancedhatch.machine.adaptive.player")
                  .withStyle(ChatFormatting.GRAY)
                  .append(Component.translatable("gtmadvancedhatch.gui.bind_uuid.everyone").withStyle(ChatFormatting.YELLOW))
            );
         } else {
            tooltipComponents.add(
               Component.translatable("gtmadvancedhatch.machine.adaptive.player")
                  .withStyle(ChatFormatting.GRAY)
                  .append(Component.literal(name).withStyle(ChatFormatting.YELLOW))
            );
         }
      }

      if (tag.contains("adaptive_net_frequency")) {
         long frequency = tag.getLong("adaptive_net_frequency");
         tooltipComponents.add(
            Component.translatable("gtmadvancedhatch.machine.adaptive.frequency")
               .withStyle(ChatFormatting.GRAY)
               .append(Component.literal(frequency + "").withStyle(ChatFormatting.AQUA))
         );
      }
   }

   public InteractionResult useOn(UseOnContext context) {
      if (context.getPlayer() == null) {
         return InteractionResult.PASS;
      } else {
         ItemStack left = context.getPlayer().getOffhandItem();
         ItemStack right = context.getItemInHand();
         if (left.is(right.getItem()) && left.hasTag()) {
            right.setTag(left.getTag());
            return InteractionResult.SUCCESS;
         } else {
            return InteractionResult.PASS;
         }
      }
   }
}
