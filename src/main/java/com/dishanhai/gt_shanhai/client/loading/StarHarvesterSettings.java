package com.dishanhai.gt_shanhai.client.loading;

import com.google.gson.JsonObject;

import java.util.Locale;

/** Loading settings are available before Forge client config and resource setup. */
public final class StarHarvesterSettings {
    public enum Theme { SHANHAI, STAR_HARVESTER }
    public enum Quality { LOW, MEDIUM, HIGH, ULTRA, ADAPTIVE }
    public enum Source { DEMO, LIVE }

    public enum Layer {
        SPACE, SURFACE, STRUCTURE, FIELD, TRANSPORT, REFRACTION, ENGINEERING, POST;

        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    public enum Control {
        BRIGHTNESS(25, 200, 100), TEMPERATURE(3500, 12000, 7800), RING_SPEED(0, 200, 100),
        RING_COUNT(1, 4, 4), HARVEST(0, 150, 100), MAGNETISM(0, 150, 85),
        NEBULA(0, 150, 70), BLOOM(0, 100, 38), PARALLAX(0, 100, 24), ORBIT(0, 100, 16),
        DISTANCE(235, 650, 340), FPS(10, 120, 36);

        public final int min, max, initial;
        Control(int min, int max, int initial) {
            this.min = min;
            this.max = max;
            this.initial = initial;
        }

        public String key() { return name().toLowerCase(Locale.ROOT); }
    }

    private static final Layer[] LAYERS = Layer.values();
    private static final Control[] CONTROLS = Control.values();
    private final int[] layers = new int[LAYERS.length];
    private final int[] values = new int[CONTROLS.length];
    public Theme theme = Theme.STAR_HARVESTER;
    public Quality quality = Quality.ADAPTIVE;
    public Source source = Source.DEMO;
    public boolean intro = true;
    public boolean camera = true;

    public StarHarvesterSettings() {
        for (Layer layer : LAYERS) layers[layer.ordinal()] = 4;
        for (Control control : CONTROLS) values[control.ordinal()] = control.initial;
    }

    public int layer(Layer layer) { return layers[layer.ordinal()]; }
    public StarHarvesterSettings copy() { return read(write()); }
    public int value(Control control) { return values[control.ordinal()]; }
    float ratio(Control control) { return value(control) * .01f; }
    public void setLayer(Layer layer, int value) { layers[layer.ordinal()] = Math.clamp(value, 0, 4); }
    public void set(Control control, int value) { values[control.ordinal()] = Math.clamp(value, control.min, control.max); }

    static StarHarvesterSettings read(JsonObject json) {
        var settings = new StarHarvesterSettings();
        settings.theme = option(json, "theme", Theme.STAR_HARVESTER);
        settings.quality = option(json, "quality", Quality.ADAPTIVE);
        settings.source = option(json, "source", Source.DEMO);
        settings.intro = flag(json, "intro");
        settings.camera = flag(json, "camera");
        JsonObject layers = section(json, "layers");
        for (Layer layer : LAYERS) settings.setLayer(layer, number(layers, layer.key(), 4));
        for (Control control : CONTROLS) settings.set(control, number(json, control.key(), control.initial));
        return settings;
    }

    JsonObject write() {
        JsonObject json = new JsonObject();
        json.addProperty("theme", theme.name());
        json.addProperty("quality", quality.name());
        json.addProperty("source", source.name());
        json.addProperty("intro", intro);
        json.addProperty("camera", camera);
        JsonObject layerOptions = new JsonObject();
        for (Layer layer : LAYERS) layerOptions.addProperty(layer.key(), layer(layer));
        json.add("layers", layerOptions);
        for (Control control : CONTROLS) json.addProperty(control.key(), value(control));
        return json;
    }

    static JsonObject section(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonObject() ? json.getAsJsonObject(key) : new JsonObject();
    }

    private static int number(JsonObject json, String key, int fallback) {
        try { return json.has(key) ? json.get(key).getAsInt() : fallback; }
        catch (IllegalStateException | NumberFormatException | UnsupportedOperationException e) { return fallback; }
    }

    private static boolean flag(JsonObject json, String key) {
        return !json.has(key) || !json.get(key).isJsonPrimitive() || !json.getAsJsonPrimitive(key).isBoolean()
                || json.get(key).getAsBoolean();
    }

    private static <E extends Enum<E>> E option(JsonObject json, String key, E fallback) {
        try { return json.has(key) ? Enum.valueOf(fallback.getDeclaringClass(), json.get(key).getAsString()) : fallback; }
        catch (IllegalStateException | IllegalArgumentException | UnsupportedOperationException e) { return fallback; }
    }
}
