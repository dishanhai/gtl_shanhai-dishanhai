package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialModuleRecipeLogic;
import com.dishanhai.gt_shanhai.common.machine.primordial.module.PrimordialParallelProcessingModuleBase;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;

/** Builds Millennium Stars components before a star exists, without a resonance link. */
public final class GuixuMillenniumModule extends PrimordialParallelProcessingModuleBase {
    public GuixuMillenniumModule(IMachineBlockEntity holder, Object... args) {
        super(holder, args);
    }

    @Override
    public PrimordialModuleRecipeLogic createRecipeLogic(Object... args) {
        return new PrimordialModuleRecipeLogic(this) {};
    }

    @Override
    public boolean isValidHost(MetaMachine machine) {
        return machine instanceof GuixuVisionCoreMachine && super.isValidHost(machine);
    }

    @Override
    public boolean canWorkWithoutHost() {
        return false;
    }

    @Override
    protected boolean isGuixuHostBlocked() {
        return !(getHost() instanceof GuixuVisionCoreMachine host && host.isFormed());
    }

    @Override
    protected String getMachineNameKey() {
        return "gt_shanhai.machine.guixu_millennium_module.name";
    }

    @Override
    protected String getMachineModeKey() {
        return "gtceu.recipe_type.millennium_engineering";
    }
}
