// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.buildinggadgets;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEItems;
import appeng.crafting.pattern.ProcessingPatternItem;
import com.direwolf20.buildinggadgets2.api.gadgets.GadgetTarget;
import com.direwolf20.buildinggadgets2.common.items.GadgetCopyPaste;
import com.direwolf20.buildinggadgets2.common.worlddata.BG2Data;
import com.direwolf20.buildinggadgets2.util.DimBlockPos;
import com.direwolf20.buildinggadgets2.util.GadgetNBT;
import com.direwolf20.buildinggadgets2.util.GadgetUtils;
import com.direwolf20.buildinggadgets2.util.MagicHelpers;
import com.direwolf20.buildinggadgets2.util.Styles;
import com.direwolf20.buildinggadgets2.util.VectorHelper;
import com.direwolf20.buildinggadgets2.util.context.ItemActionContext;
import com.direwolf20.buildinggadgets2.util.datatypes.StatePos;
import com.direwolf20.buildinggadgets2.util.datatypes.TagPos;
import com.direwolf20.buildinggadgets2.util.modes.BaseMode;
import com.direwolf20.buildinggadgets2.util.modes.Copy;
import com.direwolf20.buildinggadgets2.util.modes.Paste;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.lowdragmc.lowdraglib.LDLib;
import com.shanhai.integration.ahatch.GTMAdvancedHatch;
import com.shanhai.integration.ahatch.config.AHConfig;
import com.shanhai.integration.ahatch.integration.buildinggadgets.util.AdjusteTagUtil;
import com.shanhai.integration.ahatch.integration.buildinggadgets.util.BuildingUtilsGT;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

public class GadgetCopyPasteGT extends GadgetCopyPaste {
   @OnlyIn(Dist.CLIENT)
   public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
      Minecraft mc = Minecraft.getInstance();
      if (level != null && mc.player != null) {
         boolean sneakPressed = Screen.hasShiftDown();
         if (!sneakPressed) {
            tooltip.add(Component.translatable("buildinggadgets2.tooltips.holdshift", new Object[]{"shift"}).withStyle(ChatFormatting.GRAY));
         } else {
            DimBlockPos boundTo = GadgetNBT.getBoundPos(stack);
            if (boundTo != null) {
               tooltip.add(
                  Component.translatable(
                        "buildinggadgets2.tooltips.boundto", new Object[]{boundTo.levelKey.location().getPath(), "[" + boundTo.blockPos.toShortString() + "]"}
                     )
                     .setStyle(Styles.GOLD)
               );
            }
         }

         stack.getCapability(ForgeCapabilities.ENERGY, (Direction)null)
            .ifPresent(
               energy -> {
                  MutableComponent energyText = !sneakPressed
                     ? Component.translatable(
                        "buildinggadgets2.tooltips.energy",
                        new Object[]{MagicHelpers.tidyValue(energy.getEnergyStored()), MagicHelpers.tidyValue(energy.getMaxEnergyStored())}
                     )
                     : Component.translatable(
                        "buildinggadgets2.tooltips.energy",
                        new Object[]{String.format("%,d", energy.getEnergyStored()), String.format("%,d", energy.getMaxEnergyStored())}
                     );
                  tooltip.add(energyText.withStyle(ChatFormatting.GREEN));
               }
            );
         tooltip.add(Component.translatable("item.buildinggadgets2.partern_copy_tooltip").withStyle(ChatFormatting.GOLD));
         if (GadgetNBT.getPasteReplace(stack)) {
            tooltip.add(Component.translatable("buildinggadgets2.voidwarning").withStyle(ChatFormatting.RED));
         }

         String templateName = GadgetNBT.getTemplateName(stack);
         if (!templateName.isEmpty()) {
            tooltip.add(Component.translatable("buildinggadgets2.templatename", new Object[]{templateName}).withStyle(ChatFormatting.AQUA));
         }
      }
   }

   public int getEnergyMax() {
      return AHConfig.INSTANCE.buildingGadgetMaxPower;
   }

   InteractionResultHolder<ItemStack> onAction(ItemActionContext context) {
      ItemStack gadget = context.stack();
      BaseMode mode = GadgetNBT.getMode(gadget);
      if (mode.getId().getPath().equals("copy")) {
         GadgetNBT.setCopyStartPos(gadget, context.pos());
         this.buildAndStore(context, gadget);
         return InteractionResultHolder.success(gadget);
      } else if (mode.getId().getPath().equals("paste")) {
         UUID uuid = GadgetNBT.getUUID(gadget);
         BG2Data bg2Data = BG2Data.get(Objects.requireNonNull(context.player().level().getServer()).overworld());
         ArrayList<StatePos> buildList = bg2Data.getCopyPasteList(uuid, false);
         ArrayList<TagPos> tagList = bg2Data.peekTEMap(uuid);
         BuildingUtilsGT.buildWithTileData(
            context.level(),
            context.player(),
            buildList,
            getHitPos(context).above().offset(GadgetNBT.getRelativePaste(gadget)),
            tagList,
            gadget,
            true,
            false
         );
         return InteractionResultHolder.success(gadget);
      } else {
         return InteractionResultHolder.pass(gadget);
      }
   }

   InteractionResultHolder<ItemStack> onShiftAction(ItemActionContext context) {
      ItemStack gadget = context.stack();
      BaseMode mode = GadgetNBT.getMode(gadget);
      if (mode.getId().getPath().equals("copy")) {
         GadgetNBT.setCopyEndPos(gadget, context.pos());
         this.buildAndStore(context, gadget);
      } else if (!mode.equals(new Paste())) {
         return InteractionResultHolder.pass(gadget);
      }

      return InteractionResultHolder.success(gadget);
   }

   public void buildAndStore(ItemActionContext context, ItemStack gadget) {
      ArrayList<StatePos> buildList = new Copy().collect(context.hitResult().getDirection(), context.player(), context.pos(), Blocks.AIR.defaultBlockState());
      UUID uuid = GadgetNBT.getUUID(gadget);
      GadgetNBT.setCopyUUID(gadget);
      BG2Data bg2Data = BG2Data.get(Objects.requireNonNull(context.player().level().getServer()).overworld());
      bg2Data.addToCopyPaste(uuid, buildList);
      ArrayList<TagPos> teData = new ArrayList<>();
      Level level = context.level();

      for (StatePos statePos : buildList) {
         BlockPos blockPos = statePos.pos.offset(GadgetNBT.getCopyStartPos(gadget));
         BlockEntity blockEntity = level.getBlockEntity(blockPos);
         if (AdjusteTagUtil.isModBlackListBlock(statePos.state) || AdjusteTagUtil.isModBlackListTag(blockEntity)) {
            statePos.state = Blocks.AIR.defaultBlockState();
         } else if (blockEntity != null) {
            CompoundTag blockTag = blockEntity.saveWithFullMetadata();
            GTMAdvancedHatch.LOGGER.info("blockTag: {}", blockTag);
            if (!AdjusteTagUtil.isModBlackListTag(blockEntity)) {
               if (blockEntity instanceof MetaMachineBlockEntity || statePos.state.getBlock() instanceof MetaMachineBlock) {
                  blockTag = AdjusteTagUtil.gtEmptyTagContent(blockTag);
               }

               blockTag = AdjusteTagUtil.getEmptyStorageTag(blockTag);
               GTMAdvancedHatch.LOGGER.info("after blockTag: {}", blockTag);
               TagPos tagPos = new TagPos(blockTag, blockPos.subtract(GadgetNBT.getCopyStartPos(gadget)));
               teData.add(tagPos);
            }
         }
      }

      bg2Data.addToTEMap(uuid, teData);
      context.player().displayClientMessage(Component.translatable("buildinggadgets2.messages.copyblocks", new Object[]{buildList.size()}), true);
   }

   public GadgetTarget gadgetTarget() {
      return GadgetTarget.COPYPASTE;
   }

   public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
      ItemStack gadget = player.getItemInHand(hand);
      if (level.isClientSide()) {
         return InteractionResultHolder.success(gadget);
      } else {
         BlockHitResult lookingAt = VectorHelper.getLookingAt(player, gadget);
         if (level.getBlockState(lookingAt.getBlockPos()).isAir() && GadgetNBT.getAnchorPos(gadget).equals(GadgetNBT.nullPos)) {
            return InteractionResultHolder.success(gadget);
         } else {
            ItemActionContext context = new ItemActionContext(lookingAt.getBlockPos(), lookingAt, player, level, hand, gadget);
            if (player.isShiftKeyDown()) {
               if (GadgetNBT.getSetting(gadget, "bind")) {
                  ItemStack offhandItem = player.getOffhandItem();
                  if (offhandItem.is(((ItemLike)AEItems.BLANK_PATTERN).asItem())
                     || offhandItem.is(((ItemLike)AEItems.PROCESSING_PATTERN).asItem())
                     || offhandItem.is(((ItemLike)AEItems.CRAFTING_PATTERN).asItem())
                     || offhandItem.is(((ItemLike)AEItems.SMITHING_TABLE_PATTERN).asItem())
                     || offhandItem.is(((ItemLike)AEItems.STONECUTTING_PATTERN).asItem())) {
                     if (offhandItem.getCount() != 1) {
                        if (LDLib.isClient()) {
                           player.sendSystemMessage(Component.translatable("item.buildinggadgets2.partern_copy_message"));
                        }

                        return InteractionResultHolder.fail(gadget);
                     } else {
                        GenericStack[] materialList = this.getMaterialList(level, player, gadget);
                        if (materialList.length > 0) {
                           if (!offhandItem.hasTag()) {
                              GTMAdvancedHatch.LOGGER.info(offhandItem.toString());
                           }

                           GenericStack out = Arrays.stream(materialList)
                              .filter(
                                 a -> a.what() instanceof AEItemKey aeItemKey
                                    && aeItemKey.getItem() instanceof MetaMachineItem mitem
                                    && mitem.getDefinition() instanceof MultiblockMachineDefinition
                              )
                              .findAny()
                              .orElse(null);
                           if (out == null) {
                              out = Arrays.stream(materialList).filter(a -> a.what() instanceof AEItemKey).findAny().orElse(null);
                              if (out == null) {
                                 out = GenericStack.fromItemStack(
                                    new ItemStack(gadget.getItem()).setHoverName(Component.translatable("item.buildinggadgets2.partern.0"))
                                 );
                              } else {
                                 out = GenericStack.fromItemStack(
                                    ((AEItemKey)out.what()).toStack().setHoverName(Component.translatable("item.buildinggadgets2.partern.1"))
                                 );
                              }
                           } else {
                              ItemStack itemStack = ((AEItemKey)out.what())
                                 .toStack()
                                 .setHoverName(
                                    Component.empty()
                                       .append(out.what().getDisplayName())
                                       .append(Component.literal("x %d ".formatted(out.amount())))
                                       .append(Component.translatable("item.buildinggadgets2.partern.2"))
                                 );
                              out = new GenericStack(GenericStack.fromItemStack(itemStack).what(), out.amount());
                           }

                           ItemStack is = ((ProcessingPatternItem)((ItemLike)AEItems.PROCESSING_PATTERN).asItem()).encode(materialList, new GenericStack[]{out});
                           is.getOrCreateTag().putString("encodePlayer", player.getName().getString());
                           player.setItemInHand(InteractionHand.OFF_HAND, is);
                        }

                        return InteractionResultHolder.success(gadget);
                     }
                  } else if (this.bindToInventory(level, player, gadget, lookingAt)) {
                     GadgetNBT.toggleSetting(gadget, "bind");
                     return InteractionResultHolder.success(gadget);
                  } else {
                     return InteractionResultHolder.fail(gadget);
                  }
               } else {
                  return this.onShiftAction(context);
               }
            } else {
               return this.onAction(context);
            }
         }
      }
   }

   public GenericStack[] getMaterialList(Level level, Player player, ItemStack gadget) {
      BG2Data bg2Data = BG2Data.get(Objects.requireNonNull(level.getServer()).overworld());
      UUID uuid = GadgetNBT.getUUID(gadget);
      ArrayList<StatePos> list = bg2Data.getCopyPasteList(uuid, false);
      HashMap<Item, GenericStack> itemList = new HashMap<>();
      if (list != null && !list.isEmpty()) {
         for (StatePos statePos : list) {
            ItemStack is = GadgetUtils.getItemForBlock(statePos.state, level, BlockPos.ZERO, player);
            if (is != null && !is.isEmpty()) {
               if (!itemList.containsKey(is.getItem())) {
                  itemList.put(is.getItem(), GenericStack.fromItemStack(is));
               } else {
                  itemList.put(is.getItem(), GenericStack.sum(itemList.get(is.getItem()), Objects.requireNonNull(GenericStack.fromItemStack(is))));
               }
            }
         }

         return itemList.values().toArray(new GenericStack[0]);
      } else {
         return itemList.values().toArray(new GenericStack[0]);
      }
   }
}
