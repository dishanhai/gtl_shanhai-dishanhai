package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.api.DShanhaiTextUtil;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumMinerHatch;
import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import com.dishanhai.gt_shanhai.common.machine.part.SelfSynthesisUpload;
import com.gregtechceu.gtceu.api.GTValues;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Jade reads a single accessor snapshot. Do not query an inventory, its controller or an AE grid here. */
final class HatchReadings {
    record Row(Component label, Component value, boolean warning) {}
    private final List<Row> rows = new ArrayList<>();
    private ItemStack booster = ItemStack.EMPTY;
    private boolean unbound;

    static Component text(String key, Object... args) {
        return HatchGuide.text("jade." + key, args);
    }

    List<Row> rows() { return rows; }
    ItemStack booster() { return booster; }
    boolean unbound() { return unbound; }

    void omit(String label) {
        Component target = text(label);
        rows.removeIf(row -> row.label().equals(target));
    }

    void row(String label, Object value) { rows.add(new Row(text(label), display(value), false)); }
    void warn(String label, Object value) { rows.add(new Row(text(label), display(value), true)); }

    private static Component display(Object value) {
        if (value instanceof Component c) return c;
        if (value instanceof Long l && l == Long.MAX_VALUE) return Component.translatable("gt_shanhai.primordial.threads.unlimited");
        if (value instanceof Number) return Component.literal(String.format(Locale.ROOT, "%,d", value));
        return Component.literal(value.toString());
    }

    private static Component toggle(boolean on) { return text(on ? "on" : "off"); }
    private static Component ratio(Object n, Object max) { return text("net.ratio", display(n), display(max)); }

    /** Only return true when the existing contributor's data was actually used. */
    boolean append(HatchGuide guide, CompoundTag part, @Nullable CompoundTag source, boolean details) {
        switch (guide.kind()) {
            case PROGRAM -> {
                if (part.getBoolean("follow")) row("selection", text("follow"));
                else if (part.contains("type", Tag.TAG_STRING)) {
                    row("selection", RecipeTypePatternBufferInfoProvider.recipeTypeDisplayName(part.getString("type")));
                } else warn("selection", text("unknown"));
                row("slots", guide.specification());
            }
            case OVERCLOCK -> {
                row("divisor", part.getLong("divisor"));
                if (details) row("range", guide.specification());
            }
            case COMPUTE -> row("bypass_cwu", toggle(part.getBoolean("compute")));
            case CLEAN -> row("batch", toggle(part.getBoolean("batch")));
            case DIVERGENCE -> {
                row("parallel", part.getInt("parallel"));
                row("threads", part.getInt("threads"));
                if (details) {
                    row("parallel_slot", control(part.getInt("parallelLimit"), part.getBoolean("parallelOn"), "need_particle"));
                    row("thread_slot", control(part.getInt("threadLimit"), part.getBoolean("threadOn"), "need_seed"));
                }
            }
            case PARALLEL -> row("parallel_limit", Integer.MAX_VALUE);
            case MINER -> row("boards", ratio(part.getInt("boards"), MillenniumMinerHatch.BOARD_SLOTS));
            case CLOUD -> {
                if (HatchJadeData.flag(part, "active")) {
                    if (part.getBoolean("active")) row("net.node", text("active"));
                    else warn("net.node", text("inactive"));
                } else row("net.node", text("unknown"));
            }
            default -> {
                if (source == null || source.isEmpty()) return false;
                switch (guide.kind()) {
                    case THREAD -> thread(source, details);
                    case HUB -> hub(source, part, details);
                    case PATTERN, PROXY -> pattern(source, guide.kind() == HatchGuide.Kind.PROXY, details);
                    case SYNTHESIS -> synthesis(source, details);
                    default -> HatchNetworkReadings.append(this, guide.kind(), source, details);
                }
                return !rows.isEmpty();
            }
        }
        return false;
    }

    private static Component control(int limit, boolean enabled, String missing) {
        return limit > 0 ? text("control_limit", toggle(enabled), display(limit)) : text(missing);
    }

    private void thread(CompoundTag data, boolean details) {
        if (!HatchJadeData.flag(data, "enabled") || !data.contains("capacity", Tag.TAG_LONG)
                || data.getLong("capacity") < 1) return;
        row("capacity", text("batches", display(data.getLong("capacity"))));
        row("extra", toggle(data.getBoolean("enabled")));
        boolean sampled = RecipeThreadHatchInfoProvider.hasSamples(data);
        if (sampled) row("activity", RecipeThreadHatchInfoProvider.describeSample(data,
                ratio(data.getLong("running"), data.getLong("waiting"))));
        if (!details) return;
        if (data.contains("item", Tag.TAG_COMPOUND)) {
            // An icon has no need for serialized stack tags or capabilities from the server.
            var item = data.getCompound("item");
            var id = ResourceLocation.tryParse(item.getString("id"));
            int count = item.contains("Count", Tag.TAG_BYTE) ? item.getByte("Count") : 0;
            if (id != null && count > 0 && count <= 64 && ForgeRegistries.ITEMS.containsKey(id)) {
                booster = new ItemStack(ForgeRegistries.ITEMS.getValue(id), count);
            }
            if (!booster.isEmpty()) row("booster", text("stack", plain(booster.getHoverName().getString()), count));
            else row("booster", text("unknown"));
            if (data.contains("itemBoost", Tag.TAG_LONG) && data.getLong("itemBoost") >= 0) {
                long extra = data.getLong("itemBoost");
                // The scheduler includes one base batch and saturates at Long.MAX_VALUE.
                row("boost", text("batches", display(RecipeThreadHatchInfoProvider.unlimitedBoost(extra)
                        ? Long.MAX_VALUE : extra)));
            }
        } else row("booster", text("empty"));
        if (data.contains("owners", Tag.TAG_INT) && data.getInt("owners") >= 0) {
            if (data.getInt("owners") == 0) return;
            if (data.contains("sampled", Tag.TAG_INT) && data.getInt("sampled") >= 0
                    && data.getInt("sampled") <= data.getInt("owners")) {
                row("samples", ratio(data.getInt("sampled"), data.getInt("owners")));
            } else row("owners", data.getInt("owners"));
        }
        if (!sampled) row("activity", text("unknown"));
        else if (RecipeThreadHatchInfoProvider.hasSharedPool(data)) {
            row("reserved", ratio(data.getLong("reserved"), data.getLong("parallel")));
        } else if (HatchJadeData.flag(data, "independent") && data.getBoolean("independent")) {
            row("pools", text("independent"));
        }
    }

    private void hub(CompoundTag data, CompoundTag part, boolean details) {
        if (!data.contains("parallel", Tag.TAG_LONG) || !data.contains("thread", Tag.TAG_LONG)
                || !HatchJadeData.flag(data, "threadOn") || data.getLong("parallel") < 0 || data.getLong("thread") < 0) return;
        row("parallel", data.getBoolean("overdriver") ? text("maximum") : display(data.getLong("parallel")));
        row("cross", data.getBoolean("threadOn") ? display(data.getLong("thread")) : toggle(false));
        row("capacity", text("batches", display(part.getLong("hubCapacity"))));
        if (!details) return;
        if (data.contains("module", Tag.TAG_STRING)) row("module", plain(data.getString("module")));
        if (finite(data, "durMul") && finite(data, "durMin") && finite(data, "durMax")) {
            row("duration", text("limits", decimal(data, "durMul"), decimal(data, "durMin"), decimal(data, "durMax")));
        }
        if (data.contains("energyTier", Tag.TAG_INT)) {
            int tier = data.getInt("energyTier");
            if (tier == 15) row("tier", "MAX+16");
            else if (tier >= 0 && tier < GTValues.VN.length) row("tier", GTValues.VN[tier]);
        }
        if (data.getBoolean("outUnlocked") && finite(data, "outMul")) row("output", text("times", decimal(data, "outMul")));
        var enabled = Component.empty();
        for (String field : List.of("volt", "temp", "cond", "research", "chance")) {
            if (field.equals("chance") && !data.getBoolean("chanceUnlocked")) continue;
            if (!HatchJadeData.flag(data, field)) return;
            if (data.getBoolean(field)) {
                if (!enabled.getSiblings().isEmpty()) enabled.append(" · ");
                enabled.append(Component.translatable("gt_shanhai.jade.hub.bypass." + field));
            }
        }
        row("bypasses", enabled.getSiblings().isEmpty() ? text("none") : enabled);
        if (data.contains("boost", Tag.TAG_STRING) && data.getInt("boostCt") > 0) {
            row("booster", text("stack", plain(data.getString("boost")), data.getInt("boostCt")));
        }
    }

    static String plain(String name) {
        return net.minecraft.ChatFormatting.stripFormatting(DShanhaiTextUtil.stripFcsString(name));
    }

    private static boolean finite(CompoundTag data, String field) {
        return data.contains(field, Tag.TAG_FLOAT) && Float.isFinite(data.getFloat(field));
    }

    private static String decimal(CompoundTag data, String field) {
        return BigDecimal.valueOf(data.getFloat(field)).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private void pattern(CompoundTag data, boolean proxy, boolean details) {
        if (!HatchJadeData.flag(data, "proxy") || data.getBoolean("proxy") != proxy) return;
        if (proxy) {
            if (!HatchJadeData.flag(data, "bound")) return;
            if (!data.getBoolean("bound")) {
                unbound = HatchJadeData.flag(data, "configured") && !data.getBoolean("configured");
                warn("target", text(unbound ? "unbound" : "unresolved"));
                return;
            }
            int[] pos = data.getIntArray("boundPos");
            if (details && pos.length == 3) row("target", text("xyz", pos[0], pos[1], pos[2]));
            else row("target", text("found"));
            if (details && HatchJadeData.flag(data, "formed")) {
                row("target_mount", text(data.getBoolean("formed") ? "attached" : "detached"));
            }
        }
        node(data, "nodePowered", "nodeActive");
        if (data.contains("patternSlots", Tag.TAG_INT) && data.getInt("patternSlots") > 0) row("patterns", data.getInt("patternSlots"));
        if (data.contains("warningCount", Tag.TAG_INT) && data.contains("stuckWarningCount", Tag.TAG_INT)) {
            int warnings = data.getInt("warningCount"), stalled = data.getInt("stuckWarningCount");
            if (warnings >= 0 && stalled >= 0) {
                if (warnings > 0 || stalled > 0) warn("warnings", ratio(warnings, stalled));
                else if (details) row("warnings", ratio(0, 0));
            }
        }
        if (HatchJadeData.flag(data, "strongMatch") && data.getBoolean("strongMatch") && !data.getString("strongMatchError").isBlank()) {
            warn("match", details ? data.getString("strongMatchError") : text("match_check"));
        } else if (details && HatchJadeData.flag(data, "strongMatch")) row("match", toggle(data.getBoolean("strongMatch")));
        if (!details) return;
        if (data.contains("proxyCount", Tag.TAG_INT) && data.getInt("proxyCount") >= 0) row("proxies", data.getInt("proxyCount"));
        patternTypes(data, true);
        patternTypes(data, false);
    }

    private void patternTypes(CompoundTag data, boolean host) {
        String source = host ? "hostTypes" : "patternTypes";
        String label = host ? "hostTypes" : "markedTypes";
        String field = host ? "hostTypeIds" : "patternTypeIds";
        if (!data.contains(field, Tag.TAG_LIST)) {
            // Servers which still supply only the original localized diagnostics.
            if (data.contains(source, Tag.TAG_STRING) && !data.getString(source).isBlank()) row(label, data.getString(source));
            return;
        }
        var names = typeNames(data, field, host ? "hiddenHostTypes" : "hiddenPatternTypes");
        if (host && data.getBoolean("hostTypesPartial")) {
            warn(label, names.getSiblings().isEmpty() ? text("unknown") : text("partial", names));
        } else {
            row(label, names.getSiblings().isEmpty() ? text(host ? "none" : "unmarked") : names);
        }
    }

    private void synthesis(CompoundTag data, boolean details) {
        node(data, "powered", "active");
        if (data.contains("slots", Tag.TAG_INT) && data.contains("filled", Tag.TAG_INT)
                && data.getInt("slots") > 0 && data.getInt("filled") >= 0 && data.getInt("filled") <= data.getInt("slots")) {
            row("encoded", ratio(data.getInt("filled"), data.getInt("slots")));
        }
        if (HatchJadeData.flag(data, "busy")) {
            if (data.getBoolean("busy")) warn("return", text("returning"));
            else row("return", text("idle"));
        }
        if (!details) return;
        if (HatchJadeData.flag(data, "uploadReady") && HatchJadeData.flag(data, "hasEmpty")) {
            row("upload", text(data.getBoolean("uploadReady") ? "ready" : data.getBoolean("hasEmpty") ? "inactive" : "full"));
        }
        if (data.contains("patterns", Tag.TAG_INT) && data.getInt("patterns") >= 0) row("available", data.getInt("patterns"));
        row("group", Component.translatable("gt_shanhai.jade.self_synthesis.multiblock"));
        var names = typeNames(data, "typeIds", "hiddenTypes");
        if (!names.getSiblings().isEmpty()) row("patternTypes", names);
    }

    private static Component typeNames(CompoundTag data, String field, String hidden) {
        var names = Component.empty();
        var types = data.getList(field, Tag.TAG_STRING);
        for (int i = 0; i < Math.min(5, types.size()); i++) {
            String id = types.getString(i);
            if (id.isBlank() || id.length() > 256 || ResourceLocation.tryParse(id) == null) continue;
            if (!names.getSiblings().isEmpty()) names.append(" / ");
            names.append(SelfSynthesisUpload.RECIPE_TYPE_ID.equals(id)
                    ? Component.translatable("gt_shanhai.jade.self_synthesis.multiblock")
                    : Component.literal(RecipeTypePatternBufferInfoProvider.recipeTypeDisplayName(id)));
        }
        if (!names.getSiblings().isEmpty() && data.contains(hidden, Tag.TAG_INT) && data.getInt(hidden) > 0) {
            names.append(Component.translatable("gt_shanhai.jade.self_synthesis.additional_types", data.getInt(hidden)));
        }
        return names;
    }

    void node(CompoundTag data, String power, String active) {
        // The machine's online flag is cached. Power, channel availability and activation come from the node.
        if (!HatchJadeData.flag(data, "nodeOnline") || !HatchJadeData.flag(data, power)
                || !HatchJadeData.flag(data, active)) return;
        if (!data.getBoolean(power)) warn("net.node", text("net.unpowered"));
        else if (!data.getBoolean("nodeOnline")) warn("net.node", text("net.offline"));
        else if (!data.getBoolean(active)) warn("net.node", text("net.inactive"));
        else row("net.node", text("net.active"));
    }
}
