package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosSkyPlan;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static com.dishanhai.gt_shanhai.common.machine.chaos.ChaosSkyTestFixture.*;
import static org.junit.jupiter.api.Assertions.*;

class ChaosSeededSkyBindingTest {
    @Test void waitingAndFirstSurveyCannotDrawAnyFictionalBodyOrWeather() {
        var p=plan(A,EPOCH);
        var view=ChaosSkyPresentation.decode(ChaosSkyPlan.MODE_PERSONAL,p.encode());
        for (var sky:new ChaosSkyPresentation[]{ChaosSkyPresentation.WAITING,view}) {
            assertFalse(sky.legacy());
            for(int i=0;i<5;i++) assertEquals(0f,sky.weight(i,p.survey()-1,false));
            assertEquals(0f,sky.weather(p.survey()-1,false));
        }
        var bad=ChaosSkyPresentation.decode(ChaosSkyPlan.MODE_PERSONAL,new int[1]);
        assertSame(ChaosSkyPresentation.WAITING,bad);
        assertSame(ChaosSkyPresentation.LEGACY,ChaosSkyPresentation.decode(ChaosSkyPlan.MODE_LEGACY,new int[0]));
    }

    @Test void stagedMotionMaintainsScreenOwnedWeightsAndDirectionsForAnotherViewer() {
        var p=plan(A,EPOCH);
        var a=ChaosSkyPresentation.decode(ChaosSkyPlan.MODE_PERSONAL,p.encode());
        var again=ChaosSkyPresentation.decode(ChaosSkyPlan.MODE_PERSONAL,plan(A,EPOCH).encode());
        var b=ChaosSkyPresentation.decode(ChaosSkyPlan.MODE_PERSONAL,plan(B,EPOCH).encode());
        for(int i=0;i<5;i++) {
            var pose=a.body(i);
            assertEquals(pose,again.body(i));
            assertEquals(p.pose(i).tanRadius(),pose.tanRadius());
            assertEquals(1f,pose.x()*pose.x()+pose.y()*pose.y()+pose.z()*pose.z(),1e-6);
        }
        assertNotEquals(a.body(0),b.body(0));
        for (long tick=p.survey(); tick<p.deep()+p.dwellTicks()*6L;tick++) {
            int count=0;
            for(int i=0;i<5;i++) {
                float w=a.weight(i,tick,false);
                assertEquals(w,again.weight(i,tick,false));
                if(w>0)count++;
                assertEquals((a.roster(tick)&(1<<i))!=0?1f:0f,a.weight(i,tick,true));
            }
            assertTrue(count<=3);
        }
        assertEquals(0,a.ageMillis(p.deep(),Integer.MAX_VALUE,true));
        assertEquals(a.ageMillis(p.deep(),-1,false),again.ageMillis(p.deep(),450_000,false));
    }

    @Test void deltasClearOldPlanOnRemovalDisconnectAndSequenceGap() {
        var t=new TerminalTelemetry();
        assertSame(ChaosSkyPresentation.WAITING,t.sky(true));
        var p=plan(A,-1);
        var begin=new CompoundTag();
        var sky=new CompoundTag();sky.putInt("mode",ChaosSkyPlan.MODE_PERSONAL);sky.putIntArray("plan",p.encode());
        begin.put("sky",sky);
        assertTrue(t.accept(packet(1,true,begin),0,400));
        assertTrue(t.sky(true).ready());
        assertSame(ChaosSkyPresentation.WAITING,t.sky(false));
        var steady=t.sky(true);
        assertEquals(EPOCH+12,t.skyTick(412));
        assertTrue(t.accept(packet(2,true,new CompoundTag()),1,412));
        assertSame(steady,t.sky(true));
        var removed=new CompoundTag();var keys=new CompoundTag();keys.putBoolean("sky",true);removed.put("_removed",keys);
        assertTrue(t.accept(packet(3,true,removed),2,414));
        assertSame(ChaosSkyPresentation.WAITING,t.sky(true));
        assertTrue(t.accept(packet(4,true,begin),3,415));
        assertTrue(t.sky(true).ready());
        assertFalse(t.accept(packet(6,true,begin),4,416));
        assertSame(ChaosSkyPresentation.WAITING,t.sky(true));
        var reopen=new TerminalTelemetry();
        assertTrue(reopen.accept(packet(1,true,begin),5,420));
        assertEquals(steady.body(0),reopen.sky(true).body(0));
        assertTrue(reopen.accept(packet(2,false,new CompoundTag()),6,422));
        assertSame(ChaosSkyPresentation.WAITING,reopen.sky(true));
    }
    private static OrbitalTerminalPacket packet(long seq,boolean connected,CompoundTag fields) {
        return new OrbitalTerminalPacket(new ResourceLocation(DIMENSION),BlockPos.ZERO,13,seq,
                EPOCH,EPOCH,seq==1,connected,0,OrbitalTerminalPacket.Result.NONE,fields);
    }
}
