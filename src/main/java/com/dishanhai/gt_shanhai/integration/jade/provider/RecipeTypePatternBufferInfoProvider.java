package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.item.PatternRecipeTypeHelper;
import com.dishanhai.gt_shanhai.common.item.WildcardPatternRecipeTypeBinding;
import com.dishanhai.gt_shanhai.common.machine.part.RecipeTypePatternBufferPartMachine;
import com.dishanhai.gt_shanhai.common.machine.part.RecipeTypePatternBufferProxyPartMachine;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElementHelper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;

/**
 * 星律样板总成 Jade 文本信息。
 */
public enum RecipeTypePatternBufferInfoProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "recipe_type_pattern_buffer_info");
    private static final int MAX_VISIBLE_TYPES = 5;
    private static final String DATA_KEY = "recipeTypePatternBuffer";

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        try {
            if (accessor == null || !(accessor.getLevel() instanceof ServerLevel level) || accessor.isFakeBlock()
                    || !(accessor.getBlockEntity() instanceof MetaMachineBlockEntity mbe)
                    || mbe.isRemoved() || mbe.getLevel() != level || !mbe.getBlockPos().equals(accessor.getPosition())) {
                return;
            }

            CompoundTag tag = new CompoundTag();
            Object metaMachine = mbe.getMetaMachine();
            RecipeTypePatternBufferPartMachine machine;
            if (metaMachine instanceof RecipeTypePatternBufferPartMachine targetMachine) {
                tag.putBoolean("proxy", false);
                machine = targetMachine;
            } else if (metaMachine instanceof RecipeTypePatternBufferProxyPartMachine proxy) {
                // GTLCore's lazy buffer getter rebinds the proxy. Inspect only the stored position.
                BlockPos pos = proxy.getBufferPos();
                machine = pos != null && HatchJadeData.loadedMachine(level, pos) instanceof RecipeTypePatternBufferPartMachine target
                        ? target : null;
                writeProxy(tag, pos, machine != null);
            } else {
                return;
            }

            if (machine != null) {
                var node = machine.getMainNode();
                tag.putBoolean("formed", machine.isFormed());
                tag.putInt("patternSlots", machine.getPatternInventory().getSlots());
                tag.putInt("proxyCount", machine.getBoundProxyPositions().size());
                tag.putBoolean("nodeOnline", node != null && node.isOnline());
                tag.putBoolean("nodePowered", node != null && node.isPowered());
                tag.putBoolean("nodeActive", node != null && node.isActive());
                tag.putInt("warningCount", machine.gtShanhai$getWarningSlotCount());
                tag.putInt("stuckWarningCount", machine.gtShanhai$getStuckWarningSlotCount());
                tag.putBoolean("strongMatch", machine.isStrongPatternMatchMode());
                String strongMatchError = machine.gtShanhai$firstStrongMatchLine();
                if (strongMatchError.length() > 80) {
                    strongMatchError = strongMatchError.substring(0, 80);
                }
                tag.putString("strongMatchError", strongMatchError);
                var hosts = collectHostRecipeTypeIds(level, machine);
                writeRecipeTypes(tag, hosts.ids(), machine.gtShanhai$getJadeRecipeTypeIds(), hosts.partial(),
                        RecipeTypePatternBufferInfoProvider::recipeTypeDisplayName);
            } else {
                writeRecipeTypes(tag, List.of(), List.of(), tag.getBoolean("configured"),
                        RecipeTypePatternBufferInfoProvider::recipeTypeDisplayName);
            }

            data.put(DATA_KEY, tag);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (accessor == null || accessor.getBlockEntity() == null) return;
        if (!(accessor.getBlockEntity() instanceof MetaMachineBlockEntity mbe)) return;

        Object metaMachine = mbe.getMetaMachine();
        boolean proxy = metaMachine instanceof RecipeTypePatternBufferProxyPartMachine;
        if (!(metaMachine instanceof RecipeTypePatternBufferPartMachine)
                && !(metaMachine instanceof RecipeTypePatternBufferProxyPartMachine)) {
            return;
        }

        CompoundTag data = accessor.getServerData().getCompound(DATA_KEY);
        if (data == null || data.isEmpty()) return;

        IElementHelper helper = IElementHelper.get();
        tooltip.add(helper.text(Component.literal(proxy ? "§b§l星律样板代理" : "§b§l星律样板总成")));

        if (proxy) {
            if (!data.getBoolean("bound")) {
                tooltip.add(helper.text(Component.literal("§c◆ 代理未绑定主机")));
                return;
            }
            if (data.contains("boundPos")) {
                int[] pos = data.getIntArray("boundPos");
                if (pos.length >= 3) {
                    tooltip.add(helper.text(Component.literal("§7◆ 绑定主机: §f"
                            + pos[0] + ", " + pos[1] + ", " + pos[2])));
                }
            }
        }

        tooltip.add(helper.text(Component.literal(
                data.getBoolean("formed") ? "§a◆ 结构已成型" : "§c◆ 结构未成型")));
        tooltip.add(helper.text(Component.literal("§7◆ 样板槽位: §f" + data.getInt("patternSlots"))));
        tooltip.add(helper.text(Component.literal("§7◆ 已绑定代理: §f" + data.getInt("proxyCount"))));
        tooltip.add(helper.text(Component.literal("§7◆ ME节点: " + formatNodeState(
                data.getBoolean("nodeOnline"),
                data.getBoolean("nodePowered"),
                data.getBoolean("nodeActive")))));

        String hostTypes = data.getString("hostTypes");
        tooltip.add(helper.text(Component.literal(hostTypes.isEmpty()
                ? "§7◆ 主机配方类型: §8无"
                : "§7◆ 主机配方类型: §f" + hostTypes)));

        String patternTypes = data.getString("patternTypes");
        tooltip.add(helper.text(Component.literal(patternTypes.isEmpty()
                ? "§7◆ 样板配方类型: §8无"
                : "§7◆ 样板配方类型: §f" + patternTypes)));

        tooltip.add(helper.text(Component.literal("§7◆ 异常槽位: §f" + data.getInt("warningCount")
                + " §7/ §c卡死槽位: §f" + data.getInt("stuckWarningCount"))));
        if (data.getBoolean("strongMatch")) {
            String strongMatchError = data.getString("strongMatchError");
            tooltip.add(helper.text(Component.literal(strongMatchError.isEmpty()
                    ? "§7◆ 强匹配: §a开启"
                    : "§7◆ 强匹配: §c" + strongMatchError)));
        }
    }

    static void writeProxy(CompoundTag tag, @Nullable BlockPos pos, boolean resolved) {
        tag.putBoolean("proxy", true);
        boolean bound = pos != null && resolved;
        tag.putBoolean("bound", bound);
        if (bound) {
            tag.putIntArray("boundPos", new int[] {pos.getX(), pos.getY(), pos.getZ()});
        } else {
            tag.putBoolean("configured", pos != null);
        }
    }

    private record HostTypes(List<String> ids, boolean partial) {}

    private static HostTypes collectHostRecipeTypeIds(ServerLevel level, RecipeTypePatternBufferPartMachine machine) {
        var positions = machine.gtShanhai$getJadeControllerPositions();
        var controllers = new ArrayList<IMultiController>(positions.size());
        for (BlockPos pos : positions) {
            if (HatchJadeData.loadedMachine(level, pos) instanceof IMultiController controller && controller.isFormed()) {
                controllers.add(controller);
            }
        }
        List<GTRecipeType> types = WildcardPatternRecipeTypeBinding.peekSupportedHostRecipeTypes(controllers);
        List<String> result = new ArrayList<>(types.size());
        for (GTRecipeType type : types) {
            if (type != null && type.registryName != null) {
                result.add(type.registryName.toString());
            }
        }
        return new HostTypes(result, controllers.size() != positions.size());
    }

    static void writeRecipeTypes(CompoundTag tag, List<String> hosts, List<String> patterns, boolean hostTypesPartial,
            Function<String, String> displayName) {
        tag.putBoolean("hostTypesPartial", hostTypesPartial);
        writeTypes(tag, "hostTypeIds", "hiddenHostTypes", "hostTypes", hosts, displayName);
        writeTypes(tag, "patternTypeIds", "hiddenPatternTypes", "patternTypes", patterns, displayName);
    }

    private static void writeTypes(CompoundTag tag, String idsKey, String hiddenKey, String legacyKey,
            List<String> recipeTypeIds, Function<String, String> displayName) {
        var ids = new LinkedHashSet<String>();
        var visible = new ListTag();
        LinkedHashSet<String> displayNames = new LinkedHashSet<>();
        for (String raw : recipeTypeIds) {
            if (raw == null || raw.length() > 256) continue;
            String id = PatternRecipeTypeHelper.canonicalRecipeTypeId(raw);
            var location = ResourceLocation.tryParse(id);
            if (location == null || location.getPath().isEmpty() || !id.equals(location.toString()) || !ids.add(id)) {
                continue;
            }
            if (visible.size() < MAX_VISIBLE_TYPES) visible.add(StringTag.valueOf(id));
            String display = displayName.apply(id);
            if (!display.isEmpty()) displayNames.add(display);
        }
        tag.put(idsKey, visible);
        tag.putInt(hiddenKey, ids.size() - visible.size());
        // Keep the server-rendered fields for older clients, including their display-name deduplication.
        tag.putString(legacyKey, joinRecipeTypeNames(displayNames));
    }

    private static String joinRecipeTypeNames(LinkedHashSet<String> displayNames) {
        if (displayNames.isEmpty()) return "";
        StringBuilder builder = new StringBuilder();
        int shown = 0;
        int size = displayNames.size();
        for (String displayName : displayNames) {
            if (shown >= MAX_VISIBLE_TYPES) break;
            if (builder.length() > 0) builder.append(" / ");
            builder.append(displayName);
            shown++;
        }
        if (size > MAX_VISIBLE_TYPES) {
            if (builder.length() > 0) builder.append(" / ");
            builder.append("等").append(size - MAX_VISIBLE_TYPES).append("项");
        }
        return builder.toString();
    }

    static String recipeTypeDisplayName(String recipeTypeId) {
        GTRecipeType type = PatternRecipeTypeHelper.resolveRecipeType(recipeTypeId);
        if (type == null || type.registryName == null) return recipeTypeId == null ? "" : recipeTypeId;
        for (String key : recipeTypeLanguageKeys(type)) {
            String translated = Component.translatable(key).getString();
            if (!translated.equals(key)) {
                return translated;
            }
        }
        return recipeTypeId;
    }

    private static String[] recipeTypeLanguageKeys(GTRecipeType type) {
        String namespace = type.registryName.getNamespace();
        String path = type.registryName.getPath();
        return new String[] {
                type.registryName.toLanguageKey(),
                "gtceu." + path,
                "gtceu.recipe_type." + path,
                "recipe_type." + path,
                "gtceu.recipe_type." + namespace + "." + path
        };
    }

    private static String formatNodeState(boolean online, boolean powered, boolean active) {
        return (online ? "§a在线" : "§c离线")
                + " §7/ " + (powered ? "§a供电" : "§7缺电")
                + " §7/ " + (active ? "§a活跃" : "§7停用");
    }
}
