package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/** Client resource-pack data. Radii are in photosphere units unless explicitly marked as model units. */
record CoronaProfile(Morphology primaryMorphology, Set<Morphology> secondaryMorphologies, float[] morphologyWeights,
                     float[] parameters, float[] spectralProfile, LodPolicy lodPolicy) {
    enum Morphology {
        DIFFUSE, COMPACT, FILAMENTARY, CLUMPED, CORONAL_LOOP, HELMET_STREAMER, POLAR_PLUME, CORONAL_HOLE,
        RADIAL_WIND, SPIRAL_WIND, WIND_SHOCK, ERUPTIVE, PULSATING, MAGNETIC_CONFINEMENT, ENGINEERED, ORIGIN_PHASE
    }

    // Ordered in vec4 groups matching the volume shader.
    enum Parameter {
        INNER_RADIUS(1, 1.10f), OUTER_RADIUS(1.03f, 3), DENSITY_SCALE(0, 24), DENSITY_FALLOFF(.1f, 24),
        OPTICAL_DEPTH(0, 3), ELECTRON_DENSITY(0, 16), CORONA_TEMPERATURE(1000, 5e7f), EMISSION_INTENSITY(0, 24),
        SCATTERING_INTENSITY(0, 16), MAGNETIC_STRENGTH(0, 4), MAGNETIC_COMPLEXITY(0, 1), OPEN_FIELD_RATIO(0, 1),
        LOOP_DENSITY(0, 1), LOOP_HEIGHT(.035f, 1.2f), STREAMER_COUNT(1, 12), PLUME_DENSITY(0, 4),
        WIND_VELOCITY(0, 8), TURBULENCE_STRENGTH(0, 2), ASYMMETRY(0, 1), CLUMP_DENSITY(0, 4),
        SHOCK_INTENSITY(0, 6), PULSE_AMPLITUDE(0, .85f), FLARE_FREQUENCY(0, 1), ERUPTION_PROBABILITY(0, 1),
        CONFINEMENT_STRENGTH(0, 4), TEMPORAL_SCALE(.02f, 4), MAX_DISPLAY_THICKNESS(.025f, 2), IONIZATION_BIAS(-1, 1),
        BASE_REACH(.05f, 1), PLUME_REACH(.05f, 1), LOOP_REACH(.05f, 1), PROMINENCE_REACH(.05f, 1),
        WIND_REACH(.05f, 1), ERUPTION_REACH(.05f, 1), MAGNETIC_TILT(-1, 1), FLUX_TWIST(-2, 2),
        ORIGIN_BOUNDARY(0, 3), ORIGIN_RADIATION(0, 3), ORIGIN_MAGNETIC(0, 3), ORIGIN_TRANSPORT(0, 3),
        ORIGIN_COUPLING(0, 3), ORIGIN_DECAY(0, 3), DIPOLE_WEIGHT(0, 2), QUADRUPOLE_WEIGHT(0, 2);

        private final float min;
        private final float max;

        Parameter(float min, float max) { this.min = min; this.max = max; }

        String key() {
            var parts = name().toLowerCase(Locale.ROOT).split("_");
            var key = new StringBuilder(parts[0]);
            for (int i = 1; i < parts.length; i++) {
                key.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
            }
            return key.toString();
        }
    }

    record LodPolicy(int farSamples, int middleSamples, int nearSamples, int captureSamples,
                     float farPixels, float nearPixels) {}

    private static final String ASSET = "shaders/corona_profiles.json";
    private static final Morphology[] MORPHOLOGIES = Morphology.values();
    private static final Parameter[] PARAMETERS = Parameter.values();
    private static final CoronaProfile[] DEFAULTS = defaults();
    private static CoronaProfile[] profiles = DEFAULTS;

    float value(Parameter parameter) { return parameters[parameter.ordinal()]; }

    static float outerRadius(float[] stageWeights, float radius, float thicknessScale) {
        float thickness = 0;
        float cap = 0;
        for (int i = 0; i < stageWeights.length; i++) {
            thickness += stageWeights[i] * (profiles[i].value(Parameter.OUTER_RADIUS) - 1);
            cap += stageWeights[i] * profiles[i].value(Parameter.MAX_DISPLAY_THICKNESS);
        }
        return radius + Math.min(cap, thickness * thicknessScale * radius);
    }

    static float[] motion(float[] stageWeights, double ticks) {
        var motion = new float[4];
        for (int i = 0; i < stageWeights.length; i++) {
            float weight = stageWeights[i];
            if (weight <= 0) continue;
            var profile = profiles[i];
            double rate = profile.value(Parameter.TEMPORAL_SCALE);
            double phase = StarLifterEffects.plasmaPhase(ticks * rate);
            double transport = StarLifterEffects.plasmaPhase(ticks * rate * (.7 + .72 * profile.value(Parameter.WIND_VELOCITY)));
            motion[0] += weight * (float) Math.cos(phase);
            motion[1] += weight * (float) Math.sin(phase);
            motion[2] += weight * (float) Math.cos(transport);
            motion[3] += weight * (float) Math.sin(transport);
        }
        return motion;
    }

    static CoronaProfile mix(float[] stageWeights) {
        var weights = new float[MORPHOLOGIES.length];
        var parameters = new float[PARAMETERS.length];
        var spectrum = new float[12];
        float far = 0, middle = 0, near = 0, capture = 0, farPixels = 0, nearPixels = 0;
        for (int i = 0; i < stageWeights.length; i++) {
            float weight = stageWeights[i];
            if (weight <= 0) continue;
            var profile = profiles[i];
            if (weight == 1) return profile;
            blend(weights, profile.morphologyWeights, weight);
            blend(parameters, profile.parameters, weight);
            blend(spectrum, profile.spectralProfile, weight);
            var lod = profile.lodPolicy;
            far += weight * lod.farSamples;
            middle += weight * lod.middleSamples;
            near += weight * lod.nearSamples;
            capture += weight * lod.captureSamples;
            farPixels += weight * lod.farPixels;
            nearPixels += weight * lod.nearPixels;
        }
        Morphology main = MORPHOLOGIES[0];
        for (var morphology : MORPHOLOGIES) {
            if (weights[morphology.ordinal()] > weights[main.ordinal()]) main = morphology;
        }
        var others = EnumSet.noneOf(Morphology.class);
        for (var morphology : MORPHOLOGIES) {
            if (morphology != main && weights[morphology.ordinal()] > 0) others.add(morphology);
        }
        return new CoronaProfile(main, Set.copyOf(others), weights, parameters, spectrum,
                new LodPolicy(Math.round(far), Math.round(middle), Math.round(near), Math.round(capture), farPixels, nearPixels));
    }

    private static void blend(float[] result, float[] source, float weight) {
        for (int i = 0; i < result.length; i++) result[i] += source[i] * weight;
    }

    static void reload(ResourceProvider provider) {
        var id = new ResourceLocation(GTDishanhaiMod.MOD_ID, ASSET);
        try (var reader = provider.getResourceOrThrow(id).openAsReader()) {
            profiles = read(reader, DEFAULTS);
        } catch (IOException | RuntimeException failure) {
            profiles = DEFAULTS;
            GTDishanhaiMod.LOGGER.warn("Invalid stellar corona profiles at {}", id, failure);
        }
    }

    private static CoronaProfile[] defaults() {
        try (var reader = new InputStreamReader(CoronaProfile.class.getResourceAsStream("/assets/gt_shanhai/" + ASSET),
                StandardCharsets.UTF_8)) {
            return read(reader, null);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot read built-in stellar corona profiles", failure);
        }
    }

    static CoronaProfile[] read(Reader reader, CoronaProfile[] fallback) {
        var root = JsonParser.parseReader(reader).getAsJsonObject();
        var stages = StellarRadiusController.PROFILE_IDS;
        var result = new CoronaProfile[stages.size()];
        for (int i = 0; i < result.length; i++) {
            var row = root.getAsJsonObject(stages.get(i));
            result[i] = row == null && fallback != null ? fallback[i] : read(row);
        }
        return result;
    }

    private static CoronaProfile read(JsonObject row) {
        var primary = Morphology.valueOf(row.get("primaryMorphology").getAsString());
        var secondary = EnumSet.noneOf(Morphology.class);
        row.getAsJsonArray("secondaryMorphologies").forEach(value -> secondary.add(Morphology.valueOf(value.getAsString())));
        if (secondary.contains(primary)) throw new IllegalArgumentException("Duplicate primary corona morphology");
        var weights = new float[MORPHOLOGIES.length];
        var weightsData = row.getAsJsonObject("morphologyWeights");
        var active = EnumSet.copyOf(secondary);
        active.add(primary);
        for (var entry : weightsData.entrySet()) {
            var morphology = Morphology.valueOf(entry.getKey());
            if (!active.contains(morphology)) throw new IllegalArgumentException("Undeclared corona morphology " + morphology);
        }
        float total = 0;
        for (var morphology : active) {
            float weight = number(weightsData, morphology.name(), .0001f, 100);
            weights[morphology.ordinal()] = weight;
            total += weight;
        }
        for (int i = 0; i < weights.length; i++) weights[i] /= total;
        var parameters = new float[PARAMETERS.length];
        for (var parameter : PARAMETERS) parameters[parameter.ordinal()] = number(row, parameter.key(), parameter.min, parameter.max);
        if (parameters[0] >= parameters[1]) throw new IllegalArgumentException("Corona inner radius must be inside the outer radius");
        var spectral = row.getAsJsonObject("spectralProfile");
        float[] spectrum = new float[12];
        color(spectral, "scatteredVisible", spectrum, 0);
        color(spectral, "visibleLines", spectrum, 4);
        color(spectral, "highEnergyFalseColor", spectrum, 8);
        spectrum[3] = number(spectral, "anisotropy", 0, .85f);
        spectrum[7] = number(spectral, "lineStrength", 0, 3);
        spectrum[11] = number(spectral, "falseColorFraction", 0, 1);
        var lod = row.getAsJsonObject("lodPolicy");
        var policy = new LodPolicy((int) number(lod, "farSamples", 2, 4), (int) number(lod, "middleSamples", 5, 16),
                (int) number(lod, "nearSamples", 10, 32), (int) number(lod, "captureSamples", 18, 48),
                number(lod, "farPixels", 8, 200), number(lod, "nearPixels", 60, 1200));
        if (policy.nearSamples < policy.middleSamples || policy.captureSamples < policy.nearSamples
                || policy.nearPixels <= policy.farPixels) throw new IllegalArgumentException("Invalid corona LOD order");
        return new CoronaProfile(primary, Set.copyOf(secondary), weights, parameters, spectrum, policy);
    }

    private static void color(JsonObject row, String key, float[] result, int offset) {
        var color = row.getAsJsonArray(key);
        if (color.size() != 3) throw new IllegalArgumentException("Expected RGB for " + key);
        for (int i = 0; i < 3; i++) result[offset + i] = checked(color.get(i).getAsFloat(), key, 0, 2);
    }

    private static float number(JsonObject row, String key, float min, float max) {
        return checked(row.get(key).getAsFloat(), key, min, max);
    }

    private static float checked(float value, String key, float min, float max) {
        if (!Float.isFinite(value) || value < min || value > max) throw new IllegalArgumentException("Invalid corona field " + key);
        return value;
    }
}
