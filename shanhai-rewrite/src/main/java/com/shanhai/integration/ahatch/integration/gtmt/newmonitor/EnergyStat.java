// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.gtmt.newmonitor;

import com.hepdd.gtmthings.utils.TeamUtil;
import com.lowdragmc.lowdraglib.LDLib;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;

public class EnergyStat {
   public static HashMap<UUID, EnergyStat> GlobalEnergyStat = new HashMap<>(100, 0.9F);
   public static MinecraftServer server;
   static boolean observed = false;
   private final TimeWheel minute;
   private final TimeWheel hour;
   private final TimeWheel day;
   private BigInteger lastChangedCache = BigInteger.ZERO;
   private BigDecimal avgEnergy = BigDecimal.ZERO;

   public static EnergyStat createOrgetEnergyStat(UUID uuid) {
      if (LDLib.isRemote()) {
         return new EnergyStat(0);
      } else {
         if (GlobalEnergyStat.get(TeamUtil.getTeamUUID(uuid)) == null) {
            EnergyStat energyStat = new EnergyStat(server.getTickCount());
            GlobalEnergyStat.put(TeamUtil.getTeamUUID(uuid), energyStat);
         }

         return GlobalEnergyStat.get(TeamUtil.getTeamUUID(uuid));
      }
   }

   public EnergyStat(int windowStart) {
      this.minute = new TimeWheel(20, 60, windowStart);
      this.hour = new TimeWheel(1200, 60, windowStart);
      this.day = new TimeWheel(72000, 24, windowStart);
   }

   public void tick() {
      if (this.minute.tock() && this.hour.tock()) {
         this.day.tock();
      }

      this.avgEnergy = this.lastChangedCache.compareTo(BigInteger.ZERO) == 0
         ? BigDecimal.ZERO
         : new BigDecimal(this.lastChangedCache).divide(BigDecimal.valueOf((long)this.minute.slotResolution), RoundingMode.HALF_UP);
      this.lastChangedCache = BigInteger.ZERO;
   }

   public void update(BigInteger value) {
      this.minute.update(value, server.getTickCount());
      this.hour.update(value, server.getTickCount());
      this.day.update(value, server.getTickCount());
      this.lastChangedCache = this.lastChangedCache.add(value);
   }

   public BigDecimal getMinuteAvg() {
      return this.minute.getAvgByTick();
   }

   public BigDecimal getHourAvg() {
      return this.hour.getAvgByTick();
   }

   public BigDecimal getDayAvg() {
      return this.day.getAvgByTick();
   }

   public BigDecimal getAvgEnergy() {
      return this.avgEnergy;
   }
}
