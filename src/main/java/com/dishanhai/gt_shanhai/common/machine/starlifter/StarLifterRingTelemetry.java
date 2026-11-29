package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterVisualState.Mode;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

/** Authoritative targets and transition anchors. The renderer samples them on the game clock. */
public record StarLifterRingTelemetry(int load, int tier, int nodes, float fromLoad, float fromTier,
                                     float fromScan, float fromField, long since, long waveSince, int waveNode,
                                     double wavePhase, long nodeAnchor, long nodeSince) {
    private static final int WAVE_INTERVAL = 48;
    // 12 five-bit opening fractions, captured only when the interlock mask changes.
    private static final long OPEN_NODES = (1L << 60) - 1;

    static StarLifterRingTelemetry initial(Mode mode, int load, int tier) {
        return new StarLifterRingTelemetry(load, tier, 0, (float) load / 16, tier, scanTarget(mode),
                fieldTarget(mode), 0, Long.MIN_VALUE, -1, 0, OPEN_NODES, 0);
    }

    StarLifterRingTelemetry retarget(StarLifterVisualState previous, Mode next, int load, int tier, int nodes,
                                    boolean settled, long tick) {
        var mode = previous.mode();
        boolean changed = next != mode || load != this.load || tier != this.tier || nodes != this.nodes;
        boolean wave = (waveSince == Long.MIN_VALUE || tick - waveSince >= WAVE_INTERVAL)
                && (settled || Math.abs(load - this.load) >= 5 || next != mode && hasWave(next) || nodes != this.nodes);
        if (!changed && !wave) return this;
        boolean nodesChanged = nodes != this.nodes;
        int source = nodes != 0 ? Integer.numberOfTrailingZeros(nodes) : settled ? Math.floorMod(tick, 12) : -1;
        return new StarLifterRingTelemetry(load, tier, nodes, loadAt(tick), tierAt(tick), scanAt(mode, tick),
                fieldAt(mode, tick), tick, wave ? tick : waveSince, wave ? source : waveNode,
                wave ? previous.ringTicks(tick) : wavePhase, nodesChanged ? sampleNodes(tick) : nodeAnchor,
                nodesChanged ? tick : nodeSince);
    }

    private static boolean hasWave(Mode mode) {
        return switch (mode) {
            case SCANNING, RUNNING, HIGH_LOAD, LIMIT_LOAD, OVERLOAD, FAULT, DEPLETED -> true;
            default -> false;
        };
    }

    private static float scanTarget(Mode mode) { return mode == Mode.SCANNING ? 1 : 0; }

    private static float fieldTarget(Mode mode) {
        return switch (mode) {
            case SCANNING -> .58f;
            case RUNNING -> .33f;
            case HIGH_LOAD -> .69f;
            case LIMIT_LOAD -> 1f;
            case OVERLOAD -> .79f;
            case DEPLETED -> .08f;
            default -> 0f;
        };
    }

    public float loadAt(double tick) { return sample(fromLoad, load / 16f, tick, 24); }
    public float tierAt(double tick) { return sample(fromTier, tier, tick, 44); }
    public float scanAt(Mode mode, double tick) { return sample(fromScan, scanTarget(mode), tick, 18); }
    public float fieldAt(Mode mode, double tick) { return sample(fromField, fieldTarget(mode), tick, 28); }
    public float waveAt(double tick) {
        return waveSince == Long.MIN_VALUE ? 1f : (float) Math.clamp((tick - waveSince) / 44, 0, 1);
    }

    public float nodeBlendAt(double tick) {
        float t = (float) Math.clamp((tick - nodeSince) / 16, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private long sampleNodes(long tick) {
        float blend = nodeBlendAt(tick);
        long sample = 0;
        for (int bay = 0; bay < StarLifterGeometry.COLLECTOR_COUNT; bay++) {
            int shift = bay * 5;
            int from = (int) (nodeAnchor >>> shift) & 31;
            int to = (nodes & 1 << bay) == 0 ? 31 : 0;
            sample |= (long) Math.round(from + (to - from) * blend) << shift;
        }
        return sample;
    }

    private float sample(float from, float to, double tick, int duration) {
        double elapsed = Math.max(0, tick - since);
        // Rebasing an unchanged target does not slow it down when other telemetry changes mid-flight.
        return from + (to - from) * (float) -Math.expm1(-5 * elapsed / duration);
    }

    void write(FriendlyByteBuf buffer) {
        buffer.writeByte(load).writeByte(tier).writeShort(nodes);
        buffer.writeFloat(fromLoad).writeFloat(fromTier).writeFloat(fromScan).writeFloat(fromField);
        buffer.writeLong(since).writeLong(waveSince).writeByte(waveNode).writeDouble(wavePhase);
        buffer.writeLong(nodeAnchor).writeLong(nodeSince);
    }

    static StarLifterRingTelemetry read(FriendlyByteBuf buffer) {
        return new StarLifterRingTelemetry(buffer.readUnsignedByte(), buffer.readUnsignedByte(), buffer.readUnsignedShort(),
                buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(),
                buffer.readLong(), buffer.readLong(), buffer.readByte(), buffer.readDouble(), buffer.readLong(), buffer.readLong());
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putInt("Load", load);
        tag.putInt("Tier", tier);
        tag.putInt("Nodes", nodes);
        tag.putFloat("FromLoad", fromLoad);
        tag.putFloat("FromTier", fromTier);
        tag.putFloat("FromScan", fromScan);
        tag.putFloat("FromField", fromField);
        tag.putLong("Since", since);
        tag.putLong("Wave", waveSince);
        tag.putInt("WaveNode", waveNode);
        tag.putDouble("WavePhase", wavePhase);
        tag.putLong("NodeAnchor", nodeAnchor);
        tag.putLong("NodeSince", nodeSince);
        return tag;
    }

    static StarLifterRingTelemetry load(CompoundTag tag) {
        return new StarLifterRingTelemetry(tag.getInt("Load"), tag.getInt("Tier"), tag.getInt("Nodes"),
                tag.getFloat("FromLoad"), tag.getFloat("FromTier"), tag.getFloat("FromScan"), tag.getFloat("FromField"),
                tag.getLong("Since"), tag.getLong("Wave"), tag.getInt("WaveNode"), tag.getDouble("WavePhase"),
                tag.contains("NodeAnchor") ? tag.getLong("NodeAnchor") : OPEN_NODES, tag.getLong("NodeSince"));
    }
}
