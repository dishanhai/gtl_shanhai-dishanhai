package com.dishanhai.gt_shanhai.common.machine.starfall;

import java.util.StringJoiner;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearLayout.*;

/** Read coordinates from the game layout without loading Forge or a Minecraft registry. */
public final class ExportLayout {
    private ExportLayout() {}

    public static void main(String[] args) {
        var cells = new StringJoiner(",", "[", "]");
        StarfallSpearLayout.forEachPart((x, y, z, role, stage, part) ->
                cells.add("[" + x + "," + y + "," + z + ",\"" + role + "\"," + stage + ",\"" + part + "\"]"));
        var air = new StringJoiner(",", "[", "]");
        StarfallSpearLayout.forEachClear((x, y, z, role) -> air.add("[" + x + "," + y + "," + z + "]"));
        System.out.printf("{\"size\":[%d,%d,%d],\"controller\":[%d,%d,%d],\"cells\":%s,\"air\":%s}%n",
                WIDTH, HEIGHT, DEPTH, CONTROL_X, CONTROL_Y, CONTROL_Z, cells, air);
    }
}
