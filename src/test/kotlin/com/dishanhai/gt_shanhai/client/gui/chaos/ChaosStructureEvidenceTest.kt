
package com.dishanhai.gt_shanhai.client.gui.chaos

import com.dishanhai.gt_shanhai.client.gui.chaos.ChaosStructureEvidence.State
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCoreHologramMap
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology.Part
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChaosStructureEvidenceTest {
    private val ring = Part("ring_2","ring",BlockPos(2,30,4),"ring_2",0,"ringMask",2)
    private val controller = Part("controller","controller",BlockPos(0,32,9),"core",0,null,-1)
    private val capture = Part("capture_3","capture",BlockPos(9,33,5),"core",0,"captureMask",3)

    @Test fun masksSeparateMissingStaleZeroRetainedAndRecorded() {
        val data=TerminalTelemetry()
        fun get(p: Part=ring,current:Boolean=true) = ChaosStructureEvidence.state(p,data,current,true,false)
        assertEquals(State.UNREPORTED,get())
        data.data.putInt("ringMask",0)
        assertEquals(State.NOT_CURRENT,get(current=false))
        assertEquals(State.NOT_RETAINED,get())
        data.data.putInt("ringMask",4)
        assertEquals(State.RETAINED,get())
        assertEquals(State.NO_SENSOR,get(Part("facility_data","facility",BlockPos.ZERO,"core",0,null,-1)))

        data.data.putInt("captureMask",8)
        assertEquals(State.RETAINED,get(capture))
        data.data.putInt("captureWorkingMask",8)
        assertEquals(State.RECORDED,get(capture))
        data.data.putInt("captureMask",0)
        assertEquals(State.NOT_RETAINED,get(capture))
    }

    @Test fun controllerUsesOwnSnapshotNotWorkSamples() {
        val data=TerminalTelemetry()
        fun get(fresh: Boolean) = ChaosStructureEvidence.state(controller,data,false,fresh,false)
        assertEquals(State.UNREPORTED,get(true))
        data.data.putBoolean("formed",false)
        assertEquals(State.CONTROLLER_UNFORMED,get(true))
        data.data.putBoolean("formed",true)
        assertEquals(State.CONTROLLER_FORMED,get(true))
        assertEquals(State.NOT_CURRENT,get(false))
    }

    @Test fun noNearestAnchorSubstitutionForFault() {
        val parts=listOf(ring,controller,capture)
        val origin=BlockPos(121,128,-57)
        val exact=origin.offset(capture.offset())
        assertSame(capture,ChaosStructureEvidence.anchorAt(parts,origin,exact))
        assertNull(ChaosStructureEvidence.anchorAt(parts,origin,exact.above()))
        assertNull(ChaosStructureEvidence.anchorAt(parts,origin,null))
        assertEquals(State.EXACT_FAULT,
            ChaosStructureEvidence.state(capture,TerminalTelemetry(),false,true,true))
    }

    @Test fun sealedCorePlanMatchesHallArchiveAndOnlySealedPreset() {
        assertEquals(listOf("C1","C2","C3","R1","R2","R3"),OrbitalCoreHologramMap.ROOMS.map { it.label() })
        assertEquals(3, OrbitalCoreHologramMap.ROOMS.count { it.installed() })
        val cases = listOf("orbital" to 86,"orbital_rift" to 62,"orbital_rift_sealed" to 62)
        for ((layout,n) in cases) {
            val tags=CompoundTag().apply { putString("layout",layout) }
            val isRift=OrbitalTerminalTopology.isRift(tags)
            val sealed=OrbitalTerminalTopology.isSealed(tags)
            assertEquals(layout=="orbital_rift_sealed",sealed)
            val parts=OrbitalTerminalTopology.parts(isRift)
            assertEquals(n,parts.size)
            if (sealed) {
                assertEquals(BlockPos(0,32,9),parts.single { it.id()=="controller" }.offset())
                assertFalse(parts.any { it.group()=="shell" })
            }
        }
    }
}

