package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.google.gson.JsonParser
import kotlin.math.PI
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class HelioliftSkyTest {
    @Test fun eachPageHasAStableSkyId() {
        val ids = mapOf(StationPage.SITE to 0, StationPage.PATHS to 1, StationPage.PLAN to 2,
            StationPage.STARS to 3, StationPage.THEORY to 4)
        assertEquals(ids, StationPage.entries.associateWith { it.sky })
    }

    @Test fun onlyTheSpectrumPageUsesTheSelectedStar() {
        for (tier in Tier.entries) for (selected in ReferenceStar.entries) for (page in StationPage.entries) {
            val expected = if (page == StationPage.STARS) selected else ReferenceStar.representative(tier)
            assertEquals(expected, page.illustration(tier, selected), "$page / $tier / $selected")
        }
    }

    @Test fun reducedMotionFreezesTheSkyAndModelAtEveryPhase() {
        for (time in listOf(0L, 1L, 4_500L, 17_999L, 18_000L, Long.MAX_VALUE)) {
            assertEquals(0f, helioliftPhase(time, reducedMotion = true))
        }
    }

    @Test fun oneTurnTakesEighteenSecondsAndPreservesMillisecondStepsAcrossTheSeam() {
        val period = 18_000L
        val late = (Long.MAX_VALUE / period - 1) * period
        val step = 2 * PI / period
        for (start in listOf(period, late)) {
            fun phase(offset: Long) = helioliftPhase(start + offset, reducedMotion = false).toDouble()
            assertEquals(2 * PI - step, phase(-1), 1e-6)
            assertEquals(0.0, phase(0))
            assertEquals(step, phase(1), 1e-6)
            assertEquals(PI / 2, phase(4_500), 1e-6)
            assertEquals(PI, phase(9_000), 1e-6)
        }
    }

    @Test fun skySharesTheChartVertexStageAndDeclaresAllTransitionInputs() {
        val root = "/assets/gt_shanhai/shaders/core/"
        fun program(name: String) = requireNotNull(javaClass.getResourceAsStream("$root$name.json"))
            .bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        val sky = program("heliolift_sky")
        assertEquals(program("heliolift_chart")["vertex"], sky["vertex"])
        assertEquals("gt_shanhai:heliolift_chart", sky["vertex"].asString)
        assertEquals("gt_shanhai:heliolift_sky", sky["fragment"].asString)
        assertNotNull(javaClass.getResource(root + "heliolift_chart.vsh"))
        assertNotNull(javaClass.getResource(root + "heliolift_sky.fsh"))
        assertEquals(listOf("Position", "UV0"), sky.getAsJsonArray("attributes").map { it.asString })
        assertEquals(0, sky.getAsJsonArray("samplers").size())

        val uniforms = sky.getAsJsonArray("uniforms").map { it.asJsonObject }
        val expected = mapOf("ModelViewMat" to ("matrix4x4" to 16), "ProjMat" to ("matrix4x4" to 16),
            "Scene" to ("float" to 4), "View" to ("float" to 4),
            "Weights" to ("float" to 4), "Tones" to ("float" to 4), "LimbTone" to ("float" to 1),
            "LiftWeights" to ("float" to 4), "LiftTones" to ("float" to 4))
        assertEquals(expected.size, uniforms.size)
        assertEquals(expected, uniforms.associate {
            it["name"].asString to (it["type"].asString to it["count"].asInt)
        })
        for (uniform in uniforms) {
            val values = uniform.getAsJsonArray("values")
            assertEquals(uniform["count"].asInt, values.size(), uniform["name"].asString)
            assertTrue(values.all { it.asFloat.isFinite() })
        }
    }
}
