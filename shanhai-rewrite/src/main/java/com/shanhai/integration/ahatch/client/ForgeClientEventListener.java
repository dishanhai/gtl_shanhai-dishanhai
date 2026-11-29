// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.client;

import com.shanhai.integration.ahatch.util.AHTooltipHelper;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent.ClientTickEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * 原为 {@code @EventBusSubscriber(modid = "gtmadvancedhatch", ...)}。
 *
 * <p>🔴 移植时必须去掉 {@code modid}：本 jar 的 modId 是 {@code shanhai}，而 {@code gtmadvancedhatch}
 * 这个 mod 将被删除（本次移植的目的就是让玩家能删掉外部 jar）。{@code @EventBusSubscriber} 的
 * {@code modid} 是「归属哪个 mod」的过滤器，指向一个不存在的 modId 会让这个订阅器被跳过 ——
 * 表现是「装配静默失效、日志一行都没有」。去掉 {@code modid} 后它就归声明它的 mod（本 jar）所有。
 *
 * <p>保留 {@code Dist.CLIENT}：{@code ClientTickEvent} 是客户端专属事件类，专用服务端不该加载它。
 */
@EventBusSubscriber(
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public class ForgeClientEventListener {
   @SubscribeEvent
   public static void onClientTickEvent(ClientTickEvent event) {
      if (event.phase == Phase.END) {
         AHTooltipHelper.onClientTick();
      }
   }
}
