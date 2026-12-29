package com.dishanhai.gt_shanhai.common.machine.starfall;

/** World ticks shared by the controller and its visual effects. Charging begins at tick zero. */
public final class StarfallSpearPulse {
    public static final int BEAM_TICK = 20;
    public static final int GATE_TICK = 30;
    public static final int IMPACT_TICK = 90;
    public static final int DURATION_TICKS = 100;
    static final long IDLE = -1;

    private StarfallSpearPulse() {}

    enum Request { UNFORMED, BUSY, START }

    static Request request(boolean formed, long start, long now) {
        if (!formed || now < 0) return Request.UNFORMED;
        return activeStart(start, now) == IDLE ? Request.START : Request.BUSY;
    }

    static long activeStart(long start, long now) {
        return start >= 0 && now >= start && now - start < DURATION_TICKS ? start : IDLE;
    }

    // Keep paid charge before ignition, including when the client's clock trails the server.
    // After the pulse fades, hide the old charge even if the cooldown sync is still in flight.
    static boolean chargeVisible(long start, long now) {
        return start == IDLE || start > now || activeStart(start, now) != IDLE;
    }
}
