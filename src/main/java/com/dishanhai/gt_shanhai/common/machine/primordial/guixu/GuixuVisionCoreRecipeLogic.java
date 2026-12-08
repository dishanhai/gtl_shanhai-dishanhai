package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineRecipeLogic;
import com.dishanhai.gt_shanhai.common.heat.ShanhaiHeatGate;
import com.dishanhai.gt_shanhai.common.heat.ShanhaiExtraMountGate;
import com.dishanhai.gt_shanhai.common.item.RecipeTypeSharedSearchSets;
import org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.gtladd.gtladditions.api.machine.IWirelessElectricMultiblockMachine;
import com.gtladd.gtladditions.api.recipe.IWirelessGTRecipe;
import net.minecraft.network.chat.Component;
import org.gtlcore.gtlcore.api.recipe.RecipeResult;
import java.util.Objects;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gtladd.gtladditions.api.recipe.WirelessGTRecipe;
import com.gtladd.gtladditions.common.data.ParallelData;
import com.gtladd.gtladditions.utils.recipe.RecipeCalculationHelper;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

/** 山海：在原生無線 EU/t 讀點減免，之後再由原生聚合並行數與耗時。 */
public class GuixuVisionCoreRecipeLogic extends PrimordialOmegaEngineRecipeLogic {
    private final GuixuVisionCoreMachine host;
    private int plannedTicks = 1;
    private int plannedBaseTicks = 1;
    private long plannedParallels;
    private boolean plannedConsumer = true;
    private boolean preferGeneration;
    private java.util.List<ShanhaiHeatGate.SlotContent> lastMountContents;

    public GuixuVisionCoreRecipeLogic(GuixuVisionCoreMachine host) {
        super(host);
        this.host = host;
    }

    /** 保留本地功率規劃，只替換原生條件判定中可由掛載供應的部分。 */
    @Override
    protected boolean checkRecipe(GTRecipe recipe) {
        if (recipe == null || recipe.recipeType == null
                || (!host.isRecipeTypeSelected(recipe.recipeType)
                && !RecipeTypeSharedSearchSets.isSharedWithAny(recipe.recipeType, host.getSelectedRecipeTypes()))) return false;
        var contents = host.getExtraMountContents();
        var needs = ShanhaiExtraMountGate.conditionRequirements(recipe, this, contents, false, false);
        if (needs.isEmpty()) return super.checkRecipe(recipe);
        var outcome = ShanhaiHeatGate.evaluate(needs, contents);
        return outcome.allowed && RecipeRunnerHelper.matchRecipe(host, recipe)
                && (getRecipeCheck() == null || getRecipeCheck().test(recipe, host))
                && ShanhaiExtraMountGate.conditionsPass(recipe, this, outcome, false, false);
    }

    @Override
    protected java.util.Set<GTRecipe> lookupRecipeIterator() {
        var contents = host.getExtraMountContents();
        if (contents != lastMountContents) {
            lastMountContents = contents;
            invalidateLookupSetCache();
        }
        // 樣板總成候選可能繞過 checkRecipe，也必須經過同一掛載/輸入/輸出判定。
        var result = new java.util.LinkedHashSet<GTRecipe>();
        for (GTRecipe recipe : super.lookupRecipeIterator()) if (checkRecipe(recipe)) result.add(recipe);
        return result;
    }

    @Override
    protected Component threadPauseReason() {
        if (host.hasMatrixFailed()) {
            return Component.translatable(GuixuEventHorizonMatrix.LANG + "failed");
        }
        if (host.isContainmentLocked()) {
            return Component.translatable("gt_shanhai.guixu.archive.locked", host.getContainmentLockSeconds());
        }
        return null;
    }

    @Override
    protected long getUnreservedTotalParallelLimit() {
        return host.getContainmentBonus().scaleParallel(super.getUnreservedTotalParallelLimit());
    }

    /** 山海：沿用功率規劃公式的唯讀單候選耗時估算。 */
    @Override
    protected long estimateThreadRecipeTicks(GTRecipe recipe) {
        boolean consumer = recipeConsumesEnergy(recipe);
        BigInteger power = getDirectionalHatchPower(consumer);
        BigInteger cost = BigDecimal.valueOf((double) Math.max(1, recipe.duration) * getEuMultiplier())
                .multiply(BigDecimal.valueOf(Math.max(0L, getWirelessRecipeEut(recipe))))
                .setScale(0, RoundingMode.CEILING).toBigIntegerExact().max(BigInteger.ONE);
        BigInteger eut = GuixuPowerBudget.ceilDivide(cost, BigInteger.valueOf(Math.max(1, recipe.duration)));
        if (power.signum() <= 0) return Math.max(1, recipe.duration);
        int ticks = GuixuPowerBudget.duration(power, eut, Math.max(1, recipe.duration), host.getLimitedDuration());
        if (eut.compareTo(power) > 0) return ticks;
        return GuixuPowerBudget.poweredDuration(ticks, host.getContainmentBonus(), power, cost);
    }

    @Override
    protected ParallelData calculateParallels() {
        var candidates = new ArrayList<>(priorityCandidates(() -> {
            var source = new ArrayList<>(lookupRecipeIterator());
            source.sort(Comparator.comparing(recipe -> recipe.id.toString()));
            return new java.util.LinkedHashSet<>(source);
        }));
        // 原生一次只封裝一個 EU 方向；輪轉類型時不能把燃料發電與耗電配方混成一批。
        for (boolean consumer : new boolean[]{!preferGeneration, preferGeneration}) {
            plannedConsumer = consumer;
            ParallelData plan = planDirection(consumer, candidates);
            if (plan != null) {
                preferGeneration = consumer;
                return plan;
            }
        }
        invalidateLookupSetCache();
        return null;
    }

    /** 山海星律告警讀取本邏輯的實際共享功率規劃，不沿用未執行的父類快照。 */
    @Override
    public long gtShanhai$getLastAllocatedParallel() {
        return plannedParallels;
    }

    private ParallelData planDirection(boolean consumer, java.util.List<GTRecipe> candidates) {
        BigInteger power = getDirectionalHatchPower(consumer);
        plannedParallels = 0L;
        if (power.signum() <= 0) return null;
        var recipes = new ArrayList<GTRecipe>();
        var costs = new ArrayList<BigInteger>();
        BigInteger referenceEut = BigInteger.ONE;
        BigInteger largestCost = BigInteger.ZERO;
        int baseTicks = 1;
        // 穩定次序使剩餘預算分配不受 HashSet 迭代次序影響。
        for (GTRecipe recipe : candidates) {
            if (recipeConsumesEnergy(recipe) != consumer) continue;
            BigInteger cost = BigDecimal.valueOf((double) Math.max(1, recipe.duration) * getEuMultiplier())
                    .multiply(BigDecimal.valueOf(Math.max(0L, getWirelessRecipeEut(recipe))))
                    .setScale(0, RoundingMode.CEILING).toBigIntegerExact().max(BigInteger.ONE);
            BigInteger eut = GuixuPowerBudget.ceilDivide(cost, BigInteger.valueOf(Math.max(1, recipe.duration)));
            if (eut.compareTo(power) > 0 || getMaxParallel(recipe, 1L) <= 0) continue;
            recipes.add(recipe);
            costs.add(cost);
            largestCost = largestCost.max(cost);
            referenceEut = referenceEut.max(eut);
            baseTicks = Math.max(baseTicks, recipe.duration);
        }
        if (recipes.isEmpty()) {
            invalidateLookupSetCache();
            return null;
        }
        plannedBaseTicks = baseTicks;
        int basePlan = GuixuPowerBudget.duration(power, referenceEut, baseTicks, host.getLimitedDuration());
        plannedTicks = GuixuPowerBudget.poweredDuration(basePlan, host.getContainmentBonus(), power, largestCost);
        BigInteger stored = consumer ? host.getWirelessNetworkEnergyHandler().getMaxAvailableEnergy() : null;
        BigInteger budget = power.multiply(BigInteger.valueOf(plannedTicks));
        if (stored != null) budget = budget.min(stored);
        long limit = GuixuPowerBudget.parallelLimit(power, referenceEut, baseTicks,
                host.getLimitedDuration(), getTotalParallelLimit());
        long[] wants = new long[recipes.size()];
        for (int i = 0; i < wants.length; i++) {
            long affordable = budget.divide(costs.get(i)).min(BigInteger.valueOf(limit)).longValueExact();
            wants[i] = affordable <= 0L ? 0L : getMaxParallel(recipes.get(i), affordable);
        }
        long[] parallels = GuixuPowerBudget.allocate(power, plannedTicks, costs.toArray(BigInteger[]::new),
                wants, stored, limit);
        var selected = new ArrayList<GTRecipe>();
        var amounts = new it.unimi.dsi.fastutil.longs.LongArrayList();
        for (int i = 0; i < parallels.length; i++) {
            if (parallels[i] <= 0L) continue;
            selected.add(recipes.get(i));
            amounts.add(parallels[i]);
            plannedParallels += parallels[i]; // allocate 已限制總和不超過 long 上限。
        }
        return selected.isEmpty() ? null : new ParallelData(selected, amounts.toLongArray(), true, null);
    }

    /** 獨立世界邊界，方向規劃本身只處理精確功率。 */
    protected BigInteger getDirectionalHatchPower(boolean consumer) {
        return getThreadPowerBudget(host.getGuixuHatchPower(consumer ? IO.IN : IO.OUT).power(), consumer);
    }

    @Override
    protected WirelessGTRecipe buildWirelessRecipe(ObjectArrayList<Content> items, ObjectArrayList<Content> fluids,
                                                   BigInteger totalEu) {
        GuixuContainmentBonus bonus = host.getContainmentBonus();
        if (isEnergyConsumer() && bonus.shouldSwallow(java.util.concurrent.ThreadLocalRandom.current().nextDouble())) {
            items.clear();
            fluids.clear();
        }
        var recipe = RecipeCalculationHelper.INSTANCE.buildWirelessRecipe(items, fluids, plannedTicks,
                GuixuPowerBudget.roundForTicks(totalEu, plannedTicks), GTRecipeTypes.DUMMY_RECIPES);
        recipe.data.putInt("sh_guixu_base_ticks", plannedBaseTicks);
        recipe.data.putLong("sh_guixu_parallel_budget", plannedParallels);
        return recipe;
    }

    @Override
    protected long getWirelessRecipeEut(GTRecipe recipe) {
        if (recipe.recipeType == DShanhaiRecipeTypes.GUIXU_ENERGY_EXTRACTION) return RecipeHelper.getOutputEUt(recipe);
        // 父類 getTotalEuOfRecipe 恆回傳 0；buildFinalWirelessRecipe 實際讀的是此方法。
        return host.getContainmentBonus().scaleEnergy(
                GuixuRecipeMath.reducedEnergyEut(super.getWirelessRecipeEut(recipe), host.moduleSlotBonus()));
    }

    @Override
    protected boolean isEnergyConsumer() {
        return plannedConsumer;
    }

    private static boolean recipeConsumesEnergy(GTRecipe recipe) {
        return recipe.recipeType != DShanhaiRecipeTypes.GUIXU_ENERGY_EXTRACTION;
    }

    @Override
    public IWirelessElectricMultiblockMachine getWirelessMachine() { return host; }

    @Override
    protected void doDamping() {
        // 發電已逐 tick 入倉，等待時不得倒退進度，否則同一批燃料會重產已給出的 EU。
        if (getLastRecipe() instanceof IWirelessGTRecipe wireless
                && GuixuEnergyTransfer.generatesEnergy(wireless.getWirelessEuTickInputs())) return;
        super.doDamping();
    }

    @Override
    public void setWaiting(Component reason) {
        // 原生 Mixin 在無線扣存失敗後統一寫「輸入能源不足」；只校正本次真實交易失敗。
        if (host != null && Objects.equals(reason, RecipeResult.FAIL_NO_ENOUGH_EU_IN.reason())) {
            reason = switch (host.getWirelessNetworkEnergyHandler().getLastFailure()) {
                case INPUT -> Component.literal("能源仓可用 EU 不足");
                case OUTPUT -> Component.literal("动力仓可用容量不足");
                case TRANSACTION -> Component.literal("能源仓未完成整笔结算，已回滚");
                case DISCONNECTED -> Component.literal("主机能源接口未就绪");
                default -> reason;
            };
        }
        super.setWaiting(reason);
    }

    @Override
    public void serverTick() {
        super.serverTick();
        if (host.getOffsetTimer() % 10 == 0) host.refreshOperationState();
    }
}
