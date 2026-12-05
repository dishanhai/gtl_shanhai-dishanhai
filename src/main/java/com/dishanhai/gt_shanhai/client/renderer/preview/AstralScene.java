// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

import java.io.IOException;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import static com.dishanhai.gt_shanhai.client.renderer.preview.AstralPalette.*;

/** Scene appearance only. Project eligibility, runtime telemetry and historical evidence live with their owners. */
public enum AstralScene {
    ORIGIN(ORIGIN_BLUE), UNION(CIVILIZATION_SILVER), CYCLE(ORIGIN_BLUE), INVERSE(INVERSE_VIOLET),
    BRIDGE(CIVILIZATION_SILVER), BOUNDARY(HORIZON_WHITE), UNITED(IMAGINARY_GOLD),
    IMAGINARY(INVERSE_VIOLET), HARVESTER(STELLAR_AMBER), HORIZON(HORIZON_WHITE),
    KNOWLEDGE(KNOWLEDGE_BLUE), OBSERVATORY(CIVILIZATION_SILVER), MEMORIAL(MEMORIAL_GOLD);

    private static final ResourceLocation RESOURCE = new ResourceLocation(GTDishanhaiMod.MOD_ID, "astral/scenes.json");
    private static final Profile DEFAULT = new Profile(0, -.23f, .54f, .30f, .40f, 0f);
    private static Map<AstralScene, Profile> profiles = Map.of();
    private final int light;

    AstralScene(int light) { this.light = light; }

    int light() { return light; }
    Profile profile() { return profiles.getOrDefault(this, DEFAULT); }

    static void reload(ResourceProvider resources) {
        Map<AstralScene, Profile> next = new EnumMap<>(AstralScene.class);
        try (var reader = resources.getResourceOrThrow(RESOURCE).openAsReader()) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (number(root, "version", 1, 1) != 1) throw new IllegalArgumentException("Unknown scene format");
            JsonObject entries = root.getAsJsonObject("scenes");
            for (AstralScene scene : values()) {
                JsonObject entry = entries.getAsJsonObject(scene.name().toLowerCase(Locale.ROOT));
                next.put(scene, new Profile(number(entry, "seed", 0, 100),
                        number(entry, "axis", -1, 1), number(entry, "latitude", .1f, .9f),
                        number(entry, "light", 0, 1), number(entry, "stars", 0, 1),
                        number(entry, "curvature", -1, 1)));
            }
            profiles = Map.copyOf(next);
        } catch (IOException | RuntimeException failure) {
            profiles = Map.of();
            GTDishanhaiMod.LOGGER.warn("Could not load {}; using the built-in astral scene defaults", RESOURCE, failure);
        }
    }

    private static float number(JsonObject source, String name, float min, float max) {
        if (source == null || !source.has(name) || !source.get(name).isJsonPrimitive()
                || !source.getAsJsonPrimitive(name).isNumber()) {
            throw new IllegalArgumentException("Missing astral parameter " + name);
        }
        float value = source.get(name).getAsFloat();
        if (!Float.isFinite(value) || value < min || value > max) {
            throw new IllegalArgumentException("Invalid astral parameter " + name);
        }
        return value;
    }

    record Profile(float seed, float axis, float latitude, float light, float stars, float curvature) {}
}
