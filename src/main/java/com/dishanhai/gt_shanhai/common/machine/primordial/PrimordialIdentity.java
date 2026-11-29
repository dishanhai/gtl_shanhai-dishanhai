package com.dishanhai.gt_shanhai.common.machine.primordial;

import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class PrimordialIdentity {
    public static final String TEXT = "gt_shanhai.primordial.engine.";
    public static final String ARCHIVE = "ITC-PRM-Ω-001";
    public static final ResourceLocation ENGINE = new ResourceLocation("gt_shanhai", "primordial_omega_engine");
    public static final int GOLD = 0xe2c58b, BRONZE = 0x967342, BLUE = 0x386ec8, WHITE = 0xe0f1ff;

    private static final Map<ResourceLocation, String> STRUCTURE = Map.ofEntries(
            part("gtceu", "bronze_machine_casing", "bronze_casing"),
            part("gtceu", "steam_machine_casing", "steam_casing"),
            part("gtceu", "bronze_pipe_casing", "pipe"),
            part("gtceu", "firebricks", "firebricks"),
            part("gtceu", "industrial_steam_casing", "industrial"),
            part("gtceu", "coke_oven_bricks", "coke"),
            part("gtceu", "bronze_brick_casing", "bronze_brick"),
            part("kubejs", "steam_assembly_block", "mount"),
            part("gt_shanhai", "maintenance_hatch", "maintenance"));

    private PrimordialIdentity() {}

    private static Map.Entry<ResourceLocation, String> part(String namespace, String path, String role) {
        return Map.entry(new ResourceLocation(namespace, path), role);
    }

    public static MutableComponent text(String key, Object... args) {
        return Component.translatable(TEXT + key, args);
    }

    public static Component designation() {
        return text("designation", ARCHIVE).withStyle(style -> style.withColor(GOLD));
    }

    public static Component affiliation() {
        return BrandRegistry.GROUP.label().copy().append(" · ").append(BrandRegistry.IMAGINATION.label())
                .append(" · ").append(text("institute")).withStyle(style -> style.withColor(BRONZE));
    }

    public static String roleKey(ResourceLocation id) {
        if (id == null) return null;
        String role = STRUCTURE.get(id);
        if (role != null) return TEXT + "part." + role;
        return isProjectDevice(id) && !ENGINE.equals(id) ? TEXT + "part." + id.getPath() : null;
    }

    public static boolean isProjectDevice(ResourceLocation id) {
        return id.getNamespace().equals("gt_shanhai")
                && (id.getPath().startsWith("primordial_") || id.getPath().equals("taixu_smelting_furnace"));
    }

    public static String state(boolean formed, boolean enabled, int running, int active, boolean blocked) {
        if (!formed) return "unformed";
        if (!enabled) return "paused";
        if (running > 0) return "running";
        return active > 0 || blocked ? "waiting" : "idle";
    }
}
