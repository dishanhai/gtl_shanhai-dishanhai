package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.loading.BrandLoading;
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingText;
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarBackgroundRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks.*;
import static com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.TEXT;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminal.phase;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class StellarBrandBoot {
    private enum Result {
        READY("ready", BLUE), PENDING("pending", SILVER), FAULT("fault", ALERT),
        OFFLINE("offline", GOLD), DEFERRED("deferred", GOLD), BLOCKED("blocked", GOLD), LOCKED("locked", GOLD);

        final Component text;
        final int color;

        Result(String key, int color) {
            text = localized("probe." + key);
            this.color = color;
        }
    }

    private static final String[] PROBES = {"kernel", "energy", "structure", "anchor", "space", "license", "control"};
    private static final Component SKIP = localized("boot.skip");
    private static final int BUTTON_WIDTH = 76, BUTTON_HEIGHT = 18, INSET = 9;
    private static StellarBrandBoot active;
    private final StellarBackgroundRenderer background = new StellarBackgroundRenderer();
    private final String[] checks = new String[PROBES.length];
    private final int[] colors = new int[PROBES.length];
    private final Result[] states = new Result[PROBES.length];
    private final Result[] previous = new Result[PROBES.length];
    private Language language;
    private int textWidth;
    private Screen owner;
    private StarLifterTerminalSync sync;
    private Runnable skip;
    private int originX, originY;
    private float progress, opacity;
    private boolean submitted;

    void submit(int x, int y, float progress, float opacity, StarLifterTerminalSync sync, Runnable skip) {
        if (progress >= .85f || opacity <= .018f) return;
        owner = Minecraft.getInstance().screen;
        originX = x;
        originY = y;
        this.progress = progress;
        this.opacity = opacity;
        this.sync = sync;
        this.skip = skip;
        submitted = true;
        active = this;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderBoot(ScreenEvent.Render.Post event) {
        var boot = active;
        if (boot == null || boot.owner != event.getScreen()) return;
        if (!boot.submitted) {
            boot.background.close();
            active = null;
            return;
        }
        boot.submitted = false;
        var g = event.getGuiGraphics();
        g.flush();
        g.pose().pushPose();
        try {
            g.pose().translate(0, 0, 380);
            boot.draw(g, boot.originX, boot.originY, boot.progress, boot.opacity, boot.sync);
            boot.drawSkip(g, event.getMouseX(), event.getMouseY());
            g.flush();
        } finally {
            g.pose().popPose();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void skipBoot(ScreenEvent.MouseButtonPressed.Pre event) {
        var boot = active;
        if (boot == null || boot.owner != event.getScreen() || boot.progress >= .77f
                || event.getButton() != 0 || !inside(event.getScreen().width, event.getMouseX(), event.getMouseY())) return;
        event.setCanceled(true);
        boot.skip.run();
    }

    @SubscribeEvent
    public static void closing(ScreenEvent.Closing event) {
        if (active != null && active.owner == event.getScreen()) {
            active.releaseBackground();
            active = null;
        }
    }

    void releaseBackground() { background.close(); }

    private static boolean inside(int width, double x, double y) {
        return x >= width - INSET - BUTTON_WIDTH && x < width - INSET && y >= INSET && y < INSET + BUTTON_HEIGHT;
    }

    private void drawSkip(GuiGraphics g, int mouseX, int mouseY) {
        float show = opacity * phase(progress, .02f, .10f) * (1 - phase(progress, .70f, .82f));
        if (show <= .04f) return;
        int w = g.guiWidth();
        int left = w - INSET - BUTTON_WIDTH;
        g.fill(left, INSET, w - INSET, INSET + BUTTON_HEIGHT, ink(TITANIUM, show));
        g.renderOutline(left, INSET, BUTTON_WIDTH, BUTTON_HEIGHT, ink(inside(w, mouseX, mouseY) ? BLUE : SILVER, show * .7f));
        g.drawCenteredString(Minecraft.getInstance().font, SKIP, left + BUTTON_WIDTH / 2, INSET + 5, ink(SILVER, show));
    }

    void draw(GuiGraphics g, int ox, int oy, float progress, float opacity, StarLifterTerminalSync sync) {
        float cover = opacity * (1 - phase(progress, .65f, .85f));
        if (cover <= .018f) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float organization = phase(progress, .18f, .35f);
        float handoff = phase(progress, .65f, .85f);
        var status = sync.group("status");
        var level = Minecraft.getInstance().level;
        background.draw(g, 0, 0, w, h, -1, -1, StellarBackgroundRenderer.Page.BOOT,
                StarLifterVisualState.load(status), level == null ? 0 : level.getGameTime(), status.getFloat("heading"),
                phase(progress, .07f, .70f), cover, StarLifterTerminalView.reducedMotion(), .56f * (1 - organization),
                StellarBackgroundRenderer.ALL | StellarBackgroundRenderer.DISTANT_STARS, 4,
                new StellarBackgroundRenderer.Readable(w * .25f, h * .12f, w * .75f, h * .94f));
        float size = Mth.lerp(handoff, Math.min(82, h * .28f), 16);
        float cx = Mth.lerp(handoff, w * .5f, ox + 14);
        float cy = Mth.lerp(handoff, (int) (h * .27f), oy + 13);
        float separation = size * (.5f * organization);
        BrandClient.drawAnimated(g, BrandRegistry.GROUP, cx - separation - size / 2, cy - size / 2, size,
                phase(progress, .025f, .21f), cover);
        BrandClient.drawAnimated(g, BrandRegistry.STAR_HARVESTER, cx + separation - size / 2, cy - size / 2, size,
                phase(progress, .18f, .40f), cover * organization);
        int y = Math.round(cy + size * .5f) + 5;
        float wordmarkHandoff = .265f;
        if (progress < wordmarkHandoff) {
            float fade = phase(progress, .12f, .18f) * (1 - phase(progress, .18f, wordmarkHandoff));
            wordmark(g, BrandRegistry.GROUP, w / 2, y, cover * fade, w - 16);
        } else {
            wordmark(g, BrandRegistry.STAR_HARVESTER, w / 2, y, cover * phase(progress, wordmarkHandoff, .35f), w - 16);
        }
        if (!sync.ready() && organization > .05f) {
            BrandLoading.draw(g, BrandLoading.Style.TERMINAL_LINK, BrandLoading.Theme.ENGINEERING,
                    w / 2 - 28, Math.max(5, Math.round(cy - size * .5f) - 8), 56, 5,
                    BrandLoading.UNKNOWN, cover * organization, StarLifterTerminalView.reducedMotion());
        }
        float inspectStart = .37f;
        if (progress > inspectStart) inspect(g, sync, w, h, y + 24, progress, cover);
        float noteOpacity = cover * Math.min(phase(progress, .26f, .31f), 1 - phase(progress, .34f, inspectStart));
        int noteColor = ink(SILVER, noteOpacity);
        // Font treats alpha values below 4 as fully opaque.
        if ((noteColor >>> 24) >= 4 && y + 33 < h) {
            var font = Minecraft.getInstance().font;
            var note = ShanhaiLoadingText.culture("terminal");
            g.drawCenteredString(font, font.plainSubstrByWidth(note, w - 20), w / 2, y + 33, noteColor);
        }
    }

    private static void wordmark(GuiGraphics g, BrandRegistry.Brand brand, int x, int y, float opacity, int max) {
        if (opacity <= .035f) return;
        var font = Minecraft.getInstance().font;
        g.drawCenteredString(font, font.plainSubstrByWidth(brand.label().getString(), max), x, y, ink(brand.getInk(), opacity));
        g.drawCenteredString(font, font.plainSubstrByWidth(brand.getEn(), max), x, y + 11, ink(brand.getHighlight(), opacity));
    }

    private void inspect(GuiGraphics g, StarLifterTerminalSync sync, int w, int h, int y, float progress, float opacity) {
        var font = Minecraft.getInstance().font;
        int width = Math.min(300, w - 16);
        int left = (w - width) / 2;
        int rowHeight = Math.min(12, (h - y - 7) / PROBES.length);
        if (rowHeight < 9) return;
        evaluate(sync);
        if (language != Language.getInstance() || width != textWidth) {
            language = Language.getInstance();
            textWidth = width;
            java.util.Arrays.fill(previous, null);
        }
        for (int i = 0; i < PROBES.length; i++) {
            float rowOpacity = opacity * phase(progress, .365f + .036f * i, .42f + .036f * i);
            if (rowOpacity <= .04f) break;
            if (previous[i] != states[i]) {
                var label = localized("probe." + PROBES[i]).getString();
                var result = states[i].text.getString();
                checks[i] = font.plainSubstrByWidth(label, Math.max(0, width - font.width(result) - 20));
                colors[i] = states[i].color;
                previous[i] = states[i];
            }
            var result = states[i].text;
            int row = y + i * rowHeight;
            g.fill(left, row - 1, left + width, row + rowHeight - 1, ink(SPACE, rowOpacity * .83f));
            g.drawString(font, checks[i], left + 4, row, ink(SILVER, rowOpacity), false);
            g.drawString(font, result, left + width - font.width(result) - 4, row, ink(colors[i], rowOpacity), false);
        }
    }

    private void evaluate(StarLifterTerminalSync sync) {
        java.util.Arrays.fill(states, Result.PENDING);
        states[0] = Result.READY;
        if (!sync.ready()) return;
        var status = sync.group("status");
        var structure = sync.group("structure");
        var evolution = sync.group("evolution");
        var link = sync.group("link").getString("state");
        boolean formed = status.getBoolean("formed");
        boolean deferred = structure.getBoolean("unloaded");
        var structural = formed ? Result.READY : deferred ? Result.DEFERRED : Result.FAULT;
        var visual = StarLifterVisualState.load(status);
        var parts = structure.getIntArray("parts");
        states[1] = !formed ? Result.BLOCKED : parts.length < 6 ? Result.PENDING
                : parts[4] + parts[5] <= 0 ? Result.OFFLINE
                : status.getInt("visualEnergy") > 0 ? Result.READY : Result.PENDING;
        states[2] = structural;
        states[3] = !formed ? Result.BLOCKED : sync.group("reserve").getBoolean("depleted") ? Result.FAULT : Result.READY;
        states[4] = switch (link) {
            case "online", "working" -> Result.READY;
            case "offline", "unavailable", "unbound" -> Result.OFFLINE;
            case "unloaded" -> Result.DEFERRED;
            default -> visual.mode() == StarLifterVisualState.Mode.FAULT ? Result.FAULT : Result.PENDING;
        };
        states[5] = StellarEngineering.readStage(evolution, "stage") >= 0 ? Result.READY : Result.LOCKED;
        states[6] = Result.READY;
    }

    private static Component localized(String key) { return Component.translatable(TEXT + key); }
    private static int ink(int rgb, float opacity) { return (Math.round(opacity * 255) << 24) | rgb & 0xffffff; }
}
