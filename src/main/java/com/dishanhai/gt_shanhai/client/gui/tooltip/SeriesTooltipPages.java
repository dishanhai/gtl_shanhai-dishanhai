// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui.tooltip;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.ShanhaiKeyMappings;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.client.gui.text.UiShortcutKeycaps;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.settings.KeyModifier;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class SeriesTooltipPages {
    record Hover(Screen screen, ResourceLocation item, boolean details, boolean topology, @Nullable Rect slot) {
        int pageAfter(@Nullable Hover previous, int oldPage, int count) {
            return equals(previous) ? Math.min(oldPage, count - 1) : 0;
        }
    }

    private static Hover hover;
    private static int page, pageCount, anchorX, anchorY;
    private static long frame, lastSeen;

    private SeriesTooltipPages() {}

    static List<ClientTooltipComponent> visible(RenderTooltipEvent.Pre event, ResourceLocation id, TooltipTheme theme,
                                                List<Rect> exclusions) {
        return visible(event, id, theme, exclusions,
                TooltipSurface.viewport(event.getScreenWidth(), event.getScreenHeight()), null);
    }

    static List<ClientTooltipComponent> visible(RenderTooltipEvent.Pre event, ResourceLocation id, TooltipTheme theme,
                                                List<Rect> exclusions, Rect viewport, @Nullable Rect slot) {
        var rows = event.getComponents();
        if (rows.size() <= 1) return rows;
        int body = rows.stream().mapToInt(ClientTooltipComponent::getHeight).sum() + 2;
        var font = event.getFont();
        // Resolve against the same anchor and free area used to place the rendered page.
        var anchor = slot == null ? new Rect(event.getX(), event.getY(), 1, 1) : slot;
        int inset = theme.padding() * 2;
        int contentWidth = rows.stream().mapToInt(row -> row.getWidth(font)).max().orElse(0) + inset;
        int clearance = topClearance(viewport, anchor,
                Math.max(theme.minimumWidth(), contentWidth), body + inset, exclusions);
        int area = viewport.height() - clearance - inset;
        if (body <= area) return rows;

        int width = Math.max(1, Math.min(theme.maximumWidth(), event.getScreenWidth() - TooltipSurface.SAFE_MARGIN * 2)
                - theme.padding() * 2);
        var previous = ShanhaiKeyMappings.TOOLTIP_PREVIOUS_PAGE;
        var next = ShanhaiKeyMappings.TOOLTIP_NEXT_PAGE;
        var keys = Component.translatable(SeriesTooltipCatalog.TEXT + "page_keys", label(previous), label(next));
        int footerHeight = (font.split(keys, width).size() + 1) * (font.lineHeight + 1) + 3;
        int limit = area - rows.getFirst().getHeight() - footerHeight - 2;
        var slices = partition(rows, limit);
        if (slices.size() < 2) return rows;

        // Adjacent slots may contain the same item with different names and pages.
        var target = new Hover(Minecraft.getInstance().screen, id, SeriesTooltipInput.details(),
                SeriesTooltipInput.topology(), slot);
        pageCount = slices.size();
        page = target.pageAfter(lastSeen < frame - 1 ? null : hover, page, pageCount);
        hover = target;
        lastSeen = frame;
        anchorX = event.getX();
        anchorY = event.getY();
        var visible = new ArrayList<ClientTooltipComponent>();
        visible.add(rows.getFirst());
        visible.addAll(slices.get(page));
        visible.addAll(font.split(Component.translatable(SeriesTooltipCatalog.TEXT + "page", page + 1, pageCount), width)
                .stream().map(ClientTooltipComponent::create).toList());
        visible.addAll(font.split(keys, width).stream().map(ClientTooltipComponent::create).toList());
        return visible;
    }

    static int topClearance(Rect viewport, Rect anchor, int width, int height, List<Rect> exclusions) {
        if (exclusions.isEmpty()) return 0;
        var desired = TooltipPositionResolver.resolve(viewport, anchor, width, height, exclusions, null).bounds();
        int floor = viewport.y();
        for (var exclusion : exclusions) {
            if (exclusion.y() <= viewport.y() && exclusion.bottom() < anchor.y()
                    && exclusion.height() < viewport.height() / 2 && desired.intersection(exclusion) > 0) {
                floor = Math.max(floor, exclusion.bottom() + 2);
            }
        }
        return floor - viewport.y();
    }

    static List<List<ClientTooltipComponent>> partition(List<ClientTooltipComponent> rows, int limit) {
        if (limit <= 0) return List.of();
        var pages = new ArrayList<List<ClientTooltipComponent>>();
        int start = 1, used = 0;
        for (int i = start; i < rows.size(); i++) {
            int height = rows.get(i).getHeight();
            if (height > limit) return List.of(); // Preserve an oversized native image as an atomic component.
            boolean keepHeading = rows.get(i) instanceof SeriesTooltips.SectionHeading
                    && i + 1 < rows.size() && height + rows.get(i + 1).getHeight() <= limit;
            int needed = keepHeading ? height + rows.get(i + 1).getHeight() : height;
            if (used + needed > limit) {
                pages.add(rows.subList(start, i));
                start = i;
                used = 0;
            }
            used += height;
        }
        pages.add(rows.subList(start, rows.size()));
        return pages;
    }

    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) frame++;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void keys(ScreenEvent.KeyPressed.Pre event) {
        if (hover == null || hover.screen() != event.getScreen() || lastSeen < frame - 1) return;
        var client = Minecraft.getInstance();
        var window = client.getWindow();
        int x = (int) (client.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        int y = (int) (client.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        if (Math.abs(x - anchorX) > 8 || Math.abs(y - anchorY) > 8) return;
        var key = InputConstants.getKey(event.getKeyCode(), event.getScanCode());
        if (matches(ShanhaiKeyMappings.TOOLTIP_PREVIOUS_PAGE, key)) page = Math.max(0, page - 1);
        if (matches(ShanhaiKeyMappings.TOOLTIP_NEXT_PAGE, key)) page = Math.min(pageCount - 1, page + 1);
    }

    private static Component label(KeyMapping mapping) {
        return mapping == null ? UiShortcutKeycaps.unbound() : UiShortcutKeycaps.binding(mapping);
    }

    private static boolean matches(KeyMapping mapping, InputConstants.Key key) {
        return mapping != null && !mapping.isUnbound() && (mapping.getKeyModifier() == KeyModifier.NONE
                ? mapping.getKey().equals(key) && mapping.getKeyConflictContext().isActive()
                : mapping.isActiveAndMatches(key));
    }
}
