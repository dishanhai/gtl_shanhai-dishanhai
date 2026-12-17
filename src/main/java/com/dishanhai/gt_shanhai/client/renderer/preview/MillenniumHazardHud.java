package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumHazard;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.dishanhai.gt_shanhai.network.MillenniumHazardPacket;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Local proximity gives advance warning. Only a successful server hit starts the burn or flare animation. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class MillenniumHazardHud {
    private static final String KEY = "gt_shanhai.millennium.hazard.";
    private static final DecimalFormat HEALTH = new DecimalFormat("0.#", DecimalFormatSymbols.getInstance(Locale.ROOT));
    private static MillenniumHazardPacket impact;
    private static long started;
    private static Tone narrated;

    private MillenniumHazardHud() {}

    enum Tone {
        WARNING("warning", "near", 0xffc66e),
        LETHAL("lethal", "lethal_near", 0xff8172),
        CORE("core", "retreat", 0xff8d58),
        FLARE("flare", "avoid", 0xff667b),
        SHIELD("shield", "shield_note", 0x74e1ff);

        final String label, hint;
        final int color;

        Tone(String label, String hint, int color) {
            this.label = label;
            this.hint = hint;
            this.color = color;
        }
    }

    public static void receive(MillenniumHazardPacket packet) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || packet.player() != mc.player.getId()
                || !packet.dimension().equals(mc.level.dimension().location())) return;
        impact = packet;
        started = mc.level.getGameTime();
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) clear();
    }

    private static void clear() {
        impact = null;
        narrated = null;
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (mc.level == null || player == null || !player.isAlive() || player.isSpectator()) {
            clear();
            return;
        }
        long age = mc.level.getGameTime() - started;
        if (age < 0 || age >= 20 || impact != null && impact.player() != player.getId()) impact = null;
        MillenniumWorld.Installation nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (var site : MillenniumWorld.installations(mc.level)) {
            if (!MillenniumHazard.near(player.getBoundingBox(), site.center())) continue;
            double d = player.getBoundingBox().distanceToSqr(site.center());
            if (d < distance) {
                distance = d;
                nearest = site;
            }
        }
        if (nearest == null) {
            clear();
            return;
        }
        if (player.isCreative() || nearest.work().shielded()
                || impact != null && !impact.controller().equals(nearest.controller())) impact = null;
        Tone tone = nearest.work().shielded() ? Tone.SHIELD : player.isCreative() ? Tone.LETHAL : impact == null ? Tone.WARNING
                : impact.flare() ? Tone.FLARE : Tone.CORE;
        var title = Component.translatable(KEY + tone.label);
        var hint = Component.translatable(KEY + tone.hint, MillenniumHazard.HEAT_RADIUS);
        if (tone != narrated) {
            mc.getNarrator().sayNow(title.copy().append("  ").append(hint));
            narrated = tone;
        }
        if (mc.options.hideGui) return;
        var gui = event.getGuiGraphics();
        var prefs = UiPreferences.configured();
        float progress = (age + event.getPartialTick()) / 20f;
        var hp = Component.translatable(KEY + "health", HEALTH.format(player.getHealth()), HEALTH.format(player.getMaxHealth()));
        if (impact != null) hp.append("   ").append(Component.translatable(KEY + "loss", HEALTH.format(impact.loss())));
        var font = mc.font;
        // The pack uses both upper corners for telemetry and the minimap. Keep the alert
        // on the centre line, below the usual target tooltip and clear of the crosshair.
        int available = Math.max(1, Math.min(gui.guiWidth() - 32, Math.max(140, gui.guiWidth() - 324)));
        int width = Math.min(available, Math.max(140, Math.max(font.width(hp), Math.max(font.width(title), font.width(hint)))));
        var titles = font.split(title, width);
        var lines = font.split(hint, width);
        var health = font.split(hp, width);
        int height = (lines.size() + titles.size() + health.size()) * (font.lineHeight + 3) + 10;
        int x = (gui.guiWidth() - width) / 2;
        int top = Math.max(4, Math.min(gui.guiHeight() / 8, gui.guiHeight() / 2 - height - 12));
        int accent = 0xff000000 | tone.color;
        gui.drawManaged(() -> {
            edges(gui, tone, progress, prefs.reducedMotion() || prefs.highContrast());
            gui.fill(x - 8, top, x + width + 8, top + height, prefs.highContrast() ? 0xff04060d : 0xeb091022);
            gui.fill(x - 8, top, x - 6, top + height, accent);
            int healthWidth = Math.round(width * Math.clamp(player.getHealth() / player.getMaxHealth(), 0f, 1f));
            gui.fill(x, top + height - 6, x + width, top + height - 4, 0xff344258);
            gui.fill(x, top + height - 6, x + healthWidth, top + height - 4, 0xffff798d);
        });
        int y = top + 5;
        for (var line : titles) {
            gui.drawString(font, line, x, y, accent, false);
            y += font.lineHeight + 3;
        }
        for (var line : lines) {
            gui.drawString(font, line, x, y, 0xfff1f5ff, false);
            y += font.lineHeight + 3;
        }
        for (var line : health) {
            gui.drawString(font, line, x, y, 0xffffffff, false);
            y += font.lineHeight + 3;
        }
    }

    private static void edges(GuiGraphics gui, Tone tone, float progress, boolean still) {
        int w = gui.guiWidth(), h = gui.guiHeight();
        boolean hit = tone == Tone.CORE || tone == Tone.FLARE;
        float strength = still ? .42f : Math.max(0, 1 - progress);
        int edge = tone.color | (hit ? (int) (42 + 80 * strength) : 34) << 24;
        int depth = Math.round(Math.min(h, w) * (hit ? .10f + .07f * strength : .055f));
        gui.fillGradient(0, 0, w, depth, edge, tone.color);
        gui.fillGradient(0, h - depth, w, h, tone.color, edge);
        var pose = gui.pose();
        pose.pushPose();
        try {
            pose.mulPose(Axis.ZP.rotationDegrees(90));
            gui.fillGradient(0, -w, h, depth - w, edge, tone.color);
            gui.fillGradient(0, -depth, h, 0, tone.color, edge);
        } finally {
            pose.popPose();
        }
        if (!hit || still || strength <= 0) return;
        // Embers rise slowly from below. A flare leaves two fans of much shorter, converging red streaks.
        int hot = tone.color | (int) (206 * strength) << 24;
        for (int i = 0; i < 20; i++) {
            if (tone == Tone.CORE) {
                int x = (i * 137 + 17) % w;
                int y = h - (int) (progress * depth * (1 + i % 3 * .35f));
                gui.fillGradient(x, y - 5, x + 2, y, tone.color, hot);
            } else {
                int y = (i * 81 + 19) % h;
                int x = (int) (depth * (progress + .04f * (i % 4)));
                int length = (int) (strength * (7 + i % 4 * 3));
                gui.fill(x, y, x + length, y + 1, hot);
                gui.fill(w - x - length, h - y, w - x, h - y + 1, hot);
            }
        }
    }
}
