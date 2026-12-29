package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea as Box
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StarfallLayoutTest {
    private fun screens(check: StarfallLayout.(Int, Int) -> Unit) {
        for (w in listOf(320, 360, 427, 480, 509, 510, 511, 560, 640, 680, 854, 960, 1920, 3440))
            for (h in listOf(174, 180, 210, 240, 270, 300, 342, 360, 386, 400, 540, 800, 1080, 1440))
                StarfallLayout(w, h).check(w, h)
    }

    private fun StarfallLayout.separate(parent: Box, children: List<Box>) {
        val size = "$width × $height"
        children.forEachIndexed { i, a ->
            val projected = project(a)
            assertTrue(parent.contains(a) && project(parent).contains(projected), "$a in $parent at $size")
            assertTrue(projected.width > 0 && projected.height > 0, "$projected at $size")
            for (j in 0 until i) {
                val b = children[j]
                assertFalse(a.overlaps(b) || projected.overlaps(project(b)), "$a vs $b at $size")
            }
        }
    }

    @Test fun navigationAndInspectorStayInBoundsAtEveryScale() = screens { w, h ->
        val screen = Box(0, 0, w, h)
        assertTrue(screen.contains(project(frame)) && screen.contains(project(sheet)))
        separate(frame, listOf(nameplate, close, body, feedback, actions) + List(3, ::tab))
        separate(map, listOf(mapTitle, sky, tools))
        if (drawer) assertEquals(map, inspector) else separate(body, listOf(map, inspector))
        assertTrue(inner.height >= 225)
        separate(inner, listOf(inner.strip(0, 59), inner.strip(targetPicker - 17, 15),
            inner.strip(targetPicker, 26), targetRow, rangeRow, inner.strip(selectionTop, 39)))
        for (count in 3..5) separate(targetRow, List(count) { targetRow.column(it, count, 3) })
        separate(actions, List(if (drawer) 3 else 2) { actions.column(it, if (drawer) 3 else 2) })
    }

    @Test fun allNineSystemsFollowOneSerpentineRouteWithSeparateHitAreas() = screens { _, _ ->
        separate(sky, List(StarfallOrder.SYSTEMS, ::node))
        for (i in 0..7) {
            val a = node(i)
            val b = node(i + 1)
            when (i) {
                2, 5 -> assertTrue(a.bottom <= b.y)
                3, 4 -> assertTrue(a.x >= b.right)
                else -> assertTrue(a.right <= b.x)
            }
        }
        separate(sky, List(StarfallView.Tech.values().size, ::research))
    }

    @Test fun programChoicesNeverCoverTheFooterAndReviewCannotDoubleClickFire() = screens { _, _ ->
        separate(sheet, listOf(dialog.strip(0, 24), prompt, decision))
        separate(prompt, List(StarfallOrder.Program.values().size, ::program))
        assertTrue(prompt.height >= 225)
        val keys = listOf(confirmation(false), confirmation(true))
        separate(decision, if (compact) keys + decision.column(1, 3) else keys)
        assertTrue(confirmation(true).right < confirmation(false).x)
        separate(warningSheet, listOf(warningSheet.inset(12).strip(0, 24), warningPrompt, warningDecision))
        assertTrue(warningPrompt.height >= 92)
        separate(frame, listOf(warningDecision, tools, actions))
    }

    @Test fun bothSplitAndDrawerLayoutsOfferFlightDetailsBeforePauseAndAbort() = screens { _, _ ->
        separate(actions, listOf(flightDetails, flightPause, flightAbort))
        assertTrue(flightDetails.width >= 66 && flightDetails.right < flightPause.x)
        assertTrue(flightPause.right < flightAbort.x)
        assertFalse(project(warningDecision).overlaps(project(flightAbort)))
    }

    @Test fun theWholeRemoteOrderFitsAndItsConfirmationCannotCatchTheOpeningClick() = screens { _, _ ->
        separate(prompt, listOf(recallTitle, recallList, recallWarning))
        assertTrue(recallWarning.height >= 87)
        for (count in 1..StarfallOrder.SYSTEMS) {
            val slots = List(count) { recallSystem(it, count) }
            separate(recallList, slots)
            assertTrue(slots.all { it.width >= 100 && it.height >= 33 })
        }
        separate(decision, List(2) { decision.column(it, 2) })
        assertFalse(project(targetRow).overlaps(project(decision.column(1, 2))))
    }
}
