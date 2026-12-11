package com.dishanhai.gt_shanhai.client.gui.chaos

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosArchiveInvocationTest {
    @Test fun comparisonAndCertificationRestoreTheirOwnOverflowEntryAndPage() {
        for((id,offset) in listOf("trialPage" to 1,"certification" to 2)) {
            val back=ChaosArchiveInvocation(id,offset).restore(direct=false,overflow=true)
            assertEquals("tool.$id",back.focus)
            assertEquals(offset,back.offset)
            assertEquals(offset,ChaosShellLayout.toolWindowOffset(back.offset!!,4,1,offset))
        }
    }

    @Test fun resizingKeepsTheReturnActionReachableAndDoesNotDiscardAValidMenuOffset() {
        assertEquals(2,ChaosShellLayout.toolWindowOffset(2,6,3,3))
        assertEquals(3,ChaosShellLayout.toolWindowOffset(2,6,2,4))
        assertEquals(1,ChaosShellLayout.toolWindowOffset(4,4,2,1))
        assertEquals(0,ChaosShellLayout.toolWindowOffset(2,1,1,0))
        val call=ChaosArchiveInvocation("certification",2)
        assertEquals(ChaosArchiveInvocation.Return("certification"),call.restore(direct=true,overflow=false))
        assertEquals(ChaosArchiveInvocation.Return("tools"),call.restore(direct=false,overflow=false))
        assertEquals(ChaosArchiveInvocation.Return("tool.certification",0),
            ChaosArchiveInvocation("certification").restore(direct=false,overflow=true))
    }
}
