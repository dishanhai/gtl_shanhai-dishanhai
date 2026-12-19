package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.client.gui.terminal.StellarStyle
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import kotlin.math.pow

class AsteriaConsoleLayoutTest {
    @Test fun brightestSkyStillLeavesContrastForSecondaryTextAndWarnings() {
        val style = StellarStyle.MINE
        val face = style.surface(false)
        val opacity = face ushr 24
        assertTrue(opacity in 1..178, "Leave at least 30% of the scene visible")
        assertEquals(255,style.surface(true) ushr 24)
        assertEquals(StellarStyle.STAR.panel,StellarStyle.STAR.surface(false))
        fun luminance(rgb: Int, alpha: Int = 255): Double {
            fun channel(shift: Int): Double {
                val ink = rgb ushr shift and 255
                val value = kotlin.math.ceil(255-alpha+ink*alpha/255.0)/255.0
                return if (value <= .04045) value/12.92 else ((value+.055)/1.055).pow(2.4)
            }
            return .2126*channel(16)+.7152*channel(8)+.0722*channel(0)
        }
        val brightest = luminance(face,opacity)
        for (ink in listOf(style.text,style.muted,style.accent,style.warm,style.good,style.alert)) {
            assertEquals(255,ink ushr 24)
            assertTrue((luminance(ink)+.05)/(brightest+.05)>=4.5,ink.toUInt().toString(16))
        }
    }

    @Test fun recipeIdentityTotalsAndActionsStayPinnedAroundTheLongestFlowList() {
        for ((width,height) in listOf(320 to 240,640 to 400,480 to 300,960 to 600,1280 to 720,480 to 800)) {
            for (drawer in listOf(0f, .5f, 1f)) {
                val l = ConsoleLayout(width,height,false,true,drawer=drawer)
                val fixed = listOf(l.recipeHeader,l.energy,l.flowList) + (0..2).map(l::recipeAction)
                assertTrue(fixed.all(l.main::contains))
                for (i in fixed.indices) assertTrue(fixed.drop(i+1).none(fixed[i]::overlaps))
                assertTrue(l.flowList.width >= 330)
                assertTrue(l.flowList.height >= 28+4*38)
                val list = ConsoleList()
                val area = l.flowList.copy(height=l.flowList.height-28-20-26)
                list.layout(area,16,38)
                list.key(org.lwjgl.glfw.GLFW.GLFW_KEY_END)
                assertEquals(16,minOf(16,list.first+list.visible))
                list.layout(area,1,38)
                assertEquals(0,list.first)
                assertFalse(list.grab(area.right-4.0,area.y+3.0))
            }
        }
    }

    @Test fun cockpitActionsAndReadingsRemainDistinctDuringResizeAndDrawerMotion() {
        for ((width,height) in listOf(320 to 240,640 to 400,720 to 504,790 to 504,1280 to 720,480 to 800)) {
            for (drawer in listOf(0f,.5f,1f)) {
                val l = ConsoleLayout(width,height,false,true,drawer=drawer)
                val nav = Page.entries.indices.map(l::tab)
                val actions = (0..3).map(l::dockAction)
                val stages = (0..4).map { l.milestone(it,5) }
                val meters = (0..2).map(l::parallelReading)
                assertTrue(nav.all(l.navigation::contains))
                assertTrue(actions.all(l.dock::contains))
                assertTrue((stages+meters).all(l.main::contains))
                assertTrue(meters.all { it.width>=110 })
                for (row in listOf(nav,actions,stages,meters))
                    assertTrue(row.zipWithNext().none { (a,b) -> a.overlaps(b) })
                assertTrue(stages.none { stage -> meters.any(stage::overlaps) })
                assertFalse(l.main.overlaps(l.navigation))
                val x = l.panelFocusX*l.w
                val y = (1f-l.panelFocusY)*l.h
                assertTrue(x>0f && x<l.main.x && y>l.navigation.bottom && y<l.dock.y)
                if (width>=height) assertTrue(x>=l.h*.091f && x+l.h*.091f<=l.main.x)
            }
        }
    }

    @Test fun everySkyIncludingTheRingedDefaultHasItsOwnButtonInThePreferenceSheet() {
        assertEquals(10,RINGED_SKY)
        assertEquals(12,SKY_COUNT)
        for ((width,height) in listOf(320 to 240,640 to 400,1280 to 720)) {
            val l = ConsoleLayout(width,height,false,true)
            for (lift in listOf(0,16)) {
                val sheet = l.sheet(lift)
                assertTrue(sheet.x>=0 && sheet.y>=0 && sheet.right<=l.w && sheet.bottom<=l.h)
                val buttons = (1..SKY_COUNT).map { l.skyChoice(sheet,it) }
                assertTrue(buttons.all { sheet.contains(it) && it.width>=30 && it.height>=24 })
                assertTrue(buttons.zipWithNext().all { (a,b) -> a.right < b.x })
            }
        }
    }

    @Test fun toolsReadingsAndDockStaySeparateAtEachScale() {
        for ((width,height) in listOf(320 to 240,360 to 210,640 to 360,640 to 400,1280 to 720,480 to 800)) {
            for (inspector in listOf(false,true)) {
                val l = ConsoleLayout(width,height,false,inspector)
                assertTrue(l.main.width >= 181 + 128)
                assertTrue(l.main.contains(l.scene))
                assertFalse(l.dock.overlaps(l.main))
                assertTrue(l.dock.bottom*l.scale <= height && l.dock.right*l.scale <= width)
                assertTrue(l.side.contains(l.seek))
                if (inspector) assertFalse(l.side.overlaps(l.main))
            }
            assertTrue(ConsoleLayout(width,height,true,true).scene.width > ConsoleLayout(width,height,false,true).scene.width)
        }
    }
}
