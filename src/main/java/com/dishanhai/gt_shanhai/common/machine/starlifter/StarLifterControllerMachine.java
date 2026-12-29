package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProduction;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.culture.CultureEvents;
import com.dishanhai.gt_shanhai.common.item.StarfallItems;
import com.dishanhai.gt_shanhai.common.item.StarfallRecovery;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.lowdragmc.lowdraglib.gui.modular.ModularUI;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import com.lowdragmc.lowdraglib.syncdata.annotation.DescSynced;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.annotation.UpdateListener;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;

import java.util.Map;
import java.util.UUID;

public final class StarLifterControllerMachine extends WorkableElectricMultiblockMachine implements IMachineLife {
    private static final ManagedFieldHolder FIELDS = new ManagedFieldHolder(
            StarLifterControllerMachine.class, MANAGED_FIELD_HOLDER);
    @Persisted private boolean showEnabled = true;
    @Persisted private long startTick = -1;
    @Persisted private CompoundTag visualMemory = new CompoundTag();
    @Persisted private String evolutionOwner = "";
    private UUID placedOwner;
    @DescSynced private int materialTier = 1;
    @DescSynced @UpdateListener(methodName = "onEvolutionActiveSynced")
    private boolean evolutionActive;
    private final StellarEvolutionRuntime evolution = new StellarEvolutionRuntime(this);
    private Direction captureFront;
    private StarLifterWorld.CaptureReserve captureReserve;
    private volatile BlockPos failedPosition;
    private boolean portRecheckPending;
    private StarLifterVisualState visual;
    private long completedBatches;
    // Server tick only. A visual afterglow or a saved batch receipt cannot power another machine.
    private long harvestTick = Long.MIN_VALUE;

    public StarLifterControllerMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    @Override
    public ManagedFieldHolder getFieldHolder() {
        return FIELDS;
    }

    @Override
    public boolean isActive() {
        return evolutionActive || super.isActive();
    }

    private void onEvolutionActiveSynced(boolean active, boolean previous) {
        scheduleRenderUpdate();
    }

    @Override
    public void onLoad() {
        if (getLevel() instanceof ServerLevel level) {
            placedOwner = evolutionOwner.isEmpty() ? null : UUID.fromString(evolutionOwner);
            // The persisted flag alone does not rebuild a fresh pattern's dependency index or part handlers.
            isFormed = false;
            failedPosition = null;
            deactivate();
            materialTier = materialControllerTier(level);
        }
        super.onLoad();
        if (getLevel() instanceof ServerLevel level) evolution.updateModernization(level, evolution.site(level));
    }

    @Override
    public ModularUI createUI(Player player) {
        return new ModularUI(StarLifterTerminal.WIDTH + 8, StarLifterTerminal.HEIGHT + 94, this, player)
                .widget(new StarLifterTerminal.Frame(this));
    }

    @Override
    public void onMachinePlaced(LivingEntity placer, ItemStack stack) {
        if (placer instanceof ServerPlayer player) {
            setEvolutionOwner(player.getUUID());
        }
    }

    StellarEvolutionRuntime evolution() { return evolution; }

    @Override
    public InteractionResult onUse(BlockState state, Level level, BlockPos pos, Player player,
                                   InteractionHand hand, BlockHitResult hit) {
        if (!player.getItemInHand(hand).isEmpty()) {
            var result = StarfallRecovery.use(this, level, pos, player, hand, StarfallItems.NEUTRON.get(),
                    operator -> StarfallSpectroscopy.load(this, operator));
            if (result != InteractionResult.PASS) return result;
        }
        return super.onUse(state, level, pos, player, hand, hit);
    }

    boolean canActivateEvolution(ServerPlayer player) {
        return evolutionActivationBlocker(player).isEmpty();
    }

    String evolutionActivationBlocker(ServerPlayer player) {
        if (!canUseTerminal(player) || StellarEvolutionConfig.current() == null) return "unavailable";
        if (!StellarEvolutionSavedData.get(player.serverLevel().getServer()).available()) return "unavailable";
        if (!isStructureAvailable()) return "structure";
        if (evolutionOwner.isEmpty() ? !player.hasPermissions(2) : !player.getUUID().toString().equals(evolutionOwner)) {
            return evolutionOwner.isEmpty() ? "admin" : "owner";
        }
        var logic = getRecipeLogic();
        if (!logic.isIdle() && logic.getDuration() != 0) return logic.isSuspend() ? "paused" : "batch";
        return "";
    }

    boolean canManageEvolution(ServerPlayer player, UUID owner) {
        return canUseTerminal(player) && player.getUUID().equals(owner) && ownsEvolution(owner);
    }

    boolean canControlTerminal(ServerPlayer player) {
        if (!canUseTerminal(player) || !ownsEvolution(player.getUUID())) return false;
        var site = evolution.site(player.serverLevel());
        return site == null || site.owner.equals(player.getUUID());
    }

    boolean ownsEvolution(UUID owner) {
        return placedOwner == null || placedOwner.equals(owner);
    }

    UUID placedOwner() { return placedOwner; }

    void recordHarvestStep(ServerLevel level) {
        harvestTick = level.getServer().getTickCount();
    }

    boolean harvestingNow(ServerLevel level) {
        return harvestTick == level.getServer().getTickCount() && isWorkingEnabled()
                && StellarEvolutionSavedData.get(level.getServer()).available();
    }

    void setEvolutionOwner(UUID owner) {
        placedOwner = owner;
        evolutionOwner = owner.toString();
        markDirty();
    }

    public CompoundTag stellarEvolutionSummary(ServerLevel level) { return evolution.summary(level); }

    public CompoundTag stellarLastHarvest(ServerLevel level) {
        var site = evolution.site(level);
        return site == null ? new CompoundTag() : site.lastHarvest;
    }

    @Override
    public Widget createMainPage(FancyMachineUIWidget frame) {
        return new StarLifterTerminal(this, (StarLifterTerminal.Frame) frame);
    }

    BlockPos failedPosition() {
        return failedPosition;
    }

    long visualStartTick() {
        return startTick;
    }

    boolean isStructureAvailable() {
        return !isInValid() && isRecipeLogicAvailable();
    }

    int materialControllerTier(ServerLevel level) {
        var site = evolution.site(level);
        return site == null ? 1 : site.controllerTier;
    }

    public int materialTier() { return materialTier; }

    void synchronizeMaterialTier(ServerLevel level) {
        int tier = materialControllerTier(level);
        if (tier == materialTier) return;
        materialTier = tier;
        notifyBlockUpdate();
        scheduleRenderUpdate();
    }

    StarLifterVisualState visualState(ServerLevel level) {
        long tick = level.getGameTime();
        boolean formed = isStructureAvailable();
        var logic = getRecipeLogic();
        var recipe = formed && isWorkingEnabled() && logic.isWorking() ? logic.getLastRecipe() : null;
        long power = recipe == null ? 0 : RecipeHelper.getInputEUt(recipe);
        int visualPower = Math.max(StarLifterVisualState.powerLevel(power, GTValues.V[GTValues.UEV]),
                recipe == null ? 0 : StarLifterVisualState.throughputLevel(recipe.parallels, logic.getDuration()));
        int progress = recipe == null ? 0 : StarLifterVisualState.telemetryLevel(logic.getProgress(), logic.getDuration());
        var mode = StarLifterVisualState.Mode.DORMANT;
        if (formed && isWorkingEnabled()) {
            if (captureDepleted()) mode = StarLifterVisualState.Mode.DEPLETED;
            else if (logic.isWaiting()) mode = StarLifterVisualState.Mode.SCANNING;
            else if (recipe != null) mode = StarLifterVisualState.extractionMode(visualPower);
            else mode = StarLifterVisualState.Mode.IDLE;
        } else if (!formed && failedPosition != null) {
            mode = StarLifterVisualState.Mode.FAULT;
        }
        boolean linked = formed && StellarResonanceLinks.get(level.getServer()).endpoint(level, getPos(), true).resonant();
        var site = evolution.site(level);
        int reserve;
        int engineeringTier = 1;
        int spectrum = 0;
        if (site == null) {
            reserve = StarLifterVisualState.reserveLevel(captureRemaining(), StellarCaptureRules.current().workTicks());
            if (!StellarEvolutionSavedData.get(level.getServer()).available()) mode = StarLifterVisualState.Mode.FAULT;
        } else {
            var evolutionData = StellarEvolutionSavedData.get(level.getServer());
            var home = evolutionData.star(site.home);
            var star = home.reserve();
            reserve = star.remaining().multiply(java.math.BigInteger.valueOf(StarLifterVisualState.FULL_RESERVE))
                    .divide(star.original()).intValueExact();
            if (formed && isWorkingEnabled()) {
                mode = evolution.visualMode(tick);
                visualPower = evolution.visualLoad(tick);
                progress = evolution.visualProgress(tick);
            }
            var rules = StellarEvolutionConfig.current();
            spectrum = StarLifterVisualState.spectrum(home.typeId());
            if (formed && rules != null) {
                int stage = evolutionData.progress(site.owner).operatingStage(rules, evolution.structure(level, site));
                if (stage >= 0) engineeringTier = rules.stages().get(stage).tier();
            }
        }
        if (visual == null) {
            visual = visualMemory.isEmpty() ? new StarLifterVisualState(StarLifterVisualState.Mode.IDLE, tick, false,
                    reserve, (float) reserve / StarLifterVisualState.FULL_RESERVE, tick)
                    : StarLifterVisualState.load(visualMemory);
        }
        var energy = getEnergyContainer();
        int nodes = formed && site != null ? evolution.collectorInterlocks(engineeringTier)
                : failedPosition == null ? 0 : StarLifterStructure.collectorFault(getPos(), getFrontFacing(), failedPosition);
        var next = visual.update(mode, tick, linked, reserve, visualPower,
                StarLifterVisualState.telemetryLevel(energy.getEnergyStored(), energy.getEnergyCapacity()),
                progress, engineeringTier, nodes, site != null && mode.highLoad() && evolution.recentlySettled(tick), spectrum);
        if (next.lifecycle() != visual.lifecycle() || next.engineeringTier() != visual.engineeringTier()
                || next.ring().nodes() != visual.ring().nodes() || next.spectrum() != visual.spectrum()) {
            visualMemory = next.save();
            markDirty();
        }
        visual = next;
        return visual;
    }

    boolean isShowEnabled() {
        return showEnabled;
    }

    boolean canUseTerminal(ServerPlayer player) {
        return !isInvalid() && player.level() == getLevel()
                && player.distanceToSqr(Vec3.atCenterOf(getPos())) <= 64
                && MetaMachine.getMachine(player.level(), getPos()) == this;
    }

    long captureRemaining() {
        return captureReserve().remaining();
    }

    boolean captureDepleted() {
        return captureReserve().depleted();
    }

    boolean captureCanBeReactivated() {
        var reserve = captureReserve();
        return reserve.remaining() < StellarCaptureRules.current().workTicks()
                && (reserve.depleted() || reserve.blockedCost() > 0);
    }

    long completedBatches() {
        if (getLevel() instanceof ServerLevel level) {
            var site = evolution.site(level);
            if (site != null) return site.stock.sequence();
        }
        return completedBatches;
    }

    public void recordCompletedBatch() {
        completedBatches++;
        if (completedBatches == 1) emitNearbyCulture("started");
    }

    private void emitNearbyCulture(String target) {
        if (getLevel() instanceof ServerLevel level && StellarEvolutionSavedData.canMutate()) {
            CultureEvents.emitNearby(level, getPos(), 8, "stellar_machine", target, Map.of());
        }
    }

    private StarLifterWorld.CaptureReserve captureReserve() {
        Direction front = getFrontFacing();
        if (captureReserve == null || front != captureFront) {
            captureReserve = StarLifterWorld.captureReserve((ServerLevel) getLevel(),
                    BlockPos.containing(StarLifterStructure.center(getPos(), front)));
            captureFront = front;
        }
        return captureReserve;
    }

    @Override
    public boolean beforeWorking(GTRecipe recipe) {
        if (recipe != null && StellarPlasmaSpectrum.isPlasma(recipe.getId())) return false;
        long cost = captureBatchCost(recipe == null ? 1 : recipe.duration,
                recipe == null ? 1 : recipe.parallels);
        var reserve = captureReserve();
        if (reserve.remaining() >= cost) return super.beforeWorking(recipe);
        reserve.block(recipe == null ? 1 : Math.max(1, recipe.parallels));
        return false;
    }

    static long captureBatchCost(int duration, int parallels) {
        return (long) Math.max(1, duration) * Math.max(1, parallels);
    }

    void updateEvolutionActivity(long tick) {
        evolutionActive = isWorkingEnabled() && evolution.visualMode(tick).extracting();
    }

    @Override
    protected RecipeLogic createRecipeLogic(Object... args) {
        return new RecipeLogic(this) {
            @Override
            public void serverTick() {
                if (getLevel() instanceof ServerLevel level) {
                    if (!StellarEvolutionSavedData.get(level.getServer()).available()) {
                        evolutionActive = false;
                        return;
                    }
                    var site = evolution.site(level);
                    if (site != null) {
                        evolution.tick(level, site);
                        updateEvolutionActivity(level.getGameTime());
                        return;
                    }
                }
                evolutionActive = false;
                // Older saves may have cached a spectrum recipe under the classic recipe type.
                var cached = getLastRecipe();
                if (cached != null && StellarPlasmaSpectrum.isPlasma(cached.getId())) {
                    boolean enabled = StarLifterControllerMachine.this.isWorkingEnabled();
                    resetRecipeLogic();
                    if (!enabled) setWorkingEnabled(false);
                }
                super.serverTick();
            }

            @Override
            public void setWorkingEnabled(boolean enabled) {
                super.setWorkingEnabled(enabled);
                if (getLevel() instanceof ServerLevel level) evolution.refreshPausedExport(level);
                if (!enabled) {
                    harvestTick = Long.MIN_VALUE;
                    evolutionActive = false;
                    evolution.clearHarvestBlock();
                    evolution.interruptObservation();
                }
            }

            @Override
            public void findAndHandleRecipe() {
                if (!captureDepleted()) super.findAndHandleRecipe();
            }

            @Override
            public void handleRecipeWorking() {
                var recipe = getLastRecipe();
                int cost = Math.max(1, recipe.parallels);
                var reserve = captureReserve();
                int previous = getProgress();
                super.handleRecipeWorking();
                if (getProgress() > previous) {
                    long before = reserve.spent();
                    if (reserve.extract(cost)) emitNearbyCulture("reserve_depleted");
                    if (reserve.spent() > before && getLevel() instanceof ServerLevel level) recordHarvestStep(level);
                }
            }

            @Override
            public void onRecipeFinish() {
                var recipe = getLastRecipe();
                if (recipe != null) {
                    // Simulate the actual output route before GTLCore attempts any insertion.
                    var output = RecipeRunnerHelper.handleRecipe(IO.OUT, this.machine, recipe.outputs,
                            Map.of(), true, recipe, true);
                    if (!output.isSuccess()) {
                        setWaiting(output.reason());
                        return;
                    }
                }
                super.onRecipeFinish();
            }
        };
    }

    String reactivateCapture(ServerPlayer player) {
        if (!StellarEvolutionSavedData.get(player.serverLevel().getServer()).available()) return "action.ledger_unavailable";
        if (getLevel() instanceof ServerLevel level && evolution.site(level) != null) return "capture.invalid";
        if (!isStructureAvailable()) return "capture.invalid";
        var rules = StellarCaptureRules.current();
        if (!captureCanBeReactivated()) return "capture.ready";
        if (rules.items().isEmpty()) return "capture.no_rules";
        var inventory = player.getInventory();
        for (var entry : rules.items().entrySet()) {
            int held = 0;
            for (var stack : inventory.items) {
                if (stack.is(entry.getKey())) held += stack.getCount();
            }
            if (held < entry.getValue()) return "capture.missing";
        }
        var level = player.serverLevel();
        var data = StellarEvolutionSavedData.get(level.getServer());
        var reserve = captureReserve();
        var original = inventory.items.stream().map(ItemStack::copy).toList();
        try (var journal = new StellarPortJournal()) {
            journal.watchClassicReserve(level, player, reserve, () -> {
                for (int slot = 0; slot < original.size(); slot++) inventory.items.set(slot, original.get(slot));
                inventory.setChanged();
            });
            for (var entry : rules.items().entrySet()) {
                int left = entry.getValue();
                for (var stack : inventory.items) {
                    if (left == 0) break;
                    if (stack.is(entry.getKey())) {
                        int count = Math.min(left, stack.getCount());
                        stack.shrink(count);
                        left -= count;
                    }
                }
            }
            inventory.setChanged();
            reserve.replenish();
            data.commit(level, StellarEvolutionSavedData.Commit.REACTIVATE, journal);
        }
        recipeLogic.updateTickSubscription();
        StellarCulture.machine(player, getPos(), "recaptured", Map.of());
        return "capture.restored";
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        evolution.structureChanged();
        failedPosition = null;
        if (getLevel() instanceof ServerLevel level) {
            evolution.refreshPausedExport(level);
            StellarLegacy.observe(level, this);
        }
        activate();
    }

    @Override
    public void onStructureInvalid() {
        harvestTick = Long.MIN_VALUE;
        // GT resets the recipe status to IDLE; this is not an owner's resume request.
        boolean preservePause = getLevel() instanceof ServerLevel level && placedOwner != null
                && !isWorkingEnabled() && evolution.site(level) != null;
        super.onStructureInvalid();
        if (preservePause && isWorkingEnabled()) getRecipeLogic().setWorkingEnabled(false);
        evolutionActive = false;
        evolution.stopPausedExport();
        evolution.structureChanged();
        failedPosition = null;
        startTick = -1;
        deactivate();
    }

    /** GT already matched every other position when this dependency was indexed. */
    public boolean checkChangedPosition(ServerLevel level, BlockPos pos) {
        char symbol = StarLifterStructure.symbolAt(getPos(), getFrontFacing(), pos);
        var state = level.getBlockState(pos);
        if (StarLifterStructure.matches(symbol, state)) {
            StarLifterWorld.materialChanged(level, getPos(), pos, state);
            if (StarLifterStructure.role(symbol) != null) evolution.structureChanged();
            if (symbol == 'K' && !portRecheckPending) {
                portRecheckPending = true;
                var server = level.getServer();
                // The block state notification can arrive before the new port's block entity exists.
                server.tell(new TickTask(server.getTickCount(), () -> {
                    portRecheckPending = false;
                    if (!isStructureAvailable()) return;
                    if (checkPatternWithLock()) {
                        onStructureFormed();
                    } else {
                        invalidateStructure(level, null);
                    }
                }));
            }
            return true;
        }
        invalidateStructure(level, pos.immutable());
        return true;
    }

    private long lastWorkbenchCheck = Long.MIN_VALUE;

    String checkWorkbenchStructure(ServerLevel level) {
        long tick = level.getGameTime();
        if (lastWorkbenchCheck != Long.MIN_VALUE && tick - lastWorkbenchCheck < 100) {
            return "workbench.diagnostic.cooldown";
        }
        var lock = getPatternLock();
        if (!lock.tryLock()) return "workbench.diagnostic.busy";
        try {
            lastWorkbenchCheck = tick;
            var state = new MultiblockState(level, getPos());
            if (getPattern().checkPatternAt(state, false)) return "action.applied";
            return state.error == MultiblockState.UNLOAD_ERROR ? "diagnostic.unloaded" : "workbench.diagnostic.scan_failed";
        } finally {
            lock.unlock();
        }
    }

    private void invalidateStructure(ServerLevel level, BlockPos failed) {
        onStructureInvalid();
        failedPosition = failed;
        var structures = MultiblockWorldSavedData.getOrCreate(level);
        structures.removeMapping(getMultiblockState());
        structures.addAsyncLogic(this);
    }

    @Override
    public void asyncCheckPattern(long periodId) {
        BlockPos failed = failedPosition;
        if (failed != null && getLevel() instanceof ServerLevel level) {
            var chunk = level.getChunkSource().getChunkForLighting(SectionPos.blockToSectionCoord(failed.getX()),
                    SectionPos.blockToSectionCoord(failed.getZ()));
            if (chunk == null || !StarLifterStructure.matches(StarLifterStructure.symbolAt(getPos(), getFrontFacing(), failed),
                    chunk.getBlockState(failed))) return;
        }
        super.asyncCheckPattern(periodId);
    }

    @Override
    public void onPartUnload() {
        harvestTick = Long.MIN_VALUE;
        super.onPartUnload();
        evolutionActive = false;
        evolution.stopPausedExport();
        evolution.structureChanged();
        deactivate();
    }

    @Override
    public void onUnload() {
        harvestTick = Long.MIN_VALUE;
        evolution.interruptObservation();
        evolution.cancelCertification();
        evolution.stopModernization();
        evolution.stopPausedExport();
        deactivate();
        if (getLevel() instanceof ServerLevel level) StellarLegacy.untrack(level, this);
        super.onUnload();
    }

    @Override
    public void onMachineRemoved() {
        harvestTick = Long.MIN_VALUE;
        evolution.stopPausedExport();
        deactivate();
        if (getLevel() instanceof ServerLevel level) {
            StellarLegacy.untrack(level, this);
            var site = evolution.site(level);
            if (StellarEvolutionSavedData.canMutate() && site != null && site.controllerTier > 1) {
                site.controllerTier = 1;
                StellarEvolutionSavedData.get(level.getServer()).setDirty();
            }
            var address = GlobalPos.of(level.dimension(), getPos());
            StellarResonanceLinks.get(level.getServer()).unlink(address);
            HelioliftProduction.harvesterRemoved(level, address);
        }
    }

    @Override
    protected InteractionResult onSoftMalletClick(Player player, InteractionHand hand, Direction side, BlockHitResult hit) {
        if (!isRemote()) {
            if (!StellarEvolutionSavedData.canMutate()) {
                player.displayClientMessage(Component.translatable(StarLifterTerminal.TEXT + "action.replay_locked"), true);
                return InteractionResult.FAIL;
            }
            if (!(player instanceof ServerPlayer serverPlayer) || !canControlTerminal(serverPlayer)) {
                player.displayClientMessage(Component.translatable(StarLifterTerminal.TEXT + "action.read_only"), true);
                return InteractionResult.FAIL;
            }
            setShowEnabled(!showEnabled);
            player.displayClientMessage(Component.translatable("gt_shanhai.multiblock.star_lifter."
                    + (showEnabled ? "enabled" : "disabled")), true);
        }
        return InteractionResult.sidedSuccess(isRemote());
    }

    void setShowEnabled(boolean enabled) {
        if (showEnabled == enabled) return;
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
        if (!(getLevel() instanceof ServerLevel level) || !showEnabled || !isStructureAvailable()) return;
        boolean starting = startTick < 0;
        if (starting) {
            startTick = level.getGameTime();
            markDirty();
        }
        var front = getFrontFacing();
        StarLifterWorld.activateController(level, getPos(), StarLifterStructure.center(getPos(), front),
                StarLifterStructure.heading(front), startTick, visualState(level), materialControllerTier(level));
        if (starting) emitNearbyCulture("ring_started");
    }

    private void deactivate() {
        if (getLevel() instanceof ServerLevel level) StarLifterWorld.deactivateController(level, getPos());
    }

    public static MultiblockMachineDefinition register() {
        return GTDishanhaiRegistration.REGISTRATE.multiblock(StarLifterStructure.ID, StarLifterControllerMachine::new)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .tier(GTValues.UEV)
                .recipeTypes(DShanhaiRecipeTypes.STELLAR_DECONSTRUCTION)
                .pattern(StarLifterStructure::pattern)
                .appearanceBlock(() -> DShanhaiBlocks.STAR_LIFTER_TERMINAL.get())
                .renderer(() -> new com.dishanhai.gt_shanhai.client.renderer.machine.StarLifterControllerRenderer())
                .tooltips(Component.translatable("gt_shanhai.star_lifter.dossier.eyebrow").withStyle(ChatFormatting.GOLD),
                        Component.translatable("gt_shanhai.star_lifter.dossier.class").withStyle(ChatFormatting.GOLD),
                        Component.translatable("gt_shanhai.star_lifter.dossier.motto"),
                        Component.translatable("gt_shanhai.star_lifter.dossier.intro"),
                        Component.translatable("gt_shanhai.star_lifter.dossier.purpose"),
                        Component.translatable("gt_shanhai.star_lifter.dossier.quote").withStyle(ChatFormatting.GOLD),
                        Component.translatable("gt_shanhai.star_lifter.dossier.shift").withStyle(ChatFormatting.GRAY),
                        Component.translatable("gt_shanhai.star_lifter.dossier.ctrl").withStyle(ChatFormatting.GRAY))
                .register();
    }
}
