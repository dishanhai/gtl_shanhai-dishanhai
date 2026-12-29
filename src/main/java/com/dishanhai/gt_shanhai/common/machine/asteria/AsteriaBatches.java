package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.common.machine.EnergyHatchPower;
import com.dishanhai.gt_shanhai.common.machine.thread.NativeRecipeThreadRuntime;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.ingredient.SizedIngredient;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import org.gtlcore.gtlcore.api.recipe.IAdvancedContentModifier;
import org.gtlcore.gtlcore.api.recipe.IGTRecipe;
import org.gtlcore.gtlcore.api.recipe.IParallelLogic;
import org.gtlcore.gtlcore.api.recipe.RecipeExtensionCopier;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;

import java.util.List;
import java.util.Map;

/** Only fresh GT lookups plan work. The paid GT recipe owns its lane count and CWU price across reloads. */
final class AsteriaBatches {
    private static final String LANES = "gt_shanhai:asteria_lanes";
    private static final String CWU = "gt_shanhai:asteria_cwu";

    private AsteriaBatches() {}

    record Quote(String sample, long capacity, long power, long inputs, long outputs, long fit, String reason) {
        static Quote unavailable(String sample, String reason) {
            return new Quote(sample, -1, -1, -1, -1, -1, reason);
        }

        Quote rejected() {
            return fit > 0 ? new Quote(sample, capacity, power, inputs, outputs, 0, "condition") : this;
        }

        void write(CompoundTag view) {
            view.putString("Sample", sample);
            view.putString("Reason", reason);
            view.putLong("Capacity", capacity);
            view.putLong("Power", power);
            view.putLong("Inputs", inputs);
            view.putLong("Outputs", outputs);
            view.putLong("Fit", fit);
        }
    }

    static long lanes(GTRecipe recipe) {
        return Math.max(1L, recipe.data.getLong(LANES));
    }

    static long cost(GTRecipe recipe) {
        return Math.max(0L, recipe.data.getLong(CWU));
    }

    static boolean validPayment(GTRecipe recipe) {
        var data = recipe.data;
        long minimum = AsteriaSurvey.minimumCwu(recipe.id);
        // Pre-parallel saves have neither field and predate the deep survey recipes.
        if (!data.contains(LANES) && !data.contains(CWU)) return minimum == 0 && !AsteriaDelivery.hasPayment(data);
        long price = data.getLong(CWU);
        return data.contains(LANES, Tag.TAG_LONG) && data.getLong(LANES) > 0
                && data.contains(CWU, Tag.TAG_LONG) && price >= minimum
                && (price == 0 || price >= AsteriaParallel.FIRST_BOOST);
    }

    static boolean powered(AsteriaMachine host, GTRecipe recipe) {
        long eut = energy(recipe);
        long lanes = lanes(recipe);
        return eut >= 0 && eut % lanes == 0 && AsteriaProgress.powered(host.getMaxVoltage(), eut / lanes);
    }

    private static long energy(GTRecipe recipe) {
        long sum = 0;
        for (var entry : recipe.getTickInputContents(EURecipeCapability.CAP)) {
            long value = EURecipeCapability.CAP.of(entry.getContent());
            if (value < 0 || value > Long.MAX_VALUE - sum) return -1;
            sum += value;
        }
        return sum;
    }

    static GTRecipe plan(AsteriaMachine host, GTRecipe recipe) {
        if (!(host.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !host.isFormed()) return recipe;
        var plan = host.miningPlan();
        if (!plan.allows(recipe.id)) return null;
        // GTRecipe.copy shares the data tag. Never write runtime values back to a lookup or locked recipe.
        recipe.data = recipe.data.copy();
        recipe.data.remove(LANES);
        recipe.data.remove(CWU);
        long eut = energy(recipe);
        long base = host.baseParallel();
        var threads = NativeRecipeThreadRuntime.of(host.getRecipeLogic());
        long reserved = threads != null && threads.isAdmitting() ? threads.reservedParallel() : 0L;
        // Remaining CWU already excludes active payments. Unboosted lanes still share the same base.
        long freeReserved = reserved == 0 ? 0 : threads.reservedParallel(paid -> cost(paid) == 0);
        long budget = Math.min(plan.cwu(), host.computationAvailable());
        long capacity = budget < AsteriaSurvey.minimumCwu(recipe.id) ? 0
                : AsteriaParallel.available(base, budget, reserved, freeReserved);
        String id = recipe.id.toString();
        if (!AsteriaProgress.powered(host.getMaxVoltage(), eut)) {
            host.quote(new Quote(id, capacity, 0, -1, -1, 0, "voltage"));
            return null;
        }
        long power = eut == 0 ? Long.MAX_VALUE
                : Math.max(host.getMaxVoltage(), EnergyHatchPower.totalSteadyPowerPerTick(host)) / eut;
        if (eut > 0 && threads != null && threads.isAdmitting()) {
            power = Math.min(power, threads.remainingVoltage(host.getOverclockVoltage()) / eut);
        }
        long target = host.orderLimit(recipe);
        long survey = host.surveyLimit(recipe.id);
        long limit = NativeRecipeThreadRuntime.limitParallel(Math.min(Math.min(power, capacity), Math.min(target, survey)));
        if (!recipe.tickOutputs.isEmpty()
                || recipe.getTickInputContents(EURecipeCapability.CAP).stream().anyMatch(e -> e.chance != e.maxChance)
                || recipe.tickInputs.keySet().stream().anyMatch(cap -> cap != EURecipeCapability.CAP)) {
            limit = Math.min(1, limit);
        } else if (limit > 1) limit = bound(recipe.outputs, bound(recipe.inputs, limit));
        long inputs = -1, outputs = -1;
        if (limit > 0) {
            // A direct lookup by id has not passed the native one-lane predicate yet.
            if (!RecipeRunnerHelper.matchRecipeInputNocache(host, AsteriaDelivery.copyForMining(recipe))) inputs = 0;
            else if (limit == 1) inputs = 1;
            else {
                long upper = Math.max(1, Math.min(limit, IParallelLogic.getMaxParallel(host, recipe, limit)));
                inputs = AsteriaParallel.fit(upper, count -> {
                    var batch = scale(recipe, count);
                    return RecipeHelper.getInputEUt(batch) == eut * count
                            && RecipeRunnerHelper.matchRecipeInputNocache(host, batch);
                });
            }
            if (inputs > 0) {
                double multiplier = host.outputMultiplier();
                outputs = fitOutputs(inputs, count -> RecipeRunnerHelper.matchRecipeOutput(host,
                        outputPreview(recipe, count, multiplier)));
            }
            // Nameplate EU/t can exceed the energy actually available to the next paid tick.
            if (outputs > 0 && eut > 0 && recipe.tickInputs.size() == 1 && recipe.tickOutputs.isEmpty()) {
                var candidate = outputs == 1 ? AsteriaDelivery.copyForMining(recipe) : scale(recipe, outputs);
                if (!candidate.matchTickRecipe(host).isSuccess()) {
                    power = outputs > 1 && AsteriaDelivery.copyForMining(recipe).matchTickRecipe(host).isSuccess()
                            ? AsteriaParallel.fit(outputs - 1, count -> scale(recipe, count).matchTickRecipe(host).isSuccess())
                            : 0;
                    limit = power;
                }
            }
        }
        var quote = evaluate(id, plan, capacity, power, target, survey, limit, inputs, outputs);
        host.quote(quote);
        long lanes = quote.fit;
        if (lanes == 0) return null;
        var batch = lanes == 1 ? recipe : scale(recipe, lanes);
        batch.data = recipe.data.copy();
        batch.data.putLong(LANES, lanes);
        batch.data.putLong(CWU, Math.max(AsteriaSurvey.minimumCwu(recipe.id),
                AsteriaParallel.cost(base, lanes, reserved, freeReserved)));
        // A second, duration-based GTL batch expansion would overrun a finite order or deposit.
        if (plan.targeted() || survey != Long.MAX_VALUE) IGTRecipe.of(batch).setBatchProcessed(true);
        return batch;
    }

    /** Input and output values are successive simulated bounds, not extrapolated inventory readings. */
    static Quote evaluate(String id, AsteriaPlan plan, long capacity, long power, long target, long survey,
                          long limit, long inputs, long outputs) {
        long fitted = Math.max(0, Math.min(limit, Math.min(inputs, outputs)));
        boolean accepted = fitted >= plan.minimum();
        String reason;
        if (target == 0) reason = "invalid";
        else if (survey == 0) reason = "survey";
        else if (capacity == 0) reason = "cwu";
        else if (power == 0) reason = "power";
        else if (limit == 0) reason = "limit";
        else if ((inputs < limit && outputs == inputs) || inputs == 0) reason = "inputs";
        else if (outputs < inputs && outputs < limit) reason = "outputs";
        else if (target <= fitted) reason = "ready";
        else if (fitted == survey) reason = "survey";
        else if (fitted == power) reason = "power";
        else if (fitted == capacity) reason = "cwu";
        else reason = accepted ? "limit" : "minimum";
        return new Quote(id, capacity, power, inputs, outputs, accepted ? fitted : 0, reason);
    }

    static long fitOutputs(long inputs, java.util.function.LongPredicate accepts) {
        return inputs > 0 && accepts.test(1) ? AsteriaParallel.fit(inputs, accepts) : 0;
    }

    /** Preview only. setupRecipe owns the real hub multiplication, including per-row rounding. */
    static GTRecipe outputPreview(GTRecipe source, long lanes, double multiplier) {
        var batch = lanes == 1 ? AsteriaDelivery.copyForMining(source) : scale(source, lanes);
        return multiplier > 1
                ? AsteriaDelivery.forOutputCheck(batch.copy(ContentModifier.multiplier(multiplier), false)) : batch;
    }

    private static GTRecipe scale(GTRecipe source, long lanes) {
        var batch = source.copy(IAdvancedContentModifier.preciseMultiplier(lanes), false);
        RecipeExtensionCopier.copy(source, batch);
        IGTRecipe.of(batch).setRealParallels(lanes);
        return batch;
    }

    /** Bound each IO before multiplication, including merged stacks. Leave special capabilities to their owner. */
    private static long bound(Map<RecipeCapability<?>, List<Content>> io, long limit) {
        for (var group : io.entrySet()) {
            long total = 0;
            for (var entry : group.getValue()) {
                if (entry.chance == 0) continue;
                if (entry.chance != entry.maxChance) return 1;
                long size;
                if (group.getKey() == FluidRecipeCapability.CAP) {
                    size = FluidRecipeCapability.CAP.of(entry.getContent()).getAmount();
                } else if (group.getKey() == ItemRecipeCapability.CAP) {
                    var item = ItemRecipeCapability.CAP.of(entry.getContent());
                    if (AsteriaDelivery.randomCount(item) != null) return 1;
                    size = item instanceof LongIngredient wide ? wide.getActualAmount()
                            : item instanceof SizedIngredient sized ? sized.getAmount() : 1;
                } else return 1;
                if (size <= 0 || size > Long.MAX_VALUE - total) return 1;
                total += size;
            }
            if (total > 0) limit = Math.min(limit, Long.MAX_VALUE / total);
        }
        return limit;
    }
}
