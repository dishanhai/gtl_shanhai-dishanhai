package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.ae.DShanhaiAENetworkMachine;
import com.dishanhai.gt_shanhai.common.machine.misc.FtbqAeSubmitterMachine;
import com.dishanhai.gt_shanhai.common.machine.misc.ShopTerminalMachine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElementHelper;

import java.util.Locale;

/**
 * 山海 AE 网络仓室通用 Jade 信息。
 */
public enum DShanhaiAENetworkInfoProvider implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
    INSTANCE;

    private static final ResourceLocation UID = new ResourceLocation("gt_shanhai", "ae_network_info");
    private static final String TEXT = "gt_shanhai.jade.ae_network.";

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        try {
            DShanhaiAENetworkMachine machine = getMachine(accessor);
            if (machine == null) return;

            var tag = new CompoundTag();
            var node = machine.getMainNode();
            tag.putString("kind", machine.getAeJadeKind());
            tag.putBoolean("online", machine.isOnline());
            tag.putBoolean("nodeOnline", node.isOnline());
            tag.putBoolean("powered", node.isPowered());
            tag.putBoolean("active", node.isActive());
            putIfAvailable(tag, "slots", machine.getAeTotalSlots());
            putIfAvailable(tag, "configured", machine.getAeConfiguredSlots());
            putIfAvailable(tag, "stocked", machine.getAeStockedSlots());
            putIfAvailable(tag, "pendingSlots", machine.getAePendingSlots());
            putIfAvailable(tag, "jobs", machine.getAeActiveJobs());
            putStringIfAvailable(tag, "outputMode", machine.getAeOutputModeName());
            putStringIfAvailable(tag, "outputModeId", machine.getAeOutputModeId());
            putIfAvailable(tag, "failedKeys", machine.getAeFailedKeyCooldowns());
            putIfAvailable(tag, "networkCooldown", machine.getAeNetworkCooldownTicks());
            putStringIfAvailable(tag, "flushBudget", machine.getAeFlushBudgetText());
            tag.putBoolean("cacheReady", machine.isAeServiceCacheReady());
            if (machine instanceof FtbqAeSubmitterMachine submitter) {
                tag.putBoolean("ftbqSubmitter", true);
                tag.putString("submitterId", submitter.getJadeSubmitterIdText());
                tag.putString("teamId", submitter.getJadeTeamIdText());
                tag.putString("rewardPlayerId", submitter.getJadeRewardPlayerIdText());
                tag.putString("submitterStatus", submitter.getJadeStatusText());
                tag.putInt("queueSize", submitter.getJadeQueueSize());
                tag.putLong("lastSubmitted", submitter.getJadeLastSubmitted());
                tag.putLong("lastClaimedRewards", submitter.getJadeLastClaimedRewards());
                tag.putString("queueDetail", submitter.getJadeQueueDetail());
                tag.putBoolean("suppressToast", submitter.isJadeSuppressingCompletionToast());
                tag.putBoolean("claimOnlyQueued", submitter.isJadeClaimingOnlyQueuedRewards());
            }
            if (machine instanceof ShopTerminalMachine terminal) {
                tag.putBoolean("shopTerminal", true);
                tag.putString("boundPlayer", terminal.getJadeBoundPlayerText());
            }
            data.put("dShanhaiAeNetwork", tag);
        } catch (Exception ignored) {}
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (getMachine(accessor) == null) return;

        var data = accessor.getServerData().getCompound("dShanhaiAeNetwork");
        if (data == null || data.isEmpty()) return;

        var helper = IElementHelper.get();
        boolean online = data.getBoolean("online") || data.getBoolean("nodeOnline");
        boolean powered = data.getBoolean("powered");
        boolean active = data.getBoolean("active");

        line(tooltip, helper, !online ? "offline" : powered ? "online" : "unpowered");
        line(tooltip, helper, "kind", accessor.getBlockState().getBlock().getName());
        line(tooltip, helper, active ? "node_active" : "node_inactive");

        if (data.contains("slots")) {
            var slots = data.contains("configured")
                    ? text("slots_configured", data.getInt("configured"), data.getInt("slots"))
                    : text("slots_total", data.getInt("slots"));
            if (data.contains("stocked")) {
                slots.append(text("slots_stocked", data.getInt("stocked")));
            }
            tooltip.add(helper.text(slots));
        }

        if (data.contains("pendingSlots") || data.contains("jobs")) {
            int pending = data.getInt("pendingSlots");
            int jobs = data.getInt("jobs");
            if (pending > 0 || jobs > 0) {
                line(tooltip, helper, "requests", pending, jobs);
            } else {
                line(tooltip, helper, "no_requests");
            }
        }

        if (data.contains("outputMode") || data.contains("failedKeys") || data.contains("networkCooldown") || data.contains("flushBudget")) {
            if (data.contains("outputMode")) {
                String mode = data.getString("outputMode");
                String id = data.getString("outputModeId");
                line(tooltip, helper, "output_mode", id.isEmpty() ? Component.literal(mode)
                        : Component.translatableWithFallback("gt_shanhai.star_lifter.jade.output_mode." + id.toLowerCase(Locale.ROOT), mode));
            }
            if (data.contains("flushBudget")) {
                line(tooltip, helper, "flush_budget", data.getString("flushBudget"));
            }
            int failedKeys = data.getInt("failedKeys");
            int cooldown = data.getInt("networkCooldown");
            if (failedKeys > 0 || cooldown > 0) {
                line(tooltip, helper, "output_cooldown", failedKeys, cooldown);
            } else if (data.contains("failedKeys") || data.contains("networkCooldown")) {
                line(tooltip, helper, "no_output_cooldown");
            }
            line(tooltip, helper, data.getBoolean("cacheReady") ? "cache_ready" : "cache_pending");
        }

        if (data.getBoolean("ftbqSubmitter")) {
            line(tooltip, helper, "ftbq_status", data.getString("submitterStatus"));
            line(tooltip, helper, "ftbq_id", shortenUuid(data.getString("submitterId")));
            line(tooltip, helper, "ftbq_team", shortenUuid(data.getString("teamId")),
                    shortenUuid(data.getString("rewardPlayerId")));
            line(tooltip, helper, "ftbq_queue", data.getInt("queueSize"), data.getLong("lastSubmitted"),
                    data.getLong("lastClaimedRewards"));
            line(tooltip, helper, data.getBoolean("suppressToast") ? "ftbq_toast_suppressed" : "ftbq_toast_normal");
            line(tooltip, helper, data.getBoolean("claimOnlyQueued") ? "ftbq_claim_queued" : "ftbq_claim_all");
            line(tooltip, helper, "ftbq_target", data.getString("queueDetail"));
        }

        if (data.getBoolean("shopTerminal")) {
            String account = data.getString("boundPlayer");
            line(tooltip, helper, "shop_account", "未绑定".equals(account)
                    ? Component.translatable("gui.gt_shanhai.ftbq_submitter.unbound") : Component.literal(account));
        }
    }

    private static DShanhaiAENetworkMachine getMachine(BlockAccessor accessor) {
        if (accessor == null || accessor.getBlockEntity() == null) return null;
        if (!(accessor.getBlockEntity() instanceof com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity mbe)) return null;
        if (!(mbe.getMetaMachine() instanceof DShanhaiAENetworkMachine machine)) return null;
        return machine;
    }

    private static void putIfAvailable(CompoundTag tag, String key, int value) {
        if (value >= 0) tag.putInt(key, value);
    }

    private static void putStringIfAvailable(CompoundTag tag, String key, String value) {
        if (value != null && !value.isEmpty()) tag.putString(key, value);
    }

    static MutableComponent text(String key, Object... args) {
        return Component.translatable(TEXT + key, args);
    }

    private static void line(ITooltip tooltip, IElementHelper helper, String key, Object... args) {
        tooltip.add(helper.text(text(key, args)));
    }

    private static Component shortenUuid(String text) {
        return switch (text) {
            case "未绑定" -> Component.translatable("gui.gt_shanhai.ftbq_submitter.unbound");
            case "未生成" -> text("ftbq_id_pending");
            default -> Component.literal(text.length() <= 8 ? text : text.substring(0, 8));
        };
    }
}
