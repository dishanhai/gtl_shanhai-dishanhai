package com.dishanhai.gt_shanhai.client.gui.chaos

import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.resources.ResourceLocation
import net.minecraft.network.chat.contents.TranslatableContents
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.math.BigInteger

class ChaosFieldManualTest {
    private fun reading(live: TerminalTelemetry, seq: Long, tick: Long, done: Long, head: Int, hits: Int = 0) {
        val payload = CompoundTag().apply { putBoolean("formed", true); putLong("completed",done); putInt("branchCursor",head)
            putInt("load",10); putInt("lastPaths",hits); putString("state","stable") }
        val p=OrbitalTerminalPacket(ResourceLocation("minecraft:overworld"),BlockPos.ZERO,9,seq,tick,tick,seq==1L,true,0,OrbitalTerminalPacket.Result.NONE,payload)
        assertTrue(live.accept(p,100+seq))
    }
    private fun evidence(page: ChaosFieldPage)=(page.lines.last().contents as TranslatableContents).key
    @Test fun demonstrationCrossesBoundaryWithoutDroppingOrDuplicatingHead() {
        val t=ChaosTrial(); val live=TerminalTelemetry()
        reading(live,1,100,17,56)
        assertTrue(t.capture(live,101)); assertFalse(t.capture(live,101))
        reading(live,2,120,18,0)
        val delta=t.rows(live,102).last().contents as TranslatableContents
        assertArrayEquals(arrayOf<Any>("20","8","1"),delta.args)
    }
    @Test fun reconnectDoesNotInventAReceiptOrCarryBetweenScreens() {
        val a=ChaosTrial();val live=TerminalTelemetry()
        assertFalse(a.canCapture(live,1))
        reading(live,1,20,0,4)
        assertTrue(a.capture(live,101));assertFalse(a.capture(live,6101))
        assertTrue(evidence(ChaosFieldManual.page(2,live,101,a)).endsWith(".noReceipt"))
        assertTrue(evidence(ChaosFieldManual.page(2,live,6101,a)).endsWith(".unreported"))
        assertTrue((ChaosTrial().rows(live,101)[0].contents as TranslatableContents).key.endsWith(".empty"))
    }
    @Test fun ledgerResetAndClockRollbackNeverMasqueradeAsNegativeWork() {
        val a=ChaosTrial.Observation(10,1,60)
        assertNull(ChaosTrial.Observation(10,2,0).advancedFrom(a))
        assertNull(ChaosTrial.Observation(11,0,63).advancedFrom(a))
        assertNull(ChaosTrial.Observation(11,1,59).advancedFrom(a))
        assertEquals(BigInteger.valueOf(Long.MAX_VALUE).shiftLeft(6), ChaosTrial.Observation(20,Long.MAX_VALUE,0).advancedFrom(ChaosTrial.Observation(1,0,0)))
    }
    @Test fun fieldEvidenceFollowsRatherThanInterruptsHandbookInstructions() {
        val page=ChaosFieldManual.page(1,TerminalTelemetry(),1,ChaosTrial())
        val keys=page.lines.map { (it.contents as TranslatableContents).key.substringAfter("chaos_terminal.") }
        assertEquals(listOf("manual.purpose.1","manual.action.1","shell.siteEvidence","manual.unreported"),keys)
    }
    @Test fun zeroIsValidOnlyAfterSettlement() {
        val t=ChaosTrial();val live=TerminalTelemetry();reading(live,1,20,1,0,0)
        assertTrue(evidence(ChaosFieldManual.page(2,live,101,t)).endsWith(".paths"))
        for(i in 0 until ChaosFieldManual.COUNT)assertTrue(ChaosFieldManual.page(i,TerminalTelemetry(),0,t).lines.isNotEmpty())
    }
    @Test fun supplyGuidanceCannotSendFieldMachinesToLegacyDysonReceivers() {
        val telemetry=TerminalTelemetry()
        reading(telemetry,1,100,0,0)
        telemetry.data.putString("state","protected")
        telemetry.data.putBoolean("energized",false)
        for((layout,key) in listOf("orbital" to "supply","orbital_rift" to "supply.field",
            "orbital_rift_sealed" to "supply.field","unknown" to "supply.unidentified","" to "supply.unidentified")){
            telemetry.data.putString("layout",layout)
            val r=ChaosWorkbenchReadings(telemetry,101)
            assertEquals("supply",r.condition)
            for(text in listOf(r.explanation,r.compactExplanation))
                assertEquals("gui.gt_shanhai.chaos_terminal.r63.condition.$key",(text.contents as TranslatableContents).key)
        }
    }
}
