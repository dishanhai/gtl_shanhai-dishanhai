package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Lifecycle of the fullscreen client workbench on the live machine menu. */
public final class StarLifterTerminalDisplay {
    private static Session active;
    private static StarLifterTerminal.Frame clientFrame;

    private StarLifterTerminalDisplay() {}

    private record Session(ModularUIGuiContainer screen, StarLifterTerminal.Frame frame, StellarWorkbench workbench) {}

    static void toggle(ModularUIGuiContainer screen, StarLifterTerminal.Frame frame) {
        if (Minecraft.getInstance().screen != screen || !frame.checkInventoryIdle()) return;
        screen.setHoveredSlot(null);
        if (isActive(screen)) closeFor(screen);
        else {
            var view = frame.workbenchView();
            if (view == null) return;
            frame.cancelEntrance();
            active = new Session(screen, frame, new StellarWorkbench(screen, frame, view));
            view.refreshEvolutionSubscription();
        }
    }

    static void closeFor(Screen screen) {
        if (isActive(screen)) {
            var session = active;
            active = null;
            session.workbench.close();
            session.frame.restoreWorkbenchInventory();
            session.screen.setFocused(null);
            session.frame.workbenchView().refreshEvolutionSubscription();
        }
    }

    static StellarWorkbench workbench(StarLifterTerminal.Frame frame) {
        return active != null && active.frame == frame ? active.workbench : null;
    }

    public static StellarWorkbench workbench(Screen screen) {
        return isActive(screen) ? active.workbench : null;
    }

    static ResearchArea researchDock(Screen screen) {
        return isActive(screen) ? active.workbench.researchDock() : null;
    }

    public static boolean press(Screen screen, double x, double y, int button) {
        return isActive(screen) && active.workbench.press(x, y, button);
    }

    public static boolean release(Screen screen, double x, double y, int button) {
        return isActive(screen) && active.workbench.release(x, y, button);
    }

    public static boolean drag(Screen screen, double x, double y, int button, double dx, double dy) {
        return isActive(screen) && active.workbench.drag(x, y, button, dx, dy);
    }

    public static boolean scroll(Screen screen, double x, double y, double delta) {
        return isActive(screen) && active.workbench.scroll(x, y, delta);
    }

    public static boolean key(Screen screen, int key, int scan, int modifiers) {
        return isActive(screen) && active.workbench.key(key, scan, modifiers);
    }

    public static boolean typed(Screen screen, char character, int modifiers) {
        return isActive(screen) && active.workbench.typed(character, modifiers);
    }

    static void opened(StarLifterTerminal.Frame frame) { clientFrame = frame; }

    static void closed(StarLifterTerminal.Frame frame) {
        if (clientFrame == frame) clientFrame = null;
    }

    public static boolean bootLocked(Screen screen) {
        return clientFrame != null && clientFrame.getGui().getModularUIGui() == screen && clientFrame.locksEntrance();
    }

    public static boolean hidesRecipeOverlays(Screen screen) {
        return isActive(screen) || bootLocked(screen);
    }

    public static boolean bootKey(Screen screen, int key) {
        if (!bootLocked(screen)) return false;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) clientFrame.skipEntrance();
        return true;
    }

    public static boolean blocksBootPointer(Screen screen, double x, double y, int button) {
        return bootLocked(screen) && (button != 0 || !clientFrame.allowsBootPointer(x, y));
    }

    public static boolean bootScroll(Screen screen, double x, double y, double delta) {
        if (!bootLocked(screen)) return false;
        clientFrame.scrollBoot(x, y, delta);
        return true;
    }

    public static boolean isActive(Screen screen) {
        return active != null && active.screen == screen;
    }

}
