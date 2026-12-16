package com.dishanhai.gt_shanhai.common.fluid;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.DShanhaiCreativeModeTabs;
import com.dishanhai.gt_shanhai.common.item.MiracleFlowBucketItem;
import com.gregtechceu.gtceu.api.GTCEuAPI;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.material.event.MaterialEvent;
import com.gregtechceu.gtceu.api.data.chemical.material.event.MaterialRegistryEvent;
import com.gregtechceu.gtceu.api.data.chemical.material.info.MaterialIconSet;
import com.gregtechceu.gtceu.api.fluids.FluidBuilder;
import com.gregtechceu.gtceu.api.fluids.store.FluidStorageKeys;
import com.tterrag.registrate.util.entry.FluidEntry;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

import static com.dishanhai.gt_shanhai.GTDishanhaiRegistration.REGISTRATE;

/** 山海：供配方與儲槽使用的獨立流體。 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class DShanhaiFluids {
    public static FluidEntry<ForgeFlowingFluid.Flowing> MIRACLE_FLOW;
    public static ItemEntry<MiracleFlowBucketItem> MIRACLE_FLOW_BUCKET;
    public static Material LUMENWEFT;

    public static void init() {
        var texture = new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/fluid/miracle_flow");
        var fluid = REGISTRATE.fluid("miracle_flow", texture, texture)
                .source(ForgeFlowingFluid.Source::new)
                .noBlock()
                // 保留桶供應器，只移除不存在的世界流體方塊供應器。
                .fluidProperties(properties -> properties.block(null));
        MIRACLE_FLOW_BUCKET = fluid.bucket(MiracleFlowBucketItem::new)
                .model(NonNullBiConsumer.noop())
                .register();
        MIRACLE_FLOW = fluid.register();

        // GT registers material buckets before the addon selects its creative tab.
        for (var key : List.of(FluidStorageKeys.LIQUID, FluidStorageKeys.MOLTEN)) {
            var bucket = REGISTRATE.get(key.getRegistryNameFor(LUMENWEFT) + "_bucket", Registries.ITEM);
            REGISTRATE.setCreativeTab(bucket, DShanhaiCreativeModeTabs.TAB_DISHANHAI);
        }
    }

    @SubscribeEvent
    public static void registerMaterialRegistry(MaterialRegistryEvent event) {
        GTCEuAPI.materialManager.createRegistry(GTDishanhaiMod.MOD_ID);
    }

    @SubscribeEvent
    public static void registerAetherophasicFluids(MaterialEvent event) {
        new Material.Builder(new ResourceLocation(GTDishanhaiMod.MOD_ID, "unstable_aetherophase"))
                .fluid().color(0xAE75FF).buildAndRegister();
        new Material.Builder(new ResourceLocation(GTDishanhaiMod.MOD_ID, "stable_aetherophase"))
                .fluid().color(0x86DAFF).buildAndRegister();
        LUMENWEFT = new Material.Builder(new ResourceLocation(GTDishanhaiMod.MOD_ID, "lumenweft"))
                .iconSet(new MaterialIconSet("gt_shanhai_lumenweft"))
                .fluid(FluidStorageKeys.LIQUID, new FluidBuilder().customStill().temperature(2800)
                        .translation("gtceu.fluid.liquid_generic"))
                .fluid(FluidStorageKeys.MOLTEN, new FluidBuilder().customStill().temperature(3600))
                .buildAndRegister();
    }

    private DShanhaiFluids() {}
}
