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
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNode;
import org.jetbrains.annotations.Nullable;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch.CWU_PER_TICK;

/** Research input with an optional wireless transmitter in addition to the GT optical port. */
public final class MillenniumResearchHatch extends OpticalComputationHatchMachine {
    private static final String ID = "millennium_research_hatch";
    private static final String LINK = "MillenniumTransmitter";
    @Nullable private MillenniumTransmitter.Address address;
    @Nullable private Tag unreadableLink;

    public MillenniumResearchHatch(IMachineBlockEntity holder) {
        super(holder, false);
    }

    @Override
    public boolean replacePartModelWhenFormed() { return false; }

    @Override
    public boolean canShared() { return false; }

    public boolean isBound() { return address != null || hasInvalidLink(); }

    public boolean hasInvalidLink() { return unreadableLink != null; }

    public void bind(MillenniumTransmitter transmitter) {
        address = transmitter.address();
        unreadableLink = null;
        markDirty();
    }

    public boolean unbind() {
        if (!isBound()) return false;
        address = null;
        unreadableLink = null;
        markDirty();
        return true;
    }

    @Nullable
    ComputationNode wirelessNode() {
        if (address == null || !(getLevel() instanceof ServerLevel level)) return null;
        var transmitter = address.resolve(level);
        return transmitter == null ? null : transmitter.wirelessNode();
    }

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        if (forDrop) return;
        if (address != null) tag.put(LINK, address.save());
        else if (unreadableLink != null) tag.put(LINK, unreadableLink.copy());
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        address = MillenniumTransmitter.Address.read(tag.getCompound(LINK));
        // Only a missing selection enables the cable. Keep an unreadable one until explicitly unpaired.
        Tag stored = tag.get(LINK);
        unreadableLink = address == null && stored != null ? stored.copy() : null;
    }

    public static MachineDefinition register() {
        return MachineBuilder.create(GTDishanhaiRegistration.REGISTRATE, ID, MachineDefinition::createDefinition,
                        MillenniumResearchHatch::new, MetaMachineBlock::new, MetaMachineItem::new,
                        MetaMachineBlockEntity::createBlockEntity)
                .rotationState(RotationState.ALL)
                .modelRenderer(() -> new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/" + ID))
                .tooltips(Component.translatable("gt_shanhai.millennium_research_hatch.connection", CWU_PER_TICK),
                        Component.translatable("gt_shanhai.millennium_research_hatch.heliolift"),
                        Component.translatable("gt_shanhai.millennium_research_hatch.bonus",
                                MillenniumResearch.bonusPercent(8), MillenniumResearch.bonusPercent(10),
                                MillenniumResearch.bonusPercent(12)))
                .register();
    }
}
