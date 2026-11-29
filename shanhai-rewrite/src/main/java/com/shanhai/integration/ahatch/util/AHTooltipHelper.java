// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.util;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;

public class AHTooltipHelper {
   private static final List<AHTooltipHelper.GTFormattingCode> CODES = new ArrayList<>();
   private static final ChatFormatting[] ALL_COLORS = new ChatFormatting[]{
      ChatFormatting.RED,
      ChatFormatting.GOLD,
      ChatFormatting.YELLOW,
      ChatFormatting.GREEN,
      ChatFormatting.AQUA,
      ChatFormatting.DARK_AQUA,
      ChatFormatting.DARK_BLUE,
      ChatFormatting.BLUE,
      ChatFormatting.DARK_PURPLE,
      ChatFormatting.LIGHT_PURPLE
   };
   public static final AHTooltipHelper.GTFormattingCode RAINBOW_FAST = createNewCode(1, ALL_COLORS);
   public static final AHTooltipHelper.GTFormattingCode RAINBOW_FAST2 = createNewCode(2, ALL_COLORS);
   public static final AHTooltipHelper.GTFormattingCode RAINBOW_FAST3 = createNewCode(3, ALL_COLORS);
   public static final AHTooltipHelper.GTFormattingCode RAINBOW_FAST4 = createNewCode(4, ALL_COLORS);
   public static final AHTooltipHelper.GTFormattingCode RAINBOW = createNewCode(5, ALL_COLORS);
   public static final AHTooltipHelper.GTFormattingCode RAINBOW_SLOW = createNewCode(25, ALL_COLORS);
   public static final AHTooltipHelper.GTFormattingCode BLINKING_CYAN = createNewCode(5, ChatFormatting.AQUA, ChatFormatting.WHITE);
   public static final AHTooltipHelper.GTFormattingCode BLINKING_RED = createNewCode(5, ChatFormatting.RED, ChatFormatting.WHITE);
   public static final AHTooltipHelper.GTFormattingCode BLINKING_ORANGE = createNewCode(25, ChatFormatting.GOLD, ChatFormatting.YELLOW);
   public static final AHTooltipHelper.GTFormattingCode BLINKING_GRAY = createNewCode(25, ChatFormatting.GRAY, ChatFormatting.DARK_GRAY);

   public static void onClientTick() {
      CODES.forEach(AHTooltipHelper.GTFormattingCode::updateIndex);
   }

   public static AHTooltipHelper.GTFormattingCode createNewCode(int rate, ChatFormatting... codes) {
      if (rate <= 0) {
         GTCEu.LOGGER.error("Could not create GT Formatting Code with rate {}, must be greater than zero!", rate);
         return null;
      } else if (codes != null && codes.length > 1) {
         AHTooltipHelper.GTFormattingCode code = new AHTooltipHelper.GTFormattingCode(rate, codes);
         CODES.add(code);
         return code;
      } else {
         GTCEu.LOGGER.error("Could not create GT Formatting Code with codes {}, must have length greater than one!", Arrays.toString((Object[])codes));
         return null;
      }
   }

   public static class GTFormattingCode {
      private final int rate;
      private final ChatFormatting[] codes;
      private int index = 0;

      public GTFormattingCode(int rate, ChatFormatting... codes) {
         this.rate = rate;
         this.codes = codes;
      }

      public void updateIndex() {
         if (GTValues.CLIENT_TIME % this.rate == 0L) {
            if (this.index + 1 >= this.codes.length) {
               this.index = 0;
            } else {
               this.index++;
            }
         }
      }

      public ChatFormatting getCurrent() {
         return this.codes[this.index];
      }

      public ChatFormatting getOffset(int offset) {
         int temp = this.index + offset;
         if (temp >= this.codes.length) {
            temp %= this.codes.length;
         } else if (temp < 0) {
            temp += this.codes.length;
         }

         return this.codes[temp];
      }

      @Override
      public String toString() {
         return this.codes[this.index].toString();
      }
   }
}
