// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.client.gui.ShanhaiTooltips;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderTooltipEvent;
import org.joml.Vector2i;

import javax.annotation.Nullable;
import java.util.List;

/** Exclude sidebars before Forge wraps text. Reserve the slot frame, not just the pointer pixel. */
record SeriesTooltipSlot(Rect slot, Rect area, List<Rect> exclusions) {
    static SeriesTooltipSlot of(Rect slot, Rect viewport, List<Rect> exclusions) {
        int left = viewport.x(), right = viewport.right();
        for (Rect rect : exclusions) {
            if (rect.height() < viewport.height() / 2 || rect.intersection(viewport) == 0) continue;
            if (rect.right() <= slot.x()) left = Math.max(left, rect.right());
            if (rect.x() >= slot.right()) right = Math.min(right, rect.x());
        }
        return new SeriesTooltipSlot(slot, new Rect(left, viewport.y(), right - left, viewport.height()), exclusions);
    }

    TooltipTheme fit(TooltipTheme base) {
        int room = Math.max(slot.x() - area.x(), area.right() - slot.right()) - 4;
        // In extremely tight spaces let UUK consider above/below instead of splitting words into letters.
        int width = Math.min(base.maximumWidth(), room >= 74 ? room : area.width());
        if (width >= base.maximumWidth() || width < 74) return base;
        int pad = Math.min(base.padding(), width < 180 ? 5 : 8);
        return new TooltipTheme(base.background(), base.edge(), base.accent(), base.shadow(), base.highlight(),
                base.title(), base.body(), base.secondary(), base.muted(), base.good(), base.warning(), base.fault(),
                base.border(), base.cut(), pad, base.gap(), Math.min(base.minimumWidth(), width), width,
                base.enterMs(), base.exitMs());
    }

    Rect place(Rect viewport, int width, int height) {
        // A third-party image may be wider than the wrapped text. Keep its native size.
        var available = width <= area.width() ? area : viewport;
        var box = TooltipPositionResolver.resolve(available, slot, width, height, exclusions, null).bounds();
        if (box.intersection(slot) == 0) return box;
        // The resolver scores exclusions by area. A large sidebar can outweigh the entire 18px slot.
        if (slot.x() - available.x() >= width + 4) return new Rect(slot.x() - width - 4, box.y(), width, height);
        if (available.right() - slot.right() >= width + 4) return new Rect(slot.right() + 4, box.y(), width, height);
        if (slot.y() - available.y() >= height + 4) return new Rect(box.x(), slot.y() - height - 4, width, height);
        if (available.bottom() - slot.bottom() >= height + 4) return new Rect(box.x(), slot.bottom() + 4, width, height);
        return box;
    }

    @Nullable
    static SeriesTooltipSlot hovered(ItemStack stack, int width, int height) {
        if (!(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen)
                || !screen.getMenu().getCarried().isEmpty()) return null;
        var slot = screen.getSlotUnderMouse();
        if (slot == null || !ItemStack.isSameItemSameTags(stack, slot.getItem()) || ShanhaiTooltips.hasJeiHover()) return null;
        var frame = new Rect(screen.getGuiLeft() + slot.x - 1, screen.getGuiTop() + slot.y - 1, 18, 18);
        var viewport = TooltipSurface.viewport(width, height);
        if (frame.intersection(viewport) == 0) return null;
        return SeriesTooltipSlot.of(frame, viewport, ShanhaiTooltips.exclusions(screen, width, height));
    }

    static boolean item(RenderTooltipEvent.Pre event, ResourceLocation id, TooltipTheme base) {
        var layout = hovered(event.getItemStack(), event.getScreenWidth(), event.getScreenHeight());
        if (layout == null || event.getTooltipPositioner() != DefaultTooltipPositioner.INSTANCE
                || layout.slot().intersection(new Rect(event.getX(), event.getY(), 1, 1)) == 0) {
            return SeriesTooltips.item(event, id, base);
        }
        var theme = layout.fit(base);
        var rows = SeriesTooltipPages.visible(event, id, theme, layout.exclusions(), layout.area(), layout.slot());
        return SeriesTooltips.draw(event.getGraphics(), event.getFont(), rows, event.getX(), event.getY(),
                (w, h, x, y, bodyWidth, bodyHeight) -> {
                    int pad = theme.padding();
                    var bounds = layout.place(TooltipSurface.viewport(w, h),
                            Math.max(theme.minimumWidth(), bodyWidth + pad * 2), bodyHeight + pad * 2);
                    return new Vector2i(bounds.x() + pad, bounds.y() + pad);
                }, theme);
    }
}
