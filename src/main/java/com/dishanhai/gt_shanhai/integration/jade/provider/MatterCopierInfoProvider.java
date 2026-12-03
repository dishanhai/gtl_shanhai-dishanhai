package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.misc.MatterCopierMachine;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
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

public enum MatterCopierInfoProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "matter_copier_info");
    private static final String TEXT = "gt_shanhai.jade.matter_copier.";

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        MatterCopierMachine machine = getMachine(accessor);
        if (machine == null) return;

        CompoundTag tag = new CompoundTag();
        tag.putBoolean("formed", machine.isFormed());
        tag.putBoolean("itemMode", machine.isJadeItemMode());
        tag.putLong("copyAmount", machine.getJadeCopyAmount());
        tag.putLong("maxOutputPerTick", machine.getJadeMaxOutputPerTick());
        tag.putString("status", machine.getJadeStatus());
        tag.putString("prototype", machine.getJadePrototypeName());
        tag.putString("wireless", machine.getJadeWirelessStatus());
        tag.putBoolean("wirelessBound", machine.getUuid() != null);
        tag.putBoolean("wirelessOnline", machine.getWirelessNetworkEnergyHandler().isOnline());
        data.put("matterCopier", tag);
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (getMachine(accessor) == null) return;
        CompoundTag data = accessor.getServerData().getCompound("matterCopier");
        if (data == null || data.isEmpty()) return;

        IElementHelper helper = IElementHelper.get();
        tooltip.add(helper.text(Component.translatable("block.gt_shanhai.matter_copier")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)));
        tooltip.add(helper.text(Component.translatable("gt_shanhai.jade.structure."
                + (data.getBoolean("formed") ? "formed" : "unformed"))));
        boolean item = data.getBoolean("itemMode");
        line(tooltip, helper, item ? "item_mode" : "fluid_mode");
        line(tooltip, helper, "prototype", data.getString("prototype"));
        line(tooltip, helper, item ? "copy_items" : "copy_fluids", formatLong(data.getLong("copyAmount")));
        line(tooltip, helper, item ? "limit_items" : "limit_fluids", formatLong(data.getLong("maxOutputPerTick")));
        if (data.contains("wirelessBound")) {
            line(tooltip, helper, !data.getBoolean("wirelessBound") ? "wireless_unbound"
                    : data.getBoolean("wirelessOnline") ? "wireless_bound" : "wireless_unpowered");
        } else {
            line(tooltip, helper, "wireless", data.getString("wireless"));
        }
        line(tooltip, helper, "status", data.getString("status"));
    }

    private static void line(ITooltip tooltip, IElementHelper helper, String key, Object... args) {
        tooltip.add(helper.text(Component.translatable(TEXT + key, args)));
    }

    private static MatterCopierMachine getMachine(BlockAccessor accessor) {
        if (accessor == null || accessor.getBlockEntity() == null) return null;
        if (!(accessor.getBlockEntity() instanceof MetaMachineBlockEntity mbe)) return null;
        if (!(mbe.getMetaMachine() instanceof MatterCopierMachine machine)) return null;
        return machine;
    }

    private static String formatLong(long value) {
        return String.format("%,d", value);
    }
}
