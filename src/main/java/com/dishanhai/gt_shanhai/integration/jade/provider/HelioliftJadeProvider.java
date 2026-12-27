package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPart;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.integration.jade.provider.HelioliftJadePanel.Layout;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.Identifiers;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.config.IWailaConfig;
import snownee.jade.api.ui.IElement;
import snownee.jade.api.ui.IElementHelper;
import snownee.jade.overlay.OverlayRenderer;

/** A client-side survey of the aimed part. Only the polar aperture has a block entity. */
public enum HelioliftJadeProvider implements IBlockComponentProvider {
    INSTANCE;

    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "heliolift");

    public static void register(IWailaClientRegistration reg) {
        reg.registerBlockComponent(INSTANCE, HelioliftPart.class);
        reg.registerBlockIcon(INSTANCE, HelioliftPart.class);
        reg.addTooltipCollectedCallback(104, (tooltip, accessor) -> {
            if (!(accessor instanceof BlockAccessor block) || !(block.getBlock() instanceof HelioliftPart)) return;
            var elements = tooltip.get(ID);
            if (elements.size() != 1 || !(elements.getFirst() instanceof HelioliftJadePanel panel)) return;
            // Keep the mod label, harvest tool, coordinates, knowledge hints and third-party diagnostics.
            tooltip.remove(Identifiers.CORE_OBJECT_NAME);
            tooltip.remove(ID);
            tooltip.add(0, panel);
        });
        reg.addBeforeRenderCallback(103, (tooltip, area, g, accessor, colors) -> {
            var panel = first(tooltip);
            if (panel == null) return false;
            float scale = MillenniumJadePanel.place(tooltip, g, area, 1);
            // Jade 11.13.3 omits renderBackgroundCallback from loadComplete's sorted callback lists.
            // Paint in screen coordinates here, before Jade applies its own translation and fade.
            if (colors.alpha <= 0) return false;
            var bounds = new Rect(0, 0, Math.round(area.getWidth() / scale), Math.round(area.getHeight() / scale));
            var pose = g.pose();
            pose.pushPose();
            try {
                pose.translate(area.getX(), area.getY(), Minecraft.getInstance().screen == null ? 1 : 100);
                pose.scale(scale, scale, 1);
                TooltipSurface.panel(g, bounds, panel.theme, colors.alpha * OverlayRenderer.alpha);
                colors.alpha = 0;
            } finally {
                pose.popPose();
            }
            return false;
        });
    }

    private static @Nullable HelioliftJadePanel first(ITooltip tooltip) {
        if (tooltip.isEmpty()) return null;
        var row = tooltip.get(0, IElement.Align.LEFT);
        return !row.isEmpty() && row.getFirst() instanceof HelioliftJadePanel panel ? panel : null;
    }

    private static @Nullable Layout layout(BlockAccessor block, IPluginConfig config) {
        var client = Minecraft.getInstance();
        var level = client.level;
        if (level == null || level != block.getLevel() || block.isFakeBlock() || !config.get(ID)
                || block.getHitResult().getType() != HitResult.Type.BLOCK
                || !level.isLoaded(block.getPosition()) || level.getBlockState(block.getPosition()) != block.getBlockState()) {
            return null;
        }
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        if (!options.themed()) return null;
        var jade = IWailaConfig.get();
        var overlay = jade.getOverlay();
        int[] padding = overlay.getTheme().padding;
        // In LITE mode Jade can withhold the entire provider but still ask it for an icon.
        boolean lite = jade.getGeneral().getDisplayMode() == IWailaConfig.DisplayMode.LITE && !block.showDetails();
        return HelioliftJadePanel.measure(client.getWindow().getGuiScaledWidth(), options.width(),
                overlay.getOverlayScale(), padding[1] + padding[3], overlay.shouldShowIcon(),
                options.proxy() && !lite, block.showDetails() || !options.compactJade());
    }

    @Override public ResourceLocation getUid() { return ID; }

    @Override
    public IElement getIcon(BlockAccessor block, IPluginConfig config, IElement original) {
        var layout = layout(block, config);
        return layout != null && layout.badge() ? IElementHelper.get().spacer(0, 0) : original;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor block, IPluginConfig config) {
        var layout = layout(block, config);
        if (layout == null || !layout.usable() || !(block.getBlock() instanceof HelioliftPart part)) return;
        var level = Minecraft.getInstance().level;
        var site = HelioliftSurvey.locate(level, block.getPosition());
        var reading = site == null ? null : HelioliftSurvey.read(level, site);
        var item = block.getPickedResult();
        var title = item.isEmpty() ? part.getName() : item.getHoverName();
        tooltip.add(new HelioliftJadePanel(layout, title, part.material(), site, reading).tag(ID));
    }
}
