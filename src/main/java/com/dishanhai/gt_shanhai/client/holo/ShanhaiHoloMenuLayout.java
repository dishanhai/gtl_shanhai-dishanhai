package com.dishanhai.gt_shanhai.client.holo;

import static com.dishanhai.gt_shanhai.client.holo.ShanhaiHoloMenuTuning.*;

import java.util.Locale;

/**
 * Body space: right, up, toward the viewer. The renderer, the clipping volume and the
 * picking ray read the very same board. A row is a fan of narrow instruments, not five
 * overlapping copies of the long column plate. The ring stays fixed in world yaw.
 */
public final class ShanhaiHoloMenuLayout {
    private ShanhaiHoloMenuLayout() {}

    public record Board(int index, float x, float y, float z, float rotX, float rotY, float scale,
                        float widthBu, float heightBu) {
        public Board(int index, float x, float y, float z, float rotX, float rotY, float scale) {
            this(index, x, y, z, rotX, rotY, scale, BOARD_WIDTH_BU, BOARD_HEIGHT_BU);
        }
    }

    // The render and input thread share one immutable set per active shape, not one per pass.
    private static Board[] arc, ring, panel;
    private static boolean arcRow;
    private static float radius, ringDistance, panelDistance;
    private static int panelShape;
    private static Board[] fittedSource, fitted;

    private static float sizeAt(float distance) {
        return distance / DISTANCE_BLOCKS * Math.max(.86f, Math.min(1.04f, 1 + .03f * (DISTANCE_BLOCKS - distance)));
    }

    public static Board of(int index, boolean row) {
        return of(index, row, row ? ARC_STEP_DEG : COLUMN_STEP_DEG, ARC_RADIUS);
    }

    public static Board of(int index, boolean row, float arcStepDeg, float arcRadius) {
        if (index < 0 || index >= BOARD_COUNT) throw new IllegalArgumentException("board index " + index);
        float phi = ((BOARD_COUNT - 1) * .5f - index) * arcStepDeg;
        double angle = Math.toRadians(phi);
        float offset = arcRadius * (float) Math.sin(angle);
        float depth = arcRadius * (1 - (float) Math.cos(angle));
        float scale = BOARD_SCALE[index] * sizeAt(arcRadius);
        return row
                ? new Board(index, -offset, 0, depth, 0, phi, scale, ROW_WIDTH_BU, ROW_HEIGHT_BU)
                : new Board(index, 0, offset, depth, phi, 0, scale, BOARD_WIDTH_BU, COLUMN_HEIGHT_BU);
    }

    public static Board[] all(boolean row) {
        return boardsOf(row ? "row" : "column", ARC_RADIUS);
    }

    public static Board[] panelRows() {
        return panelRows(DISTANCE_BLOCKS);
    }

    public static Board[] panelRows(float distance) {
        return panelRows(distance, ShanhaiHoloMenuPanel.MODE_SETTINGS, BOARD_COUNT);
    }

    /** Row IDs are also input IDs. A short page moves the footer, never the action it represents. */
    static Board[] panelRows(float distance, int mode, int visible) {
        boolean command = mode == ShanhaiHoloMenuPanel.MODE_COMMAND;
        int shape = command ? -1 : visible;
        if (panel != null && panelDistance == distance && shape == panelShape) return panel;
        panelDistance = distance;
        panelShape = shape;
        float scale = panelScale(distance);
        panel = new Board[BOARD_COUNT];
        for (int i = 0; i < panel.length; i++) {
            boolean footer = i == ShanhaiHoloMenuPanel.ADV_NAV_ROW;
            int row = footer ? visible - 1 : i;
            boolean present = row < visible - 1 || footer;
            float y = ((visible - 1) * .5f - row) * PANEL_ROW_PITCH_BLOCKS;
            float height = BOARD_HEIGHT_BU;
            if (command) {
                boolean input = i == ShanhaiHoloMenuPanel.COMMAND_INPUT_ROW;
                present = input || i == ShanhaiHoloMenuPanel.COMMAND_BACK_ROW;
                height = input ? 262 : BOARD_HEIGHT_BU;
                y = (input ? 40 : -140) * BLOCKS_PER_BU;
            }
            // A hidden row has no hit surface, even if it shares the footer's world position.
            panel[i] = new Board(i, 0, y * scale, 0, 0, 0, present ? scale : 0, BOARD_WIDTH_BU, height);
        }
        return panel;
    }

    /**
     * A 320-wide GUI can devote its first 102 units to the player HUD. Tuck the fan to
     * the right and tighten the arcs instead of masking that HUD or moving just the labels.
     * Never change the fixed world azimuth of the surround ring.
     */
    static Board[] fit(Board[] source, float distance, int guiWidth, int guiHeight) {
        if (guiWidth > 432 || guiWidth * 3 >= guiHeight * 5 || source[0].heightBu() == RING_HEIGHT_BU) {
            return source;
        }
        if (source == fittedSource) return fitted;
        fittedSource = source;
        fitted = new Board[source.length];
        for (Board b : source) {
            if (b.widthBu() == ROW_WIDTH_BU) {
                // -11° centres the primary (recipe) entry, not the inactive middle bay.
                float phi = b.rotY() * .73f - 11;
                double rad = Math.toRadians(phi);
                fitted[b.index()] = new Board(b.index(), (float) (-distance * Math.sin(rad)), 0,
                        (float) (distance * (1 - Math.cos(rad))), 0, phi, b.scale() * .73f,
                        b.widthBu(), b.heightBu());
            } else {
                float k = b.heightBu() == COLUMN_HEIGHT_BU ? .95f : .81f;
                fitted[b.index()] = new Board(b.index(), .137f * distance, b.y() * k, b.z() * k, b.rotX(),
                        b.rotY(), b.scale() * k, b.widthBu(), b.heightBu());
            }
        }
        return fitted;
    }

    static float panelScale(float distance) {
        return PANEL_MAGNIFICATION * sizeAt(distance);
    }

    public static float panelTotalHeightBlocks() {
        return ((BOARD_COUNT - 1) * PANEL_ROW_PITCH_BLOCKS + 2 * BOARD_HALF_HEIGHT_BLOCKS)
                * panelScale(DISTANCE_BLOCKS);
    }

    public static Board ringBoard(int index, float radius) {
        if (index < 0 || index >= BOARD_COUNT) throw new IllegalArgumentException("board index " + index);
        float a = RING_BASE_YAW_DEG + index * RING_STEP_DEG;
        double rad = Math.toRadians(a);
        return new Board(index, (float) (-radius * Math.sin(rad)), 0, (float) (radius * Math.cos(rad)),
                0, 180 - a, BOARD_SCALE[index] * sizeAt(radius), BOARD_WIDTH_BU, RING_HEIGHT_BU);
    }

    public static Board[] ringAll(float radius) {
        if (ring == null || ringDistance != radius) {
            ringDistance = radius;
            ring = new Board[BOARD_COUNT];
            for (int i = 0; i < ring.length; i++) ring[i] = ringBoard(i, radius);
        }
        return ring;
    }

    public static float ringBoardWorldYaw(int index) {
        return wrap180(180.0f + RING_BASE_YAW_DEG
                + index * RING_STEP_DEG);
    }

    // ================================================================== 全息本体的落地位姿

    public static String layoutName(String layout) {
        if (layout == null) {
            return "ring";
        }
        final String s = layout.toLowerCase(Locale.ROOT);
        if (s.equals("row") || s.equals("column")) {
            return s;
        }
        return "ring";
    }

    public static float frameYawOf(String layout, float playerYawDeg) {
        return layoutName(layout).equals("ring") ? 0.0f : 180.0f - playerYawDeg;
    }

    public static double[] centerOf(String layout, double eyeX, double eyeY, double eyeZ,
                                    float playerYawDeg, float distance) {
        if (layoutName(layout).equals("ring")) {
            return new double[]{eyeX, eyeY + HEIGHT_OFFSET_FROM_EYE, eyeZ};
        }
        final double rad = Math.toRadians(playerYawDeg);
        // 水平前进方向（与 Vec3.directionFromRotation 的水平分量一致）
        return new double[]{eyeX + (-Math.sin(rad)) * distance,
                eyeY + HEIGHT_OFFSET_FROM_EYE,
                eyeZ + Math.cos(rad) * distance};
    }

    public static float ringRadius(float distance) {
        return Math.max(distance, RING_MIN_RADIUS_BLOCKS);
    }

    public static Board[] boardsOf(String layout, float distance) {
        String l = layoutName(layout);
        if (l.equals("ring")) return ringAll(ringRadius(distance));
        boolean horizontal = l.equals("row");
        if (arc == null || horizontal != arcRow || radius != distance) {
            arcRow = horizontal;
            radius = distance;
            arc = new Board[BOARD_COUNT];
            for (int i = 0; i < arc.length; i++) {
                arc[i] = of(i, horizontal, horizontal ? ARC_STEP_DEG : COLUMN_STEP_DEG, distance);
            }
        }
        return arc;
    }

    public static double[] worldPosOf(String layout, float playerYawDeg, double[] center, Board b) {
        final float frameYaw = frameYawOf(layout, playerYawDeg);
        final double rad = Math.toRadians(frameYaw);
        // Rot_Y(frameYaw)·(x,0,z) = ( x·cos + z·sin , 0 , -x·sin + z·cos )
        final double wx = b.x() * Math.cos(rad) + b.z() * Math.sin(rad);
        final double wz = -b.x() * Math.sin(rad) + b.z() * Math.cos(rad);
        return new double[]{center[0] + wx, center[1] + b.y(), center[2] + wz};
    }

    public static String dumpJson(String layout, double playerX, double playerY, double playerZ,
                                  double eyeHeight, float playerYawDeg, float distance) {
        final String l = layoutName(layout);
        final double eyeX = playerX;
        final double eyeY = playerY + eyeHeight;
        final double eyeZ = playerZ;
        final StringBuilder sb = new StringBuilder(1024);
        sb.append("{\"layout\":\"").append(l).append('"');
        sb.append(",\"player_yaw\":").append(f(playerYawDeg));
        sb.append(",\"player_pos\":[").append(f(playerX)).append(',').append(f(playerY)).append(',')
                .append(f(playerZ)).append(']');
        sb.append(",\"player_eye\":[").append(f(eyeX)).append(',').append(f(eyeY)).append(',')
                .append(f(eyeZ)).append(']');

        final double[] center = centerOf(l, eyeX, eyeY, eyeZ, playerYawDeg, distance);
        sb.append(",\"frame_yaw\":").append(f(frameYawOf(l, playerYawDeg)));
        sb.append(",\"hologram_center\":[").append(f(center[0])).append(',').append(f(center[1])).append(',')
                .append(f(center[2])).append(']');
        sb.append(",\"ring_radius\":").append(f(ringRadius(distance)));
        sb.append(",\"distance\":").append(f(distance));
        sb.append(",\"boards\":[");
        final Board[] boards = boardsOf(l, distance);
        for (int i = 0; i < boards.length; i++) {
            final Board b = boards[i];
            final double[] wp = worldPosOf(l, playerYawDeg, center, b);
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"index\":").append(i)
                    .append(",\"zh\":\"").append(LABEL_ZH[i]).append('"')
                    .append(",\"yaw\":").append(f(boardWorldYaw(l, i, playerYawDeg)))
                    .append(",\"pos\":[").append(f(wp[0])).append(',').append(f(wp[1])).append(',')
                    .append(f(wp[2])).append(']')
                    .append(",\"x\":").append(f(b.x()))
                    .append(",\"y\":").append(f(b.y()))
                    .append(",\"z\":").append(f(b.z()))
                    .append(",\"rotX\":").append(f(b.rotX()))
                    .append(",\"rotY\":").append(f(b.rotY()))
                    .append(",\"widthBu\":").append(f(b.widthBu())).append(",\"heightBu\":").append(f(b.heightBu()))
                    .append(",\"scale\":").append(f(b.scale()))
                    .append('}');
        }
        sb.append(']');
        sb.append(",\"checks\":").append(checksJson(l, eyeX, eyeY, eyeZ, playerYawDeg, distance));
        sb.append('}');
        return sb.toString();
    }

    public static float boardWorldYaw(String layout, int index, float playerYawDeg) {
        final String l = layoutName(layout);
        if (l.equals("ring")) {
            return ringBoardWorldYaw(index);
        }
        // 旧档：本体框转了 (180 − yaw)，板自身又绕 Y 转了 rotY ⇒ 世界偏航 = 两者之和
        final Board b = of(index, l.equals("row"));
        return wrap180(frameYawOf(l, playerYawDeg) + b.rotY());
    }

    public static String checksLine(String layout, double playerX, double playerY, double playerZ,
                                    double eyeHeight, float playerYawDeg, float distance) {
        final double eyeY = playerY + eyeHeight;
        final String base = poseSignature(layout, playerX, eyeY, playerZ, playerYawDeg, distance);
        final String turned = poseSignature(layout, playerX, eyeY, playerZ, playerYawDeg + 37.0f, distance);
        final boolean yawInvariant = base.equals(turned);
        return "yaw_invariance=" + yawInvariant
                + " pos_follow=" + posFollowOk(layout, playerX, eyeY, playerZ, playerYawDeg, distance)
                + " yaw_dependent=" + (!yawInvariant);
    }

    private static String checksJson(String layout, double eyeX, double eyeY, double eyeZ,
                                     float playerYawDeg, float distance) {
        final String base = poseSignature(layout, eyeX, eyeY, eyeZ, playerYawDeg, distance);
        final String turned = poseSignature(layout, eyeX, eyeY, eyeZ, playerYawDeg + 37.0f, distance);
        final String moved = poseSignature(layout, eyeX + 1.0, eyeY, eyeZ, playerYawDeg, distance);

        // ① 转头 ⇒ 板不动
        final boolean yawInvariant = base.equals(turned);
        // ② 走一格 ⇒ 每块板的世界坐标整块平移 (1,0,0)（见 posFollowOk）
        final boolean posFollow = posFollowOk(layout, eyeX, eyeY, eyeZ, playerYawDeg, distance);

        final StringBuilder sb = new StringBuilder(256);
        sb.append("{\"yaw_invariance\":").append(yawInvariant);
        sb.append(",\"pos_follow\":").append(posFollow);
        sb.append(",\"yaw_dependent\":").append(!yawInvariant);
        sb.append(",\"yaw_probe_deg\":").append(f(playerYawDeg + 37.0f));
        sb.append(",\"pose_sig_yaw_").append(f(playerYawDeg)).append("\":\"").append(esc(base)).append('"');
        sb.append(",\"pose_sig_yaw_").append(f(playerYawDeg + 37.0f)).append("\":\"").append(esc(turned)).append('"');
        sb.append(",\"pose_sig_moved_x_plus_1\":\"").append(esc(moved)).append('"');
        sb.append('}');
        return sb.toString();
    }

    public static boolean posFollowOk(String layout, double eyeX, double eyeY, double eyeZ,
                                      float playerYawDeg, float distance) {
        final String l = layoutName(layout);
        final double[] c0 = centerOf(l, eyeX, eyeY, eyeZ, playerYawDeg, distance);
        final double[] c1 = centerOf(l, eyeX + 1.0, eyeY, eyeZ, playerYawDeg, distance);
        final Board[] boards = boardsOf(l, distance);
        for (int i = 0; i < boards.length; i++) {
            final double[] p0 = worldPosOf(l, playerYawDeg, c0, boards[i]);
            final double[] p1 = worldPosOf(l, playerYawDeg, c1, boards[i]);
            if (Math.abs((p1[0] - p0[0]) - 1.0) > 1.0e-6
                    || Math.abs(p1[1] - p0[1]) > 1.0e-6
                    || Math.abs(p1[2] - p0[2]) > 1.0e-6) {
                return false;
            }
        }
        return true;
    }

    public static String poseSignature(String layout, double eyeX, double eyeY, double eyeZ,
                                       float playerYawDeg, float distance) {
        final String l = layoutName(layout);
        final double[] center = centerOf(l, eyeX, eyeY, eyeZ, playerYawDeg, distance);
        final Board[] boards = boardsOf(l, distance);
        final StringBuilder sb = new StringBuilder(256);
        for (int i = 0; i < boards.length; i++) {
            final double[] wp = worldPosOf(l, playerYawDeg, center, boards[i]);
            sb.append(i).append('|').append(f(boardWorldYaw(l, i, playerYawDeg))).append('|')
                    .append(f(wp[0])).append(',').append(f(wp[1])).append(',').append(f(wp[2])).append(';');
        }
        return sb.toString();
    }

    private static float wrap180(float deg) {
        float d = deg % 360.0f;
        if (d > 180.0f) {
            d -= 360.0f;
        } else if (d < -180.0f) {
            d += 360.0f;
        }
        return d;
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public static float arcError() {
        return arcError(ARC_RADIUS, ARC_RADIUS);
    }

    public static float arcError(float positionRadius, float checkRadius) {
        float worst = 0.0f;
        for (boolean row : new boolean[]{false, true}) {
            for (int i = 0; i < BOARD_COUNT; i++) {
                Board b = of(i, row, row ? ARC_STEP_DEG : COLUMN_STEP_DEG, positionRadius);
                // 圆心在 (0,0,-checkRadius)（列排与横排都一样：弧只在 Y-Z 或 X-Z 平面内弯曲）
                float dz = b.z() - checkRadius;
                float r = (float) Math.sqrt(b.x() * b.x() + b.y() * b.y() + dz * dz);
                worst = Math.max(worst, Math.abs(r - checkRadius));
            }
        }
        return worst;
    }

    public static String toJson(boolean row) {
        StringBuilder sb = new StringBuilder(512);
        sb.append("{\"layout\":\"").append(row ? "row" : "column").append("\",\"boards\":[");
        Board[] boards = all(row);
        for (int i = 0; i < boards.length; i++) {
            Board b = boards[i];
            if (i > 0) {
                sb.append(',');
            }
            sb.append("{\"index\":").append(b.index())
                    .append(",\"zh\":\"").append(LABEL_ZH[i]).append('"')
                    .append(",\"en\":\"").append(LABEL_EN[i]).append('"')
                    .append(",\"x\":").append(f(b.x()))
                    .append(",\"y\":").append(f(b.y()))
                    .append(",\"z\":").append(f(b.z()))
                    .append(",\"rotX\":").append(f(b.rotX()))
                    .append(",\"rotY\":").append(f(b.rotY()))
                    .append(",\"widthBu\":").append(f(b.widthBu())).append(",\"heightBu\":").append(f(b.heightBu()))
                    .append(",\"scale\":").append(f(b.scale()))
                    .append('}');
        }
        sb.append("]}");
        return sb.toString();
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.6f", v);
    }
}
