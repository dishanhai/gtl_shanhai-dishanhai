// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.gtmt.newmonitor;

import com.hepdd.gtmthings.data.WirelessEnergySavaedData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.level.LevelEvent.Load;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * 原为 {@code @EventBusSubscriber(modid = "gtmadvancedhatch", bus = FORGE)}。
 *
 * <p>🔴 移植时必须去掉 {@code modid}：本 jar 的 modId 是 {@code shanhai}，而 {@code gtmadvancedhatch}
 * 这个 mod 将被删除。{@code modid} 是指向「归属 mod」的过滤器，指向不存在的 modId 会使订阅器被跳过
 * （无线电网监听的 {@code EnergyStat} 统计会静默停摆）。去掉后归声明它的 mod 所有。
 */
@EventBusSubscriber(
   bus = Bus.FORGE
)
public class ForgeCommonEventListener {
   @SubscribeEvent
   public static void onServerTickEvent(ServerTickEvent event) {
      if (event.phase == Phase.START && event.getServer().getTickCount() % 20 == 0) {
         EnergyStat.GlobalEnergyStat.values().forEach(EnergyStat::tick);
      }

      if (event.phase != Phase.END) {
         EnergyStat.observed = false;
      }
   }

   @SubscribeEvent
   public static void serverSetup(Load event) {
      if (event.getLevel() instanceof ServerLevel level) {
         ServerLevel serverLevel = level.getServer().getLevel(Level.OVERWORLD);
         if (serverLevel == null) {
            return;
         }

         WirelessEnergySavaedData.INSTANCE = WirelessEnergySavaedData.getOrCreate(serverLevel);
         EnergyStat.server = event.getLevel().getServer();
      }
   }
}
