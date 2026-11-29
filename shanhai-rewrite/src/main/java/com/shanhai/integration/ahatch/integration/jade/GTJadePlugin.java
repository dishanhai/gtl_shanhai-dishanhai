// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.integration.jade;

import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.shanhai.integration.ahatch.GTMAdvancedHatch;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

@WailaPlugin
public class GTJadePlugin implements IWailaPlugin {
   public void register(IWailaCommonRegistration registration) {
      registration.registerBlockDataProvider(new NetEnergyProvider(), MetaMachineBlockEntity.class);
      registration.registerBlockDataProvider(new AdaptiveNetProvider(), MetaMachineBlockEntity.class);
      registration.registerBlockDataProvider(new BatchableProvider(), MetaMachineBlockEntity.class);
   }

   public void registerClient(IWailaClientRegistration registration) {
      registration.registerBlockComponent(new NetEnergyProvider(), MetaMachineBlock.class);
      registration.registerBlockComponent(new AdaptiveNetProvider(), MetaMachineBlock.class);
      registration.registerBlockComponent(new BatchableProvider(), MetaMachineBlock.class);
      registration.addConfig(GTMAdvancedHatch.id("adaptive_net_provider.show_uuid"), false);
   }
}
