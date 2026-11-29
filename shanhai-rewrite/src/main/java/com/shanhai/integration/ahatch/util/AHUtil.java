// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.util;

import com.hepdd.gtmthings.utils.TeamUtil;
import com.lowdragmc.lowdraglib.LDLib;
import com.mojang.datafixers.util.Pair;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import java.text.DecimalFormat;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class AHUtil {
   private AHUtil() {
   }

   public static Component getTeamName(Level level, UUID playerUUID) {
      Component name = Component.translatable("gtmadvancedhatch.machine.unknow_player");
      if (TeamUtil.hasOwner(level, playerUUID)) {
         name = GetName(level, playerUUID);
      }

      return name;
   }

   public static Component GetName(Level level, UUID playerUUID) {
      if (LDLib.isModLoaded("ftbteams") && FTBTeamsAPI.api().isManagerLoaded()) {
         Optional<Team> team = FTBTeamsAPI.api().getManager().getTeamForPlayerID(playerUUID);
         if (team.isPresent()) {
            return team.get().getName();
         }
      }

      Player player = level.getPlayerByUUID(playerUUID);
      return (Component)(player != null ? player.getName() : Component.literal(playerUUID.toString()));
   }

   public static long addWithLongBounds(long a, long b) {
      long result = a + b;
      if (a > 0L && b > 0L && result < 0L) {
         return Long.MAX_VALUE;
      } else {
         return a < 0L && b < 0L && result > 0L ? Long.MIN_VALUE : result;
      }
   }

   public static long multiplyWithLongBounds(long a, long b) {
      if (a != 0L && b != 0L) {
         long result = a * b;
         if (a == Long.MIN_VALUE && b == -1L) {
            return Long.MAX_VALUE;
         } else if (result / a == b) {
            return result;
         } else {
            return (a <= 0L || b <= 0L) && (a >= 0L || b >= 0L) ? Long.MIN_VALUE : Long.MAX_VALUE;
         }
      } else {
         return 0L;
      }
   }

   public static long divWithLongBounds(long a, long b) {
      if (b == 0L) {
         return a > 0L ? Long.MAX_VALUE : Long.MIN_VALUE;
      } else {
         long result = a / b;
         return a == Long.MIN_VALUE && b == -1L ? Long.MAX_VALUE : result;
      }
   }

   public static int addWithIntegerBounds(int a, int b) {
      long result = (long)a + b;
      return (int)Math.max(-2147483648L, Math.min(result, 2147483647L));
   }

   public static int multiplyWithIntegerBounds(int a, int b) {
      if (a != 0 && b != 0) {
         long result = (long)a * b;
         return (int)Math.max(-2147483648L, Math.min(result, 2147483647L));
      } else {
         return 0;
      }
   }

   public static int divWithIntegerBounds(int a, int b) {
      if (b == 0) {
         return a > 0 ? Integer.MAX_VALUE : Integer.MIN_VALUE;
      } else {
         long result = (long)a / b;
         return a == Integer.MIN_VALUE && b == -1 ? Integer.MAX_VALUE : (int)result;
      }
   }

   public static double calculateStringScale(Font font, String string) {
      int width = font.width(string);
      return width < 16 ? 1.0 : 16.0 / width;
   }

   public static Pair<String, ChatFormatting> getCapacityProgressAndColor(long amount, long capacity, boolean isInputIO) {
      double progress = (double)amount / capacity * 100.0;
      ChatFormatting color;
      if (isInputIO) {
         color = progress < 25.0 ? ChatFormatting.RED : (progress < 50.0 ? ChatFormatting.YELLOW : ChatFormatting.GREEN);
      } else {
         color = progress < 25.0 ? ChatFormatting.GREEN : (progress < 50.0 ? ChatFormatting.YELLOW : ChatFormatting.RED);
      }

      return new Pair("(" + new DecimalFormat("#.#").format(progress) + "%)", color);
   }

   @OnlyIn(Dist.CLIENT)
   public static float tickByNumber(float partialTicks, int number) {
      return tickAndWaitByNumber(partialTicks, number, 0);
   }

   @OnlyIn(Dist.CLIENT)
   public static float tickAndWaitByNumber(float partialTicks, int number, int wait) {
      if (Minecraft.getInstance().level == null) {
         return 0.0F;
      } else {
         long tickTemp = Minecraft.getInstance().level.getGameTime() % (number + wait);
         if (tickTemp < wait) {
            return 0.0F;
         } else {
            tickTemp -= wait;
            return ((float)tickTemp + partialTicks) / number;
         }
      }
   }

   @OnlyIn(Dist.CLIENT)
   public static float tickByNumberCycle(float partialTicks, int number) {
      return tickAndWaitByNumberCycle(partialTicks, number, 0);
   }

   @OnlyIn(Dist.CLIENT)
   public static float tickAndWaitByNumberCycle(float partialTicks, int number, int wait) {
      if (Minecraft.getInstance().level == null) {
         return 0.0F;
      } else {
         long tickTemp = Minecraft.getInstance().level.getGameTime() % (number + wait);
         if (tickTemp < wait) {
            return 0.0F;
         } else {
            tickTemp -= wait;
            return 1.0F - Math.abs(((float)tickTemp + partialTicks) / number - 0.5F) * 2.0F;
         }
      }
   }
}
