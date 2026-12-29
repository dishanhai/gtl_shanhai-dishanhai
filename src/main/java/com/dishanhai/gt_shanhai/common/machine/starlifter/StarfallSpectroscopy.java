package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.dishanhai.gt_shanhai.common.item.StarfallItems;
import com.dishanhai.gt_shanhai.common.item.StarfallRecovery.Result;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashMap;

import static java.math.BigInteger.ONE;

/** One manually deposited sample travels with the site's other saved batch inputs. */
final class StarfallSpectroscopy {
    private static final ResourceLocation DENSE_NEUTRON = ResourceLocation.fromNamespaceAndPath("gtceu", "dense_neutron_plasma");

    private StarfallSpectroscopy() {}

    private static final class Sample {
        static final AEItemKey KEY = AEItemKey.of(StarfallItems.NEUTRON.asStack());
    }

    static boolean isSample(AEKey key) { return Sample.KEY.equals(key); }

    static boolean queued(StellarBatchLedger<AEKey> stock) { return stock.hasInput(Sample.KEY); }

    static Result load(StarLifterControllerMachine machine, ServerPlayer operator) {
        var level = operator.serverLevel();
        var runtime = machine.evolution();
        var site = runtime.site(level);
        if (site == null) return Result.OMEGA;
        if (!machine.canManageEvolution(operator, site.owner)) return Result.DENIED;
        var data = StellarEvolutionSavedData.get(level.getServer());
        if (!data.available() || !StellarEvolutionSavedData.canMutate()) return Result.DENIED;
        if (queued(site.stock)) return Result.QUEUED;
        var rules = StellarEvolutionConfig.current();
        if (rules == null || !machine.isWorkingEnabled() || !machine.isStructureAvailable()
                || !StellarPlasmaSpectrum.ID.equals(site.harvestRecipe) || site.pendingHarvestRecipe != null
                || site.stock.sequence() == Long.MAX_VALUE || data.star(site.home).artificial()) return Result.OMEGA;
        var progress = data.progress(site.owner);
        int stage = progress.operatingStage(rules, runtime.structure(level, site));
        if (StellarPlasmaSpectrum.unlocked(stage) != StellarPlasmaSpectrum.Group.CORE
                || stage < StellarEvolutionConfig.harvestRecipes().getOrDefault(site.harvestRecipe, Integer.MAX_VALUE)
                || runtime.harvest(level, site.harvestRecipe) == null
                || StellarEvolutionRuntime.activeStars(data, site, rules, progress, stage).stream()
                        .noneMatch(star -> star.reserve().remaining().signum() > 0)) return Result.OMEGA;

        var inventory = operator.getInventory();
        int selected = inventory.selected;
        var held = inventory.items.get(selected);
        if (!held.is(StarfallItems.NEUTRON.get())) return Result.DENIED;
        var before = held.copy();
        try (var journal = new StellarPortJournal()) {
            journal.watchUpgrade(level, operator, null, () -> {
                inventory.items.set(selected, before);
                inventory.setChanged();
                site.stock.undoSingleDeposit(Sample.KEY);
            });
            site.stock.depositInput(Sample.KEY, 1);
            held.shrink(1);
            inventory.setChanged();
            data.commit(level, StellarEvolutionSavedData.Commit.TRANSFER, journal);
        }
        return Result.LOADED;
    }

    static StellarHarvestRecipe enrich(StellarHarvestRecipe plan) {
        var dense = plan.settlement().outputs().keySet().stream()
                .filter(key -> key instanceof AEFluidKey fluid && DENSE_NEUTRON.equals(fluid.getId()))
                .findFirst().orElseThrow(); // StellarPlasmaSpectrum.validate requires all 35 outputs.
        return new StellarHarvestRecipe(plan.source(), enrich(plan.settlement(), Sample.KEY, dense), plan.catalysts());
    }

    static <K> StellarBatchLedger.Recipe<K> enrich(StellarBatchLedger.Recipe<K> base, K sample, K fluid) {
        var inputs = new LinkedHashMap<>(base.inputs());
        var outputs = new LinkedHashMap<>(base.outputs());
        if (inputs.putIfAbsent(sample, ONE) != null || !outputs.containsKey(fluid)) {
            throw new IllegalArgumentException("Incompatible stellar spectrum");
        }
        outputs.put(fluid, outputs.get(fluid).shiftLeft(1));
        return new StellarBatchLedger.Recipe<>(inputs, outputs, base.energy(), base.reserve(), base.researchRate(),
                base.reserveCost());
    }
}
