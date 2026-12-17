package com.dishanhai.gt_shanhai.client.holo;

import com.dishanhai.gt_shanhai.common.holo.ShanhaiHoloMenuBoards;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

/** Board units (BU) are local to the projection. Rules and slot IDs stay with the common model. */
@OnlyIn(Dist.CLIENT)
public final class ShanhaiHoloMenuTuning {
    private ShanhaiHoloMenuTuning() {}

    public static final int BOARD_COUNT = ShanhaiHoloMenuBoards.BOARD_COUNT;
    public static final String[] LABEL_ZH = ShanhaiHoloMenuBoards.LABEL_ZH;
    public static final String[] LABEL_EN = ShanhaiHoloMenuBoards.LABEL_EN;
    public static final String[] LABEL_INDEX = {"01", "02", "03", "04", "05"};
    static final String[] TITLE_KEYS = {"board.locked", "board.recipe", "board.locked", "board.command", "board.settings"};
    public static final int HIGHLIGHT_INDEX = ShanhaiHoloMenuBoards.ENABLED_INDEX;

    public static final float BOARD_WIDTH_BU = 560.0f;
    public static final float BOARD_HEIGHT_BU = 62.0f;
    public static final float ROW_WIDTH_BU = 166.0f;
    public static final float ROW_HEIGHT_BU = 218.0f;
    public static final float COLUMN_HEIGHT_BU = 76.0f;
    public static final float RING_HEIGHT_BU = 136.0f;
    public static final float BOARD_HALF_WIDTH_BLOCKS = 1.15f;
    public static final float BLOCKS_PER_BU = 2.0f * BOARD_HALF_WIDTH_BLOCKS / BOARD_WIDTH_BU;
    public static final float BOARD_HALF_HEIGHT_BLOCKS = BOARD_HEIGHT_BU * BLOCKS_PER_BU * .5f;
    public static final float[] BOARD_SCALE = {.76f, 1f, .76f, 1f, 1f};
    public static final float DISTANCE_BLOCKS = 2.8f;
    public static final float HEIGHT_OFFSET_FROM_EYE = -0.10f;
    public static final float EYE_HEIGHT_BLOCKS = 1.62f;
    public static final float CENTER_HEIGHT_ABOVE_GROUND = EYE_HEIGHT_BLOCKS + HEIGHT_OFFSET_FROM_EYE;
    public static final float PANEL_ROW_PITCH_BLOCKS = .314f;
    public static final float PANEL_MAGNIFICATION = 1.32f;
    // Radial construction: panel normals face the eye. Arc step exceeds the actual angular width.
    public static final float ARC_STEP_DEG = 15.5f;
    public static final float COLUMN_STEP_DEG = 8.3f;
    public static final float ARC_RADIUS = DISTANCE_BLOCKS;
    public static final float BOARD_PITCH_BLOCKS = ARC_RADIUS * (float) Math.sin(Math.toRadians(ARC_STEP_DEG));
    public static final float RING_STEP_DEG = 360.0f / BOARD_COUNT;
    public static final float RING_BASE_YAW_DEG = -RING_STEP_DEG * HIGHLIGHT_INDEX;
    public static final float RING_MIN_RADIUS_BLOCKS =
            BOARD_HALF_WIDTH_BLOCKS / (float) Math.sin(Math.toRadians(RING_STEP_DEG * .5f));
    public static final float TOTAL_WIDTH_BLOCKS = 2 * BOARD_HALF_WIDTH_BLOCKS;
    public static final float TOTAL_HEIGHT_BLOCKS =
            2 * ARC_RADIUS * (float) Math.sin(Math.toRadians(2 * COLUMN_STEP_DEG)) + COLUMN_HEIGHT_BU * BLOCKS_PER_BU;
    public static final float POSITION_TAU_SEC = .10f;
    public static final float YAW_TAU_FOLLOW_SEC = .16f;
    public static final float YAW_TAU_SNAP_SEC = 0f;
    public static final float MAX_FRAME_DT_SEC = .25f;

    // Neutral ink fallback and silver-violet optical highlights. Amber is reserved for confirmation.
    static final int PLATE_LT = 0xFF222D4F, PLATE_LB = 0xFF0A0F23;
    static final int PLATE_RT = 0xFF191F3D, PLATE_RB = 0xFF0E1226;
    static final int OUTLINE = 0xA18DA3DD, TOP_HIGHLIGHT = 0xEBE8EFFF;
    static final int ACCENT = 0xFFABC6FF, SILVER = 0xFFF5F7FF, PALE = 0xFFD4DFF7;
    static final int VIOLET = 0xFFCCB7FF, AMBER = 0xFFFFCD8C;
    static final float LAYER_TEXT_BU = 2.0f;

    public static String toJson() {
        StringBuilder sb = new StringBuilder(2048);
        sb.append('{');
        // 内容
        sb.append("\"boardCount\":").append(BOARD_COUNT).append(',');
        sb.append("\"labelZh\":[");
        for (int i = 0; i < LABEL_ZH.length; i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(LABEL_ZH[i]).append('"');
        }
        sb.append("],");
        sb.append("\"labelEn\":[");
        for (int i = 0; i < LABEL_EN.length; i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(LABEL_EN[i]).append('"');
        }
        sb.append("],");
        sb.append("\"highlightIndex\":").append(HIGHLIGHT_INDEX).append(',');
        // 尺寸单位与换算
        sb.append("\"blocksPerBu\":").append(BLOCKS_PER_BU).append(',');
        // 面板尺寸
        sb.append("\"boardWidthBu\":").append(BOARD_WIDTH_BU).append(',');
        sb.append("\"boardHeightBu\":").append(BOARD_HEIGHT_BU).append(',');
        sb.append("\"boardHalfWidthBlocks\":").append(BOARD_HALF_WIDTH_BLOCKS).append(',');
        sb.append("\"boardHalfHeightBlocks\":").append(BOARD_HALF_HEIGHT_BLOCKS).append(',');
        sb.append("\"boardScale\":[");
        for (int i = 0; i < BOARD_SCALE.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(BOARD_SCALE[i]);
        }
        sb.append("],");
        // 弧面
        sb.append("\"arcStepDeg\":").append(ARC_STEP_DEG).append(',');
        sb.append("\"arcRadius\":").append(ARC_RADIUS).append(',');
        sb.append("\"boardPitchBlocks\":").append(BOARD_PITCH_BLOCKS).append(',');
        // 位置
        sb.append("\"distanceBlocks\":").append(DISTANCE_BLOCKS).append(',');
        sb.append("\"heightOffsetFromEye\":").append(HEIGHT_OFFSET_FROM_EYE).append(',');
        sb.append("\"centerHeightAboveGround\":").append(CENTER_HEIGHT_ABOVE_GROUND).append(',');
        sb.append("\"totalWidthBlocks\":").append(TOTAL_WIDTH_BLOCKS).append(',');
        sb.append("\"totalHeightBlocks\":").append(TOTAL_HEIGHT_BLOCKS).append(',');
        // 插值
        sb.append("\"positionTauSec\":").append(POSITION_TAU_SEC).append(',');
        sb.append("\"yawTauFollowSec\":").append(YAW_TAU_FOLLOW_SEC).append(',');
        sb.append("\"yawTauSnapSec\":").append(YAW_TAU_SNAP_SEC).append(',');
        sb.append("\"rowWidthBu\":").append(ROW_WIDTH_BU).append(',');
        sb.append("\"rowHeightBu\":").append(ROW_HEIGHT_BU).append(',');
        sb.append("\"columnHeightBu\":").append(COLUMN_HEIGHT_BU).append(',');
        sb.append("\"columnStepDeg\":").append(COLUMN_STEP_DEG).append(',');
        sb.append("\"ringHeightBu\":").append(RING_HEIGHT_BU).append(',');
        sb.append("\"panelMagnification\":").append(PANEL_MAGNIFICATION).append(',');
        sb.append("\"plateLt\":\"").append(hex(PLATE_LT)).append("\",");
        sb.append("\"plateLb\":\"").append(hex(PLATE_LB)).append("\",");
        sb.append("\"plateRt\":\"").append(hex(PLATE_RT)).append("\",");
        sb.append("\"plateRb\":\"").append(hex(PLATE_RB)).append("\",");
        sb.append("\"outline\":\"").append(hex(OUTLINE)).append("\",");
        sb.append("\"topHighlight\":\"").append(hex(TOP_HIGHLIGHT)).append("\",");
        sb.append("\"layerTextBu\":").append(LAYER_TEXT_BU);
        return sb.append('}').toString();
    }

    private static String hex(int argb) {
        return String.format(java.util.Locale.ROOT, "#%08X", argb);
    }
}
