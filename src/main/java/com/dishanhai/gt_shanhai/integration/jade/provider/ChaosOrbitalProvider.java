// Author: dishanhai
package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog;
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipInput;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosConstruction;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

import java.util.function.BooleanSupplier;

public final class ChaosOrbitalProvider implements IBlockComponentProvider {
    private static final ResourceLocation UID = new ResourceLocation(GTDishanhaiMod.MOD_ID, "chaos_orbital");
    private static final String TEXT = ChaosDeviceBlock.TEXT;
    private static final String SERIES = "gt_shanhai.tooltip.series.";
    public static final ChaosOrbitalProvider INSTANCE = new ChaosOrbitalProvider();

    @Override public ResourceLocation getUid() { return UID; }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        var device = ChaosDeviceBlock.deviceOf(accessor.getBlock());
        if (device == null) return;
        var controller = accessor.getBlockEntity() instanceof OrbitalControllerBlockEntity own ? own : null;
        var view = device == ChaosDeviceBlock.Device.CONTROLLER
                ? new ModuleView(controller == null ? null : controller.visualState(), null) : locate(accessor);
        var snapshot = view.snapshot();
        if (SeriesTooltipCatalog.chaosLevel(device) == SeriesTooltipCatalog.Level.T0) {
            tooltip.add(Component.translatable(TEXT + "organization"), UID);
            tooltip.add(Component.translatable(TEXT + "device." + device.id()), UID);
            return;
        }
        if (snapshot == null) {
            tooltip.add(Component.translatable(device == ChaosDeviceBlock.Device.CONTROLLER
                    ? SERIES + "chaos.purpose" : TEXT + "device." + device.id()), UID);
            badge(tooltip, device, "unavailable", 0);
            tooltip.append(Component.translatable(TEXT + "jade.no_data"), UID);
            return;
        }
        var module = view.module();
        var state = Component.translatable(TEXT + "state." + snapshot.state());
        if (device == ChaosDeviceBlock.Device.CONTROLLER) {
            badge(tooltip, device, snapshot.state(), activity(snapshot));
            tooltip.append(state, UID);
            var tag = controller.telemetry();
            tooltip.add(Component.translatable(SERIES + "jade.controller",
                    snapshot.load(), snapshot.pending(), tag.getLong("completed"), tag.getInt("lastPaths")), UID);
            tooltip.add(Component.translatable(TEXT+"jade."+(snapshot.formed() ? "certified" : "uncertified")), UID);
            appendControllerDetails(tooltip, snapshot, tag, ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().compactJade(),
                    SeriesTooltipInput::details);
            if (tag.contains("fault")) {
                var fault = Component.Serializer.fromJson(tag.getString("fault"));
                if (fault != null) tooltip.add(fault, UID);
            }
        } else if (device == ChaosDeviceBlock.Device.PHASE_CRYSTAL
                && archivePosition(snapshot, accessor.getPosition()).equals(new BlockPos(26, 4, 0))) {
            badge(tooltip, device, snapshot.state(), activity(snapshot));
            tooltip.append(Component.translatable(TEXT + "jade.microcosm"), UID);
            tooltip.add(state, UID);
            tooltip.add(Component.translatable(TEXT + "jade.microcosm.inscription"), UID);
        } else {
            Boolean active = snapshot.formed() ? snapshot.moduleActive(module) : null;
            String localStatus = active == null ? "unavailable" : active ? "active" : "idle";
            badge(tooltip, device, localStatus, Boolean.TRUE.equals(active) ? .85f : 0);
            tooltip.append(Component.translatable(SERIES + "jade.module", module,
                    Component.translatable(SERIES + "jade." + localStatus)), UID);
            if (!ShanhaiUiClientConfig.SERIES_TOOLTIP.settings().compactJade()
                    || net.minecraft.client.gui.screens.Screen.hasShiftDown()) {
                tooltip.add(Component.translatable(SERIES + "jade.installation", state), UID);
                if (device.family == ChaosDeviceBlock.Family.MATTER || device == ChaosDeviceBlock.Device.EXTRACTOR) {
                    tooltip.add(Component.translatable(SERIES + "jade.site_extraction",
                            snapshot.extracted(), snapshot.throughput()), UID);
                }
            }
        }
    }

    static void appendControllerDetails(ITooltip tooltip, OrbitalControllerBlockEntity.VisualState snapshot,
                                        CompoundTag tag, boolean compact, BooleanSupplier details) {
        if (!snapshot.formed() || (compact && !details.getAsBoolean())) return;
        int clusters = Integer.bitCount(snapshot.clusterMask());
        if (snapshot.rift()) {
            tooltip.add(Component.translatable(TEXT + "jade.clusters", clusters), UID);
        } else {
            tooltip.add(Component.translatable(TEXT + "jade.capacity", clusters, Integer.bitCount(snapshot.nodeMask())), UID);
            tooltip.add(Component.translatable(TEXT + "jade.network", Integer.bitCount(snapshot.shellMask()),
                    Integer.bitCount(snapshot.captureMask())), UID);
        }
        tooltip.add(Component.translatable(TEXT + "jade.extraction", snapshot.extracted(), snapshot.throughput()), UID);
        if (snapshot.rift()) {
            tooltip.add(Component.translatable(TEXT + "jade.field_cost", tag.getInt("fieldSpent")), UID);
        } else {
            tooltip.add(Component.translatable(SERIES + "jade.exchange",
                    tag.getInt("dysonDelivered"), tag.getInt("dysonSpent")), UID);
        }
    }

    private record ModuleView(OrbitalControllerBlockEntity.VisualState snapshot, String module) {}

    static BlockPos archivePosition(OrbitalControllerBlockEntity.VisualState snapshot, BlockPos world) {
        return snapshot.orientation().local(snapshot.origin(), world);
    }

    private static ModuleView locate(BlockAccessor accessor) {
        var key = BuiltInRegistries.BLOCK.getKey(accessor.getBlock());
        ModuleView match = null;
        for (var candidate : OrbitalControllerBlockEntity.visibleIn(accessor.getLevel())) {
            var offset = archivePosition(candidate, accessor.getPosition());
            if (Math.abs(offset.getX()) > 128 || Math.abs(offset.getY()) > 112 || Math.abs(offset.getZ()) > 128) continue;
            var module = ChaosConstruction.orbitalModuleAt(offset, key, candidate.rift(), candidate.sealedHall());
            if (module == null) continue;
            if (match != null) return new ModuleView(null, null);
            match = new ModuleView(candidate, module);
        }
        if (match != null) return match;
        var nearby = OrbitalControllerBlockEntity.findVisible(accessor.getLevel(), accessor.getPosition());
        if (nearby != null) {
            var snapshot = nearby.visualState();
            var module = ChaosConstruction.orbitalModuleAt(archivePosition(snapshot, accessor.getPosition()),
                    key, snapshot.rift(), snapshot.sealedHall());
            if (module != null) return new ModuleView(snapshot, module);
        }
        return new ModuleView(null, null);
    }

    private static float activity(OrbitalControllerBlockEntity.VisualState state) {
        return switch (state.state()) {
            case "unformed", "dormant", "protected", "fault", "local_offline", "shutdown" -> 0;
            case "stable" -> .85f;
            case "high" -> 1.05f;
            case "limit" -> 1.2f;
            default -> .45f;
        };
    }

    private static void badge(ITooltip tooltip, ChaosDeviceBlock.Device device, String state, float activity) {
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        if (!options.themed() || !options.proxy()) {
            // Jade append() expects a line to have been created.
            tooltip.add(Component.empty(), UID);
            return;
        }
        int color = switch (state) {
            case "fault" -> 0xfff09da9;
            case "protected", "limit", "high" -> 0xffdec08a;
            case "active", "stable" -> 0xff91dbc7;
            default -> 0xff91a7bc;
        };
        tooltip.add(new SeriesJadeArt(SeriesTooltipCatalog.chaosArt(device), activity, color, options.compactJade()).tag(UID));
    }

}
