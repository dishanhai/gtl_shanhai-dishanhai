package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryStack;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL15.glBindBuffer;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30.GL_RGBA16F;

/** CIE blackbody chromaticity and photopic radiance, shared by the star and its receivers. */
final class StellarSpectrum {
    private static final String[] IDS = {"legacy", "red_dwarf", "yellow_dwarf", "white_main_sequence",
            "blue_giant", "red_supergiant", "blue_supergiant", "supermassive", "universal_source", "artificial"};
    private static final int SAMPLES = 256;
    private static final double MIN_K = 1500;
    private static final double LOG_RANGE = Math.log(80);
    private static final float[] BLACKBODY = readBlackbody();
    private static final Gson GSON = new Gson();
    private static final Profile[] DEFAULTS = readDefaults();
    private static Profile[] profiles = DEFAULTS;
    private static int texture;

    record Profile(float temperature, float displayGain, float temperatureRange, float[] convection, float[] limb,
                   float[] magnetism, float[] continuum, float[] lines) {
        private void validate() {
            if (!Float.isFinite(temperature) || (temperature != 0 && (temperature < MIN_K || temperature > 90000))
                    || !Float.isFinite(displayGain) || displayGain <= 0 || displayGain > 10
                    || !Float.isFinite(temperatureRange) || temperatureRange < 0 || temperatureRange > .5f) {
                throw new IllegalArgumentException("Invalid stellar temperature or radiance");
            }
            for (float[] field : new float[][]{convection, limb, magnetism, continuum, lines}) {
                if (field == null || field.length != 4) throw new IllegalArgumentException("Expected four stellar coefficients");
                for (float value : field) {
                    if (!Float.isFinite(value) || value < 0 || value > 64) {
                        throw new IllegalArgumentException("Invalid stellar coefficient");
                    }
                }
            }
        }

        Vector3f light() {
            var color = temperature == 0 ? new Vector3f(continuum[0], continuum[1], continuum[2])
                    : linearRgb(formationTemperature()).lerp(new Vector3f(continuum[0], continuum[1], continuum[2]), continuum[3]);
            return color.mul(1f / Math.max(.001f, Math.max(color.x, Math.max(color.y, color.z))));
        }

        void apply(ShaderInstance shader) {
            shader.setSampler("Blackbody", texture());
            shader.safeGetUniform("StellarThermal").set(temperature, displayGain, temperatureRange,
                    temperature == 0 ? 0 : sample(formationTemperature(), 3));
            set(shader, "StellarConvection", convection);
            set(shader, "StellarLimb", limb);
            set(shader, "StellarMagnetism", magnetism);
            set(shader, "StellarContinuum", continuum);
            set(shader, "StellarLines", lines);
        }

        private double formationTemperature() {
            return temperature * Math.pow(2, -limb[3]);
        }
    }

    private StellarSpectrum() {}

    static Profile profile(int spectrum, int tier) {
        int index = spectrum == 0 && tier >= 2 && tier <= 4 ? tier : spectrum;
        return profiles[Math.clamp(index, 0, IDS.length - 1)];
    }

    static Profile mix(float[] weights) {
        float naturalWeight = 0, naturalLogTemperature = 0, gain = 0, range = 0;
        for (int i = 0; i < profiles.length; i++) {
            if (weights[i] >= 1) return profiles[i];
            var profile = profiles[i];
            float weight = weights[i];
            if (profile.temperature() > 0 && weight > 0) {
                naturalWeight += weight;
                naturalLogTemperature += weight * (float) Math.log(profile.temperature());
            }
            gain += weight * profile.displayGain();
            range += weight * profile.temperatureRange();
        }
        return new Profile(naturalWeight == 0 ? 0 : (float) Math.exp(naturalLogTemperature / naturalWeight), gain, range,
                mix(weights, Profile::convection, 4), mix(weights, Profile::limb, 4),
                mix(weights, Profile::magnetism, 4), mix(weights, Profile::continuum, 4), mix(weights, Profile::lines, 4));
    }

    private static float[] mix(float[] weights, java.util.function.Function<Profile, float[]> coefficients, int length) {
        var values = new float[length];
        for (int i = 0; i < weights.length; i++) {
            if (weights[i] <= 0) continue;
            var source = coefficients.apply(profiles[i]);
            for (int j = 0; j < values.length; j++) values[j] += weights[i] * source[j];
        }
        return values;
    }

    static float compressedRadiance(float[] weights) {
        // Display adjustment grows logarithmically with the physical outward flux.
        float gain = 0;
        for (int i = 0; i < weights.length; i++) {
            if (weights[i] <= 0) continue;
            float temperature = profiles[i].temperature;
            gain += weights[i] * (temperature == 0 ? 1.3f
                    : (float) Math.clamp(1 + .44 * Math.log(temperature / 5772.0), .54, 1.68));
        }
        return gain;
    }

    static Vector3f xyz(double kelvin) {
        float luminance = (float) Math.pow(2, sample(kelvin, 3));
        return new Vector3f(sample(kelvin, 0), 1, sample(kelvin, 2)).mul(luminance);
    }

    static Vector3f linearRgb(double kelvin) {
        float x = sample(kelvin, 0), z = sample(kelvin, 2);
        return new Vector3f(Math.max(0, 3.2404542f * x - 1.5371385f - .4985314f * z),
                Math.max(0, -.9692660f * x + 1.8760108f + .0415560f * z),
                Math.max(0, .0556434f * x - .2040259f + 1.0572252f * z));
    }

    static int displayColor(int spectrum, int tier) {
        var light = profile(spectrum, tier).light();
        return srgb8(light.x) << 16 | srgb8(light.y) << 8 | srgb8(light.z);
    }

    private static int srgb8(float value) {
        return Math.round(255 * (value <= .0031308f ? 12.92f * value : 1.055f * (float) Math.pow(value, 1.0 / 2.4) - .055f));
    }

    private static float sample(double temperature, int channel) {
        double index = Math.clamp(Math.log(temperature / MIN_K) / LOG_RANGE, 0, 1) * (SAMPLES - 1);
        int from = Math.min((int) index, SAMPLES - 2);
        float a = BLACKBODY[from * 4 + channel], b = BLACKBODY[(from + 1) * 4 + channel];
        return (float) (a + (b - a) * (index - from));
    }

    static void reload(ResourceProvider resources) {
        var id = new ResourceLocation(GTDishanhaiMod.MOD_ID, "shaders/stellar_profiles.json");
        try (var reader = resources.getResourceOrThrow(id).openAsReader()) {
            profiles = readProfiles(reader, DEFAULTS);
        } catch (IOException | RuntimeException e) {
            profiles = DEFAULTS;
            GTDishanhaiMod.LOGGER.warn("Invalid stellar profiles at {}", id, e);
        }
    }

    private static Profile[] readDefaults() {
        try (var reader = builtin("stellar_profiles.json")) {
            return readProfiles(reader, null);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read built-in stellar profiles", e);
        }
    }

    private static Profile[] readProfiles(BufferedReader reader, Profile[] defaults) {
        var json = GSON.fromJson(reader, JsonObject.class);
        var loaded = new Profile[IDS.length];
        for (int i = 0; i < IDS.length; i++) {
            loaded[i] = defaults != null && !json.has(IDS[i]) ? defaults[i] : GSON.fromJson(json.get(IDS[i]), Profile.class);
            loaded[i].validate();
        }
        return loaded;
    }

    private static float[] readBlackbody() {
        try (var reader = builtin("stellar_blackbody.csv")) {
            var lines = reader.lines().filter(line -> !line.startsWith("#")).toList();
            if (lines.size() != SAMPLES) throw new IllegalStateException("Unexpected blackbody table size");
            var result = new float[SAMPLES * 4];
            for (int i = 0; i < SAMPLES; i++) {
                String[] columns = lines.get(i).split(",");
                for (int j = 0; j < 4; j++) result[i * 4 + j] = Float.parseFloat(columns[j]);
            }
            return result;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read built-in blackbody table", e);
        }
    }

    private static BufferedReader builtin(String name) {
        return new BufferedReader(new InputStreamReader(Objects.requireNonNull(StellarSpectrum.class.getResourceAsStream(
                "/assets/gt_shanhai/shaders/" + name)), StandardCharsets.UTF_8));
    }

    private static void set(ShaderInstance shader, String name, float[] value) {
        shader.safeGetUniform(name).set(value[0], value[1], value[2], value[3]);
    }

    private static int texture() {
        if (texture != 0) return texture;
        int previousTexture = glGetInteger(GL_TEXTURE_BINDING_2D);
        int unpackBuffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int[] unpackParameters = {GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_PIXELS,
                GL_UNPACK_SKIP_ROWS, GL_UNPACK_SWAP_BYTES};
        int[] previousUnpack = new int[unpackParameters.length];
        for (int i = 0; i < unpackParameters.length; i++) previousUnpack[i] = glGetInteger(unpackParameters[i]);
        int uploaded = GlStateManager._genTexture();
        try (var stack = MemoryStack.stackPush()) {
            GlStateManager._bindTexture(uploaded);
            // Animated atlas uploads leave offsets for a different image.
            if (unpackBuffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            for (int i = 0; i < unpackParameters.length; i++) glPixelStorei(unpackParameters[i], i == 0 ? Float.BYTES : 0);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, SAMPLES, 1, 0, GL_RGBA, GL_FLOAT, stack.floats(BLACKBODY));
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            texture = uploaded;
        } finally {
            if (texture == 0) GlStateManager._deleteTexture(uploaded);
            for (int i = 0; i < unpackParameters.length; i++) glPixelStorei(unpackParameters[i], previousUnpack[i]);
            if (unpackBuffer != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpackBuffer);
            GlStateManager._bindTexture(previousTexture);
        }
        return texture;
    }

    static void release() {
        if (texture != 0) GlStateManager._deleteTexture(texture);
        texture = 0;
    }
}
