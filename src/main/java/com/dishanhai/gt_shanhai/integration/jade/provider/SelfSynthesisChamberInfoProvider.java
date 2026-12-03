package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.item.PatternRecipeTypeHelper;
import com.dishanhai.gt_shanhai.common.machine.part.SelfSynthesisChamberPartMachine;
import com.dishanhai.gt_shanhai.common.machine.part.SelfSynthesisUpload;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;

import appeng.api.inventories.InternalInventory;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElementHelper;

import java.util.List;

/**
 * 自合成仓 Jade 文本信息。
 */
public enum SelfSynthesisChamberInfoProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;
    private static final String TEXT = "gt_shanhai.jade.self_synthesis.";

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "self_synthesis_chamber_info");
    private static final String DATA_KEY = "selfSynthesisChamber";
    private static final int MAX_VISIBLE_TYPES = 5;

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        try {
            SelfSynthesisChamberPartMachine machine = getMachine(accessor);
            if (machine == null) return;

            CompoundTag tag = new CompoundTag();
            tag.putBoolean("online", machine.isOnline());
            var node = machine.getMainNode();
            tag.putBoolean("nodeOnline", node != null && node.isOnline());
            tag.putBoolean("powered", node != null && node.isPowered());
            tag.putBoolean("active", node != null && node.isActive());
            tag.putBoolean("busy", machine.isBusy());
            boolean hasEmpty = machine.hasEmptyPatternSlot();
            tag.putBoolean("hasEmpty", hasEmpty);
            tag.putBoolean("uploadReady", hasEmpty && node != null && node.isActive());

            int slots = 0;
            int filled = 0;
            InternalInventory inventory = machine.getTerminalPatternInventory();
            if (inventory != null) {
                slots = inventory.size();
                for (int slot = 0; slot < slots; slot++) {
                    if (!inventory.getStackInSlot(slot).isEmpty()) {
                        filled++;
                    }
                }
            }
            tag.putInt("slots", slots);
            tag.putInt("filled", filled);
            tag.putInt("patterns", machine.getAvailablePatterns().size());
            tag.putString("group", SelfSynthesisUpload.DISPLAY_NAME);
            List<String> recipeTypes = machine.storedRecipeTypeIds();
            tag.putString("types", joinTypeNames(recipeTypes));
            ListTag visibleTypes = new ListTag();
            recipeTypes.stream().limit(MAX_VISIBLE_TYPES).forEach(id -> visibleTypes.add(StringTag.valueOf(id)));
            tag.put("typeIds", visibleTypes);
            tag.putInt("hiddenTypes", Math.max(0, recipeTypes.size() - MAX_VISIBLE_TYPES));
            data.put(DATA_KEY, tag);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (getMachine(accessor) == null) return;
        CompoundTag data = accessor.getServerData().getCompound(DATA_KEY);
        if (data == null || data.isEmpty()) return;

        IElementHelper helper = IElementHelper.get();
        boolean online = data.getBoolean("online") || data.getBoolean("nodeOnline");
        boolean powered = data.getBoolean("powered");
        tooltip.add(helper.text(Component.translatable("block.gt_shanhai.self_synthesis_chamber")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
        tooltip.add(helper.text(DShanhaiAENetworkInfoProvider.text(!online ? "offline" : powered ? "online" : "unpowered")));
        tooltip.add(helper.text(DShanhaiAENetworkInfoProvider.text(data.getBoolean("active") ? "node_active" : "node_inactive")));
        line(tooltip, helper, "patterns", data.getInt("filled"), data.getInt("slots"), data.getInt("patterns"));
        line(tooltip, helper, data.getBoolean("busy") ? "returning" : "idle");
        line(tooltip, helper, data.getBoolean("uploadReady") ? "upload_ready"
                : data.getBoolean("hasEmpty") ? "upload_inactive" : "upload_full");
        line(tooltip, helper, "group", Component.translatable(TEXT + "multiblock"));
        if (data.contains("typeIds", Tag.TAG_LIST)) {
            var types = Component.empty();
            for (Tag typeId : data.getList("typeIds", Tag.TAG_STRING)) {
                if (!types.getSiblings().isEmpty()) types.append(" / ");
                String id = typeId.getAsString();
                types.append(SelfSynthesisUpload.RECIPE_TYPE_ID.equals(id)
                        ? Component.translatable(TEXT + "multiblock") : Component.literal(displayName(id)));
            }
            if (data.getInt("hiddenTypes") > 0) types.append(Component.translatable(TEXT + "additional_types", data.getInt("hiddenTypes")));
            if (!types.getSiblings().isEmpty()) line(tooltip, helper, "types", types);
        } else if (!data.getString("types").isEmpty()) {
            line(tooltip, helper, "types", data.getString("types"));
        }
    }

    private static void line(ITooltip tooltip, IElementHelper helper, String key, Object... args) {
        tooltip.add(helper.text(Component.translatable(TEXT + key, args)));
    }

    private static SelfSynthesisChamberPartMachine getMachine(BlockAccessor accessor) {
        if (accessor == null || accessor.getBlockEntity() == null) return null;
        if (!(accessor.getBlockEntity() instanceof MetaMachineBlockEntity mbe)) return null;
        if (!(mbe.getMetaMachine() instanceof SelfSynthesisChamberPartMachine machine)) return null;
        return machine;
    }

    private static String joinTypeNames(List<String> recipeTypeIds) {
        if (recipeTypeIds == null || recipeTypeIds.isEmpty()) return "";
        StringBuilder builder = new StringBuilder();
        int shown = 0;
        int size = recipeTypeIds.size();
        for (String recipeTypeId : recipeTypeIds) {
            if (shown >= MAX_VISIBLE_TYPES) break;
            String display = displayName(recipeTypeId);
            if (display.isEmpty()) continue;
            if (builder.length() > 0) builder.append(" / ");
            builder.append(display);
            shown++;
        }
        if (size > MAX_VISIBLE_TYPES) {
            if (builder.length() > 0) builder.append(" / ");
            builder.append("等").append(size - MAX_VISIBLE_TYPES).append("项");
        }
        return builder.toString();
    }

    private static String displayName(String recipeTypeId) {
        if (recipeTypeId == null || recipeTypeId.isBlank()) return "";
        if (SelfSynthesisUpload.RECIPE_TYPE_ID.equals(recipeTypeId)) {
            return SelfSynthesisUpload.DISPLAY_NAME;
        }
        GTRecipeType type = PatternRecipeTypeHelper.resolveRecipeType(recipeTypeId);
        if (type == null || type.registryName == null) return recipeTypeId;
        String key = "gtceu." + type.registryName.getPath();
        String translated = Component.translatable(key).getString();
        return translated.equals(key) ? recipeTypeId : translated;
    }
}
