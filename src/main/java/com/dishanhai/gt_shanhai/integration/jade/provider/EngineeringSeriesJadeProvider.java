// Author: dishanhai
package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.starlifter.MillenniumDossier;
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
import snownee.jade.api.Identifiers;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.callback.JadeBeforeRenderCallback.ColorSetting;
import snownee.jade.api.theme.Theme;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;

public enum EngineeringSeriesJadeProvider implements IBlockComponentProvider {
    INSTANCE;

    private static final ResourceLocation ID = MillenniumJadeData.ID;
    private static final String TEXT = "gt_shanhai.tooltip.series.jade.";
    private static final String MILLENNIUM = "gt_shanhai.tooltip.millennium.";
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

    private static MillenniumDossier target(BlockAccessor accessor, IPluginConfig config) {
        var block = accessor.getBlock();
        var id = ForgeRegistries.BLOCKS.getKey(block);
        var dossier = MillenniumDossier.forBlock(id);
        if (dossier == null || !config.get(ID) || accessor.isFakeBlock()
                || accessor.getHitResult().getType() != HitResult.Type.BLOCK) return null;
        var level = Minecraft.getInstance().level;
        if (level == null || accessor.getLevel() != level) return null;
        var pos = accessor.getPosition();
        if (!level.isLoaded(pos) || !level.getBlockState(pos).is(block)
                || block instanceof MillenniumShellBlock && MillenniumWorld.isReplaced(level, pos, accessor.getBlockState())) return null;
        return dossier;
    }

    private static int budget(boolean expanded) {
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        var overlay = IWailaConfig.get().getOverlay();
        int width = Minecraft.getInstance().getWindow().getGuiScaledWidth();
        float scale = overlay.getOverlayScale();
        int budget = Math.min(options.width(), (int) (width * (expanded ? .56f : .5f) / scale));
        // Jade anchors the whole box, without a horizontal clamp. Allow for its +2 frame and +1 X offset.
        int x = (int) (width * overlay.tryFlip(overlay.getOverlayPosX()));
        float anchor = overlay.tryFlip(overlay.getAnchorX());
        if (anchor > 0) budget = Math.min(budget, (int) (x / anchor / scale) - 2);
        if (anchor < 1) budget = Math.min(budget, (int) ((width - x - 1) / (1 - anchor) / scale) - 2);
        int[] padding = overlay.getTheme().padding;
        boolean nativeIcon = overlay.shouldShowIcon() && (!expanded || !options.proxy() || !MillenniumJadeArt.available());
        return budget - padding[1] - padding[3] - (nativeIcon ? 19 : 0);
    }

    private static void appendMillennium(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        var dossier = target(accessor, config);
        if (dossier == null || !tooltip.get(ID).isEmpty()) return;
        int budget = budget(false);
        var helper = tooltip.getElementHelper();
        var inscription = dossier.inscription();
        var row = helper.text(inscription);
        if (row.getCachedSize().x > budget) return;
        if ((!ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().compactJade() || accessor.showDetails()) && I18n.exists(MILLENNIUM + "line")) {
            var full = helper.text(Component.translatable(MILLENNIUM + "line", inscription, dossier.purpose()));
            if (full.getCachedSize().x <= budget) row = full;
        }
        // The existing Stellar collector carries this tagged row into the installed hatch's compatibility page.
        tooltip.add(row.tag(ID));
    }

    @Override
    public IElement getIcon(BlockAccessor accessor, IPluginConfig config, IElement original) {
        if (target(accessor, config) == null) return original;
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        return options.themed() && options.proxy() && MillenniumJadeArt.available() && budget(false) >= MillenniumJadePanel.ICON_WIDTH
                ? IElementHelper.get().spacer(0, 0) : original;
    }

    // Run after Star Harvester. Its collector has already consumed the receiver's inscription if installed.
    public void collect(ITooltip tooltip, Accessor<?> accessor) {
        if (!(accessor instanceof BlockAccessor block) || tooltip.get(ID).isEmpty()) return;
        var dossier = MillenniumDossier.forBlock(ForgeRegistries.BLOCKS.getKey(block.getBlock()));
        if (dossier == null || !ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().themed()) return;
        int width = budget(false);
        if (dossier.controller() && width >= MillenniumJadePanel.ICON_WIDTH
                && (block.showDetails() || !ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().compactJade())) {
            width = budget(true);
        }
        if (width < MillenniumJadePanel.MIN_WIDTH) return;
        var panel = new MillenniumJadePanel(block, dossier, width);
        tooltip.remove(ID);
        tooltip.remove(Identifiers.CORE_OBJECT_NAME);
        tooltip.remove(Identifiers.CORE_MOD_NAME);
        panel.replaceReadings(tooltip);
        tooltip.add(0, panel.tag(ID));
    }

    public boolean theme(ITooltip tooltip, Rect2i area, GuiGraphics graphics, Accessor<?> accessor, ColorSetting colors) {
        if (tooltip.isEmpty() || !ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().themed()
                || (tooltip.get(ID).isEmpty() && tooltip.get(ChaosOrbitalProvider.INSTANCE.getUid()).isEmpty())) return false;
        var first = tooltip.get(0, IElement.Align.LEFT);
        if (!first.isEmpty() && first.getFirst() instanceof MillenniumJadePanel panel) {
            panel.background(tooltip, graphics, area);
            colors.alpha = 0;
            return false;
        }
        if (!(accessor instanceof BlockAccessor block)) return false;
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
