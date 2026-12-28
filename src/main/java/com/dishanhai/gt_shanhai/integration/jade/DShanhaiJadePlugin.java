package com.dishanhai.gt_shanhai.integration.jade;

import com.dishanhai.gt_shanhai.integration.jade.provider.BHCInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.ChaosOrbitalProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.EngineeringSeriesJadeProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.HatchJadeData;
import com.dishanhai.gt_shanhai.integration.jade.provider.HatchJadeProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.HelioliftJadeProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.MillenniumJadeData;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerMachine;
import com.dishanhai.gt_shanhai.integration.jade.provider.GuixuEnergyTelemetryProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.EternalGregTechWorkshopInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.HubInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.InfiniteParallelProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.DShanhaiAENetworkInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.MatterCopierInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.ModuleBaseInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.RecipeThreadHatchInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.RecipeTypePatternBufferInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.SelfSynthesisChamberInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.NineIndustrialInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.PrimordialOmegaEngineInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.PrimordialJadeIdentity;
import net.minecraft.world.level.block.Block;
import net.minecraft.resources.ResourceLocation;
import com.dishanhai.gt_shanhai.integration.jade.provider.PrimordialVoidInductionArmatureInfoProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.PrimordialRecipeThreadsProvider;
import com.dishanhai.gt_shanhai.integration.jade.provider.PrimordialRecipeThreadsOverlay;
import com.dishanhai.gt_shanhai.integration.jade.provider.StellarJadeProvider;
import com.dishanhai.gt_shanhai.client.guide.KnowledgeHints;
import com.dishanhai.gt_shanhai.integration.jade.provider.StellarEvolutionJadeProvider;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTierBlock;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterShellBlock;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;

import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

@WailaPlugin
public class DShanhaiJadePlugin implements IWailaPlugin {

    @Override
    public void register(IWailaCommonRegistration reg) {
        reg.registerBlockDataProvider(HatchJadeData.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(MillenniumJadeData.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(GuixuEnergyTelemetryProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(StellarEvolutionJadeProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(PrimordialRecipeThreadsProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(RecipeThreadHatchInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(HubInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(new InfiniteParallelProvider(), MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(ModuleBaseInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(PrimordialOmegaEngineInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(PrimordialVoidInductionArmatureInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(NineIndustrialInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(BHCInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(EternalGregTechWorkshopInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(DShanhaiAENetworkInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(MatterCopierInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(RecipeTypePatternBufferInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
        reg.registerBlockDataProvider(SelfSynthesisChamberInfoProvider.INSTANCE, MetaMachineBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration reg) {
        StellarJadeProvider.register(reg);
        HelioliftJadeProvider.register(reg);
        HatchJadeProvider.register(reg);
        reg.registerBlockComponent(ChaosOrbitalProvider.INSTANCE, ChaosDeviceBlock.class);
        reg.registerBlockComponent(ChaosOrbitalProvider.INSTANCE, OrbitalControllerMachine.ControllerBlock.class);
        reg.registerBlockComponent(EngineeringSeriesJadeProvider.INSTANCE, Block.class);
        reg.registerBlockIcon(EngineeringSeriesJadeProvider.INSTANCE, Block.class);
        reg.addTooltipCollectedCallback(103, EngineeringSeriesJadeProvider.INSTANCE::collect);
        reg.addBeforeRenderCallback(102, EngineeringSeriesJadeProvider.INSTANCE::theme);
        var knowledgeEntry = new ResourceLocation("gt_shanhai", "knowledge_access");
        reg.addTooltipCollectedCallback(200, (tooltip, accessor) -> {
            var line = KnowledgeHints.jadeLine(accessor.getHitResult());
            if (line != null) tooltip.add(line, knowledgeEntry);
        });
        reg.addAfterRenderCallback(200, (tooltip, rect, graphics, accessor) ->
                KnowledgeHints.jadeRendered(rect, !tooltip.get(knowledgeEntry).isEmpty()));
        reg.registerBlockComponent(StellarEvolutionJadeProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(StellarEvolutionJadeProvider.INSTANCE, StellarTierBlock.class);
        reg.registerBlockComponent(StellarEvolutionJadeProvider.INSTANCE, StarLifterShellBlock.class);
        reg.registerBlockComponent(GuixuEnergyTelemetryProvider.INSTANCE, MetaMachineBlock.class);
        reg.addTooltipCollectedCallback(100, GuixuEnergyTelemetryProvider.INSTANCE::collect);
        reg.addTooltipCollectedCallback(PrimordialRecipeThreadsOverlay.INSTANCE);
        reg.addAfterRenderCallback(PrimordialRecipeThreadsOverlay.INSTANCE);
        reg.registerBlockComponent(PrimordialRecipeThreadsProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(RecipeThreadHatchInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(HubInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(ModuleBaseInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(PrimordialOmegaEngineInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.addConfig(PrimordialOmegaEngineInfoProvider.DETAILED, false);
        reg.addTooltipCollectedCallback(100, PrimordialOmegaEngineInfoProvider.INSTANCE::collect);
        reg.addBeforeRenderCallback(101, PrimordialOmegaEngineInfoProvider.INSTANCE::theme);
        reg.registerBlockComponent(PrimordialJadeIdentity.INSTANCE, Block.class);
        reg.registerBlockComponent(PrimordialVoidInductionArmatureInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(NineIndustrialInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(BHCInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(EternalGregTechWorkshopInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(DShanhaiAENetworkInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(MatterCopierInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(RecipeTypePatternBufferInfoProvider.INSTANCE, MetaMachineBlock.class);
        reg.registerBlockComponent(SelfSynthesisChamberInfoProvider.INSTANCE, MetaMachineBlock.class);
    }
}
