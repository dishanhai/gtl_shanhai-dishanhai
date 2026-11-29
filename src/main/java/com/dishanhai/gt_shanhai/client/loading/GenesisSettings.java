package com.dishanhai.gt_shanhai.client.loading;

import com.google.gson.JsonObject;
import java.util.Locale;

record GenesisSettings(Quality quality, boolean startupAnimation, boolean logoMorphing, boolean backgroundAnimation,
                       boolean spatialDistortion, boolean nebula, boolean stardust, boolean energyHighlight,
                       boolean mouseInteraction, boolean completionAnimation, boolean terminalInformation,
                       boolean detailedLoadingInformation, boolean adaptiveQuality, boolean reducedMotion,
                       boolean legacyStyle) {
    enum Quality { LOW, MEDIUM, HIGH, ULTRA, AUTO }

    static final GenesisSettings DEFAULT = read(new JsonObject(), Quality.AUTO);

    static GenesisSettings read(JsonObject json, Quality fallback) {
        Quality quality = fallback;
        if (json.has("quality") && json.get("quality").isJsonPrimitive()) {
            try {
                quality = Quality.valueOf(json.get("quality").getAsString().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                // Keep the previous quality when an unknown value is configured.
            }
        }
        return new GenesisSettings(quality, flag(json, "startupAnimation", true), flag(json, "logoMorphing", true),
                flag(json, "backgroundAnimation", true), flag(json, "spatialDistortion", true),
                flag(json, "nebulaEffect", true), flag(json, "stardustEffect", true),
                flag(json, "energyHighlight", true), flag(json, "mouseInteraction", true),
                flag(json, "completionAnimation", true), flag(json, "terminalInformation", true),
                flag(json, "detailedLoadingInformation", false), flag(json, "adaptiveQuality", true),
                flag(json, "reducedMotion", false), flag(json, "legacyStyle", false));
    }

    JsonObject write() {
        var json = new JsonObject();
        json.addProperty("quality", quality.name());
        json.addProperty("startupAnimation", startupAnimation);
        json.addProperty("logoMorphing", logoMorphing);
        json.addProperty("backgroundAnimation", backgroundAnimation);
        json.addProperty("spatialDistortion", spatialDistortion);
        json.addProperty("nebulaEffect", nebula);
        json.addProperty("stardustEffect", stardust);
        json.addProperty("energyHighlight", energyHighlight);
        json.addProperty("mouseInteraction", mouseInteraction);
        json.addProperty("completionAnimation", completionAnimation);
        json.addProperty("terminalInformation", terminalInformation);
        json.addProperty("detailedLoadingInformation", detailedLoadingInformation);
        json.addProperty("adaptiveQuality", adaptiveQuality);
        json.addProperty("reducedMotion", reducedMotion);
        json.addProperty("legacyStyle", legacyStyle);
        return json;
    }

    private static boolean flag(JsonObject json, String key, boolean fallback) {
        var value = json.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()
                ? value.getAsBoolean() : fallback;
    }
}
