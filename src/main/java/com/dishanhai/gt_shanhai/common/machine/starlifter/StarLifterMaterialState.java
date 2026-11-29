package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.network.FriendlyByteBuf;

/** A material update is separate from operating telemetry and carries only compact atlas samples. */
public final class StarLifterMaterialState {
    public static final int DURATION = 112;
    private static final int SETTLED = 127;
    private static final int PRECISION = 32;

    private final byte[] cells;
    private final long tick;
    private final int networkTier;
    private final float previousNetwork;
    private final long networkSince;

    private StarLifterMaterialState(byte[] cells, long tick, int networkTier, float previousNetwork, long networkSince) {
        this.cells = cells;
        this.tick = tick;
        this.networkTier = networkTier;
        this.previousNetwork = previousNetwork;
        this.networkSince = networkSince;
    }

    static StarLifterMaterialState initial(byte[] tiers, int networkTier, long tick) {
        byte[] cells = new byte[tiers.length * 3];
        for (int i = 0; i < tiers.length; i++) {
            cells[3 * i] = tiers[i];
            cells[3 * i + 1] = (byte) (tiers[i] * PRECISION);
            cells[3 * i + 2] = SETTLED;
        }
        return new StarLifterMaterialState(cells, tick, networkTier, networkTier, tick - DURATION);
    }

    StarLifterMaterialState update(byte[] values, int tier, long now) {
        boolean changed = tier != networkTier;
        for (int i = 0; !changed && i < values.length; i++) changed = cells[3 * i] != values[i];
        if (!changed) return this;
        byte[] next = cells.clone();
        for (int i = 0; i < values.length; i++) {
            int index = i * 3;
            int age = (int) Math.clamp(now - tick + age(i), 0, SETTLED);
            if (target(i) != values[i]) {
                next[index] = values[i];
                // Removing a cell or adding a newly available cell settles its coverage immediately.
                boolean upgrade = target(i) > 0 && values[i] > target(i);
                next[index + 1] = (byte) Math.round(PRECISION * (upgrade ? sample(i, age) : values[i]));
                age = upgrade ? 0 : SETTLED;
            }
            next[index + 2] = (byte) age;
        }
        boolean upgraded = tier > networkTier;
        return new StarLifterMaterialState(next, now, tier,
                tier == networkTier ? previousNetwork : upgraded ? networkAt(now) : tier,
                tier == networkTier ? networkSince : upgraded ? now : now - DURATION);
    }

    private float sample(int slot, int age) {
        float phase = Math.clamp((age - StarLifterMaterialLayout.delay(slot) - 10) / 41f, 0, 1);
        return from(slot) + (target(slot) - from(slot)) * phase * phase * (3 - 2 * phase);
    }

    public int size() { return cells.length / 3; }
    public int target(int slot) { return Byte.toUnsignedInt(cells[slot * 3]); }
    public float from(int slot) { return Byte.toUnsignedInt(cells[slot * 3 + 1]) / (float) PRECISION; }
    public int age(int slot) { return Byte.toUnsignedInt(cells[slot * 3 + 2]); }
    public long tick() { return tick; }
    public int networkTier() { return networkTier; }
    public float previousNetwork() { return previousNetwork; }

    public float networkAge(double now) {
        return (float) Math.clamp(now - networkSince, 0, DURATION);
    }

    private float networkAt(double now) {
        float phase = networkAge(now) / DURATION;
        return previousNetwork + (networkTier - previousNetwork) * phase * phase * (3 - 2 * phase);
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeLong(tick).writeByte(networkTier).writeFloat(previousNetwork).writeLong(networkSince);
        buffer.writeByteArray(cells);
    }

    public static StarLifterMaterialState read(FriendlyByteBuf buffer) {
        long tick = buffer.readLong();
        int tier = buffer.readUnsignedByte();
        float from = buffer.readFloat();
        long since = buffer.readLong();
        byte[] cells = buffer.readByteArray(StarLifterMaterialLayout.MAX_SLOTS * 3);
        if (cells.length != StarLifterMaterialLayout.size() * 3 || tier < 1 || tier > 4 || !(from >= 1 && from <= 4)) {
            throw new IllegalArgumentException("Invalid Star Lifter material snapshot");
        }
        return new StarLifterMaterialState(cells, tick, tier, from, since);
    }
}
