package com.dishanhai.gt_shanhai.common.machine;

/** Quantized visual channels never feed back into recipe or optical accounting. */
public record StellarLoad(int primary, int secondary, int transferByte, int synthesisByte) {
    public static final StellarLoad NONE = new StellarLoad(0, 0, 0, 0);
    public static final int PERIOD = 4;
    public static final int PULSE_TICKS = 32;

    public StellarLoad {
        if (((primary | secondary | transferByte | synthesisByte) & ~255) != 0)
            throw new IllegalArgumentException("Invalid stellar load");
    }

    // A controller is either a mine or a star. Their first two channels share the wire layout.
    public static StellarLoad mining(long lanes, long received, long delivered) {
        if (lanes <= 0 && received <= 0 && delivered <= 0) return NONE;
        return new StellarLoad(intensity(lanes), intensity(delivered), intensity(received), 255);
    }

    public static StellarLoad production(long generated, long computed, float synthesis, long sent) {
        if (generated <= 0 && computed <= 0 && sent <= 0 && synthesis <= 0) return NONE;
        return new StellarLoad(intensity(generated), intensity(computed), intensity(sent),
                Math.round(254f * Math.clamp(synthesis, 0f, 1f)));
    }

    // Visible first step, then roughly equal contrast per doubling through Long.MAX_VALUE.
    private static int intensity(long value) {
        return value <= 0 ? 0 : Math.min(255, 48 + (int) Math.round(207 * Math.log(value) / Math.log(Long.MAX_VALUE)));
    }

    // 255 tags a mining sample. Synthesis uses 0..254, including 254 for full load.
    public float parallel()    { return synthesisByte == 255 ? primary / 255f : 0; }
    public float delivery()    { return synthesisByte == 255 ? secondary / 255f : 0; }
    public float generation()  { return synthesisByte == 255 ? 0 : primary / 255f; }
    public float computation() { return synthesisByte == 255 ? 0 : secondary / 255f; }
    public float transfer()    { return transferByte / 255f; }
    public float synthesis()   { return synthesisByte == 255 ? 0 : synthesisByte / 254f; }

    public float transferLight(double worldTick, boolean reduced) {
        return transferByte == 0 ? 0 : transfer() * (.28f + .72f * pulse(worldTick, reduced));
    }

    public static float pulse(double worldTick, boolean reduced) {
        if (reduced) return .65f;
        double wave = .5 + .5 * Math.cos(worldTick % PULSE_TICKS * (Math.TAU / PULSE_TICKS));
        return (float) (wave * wave);
    }
}
