package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family;
import net.minecraft.nbt.CompoundTag;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.IntStream;

import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.*;
import static com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftTariff.*;

/** Lifetime quantities use stable recipe and material IDs. A batch is one group, quota counts rays. */
final class HelioliftIndustrialTotals {
    final Map<String, Long> completed = new LinkedHashMap<>();
    final Map<String, Long> abandoned = new LinkedHashMap<>();
    final Map<String, Long> calibrations = new LinkedHashMap<>();
    int done, lost, coils, rings, packs;
    long lostWork, ticks;
    // Progress earned in addition to paid slot-ticks. Old and legacy receipts have none.
    long extraWork;
    // An O star can archive both legacy and unified stations under the same physical tariff.
    private long unifiedTicks;

    int used() { return done + lost; }
    void pay(int slots, boolean unified) {
        ticks += slots;
        if (unified) unifiedTicks += slots;
    }

    boolean compatible(boolean unified) { return unifiedTicks == (unified ? ticks : 0); }

    BigInteger energy(HelioliftTariff price) {
        return power(price.getTier()).multiply(BigInteger.valueOf(ticks - unifiedTicks))
                .add(HelioliftEnergy.UNIFIED_PER_SLOT.multiply(BigInteger.valueOf(unifiedTicks)));
    }

    long computation() { return ticks * CWU; }

    void append(HelioliftIndustry source) {
        require(source.empty() && source.mode() == HelioliftAccount.Mode.PAUSED);
        var other = source.totals;
        merge(completed, other.completed);
        merge(abandoned, other.abandoned);
        merge(calibrations, other.calibrations);
        done += other.done;
        lost += other.lost;
        lostWork += other.lostWork;
        ticks += other.ticks;
        unifiedTicks += other.unifiedTicks;
        extraWork += other.extraWork;
        coils += other.coils;
        rings += other.rings;
        packs += other.packs;
    }

    Map<String, Long> supplies(HelioliftTariff price, int active) {
        var amounts = new LinkedHashMap<String, Long>();
        add(amounts, COIL, coils);
        add(amounts, SYNC, rings);
        add(amounts, STABILIZER, packs);
        add(amounts, WATER, water(price.getTier()) * (used() + active));
        calibrations.forEach((id, count) -> {
            add(amounts, MATRIX, count);
            for (var output : HelioliftRecipe.find(id).outputs())
                add(amounts, output.id(), count * sample(output));
        });
        return amounts;
    }

    static void outputs(Map<String, Long> amounts, HelioliftRecipe process, long count) {
        for (var product : process.outputs()) add(amounts, product.id(), count * product.amount());
    }

    Map<String, Long> produced() {
        var amounts = new LinkedHashMap<String, Long>();
        completed.forEach((id, count) -> outputs(amounts, HelioliftRecipe.find(id), count));
        return amounts;
    }

    /** Each active slot rounds up independently. Retired slots retain only their combined progress. */
    static long minimumPaid(int done, int lost, long lostWork, IntStream progress) {
        int maximum = Pace.BOTH.work();
        long retired = Math.max(lost, Math.ceilDiv(lostWork, maximum));
        return (long) done * Pace.BOTH.ticksPerBatch() + retired + progress.map(n -> Math.ceilDiv(n, maximum)).sum();
    }

    /** A live station is one installation. Closed installations retain their own rounding and samples. */
    void check(HelioliftTariff price, long stations, Map<String, Long> active, boolean closed, int... progress) {
        long finished = 0, retired = 0, working = 0, installed = 0, full = 0;
        int quota = price.getQuota();
        for (var r : HelioliftRecipe.all()) {
            long made = completed.getOrDefault(r.id(), 0L);
            long lostHere = abandoned.getOrDefault(r.id(), 0L);
            long running = active.getOrDefault(r.id(), 0L);
            long copies = calibrations.getOrDefault(r.id(), 0L);
            require(made <= quota && lostHere <= quota && running <= price.getSlots() && copies <= quota);
            long batches = made + lostHere + running;
            require(batches == 0 || r.minimum().ordinal() <= price.getTier().ordinal());
            finished += made * r.beams();
            retired += lostHere * r.beams();
            working += running * r.beams();
            if (r.family() == Family.SEPARATION || batches == 0) require(copies == 0);
            else require(copies > 0 && copies <= Math.min(stations, batches) && copies <= coils);
            installed += copies;
            if (r.family() == Family.RING) {
                full += copies;
                require(copies <= rings);
            }
        }
        require(done == finished && lost == retired && finished + retired + working <= quota);
        require(coils >= 0 && coils <= Math.min(stations, installed) && rings >= 0 && rings <= Math.min(coils, full));
        require(lostWork >= lost && lostWork <= (DURATION - 1L) * lost);
        long work = (long) done * DURATION + lostWork + Arrays.stream(progress).sum();
        require(ticks >= minimumPaid(done, lost, lostWork, Arrays.stream(progress)) && ticks <= work);
        require(unifiedTicks >= 0 && unifiedTicks <= ticks);
        require(extraWork == work - ticks && extraWork <= (Pace.BOTH.work() - 1L) * unifiedTicks);
        require(unifiedTicks == 0 || price.getTier() == HelioliftLayout.Tier.O);
        require(closed && stations > 1 || compatible(true) || compatible(false));
        long starts = finished + retired + working;
        long credit = (long) packs * PACK - starts;
        require(credit >= 0 && credit <= (PACK - 1L) * Math.min(stations, starts));
        if (!closed) require(credit < PACK);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.put("Finished", amounts(completed));
        tag.put("Retired", amounts(abandoned));
        tag.put("Calibrations", amounts(calibrations));
        tag.putInt("Done", done);
        tag.putInt("Lost", lost);
        tag.putInt("Coils", coils);
        tag.putInt("Rings", rings);
        tag.putInt("Packs", packs);
        tag.putLong("LostTicks", lostWork);
        tag.putLong("Paid", ticks);
        if (unifiedTicks > 0) tag.putLong("UnifiedPaid", unifiedTicks);
        if (extraWork > 0) tag.putLong("ExtraWork", extraWork);
        return tag;
    }

    void read(CompoundTag tag) {
        readAmounts(tag.getCompound("Finished"), completed, true);
        readAmounts(tag.getCompound("Retired"), abandoned, true);
        readAmounts(tag.getCompound("Calibrations"), calibrations, true);
        done = tag.getInt("Done");
        lost = tag.getInt("Lost");
        coils = tag.getInt("Coils");
        rings = tag.getInt("Rings");
        packs = tag.getInt("Packs");
        lostWork = tag.getLong("LostTicks");
        ticks = tag.getLong("Paid");
        unifiedTicks = tag.getLong("UnifiedPaid");
        extraWork = tag.getLong("ExtraWork");
    }

    static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid Heliolift industrial account");
    }

    static void merge(Map<String, Long> dest, Map<String, Long> source) {
        source.forEach((key, value) -> add(dest, key, value));
    }

    static void add(Map<String, Long> amounts, String key, long delta) {
        long amount = Math.addExact(amounts.getOrDefault(key, 0L), delta);
        require(amount >= 0 && amount <= HelioliftLedger.LIMIT);
        if (amount == 0) amounts.remove(key);
        else amounts.put(key, amount);
    }

    static CompoundTag amounts(Map<String, Long> amounts) {
        var tag = new CompoundTag();
        amounts.forEach(tag::putLong);
        return tag;
    }

    static void readAmounts(CompoundTag tag, Map<String, Long> dest, boolean recipes) {
        require(tag.size() <= (recipes ? HelioliftRecipe.all().size() : 128));
        for (var id : tag.getAllKeys()) {
            require(recipes ? HelioliftRecipe.find(id) != null : HelioliftIndustry.MEDIA.containsKey(id));
            long n = tag.getLong(id);
            require(n > 0 && n <= HelioliftLedger.LIMIT);
            dest.put(id, n);
        }
    }
}
