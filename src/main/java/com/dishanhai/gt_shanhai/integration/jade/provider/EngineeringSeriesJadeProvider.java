// Author: dishanhai
package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltips;
import com.dishanhai.gt_shanhai.common.machine.aetherophasic.AetherophasicEnginePreviewMachine;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.Accessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.callback.JadeBeforeRenderCallback.ColorSetting;
import snownee.jade.api.theme.Theme;

public enum EngineeringSeriesJadeProvider implements IBlockComponentProvider {
    INSTANCE;

    private static final ResourceLocation ID = new ResourceLocation("gt_shanhai", "engineering_series");
    private static final String TEXT = "gt_shanhai.tooltip.series.jade.";
    private TooltipTheme lastMaterial;
    private Theme lastTheme;

    @Override public ResourceLocation getUid() { return ID; }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (ChaosDeviceBlock.deviceOf(accessor.getBlock()) != null) return;
        var device = SeriesTooltipCatalog.device(accessor.getBlock().asItem());
        if (device == null || device.style().series().getId().equals(SeriesTooltipCatalog.STELLAR)) return;
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        AetherophasicEnginePreviewMachine engine = accessor.getBlockEntity() instanceof MetaMachineBlockEntity holder
                && holder.getMetaMachine() instanceof AetherophasicEnginePreviewMachine machine ? machine : null;
        boolean working = engine != null && engine.getRecipeLogic().isWorking();
        if (options.themed() && options.proxy() && device.level() != SeriesTooltipCatalog.Level.T0) {
            tooltip.add(new SeriesJadeArt(device.art(), working ? .9f : 0, device.style().accent(), options.compactJade()).tag(ID));
            tooltip.append(device.style().department(), ID);
        } else {
            tooltip.add(device.style().department(), ID);
        }
        if (engine != null) {
            tooltip.add(Component.translatable(TEXT + (working ? "active" : "idle")), ID);
            if (engine.getLastCompletionTick() >= 0) {
                tooltip.add(Component.translatable("gt_shanhai.multiblock.aetherophasic_engine_preview.settled_at",
                        engine.getLastCompletionTick()), ID);
            }
        }
    }

    public boolean theme(ITooltip tooltip, Rect2i area, GuiGraphics graphics, Accessor<?> accessor, ColorSetting colors) {
        if (!(accessor instanceof BlockAccessor block) || !ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().themed()
                || (tooltip.get(ID).isEmpty() && tooltip.get(ChaosOrbitalProvider.INSTANCE.getUid()).isEmpty())) return false;
        var device = SeriesTooltipCatalog.device(block.getBlock().asItem());
        if (device == null) return false;
        var material = SeriesTooltips.material(device.style(), graphics.guiWidth(), graphics.guiHeight());
        if (!material.equals(lastMaterial)) {
            lastMaterial = material;
            lastTheme = new Theme();
            lastTheme.id = ID;
            lastTheme.backgroundColor = material.background() & 0xffffff;
            lastTheme.titleColor = material.title();
            lastTheme.normalColor = material.body();
            lastTheme.borderColor[0] = material.accent();
            for (int index = 1; index < lastTheme.borderColor.length; index++) lastTheme.borderColor[index] = material.edge();
            lastTheme.squareBorder = true;
            lastTheme.opacity = (material.background() >>> 24) / 255f;
        }
        colors.theme.setValue(lastTheme);
        return false;
    }
}
