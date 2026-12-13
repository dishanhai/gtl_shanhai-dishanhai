package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.function.BooleanSupplier;

/** One workbench session per live machine menu, independent of the displayed size. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StarLifterTerminalDisplay {
    private static Session active;
    private static StarLifterTerminal.Frame clientFrame;
    private static boolean openingRecipe;
    private static boolean recipeOverlay;

    private StarLifterTerminalDisplay() {}

    private record Session(ModularUIGuiContainer screen, StarLifterTerminal.Frame frame, StellarWorkbench workbench) {}

    static StellarWorkbench open(ModularUIGuiContainer screen, StarLifterTerminal.Frame frame) {
        if (active != null && active.frame == frame && active.screen == screen) return active.workbench;
        if (active != null) closeFor(active.screen);
        screen.setHoveredSlot(null);
        var view = frame.workbenchView();
        active = new Session(screen, frame, new StellarWorkbench(screen, frame, view));
        view.refreshEvolutionSubscription();
        return active.workbench;
    }

    static void closeFor(Screen screen) {
        if (isActive(screen)) {
            var session = active;
            active = null;
            recipeOverlay = false;
            session.workbench.close();
            session.screen.setFocused(null);
        }
    }

    static boolean openRecipeOverlay(ModularUIGuiContainer owner, BooleanSupplier lookup) {
        if (!isActive(owner) || Minecraft.getInstance().screen != owner) return false;
        var client = Minecraft.getInstance();
        openingRecipe = true;
        try {
            boolean opened = lookup.getAsBoolean();
            recipeOverlay = opened && client.screen != owner;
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
        if (event.phase != TickEvent.Phase.END || session == null || !recipeOverlay) return;
        var client = Minecraft.getInstance();
        boolean sameMenu = client.player != null && client.player.containerMenu == session.screen.getMenu();
        // JEI can open a recipe preview of its own. Its children still belong to the same menu.
        if (sameMenu && client.screen == session.screen) recipeOverlay = false;
        else if (!sameMenu || client.screen == null) {
            recipeOverlay = false;
            if (client.player != null) session.screen.removed();
            else closeFor(session.screen);
        }
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (recipeOverlay && active != null) active.screen.removed();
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
        if (bootLocked(screen)) {
            if (button == 0 && clientFrame.allowsBootPointer(x, y)) clientFrame.skipEntrance();
            return true;
        }
        return isActive(screen) && active.workbench.press(x, y, button);
    }

    public static boolean release(Screen screen, double x, double y, int button) {
        return bootLocked(screen) || isActive(screen) && active.workbench.release(x, y, button);
    }

    public static boolean drag(Screen screen, double x, double y, int button, double dx, double dy) {
        return bootLocked(screen) || isActive(screen) && active.workbench.drag(x, y, button, dx, dy);
    }

    public static boolean scroll(Screen screen, double x, double y, double delta) {
        if (bootLocked(screen)) {
            clientFrame.scrollBoot(x, y, delta);
            return true;
        }
        return isActive(screen) && active.workbench.scroll(x, y, delta);
    }

    public static boolean key(Screen screen, int key, int scan, int modifiers) {
        if (bootLocked(screen)) {
            if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) clientFrame.skipEntrance();
            return true;
        }
        return isActive(screen) && active.workbench.key(key, scan, modifiers);
    }

    public static boolean typed(Screen screen, char character, int modifiers) {
        return bootLocked(screen) || isActive(screen) && active.workbench.typed(character, modifiers);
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

    public static boolean coversScreen(Screen screen) {
        return isActive(screen) && active.frame.expanded;
    }

    /** Optional SHDT capture label from the native active workbench; no sampled tabs are inferred. */
    public static String measuredScene(Screen screen) {
        return isActive(screen) ? active.workbench.profileScene() : "";
    }

    public static boolean isActive(Screen screen) {
        return active != null && active.screen == screen;
    }

}
