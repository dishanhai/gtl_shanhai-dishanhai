package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/** An analytic, two-stage response. The anchor preserves position, velocity and acceleration on retargeting. */
public record StarLifterLifecycle(long tick, double phase, double speed, double drive,
                                 double charge, double excitation, double protection, double interlock) {
    public enum Stage {
        STANDBY, SELF_CHECK, PRECHARGE, SPIN_UP, FIELD_ESTABLISHMENT, STELLAR_CAPTURE,
        ACTIVE, HIGH_LOAD, EMERGENCY, SHUTDOWN, DORMANT, SCANNING, LIMIT_LOAD, OVERLOAD, DEPLETED;

        private static final Stage[] STAGES = values();

        static Stage at(int mode, float charge, double speed) {
            return STAGES[StarLifterRust.stage(mode, charge, speed)];
        }
    }

    static StarLifterLifecycle idle(long tick) {
        return new StarLifterLifecycle(tick, 0, 0, 0, 0, 0, 0, 0);
    }

    static StarLifterLifecycle exhibition(long tick) {
        return new StarLifterLifecycle(tick, 0, 1, 1, 1, 1, 0, 0);
    }

    StarLifterLifecycle advance(double target, boolean extracting, boolean fault, long now) {
        double t = now - (double) tick;
        return new StarLifterLifecycle(now, phaseAt(target, now),
                StarLifterRust.motion(t, phase, speed, drive, target, 1),
                StarLifterRust.motion(t, phase, speed, drive, target, 2),
                StarLifterRust.envelope(t, charge, excitation, extracting, 0),
                StarLifterRust.envelope(t, charge, excitation, extracting, 1),
                StarLifterRust.envelope(t, protection, interlock, fault, 2),
                StarLifterRust.envelope(t, protection, interlock, fault, 3));
    }

    double phaseAt(double target, double now) {
        return StarLifterRust.motion(now - tick, phase, speed, drive, target, 0);
    }

    double speedAt(double target, double now) {
        return StarLifterRust.motion(now - tick, phase, speed, drive, target, 1);
    }

    float chargeAt(boolean powered, double now) {
        return (float) StarLifterRust.envelope(now - tick, charge, excitation, powered, 0);
    }

    float protectionAt(boolean fault, double now) {
        return (float) StarLifterRust.envelope(now - tick, protection, interlock, fault, 2);
    }

    float recoveryAt(boolean powered, double now) {
        return (float) StarLifterRust.envelope(now - tick, charge, excitation, powered, 4);
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeLong(tick);
        buffer.writeDouble(phase);
        buffer.writeDouble(speed);
        buffer.writeDouble(drive);
        buffer.writeDouble(charge);
        buffer.writeDouble(excitation);
        buffer.writeDouble(protection);
        buffer.writeDouble(interlock);
    }

    static StarLifterLifecycle read(FriendlyByteBuf buffer) {
        return new StarLifterLifecycle(buffer.readLong(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble(),
                buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putLong("tick", tick);
        tag.putDouble("phase", phase);
        tag.putDouble("speed", speed);
        tag.putDouble("drive", drive);
        tag.putDouble("charge", charge);
        tag.putDouble("excitation", excitation);
        tag.putDouble("protection", protection);
        tag.putDouble("interlock", interlock);
        return tag;
    }

    static StarLifterLifecycle load(CompoundTag tag) {
        return new StarLifterLifecycle(tag.getLong("tick"), tag.getDouble("phase"), tag.getDouble("speed"),
                tag.getDouble("drive"), tag.getDouble("charge"), tag.getDouble("excitation"),
                tag.getDouble("protection"), tag.getDouble("interlock"));
    }
}
