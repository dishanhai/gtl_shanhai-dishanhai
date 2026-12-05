// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.chaos;

import java.util.EnumSet;
import java.util.Locale;

/** Fixed input trace for exercising the production kinematics in the GPU preview. */
public final class OrbitalKineticTrace {
    private OrbitalKineticTrace() {}

    public static void main(String[] args) {
        var drives = OrbitalDrives.legacy(0, false, 7, 0);
        var states = EnumSet.noneOf(OrbitalKinematics.State.class);
        int trip = args.length == 0 ? 560 : Integer.parseInt(args[0]);
        if (trip < 520) throw new IllegalArgumentException("Trip must follow steady high load");
        int restart = trip + 220;
        System.out.println("tick,stage,phase,speed,innerPhase,innerSpeed,deployment,glow,latchOpening,load,state");
        for (int tick = 0; tick <= trip + 400; tick++) {
            boolean enabled = tick >= 40 && tick < trip || tick >= restart && tick < restart + 40;
            int load = tick < 360 || tick >= restart ? 25 : 100;
            drives.drive(tick, 7, enabled, load, tick == trip || tick == restart + 40);
            for (int stage = 4; stage <= 7; stage++) {
                var at = drives.at(stage).sample(tick);
                states.add(at.getState());
                System.out.printf(Locale.ROOT, "%d,%d,%.12f,%.12f,%.12f,%.12f,%.12f,%.12f,%.12f,%.2f,%s%n",
                        tick, stage, at.getPhase(), at.getSpeed(), at.getInnerPhase(), at.getInnerSpeed(),
                        at.getDeployment(), at.getGlow(), at.getLatchOpening(), at.getLoad(), at.getState());
            }
        }
        if (states.size() != OrbitalKinematics.State.values().length) {
            throw new AssertionError("Incomplete kinetic cycle: " + states);
        }
    }
}
