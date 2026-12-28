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
import java.util.function.ToIntFunction;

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
        int body = height(rows) + 2;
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
        var hints = new ArrayList<ClientTooltipComponent>();
        var previous = label(ShanhaiKeyMappings.TOOLTIP_PREVIOUS_PAGE);
        var next = label(ShanhaiKeyMappings.TOOLTIP_NEXT_PAGE);
        for (var command : commands(previous, next, width, font::width)) {
            for (var line : font.split(command, width)) hints.add(ClientTooltipComponent.create(line));
        }
        // Account for the native title gap and the existing three-pixel footer clearance.
        int room = area - rows.getFirst().getHeight() - 2 - height(hints) - 3;

        // Adjacent slots may contain the same item with different names and pages.
        var target = new Hover(Minecraft.getInstance().screen, id, SeriesTooltipInput.details(),
                SeriesTooltipInput.topology(), slot);
        int counterHeight = font.lineHeight + 1;
        int current;
        List<List<ClientTooltipComponent>> slices;
        List<ClientTooltipComponent> counter;
        while (true) {
            slices = partition(rows, room - counterHeight);
            if (slices.size() < 2) return rows;
            current = target.pageAfter(lastSeen < frame - 1 ? null : hover, page, slices.size());
            var number = Component.translatable(SeriesTooltipCatalog.TEXT + "page", current + 1, slices.size());
            counter = font.split(number, width).stream().map(ClientTooltipComponent::create).toList();
            int measured = height(counter);
            // Reserve the last page's digits from page one so crossing from 9 to 10 keeps the same slices.
            if (slices.size() >= 10 && current + 1 < slices.size()) {
                var last = Component.translatable(SeriesTooltipCatalog.TEXT + "page", slices.size(), slices.size());
                measured = Math.max(measured, font.split(last, width).size() * (font.lineHeight + 1));
            }
            if (measured <= counterHeight) break;
            // Long translations can wrap the counter too. Only grow the reservation.
            counterHeight = measured;
        }
        pageCount = slices.size();
        page = current;
        hover = target;
        lastSeen = frame;
        anchorX = event.getX();
        anchorY = event.getY();
        var visible = new ArrayList<ClientTooltipComponent>();
        visible.add(rows.getFirst());
        visible.addAll(slices.get(page));
        visible.addAll(counter);
        visible.addAll(hints);
        return visible;
    }

    private static int height(List<ClientTooltipComponent> rows) {
        return rows.stream().mapToInt(ClientTooltipComponent::getHeight).sum();
    }

    static List<Component> commands(@Nullable Component previous, @Nullable Component next,
                                    int width, ToIntFunction<Component> measure) {
        String prefix = SeriesTooltipCatalog.TEXT;
        if (previous == null && next == null) return List.of(Component.translatable(prefix + "page_unbound"));
        if (previous == null || next == null) {
            return List.of(Component.translatable(prefix + "page_cycle", previous == null ? next : previous));
        }
        var both = Component.translatable(prefix + "page_keys", previous, next);
        if (measure.applyAsInt(both) <= width) return List.of(both);
        return List.of(Component.translatable(prefix + "page_previous", previous),
                Component.translatable(prefix + "page_next", next));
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
        if (!active(event.getScreen())) return;
        var client = Minecraft.getInstance();
        var window = client.getWindow();
        int x = (int) (client.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth());
        int y = (int) (client.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight());
        press(x, y, InputConstants.getKey(event.getKeyCode(), event.getScanCode()));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mouse(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!active(event.getScreen())) return;
        press((int) event.getMouseX(), (int) event.getMouseY(), InputConstants.Type.MOUSE.getOrCreate(event.getButton()));
    }

    private static boolean active(Screen screen) {
        return hover != null && hover.screen() == screen && lastSeen >= frame - 1;
    }

    // Observe both input sources without consuming the inventory's press or release.
    private static void press(int x, int y, InputConstants.Key key) {
        if (Math.abs(x - anchorX) > 8 || Math.abs(y - anchorY) > 8) return;
        page = turn(page, pageCount, binding(ShanhaiKeyMappings.TOOLTIP_PREVIOUS_PAGE, key),
                binding(ShanhaiKeyMappings.TOOLTIP_NEXT_PAGE, key));
    }

    enum Binding { UNBOUND, IDLE, PRESSED }

    static int turn(int current, int count, Binding previous, Binding next) {
        if (count < 2 || previous == next) return current;
        int step = previous == Binding.PRESSED ? -1 : next == Binding.PRESSED ? 1 : 0;
        if (step == 0) return current;
        if (previous == Binding.UNBOUND || next == Binding.UNBOUND) return Math.floorMod(current + step, count);
        return Math.max(0, Math.min(count - 1, current + step));
    }

    @Nullable
    private static Component label(@Nullable KeyMapping mapping) {
        return mapping == null || mapping.isUnbound() ? null : UiShortcutKeycaps.binding(mapping);
    }

    private static Binding binding(@Nullable KeyMapping mapping, InputConstants.Key key) {
        if (mapping == null || mapping.isUnbound()) return Binding.UNBOUND;
        boolean matches = mapping.getKeyModifier() == KeyModifier.NONE
                ? mapping.getKey().equals(key) && mapping.getKeyConflictContext().isActive()
                : mapping.isActiveAndMatches(key);
        return matches ? Binding.PRESSED : Binding.IDLE;
    }
}
