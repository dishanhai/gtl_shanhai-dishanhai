package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.client.gui.chaos.TerminalTelemetry;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrbitalResearchProofTest {
    private static CompoundTag oldArchive(long completed) {
        var s=new CompoundTag();
        s.putBoolean("enabled",true); s.putBoolean("initialized",true); s.putBoolean("startupComplete",true);
        s.putLong("completed",completed);
        return s;
    }
    private static OrbitalComputation load(CompoundTag s) {
        var l=new OrbitalComputation(); l.read(s); return l;
    }
    private static void offer(OrbitalComputation l,int n) {
        for(int i=0;i<n;i++) assertTrue(l.offer((i%2)*2));
    }
    private static CompoundTag sample(OrbitalComputation l,long tick,int axes,int perAxis) {
        l.advanceRift(tick,true,true,false,5740,0x5eedL,axes,perAxis,4,false);
        return l.workWindowSnapshot();
    }
    private static CompoundTag proofV(int version,int bits) {
        var x=new CompoundTag();
        x.putInt("v",version); x.putInt("bits",bits); x.putBoolean("partialHistory",false);
        return x;
    }
    @Test void freshSiteAndOldHugeTotalDoNotInventUpperQualifications() {
        var fresh=new OrbitalComputation().researchProofSnapshot();
        assertFalse(fresh.getBoolean("partialHistory")); assertFalse(fresh.getBoolean("first"));
        var old=load(oldArchive(Long.MAX_VALUE)).researchProofSnapshot();
        assertEquals("recording",old.getString("status"));
        assertTrue(old.getBoolean("first")); assertTrue(old.getBoolean("partialHistory"));
        for(String key: new String[]{"tailWindow","wideWindow","fullWindow","mastered"}) assertFalse(old.getBoolean(key));
    }
    @Test void independentRoutesPersistAcrossReloadAndMayCompleteInEitherOrder() {
        var l=load(oldArchive(0)); offer(l,16);
        assertEquals(64,sample(l,0,6,12).getInt("processedBranches"));
        var p=l.researchProofSnapshot();
        assertTrue(p.getBoolean("first")); assertTrue(p.getBoolean("wideWindow")); assertTrue(p.getBoolean("fullWindow"));
        assertFalse(p.getBoolean("tailWindow")); assertFalse(p.getBoolean("mastered"));
        assertEquals(60,sample(l,20,6,12).getInt("processedBranches"));
        l=load(l.save());
        assertEquals(p,l.researchProofSnapshot());
        var tail=sample(l,40,6,12);
        assertEquals(4,tail.getInt("processedBranches")); assertEquals(12,tail.getInt("drawInternal"));
        assertTrue(l.researchProofSnapshot().getBoolean("mastered"));
        var rest=l.save(); sample(l,40,6,12); assertEquals(rest,l.save());
        var reverse=load(oldArchive(0)); offer(reverse,1);
        for(int i=0;i<16;i++) sample(reverse,i*20L,6,12);
        var q=reverse.researchProofSnapshot();
        assertTrue(q.getBoolean("tailWindow")); assertFalse(q.getBoolean("wideWindow"));
        offer(reverse,16); sample(reverse,320,6,12);
        assertTrue(reverse.researchProofSnapshot().getBoolean("mastered"));
    }
    @Test void queueProtectedPartialAndNoFieldAreNotEvidenceOfWideExecution() {
        var l=load(oldArchive(0)); offer(l,16);
        assertEquals(0,sample(l,0,6,1).getInt("processedBranches"));
        var limited=sample(l,20,2,12);
        assertTrue(limited.getInt("processedBranches")>=16);
        assertTrue(limited.getInt("processedBranches")<limited.getInt("requestedBranches"));
        assertFalse(l.researchProofSnapshot().getBoolean("wideWindow"));
        l.advance(40,true,true,false,5740,0x5eedL,6,12,4,false,0);
        assertEquals(0,l.workWindowSnapshot().getInt("processedBranches"));
        assertFalse(l.researchProofSnapshot().getBoolean("fullWindow"));
    }
    @Test void futureOrCorruptDataIsNotLeakedOrReplacedWithMadeUpResults() {
        var future=proofV(8,31); future.putString("futurePayload","opaque");
        var noBits=proofV(1,0); noBits.remove("bits");
        var wrongHistory=proofV(1,0); wrongHistory.putString("partialHistory","true");
        for(Tag raw : new Tag[]{future,noBits,proofV(0,0),proofV(1,-1),proofV(1,8),wrongHistory,IntTag.valueOf(7)}) {
            var s=oldArchive(12); s.put("researchProof",raw.copy()); var l=load(s);
            offer(l,16); sample(l,0,6,12);
            assertEquals(13,l.save().getLong("completed"));
            var p=l.researchProofSnapshot();
            assertEquals(raw==future?"unsupported":"invalid",p.getString("status")); assertTrue(p.getBoolean("first"));
            assertFalse(p.contains("wideWindow")); assertFalse(p.contains("futurePayload")); assertFalse(p.contains("bits"));
            assertEquals(raw,l.save().get("researchProof"));
        }
        for(int bits:new int[]{1,2,4}) {
            var s=oldArchive(0); s.put("researchProof",proofV(1,bits));
            var p=load(s).researchProofSnapshot();
            assertEquals(bits==2?"recording":"invalid",p.getString("status"));
        }
    }
    @Test void proofSurvivesActualTerminalPacketCodecAndClientReducerWithoutDuplicateCredit() {
        var l=load(oldArchive(0)); offer(l,16);
        var w=sample(l,100,6,12); var delta=new CompoundTag(); delta.put("workWindow",w);
        delta.putBoolean("formed",true); delta.put("researchProof",l.researchProofSnapshot());
        var packet=new OrbitalTerminalPacket(new ResourceLocation("minecraft","the_end"),new BlockPos(-4,64,8),
                998L,1L,100L,102L,true,true,0L,OrbitalTerminalPacket.Result.NONE,delta);
        var b=new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(b);
            var actual=new OrbitalTerminalPacket(b); assertEquals(packet,actual);
            var client=new TerminalTelemetry(); assertTrue(client.accept(actual,0,102));
            assertEquals(l.researchProofSnapshot(),client.data.getCompound("researchProof"));
            assertFalse(client.accept(actual,1,103));
            assertEquals(1,l.save().getLong("completed")); assertEquals(15,w.getInt("backlogAfter"));
        } finally { b.release(); }
    }
}
