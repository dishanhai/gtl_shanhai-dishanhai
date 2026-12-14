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
 * World-space projection. One depth-tested carrier, one additive batch shared with the
 * orbit, then normal (also depth-tested) text. No screen capture or GUI-space backdrop.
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
    private static float alpha, time, pulse, sweep, pressure;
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
        pressure = pending >= 0 && !still ? ShanhaiHoloMenuPending.pressAmount(now) : 0;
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
            ShanhaiHoloSurroundView.mount(m, FRAME, b, b.index() == pending ? pressure : 0);
            if (!ShanhaiHoloSurroundView.frontFacing(m, b)) continue;
            VISIBLE[count++] = b;
        }

        if (batch == null) {
            batch = MultiBufferSource.immediate(new BufferBuilder(ShanhaiHoloSurroundTuning.PER_FRAME_BUFFER_CAPACITY));
        }
        if (plate == null) plate = layer("shanhai_holo_plate", false);
        try {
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
                else controls(light, m, b.index());
            }
            language();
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
        return panel != MODE_NONE ? index == hoverRow : index == focus || index == pending;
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

    /** The top rail and the lower rebate are cut from the same piece, not screen overlays. */
    private static void carrier(VertexConsumer v, Matrix4f m, Board b) {
        float w = b.widthBu() / 2, h = b.heightBu() / 2;
        float cut = Math.min(h * .24f, 13);
        int lb = contrast ? 0xFF050916 : PLATE_LB, rb = contrast ? 0xFF060A17 : PLATE_RB;
        int lt = contrast ? 0xFF0B1224 : PLATE_LT, rt = contrast ? 0xFF0C1222 : PLATE_RT;
        rect(v, m, -w, -h + cut, w, h - cut, 0, lb, rb, rt, lt, 1);
        vert(v, m, -w, h - cut, 0, lt, 1);
        vert(v, m, w, h - cut, 0, rt, 1);
        vert(v, m, w - cut, h, 0, rt, 1);
        vert(v, m, -w + cut, h, 0, lt, 1);
        vert(v, m, -w + cut, -h, 0, lb, 1);
        vert(v, m, w - cut, -h, 0, rb, 1);
        vert(v, m, w, -h + cut, 0, rb, 1);
        vert(v, m, -w, -h + cut, 0, lb, 1);

        // Stable text backing and an upper bevel. Depth write is confined to the carrier.
        solid(v, m, -w + cut, h - 5, w - cut, h - 1, .1f, 0xFFCFDBFF, active(b.index()) ? .15f : .065f);
        solid(v, m, -w + cut, -h + 2, w - cut, -h + 6, .1f, 0xFF05091A, .68f);
        if (contrast) return;
        if (panel == MODE_NONE) {
            boolean compact = b.widthBu() == ROW_WIDTH_BU;
            float right = compact ? w - cut : -w + (h > 50 ? 120 : 80);
            rect(v, m, -w + cut, compact ? 0 : -h + 6, right, h - 5, .2f,
                    0x701E2546, 0x001E2546, 0x50667ED2, 0x889BADF9, .46f);
        } else {
            int row = b.index();
            if (fullRow(panel, row)) return;
            for (int c = 0; c < CELLS; c++) {
                float x = cellLeftBu(c);
                boolean on = selected(panel, row, c);
                boolean hot = hoverRow == row && hoverCell == c;
                if (hot || on || !clickable(panel, row, c)) {
                    int color = on ? 0xFF435684 : hot ? 0xFF344060 : 0xFF080C1C;
                    solid(v, m, x + 5, -h + 7, x + CELL_W_BU - 5, h - 7, .25f, color, on ? .51f : .42f);
                }
            }
        }
    }

    private static void rim(VertexConsumer v, Matrix4f m, Board b) {
        int row = b.index(), c = tint(row);
        float w = b.widthBu() / 2, h = b.heightBu() / 2;
        float cut = Math.min(h * .24f, 13);
        boolean hot = active(row);
        float light = hot ? .89f : .44f;
        float weight = hot ? 2.5f : 1.45f;
        solid(v, m, -w + cut, h - weight, w - cut, h, .6f, TOP_HIGHLIGHT, light);
        solid(v, m, -w + cut, -h, w - cut, -h + weight, .6f, c, light);
        for (int side = -1; side <= 1; side += 2) {
            float x = side * (w - 1.5f);
            solid(v, m, x - .9f, -h + cut, x + .9f, h - cut, .6f, c, light);
            for (int edge = -1; edge <= 1; edge += 2) {
                float y = edge * (h - 1.35f);
                line(v, m, x, y - edge * cut, x - side * cut, y, weight, c, light);
                if (hot) line(v, m, x - side * cut, y, x - side * (cut + 16), y, weight, SILVER, .84f);
            }
        }

        // Reflected light runs along the lip only; it never sweeps through type.
        float f = still ? .5f : phase(time * .21f + row * .137f);
        float span = Math.min(w * .43f, 61), travel = w - cut - span;
        float head = (2 * f - 1) * travel;
        flare(v, m, head, h - 2, span, 2.1f, c, light * pulse);
        if (row == pending && panel == MODE_NONE) {
            float x = (2 * sweep - 1) * (w - cut - span);
            flare(v, m, x, -h + 4.5f, span, 2.7f, SILVER, .96f);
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

    private static void instrument(VertexConsumer v, Matrix4f m, Board b) {
        int i = b.index(), c = tint(i);
        boolean compact = b.widthBu() == ROW_WIDTH_BU, large = b.heightBu() == RING_HEIGHT_BU;
        float x = compact ? 0 : large ? -215 : -235, y = compact ? 28 : large ? 8 : 0;
        float r = compact ? 36 : large ? 39 : 25;
        boolean live = ShanhaiHoloMenuBoards.isEnabled(i);
        float intensity = active(i) ? .89f : live ? .56f : .31f;
        int moving = (int) (phase(time * .105f + .18f * i) * DIVISIONS);
        for (int j = 0; j < DIVISIONS; j++) {
            if (j % 6 == 0) continue;
            float amount = (j == moving && live ? .98f : intensity);
            line(v, m, x + r * COS[j], y + r * SIN[j], x + r * COS[j + 1], y + r * SIN[j + 1],
                    j == moving && live ? 3 : 1.45f, c, amount);
        }
        glyph(v, m, i, x, y, r * .55f, live ? SILVER : PALE);
        if (large) {
            // A compass, not adjacent button labels: the entire face operates this slot only.
            for (int side = -1; side <= 1; side += 2) {
                float x0 = side * 239;
                line(v, m, x0, -43, x0 - side * 10, -35, 2.4f, c, .82f);
                line(v, m, x0, -43, x0 - side * 10, -51, 2.4f, c, .82f);
            }
            for (int j = 0; j < 15; j++) {
                float u = 65 + 10 * j;
                float size = j % 5 == 0 ? 12 : 5;
                solid(v, m, u, -49, u + 2.5f, -49 + size, 1, c, .39f);
            }
            // The long notch is this board, not arbitrary progress.
            for (int j = 0; j < BOARD_COUNT; j++) {
                float t = (j - 2) * 18;
                solid(v, m, t - 5, -50, t + 5, j == i ? -37 : -46, 1, j == i ? SILVER : c, j == i ? 1 : .44f);
            }
        }
        if (compact) {
            line(v, m, -59, -14, 59, -14, 1.4f, c, .42f);
            flare(v, m, 0, -14, 44, 2.5f, c, .41f);
        } else {
            float seam = large ? -162 : -191;
            line(v, m, seam, -19, seam, 21, 1.65f, c, intensity);
        }
        if (active(i)) {
            float w = b.widthBu() / 2, h = b.heightBu() / 2;
            float x1 = w - 11;
            line(v, m, x1, -h + 17, x1, h - 17, 4.4f, c, pulse * .87f);
            if (ShanhaiHoloMenuState.keyboardFocus()) {
                line(v, m, x1 - 6, -h + 17, x1 - 6, h - 17, 2.5f, SILVER, .83f);
            }
        }
    }

    private static void controls(VertexConsumer v, Matrix4f m, int row) {
        float h = BOARD_HEIGHT_BU * .5f;
        boolean wide = fullRow(panel, row);
        boolean nav = panel == MODE_ADVANCED && row == ADV_NAV_ROW;
        for (int c = 0; c < (wide ? 1 : CELLS); c++) {
            float x = cellLeftBu(c), end = x + (wide ? BOARD_WIDTH_BU : CELL_W_BU);
            if (c > 0) line(v, m, x, nav ? -1 : -h + 10, x, h - 10, 1.7f, PALE, .28f);
            boolean chosen = selected(panel, row, c);
            boolean hot = hoverRow == row && (wide || hoverCell == c);
            if (chosen) {
                line(v, m, x + 12, 0, x + 17, -5, 3, SILVER, .98f);
                line(v, m, x + 17, -5, x + 26, 7, 3, SILVER, .98f);
                solid(v, m, x + 14, -h + 6, end - 14, -h + 8, 1, ACCENT, .87f);
            }
            if (!clickable(panel, row, c)) continue;
            if (!ShanhaiHoloMenuInput.actionEnabled(panel, row, c)) {
                // A physical end stop distinguishes a limit from a merely subdued action.
                float y = nav ? 9 : 0;
                solid(v, m, x + 10, y - 6, x + 13, y + 6, 1, PALE, .83f);
                solid(v, m, x + 16, y - 6, x + 19, y + 6, 1, PALE, .83f);
            } else if (hot) {
                frame(v, m, x + 6, nav ? -2 : -h + 5.5f, end - 6, h - 5.5f, 1.85f, tint(row), .9f);
                if (ShanhaiHoloMenuState.keyboardFocus()) {
                    solid(v, m, x + 10, nav ? 1 : -h + 10, x + 13, h - 10, 1, SILVER, 1);
                }
            } else if (!wide && !nav && !chosen) {
                solid(v, m, x + 19, -h + 8, end - 19, -h + 9.5f, .9f, ACCENT, .24f);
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

    private static void language() {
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
        if (panel == MODE_SETTINGS && distance != ShanhaiHoloMenuState.distance()) {
            distance = ShanhaiHoloMenuState.distance();
            range = String.format(Locale.ROOT, "%.1f %s", distance, tr("unit.block"));
        }
        if (panel == MODE_ADVANCED && page != advPage()) {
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

    private static void plateText(Font font, Matrix4f m, Board b) {
        int i = b.index();
        boolean engaged = i == focus, busy = pending == i;
        boolean enabled = ShanhaiHoloMenuInput.boardEnabled(i);
        int color = enabled || busy ? SILVER : PALE;
        boolean compact = b.widthBu() == ROW_WIDTH_BU, large = b.heightBu() == RING_HEIGHT_BU;
        String title = tr(TITLE_KEYS[i]);
        String hint = busy ? tr("pending") : !enabled ? tr("inactive") : engaged ? guide() : tr(HINTS[i]);
        if (compact) {
            label(font, m, LABEL_INDEX[i], -45, 70, 42, 2.25f, SILVER);
            label(font, m, title, 0, -34, 137, 3.38f, color);
            if (engaged && enabled && !busy) {
                guideLines(font, m, hint, -66);
            } else {
                label(font, m, hint, 0, -66, 137, 2.39f, PALE);
            }
            return;
        }
        label(font, m, LABEL_INDEX[i], large ? -138 : -165, large ? 40 : 0, 36, 2.28f, SILVER);
        label(font, m, title, large ? -84 : -80, large ? 6 : 0, large ? 146 : 126, large ? 4.4f : 3.3f, color);
        label(font, m, hint, 132, large ? 8 : 0, 224, large ? 2.98f : 2.6f, busy ? VIOLET : PALE);
        if (large) {
            label(font, m, tr("ring"), -140, -43, 126, 2.3f, PALE);
        }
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

    private static String value(int row, int cell) {
        if (panel == MODE_SETTINGS) return switch (row) {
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
        if (panel == MODE_COMMAND) return tr("back");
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

    private static void panelText(Minecraft mc, Matrix4f m, int row) {
        boolean editing = mc.screen instanceof ShanhaiHoloCommandScreen;
        Font font = mc.font;
        boolean targeted = row == hoverRow;
        if (panel == MODE_COMMAND && row == COMMAND_INPUT_ROW) {
            boolean placeholder = !editing && inputIsPlaceholder();
            String text = placeholder ? tr("prompt") : ShanhaiHoloMenuInput.commandView();
            boolean detail = armed || targeted || editing;
            label(font, m, text, 0, 9.5f, 510, 2.6f, placeholder ? PALE : SILVER);
            if (detail) {
                String hint = guide();
                if (armed && (hint == null || hint.isBlank())) hint = tr("armed");
                label(font, m, hint, 0, -13, 510, 2.02f, armed ? AMBER : PALE);
            }
            return;
        }
        if (fullRow(panel, row)) {
            label(font, m, value(row, 0), -173, 0, 155, 3, SILVER);
            if (targeted || panel == MODE_SETTINGS && row == SETTINGS_BACK_ROW && hoverRow < SETTINGS_ADV_ROW) {
                label(font, m, guide(), 93, 0, 319, 2.42f, PALE);
            }
            return;
        }
        boolean nav = panel == MODE_ADVANCED && row == ADV_NAV_ROW;
        for (int c = 0; c < CELLS; c++) {
            boolean chosen = selected(panel, row, c);
            boolean clickable = clickable(panel, row, c);
            boolean enabled = clickable && ShanhaiHoloMenuInput.actionEnabled(panel, row, c);
            boolean limit = clickable && !enabled;
            float x = cellLeftBu(c) + CELL_W_BU * .5f + (chosen ? 8 : limit ? 6 : 0);
            int ink = chosen || enabled || (!clickable && c == ADV_CELL_VALUE) ? SILVER : PALE;
            label(font, m, value(row, c), x, nav ? 10 : 0,
                    chosen ? 90 : limit ? 94 : 106, nav ? 2.4f : 2.92f, ink);
        }
        if (nav) {
            label(font, m, group, -174, -13, 172, 2.1f, PALE);
            label(font, m, guide(), 82, -13, 339, 2.1f, PALE);
        }
    }

    private static float phase(float f) {
        return f - (float) Math.floor(f);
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
