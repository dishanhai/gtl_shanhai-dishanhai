package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLEnvironment;

/** 山海：Integrate 歸墟視界樞核，沿用 master 的機器註冊階段。 */
public final class GuixuVisionCoreMachines {
    public static final String ID = "guixu_vision_core";
    private static MultiblockMachineDefinition definition;
    public static final String CONTAINMENT_ID = "guixu_penrose_containment_field";
    public static final String KERR_ID = "guixu_kerr_singularity_engine";
    public static final String STAR_LIFTING_ID = "guixu_star_lifting_module";
    public static final String MILLENNIUM_ID = "guixu_millennium_module";
    private static MultiblockMachineDefinition containmentDefinition;

    private GuixuVisionCoreMachines() {}

    public static void init() {
        if (definition != null) return;
        GuixuHostGeometry.verify();
        GuixuVisionCoreMachine.assertFieldHolderComplete();
        var casing = new ResourceLocation("gtlcore", "block/casings/dimension_injection_casing");
        var overlay = GTCEu.id("block/multiblock/fusion_reactor");
        definition = GTDishanhaiRegistration.REGISTRATE
                .multiblock(ID, GuixuVisionCoreMachine::new)
                .rotationState(RotationState.NON_Y_AXIS)
                .recipeTypes(DShanhaiRecipeTypes.GUIXU_MATTER_DECOMPRESSION,
                        DShanhaiRecipeTypes.GUIXU_ENERGY_EXTRACTION,
                        DShanhaiRecipeTypes.GUIXU_PARADIGM_SIMPLIFICATION)
                .pattern(GuixuVisionCoreStructure::createPattern)
                .workableCasingRenderer(casing, overlay)
                .renderer(() -> new com.dishanhai.gt_shanhai.client.renderer.hostfx.GuixuHostFxRenderer(casing, overlay))
                .hasTESR(true)
                .appearanceBlock(GuixuVisionCoreStructure::appearanceBlock)
                .register();
        if (FMLEnvironment.dist.isClient()) {
            var renderer = definition.getRenderer();
            if (!renderer.getClass().getName().equals(
                    "com.dishanhai.gt_shanhai.client.renderer.hostfx.GuixuHostFxRenderer")) {
                throw new IllegalStateException("[SHANHAI-HOST] 动态特效渲染器未挂上：" + renderer.getClass().getName());
            }
        }
        GTDishanhaiMod.LOGGER.info("[SHANHAI-HOST] 已注册 {}", ID);
        registerContainment(overlay);
        GTDishanhaiRegistration.REGISTRATE
                .multiblock(KERR_ID, GuixuKerrSingularityModule::new)
                .rotationState(RotationState.ALL)
                .recipeTypes(GTRecipeTypes.DUMMY_RECIPES)
                .pattern(GuixuPenroseContainmentStructure::createKerrPattern)
                .appearanceBlock(GuixuPenroseContainmentStructure::appearanceBlock)
                .workableCasingRenderer(new ResourceLocation("kubejs", "block/hollow_casing"), overlay)
                .tooltips(Component.translatable("gt_shanhai.multiblock.guixu_kerr_singularity_engine.tooltip"))
                .register();
        GTDishanhaiRegistration.REGISTRATE
                .multiblock(STAR_LIFTING_ID, GuixuStarLiftingModule::new)
                .rotationState(RotationState.ALL)
                .recipeTypes(DShanhaiRecipeTypes.STAR_LIFTING)
                .pattern(GuixuPenroseContainmentStructure::createStarLiftingPattern)
                .appearanceBlock(GuixuPenroseContainmentStructure::appearanceBlock)
                .workableCasingRenderer(new ResourceLocation("kubejs", "block/hollow_casing"),
                        GTCEu.id("block/multiblock/fusion_reactor"))
                .tooltips(Component.translatable("gt_shanhai.multiblock.guixu_star_lifting_module.tooltip"))
                .register();
        GTDishanhaiRegistration.REGISTRATE
                .multiblock(MILLENNIUM_ID, GuixuMillenniumModule::new)
                .rotationState(RotationState.ALL)
                .recipeTypes(DShanhaiRecipeTypes.MILLENNIUM_ENGINEERING)
                .pattern(GuixuPenroseContainmentStructure::createPattern)
                .appearanceBlock(GuixuPenroseContainmentStructure::appearanceBlock)
                .workableCasingRenderer(new ResourceLocation("kubejs", "block/hollow_casing"),
                        GTCEu.id("block/multiblock/assembly_line"))
                .tooltips(Component.translatable("gt_shanhai.multiblock.guixu_millennium_module.tooltip"))
                .register();
    }

    /** 歸墟彭羅斯黑洞遏制場：被動模組，掛 DUMMY 配方類型只為滿足多方塊註冊。 */
    private static void registerContainment(ResourceLocation overlay) {
        containmentDefinition = GTDishanhaiRegistration.REGISTRATE
                .multiblock(CONTAINMENT_ID, GuixuPenroseContainmentModule::new)
                .rotationState(RotationState.ALL)
                .recipeTypes(GTRecipeTypes.DUMMY_RECIPES)
                .pattern(GuixuPenroseContainmentStructure::createPattern)
                .appearanceBlock(GuixuPenroseContainmentStructure::appearanceBlock)
                .workableCasingRenderer(new ResourceLocation("kubejs", "block/hollow_casing"), overlay)
                .register();
        GTDishanhaiMod.LOGGER.info("[SHANHAI-CONTAINMENT] 已注册 {}", CONTAINMENT_ID);
    }

    public static MultiblockMachineDefinition guixuPenroseContainment() {
        return containmentDefinition;
    }

    public static MultiblockMachineDefinition guixuVisionCore() {
        return definition;
    }
}
