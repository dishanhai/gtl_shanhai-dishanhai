package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEKey;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.Map;

/** Amounts committed by one successful harvest, before export to the hatches. */
public record StellarBatchReceipt(ResourceLocation recipe, long parallel, int duration, BigInteger energy,
                                  Map<AEKey, BigInteger> inputs, Map<AEKey, BigInteger> outputs) {
    static StellarBatchReceipt settled(ResourceLocation recipe, StellarBatchLedger.Recipe<AEKey> job,
                                       int duration, long parallel) {
        var jobs = BigInteger.valueOf(parallel);
        return new StellarBatchReceipt(recipe, parallel, duration, job.energy().multiply(jobs),
                multiply(job.inputs(), jobs), multiply(job.outputs(), jobs));
    }

    private static Map<AEKey, BigInteger> multiply(Map<AEKey, BigInteger> amounts, BigInteger jobs) {
        var totals = new LinkedHashMap<AEKey, BigInteger>();
        amounts.forEach((key, amount) -> totals.put(key, amount.multiply(jobs)));
        return totals;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Recipe", recipe.toString());
        tag.putLong("Parallel", parallel);
        tag.putInt("Duration", duration);
        tag.putString("Energy", energy.toString());
        StellarEvolutionSavedData.saveStock(tag, "Inputs", inputs);
        StellarEvolutionSavedData.saveStock(tag, "Outputs", outputs);
        return tag;
    }

    /** The latest admission result can be zero while a previous successful receipt still exists. */
    static void writeParallelTelemetry(CompoundTag target, long latestAdmission, CompoundTag lastHarvest) {
        target.putLong("parallel", latestAdmission);
        var parallel = lastHarvest.getLong("Parallel");
        var recipe = lastHarvest.getString("Recipe");
        if (lastHarvest.contains("Parallel", Tag.TAG_LONG) && parallel > 0
                && lastHarvest.getInt("Duration") > 0 && !recipe.isBlank() && ResourceLocation.tryParse(recipe) != null) {
            target.putLong("lastSettledParallel", parallel);
        } else {
            target.remove("lastSettledParallel");
        }
    }

    public static StellarBatchReceipt read(CompoundTag tag) {
        long parallel = tag.getLong("Parallel");
        int duration = tag.getInt("Duration");
        if (parallel <= 0 || duration <= 0) return null;
        var recipe = ResourceLocation.tryParse(tag.getString("Recipe"));
        if (recipe == null) return null;
        try {
            return new StellarBatchReceipt(recipe, parallel, duration, StellarEvolutionSavedData.amount(tag, "Energy"),
                    StellarEvolutionSavedData.readStock(tag, "Inputs"), StellarEvolutionSavedData.readStock(tag, "Outputs"));
        } catch (IllegalArgumentException invalidAmountsOrUnavailableKey) {
            return null;
        }
    }
}
