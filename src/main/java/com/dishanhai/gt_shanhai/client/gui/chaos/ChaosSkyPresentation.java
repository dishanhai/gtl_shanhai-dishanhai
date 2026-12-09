package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosSkyPlan;

/** A session's optical plan, detached from NBT and rotated once into the fixed D view. */
final class ChaosSkyPresentation {
    static final ChaosSkyPresentation WAITING = new ChaosSkyPresentation(null, false);
    static final ChaosSkyPresentation LEGACY = new ChaosSkyPresentation(null, true);
    private static final int TYPES = 5;
    private static final double RA = Math.toRadians(ChaosSkyCatalog.REFERENCE_RA);
    private static final double DEC = Math.toRadians(ChaosSkyCatalog.REFERENCE_DEC);
    private static final double SA = Math.sin(RA), CA = Math.cos(RA), SB = Math.sin(DEC), CB = Math.cos(DEC);
    private static final double TAU = Math.PI * 2.0;
    private static final long OPTICAL_CYCLE_TICKS = 4_800;
    private final ChaosSkyPlan plan;
    private final boolean legacy;
    private final ChaosSkyPlan.Pose[] optical;

    private ChaosSkyPresentation(ChaosSkyPlan plan, boolean legacy) {
        this.plan = plan;
        this.legacy = legacy;
        optical = plan == null ? null : new ChaosSkyPlan.Pose[TYPES];
        if (plan != null) for (int i = 0; i < TYPES; i++) optical[i] = inDView(plan.pose(i), plan.ra(), plan.dec());
    }

    static ChaosSkyPresentation decode(int mode, int[] words) {
        if (mode == ChaosSkyPlan.MODE_LEGACY) return LEGACY;
        var plan = mode == ChaosSkyPlan.MODE_PERSONAL ? ChaosSkyPlan.decode(words) : null;
        return plan == null ? WAITING : new ChaosSkyPresentation(plan, false);
    }

    private static ChaosSkyPlan.Pose inDView(ChaosSkyPlan.Pose body, double ra, double dec) {
        double a = Math.toRadians(ra), b = Math.toRadians(dec);
        double sa = Math.sin(a), ca = Math.cos(a), sb = Math.sin(b), cb = Math.cos(b);
        // Undo the seed sector's ICRS basis, and reuse its certified tangent-plane layout
        // in the fixed D view. No camera movement or HYG vertex modification on plan arrival.
        double along = body.x() * ca + body.y() * sa;
        double right = body.x() * sa - body.y() * ca;
        double up = body.z() * cb - along * sb;
        double front = body.z() * sb + along * cb;
        double horizontal = front * CB - up * SB;
        return new ChaosSkyPlan.Pose((float) (horizontal * CA + right * SA),
                (float) (horizontal * SA - right * CA), (float) (front * SB + up * CB),
                body.tanRadius(), body.phaseMillis());
    }

    boolean legacy() { return legacy; }
    boolean ready() { return plan != null; }
    ChaosSkyPlan.Pose body(int i) { return optical[i]; }
    int stage(long tick) { return ready() ? plan.stage(tick) : legacy ? 4 : 0; }
    int roster(long tick) { return ready() ? plan.roster(tick) : legacy ? 31 : 0; }
    int fullMask(long tick, boolean still) {
        int mask = 0;
        for (int i=0;i<TYPES;i++) if (weight(i,tick,still) >= .995f) mask |= 1 << i;
        return mask;
    }
    String opticalSignature() {
        return ready() ? Integer.toUnsignedString(java.util.Arrays.hashCode(optical), 16) : legacy ? "legacy" : "pending";
    }
    float weight(int i, long tick, boolean still) { return ready() ? plan.visibility(i, tick, still) : legacy ? 1f : 0f; }

    float weather(long tick, boolean still) {
        if (!ready()) return legacy ? 1f : 0f;
        if (tick < plan.survey()) return 0f;
        if (still) return 1f;
        float mix = Math.clamp((tick - plan.survey()) / 48f, 0f, 1f);
        return mix * mix * (3f - 2f * mix);
    }

    long ageMillis(long tick, long legacyAge, boolean still) {
        if (legacy) return legacyAge;
        if (!ready() || still || tick <= plan.epoch()) return 0;
        // Bounded before conversion; the same world tick produces the same optics on reopening.
        return Math.floorMod(tick - plan.epoch(), OPTICAL_CYCLE_TICKS) * 50;
    }

    float phaseOffset(int body, boolean still) {
        return ready() && !still ? (float) (optical[body].phaseMillis() * (TAU / 240_000.0)) : 0f;
    }
}
