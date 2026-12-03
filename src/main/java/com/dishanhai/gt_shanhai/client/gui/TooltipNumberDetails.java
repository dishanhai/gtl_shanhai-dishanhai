// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.sh_better_ui.client.gui.tooltip.NumericValue;
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.ArrayList;

/** Explicit details on the existing screen, so the container and its synchronization stay active. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class TooltipNumberDetails {
    private static TooltipNumberDetails active;

    private final Screen owner;
    private final List<NumericValue> values;
    private int selected, scroll, width, height, focus;
    private Rect bounds = new Rect(0, 0, 0, 0);
    private List<FormattedCharSequence> lines = List.of();
    private List<Button> buttons = List.of();

    private TooltipNumberDetails(Screen owner, List<NumericValue> values) {
        this.owner = owner;
        this.values = values;
    }

    public static void open(Screen owner, List<NumericValue> values) {
        active = new TooltipNumberDetails(owner, List.copyOf(values));
    }

    public static boolean isActive(Screen owner) {
        return forScreen(owner) != null;
    }

    private static TooltipNumberDetails forScreen(Screen screen) {
        return active != null && active.owner == screen ? active : null;
    }

    @SubscribeEvent
    public static void closing(ScreenEvent.Closing event) {
        if (forScreen(event.getScreen()) != null) active = null;
    }

    @SubscribeEvent
    public static void opening(ScreenEvent.Opening event) {
        if (active != null && event.getNewScreen() != active.owner) active = null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void draw(ScreenEvent.Render.Post event) {
        var details = forScreen(event.getScreen());
        if (details == null) return;
        var client = Minecraft.getInstance();
        if (!client.isWindowActive()) {
            active = null;
            return;
        }
        var graphics = event.getGuiGraphics();
        var font = client.font;
        if (details.width != graphics.guiWidth() || details.height != graphics.guiHeight()) {
            details.resize(graphics.guiWidth(), graphics.guiHeight());
        }
        var value = details.values.get(details.selected);
        var theme = ShanhaiTooltips.material(TooltipTypes.VALUE, TooltipSurface.NEUTRAL_ACCENT, details.width, details.height);
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(0, 0, 800);
            graphics.fill(0, 0, details.width, details.height, 0x8a09111c);
            Rect bounds = details.bounds;
            if (bounds.width() > 28 && bounds.height() > 38) {
                TooltipSurface.panel(graphics, bounds, theme, 1);
                int x = bounds.x() + 10, y = bounds.y();
                graphics.enableScissor(x, y + 5, bounds.right() - 10, bounds.bottom());
                try {
                    var title = details.values.size() == 1 ? value.label() : Component.translatable(
                            "gt_shanhai.tooltip.value_page", value.label(), details.selected + 1, details.values.size());
                    graphics.drawString(font, title, x, y + 10, theme.title(), false);
                    graphics.drawString(font, value.unit(), x, y + 22, theme.secondary(), false);
                    int top = y + (value.unit().getString().isEmpty() ? 27 : 35);
                    for (int i = 0; i < details.visibleRows() && i + details.scroll < details.lines.size(); i++) {
                        graphics.drawString(font, details.lines.get(details.scroll + i), x, top + i * font.lineHeight,
                                theme.body(), false);
                    }
                } finally {
                    graphics.disableScissor();
                }
            }
            for (Button button : details.buttons) {
                button.render(graphics, event.getMouseX(), event.getMouseY(), event.getPartialTick());
            }
        } finally {
            graphics.pose().popPose();
        }
    }

    private void resize(int newWidth, int newHeight) {
        width = newWidth;
        height = newHeight;
        int panelWidth = Math.max(1, Math.min(360, width - 16));
        int textWidth = Math.max(1, panelWidth - 20);
        var font = Minecraft.getInstance().font;
        int rows = values.stream().mapToInt(value -> font.split(Component.literal(value.exact()), textWidth).size()).max().orElse(1);
        int footer = values.size() > 1 ? 83 : 60;
        int panelHeight = Math.max(1, Math.min(height - 16, Math.min(224, footer + rows * font.lineHeight)));
        bounds = new Rect((width - panelWidth) / 2, (height - panelHeight) / 2, panelWidth, panelHeight);
        refreshValue();
        int buttonWidth = Math.max(1, Math.min(138, (panelWidth - 26) / 2));
        int bottom = bounds.bottom();
        var controls = new ArrayList<Button>();
        controls.add(Button.builder(Component.translatable("gt_shanhai.tooltip.copy_value"), button ->
                        Minecraft.getInstance().keyboardHandler.setClipboard(values.get(selected).exact()))
                .bounds(width / 2 - buttonWidth - 3, bottom - 25, buttonWidth, 20).build());
        controls.add(Button.builder(CommonComponents.GUI_DONE, button -> active = null)
                .bounds(width / 2 + 3, bottom - 25, buttonWidth, 20).build());
        if (values.size() > 1) {
            controls.add(Button.builder(Component.translatable("gt_shanhai.tooltip.previous_value"), button -> turn(-1))
                    .bounds(width / 2 - buttonWidth - 3, bottom - 48, buttonWidth, 20).build());
            controls.add(Button.builder(Component.translatable("gt_shanhai.tooltip.next_value"), button -> turn(1))
                    .bounds(width / 2 + 3, bottom - 48, buttonWidth, 20).build());
        }
        buttons = List.copyOf(controls);
        focus = Math.min(focus, buttons.size() - 1);
        buttons.get(focus).setFocused(true);
    }

    private void refreshValue() {
        lines = Minecraft.getInstance().font.split(Component.literal(values.get(selected).exact()), Math.max(1, bounds.width() - 20));
        scroll = Math.max(0, Math.min(scroll, lines.size() - visibleRows()));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void press(ScreenEvent.MouseButtonPressed.Pre event) {
        var details = forScreen(event.getScreen());
        if (details == null) return;
        event.setCanceled(true);
        for (Button button : details.buttons) {
            if (button.mouseClicked(event.getMouseX(), event.getMouseY(), event.getButton())) break;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void wheel(ScreenEvent.MouseScrolled.Pre event) {
        var details = forScreen(event.getScreen());
        if (details == null) return;
        event.setCanceled(true);
        if (event.getScrollDelta() != 0) details.scroll(event.getScrollDelta() > 0 ? -3 : 3);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void release(ScreenEvent.MouseButtonReleased.Pre event) {
        if (forScreen(event.getScreen()) != null) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void drag(ScreenEvent.MouseDragged.Pre event) {
        if (forScreen(event.getScreen()) != null) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void key(ScreenEvent.KeyPressed.Pre event) {
        var details = forScreen(event.getScreen());
        if (details == null) return;
        event.setCanceled(true);
        int key = event.getKeyCode();
        switch (key) {
            case GLFW.GLFW_KEY_ESCAPE -> active = null;
            case GLFW.GLFW_KEY_UP -> details.scroll(-1);
            case GLFW.GLFW_KEY_DOWN -> details.scroll(1);
            case GLFW.GLFW_KEY_PAGE_UP -> details.scroll(-details.visibleRows());
            case GLFW.GLFW_KEY_PAGE_DOWN -> details.scroll(details.visibleRows());
            case GLFW.GLFW_KEY_LEFT -> details.turn(-1);
            case GLFW.GLFW_KEY_RIGHT -> details.turn(1);
            case GLFW.GLFW_KEY_TAB -> {
                if (details.buttons.isEmpty()) return;
                details.buttons.get(details.focus).setFocused(false);
                int step = (event.getModifiers() & GLFW.GLFW_MOD_SHIFT) == 0 ? 1 : -1;
                details.focus = Math.floorMod(details.focus + step, details.buttons.size());
                details.buttons.get(details.focus).setFocused(true);
            }
            default -> {
                if (!details.buttons.isEmpty()) {
                    details.buttons.get(details.focus).keyPressed(key, event.getScanCode(), event.getModifiers());
                }
            }
        }
    }

    private int visibleRows() {
        int footer = values.size() > 1 ? 83 : 60;
        return Math.max(0, (bounds.height() - footer) / Minecraft.getInstance().font.lineHeight);
    }

    private void scroll(int amount) {
        scroll = Math.max(0, Math.min(scroll + amount, lines.size() - visibleRows()));
    }

    private void turn(int direction) {
        int next = Math.max(0, Math.min(values.size() - 1, selected + direction));
        if (next == selected) return;
        selected = next;
        scroll = 0;
        refreshValue();
    }
}
