package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.util.LinkedHashMap;
import java.util.Map;

/** Keeps the live GT menu as the owner of research synchronization. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StellarResearchOverlay {
    record Controller(ResourceKey<Level> dimension, BlockPos position) {}
    private record Session(Screen owner, StarLifterTerminalView terminal, StellarResearchWorkspace workspace,
                           Controller controller, boolean firstVisit) {}
    private static Session active;
    private static ClientPacketListener connection;
    private static boolean playedProtocol;
    private static boolean reopenPressed;
    private static final Map<Controller, StellarResearchCanvas.SavedView> VIEWS = new LinkedHashMap<>(16, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Controller, StellarResearchCanvas.SavedView> entry) {
            return size() > 32;
        }
    };

    private StellarResearchOverlay() {}

    static boolean open(Screen owner, StarLifterTerminalView terminal, StellarResearchWorkspace workspace,
                        Controller controller, boolean replay) {
        var client = Minecraft.getInstance();
        if (owner == null || client.screen != owner || StarLifterFullscreen.isActive(owner)) return false;
        if (active != null) {
            if (active.owner != owner || active.workspace != workspace || !workspace.getClosing()) return false;
            if (active.firstVisit && workspace.startupCompleted()) playedProtocol = true;
            workspace.begin(terminal.researchDock(), replay, active.firstVisit && !playedProtocol);
            return true;
        }
        if (connection != client.getConnection()) {
            VIEWS.clear();
            playedProtocol = false;
            connection = client.getConnection();
        }
        var view = VIEWS.get(controller);
        if (view != null) workspace.restoreView(view);
        boolean firstVisit = !replay && !playedProtocol;
        workspace.begin(terminal.researchDock(), replay, firstVisit);
        active = new Session(owner, terminal, workspace, controller, firstVisit);
        terminal.refreshEvolutionSubscription();
        return true;
    }

    static void closeFor(Screen screen) {
        var session = forScreen(screen);
        if (session == null) return;
        active = null;
        reopenPressed = false;
        if (session.firstVisit && session.workspace.startupCompleted()) playedProtocol = true;
        var view = session.workspace.savedView();
        if (view != null) VIEWS.put(session.controller, view);
        session.workspace.returned();
        session.terminal.refreshEvolutionSubscription();
    }

    public static boolean isActive(Screen screen) { return forScreen(screen) != null; }

    public static StellarResearchWorkspace audioWorkspace(Screen screen) {
        var session = forScreen(screen);
        return session == null ? null : session.workspace;
    }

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

    @SubscribeEvent
    public static void finishHiddenClose(TickEvent.ClientTickEvent event) {
        var session = active;
        if (event.phase != TickEvent.Phase.END || session == null) return;
        session.workspace.trainingTick();
        if (!session.workspace.getClosing()) return;
        session.workspace.frame(session.terminal.researchDock());
        if (session.workspace.finished()) closeFor(session.owner);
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

    @SubscribeEvent
    public static void disconnected(ClientPlayerNetworkEvent.LoggingOut event) {
        if (active != null) closeFor(active.owner);
        VIEWS.clear();
        playedProtocol = false;
        connection = null;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void press(ScreenEvent.MouseButtonPressed.Pre event) {
        var session = forScreen(event.getScreen());
        if (session == null) return;
        event.setCanceled(true);
        if (session.workspace.getClosing()) {
            reopenPressed = event.getButton() == 0 && session.terminal.researchDock()
                    .contains(event.getMouseX(), event.getMouseY());
            return;
        }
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
        if (reopenPressed && event.getButton() == 0) {
            reopenPressed = false;
            if (session.terminal.researchDock().contains(event.getMouseX(), event.getMouseY())) {
                open(session.owner, session.terminal, session.workspace, session.controller, false);
            }
            return;
        }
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
