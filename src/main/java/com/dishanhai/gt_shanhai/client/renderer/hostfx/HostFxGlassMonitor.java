package com.dishanhai.gt_shanhai.client.renderer.hostfx;

import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuStatusDisplay;
import com.dishanhai.gt_shanhai.config.GuixuClientConfig.MonitorLayout;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

import static com.dishanhai.gt_shanhai.client.gui.guixu.GuixuIndustrialPalette.*;
import static com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGlassArModel.*;
import static com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGlassArPanel.*;
import static com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGlassArPanel.px;
import static com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text;
import static com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine.EXTRA_MOUNT_SLOT_COUNT;

/** Passive layout for the existing glass wall. The view through the center is drawn by the world. */
final class HostFxGlassMonitor {
    enum Page {
        OVERVIEW("overview"), OBSERVATION("observation"), PRODUCTION("production"),
        NETWORK("network"), DIAGNOSTICS("diagnostics");

        final String key;

        Page(String key) { this.key = key; }
    }

    enum Detail {
        FULL(1), SUMMARY(4), STATUS(10), HIDDEN(0);

        final int refreshTicks;

        Detail(int refreshTicks) { this.refreshTicks = refreshTicks; }
    }

    private static final Page[] PAGES = Page.values();
    static final int PAGE_COUNT = PAGES.length;
    private static final Zone LEFT = new Zone("status", 0.40F, 0.40F, 6.60F, 3.20F);
    private static final Zone RIGHT = new Zone("readings", 15F, 0.40F, 6.60F, 3.20F);

    private HostFxGlassMonitor() {}

    static Detail detail(Detail previous, double distance, double glyphPixels, int limit, boolean adaptive) {
        if (distance > limit + (previous == Detail.HIDDEN ? -0.5 : 0.5)) return Detail.HIDDEN;
        if (!adaptive) return Detail.FULL;
        if (distance < (previous == Detail.FULL ? 8.75 : 8) && glyphPixels >= (previous == Detail.FULL ? 8 : 10)) {
            return Detail.FULL;
        }
        return distance < (previous == Detail.STATUS ? 15 : 16.75) && glyphPixels >= (previous == Detail.STATUS ? 5 : 4)
                ? Detail.SUMMARY : Detail.STATUS;
    }

    static double distance(float[] local, int face) {
        return distance(local, face, MonitorLayout.WIDE);
    }

    static double distance(float[] local, int face, MonitorLayout layout) {
        double x = local[0] - textPlaneX(face);
        double y = local[1] - Math.clamp(local[1], WALL_Y0 + viewportInsetV(layout), WALL_Y1 - viewportInsetV(layout));
        double z = local[2] - Math.clamp(local[2], WALL_Z0 + viewportInsetU(layout), WALL_Z1 - viewportInsetU(layout));
        return Math.sqrt(x * x + y * y + z * z);
    }

    static Model build(State state, Detail detail, int pageIndex, boolean horizonVisible, boolean whiteHole,
                       String site, double opacity) {
        var page = PAGES[pageIndex];
        var shapes = new ArrayList<Prim>(48);
        var labels = new ArrayList<Txt>(24);
        var alert = GuixuStatusDisplay.alert(state.formed, state.status);
        int statusColor = alert == GuixuStatusDisplay.Alert.LOCKED || alert == GuixuStatusDisplay.Alert.UNSTABLE
                ? ERROR : alert != null ? WARNING : state.status.known() && state.status.activeModules() > 0 ? SUCCESS : TEXT;
        float heading = detail == Detail.STATUS ? 2.65F : 1.75F;
        float value = detail == Detail.STATUS ? 3.10F : 2.15F;
        panel(state, shapes, LEFT, Z_READ, opacity, statusColor);
        label(state, labels, LEFT, Z_READ, 0, 12, "industrial.monitor", INTERACTIVE, heading);
        label(state, labels, LEFT, Z_READ, 1, 41, state.formed ? "formed" : "unformed", SECONDARY, heading);
        line(state, labels, LEFT, Z_READ, 2, 69, GuixuStatusDisplay.operation(state.formed, state.status), statusColor, value);
        if (alert != null) line(state, labels, LEFT, Z_READ, 3, 103,
                GuixuStatusDisplay.diagnostic(alert, state.status), statusColor, heading);
        if (detail != Detail.STATUS) {
            label(state, labels, LEFT, Z_READ, 4, 134, "industrial.site", SECONDARY, 1.25F, site);
            if (detail == Detail.FULL) {
                label(state, labels, LEFT, Z_READ, 5, 148, "industrial.page", TEXT, 1,
                        text("industrial.page." + page.key), pageIndex + 1, PAGE_COUNT);
                HostFxGlassArTouch.buildControls(state, shapes, labels, 0);
            }
            if (page == Page.PRODUCTION && detail == Detail.FULL) {
                panel(state, shapes, ZONE_HOST, Z_HOST, opacity, INTERACTIVE);
                panel(state, shapes, ZONE_MODLIST, Z_MODLIST, opacity, ALLOY);
                productionDetails(state, shapes, labels);
                HostFxGlassArModules.build(state, shapes, labels);
                HostFxGlassArTouch.buildControls(state, shapes, labels, 1);
            } else {
                panel(state, shapes, RIGHT, Z_PHYS, opacity, HORIZON);
                label(state, labels, RIGHT, Z_PHYS, 0, 13, "industrial.page." + page.key, HORIZON, heading);
                switch (page) {
                    case OVERVIEW -> overview(state, labels);
                    case OBSERVATION -> observation(state, labels, horizonVisible, whiteHole);
                    case PRODUCTION -> production(state, labels);
                    case NETWORK -> network(state, shapes, labels);
                    case DIAGNOSTICS -> diagnostics(state, labels, alert);
                }
                if (detail == Detail.FULL) reticle(shapes);
            }
        }
        return new Model(shapes, labels, 0, 0, 0, state.holeRadiusBlocks,
                new double[0], 0, state.fxOn, state.textFace);
    }

    private static void overview(State state, List<Txt> lines) {
        var status = state.status;
        if (!status.known()) {
            reading(state, lines, 1, "synchronizing");
            return;
        }
        reading(state, lines, 1, "industrial.capacity", GuixuStatusDisplay.installed(status), number(state.maxModules));
        reading(state, lines, 2, "industrial.working", status.activeModules());
        reading(state, lines, 3, "industrial.consumption", rate(state.totalEuUsedPerTick));
        reading(state, lines, 4, "industrial.mounts", countOrDash(state.work.mounts()), EXTRA_MOUNT_SLOT_COUNT);
    }

    private static void observation(State state, List<Txt> lines, boolean horizonVisible, boolean whiteHole) {
        reading(state, lines, 1, horizonVisible
                ? (whiteHole ? "industrial.white_hole" : "industrial.black_hole") : "industrial.horizon_hidden");
        if (horizonVisible && !whiteHole) reading(state, lines, 2, "industrial.shadow_radius",
                GuixuArchiveReadouts.decimal(state.holeRadiusBlocks));
        var status = state.status;
        if (!status.known()) {
            reading(state, lines, 3, "synchronizing");
            return;
        }
        String field = switch (status.containment()) {
            case 0 -> "closed";
            case 1 -> "contained";
            case 2 -> "unstable";
            case 3 -> "hyperstable";
            default -> "absent";
        };
        reading(state, lines, 3, "field_state", text("field_state." + field));
        if (status.containment() > 0) reading(state, lines, 4, "stability",
                GuixuArchiveReadouts.decimal(status.stability()), 100);
    }

    private static void production(State state, List<Txt> lines) {
        reading(state, lines, 1, "industrial.thread_totals", countOrDash(state.work.running()), countOrDash(state.work.waiting()));
        reading(state, lines, 2, "industrial.parallel", countOrDash(state.work.parallel()));
        reading(state, lines, 3, "industrial.consumption", rate(state.totalEuUsedPerTick));
        reading(state, lines, 4, "industrial.generation", rate(state.totalEuGenPerTick));
    }

    private static void productionDetails(State state, List<Prim> shapes, List<Txt> lines) {
        var zone = ZONE_HOST;
        var work = state.work;
        var left = new Zone("production", zone.u, zone.v, 5.65F, zone.h);
        var right = new Zone("production power", zone.u + left.w, zone.v, zone.w - left.w, zone.h);
        label(state, lines, left, Z_HOST, 0, 5, "industrial.page.production", INTERACTIVE, 1.2F);
        label(state, lines, left, Z_HOST, 1, 19, "industrial.thread_totals", TEXT, 1,
                countOrDash(work.running()), countOrDash(work.waiting()));
        label(state, lines, left, Z_HOST, 2, 31, "industrial.parallel_batches", TEXT, 1,
                countOrDash(work.parallel()), countOrDash(work.batches()));
        if (!work.recipe().isEmpty()) label(state, lines, left, Z_HOST, 3, 44, "industrial.active_recipe",
                SECONDARY, 1, work.recipe());
        else if (work.running() == 0) label(state, lines, left, Z_HOST, 3, 44, "industrial.no_active_recipe", SECONDARY, 1);
        label(state, lines, right, Z_HOST, 4, 6, "industrial.consumption", TEXT, 1, rate(state.totalEuUsedPerTick));
        label(state, lines, right, Z_HOST, 5, 19, "industrial.generation", TEXT, 1, rate(state.totalEuGenPerTick));
        label(state, lines, right, Z_HOST, 6, 32, "industrial.completed", TEXT, 1, countOrDash(work.completed()));
        label(state, lines, right, Z_HOST, 7, 45, "industrial.progress", SECONDARY, 1, pctText(state.hostProgressPct));
        if (state.hostProgressPct >= 0) {
            bar(shapes, Z_HOST, "monitor.progress_back", "monitor.progress_fill",
                    px(right.u) + 13, px(zone.v) + 60, px(right.w) - 26, 3,
                    state.hostProgressPct, 12, C_BAR_BACK, INTERACTIVE);
        }
    }

    private static void network(State state, List<Prim> shapes, List<Txt> lines) {
        var status = state.status;
        if (!status.known()) {
            reading(state, lines, 1, "synchronizing");
            return;
        }
        reading(state, lines, 1, "industrial.local_and_working", status.localModules(), status.activeModules());
        reading(state, lines, 2, "industrial.remote", status.remoteModules(), link(status.engineLink()));
        reading(state, lines, 3, "industrial.echo", status.echoModules(), link(status.echoLink()));
        float y = 143, center = px(RIGHT.u) + 135;
        if (status.engineLink() == 2) rect(shapes, Z_PHYS, "monitor.remote", BLEND_ALPHA, INTERACTIVE, center - 64, y, center, y + 2);
        if (status.echoLink() == 2) rect(shapes, Z_PHYS, "monitor.echo", BLEND_ALPHA, HORIZON, center, y, center + 64, y + 2);
        rect(shapes, Z_PHYS, "monitor.core", BLEND_ALPHA, TEXT, center - 5, y - 4, center + 5, y + 6);
    }

    private static void diagnostics(State state, List<Txt> lines, GuixuStatusDisplay.Alert alert) {
        if (!state.status.known()) {
            reading(state, lines, 1, "synchronizing");
        } else if (alert != null) {
            line(state, lines, RIGHT, Z_PHYS, 1, 45, GuixuStatusDisplay.diagnostic(alert, state.status), WARNING, 1.5F);
            line(state, lines, RIGHT, Z_PHYS, 2, 67, GuixuStatusDisplay.guidance(alert), TEXT, 1.25F);
            label(state, lines, RIGHT, Z_PHYS, 3, 89, "industrial.affected", TEXT, 1.25F,
                    text(alert == GuixuStatusDisplay.Alert.LOCKED || alert == GuixuStatusDisplay.Alert.UNSTABLE
                            ? "class.containment" : "industrial.page.production"));
        } else {
            reading(state, lines, 1, "industrial.no_active_alert");
        }
        if (state.work.updatedTick() >= 0) label(state, lines, RIGHT, Z_PHYS, 5, 132,
                "industrial.updated_tick", SECONDARY, 1.2F, state.work.updatedTick());
    }

    private static Component link(int state) {
        return text(switch (state) {
            case 0 -> "link_state.unbound";
            case 1 -> "link_state.pending";
            case 2 -> "link_state.ready";
            default -> "operation.unknown";
        });
    }

    private static void reading(State state, List<Txt> lines, int row, String key, Object... args) {
        label(state, lines, RIGHT, Z_PHYS, row, 24 + row * 21, key, TEXT, 1.4F, args);
    }

    private static void label(State state, List<Txt> lines, Zone box, int zone, int row,
                              float y, String key, int color, float scale, Object... args) {
        line(state, lines, box, zone, row, y, text(key, args), color, scale);
    }

    private static void line(State state, List<Txt> lines, Zone box, int zone, int row,
                             float y, Component label, int color, float scale) {
        String fitted = HostFxGlassArModules.fitText(state, label.getString(), (px(box.w) - 26) / scale);
        lines.add(new Txt(zone, row, px(box.u) + 13, px(box.v) + y, fitted, color, scale));
    }

    private static void panel(State state, List<Prim> shapes, Zone box, int zone, double opacity, int accent) {
        float x1 = px(box.u), y1 = px(box.v), x2 = px(box.u1()), y2 = px(box.v1());
        if (state.arMask) rect(shapes, zone, "monitor.backing", BLEND_ALPHA,
                (int) (255 * opacity) << 24 | DEEP_SPACE & 0xffffff, x1, y1, x2, y2);
        rect(shapes, zone, "monitor.rule", BLEND_ALPHA, accent, x1, y1, x1 + 42, y1 + 2);
        rect(shapes, zone, "monitor.rule", BLEND_ALPHA, BORDER, x1 + 42, y1, x2, y1 + 1);
    }

    private static void reticle(List<Prim> shapes) {
        for (int side = 0; side < 2; side++) {
            float x = px(side == 0 ? LEFT.u1() + .25F : RIGHT.u - .25F);
            float inward = x + (side == 0 ? 15 : -15);
            for (int y : new int[]{34, 162}) {
                rect(shapes, Z_MASK, "monitor.sight", BLEND_ALPHA, 0x80557185,
                        Math.min(x, inward), y, Math.max(x, inward), y + 1);
            }
        }
    }

    private static String number(int value) { return value < 0 ? "—" : Integer.toString(value); }
    private static String rate(long value) { return value < 0 ? "—" : compactMagnitude(value); }
}
