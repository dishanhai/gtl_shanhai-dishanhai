// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.buildinggadgets.util;

import appeng.me.helpers.IGridConnectedBlockEntity;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class AdjusteTagUtil {
   public static CompoundTag getEmptyStorageTag(CompoundTag tag) {
      emptyCustomTagContent(tag);
      emptyAHTagContent(tag);
      return defaultEmptyTagContent(tag);
   }

   public static boolean isModBlackListTag(BlockEntity blockEntity) {
      return defaultIsModBlackListTag(blockEntity) || customIsModBlackListTag(blockEntity);
   }

   public static boolean isModBlackListBlock(BlockState blockState) {
      return defaultIsModBlackListBlock(blockState) || customIsModBlackListBlock(blockState);
   }

   public static CompoundTag emptyCustomTagContent(CompoundTag tag) {
      return tag;
   }

   public static boolean customIsModBlackListTag(BlockEntity blockEntity) {
      return false;
   }

   public static boolean customIsModBlackListBlock(BlockState block) {
      return false;
   }

   public static CompoundTag defaultEmptyTagContent(CompoundTag tag) {
      emptyTagInv(tag, "inv");
      toZeroTag(tag, "BurnTime");
      toZeroTag(tag, "CookTime");
      toZeroTag(tag, "CookTimeTotal");
      return emptyTagInvExcept(tag, "Items", List.of("circuitInventory", "creativeStorage"));
   }

   public static boolean defaultIsModBlackListTag(BlockEntity blockEntity) {
      return blockEntity == null ? false : blockEntity instanceof IGridConnectedBlockEntity;
   }

   public static boolean defaultIsModBlackListBlock(BlockState block) {
      return block == null ? false : false;
   }

   public static CompoundTag gtEmptyTagContent(CompoundTag tag) {
      emptyTagInv(tag, "recipeLogic");
      emptyTagInv(tag, "cover");
      emptyTagFluidOnly(tag, "storages", List.of("cache"));
      emptyTagFluid(tag, "stored");
      emptyTagInvOnly(tag, "storage", List.of("cache"));
      emptyTagFluidOnly(tag, "storages", List.of("tank", "shareTank"));
      emptyTagInvExcept(tag, "stock", List.of("circuitInventory"));
      emptyTagInvExcept(tag, "internalBuffer", List.of("circuitInventory"));
      return emptyTagInvExcept(tag, "storage", List.of("circuitInventory", "cache"));
   }

   public static CompoundTag emptyAHTagContent(CompoundTag tag) {
      if ("gtmadvancedhatch:adaptive_net_energy_terminal".equals(tag.getString("id"))) {
         tag.putLong("frequency", 0L);
         tag.putBoolean("isSlave", false);
      }

      return tag;
   }

   public static CompoundTag emptyTagInv(CompoundTag tag, String name) {
      return emptyTagInvExcept(tag, name, null);
   }

   public static CompoundTag emptyTagFluid(CompoundTag tag, String name) {
      return emptyTagFluidExcept(tag, name, null);
   }

   public static CompoundTag emptyTagInvExcept(CompoundTag tag, String name, List<String> except) {
      if (tag.contains(name) && tag.getTagType(name) == 10) {
         tag.put(name, new CompoundTag());
      } else if (tag.contains(name) && tag.getTagType(name) == 9) {
         tag.getList(name, 10).clear();
      } else if (!tag.getAllKeys().isEmpty()) {
         for (String key : tag.getAllKeys()) {
            if (except == null || !except.contains(key)) {
               if (tag.getTagType(key) == 10) {
                  emptyTagInvExcept(tag.getCompound(key), name, except);
               } else if (tag.getTagType(key) == 9) {
                  tag.getList(key, 10).forEach(i -> emptyTagInvExcept((CompoundTag)i, name, except));
               }
            }
         }
      }

      return tag;
   }

   public static CompoundTag emptyTagInvOnly(CompoundTag tag, String name, List<String> only) {
      if (only == null) {
         return tag;
      } else {
         for (String only_str : only) {
            if (tag.contains(only_str) && tag.getTagType(only_str) == 10) {
               emptyTagInv(tag.getCompound(only_str), name);
            } else if (!tag.getAllKeys().isEmpty()) {
               for (String key : tag.getAllKeys()) {
                  if (tag.getTagType(key) == 10) {
                     emptyTagInvOnly(tag.getCompound(key), name, only);
                  }
               }
            }
         }

         return tag;
      }
   }

   public static CompoundTag emptyTagFluidExcept(CompoundTag tag, String name, List<String> except) {
      if (tag.contains(name) && tag.getTagType(name) == 9) {
         ListTag list = tag.getList(name, 10);

         for (int i = 0; i < list.size(); i++) {
            CompoundTag tagp = list.getCompound(i).getCompound("p");
            tagp.putLong("Amount", 0L);
         }
      } else if (!tag.getAllKeys().isEmpty()) {
         for (String key : tag.getAllKeys()) {
            if ((except == null || !except.contains(key)) && tag.getTagType(key) == 10) {
               emptyTagInvExcept(tag.getCompound(key), name, except);
            }
         }
      }

      return tag;
   }

   public static CompoundTag emptyTagFluidOnly(CompoundTag tag, String name, List<String> only) {
      if (only == null) {
         return tag;
      } else {
         for (String only_str : only) {
            if (tag.contains(only_str) && tag.getTagType(only_str) == 10) {
               emptyTagFluid(tag.getCompound(only_str), name);
            } else if (!tag.getAllKeys().isEmpty()) {
               for (String key : tag.getAllKeys()) {
                  if (tag.getTagType(key) == 10) {
                     emptyTagInvOnly(tag.getCompound(key), name, only);
                  }
               }
            }
         }

         return tag;
      }
   }

   public static CompoundTag toZeroTag(CompoundTag tag, String name) {
      return toZeroTagExcept(tag, name, null);
   }

   public static CompoundTag toZeroTagExcept(CompoundTag tag, String name, List<String> except) {
      if (tag.contains(name)) {
         if (tag.getTagType(name) == 1) {
            tag.putByte(name, (byte)0);
         }

         if (tag.getTagType(name) == 2) {
            tag.putShort(name, (short)0);
         }

         if (tag.getTagType(name) == 3) {
            tag.putInt(name, 0);
         }

         if (tag.getTagType(name) == 4) {
            tag.putLong(name, 0L);
         }
      } else if (!tag.getAllKeys().isEmpty()) {
         for (String key : tag.getAllKeys()) {
            if (except == null || !except.contains(key)) {
               if (tag.getTagType(key) == 10) {
                  emptyTagInvExcept(tag.getCompound(key), name, except);
               } else if (tag.getTagType(key) == 9) {
                  tag.getList(key, 10).forEach(i -> emptyTagInvExcept((CompoundTag)i, name, except));
               }
            }
         }
      }

      return tag;
   }
}
