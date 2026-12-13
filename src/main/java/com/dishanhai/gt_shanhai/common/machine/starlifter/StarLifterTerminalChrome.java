package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyConfigurator;
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider;
import com.gregtechceu.gtceu.api.gui.fancy.VerticalTabsWidget;
import com.gregtechceu.gtceu.api.machine.fancyconfigurator.CombinedDirectionalFancyConfigurator;
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import org.gtlcore.gtlcore.api.machine.trait.ICheckPatternMachine;

import static org.gtlcore.gtlcore.api.gui.GuiTextures.BATCH_PROCESSING_DISABLED;
import static org.gtlcore.gtlcore.api.gui.GuiTextures.BATCH_PROCESSING_ENABLED;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTerminalPresentation.*;

/** 摘星控制终端左栏的底板与图标。 */
public final class StarLifterTerminalChrome {
    private static final IGuiTexture TAB = plate(SURFACE, RULE, false);
    private static final IGuiTexture TAB_HOVER = plate(HOVER, MUTED, false);
    private static final IGuiTexture SELECTED = plate(CHROME, GOLD, true);
    private static final IGuiTexture CONFIGURATOR = (graphics, mx, my, x, y, width, height) -> {
        if (Widget.isMouseOver(Math.round(x) + width - 24, Math.round(y), 24, 24, mx, my)) {
            TAB_HOVER.draw(graphics, mx, my, x, y, width, height);
        } else {
            TAB.draw(graphics, mx, my, x, y, width, height);
        }
    };
    private static final IGuiTexture HOME = glyph("overview", MUTED), HOME_SELECTED = glyph("overview", GOLD);
    private static final IGuiTexture PORTS = glyph("render", MUTED), PORTS_SELECTED = glyph("render", GOLD);
    private static final IGuiTexture POWER = glyph("power", MUTED), POWER_ON = glyph("power", CYAN);
    private static final IGuiTexture SHARED = glyph("shared_io", MUTED), DISTINCT = glyph("distinct_io", CYAN);
    private static final IGuiTexture UNLOCKED = glyph("unlocked", MUTED), LOCKED = glyph("locked", GOLD);
    private static final IGuiTexture BATCH = glyph("batch", MUTED), BATCH_ON = glyph("batch", VIOLET);
    private static final IGuiTexture CHECK = glyph("diagnostic", CYAN), CHECK_PENDING = glyph("diagnostic", GOLD);
    private static final int OMEGA_GOLD = 0xffe2c58b, OMEGA_BLUE = 0xff8bd7ff, OMEGA_MUTED = 0xff9e7d57;
    private static final IGuiTexture OMEGA_POWER = glyph("power", OMEGA_MUTED), OMEGA_POWER_ON = glyph("power", OMEGA_BLUE);
    private static final IGuiTexture OMEGA_SHARED = glyph("shared_io", OMEGA_GOLD), OMEGA_DISTINCT = glyph("distinct_io", OMEGA_BLUE);
    private static final IGuiTexture OMEGA_UNLOCKED = glyph("unlocked", OMEGA_GOLD), OMEGA_LOCKED = glyph("locked", OMEGA_BLUE);
    private static final IGuiTexture OMEGA_CHECK = glyph("diagnostic", OMEGA_BLUE), OMEGA_CHECK_PENDING = glyph("diagnostic", OMEGA_GOLD);
    private static final IGuiTexture OMEGA_STAR = glyph("star", OMEGA_GOLD), OMEGA_RING = glyph("ring", OMEGA_BLUE);
    private static final IGuiTexture OMEGA_VIEW = glyph("render", OMEGA_GOLD), OMEGA_RUN = glyph("play", OMEGA_BLUE);

    private StarLifterTerminalChrome() {}

    /** The native tab retains its LDLib widget id and handles its own client action. */
    public interface ConfiguratorAccess {
        IFancyConfigurator shanhai$terminalConfigurator();
    }

    static boolean workSwitch(IGuiTexture icon) {
        return icon instanceof ResourceTexture texture && texture.imageLocation.equals(GuiTextures.BUTTON_POWER.imageLocation);
    }

    static void apply(VerticalTabsWidget tabs, ConfiguratorPanel configurators) {
        tabs.setTabTexture(TAB);
        tabs.setTabHoverTexture(TAB_HOVER);
        tabs.setTabPressedTexture(SELECTED);
        configurators.setTexture(CONFIGURATOR);
        for (var tab : configurators.getTabs()) tab.setBackground(CONFIGURATOR);
    }

    public static boolean isTerminal(Widget widget) {
        return widget.getGui() != null && widget.getGui().holder instanceof StarLifterControllerMachine;
    }

    public static IGuiTexture pageIcon(IFancyUIProvider page, boolean selected, IGuiTexture original) {
        if (page instanceof StarLifterControllerMachine) return selected ? HOME_SELECTED : HOME;
        if (page instanceof CombinedDirectionalFancyConfigurator) return selected ? PORTS_SELECTED : PORTS;
        return original;
    }

    public static IGuiTexture configuratorIcon(IGuiTexture original) {
        if (original == BATCH_PROCESSING_ENABLED) return BATCH_ON;
        if (original == BATCH_PROCESSING_DISABLED) return BATCH;
        if (original instanceof ResourceTexture texture) {
            // GT and GTLCore send toggle state through the original sprite frame.
            var id = texture.imageLocation;
            boolean lowerFrame = texture.offsetY > 0;
            if (id.equals(GuiTextures.BUTTON_POWER.imageLocation)) return lowerFrame ? POWER_ON : POWER;
            if (id.equals(GuiTextures.BUTTON_DISTINCT_BUSES.imageLocation)) return lowerFrame ? SHARED : DISTINCT;
            if (id.equals(GuiTextures.BUTTON_PUBLIC_PRIVATE.imageLocation)) return lowerFrame ? LOCKED : UNLOCKED;
            if (id.equals(ICheckPatternMachine.STRUCTURE_CHECK.imageLocation)) return lowerFrame ? CHECK : CHECK_PENDING;
        }
        return original;
    }

    public static IGuiTexture omegaConfiguratorIcon(IGuiTexture original) {
        if (!(original instanceof ResourceTexture texture)) return original;
        var id = texture.imageLocation;
        boolean lowerFrame = texture.offsetY > 0;
        if (id.equals(GuiTextures.BUTTON_POWER.imageLocation)) return lowerFrame ? OMEGA_POWER_ON : OMEGA_POWER;
        if (id.equals(GuiTextures.BUTTON_DISTINCT_BUSES.imageLocation)) return lowerFrame ? OMEGA_SHARED : OMEGA_DISTINCT;
        if (id.equals(GuiTextures.BUTTON_PUBLIC_PRIVATE.imageLocation)) return lowerFrame ? OMEGA_LOCKED : OMEGA_UNLOCKED;
        if (id.equals(ICheckPatternMachine.STRUCTURE_CHECK.imageLocation)) return lowerFrame ? OMEGA_CHECK : OMEGA_CHECK_PENDING;
        if (id.equals(GuiTextures.BUTTON_SWITCH_VIEW.imageLocation)) return lowerFrame ? OMEGA_STAR : OMEGA_RING;
        if (id.equals(GuiTextures.BUTTON_WORKING_ENABLE.imageLocation)) return OMEGA_RUN;
        if (id.getNamespace().equals("gt_shanhai") && id.getPath().equals("textures/gui/neutron_render_button.png")) return OMEGA_VIEW;
        return original;
    }

    private static IGuiTexture plate(int fill, int border, boolean selected) {
        return (graphics, mx, my, x, y, width, height) -> {
            int left = Math.round(x) + 1, top = Math.round(y) + 1;
            int right = left + width - 2, bottom = top + height - 2;
            graphics.fill(left, top, right, bottom, fill);
            graphics.renderOutline(left, top, right - left, bottom - top, border);
            if (selected) graphics.fill(left, top + 3, left + 2, bottom - 3, border);
        };
    }

    private static IGuiTexture glyph(String name, int color) {
        return (graphics, mx, my, x, y, width, height) -> {
            int side = Math.min(width, height) - 2;
            StarLifterTerminalGlyphs.draw(graphics, name, Math.round(x) + (width - side) / 2,
                    Math.round(y) + (height - side) / 2, side, color);
        };
    }
}
