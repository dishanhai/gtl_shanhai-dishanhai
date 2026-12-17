package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterLifecycle.Stage;

/** A server snapshot. All trajectories between messages are sampled against the same game clock. */
public record StarLifterVisualState(Mode mode, long since, boolean resonance, int reserveLevel,
                                    float previousReserve, long reserveSince, int power,
                                    StarLifterLifecycle lifecycle, Telemetry telemetry, int engineeringTier,
                                    StarLifterRingTelemetry ring, int spectrum, boolean ignited) {
    public StarLifterVisualState(Mode mode, long since, boolean resonance, int reserveLevel,
                                 float previousReserve, long reserveSince, int power,
                                 StarLifterLifecycle lifecycle, Telemetry telemetry, int engineeringTier,
                                 StarLifterRingTelemetry ring, int spectrum) {
        this(mode, since, resonance, reserveLevel, previousReserve, reserveSince, power, lifecycle,
                telemetry, engineeringTier, ring, spectrum, mode.extracting());
    }
    private static final int MAX_SPECTRUM = 9;
    public static final int UNIVERSAL_SOURCE = 8;
    public enum Mode {
        IDLE, RUNNING, HIGH_LOAD, FAULT, DORMANT, SCANNING, LIMIT_LOAD, OVERLOAD, DEPLETED;

        public boolean stressed() { return this == FAULT || this == OVERLOAD; }
        public boolean highLoad() { return this == HIGH_LOAD || this == LIMIT_LOAD; }
        public boolean extracting() { return this == RUNNING || highLoad(); }
    }

    public static final int STARTUP_TICKS = 64;
    public static final int FULL_RESERVE = 1024;
    static final int TELEMETRY_LEVELS = 16;
    private static final int RESERVE_TRANSITION_TICKS = 30;
    public static final StarLifterVisualState IDLE = new StarLifterVisualState(Mode.IDLE, 0, false);
    private static final Mode[] MODES = Mode.values();

    public StarLifterVisualState(Mode mode, long since, boolean resonance) {
        this(mode, since, resonance, FULL_RESERVE, 1, 0);
    }

    public StarLifterVisualState(Mode mode, long since, boolean resonance, int reserveLevel,
                                 float previousReserve, long reserveSince) {
        this(mode, since, resonance, reserveLevel, previousReserve, reserveSince, defaultPower(mode),
                mode.extracting() ? StarLifterLifecycle.exhibition(since) : StarLifterLifecycle.idle(since),
                Telemetry.EMPTY, 1, StarLifterRingTelemetry.initial(mode, defaultPower(mode), 1), 0);
    }

    public static StarLifterVisualState decode(int mode, long since, boolean resonance,
                                               int reserveLevel, float previousReserve, long reserveSince) {
        return new StarLifterVisualState(readMode(mode),
                since, resonance, Math.clamp(reserveLevel, 0, FULL_RESERVE),
                Float.isFinite(previousReserve) ? Math.clamp(previousReserve, 0f, 1f) : 1f, reserveSince);
    }

    private static Mode readMode(int index) {
        return index >= 0 && index < MODES.length ? MODES[index] : Mode.IDLE;
    }

    public StarLifterVisualState update(Mode next, long tick, boolean linked, int nextReserve) {
        return update(next, tick, linked, nextReserve, defaultPower(next), telemetry.energy, telemetry.progress);
    }

    StarLifterVisualState update(Mode next, long tick, boolean linked, int nextReserve,
                                 int nextPower, int energy, int progress) {
        return update(next, tick, linked, nextReserve, nextPower, energy, progress, engineeringTier);
    }

    StarLifterVisualState update(Mode next, long tick, boolean linked, int nextReserve,
                                 int nextPower, int energy, int progress, int tier) {
        return update(next, tick, linked, nextReserve, nextPower, energy, progress, tier, 0, false);
    }

    StarLifterVisualState update(Mode next, long tick, boolean linked, int nextReserve,
                                 int nextPower, int energy, int progress, int tier, int nodes, boolean settled) {
        return update(next, tick, linked, nextReserve, nextPower, energy, progress, tier, nodes, settled, spectrum);
    }

    StarLifterVisualState update(Mode next, long tick, boolean linked, int nextReserve,
                                 int nextPower, int energy, int progress, int tier, int nodes, boolean settled,
                                 int nextSpectrum) {
        // Load can change during a batch without restarting the ignition sequence.
        long start = next != mode && (!mode.extracting() || !next.extracting()) ? tick : since;
        boolean reserveChanged = nextReserve != reserveLevel;
        boolean driveChanged = next != mode || nextPower != power;
        var measurements = telemetry.retarget(energy, progress, tick);
        var response = ring.retarget(this, next, nextPower, tier, nodes, settled, tick);
        if (!driveChanged && linked == resonance && !reserveChanged && measurements == telemetry
                && response == ring && spectrum == nextSpectrum) return this;
        return new StarLifterVisualState(next, start, linked, nextReserve,
                reserveChanged ? reserveFraction(tick) : previousReserve, reserveChanged ? tick : reserveSince,
                nextPower, driveChanged ? lifecycle.advance(targetSpeed(), extracting(), mode.stressed(), tick) : lifecycle,
                measurements, tier, response, nextSpectrum, ignited || next.extracting());
    }

    static int spectrum(String type) {
        return switch (type) {
            case "red_dwarf" -> 1;
            case "yellow_dwarf" -> 2;
            case "white_main_sequence" -> 3;
            case "blue_giant" -> 4;
            case "red_supergiant" -> 5;
            case "blue_supergiant" -> 6;
            case "supermassive" -> 7;
            case "universal_source" -> UNIVERSAL_SOURCE;
            case "artificial" -> 9;
            default -> 0;
        };
    }

    private static int defaultPower(Mode mode) {
        return mode.highLoad() ? TELEMETRY_LEVELS : mode == Mode.RUNNING ? TELEMETRY_LEVELS / 2 : 0;
    }

    static int telemetryLevel(long value, long capacity) {
        return capacity <= 0 ? 0 : (int) Math.round(Math.clamp(value / (double) capacity, 0, 1) * TELEMETRY_LEVELS);
    }

    static int powerLevel(long euPerTick, long nominal) {
        return (int) Math.round(Math.min(1, Math.log1p(Math.max(0, euPerTick) / (double) nominal) / Math.log(5))
                * TELEMETRY_LEVELS);
    }

    static int throughputLevel(long parallel, int duration) {
        double rate = Math.max(0, parallel) / (double) Math.max(1, duration);
        double magnitude = Math.log1p(rate) / Math.log(2);
        // Preserve visible differences at ordinary rates while leaving headroom for the upper long range.
        return Math.clamp((int) Math.round(10 * Math.min(magnitude / 12, 1)
                + 6 * Math.max(0, magnitude - 12) / 51), 0, TELEMETRY_LEVELS);
    }

    static Mode extractionMode(int load) {
        return load >= 15 ? Mode.LIMIT_LOAD : load >= 9 ? Mode.HIGH_LOAD : Mode.RUNNING;
    }

    private double targetSpeed() { return StarLifterRust.targetSpeed(mode.ordinal(), power); }

    public double ringTicks(double tick) { return lifecycle.phaseAt(targetSpeed(), tick); }
    public double ringSpeed(double tick) { return lifecycle.speedAt(targetSpeed(), tick); }
    public float charge(double tick) { return lifecycle.chargeAt(extracting(), tick); }
    public float protection(double tick) { return lifecycle.protectionAt(mode.stressed(), tick); }
    public float recovery(double tick) { return lifecycle.recoveryAt(extracting(), tick); }

    public Stage stage(double tick) {
        return Stage.at(mode.ordinal(), charge(tick), ringSpeed(tick));
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeByte(mode.ordinal()).writeLong(since).writeBoolean(resonance);
        buffer.writeShort(reserveLevel).writeFloat(previousReserve).writeLong(reserveSince);
        buffer.writeByte(power);
        lifecycle.write(buffer);
        buffer.writeByte(telemetry.energy).writeByte(telemetry.progress);
        buffer.writeFloat(telemetry.fromEnergy).writeFloat(telemetry.fromProgress).writeLong(telemetry.since);
        buffer.writeByte(engineeringTier | (ignited ? 8 : 0) | spectrum << 4);
        ring.write(buffer);
    }

    public static StarLifterVisualState read(FriendlyByteBuf buffer) {
        int mode = buffer.readUnsignedByte();
        long since = buffer.readLong();
        boolean resonance = buffer.readBoolean();
        int reserve = buffer.readUnsignedShort();
        float previous = buffer.readFloat();
        long reserveSince = buffer.readLong();
        int power = buffer.readUnsignedByte();
        var lifecycle = StarLifterLifecycle.read(buffer);
        var telemetry = new Telemetry(buffer.readUnsignedByte(), buffer.readUnsignedByte(), buffer.readFloat(),
                buffer.readFloat(), buffer.readLong());
        int profile = buffer.readUnsignedByte();
        return new StarLifterVisualState(readMode(mode), since, resonance, reserve, previous, reserveSince,
                power, lifecycle, telemetry, Math.clamp(profile & 7, 1, 4), StarLifterRingTelemetry.read(buffer),
                Math.min(profile >> 4, MAX_SPECTRUM), (profile & 8) != 0 || readMode(mode).extracting());
    }

    CompoundTag save() {
        var data = new CompoundTag();
        data.putByte("visualMode", (byte) mode.ordinal());
        data.putLong("visualSince", since);
        data.putBoolean("visualResonance", resonance);
        data.putInt("visualReserve", reserveLevel);
        data.putFloat("visualReserveFrom", previousReserve);
        data.putLong("visualReserveSince", reserveSince);
        data.putInt("visualPower", power);
        data.put("visualTimeline", lifecycle.save());
        data.putInt("visualEnergy", telemetry.energy);
        data.putInt("visualProgress", telemetry.progress);
        data.putFloat("visualEnergyFrom", telemetry.fromEnergy);
        data.putFloat("visualProgressFrom", telemetry.fromProgress);
        data.putLong("visualTelemetrySince", telemetry.since);
        data.putInt("visualEngineeringTier", engineeringTier);
        data.putByte("visualSpectrum", (byte) spectrum);
        data.put("visualRing", ring.save());
        data.putBoolean("visualIgnited", ignited);
        return data;
    }

    static StarLifterVisualState load(CompoundTag tag) {
        if (!tag.contains("visualTimeline")) return IDLE;
        var mode = readMode(tag.getByte("visualMode"));
        int power = tag.getInt("visualPower"), tier = Math.clamp(tag.getInt("visualEngineeringTier"), 1, 4);
        return new StarLifterVisualState(mode, tag.getLong("visualSince"),
                tag.getBoolean("visualResonance"), tag.getInt("visualReserve"), tag.getFloat("visualReserveFrom"),
                tag.getLong("visualReserveSince"), power,
                StarLifterLifecycle.load(tag.getCompound("visualTimeline")),
                new Telemetry(tag.getInt("visualEnergy"), tag.getInt("visualProgress"), tag.getFloat("visualEnergyFrom"),
                        tag.getFloat("visualProgressFrom"), tag.getLong("visualTelemetrySince")), tier,
                tag.contains("visualRing") ? StarLifterRingTelemetry.load(tag.getCompound("visualRing"))
                        : StarLifterRingTelemetry.initial(mode, power, tier),
                Math.clamp(tag.getByte("visualSpectrum"), 0, MAX_SPECTRUM),
                !tag.contains("visualIgnited") || tag.getBoolean("visualIgnited"));
    }

    public record Telemetry(int energy, int progress, float fromEnergy, float fromProgress, long since) {
        private static final Telemetry EMPTY = new Telemetry(0, 0, 0, 0, 0);

        Telemetry retarget(int energy, int progress, long tick) {
            return this.energy == energy && this.progress == progress ? this
                    : new Telemetry(energy, progress, energyAt(tick), progressAt(tick), tick);
        }

        public float energyAt(double tick) { return sample(fromEnergy, energy, tick); }
        public float progressAt(double tick) { return sample(fromProgress, progress, tick); }

        private float sample(float from, int target, double tick) {
            float t = (float) Math.clamp((tick - since) / 20, 0, 1);
            return from + (target / (float) TELEMETRY_LEVELS - from) * t * t * (3 - 2 * t);
        }
    }

    public static int reserveLevel(long remaining, long capacity) {
        return (int) Math.round(Math.clamp(remaining / (double) capacity, 0, 1) * FULL_RESERVE);
    }

    public float reserveFraction(double tick) {
        float t = (float) Math.clamp((tick - reserveSince) / RESERVE_TRANSITION_TICKS, 0, 1);
        float target = (float) reserveLevel / FULL_RESERVE;
        return previousReserve + (target - previousReserve) * t * t * (3 - 2 * t);
    }

    public boolean extracting() {
        return mode.extracting();
    }

    public float ignition(double tick) {
        return extracting() ? (float) Math.clamp((tick - since) / STARTUP_TICKS, 0, 1) : 0;
    }

}
