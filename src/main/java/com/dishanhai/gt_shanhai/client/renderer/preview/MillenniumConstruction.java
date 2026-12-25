package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;

import java.util.LinkedHashMap;

/** 进度只读服务端快照。客户端只记录停工姿态和归航过渡，不推算领料或完成时刻。 */
record MillenniumConstruction(MillenniumWork work, float front, double pose, float flight, float field) {
    static final MillenniumConstruction DISPLAY = new MillenniumConstruction(MillenniumWork.idle(5, "off"), 1, 0, 0, 0);
    private static final Flights WORLD = new Flights(), TERMINAL = new Flights();

    static void reset() {
        WORLD.clear();
        TERMINAL.clear();
    }

    static MillenniumConstruction sample(MillenniumWorld.Installation site, double tick, boolean reduced, boolean terminal) {
        var flights = terminal ? TERMINAL : WORLD;
        var order = site.work();
        if (!order.building()) {
            flights.remove(site.controller());
            return new MillenniumConstruction(order, 1, tick, 0, 0);
        }
        var route = flights.get(site.controller());
        if (route == null || route.id != order.id() || route.start != site.startTick()) {
            route = new Route(order.id(), site.startTick());
            flights.put(site.controller(), route);
            if (flights.size() > 128) flights.pollFirstEntry();
        }
        // A terminal opened mid-return must inherit the actual parked angle and flight phase.
        // Never run a reduced-motion sample or an out-of-order observation on the world route.
        if (terminal) route.follow(WORLD.get(site.controller()), tick);
        return route.frame(order, tick, reduced);
    }

    private static final class Flights extends LinkedHashMap<BlockPos, Route> {
        Flights() { super(16, .75f, true); }
    }

    static final class Route {
        private final long id, start;
        private boolean running;
        private double changed = Double.NaN, locked;
        private float initial;

        Route(long id, long start) {
            this.id = id;
            this.start = start;
        }

        private void follow(Route world, double tick) {
            if (world == null || world.id != id || world.start != start || world.changed > tick
                    || world.changed <= changed) return;
            running = world.running;
            changed = world.changed;
            locked = world.locked;
            initial = world.initial;
        }

        MillenniumConstruction frame(MillenniumWork order, double tick, boolean reduced) {
            float time = order.fraction();
            float mission = smooth(time * 10) * smooth((1 - time) * 10);
            if (!Double.isFinite(changed) || tick < changed) {
                running = order.running();
                changed = tick;
                initial = running ? 1 : 0;
                locked = tick;
            }
            if (running != order.running()) {
                initial = travel(tick);
                running = order.running();
                changed = tick;
                locked = tick;
            }
            float travel = mission * (reduced ? (running ? 1 : 0) : travel(tick));
            float field = running && !reduced ? smooth((travel - .68f) / .32f) : 0;
            return new MillenniumConstruction(order, order.constructionFront(), running ? tick : locked, travel, field);
        }

        private float travel(double tick) {
            float t = smooth((float) ((tick - changed) / (running ? 6.8 : 12.8)));
            return initial + ((running ? 1 : 0) - initial) * t;
        }
    }

    private static float smooth(float t) {
        t = Math.clamp(t, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    double tick(int grade, double current) {
        return work.building() && work.target() == grade ? pose : current;
    }

    boolean visible(int grade) {
        return work.grade() >= grade || work.target() == grade && front > 0;
    }

    // The terminal has no chunk geometry. In the world, paid cells stay visible and
    // collidable until MillenniumWorld.isReplaced hands the certified shell to us.
    int panelGrade(boolean terminal) {
        return terminal ? work.target() : work.grade();
    }

    static int profile(MillenniumWork work) {
        return switch (work.profile()) {
            case "g" -> 1;
            case "c" -> 2;
            case "s" -> 3;
            default -> 0;
        };
    }

    void bind(ShaderInstance program) {
        program.safeGetUniform("Construction").set((float) work.grade(), (float) work.target(), front, (float) profile(work));
    }
}
