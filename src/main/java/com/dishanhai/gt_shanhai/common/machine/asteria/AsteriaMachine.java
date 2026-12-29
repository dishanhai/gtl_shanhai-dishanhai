package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.machine.StellarControl;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation;
import com.dishanhai.gt_shanhai.common.machine.thread.NativeRecipeThreadRuntime;
import com.dishanhai.gt_shanhai.common.recipe.AsteriaCollectionRecipes;
import com.dishanhai.gt_shanhai.common.util.HubMachineHelper;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.fancyconfigurator.CombinedDirectionalFancyConfigurator;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.gtlcore.gtlcore.api.machine.ISuspendableMachine;
import org.gtlcore.gtlcore.api.machine.trait.ILockRecipe;
import org.gtlcore.gtlcore.api.machine.trait.IRecipeStatus;
import org.gtlcore.gtlcore.api.recipe.IGTRecipe;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import org.gtlcore.gtlcore.common.data.GTLRecipeTypes;

import java.util.List;
import java.util.Map;

public final class AsteriaMachine extends WorkableElectricMultiblockMachine
        implements NativeRecipeThreadRuntime.RetryableDelivery, NativeRecipeThreadRuntime.ParallelBudget {
    public static final String ID = "asteria";
    static final String TEXT = "gt_shanhai.multiblock.asteria.";
    private static final ManagedFieldHolder FIELDS = new ManagedFieldHolder(AsteriaMachine.class, MANAGED_FIELD_HOLDER);
    @Persisted private long miningTicks;
    @Persisted private long deliveredBatches;
    @Persisted private long lastCompletionTick = -1;
    @Persisted private CompoundTag deliveries = new CompoundTag();
    private final AsteriaSurvey survey = new AsteriaSurvey();
    private final AsteriaResearch.State research = new AsteriaResearch.State();
    private AsteriaLedger ledger = new AsteriaLedger();
    private AsteriaBatches.Quote quote = AsteriaBatches.Quote.unavailable("", "unknown");
    private int pendingRebuilds;
    private boolean disconnecting;
    final AsteriaLoad effects = new AsteriaLoad();

    public AsteriaMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    @Override
    public ManagedFieldHolder getFieldHolder() {
        return FIELDS;
    }

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        if (forDrop) return;
        tag.put("AsteriaProduction", ledger.save());
        tag.put("AsteriaSurvey", survey.save());
        research.save(tag);
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        ledger = tag.contains("AsteriaProduction") ? AsteriaLedger.load(tag.getCompound("AsteriaProduction"))
                : new AsteriaLedger();
        survey.load(tag.getCompound("AsteriaSurvey"));
        research.load(tag);
        quote = AsteriaBatches.Quote.unavailable(ledger.plan().recipe(), "unknown");
    }

    public static MultiblockMachineDefinition register() {
        return GTDishanhaiRegistration.REGISTRATE.multiblock(ID, AsteriaMachine::new)
                .blockProp(properties -> properties.lightLevel(state -> 13))
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .tier(GTValues.UEV)
                .recipeTypes(DShanhaiRecipeTypes.ASTERIA_MINING, DShanhaiRecipeTypes.ASTERIA_COLLECTION)
                .recipeModifier((machine, recipe, params, result) ->
                        machine instanceof AsteriaMachine array ? AsteriaBatches.plan(array, recipe) : recipe)
                .appearanceBlock(() -> AsteriaBlocks.get("plating"))
                .pattern(AsteriaStructure::pattern)
                .shapeInfos(AsteriaStructure::previews)
                .workableCasingRenderer(new ResourceLocation("gtceu", "block/casings/hpca/high_power_casing"),
                        new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/multiblock/asteria"))
                .tooltips(Component.translatable(TEXT + "tooltip.0"), Component.translatable(TEXT + "tooltip.1"),
                        Component.translatable(TEXT + "tooltip.2"), Component.translatable(TEXT + "tooltip.3"),
                        Component.translatable(TEXT + "tooltip.4", AsteriaLayout.PORT_COUNT))
                .register();
    }

    @Override
    public void onLoad() {
        if (getLevel() instanceof ServerLevel) {
            // A saved formation flag does not certify the current blocks or chunks.
            isFormed = false;
            if (getActiveRecipeType() < 0 || getActiveRecipeType() >= getRecipeTypes().length) {
                super.setActiveRecipeType(0);
            }
        }
        super.onLoad();
        AsteriaShell.watch(this);
    }

    @Override
    public void onUnload() {
        AsteriaShell.unwatch(this);
        if (getLevel() instanceof ServerLevel level) {
            var data = MultiblockWorldSavedData.getOrCreate(level);
            if (data.mapping.get(getPos()) == getMultiblockState()) data.removeMapping(getMultiblockState());
        }
        super.onUnload();
    }

    @Override
    public boolean checkPattern() {
        // Avoid repeated full GT matches while the main thread still sees gaps or missing chunks.
        if (getLevel() instanceof ServerLevel && !AsteriaShell.check(this)) {
            getMultiblockState().setError(MultiblockState.UNINIT_ERROR);
            return false;
        }
        return super.checkPattern();
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        if (!(getLevel() instanceof ServerLevel level)) return;
        AsteriaShell.formed(this);
        // GTL queues a rebuild of the port handlers during super.onStructureFormed().
        // Do not admit or complete a batch against the previous set of handlers.
        var server = level.getServer();
        pendingRebuilds++;
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (--pendingRebuilds != 0 || isInValid() || !isRecipeLogicAvailable()) return;
            if (recipeLogic.isIdle()) recipeLogic.markLastRecipeDirty();
            recipeLogic.updateTickSubscription();
        }));
    }

    @Override
    public void onStructureInvalid() {
        disconnecting = true;
        try {
            super.onStructureInvalid();
        } finally {
            disconnecting = false;
        }
        AsteriaShell.detached(this);
    }

    @Override
    public void onPartUnload() {
        super.onPartUnload();
        isFormed = false;
        var remaining = getParts();
        for (var part : remaining) part.removedFromController(this);
        remaining.clear();
        updatePartPositions();
        AsteriaShell.detached(this);
        if (getLevel() instanceof ServerLevel level) {
            MultiblockWorldSavedData.getOrCreate(level).removeMapping(getMultiblockState());
        }
    }

    void invalidateShell() {
        if (!isFormed() || !(getLevel() instanceof ServerLevel level)) return;
        onStructureInvalid();
        var data = MultiblockWorldSavedData.getOrCreate(level);
        data.removeMapping(getMultiblockState());
        data.addAsyncLogic(this);
    }

    @Override
    public boolean isRecipeLogicAvailable() {
        return super.isRecipeLogicAvailable() && (isRemote() || AsteriaShell.check(this));
    }

    public boolean miningWorking() {
        return AsteriaProgress.working(isRecipeLogicAvailable(), recipeLogic.getStatus(), recipeLogic.getProgress(),
                recipeLogic.getDuration());
    }

    public int miningProgress() {
        return AsteriaProgress.progress(recipeLogic.getProgress(), miningDuration());
    }

    public int miningDuration() {
        return Math.max(0, recipeLogic.getDuration());
    }

    public long miningTicks() {
        return miningTicks;
    }

    public long lastCompletionTick() {
        return lastCompletionTick;
    }

    public long computationAvailable() {
        if (!(getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !isFormed() || pendingRebuilds != 0 || disconnecting) return 0;
        return MillenniumComputation.available(getParts(), this);
    }

    public long deliveredBatches() {
        return Math.max(0, deliveredBatches);
    }

    public long baseParallel() {
        int mask = researchMask();
        return AsteriaResearch.capacity(legacyParallel(), mask, getActiveRecipeType());
    }

    @Override public long parallelBudget() {
        var plan = miningPlan();
        return Math.min(plan.max(), AsteriaParallel.capacity(baseParallel(), Math.min(plan.cwu(), computationAvailable())));
    }

    @Override public long paidLanes(GTRecipe recipe) {
        return AsteriaBatches.validPayment(recipe) ? AsteriaBatches.lanes(recipe) : 0;
    }
    @Override public boolean singleBatch() { return miningPlan().constrained() || miningPlan().minimum() > 1; }

    @Override public GTRecipe previewDelivery(GTRecipe paid) { return AsteriaDelivery.forOutputCheck(paid); }

    int researchMask() {
        // Fail closed on an unknown future mask. Retain the raw value for a later reader.
        int mask = research.mask();
        return AsteriaResearch.points(deliveredBatches(), mask) < 0 ? -1 : mask;
    }

    boolean unlockResearch(int node) {
        if (!(getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !isFormed() || pendingRebuilds != 0 || disconnecting
                || !research.unlock(deliveredBatches(), node)) return false;
        refreshPlan(); // A paid recipe keeps its original counts; invalidate only future lookups.
        return true;
    }

    long legacyParallel() {
        return AsteriaParallel.base(deliveredBatches(), DShanhaiConfig.COMMON_SPEC.isLoaded()
                ? DShanhaiConfig.COMMON.asteriaBaseMultiplier.get() : 1L);
    }

    public long activeParallel() {
        var batch = recipeLogic.getLastRecipe();
        return batch == null || miningDuration() == 0 ? 0 : AsteriaBatches.lanes(batch);
    }

    public long activeCwu() {
        var batch = recipeLogic.getLastRecipe();
        return batch == null || miningDuration() == 0 ? 0 : AsteriaBatches.cost(batch);
    }

    @Override
    public ModularUI createUI(Player player) {
        return super.createUI(player).widget(new AsteriaTelemetry(this)).widget(new StellarControl(this));
    }

    AsteriaPlan miningPlan() { return ledger.plan(); }
    void quote(AsteriaBatches.Quote next) { quote = next; }
    long surveyLimit(ResourceLocation id) { return survey.capacity(id); }

    double outputMultiplier() {
        var hub = HubMachineHelper.findHub(this);
        if (hub == null) return 1;
        double value = HubMachineHelper.outputMultiplier(hub, HubMachineHelper.outputThreads(this, hub));
        return value > 1 ? value : 1;
    }

    private long plannedProduct(GTRecipe recipe, long lanes, double multiplier) {
        // Match AsteriaBatches.scale followed by MaintenanceBypassRecipeMixin.setupRecipe.
        // The hub rounds each output stack after parallel scaling, including duplicate products.
        var batch = AsteriaBatches.outputPreview(recipe, lanes, multiplier);
        return AsteriaDelivery.manifest(batch).getOrDefault(miningPlan().product(), 0L);
    }

    long orderLimit(GTRecipe recipe) {
        var plan = miningPlan();
        if (!plan.targeted()) return plan.max();
        double multiplier = outputMultiplier();
        long unit = plannedProduct(recipe, 1, multiplier);
        if (multiplier == 1) return plan.limit(ledger.done(), unit);
        return plan.limit(ledger.done(), unit, lanes -> plannedProduct(recipe, lanes, multiplier));
    }

    public long productionRevision() { return ledger.revision(); }

    private GTRecipe selected(ServerLevel level, String id) {
        if (id.isEmpty()) return null;
        var key = new ResourceLocation(id);
        var manager = level.getRecipeManager();
        for (var type : getRecipeTypes()) {
            var recipe = type.getRecipe(manager, key);
            if (recipe != null && type == recipe.recipeType && key.equals(recipe.id)) return recipe;
        }
        var nativeType = GTLRecipeTypes.MINER_MODULE_RECIPES;
        var recipe = nativeType.getRecipe(manager, key);
        return recipe != null && recipe.recipeType == nativeType && key.equals(recipe.id) ? recipe : null;
    }

    public CompoundTag productionView() {
        var plan = miningPlan();
        var selected = getLevel() instanceof ServerLevel level ? selected(level, plan.recipe()) : null;
        double multiplier = outputMultiplier();
        long unit = selected == null || plan.product().isEmpty() ? 0
                : plannedProduct(selected, 1, multiplier);
        var view = ledger.view(unit);
        view.putLong("OutputMultiplier", (long) multiplier);
        view.putBoolean("OutputHalf", multiplier % 1 == 0.5);
        var id = plan.recipe().isEmpty() ? null : new ResourceLocation(plan.recipe());
        view.putLong("SurveyRemaining", survey.remaining(id));
        view.putLong("SurveyTotal", AsteriaSurvey.total(id));
        quote.write(view);
        if (!ledger.valid() || recoveryBlocked()) view.putString("Reason", "invalid");
        else if (ledger.complete()) view.putString("Reason", "done");
        else if (id != null && selected == null) view.putString("Reason", "recipe");
        return view;
    }

    /** StellarControl verifies the live menu, revision, distance and edit access before this call. */
    public boolean productionCommand(CompoundTag cmd) {
        if (!(getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !isRecipeLogicAvailable() || pendingRebuilds != 0 || disconnecting || recoveryBlocked()) return false;
        var next = AsteriaPlan.command(cmd);
        if (next == null) return false;
        var recipe = selected(level, next.recipe());
        if (!next.recipe().isEmpty() && recipe == null) return false;
        if (next.targeted() && (recipe == null || !AsteriaDelivery.manifest(recipe).containsKey(next.product()))) {
            return false;
        }
        if (!ledger.change(next)) return false;
        if (recipe != null) super.setActiveRecipeType(recipe.recipeType == DShanhaiRecipeTypes.ASTERIA_MINING ? 0 : 1);
        refreshPlan();
        return true;
    }

    @Override
    public boolean keepSubscribing() {
        // An optical budget or a missing data pack can recover without an inventory notification.
        return super.keepSubscribing() || ledger != null && !ledger.complete()
                && (!miningPlan().recipe().isEmpty() || miningPlan().minimum() > 1);
    }

    List<AsteriaTelemetry.Receipt> receipts() {
        return AsteriaTelemetry.Receipt.load(deliveries);
    }

    @Override
    public void setActiveRecipeType(int index) {
        if (index < 0 || index >= getRecipeTypes().length || index == getActiveRecipeType()) return;
        boolean remote = isRemote();
        if (!remote) {
            var plan = miningPlan();
            if (recoveryBlocked() || !ledger.change(plan.recipe().isEmpty() ? plan : AsteriaPlan.AUTO)) return;
        }
        super.setActiveRecipeType(index);
        if (!remote) refreshPlan();
    }

    private void refreshPlan() {
        quote = AsteriaBatches.Quote.unavailable(miningPlan().recipe(), "unknown");
        // The paid batch keeps its inputs and outputs. The new mode starts with a fresh lookup.
        if (recipeLogic instanceof ILockRecipe lock) lock.setLockRecipe(null);
        recipeLogic.markLastRecipeDirty();
        recipeLogic.updateTickSubscription();
        markDirty();
    }

    private boolean recoveryBlocked() {
        var runtime = NativeRecipeThreadRuntime.of(recipeLogic);
        if (runtime != null && runtime.recoveryBlocked()) return true;
        var paid = recipeLogic.getLastRecipe();
        return recipeLogic.getDuration() > 0 && (paid == null || !AsteriaBatches.validPayment(paid));
    }

    @Override
    public boolean beforeWorking(GTRecipe recipe) {
        if (recipe == null || !ledger.valid() || ledger.complete() || !miningPlan().allows(recipe.id)
                || recoveryBlocked() || !AsteriaDelivery.supported(recipe)) return false;
        long lanes = AsteriaBatches.lanes(recipe);
        if (lanes < miningPlan().minimum() || lanes > miningPlan().max() || lanes > surveyLimit(recipe.id)
                || AsteriaBatches.cost(recipe) > miningPlan().cwu()
                || AsteriaBatches.cost(recipe) < AsteriaSurvey.minimumCwu(recipe.id)) return false;
        if (miningPlan().constrained() && IGTRecipe.of(recipe).getRealParallels() > lanes) return false;
        if (miningPlan().targeted()) {
            long actual = AsteriaDelivery.manifest(recipe).getOrDefault(miningPlan().product(), 0L);
            if (actual <= 0 || !(getLevel() instanceof ServerLevel level)) return false;
            var source = selected(level, miningPlan().recipe());
            if (source == null || actual != plannedProduct(source, lanes, outputMultiplier())) return false;
        }
        return AsteriaCollectionRecipes.accepts(getRecipeType(), recipe.recipeType)
                && isRecipeLogicAvailable()
                && pendingRebuilds == 0 && AsteriaBatches.powered(this, recipe)
                && super.beforeWorking(recipe);
    }

    @Override
    public boolean dampingWhenWaiting() {
        return false;
    }

    @Override
    public void attachSideTabs(TabsWidget tabs) {
        tabs.setMainTab(this);
        tabs.attachSubTab(new AsteriaModeTab(this));
        var directional = CombinedDirectionalFancyConfigurator.of(this, this);
        if (directional != null) tabs.attachSubTab(directional);
    }

    @Override
    public void addDisplayText(List<Component> lines) {
        super.addDisplayText(lines);
        var paid = recipeLogic.getLastRecipe();
        if (paid != null && recipeLogic.getDuration() > 0
                && !AsteriaCollectionRecipes.accepts(getRecipeType(), paid.recipeType)) {
            lines.add(Component.translatable(TEXT + "next_mode"));
        }
        if (getRecipeType() != DShanhaiRecipeTypes.ASTERIA_COLLECTION) return;
        if (getLevel() instanceof ServerLevel level && AsteriaCollectionRecipes.empty(level.getRecipeManager())) {
            lines.add(Component.translatable(TEXT + "miner_module_empty"));
        }
    }

    @Override
    protected RecipeLogic createRecipeLogic(Object... args) {
        return new RecipeLogic(this) {
            @Override
            public void serverTick() {
                if (pendingRebuilds != 0 || !isRecipeLogicAvailable() || recoveryBlocked()) return;
                super.serverTick();
            }

            @Override
            public void findAndHandleRecipe() {
                if (duration > 0 || pendingRebuilds != 0 || !isRecipeLogicAvailable()
                        || !(getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
                var threads = NativeRecipeThreadRuntime.of(this);
                if (threads != null && threads.isFinishing()) return;
                if (!ledger.valid() || ledger.complete()) {
                    recipeDirty = false;
                    return;
                }
                var plan = miningPlan();
                // An order, finite target or controller-wide cap cannot be committed twice by different threads.
                if (threads != null && threads.isAdmitting() && threads.getActiveRecipeThreadCount() > 0 && plan.constrained()) {
                    return;
                }
                if (plan.recipe().isEmpty()) {
                    quote = AsteriaBatches.Quote.unavailable("", "unknown");
                    super.findAndHandleRecipe();
                    if (duration == 0 && isIdle() && lastRecipe == null && machine.hasProxies()
                            && getRecipeType() == DShanhaiRecipeTypes.ASTERIA_MINING
                            && !(recipeLogic instanceof ILockRecipe lock && lock.isLock() && lock.getLockRecipe() != null)) {
                        // An isotope branch can hide an ordinary drill even when the lookup
                        // returned no candidate. Recover only these registered, enabled IDs.
                        for (var id : AsteriaPlan.ORDINARY_DRILLS) {
                            var drill = getRecipeType().getRecipe(level.getRecipeManager(), id);
                            if (drill != null && drill.recipeType == getRecipeType() && id.equals(drill.id)
                                    && RecipeRunnerHelper.matchRecipeInputNocache(machine, AsteriaDelivery.copyForMining(drill))
                                    && drill.checkConditions(this).isSuccess()
                                    && checkMatchedRecipeAvailable(drill)) break;
                        }
                    }
                    if (duration == 0) quote = quote.rejected();
                    return;
                }
                lastRecipe = lastOriginRecipe = null;
                recipeDirty = false;
                if (recipeLogic instanceof IRecipeStatus statuses) {
                    statuses.setRecipeStatus(null);
                    statuses.setWorkingStatus(null);
                }
                var candidate = selected(level, plan.recipe());
                if (candidate == null || !AsteriaCollectionRecipes.accepts(getRecipeType(), candidate.recipeType)) {
                    quote = AsteriaBatches.Quote.unavailable(plan.recipe(), "recipe");
                } else if (!candidate.checkConditions(this).isSuccess()) {
                    quote = AsteriaBatches.Quote.unavailable(plan.recipe(), "condition");
                } else if (!machine.hasProxies()) {
                    quote = AsteriaBatches.Quote.unavailable(plan.recipe(), "inputs");
                } else {
                    // The selected entry is the sole candidate. Never fall back when a reagent is missing.
                    quote = AsteriaBatches.Quote.unavailable(plan.recipe(), "unknown");
                    if (!checkMatchedRecipeAvailable(candidate)) quote = quote.rejected();
                }
            }

            @Override
            public boolean checkMatchedRecipeAvailable(GTRecipe match) {
                if (match == null || duration > 0 || !ledger.valid() || ledger.complete()) return false;
                if (miningPlan().allows(match.id)) return super.checkMatchedRecipeAvailable(AsteriaDelivery.forOutputCheck(match));
                if (!miningPlan().recipe().isEmpty() || getRecipeType() != DShanhaiRecipeTypes.ASTERIA_MINING) return false;
                // GTL narrows the index to one hit. An opt-in recipe can shadow its ordinary subset.
                var visible = getRecipeType().getLookup().getRecipeIterator(AsteriaMachine.this,
                        recipe -> !AsteriaPlan.explicit(recipe.id));
                while (visible.hasNext()) {
                    var candidate = visible.next();
                    if (candidate != null && super.checkMatchedRecipeAvailable(AsteriaDelivery.forOutputCheck(candidate))) return true;
                }
                return false;
            }

            @Override
            public void setupRecipe(GTRecipe recipe) {
                if (duration > 0 && lastRecipe != null) return;
                super.setupRecipe(recipe);
                if (lastRecipe != null && isWorking() && progress == 0 && duration > 0) {
                    AsteriaDelivery.paid(lastRecipe, ledger.order());
                    AsteriaMachine.this.markDirty();
                }
            }

            @Override
            public GTRecipe.ActionResult handleTickRecipe(GTRecipe recipe) {
                // The energy hatch may have changed since this batch was admitted.
                if (!AsteriaBatches.powered(AsteriaMachine.this, recipe)) {
                    return GTRecipe.ActionResult.fail(RecipeResult.FAIL_VOLTAGE_TIER::reason);
                }
                var conditions = recipe.checkConditions(this);
                return conditions.isSuccess() ? super.handleTickRecipe(recipe) : conditions;
            }

            @Override
            public void handleRecipeWorking() {
                if (lastRecipe == null || progress >= duration) return;
                int before = progress;
                long price = AsteriaBatches.cost(lastRecipe);
                try (var credit = price == 0 ? null : MillenniumComputation.reserve(getParts(), price, AsteriaMachine.this)) {
                    if (price > 0 && credit == null) {
                        setWaiting(Component.translatable(TEXT + "insufficient_cwu", price));
                        return;
                    }
                    super.handleRecipeWorking();
                    if (AsteriaProgress.advanced(getStatus(), before, progress)) {
                        if (credit != null) credit.commit();
                        if (effects.paid(getLevel().getGameTime(), AsteriaBatches.lanes(lastRecipe), price)) {
                            miningTicks = AsteriaLedger.sum(miningTicks, 1);
                        }
                        AsteriaDelivery.worked(lastRecipe, ledger, RecipeHelper.getInputEUt(lastRecipe));
                        AsteriaMachine.this.markDirty();
                    }
                }
            }

            @Override
            public void resetRecipeLogic() {
                // Replacing a port or repairing either ring must not charge for the same batch twice.
                if (disconnecting && (isSuspend() || lastRecipe != null && duration > 0)) {
                    markLastRecipeDirty();
                    updateTickSubscription();
                    return;
                }
                super.resetRecipeLogic();
            }

            @Override
            public void onRecipeFinish() {
                if (lastRecipe == null || duration <= 0 || progress < duration) return;
                long lanes = AsteriaBatches.lanes(lastRecipe);
                if (lanes > survey.capacity(lastRecipe.id)) {
                    setWaiting(Component.translatable("gt_shanhai.production.reason.survey"));
                    return;
                }
                // GTL can chain another batch inside onRecipeFinish. Issue a receipt only on actual delivery.
                var preview = previewDelivery(lastRecipe);
                if (!RecipeRunnerHelper.handleRecipe(IO.OUT, machine, preview.outputs, Map.of(), true, preview, true)
                        .isSuccess()) {
                    setWaiting(Component.translatable(TEXT + "output_full"));
                    return;
                }
                var pending = AsteriaDelivery.deliver(machine, lastRecipe);
                if (pending != null) {
                    lastRecipe = pending;
                    AsteriaMachine.this.markDirty();
                    setWaiting(Component.translatable(TEXT + "output_full"));
                    return;
                }
                lastRecipe.postWorking(machine);
                machine.afterWorking();
                lastCompletionTick = getLevel().getGameTime();
                var delivered = new AsteriaTelemetry.Receipt(lastCompletionTick, lastRecipe.id,
                        lastRecipe.recipeType == DShanhaiRecipeTypes.ASTERIA_MINING ? 0 : 1,
                        duration, RecipeHelper.getInputEUt(lastRecipe));
                survey.delivered(lastRecipe.id, lanes);
                effects.delivered(AsteriaDelivery.record(lastRecipe, ledger));
                deliveries = delivered.prependTo(deliveries);
                deliveredBatches = AsteriaParallel.delivered(deliveredBatches);
                boolean boosted = AsteriaBatches.cost(lastRecipe) > 0;
                AsteriaMachine.this.markDirty();
                setStatus(Status.IDLE);
                super.resetRecipeLogic();
                if (machine instanceof ISuspendableMachine stop && stop.gtlcore$isSuspendAfterFinish()) {
                    setStatus(Status.SUSPEND);
                    stop.gtlcore$setSuspendAfterFinish(false);
                } else if (boosted) {
                    // The last paid tick is still charged to this epoch. Quote again on the next one.
                    markLastRecipeDirty();
                    updateTickSubscription();
                } else {
                    findAndHandleRecipe();
                }
            }
        };
    }
}
