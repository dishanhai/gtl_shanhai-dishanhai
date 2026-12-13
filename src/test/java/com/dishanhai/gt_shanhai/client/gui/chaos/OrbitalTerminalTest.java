package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OrbitalTerminalTest {
    private static OrbitalTerminalPacket packet(long seq,long tick,boolean online,CompoundTag fields){
        return new OrbitalTerminalPacket(new ResourceLocation("minecraft:overworld"),BlockPos.ZERO,1234,seq,tick,Math.max(tick,0),seq==1,online,0,OrbitalTerminalPacket.Result.NONE,fields);}
    @Test void operatorEvidenceDoesNotPromoteConnectingOrOldFaultsToCurrentFaults(){
        var v=new TerminalTelemetry();
        assertEquals("unknown",v.operatorEvidence(200));
        var f=new CompoundTag();f.putBoolean("formed",true);f.putString("state","fault");f.putLong("faultPos",123L);
        v.accept(packet(1,20,true,f),200);
        assertEquals("fault",v.operatorEvidence(200));
        assertEquals("stale",v.operatorEvidence(5300));
    }

    @Test void deltaKeepsExactLedgerAndNeverConvertsMissingToZero(){
        var view=new TerminalTelemetry();var fields=new CompoundTag();fields.putLong("completed",Long.MAX_VALUE);fields.putInt("load",83);fields.putString("state","stable");
        assertTrue(view.accept(packet(1,100,true,fields),1));assertEquals("9223372036854775807",view.numberText("completed"));assertEquals("—",view.numberText("branchesProcessed"));
        var d=new CompoundTag();d.putInt("branchesProcessed",0);var rm=new CompoundTag();rm.putBoolean("completed",true);d.put("_removed",rm);
        assertTrue(view.accept(packet(2,100,true,d),51));assertEquals("—",view.numberText("completed"));assertEquals("0",view.numberText("branchesProcessed"));
        assertEquals(1,view.samples.size());assertEquals(1,view.events.size());}
    @Test void refusesGapsDuplicatesAndLateData(){
        var v=new TerminalTelemetry();v.accept(packet(1,5,true,new CompoundTag()),0);
        assertFalse(v.accept(packet(1,5,true,new CompoundTag()),4));
        assertFalse(v.accept(packet(3,8,true,new CompoundTag()),5));assertEquals(TerminalTelemetry.Link.DISCONNECTED,v.link(5));
        assertFalse(v.accept(packet(2,7,true,new CompoundTag()),8));}
    @Test void staleDisconnectedAndUnknownHaveDistinctStates(){
        var v=new TerminalTelemetry();assertEquals(TerminalTelemetry.Link.CONNECTING,v.link(0));
        v.accept(packet(1,-1,true,new CompoundTag()),35);assertEquals(TerminalTelemetry.Link.LIVE,v.link(35));assertFalse(v.valid(35));
        assertEquals(TerminalTelemetry.Link.STALE,v.link(7000));v.accept(packet(2,-1,false,new CompoundTag()),7100);assertEquals(TerminalTelemetry.Link.DISCONNECTED,v.link(7100));}
    @Test void historyRetainsOnlyBoundedActualSamples(){
        var v=new TerminalTelemetry();
        for(int i=1;i<=300;i++){var d=new CompoundTag();d.putInt("load",i%100);d.putString("state",i%2==0?"stable":"high");v.accept(packet(i,i,true,d),i);}
        assertEquals(90,v.samples.size());assertEquals(64,v.events.size());assertEquals(211,v.samples.getFirst().tick());}
    @Test void topologyPositionsAndMasksComeFromArchive(){
        var all=OrbitalTerminalTopology.parts();assertEquals(86,all.size());assertEquals(all.size(),all.stream().map(OrbitalTerminalTopology.Part::id).distinct().count());
        var c=all.stream().filter(p->p.id().equals("controller")).findFirst().orElseThrow();assertEquals(BlockPos.ZERO,OrbitalTerminalTopology.origin(c.offset()));assertNull(c.field());
        assertTrue(all.stream().filter(p->p.field()!=null).allMatch(p->p.bit()>=0&&p.bit()<32));}
    @Test void cancelledBeforeSubmissionDoesNotBorrowThePreviousReceiptId(){
        var c=new TerminalControl();
        c.arm(false,2);
        var first=c.submit(7,1);
        assertEquals(first.id(),c.displayedReceipt().id());
        c.receipt(first.id(),OrbitalTerminalPacket.Result.CONFLICT,2);
        c.arm(false,3);
        c.observe(true,true,4);
        assertNull(c.displayedReceipt());
        assertEquals("ack.conflict",c.receiptKey());
        assertEquals(first.id(),c.history().getFirst().id());
        c.arm(true,4);
        var next=c.submit(7,3);
        assertEquals(first.id()+1,next.id());
        assertEquals(next.id(),c.displayedReceipt().id());
    }

    @Test void confirmationIsFrozenAndHeartbeatsAreNotAcknowledgements(){
        var c=new TerminalControl();c.arm(true,34);assertTrue(c.confirmingStop());c.disarm();assertNull(c.submit(7,0));
        c.arm(true,34);c.observe(true,false,35);assertFalse(c.armed());assertNull(c.submit(7,0));
        c.arm(false,35);assertFalse(c.confirmingStop());var req=c.submit(7,100);assertEquals(OrbitalTerminalPacket.Action.START,req.action());assertEquals(35,req.expectedRevision());
        c.receipt(0,OrbitalTerminalPacket.Result.NONE,200);c.receipt(req.id()+1,OrbitalTerminalPacket.Result.APPLIED,200);assertTrue(c.pending());
        c.receipt(req.id(),OrbitalTerminalPacket.Result.DENIED,200);assertEquals("denied",c.outcome);assertFalse(c.pending());
        c.arm(true,35);req=c.submit(7,120);c.tick(5120);assertEquals("timeout",c.outcome);assertFalse(c.pending());
        c.receipt(req.id(),OrbitalTerminalPacket.Result.APPLIED,5200);assertEquals("applied",c.outcome);assertTrue(c.history().get(1).late());
    }
    @Test void terminalReceiptRetainsEveryRealRejectionAndTimeoutNeverSendsAgain(){
        var c=new TerminalControl();
        long prior=0;
        for(var result : new OrbitalTerminalPacket.Result[]{OrbitalTerminalPacket.Result.CONFLICT,
                OrbitalTerminalPacket.Result.DENIED,OrbitalTerminalPacket.Result.STALE,OrbitalTerminalPacket.Result.THROTTLED}){
            c.arm(true,1);var req=c.submit(7,100);
            assertEquals(++prior,req.id());
            assertEquals("ack.pending",c.receiptKey());
            c.receipt(req.id(),result,200);
            assertEquals("ack."+result.name().toLowerCase(java.util.Locale.ROOT),c.receiptKey());
        }
        c.arm(true,1);var req=c.submit(7,100);
        c.tick(5100);c.tick(10000);
        assertEquals(req.id(),c.sequence());
        assertEquals("ack.timeout",c.receiptKey());
        assertNull(c.submit(7,10001));
    }
    @Test void lateReceiptIsAttributedOnceInBoundedHistoryAndNeverRearmsClosedSessions(){
        var c=new TerminalControl(); c.arm(false,33); var a=c.submit(7,0);
        c.tick(5000); c.arm(true,35); var b=c.submit(7,5010);
        assertNull(c.receipt(1234,OrbitalTerminalPacket.Result.APPLIED,5011));
        var late=c.receipt(a.id(),OrbitalTerminalPacket.Result.DENIED,5012);
        assertTrue(late.late());assertEquals("ack.denied",late.key());assertEquals(5012,late.receivedAt());
        assertEquals("ack.pending",c.receiptKey());
        assertNull(c.receipt(a.id(),OrbitalTerminalPacket.Result.APPLIED,5013));
        var ok=c.receipt(b.id(),OrbitalTerminalPacket.Result.APPLIED,5014);
        assertFalse(ok.late());assertEquals("ack.stop_applied",ok.key());
        for(int i=0;i<25;i++) {c.arm(true,40+i); var r=c.submit(7,6000+i);c.receipt(r.id(),OrbitalTerminalPacket.Result.DENIED,6000+i);}
        assertEquals(16,c.history().size());assertFalse(c.matches(a.id()));
        c.arm(false,42); var last=c.submit(7,9000);c.close();assertTrue(c.history().isEmpty());
        assertNull(c.receipt(last.id(),OrbitalTerminalPacket.Result.APPLIED,10000)); assertFalse(c.pending());
    }
    @Test void lateArrivalBeforeNextClientTickStillKeepsItsRealTiming(){
        var c=new TerminalControl();c.arm(false,33);var a=c.submit(7,100);
        assertTrue(c.receipt(a.id(),OrbitalTerminalPacket.Result.APPLIED,5100).late());
        assertEquals("ack.start_applied",c.receiptKey());assertFalse(c.armed());
    }
    @Test void acceptedReceiptsDescribeTheSubmittedActionRatherThanCurrentTelemetry(){
        var c=new TerminalControl();
        assertEquals("ack.",c.receiptKey());
        c.arm(true,80);var stop=c.submit(7,100);
        c.observe(true,true,81); // A heartbeat is neither a receipt nor proof of shutdown.
        assertEquals("ack.pending",c.receiptKey());
        c.receipt(stop.id(),OrbitalTerminalPacket.Result.APPLIED,200);
        assertEquals("ack.stop_applied",c.receiptKey());
        c.arm(false,81);var start=c.submit(7,200);
        c.receipt(stop.id(),OrbitalTerminalPacket.Result.APPLIED,200);
        assertEquals("ack.pending",c.receiptKey());
        c.receipt(start.id(),OrbitalTerminalPacket.Result.APPLIED,200);
        assertEquals("ack.start_applied",c.receiptKey());
    }
    @Test void freshHeartbeatDoesNotResurrectStaleSample(){
        var v=new TerminalTelemetry();var a=new CompoundTag();a.putBoolean("formed",true);v.accept(packet(1,8,true,a),99);assertTrue(v.valid(99));
        v.accept(new OrbitalTerminalPacket(new ResourceLocation("minecraft:overworld"),BlockPos.ZERO,1234,2,8,500,false,true,0,OrbitalTerminalPacket.Result.NONE,new CompoundTag()),200);
        assertEquals(TerminalTelemetry.Link.LIVE,v.link(201));assertFalse(v.valid(201));
    }
    @Test void casDetectsTwoUsersAndABA(){
        var applied=OrbitalTerminalPacket.Result.APPLIED;var conflict=OrbitalTerminalPacket.Result.CONFLICT;
        assertEquals(applied,com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalSessions.checkChange(1,1,true,false,100,101));
        assertEquals(conflict,com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalSessions.checkChange(1,3,true,false,100,101));
        assertEquals(OrbitalTerminalPacket.Result.STALE,com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalSessions.checkChange(1,1,true,false,5,200));
    }
    @Test void networkRoutesAndNodeActivityAreDerivedFromProductionMappings(){
        var links=OrbitalTerminalTopology.routes();assertEquals(24,links.size());assertEquals(24,links.stream().map(OrbitalTerminalTopology.Route::bit).distinct().count());
        var data=new CompoundTag();var node=OrbitalTerminalTopology.parts().stream().filter(p->p.group().equals("node")).findFirst().orElseThrow();
        assertEquals(-1,OrbitalTerminalTopology.activeMask(node,data));data.putInt("dysonActive",1<<(8+node.bit()));assertNotEquals(0,OrbitalTerminalTopology.activeMask(node,data)&(1<<node.bit()));
    }
    @Test void axisEnergyDysonRoutesAndSampleQueueAreIndependent(){
        var v=new TerminalTelemetry();var d=new CompoundTag();
        d.putInt("extracted",7);d.putInt("bufferEnergy",4);d.putInt("dysonDelivered",24);d.putInt("dysonSpent",2);d.putInt("pending",5);
        v.accept(packet(1,10,true,d),50);assertEquals(new TerminalTelemetry.Power(7L,4L,24L,2L),v.power());assertEquals(5L,v.number("pending"));
        var warm=new CompoundTag();warm.putInt("bufferEnergy",0);warm.putInt("extracted",6);warm.putInt("dysonDelivered",0);warm.putInt("dysonSpent",0);
        v.accept(packet(2,30,true,warm),1050);assertEquals(new TerminalTelemetry.Power(6L,0L,0L,0L),v.power());
    }
    @Test void unregisteredFaultUsesItsObservedTickAndDoesNotBecomeAuthoritative(){
        var v=new TerminalTelemetry();var d=new CompoundTag();d.putString("state","fault");d.putLong("faultPos",BlockPos.ZERO.asLong());
        v.accept(new OrbitalTerminalPacket(new ResourceLocation("minecraft:overworld"),BlockPos.ZERO,1234,1,10,900,true,true,0,OrbitalTerminalPacket.Result.NONE,d),0);
        assertEquals(10,v.events.peekFirst().tick());assertFalse(v.fresh(0));assertFalse(v.valid(0));
    }
    @Test void operatorConditionsAreReportedNotGuessedFromAnEmptyBuffer(){
        var t=new TerminalTelemetry();var d=t.data;t.connected=true;t.sequence=1;t.receipt=0;t.snapshotReceipt=0;t.sampled=10;t.serverTick=10;
        d.putBoolean("formed",true);d.putString("state","confinement");d.putBoolean("energized",false);d.putInt("bufferEnergy",0);
        assertEquals("calibrating",t.operatorEvidence(100));d.putString("state","protected");
        assertEquals("supply",t.operatorEvidence(100));d.putBoolean("energized",true);assertEquals("partial",t.operatorEvidence(100));
        d.remove("energized");assertEquals("protect",t.operatorEvidence(100));d.putString("state","stable");assertEquals("none",t.operatorEvidence(100));
        d.putLong("faultPos",0);assertEquals("fault",t.operatorEvidence(100));assertEquals("stale",t.operatorEvidence(5200));
        t.connected=false;assertEquals("link",t.operatorEvidence(5300));t.connected=true;d.remove("faultPos");
        d.putBoolean("formed",false);assertEquals("structure",t.operatorEvidence(100));
    }
    @Test void unknownOrMissingServerStateIsNotSuccess(){
        var v=new TerminalTelemetry();v.connected=true;v.sequence=1;v.receipt=0;v.snapshotReceipt=0;v.sampled=60;v.serverTick=60;
        v.data.putBoolean("formed",true);
        assertEquals("unknown",v.operatorEvidence(25));v.data.putString("state","future_mode");
        assertEquals("unknown",v.operatorEvidence(25));v.data.putString("state","local_offline");
        assertEquals("offline",v.operatorEvidence(25));v.data.putString("state","dormant");
        assertEquals("unknown",v.operatorEvidence(25));v.data.putBoolean("enabled",false);assertEquals("disabled",v.operatorEvidence(25));
        v.data.putString("state","stable");assertEquals("none",v.operatorEvidence(25));
    }
}
