// Author: dishanhai
package com.dishanhai.gt_shanhai.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class OrbitalClientConfig {
    public enum VolumeQuality {
        ULTRA(0), VERY_HIGH(0), HIGH(1), MEDIUM(2), LOW(3), VERY_LOW(4);

        public final int detail;

        VolumeQuality(int detail) { this.detail = detail; }
    }

    public enum Quality {
        OFF(VolumeQuality.VERY_LOW), VERY_LOW(VolumeQuality.VERY_LOW), LOW(VolumeQuality.LOW),
        MEDIUM(VolumeQuality.MEDIUM), HIGH(VolumeQuality.HIGH), VERY_HIGH(VolumeQuality.VERY_HIGH),
        ADAPTIVE(VolumeQuality.HIGH), OFFSCREEN(VolumeQuality.VERY_HIGH), ULTRA(VolumeQuality.ULTRA),
        CUSTOM(VolumeQuality.MEDIUM);

        public final int detail;
        private final Budget budget;

        Quality(VolumeQuality volume) {
            detail = volume.detail;
            budget = new Budget(detail, detail, volume, Integer.MAX_VALUE).withCosmic(CosmicQuality.forDetail(detail));
        }
    }

    public record CosmicQuality(float galaxyTypes, boolean nebulaCompanions, float nebulaLayers,
                                float energeticDetail, boolean specialPhenomena, int stellarClusterDetail,
                                float parallax, float boundary, float lens, boolean events, float color) {
        public static final CosmicQuality DEFAULT = new CosmicQuality(1, true, 1, 1, true, 0, 1, 1, 1, true, 1);

        private static CosmicQuality forDetail(int detail) {
            return switch (detail) {
                case 3 -> new CosmicQuality(.76f, false, .74f, .70f, true, 1, .78f, .82f, .67f, true, 1);
                case 4 -> new CosmicQuality(.55f, false, .48f, .43f, false, 3, .46f, .58f, .40f, false, 1);
                default -> DEFAULT;
            };
        }
    }

    public record Budget(int geometryDetail, int flowDetail, VolumeQuality volume, int visibleDistance,
                         int universeDetail, int webDetail, int galaxyDensity, int galaxyInterior,
                         int ringDetail, int shellDetail, int nodeDetail,
                         int matterFlowDetail, int dataFlowDetail, int particleBudget, int lodBias,
                         boolean enhancedPostProcessing, CosmicQuality cosmic, int nebulaSampling) {
        public Budget(int geometryDetail, int flowDetail, VolumeQuality volume, int visibleDistance,
                      int universeDetail, int webDetail, int galaxyDensity, int galaxyInterior,
                      int ringDetail, int shellDetail, int nodeDetail, int matterFlowDetail,
                      int dataFlowDetail, int particleBudget, int lodBias, boolean enhancedPostProcessing) {
            this(geometryDetail, flowDetail, volume, visibleDistance, universeDetail, webDetail, galaxyDensity,
                    galaxyInterior, ringDetail, shellDetail, nodeDetail, matterFlowDetail, dataFlowDetail,
                    particleBudget, lodBias, enhancedPostProcessing, CosmicQuality.DEFAULT, volume.detail);
        }

        public Budget(int geometryDetail, int flowDetail, VolumeQuality volume, int visibleDistance) {
            this(geometryDetail, flowDetail, volume, visibleDistance,
                    geometryDetail, geometryDetail, 0, geometryDetail, geometryDetail, geometryDetail,
                    geometryDetail, flowDetail, flowDetail, 0, 0, true);
        }

        public Budget withCosmic(CosmicQuality quality) {
            return new Budget(geometryDetail, flowDetail, volume, visibleDistance, universeDetail, webDetail,
                    galaxyDensity, galaxyInterior, ringDetail, shellDetail, nodeDetail, matterFlowDetail,
                    dataFlowDetail, particleBudget, lodBias, enhancedPostProcessing, quality, nebulaSampling);
        }
    }

    public record WorldResolution(boolean enabled, double minimumScale, double maximumScale, int targetFps) {}

    private static final int SITE_DISTANCE = 416;
    private static final int INHERIT = -1;
    public static final int MAX_ADAPTIVE_PRESSURE = 6;
    private static final Budget[] ADAPTIVE_BUDGETS = adaptiveBudgets();
    private static final WorldResolution NATIVE_RESOLUTION = new WorldResolution(false, .60, 1, 60);

    public enum MechanicalView { NORMAL, SOLID, ALBEDO, NORMALS, DEPTH, WIREFRAME }

    public static final ForgeConfigSpec SPEC;
    private static final ForgeConfigSpec.EnumValue<Quality> QUALITY;
    private static final ForgeConfigSpec.EnumValue<MechanicalView> MECHANICAL_VIEW;
    private static final ForgeConfigSpec.IntValue GEOMETRY_LOD, FLOW_DETAIL, VISIBLE_DISTANCE;
    private static final ForgeConfigSpec.IntValue UNIVERSE_DETAIL, WEB_DETAIL, GALAXY_DENSITY, GALAXY_INTERIOR;
    private static final ForgeConfigSpec.IntValue RING_DETAIL, SHELL_DETAIL, NODE_DETAIL;
    private static final ForgeConfigSpec.IntValue MATTER_FLOW_DETAIL, DATA_FLOW_DETAIL, PARTICLE_BUDGET, LOD_BIAS;
    private static final ForgeConfigSpec.EnumValue<VolumeQuality> VOLUME_QUALITY;
    private static final ForgeConfigSpec.IntValue NEBULA_SAMPLING, STELLAR_CLUSTER_DETAIL;
    private static final ForgeConfigSpec.IntValue PRIMORDIAL_SAMPLING;
    private static final ForgeConfigSpec.BooleanValue NEBULA_COMPANIONS, SPECIAL_PHENOMENA, COSMIC_EVENTS;
    private static final ForgeConfigSpec.DoubleValue GALAXY_TYPES, NEBULA_LAYERS, ENERGETIC_DETAIL,
            PARALLAX_QUALITY, BOUNDARY_QUALITY, LENS_QUALITY, COSMIC_COLOR;
    private static final ForgeConfigSpec.BooleanValue STARTUP_MOTION;
    private static final ForgeConfigSpec.BooleanValue HDR, BLOOM;
    private static final ForgeConfigSpec.BooleanValue KINETIC, FIELDS, CORE_HOLOGRAM;
    private static final ForgeConfigSpec.DoubleValue CORE_HOLOGRAM_OPACITY;
    private static final double POCKET_REFRACTION_DEFAULT = .65, GALACTIC_LENS_DEFAULT = .38;
    private static final ForgeConfigSpec.BooleanValue FIRST_SOLUTION_MUSIC;
    private static final ForgeConfigSpec.DoubleValue AUDIO, POCKET_REFRACTION, GALACTIC_LENS;
    private static final ForgeConfigSpec.BooleanValue DYNAMIC_RESOLUTION;
    private static final ForgeConfigSpec.DoubleValue MINIMUM_SCALE, MAXIMUM_SCALE;
    private static final ForgeConfigSpec.IntValue TARGET_FPS;

    static {
        var builder = new ForgeConfigSpec.Builder();
        QUALITY = builder.defineEnum("quality", Quality.MEDIUM);
        STARTUP_MOTION = builder.define("startupMotion", true);
        HDR = builder.define("hdr", false);
        BLOOM = builder.define("bloom", false);
        PRIMORDIAL_SAMPLING = builder.defineInRange("primordialSampling", INHERIT, INHERIT, 4);
        POCKET_REFRACTION = builder.defineInRange("pocketRefraction", POCKET_REFRACTION_DEFAULT, 0, 1);
        GALACTIC_LENS = builder.defineInRange("galacticLens", GALACTIC_LENS_DEFAULT, 0, 1);
        KINETIC = builder.define("kineticAssemblies", true);
        FIELDS = builder.define("energyFields", true);
        CORE_HOLOGRAM = builder.comment("Local blueprint projection on the optional Rift hall fixtures.")
                .define("coreHologram", true);
        CORE_HOLOGRAM_OPACITY = builder.comment("Opacity of the Rift blueprint projection, independent of HDR.")
                .defineInRange("coreHologramOpacity", .85, 0, 1);
        MECHANICAL_VIEW = builder.defineEnum("mechanicalView", MechanicalView.NORMAL);
        AUDIO = builder.defineInRange("spatialAudio", .65, 0, 1);
        FIRST_SOLUTION_MUSIC = builder.comment("Play the original short score when a nearby site settles its first sample while you are present. Uses the Music volume; no catch-up on login.").define("firstSolutionMusic", true);
        builder.push("custom");
        GEOMETRY_LOD = builder.comment("Default mechanical mesh LOD and stellar detail. 0 is finest, 2 is coarsest.")
                .defineInRange("geometryLod", 1, 0, 2);
        VOLUME_QUALITY = builder.comment("Capture and pocket-universe volume samples.")
                .defineEnum("volumeQuality", VolumeQuality.MEDIUM);
        FLOW_DETAIL = builder.comment("Default matter and data flow detail. 0 is finest, 4 is coarsest.")
                .defineInRange("flowDetail", 2, 0, 4);
        VISIBLE_DISTANCE = builder.comment("Draw distance in blocks from each effect's bounds, up to server tracking range.")
                .defineInRange("visibleDistance", SITE_DISTANCE, 64, SITE_DISTANCE);
        UNIVERSE_DETAIL = detail(builder, "universeDetail", "Background stellar layers.");
        WEB_DETAIL = detail(builder, "webDetail", "Cosmic filament and cluster detail.");
        GALAXY_DENSITY = detail(builder, "galaxyDensity", "Visible galaxy population. Inherited keeps the full density.");
        GALAXY_INTERIOR = detail(builder, "galaxyInterior", "Internal galaxy sampling and stellar detail.");
        RING_DETAIL = detail(builder, "ringDetail", "Moving mechanical ring geometry.");
        SHELL_DETAIL = detail(builder, "shellDetail", "Dyson shell geometry and its field.");
        NODE_DETAIL = detail(builder, "nodeDetail", "Dyson node geometry and secondary motion.");
        MATTER_FLOW_DETAIL = detail(builder, "matterFlowDetail", "Matter extraction and transport effects.");
        DATA_FLOW_DETAIL = detail(builder, "dataFlowDetail", "Computation network and data effects.");
        PARTICLE_BUDGET = detail(builder, "particleBudget", "Matter extraction particles per installation. Inherited keeps the full budget.");
        LOD_BIAS = builder.comment("Projected detail bias. Negative values retain detail farther away.")
                .defineInRange("lodBias", 0, -2, 2);
        builder.push("cosmic");
        GALAXY_TYPES = cosmicDetail(builder, "galaxyTypeDetail", "Resolved arms, bars, rings and galaxy dust structure.");
        NEBULA_COMPANIONS = builder.comment("Additional nebulae around the site's primary gas environments.")
                .define("nebulaCompanions", true);
        NEBULA_SAMPLING = detail(builder, "nebulaSampling", "Pocket volume sampling. Inherits volumeQuality by default.");
        NEBULA_LAYERS = cosmicDetail(builder, "nebulaLayers", "Internal folds and filaments in nebulae.");
        ENERGETIC_DETAIL = cosmicDetail(builder, "energeticDetail", "Resolved sampling of accretion, jets and remnants.");
        SPECIAL_PHENOMENA = builder.comment("Secondary images, active jets and the finer parts of tidal encounters.")
                .define("specialPhenomena", true);
        STELLAR_CLUSTER_DETAIL = builder.comment("Resolved stellar cluster members. 0 is finest, 4 is coarsest.")
                .defineInRange("stellarClusterDetail", 0, 0, 4);
        PARALLAX_QUALITY = cosmicDetail(builder, "parallaxQuality", "Fine structure of the finite deep-space layers.");
        BOUNDARY_QUALITY = cosmicDetail(builder, "boundaryQuality", "Subtle scattering at the pocket boundary.");
        LENS_QUALITY = cosmicDetail(builder, "lensQuality", "Screen-space sampling near compact gravity wells.");
        COSMIC_EVENTS = builder.comment("Low-frequency visual events hosted by existing structures.")
                .define("events", true);
        COSMIC_COLOR = builder.comment("Chromatic contribution of local gas and stellar material.")
                .defineInRange("colorStrength", 1.0, .65, 1.25);
        builder.pop();
        builder.pop();
        builder.push("dynamicResolution");
        DYNAMIC_RESOLUTION = builder.comment("Scale the 3D world on supported graphics pipelines. The HUD remains at window resolution.")
                .define("enabled", NATIVE_RESOLUTION.enabled());
        MINIMUM_SCALE = builder.defineInRange("minimumScale", NATIVE_RESOLUTION.minimumScale(), .50, 1.0);
        MAXIMUM_SCALE = builder.comment("Use equal minimum and maximum values for a fixed scale.")
                .defineInRange("maximumScale", NATIVE_RESOLUTION.maximumScale(), .50, 1.0);
        TARGET_FPS = builder.comment("Target frame rate. Capped by the active display and game frame limiter.")
                .defineInRange("targetFps", NATIVE_RESOLUTION.targetFps(), 30, 240);
        builder.pop();
        SPEC = builder.build();
    }

    private OrbitalClientConfig() {}

    private static ForgeConfigSpec.IntValue detail(ForgeConfigSpec.Builder builder, String key, String comment) {
        return builder.comment(comment, "-1 inherits the grouped setting. 0 is finest, 4 is coarsest.")
                .defineInRange(key, INHERIT, INHERIT, 4);
    }

    private static int detail(ForgeConfigSpec.IntValue option, int inherited) {
        int value = option.get();
        return value == INHERIT ? inherited : value;
    }

    private static ForgeConfigSpec.DoubleValue cosmicDetail(ForgeConfigSpec.Builder builder, String key, String description) {
        return builder.comment(description).defineInRange(key, 1.0, .35, 1.0);
    }

    private static Budget customBudget() {
        int geometry = GEOMETRY_LOD.get() * 2;
        int flow = FLOW_DETAIL.get();
        var volume = VOLUME_QUALITY.get();
        var cosmic = new CosmicQuality(GALAXY_TYPES.get().floatValue(), NEBULA_COMPANIONS.get(),
                NEBULA_LAYERS.get().floatValue(), ENERGETIC_DETAIL.get().floatValue(), SPECIAL_PHENOMENA.get(),
                STELLAR_CLUSTER_DETAIL.get(), PARALLAX_QUALITY.get().floatValue(), BOUNDARY_QUALITY.get().floatValue(),
                LENS_QUALITY.get().floatValue(), COSMIC_EVENTS.get(), COSMIC_COLOR.get().floatValue());
        return new Budget(geometry, flow, volume, VISIBLE_DISTANCE.get(),
                detail(UNIVERSE_DETAIL, geometry), detail(WEB_DETAIL, geometry), detail(GALAXY_DENSITY, 0),
                detail(GALAXY_INTERIOR, geometry), detail(RING_DETAIL, geometry), detail(SHELL_DETAIL, geometry),
                detail(NODE_DETAIL, geometry), detail(MATTER_FLOW_DETAIL, flow), detail(DATA_FLOW_DETAIL, flow),
                detail(PARTICLE_BUDGET, 0), LOD_BIAS.get(), true, cosmic, detail(NEBULA_SAMPLING, volume.detail));
    }

    private static Budget[] adaptiveBudgets() {
        Budget[] budgets = new Budget[MAX_ADAPTIVE_PRESSURE + 1];
        for (int pressure = 0; pressure < budgets.length; pressure++) {
            budgets[pressure] = new Budget(1, 1, pressure < 3 ? VolumeQuality.HIGH : VolumeQuality.LOW,
                    Integer.MAX_VALUE, 1, 1, 0, pressure < 2 ? 1 : 3,
                    1, 1, pressure < 5 ? 1 : 3, 1, pressure < 4 ? 1 : 3, pressure < 1 ? 0 : 2, 0,
                    pressure < MAX_ADAPTIVE_PRESSURE).withCosmic(pressure < 3 ? CosmicQuality.DEFAULT
                    : new CosmicQuality(.78f, true, .72f, .67f, true, 1, .76f, .82f, .64f, true, 1));
        }
        return budgets;
    }

    public static Quality quality() { return SPEC.isLoaded() ? QUALITY.get() : Quality.MEDIUM; }

    public static Budget budget(Quality quality, int adaptiveStep) {
        return switch (quality) {
            case ADAPTIVE -> ADAPTIVE_BUDGETS[adaptiveStep];
            case CUSTOM -> SPEC.isLoaded() ? customBudget() : Quality.MEDIUM.budget;
            default -> quality.budget;
        };
    }

    public static WorldResolution worldResolution() {
        if (!SPEC.isLoaded() || !DYNAMIC_RESOLUTION.get()) return NATIVE_RESOLUTION;
        double maximum = MAXIMUM_SCALE.get();
        return new WorldResolution(true, Math.min(MINIMUM_SCALE.get(), maximum), maximum, TARGET_FPS.get());
    }

    public static boolean startupMotion() { return !SPEC.isLoaded() || STARTUP_MOTION.get(); }
    public static boolean hdr() { return SPEC.isLoaded() && HDR.get(); }
    public static boolean bloom() { return SPEC.isLoaded() && BLOOM.get(); }
    public static int primordialDetail(int projected) {
        int setting = SPEC.isLoaded() ? PRIMORDIAL_SAMPLING.get() : INHERIT;
        return setting == INHERIT ? INHERIT : Math.max(projected, setting);
    }
    public static float pocketRefraction() { return (float) (SPEC.isLoaded() ? POCKET_REFRACTION.get() : POCKET_REFRACTION_DEFAULT); }
    public static float galacticLens() { return (float) (SPEC.isLoaded() ? GALACTIC_LENS.get() : GALACTIC_LENS_DEFAULT); }
    public static MechanicalView mechanicalView() { return SPEC.isLoaded() ? MECHANICAL_VIEW.get() : MechanicalView.NORMAL; }
    public static boolean kinetic() { return !SPEC.isLoaded() || KINETIC.get(); }
    public static boolean fields() { return !SPEC.isLoaded() || FIELDS.get(); }
    public static boolean coreHologram() { return !SPEC.isLoaded() || CORE_HOLOGRAM.get(); }
    public static double coreHologramOpacity() { return !SPEC.isLoaded() ? .85 : CORE_HOLOGRAM_OPACITY.get(); }
    public static boolean firstSolutionMusic() { return !SPEC.isLoaded() || FIRST_SOLUTION_MUSIC.get(); }
    public static float spatialAudio() { return SPEC.isLoaded() ? AUDIO.get().floatValue() : .65f; }
}
