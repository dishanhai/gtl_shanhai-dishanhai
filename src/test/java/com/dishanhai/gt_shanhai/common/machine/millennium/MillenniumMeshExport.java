package com.dishanhai.gt_shanhai.common.machine.millennium;

import org.joml.Vector3f;
import org.joml.Vector3fc;

/** 导出生产几何的零相位，供 compile_millennium_stars.py 和 Builder MCP 使用。 */
public final class MillenniumMeshExport {
    public static void main(String[] args) {
        System.out.println("core," + MillenniumGeometry.CORE_RADIUS + "," + MillenniumGeometry.CONTROLLER_OFFSET);
        for (var layer : MillenniumGeometry.LAYERS) {
            var orientation = layer.orientation(0);
            System.out.println("layer," + layer.radius() + "," + layer.period() + "," + layer.phase()
                    + "," + layer.tilt() + "," + layer.roll());
            for (var panel : layer.panels()) {
                System.out.print("tile," + panel.thickness());
                point(orientation.transform(panel.normal(), new Vector3f()));
                for (var corner : panel.corners()) point(orientation.transform(corner, new Vector3f()));
                System.out.println();
            }
        }
        for (var strut : MillenniumGeometry.CAGE) {
            System.out.print("strut");
            point(strut.from());
            point(strut.to());
            System.out.println();
        }
    }

    private static void point(Vector3fc p) {
        System.out.print("," + p.x() + "," + p.y() + "," + p.z());
    }
}
