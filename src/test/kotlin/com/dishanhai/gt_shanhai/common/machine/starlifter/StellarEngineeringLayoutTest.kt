package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.contents.TranslatableContents
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StellarEngineeringLayoutTest {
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
