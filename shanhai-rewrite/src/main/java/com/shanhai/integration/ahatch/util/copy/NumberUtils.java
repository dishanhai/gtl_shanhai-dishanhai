// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.util.copy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.DecimalFormat;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.NotNull;

public class NumberUtils {
   @NotNull
   public static String formatNumber(double number) {
      String[] UNITS = new String[]{"", "K", "M", "G", "T", "P", "E", "Z", "Y", "B", "N", "D"};
      DecimalFormat df = new DecimalFormat("#.##");
      double temp = number;

      int unitIndex;
      for (unitIndex = 0; temp >= 1000.0 && unitIndex < UNITS.length - 1; unitIndex++) {
         temp /= 1000.0;
      }

      return df.format(temp) + UNITS[unitIndex];
   }

   public static String formatLong(long number) {
      return formatNumber(number);
   }

   public static String formatDouble(double number) {
      return formatNumber(number);
   }

   public static MutableComponent numberText(double number) {
      return Component.literal(formatDouble(number));
   }

   public static MutableComponent numberText(long number) {
      return Component.literal(formatLong(number));
   }

   public static String formatBigDecimalNumberOrSic(BigDecimal number) {
      return FormattingUtil.formatNumberReadable(number);
   }

   public static String formatBigIntegerNumberOrSic(BigInteger number) {
      return FormattingUtil.formatNumberReadable(new BigDecimal(number));
   }
}
