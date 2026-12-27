package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Channel
import com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftSurvey.Status
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import net.minecraft.core.BlockPos
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

class HelioliftTraceTest {
    @ParameterizedTest @EnumSource(Tier::class)
    fun surveyIssuesKeepTheSameTraceAcrossWorldOrigins(tier: Tier) {
        val layout = HelioliftLayout.of(tier)
        val centers = listOf(BlockPos(-1, 96, 1), BlockPos(31, 174, -33),
            BlockPos(-211, 174, -257), BlockPos(-16_777_219, 96, 16_777_217))
        for (center in centers) {
            val site = HelioliftSurvey.Site(center.offset(layout.anchor()), center, layout)
            for ((index, beam) in layout.beams().withIndex()) {
                fun verify(cell: BlockPos?, status: Status, expected: BeamTrace) {
                    // 端点故障同时遮挡首格，确保两端检查都优先于空气格。
                    val blocked = if (cell == beam.source() || cell == beam.sink()) beam.path().first() else cell
                    val channel = HelioliftSurvey.read(site, true,
                        { status != Status.UNLOADED || it != cell },
                        { status != Status.LENS || it != cell },
                        { it != blocked }).channels()[index]
                    val context = "$tier, center=$center, beam=$index, $status at $cell"
                    assertEquals(status, channel.status(), context)
                    assertEquals(cell?.let { center.offset(it) }, channel.issue(), context)
                    assertEquals(expected, traceBeam(beam, center, channel), context)
                }

                verify(null, Status.CLEAR, BeamTrace(beam.path().size))
                for ((end, pos) in listOf(beam.source(), beam.sink()).withIndex()) {
                    verify(pos, Status.LENS, BeamTrace(0, end = end))
                    verify(pos, Status.UNLOADED, BeamTrace(0, end = end))
                }
                for ((i, pos) in beam.path().withIndex()) {
                    verify(pos, Status.BLOCKED, BeamTrace(i, fault = i))
                    verify(pos, Status.UNLOADED, BeamTrace(i, fault = i))
                }
            }
        }
    }

    @ParameterizedTest @EnumSource(Tier::class)
    fun absentForeignOrStaleIssuesNeverCreditClearCells(tier: Tier) {
        val beams = HelioliftLayout.of(tier).beams()
        val center = BlockPos(-211, 174, -257)
        for ((index, beam) in beams.withIndex()) {
            val other = beams[(index + 1) % beams.size]
            val issues = listOf(null, center.offset(other.sink()), center.offset(other.path().first()),
                center.offset(beam.source()).offset(512, 0, -512))
            for (status in listOf(Status.BLOCKED, Status.LENS, Status.UNLOADED)) for (issue in issues) {
                assertEquals(BeamTrace(0), traceBeam(beam, center, Channel(status, issue)),
                    "$tier, beam=$index, $status at $issue")
            }
        }
    }
}
