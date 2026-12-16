package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.primordial.module.generator.PrimordialOmegaVoidInductionArmature;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElementHelper;

/**
 * 原始真空零点能发生器 Jade 信息。
 */
public enum PrimordialVoidInductionArmatureInfoProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "primordial_void_induction_armature_info");
    private static final String TEXT = "gt_shanhai.jade.primordial.armature.";

    @Override
    public ResourceLocation getUid() { return UID; }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        try {
            if (accessor == null || accessor.getBlockEntity() == null) return;
            if (!(accessor.getBlockEntity() instanceof com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity mbe)) return;
            if (!(mbe.getMetaMachine() instanceof PrimordialOmegaVoidInductionArmature armature)) return;

            var tag = new CompoundTag();
            tag.putBoolean("formed", armature.isFormed());
            tag.putBoolean("working", armature.getRecipeLogic().isWorking());
            tag.putBoolean("hostConnected", armature.isHostConnected());
            tag.putBoolean("canWorkAlone", armature.canWorkWithoutHost());
            tag.putBoolean("canStart", armature.canStartGeneratingRecipe());
            tag.putBoolean("hasProxies", armature.hasProxies());
            tag.putBoolean("hasGrid", armature.hasTargetWirelessGrid());
            tag.putInt("circuit", armature.getCircuitNumber());
            tag.putInt("parallel", armature.getMaxParallel());
            String gridBlock = armature.gridBlockKey();
            if (gridBlock != null) {
                tag.putString("gridBlock", gridBlock);
            } else {
                tag.putString("euPerTick", formatBig(armature.getGeneratedEuPerTick()));
                tag.putString("euPerCycle", formatBig(armature.getGeneratedEuPerCycle()));
            }
            tag.putLong("threadBoost", armature.getThreadBoost());

            // 无线电网余额：本机就是往这份账本里注能的，显示注入前后的实时总量
            java.math.BigInteger gridEu = armature.getWirelessGridEnergy();
            if (gridEu != null) tag.putString("gridEu", formatBig(gridEu));

            String moduleName = armature.getModuleDisplayName();
            if (moduleName != null) {
                tag.putString("moduleName", moduleName);
                tag.putInt("moduleLevel", armature.getModuleLevel());
                tag.putInt("moduleCount", armature.getModuleCount());
            }

            data.put("primordialVoidInductionArmature", tag);
        } catch (Exception ignored) {}
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (accessor == null || accessor.getBlockEntity() == null) return;
        if (!(accessor.getBlockEntity() instanceof com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity mbe)) return;
        if (!(mbe.getMetaMachine() instanceof PrimordialOmegaVoidInductionArmature)) return;

        var data = accessor.getServerData().getCompound("primordialVoidInductionArmature");
        if (data == null || data.isEmpty()) return;

        var helper = IElementHelper.get();
        tooltip.add(helper.text(Component.translatable("block.gt_shanhai.primordial_void_induction_armature")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));

        if (!data.getBoolean("formed")) {
            tooltip.add(helper.text(Component.translatable("gt_shanhai.jade.primordial.structure_unformed")));
            return;
        }

        if (data.getBoolean("hostConnected")) {
            tooltip.add(helper.text(Component.translatable(TEXT + "connected")));
        } else if (data.getBoolean("canWorkAlone")) {
            tooltip.add(helper.text(Component.translatable(TEXT + "standalone")));
        } else {
            tooltip.add(helper.text(Component.translatable(TEXT + "disconnected")));
        }

        tooltip.add(helper.text(Component.translatable(TEXT + (data.getBoolean("hasGrid") ? "grid_bound" : "grid_unbound"))));
        if (!data.getBoolean("hasProxies")) {
            tooltip.add(helper.text(Component.translatable(TEXT + "proxy_unavailable")));
        }

        int circuit = data.getInt("circuit");
        if (data.contains("gridBlock")) {
            if (circuit > 0) tooltip.add(helper.text(Component.translatable(TEXT + "circuit", circuit)));
            tooltip.add(helper.text(Component.translatable(data.getString("gridBlock")).withStyle(ChatFormatting.RED)));
        } else if (circuit <= 0) {
            tooltip.add(helper.text(Component.translatable(TEXT + "circuit_missing")));
        } else {
            tooltip.add(helper.text(Component.translatable(TEXT + "circuit", circuit)));
            int parallel = data.getInt("parallel");
            tooltip.add(helper.text(Component.translatable(TEXT + "parallel",
                    parallel == Integer.MAX_VALUE ? Component.translatable(TEXT + "unlimited") : formatLong(parallel))));
            tooltip.add(helper.text(Component.translatable(TEXT + "eu_per_tick", data.getString("euPerTick"))));
            tooltip.add(helper.text(Component.translatable(TEXT + "eu_per_cycle", data.getString("euPerCycle"))));
        }

        if (data.contains("gridEu")) {
            tooltip.add(helper.text(Component.translatable(TEXT + "grid_energy", data.getString("gridEu"))));
        }

        long threadBoost = data.getLong("threadBoost");
        if (threadBoost > 0) {
            tooltip.add(helper.text(Component.translatable(TEXT + "threads", formatLong(threadBoost))));
        }

        if (data.contains("moduleName")) {
            int count = data.getInt("moduleCount");
            var module = Component.translatable(TEXT + "module", data.getString("moduleName"), data.getInt("moduleLevel"));
            if (count > 1) module.append(Component.translatable(TEXT + "module_count", count));
            tooltip.add(helper.text(module));
        } else {
            tooltip.add(helper.text(Component.translatable(TEXT + "module_missing")));
        }

        if (data.contains("gridBlock")) return;
        if (data.getBoolean("working")) {
            tooltip.add(helper.text(Component.translatable(TEXT + "extracting")));
        } else if (data.getBoolean("canStart")) {
            tooltip.add(helper.text(Component.translatable(TEXT + "waiting")));
        } else {
            tooltip.add(helper.text(Component.translatable(TEXT + "blocked")));
        }
    }

    private static String formatLong(long n) {
        if (n >= 1_000_000_000_000_000_000L) return String.format("%.1fE", n / 1e18);
        if (n >= 1_000_000_000_000_000L) return String.format("%.1fP", n / 1e15);
        if (n >= 1_000_000_000_000L) return String.format("%.1fT", n / 1e12);
        if (n >= 1_000_000_000L) return String.format("%.1fG", n / 1e9);
        if (n >= 1_000_000L) return String.format("%.1fM", n / 1e6);
        if (n >= 1_000L) return String.format("%.1fK", n / 1e3);
        return String.valueOf(n);
    }

    private static String formatBig(java.math.BigInteger value) {
        if (value == null || value.signum() <= 0) return "0";
        // 绝不对巨大 BigInteger 调用 toString()：高电路号下十进制位数可达千万级，
        // toString() 是 O(n log n) 起步的高开销转换，Jade 每次悬停刷新都会调一次，直接卡死 tick。
        // bitLength() 是廉价的位扫描，用它估算十进制位数（bitLength × log10(2)）来判断走哪条分支。
        int bitLength = value.bitLength();
        if (bitLength > 62) {
            // 取高 64 位当尾数换算科学计数法，比只报位数（尾数恒为 1.0）精确得多，代价仍是 O(1)
            double mantissa = value.shiftRight(bitLength - 64).doubleValue();
            double log10 = Math.log10(mantissa) + (bitLength - 64) * 0.3010299956639812;
            int exp = (int) Math.floor(log10);
            double lead = Math.pow(10.0, log10 - exp);
            if (lead >= 10.0) { lead /= 10.0; exp++; }
            return String.format("%.2fE%d", lead, exp);
        }
        return formatLong(value.longValue());
    }
}
