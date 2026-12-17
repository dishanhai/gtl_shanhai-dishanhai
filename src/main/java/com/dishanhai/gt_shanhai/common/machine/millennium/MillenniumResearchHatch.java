package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.registry.registrate.MachineBuilder;
import com.gregtechceu.gtceu.common.machine.multiblock.part.OpticalComputationHatchMachine;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch.CWU_PER_TICK;

/** The dedicated wired variant of the Star Lifter's computation input. */
public final class MillenniumResearchHatch extends OpticalComputationHatchMachine {
    private static final String ID = "millennium_research_hatch";

    public MillenniumResearchHatch(IMachineBlockEntity holder) {
        super(holder, false);
    }

    @Override
    public boolean replacePartModelWhenFormed() { return false; }

    @Override
    public boolean canShared() { return false; }

    public static MachineDefinition register() {
        return MachineBuilder.create(GTDishanhaiRegistration.REGISTRATE, ID, MachineDefinition::createDefinition,
                        MillenniumResearchHatch::new, MetaMachineBlock::new, MetaMachineItem::new,
                        MetaMachineBlockEntity::createBlockEntity)
                .rotationState(RotationState.ALL)
                .modelRenderer(() -> new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/" + ID))
                .tooltips(Component.translatable("gt_shanhai.millennium_research_hatch.connection", CWU_PER_TICK),
                        Component.translatable("gt_shanhai.millennium_research_hatch.bonus",
                                MillenniumResearch.bonusPercent(8), MillenniumResearch.bonusPercent(10),
                                MillenniumResearch.bonusPercent(12)))
                .register();
    }
}
