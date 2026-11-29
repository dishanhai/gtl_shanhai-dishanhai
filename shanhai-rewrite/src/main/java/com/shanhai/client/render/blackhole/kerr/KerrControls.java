package com.shanhai.client.render.blackhole.kerr;

import com.shanhai.client.config.ShanhaiClientConfig;
import com.shanhai.client.render.blackhole.kerr.KerrRenderConfig.Background;
import com.shanhai.client.render.blackhole.kerr.KerrRenderConfig.Parameter;
import com.shanhai.client.render.blackhole.kerr.KerrRenderConfig.Quality;

import java.util.EnumMap;
import java.util.Locale;

/** Public client API. Overrides last until reset or client restart. */
public final class KerrControls {
    static final Optics KERR = new Optics(false);
    static final Optics WHITE = new Optics(true);

    private KerrControls() {}

    public static void set(Parameter parameter, double value) { KERR.set(parameter, value); }
    public static void follow(Parameter parameter) { KERR.follow(parameter); }
    public static void setQuality(Quality quality) { KERR.setQuality(quality); }
    public static void setBackground(Background background) { KERR.setBackground(background); }
    public static void setReverseDisk(boolean reverse) { KERR.setReverseDisk(reverse); }
    public static void reset() { KERR.reset(); }
    public static double requested(Parameter parameter) { return KERR.requested(parameter); }

    public static double horizonRadiusBound(double worldDistance, double referenceRs) {
        return KERR.horizonRadiusBound(worldDistance, referenceRs);
    }

    static Frame sample(long nanos, double worldSeconds, double worldDistance, double referenceRs) {
        return KERR.sample(nanos, worldSeconds, worldDistance, referenceRs, false, 0);
    }

    static String describe() { return KERR.describe(); }

    /** Optical controls and smoothing state owned by a single render mode. */
    static final class Optics {
        private final boolean white;
        private final EnumMap<Parameter, Double> overrides = new EnumMap<>(Parameter.class);
        private final double[] current = new double[Parameter.values().length];
        private Quality qualityOverride;
        private Background backgroundOverride;
        private Boolean reverseOverride;
        private long previousTime;
        private double simulationTime;
        private double distanceRatio = 1;
        private double inclinationWeight;
        private final double[] skyWeights = {1, 0, 0};
        private double diskFade = 1;
        private boolean reverseDisk;
        private double renderScale, tolerance, stepBudget;

        private Optics(boolean white) { this.white = white; }

        synchronized void set(Parameter parameter, double value) {
            if (!Double.isFinite(value) || value < parameter.min || value > parameter.max) {
                throw new IllegalArgumentException(parameter + " outside configured range");
            }
            overrides.put(parameter, value);
        }

        synchronized void follow(Parameter parameter) { overrides.remove(parameter); }
        synchronized void setQuality(Quality quality) { qualityOverride = quality; }
        synchronized void setBackground(Background background) { backgroundOverride = background; }
        synchronized void setReverseDisk(boolean reverse) { reverseOverride = reverse; }

        synchronized void reset() {
            overrides.clear();
            qualityOverride = null;
            backgroundOverride = null;
            reverseOverride = null;
        }

        synchronized void suspend() { lastWorldSeconds = Double.NaN; }

        private double target(Parameter parameter) {
            Double override = overrides.get(parameter);
            if (override != null) return override;
            // 上游原文（对应他 78-80 行）：
            //   if (!white && parameter == Parameter.SPIN && BlackHoleTuning.hasHostCenter())
            //       return BlackHoleTuning.kerrParameters().spin();
            // 我们的等价物：主机自旋覆盖走 ShanhaiClientConfig.kerrHostSpin()，阶段一恒 NaN（没有该机器字段）。
            // ⚠️ 用 NaN 而不是 0 当"没有覆盖"：0 是 SPIN 的合法值（史瓦西），
            //    用 0 当哨兵会把克尔自旋悄悄钉成 0。
            if (!white && parameter == Parameter.SPIN) {
                final double hostSpin = ShanhaiClientConfig.kerrHostSpin();
                if (Double.isFinite(hostSpin)) {
                    return hostSpin;
                }
            }
            if (!white) return ShanhaiClientConfig.kerr(parameter);
            return parameter == Parameter.BLOOM ? .09 : parameter.initial;
        }

        synchronized double requested(Parameter parameter) {
            if (white && parameter == Parameter.SPIN && previousTime != 0 && !overrides.containsKey(parameter))
                return current[parameter.ordinal()];
            return target(parameter);
        }

        /** World-space radius guaranteed to enclose the black-hole horizon during control changes. */
        synchronized double horizonRadiusBound(double worldDistance, double referenceRs) {
            // The equatorial Kerr horizon radius is at most one Schwarzschild radius.
            // Bound the smoothed mass and distance ratio before the lens samples this frame.
            double mass = Math.max(target(Parameter.MASS), current[Parameter.MASS.ordinal()]);
            double smoothedBound = referenceRs * mass / Math.min(1, distanceRatio);
            double distance = target(Parameter.DISTANCE);
            return distance == 0 ? smoothedBound : Math.max(smoothedBound, 2 * worldDistance / distance);
        }

        synchronized Frame sample(long nanos, double worldSeconds, double worldDistance, double referenceRs,
                                  boolean cinematicSky, double whiteSpin) {
            double delta = (nanos - previousTime) * 1e-9;
            boolean fresh = previousTime == 0 || !(delta > 0 && delta < 1);
            double blend = fresh ? 1 : -Math.expm1(-delta / 0.15);
            for (Parameter parameter : Parameter.values()) {
                if (parameter == Parameter.DISTANCE || parameter == Parameter.INCLINATION) continue;
                double value = white && parameter == Parameter.SPIN && !overrides.containsKey(parameter)
                        ? whiteSpin : target(parameter);
                int index = parameter.ordinal();
                double difference = value - current[index];
                if (parameter == Parameter.AZIMUTH) difference = Math.IEEEremainder(difference, 360);
                if (fresh || Math.abs(difference) < 1e-6) {
                    current[index] = value;
                } else {
                    current[index] += difference * blend;
                }
            }
            double naturalDistance = Math.max(1e-8, 2 * worldDistance / (referenceRs * current[Parameter.MASS.ordinal()]));
            double distance = target(Parameter.DISTANCE);
            distanceRatio = smooth(distanceRatio, distance == 0 ? 1 : distance / naturalDistance, blend);
            current[Parameter.DISTANCE.ordinal()] = naturalDistance * distanceRatio;
            double inclination = target(Parameter.INCLINATION);
            if (inclination >= 0) {
                current[Parameter.INCLINATION.ordinal()] = smooth(current[Parameter.INCLINATION.ordinal()], inclination,
                        inclinationWeight < .001 ? 1 : blend);
            }
            inclinationWeight = smooth(inclinationWeight, inclination >= 0 ? 1 : 0, blend);

            Quality quality = requestedQuality();
            renderScale = smooth(renderScale, quality.scale, blend);
            tolerance = smooth(tolerance, quality.tolerance, blend);
            stepBudget = smooth(stepBudget, quality.steps, blend);
            int backgroundIndex = requestedBackground(cinematicSky).ordinal();
            for (int i = 0; i < skyWeights.length; i++) {
                skyWeights[i] = smooth(skyWeights[i], i == backgroundIndex ? 1 : 0, blend);
            }
            boolean requestedReverse = requestedReverse();
            if (fresh) {
                diskFade = 1;
                reverseDisk = requestedReverse;
            } else if (reverseDisk != requestedReverse) {
                diskFade = Math.max(0, diskFade - delta / .16);
                if (diskFade == 0) reverseDisk = requestedReverse;
            } else {
                diskFade = Math.min(1, diskFade + delta / .16);
            }
            double rate = current[Parameter.TIME_SCALE.ordinal()];
            if (previousTime == 0) simulationTime = 0;
            if (!fresh && !Double.isNaN(lastWorldSeconds)) {
                simulationTime += KerrMath.clamp(worldSeconds - lastWorldSeconds, 0.0, 0.1) * rate;
            }
            lastWorldSeconds = worldSeconds;
            previousTime = nanos;
            return new Frame(current.clone(), simulationTime, quality, reverseDisk, inclinationWeight,
                    renderScale, tolerance, (int) stepBudget, (float) diskFade, (float) skyWeights[0],
                    (float) skyWeights[1], (float) skyWeights[2]);
        }

        private double smooth(double from, double to, double blend) {
            return Math.abs(from - to) < 1e-7 || blend == 1 ? to : from + (to - from) * blend;
        }

        private double lastWorldSeconds = Double.NaN;

        synchronized String describe() {
            var geometry = new KerrGeometry(previousTime == 0 ? target(Parameter.SPIN) : current[Parameter.SPIN.ordinal()]);
            return String.format(Locale.ROOT, "a*=%.5f  r+=%.5f M  r-=%.5f M  A=%.5f M²  ΩH=%.5f/M  ISCO(+/-)=%.4f/%.4f M",
                    geometry.spin(), geometry.outerHorizon(), geometry.innerHorizon(), geometry.horizonArea(),
                    geometry.horizonAngularVelocity(), geometry.isco(1), geometry.isco(-1));
        }

        synchronized Quality requestedQuality() {
            return qualityOverride != null ? qualityOverride : white ? Quality.ADAPTIVE : ShanhaiClientConfig.kerrQuality();
        }

        synchronized Background requestedBackground(boolean cinematicSky) {
            if (backgroundOverride != null) return backgroundOverride;
            if (!white) return ShanhaiClientConfig.kerrBackground();
            return cinematicSky ? Background.STARS : Background.WORLD;
        }

        synchronized boolean requestedReverse() {
            return reverseOverride != null ? reverseOverride : !white && ShanhaiClientConfig.kerrReverseDisk();
        }
    }

    record Frame(double[] values, double clock, Quality quality, boolean reverse, double inclinationWeight,
                 double renderScale, double tolerance, int steps, float diskFade,
                 float worldSky, float starsSky, float darkSky) {
        double value(Parameter parameter) { return values[parameter.ordinal()]; }
        float f(Parameter parameter) { return (float) value(parameter); }
        KerrGeometry geometry() { return new KerrGeometry(value(Parameter.SPIN)); }
    }
}
