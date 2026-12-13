package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.contents.TranslatableContents
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StellarEngineeringLayoutTest {
    @Test fun `window and full screen translate every control and native slot as one layout`() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 360, 853 to 480, 960 to 540, 1280 to 720)) {
            val small = StellarWorkbenchLayout.bounds(w, h, false)
            val full = StellarWorkbenchLayout.bounds(w, h, true)
            assertEquals(WorkbenchArea(0, 0, w, h), full)
            assertTrue(small.x > 0 && small.right < w && small.y > 0 && small.bottom < h)
            for (window in listOf(small, full)) {
                val local = StellarWorkbenchLayout.measure(window.width, window.height, false, true, 86, inventoryOverlay = true)
                val result = local.at(window)
                assertEquals(local.inventory.moved(window.x, window.y), result.inventory)
                assertEquals(local.inspectorHandle?.moved(window.x, window.y), result.inspectorHandle)
                assertTrue(result.inventory.width >= 176 && result.inventory.height >= 86)
                val body = result.workspace.inset(3)
                assertTrue(body.width >= 239)
                val tools = ObservationLayout.measure(body, true, true)
                assertTrue(tools.model.y >= body.y + 39 && tools.model.height >= 50)
                assertTrue(tools.model.bottom < checkNotNull(tools.readings).y)
                for (area in listOfNotNull(result.header, result.navigation, result.workspace, result.inspector,
                    result.inspectorHandle, result.inventory, result.dock)) {
                    assertTrue(area.x >= window.x && area.y >= window.y && area.right <= window.right && area.bottom <= window.bottom)
                }
                for (i in 0 until 11) {
                    val button = result.rail.cell(result.navigation, i, result.rail.offset(i, i >= 8))
                    assertTrue(button.bottom <= result.navigation.bottom, "$window / $button")
                }
            }
        }
    }

    @Test fun `short extraction viewports overlay the inventory without erasing input and output or the first row`() {
        for ((w,h) in listOf(320 to 240, 480 to 270, 640 to 360, 960 to 540)) {
            for (expanded in listOf(false, true)) for (drawer in listOf(0, 39, 98, 162)) {
                val window = StellarWorkbenchLayout.bounds(w, h, expanded)
                val ui = StellarWorkbenchLayout.measure(window.width, window.height, false, false, drawer).at(window)
                val body = ui.workspace.inset(3)
                assertTrue(body.height >= 115 && body.width >= 228, "$window / $body")
                val closed = StellarWorkbenchLayout.measure(window.width, window.height, false, false, 0).at(window)
                assertEquals(closed.navigation, ui.navigation, "opening inventory moved the navigation rail")
                assertTrue(window.contains(ui.inventory))
                assertFalse(ui.inventory.overlaps(ui.navigation))
                val rail = ui.rail
                if (rail == NavigationRail.PAIRS) {
                    val last = rail.offset(11, true)
                    assertEquals(0, rail.reveal(ui.navigation, 100, last))
                    assertTrue(ui.navigation.contains(rail.cell(ui.navigation, 11, last)))
                }
            }
        }
    }

    @Test fun `extraction preview only takes material space when opened and never shares its hit area`() {
        for ((w, h) in listOf(320 to 240, 480 to 270, 640 to 360, 960 to 540)) {
            for (expanded in listOf(false, true)) for (blocked in listOf(false, true)) {
                val window = StellarWorkbenchLayout.bounds(w, h, expanded)
                val body = StellarWorkbenchLayout.measure(window.width, window.height, false, true, 0,
                    minimumWorkspace = 298).at(window).workspace.inset(3)
                val closed = ExtractionLayout.measure(body, blocked, false)
                val open = ExtractionLayout.measure(body, blocked, true)
                assertNull(closed.model)
                assertEquals(body.y + if (blocked) 91 else 58, closed.grid.y)
                assertEquals(body.bottom, closed.grid.bottom)
                val preview = checkNotNull(open.model)
                assertTrue(closed.grid.contains(preview))
                assertTrue(closed.grid.contains(open.grid))
                assertFalse(preview.overlaps(open.grid))
                assertTrue(preview.height >= 24 && preview.width >= 66)
                if (open.grid.height != 0) assertTrue(open.grid.height >= 38 && open.grid.width >= 228)
            }
        }
    }

    @Test fun `all pages and services fit without scrolling and all overview tools keep their own space`() {
        for ((width, height) in listOf(320 to 240, 396 to 248, 480 to 270, 720 to 450, 960 to 540)) {
            val ui = StellarWorkbenchLayout.measure(width, height, false, true, 0)
            val rail = ui.rail
            val paired = rail == NavigationRail.PAIRS
            assertEquals(width <= 480, paired)
            assertEquals(paired, ui.inspectorDrawer)
            val panel = ui.navigation
            val entries = (0 until (if (paired) 12 else 11)).map { index ->
                rail.cell(panel, index, rail.offset(index, index >= 8))
            }
            for ((index, box) in entries.withIndex()) {
                assertTrue(box.x >= panel.x && box.right <= panel.right && box.y >= panel.y && box.bottom <= panel.bottom)
                assertTrue(entries.take(index).none(box::overlaps))
                assertTrue(box.width >= 20 && box.height >= 18)
            }
            val body = ui.workspace.inset(3)
            assertTrue(body.width >= 250)
            val overview = ObservationLayout.measure(body, true)
            val strip = checkNotNull(overview.readings)
            val tools = WorkbenchArea(body.x, body.y, 250, 18)
            assertTrue(tools.bottom <= overview.model.y && overview.model.bottom < strip.y)
            assertTrue(strip.x >= body.x && strip.right <= body.right && strip.bottom <= body.bottom)
            assertTrue(strip.width / 3 >= 80)
            val plain = ObservationLayout.measure(body, false)
            assertNull(plain.readings)
            assertEquals(body.bottom, plain.model.bottom)
        }
    }

    @Test fun `clipped keyboard targets and page shortcuts reveal an entire row in either rail`() {
        for (rail in NavigationRail.entries) {
            val panel = WorkbenchArea(5, 40, 48, 71)
            var scroll = 0
            for (index in listOf(0, 7, 10, 8, 1, 0)) {
                val offset = rail.offset(index, index >= 8)
                scroll = rail.reveal(panel, scroll, offset)
                assertTrue(scroll in 0..rail.height - panel.height)
                val cell = rail.cell(panel, index, offset - scroll)
                assertTrue(cell.y >= panel.y + rail.top && cell.bottom <= panel.bottom)
            }
        }
    }

    @Test fun `resize grip stays attached to both panels when notices remove or shorten the inspector`() {
        val small = StellarWorkbenchLayout.measure(600, 240, false, true, 0)
        assertNotNull(small.inspectorHandle)
        val hidden = small.excluding(WorkbenchArea(440, 0, 160, 160))
        assertNull(hidden.inspector)
        assertNull(hidden.inspectorHandle)
        val wide = StellarWorkbenchLayout.measure(720, 450, false, true, 0)
        val below = wide.excluding(WorkbenchArea(560, 0, 160, 96))
        assertEquals(checkNotNull(below.inspector).y, checkNotNull(below.inspectorHandle).y)
        val shorter = below.withCultureNotice(checkNotNull(below.cultureNotice(720, 9)))
        assertEquals(checkNotNull(shorter.inspector).bottom, checkNotNull(shorter.inspectorHandle).bottom)
    }

    @Test fun `telemetry reveals one natural text width without changing the visible input panel`() {
        fun at(f: Float) = StellarWorkbenchLayout.measure(720, 450, false, true, 0, inspectorWidth = 180, inspectorReveal = f)
        val full = at(1f)
        for (f in listOf(.312f, .55f, .8f, 1f, .48f)) {
            val sample = at(f)
            assertEquals(180, sample.inspectorContentWidth)
            val visible = checkNotNull(sample.inspector)
            assertEquals((180 * f).toInt(), visible.width)
            assertEquals(full.inspector!!.right, visible.right)
        }
        val small = StellarWorkbenchLayout.measure(320, 240, true, true, 0)
        assertEquals(small.inspector!!.width, small.inspectorContentWidth)
        val obstruction = WorkbenchArea(650, 0, 70, 450)
        assertEquals(full.excluding(obstruction).inspectorContentWidth, at(.8f).excluding(obstruction).inspectorContentWidth)
    }

    @Test fun `live cap reads the synchronized long independently of settled and admitted jobs`() {
        val snapshot = CompoundTag().apply {
            putLong("parallel", 0L)
            putLong("lastSettledParallel", 1L)
        }
        assertNull(StellarEngineeringInspection.parallelCap(snapshot))
        snapshot.putString("theoretical", "64")
        assertNull(StellarEngineeringInspection.parallelCap(snapshot))
        for (cap in listOf(0L, 64L, Long.MAX_VALUE)) {
            snapshot.putLong("theoretical", cap)
            val contents = StellarEngineeringInspection.parallelCap(snapshot)!!.contents as TranslatableContents
            assertTrue(contents.key.endsWith(".parallel_current_cap"))
            assertArrayEquals(arrayOf<Any>(cap), contents.args)
        }
    }

    @Test fun `stellar tooltip clears the real photosphere or disappears without covering controls`() {
        for ((viewport, cx, cy, radius) in listOf(
                listOf(410,224,168,115), listOf(250,95,100,57), listOf(310,240,135,72))) {
            val canvas = WorkbenchArea(0, 0, viewport, 305)
            val note = StellarEngineeringInspection.outsideSurface(canvas, cx, cy, radius, radius, 60)
            assertNotNull(note)
            val box = note!!
            assertTrue(box.x >= canvas.x && box.right <= canvas.right && box.y >= canvas.y + 18 && box.bottom <= canvas.bottom)
            assertTrue(box.right < cx-radius || box.x > cx+radius || box.bottom < cy-radius || box.y > cy+radius)
        }
        assertNull(StellarEngineeringInspection.outsideSurface(WorkbenchArea(0,0,80,60),40,30,45,35,71))
        assertNull(StellarEngineeringInspection.outsideSurface(WorkbenchArea(0,0,320,220),160,110,0,0,60))
    }

    @Test fun `visible notice never collides with an interactive panel or native advancement stack`() {
        var shown = 0
        for ((width,height) in listOf(320 to 240,396 to 248,528 to 300,720 to 450,960 to 540)) {
            for (showInspector in listOf(false,true)) {
                val ui=StellarWorkbenchLayout.measure(width,height,false,showInspector,0)
                if (ui.inspectorDrawer) continue // Open drawer blocks notices; else regular compact geometry.
                val slot=ui.cultureNotice(width,9) ?: continue
                shown++
                val after=ui.withCultureNotice(slot)
                val excluded=listOfNotNull(after.header,after.navigation,after.dock,after.workspace,after.inspector,
                    WorkbenchArea(width - 160,0,160,160))
                assertTrue(excluded.none(slot::overlaps), "overlap at ${width}x$height: $slot")
                assertTrue(slot.width >= 120 && slot.height >= 50)
                assertTrue(slot.x>=0 && slot.right<=width && slot.y>=0 && slot.bottom<=height)
            }
        }
        assertTrue(shown >= 5)
    }
    @Test fun `actual native one to five slot toasts leave primary controls and content usable`() {
        for ((w,h) in listOf(320 to 240,396 to 248,528 to 300,720 to 450,960 to 540)) {
            for (rows in 1..5) for (toastWidth in listOf(160,192,240)) {
                val mask=WorkbenchArea(w-toastWidth,0,toastWidth,rows*32)
                val base=StellarWorkbenchLayout.measure(w,h,false,true,0)
                val safe=base.excluding(mask)
                for (r in listOfNotNull(safe.header,safe.navigation,safe.workspace,safe.inspector,safe.dock,safe.inventory,safe.inspectorHandle))
                    assertFalse(r.overlaps(mask), "native toast collision on ${w}x${h} rows=$rows: $r")
                assertTrue(safe.dock.width >= 90 && safe.dock.height >= 18)
                if (w == 320 && toastWidth == 160) {
                    assertTrue(safe.header.width >= 116 && safe.workspace.width >= 60 && safe.workspace.height >= 42)
                    assertEquals(base.dock,safe.dock)
                }
            }
        }
    }

    @Test fun `narrow and short clients defer rather than overwrite controls`() {
        val ui=StellarWorkbenchLayout.measure(320,240,true,false,0)
        assertNull(ui.cultureNotice(320,9))
        assertNull(StellarWorkbenchLayout.measure(280,182,true,false,0).cultureNotice(280,9))
    }
}
