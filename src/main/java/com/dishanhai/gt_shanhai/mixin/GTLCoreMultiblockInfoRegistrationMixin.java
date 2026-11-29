package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingClient;
import com.dishanhai.gt_shanhai.config.MultiblockRegistryConfig;
import com.dishanhai.gt_shanhai.integration.jei.MultiblockPreviewRegistrationHelper;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import com.gregtechceu.gtceu.integration.jei.GTJEIPlugin;
import com.gregtechceu.gtceu.integration.jei.multipage.MultiblockInfoCategory;
import com.gregtechceu.gtceu.integration.jei.multipage.MultiblockInfoWrapper;
import mezz.jei.api.registration.IRecipeRegistration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Prevents one broken GTLCore pattern preview from dropping the complete JEI multiblock category.
 */
@Mixin(value = GTJEIPlugin.class, priority = 1100, remap = false)
public abstract class GTLCoreMultiblockInfoRegistrationMixin {

    private static final Logger LOG = LoggerFactory.getLogger("gt_shanhai_jei_multiblock");

    @Redirect(method = "registerRecipes", at = @At(value = "INVOKE",
            target = "Lcom/gregtechceu/gtceu/integration/jei/multipage/MultiblockInfoCategory;registerRecipes(Lmezz/jei/api/registration/IRecipeRegistration;)V"),
            remap = false)
    private void gtShanhai$registerRecoverablePreviews(IRecipeRegistration registry) {
        ShanhaiLoadingClient.registerStructurePreviews(GTRegistries.MACHINES.values(), MachineDefinition::getId,
                definitions -> gtShanhai$collectPreviews(registry, definitions));
    }

    @org.spongepowered.asm.mixin.Unique
    private void gtShanhai$collectPreviews(IRecipeRegistration registry, Iterable<MachineDefinition> definitions) {
        AtomicInteger failed = new AtomicInteger();
        List<MultiblockInfoWrapper> wrappers = MultiblockPreviewRegistrationHelper.collect(
                definitions,
                definition -> definition instanceof MultiblockMachineDefinition multiblock
                        && multiblock.isRenderXEIPreview()
                        && !MultiblockRegistryConfig.isDisabled(multiblock.getId()),
                definition -> new MultiblockInfoWrapper((MultiblockMachineDefinition) definition),
                (definition, error) -> {
                    failed.incrementAndGet();
                    LOG.warn("[山海JEI] 跳过无法建立结构预览的多方块: {}",
                            definition.getId(), error);
                });

        registry.addRecipes(MultiblockInfoCategory.RECIPE_TYPE, wrappers);
        LOG.info("[山海JEI] GTCEu 多方块结构预览已注册: {}, 跳过失败: {}",
                wrappers.size(), failed.get());
    }
}
