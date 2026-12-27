package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Port;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationHatch;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.capability.forge.GTCapability;
import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.UUID;

/** A removable, non-ticking connection. No inventory or economic credential is ever stored in a block. */
public final class HelioliftCoupler extends BlockEntity {
    private static final String ID = "stellar_lift_coupler";
    private static final BlockEntry<CouplerBlock> BLOCK = GTDishanhaiRegistration.REGISTRATE
            .block(ID, CouplerBlock::new).initialProperties(() -> Blocks.IRON_BLOCK)
            .item(BlockItem::new).build().register();
    private static final BlockEntityEntry<HelioliftCoupler> TYPE = GTDishanhaiRegistration.REGISTRATE
            .blockEntity(ID, HelioliftCoupler::new).validBlock(BLOCK).register();

    static void init() {}

    public static final class CouplerBlock extends Block implements EntityBlock {
        private CouplerBlock(Properties properties) { super(properties); }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return TYPE.create(pos, state); }
    }

    private record Link(UUID project, long connection, Port role) {}
    private Link link;
    private LazyOptional<?> capability = LazyOptional.empty();

    private HelioliftCoupler(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override public boolean onlyOpCanSetNbt() { return true; }

    @Override
    protected void saveAdditional(CompoundTag data) {
        super.saveAdditional(data);
        if (link != null) {
            data.putUUID("Project", link.project);
            data.putLong("Connection", link.connection);
            data.putString("Role", link.role.name());
        }
    }

    @Override
    public void load(CompoundTag data) {
        super.load(data);
        link = null;
        if (data.hasUUID("Project") && data.getLong("Connection") > 0) {
            for (var role : Port.values()) if (role.name().equals(data.getString("Role")))
                link = new Link(data.getUUID("Project"), data.getLong("Connection"), role);
        }
        refresh();
    }

    static HelioliftCoupler find(ServerLevel level, BlockPos pos) {
        var chunk = HelioliftInspection.chunk(level, pos);
        if (chunk == null || !chunk.getBlockState(pos).is(BLOCK.get())) return null;
        var be = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        return be instanceof HelioliftCoupler c && !c.isRemoved() && c.getLevel() == level && pos.equals(c.getBlockPos())
                ? c : null;
    }

    void link(Station station, Port role) {
        if (!(level instanceof ServerLevel server) || !worldPosition.equals(station.site.ports.get(role)))
            throw new IllegalStateException("Wrong Heliolift contact");
        link = new Link(station.id, station.connection, role);
        refresh();
        setChanged();
        server.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    boolean matches(Station station, Port role) {
        return link != null && link.project.equals(station.id) && link.connection == station.connection
                && link.role == role && worldPosition.equals(station.site.ports.get(role));
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        capability.invalidate();
        capability = LazyOptional.empty();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        refresh();
    }

    private void refresh() {
        capability.invalidate();
        if (link == null) {
            capability = LazyOptional.empty();
            return;
        }
        Link issued = link;
        HelioliftPorts.Access access = () -> {
            if (isRemoved() || issued != link || !(level instanceof ServerLevel server)) return null;
            return HelioliftProduction.contact(server, this, issued.project, issued.role);
        };
        capability = switch (issued.role) {
            case MATERIAL, PRODUCT -> LazyOptional.of(() -> new HelioliftPorts.Items(access, issued.role == Port.PRODUCT));
            case ENERGY -> LazyOptional.of(() -> new HelioliftPorts.Energy(access));
            case FLUID -> LazyOptional.of(() -> new HelioliftPorts.Fluids(access));
            case COMPUTER -> LazyOptional.of(Receiver::new);
        };
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> type, @Nullable Direction side) {
        if (!isRemoved() && link != null && side == link.role.outside && switch (link.role) {
            case MATERIAL, PRODUCT -> type == ForgeCapabilities.ITEM_HANDLER;
            case ENERGY -> type == GTCapability.CAPABILITY_ENERGY_CONTAINER;
            case FLUID -> type == ForgeCapabilities.FLUID_HANDLER;
            case COMPUTER -> type == GTCapability.CAPABILITY_COMPUTATION_PROVIDER;
        }) return capability.cast();
        return super.getCapability(type, side);
    }

    // The optical pipe discovers a receiver. It can never transit power or impersonate a provider.
    private static final class Receiver implements IOpticalComputationHatch {
        @Override public boolean isTransmitter() { return false; }
        @Override public int requestCWUt(int n, boolean simulate, Collection<IOpticalComputationProvider> seen) { return 0; }
        @Override public int getMaxCWUt(Collection<IOpticalComputationProvider> seen) { return 0; }
        @Override public boolean canBridge(Collection<IOpticalComputationProvider> seen) { return false; }
    }
}
