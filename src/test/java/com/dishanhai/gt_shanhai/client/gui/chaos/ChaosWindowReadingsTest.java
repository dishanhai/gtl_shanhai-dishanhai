package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ChaosWindowReadingsTest {
    private static CompoundTag window(String status,long tick) {
        var w=new CompoundTag();
        w.putInt("v",1);
        w.putInt("periodTicks",20);
        w.putLong("tick",tick);
        w.putString("status",status);
        return w;
    }

    private static TerminalTelemetry sample(CompoundTag window,long tick) {
        var data=new CompoundTag();
        data.putBoolean("formed",true);
        data.putString("state","stable");
        if(window!=null)data.put("workWindow",window);
        var live=new TerminalTelemetry();
        assertTrue(live.accept(new OrbitalTerminalPacket(new ResourceLocation("minecraft:overworld"),BlockPos.ZERO,
                31,1,tick,tick+1,true,true,0,OrbitalTerminalPacket.Result.NONE,data),1000));
        return live;
    }

    @Test void sharesTheServerSampleAndRefusesCachedOrMismatchedWindows() {
        var w=window("settled",400);
        w.putInt("processedBranches",8);
        var ok=sample(w,400);
        assertEquals(8,ChaosWindowReadings.Companion.from(ok,1050).quantity("processedBranches"));
        var mismatched=ChaosWindowReadings.Companion.from(sample(w,420),1050);
        assertEquals(ChaosWindowReadings.State.STALE,mismatched.getState());
        assertNull(mismatched.quantity("processedBranches"));
        var expired=ChaosWindowReadings.Companion.from(ok,8500);
        assertEquals(ChaosWindowReadings.State.STALE,expired.getState());
        assertNull(expired.quantity("processedBranches"));
    }

    @Test void capabilityAndPhaseAreNotPretendZeroes() {
        var missing=ChaosWindowReadings.Companion.from(sample(null,200),1001);
        assertEquals(ChaosWindowReadings.State.MISSING,missing.getState());
        assertNull(missing.quantity("drawInternal"));
        var future=window("settled",200);future.putInt("v",2);
        assertEquals(ChaosWindowReadings.State.MISSING,ChaosWindowReadings.Companion.from(sample(future,200),1001).getState());
        var cal=window("commissioning",200);cal.putInt("processedBranches",99);
        var r=ChaosWindowReadings.Companion.from(sample(cal,200),1001);
        assertEquals(ChaosWindowReadings.State.COMMISSIONING,r.getState());
        assertNull(r.quantity("processedBranches"));
        var idle=window("inactive",200);
        assertEquals(ChaosWindowReadings.State.INACTIVE,ChaosWindowReadings.Companion.from(sample(idle,200),1001).getState());
        var broken=sample(idle,200);broken.data.putBoolean("formed",false);
        assertEquals(ChaosWindowReadings.State.INACTIVE,ChaosWindowReadings.Companion.from(broken,1001).getState());
        var changed=sample(window("settled",200),200);changed.data.putBoolean("formed",false);
        assertEquals(ChaosWindowReadings.State.INVALIDATED,ChaosWindowReadings.Companion.from(changed,1001).getState());
    }

    @Test void zeroIsDataAndOnlyNonnegativeIntegersAreRead() {
        var w=window("settled",60);
        w.putInt("drawInternal",0);
        w.putString("workSpent","7");
        w.putInt("fieldSpent",-1);
        var r=ChaosWindowReadings.Companion.from(sample(w,60),1001);
        assertEquals(0,r.quantity("drawInternal"));
        assertNull(r.quantity("workSpent"));
        assertNull(r.quantity("fieldSpent"));
        assertNull(r.quantity("confinementSpent"));
        assertEquals(20,r.period());
    }
}
