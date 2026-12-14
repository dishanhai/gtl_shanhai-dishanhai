// Author: dishanhai
package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltips;
import com.dishanhai.gt_shanhai.common.machine.aetherophasic.AetherophasicEnginePreviewMachine;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumShellBlock;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.registries.ForgeRegistries;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.Accessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.callback.JadeBeforeRenderCallback.ColorSetting;
import snownee.jade.api.theme.Theme;

import java.util.Set;

public enum EngineeringSeriesJadeProvider implements IBlockComponentProvider {
    INSTANCE;

    private static final ResourceLocation ID = new ResourceLocation("gt_shanhai", "engineering_series");
    private static final String TEXT = "gt_shanhai.tooltip.series.jade.";
    private static final String MILLENNIUM = "gt_shanhai.tooltip.millennium.";
    private static final Set<String> MILLENNIUM_BLOCKS = Set.of(
            "millennium_armor", "millennium_rim", "millennium_reflector", "millennium_signal",
            "millennium_joint", "millennium_lattice", "millennium_core", "millennium_corona",
            "millennium_stars", "millennium_dock", "millennium_input_bus", "millennium_output_bus",
            "millennium_dynamo", "millennium_fuel_hatch", "millennium_reagent_hatch", "millennium_product_hatch",
            "millennium_transmitter", "millennium_research_hatch");
    private TooltipTheme lastMaterial;
    private Theme lastTheme;

    @Override public ResourceLocation getUid() { return ID; }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (ChaosDeviceBlock.deviceOf(accessor.getBlock()) != null) return;
        var device = SeriesTooltipCatalog.device(accessor.getBlock().asItem());
        if (device == null) {
            appendMillennium(tooltip, accessor, config);
            return;
        }
        if (device.style().series().getId().equals(SeriesTooltipCatalog.STELLAR)) return;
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

    private static void appendMillennium(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        var block = accessor.getBlock();
        var id = ForgeRegistries.BLOCKS.getKey(block);
        if (id == null || !ID.getNamespace().equals(id.getNamespace()) || !MILLENNIUM_BLOCKS.contains(id.getPath())) return;
        if (!config.get(ID) || accessor.isFakeBlock() || accessor.getHitResult().getType() != HitResult.Type.BLOCK) return;
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null || accessor.getLevel() != level) return;
        var pos = accessor.getPosition();
        if (!level.isLoaded(pos) || !level.getBlockState(pos).is(block)
                || block instanceof MillenniumShellBlock && MillenniumWorld.isReplaced(level, pos)) return;
        if (!tooltip.get(ID).isEmpty()) return;
        String key = MILLENNIUM + id.getPath().substring("millennium_".length());
        if (!I18n.exists(key + ".inscription")) return;
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        var overlay = IWailaConfig.get().getOverlay();
        int width = client.getWindow().getGuiScaledWidth();
        float scale = overlay.getOverlayScale();
        int budget = Math.min(options.width(), (int) (width * .5f / scale));
        // Jade anchors the whole box, without a horizontal clamp. Allow for its +2 frame and +1 X offset.
        int x = (int) (width * overlay.tryFlip(overlay.getOverlayPosX()));
        float anchor = overlay.tryFlip(overlay.getAnchorX());
        if (anchor > 0) budget = Math.min(budget, (int) (x / anchor / scale) - 2);
        if (anchor < 1) budget = Math.min(budget, (int) ((width - x - 1) / (1 - anchor) / scale) - 2);
        int[] padding = overlay.getTheme().padding;
        budget -= padding[1] + padding[3] + (overlay.shouldShowIcon() ? 19 : 0);
        var helper = tooltip.getElementHelper();
        var inscription = Component.translatable(key + ".inscription");
        var row = helper.text(inscription);
        if (row.getCachedSize().x > budget) return;
        if ((!options.compactJade() || accessor.showDetails()) && I18n.exists(key + ".purpose") && I18n.exists(MILLENNIUM + "line")) {
            var full = helper.text(Component.translatable(MILLENNIUM + "line", inscription, Component.translatable(key + ".purpose")));
            if (full.getCachedSize().x <= budget) row = full;
        }
        // The existing Stellar collector carries this tagged row into the installed hatch's compatibility page.
        tooltip.add(row.tag(ID));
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
