// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.config.OrbitalClientConfig;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Budget;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Quality;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.VolumeQuality;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.WorldResolution;
import com.electronwill.nightconfig.toml.TomlParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;

import java.io.StringReader;
import java.util.List;
import java.util.function.ToIntFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalRenderBudgetTest {
    @Test
    void adaptiveChangesOneStepAtATimeAndRecoversWithHysteresis() {
        var adaptive = new OrbitalRenderer.AdaptiveBudget();
        long now = 1_000_000_000;
        adaptive.sample(now);
        now = frames(adaptive, now, 89, 32);
        assertEquals(0, adaptive.pressure());
        now = frames(adaptive, now, 1, 32);
        assertEquals(1, adaptive.pressure());
        for (int step = 2; step <= OrbitalClientConfig.MAX_ADAPTIVE_PRESSURE; step++) {
            now = frames(adaptive, now, 90, 32);
            assertEquals(step, adaptive.pressure());
        }
        now = frames(adaptive, now, 90, 32);
        assertEquals(6, adaptive.pressure());

        now = frames(adaptive, now, 180, 20);
        assertEquals(6, adaptive.pressure());
        now = frames(adaptive, now, 90, 12);
        assertEquals(5, adaptive.pressure());

        adaptive.suspend();
        now += 20_000_000_000L;
        adaptive.sample(now);
        now = frames(adaptive, now, 89, 12);
        assertEquals(5, adaptive.pressure());
        now = frames(adaptive, now, 1, 12);
        assertEquals(4, adaptive.pressure());
        for (int step = 3; step >= 0; step--) {
            now = frames(adaptive, now, 90, 12);
            assertEquals(step, adaptive.pressure());
        }
    }

    @Test
    void rejectedDepthFrameAgesOutInactiveResourcesWithoutIncrementingAdaptivePressure() {
        var retained = new OrbitalRenderer.Site(net.minecraft.core.BlockPos.ZERO, 41L);
        var stale = new OrbitalRenderer.Site(net.minecraft.core.BlockPos.ZERO.above(), 42L);
        retained.lastVisible = 40;
        stale.lastVisible = 39;
        var bounds = new net.minecraft.world.phys.AABB(0, 0, 0, 1, 1, 1);
        retained.worldBounds.put(bounds, bounds);
        stale.worldBounds.put(bounds, bounds);
        var sites = new java.util.ArrayList<>(List.of(retained, stale));
        var budget = new OrbitalRenderer.AdaptiveBudget();
        long now = 1_000_000_000;
        budget.sample(now);
        now = frames(budget, now, 89, 32);
        OrbitalRenderer.World.maintainSites(sites, budget, 200, false, now + 32_000_000);
        assertEquals(List.of(retained), sites);
        assertTrue(stale.worldBounds.isEmpty());
        assertFalse(retained.worldBounds.isEmpty());
        OrbitalRenderer.World.maintainSites(sites, budget, 200, true, now + 64_000_000);
        assertEquals(0, budget.pressure(), "Failed frame must suspend the previous sequence");
    }

    @Test
    void adaptiveKeepsThePrimaryStructureAndLowersSecondaryWorkInOrder() {
        for (int pressure = 0; pressure <= OrbitalClientConfig.MAX_ADAPTIVE_PRESSURE; pressure++) {
            Budget budget = OrbitalClientConfig.budget(Quality.ADAPTIVE, pressure);
            assertEquals(0, budget.galaxyDensity());
            assertEquals(1, budget.webDetail());
            assertEquals(1, budget.ringDetail());
            assertEquals(1, budget.shellDetail());
            assertEquals(1, budget.matterFlowDetail());
            assertEquals(pressure < 1 ? 0 : 2, budget.particleBudget());
            assertEquals(pressure < 2 ? 1 : 3, budget.galaxyInterior());
            assertEquals(pressure < 3 ? VolumeQuality.HIGH : VolumeQuality.LOW, budget.volume());
            assertEquals(pressure < 4 ? 1 : 3, budget.dataFlowDetail());
            assertEquals(pressure < 5 ? 1 : 3, budget.nodeDetail());
            assertEquals(pressure < 6, budget.enhancedPostProcessing());
        }
    }

    @Test
    @ResourceLock("OrbitalClientConfig.SPEC")
    void customLoadsEachBudgetAxisIndependently() {
        var spec = OrbitalClientConfig.SPEC;
        assertFalse(spec.isLoaded(), "The test must start with an unloaded client config");
        try {
            assertEquals(new Budget(2, 2, VolumeQuality.MEDIUM, 416), custom(""));
            assertEquals(new Budget(4, 2, VolumeQuality.MEDIUM, 416), custom("geometryLod = 2\n"));
            assertEquals(new Budget(2, 4, VolumeQuality.MEDIUM, 416), custom("flowDetail = 4\n"));
            assertEquals(new Budget(2, 2, VolumeQuality.ULTRA, 416), custom("volumeQuality = \"ULTRA\"\n"));
            assertEquals(new Budget(2, 2, VolumeQuality.MEDIUM, 64), custom("visibleDistance = 64\n"));
        } finally {
            spec.setConfig(null);
        }
    }

    @Test
    @ResourceLock("OrbitalClientConfig.SPEC")
    void customOverridesOnlyTheSpecifiedDetail() {
        record Axis(String name, ToIntFunction<Budget> get) {}
        var axes = List.of(
                new Axis("universeDetail", Budget::universeDetail),
                new Axis("webDetail", Budget::webDetail),
                new Axis("galaxyDensity", Budget::galaxyDensity),
                new Axis("galaxyInterior", Budget::galaxyInterior),
                new Axis("ringDetail", Budget::ringDetail),
                new Axis("shellDetail", Budget::shellDetail),
                new Axis("nodeDetail", Budget::nodeDetail),
                new Axis("matterFlowDetail", Budget::matterFlowDetail),
                new Axis("dataFlowDetail", Budget::dataFlowDetail),
                new Axis("particleBudget", Budget::particleBudget),
                new Axis("lodBias", Budget::lodBias));
        var spec = OrbitalClientConfig.SPEC;
        try {
            String grouped = "geometryLod = 2\nflowDetail = 3\n";
            var inherited = custom(grouped);
            assertEquals(new Budget(4, 3, VolumeQuality.MEDIUM, 416), inherited);
            for (Axis changed : axes) {
                int override = changed.name().equals("lodBias") ? -2 : 1;
                Budget result = custom(grouped + changed.name() + " = " + override + "\n");
                for (Axis axis : axes) {
                    int expected = axis == changed ? override : axis.get().applyAsInt(inherited);
                    assertEquals(expected, axis.get().applyAsInt(result), changed.name() + " → " + axis.name());
                }
            }
            assertEquals(new Budget(2, 2, VolumeQuality.MEDIUM, Integer.MAX_VALUE),
                    OrbitalClientConfig.budget(Quality.MEDIUM, 0));
        } finally {
            spec.setConfig(null);
        }
    }

    @Test
    @ResourceLock("OrbitalClientConfig.SPEC")
    void pocketQualityUsesItsOwnAxesAndDefaults() {
        var spec = OrbitalClientConfig.SPEC;
        try {
            assertEquals(OrbitalClientConfig.CosmicQuality.DEFAULT, custom("").cosmic());
            var budget = custom("""
                    volumeQuality = "ULTRA"
                    [custom.cosmic]
                    galaxyTypeDetail = 0.55
                    nebulaCompanions = false
                    nebulaSampling = 4
                    nebulaLayers = 0.52
                    energeticDetail = 0.8
                    specialPhenomena = false
                    stellarClusterDetail = 3
                    parallaxQuality = 0.7
                    boundaryQuality = 0.71
                    lensQuality = 0.72
                    events = false
                    colorStrength = 1.1
                    """);
            assertEquals(VolumeQuality.ULTRA, budget.volume());
            assertEquals(4, budget.nebulaSampling());
            assertEquals(new OrbitalClientConfig.CosmicQuality(.55f, false, .52f, .8f, false, 3,
                    .70f, .71f, .72f, false, 1.1f), budget.cosmic());
            assertEquals(OrbitalClientConfig.CosmicQuality.DEFAULT, OrbitalClientConfig.budget(Quality.MEDIUM, 0).cosmic());
            assertFalse(OrbitalClientConfig.budget(Quality.VERY_LOW, 0).cosmic().nebulaCompanions());
            assertTrue(OrbitalClientConfig.budget(Quality.ADAPTIVE, 6).cosmic().nebulaCompanions());
        } finally {
            spec.setConfig(null);
        }
    }

    @Test
    @ResourceLock("OrbitalClientConfig.SPEC")
    void primordialSamplingCanOverrideNebulaQualityWithoutBypassingProjection() {
        var spec = OrbitalClientConfig.SPEC;
        try {
            loadConfig("quality = \"MEDIUM\"\n");
            assertEquals(-1, OrbitalClientConfig.primordialDetail(2));
            assertEquals(42, coreSteps(2, false, -1));
            assertEquals(80, coreSteps(0, true, -1));
            loadConfig("""
                    quality = "CUSTOM"
                    primordialSampling = 0
                    [custom.cosmic]
                    nebulaSampling = 4
                    """);
            assertEquals(4, OrbitalClientConfig.budget(Quality.CUSTOM, 0).nebulaSampling());
            assertEquals(80, coreSteps(4, false, OrbitalClientConfig.primordialDetail(0)));
            assertEquals(30, coreSteps(4, false, OrbitalClientConfig.primordialDetail(3)));
        } finally {
            spec.setConfig(null);
        }
    }

    private static int coreSteps(int nebula, boolean ultra, int primordial) {
        var sampling = new OrbitalCelestialFrame.Sampling(2, 2, 2, 0, 2, nebula, ultra, primordial);
        return new OrbitalCelestialFrame(0, null, null, null, null, null, null,
                22.25f, 0, 1, 0, 0, false, OrbitalClientConfig.CosmicQuality.DEFAULT, sampling).primordialSteps();
    }

    @Test
    @ResourceLock("OrbitalClientConfig.SPEC")
    void worldResolutionIsOptInAndKeepsScaleBoundsOrdered() {
        var spec = OrbitalClientConfig.SPEC;
        try {
            assertFalse(OrbitalClientConfig.worldResolution().enabled());
            loadConfig("quality = \"HIGH\"\n");
            assertFalse(OrbitalClientConfig.worldResolution().enabled());
            loadConfig("""
                    [dynamicResolution]
                    enabled = true
                    minimumScale = 0.65
                    maximumScale = 0.9
                    targetFps = 90
                    """);
            assertEquals(new WorldResolution(true, .65, .90, 90), OrbitalClientConfig.worldResolution());
            loadConfig("""
                    [dynamicResolution]
                    enabled = true
                    minimumScale = 0.9
                    maximumScale = 0.75
                    """);
            var resolution = OrbitalClientConfig.worldResolution();
            assertTrue(resolution.enabled());
            assertEquals(.75, resolution.minimumScale());
            assertEquals(.75, resolution.maximumScale());
        } finally {
            spec.setConfig(null);
        }
    }

    @Test
    void ultraRaisesThePocketVolumeMarchBudget() {
        var ultra = OrbitalClientConfig.budget(Quality.ULTRA, 0).volume();
        var veryHigh = OrbitalClientConfig.budget(Quality.VERY_HIGH, 0).volume();

        assertEquals(VolumeQuality.ULTRA, ultra);
        assertEquals(48, OrbitalUniverse.pocketSteps(ultra.detail, ultra == VolumeQuality.ULTRA));
        assertEquals(38, OrbitalUniverse.pocketSteps(veryHigh.detail, veryHigh == VolumeQuality.ULTRA));
        assertEquals(20, OrbitalUniverse.pocketSteps(4, true));
        assertEquals(10, OrbitalUniverse.pocketSteps(4, false));
    }

    private static Budget custom(String override) {
        loadConfig("quality = \"CUSTOM\"\n[custom]\n" + override);
        assertEquals(Quality.CUSTOM, OrbitalClientConfig.quality());
        return OrbitalClientConfig.budget(OrbitalClientConfig.quality(), 0);
    }

    private static void loadConfig(String toml) {
        var config = new TomlParser().parse(new StringReader(toml));
        OrbitalClientConfig.SPEC.correct(config);
        OrbitalClientConfig.SPEC.setConfig(config);
    }

    private static long frames(OrbitalRenderer.AdaptiveBudget adaptive, long now, int count, long millis) {
        for (int i = 0; i < count; i++) {
            now += millis * 1_000_000;
            adaptive.sample(now);
        }
        return now;
    }
}
