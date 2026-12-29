package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInnerLatchBlock;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterStructure;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.joml.Vector3d;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Per-view stellar size and spectrum transition, in the existing model's normalized coordinates. */
final class StellarRadiusController {
    private static final String ASSET = "shaders/stellar_radii.json";
    private static final String[] IDS = {"legacy", "red_dwarf", "yellow_dwarf", "white_main_sequence",
            "blue_giant", "red_supergiant", "blue_supergiant", "supermassive", "universal_source", "artificial"};
    static final List<String> PROFILE_IDS = List.of(IDS);
    private static final float[][] STAGES = new float[IDS.length][IDS.length];
    private static final double TRANSITION_TICKS = 112;
    private static final double RESPONSE = .105;
    private static final double TAIL_TICKS = 22;
    private static final float SAFETY_GAP = .012f;
    private static final float MIN_RADIATION_REACH = 1.28f;
    // Rigid caster advance in star_lifter_rig.vsh, plus one milliscale for hinge/chord rounding.
    private static final float COLLECTOR_ADVANCE = .028f;
    private static final RadiusProfile[] DEFAULTS = readDefaults();
    private static RadiusProfile[] profiles = DEFAULTS;

    static {
        for (int i = 0; i < IDS.length; i++) STAGES[i][i] = 1;
    }

    private record RadiusProfile(double logPhysicalRadius, float displayRatio, float chromosphereRatio,
                                 float prominenceRatio, float radiationRatio, float perturbation, float perturbationPeriod) {}

    record Overrides(float displayRatio, float coronaScale, float perturbationScale) {
        static final Overrides DEFAULT = new Overrides(0, 1, 1);

        Overrides {
            if (!Float.isFinite(displayRatio) || displayRatio < 0 || displayRatio > 1
                    || !Float.isFinite(coronaScale) || coronaScale < .55f || coronaScale > 2.60f
                    || !Float.isFinite(perturbationScale) || perturbationScale < 0 || perturbationScale > 3) {
                throw new IllegalArgumentException("Invalid stellar radius preview override");
            }
        }
    }

    record SweptRing(float inner, float outer, float halfHeight) {}

    record Geometry(List<SweptRing> rings, float fixedClearance, float collectionRadius, float maxSafeRadius) {
        float[] ringClearances() {
            float[] radii = new float[rings.size()];
            for (int i = 0; i < radii.length; i++) radii[i] = rings.get(i).inner();
            return radii;
        }
    }

    /** The stage weights are owned by the controller and may be read by the spectral material. */
    record Snapshot(double physicalRadius, float visualRadius, float photosphereRadius, float chromosphereThickness,
                    float coronaRadius, float prominenceMaxHeight, float radiationRadius, float collectionRadius,
                    float maxSafeRadius, float radiusPerturbation, float targetRadius, float currentRadius,
                    float transitionProgress, float[] spectralWeights) {
        float occupancy() { return (photosphereRadius + radiusPerturbation) / maxSafeRadius; }

        double physicalRadiatingArea() { return 4 * Math.PI * physicalRadius * physicalRadius * 1_000_000; }

        double solidAngle(double distance) {
            double sin = Math.min(1, photosphereRadius / distance);
            // Rationalized form retains the small-angle values for distant receivers.
            return 2 * Math.PI * sin * sin / (1 + Math.sqrt(1 - sin * sin));
        }

        Snapshot withDisplayScale(float scale) {
            float factor = Math.clamp(scale, 0, 1);
            if (factor == 1) return this;
            return new Snapshot(physicalRadius, visualRadius * factor, photosphereRadius * factor,
                    chromosphereThickness * factor, coronaRadius * factor, prominenceMaxHeight * factor,
                    Math.max(collectionRadius * MIN_RADIATION_REACH, radiationRadius * factor),
                    collectionRadius, maxSafeRadius, radiusPerturbation * factor,
                    targetRadius * factor, currentRadius * factor, transitionProgress, spectralWeights);
        }
    }

    private static final class Envelope {
        private static final Geometry GEOMETRY = measure();
    }

    private final double[] from = new double[IDS.length], speed = new double[IDS.length];
    private final double[] value = new double[IDS.length], velocity = new double[IDS.length];
    private int target = -1;
    private double since = Double.NEGATIVE_INFINITY;
    private double lastTick = Double.NEGATIVE_INFINITY;

    static int effectiveSpectrum(int spectrum, int tier) {
        return Math.clamp(spectrum == 0 && tier >= 2 && tier <= 4 ? tier : spectrum, 0, IDS.length - 1);
    }

    static double physicalRadiusKm(int spectrum) {
        return Math.exp(profiles[effectiveSpectrum(spectrum, 0)].logPhysicalRadius);
    }

    static Geometry geometry() { return Envelope.GEOMETRY; }

    static Snapshot settled(int spectrum, int tier, double tick) {
        return settled(spectrum, tier, tick, Overrides.DEFAULT);
    }

    static Snapshot settled(int spectrum, int tier, double tick, Overrides overrides) {
        int index = effectiveSpectrum(spectrum, tier);
        return resolve(STAGES[index], index, 1, tick, overrides);
    }

    Snapshot sample(int spectrum, int tier, double tick) {
        return sample(spectrum, tier, tick, Overrides.DEFAULT);
    }

    Snapshot sample(int spectrum, int tier, double tick, Overrides overrides) {
        tick = Math.max(lastTick, tick);
        lastTick = tick;
        int next = effectiveSpectrum(spectrum, tier);
        if (target == -1) {
            target = next;
        } else if (next != target) {
            evaluate(tick);
            System.arraycopy(value, 0, from, 0, from.length);
            System.arraycopy(velocity, 0, speed, 0, speed.length);
            target = next;
            since = tick;
        }
        double elapsed = tick - since;
        if (elapsed >= TRANSITION_TICKS) return resolve(STAGES[target], target, 1, tick, overrides);
        evaluate(tick);
        var weights = new float[IDS.length];
        for (int i = 0; i < weights.length; i++) weights[i] = (float) value[i];
        return resolve(weights, target, (float) (elapsed / TRANSITION_TICKS), tick, overrides);
    }

    private void evaluate(double tick) {
        double elapsed = tick - since;
        if (elapsed >= TRANSITION_TICKS) {
            Arrays.fill(value, 0);
            Arrays.fill(velocity, 0);
            value[target] = 1;
            return;
        }
        double exponential = Math.exp(-RESPONSE * elapsed);
        double tail = Math.clamp((elapsed - (TRANSITION_TICKS - TAIL_TICKS)) / TAIL_TICKS, 0, 1);
        double taper = 1 - tail * tail * (3 - 2 * tail);
        double taperSlope = -6 * tail * (1 - tail) / TAIL_TICKS;
        for (int i = 0; i < value.length; i++) {
            double goal = i == target ? 1 : 0;
            double offset = from[i] - goal;
            double slope = speed[i] + RESPONSE * offset;
            double unscaled = exponential * (offset + slope * elapsed);
            value[i] = goal + taper * unscaled;
            velocity[i] = taper * (exponential * slope - RESPONSE * unscaled) + taperSlope * unscaled;
        }
    }

    private static Snapshot resolve(float[] weights, int target, float progress, double tick, Overrides overrides) {
        var geometry = geometry();
        double physical = 0;
        float ratio = 0, chromosphere = 0, prominence = 0, radiation = 0, maxPerturbation = 0, perturbation = 0;
        for (int i = 0; i < weights.length; i++) {
            float weight = weights[i];
            if (weight <= 0) continue;
            var profile = profiles[i];
            physical += weight * profile.logPhysicalRadius;
            ratio += weight * profile.displayRatio;
            chromosphere += weight * profile.chromosphereRatio;
            prominence += weight * profile.prominenceRatio;
            radiation += weight * profile.radiationRatio;
            float amplitude = weight * profile.perturbation;
            maxPerturbation += amplitude;
            perturbation += amplitude * (float) (.84 + .16 * Math.cos(2 * Math.PI * (tick % profile.perturbationPeriod)
                    / profile.perturbationPeriod));
        }
        float safe = geometry.maxSafeRadius;
        var goal = profiles[target];
        float current = radius(safe, ratio, maxPerturbation, overrides);
        float targetRadius = radius(safe, goal.displayRatio, goal.perturbation, overrides);
        float displacement = current * perturbation * overrides.perturbationScale;
        float outer = CoronaProfile.outerRadius(weights, current, overrides.coronaScale);
        float radiationRadius = Math.max(geometry.collectionRadius * MIN_RADIATION_REACH, Math.max(outer, current * radiation));
        return new Snapshot(Math.exp(physical), current, current, current * chromosphere, outer,
                Math.max(0, Math.min(current * prominence, safe - current - displacement)),
                radiationRadius, geometry.collectionRadius, safe, displacement,
                targetRadius, current, progress, weights);
    }

    private static float radius(float safe, float ratio, float perturbation, Overrides overrides) {
        return safe * Math.min(overrides.displayRatio == 0 ? ratio : overrides.displayRatio,
                1f / (1f + perturbation * overrides.perturbationScale));
    }

    private static Geometry measure() {
        var rings = new SweptRing[StarLifterGeometry.RINGS.size()];
        float clearance = Float.POSITIVE_INFINITY;
        for (int i = 0; i < rings.length; i++) {
            // Rotations are orthogonal and centered on the star. The minimum origin distance on each face
            // bounds every angle on every axis, including combinations whose periods never align in a preview.
            var limits = new RingEnvelope();
            StarLifterGeometry.ring(i, (surface, a, b, c, d) -> limits.quad(a, b, c, d));
            var equipment = new RingEnvelope();
            StarLifterRig.archiveEquipment(i, (tier, surface, a, b, c, d) -> equipment.quad(a, b, c, d));
            // All grades are included, even during reconstruction. Panel deployment changes Y toward its
            // mounting surface; use the radial floor of the box if that is closer than the inspection pose.
            float advance = i == StarLifterGeometry.COLLECTOR ? COLLECTOR_ADVANCE : 0;
            float inner = Math.nextDown((float) Math.min(limits.inner, equipment.radialFloor - advance));
            rings[i] = new SweptRing(inner, Math.nextUp((float) Math.max(limits.outer, equipment.outer + advance)),
                    Math.nextUp((float) Math.max(limits.halfHeight, equipment.halfHeight)));
            clearance = Math.min(clearance, inner);
        }
        double[] fixture = {Double.POSITIVE_INFINITY};
        StarLifterStructure.forEachFixedPreviewBlock((x, y, z, symbol) -> {
            double half = symbol == 'M' ? StarLifterInnerLatchBlock.HALF_WIDTH : .5;
            double dx = Math.max(0, Math.abs(x) - half), dy = Math.max(0, Math.abs(y) - .5);
            double dz = Math.max(0, Math.abs(z) - half);
            // Relief recesses stay inside these authored fixture extents.
            fixture[0] = Math.min(fixture[0], Math.sqrt(dx * dx + dy * dy + dz * dz) / StarLifterGeometry.DEFAULT_RADIUS);
        });
        float fixed = Math.nextDown((float) fixture[0]);
        return new Geometry(List.of(rings), fixed, (float) StarLifterGeometry.collectorFaceRadius(),
                Math.min(clearance, fixed) - SAFETY_GAP);
    }

    private static final class RingEnvelope {
        private double inner = Double.POSITIVE_INFINITY, radialFloor = Double.POSITIVE_INFINITY;
        private double outer, halfHeight;

        private void quad(StarLifterGeometry.Point a, StarLifterGeometry.Point b, StarLifterGeometry.Point c,
                          StarLifterGeometry.Point d) {
            double distance = quadDistance(a, b, c, d, false);
            inner = Math.min(inner, distance);
            radialFloor = Math.min(radialFloor, quadDistance(a, b, c, d, true));
            outer = Math.max(outer, Math.max(Math.max(length(a), length(b)), Math.max(length(c), length(d))));
            halfHeight = Math.max(halfHeight, Math.max(Math.max(Math.abs(a.y()), Math.abs(b.y())),
                    Math.max(Math.abs(c.y()), Math.abs(d.y()))));
        }
    }

    // These mesh quads are planar rectangles or trapezoids. Their two triangles include chord centers.
    private static double quadDistance(StarLifterGeometry.Point a, StarLifterGeometry.Point b, StarLifterGeometry.Point c,
                                       StarLifterGeometry.Point d, boolean flatten) {
        var av = vector(a, flatten);
        var bv = vector(b, flatten);
        var cv = vector(c, flatten);
        var dv = vector(d, flatten);
        return Math.sqrt(Math.min(triangleDistanceSquared(av, bv, cv), triangleDistanceSquared(av, cv, dv)));
    }

    private static Vector3d vector(StarLifterGeometry.Point p, boolean flatten) {
        return new Vector3d(p.x(), flatten ? 0 : p.y(), p.z());
    }

    private static double length(StarLifterGeometry.Point p) {
        return Math.sqrt(p.x() * p.x() + p.y() * p.y() + p.z() * p.z());
    }

    private static double triangleDistanceSquared(Vector3d a, Vector3d b, Vector3d c) {
        var ab = new Vector3d(b).sub(a);
        var ac = new Vector3d(c).sub(a);
        double aa = ab.lengthSquared(), bb = ac.lengthSquared(), cross = ab.dot(ac);
        double denominator = aa * bb - cross * cross;
        if (denominator > 1e-20) {
            double dotA = -ab.dot(a), dotB = -ac.dot(a);
            double x = (bb * dotA - cross * dotB) / denominator;
            double y = (aa * dotB - cross * dotA) / denominator;
            if (x >= 0 && y >= 0 && x + y <= 1) return new Vector3d(a).fma(x, ab).fma(y, ac).lengthSquared();
        }
        return Math.min(segmentDistanceSquared(a, b), Math.min(segmentDistanceSquared(b, c), segmentDistanceSquared(c, a)));
    }

    private static double segmentDistanceSquared(Vector3d a, Vector3d b) {
        var direction = new Vector3d(b).sub(a);
        double squared = direction.lengthSquared();
        double t = squared == 0 ? 0 : Math.clamp(-a.dot(direction) / squared, 0, 1);
        return new Vector3d(a).fma(t, direction).lengthSquared();
    }

    static void reload(ResourceProvider provider) {
        var id = new ResourceLocation(GTDishanhaiMod.MOD_ID, ASSET);
        try (var reader = provider.getResourceOrThrow(id).openAsReader()) {
            profiles = read(reader, DEFAULTS);
        } catch (IOException | RuntimeException problem) {
            profiles = DEFAULTS;
            GTDishanhaiMod.LOGGER.warn("Invalid stellar radius presets at {}", id, problem);
        }
    }

    private static RadiusProfile[] readDefaults() {
        String path = "/assets/gt_shanhai/" + ASSET;
        try (var reader = new InputStreamReader(Objects.requireNonNull(StellarRadiusController.class.getResourceAsStream(path)),
                StandardCharsets.UTF_8)) {
            return read(reader, null);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read built-in stellar radius presets", e);
        }
    }

    private static RadiusProfile[] read(Reader reader, RadiusProfile[] defaults) {
        var json = JsonParser.parseReader(reader).getAsJsonObject();
        var result = new RadiusProfile[IDS.length];
        for (int i = 0; i < IDS.length; i++) {
            var row = json.getAsJsonObject(IDS[i]);
            if (row == null && defaults != null) {
                result[i] = defaults[i];
                continue;
            }
            result[i] = new RadiusProfile(Math.log(field(row, "physicalRadius", 1, 2e10f)),
                    field(row, "displayRatio", .05f, 1), field(row, "chromosphereRatio", .002f, .10f),
                    field(row, "prominenceRatio", 0, .65f),
                    field(row, "radiationRatio", 1, 6), field(row, "perturbation", 0, .10f),
                    field(row, "perturbationPeriod", 70, 1600));
        }
        return result;
    }

    private static float field(JsonObject row, String name, float min, float max) {
        float value = row.get(name).getAsFloat();
        if (!Float.isFinite(value) || value < min || value > max) throw new IllegalArgumentException("Invalid stellar radius " + name);
        return value;
    }
}
