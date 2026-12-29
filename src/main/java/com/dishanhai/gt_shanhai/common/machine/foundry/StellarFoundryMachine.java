package com.dishanhai.gt_shanhai.common.machine.foundry;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.client.renderer.machine.StellarFoundryRenderer;
import com.dishanhai.gt_shanhai.common.branding.BrandMachinePanel;
import com.dishanhai.gt_shanhai.common.machine.EnergyHatchPower;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import net.minecraft.network.chat.Component;
import org.gtlcore.gtlcore.api.machine.ISuspendableMachine;
import org.gtlcore.gtlcore.api.recipe.IAdvancedContentModifier;
import org.gtlcore.gtlcore.api.recipe.IGTRecipe;
import org.gtlcore.gtlcore.api.recipe.IParallelLogic;
import org.gtlcore.gtlcore.api.recipe.RecipeExtensionCopier;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import org.gtlcore.gtlcore.common.machine.multiblock.electric.WorkableElectricMultipleRecipesMachine;
import org.gtlcore.gtlcore.common.machine.trait.MultipleRecipesLogic;

public final class StellarFoundryMachine extends WorkableElectricMultipleRecipesMachine {
    public static final String ID = "stellar_foundry";
    private static final String TEXT = "gt_shanhai.multiblock." + ID + ".";
    private boolean disconnecting;

    public StellarFoundryMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    public static MultiblockMachineDefinition register() {
        return GTDishanhaiRegistration.REGISTRATE
                .multiblock(ID, StellarFoundryMachine::new)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .tier(GTValues.UEV)
                .recipeTypes(DShanhaiRecipeTypes.STELLAR_FOUNDRY)
                .pattern(StellarFoundryStructure::pattern)
                .appearanceBlock(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST)
                .renderer(() -> new StellarFoundryRenderer())
                .tooltips(Component.translatable(TEXT + "tooltip.0"), Component.translatable(TEXT + "tooltip.1"),
                        Component.translatable(TEXT + "tooltip.4"), Component.translatable(TEXT + "tooltip.2"),
                        Component.translatable(TEXT + "tooltip.3"))
                .register();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (getLevel() != null && getLevel().isClientSide()) StellarFoundryRenderer.track(this);
    }

    @Override
    public void onUnload() {
        if (getLevel() != null && getLevel().isClientSide()) StellarFoundryRenderer.untrack(this);
        super.onUnload();
    }

    @Override
    public Widget createUIWidget() {
        return BrandMachinePanel.attach(super.createUIWidget(), getDefinition().getId());
    }

    @Override
    public int getMaxParallel() {
        return StellarFoundryStructure.SECTORS;
    }

    @Override
    protected RecipeLogic createRecipeLogic(Object... args) {
        return new CastingLogic(this);
    }

    @Override
    public void onStructureInvalid() {
        disconnecting = true;
        try {
            super.onStructureInvalid();
        } finally {
            disconnecting = false;
        }
    }

    /** One die per pair of chambers. Reserve space for the complete batch before charging either fluid. */
    private static final class CastingLogic extends MultipleRecipesLogic {
        private final StellarFoundryMachine foundry;

        CastingLogic(StellarFoundryMachine foundry) {
            super(foundry);
            this.foundry = foundry;
        }

        @Override
        public void findAndHandleRecipe() {
            if (!foundry.isRecipeLogicAvailable() || !machine.hasProxies() || isSuspend()) return;
            lastRecipe = null;
            lastOriginRecipe = null;
            setRecipeStatus(null);
            var locked = isLock() ? getLockRecipe() : null;
            var recipe = machine.getRecipeType().getLookup().find(machine, candidate ->
                    (locked == null || locked.id.equals(candidate.id))
                            && IGTRecipe.of(candidate).getEuTier() <= foundry.getTier()
                            && candidate.checkConditions(this).isSuccess()
                            && RecipeRunnerHelper.matchRecipe(machine, candidate));
            if (recipe == null) return;
            long eut = RecipeHelper.getInputEUt(recipe);
            if (eut <= 0 || eut > foundry.getMaxVoltage()) return;
            long power = Math.max(foundry.getMaxVoltage(), EnergyHatchPower.totalSteadyPowerPerTick(foundry));
            long limit = Math.min(foundry.getMaxParallel(), power / eut);
            long fit = IParallelLogic.getParallel(machine, recipe, limit);
            // The actual stored charge and free output slots can both be below the hatch ratings.
            for (long lanes = fit; lanes > 0; lanes--) {
                GTRecipe batch = recipe.copy(IAdvancedContentModifier.preciseMultiplier(lanes), false);
                RecipeExtensionCopier.copy(recipe, batch);
                IGTRecipe.of(batch).setRealParallels(lanes);
                if (RecipeHelper.getInputEUt(batch) != eut * lanes || !batch.matchTickRecipe(machine).isSuccess()
                        || !RecipeRunnerHelper.matchRecipeInputNocache(machine, batch)
                        || !RecipeRunnerHelper.matchRecipeOutput(machine, batch)) continue;
                setupRecipe(batch);
                if (isWorking() && isLock()) setLockRecipe(recipe);
                return;
            }
        }

        @Override
        public void resetRecipeLogic() {
            // Replacing a hatch pauses an already paid cast. GT persists the batch on the controller.
            if (foundry.disconnecting && (isSuspend() || lastRecipe != null && duration > 0)) {
                markLastRecipeDirty();
                updateTickSubscription();
                return;
            }
            super.resetRecipeLogic();
        }

        @Override
        public void onRecipeFinish() {
            if (lastRecipe == null || duration <= 0 || progress < duration) return;
            if (!RecipeRunnerHelper.matchRecipeOutput(machine, lastRecipe)
                    || !RecipeRunnerHelper.handleRecipeOutput(machine, lastRecipe)) {
                setWaiting(Component.translatable(TEXT + "output_full"));
                return;
            }
            lastRecipe.postWorking(machine);
            machine.afterWorking();
            setStatus(Status.IDLE);
            super.resetRecipeLogic();
            if (machine instanceof ISuspendableMachine stop && stop.gtlcore$isSuspendAfterFinish()) {
                stop.gtlcore$setSuspendAfterFinish(false);
                setStatus(Status.SUSPEND);
            } else {
                findAndHandleRecipe();
            }
        }
    }
}
