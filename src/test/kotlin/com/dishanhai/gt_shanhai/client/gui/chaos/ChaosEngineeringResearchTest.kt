package com.dishanhai.gt_shanhai.client.gui.chaos

import net.minecraft.nbt.CompoundTag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class ChaosEngineeringResearchTest {
    private fun snapshot(status:String, partial:Boolean=false)=CompoundTag().apply {
        putLong("completed",17);put("researchProof",CompoundTag().apply {
            putInt("v",1);putString("status",status);putBoolean("first",true);putBoolean("partialHistory",partial)
            putBoolean("tailWindow",true);putBoolean("wideWindow",false);putBoolean("fullWindow",true);putBoolean("mastered",false)
        })
    }
    @Test fun historicalSiteCanProveFirstWithoutImaginaryWindowHistory() {
        val data=CompoundTag().apply { putLong("completed",17) }
        val p=ChaosEngineeringResearch.proof(data,true)
        assertEquals(true,p.first);assertNull(p.tail);assertNull(p.wide);assertFalse(p.recording)
        assertNull(ChaosEngineeringResearch.proof(data,false).first)
    }
    @Test fun newSchemaIsNotInterpretedAsFalseAndUnsupportedPayloadNeverGrantsLenses() {
        val data=snapshot("unsupported");assertNull(ChaosEngineeringResearch.proof(data,true).full)
        data.getCompound("researchProof").putInt("v",99)
        assertEquals(true,ChaosEngineeringResearch.proof(data,true).first)
        assertNull(ChaosEngineeringResearch.proof(data,true).tail)
        data.getCompound("researchProof").putInt("v",1)
        data.getCompound("researchProof").putString("status","invalid")
        assertFalse(ChaosEngineeringResearch.proof(data,true).recording)
    }
    @Test fun priorWindowIsRememberedButMasteryRequiresBothBranchesAndFull() {
        val data=snapshot("recording",true)
        val p=ChaosEngineeringResearch.proof(data,true)
        assertTrue(p.partialHistory);assertEquals(true,p.full);assertEquals(false,p.wide);assertEquals(false,p.mastered)
        data.getCompound("researchProof").putBoolean("mastered",true)
        assertNull(ChaosEngineeringResearch.proof(data,true).mastered)
        data.getCompound("researchProof").putBoolean("wideWindow",true)
        assertEquals(true,ChaosEngineeringResearch.proof(data,true).mastered)
        data.getCompound("researchProof").remove("wideWindow")
        assertNull(ChaosEngineeringResearch.proof(data,true).wide)
    }
    @org.junit.jupiter.api.Test fun graphReadsEachNodeFromItsOwnReceiptNotFromAnAdjacentNode() {
        val p=ChaosEngineeringResearch.Proof(first=true,tail=null,wide=false,full=true)
        org.junit.jupiter.api.Assertions.assertEquals(listOf(true,null,false,true),
            ChaosEngineeringResearch.Node.entries.map { it.flag(p) })
        org.junit.jupiter.api.Assertions.assertEquals(4,ChaosEngineeringResearch.Node.entries.map { it.id }.distinct().size)
    }
}
