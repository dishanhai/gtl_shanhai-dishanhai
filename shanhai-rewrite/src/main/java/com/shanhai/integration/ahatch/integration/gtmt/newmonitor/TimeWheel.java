// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.gtmt.newmonitor;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayDeque;

public class TimeWheel {
   private int firstUpdateTick = -1;
   private int lastUpdateTick = -1;
   int length;
   int windowSize;
   int slotResolution;
   private final int slotNum;
   ArrayDeque<Slot> slots;
   private BigInteger sum = BigInteger.ZERO;
   private final int startIndex;
   private int currentIndex;

   public TimeWheel(int slotResolution, int slotNum, int windowStart) {
      this.length = 0;
      this.slotNum = slotNum;
      this.windowSize = slotResolution * slotNum;
      this.slotResolution = slotResolution <= 0 ? 20 : slotResolution;
      this.startIndex = windowStart / slotResolution % slotNum;
      this.currentIndex = this.startIndex;
      this.slots = new ArrayDeque<>(slotNum);
      this.slots.offer(new Slot());
   }

   public boolean tock() {
      if (this.slots.size() == this.slotNum) {
         Slot s = this.slots.poll();
         if (s != null) {
            this.sum = this.sum.subtract(s.sum);
         }
      }

      this.slots.offer(new Slot());
      this.currentIndex = (this.currentIndex + 1) % this.slotNum;
      return this.currentIndex == this.startIndex;
   }

   public void update(BigInteger value, int currentTick) {
      Slot slot = this.slots.peekLast();
      if (slot != null) {
         slot.sum = slot.sum.add(value);
         this.sum = this.sum.add(value);
         this.lastUpdateTick = currentTick;
         if (this.firstUpdateTick == -1) {
            this.firstUpdateTick = this.lastUpdateTick;
         }
      }
   }

   public BigDecimal getAvgByTick() {
      if (this.lastUpdateTick - this.firstUpdateTick < this.slotResolution * this.slotNum) {
         return new BigDecimal(this.sum).divide(BigDecimal.valueOf((long)(this.lastUpdateTick - this.firstUpdateTick + 1)), RoundingMode.HALF_UP);
      } else {
         return this.slots.isEmpty()
            ? BigDecimal.ZERO
            : new BigDecimal(this.sum)
               .divide(
                  BigDecimal.valueOf((long)this.slots.size() * this.slotResolution + this.lastUpdateTick % this.slotResolution - this.slotResolution),
                  RoundingMode.HALF_UP
               );
      }
   }

   public static class TIMESCALE {
      public static final int SECOND = 20;
      public static final int MINUTE = 1200;
      public static final int HOUR = 72000;
   }
}
