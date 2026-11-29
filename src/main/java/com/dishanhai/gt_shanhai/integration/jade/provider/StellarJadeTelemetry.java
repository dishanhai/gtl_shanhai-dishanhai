package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.client.gui.starlifter.StellarTelemetryField;
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringTooltip;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterHudTarget;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterWorld;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarMaterialTier;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTierBlock;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterHudTelemetry.Snapshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import snownee.jade.addon.core.DistanceProvider;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.ITooltip;
import snownee.jade.api.Identifiers;
import snownee.jade.api.config.IPluginConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.gui.starlifter.StellarTelemetryField.Domain.*;
import static com.dishanhai.gt_shanhai.client.gui.starlifter.StellarTelemetryField.Visibility.*;

/** Project and GTL adapters read their structured Jade payloads before replacing known rows. */
final class StellarJadeTelemetry {
    private static final String TEXT = "gt_shanhai.star_lifter.jade.";
    private static final ResourceLocation AE = DShanhaiAENetworkInfoProvider.INSTANCE.getUid();
    private static final ResourceLocation WIRELESS = new ResourceLocation("gtlcore", "wireless_ae_network_provider");

    static List<StellarTelemetryField> adapt(BlockAccessor block, StarLifterHudTarget role, Snapshot sample,
                                            ITooltip tooltip, IPluginConfig plugins) {
        var fields = new ArrayList<StellarTelemetryField>();
        var state = block.getBlockState();
        int tier = state.hasProperty(StellarTierBlock.TIER) ? state.getValue(StellarTierBlock.TIER)
                : MetaMachine.getMachine(block.getLevel(), block.getPosition()) instanceof StarLifterControllerMachine controller
                        ? controller.materialTier() : 0;
        if (tier > 0) {
            fields.add(new StellarTelemetryField(MODULE, "block_material", StellarMaterialTier.of(tier).title(), PRIMARY));
        }
        if (sample.formed() && sample.controller() != null) {
            String name = "controller:" + sample.controller().asLong();
            for (var installation : StarLifterWorld.installations(block.getLevel())) {
                if (!installation.name().equals(name)) continue;
                fields.add(new StellarTelemetryField(STRUCTURE, "network_material",
                        StellarMaterialTier.of(installation.visual().engineeringTier()).title(), DETAILS));
                break;
            }
        }
        var product = EngineeringCatalog.product(ForgeRegistries.BLOCKS.getKey(block.getBlock()));
        if (product != null) {
            fields.add(new StellarTelemetryField(MODULE, "engineering_model", EngineeringTooltip.plate(product), DETAILS));
        }
        if (!tooltip.get(Identifiers.CORE_DISTANCE).isEmpty()) {
            if (plugins.get(Identifiers.CORE_COORDINATES)) {
                boolean relative = plugins.get(Identifiers.CORE_REL_COORDINATES) && Screen.hasControlDown();
                var position = relative ? block.getPosition().subtract(BlockPos.containing(block.getPlayer().getEyePosition()))
                        : block.getPosition();
                fields.add(new StellarTelemetryField(STRUCTURE, relative ? "relative_position" : "target_position",
                        coordinates(position), DETAILS));
            }
            if (plugins.get(Identifiers.CORE_DISTANCE)) {
                fields.add(new StellarTelemetryField(STRUCTURE, "target_distance",
                        Component.literal(DistanceProvider.distance(block)), DETAILS));
            }
            tooltip.remove(Identifiers.CORE_DISTANCE);
        }
        if (sample.controller() != null && role != StarLifterHudTarget.CORE) {
            fields.add(new StellarTelemetryField(STRUCTURE, "controller_position", coordinates(sample.controller()), DETAILS));
        }
        String status = switch (sample.state()) {
            case WAITING_FOR_DATA -> "state.waiting_for_data";
            case DATA_UNAVAILABLE, UNKNOWN -> "state.data_unavailable";
            case EXPIRED -> "state.expired";
            default -> "telemetry_received";
        };
        fields.add(new StellarTelemetryField(TELEMETRY, "telemetry_status", text(status), DIAGNOSTICS));
        var data = block.getServerData();
        if (role != StarLifterHudTarget.HATCH) return fields;
        if (!tooltip.get(AE).isEmpty() && data.contains("dShanhaiAeNetwork", Tag.TAG_COMPOUND)) {
            var ae = data.getCompound("dShanhaiAeNetwork");
            if (ae.contains("active", Tag.TAG_BYTE) && !ae.getBoolean("ftbqSubmitter") && !ae.getBoolean("shopTerminal")) {
                addAe(fields, ae);
                tooltip.remove(AE);
            }
        }
        if (!tooltip.get(WIRELESS).isEmpty() && data.getBoolean("gtlcore_wireless_ae")) {
            fields.add(new StellarTelemetryField(NETWORK, "wireless", text("linked"), PRIMARY));
            fields.add(new StellarTelemetryField(NETWORK, "wireless_network_name",
                    Component.literal(data.getString("wireless_ae_network_name")), DETAILS));
            tooltip.remove(WIRELESS);
        }
        return fields;
    }

    private static void addAe(List<StellarTelemetryField> fields, CompoundTag ae) {
        boolean online = ae.getBoolean("online") || ae.getBoolean("nodeOnline");
        fields.add(new StellarTelemetryField(MODULE, "module", text(online
                ? ae.getBoolean("powered") ? "module_online" : "module_unpowered" : "module_offline"), PRIMARY));
        fields.add(new StellarTelemetryField(NETWORK, "ae_node", text(ae.getBoolean("active") ? "ae_active" : "ae_inactive"), PRIMARY));
        if (ae.contains("stocked", Tag.TAG_ANY_NUMERIC)) {
            fields.add(new StellarTelemetryField(NETWORK, ae.contains("slots") ? "stocked_slots" : "buffered_keys",
                    Component.literal(Integer.toString(ae.getInt("stocked"))), DETAILS));
        }
        addInt(fields, ae, "slots", "total_slots", DETAILS);
        addInt(fields, ae, "configured", "configured_slots", DETAILS);
        addInt(fields, ae, "pendingSlots", "pending_slots", DETAILS);
        addInt(fields, ae, "jobs", "ae_jobs", DETAILS);
        if (ae.contains("outputMode", Tag.TAG_STRING)) {
            Component mode = ae.contains("outputModeId", Tag.TAG_STRING)
                    ? text("output_mode." + ae.getString("outputModeId").toLowerCase(Locale.ROOT))
                    : Component.literal(ae.getString("outputMode"));
            fields.add(new StellarTelemetryField(MODULE, "output_mode", mode, DETAILS));
        }
        if (ae.contains("flushBudget", Tag.TAG_STRING)) {
            fields.add(new StellarTelemetryField(MODULE, "flush_budget", Component.literal(ae.getString("flushBudget")), DIAGNOSTICS));
            fields.add(new StellarTelemetryField(NETWORK, "ae_cache", text(ae.getBoolean("cacheReady") ? "enabled" : "disabled"),
                    DIAGNOSTICS));
        }
        addInt(fields, ae, "failedKeys", "failed_keys", DIAGNOSTICS);
        addInt(fields, ae, "networkCooldown", "network_cooldown", DIAGNOSTICS);
    }

    private static void addInt(List<StellarTelemetryField> fields, CompoundTag tag, String source, String key,
                               StellarTelemetryField.Visibility visibility) {
        if (tag.contains(source, Tag.TAG_ANY_NUMERIC)) {
            fields.add(new StellarTelemetryField(MODULE, key, Component.literal(Integer.toString(tag.getInt(source))), visibility));
        }
    }

    private static Component coordinates(BlockPos pos) {
        return Component.literal(pos.getX() + " / " + pos.getY() + " / " + pos.getZ());
    }

    private static Component text(String field) { return Component.translatable(TEXT + field); }
}
