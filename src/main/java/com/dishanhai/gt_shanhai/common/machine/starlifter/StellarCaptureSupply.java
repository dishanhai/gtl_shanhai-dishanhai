package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

record StellarCaptureSupply(CompoundTag quote, List<Material> materials, String blocker, boolean evolution,
                            Component instructions) {
    record Material(Item item, int required, int held) {
        boolean missing() { return held < required; }

        Component description() {
            return text("capture.stock", item.getDescription(), held, required, Math.max(0, required - held));
        }
    }

    static StellarCaptureSupply read(StarLifterTerminalSync sync, Inventory inventory) {
        var quote = sync.group("cost");
        var materials = new ArrayList<Material>();
        var entries = quote.getList("items", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.getCompound(i);
            var id = ResourceLocation.tryParse(entry.getString("item"));
            var item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
            int required = entry.getInt("count");
            if (item == Items.AIR || required <= 0) continue;
            int held = 0;
            for (var stack : inventory.items) {
                if (stack.is(item)) held += stack.getCount();
            }
            materials.add(new Material(item, required, held));
        }
        boolean evolution = sync.evolvedCapture();
        var status = sync.group("status");
        String blocker = blocker(sync.ready() && quote.contains("capacity"), evolution,
                status.getString("captureAccess"), sync.controlsAllowed(), status.getBoolean("formed"),
                sync.group("structure").getBoolean("unloaded"),
                sync.group("reserve").getBoolean("recoverable"),
                !entries.isEmpty() && materials.size() == entries.size(), materials.stream().anyMatch(Material::missing));
        var research = sync.group("evolution");
        boolean deeperReserve = "0".equals(research.getString("accessible"))
                && !research.getString("remaining").isEmpty() && !"0".equals(research.getString("remaining"));
        var instructions = text(!evolution ? "capture.confirm" : deeperReserve ? "capture.network_layers" : "capture.network_hint");
        return new StellarCaptureSupply(quote, materials, blocker, evolution, instructions);
    }

    static String blocker(boolean synced, boolean evolution, String serverBlocker, boolean allowed, boolean formed,
                          boolean unloaded, boolean recoverable, boolean hasQuote, boolean missing) {
        if (!synced) return "sync";
        if (evolution) return "capture.evolution";
        if (!serverBlocker.isEmpty()) return serverBlocker;
        if (!allowed) return "action.read_only";
        if (!formed) return unloaded ? "diagnostic.unloaded" : "capture.invalid";
        if (!hasQuote) return "capture.no_rules";
        if (!recoverable) return "capture.ready";
        return missing ? "capture.missing" : "";
    }

    static Component recoveryHint(boolean evolution) {
        return text(evolution ? "capture.network_wait" : "capture.classic_wait");
    }

    static boolean millenniumBlocked(CompoundTag state) {
        return state.getBoolean("millenniumRequired") && !state.getBoolean("millenniumConnected");
    }

    @Nullable
    static Component millenniumHint(CompoundTag state) {
        if (millenniumBlocked(state)) return currentLimitHint("millennium");
        if (state.getBoolean("millenniumPartial")) {
            return text("recipe.millennium_partial", state.getInt("millenniumNextBonus"));
        }
        int bonus = state.getInt("millenniumBonus");
        return bonus > 0 ? text("recipe.millennium_bonus", bonus) : null;
    }

    @Nullable
    static Component currentLimitHint(String limit) {
        return switch (limit) {
            case "reserve" -> recoveryHint(true);
            case "catalyst" -> text("recipe.catalyst_mismatch");
            case "millennium" -> Component.translatable("gt_shanhai.star_lifter.evolution.limit.millennium");
            case "input", "output", "energy", "sequence", "budget", "capacity" ->
                    Component.translatable("gt_shanhai.star_lifter.evolution.limit",
                            Component.translatable("gt_shanhai.star_lifter.evolution.limit." + limit));
            default -> null;
        };
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(StarLifterTerminal.TEXT + key, args);
    }
}
