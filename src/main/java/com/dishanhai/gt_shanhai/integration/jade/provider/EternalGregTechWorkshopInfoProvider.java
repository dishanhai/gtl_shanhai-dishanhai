package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.misc.EternalGregTechWorkshopMachine;
import com.dishanhai.gt_shanhai.common.machine.misc.workshop.EternalGregTechWorkshopModuleMachine;
import com.dishanhai.gt_shanhai.common.machine.misc.workshop.EternalGregTechWorkshopModuleState;
import com.dishanhai.gt_shanhai.common.machine.misc.workshop.EternalGregTechWorkshopModuleType;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElementHelper;

import java.util.Locale;

/** Jade information for Eternal GregTech Workshop host and modules. */
public enum EternalGregTechWorkshopInfoProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "eternal_gregtech_workshop_info");
    private static final String TEXT = "gt_shanhai.jade.workshop.";

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        try {
            if (accessor == null || accessor.getBlockEntity() == null) return;
            if (!(accessor.getBlockEntity() instanceof com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity mbe)) return;

            if (mbe.getMetaMachine() instanceof EternalGregTechWorkshopMachine workshop) {
                CompoundTag tag = new CompoundTag();
                tag.putString("kind", "host");
                tag.putBoolean("formed", workshop.isFormed());
                tag.putBoolean("working", workshop.isWorkshopWorking());
                tag.putInt("machineTier", workshop.getMachineTier());
                tag.putInt("moduleTier", workshop.getModuleTier());
                tag.putLong("runTime", workshop.getTotalRunTime());
                tag.putString("powerConsumed", workshop.getTotalPowerConsumed());
                tag.putLong("fuelConsumed", workshop.getTotalFuelConsumed());
                tag.putLong("fuelMilestonePoints", workshop.getTotalFuelMilestonePoints());
                tag.putLong("recipesProcessed", workshop.getTotalRecipesProcessed());
                tag.putLong("lastFuelConsumption", workshop.getFuelConsumption());
                tag.putLong("currentFuelConsumption", workshop.getCurrentFuelConsumption());
                tag.putLong("fuelMilestoneWeight", workshop.getCurrentFuelMilestoneWeight());
                tag.putInt("fuelType", workshop.getSelectedFuelType());
                tag.putString("fuelName", workshop.getFuelName());
                tag.putInt("fuelFactor", workshop.getFuelConsumptionFactor());
                tag.putBoolean("renderEnabled", workshop.isRenderEnabled());
                tag.putBoolean("renderActive", workshop.isRenderActive());
                tag.putInt("connectedModules", workshop.getConnectedModuleCount());
                tag.putInt("maxConnectedModules", workshop.getMaxConnectedModules());
                tag.putInt("gravitonShardsAvailable", workshop.getGravitonShardsAvailable());
                tag.putInt("gravitonShardsSpent", workshop.getGravitonShardsSpent());
                tag.putInt("gravitonShardsDeposited", workshop.getDepositedGravitonShards());
                tag.putInt("gravitonShardsEjected", workshop.getEjectedGravitonShards());
                tag.putInt("gravitonShardsEarned", workshop.getTotalGravitonShardsEarned());
                tag.putString("currentUpgrade", workshop.getCurrentUpgrade().shortName());
                tag.putString("upgradeDesc", workshop.getCurrentUpgrade().getShortDesc());
                tag.putString("upgradeEffect", workshop.getCurrentUpgrade().getEffectDesc());
                tag.putBoolean("currentUpgradeActive", workshop.isUpgradeActive(workshop.getCurrentUpgrade()));
                tag.putInt("activeUpgrades", workshop.getTotalActiveUpgrades());
                tag.putInt("powerMilestone", workshop.getMilestoneProgress(0));
                tag.putInt("recipeMilestone", workshop.getMilestoneProgress(1));
                tag.putInt("fuelMilestone", workshop.getMilestoneProgress(2));
                tag.putInt("structureMilestone", workshop.getMilestoneProgress(3));
                tag.putDouble("effectiveEutDiscount", workshop.getEffectiveModuleEUtDiscount());
                tag.putDouble("effectiveDurationModifier", workshop.getEffectiveModuleDurationModifier());
                tag.putInt("effectiveParallel", workshop.getEffectiveModuleMaxParallel());
                tag.putLong("effectiveMaxUseEUt", workshop.getEffectiveModuleMaxUseEUt());
                tag.putInt("effectiveHeat", workshop.getEffectiveModuleHeat());

                CompoundTag modules = new CompoundTag();
                for (EternalGregTechWorkshopModuleType type : EternalGregTechWorkshopModuleType.values()) {
                    EternalGregTechWorkshopModuleState state = workshop.getModuleState(type);
                    if (state == null) continue;
                    CompoundTag stateTag = new CompoundTag();
                    stateTag.putBoolean("connected", state.isConnected());
                    stateTag.putBoolean("formed", state.isFormed());
                    stateTag.putInt("level", state.getLevel());
                    stateTag.putDouble("eutDiscount", state.getEUtDiscount());
                    stateTag.putDouble("durationModifier", state.getDurationModifier());
                    stateTag.putInt("parallel", state.getMaxParallel());
                    stateTag.putInt("heat", state.getHeat());
                    stateTag.putBoolean("working", state.isWorking());
                    stateTag.putLong("lastSeenGameTime", state.getLastSeenGameTime());
                    modules.put(type.id(), stateTag);
                }
                tag.put("modules", modules);
                data.put("eternalWorkshop", tag);
                return;
            }

            if (mbe.getMetaMachine() instanceof EternalGregTechWorkshopModuleMachine module) {
                CompoundTag tag = new CompoundTag();
                tag.putString("kind", "module");
                tag.putBoolean("formed", module.isFormed());
                tag.putBoolean("working", module.isWorkshopModuleWorking());
                tag.putString("moduleType", module.getWorkshopModuleType().id());
                tag.putInt("moduleLevel", module.getWorkshopModuleLevel());
                tag.putBoolean("connected", module.isConnectedToWorkshopHost());
                tag.putInt("activeRecipeType", module.getWorkshopActiveRecipeTypeIndex());
                tag.putInt("recipeTypeCount", module.getWorkshopRecipeTypeCount());
                tag.putString("activeRecipeTypeName", module.getWorkshopActiveRecipeTypeName());
                tag.putString("lastRecipeStatus", module.getLastWorkshopRecipeStatus());
                tag.putString("lastRecipeId", module.getLastWorkshopRecipeId());
                tag.putString("lastRecipeType", module.getLastWorkshopRecipeType());
                tag.putDouble("eutDiscount", module.getWorkshopEUtDiscount());
                tag.putDouble("durationModifier", module.getWorkshopDurationModifier());
                tag.putInt("parallel", module.getMaxParallel());
                tag.putInt("heat", module.getWorkshopHeat());
                tag.putDouble("effectiveEutDiscount", module.getEffectiveEUtDiscount());
                tag.putDouble("effectiveDurationModifier", module.getEffectiveDurationModifier());
                tag.putInt("effectiveParallel", module.getEffectiveMaxParallel());
                tag.putLong("effectiveMaxUseEUt", module.getEffectiveMaxUseEUt());
                tag.putInt("effectiveHeat", module.getEffectiveHeat());
                BlockPos hostPos = module.getWorkshopHostPosition();
                if (hostPos != null) {
                    tag.putInt("hostX", hostPos.getX());
                    tag.putInt("hostY", hostPos.getY());
                    tag.putInt("hostZ", hostPos.getZ());
                }
                ResourceLocation dimension = module.getWorkshopHostDimension();
                if (dimension != null) {
                    tag.putString("hostDimension", dimension.toString());
                }
                data.put("eternalWorkshop", tag);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (accessor == null || accessor.getBlockEntity() == null) return;
        if (!(accessor.getBlockEntity() instanceof com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity)) return;

        CompoundTag data = accessor.getServerData().getCompound("eternalWorkshop");
        if (data == null || data.isEmpty()) return;

        IElementHelper helper = IElementHelper.get();
        String kind = data.getString("kind");
        if ("host".equals(kind)) {
            appendHostTooltip(tooltip, helper, data);
        } else if ("module".equals(kind)) {
            appendModuleTooltip(tooltip, helper, data);
        }
    }

    private static void appendHostTooltip(ITooltip tooltip, IElementHelper helper, CompoundTag data) {
        tooltip.add(helper.text(Component.translatable("block.gt_shanhai.eternal_gregtech_workshop")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        if (!data.getBoolean("formed")) {
            tooltip.add(helper.text(Component.translatable("gt_shanhai.jade.structure.unformed")));
            return;
        }

        tooltip.add(helper.text(Component.translatable("gt_shanhai.jade.structure.formed")));
        line(tooltip, helper, "levels", data.getInt("machineTier"), data.getInt("moduleTier"));
        line(tooltip, helper, data.getBoolean("working") ? "running" : "idle");
        line(tooltip, helper, "runtime", formatRunTimeHours(data.getLong("runTime")));
        line(tooltip, helper, "recipes", formatLong(data.getLong("recipesProcessed")));
        line(tooltip, helper, "energy_consumed", data.getString("powerConsumed"));
        line(tooltip, helper, "module_connections", data.getInt("connectedModules"), data.getInt("maxConnectedModules"));
        line(tooltip, helper, "shards", data.getInt("gravitonShardsAvailable"), data.getInt("gravitonShardsEarned"),
                data.getInt("gravitonShardsDeposited"), data.getInt("gravitonShardsEjected"), data.getInt("gravitonShardsSpent"));
        String upgradeId = data.getString("currentUpgrade");
        String upgradeKey = "fog.upgrade." + upgradeId.toLowerCase(Locale.ROOT);
        line(tooltip, helper, "upgrade", upgradeId, Component.translatableWithFallback(upgradeKey, data.getString("upgradeDesc")),
                Component.translatable(TEXT + (data.getBoolean("currentUpgradeActive") ? "upgrade_active" : "upgrade_inactive")));
        line(tooltip, helper, "upgrade_effect", Component.translatableWithFallback(upgradeKey + ".effect", data.getString("upgradeEffect")),
                data.getInt("activeUpgrades"));
        line(tooltip, helper, "milestones", data.getInt("powerMilestone"), data.getInt("recipeMilestone"),
                data.getInt("fuelMilestone"), data.getInt("structureMilestone"));
        line(tooltip, helper, data.getBoolean("renderActive") ? "render_active" : "render_inactive");
        int fuel = data.getInt("fuelType");
        line(tooltip, helper, "fuel", data.getLong("fuelConsumed"), data.getLong("lastFuelConsumption"),
                data.getLong("currentFuelConsumption"), fuel,
                Component.translatableWithFallback(TEXT + "fuel_type." + fuel, data.getString("fuelName")),
                data.getInt("fuelFactor"), data.getLong("fuelMilestonePoints"), data.getLong("fuelMilestoneWeight"));
        effectiveModifiers(tooltip, helper, data);

        CompoundTag modules = data.getCompound("modules");
        for (EternalGregTechWorkshopModuleType type : EternalGregTechWorkshopModuleType.values()) {
            CompoundTag state = modules.getCompound(type.id());
            if (state == null || state.isEmpty() || !state.getBoolean("connected")) {
                line(tooltip, helper, "module_unlinked", moduleLabel(type.id()));
            } else {
                line(tooltip, helper, "module_linked", moduleLabel(type.id()),
                        Component.translatable(TEXT + (state.getBoolean("working") ? "module_working" : "module_attached")),
                        state.getInt("level"), state.getInt("parallel"));
            }
        }
    }

    private static void appendModuleTooltip(ITooltip tooltip, IElementHelper helper, CompoundTag data) {
        tooltip.add(helper.text(Component.translatable(TEXT + "module_title").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        if (!data.getBoolean("formed")) {
            tooltip.add(helper.text(Component.translatable("gt_shanhai.jade.structure.unformed")));
            return;
        }

        tooltip.add(helper.text(Component.translatable("gt_shanhai.jade.structure.formed")));
        line(tooltip, helper, "module_type", moduleLabel(data.getString("moduleType")));
        line(tooltip, helper, "module_level", data.getInt("moduleLevel"));
        line(tooltip, helper, data.getBoolean("connected") ? "host_linked" : "host_unlinked");
        line(tooltip, helper, "recipe_type", data.getInt("activeRecipeType"), data.getInt("recipeTypeCount"),
                data.getString("activeRecipeTypeName"));
        line(tooltip, helper, "recipe_diagnostics", data.getString("lastRecipeStatus"));
        if (!data.getString("lastRecipeId").isEmpty()) {
            line(tooltip, helper, "latest_recipe", data.getString("lastRecipeType"), data.getString("lastRecipeId"));
        }
        if (data.contains("hostX")) {
            line(tooltip, helper, "host_coords", data.getInt("hostX"), data.getInt("hostY"), data.getInt("hostZ"));
        }
        if (data.contains("hostDimension")) {
            line(tooltip, helper, "host_dimension", data.getString("hostDimension"));
        }
        line(tooltip, helper, "base_multipliers", data.getDouble("eutDiscount"), data.getDouble("durationModifier"));
        line(tooltip, helper, "base_limits", data.getInt("parallel"), data.getInt("heat"));
        effectiveModifiers(tooltip, helper, data);
        line(tooltip, helper, data.getBoolean("working") ? "running" : "idle");
    }

    private static void effectiveModifiers(ITooltip tooltip, IElementHelper helper, CompoundTag data) {
        line(tooltip, helper, "effective_multipliers", formatMultiplier(data.getDouble("effectiveEutDiscount")),
                formatMultiplier(data.getDouble("effectiveDurationModifier")));
        line(tooltip, helper, "effective_limits", formatParallel(data.getInt("effectiveParallel")),
                formatLong(data.getLong("effectiveMaxUseEUt")), data.getInt("effectiveHeat"));
    }

    private static Component moduleLabel(String id) {
        return Component.translatableWithFallback(TEXT + "module." + id, id);
    }

    private static void line(ITooltip tooltip, IElementHelper helper, String key, Object... args) {
        tooltip.add(helper.text(Component.translatable(TEXT + key, args)));
    }

    private static String formatRunTimeHours(long ticks) {
        return String.format(Locale.ROOT, "%.2f", ticks / 72000.0D);
    }

    private static String formatMultiplier(double value) {
        return String.format(Locale.ROOT, "%.4fx", value);
    }

    private static String formatParallel(int parallel) {
        return parallel >= Integer.MAX_VALUE ? "∞" : String.format(Locale.ROOT, "%,d", parallel);
    }

    private static String formatLong(long value) {
        return value >= Long.MAX_VALUE ? "∞" : String.format(Locale.ROOT, "%,d", value);
    }
}


