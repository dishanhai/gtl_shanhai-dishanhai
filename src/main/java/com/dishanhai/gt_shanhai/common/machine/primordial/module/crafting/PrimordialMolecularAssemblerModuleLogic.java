package com.dishanhai.gt_shanhai.common.machine.primordial.module.crafting;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialModuleRecipeLogic;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialRecipeOutputAmplifier;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuContainmentBonus;
import com.gregtechceu.gtceu.api.capability.recipe.RecipeCapability;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gtladd.gtladditions.api.machine.wireless.GTLAddWirelessWorkableElectricMultipleRecipesMachine;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;
import org.gtlcore.gtlcore.mixin.gtm.api.recipe.RecipeLogicAccessor;

import java.util.List;
import java.util.Map;

public class PrimordialMolecularAssemblerModuleLogic extends PrimordialModuleRecipeLogic {

    private static final boolean TRACE = PrimordialMolecularAssemblerModule.TRACE;
    private static final long IDLE_LOG_INTERVAL_TICKS = 100L;
    private long lastIdleLogTick = Long.MIN_VALUE;

    public PrimordialMolecularAssemblerModuleLogic(GTLAddWirelessWorkableElectricMultipleRecipesMachine machine) {
        super(machine);
    }

    @Override
    public int getMultipleThreads() {
        return Integer.MAX_VALUE;
    }

    @Override
    protected boolean tracksActualParallel() {
        return false; // AE 直接返回已取出的配方，不經原初無線批次計數。
    }

    @Override
    protected boolean checkBeforeWorking() {
        return getMachine() instanceof PrimordialMolecularAssemblerModule module
                && module.canRunMolecularAssembly();
    }

    @Override
    public GTRecipe getGTRecipe() {
        if (!isThreadRecipeLookupAllowed()) return null;
        GuixuContainmentBonus bonus = containmentBonus();
        // 山海：AE 提取會消耗待回傳任務，必須在提取前檢查全體遏制場鎖定。
        if (bonus.locked()) return null;
        if (!(getMachine() instanceof PrimordialMolecularAssemblerModule module)
                || !module.canRunMolecularAssembly()) {
            logIdleState("extract-unavailable", null);
            return null;
        }

        org.gtlcore.gtlcore.api.machine.trait.AECraft.IMolecularAssemblerHandler handler =
                module.getMolecularAssemblerHandler();
        if (handler == null) {
            logIdleState("extract-no-handler", module);
            return null;
        }

        logIdleState("extract-attempt", module);
        // 使用原生支持的正数上限。部分整合兼容模组会在 HEAD 无条件接管 extractGTRecipe，
        // 将 Long.MIN_VALUE 当成不可提取数量并直接返回 null，不能依赖 GTLAdd 的负数哨兵 Mixin。
        GTRecipe raw = handler.extractGTRecipe(getThreadParallelAllowance(), 1);
        if (raw == null) {
            logIdleState("extract-empty", module);
            return null;
        }

        if (TRACE) {
            GTDishanhaiMod.LOGGER.info(
                    "{} extract-result module={} handler={} raw={}",
                    PrimordialMolecularAssemblerModule.LOG_PREFIX, module.getPos(),
                    handler.getClass().getName(), describeRecipe(raw));
        }
        // 原生分子操纵者直接运行 handler 返回的 raw recipe；只在此处复制并放大产出，
        // 不再经过无线配方包装，避免改变 MECraftHandler 的 LongIngredient 回传协议。
        int multiplier = module.getHostOutputMultiplier();
        GTRecipe amplified = PrimordialRecipeOutputAmplifier.apply(raw, multiplier);
        // 原生 AE 配方沒有 EU，並行已是 Long.MAX_VALUE、提取耗時已是 1 tick；
        // 仍套用遏制場耗時下限與失穩吞產出，並保留原配方與 handler 回傳協議。
        if (bonus.affectsRecipes()) {
            if (amplified == raw) amplified = raw.copy();
            amplified.duration = bonus.scaleDuration(amplified.duration);
            if (bonus.swallowChance() > 0.0D
                    && bonus.shouldSwallow(java.util.concurrent.ThreadLocalRandom.current().nextDouble())) {
                amplified.outputs.clear();
                amplified.tickOutputs.clear();
            }
        }
        if (TRACE) {
            GTDishanhaiMod.LOGGER.info(
                    "{} amplify-result module={} multiplier={} recipe={}",
                    PrimordialMolecularAssemblerModule.LOG_PREFIX, module.getPos(), multiplier,
                    describeRecipe(amplified));
        }
        return amplified;
    }

    @Override
    public void findAndHandleRecipe() {
        GTRecipe before = lastRecipe;
        lastRecipe = null;
        setRecipeStatus(null);
        GTRecipe match = getGTRecipe();
        if (match != null) {
            if (TRACE) {
                GTDishanhaiMod.LOGGER.info(
                        "{} setup-before module={} previous={} match={} status={}",
                        PrimordialMolecularAssemblerModule.LOG_PREFIX, getMachine().getPos(),
                        describeRecipe(before), describeRecipe(match), getStatus());
            }
            setRecipeStatus(RecipeResult.SUCCESS);
            setupRecipe(match);
            if (TRACE) {
                GTDishanhaiMod.LOGGER.info(
                        "{} setup-after module={} status={} progress={}/{} lastRecipe={}",
                        PrimordialMolecularAssemblerModule.LOG_PREFIX, getMachine().getPos(),
                        getStatus(), progress, duration, describeRecipe(lastRecipe));
            }
        }
    }

    @Override
    public void serverTick() {
        GTRecipe beforeRecipe = lastRecipe;
        int beforeProgress = progress;
        int beforeDuration = duration;
        Status beforeStatus = getStatus();
        boolean traceTick = TRACE && beforeRecipe != null
                && (beforeDuration <= 1 || getMachine().getOffsetTimer() % 20L == 0L);
        if (traceTick) {
            GTDishanhaiMod.LOGGER.info(
                    "{} tick-before module={} status={} progress={}/{} recipe={}",
                    PrimordialMolecularAssemblerModule.LOG_PREFIX, getMachine().getPos(),
                    beforeStatus, beforeProgress, beforeDuration, describeRecipe(beforeRecipe));
        }

        super.serverTick();

        if (TRACE && (traceTick || beforeRecipe != lastRecipe || beforeStatus != getStatus())) {
            GTDishanhaiMod.LOGGER.info(
                    "{} tick-after module={} status={} progress={}/{} recipe={} changedRecipe={} changedStatus={}",
                    PrimordialMolecularAssemblerModule.LOG_PREFIX, getMachine().getPos(),
                    getStatus(), progress, duration, describeRecipe(lastRecipe),
                    beforeRecipe != lastRecipe, beforeStatus != getStatus());
        }
    }

    @Override
    protected boolean canFinishThreadBatch(GTRecipe recipe) {
        // 分子組裝走 AE 任務回傳協定，不使用物品／流體輸出倉。
        return getMachine() instanceof PrimordialMolecularAssemblerModule module
                && module.getMolecularAssemblerHandler() != null;
    }

    @Override
    protected boolean throttleBlockedThreadOutput() { return false; }

    @Override
    public void onRecipeFinish() {
        if (TRACE) {
            GTDishanhaiMod.LOGGER.info(
                    "{} finish-enter module={} status={} progress={}/{} handlerPresent={} recipe={}",
                    PrimordialMolecularAssemblerModule.LOG_PREFIX, getMachine().getPos(),
                    getStatus(), progress, duration,
                    getMachine() instanceof PrimordialMolecularAssemblerModule module
                            && module.getMolecularAssemblerHandler() != null,
                    describeRecipe(lastRecipe));
        }
        getMachine().afterWorking();
        if (lastRecipe != null && getMachine() instanceof PrimordialMolecularAssemblerModule module) {
            module.handleMolecularRecipeOutput(lastRecipe);
        }
        lastRecipe = null;
        setStatus(Status.IDLE);
        setRecipeStatus(null);
        progress = 0;
        duration = 0;
        ((RecipeLogicAccessor) this).setIsActive(false);
        if (TRACE) {
            GTDishanhaiMod.LOGGER.info(
                    "{} finish-exit module={} status={} progress={}/{} lastRecipe={}",
                    PrimordialMolecularAssemblerModule.LOG_PREFIX, getMachine().getPos(),
                    getStatus(), progress, duration, describeRecipe(lastRecipe));
        }
    }

    private void logIdleState(String event, PrimordialMolecularAssemblerModule module) {
        if (!TRACE) return;
        long tick = getMachine().getOffsetTimer();
        if (lastIdleLogTick != Long.MIN_VALUE && tick - lastIdleLogTick >= 0L
                && tick - lastIdleLogTick < IDLE_LOG_INTERVAL_TICKS) {
            return;
        }
        lastIdleLogTick = tick;
        GTDishanhaiMod.LOGGER.info(
                "{} {} module={} tick={} status={} progress={}/{} canRun={} handler={}",
                PrimordialMolecularAssemblerModule.LOG_PREFIX, event, getMachine().getPos(), tick,
                getStatus(), progress, duration, module != null && module.canRunMolecularAssembly(),
                module == null || module.getMolecularAssemblerHandler() == null
                        ? "null" : module.getMolecularAssemblerHandler().getClass().getName());
    }

    static String describeRecipe(GTRecipe recipe) {
        if (recipe == null) {
            return "null";
        }
        StringBuilder result = new StringBuilder(160)
                .append("{id=").append(recipe.getId())
                .append(",duration=").append(recipe.duration)
                .append(",parallels=").append(recipe.parallels)
                .append(",outputs=[");
        boolean first = true;
        for (Map.Entry<RecipeCapability<?>, List<Content>> entry : recipe.outputs.entrySet()) {
            List<Content> contents = entry.getValue();
            if (contents == null) {
                continue;
            }
            for (Content content : contents) {
                if (!first) {
                    result.append(',');
                }
                first = false;
                Object value = content == null ? null : content.content;
                result.append("{cap=").append(entry.getKey().getClass().getSimpleName())
                        .append(",type=").append(value == null ? "null" : value.getClass().getName());
                if (value instanceof LongIngredient ingredient) {
                    result.append(",actualAmount=").append(ingredient.getActualAmount());
                } else {
                    result.append(",value=").append(value);
                }
                result.append('}');
            }
        }
        return result.append("]}").toString();
    }
}
