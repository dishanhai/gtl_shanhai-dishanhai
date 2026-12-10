package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.BooleanSupplier;

/** Lifecycle of the fullscreen client workbench on the live machine menu. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StarLifterTerminalDisplay {
    private static Session active;
    private static StarLifterTerminal.Frame clientFrame;
    private static boolean openingRecipe;
    private static Screen recipeOverlay;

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
            recipeOverlay = null;
            session.workbench.close();
            session.frame.restoreWorkbenchInventory();
            session.screen.setFocused(null);
            var player = Minecraft.getInstance().player;
            if (player != null && player.containerMenu == session.screen.getMenu()) {
                session.frame.workbenchView().refreshEvolutionSubscription();
            }
        }
    }

    static boolean openRecipeOverlay(ModularUIGuiContainer owner, BooleanSupplier lookup) {
        if (!isActive(owner) || Minecraft.getInstance().screen != owner) return false;
        var client = Minecraft.getInstance();
        openingRecipe = true;
        try {
            boolean opened = lookup.getAsBoolean();
            if (opened && client.screen != owner) recipeOverlay = client.screen;
            return opened;
        } finally {
            openingRecipe = false;
        }
    }

    // JEI switches screens synchronously. Preserve LDLib's menu and its close listeners for that transition.
    public static boolean suspendsRemoval(Screen screen) {
        return openingRecipe && isActive(screen);
    }

    @SubscribeEvent
    public static void finishRecipeOverlay(TickEvent.ClientTickEvent event) {
        var session = active;
        if (event.phase != TickEvent.Phase.END || session == null || recipeOverlay == null) return;
        var client = Minecraft.getInstance();
        boolean sameMenu = client.player != null && client.player.containerMenu == session.screen.getMenu();
        if (sameMenu && client.screen == session.screen) recipeOverlay = null;
        else if (!sameMenu || client.screen != recipeOverlay) {
            recipeOverlay = null;
            if (client.player != null) session.screen.removed();
            else closeFor(session.screen);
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

    /** Optional SHDT capture label from the native active workbench; no sampled tabs are inferred. */
    public static String measuredScene(Screen screen) {
        return isActive(screen) ? active.workbench.profileScene() : "";
    }

    public static boolean isActive(Screen screen) {
        return active != null && active.screen == screen;
    }

}
