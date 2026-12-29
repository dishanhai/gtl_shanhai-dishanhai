package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.StellarLoad;
import com.dishanhai.gt_shanhai.common.machine.primordial.module.generator.PrimordialWirelessCredit;
import com.dishanhai.gt_shanhai.network.StellarLoadPacket;
import com.dishanhai.gt_shanhai.common.recipe.MillenniumFusionRecipes;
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
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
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
import org.gtlcore.gtlcore.api.machine.ISuspendableMachine;
import org.gtlcore.gtlcore.api.machine.computation.ComputationBuffer;
import org.gtlcore.gtlcore.api.machine.computation.ComputationMath;
import org.gtlcore.gtlcore.api.machine.computation.ComputationNetwork;
import org.gtlcore.gtlcore.api.machine.computation.ComputationSource;
import org.gtlcore.gtlcore.api.machine.trait.ILockRecipe;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import org.jetbrains.annotations.Nullable;

import java.math.BigInteger;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public final class MillenniumControllerMachine extends WorkableElectricMultiblockMachine
        implements IMachineLife, IDropSaveMachine, IOpticalComputationProvider, ComputationSource {
    private static final String TEXT = "gt_shanhai.multiblock.millennium_stars.";
    public static final int CWU_PER_TICK = MillenniumTech.BASE_CWU;
    public static final int QUEUE_LIMIT = MillenniumSchedule.LIMIT;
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
    private final StellarDispatch dispatch = new StellarDispatch();
    private MillenniumMining mining = new MillenniumMining(this);
    private final MillenniumOutputSample sample = new MillenniumOutputSample();
    private boolean loadVisible;
    private MillenniumSchedule schedule = new MillenniumSchedule();
    private boolean scheduledSearch;
    private boolean sawGeneratorCandidate;
    private GTRecipe researchCandidate;
    private MillenniumTech candidateTerms;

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
    public StellarDispatch dispatch() { return dispatch; }
    MillenniumMining mining() { return mining; }
    boolean hasTransmitter() { return computation != null; }
    public boolean canSchedule(ServerPlayer player) { return archive.access(player, this).equals("write"); }
    public static boolean isCompute(ResourceLocation id) { return MillenniumProduction.computation(id); }
    public MillenniumTech activeProductionTech() {
        return schedule.computation() != null ? schedule.computation() : archive.active();
    }

    public long productionRevision() { return schedule.revision(); }
    @Nullable String planDiagnostic() {
        // A paid job has its own GT status. Never attach a next-queue hint to that job.
        if (!isWorkingEnabled()) return null;
        var grid = schedule.gridIssue();
        if (grid != null) return grid;
        if (!recipeLogic.isIdle() || recipeLogic.getDuration() > 0) return null;
        if (!schedule.running() && !schedule.damaged() && getActiveRecipeType() != 0) return null;
        return schedule.statusReason(true);
    }

    /** Public HUD readings only. Unlike the terminal, observing the block never queries fuel inventories. */
    public CompoundTag hudReadings() {
        var view = new CompoundTag();
        boolean formed = isFormed() && !getMultiblockState().hasError();
        boolean rebuilding = dockRecheckPending || pendingRecipeRebuilds != 0;
        view.putString("Phase", formed && rebuilding ? "pending" :
                MillenniumTelemetry.phase(formed, showEnabled, recipeLogic.getStatus()));
        view.putInt("Mode", getActiveRecipeType());
        if (!formed) return view;
        view.putInt("Grade", installedGrade);
        var paid = recipeLogic.getDuration() > 0 ? recipeLogic.getLastRecipe() : null;
        if (!rebuilding) {
            view.putBoolean("Transmitter", computation != null);
            var issue = hudIssue(paid);
            if (issue != null) view.putString("Plan", issue);
        }
        if (paid != null) {
            view.putInt("Batch", isCompute(paid.id) ? 2 :
                    paid.recipeType == DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS ? 1 : 0);
            view.putInt("Progress", recipeLogic.getProgress());
            view.putInt("Duration", recipeLogic.getDuration());
            if (!schedule.damaged() && paid.duration == recipeLogic.getDuration()) {
                var fuel = MillenniumFuel.find(paid.id);
                if (fuel == null || fuel.job().equals(archive.job()) && !fuel.strategy(paid.duration).isEmpty()) {
                    if (fuel != null) view.putString("BatchFuel", fuel.job());
                    readRating(view, paid);
                }
            }
        }
        long now = getLevel() instanceof ServerLevel level ? level.getGameTime() : -1;
        sample.read(view, now);
        sample.readWindow(view, now);
        return view;
    }

    @Nullable
    private String hudIssue(@Nullable GTRecipe paid) {
        if (schedule.damaged()) return "damaged";
        if (paid == null) return planDiagnostic();
        if (!recipeLogic.isWaiting()) return null;
        if (isCompute(paid.id) && computation == null) return "transmitter";
        // Forward known failure codes only. GT's component may contain private or very large hover data.
        for (var hint : recipeLogic.getFancyTooltip()) {
            if (!(hint.getContents() instanceof TranslatableContents text)) continue;
            switch (text.getKey()) {
                case "gtceu.recipe.fail.voltage.tier" -> { return "voltage"; }
                case "gtceu.recipe.fail.no.enough.eu.out" -> { return "output"; }
                case "gt_shanhai.production.reason.recipe" -> { return "recipe"; }
            }
        }
        return schedule.gridIssue();
    }

    private void readRating(CompoundTag view, @Nullable GTRecipe paid) {
        long power = paid == null ? 0L : RecipeHelper.getOutputEUt(paid);
        String active = "standard";
        var fuel = paid == null ? null : MillenniumFuel.find(paid.id);
        if (paid != null && fuel != null) {
            active = fuel.strategy(paid.duration);
            if (fuel.wireless() && !active.isEmpty() && fuel.job().equals(archive.job()))
                view.putString("ActiveWirelessEU", fuel.rate(active).toString());
        }
        view.putString("ActiveStrategy", active);
        view.putLong("ActiveEU", power);
        // The rating describes the paid job. CurrentCwu alone measures production through installed transmitters.
        view.putLong("ActiveCWU", paid == null ? 0 : ratedCwu(paid));
    }

    public CompoundTag productionView() {
        // Tuning selects the same generation profile for all plasmas. Rods keep the manual profile.
        var helium = MillenniumFuel.find("helium");
        int allowance = mining.tuningAllowance();
        var plasma = mining.terms(helium.id(), helium.job(), allowance);
        var calculation = mining.terms(MillenniumProduction.COMPUTE.getFirst(), "", allowance);
        var view = schedule.view(installedGrade, isWorkingEnabled(), archive.current(), plasma,
                calculation, this::registeredGenerator);
        var paid = recipeLogic.getDuration() > 0 ? recipeLogic.getLastRecipe() : null;
        var step = schedule.step();
        var next = step == null ? null : step.recipe();
        var id = paid == null ? next : paid.id;
        readRating(view, paid);
        sample.read(view, getLevel() instanceof ServerLevel level ? level.getGameTime() : -1);
        MillenniumStock.fuel(this, view, id, paid, plasma, allowance);
        return view;
    }

    /** The native menu verifies the owner, edit rights, menu identity and revision before invoking this. */
    public boolean productionCommand(CompoundTag cmd) {
        if (!(getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || isInValid() || !isFormed()) return false;
        if ("add".equals(cmd.getString("Action"))) {
            var id = ResourceLocation.tryParse(cmd.getString("Recipe"));
            if (MillenniumProduction.generator(id) && !registeredGenerator(id)) return false;
            if (MillenniumFusionRecipes.isFusion(id)
                    && (!(level.getRecipeManager().byKey(id).orElse(null) instanceof GTRecipe recipe)
                    || !MillenniumFusionRecipes.isBatch(recipe))) return false;
        }
        if (!schedule.command(cmd, installedGrade, archive.current())) return false;
        if (cmd.getString("Action").equals("start") || cmd.getString("Action").equals("stop")) {
            if (recipeLogic instanceof ILockRecipe lock) lock.setLockRecipe(null);
        }
        recipeLogic.markLastRecipeDirty();
        recipeLogic.updateTickSubscription();
        markDirty();
        return true;
    }

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        if (forDrop) archive.saveDrop(tag);
        else {
            archive.save(tag);
            schedule.save(tag);
            dispatch.save(tag);
            mining.save(tag);
        }
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        dispatch.load(tag);
        mining = MillenniumMining.load(this, tag);
        archive.load(tag, isFormed || startTick >= 0 || recipeLogic.getDuration() > 0);
        installedGrade = archive.work().grade();
        // LDLib restores the persisted RecipeLogic fields before this callback. A cached
        // lastRecipe without duration is not paid work and must not become a new batch.
        var paid = recipeLogic.getLastRecipe();
        int duration = recipeLogic.getDuration();
        int progress = recipeLogic.getProgress();
        if (duration > 0 && (paid == null || progress < 0 || progress > duration
                || !MillenniumProduction.validPaidGenerator(paid, duration, installedGrade, archive)
                || isCompute(paid.id) && (paid.duration != duration || !MillenniumProduction.validComputation(paid)))) {
            // A corrupt paid payload must neither be paid for again nor yield output.
            schedule = MillenniumSchedule.damaged(tag);
            return;
        }
        schedule = MillenniumSchedule.load(tag, paid != null && duration > 0 ? paid.id : null,
                installedGrade, archive.current());
        if (!schedule.matchesPaidDuration(duration)) {
            schedule = MillenniumSchedule.damaged(tag);
            return;
        }
        if (paid != null && duration > 0) {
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
        return canBuildLayer() && showEnabled && isWorkingEnabled();
    }

    boolean canBuildLayer() {
        return !isInValid() && isFormed() && !dockRecheckPending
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
        return canResearch() && verifyLayer(target);
    }

    boolean verifyLayer(int target) {
        if (!(getLevel() instanceof ServerLevel level) || !canBuildLayer()) return false;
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
        String job = MillenniumProduction.job(base);
        return MillenniumProduction.preview(base, mining.terms(base.id, job), job, schedule.strategyFor(base.id));
    }

    @Override
    public GTRecipe fullModifyRecipe(GTRecipe recipe, OCParams params, OCResult result) {
        boolean automatic = schedule.automatic() && getLevel() instanceof ServerLevel level && level.getServer().isSameThread();
        if (automatic && (isCompute(recipe.id) || MillenniumProduction.generator(recipe.id))) sawGeneratorCandidate = true;
        if (!selected(recipe)) return null;
        if (automatic) {
            // Both Core's cached search and the uninterrupted restart enter here before input extraction.
            var current = MillenniumProduction.AUTOMATIC.resolve(recipe, this::registeredGeneratorRecipe);
            if (current == null) return null;
            if (current != recipe) recipe = current.copy();
        }
        String job = MillenniumProduction.job(recipe);
        var fuel = MillenniumFuel.find(recipe.id);
        if (fuel != null && fuel.wireless() && job.isEmpty()) return null;
        var terms = mining.terms(recipe.id, job);
        var adjusted = MillenniumProduction.preview(recipe, terms, job, schedule.strategyFor(recipe.id));
        GTRecipe modified;
        if (!job.isEmpty() && MillenniumProduction.generator(recipe.id)) {
            // The built-in generators already have their final EU/t and duration. GT's
            // electric overclock modifier rounds a 2 A dynamo down to its single voltage
            // tier, rejecting a 16,777,216 EU/t strategy on a 16,777,216 EU/t output.
            // Leave tick acceptance and actual EU transfer to the native generator.
            result.reset();
            modified = MillenniumProduction.fits(RecipeHelper.getOutputEUt(adjusted), getMaxVoltage()) ? adjusted : null;
        } else {
            modified = super.fullModifyRecipe(adjusted, params, result);
        }
        // GTRecipe.equals only compares IDs. Only the exact modified candidate can be admitted.
        if (getLevel() instanceof ServerLevel level && level.getServer().isSameThread()) {
            researchCandidate = job.isEmpty() && !isCompute(recipe.id) ? null : modified;
            candidateTerms = terms;
        }
        return modified;
    }

    @Override
    public ModularUI createUI(Player player) {
        return super.createUI(player).widget(new MillenniumTelemetry(this))
                .widget(new com.dishanhai.gt_shanhai.common.machine.StellarControl(this));
    }

    private boolean registeredGenerator(ResourceLocation id) {
        return registeredGeneratorRecipe(id) != null;
    }

    private @Nullable GTRecipe registeredGeneratorRecipe(ResourceLocation id) {
        return getLevel() instanceof ServerLevel level
                && level.getRecipeManager().byKey(id).orElse(null) instanceof GTRecipe recipe
                && MillenniumFuel.standardRecipe(recipe) != null ? recipe : null;
    }

    private boolean automaticMatch(ResourceLocation id) {
        return MillenniumProduction.AUTOMATIC.allows(id, installedGrade, this::registeredGenerator);
    }

    private boolean selected(GTRecipe recipe) {
        var step = schedule.step();
        if (step == null) return schedule.automatic() && automaticMatch(recipe.id);
        return scheduledSearch && step.recipe().equals(recipe.id) && step.unlocked(installedGrade, archive.current())
                && (!isCompute(recipe.id) || computation != null);
    }

    @Override
    public boolean keepSubscribing() {
        return schedule != null && schedule.keepSubscribing() || super.keepSubscribing();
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
                    schedule.detached();
                }
            }

            @Override
            public void interruptRecipe() {
                super.interruptRecipe();
                if (duration == 0) {
                    archive.clearBatch();
                    schedule.detached();
                }
            }

            @Override
            public void serverTick() {
                // GT may tick before the new block entity and its GTL recipe handlers are both ready.
                if (dockRecheckPending || pendingRecipeRebuilds != 0 || !isRecipeLogicAvailable()) return;
                if (duration > 0 && schedule.damaged()) {
                    if (!isSuspend() && !isWaiting()) setWaiting(null);
                    return;
                }
                try {
                    super.serverTick();
                } finally {
                    researchCandidate = null;
                    candidateTerms = null;
                }
            }

            @Override
            public void findAndHandleRecipe() {
                if (duration > 0 || !(getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
                if (!schedule.automatic()) {
                    findScheduled(level);
                    return;
                }
                sawGeneratorCandidate = false;
                if (schedule.gridIssue() != null) schedule.waiting("idle");
                super.findAndHandleRecipe();
                if (lastRecipe != null || !isIdle() || !machine.hasProxies()
                        || recipeLogic instanceof ILockRecipe lock && lock.isLock() && lock.getLockRecipe() != null) return;
                // A locked tier, computation job or blocked output can mask the next index entry.
                if (sawGeneratorCandidate) {
                    var matches = getRecipeType().getLookup().getRecipeIterator(machine, candidate ->
                            automaticMatch(candidate.id) && RecipeRunnerHelper.matchRecipe(machine, candidate)
                                    && candidate.matchTickRecipe(machine).isSuccess()
                                    && candidate.checkConditions(this).isSuccess());
                    while (matches.hasNext()) {
                        var candidate = matches.next();
                        if (candidate != null && checkMatchedRecipeAvailable(candidate)) return;
                    }
                }
                // The native lookup checks undiscounted quantities. Reapply research before payment.
                for (var entry : MillenniumProduction.fallback(getRecipeType().registryName, archive.current(), sawGeneratorCandidate)) {
                    if (automaticMatch(entry) && level.getRecipeManager().byKey(entry).orElse(null) instanceof GTRecipe candidate
                            && candidate.recipeType == getRecipeType()
                            && !MillenniumProduction.job(candidate).isEmpty()
                            && checkMatchedRecipeAvailable(candidate)) return;
                }
            }

            private void findScheduled(ServerLevel level) {
                lastRecipe = lastOriginRecipe = null;
                lastFailedMatches = null;
                recipeDirty = false;
                if (!schedule.running() || !isIdle() || !isRecipeLogicAvailable() || isSuspend()) return;
                scheduledSearch = true;
                try {
                    // One pass per lookup, even if every item in a looping plan is skipped.
                    for (int i = 0; i < schedule.size() && schedule.running(); i++) {
                        var step = schedule.step();
                        String result = attempt(level, step);
                        if (result.equals("running")) return;
                        if (!result.equals("satisfied") && !(step.skip() && result.equals("missing"))) {
                            schedule.waiting(result);
                            return;
                        }
                        schedule.next();
                        MillenniumControllerMachine.this.markDirty();
                        if (schedule.running()) schedule.waiting(result.equals("satisfied") ? "stock" : result);
                    }
                } finally {
                    scheduledSearch = false;
                }
            }

            private String attempt(ServerLevel level, MillenniumSchedule.Step step) {
                if (!step.unlocked(installedGrade, archive.current())) return "locked";
                if (isCompute(step.recipe()) && computation == null) return "transmitter";
                int mode = MillenniumProduction.synthesis(step.recipe()) ? 1 : 0;
                if (!(level.getRecipeManager().byKey(step.recipe()).orElse(null) instanceof GTRecipe base)
                        || base.recipeType != getRecipeTypes()[mode]
                        || (isCompute(base.id) ? !MillenniumProduction.validComputation(base)
                        : !MillenniumFusionRecipes.isBatch(base) && MillenniumProduction.job(base).isEmpty())) return "recipe";
                if (step.stock() > 0) {
                    long held = MillenniumStock.product(MillenniumControllerMachine.this, base);
                    if (held < 0) return "stock";
                    if (held >= step.stock()) return "satisfied";
                }
                var preview = previewRecipe(base);
                if (!MillenniumProduction.fits(RecipeHelper.getOutputEUt(preview), getMaxVoltage())) return "voltage";
                if (!machine.hasProxies()) return "waiting";
                if (!RecipeRunnerHelper.matchRecipeInputNocache(machine, preview)) return "missing";
                String blocked = wirelessBlock(preview);
                if (blocked != null) return blocked;
                if (!RecipeRunnerHelper.matchRecipeOutput(machine, preview)) return "output";
                // Skipped or already stocked rows should not switch GT's mode and invalidate its cache.
                setActiveRecipeType(mode);
                if (!preview.checkConditions(this).isSuccess()) return "recipe";
                return checkMatchedRecipeAvailable(base) ? "running" : "waiting";
            }

            @Override
            public void setupRecipe(GTRecipe recipe) {
                if (duration > 0 && (!archive.job().isEmpty() || schedule.computation() != null)
                        || !selected(recipe) || isCompute(recipe.id) && !MillenniumProduction.validComputation(recipe)) return;
                String job = recipe == researchCandidate ? MillenniumProduction.identify(recipe.recipeType.registryName, recipe.id) : "";
                var terms = recipe == researchCandidate && candidateTerms != null ? candidateTerms : archive.current();
                researchCandidate = null;
                candidateTerms = null;
                if (!terms.equals(mining.terms(recipe.id, job))) return;
                super.setupRecipe(recipe);
                // setupRecipe may reject voltage or fail extraction even after preflight.
                if (isWorking() && lastRecipe != null && duration > 0 && progress == 0) {
                    if (!terms.profile().equals(archive.current().profile())) {
                        // Keep the automatic profile in the paid snapshot only. Give manual
                        // settings a later revision so both snapshots survive a reload.
                        mining.chargeTuning();
                        archive.advanceRevision();
                    }
                    if (job.isEmpty()) archive.clearBatch();
                    else archive.begin(job, terms);
                    schedule.admitted(lastRecipe.id, terms);
                    MillenniumControllerMachine.this.markDirty();
                }
            }

            @Override
            public void handleRecipeWorking() {
                var fuel = lastRecipe == null ? null : MillenniumFuel.find(lastRecipe.id);
                if (fuel != null && fuel.wireless()) {
                    advanceWireless(fuel);
                    return;
                }
                if (lastRecipe != null && isCompute(lastRecipe.id)
                        && (computation == null || schedule.computation() == null)) {
                    schedule.waiting("transmitter");
                    setWaiting(null);
                    return;
                }
                int before = progress;
                super.handleRecipeWorking();
                if (progress == before + 1 && duration > 0 && isWorking()) {
                    schedule.waiting("running");
                    // Dedicated calculation advances persisted GT progress but never the observation ledger.
                    if (schedule.computation() != null) MillenniumControllerMachine.this.markDirty();
                    else archive.working();
                } else if (isWaiting()) schedule.waiting("waiting");
            }

            // GTL interrupts a paid job when onWorking returns false. Credit only after the
            // native checks, and hold the same paid tick when the team grid cannot accept it.
            private void advanceWireless(MillenniumFuel fuel) {
                String strategy = fuel.strategy(duration);
                if (progress < 0 || progress >= duration || lastRecipe.duration != duration
                        || !fuel.job().equals(archive.job()) || installedGrade < fuel.grade()
                        || !MillenniumSchedule.allows(strategy, installedGrade) || !lastRecipe.tickOutputs.isEmpty()) {
                    holdWireless("recipe");
                    return;
                }
                if (!lastRecipe.checkConditions(this).isSuccess() || !handleFuelRecipe()
                        || !handleTickRecipe(lastRecipe).isSuccess() || !partsReady()) {
                    holdWireless("waiting");
                    return;
                }
                var amount = fuel.rate(strategy);
                var owner = archive.owner();
                if (owner == null) {
                    holdWireless("wireless_owner");
                    return;
                }
                var failure = PrimordialWirelessCredit.deposit(MillenniumControllerMachine.this, owner, amount);
                if (failure != null) {
                    holdWireless(gridReason(failure));
                    return;
                }
                progress++;
                totalContinuousRunningTime++;
                setStatus(Status.WORKING);
                schedule.waiting("running");
                archive.working();
                recordProduction(lastRecipe, amount);
            }

            private void holdWireless(String reason) {
                schedule.waiting(reason);
                setWaiting(Component.translatable("gt_shanhai.production.reason." + reason));
            }

            @Override
            public GTRecipe.ActionResult handleTickRecipe(GTRecipe recipe) {
                // Swapping a dynamo preserves a paid batch. Spare EU capacity alone does not
                // qualify the new output for this recipe's voltage.
                if (!MillenniumProduction.fits(RecipeHelper.getOutputEUt(recipe), getMaxVoltage())) {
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
                        schedule.waiting("output");
                        setWaiting(output.reason());
                        return;
                    }
                    if (recipe.recipeType != getRecipeType()) markLastRecipeDirty();
                    if (!archive.job().isEmpty() || isCompute(recipe.id) || MillenniumFusionRecipes.isBatch(recipe)) {
                        finishPaidRecipe(recipe);
                        return;
                    }
                }
                archive.clearBatch();
                super.onRecipeFinish();
            }

            private void finishPaidRecipe(GTRecipe recipe) {
                // GTLCore discards handleRecipeOutput's return value and may start the
                // next job inside onRecipeFinish. Settle only the confirmed output first.
                GTRecipe remainder = MillenniumProduction.deliver(machine, recipe);
                if (remainder != null) {
                    lastRecipe = remainder;
                    schedule.waiting("output");
                    setWaiting(RecipeResult.FAIL_OUTPUT.reason());
                    MillenniumControllerMachine.this.markDirty();
                    return;
                }
                ComputationNetwork.forget(machine);
                machine.afterWorking();
                archive.finish(computation != null);
                schedule.delivered(recipe.id);
                MillenniumControllerMachine.this.markDirty();
                progress = duration = 0;
                lastRecipe = null;
                if (machine instanceof ISuspendableMachine stop && stop.gtlcore$isSuspendAfterFinish()) {
                    setStatus(Status.IDLE);
                    super.resetRecipeLogic();
                    setStatus(Status.SUSPEND);
                    stop.gtlcore$setSuspendAfterFinish(false);
                    return;
                }
                if (!schedule.automatic()) {
                    setStatus(Status.IDLE);
                    super.resetRecipeLogic();
                    if (schedule.running()) findAndHandleRecipe();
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
        // A mode tab has no owner credential and cannot cancel an owner's production plan.
        if (!isRemote() && !scheduledSearch && schedule != null && !schedule.automatic()) return;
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
        if (recipe == null || !selected(recipe) || recipe.recipeType != getRecipeType() || !showEnabled) return false;
        var blocked = wirelessBlock(recipe);
        if (blocked != null) {
            schedule.waiting(blocked);
            return false;
        }
        return MillenniumProduction.fits(RecipeHelper.getOutputEUt(recipe), getMaxVoltage()) && super.beforeWorking(recipe);
    }

    private static String gridReason(PrimordialWirelessCredit.Block block) {
        return block == PrimordialWirelessCredit.Block.FULL ? "wireless_full" : "wireless_unavailable";
    }

    private @Nullable String wirelessBlock(GTRecipe recipe) {
        var fuel = MillenniumFuel.find(recipe.id);
        if (fuel == null || !fuel.wireless()) return null;
        if (archive.owner() == null) return "wireless_owner";
        var strategy = fuel.strategy(recipe.duration);
        if (strategy.isEmpty() || !recipe.tickOutputs.isEmpty()) return "recipe";
        var blocked = PrimordialWirelessCredit.check(PrimordialWirelessCredit.balance(this, archive.owner()), fuel.rate(strategy));
        return blocked == null ? null : gridReason(blocked);
    }

    private boolean partsReady() { return super.onWorking(); }

    @Override
    public boolean dampingWhenWaiting() { return false; }

    @Override
    public boolean onWorking() {
        if (!partsReady()) return false;
        recordProduction(recipeLogic.getLastRecipe(), BigInteger.ZERO);
        return true;
    }

    private void recordProduction(GTRecipe recipe, BigInteger wireless) {
        // The GTL buffer makes this paid tick available on the following tick, independent of machine tick order.
        if (recipe != null && getLevel() instanceof ServerLevel level) {
            long cwu = computation == null ? 0 : ratedCwu(recipe);
            if (cwu > 0 && !computation.produce(cwu, false)) cwu = 0;
            if (cwu > 0) mining.produced(ComputationNetwork.tick(level), isCompute(recipe.id) ? 2
                    : recipe.recipeType == DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS ? 1 : 0);
            sample.record(level.getGameTime(), RecipeHelper.getOutputEUt(recipe), cwu, wireless);
            if (recipe.recipeType == DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS)
                sample.synthesizing(recipeLogic.getProgress() + 1, recipeLogic.getDuration());
        }
    }

    void publishLoad(ServerLevel level) {
        var load = sample.drain(dispatch.drainExport());
        if (loadVisible || load != StellarLoad.NONE) StellarLoadPacket.send(level, getPos(), load);
        loadVisible = load != StellarLoad.NONE;
    }

    private long ratedCwu(GTRecipe recipe) {
        if (isCompute(recipe.id)) return schedule.computation() == null ? 0 : schedule.computation().cwu(false);
        if (archive.job().isEmpty()) return CWU_PER_TICK;
        var fuel = MillenniumFuel.find(archive.job());
        var tech = archive.active();
        return fuel == null ? tech.cwu(recipe.recipeType == DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS)
                : fuel.cwu(tech.cwu(false));
    }

    private boolean online() {
        return computation != null && getLevel() instanceof ServerLevel && showEnabled && !isInValid() && isRecipeLogicAvailable()
                && isWorkingEnabled() && !dockRecheckPending;
    }

    @Override
    public long gtlcore$computationCapacity() { return online() ? computation.gtlcore$computationCapacity() : 0; }

    @Override
    public long gtlcore$availableComputation() {
        return online() ? dispatch.available(ComputationNetwork.tick(getLevel()), computation.gtlcore$availableComputation()) : 0;
    }

    @Override
    public boolean gtlcore$canBridgeComputation() { return true; }

    @Override
    public ComputationSource.Receipt gtlcore$withdrawComputation(long amount) {
        return online() ? dispatch.withdraw(ComputationNetwork.tick(getLevel()), computation, amount) : null;
    }

    @Override
    public int requestCWUt(int amount, boolean simulate, Collection<IOpticalComputationProvider> seen) {
        seen.add(this);
        return ComputationNetwork.request(this, amount, simulate);
    }

    @Override
    public int getMaxCWUt(Collection<IOpticalComputationProvider> seen) {
        seen.add(this);
        // Only the legacy optical API is int-sized. GTL consumers share the full long budget.
        return ComputationMath.toInt(gtlcore$computationCapacity());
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
        if (getLevel() instanceof ServerLevel level) sample.begin(level.getGameTime());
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
        // GT restores paid work on enable. An idle cache by itself cannot prove admission.
        if (recipeLogic.isWorkingEnabled() != showEnabled || showEnabled && recipeLogic.isIdle()
                && recipeLogic.getDuration() > 0 && recipeLogic.getLastRecipe() != null && !schedule.damaged()) {
            recipeLogic.setWorkingEnabled(showEnabled);
        }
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
        MillenniumWorld.publish(level, getPos(), getFrontFacing(), startTick, archive.work(), mining.style(level));
    }

    void refreshProjection() { activate(); }

    private void deactivate() {
        mining.disconnect();
        sample.drain(dispatch.drainExport());
        loadVisible = false;
        if (computation != null) computation = new ComputationBuffer(this);
        if (getLevel() instanceof ServerLevel level) MillenniumWorld.publish(level, getPos(), null, -1, archive.work(), 0);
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
            var fuel = MillenniumFuel.find(recipe.id);
            if (fuel != null && fuel.wireless() && fuel.job().equals(archive.job())) {
                String strategy = fuel.strategy(recipeLogic.getDuration());
                if (!strategy.isEmpty()) lines.add(Component.translatable("gt_shanhai.production.wirelessRated")
                        .append(" " + MillenniumFuel.format(fuel.rate(strategy)) + " EU/t"));
            }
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
