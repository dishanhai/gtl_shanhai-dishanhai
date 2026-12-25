package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.OpticalComputationHatchMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNode;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** An address identifies one placed transmitter, even when another is installed at the same position. */
public final class MillenniumTransmitter extends OpticalComputationHatchMachine {
    private static final String LINK_ID = "MillenniumLinkId";
    @Nullable private UUID linkId;

    public MillenniumTransmitter(IMachineBlockEntity holder) {
        super(holder, true);
    }

    @Override public boolean replacePartModelWhenFormed() { return false; }

    public Address address() {
        if (linkId == null) {
            linkId = UUID.randomUUID();
            markDirty();
        }
        return new Address(getLevel().dimension().location(), getPos().immutable(), linkId);
    }

    public record Address(ResourceLocation dimension, BlockPos pos, UUID id) {
        public CompoundTag save() {
            var tag = new CompoundTag();
            tag.putString("Dimension", dimension.toString());
            tag.putLong("Pos", pos.asLong());
            tag.putUUID("Id", id);
            return tag;
        }

        @Nullable
        public static Address read(@Nullable CompoundTag tag) {
            if (tag == null || !tag.contains("Pos", Tag.TAG_LONG) || !tag.hasUUID("Id")) return null;
            String name = tag.getString("Dimension");
            var dimension = ResourceLocation.tryParse(name);
            if (dimension == null || !dimension.toString().equals(name)) return null;
            return new Address(dimension, BlockPos.of(tag.getLong("Pos")), tag.getUUID("Id"));
        }

        @Nullable
        public MillenniumTransmitter resolve(ServerLevel level) {
            if (!level.dimension().location().equals(dimension) || !level.isInWorldBounds(pos)) return null;
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null || !(MetaMachine.getMachine(chunk, pos) instanceof MillenniumTransmitter transmitter)
                    || transmitter.isInValid() || !id.equals(transmitter.linkId)) return null;
            return transmitter;
        }
    }

    @Nullable
    ComputationNode wirelessNode() {
        if (isInValid() || !isFormed() || !(getLevel() instanceof ServerLevel level)) return null;
        // GTL enumerates controllers via getControllers(), which can otherwise load a remote chunk.
        for (var pos : controllerPositions) {
            if (!level.hasChunkAt(pos)) return null;
        }
        return computationContainer instanceof ComputationNode node ? node : null;
    }

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        if (!forDrop && linkId != null) tag.putUUID(LINK_ID, linkId);
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        linkId = tag.hasUUID(LINK_ID) ? tag.getUUID(LINK_ID) : null;
    }
}
