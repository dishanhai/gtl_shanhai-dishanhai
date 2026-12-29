package com.dishanhai.gt_shanhai.common.machine.starfall;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.IMachineBlock;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.utils.SupplierMemoizer;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import org.gtlcore.gtlcore.api.pattern.PatternRetryController;

import javax.annotation.Nullable;
import java.util.UUID;

/** The physical launcher owns its display. A paid flight belongs to the world even after this block unloads. */
public final class StarfallSpearMachine extends MultiblockControllerMachine implements IMachineLife {
    public static final String ID = "starfall_spear";
    private static final String TEXT = "gt_shanhai.multiblock." + ID + ".";
    private static final ManagedFieldHolder FIELDS = new ManagedFieldHolder(
            StarfallSpearMachine.class, MANAGED_FIELD_HOLDER);

    @DescSynced private volatile long pulseStart = StarfallSpearPulse.IDLE;
    @DescSynced private volatile int spectrum;
    @DescSynced private volatile int permille;
    @DescSynced private volatile int targets;
    @Nullable private UUID builder;
    private TickableSubscription chunkWatch;
    private volatile Footprint footprint;
    private MultiblockState structure;

    private record Footprint(Direction front, long[] chunks) {}

    public StarfallSpearMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    @Override
    public ManagedFieldHolder getFieldHolder() {
        return FIELDS;
    }

    @Override
    public MultiblockState getMultiblockState() {
        if (structure == null) structure = new SpearState(getLevel(), getPos());
        return structure;
    }

    private static final class SpearState extends MultiblockState {
        SpearState(Level level, BlockPos controller) {
            super(level, controller);
        }

        @Override
        public void onBlockStateChanged(BlockPos pos, BlockState state) {
            // GTLCore fix5 ignores bus/tank updates on formed machines. The spear has no
            // ports, so any GT machine in a matched non-controller cell breaks the assembly.
            if (!pos.equals(controllerPos) && world instanceof ServerLevel level && level.getServer().isSameThread()
                    && lastController instanceof StarfallSpearMachine spear && spear.isFormed() && !spear.isInValid()
                    && spear.structure == this && isPosInCache(pos) && level.hasChunkAt(pos)
                    && level.getBlockState(pos).getBlock() instanceof IMachineBlock
                    && MultiblockWorldSavedData.getOrCreate(level).mapping.get(controllerPos) == this
                    && lastController instanceof PatternRetryController retry) {
                retry.gtlcore$onStructureBlockChanged(false);
                return;
            }
            super.onBlockStateChanged(pos, state);
        }
    }

    public static MultiblockMachineDefinition register() {
        var definition = GTDishanhaiRegistration.REGISTRATE.multiblock(ID, StarfallSpearMachine::new,
                        MetaMachineBlock::new, SpearItem::new, MetaMachineBlockEntity::createBlockEntity)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .blockProp(properties -> properties.lightLevel(state -> 10))
                .tier(GTValues.UHV)
                .pattern(StarfallSpearStructure::pattern)
                .appearanceBlock(() -> DShanhaiBlocks.STARFALL_SPEAR_CASING.get())
                .renderer(() -> new com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallSpearRenderer())
                .hasTESR(true)
                .tooltips(Component.translatable(TEXT + "tooltip.0", StarfallSpearLayout.WIDTH,
                                StarfallSpearLayout.HEIGHT, StarfallSpearLayout.DEPTH),
                        Component.translatable(TEXT + "tooltip.1", StarfallSpearLayout.count('C'),
                                StarfallSpearLayout.count('R'), StarfallSpearLayout.count('E'),
                                StarfallSpearLayout.count('O')),
                        Component.translatable(TEXT + "tooltip.2"),
                        Component.translatable(TEXT + "tooltip.3", StarfallSpearPulse.DURATION_TICKS),
                        Component.translatable(TEXT + "tooltip.4"),
                        Component.translatable(TEXT + "tooltip.5"))
                .register();
        definition.setShapes(SupplierMemoizer.memoize(() -> StarfallSpearStructure.previews(definition)));
        return definition;
    }

    private static final class SpearItem extends MetaMachineItem {
        private SpearItem(IMachineBlock block, Item.Properties properties) { super(block, properties); }

        @Override
        protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, @Nullable Player player,
                                                     ItemStack stack, BlockState state) {
            return false;
        }
    }

    @Override
    public void onMachinePlaced(@Nullable LivingEntity placer, ItemStack stack) {
        if (getLevel() instanceof ServerLevel) {
            builder = placer instanceof ServerPlayer p && !(p instanceof FakePlayer) && !p.isSpectator()
                    ? p.getUUID() : null;
            markDirty();
        }
    }

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        if (builder != null && !forDrop) tag.putUUID("StarfallBuilder", builder);
        else tag.remove("StarfallBuilder");
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        builder = tag.hasUUID("StarfallBuilder") ? tag.getUUID("StarfallBuilder") : null;
    }

    boolean permits(UUID operator) { return builder == null || builder.equals(operator); }
    boolean boundTo(UUID operator) { return operator.equals(builder); }

    void bind(UUID operator) {
        if (builder == null) {
            builder = operator;
            markDirty();
        }
    }

    boolean available(boolean recheck) {
        if (!(getLevel() instanceof ServerLevel level) || !isFormed() || isInValid() || !loaded(level)) return false;
        if (recheck && !checkPatternWithLock()) {
            invalidateAndRetry();
            return false;
        }
        return !getMultiblockState().hasError();
    }

    boolean demonstrating() { return targets == 0 && pulseStartTick() != StarfallSpearPulse.IDLE; }
    public int stellarSpectrum() { return spectrum; }
    public int chargePermille() { return chargeVisible() ? permille : 0; }
    public int chargedTargets() { return chargeVisible() ? targets : 0; }

    private boolean chargeVisible() {
        Level level = getLevel();
        return level != null && isFormed() && StarfallSpearPulse.chargeVisible(pulseStart, level.getGameTime());
    }

    void show(int type, int count, int progress, int duration, int pulse) {
        if (!isFormed() || demonstrating()) return;
        spectrum = type;
        targets = count;
        permille = count == 0 ? 0 : Math.min(1000, progress * 100 / duration * 10);
        pulseStart = pulse < 0 ? StarfallSpearPulse.IDLE : getLevel().getGameTime() - pulse;
    }

    /** Expire by world time on both sides without per-frame network updates. */
    public long pulseStartTick() {
        Level level = getLevel();
        return level == null || !isFormed() ? StarfallSpearPulse.IDLE
                : StarfallSpearPulse.activeStart(pulseStart, level.getGameTime());
    }

    @Override
    public InteractionResult onUse(BlockState state, Level level, BlockPos pos, Player player,
                                   InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return super.onUse(state, level, pos, player, hand, hit);
        if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer) || player instanceof FakePlayer || player.isSpectator()
                || !level.mayInteract(player, pos) || isInValid()) return InteractionResult.FAIL;

        long now = level.getGameTime();
        var request = StarfallRuntime.occupied(this) ? StarfallSpearPulse.Request.BUSY
                : StarfallSpearPulse.request(isFormed(), pulseStart, now);
        // Recheck clearance once per accepted launch, never on repeated clicks or every frame.
        if (request == StarfallSpearPulse.Request.START && !checkPatternWithLock()) {
            invalidateAndRetry();
            request = StarfallSpearPulse.Request.UNFORMED;
        }
        switch (request) {
            case UNFORMED -> player.displayClientMessage(Component.translatable(TEXT + "unformed"), true);
            case BUSY -> player.displayClientMessage(Component.translatable(TEXT + "busy"), true);
            case START -> {
                pulseStart = now;
                player.displayClientMessage(Component.translatable(TEXT + "started"), true);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void onLoad() {
        if (getLevel() instanceof ServerLevel) isFormed = false;
        super.onLoad();
    }

    private boolean loaded(ServerLevel level) {
        var front = getFrontFacing();
        var area = footprint;
        if (area == null || area.front != front) {
            footprint = area = new Footprint(front, StarfallSpearStructure.requiredChunks(getPos(), front));
        }
        for (long chunk : area.chunks) {
            if (!level.hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk))) return false;
        }
        return true;
    }

    @Override
    public boolean checkPattern() {
        if (getLevel() instanceof ServerLevel level && !loaded(level)) {
            getMultiblockState().setError(MultiblockState.UNLOAD_ERROR);
            return false;
        }
        return super.checkPattern();
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        if (getLevel() instanceof ServerLevel) {
            chunkWatch = subscribeServerTick(chunkWatch, this::checkChunks);
        }
    }

    private void checkChunks() {
        // The gate can leave FULL status long before Forge sends ChunkEvent.Unload.
        // An idle check reads only chunk availability and never acquires any tickets.
        if (isFormed() && (pulseStartTick() != StarfallSpearPulse.IDLE || getOffsetTimer() % 10 == 0)
                && getLevel() instanceof ServerLevel level && !loaded(level)) {
            getMultiblockState().setError(MultiblockState.UNLOAD_ERROR);
            invalidateAndRetry();
        }
    }

    private void invalidateAndRetry() {
        onStructureInvalid();
        if (getLevel() instanceof ServerLevel level) {
            var data = MultiblockWorldSavedData.getOrCreate(level);
            detach(data);
            data.addAsyncLogic(this);
        }
    }

    private void detach(MultiblockWorldSavedData data) {
        if (data.mapping.get(getPos()) == getMultiblockState()) data.removeMapping(getMultiblockState());
    }

    private void stopDisplay() {
        unsubscribe(chunkWatch);
        chunkWatch = null;
        pulseStart = StarfallSpearPulse.IDLE;
        targets = 0;
        permille = 0;
    }

    @Override
    public void onStructureInvalid() {
        stopDisplay();
        super.onStructureInvalid();
    }

    @Override
    public void onUnload() {
        stopDisplay();
        if (getLevel() instanceof ServerLevel level) detach(MultiblockWorldSavedData.getOrCreate(level));
        super.onUnload();
    }
}
