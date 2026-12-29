package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumFuel;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearchHatch;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTransmitter;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

import java.math.BigInteger;

/** The Jade channel is optional. No menu, inventory, player identity or wireless address is sent. */
public enum MillenniumJadeData implements IServerDataProvider<BlockAccessor> {
    INSTANCE;

    static final ResourceLocation ID = new ResourceLocation("gt_shanhai", "engineering_series");
    static final String DATA = "gtShanhaiMillennium";

    @Override public ResourceLocation getUid() { return ID; }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        if (!(accessor.getLevel() instanceof ServerLevel level)
                || !(accessor.getBlockEntity() instanceof MetaMachineBlockEntity holder)) return;
        var machine = holder.getMetaMachine();
        CompoundTag readings;
        if (machine instanceof MillenniumControllerMachine controller) {
            readings = controller.hudReadings();
        } else if (machine instanceof MultiblockPartMachine part &&
                (part instanceof MillenniumTransmitter || part instanceof MillenniumResearchHatch
                        || part.getDefinition() == DShanhaiMachines.MILLENNIUM_PORTS.get('N'))) {
            readings = new CompoundTag();
            readings.putString("Port", part.getDefinition().getId().toString());
            readings.putBoolean("Installed", part.isFormed());
            if (part instanceof MillenniumResearchHatch receiver) {
                // Omit Bound on unreadable records so older panels cannot report a successful pairing.
                if (receiver.hasInvalidLink()) readings.putBoolean("InvalidLink", true);
                else readings.putBoolean("Bound", receiver.isBound());
            }
        } else return;
        readings.putString("Dimension", level.dimension().location().toString());
        data.put(DATA, readings);
    }

    record Port(boolean installed, @Nullable String pairing) {}

    static @Nullable Port port(CompoundTag tag, String dimension, String block) {
        if (!dimension.equals(tag.getString("Dimension")) || !block.equals(tag.getString("Port"))) return null;
        var installed = flag(tag, "Installed");
        if (installed == null) return null;
        if (Boolean.TRUE.equals(flag(tag, "InvalidLink"))) return new Port(installed, "invalid_link");
        var bound = flag(tag, "Bound");
        return new Port(installed, bound == null ? null : bound ? "paired" : "unpaired");
    }

    private static @Nullable Boolean flag(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_BYTE)) return null;
        return switch (tag.getByte(key)) {
            case 0 -> false;
            case 1 -> true;
            default -> null;
        };
    }

    record Rating(BigInteger power, long cwu, @Nullable MillenniumFuel fuel) {}
    record Totals(int ticks, BigInteger energy, BigInteger computation) {}

    record Reading(String phase, int grade, int mode, int batch, int progress, int duration,
                   @Nullable BigInteger power, long cwu, @Nullable String issue, @Nullable Rating rating,
                   @Nullable Totals totals, @Nullable Boolean transmitter) {
        boolean formed() { return grade > 0; }
        boolean hasBatch() { return duration > 0; }
        int remaining() { return duration - progress; }

        // Truncate rather than rounding a still-unfinished batch up to 100%.
        String percent() {
            if (!hasBatch()) throw new IllegalStateException("No batch");
            long tenths = 1000L * progress / duration;
            return tenths / 10 + "." + tenths % 10;
        }
    }

    static @Nullable Reading read(CompoundTag tag, String dimension) {
        if (!dimension.equals(tag.getString("Dimension")) || !tag.contains("Mode", Tag.TAG_INT)) return null;
        int mode = tag.getInt("Mode");
        if (mode != 0 && mode != 1) return null;
        String phase = tag.getString("Phase");
        if (phase.equals("unformed")) return new Reading(phase, 0, mode, -1, 0, 0, null, -1, null, null, null, null);
        switch (phase) {
            case "working", "waiting", "suspended", "idle", "pending" -> {}
            default -> { return null; }
        }
        if (!tag.contains("Grade", Tag.TAG_INT)) return null;
        int grade = tag.getInt("Grade");
        if (grade < 1 || grade > 6) return null;
        int duration = tag.getInt("Duration"), progress = tag.getInt("Progress");
        int batch = tag.contains("Batch", Tag.TAG_INT) ? tag.getInt("Batch") : -1;
        if (!tag.contains("Duration", Tag.TAG_INT) || duration <= 0 || batch < 0 || batch > 2 || !tag.contains("Progress", Tag.TAG_INT)
                || progress < 0 || progress > duration) {
            duration = progress = 0;
            batch = -1;
            if (phase.equals("working")) phase = "pending";
        }
        long cwu = tag.contains("CurrentCwu", Tag.TAG_LONG) ? tag.getLong("CurrentCwu") : -1;
        String plan = tag.getString("Plan");
        boolean idle = duration == 0 && phase.equals("idle");
        boolean stalled = phase.equals("waiting");
        String issue = switch (plan) {
            case "damaged" -> !phase.equals("working") ? plan : null;
            case "wireless_owner", "wireless_unavailable", "wireless_full", "voltage", "output", "recipe" ->
                    idle || stalled ? plan : null;
            case "transmitter" -> idle || stalled && batch == 2 ? plan : null;
            case "locked", "stock", "missing", "complete" -> idle ? plan : null;
            default -> null;
        };
        if (stalled && duration > 0 && progress == duration && (issue == null || "output".equals(issue))) {
            phase = "awaiting_output";
            issue = null;
        }
        var rating = duration > 0 && !"damaged".equals(plan) ? rating(tag, batch, duration) : null;
        return new Reading(phase, grade, mode, batch, progress, duration, power(tag, "Current"), cwu, issue,
                rating, totals(tag), flag(tag, "Transmitter"));
    }

    private static @Nullable Rating rating(CompoundTag tag, int batch, int duration) {
        if (!tag.contains("ActiveCWU", Tag.TAG_LONG) || tag.getLong("ActiveCWU") < 0) return null;
        var power = power(tag, "Active");
        if (power == null) return null;
        MillenniumFuel fuel = null;
        if (tag.contains("BatchFuel")) {
            fuel = MillenniumFuel.find(tag.getString("BatchFuel"));
            if (batch != 0 || fuel == null || fuel.strategy(duration).isEmpty()
                    || !fuel.rate(fuel.strategy(duration)).equals(power)
                    || fuel.wireless() != tag.contains("ActiveWirelessEU")) return null;
        } else if (tag.contains("ActiveWirelessEU")) return null;
        return new Rating(power, tag.getLong("ActiveCWU"), fuel);
    }

    private static @Nullable Totals totals(CompoundTag tag) {
        int length = tag.getInt("WindowTicks");
        if (!tag.contains("WindowTicks", Tag.TAG_INT) || length < 1 || length > 20) return null;
        var energy = unsigned(tag.getString("WindowEU"));
        var compute = unsigned(tag.getString("WindowCwu"));
        return energy == null || compute == null ? null : new Totals(length, energy, compute);
    }

    private static @Nullable BigInteger power(CompoundTag tag, String prefix) {
        String wireless = prefix + "WirelessEU";
        if (tag.contains(wireless)) return unsigned(tag.getString(wireless));
        String key = prefix + "EU";
        long wired = tag.contains(key, Tag.TAG_LONG) ? tag.getLong(key) : -1;
        return wired >= 0 ? BigInteger.valueOf(wired) : null;
    }

    private static @Nullable BigInteger unsigned(String value) {
        if (value.isEmpty() || value.length() > 64 || !value.chars().allMatch(c -> c >= '0' && c <= '9')) return null;
        return new BigInteger(value);
    }
}
