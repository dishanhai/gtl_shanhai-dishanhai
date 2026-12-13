// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalInstallationEffects.*;

/** The controller and the failed block share the installation's depth-tested light batch. */
final class OrbitalComputationSignals {
    private static final int AMBER = 0xff9629, FAULT = 0xff5043;
    private static final Direction[] FACES = Direction.values();
    private static final AABB LEGACY = controllerBounds(false), RIFT = controllerBounds(true);

    private OrbitalComputationSignals() {}

    private static AABB controllerBounds(boolean rift) {
        Vec3 center = Vec3.atLowerCornerOf(OrbitalTerminalTopology.offset(rift));
        return new AABB(center, center).inflate(.51);
    }

    static Direction front(ClientLevel level, OrbitalRenderer.View view, VisualState receipt) {
        if (view.detail(receipt.rift() ? RIFT : LEGACY, 32, 1) > 4) return null;
        var orientation = receipt.orientation();
        var pos = orientation.world(receipt.origin(), OrbitalTerminalTopology.offset(receipt.rift()));
        if (!level.hasChunkAt(pos)) return null;
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof OrbitalControllerMachine.ControllerBlock)) return null;
        // The original archive can turn its controller independently of the rest of the facility.
        return orientation.inverse().rotation().rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
    }

    static void controller(OrbitalRenderer.View view, VisualState receipt, Transport transport) {
        var site = view.site();
        Vec3 center = (receipt.rift() ? RIFT : LEGACY).getCenter();
        Vec3 eye = view.localEye().subtract(center);
        Direction front = site.controllerFront;
        boolean fault = receipt.state().equals("fault");
        boolean locked = receipt.state().equals("protected") || receipt.state().equals("local_offline");
        boolean startup = receipt.startupSince() >= 0;
        float work = site.state.work();
        float echo = (float) transport.feedback();
        float idle = transport.heartbeat();
        if (!fault && !locked && !startup && idle == 0 && work == 0 && echo == 0) return;

        for (Direction dir : FACES) {
            if (dir.getAxis().isVertical() || dir == front.getOpposite()) continue;
            Vec3 normal = Vec3.atLowerCornerOf(dir.getNormal());
            if (normal.dot(eye) <= .5) continue;
            var panel = new Panel(center.add(normal.scale(.505)), normal);
            if (dir != front) {
                // These three slots are visible from the aisle when legacy logic blocks cover the star.
                double x = dir == front.getCounterClockWise() ? 3 : 5;
                double height = fault ? 3 : startup ? receipt.stage() * .375 : .38 + work * 2.62;
                for (int i = 0; i < 3; i++) {
                    int color = fault ? FAULT : locked && (work == 0 || i == 2) ? AMBER : DATA_COLOR;
                    panel.mark(x + 3 * i, 10 - height, 1, height, color, fault ? .72f : .16f + work * .24f + echo * .42f);
                }
                continue;
            }
            if (fault) {
                // Reserve the locating brackets for the reported faulty block.
                panel.mark(2.48, 4.25, .8, 2.9, FAULT, .85f);
                panel.mark(2.48, 7.85, .8, .8, FAULT, .85f);
                panel.mark(3, 13.2, 6, .55, FAULT, .64f);
                continue;
            }
            if (startup) {
                for (int step = 1; step <= receipt.stage(); step++) {
                    if (receipt.rift() && step == 4) continue; // No Dyson stage on this layout.
                    panel.mark(2.2 + (step - 1) * 1.5, 10.2, 1.1, .56, DATA_COLOR, step == receipt.stage() ? .7f : .22f);
                }
            } else if (work > 0 || idle > 0 || echo > 0) {
                double close = site.state.convergence();
                double left = 1.16 + close * 2 - (locked ? .92 : 0);
                double right = 14.84 - close * 1.2;
                float alpha = .10f + idle * .24f + work * .36f;
                // Start on the frame. Close on the off-centre star in columns 4..12.
                panel.corners(left, 4, right - left, 5, .78, .32, DATA_COLOR, alpha);
                if (work > 0) {
                    panel.mark(left, 5.05, .32, 2.9, DATA_COLOR, alpha);
                    panel.mark(right - .32, 5.05, .32, 2.9, DATA_COLOR, alpha);
                    if (eye.lengthSqr() < 12 * 12) {
                        for (int i = 0; i < 8 * work; i++) {
                            panel.mark(3.06 + .75 * i, 13.2, .63 * Math.min(1, 8 * work - i), .55, DATA_COLOR, alpha);
                        }
                    } else {
                        panel.mark(3, 13.2, 6 * work, .55, DATA_COLOR, alpha);
                    }
                }
                if (echo > 0) {
                    panel.mark(6.8, 10.23, 3.4, .46, RESULT_COLOR, echo * .85f);
                    panel.mark(left, 6.13, .54, .74, RESULT_COLOR, echo);
                    panel.mark(right - .54, 6.13, .54, .74, RESULT_COLOR, echo);
                }
            }
            if (locked) {
                panel.mark(10.38, 12.08, .72, 1.84, AMBER, .82f);
                panel.mark(11.9, 12.08, .72, 1.84, AMBER, .82f);
            }
        }
    }

    static void fault(OrbitalRenderer.View view, VisualState receipt, float alpha) {
        Vec3 at = view.site().local(Vec3.atCenterOf(receipt.faultPos()));
        Vec3 eye = view.localEye().subtract(at);
        if (eye.lengthSqr() > 96 * 96) return;
        // Mark only the visible sides. A solid replacement used to hide a beacon inside the block.
        for (Direction dir : FACES) {
            Vec3 normal = Vec3.atLowerCornerOf(dir.getNormal());
            if (normal.dot(eye) <= .5) continue;
            var panel = new Panel(at.add(normal.scale(.509)), normal);
            panel.corners(.45, .45, 15.1, 15.1, 3.45, .75, FAULT, alpha);
        }
    }

    static void track(OrbitalRenderer.View view, OrbitalKineticRenderer.Track track, Transport transport,
                      boolean locked, int detail, float visibility) {
        var state = view.site().state;
        double y = view.localEye().y >= track.pivot().y ? track.bounds().maxY - .055 : track.bounds().minY + .10;
        if (locked) {
            float stop = .75f * visibility;
            ribbon(track, y, -.036, -.025, .58, .58, 1, AMBER, stop, stop);
            ribbon(track, y, -.018, -.007, .58, .58, 1, AMBER, stop, stop);
            if (state.work() == 0) return;
        } else if (state.work() == 0) {
            float idle = (.035f + .13f * transport.heartbeat()) * visibility;
            ribbon(track, y, -.05, -.025, .12, .21, 2, DATA_COLOR, idle * .3f, idle);
            ribbon(track, y, .05, .025, .12, .21, 2, DATA_COLOR, idle * .3f, idle);
            return;
        }
        double gap = .009 + (1 - state.convergence()) * .084;
        double reach = .09 + state.work() * (OrbitalKineticRenderer.Track.SPAN - .09);
        float light = (.22f + .22f * state.work()) * visibility;
        int steps = detail < 2 ? 10 : detail < 4 ? 6 : 4;
        for (int side = -1; side <= 1; side += 2) {
            double tip = side * (gap + (locked && side < 0 ? .043 : 0));
            double head = tip + side * .017;
            double tail = side * Math.max(reach, Math.abs(head) + .025);
            if (detail <= 2) {
                ribbon(track, y, tail, tip, .26, .77, steps, DATA_COLOR, 0, .07f * visibility);
            }
            ribbon(track, y, tail, head, .085, .33, steps, DATA_COLOR, .02f * visibility, light);
            ribbon(track, y, head, tip, .38, .14, 2, RESULT_COLOR, light, .78f * visibility);
        }
        if (!locked && transport.feedback() > 0) {
            float echo = (float) transport.feedback() * visibility;
            ribbon(track, y, -.009, 0, .02, 1.05, 1, RESULT_COLOR, echo * .42f, echo);
            ribbon(track, y, .009, 0, .02, 1.05, 1, RESULT_COLOR, echo * .42f, echo);
        }
    }

    /** A tapered sector follows the actual rotor radius. Rotate the unit vector incrementally. */
    private static void ribbon(OrbitalKineticRenderer.Track track, double y, double from, double to,
                               double w0, double w1, int steps, int color, float a0, float a1) {
        double turn = (to - from) / steps, cos = Math.cos(turn), sin = Math.sin(turn);
        double x = Math.cos(track.angle() + from), z = Math.sin(track.angle() + from);
        double cx = track.pivot().x, cz = track.pivot().z, r = track.radius();
        double ix = cx + (r - w0) * x, iz = cz + (r - w0) * z;
        double ox = cx + (r + w0) * x, oz = cz + (r + w0) * z;
        int rgba = packedColor(color, a0);
        for (int step = 1; step <= steps; step++) {
            double nx = x * cos - z * sin;
            z = z * cos + x * sin;
            x = nx;
            double w = w0 + (w1 - w0) * step / steps;
            double inX = cx + (r - w) * x, inZ = cz + (r - w) * z;
            double outX = cx + (r + w) * x, outZ = cz + (r + w) * z;
            int next = packedColor(color, a0 + (a1 - a0) * step / steps);
            vertex(ix, y, iz, rgba);
            vertex(ox, y, oz, rgba);
            vertex(outX, y, outZ, next);
            vertex(ix, y, iz, rgba);
            vertex(outX, y, outZ, next);
            vertex(inX, y, inZ, next);
            ix = inX;
            iz = inZ;
            ox = outX;
            oz = outZ;
            rgba = next;
        }
    }

    /** Coordinates in the native 16 by 16 block texture. */
    private record Panel(Vec3 at, Vec3 normal) {
        void corners(double x, double y, double w, double h, double arm, double stroke, int color, float alpha) {
            for (int i = 0; i < 4; i++) {
                boolean left = (i & 1) == 0, top = (i & 2) == 0;
                mark(left ? x : x + w - arm, top ? y : y + h - stroke, arm, stroke, color, alpha);
                mark(left ? x : x + w - stroke, top ? y + stroke : y + h - arm, stroke, arm - stroke, color, alpha);
            }
        }

        void mark(double u, double v, double width, double height, int color, float alpha) {
            double x = (u + width * .5 - 8) / 16, y = (8 - v - height * .5) / 16;
            var center = normal.y == 0 ? at.add(normal.z * x, y, -normal.x * x) : at.add(x, 0, -normal.y * y);
            face(center, normal, width / 32, height / 32, color, alpha);
        }
    }
}
