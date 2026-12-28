package com.dishanhai.gt_shanhai.common.machine.oreline;

import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.client.renderer.machine.UvOreLineRenderer;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.recipe.OverclockingLogic;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.modifier.ParallelLogic;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.gtlcore.gtlcore.api.pattern.PatternRetryController;

import java.util.List;
import java.util.Set;

public final class UvOreLineMachine extends WorkableElectricMultiblockMachine {
    private static final String TEXT = "gt_shanhai.machine.uv_ore_line.";
    private final UvOreProfile profile;
    private int upgrades;
    private MultiblockState structure;

    private UvOreLineMachine(IMachineBlockEntity holder, UvOreProfile profile) {
        super(holder);
        this.profile = profile;
    }

    static void register(String id, GTRecipeType recipes, String overlay, UvOreProfile profile) {
        String key = "gt_shanhai.machine." + id;
        GTDishanhaiRegistration.REGISTRATE
                .multiblock(id, holder -> new UvOreLineMachine(holder, profile))
                .rotationState(RotationState.NON_Y_AXIS)
                .tier(GTValues.UV)
                .recipeType(recipes)
                .recipeModifiers(true,
                        (machine, recipe, params, result) -> ((UvOreLineMachine) machine).parallelize(recipe),
                        (machine, recipe, params, result) -> {
                            var line = (UvOreLineMachine) machine;
                            return RecipeHelper.applyOverclock(line.upgrades == UvOreProfile.SOCKETS
                                            ? OverclockingLogic.PERFECT_OVERCLOCK : OverclockingLogic.NON_PERFECT_OVERCLOCK,
                                    recipe, line.getOverclockVoltage(), params, result);
                        })
                .appearanceBlock(GTBlocks.CASING_TUNGSTENSTEEL_ROBUST)
                .pattern(definition -> OreLineStructure.create(id, definition, profile == UvOreProfile.PRISM, true))
                .renderer(() -> new UvOreLineRenderer(
                        new ResourceLocation("gtceu", "block/casings/solid/machine_casing_robust_tungstensteel"),
                        new ResourceLocation("gtceu", overlay), profile == UvOreProfile.PRISM))
                .hasTESR(true)
                .tooltips(Component.translatable(key + ".process"),
                        Component.translatable(key + ".routing"),
                        Component.translatable(TEXT + "limits", profile.baseParallel, profile.limit(UvOreProfile.SOCKETS)),
                        Component.translatable(TEXT + "upgrade", profile.groupSize),
                        Component.translatable(TEXT + "discount", profile.discounts()),
                        Component.translatable(TEXT + "overclock"),
                        Component.translatable(TEXT + "ports"),
                        Component.translatable(TEXT + "power"))
                .register();
    }

    @Override
    public MultiblockState getMultiblockState() {
        if (structure == null) structure = new LineState(getLevel(), getPos());
        return structure;
    }

    // GTLCore fix5 skips notifications from buses and tanks on formed machines. A new
    // part replacing a panel is not a state update of an already matched hatch.
    private static final class LineState extends MultiblockState {
        LineState(Level level, BlockPos controller) {
            super(level, controller);
        }

        @Override
        public void onBlockStateChanged(BlockPos pos, BlockState state) {
            if (world instanceof ServerLevel level && !pos.equals(controllerPos)
                    && level.getServer().isSameThread() && lastController instanceof UvOreLineMachine line
                    && line.isFormed() && !line.isInValid() && line.getMultiblockState() == this
                    && isPosInCache(pos) && level.hasChunkAt(pos)
                    && MultiblockWorldSavedData.getOrCreate(level).mapping.get(controllerPos) == this
                    && level.getBlockEntity(pos) instanceof IMachineBlockEntity holder
                    && holder.getMetaMachine() instanceof IMultiPart part
                    && lastController instanceof PatternRetryController retry) {
                // Use the original match. getParts() can already contain the replacement.
                for (var old : getMatchContext().getOrDefault("parts", Set.of())) {
                    if (old == part && part.hasController(controllerPos)) return;
                }
                retry.gtlcore$onStructureBlockChanged(false);
                return;
            }
            super.onBlockStateChanged(pos, state);
        }
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        LongSet sockets = getMultiblockState().getMatchContext().getOrDefault(OreLineStructure.UPGRADES, LongSets.emptySet());
        upgrades = sockets.size();
    }

    @Override
    public void onStructureInvalid() {
        upgrades = 0;
        super.onStructureInvalid();
    }

    @Override
    public void onPartUnload() {
        upgrades = 0;
        super.onPartUnload();
    }

    public int getUpgradeCount() {
        return upgrades;
    }

    public int getParallelLimit() {
        return profile.limit(upgrades);
    }

    // GTL injects these hooks at runtime. Prevent a second batch pass after the capped parallel step.
    public boolean supportsBatchProcessing() {
        return false;
    }

    public boolean canConfigureBatchProcessing() {
        return false;
    }

    private GTRecipe parallelize(GTRecipe recipe) {
        long eut = RecipeHelper.getInputEUt(recipe);
        if (eut <= 0 || eut > Math.min(getMaxVoltage(), GTValues.V[GTValues.UV]) ||
                recipe.getTickInputContents(EURecipeCapability.CAP).size() != 1) return null;
        long power = getOverclockVoltage();
        int limit = profile.affordable(eut, power, upgrades);
        if (limit < 1) return null;

        // GTL checks inputs, non-consumables, chance outputs and output capacity on this copy.
        // Its per-unit EU check only understands integers. Apply the exact rounded batch cost below.
        GTRecipe candidate = recipe.copy();
        RecipeHelper.setInputEUt(candidate, eut / profile.divisor(upgrades));
        var batch = ParallelLogic.applyParallel(this, candidate, limit, false);
        int count = batch.getSecond();
        if (count < 1 || count > limit) return null;
        long total = profile.consumption(eut, count, upgrades);
        if (total > power) return null;
        RecipeHelper.setInputEUt(batch.getFirst(), total);
        return batch.getFirst();
    }

    @Override
    public void addDisplayText(List<Component> lines) {
        super.addDisplayText(lines);
        if (!isFormed()) return;
        lines.add(Component.translatable(TEXT + "status", upgrades, profile.multiplier(upgrades), getParallelLimit()));
        lines.add(Component.translatable(TEXT + "efficiency", profile.divisor(upgrades)));
    }
}
