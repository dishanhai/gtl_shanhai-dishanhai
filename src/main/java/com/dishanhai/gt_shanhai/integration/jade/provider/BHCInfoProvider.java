package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.misc.ShanhaiBlackHoleContainmentMachine;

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
 * 亚稳态黑洞遏制场 Jade 信息 — 稳定度/状态/催化倍率
 */
public enum BHCInfoProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "bhc_info");
    private static final String TEXT = "gt_shanhai.jade.containment.";

    @Override public ResourceLocation getUid() { return UID; }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        try {
            if (accessor == null || accessor.getBlockEntity() == null) return;
            if (!(accessor.getBlockEntity() instanceof com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity mbe)) return;
            if (!(mbe.getMetaMachine() instanceof ShanhaiBlackHoleContainmentMachine bh)) return;
            if (!bh.isFormed()) return;

            var tag = new CompoundTag();
            tag.putFloat("stability", bh.getBlackHoleStability());
            tag.putInt("status", bh.getBlackHoleStatus());
            tag.putInt("costMod", bh.getBlackHoleCatalyzingCostModifier());
            tag.putInt("counter", bh.getCatalyzingCounter());
            tag.putBoolean("burst", bh.isCatalyticBurstEnabled());
            tag.putBoolean("shouldRender", bh.isShouldRender());
            data.put("bhc", tag);
        } catch (Exception ignored) {}
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (accessor == null || accessor.getBlockEntity() == null) return;
        if (!(accessor.getBlockEntity() instanceof com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity mbe)) return;
        if (!(mbe.getMetaMachine() instanceof ShanhaiBlackHoleContainmentMachine bh)) return;
        if (!bh.isFormed()) return;

        var data = accessor.getServerData().getCompound("bhc");
        if (data == null || data.isEmpty()) return;
        var helper = IElementHelper.get();

        float stability = data.getFloat("stability");
        int status = data.getInt("status");
        int costMod = data.getInt("costMod");
        int counter = data.getInt("counter");
        boolean burst = data.getBoolean("burst");

        int barLen = 10;
        int filled = Math.round(Math.max(0, stability) / 100.0f * barLen);
        var bar = new StringBuilder();
        for (int i = 0; i < barLen; i++) bar.append(i < filled ? "§a|" : "§8|");

        tooltip.add(helper.text(Component.translatable(TEXT + "stability", String.format("%.1f", stability), bar.toString())));

        Component statusText = switch (status) {
            case 2 -> Component.translatable(TEXT + "active", costMod);
            case 3 -> Component.translatable(TEXT + "unstable", costMod);
            case 4 -> burst ? Component.translatable(TEXT + "hyperstable_catalyzing", costMod)
                    : Component.translatable(TEXT + "hyperstable");
            default -> Component.translatable(TEXT + "offline");
        };
        tooltip.add(helper.text(statusText));

        // 催化爆冲进度条: counter/30
        tooltip.add(helper.text(burst ? Component.translatable(TEXT + "burst", counter, 30, progressBar(counter, 30))
                : Component.translatable(TEXT + "burst_off")));
    }

    private static String progressBar(int val, int max) {
        int n = 10, f = Math.round((float) val / max * n);
        var sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(i < f ? "§e|" : "§8|");
        return sb.toString();
    }
}
