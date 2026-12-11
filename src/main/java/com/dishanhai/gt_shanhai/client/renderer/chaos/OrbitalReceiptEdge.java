package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology;
import net.minecraft.world.phys.Vec3;

/** Bounded one-shots are observations, not deferred rewards. Do not replay a backlog on reconnect. */
final class OrbitalReceiptEdge {
    private OrbitalReceiptEdge() {}
    static boolean isSingleStep(long previous, long next, long observedInterval,
                                long previousWork, long currentWork, long worldTick, int settled) {
        return previous >= 0 && next > previous && next - previous == 1
                && observedInterval > 0 && observedInterval <= 10 && settled == 1
                && currentWork >= 0 && currentWork > previousWork && worldTick >= currentWork
                && worldTick - currentWork <= 40;
    }
    static Vec3 closestStation(Vec3 eye, Vec3 origin, boolean rift, int activePorts) {
        return closestStation(eye, origin, rift, activePorts, OrbitalOrientation.NORTH);
    }
    static Vec3 closestStation(Vec3 eye, Vec3 origin, boolean rift, int activePorts, OrbitalOrientation orientation) {
        Vec3 closest = origin.add(orientation.rotate(Vec3.atLowerCornerOf(OrbitalTerminalTopology.offset(rift))));
        // A survival player at the actual capture intake may be over 120 blocks away from the controller.
        // Visit only registered anchors on a confirmed receipt, never to build a per-tick sound source list.
        for (var part : OrbitalTerminalTopology.parts(rift)) {
            if (!"capture".equals(part.group()) || part.bit() < 0 || (activePorts & (1 << part.bit())) == 0) continue;
            var at = origin.add(orientation.rotate(Vec3.atLowerCornerOf(part.offset())));
            if (eye.distanceToSqr(at) < eye.distanceToSqr(closest)) closest = at;
        }
        return closest;
    }
}
