package com.dishanhai.gt_shanhai.client.holo;

import com.dishanhai.gt_shanhai.common.holo.ShanhaiHoloMenuBoards;

/** 反解渲染器的 锚点 · Y(框) · 平移(板) · Y(板) · X(板) · 缩放；只取朝向眼睛的板面。 */
public final class ShanhaiHoloMenuHitTest {

    private ShanhaiHoloMenuHitTest() {}

    /** 一次命中。 */
    public record Hit(int index, double distance, float localX, float localY) {}

    /** 最远锚点 8 格，另容纳该距离下倾斜面板的外侧角。 */
    public static final double MAX_DISTANCE_BLOCKS = 9.5;

    /** 自检的容差（格）。射线是 float 链算出来的，取 1e-3 已经很紧。 */
    private static final double TOL = 1.0e-3;

    /**
     * 打一条射线，返回<b>最近的</b>那块板。
     *
     * @param layout      排布档（{@code ring} / {@code row} / {@code column}）
     * @param distance    运行期距离（格）；环绕档会走 {@code ringRadius} 的下限
     * @param anchorX/Y/Z 全息中心的世界坐标（= {@code ShanhaiHoloMenuState.position()}）
     * @param frameYawDeg 全息本体的框偏航（= {@code ShanhaiHoloMenuState.frameYaw()}）
     * @param ox/oy/oz    射线起点（世界坐标）
     * @param dx/dy/dz    射线方向（不必是单位向量，内部会归一）
     * @return 命中；{@code null} = 没打到任何板
     */
    public static Hit raycast(String layout, float distance,
                              double anchorX, double anchorY, double anchorZ, float frameYawDeg,
                              double ox, double oy, double oz,
                              double dx, double dy, double dz) {
        return raycastRows(ShanhaiHoloMenuLayout.boardsOf(layout, distance),
                anchorX, anchorY, anchorZ, frameYawDeg, ox, oy, oz, dx, dy, dz);
    }

    /**
     * 同上，但返回<b>所有</b>被这条射线穿过的板（按距离从近到远）。
     *
     * <p>它存在的理由：默认档（环绕档）里五块板互不遮挡，所以"最近的那块"就是把答案；
     * 而旧两档（甲案对照）的板间距只有 {@link ShanhaiHoloMenuTuning#BOARD_PITCH_BLOCKS} ≈ 0.45 格、
     * 板宽却是 {@link ShanhaiHoloMenuTuning#TOTAL_WIDTH_BLOCKS} = 2.3 格 ⇒ <b>板本身互相穿插</b>，
     * 一条射线穿过两三块板是几何事实。这时候"为什么打到了 3 号"只能靠这张全表回答
     * —— 否则那会变成一条查不动的现象。
     */
    public static java.util.List<Hit> allHits(String layout, float distance,
                                              double anchorX, double anchorY, double anchorZ,
                                              float frameYawDeg,
                                              double ox, double oy, double oz,
                                              double dx, double dy, double dz) {
        return allHitsFor(ShanhaiHoloMenuLayout.boardsOf(layout, distance),
                anchorX, anchorY, anchorZ, frameYawDeg, ox, oy, oz, dx, dy, dz);
    }

    /**
     * 🆕 2026-10-06：<b>板表由参数给</b>的那一版 —— 全息面板（设置 / 命令）就是靠它复用的。
     *
     * <p>面板那一列行的位姿由 {@link ShanhaiHoloMenuLayout#panelRows()} 给出，与菜单板走的是
     * <b>同一套</b>"锚点 → 框偏航 → 板自转 → 缩尺"链，所以本方法<b>一行数学都没改</b>，
     * 只是把"板从哪来"从写死的 {@code boardsOf(layout,…)} 换成调用方给的数组。
     *
     * @param boards 参与求交的板（长度任意，>= 1）
     */
    public static java.util.List<Hit> allHitsFor(ShanhaiHoloMenuLayout.Board[] boards,
                                                 double anchorX, double anchorY, double anchorZ,
                                                 float frameYawDeg,
                                                 double ox, double oy, double oz,
                                                 double dx, double dy, double dz) {
        var out = new java.util.ArrayList<Hit>();
        trace(boards, anchorX, anchorY, anchorZ, frameYawDeg, ox, oy, oz, dx, dy, dz, out);
        out.sort(java.util.Comparator.comparingDouble(Hit::distance));
        return out;
    }

    public static Hit raycastRows(ShanhaiHoloMenuLayout.Board[] rows,
                                  double anchorX, double anchorY, double anchorZ, float frameYawDeg,
                                  double ox, double oy, double oz,
                                  double dx, double dy, double dz) {
        return trace(rows, anchorX, anchorY, anchorZ, frameYawDeg, ox, oy, oz, dx, dy, dz, null);
    }

    /** 日常悬停只取最近点，不必为每块板分配旋转数组、列表或排序。 */
    private static Hit trace(ShanhaiHoloMenuLayout.Board[] boards,
                             double ax, double ay, double az, float frameYawDeg,
                             double ox, double oy, double oz, double dx, double dy, double dz,
                             java.util.List<Hit> all) {
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (boards == null || !(len > 0) || !Double.isFinite(len)) return null;
        double angle = Math.toRadians(frameYawDeg);
        double c = Math.cos(angle), s = Math.sin(angle);
        double x = (ox - ax) * c - (oz - az) * s, y = oy - ay, z = (ox - ax) * s + (oz - az) * c;
        double u = (dx * c - dz * s) / len, v = dy / len, w = (dx * s + dz * c) / len;
        Hit nearest = null;
        for (var b : boards) {
            double scale = ShanhaiHoloMenuTuning.BLOCKS_PER_BU * b.scale();
            if (!(scale > 0)) continue;
            double ry = Math.toRadians(b.rotY()), rx = Math.toRadians(b.rotX());
            double cy = Math.cos(ry), sy = Math.sin(ry), cx = Math.cos(rx), sx = Math.sin(rx);
            double px = x - b.x(), py = y - b.y(), pz = z - b.z();
            double zY = px * sy + pz * cy, wY = u * sy + w * cy;
            double localZ = (zY * cx - py * sx) / scale;
            double localDz = (wY * cx - v * sx) / scale;
            double t = -localZ / localDz;
            if (t > MAX_DISTANCE_BLOCKS || (all == null && nearest != null && t >= nearest.distance())
                    || !com.dishanhai.sh_better_ui.kernel.api.interaction.WorldInteractionGate
                    .visible(t, Double.POSITIVE_INFINITY, localZ, localDz)) continue;
            double hx = ((px + t * u) * cy - (pz + t * w) * sy) / scale;
            double hy = ((py + t * v) * cx + (zY + t * wY) * sx) / scale;
            if (Math.abs(hx) > b.widthBu() * .5 || Math.abs(hy) > b.heightBu() * .5) continue;
            Hit hit = new Hit(b.index(), t, (float) hx, (float) hy);
            if (all != null) all.add(hit);
            if (nearest == null || t < nearest.distance()) nearest = hit;
        }
        return nearest;
    }

    // ------------------------------------------------------------------ 自检

    /** 自检结果。 */
    public record Report(int pass, int total, String bad) {
        public boolean ok() {
            return bad == null;
        }
    }

    /**
     * <b>Minecraft 自己的视线向量公式</b>（{@code Vec3.directionFromRotation} 逐字转写）。
     * <p>🔴 抄它而不是自己推一个：自检的"射线"必须是<b>游戏真的会发出的那条</b>，
     * 否则测的是"我的公式和我另一个公式一致"。
     * <p>展开后（{@code pitch=0}）就是 {@code (-sin yaw, 0, cos yaw)}。
     */
    public static double[] lookVector(float pitchDeg, float yawDeg) {
        final float rad = (float) Math.PI / 180.0f;
        final double f = Math.cos(-yawDeg * rad - (float) Math.PI);
        final double f1 = Math.sin(-yawDeg * rad - (float) Math.PI);
        final double f2 = -Math.cos(-pitchDeg * rad);
        final double f3 = Math.sin(-pitchDeg * rad);
        return new double[]{f1 * f2, f3, f * f2};
    }

    /**
     * 自检（离线可跑）。
     *
     * <p>判据里 <b>4 组是负对照</b>：
     * <pre>
     *   N1 相邻两块板【正中间】的方向必须一块都打不到（36°）
     *   N2 抬头 45° 必须打不到
     *   N3 朝反方向（+180°）必须打不到
     *   N4 同一个方向、把锚点挪出去 100 格 ⇒ 必须打不到（证明真的在用锚点，而不是退化成别的式子）
     * </pre>
     */
    public static Report selfTest() {
        final StringBuilder bad = new StringBuilder();
        final int[] n = {0, 0};

        final double eyeX = 10.0;
        final double eyeY = 65.62;
        final double eyeZ = -3.0;
        // 环绕档：圆心 = 玩家本人（x/z 就是眼睛的 x/z），高度 = 眼睛 − 0.10
        final double anchorY = eyeY + ShanhaiHoloMenuTuning.HEIGHT_OFFSET_FROM_EYE;
        final float dist = ShanhaiHoloMenuTuning.DISTANCE_BLOCKS;

        // 0) 手写的锚点必须与几何核给出的逐位相同（否则下面全是用自己的约定验自己）
        final double[] c = ShanhaiHoloMenuLayout.centerOf("ring", eyeX, eyeY, eyeZ, 0.0f, dist);
        if (!near(c[0], eyeX, TOL) || !near(c[1], anchorY, TOL) || !near(c[2], eyeZ, TOL)) {
            n[1]++;
            bad.append(" 锚点与几何核不一致：centerOf=").append(c[0]).append('/').append(c[1])
                    .append('/').append(c[2]).append(';');
        } else {
            n[0]++;
            n[1]++;
        }
        if (ShanhaiHoloMenuLayout.frameYawOf("ring", 123.0f) == 0.0f) {
            n[0]++;
            n[1]++;
        } else {
            n[1]++;
            bad.append(" 环绕档框偏航不是 0（转头会带着整块转，射线就对不上了）;");
        }

        // 1) 环绕档：朝向第 i 块板的方位角时，必须命中第 i 块
        final int[] seen = new int[ShanhaiHoloMenuTuning.BOARD_COUNT];
        for (int i = 0; i < ShanhaiHoloMenuTuning.BOARD_COUNT; i++) {
            final float yaw = ShanhaiHoloMenuTuning.RING_BASE_YAW_DEG
                    + i * ShanhaiHoloMenuTuning.RING_STEP_DEG;
            final double[] d = lookVector(0.0f, yaw);
            final Hit hit = raycast("ring", dist, eyeX, anchorY, eyeZ, 0.0f,
                    eyeX, eyeY, eyeZ, d[0], d[1], d[2]);
            n[1]++;
            if (hit != null && hit.index() == i) {
                n[0]++;
                seen[i] = 1;
            } else {
                bad.append(" 环绕档 yaw=").append(yaw).append(" 应当命中第 ")
                        .append(board(i)).append(" 格，实际=")
                        .append(hit == null ? "没打到" : ("idx=" + hit.index())).append(';');
            }
            // 距离必须 ≈ 环绕半径（证明打在板上，而不是打在一个极远的平面上）
            n[1]++;
            if (hit != null && near(hit.distance(), ShanhaiHoloMenuLayout.ringRadius(dist), 0.05)) {
                n[0]++;
            } else {
                bad.append(" 第 ").append(board(i))
                        .append(" 格命中距离不对=").append(hit == null ? "n/a" : hit.distance())
                        .append(';');
            }
        }
        // 2) 五条射线必须命中五块【不同】的板（防"永远返回同一块"）
        int distinct = 0;
        for (int v : seen) {
            distinct += v;
        }
        n[1]++;
        if (distinct == ShanhaiHoloMenuTuning.BOARD_COUNT) {
            n[0]++;
        } else {
            bad.append(" 五条射线只命中了 ").append(distinct).append(" 块不同的板;");
        }

        // 横排、竖列的每一张都应能单独选中。不能再把板面相互穿插视为正常。
        for (String layout : new String[]{"column", "row"}) {
            final float pyaw = 47.0f;
            double[] cc = ShanhaiHoloMenuLayout.centerOf(layout, eyeX, eyeY, eyeZ, pyaw, dist);
            float fy = ShanhaiHoloMenuLayout.frameYawOf(layout, pyaw);
            for (var b : ShanhaiHoloMenuLayout.boardsOf(layout, dist)) {
                double[] p = ShanhaiHoloMenuLayout.worldPosOf(layout, pyaw, cc, b);
                var hits = allHits(layout, dist, cc[0], cc[1], cc[2], fy,
                        eyeX, eyeY, eyeZ, p[0] - eyeX, p[1] - eyeY, p[2] - eyeZ);
                n[1]++;
                if (hits.size() == 1 && hits.get(0).index() == b.index()) n[0]++;
                else bad.append(' ').append(layout).append(" 板心命中错误 idx=").append(b.index());
            }
        }

        // ---- N1：相邻两块的正中间（+36°）
        final double[] d1 = lookVector(0.0f, ShanhaiHoloMenuTuning.RING_BASE_YAW_DEG + 36.0f);
        count(bad, n, "N1 负对照没响(两块板正中间也打到了)",
                raycast("ring", dist, eyeX, anchorY, eyeZ, 0.0f,
                        eyeX, eyeY, eyeZ, d1[0], d1[1], d1[2]));

        // ---- N2：抬头 45°
        final double[] d2 = lookVector(45.0f, ShanhaiHoloMenuTuning.RING_BASE_YAW_DEG);
        count(bad, n, "N2 负对照没响(抬头 45° 也打到了)",
                raycast("ring", dist, eyeX, anchorY, eyeZ, 0.0f,
                        eyeX, eyeY, eyeZ, d2[0], d2[1], d2[2]));

        // ---- N3：反方向
        final double[] d3 = lookVector(0.0f, ShanhaiHoloMenuTuning.RING_BASE_YAW_DEG + 180.0f);
        count(bad, n, "N3 负对照没响(朝反方向也打到了)",
                raycast("ring", dist, eyeX, anchorY, eyeZ, 0.0f,
                        eyeX, eyeY, eyeZ, d3[0], d3[1], d3[2]));

        // ---- N4：同方向、锚点挪出去 100 格
        final double[] d4 = lookVector(0.0f, ShanhaiHoloMenuTuning.RING_BASE_YAW_DEG);
        count(bad, n, "N4 负对照没响(锚点挪走 100 格也打到了)",
                raycast("ring", dist, eyeX + 100.0, anchorY, eyeZ, 0.0f,
                        eyeX, eyeY, eyeZ, d4[0], d4[1], d4[2]));

        // ---- 与板表交叉：能打到 ≠ 能用（第 1 格是「未启用」）
        n[1]++;
        if (ShanhaiHoloMenuBoards.isEnabled(0)) {
            bad.append(" 交叉判据失败：第 1 格居然是可用的（本轮它应当是「未启用」）;");
        } else {
            n[0]++;
        }

        final String b = bad.length() == 0 ? null : bad.toString();
        return new Report(n[0], n[1], b);
    }

    /** 一行自检读数。 */
    public static String selfTestLine() {
        final Report r = selfTest();
        return "holo_hit_selftest " + r.pass() + "/" + r.total() + " PASS=" + r.ok()
                + (r.ok() ? "（含 4 组负对照：两板之间 / 抬头 / 反方向 / 锚点挪走）"
                : (" FAILED:" + r.bad()));
    }

    /** 负对照那一格：必须"没打到"。 */
    private static void count(StringBuilder bad, int[] n, String what, Hit hit) {
        n[1]++;
        if (hit == null) {
            n[0]++;
        } else {
            bad.append(' ').append(what).append("：打到了 idx=").append(hit.index())
                    .append(" dist=").append(hit.distance()).append(';');
        }
    }

    private static boolean near(double a, double b, double tol) {
        return Math.abs(a - b) <= tol;
    }

    /** 把 0 基下标写成 1 基（人话口径），只在日志/错误文本里用。 */
    private static int board(int index) {
        return index + 1;
    }
}
