package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.gregtechceu.gtceu.api.block.IMachineBlock;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.IOpticalComputationProvider;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.feature.IDropSaveMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.logic.OCParams;
import com.gregtechceu.gtceu.api.recipe.logic.OCResult;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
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
import org.gtlcore.gtlcore.api.machine.ISuspendableMachine;
import org.gtlcore.gtlcore.api.machine.computation.ComputationBuffer;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNetwork;
import org.gtlcore.gtlcore.api.machine.computation.ComputationSource;
import org.gtlcore.gtlcore.api.machine.trait.ILockRecipe;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;

public final class MillenniumControllerMachine extends WorkableElectricMultiblockMachine
        implements IMachineLife, IDropSaveMachine, IOpticalComputationProvider, ComputationSource {
    private static final String TEXT = "gt_shanhai.multiblock.millennium_stars.";
    public static final int CWU_PER_TICK = MillenniumTech.BASE_CWU;
    private static final ManagedFieldHolder FIELDS = new ManagedFieldHolder(
            MillenniumControllerMachine.class, MANAGED_FIELD_HOLDER);
    @Persisted @DescSynced private boolean showEnabled = true;
    @Persisted private long startTick = -1;
    @DescSynced private volatile int installedGrade = 1;
    private int indexedGrade;
    private volatile BlockPos failedPosition;
    private Direction indexedFront;
    private long[] requiredChunks;
    private boolean dockRecheckPending;
    private int pendingRecipeRebuilds;
    private boolean disconnecting;
    private ComputationBuffer computation;
    private final MillenniumArchive archive = new MillenniumArchive(this);
    private GTRecipe researchCandidate;

    public MillenniumControllerMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    public static MultiblockMachineDefinition register() {
        return GTDishanhaiRegistration.REGISTRATE.multiblock(MillenniumStructure.ID, MillenniumControllerMachine::new,
                        MetaMachineBlock::new, ControllerItem::new, MetaMachineBlockEntity::createBlockEntity)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .recipeTypes(DShanhaiRecipeTypes.MILLENNIUM_GENERATION, DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS)
                .generator(true)
                .blockProp(properties -> properties.lightLevel(state -> 12))
                .modelRenderer(() -> new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/millennium_stars"))
                .appearanceBlock(() -> DShanhaiBlocks.MILLENNIUM_DOCK.get())
                .pattern(MillenniumStructure::pattern)
                .shapeInfos(MillenniumStructure::previews)
                .multiblockPreviewRenderer(true, true)
                .tooltips(Component.translatable(TEXT + "tooltip"),
                        Component.translatable("gt_shanhai.millennium.dossier.hazard", MillenniumHazard.HEAT_RADIUS),
                        Component.translatable(TEXT + "ports"),
                        Component.translatable(TEXT + "compute", CWU_PER_TICK))
                .register();
    }

    private static final class ControllerItem extends MetaMachineItem {
        private ControllerItem(IMachineBlock block, Item.Properties properties) {
            super(block, properties);
        }

        // Vanilla merges BlockEntityTag before GT calls loadFromItem. Only the GT
        // transfer ticket may restore research and no item may restore paid work.
        @Override
        protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, @Nullable Player player,
                                                      ItemStack stack, BlockState state) {
            return false;
        }
    }

    @Override
    public ManagedFieldHolder getFieldHolder() { return FIELDS; }

    public MillenniumArchive archive() { return archive; }

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        if (forDrop) archive.saveDrop(tag);
        else archive.save(tag);
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        archive.load(tag, isFormed || startTick >= 0 || recipeLogic.getDuration() > 0);
        installedGrade = archive.work().grade();
        // LDLib restores the persisted RecipeLogic fields before this callback. A cached
        // lastRecipe without duration is not paid work and must not become a new batch.
        var paid = recipeLogic.getLastRecipe();
        if (paid != null && recipeLogic.getDuration() > 0) {
            var origin = recipeLogic.getLastOriginRecipe();
            String job = MillenniumProduction.identify(paid.recipeType.registryName, paid.id);
            if (!archive.job().isEmpty() && !archive.job().equals(job)) archive.clearBatch();
            if (!job.isEmpty() && archive.job().isEmpty()
                    && job.equals(MillenniumProduction.job(origin == null ? paid : origin))) {
                archive.restoreLegacy(job);
            }
        } else {
            archive.clearBatch();
        }
    }

    // Item NBT must never import GT's paid work, arbitrary managed fields or a raw research ledger.
    @Override public boolean savePickClone() { return false; }
    @Override public void saveToItem(CompoundTag tag) { archive.saveDrop(tag); }
    @Override
    public void loadFromItem(CompoundTag tag) {
        if (!(getLevel() instanceof ServerLevel level) || !archive.loadDrop(tag)) return;
        installedGrade = archive.work().grade();
        // EntityPlaceEvent can still cancel BlockItem.useOn and restore this snapshot.
        if (level.captureBlockSnapshots) {
            var server = level.getServer();
            server.tell(new TickTask(server.getTickCount(), archive::placementFinished));
        } else archive.placementFinished();
    }

    @Override
    public void onMachinePlaced(@Nullable LivingEntity placer, ItemStack stack) {
        if (getLevel() instanceof ServerLevel) archive.placed(placer instanceof Player player ? player : null);
    }

    public void researchChanged() {
        installedGrade = archive.work().grade();
        activate();
        if (recipeLogic.getDuration() == 0) {
            recipeLogic.markLastRecipeDirty();
            recipeLogic.updateTickSubscription();
        }
        markDirty();
    }

    boolean canResearch() {
        return !isInValid() && isFormed() && showEnabled && isWorkingEnabled() && !dockRecheckPending
                && pendingRecipeRebuilds == 0 && !getMultiblockState().hasError();
    }

    MillenniumWork researchView() {
        var order = archive.work();
        return order.running() && !canResearch() ? order.at(order.ticks(), "offline", "", 0) : order;
    }

    void tickResearch(ServerLevel level) {
        var before = archive.work();
        MillenniumAssembly.tick(this, level);
        if (before == archive.work()) return;
        if (!archive.work().busy()) researchChanged();
        else activate();
    }

    @Override
    public BlockPattern getPattern() {
        return MillenniumStructure.pattern(getDefinition(), Math.max(1, installedGrade));
    }

    boolean certifyLayer(int target) {
        if (!(getLevel() instanceof ServerLevel level) || !canResearch()) return false;
        var lock = getPatternLock();
        lock.lock();
        try {
            var state = getMultiblockState();
            for (long chunk : MillenniumStructure.requiredChunks(getPos(), getFrontFacing(), target)) {
                if (!level.hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk))) return false;
            }
            if (!MillenniumStructure.pattern(getDefinition(), target).checkPatternAt(state, false)) {
                // A missing new cell does not invalidate the commissioned structure. Restore its native cache.
                if (!checkPattern()) invalidate(level, failedPosition);
                return false;
            }
            MultiblockWorldSavedData.getOrCreate(level).addMapping(state);
            return true;
        } finally {
            lock.unlock();
        }
    }

    /** The same next-batch recipe is used by the read-only catalog and GT admission. */
    public GTRecipe previewRecipe(GTRecipe base) {
        return MillenniumProduction.preview(base, archive.current(), MillenniumProduction.job(base));
    }

    @Override
    public GTRecipe fullModifyRecipe(GTRecipe recipe, OCParams params, OCResult result) {
        String job = MillenniumProduction.job(recipe);
        var adjusted = MillenniumProduction.preview(recipe, archive.current(), job);
        var modified = super.fullModifyRecipe(adjusted, params, result);
        // Classify the original cost before any native overclocking. GTRecipe.equals
        // only compares IDs, so only the exact modified candidate can be admitted.
        if (getLevel() instanceof ServerLevel level && level.getServer().isSameThread()) {
            researchCandidate = job.isEmpty() ? null : modified;
        }
        return modified;
    }

    @Override
    public ModularUI createUI(Player player) {
        return super.createUI(player).widget(new MillenniumTelemetry(this));
    }

    BlockPos lastFailedPosition() { return failedPosition; }

    /** Native single-batch GT logic preserves tickOutputs. GTL's parallel merger only aggregates inputs and item/fluid outputs. */
    @Override
    protected RecipeLogic createRecipeLogic(Object... args) {
        return new RecipeLogic(this) {
            @Override
            public void setStatus(Status status) {
                boolean wasEnabled = isWorkingEnabled();
                super.setStatus(status);
                // GT's suspend-after-finish also enters SUSPEND, without calling setWorkingEnabled.
                if (wasEnabled != isWorkingEnabled()) switchShow(isWorkingEnabled());
            }

            @Override
            public void resetRecipeLogic() {
                // Inputs were consumed at admission. While repairing a shell or replacing a port,
                // keep the paid work (including a completed batch waiting for space) on this controller.
                if (disconnecting && getLastRecipe() != null && getDuration() > 0) {
                    markLastRecipeDirty();
                    updateTickSubscription();
                } else {
                    super.resetRecipeLogic();
                    archive.clearBatch();
                }
            }

            @Override
            public void interruptRecipe() {
                super.interruptRecipe();
                if (duration == 0) archive.clearBatch();
            }

            @Override
            public void serverTick() {
                // GT may tick before the new block entity and its GTL recipe handlers are both ready.
                if (dockRecheckPending || pendingRecipeRebuilds != 0 || !isRecipeLogicAvailable()) return;
                try {
                    super.serverTick();
                } finally {
                    researchCandidate = null;
                }
            }

            @Override
            public void findAndHandleRecipe() {
                if (duration > 0 || !(getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
                super.findAndHandleRecipe();
                // GTL checks the unmodified inputs during the first lookup. Retry just the
                // discounted built-ins via its normal modifier, condition and payment path.
                if (lastRecipe != null || !isIdle() || !machine.hasProxies()
                        || recipeLogic instanceof ILockRecipe lock && lock.isLock() && lock.getLockRecipe() != null) return;
                for (var entry : MillenniumProduction.discounted(getRecipeType().registryName, archive.current())) {
                    if (level.getRecipeManager().byKey(entry).orElse(null) instanceof GTRecipe candidate
                            && candidate.recipeType == getRecipeType()
                            && !MillenniumProduction.job(candidate).isEmpty()
                            && checkMatchedRecipeAvailable(candidate)) return;
                }
            }

            @Override
            public void setupRecipe(GTRecipe recipe) {
                if (duration > 0 && !archive.job().isEmpty()) return;
                String job = recipe == researchCandidate ? MillenniumProduction.identify(recipe.recipeType.registryName, recipe.id) : "";
                researchCandidate = null;
                super.setupRecipe(recipe);
                // setupRecipe may reject voltage or fail extraction even after preflight.
                if (isWorking() && lastRecipe != null && duration > 0 && progress == 0) archive.begin(job);
            }

            @Override
            public void handleRecipeWorking() {
                int before = progress;
                super.handleRecipeWorking();
                if (progress == before + 1 && duration > 0 && isWorking()) archive.working();
            }

            @Override
            public GTRecipe.ActionResult handleTickRecipe(GTRecipe recipe) {
                // Swapping a dynamo preserves a paid batch. Spare EU capacity alone does not
                // qualify the new output for this recipe's voltage.
                if (RecipeHelper.getOutputEUt(recipe) > getMaxVoltage()) {
                    return GTRecipe.ActionResult.fail(RecipeResult.FAIL_VOLTAGE_TIER::reason);
                }
                return super.handleTickRecipe(recipe);
            }

            @Override
            public void onRecipeFinish() {
                var recipe = getLastRecipe();
                if (recipe != null) {
                    // The export hatch may have filled since admission. Retain the paid batch until it fits.
                    var output = RecipeRunnerHelper.handleRecipe(IO.OUT, machine, recipe.outputs,
                            Map.of(), true, recipe, true);
                    if (!output.isSuccess()) {
                        setWaiting(output.reason());
                        return;
                    }
                    if (recipe.recipeType != getRecipeType()) markLastRecipeDirty();
                    if (!archive.job().isEmpty()) {
                        finishResearchedRecipe(recipe);
                        return;
                    }
                }
                archive.clearBatch();
                super.onRecipeFinish();
            }

            private void finishResearchedRecipe(GTRecipe recipe) {
                // GTLCore discards handleRecipeOutput's return value and may start the
                // next job inside onRecipeFinish. Settle only the confirmed output first.
                GTRecipe remainder = MillenniumProduction.deliver(machine, recipe);
                if (remainder != null) {
                    lastRecipe = remainder;
                    setWaiting(RecipeResult.FAIL_OUTPUT.reason());
                    MillenniumControllerMachine.this.markDirty();
                    return;
                }
                ComputationNetwork.forget(machine);
                machine.afterWorking();
                archive.finish(computation != null);
                progress = duration = 0;
                lastRecipe = null;
                if (machine instanceof ISuspendableMachine stop && stop.gtlcore$isSuspendAfterFinish()) {
                    setStatus(Status.IDLE);
                    super.resetRecipeLogic();
                    setStatus(Status.SUSPEND);
                    stop.gtlcore$setSuspendAfterFinish(false);
                    return;
                }
                // Keep the uninterrupted run when GT can immediately admit another
                // batch. Always reapply research to its original, never the paid copy.
                if (!recipeDirty && lastOriginRecipe != null && lastOriginRecipe.recipeType == getRecipeType()
                        && checkMatchedRecipeAvailable(lastOriginRecipe)) return;
                setStatus(Status.IDLE);
                super.resetRecipeLogic();
                markLastRecipeDirty();
            }
        };
    }

    @Override
    public void setActiveRecipeType(int index) {
        if (index < 0 || index >= getRecipeTypes().length || index == getActiveRecipeType()) return;
        super.setActiveRecipeType(index);
        if (isRemote()) return;
        // Finish already paid work. Neither a cached lookup nor a recipe lock may restart the old mode.
        if (recipeLogic instanceof ILockRecipe lock) lock.setLockRecipe(null);
        recipeLogic.markLastRecipeDirty();
        recipeLogic.updateTickSubscription();
        markDirty();
    }

    @Override
    public boolean beforeWorking(GTRecipe recipe) {
        return recipe != null && recipe.recipeType == getRecipeType() && showEnabled
                && RecipeHelper.getOutputEUt(recipe) <= getMaxVoltage() && super.beforeWorking(recipe);
    }

    @Override
    public boolean dampingWhenWaiting() { return false; }

    @Override
    public boolean onWorking() {
        if (!super.onWorking()) return false;
        // The GTL buffer makes this paid tick available on the following tick, independent of machine tick order.
        if (computation != null) {
            boolean synthesis = recipeLogic.getLastRecipe() != null
                    && recipeLogic.getLastRecipe().recipeType == DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS;
            computation.produce(archive.job().isEmpty() ? CWU_PER_TICK : archive.active().cwu(synthesis), false);
        }
        return true;
    }

    private boolean online() {
        return computation != null && getLevel() instanceof ServerLevel && showEnabled && !isInValid() && isRecipeLogicAvailable()
                && isWorkingEnabled() && !dockRecheckPending;
    }

    @Override
    public long gtlcore$computationCapacity() { return online() ? computation.gtlcore$computationCapacity() : 0; }

    @Override
    public long gtlcore$availableComputation() { return online() ? computation.gtlcore$availableComputation() : 0; }

    @Override
    public boolean gtlcore$canBridgeComputation() { return true; }

    @Override
    public ComputationSource.Receipt gtlcore$withdrawComputation(long amount) {
        return online() ? computation.gtlcore$withdrawComputation(amount) : null;
    }

    @Override
    public int requestCWUt(int amount, boolean simulate, Collection<IOpticalComputationProvider> seen) {
        seen.add(this);
        return ComputationNetwork.request(this, amount, simulate);
    }

    @Override
    public int getMaxCWUt(Collection<IOpticalComputationProvider> seen) {
        seen.add(this);
        return (int) gtlcore$computationCapacity();
    }

    @Override
    public boolean canBridge(Collection<IOpticalComputationProvider> seen) {
        seen.add(this);
        return gtlcore$canBridgeComputation();
    }

    @Override
    public void onLoad() {
        if (getLevel() instanceof ServerLevel) {
            // A saved flag cannot certify blocks in chunks that have not loaded yet.
            isFormed = false;
            failedPosition = null;
            indexedFront = null;
        }
        super.onLoad();
    }

    @Override
    public boolean checkPattern() {
        if (!(getLevel() instanceof ServerLevel level)) return super.checkPattern();
        if (!MillenniumStructure.fitsHeight(level, getPos().getY())) return false;
        if (!chunksLoaded(level)) {
            getMultiblockState().setError(MultiblockState.UNLOAD_ERROR);
            return false;
        }
        // GT can retry from a worker. Test the known gap without requesting a chunk or scanning the shell again.
        BlockPos failed = failedPosition;
        if (failed != null) {
            char symbol = MillenniumStructure.symbolAt(getPos(), getFrontFacing(), failed, installedGrade);
            if (symbol != ' ') {
                var chunk = level.getChunkSource().getChunkForLighting(SectionPos.blockToSectionCoord(failed.getX()),
                        SectionPos.blockToSectionCoord(failed.getZ()));
                if (chunk == null || !MillenniumStructure.matches(symbol, chunk.getBlockState(failed))) return false;
            }
        }
        boolean matched = super.checkPattern();
        BlockPos last = getMultiblockState().getPos();
        failedPosition = matched || last == null || last.equals(getPos()) ? null : last.immutable();
        return matched;
    }

    // A single missing edge chunk must not trigger repeated partial scans of the entire shell.
    private boolean chunksLoaded(Level level) {
        Direction front = getFrontFacing();
        if (indexedFront != front || indexedGrade != installedGrade) {
            indexedGrade = installedGrade;
            requiredChunks = MillenniumStructure.requiredChunks(getPos(), front, indexedGrade);
            indexedFront = front;
        }
        for (long chunk : requiredChunks) {
            if (!level.hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk))) return false;
        }
        return true;
    }

    /** A replacement port's block entity may not yet exist at the block change notification. */
    public void checkChangedPosition(ServerLevel level, BlockPos pos) {
        char symbol = MillenniumStructure.symbolAt(getPos(), getFrontFacing(), pos, installedGrade);
        if (MillenniumStructure.matches(symbol, level.getBlockState(pos))) {
            if (MillenniumStructure.port(symbol) && !dockRecheckPending) {
                var part = MetaMachine.getMachine(level, pos);
                if (part != null && getParts().contains(part) && part.getDefinition().getBlock() == level.getBlockState(pos).getBlock()) return;
                dockRecheckPending = true;
                var server = level.getServer();
                server.tell(new TickTask(server.getTickCount(), () -> {
                    dockRecheckPending = false;
                    if (!isFormed() || isInValid()) return;
                    if (checkPatternWithLock()) onStructureFormed();
                    else invalidate(level, null);
                }));
            }
            return;
        }
        invalidate(level, pos.immutable());
    }

    private void invalidate(ServerLevel level, BlockPos pos) {
        onStructureInvalid();
        failedPosition = pos;
        var saved = MultiblockWorldSavedData.getOrCreate(level);
        saved.removeMapping(getMultiblockState());
        saved.addAsyncLogic(this);
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        // Align recessed terminal placements without turning a hatch used by another controller.
        Direction front = getFrontFacing();
        boolean transmitter = false;
        for (var part : getParts()) {
            var port = part.self();
            if (MillenniumComputation.TRANSMITTERS.contains(port.getDefinition().getBlock())) transmitter = true;
            if (port.getFrontFacing() != front && part.getControllers().size() == 1) port.setFrontFacing(front);
        }
        // All installed transmitters share one budget. A dock without any cannot supply CWU.
        if (!transmitter) computation = null;
        else if (computation == null) computation = new ComputationBuffer(this);
        failedPosition = null;
        if (recipeLogic.isWorkingEnabled() != showEnabled) recipeLogic.setWorkingEnabled(showEnabled);
        // GTL queues its handler rebuild from super.onStructureFormed(). An idle search
        // before that task can unsubscribe forever when only the output hatch changed.
        if (getLevel() instanceof ServerLevel level) {
            var server = level.getServer();
            pendingRecipeRebuilds++;
            server.tell(new TickTask(server.getTickCount(), () -> {
                // Adjacent replacements may have queued another rebuild behind this one.
                if (--pendingRecipeRebuilds != 0) return;
                if (isInValid() || dockRecheckPending || !isRecipeLogicAvailable()) return;
                if (recipeLogic.isIdle()) recipeLogic.markLastRecipeDirty();
                recipeLogic.updateTickSubscription();
            }));
        }
        activate();
    }

    @Override
    public void onStructureInvalid() {
        disconnecting = true;
        try {
            super.onStructureInvalid();
        } finally {
            disconnecting = false;
        }
        startTick = -1;
        deactivate();
    }

    @Override
    public void onPartUnload() {
        super.onPartUnload();
        isFormed = false;
        // GT has removed the unloading part and cancelled subscriptions. Detach the other
        // sockets until revalidation, keeping the clock and the already paid batch intact.
        var remaining = getParts();
        for (var part : remaining) part.removedFromController(this);
        remaining.clear();
        updatePartPositions();
        deactivate();
        if (getLevel() instanceof ServerLevel level) {
            MultiblockWorldSavedData.getOrCreate(level).removeMapping(getMultiblockState());
        }
    }

    @Override
    public void onUnload() {
        deactivate();
        if (getLevel() instanceof ServerLevel level) {
            var saved = MultiblockWorldSavedData.getOrCreate(level);
            if (saved.mapping.get(getPos()) == getMultiblockState()) saved.removeMapping(getMultiblockState());
        }
        super.onUnload();
    }

    @Override
    public void onMachineRemoved() {
        if (getLevel() instanceof ServerLevel level) archive.removed(level.restoringBlockSnapshots);
        deactivate();
    }

    public boolean isShowEnabled() { return showEnabled; }

    public void setShowEnabled(boolean enabled) {
        if (!isRemote() && showEnabled != enabled) setWorkingEnabled(enabled);
    }

    private void switchShow(boolean enabled) {
        if (isRemote() || enabled == showEnabled) return;
        showEnabled = enabled;
        if (enabled) {
            activate();
        } else {
            startTick = -1;
            deactivate();
        }
        markDirty();
    }

    private void activate() {
        if (!(getLevel() instanceof ServerLevel level) || !showEnabled || !isFormed()
                || isInValid() || getMultiblockState().hasError()) return;
        if (startTick < 0) {
            startTick = level.getGameTime();
            markDirty();
        }
        MillenniumWorld.publish(level, getPos(), getFrontFacing(), startTick, archive.work());
    }

    private void deactivate() {
        if (computation != null) computation = new ComputationBuffer(this);
        if (getLevel() instanceof ServerLevel level) MillenniumWorld.publish(level, getPos(), null, -1, archive.work());
    }

    @Override
    public void addDisplayText(List<Component> lines) {
        super.addDisplayText(lines);
        lines.add(status());
        if (!isFormed()) return;
        var recipe = recipeLogic.getLastRecipe();
        if (recipe != null && recipeLogic.getDuration() > 0) {
            long power = RecipeHelper.getOutputEUt(recipe);
            if (power > 0) lines.add(Component.translatable(TEXT + "power", power));
            if (recipe.recipeType != getRecipeType()) lines.add(Component.translatable(TEXT + "next_mode"));
        }
        lines.add(Component.translatable(TEXT + "budget", gtlcore$availableComputation(), gtlcore$computationCapacity()));
        lines.add(Component.translatable(TEXT + "ports"));
    }

    @Override
    protected InteractionResult onSoftMalletClick(Player player, InteractionHand hand, Direction side, BlockHitResult hit) {
        if (!isRemote()) {
            if (!player.mayBuild() || !getLevel().mayInteract(player, getPos())) return InteractionResult.FAIL;
            if (!isFormed() || getMultiblockState().hasError()) {
                player.displayClientMessage(status(), true);
                return InteractionResult.FAIL;
            }
            setShowEnabled(!showEnabled);
            player.displayClientMessage(status(), true);
        }
        return InteractionResult.sidedSuccess(isRemote());
    }

    private Component status() {
        if (!MillenniumStructure.fitsHeight(getLevel(), getPos().getY())) {
            return Component.translatable(TEXT + "height", MillenniumGeometry.SWEEP_RADIUS);
        }
        if (!chunksLoaded(getLevel())) return Component.translatable(TEXT + "chunks");
        if (!isFormed() || getMultiblockState().hasError()) return Component.translatable(TEXT + "unformed");
        return Component.translatable(TEXT + (showEnabled ? "enabled" : "disabled"));
    }
}
