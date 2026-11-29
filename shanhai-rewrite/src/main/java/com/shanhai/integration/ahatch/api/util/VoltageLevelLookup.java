// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.util;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import net.minecraft.ChatFormatting;

public class VoltageLevelLookup {
   private static final BigDecimal BASE_MAX_VOLTAGE = new BigDecimal(Integer.MAX_VALUE);
   private static final BigDecimal MULTIPLIER = new BigDecimal("4");
   private static final BigDecimal MAX_EU_LIMIT = new BigDecimal("1E1000");
   private static final BigDecimal MAX_PLUS_16_EU = calculateMaxPlus16EU();
   private static final VoltageLevelLookup.VoltageLevel[] VOLTAGE_LEVELS = initializeVoltageLevels();
   private static final int MAX_EXTENDED_LEVEL_INDEX = VOLTAGE_LEVELS.length - 1;
   private static final BigDecimal MAX_EUA_DISPLAY_THRESHOLD = new BigDecimal(67108864);
   private static final DecimalFormat OVER_MAX_EUA_FORMAT = new DecimalFormat("0.##E0");

   private static BigDecimal calculateMaxPlus16EU() {
      BigDecimal current = BASE_MAX_VOLTAGE;

      for (int i = 0; i < 16; i++) {
         current = current.multiply(MULTIPLIER, MathContext.DECIMAL128);
      }

      return current;
   }

   private static VoltageLevelLookup.VoltageLevel[] initializeVoltageLevels() {
      int extendedLevelsCount = 17;
      VoltageLevelLookup.VoltageLevel[] levels = new VoltageLevelLookup.VoltageLevel[15 + extendedLevelsCount];
      addStandardVoltageLevels(levels);
      addExtendedVoltageLevels(levels, extendedLevelsCount);
      return levels;
   }

   private static void addStandardVoltageLevels(VoltageLevelLookup.VoltageLevel[] levels) {
      BigDecimal baseEut = new BigDecimal("8");
      levels[0] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(0)), ChatFormatting.DARK_GRAY + "ULV");
      levels[1] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(1)), ChatFormatting.GRAY + "LV");
      levels[2] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(2)), ChatFormatting.AQUA + "MV");
      levels[3] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(3)), ChatFormatting.GOLD + "HV");
      levels[4] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(4)), ChatFormatting.DARK_PURPLE + "EV");
      levels[5] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(5)), ChatFormatting.BLUE + "IV");
      levels[6] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(6)), ChatFormatting.LIGHT_PURPLE + "LuV");
      levels[7] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(7)), ChatFormatting.RED + "ZPM");
      levels[8] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(8)), ChatFormatting.DARK_AQUA + "UV");
      levels[9] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(9)), ChatFormatting.DARK_AQUA + "UHV");
      levels[10] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(10)), ChatFormatting.DARK_AQUA + "UEV");
      levels[11] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(11)), ChatFormatting.DARK_AQUA + "UIV");
      levels[12] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(12)), ChatFormatting.DARK_AQUA + "UXV");
      levels[13] = new VoltageLevelLookup.VoltageLevel(baseEut.multiply(MULTIPLIER.pow(13)), ChatFormatting.DARK_AQUA + "OPV");
      levels[14] = new VoltageLevelLookup.VoltageLevel(BASE_MAX_VOLTAGE, "MAX");
   }

   private static void addExtendedVoltageLevels(VoltageLevelLookup.VoltageLevel[] levels, int extendedLevelsCount) {
      BigDecimal currentEU = BASE_MAX_VOLTAGE;

      for (int i = 0; i < extendedLevelsCount; i++) {
         currentEU = currentEU.multiply(MULTIPLIER, MathContext.DECIMAL128);
         String levelName = i < 16
            ? ChatFormatting.RED.toString()
               + ChatFormatting.BOLD
               + "M"
               + ChatFormatting.GREEN
               + ChatFormatting.BOLD
               + "A"
               + ChatFormatting.BLUE
               + ChatFormatting.BOLD
               + "X"
               + ChatFormatting.YELLOW
               + ChatFormatting.BOLD
               + "+"
               + ChatFormatting.RED
               + ChatFormatting.BOLD
               + (i + 1)
            : ChatFormatting.RED.toString()
               + ChatFormatting.BOLD
               + "I"
               + ChatFormatting.GOLD
               + ChatFormatting.BOLD
               + "n"
               + ChatFormatting.YELLOW
               + ChatFormatting.BOLD
               + "f"
               + ChatFormatting.GREEN
               + ChatFormatting.BOLD
               + "i"
               + ChatFormatting.BLUE
               + ChatFormatting.BOLD
               + "N"
               + ChatFormatting.LIGHT_PURPLE
               + ChatFormatting.BOLD
               + "i"
               + ChatFormatting.AQUA
               + ChatFormatting.BOLD
               + "t"
               + ChatFormatting.DARK_GRAY
               + ChatFormatting.BOLD
               + "y";
         levels[15 + i] = new VoltageLevelLookup.VoltageLevel(currentEU, levelName);
      }
   }

   public static String findVoltageLevel(BigDecimal eut) {
      if (eut == null || eut.compareTo(BigDecimal.ZERO) <= 0) {
         return "INVALID";
      } else if (eut.compareTo(MAX_PLUS_16_EU) <= 0) {
         int index = binarySearchVoltageLevel(eut);
         return VOLTAGE_LEVELS[index].levelName;
      } else if (eut.compareTo(MAX_EU_LIMIT) <= 0) {
         BigDecimal n = eut.divide(MAX_PLUS_16_EU, MathContext.DECIMAL128).setScale(0, RoundingMode.DOWN);
         return ChatFormatting.RED.toString()
            + (n.compareTo(MAX_EUA_DISPLAY_THRESHOLD) > 0 ? OVER_MAX_EUA_FORMAT.format(n) : n)
            + "A "
            + ChatFormatting.RED
            + ChatFormatting.BOLD
            + "M"
            + ChatFormatting.GREEN
            + ChatFormatting.BOLD
            + "A"
            + ChatFormatting.BLUE
            + ChatFormatting.BOLD
            + "X"
            + ChatFormatting.YELLOW
            + ChatFormatting.BOLD
            + "+"
            + ChatFormatting.RED
            + ChatFormatting.BOLD
            + "16";
      } else {
         return VOLTAGE_LEVELS[MAX_EXTENDED_LEVEL_INDEX].levelName;
      }
   }

   private static int binarySearchVoltageLevel(BigDecimal eut) {
      int low = 0;
      int high = MAX_EXTENDED_LEVEL_INDEX;

      while (low <= high) {
         int mid = (low + high) / 2;
         int comparison = eut.compareTo(VOLTAGE_LEVELS[mid].maxEU);
         if (comparison == 0) {
            return mid;
         }

         if (comparison < 0) {
            if (mid == 0 || eut.compareTo(VOLTAGE_LEVELS[mid - 1].maxEU) > 0) {
               return mid;
            }

            high = mid - 1;
         } else {
            low = mid + 1;
         }
      }

      return MAX_EXTENDED_LEVEL_INDEX;
   }

   private record VoltageLevel(BigDecimal maxEU, String levelName) {
   }
}
