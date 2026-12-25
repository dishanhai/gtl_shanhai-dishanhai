package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

import java.util.Arrays;
import java.util.UUID;

/** One controller's paid work. Only completed blocks are submitted to the owner's ledger. */
public final class PulseMining {
    public static final int SAVE = 0, FAST = 1, TRACE = 2;
    public static final int CELLS = 12, HASHES = 1_600, THRESHOLD = 1_280;
    private static final int SCHEMA = 1;
    private static final int[] PULSES = {3, 7, 11};
    private static final Step IDLE = new Step(null, 0, 0, 0, false);
    private static final Result UNFINISHED = new Result(0, -1, 0);

    private UUID series = UUID.randomUUID();
    private long blocks;
    private int cell = 1, progress, initialCarry;
    // Three weights (generation, synthesis, calculation) per pulse; split work can change colour.
    private final int[] weights = new int[9];
    private CompoundTag preserved;
    private Result receipt;

    public static int slots(MillenniumTech tech) {
        if (tech.has("c6")) return 4;
        if (tech.has("c5")) return 3;
        if (tech.has("c4")) return 2;
        return tech.has("c1") ? 1 : 0;
    }

    public static int maxTier(MillenniumTech tech) {
        return tech.has("c6") ? 2 : tech.has("c4") ? 1 : 0;
    }

    public static int rate(int tier) { return tier >= 0 && tier <= 2 ? 16 << tier : 0; }
    public static int cwuPerHash(int tier) { return tier >= 0 && tier <= 2 ? 64 << (4 * tier) : 0; }
    public static int euPerHash(int tier) { return tier >= 0 && tier <= 2 ? 131_072 << tier : 0; }

    public boolean valid() { return preserved == null; }
    public long blocks() { return blocks; }
    public int cell() { return cell; }
    public int progress() { return progress; }
    public int carry() { return strengthened() % HASHES; }
    public int bonus() { return strengthened() / HASHES; }
    UUID series() { return series; }
    boolean issued(Result result) { return result != null && result == receipt; }

    private int strengthened() {
        return initialCarry + enhanced(0) + enhanced(1) + enhanced(2);
    }

    public int enhanced(int index) {
        int offset = index * 3;
        return weights[offset] + weights[offset + 1] + weights[offset + 2];
    }

    /** On a tie prefer generation, then synthesis, then calculation. */
    public int source(int index) {
        int start = index * 3;
        int best = start;
        for (int i = start + 1; i < start + 3; i++) if (weights[i] > weights[best]) best = i;
        return weights[best] == 0 ? -1 : best - start;
    }

    private int chart() {
        int id = 0;
        for (int i = 0; i < PULSES.length; i++) {
            if (enhanced(i) < THRESHOLD) return -1;
            id = id * 3 + source(i);
        }
        return id;
    }

    /** A quotation belongs only to the cursor that issued it. Preflight never advances work. */
    public static final class Step {
        private final PulseMining origin;
        private final long block, cwu, eu;
        private final int cursor, hashes;
        private final boolean enhanced;

        private Step(PulseMining origin, int hashes, int cwuRate, int euRate, boolean enhanced) {
            this.origin = origin;
            block = origin == null ? 0 : origin.blocks;
            cursor = origin == null ? 0 : origin.cursor();
            this.hashes = hashes;
            cwu = (long) hashes * cwuRate;
            eu = (long) hashes * euRate;
            this.enhanced = enhanced;
        }

        public int hashes() { return hashes; }
        public long cwu() { return cwu; }
        public long eu() { return eu; }
        public boolean enhanced() { return enhanced; }
    }

    private int cursor() { return (cell - 1) * HASHES + progress; }

    private static int capacity(int hardware, long cwu, long eu, int cwuRate, int euRate) {
        return (int) Math.min(hardware, Math.min(cwu / cwuRate, eu / euRate));
    }

    /** Caller selects unlocked boards/tier and supplies the residual, unreserved GT budget. */
    public Step quote(int strategy, int tier, int boards, long availableCwu, long availableEU) {
        if (!valid() || blocks == Long.MAX_VALUE || strategy < SAVE || strategy > TRACE || rate(tier) == 0
                || boards < 1 || boards > 4 || availableCwu <= 0 || availableEU <= 0) return IDLE;
        int hardware = rate(tier) * boards;
        int cw = cwuPerHash(tier), eu = euPerHash(tier);
        int normal = capacity(hardware, availableCwu, availableEU, cw, eu);
        if (normal == 0) return IDLE;
        int remaining = HASHES - progress;
        if (strategy != SAVE && (cell == 3 || cell == 7 || cell == 11)) {
            int pulseCw = cw * (cell == 3 ? 4 : cell == 11 ? 2 : 1);
            int pulseEu = eu * (cell == 7 ? 4 : cell == 11 ? 2 : 1);
            int boosted = capacity(hardware, availableCwu, availableEU, pulseCw, pulseEu);
            // Compare steady rates before truncating the last tick of a cell.
            if (boosted > 0 && (strategy == TRACE || boosted == normal)) {
                return new Step(this, Math.min(boosted, remaining), pulseCw, pulseEu, true);
            }
        }
        return new Step(this, Math.min(normal, remaining), cw, eu, false);
    }

    public record Result(int coins, int chart, long block) {}

    /** Commit exactly once after both resource withdrawals have succeeded. */
    public Result advance(Step step, int source) {
        if (step == IDLE) return UNFINISHED;
        if (source < 0 || source > 2 || step.origin != this || step.block != blocks || step.cursor != cursor())
            throw new IllegalArgumentException("Invalid or stale pulse work");
        receipt = null;
        if (step.enhanced) weights[(cell / 4) * 3 + source] += step.hashes;
        progress += step.hashes;
        if (progress < HASHES) return UNFINISHED;
        progress = 0;
        if (++cell <= CELLS) return UNFINISHED;
        receipt = new Result(CELLS + bonus(), chart(), ++blocks);
        initialCarry = carry();
        Arrays.fill(weights, 0);
        cell = 1;
        return receipt;
    }

    public CompoundTag save() {
        if (preserved != null) return preserved.copy();
        var tag = new CompoundTag();
        tag.putInt("Schema", SCHEMA);
        tag.putUUID("Series", series);
        tag.putLong("Blocks", blocks);
        tag.putInt("Cell", cell);
        tag.putInt("Progress", progress);
        tag.putInt("InitialCarry", initialCarry);
        tag.putIntArray("Weights", weights.clone());
        return tag;
    }

    public static PulseMining load(CompoundTag tag) {
        var work = new PulseMining();
        if (!work.read(tag)) {
            work = new PulseMining();
            work.preserved = tag.copy();
        }
        return work;
    }

    private boolean read(CompoundTag tag) {
        if (tag.size() != 7 || !tag.contains("Schema", Tag.TAG_INT) || tag.getInt("Schema") != SCHEMA
                || !tag.hasUUID("Series") || !tag.contains("Blocks", Tag.TAG_LONG)
                || !tag.contains("Cell", Tag.TAG_INT) || !tag.contains("Progress", Tag.TAG_INT)
                || !tag.contains("InitialCarry", Tag.TAG_INT) || !tag.contains("Weights", Tag.TAG_INT_ARRAY))
            return false;
        series = tag.getUUID("Series");
        blocks = tag.getLong("Blocks");
        cell = tag.getInt("Cell");
        progress = tag.getInt("Progress");
        initialCarry = tag.getInt("InitialCarry");
        int[] values = tag.getIntArray("Weights");
        if (blocks < 0 || cell < 1 || cell > CELLS || progress < 0 || progress >= HASHES
                || initialCarry < 0 || initialCarry >= HASHES || blocks == 0 && initialCarry != 0
                || values.length != weights.length) return false;
        for (int value : values) if (value < 0 || value > HASHES) return false;
        System.arraycopy(values, 0, weights, 0, weights.length);
        for (int i = 0; i < PULSES.length; i++) {
            int paid = cell < PULSES[i] ? 0 : cell == PULSES[i] ? progress : HASHES;
            if (enhanced(i) > paid) return false;
        }
        return blocks != Long.MAX_VALUE || cursor() == 0;
    }
}
