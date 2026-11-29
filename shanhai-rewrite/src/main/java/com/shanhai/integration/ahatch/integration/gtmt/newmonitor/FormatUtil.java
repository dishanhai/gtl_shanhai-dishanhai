// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.gtmt.newmonitor;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.utils.GTUtil;
import com.lowdragmc.lowdraglib.LDLib;
import com.shanhai.integration.ahatch.config.AHConfig;
import com.shanhai.integration.ahatch.util.copy.FormattingUtil;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

public class FormatUtil {
   public static String formatNumber(long number) {
      if (number < 1000L) {
         return String.valueOf(number);
      } else if (number < 1000000L) {
         return String.format("%.1fK", number / 1000.0);
      } else {
         return number < 1000000000L ? String.format("%.2fM", number / 1000000.0) : String.format("%.2fG", number / 1.0E9);
      }
   }

   @OnlyIn(Dist.CLIENT)
   public static List<Component> getLastText(List<Component> old) {
      List<Component> newList = new ArrayList<>();

      for (int i = 0; i < old.size(); i++) {
         Component textComponent = old.get(i);
         if (textComponent.getString().startsWith("formatWidth,")) {
            String[] strings = textComponent.getString().split(",");
            String key = strings[1];
            int width = Integer.parseInt(strings[2]);
            ChatFormatting color = strings[3].equals("GOLD")
               ? ChatFormatting.GOLD
               : (
                  strings[3].equals("AQUA")
                     ? ChatFormatting.AQUA
                     : (
                        strings[3].equals("YELLOW")
                           ? ChatFormatting.YELLOW
                           : (
                              strings[3].equals("GREEN")
                                 ? ChatFormatting.GREEN
                                 : (strings[3].equals("LIGHT_PURPLE") ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.WHITE)
                           )
                     )
               );
            newList.add(formatWithConstantWidth(key, width, old.get(++i)).withStyle(color));
         } else {
            newList.add(textComponent);
         }
      }

      return newList;
   }

   public static MutableComponent formatWithConstantWidth(String labelKey, int width, Component body, Component... appends) {
      Component[] a = new Component[appends.length + 1];
      a[0] = body;
      int i = 0;

      for (Component c : appends) {
         a[++i] = c;
      }

      MutableComponent tmp = Component.translatable(labelKey, (Object[]) a);
      int baseLength = getComponentLength(tmp);
      int spaceLength = width - baseLength;
      if (spaceLength <= 0) {
         return tmp;
      } else {
         int dotWidth = 3;
         int spaceWidth = 4;
         if (LDLib.isClient()) {
            Font font = Minecraft.getInstance().font;
            dotWidth = font.width(
               Component.literal("\u00b7").setStyle(Style.EMPTY.withFont(new ResourceLocation("gtmadvancedhatch", "separator_font")))
            );
            spaceWidth = font.width(" ");
         }

         int totalSpacerWidth = spaceLength - 2 * spaceWidth;
         int spacerCount = totalSpacerWidth / dotWidth;
         if (totalSpacerWidth > 0 && spacerCount > 0) {
            MutableComponent separatorComponent = Component.literal("\u00b7".repeat(spacerCount))
               .setStyle(Style.EMPTY.withFont(new ResourceLocation("gtmadvancedhatch", "separator_font")));
            MutableComponent spacerComponent = Component.literal(" ").append(separatorComponent).append(Component.literal(" "));
            a[0] = spacerComponent.append(body);
            return Component.translatable(labelKey, (Object[]) a);
         } else {
            return tmp;
         }
      }
   }

   public static Component voltageName(BigDecimal avgEnergy) {
      return Component.literal(GTValues.VNF[GTUtil.getFloorTierByVoltage(avgEnergy.abs().longValue())]);
   }

   public static BigDecimal voltageAmperage(BigDecimal avgEnergy) {
      return avgEnergy.abs().divide(BigDecimal.valueOf(GTValues.VEX[GTUtil.getFloorTierByVoltage(avgEnergy.abs().longValue())]), 1, RoundingMode.FLOOR);
   }

   public static String formatBigDecimalNumberOrSicWithSign(BigDecimal number, boolean isScientificNotation) {
      if (isScientificNotation) {
         String result = new DecimalFormat("0.00E0").format(number);
         return number.compareTo(BigDecimal.ZERO) > 0 ? "+" + result : result;
      } else if (number.compareTo(BigDecimal.ZERO) == 0) {
         return AHConfig.INSTANCE.WirelessEnergyMonitorZeroFormat;
      } else {
         return number.compareTo(BigDecimal.ZERO) > 0 ? "+" + FormattingUtil.formatNumberReadable(number) : FormattingUtil.formatNumberReadable(number);
      }
   }

   private static int getComponentLength(Component component) {
      return LDLib.isClient() ? Minecraft.getInstance().font.width(component.getString()) : component.getString().length() * 9;
   }
}
