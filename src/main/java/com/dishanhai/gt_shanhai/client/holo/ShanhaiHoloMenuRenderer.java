package com.dishanhai.gt_shanhai.client.holo;

import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuTuning.*;
import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuPanel.*;

import com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuLayout.Board;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.gt_shanhai.common.holo.ShanhaiHoloMenuBoards;

import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderLevelStageEvent;

import org.joml.Matrix4f;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * World-space prisms, ink, engraving and type share the same board transform.
 * One background sample for the whole instrument, never a post-process over the HUD.
 */
@OnlyIn(Dist.CLIENT)
public final class ShanhaiHoloMenuRenderer {
    private ShanhaiHoloMenuRenderer() {}

    private static final int LIGHT_FULL_BRIGHT = 0xF000F0;
    private static final Matrix4f FRAME = new Matrix4f(), TEXT = new Matrix4f();
    private static final Matrix4f[] POSE = new Matrix4f[BOARD_COUNT];
    private static final Board[] VISIBLE = new Board[BOARD_COUNT];
    private static MultiBufferSource.BufferSource batch;
    private static RenderType plate, glow;
    private static boolean still, contrast, armed;
    private static int panel, focus, hoverRow, hoverCell, pending;
    private static float alpha, time, pulse, sweep, highlight, arrival;
    private static boolean optical;
    private static long clock;
    private static Vec3 lastAnchor;
    private static float lastYaw;
    private static Board[] lastBoards;

    static {
        Arrays.setAll(POSE, i -> new Matrix4f());
    }

    private static final RenderStateShard.ShaderStateShard POSITION_COLOR_SHADER =
            new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader);

    private static final RenderStateShard.TransparencyStateShard ALPHA_BLEND =
            new RenderStateShard.TransparencyStateShard(
                    "shanhai_holo_alpha",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFuncSeparate(
                                GlStateManager.SourceFactor.SRC_ALPHA,
                                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                                GlStateManager.SourceFactor.ONE,
                                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    private static final RenderStateShard.TransparencyStateShard ADDITIVE_BLEND =
            new RenderStateShard.TransparencyStateShard(
                    "shanhai_holo_additive",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFunc(
                                GlStateManager.SourceFactor.SRC_ALPHA,
                                GlStateManager.DestFactor.ONE);
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    private static RenderType layer(String name, boolean additive) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 16,
                false, false, RenderType.CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(additive ? ADDITIVE_BLEND : ALPHA_BLEND)
                        .setDepthTestState(new RenderStateShard.DepthTestStateShard("lequal", 515))
                        .setWriteMaskState(new RenderStateShard.WriteMaskStateShard(true, !additive))
                        .setCullState(new RenderStateShard.CullStateShard(false))
                        .createCompositeState(false));
    }

    static RenderType lightType() {
        if (glow == null) glow = layer("shanhai_holo_glow", true);
        return glow;
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        boolean enabled = ShanhaiHoloMenuState.enabled();
        if (!enabled && ShanhaiHoloMenuAnim.hidden()) return;
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui) return;

        long now = System.nanoTime();
        var prefs = UiPreferences.configured();
        contrast = prefs.highContrast();
        still = prefs.reducedMotion();
        var step = ShanhaiHoloMenuAnim.frame(enabled, now, still);
        if (step.changed()) logAnim(step);
        if (ShanhaiHoloMenuAnim.hidden()) {
            ShanhaiHoloOptics.release();
            lastAnchor = null;
            lastBoards = null;
            return;
        }

        float pt = event.getPartialTick();
        Vec3 eye = player.getEyePosition(pt);
        if (enabled) {
            ShanhaiHoloMenuState.advance(player, pt);
            panel = ShanhaiHoloMenuState.panelMode();
            if (panel == MODE_NONE) {
                lastAnchor = ShanhaiHoloMenuState.position();
                lastYaw = ShanhaiHoloMenuState.frameYaw();
                lastBoards = ShanhaiHoloMenuLayout.boardsOf(
                        ShanhaiHoloMenuState.layoutName(), ShanhaiHoloMenuState.distance());
            } else {
                double[] c = ShanhaiHoloMenuState.panelCenter(eye);
                lastAnchor = new Vec3(c[0], c[1], c[2]);
                lastYaw = ShanhaiHoloMenuState.panelFrameYaw();
                lastBoards = rows();
            }
            var window = mc.getWindow();
            lastBoards = ShanhaiHoloMenuLayout.fit(lastBoards, ShanhaiHoloMenuState.distance(),
                    window.getGuiScaledWidth(), window.getGuiScaledHeight());
            // Hit testing sees the unmodified world view, never a second menu transform.
            ShanhaiHoloMenuInput.onFrame(mc, player, lastAnchor, lastYaw, lastBoards, event);
        }
        if (lastBoards == null) return;
        focus = enabled ? ShanhaiHoloMenuState.focusBoard() : -1;
        hoverRow = enabled ? ShanhaiHoloMenuState.panelHoverRow() : -1;
        hoverCell = enabled ? ShanhaiHoloMenuState.panelHoverCell() : -1;
        pending = enabled && panel == MODE_NONE && ShanhaiHoloMenuPending.isPending()
                ? ShanhaiHoloMenuPending.boardIndex() : -1;
        armed = enabled && panel == MODE_COMMAND && ShanhaiHoloMenuInput.commandArmed();
        clock = now;
        ShanhaiHoloMenuAnim.accents(panel == MODE_NONE ? 4 + ShanhaiHoloMenuState.layout().ordinal() : panel,
                panel == MODE_ADVANCED ? advPage() : 0,
                panel == MODE_NONE ? focus * CELLS : hoverRow * CELLS + hoverCell, now);
        highlight = ShanhaiHoloMenuAnim.focusAt(now, still);
        arrival = ShanhaiHoloMenuAnim.sweepAt(now, still);
        sweep = still ? .5f : ShanhaiHoloMenuPending.sweep01(now);
        alpha = ShanhaiHoloMenuAnim.alpha01();
        if (alpha < .016f) return; // Vanilla fonts promote near-zero alpha to solid.
        time = still ? 0 : (event.getRenderTick() + pt) / 20f;
        pulse = still ? 1 : .84f + .16f * (float) Math.cos(time * 1.64);

        float scale = ShanhaiHoloMenuAnim.scale01(), spin = ShanhaiHoloMenuAnim.spinDeg();
        float slide = ShanhaiHoloMenuAnim.originLerp();
        double ox = eye.x + (lastAnchor.x - eye.x) * slide;
        double oy = eye.y + (lastAnchor.y - eye.y) * slide;
        double oz = eye.z + (lastAnchor.z - eye.z) * slide;
        Vec3 cam = event.getCamera().getPosition();
        Matrix4f view = event.getPoseStack().last().pose();
        FRAME.set(view).translate((float) (ox - cam.x), (float) (oy - cam.y), (float) (oz - cam.z))
                .rotateY((float) Math.toRadians(lastYaw + spin)).scale(scale);
        int count = 0;
        for (Board b : lastBoards) {
            if (panel != MODE_NONE && !rowVisible(panel, b.index())) continue;
            Matrix4f m = POSE[b.index()];
            ShanhaiHoloSurroundView.mount(m, FRAME, b, 0);
            if (!ShanhaiHoloSurroundView.frontFacing(m, b)) continue;
            VISIBLE[count++] = b;
        }

        if (batch == null) {
            batch = MultiBufferSource.immediate(new BufferBuilder(ShanhaiHoloSurroundTuning.PER_FRAME_BUFFER_CAPACITY));
        }
        if (plate == null) plate = layer("shanhai_holo_plate", false);
        try {
            boolean blur = prefs.useBackdropBlur();
            if (!blur) ShanhaiHoloOptics.release();
            RenderType prism = count == 0 || !blur ? null : ShanhaiHoloOptics.capture(mc, ALPHA_BLEND);
            optical = prism != null;
            if (optical) {
                VertexConsumer glass = batch.getBuffer(prism);
                for (int i = 0; i < count; i++) {
                    Board b = VISIBLE[i];
                    ShanhaiHoloOptics.face(glass, POSE[b.index()], b, tint(b.index()), alpha);
                }
            }
            VertexConsumer surface = batch.getBuffer(plate);
            for (int i = 0; i < count; i++) carrier(surface, POSE[VISIBLE[i].index()], VISIBLE[i]);
            ShanhaiHoloSurroundRenderer.render(event, batch, view,
                    net.minecraft.util.Mth.lerp(pt, player.xOld, player.getX()),
                    net.minecraft.util.Mth.lerp(pt, player.yOld, player.getY()),
                    net.minecraft.util.Mth.lerp(pt, player.zOld, player.getZ()),
                    ox, oy, oz, lastYaw, spin, scale, VISIBLE, count, time, alpha);
            VertexConsumer light = batch.getBuffer(lightType());
            for (int i = 0; i < count; i++) {
                Board b = VISIBLE[i];
                Matrix4f m = POSE[b.index()];
                rim(light, m, b);
                if (panel == MODE_NONE) instrument(light, m, b);
                else controls(light, m, b);
            }
            language(panel);
            for (int i = 0; i < count; i++) {
                Board b = VISIBLE[i];
                if (panel == MODE_NONE) plateText(mc.font, POSE[b.index()], b);
                else panelText(mc, POSE[b.index()], b.index());
            }
        } catch (RuntimeException error) {
            com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.error("[SHANHAI-HOLO] projection failed", error);
        } finally {
            batch.endBatch();
        }
    }

    private static void logAnim(ShanhaiHoloMenuAnim.Step step) {
        final String kind = switch (step.event()) {
            case ShanhaiHoloMenuAnim.EV_OPENED -> "open";
            case ShanhaiHoloMenuAnim.EV_CLOSED -> "close";
            case ShanhaiHoloMenuAnim.EV_REVERSED_TO_CLOSE -> "reversed to=close";
            default -> "reversed to=open";
        };
        com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.info("[SHANHAI-HOLO] holo_anim {} ms={} progress={} {}",
                kind, step.elapsedMs(),
                String.format(java.util.Locale.ROOT, "%.3f", step.progress()),
                ShanhaiHoloMenuAnim.describe());
    }

    private static boolean active(int index) {
        return panel != MODE_NONE ? index == hoverRow : index == pending
                || index == focus && ShanhaiHoloMenuBoards.isEnabled(index);
    }

    private static int tint(int index) {
        if (armed && index == COMMAND_INPUT_ROW) return AMBER;
        if (panel != MODE_NONE) return panel == MODE_ADVANCED ? VIOLET : ACCENT;
        return switch (index) {
            case ShanhaiHoloMenuBoards.ENABLED_INDEX -> ACCENT;
            case ShanhaiHoloMenuBoards.COMMAND_INDEX -> VIOLET;
            case ShanhaiHoloMenuBoards.SETTINGS_INDEX -> PALE;
            default -> 0xFFA4B0CA;
        };
    }

    private static boolean slot(int i) {
        return panel == MODE_NONE && !ShanhaiHoloMenuBoards.isEnabled(i);
    }

    private static float press(int row, int cell) {
        return ShanhaiHoloMenuAnim.pulseAt(row * CELLS + cell, clock, still);
    }

    /** The etched strip, text well and selected control are all on the physical face. */
    private static void carrier(VertexConsumer v, Matrix4f m, Board b) {
        float w = b.widthBu() * .5f, h = b.heightBu() * .5f;
        int row = b.index(), c = tint(row);
        boolean hot = active(row);
        if (contrast) solid(v, m, -w, -h, w, h, 0, 0xFF040819, 1);
        else if (!optical) rect(v, m, -w, -h, w, h, 0, PLATE_LB, PLATE_RB, PLATE_RT, PLATE_LT, 1);
        if (slot(row) && !contrast) {
            solid(v, m, -w, -h, w, h, .1f, 0xFF0D1427, .43f);
            return;
        }
        boolean portrait = b.widthBu() == ROW_WIDTH_BU;
        float edge = portrait ? -12 : -h + 5;
        if (!contrast) {
            // Specular shoulder fading towards the action, never drawn behind the digits.
            rect(v, m, -w + 2, edge, portrait ? w - 2 : -w + 135, h - 2, .1f,
                    c & 0xffffff, c & 0xffffff, 0x1BEBF0FF, c, hot ? .24f : .12f);
        }
        if (panel == MODE_NONE) {
            if (portrait) {
                rect(v, m, -w + 3, -h + 4, w - 3, -14, .2f,
                        0xAA080C21, 0xAA080C21, 0x3C080C21, 0x3C080C21, 1);
                solid(v, m, -w + 11, -h + 11, w - 11, -h + 54, .3f, c, hot ? .14f : .045f);
            } else {
                solid(v, m, -w + 111, -h + 6, w - 5, h - 6, .2f, 0xFF060B1D, .24f);
                solid(v, m, 28, -h + 12, w - 14, h - 12, .3f, c, hot ? .13f : .045f);
            }
            return;
        }
        if (fullRow(panel, row)) {
            if (panel == MODE_COMMAND && row == COMMAND_INPUT_ROW) {
                solid(v, m, -w + 9, -91, w - 9, 90, .3f, 0xFF020619, .53f);
            } else {
                solid(v, m, -w + 6, -h + 5, -w + 196, h - 5, .3f, c, hot ? .17f : .075f);
            }
            return;
        }
        for (int j = 0; j < CELLS; j++) {
            float x = cellLeftBu(j);
            boolean chosen = selected(panel, row, j);
            boolean locked = !clickable(panel, row, j);
            int ink = locked ? 0xFF05091C : chosen ? 0xFFA3B4FF : c;
            float k = locked ? .49f : chosen ? .2f : hot && hoverCell == j ? .15f : .043f;
            solid(v, m, x + 4, -h + 4, x + CELL_W_BU - 4, h - 4, .3f, ink, k);
        }
    }

    /** Split corner brackets follow the focus; the physical plate and picking plane stay fixed. */
    private static void rim(VertexConsumer v, Matrix4f m, Board b) {
        int row = b.index(), c = tint(row);
        float w = b.widthBu() * .5f, h = b.heightBu() * .5f;
        boolean hot = active(row);
        float dim = contrast ? .69f : slot(row) ? .16f : .33f;
        float light = hot ? .72f + .2f * highlight : dim;
        frame(v, m, -w, -h, w, h, hot ? 2f : 1.28f, c, light);
        if (slot(row)) return;
        float hit = panel == MODE_NONE || fullRow(panel, row) ? press(row, 0) : 0;
        float reach = hot ? 12 + 18 * highlight + 12 * hit : 9;
        for (int side = -1; side <= 1; side += 2) {
            float x = side * (w - 2);
            for (int edge = -1; edge <= 1; edge += 2) {
                float y = edge * (h - 2);
                line(v, m, x - side * reach, y, x, y, 3.15f, SILVER, light);
                line(v, m, x, y, x, y - edge * Math.min(reach * .5f, h - 8), 3.15f, c, light);
            }
        }
        if (hit > 0) {
            float inset = 4 + 7 * hit;
            frame(v, m, -w + inset, -h + inset, w - inset, h - inset, 2.1f, SILVER, hit);
        }
        float span = Math.min(w * .41f, 65);
        float t = still ? .5f : arrival < 1 ? arrival : (float) (.5 + .5 * Math.sin(time * 1.6 + row));
        float x = (2 * t - 1) * (w - span - 2);
        flare(v, m, x, h - 2.9f, span, 2.4f, TOP_HIGHLIGHT, arrival < 1 ? 1 : light * pulse);
        if (row == pending && panel == MODE_NONE) {
            flare(v, m, (2 * sweep - 1) * (w - span), -h + 4, span, 3, SILVER, .98f);
        }
        if (hot && ShanhaiHoloMenuState.keyboardFocus() && (panel == MODE_NONE || fullRow(panel, row))) {
            solid(v, m, w - 10, -h + 10, w - 7, h - 10, 1, SILVER, 1);
        }
    }

    /** Engraved slot emblem: nested assembly, command cursor, tuning vanes or closed lock. */
    private static void glyph(VertexConsumer v, Matrix4f m, int index, float x, float y, float r, int c) {
        float t = Math.max(2.1f, r * .14f);
        switch (index) {
            case ShanhaiHoloMenuBoards.ENABLED_INDEX -> {
                line(v, m, x - r, y + .36f * r, x, y + .9f * r, t, c, .95f);
                line(v, m, x + r, y + .36f * r, x, y + .9f * r, t, c, .95f);
                for (int layer = 0; layer < 2; layer++) {
                    float yy = y + (.36f - .67f * layer) * r;
                    line(v, m, x - r, yy, x, yy - .54f * r, t, c, .93f);
                    line(v, m, x + r, yy, x, yy - .54f * r, t, c, .93f);
                }
            }
            case ShanhaiHoloMenuBoards.COMMAND_INDEX -> {
                line(v, m, x - .81f * r, y + .66f * r, x - .08f * r, y, t * 1.27f, c, 1);
                line(v, m, x - .81f * r, y - .66f * r, x - .08f * r, y, t * 1.27f, c, 1);
                line(v, m, x + .05f * r, y - .64f * r, x + r, y - .64f * r, t * 1.17f, c, pulse);
            }
            case ShanhaiHoloMenuBoards.SETTINGS_INDEX -> {
                for (int j = -1; j <= 1; j++) {
                    float yy = y + j * r * .65f, xx = x + (j == 0 ? .39f : -.34f) * r;
                    line(v, m, x - r, yy, x + r, yy, t, c, .81f);
                    solid(v, m, xx - t, yy - 1.5f * t, xx + t, yy + 1.5f * t, 1, SILVER, 1);
                }
            }
            default -> {
                float k = .64f * r;
                frame(v, m, x - k, y - .78f * r, x + k, y + .15f * r, t, c, .8f);
                line(v, m, x - k * .62f, y + .1f * r, x - k * .62f, y + .75f * r, t, c, .8f);
                line(v, m, x + k * .62f, y + .1f * r, x + k * .62f, y + .75f * r, t, c, .8f);
                line(v, m, x - k * .62f, y + .75f * r, x + k * .62f, y + .75f * r, t, c, .8f);
            }
        }
    }

    private static final int DIVISIONS = 24;
    private static final float[] SIN = new float[DIVISIONS + 1], COS = new float[DIVISIONS + 1];
    static {
        for (int i = 0; i <= DIVISIONS; i++) {
            SIN[i] = (float) Math.sin(2 * Math.PI * i / DIVISIONS);
            COS[i] = (float) Math.cos(2 * Math.PI * i / DIVISIONS);
        }
    }

    /** A slanted orbital dial with alternating shoulders. The glyph is static so it reads in motion. */
    private static void instrument(VertexConsumer v, Matrix4f m, Board b) {
        int i = b.index(), c = tint(i);
        boolean portrait = b.widthBu() == ROW_WIDTH_BU, ring = b.heightBu() == RING_HEIGHT_BU;
        boolean hot = active(i);
        float x = portrait ? 0 : ring ? -219 : -203;
        float y = portrait ? 42 : ring ? 3 : 0;
        float r = portrait ? 40 : ring ? 37 : 25;
        if (slot(i)) {
            glyph(v, m, i, x, y, r * .62f, PALE);
            if (portrait) line(v, m, -52, -8, 52, -8, 1.6f, PALE, .36f);
            return;
        }
        float intensity = hot ? .63f + .29f * highlight : .6f;
        float angle = still ? .72f : time * (hot ? 1.02f : .44f) + .86f * i + arrival * .9f;
        float ax = (float) Math.cos(angle), ay = (float) Math.sin(angle);
        float rx = r * 1.32f, ry = r * .83f;
        for (int j = 0; j < DIVISIONS; j++) {
            int k = j + 1;
            if (j % 12 < 8) {
                line(v, m, x + r * COS[j], y + r * SIN[j], x + r * COS[k], y + r * SIN[k],
                        j % 12 < 2 ? 2.85f : 1.5f, c, intensity);
            }
            // Keep the sloping flight path off the centre glyph.
            line(v, m, x + rx * COS[j], y + ry * SIN[j] + .32f * r * COS[j],
                    x + rx * COS[k], y + ry * SIN[k] + .32f * r * COS[k], 1.3f, c, .45f);
        }
        float sx = x + rx * ax, sy = y + ry * ay + .32f * r * ax;
        flare(v, m, sx, sy, 9, 1.7f, SILVER, pulse);
        solid(v, m, sx - 1.4f, sy - 4, sx + 1.4f, sy + 4, 1, c, .96f);
        glyph(v, m, i, x, y, r * .5f, SILVER);
        if (portrait) {
            line(v, m, -63, -11, 63, -11, 1.6f, c, .49f);
            if (hot) flare(v, m, 0, -11, 48, 2.2f, c, .62f);
            solid(v, m, 44, 87, 67, 90, 1, c, intensity);
            solid(v, m, 58, 81, 67, 83, 1, c, intensity * .62f);
            return;
        }
        if (!ring) {
            line(v, m, -158, -22, -158, 22, 1.6f, c, intensity);
            return;
        }
        // Physical compass: one tick per actual slot. The full plate still performs only its own action.
        for (int j = 0; j < BOARD_COUNT; j++) {
            float u = -128 + j * 28;
            boolean live = ShanhaiHoloMenuBoards.isEnabled(j);
            solid(v, m, u - 8, -46, u + 8, j == i ? -37 : -43, 1,
                    j == i ? SILVER : c, j == i ? .98f : live ? .59f : .28f);
        }
        line(v, m, -157, -50, -157, 50, 1.65f, c, intensity);
    }

    private static void meter(VertexConsumer v, Matrix4f m, float x, int row) {
        int c = tint(row);
        float fraction;
        if (panel == MODE_SETTINGS) {
            fraction = (ShanhaiHoloMenuState.distance() - .8f) / 7.2f;
        } else {
            int index = advParamIndex(row);
            float lo = ShanhaiHoloSurroundTuning.PARAM_MIN[index], hi = ShanhaiHoloSurroundTuning.PARAM_MAX[index];
            fraction = (ShanhaiHoloSurroundTuning.param(index) - lo) / (hi - lo);
        }
        float u = x + 16 + (CELL_W_BU - 32) * Math.clamp(fraction, 0, 1);
        solid(v, m, x + 16, -18, x + CELL_W_BU - 16, -16, 1, PALE, .4f);
        if (u > x + 16) solid(v, m, x + 16, -18, u, -16, 1, c, 1);
        solid(v, m, u - 1.7f, -21, u + 1.7f, -13, 1, SILVER, 1);
    }

    private static void controls(VertexConsumer v, Matrix4f m, Board b) {
        int row = b.index(), c = tint(row);
        float h = b.heightBu() * .5f;
        if (panel == MODE_COMMAND && row == COMMAND_INPUT_ROW) {
            glyph(v, m, ShanhaiHoloMenuBoards.COMMAND_INDEX, -247, 108, 12, c);
            float left = ShanhaiHoloMenuInput.confirmationLeft(clock);
            solid(v, m, -270, -92, 270, -90, 1, c, .39f);
            if (armed && left > 0) {
                solid(v, m, -270, -93, still ? 270 : -270 + 540 * left, -89, 1, AMBER, 1);
            }
            return;
        }
        if (fullRow(panel, row)) {
            if (panel == MODE_SETTINGS && row == SETTINGS_ADV_ROW) {
                glyph(v, m, ShanhaiHoloMenuBoards.SETTINGS_INDEX, -241, 0, 13, SILVER);
            } else {
                line(v, m, -255, 0, -243, 11, 3.3f, SILVER, 1);
                line(v, m, -255, 0, -243, -11, 3.3f, SILVER, 1);
                line(v, m, -254, 0, -224, 0, 3.3f, SILVER, 1);
            }
            return;
        }
        boolean nav = panel == MODE_ADVANCED && row == ADV_NAV_ROW;
        boolean measured = panel == MODE_ADVANCED ? !nav : row == SETTINGS_DIST_ROW;
        for (int j = 0; j < CELLS; j++) {
            float x = cellLeftBu(j), end = x + CELL_W_BU;
            boolean chosen = selected(panel, row, j);
            boolean hot = hoverRow == row && hoverCell == j;
            if (j > 0) line(v, m, x, -h + 9, x, h - 9, 1.5f, PALE, .29f);
            if (measured && j == ADV_CELL_VALUE) meter(v, m, x, row);
            if (chosen) {
                line(v, m, x + 13, 0, x + 19, -6, 3.4f, SILVER, 1);
                line(v, m, x + 19, -6, x + 30, 7, 3.4f, SILVER, 1);
                solid(v, m, x + 14, -h + 6, end - 14, -h + 9, 1, ACCENT, .94f);
            }
            if (!clickable(panel, row, j)) continue;
            if (!ShanhaiHoloMenuInput.actionEnabled(panel, row, j)) {
                solid(v, m, x + 10, -6, x + 13, 6, 1, PALE, .87f);
                solid(v, m, x + 16, -6, x + 19, 6, 1, PALE, .87f);
            } else if (hot || press(row, j) > 0) {
                float k = press(row, j);
                frame(v, m, x + 5, -h + 5, end - 5, h - 5, 2 + 2 * k, c, .71f + .26f * highlight);
                if (hot && ShanhaiHoloMenuState.keyboardFocus()) {
                    solid(v, m, end - 12, -h + 10, end - 9, h - 10, 1, SILVER, 1);
                }
            }
        }
    }

    private static Language locale;
    private static final Map<String, String> COPY = new HashMap<>();
    private static final String[] PARAM_KEYS = {
            "param.rings", "param.radius", "param.luminance", "param.ticks", "param.flow", "param.precession",
            "param.points", "param.inner", "param.outer", "param.reach", "param.links", "param.pulse",
            "param.dust", "param.bright", "param.lag"
    };
    private static final String[] UNITS = {
            "unit.rings", "unit.times", "", "", "", "", "unit.points", "unit.block", "unit.block", "unit.block",
            "unit.links", "unit.sec", "", "", "unit.sec"
    };
    private static final String[] PRESETS = {"preset.off", "preset.light", "preset.mid", "preset.high"};
    private static final String[] HINTS = {"inactive", "edit", "inactive", "enter", "adjust"};
    private static final String[] LAYOUTS = {"layout", "ring", "column", "row"};
    private static final float[] READINGS = new float[ShanhaiHoloSurroundTuning.PARAM_COUNT];
    private static final String[] VALUES = new String[READINGS.length];
    private static final String[] MINUS = new String[READINGS.length], PLUS = new String[READINGS.length];
    private static float distance = Float.NaN;
    private static int page = -1;
    private static String range, nearer, farther, group, fraction;

    private static String tr(String key) {
        return COPY.computeIfAbsent(key, k -> locale.getOrDefault("gt_shanhai.holo.ui." + k));
    }

    private static void language(int mode) {
        Language next = Language.getInstance();
        if (next != locale) {
            locale = next;
            COPY.clear();
            Arrays.fill(READINGS, Float.NaN);
            distance = Float.NaN;
            page = -1;
            String unit = tr("unit.block");
            nearer = String.format(Locale.ROOT, "− %.1f %s", DISTANCE_STEP, unit);
            farther = String.format(Locale.ROOT, "+ %.1f %s", DISTANCE_STEP, unit);
            for (int i = 0; i < READINGS.length; i++) {
                String step = quantity(i, ShanhaiHoloSurroundTuning.PARAM_STEP[i]);
                MINUS[i] = "− " + step;
                PLUS[i] = "+ " + step;
            }
        }
        if (mode == MODE_SETTINGS && distance != ShanhaiHoloMenuState.distance()) {
            distance = ShanhaiHoloMenuState.distance();
            range = String.format(Locale.ROOT, "%.1f %s", distance, tr("unit.block"));
        }
        if (mode == MODE_ADVANCED && page != advPage()) {
            page = advPage();
            String first = group(advParamIndex(0)), last = group(advParamIndex(advParamCountOnPage() - 1));
            group = first.equals(last) ? first : first + "/" + last;
            fraction = (page + 1) + " / " + advPageCount();
        }
    }

    private static String group(int idx) {
        return tr(idx <= ShanhaiHoloSurroundTuning.P_RING_PRECESS_SCALE ? "group.ring"
                : idx > ShanhaiHoloSurroundTuning.P_FIELD_BRIGHT ? "group.all" : "group.dust");
    }

    private static String quantity(int idx, float value) {
        String raw = ShanhaiHoloSurroundTuning.fmt(value, ShanhaiHoloSurroundTuning.PARAM_DECIMALS[idx]);
        return UNITS[idx].isEmpty() ? raw : raw + " " + tr(UNITS[idx]);
    }

    private static String reading(int idx) {
        float value = ShanhaiHoloSurroundTuning.param(idx);
        if (READINGS[idx] != value) {
            READINGS[idx] = value;
            VALUES[idx] = quantity(idx, value);
        }
        return VALUES[idx];
    }

    /** Fit the whole run, not individual UTF-16 units. Measuring and drawing use the same font. */
    private static void label(Font font, Matrix4f m, String text, float centerX, float centerY,
                              float available, float preferred, int color) {
        if (text == null || text.isEmpty()) return;
        int width = font.width(text);
        float scale = Math.min(preferred, available / Math.max(width, 1));
        TEXT.set(m).translate(centerX - width * scale * .5f, centerY + (font.lineHeight - 1) * scale * .5f,
                LAYER_TEXT_BU).scale(scale, -scale, 1);
        int tint = (int) (alpha * 255) << 24 | (color & 0xffffff);
        font.drawInBatch(text, 0, 0, tint, false, TEXT, batch, Font.DisplayMode.NORMAL, 0, LIGHT_FULL_BRIGHT);
    }

    private static String guide() {
        return ShanhaiHoloMenuInput.guidance();
    }

    static String focusLabel(int mode, int row, int cell) {
        language(mode);
        if (mode == MODE_NONE) return tr(TITLE_KEYS[row]);
        if (mode == MODE_ADVANCED && row != ADV_NAV_ROW || mode == MODE_SETTINGS && row == SETTINGS_DIST_ROW) {
            return value(mode, row, 0) + "  " + value(mode, row, ADV_CELL_VALUE) + "  " + value(mode, row, cell);
        }
        return value(mode, row, cell);
    }

    private static void plateText(Font font, Matrix4f m, Board b) {
        int i = b.index();
        boolean engaged = i == focus, busy = pending == i;
        boolean enabled = ShanhaiHoloMenuInput.boardEnabled(i);
        boolean portrait = b.widthBu() == ROW_WIDTH_BU, ring = b.heightBu() == RING_HEIGHT_BU;
        int ink = enabled || busy || contrast ? SILVER : 0xFFB2C0DE;
        String title = tr(TITLE_KEYS[i]);
        String hint = busy ? tr("pending") : !enabled ? tr("inactive") : engaged ? guide() : tr(HINTS[i]);
        if (portrait) {
            label(font, m, LABEL_INDEX[i], -51, 88, 38, 2.45f, PALE);
            label(font, m, title, 0, -34, 146, 3.75f, ink);
            if (engaged && enabled && !busy) guideLines(font, m, hint, -76);
            else label(font, m, hint, 0, -76, 135, 2.54f, ink);
            return;
        }
        if (ring) {
            label(font, m, LABEL_INDEX[i], -127, 42, 33, 2.4f, PALE);
            label(font, m, tr("turn"), -52, 42, 110, 2.22f, PALE);
            label(font, m, title, -79, 3, 130, 4.03f, ink);
            label(font, m, busy || !enabled ? hint : tr(HINTS[i]), 145, 17, 218, 3.15f, ink);
            label(font, m, !engaged || busy || !enabled ? tr("ring") : hint, 145, -20, 213, 2.48f, PALE);
            return;
        }
        label(font, m, LABEL_INDEX[i], -254, 0, 29, 2.28f, PALE);
        label(font, m, title, -74, 0, 139, 3.75f, ink);
        label(font, m, hint, 146, 0, 213, 2.77f, ink);
    }

    private static String lastGuide, upper, lower;

    private static void guideLines(Font font, Matrix4f m, String text, float y) {
        if (text == null || text.isEmpty()) return;
        if (font.width(text) <= 72) {
            label(font, m, text, 0, y, 134, 2.28f, PALE);
            return;
        }
        if (!text.equals(lastGuide)) {
            lastGuide = text;
            int split = text.indexOf('·');
            boolean delimiter = split > 0;
            if (!delimiter) {
                split = text.offsetByCodePoints(0, text.codePointCount(0, text.length()) / 2);
                int space = text.lastIndexOf(' ', split);
                if (space >= split / 2) split = space;
            }
            upper = text.substring(0, split).strip();
            lower = text.substring(split + (delimiter ? 1 : 0)).strip();
        }
        label(font, m, upper, 0, y + 9, 136, 2, PALE);
        label(font, m, lower, 0, y - 10, 136, 2, PALE);
    }

    private static String value(int mode, int row, int cell) {
        if (mode == MODE_SETTINGS) return switch (row) {
            case SETTINGS_DIST_ROW -> switch (cell) {
                case 0 -> tr("distance");
                case 1 -> nearer;
                case 2 -> range;
                default -> farther;
            };
            case SETTINGS_LAYOUT_ROW -> tr(LAYOUTS[cell]);
            case SETTINGS_PRESET_ROW -> tr(PRESETS[cell]);
            case SETTINGS_ADV_ROW -> tr("advanced");
            default -> tr("back");
        };
        if (mode == MODE_COMMAND) return tr(row == COMMAND_INPUT_ROW ? "board.command" : "back");
        if (row == ADV_NAV_ROW) return switch (cell) {
            case ADV_CELL_PREV -> tr("prev");
            case ADV_CELL_INFO -> fraction;
            case ADV_CELL_NEXT -> tr("next");
            default -> tr("back");
        };
        int idx = advParamIndex(row);
        return switch (cell) {
            case ADV_CELL_MINUS -> MINUS[idx];
            case ADV_CELL_PLUS -> PLUS[idx];
            case ADV_CELL_VALUE -> reading(idx);
            default -> tr(PARAM_KEYS[idx]);
        };
    }

    private static void commandText(Minecraft mc, Matrix4f m, boolean targeted) {
        Font font = mc.font;
        boolean editing = mc.screen instanceof ShanhaiHoloCommandScreen;
        boolean blank = inputIsPlaceholder();
        label(font, m, tr("admin"), -139, 108, 171, 2.9f, SILVER);
        label(font, m, armed ? tr("armed") : tr("enter"), 149, 108, 229, 2.65f, armed ? AMBER : PALE);
        if (blank) {
            label(font, m, tr("prompt"), 0, 24, 482, 3.75f, PALE);
        } else if (armed && mc.screen instanceof ShanhaiHoloCommandScreen editor) {
            // Full read-back: use a common size and a shared left edge, even for the short final line.
            String[] lines = editor.review();
            int longest = 1;
            for (String line : lines) longest = Math.max(longest, font.width(line));
            float scale = Math.min(Math.min(4, 493f / longest), 166f / (lines.length * (font.lineHeight + 1)));
            float pitch = scale * (font.lineHeight + 1);
            for (int j = 0; j < lines.length; j++) {
                float x = (font.width(lines[j]) - longest) * scale * .5f;
                label(font, m, lines[j], x, ((lines.length - 1) * .5f - j) * pitch, 505, scale, SILVER);
            }
        } else {
            label(font, m, ShanhaiHoloMenuInput.commandView(), 0, 22, 503, 3.5f, SILVER);
        }
        if (targeted || editing) {
            label(font, m, guide(), 0, -109, 512, 2.72f, armed ? AMBER : PALE);
        }
    }

    private static void panelText(Minecraft mc, Matrix4f m, int row) {
        Font font = mc.font;
        boolean targeted = row == hoverRow;
        if (panel == MODE_COMMAND && row == COMMAND_INPUT_ROW) {
            commandText(mc, m, targeted);
            return;
        }
        if (fullRow(panel, row)) {
            label(font, m, value(panel, row, 0), -151, 0, 120, 3.02f, SILVER);
            if (targeted || panel == MODE_SETTINGS && row == SETTINGS_BACK_ROW && hoverRow < SETTINGS_ADV_ROW) {
                label(font, m, guide(), 92, 0, 324, 2.5f, PALE);
            } else if (panel == MODE_SETTINGS && row == SETTINGS_ADV_ROW) {
                label(font, m, tr("tuning"), 92, 0, 321, 2.52f, PALE);
            }
            return;
        }
        boolean nav = panel == MODE_ADVANCED && row == ADV_NAV_ROW;
        boolean measured = panel == MODE_ADVANCED ? !nav : row == SETTINGS_DIST_ROW;
        for (int c = 0; c < CELLS; c++) {
            boolean chosen = selected(panel, row, c);
            boolean clickable = clickable(panel, row, c);
            boolean limit = clickable && !ShanhaiHoloMenuInput.actionEnabled(panel, row, c);
            boolean readout = measured && c == ADV_CELL_VALUE;
            float center = cellLeftBu(c) + CELL_W_BU * .5f;
            float x = center + (chosen ? 10 : limit ? 7 : 0);
            int ink = chosen || readout || (clickable && !limit) || contrast ? SILVER : PALE;
            if (nav && c == ADV_CELL_INFO) {
                label(font, m, fraction, x, 10, 114, 2.62f, SILVER);
                label(font, m, group, x, -12, 116, 2.08f, PALE);
            } else {
                label(font, m, value(panel, row, c), x, readout ? 5 : 0,
                        chosen ? 86 : limit ? 97 : 113, readout ? 3.25f : 2.88f, ink);
            }
        }
    }

    private static void frame(VertexConsumer v, Matrix4f m, float x, float y, float r, float t,
                              float b, int color, float a) {
        solid(v, m, x, y, r, y + b, 1, color, a);
        solid(v, m, x, t - b, r, t, 1, color, a);
        solid(v, m, x, y + b, x + b, t - b, 1, color, a);
        solid(v, m, r - b, y + b, r, t - b, 1, color, a);
    }

    private static void flare(VertexConsumer v, Matrix4f m, float x, float y, float w, float h, int color, float a) {
        int clear = color & 0xffffff;
        rect(v, m, x - w, y - h, x, y + h, .84f, clear, color, color, clear, a);
        rect(v, m, x, y - h, x + w, y + h, .84f, color, clear, clear, color, a);
    }

    private static void solid(VertexConsumer v, Matrix4f m, float x, float y, float r, float t,
                              float z, int color, float a) {
        rect(v, m, x, y, r, t, z, color, color, color, color, a);
    }

    private static void line(VertexConsumer v, Matrix4f m, float x, float y, float r, float t,
                             float width, int color, float a) {
        float dx = r - x, dy = t - y;
        float s = width * .5f / (float) Math.sqrt(dx * dx + dy * dy);
        float nx = -dy * s, ny = dx * s;
        vert(v, m, x - nx, y - ny, 1, color, a);
        vert(v, m, r - nx, t - ny, 1, color, a);
        vert(v, m, r + nx, t + ny, 1, color, a);
        vert(v, m, x + nx, y + ny, 1, color, a);
    }

    private static void rect(VertexConsumer v, Matrix4f m, float x, float y, float r, float t,
                             float z, int lb, int rb, int rt, int lt, float a) {
        vert(v, m, x, y, z, lb, a);
        vert(v, m, r, y, z, rb, a);
        vert(v, m, r, t, z, rt, a);
        vert(v, m, x, t, z, lt, a);
    }

    private static void vert(VertexConsumer v, Matrix4f m, float x, float y, float z, int argb, float a) {
        v.vertex(m, x, y, z);
        v.color(argb >>> 16 & 255, argb >>> 8 & 255, argb & 255, (int) ((argb >>> 24) * a * alpha));
        v.endVertex();
    }
}
