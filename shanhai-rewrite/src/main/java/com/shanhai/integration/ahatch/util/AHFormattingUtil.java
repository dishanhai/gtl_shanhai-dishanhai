// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.util;

import com.lowdragmc.lowdraglib.side.fluid.FluidHelper;
import com.shanhai.integration.ahatch.util.copy.NumberUtils;
import java.text.DecimalFormat;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.jetbrains.annotations.NotNull;

public class AHFormattingUtil {
   public static MutableComponent getRainbowScrollComponent(String s, AHFormattingUtil.RainbowSpeed speed, boolean reverse) {
      MutableComponent component = Component.empty();
      AHTooltipHelper.GTFormattingCode rainbow = speed == AHFormattingUtil.RainbowSpeed.FAST
         ? AHTooltipHelper.RAINBOW_FAST
         : (
            speed == AHFormattingUtil.RainbowSpeed.FAST2
               ? AHTooltipHelper.RAINBOW_FAST2
               : (
                  speed == AHFormattingUtil.RainbowSpeed.FAST3
                     ? AHTooltipHelper.RAINBOW_FAST3
                     : (
                        speed == AHFormattingUtil.RainbowSpeed.FAST4
                           ? AHTooltipHelper.RAINBOW_FAST4
                           : (speed == AHFormattingUtil.RainbowSpeed.NORMAL ? AHTooltipHelper.RAINBOW : AHTooltipHelper.RAINBOW_SLOW)
                     )
               )
         );
      AtomicInteger index = new AtomicInteger();

      for (char c : s.toCharArray()) {
         if (!Character.isSpaceChar(c)) {
            int a = reverse ? index.getAndIncrement() : index.getAndDecrement();
            component.append(Component.literal(String.valueOf(c)).withStyle(style -> style.withColor(rainbow.getOffset(a))));
         } else {
            component.append(Component.literal(String.valueOf(c)));
         }
      }

      return component;
   }

   public static String formatLongBucketsCompactStringBuckets(long value) {
      if (value == 0L) {
         return value + "";
      } else {
         return value < 100L
            ? String.format("%sm", new DecimalFormat("0.####").format(value * 1000.0 / FluidHelper.getBucket()))
            : formatNumberBy2(value / 1000.0);
      }
   }

   public static String formatLongBucketsToShort(long value, long min) {
      return value <= min ? value + " mB" : NumberUtils.formatDouble(value / 1000.0) + " B";
   }

   public static String formatLongToShort(long value, long min) {
      return value <= min ? String.valueOf(value) : NumberUtils.formatDouble(value);
   }

   @NotNull
   public static String formatNumberBy2(double number) {
      String[] UNITS = new String[]{"", "K", "M", "G", "T", "P", "E", "Z", "Y", "B", "N", "D"};
      DecimalFormat df = new DecimalFormat("#.#");
      DecimalFormat df2 = new DecimalFormat("#");
      double temp = number;

      int unitIndex;
      for (unitIndex = 0; temp >= 1000.0 && unitIndex < UNITS.length - 1; unitIndex++) {
         temp /= 1000.0;
      }

      if (temp >= 100.0) {
         temp /= 1000.0;
         unitIndex++;
      }

      return Math.floor(temp) != temp && temp < 10.0 ? df.format(temp) + UNITS[unitIndex] : df2.format(temp) + UNITS[unitIndex];
   }

   @OnlyIn(Dist.CLIENT)
   public static MutableComponent getFormatWidthComponent(MutableComponent leftComponent, MutableComponent rightComponent, int width, String fill) {
      int baseLength = Minecraft.getInstance().font.width(Component.empty().append(leftComponent).append(rightComponent).getString());
      int spaceLength = width - baseLength;
      if (spaceLength <= 0) {
         return Component.empty().append(leftComponent).append(" ").append(rightComponent);
      } else {
         Font font = Minecraft.getInstance().font;
         int fillWidth;
         if (fill.equals("\u00b7")) {
            fillWidth = font.width(Component.literal(fill).setStyle(Style.EMPTY.withFont(new ResourceLocation("gtmadvancedhatch", "separator_font"))));
         } else {
            fillWidth = font.width(Component.literal(fill));
         }

         int spaceWidth = font.width(" ");
         int totalSpacerWidth = spaceLength - 2 * spaceWidth;
         int spacerCount = totalSpacerWidth / fillWidth;
         if (totalSpacerWidth <= 0 || spacerCount <= 0) {
            return Component.empty().append(leftComponent).append(rightComponent);
         } else {
            return fill.equals("\u00b7")
               ? Component.empty()
                  .append(leftComponent)
                  .append(" ")
                  .append(
                     Component.literal(fill.repeat(spacerCount))
                        .withStyle(Style.EMPTY.withFont(new ResourceLocation("gtmadvancedhatch", "separator_font")))
                  )
                  .append(" ")
                  .append(rightComponent)
               : Component.empty().append(leftComponent).append(" ").append(fill.repeat(spacerCount)).append(" ").append(rightComponent);
         }
      }
   }

   public static enum RainbowSpeed {
      FAST(1),
      FAST2(2),
      FAST3(3),
      FAST4(4),
      NORMAL(5),
      SLOW(25);

      private final int value;

      private RainbowSpeed(int value) {
         this.value = value;
      }

      public int getValue() {
         return this.value;
      }
   }
}
