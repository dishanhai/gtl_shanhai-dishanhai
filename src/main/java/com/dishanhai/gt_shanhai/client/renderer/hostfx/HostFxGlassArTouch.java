package com.dishanhai.gt_shanhai.client.renderer.hostfx;

// Author: dishanhai
import java.util.List;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts;
import com.dishanhai.gt_shanhai.config.GuixuClientConfig.MonitorLayout;
import static com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGlassArModel.*;
import static com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGlassArPanel.*;
import static com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGlassArPanel.px;

/** 山海：AR 分頁狀態、觸控座標與按鈕圖元；不依賴世界或輸入裝置。 */
final class HostFxGlassArTouch {
    private HostFxGlassArTouch() {}

    static final class Press {
        private boolean held;
        boolean begin() {
            if (held) return false;
            held = true;
            return true;
        }
        void release() { held = false; }
    }

    static final class Pages {
        private boolean locked;
        private int selected;
        private long offset;
        private long cycleMillis = MODLIST_PAGE_MILLIS;
        private long holdSince = Long.MIN_VALUE;
        private long delay;

        boolean locked() { return locked; }

        int page(long now, int count) {
            count = Math.max(1, count);
            if (locked) return selected = Math.min(selected, count - 1);
            return (int) Math.floorMod(bucket(now) + offset, (long) count);
        }

        private long bucket(long now) {
            return Math.floorDiv((holdSince == Long.MIN_VALUE ? now : holdSince) - delay, cycleMillis);
        }

        long remainingMillis(long now) {
            return cycleMillis - Math.floorMod((holdSince == Long.MIN_VALUE ? now : holdSince) - delay, cycleMillis);
        }

        void cycleMillis(long millis, long now, int count) {
            if (cycleMillis == millis) return;
            int current = page(now, count);
            cycleMillis = millis;
            offset = current - bucket(now);
        }

        void pause(boolean pause, long now) {
            if (pause && holdSince == Long.MIN_VALUE) holdSince = now;
            else if (!pause && holdSince != Long.MIN_VALUE) {
                delay += now - holdSince;
                holdSince = Long.MIN_VALUE;
            }
        }

        void toggle(long now, int count) {
            selected = page(now, count);
            locked = !locked;
            if (!locked) offset = selected - bucket(now);
        }

        void step(int delta, long now, int count) {
            selected = Math.floorMod(page(now, count) + delta, Math.max(1, count));
            locked = true;
        }

        void startAtOverview(long now) {
            delay = now;
        }
    }

    record Hit(double distance, float u, float v) {}

    /** 射線為單位向量；反面沿相反牆邊起算，與字形矩陣一致。 */
    static Hit raycast(double x, double y, double z, double dx, double dy, double dz, double reach) {
        return raycast(x, y, z, dx, dy, dz, reach, MonitorLayout.WIDE);
    }

    static Hit raycast(double x, double y, double z, double dx, double dy, double dz, double reach, MonitorLayout layout) {
        if (!Double.isFinite(x + y + z + dx + dy + dz + reach) || Math.abs(dx) < 1.0e-7) return null;
        int face = visibleTextFace((float) x);
        double distance = (textPlaneX(face) - x) / dx;
        if (distance < 0 || distance > reach) return null;
        float wallU = (float) (face == 0 ? WALL_Z1 - z - dz * distance : z + dz * distance - WALL_Z0);
        float u = (wallU - viewportInsetU(layout)) / layout.widthScale;
        float v = ((float) (WALL_Y1 - y - dy * distance) - viewportInsetV(layout)) / layout.heightScale;
        return u >= 0 && u <= WALL_W && v >= 0 && v <= WALL_H ? new Hit(distance, u, v) : null;
    }

    static Zone button(int section, int action) {
        float u = section == 0 ? ZONE_PHYS.u : ZONE_MODLIST.u;
        return new Zone("AR touch", u + action * 1.8F, 3.66F, 1.70F, 0.28F);
    }

    static int buttonAt(float u, float v) {
        for (int section = 0; section < 2; section++) {
            for (int action = 0; action < 3; action++) {
                if (button(section, action).contains(u, v, 0)) return section * 3 + action;
            }
        }
        return -1;
    }

    static int sectionAt(float u, float v) {
        int button = buttonAt(u, v);
        if (button >= 0) return button / 3;
        if (ZONE_MODLIST.contains(u, v, 0)) return 1;
        if (ZONE_PHYS.contains(u, v, 0) || ZONE_FIG_TOP.contains(u, v, 0)
                || ZONE_FIG_SIDE.contains(u, v, 0) || ZONE_FIG_HOLE.contains(u, v, 0)) return 0;
        return -1;
    }

    static int modulePageCount(State state) {
        return Math.max(1, ((state.moduleSlots == null ? 0 : state.moduleSlots.length) + MODLIST_ROWS - 1) / MODLIST_ROWS);
    }

    static void build(State state, List<Prim> prims, List<Txt> texts) {
        for (int section = 0; section < 2; section++) {
            Pages pages = section == 0 ? state.infoPages : state.modulePages;
            int zone = section == 0 ? Z_PHYS : Z_MODLIST;
            for (int action = 0; action < 3; action++) {
                Zone button = button(section, action);
                int index = section * 3 + action;
                rect(prims, zone, "touch.button", BLEND_ALPHA,
                        state.hoverButton == index ? 0x80417486 : 0x40214656,
                        px(button.u), px(button.v), px(button.u1()), px(button.v1()));
                String label = switch (action) {
                    case 0 -> "< 上一页";
                    case 1 -> pages.locked() ? "已锁定 · 解锁" : "自动 · 锁定";
                    default -> "下一页 >";
                };
                texts.add(new Txt(zone, 150 + action, px(button.u + 0.06F), px(button.v + 0.05F),
                        label, pages.locked() && action == 1 ? C_WARN : C_HEAD));
            }
        }
    }

    static final int REFRESH = 6;
    static final int OPEN_TERMINAL = 7;
    private static final Zone REFRESH_BUTTON = new Zone("refresh", 9.2F, 3.66F, 1.7F, .28F);
    private static final Zone TERMINAL_BUTTON = new Zone("terminal", 18.4F, 3.66F, 2.7F, .28F);

    static int monitorButtonAt(float u, float v, boolean production) {
        if (REFRESH_BUTTON.contains(u, v, 0)) return REFRESH;
        if (TERMINAL_BUTTON.contains(u, v, 0)) return OPEN_TERMINAL;
        int button = buttonAt(u, v);
        return button >= 3 && !production ? -1 : button;
    }

    static void buildControls(State state, List<Prim> prims, List<Txt> texts, int section) {
        var pages = section == 0 ? state.infoPages : state.modulePages;
        int zone = section == 0 ? Z_PHYS : Z_MODLIST;
        for (int action = 0; action < 3; action++) {
            String label = switch (action) {
                case 0 -> "previous";
                case 1 -> pages.locked() ? "unlock" : "lock";
                default -> "next";
            };
            control(state, prims, texts, button(section, action), zone, section * 3 + action, label);
        }
        if (section == 0) {
            control(state, prims, texts, REFRESH_BUTTON, zone, REFRESH, "refresh");
            control(state, prims, texts, TERMINAL_BUTTON, zone, OPEN_TERMINAL, "terminal");
        }
    }

    private static void control(State state, List<Prim> shapes, List<Txt> text, Zone box, int zone, int id, String key) {
        rect(shapes, zone, "monitor.control", BLEND_ALPHA,
                state.hoverButton == id ? 0xe0354b5e : 0xc0142333,
                px(box.u), px(box.v), px(box.u1()), px(box.v1()));
        String label = GuixuArchiveReadouts.text("industrial.control." + key).getString();
        text.add(new Txt(zone, 150 + id, px(box.u) + 4, px(box.v) + 3,
                HostFxGlassArModules.fitText(state, label, px(box.w) - 8), C_HEAD));
    }
}
