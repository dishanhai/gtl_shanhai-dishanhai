package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** Keeps the live GT menu as the owner of research synchronization. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StellarResearchOverlay {
    private record Session(Screen owner, StarLifterTerminalView terminal, StellarResearchWorkspace workspace) {}
    private static Session active;

    private StellarResearchOverlay() {}

    static boolean open(Screen owner, StarLifterTerminalView terminal, StellarResearchWorkspace workspace, boolean replay) {
        if (active != null || owner == null || Minecraft.getInstance().screen != owner || StarLifterFullscreen.isActive(owner)) return false;
        workspace.begin(terminal.researchDock(), replay);
        active = new Session(owner, terminal, workspace);
        return true;
    }

    static void closeFor(Screen screen) {
        var session = forScreen(screen);
        if (session == null) return;
        active = null;
        session.workspace.returned();
    }

    public static boolean isActive(Screen screen) { return forScreen(screen) != null; }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void hideHud(RenderGuiEvent.Pre event) {
        if (isActive(Minecraft.getInstance().screen)) event.setCanceled(true);
    }

    private static Session forScreen(Screen screen) {
        return active != null && active.owner == screen ? active : null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void prepare(ScreenEvent.Render.Pre event) {
        var session = forScreen(event.getScreen());
        if (session == null) return;
        float blend = session.workspace.frame(session.terminal.researchDock());
        if (session.workspace.finished()) closeFor(session.owner);
        else if (blend >= 1) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void render(ScreenEvent.Render.Post event) {
        var session = forScreen(event.getScreen());
        if (session == null) return;
        session.workspace.pointer(event.getMouseX(), event.getMouseY());
        session.workspace.draw(event.getGuiGraphics(), session.owner.width, session.owner.height, event.getMouseX(), event.getMouseY());
        if (session.workspace.hasObservedLegacy()) session.terminal.researchObservedLegacy();
    }

    @SubscribeEvent
    public static void closing(ScreenEvent.Closing event) {
        closeFor(event.getScreen());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void press(ScreenEvent.MouseButtonPressed.Pre event) {
        var session = forScreen(event.getScreen());
        if (session == null) return;
        event.setCanceled(true);
        session.workspace.press(event.getMouseX(), event.getMouseY(), event.getButton());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void drag(ScreenEvent.MouseDragged.Pre event) {
        var session = forScreen(event.getScreen());
        if (session == null) return;
        event.setCanceled(true);
        session.workspace.drag(event.getMouseX(), event.getMouseY(), event.getMouseButton(), event.getDragX(), event.getDragY());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void release(ScreenEvent.MouseButtonReleased.Pre event) {
        var session = forScreen(event.getScreen());
        if (session == null) return;
        event.setCanceled(true);
        session.workspace.release(event.getMouseX(), event.getMouseY(), event.getButton());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void scroll(ScreenEvent.MouseScrolled.Pre event) {
        var session = forScreen(event.getScreen());
        if (session == null) return;
        event.setCanceled(true);
        session.workspace.scroll(event.getMouseX(), event.getMouseY(), event.getScrollDelta());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void key(ScreenEvent.KeyPressed.Pre event) {
        var session = forScreen(event.getScreen());
        if (session == null || event.getKeyCode() == GLFW.GLFW_KEY_F11) return;
        event.setCanceled(true);
        session.workspace.key(event.getKeyCode(), event.getScanCode(), event.getModifiers());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keyReleased(ScreenEvent.KeyReleased.Pre event) {
        if (forScreen(event.getScreen()) != null && event.getKeyCode() != GLFW.GLFW_KEY_F11) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void typed(ScreenEvent.CharacterTyped.Pre event) {
        var session = forScreen(event.getScreen());
        if (session == null) return;
        event.setCanceled(true);
        session.workspace.typed(event.getCodePoint(), event.getModifiers());
    }
}
