package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.regex.Pattern;

import static com.dishanhai.gt_shanhai.integration.jade.provider.HatchReadings.text;

/** The same AE payload reports slots, installed cells or buffered AE keys, depending on the part. */
final class HatchNetworkReadings {
    private static final Pattern BUDGET = Pattern.compile("[1-9][0-9]{0,3}/[1-9][0-9]{0,3}");

    private HatchNetworkReadings() {}

    static void append(HatchReadings out, HatchGuide.Kind kind, CompoundTag data, boolean detailed) {
        int slots = count(data, "slots");
        int stocked = count(data, "stocked");
        switch (kind) {
            case TAG -> {
                out.node(data, "powered", "active");
                // The filter limit spans all pages. Only the visible page contributes these counts.
                if (slots > 0) out.row("net.filter_limit", slots);
                if (stocked >= 0) out.row("net.page_stock", stocked);
                int configured = count(data, "configured");
                if (detailed && configured >= 0) out.row("net.page_configured", configured);
            }
            case BUS, FLUID, DUAL, STOCK -> {
                out.node(data, "powered", "active");
                int configured = count(data, "configured");
                if (slots > 0 && configured >= 0 && configured <= slots) {
                    out.row("net.configured", text("net.ratio", configured, slots));
                } else if (slots > 0) {
                    out.row("net.slots", slots);
                }
                int pending = count(data, "pendingSlots");
                if (slots >= 0 && pending > slots) pending = -1;
                if (pending > 0) out.warn("net.shortage", pending);
                else if (detailed && pending == 0) out.row("net.shortage", pending);
                if (stocked >= 0 && (slots < 0 || stocked <= slots) && (detailed || pending <= 0)) {
                    out.row(kind == HatchGuide.Kind.STOCK ? "net.me_stock" : "net.local_stock", stocked);
                }
                int jobs = count(data, "jobs");
                if (detailed && jobs >= 0) out.row("net.jobs", jobs);
            }
            case DISK -> {
                out.node(data, "powered", "active");
                if (slots <= 0) return;
                if (stocked == slots) out.warn("net.cells_full", text("net.ratio", stocked, slots));
                else if (stocked >= 0 && stocked < slots) out.row("net.cells", text("net.ratio", stocked, slots));
                else out.row("net.slots", slots);
            }
            case PHASE, RAIL -> {
                out.node(data, "powered", "active");
                if (kind == HatchGuide.Kind.RAIL) {
                    mode(out, data);
                    if (cooldown(out, data, detailed) && !detailed) return;
                }
                if (stocked >= 0) out.row("net.buffer", stocked);
                if (kind == HatchGuide.Kind.RAIL && detailed) {
                    String budget = data.getString("flushBudget");
                    if (BUDGET.matcher(budget).matches()) out.row("net.budget", Component.literal(budget));
                    if (HatchJadeData.flag(data, "cacheReady")) {
                        out.row("net.cache", text(data.getBoolean("cacheReady") ? "net.ready" : "net.uncached"));
                    }
                }
            }
            default -> {}
        }
    }

    private static void mode(HatchReadings out, CompoundTag data) {
        String mode = data.getString("outputModeId");
        switch (mode) {
            case "BALANCED", "ITEMS_FIRST", "FLUIDS_FIRST", "SMALL_FIRST" ->
                    out.row("net.mode", Component.translatable("gt_shanhai.star_lifter.jade.output_mode."
                            + mode.toLowerCase(Locale.ROOT)));
        }
    }

    // Whole-matrix backoff advances once per AE scheduling round, independently of the failed-key map.
    private static boolean cooldown(HatchReadings out, CompoundTag data, boolean detailed) {
        int keys = count(data, "failedKeys");
        int rounds = count(data, "networkCooldown");
        boolean cooling = keys > 0 || rounds > 0;
        if ((!cooling && !detailed) || (keys < 0 && rounds < 0)) return false;
        Component value = keys < 0 ? text("net.rounds", rounds)
                : rounds < 0 ? text("net.keys", keys) : text("net.cooling", keys, rounds);
        if (cooling) out.warn("net.cooldown", value);
        else out.row("net.cooldown", value);
        return cooling;
    }

    private static int count(CompoundTag data, String key) {
        return data.contains(key, Tag.TAG_INT) ? data.getInt(key) : -1;
    }
}
