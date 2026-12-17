package com.dishanhai.gt_shanhai.common.machine.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.gui.fancy.TabsWidget;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.fancyconfigurator.CombinedDirectionalFancyConfigurator;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.trait.RecipeLogic;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.FactoryBlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.lowdragmc.lowdraglib.syncdata.annotation.Persisted;
import com.lowdragmc.lowdraglib.syncdata.field.ManagedFieldHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import org.gtlcore.gtlcore.api.machine.ISuspendableMachine;
import org.gtlcore.gtlcore.api.machine.trait.ILockRecipe;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import org.gtlcore.gtlcore.common.data.GTLRecipeTypes;

import java.util.List;
import java.util.Map;

public final class AsteriaMachine extends WorkableElectricMultiblockMachine {
    public static final String ID = "asteria";
    static final String TEXT = "gt_shanhai.multiblock.asteria.";
    private static final ManagedFieldHolder FIELDS = new ManagedFieldHolder(AsteriaMachine.class, MANAGED_FIELD_HOLDER);
    @Persisted private long miningTicks;
    @Persisted private long lastCompletionTick = -1;
    private int pendingRebuilds;
    private boolean disconnecting;

    public AsteriaMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    @Override
    public ManagedFieldHolder getFieldHolder() {
        return FIELDS;
    }

    public static MultiblockMachineDefinition register() {
        return GTDishanhaiRegistration.REGISTRATE.multiblock(ID, AsteriaMachine::new)
                .blockProp(properties -> properties.lightLevel(state -> 13))
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .tier(GTValues.UEV)
                .recipeTypes(DShanhaiRecipeTypes.ASTERIA_MINING, GTLRecipeTypes.MINER_MODULE_RECIPES)
                .recipeModifier((machine, recipe, params, result) -> recipe)
                .appearanceBlock(() -> AsteriaBlocks.get("plating"))
                .pattern(AsteriaMachine::pattern)
                .workableCasingRenderer(new ResourceLocation("gtceu", "block/casings/hpca/high_power_casing"),
                        new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/multiblock/asteria"))
                .tooltips(Component.translatable(TEXT + "tooltip.0"), Component.translatable(TEXT + "tooltip.1"),
                        Component.translatable(TEXT + "tooltip.2"), Component.translatable(TEXT + "tooltip.3"))
                .register();
    }

    private static BlockPattern pattern(MultiblockMachineDefinition definition) {
        // The stationary sockets face out of the ring. Facing south, increasing columns are +X.
        return FactoryBlockPattern.start(RelativeDirection.LEFT, RelativeDirection.DOWN, RelativeDirection.BACK)
                .aisle("CCECC", "CISOC", "CCFCC")
                .where('S', Predicates.controller(Predicates.blocks(definition.getBlock())))
                .where('C', Predicates.blocks(AsteriaBlocks.get("plating")))
                .where('I', Predicates.abilities(PartAbility.IMPORT_ITEMS))
                .where('O', Predicates.abilities(PartAbility.EXPORT_ITEMS))
                .where('F', Predicates.abilities(PartAbility.IMPORT_FLUIDS))
                .where('E', Predicates.abilities(PartAbility.INPUT_ENERGY))
                .build();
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
        // GT can check on a worker. Only the main thread walks the two moving rings.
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

    @Override
    public void setActiveRecipeType(int index) {
        if (index < 0 || index >= getRecipeTypes().length || index == getActiveRecipeType()) return;
        super.setActiveRecipeType(index);
        if (isRemote()) return;
        // The paid batch keeps its inputs and outputs. The new mode starts with a fresh lookup.
        if (recipeLogic instanceof ILockRecipe lock) lock.setLockRecipe(null);
        recipeLogic.markLastRecipeDirty();
        recipeLogic.updateTickSubscription();
        markDirty();
    }

    @Override
    public boolean beforeWorking(GTRecipe recipe) {
        return recipe != null && recipe.recipeType == getRecipeType() && isRecipeLogicAvailable()
                && pendingRebuilds == 0 && RecipeHelper.getInputEUt(recipe) <= getMaxVoltage()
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
        if (paid != null && recipeLogic.getDuration() > 0 && paid.recipeType != getRecipeType()) {
            lines.add(Component.translatable(TEXT + "next_mode"));
        }
        if (getRecipeType() != GTLRecipeTypes.MINER_MODULE_RECIPES) return;
        for (int i = 0; i < lines.size(); i++) {
            Component line = lines.get(i);
            if (line.getContents() instanceof TranslatableContents label && label.getKey().equals("gtceu.gui.machinemode")) {
                lines.set(i, Component.translatable(label.getKey(), Component.translatable(TEXT + "miner_module"))
                        .setStyle(line.getStyle()));
                break;
            }
        }
        if (getLevel() instanceof ServerLevel level && getRecipeType().getCustomRecipeLogicRunners().isEmpty()
                && getRecipeType().getLookup().getLookup().isEmptyBranch()
                && level.getRecipeManager().getAllRecipesFor(getRecipeType()).isEmpty()) {
            lines.add(Component.translatable(TEXT + "miner_module_empty"));
        }
    }

    @Override
    protected RecipeLogic createRecipeLogic(Object... args) {
        return new RecipeLogic(this) {
            @Override
            public void serverTick() {
                if (pendingRebuilds != 0 || !isRecipeLogicAvailable()) return;
                super.serverTick();
            }

            @Override
            public void findAndHandleRecipe() {
                if (duration > 0 || pendingRebuilds != 0 || !isRecipeLogicAvailable()
                        || !(getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
                super.findAndHandleRecipe();
            }

            @Override
            public GTRecipe.ActionResult handleTickRecipe(GTRecipe recipe) {
                // The energy hatch may have changed since this batch was admitted.
                if (RecipeHelper.getInputEUt(recipe) > getMaxVoltage()) {
                    return GTRecipe.ActionResult.fail(RecipeResult.FAIL_VOLTAGE_TIER::reason);
                }
                var conditions = recipe.checkConditions(this);
                return conditions.isSuccess() ? super.handleTickRecipe(recipe) : conditions;
            }

            @Override
            public void handleRecipeWorking() {
                int before = progress;
                super.handleRecipeWorking();
                if (AsteriaProgress.advanced(getStatus(), before, progress)) miningTicks++;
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
                // GTL can chain another batch inside onRecipeFinish. Issue a receipt only on actual delivery.
                if (!RecipeRunnerHelper.handleRecipe(IO.OUT, machine, lastRecipe.outputs, Map.of(), true, lastRecipe, true)
                        .isSuccess() || !RecipeRunnerHelper.handleRecipeOutput(machine, lastRecipe)) {
                    setWaiting(Component.translatable(TEXT + "output_full"));
                    return;
                }
                lastRecipe.postWorking(machine);
                machine.afterWorking();
                lastCompletionTick = getLevel().getGameTime();
                setStatus(Status.IDLE);
                super.resetRecipeLogic();
                if (machine instanceof ISuspendableMachine stop && stop.gtlcore$isSuspendAfterFinish()) {
                    setStatus(Status.SUSPEND);
                    stop.gtlcore$setSuspendAfterFinish(false);
                } else {
                    findAndHandleRecipe();
                }
            }
        };
    }
}
