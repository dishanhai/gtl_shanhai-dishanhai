// Author: dishanhai
package com.dishanhai.gt_shanhai.client.gui;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.branding.BrandOpeningScreen;
import com.dishanhai.gt_shanhai.client.loading.LoadingSurfaceTransition;
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences;
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingText;
import com.dishanhai.gt_shanhai.client.loading.StarHarvesterBackdrop;
import com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths;
import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_better_ui.client.gui.scaled.PageTransition;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiButton;
import com.dishanhai.sh_common_lib.api.client.announcement.FullscreenAnnouncements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * 主菜单初始化完成后显示当前最高版本的更新公告。
 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class ChangelogClientEvents {

    private static boolean shownThisLaunch;
    private static final Set<Screen> broadcast = Collections.newSetFromMap(new WeakHashMap<>());
    private static Surface surface;
    private static UiScreen backdropOwner;

    private ChangelogClientEvents() {
    }

    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof UiScreen ui && broadcast.contains(ui) && surface != null && surface.screen == ui) {
            ui.onCloseRequest(surface::requestClose);
        }
        if (!(event.getScreen() instanceof TitleScreen titleScreen)) return;
        var client = Minecraft.getInstance();
        event.addListener(Button.builder(Component.translatable("gui.gt_shanhai.announcement.open"), button -> {
            titleScreen.setFocused(button);
            if (new FullscreenAnnouncements(ShanhaiConfigPaths.changelog()).openLatest(titleScreen)) broadcast.add(client.screen);
        }).bounds(titleScreen.width - 100, 29, 94, 20).build());
        event.addListener(Button.builder(Component.translatable("gt_shanhai.brand.opening.standard"), button -> {
            titleScreen.setFocused(button);
            if (new FullscreenAnnouncements(ShanhaiConfigPaths.changelog()).openLatest(titleScreen)) {
                broadcast.add(client.screen);
                BrandOpeningScreen.openStandard();
            }
        }).bounds(titleScreen.width - 124, 51, 118, 20).build());
        if (shownThisLaunch) return;
        client.tell(() -> {
            if (shownThisLaunch || client.screen != titleScreen) return;
            shownThisLaunch = true;
            if (new FullscreenAnnouncements(ShanhaiConfigPaths.changelog()).openUnread(titleScreen)) {
                broadcast.add(client.screen);
            }
        });
    }

    /** Called immediately before the shared announcement panel is drawn. */
    public static void renderBackground(UiScreen screen, UiFrame frame) {
        var client = Minecraft.getInstance();
        if (!broadcast.contains(screen) || client.screen != screen || client.getOverlay() != null) return;
        if (surface == null || surface.screen != screen) {
            surface = new Surface(screen, frame);
            screen.onCloseRequest(surface::requestClose);
        }
        float visible = surface.motion.value(frame.nowMs());
        surface.visible = visible;
        frame.graphics().flush();
        StarHarvesterBackdrop.drawAnnouncement(screen, surface.reduced, visible);
        backdropOwner = screen;
        int alpha = Math.round(visible * 94);
        frame.graphics().fill(0, 0, screen.width, screen.height, alpha << 24 | 0x0b111b);
        if (visible > .8f && screen.height >= 180) {
            var note = client.font.plainSubstrByWidth(ShanhaiLoadingText.culture("update"), screen.width - 24);
            frame.graphics().drawCenteredString(client.font, note, screen.width / 2, screen.height - 12, 0xff92a8bd);
        }
        if (surface.closing && visible == 0 && !surface.committed) {
            var exit = surface;
            exit.committed = true;
            client.tell(() -> { if (client.screen == exit.screen) exit.screen.onClose(); });
        }
    }

    /** Only the glass moves. The readable content and its hit areas stay at the final coordinates. */
    public static Bounds panelBounds(Bounds bounds) {
        if (surface == null) return bounds;
        surface.panel = bounds;
        if (surface.reduced || surface.visible >= 1) return bounds;
        int inset = Math.round((1 - surface.visible) * Math.min(12, bounds.width() * .035f));
        return new Bounds(bounds.x() + inset, bounds.y(), bounds.width() - 2 * inset, bounds.height());
    }

    public static void renderPrint(UiScreen screen, UiFrame frame) {
        if (surface == null || surface.screen != screen || surface.panel == null || surface.titleWidth == 0
                || Minecraft.getInstance().getOverlay() != null) return;
        surface.checkWrappedButtons();
        if (surface.visible >= 1) AnnouncementPrint.draw(frame, surface.panel, surface.titleWidth, surface.reduced);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOpening(ScreenEvent.Opening event) {
        if (event.isCanceled()) return;
        var previous = event.getCurrentScreen();
        var next = event.getNewScreen();
        if (previous == next) return;
        if (broadcast.contains(previous) && next instanceof UiScreen) broadcast.add(next);
        if (surface != null && surface.screen == previous) {
            surface.motion.close();
            surface = null;
        }
        if (broadcast.contains(previous) && !broadcast.contains(next) && backdropOwner != null) {
            StarHarvesterBackdrop.release(backdropOwner);
            backdropOwner = null;
        }
        if (next instanceof TitleScreen) broadcast.clear();
    }

    private static final class Surface {
        private final UiScreen screen;
        private final boolean reduced;
        private final LoadingSurfaceTransition motion;
        private final int titleWidth;
        private Bounds panel;
        private GuiEventListener lastWidget;
        private float visible;
        private boolean closing, committed;

        private Surface(UiScreen screen, UiFrame frame) {
            this.screen = screen;
            var title = screen.getTitle().getString();
            var font = Minecraft.getInstance().font;
            titleWidth = title.startsWith("gt_shanhai 5.0 ") || title.startsWith("gt_shanhai 4.9.5 ")
                    ? Math.max(font.width(title), font.width("gt_shanhai 4.9.5 Release Notes")) : 0;
            reduced = frame.preferences().reducedMotion() || ShanhaiLoadingPreferences.reduceMotion()
                    || !ShanhaiLoadingPreferences.announcementAnimation();
            motion = new LoadingSurfaceTransition(reduced ? 1 : 0);
            motion.target(frame.nowMs(), 1, reduced ? 0 : 230);
        }

        // SHCLIB 0.4.1 moves the final column to the left even on subsequent rows.
        // In a two-column layout this places both actions in the same slot.
        private void checkWrappedButtons() {
            var widgets = screen.children();
            if (widgets.isEmpty() || lastWidget == widgets.getLast()) return;
            lastWidget = widgets.getLast();
            UiButton previous = null;
            for (var child : widgets) {
                if (!(child instanceof UiButton button)) continue;
                if (previous != null && previous.getY() == button.getY() && previous.getX() == button.getX()
                        && previous.getWidth() == button.getWidth()) {
                    int rightColumn = panel.right() - 8 - button.getWidth();
                    if (rightColumn >= previous.getX() + previous.getWidth() + 4) button.setX(rightColumn);
                }
                previous = button;
            }
        }

        private boolean requestClose() {
            if (reduced || committed) return true;
            if (!closing) {
                closing = true;
                motion.target(PageTransition.nowMs(), 0, 160);
            }
            return false;
        }
    }
}
