// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch;

import com.gregtechceu.gtceu.api.GTCEuAPI.RegisterEvent;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.lowdragmc.lowdraglib.LDLib;
import com.mojang.logging.LogUtils;
import com.shanhai.integration.ahatch.common.AHRegistration;
import com.shanhai.integration.ahatch.common.data.AHItems;
import com.shanhai.integration.ahatch.common.data.AHMachines;
import com.shanhai.integration.ahatch.common.data.AHTabs;
import com.shanhai.integration.ahatch.config.AHConfig;
import com.shanhai.integration.ahatch.integration.buildinggadgets.BuildingGadgetRegistration;
import com.shanhai.integration.ahatch.integration.gtlcore.ExGTLMachines;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.slf4j.Logger;

/**
 * GTMAdvancedHatch 的移植入口（原类为 {@code @Mod("gtmadvancedhatch")}）。
 *
 * <p><b>为什么这里没有 {@code @Mod}：</b>一个 jar 只能有一个 {@code @Mod}，本 jar 的主类是
 * {@code com.shanhai.ShanhaiMod}。本类改为普通类，由 {@code ShanhaiMod} 构造函数调用
 * {@link #init(IEventBus)}，调用时机与原 mod 构造函数一致（mod 构造期、mod 事件总线）。
 *
 * <p><b>注册命名空间保持 {@code gtmadvancedhatch}：</b>{@code AHRegistration.registrate} 用的是
 * 字面量 {@code "gtmadvancedhatch"}，{@code id()} 也用它。这是刻意保留的存档兼容 —— 玩家存档里
 * 已放置的仓室/机器方块 id 不变，删掉外部 jar 后不会变成缺失方块。资源命名空间
 * （{@code assets/gtmadvancedhatch/}）同理原样保留。
 */
public class GTMAdvancedHatch {
   public static final String MODID = "gtmadvancedhatch";
   public static final String NAME = "GTMAdvancedHatch";
   public static final Logger LOGGER = LogUtils.getLogger();

   /** 原 {@code @Mod} 类的实例（转发 {@code @SubscribeEvent} 用）；重复 init 由 {@link #init} 挡住。 */
   private static GTMAdvancedHatch instance;

   public static ResourceLocation id(String name) {
      return ResourceLocation.tryBuild("gtmadvancedhatch", FormattingUtil.toLowerCaseUnder(name));
   }

   private GTMAdvancedHatch() {}

   /**
    * 原 {@code @Mod} 构造函数体，逐句保留、顺序不变。
    *
    * <p>调用点 = {@code com.shanhai.ShanhaiMod} 的构造函数（mod 构造期，bus = mod 事件总线）。
    * 时序不能挪到 {@code FMLCommonSetupEvent} 之后：{@code AHMachines}/{@code AHItems}/{@code AHTabs}
    * 的机器/物品注册写在各自的静态初始化里，而 {@code GTRegistries.MACHINES} 只在 GTCEu
    * {@code RegisterEvent} 那一段窗口内是 unfrozen（取证见 {@code ShanhaiRegistry} 类注释）。
    *
    * @param bus mod 事件总线
    */
   public static void init(IEventBus bus) {
      if (instance != null) {
         // 幂等：本方法只允许生效一次（原 mod 由 Forge 保证构造器只跑一次）
         return;
      }
      instance = new GTMAdvancedHatch();

      AHRegistration.registrate.registerEventListeners(bus);
      bus.addGenericListener(MachineDefinition.class, instance::registerMachines);
      if (LDLib.isModLoaded("buildinggadgets2")) {
         BuildingGadgetRegistration.init();
      }

      AHConfig.init();
      bus.register(instance);
      LOGGER.info("[SHANHAI-AHATCH] port bootstrap ran; registration namespace kept as gtmadvancedhatch");
   }

   public static boolean isClientSide() {
      return FMLEnvironment.dist.isClient();
   }

   @SubscribeEvent
   public void registerMachines(RegisterEvent<ResourceLocation, MachineDefinition> event) {
      AHMachines.init();
      AHItems.init();
      AHTabs.init();
      ExGTLMachines.init();
   }
}
