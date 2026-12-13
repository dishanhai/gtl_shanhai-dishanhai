package com.dishanhai.gt_shanhai.common.util;

import com.dishanhai.gt_shanhai.common.machine.part.DShanhaiMaintenanceHatchMachine;
import com.dishanhai.gt_shanhai.api.machine.part.IMaintenanceBypassPart;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.gregtechceu.gtceu.api.capability.IDataAccessHatch;
import com.gregtechceu.gtceu.api.capability.recipe.CWURecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.EURecipeCapability;
import com.gregtechceu.gtceu.common.recipe.condition.ResearchCondition;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gtladd.gtladditions.api.machine.feature.IThreadModifierPart;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;

import org.gtlcore.gtlcore.api.recipe.IGTRecipe;

import java.util.List;
import java.util.Map;

public final class HubMachineHelper {

    private HubMachineHelper() {}

    /**
     * 主机上是否装有终焉聚合枢纽，且配置未禁用枢纽功能。
     * <p>
     * 配置检查收在这里而不是各调用点：此前这段逻辑在 4 个 mixin 里各抄了一份，
     * 结果 {@code maintenanceHatchEnabled} 只补进了其中一部分，管理员把开关设为 false 后
     * 星阵压缩、太虚锻炉锁定等绕过仍然生效。所有调用点统一走本方法即可自动继承开关。
     * <p>
     * 注意：本方法要完整遍历 {@code getParts()}，大型多方块上部件数以百计，
     * 调用点若位于每 tick 路径必须先做节流或缓存。
     */
    public static boolean hasHub(IMultiController controller) {
        return findHub(controller) != null;
    }

    public static DShanhaiMaintenanceHatchMachine findHub(IMultiController controller) {
        return DShanhaiConfig.COMMON.maintenanceHatchEnabled.get() ? findMountedHub(controller) : null;
    }

    /** 方块坐标在结构重扫后仍然稳定，不依赖部件遍历顺序。 */
    public static DShanhaiMaintenanceHatchMachine findMountedHub(IMultiController controller) {
        if (controller == null || !controller.isFormed()) return null;
        DShanhaiMaintenanceHatchMachine selected = null;
        for (IMultiPart part : controller.getParts()) {
            if (part instanceof DShanhaiMaintenanceHatchMachine hatch
                    && (selected == null || hatch.getPos().compareTo(selected.getPos()) < 0)) selected = hatch;
        }
        return selected;
    }

    /** Also accepts other existing bypass part types, but only the selected Terminus hub. */
    public static IMaintenanceBypassPart voltageBypass(IMultiController controller) {
        if (controller == null || !controller.isFormed()) return null;
        var hub = findHub(controller);
        IMaintenanceBypassPart result = hub != null && hub.isVoltageBypassEnabled() ? hub : null;
        for (IMultiPart part : controller.getParts()) {
            if (!(part instanceof DShanhaiMaintenanceHatchMachine)
                    && part instanceof IMaintenanceBypassPart bypass && bypass.isVoltageBypassEnabled()
                    && (result == null || bypass.getBypassVoltage() > result.getBypassVoltage())) result = bypass;
        }
        return result;
    }

    public static boolean hasChanceBypass(IMultiController controller) {
        var hub = findHub(controller);
        return hub != null && hub.isChanceBypassEnabled();
    }

    public static boolean requiresResearch(GTRecipe recipe) {
        return ConfigHolder.INSTANCE.machines.enableResearch
                && recipe.conditions.stream().anyMatch(ResearchCondition.class::isInstance);
    }

    public static boolean permitsResearch(IMultiController controller, DShanhaiMaintenanceHatchMachine hub, GTRecipe recipe) {
        if (!requiresResearch(recipe) || hub.isCreative()) return true;
        for (IMultiPart part : controller.getParts()) {
            if (part instanceof IDataAccessHatch data && !(part instanceof DShanhaiMaintenanceHatchMachine)
                    && (data.isCreative() || data.isRecipeAvailable(recipe))) return true;
        }
        return false;
    }

    /** Clamp before addition so no valid positive value can wrap. */
    public static long addUpTo(long current, long increment, long maximum) {
        long value = Math.max(0L, Math.min(current, maximum));
        return value + Math.min(increment, maximum - value);
    }

    public static int outputThreads(IMultiController controller, DShanhaiMaintenanceHatchMachine hub) {
        for (IMultiPart part : controller.getParts()) {
            if (part instanceof IThreadModifierPart thread
                    && (!(part instanceof DShanhaiMaintenanceHatchMachine)
                        || (part == hub && DShanhaiConfig.COMMON.hubOutputMultiplier.get()))) {
                int threads = thread.getThreadCount();
                if (threads > 1) return threads;
            }
        }
        return 1;
    }

    public static double outputMultiplier(DShanhaiMaintenanceHatchMachine hub, int threads) {
        if (hub == null || !DShanhaiConfig.COMMON.maintenanceHatchEnabled.get()) return 1;
        return outputMultiplier(hub.getOutputMultiplier(), threads, hub.hasCreateRealityModifierModule());
    }

    static double outputMultiplier(float configured, int threads, boolean createModule) {
        return (double) configured * threads * (createModule ? 2 : 1);
    }


    public static void stripConsumerCosts(GTRecipe recipe) {
        // The recipe codec can restore omitted capability maps as immutable Map.of().
        if (recipe.inputs.containsKey(EURecipeCapability.CAP)) recipe.inputs.remove(EURecipeCapability.CAP);
        // 部分机器用负 EU/t 表示发电，保留生成量。
        var tickEU = recipe.tickInputs.get(EURecipeCapability.CAP);
        if (tickEU != null) {
            var generated = tickEU.stream().filter(content -> content.getContent() instanceof Long eu && eu < 0).toList();
            if (generated.isEmpty()) recipe.tickInputs.remove(EURecipeCapability.CAP);
            else if (generated.size() != tickEU.size()) recipe.tickInputs.put(EURecipeCapability.CAP, generated);
        }
        if (recipe.tickInputs.containsKey(CWURecipeCapability.CAP)) recipe.tickInputs.remove(CWURecipeCapability.CAP);
    }

    /**
     * 在并行逻辑折算概率产出前提升概率。必须复制配方，避免污染注册表中的原始配方。
     */
    public static GTRecipe forceFullOutputChance(GTRecipe recipe) {
        GTRecipe copy = recipe.copy();
        applyFullOutputChance(copy);
        copy.ocTier = recipe.ocTier;
        if (recipe instanceof IGTRecipe source && copy instanceof IGTRecipe target) {
            target.setRealParallels(source.getRealParallels());
        }
        return copy;
    }

    /** Only output probabilities are upgraded; input and catalyst semantics must remain unchanged. */
    public static void applyFullOutputChance(GTRecipe recipe) {
        forceFullChance(recipe.outputs);
        forceFullChance(recipe.tickOutputs);
    }

    static void forceFullChance(Map<?, List<Content>> contents) {
        for (List<Content> list : contents.values()) {
            if (list == null) continue;
            for (Content content : list) {
                if (content != null) {
                    content.chance = content.maxChance;
                }
            }
        }
    }
}
