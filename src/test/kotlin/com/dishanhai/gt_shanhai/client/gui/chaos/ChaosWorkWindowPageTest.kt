package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.ResourceLocation
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosWorkWindowPageTest {
    private fun field(component: Component) = (component.contents as TranslatableContents).key.substringAfter("chaos_terminal.")
    private fun packet(sequence: Long,tick: Long,tag: CompoundTag) = OrbitalTerminalPacket(
        ResourceLocation("minecraft","overworld"),BlockPos.ZERO,9,sequence,tick,tick,sequence==1L,true,
        0,OrbitalTerminalPacket.Result.NONE,tag)
    private fun load(live: TerminalTelemetry, sequence: Long=1,tick:Long=120,tag: CompoundTag) {
        assertTrue(live.accept(packet(sequence,tick,tag),100+sequence))
    }
    private fun page(live: TerminalTelemetry,now:Long=110) = ChaosWorkWindowPage(ChaosDataEvidence(live,now,ChaosWorkbenchReadings(live,now)))
    private fun window(tick: Long=120,status:String="settled") = CompoundTag().apply {
        putInt("v",1); putLong("tick",tick); putInt("periodTicks",20); putString("status",status)
    }

    @Test fun partialLedgerDistinguishesZeroMissingAndStaleAndNeverBuildsFakeSpendShares() {
        val live=TerminalTelemetry()
        load(live,tag=CompoundTag().apply {
            putBoolean("formed",true)
            put("workWindow",window().apply {
                putInt("drawInternal",0); putInt("confinementSpent",6); putInt("workSpent",0)
                putInt("bufferBefore",14); putInt("bufferAfter",8)
            })
        })
        val livePage=page(live)
        assertEquals("0",livePage.energy(true).first().rendered().string)
        assertEquals("workbench.unreported",field(livePage.energy(true)[2].rendered()))
        assertNull(livePage.currentSpend())
        assertEquals("ops.transition",field(livePage.transition("bufferBefore","bufferAfter")))
        val stale=page(live,20_000)
        assertEquals("lastValue",field(stale.energy(true).first().rendered()))
        assertEquals("lastValue",field(stale.transition("bufferBefore","bufferAfter")))
        assertNull(stale.currentSpend())
    }

    @Test fun validZeroSpendAndCommissioningUseDifferentEvidenceStates() {
        val live=TerminalTelemetry()
        load(live,tag=CompoundTag().apply {
            putBoolean("formed",true)
            put("workWindow",window().apply {
                putInt("confinementSpent",0); putInt("fieldSpent",0); putInt("workSpent",0)
            })
        })
        assertEquals(listOf(0,0,0),page(live).currentSpend())
        load(live,sequence=2,tick=140,tag=CompoundTag().apply {
            put("workWindow",window(140,"commissioning").apply { putInt("fieldSpent",0) })
        })
        assertNull(page(live).currentSpend())
        assertEquals(ChaosDataValidity.UNAVAILABLE,page(live).energy(true)[2].reading.validity)
    }

    @Test fun headSampleDoesNotConfuseFirstBranchWithAnEmptyQueueOrLostEvidence() {
        val live=TerminalTelemetry()
        fun update(seq:Long,n:Int,cursor:Int?) = load(live,seq,100+seq*20,CompoundTag().apply {
            putBoolean("formed",true); putInt("pending",n)
            if(cursor!=null) putInt("branchCursor",cursor)
        })
        update(1,0,null)
        assertEquals(ChaosDataEvidence.Head(false,null),page(live).head())
        update(2,1,null)
        assertEquals(ChaosDataEvidence.Head(true,null),page(live).head())
        update(3,1,0)
        assertEquals(ChaosDataEvidence.Head(true,0),page(live).head())
        update(4,1,64)
        assertEquals(ChaosDataEvidence.Head(true,null),page(live).head())
        assertNull(page(live,20_000).head())
    }

    @Test fun onlyConfirmedAdjacentMachineSamplesConnectOnTheChart() {
        val live=TerminalTelemetry()
        for ((i,t) in listOf(120L,140L,180L,200L,220L,240L).withIndex()) load(live,i+1L,t,CompoundTag().apply {
            putBoolean("formed",true); putInt("load",if(t==220L)102 else i*10)
        })
        val points=page(live).evidence.loadTrend()
        assertEquals(listOf(120L,140L,180L,200L,240L),points.map { it.tick })
        assertEquals(listOf(false,true,false,true,false),points.map { it.continues })
    }

    @Test fun controllerBufferRemainsRealWhenTheMachineIsNotFormedAndCountsKeepLongPrecision() {
        val live=TerminalTelemetry()
        load(live,tag=CompoundTag().apply {
            putBoolean("formed",false); putInt("bufferEnergy",0); putLong("completed",Long.MAX_VALUE)
        })
        val data=page(live).evidence
        assertEquals(ChaosDataSource.CONTROLLER,data.number("bufferEnergy").source)
        assertEquals(ChaosDataValidity.CURRENT,data.number("bufferEnergy").validity)
        assertEquals(0L,data.number("bufferEnergy").value)
        assertEquals(Long.MAX_VALUE,data.settlement().completed.value)
        assertEquals(ChaosDataValidity.STALE,data.settlement().completed.validity)
        assertNull(data.settlement().paths)
    }
}
