package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.api.structure.GTStructureNative;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ChaosSkyPlanTest {
    private static final long EPOCH=120_000;
    private static final long DIM=ChaosSkyPlan.fnv("minecraft:overworld");
    private static final long ORIGIN=pos(12,64,-8);

    private static long pos(int x,int y,int z) {
        return (x&0x3ffffffL)<<38 | (z&0x3ffffffL)<<12 | y&0xfffL;
    }
    private static ChaosSkyPlan plan(long seed,long first) {
        var out=ChaosSkyPlan.decode(ChaosSkyPlan.javaWords(seed,ORIGIN,DIM,EPOCH,first));
        assertNotNull(out);
        return out;
    }

    @Test void goldenCameraAndPosesAgreeWithIndependentCpuDesign() {
        var p=plan(0,-1);
        assertEquals(0x4b34d1d5eaf0b754L,p.seed());
        assertEquals(1,p.field());
        assertEquals(306.878274,p.ra(),0.000001);
        assertEquals(33.755199,p.dec(),0.000001);
        assertEquals(0.14149665,p.pose(0).x(),1e-7);
        assertEquals(-0.74539575,p.pose(0).y(),1e-7);
        assertEquals(0.65143218,p.pose(0).z(),1e-7);
        assertEquals(0.10211763,p.pose(0).tanRadius(),1e-7);
        assertEquals(120060,p.survey());
        assertEquals(120362,p.acquire());
        assertEquals(121314,p.deep());
        assertEquals(765,p.dwellTicks());
        assertEquals(1<<2,p.roster(p.survey()));
        assertEquals((1<<2)|(1<<4)|(1<<0),p.roster(p.deep()));
        assertEquals(120230,plan(0,120170).acquire());
        assertEquals(120590,plan(0,120170).deep());

        var q=ChaosSkyPlan.decode(ChaosSkyPlan.javaWords(-1,pos(-120,70,161),ChaosSkyPlan.fnv("minecraft:the_nether"),EPOCH,-1));
        assertNotNull(q);
        assertEquals(0x4a6ed93be931d8dfL,q.seed());
        assertEquals(0.63961768,q.pose(0).x(),1e-7);
        assertEquals(-0.40696422,q.pose(0).y(),1e-7);
        assertEquals(0.65212679,q.pose(0).z(),1e-7);
        assertEquals(121120,q.deep());
    }

    @Test void stageProgressAndCrossfadeNeverShowFourObjects() {
        for (int seed=0;seed<40;seed++) {
            var idle=plan(seed,-1);
            var active=plan(seed,EPOCH+170);
            for (int type=0;type<5;type++) assertEquals(idle.pose(type),active.pose(type));
            assertTrue(idle.acquire()>=active.acquire());
            assertTrue(idle.deep()>=active.deep());
            assertEquals(0,idle.roster(idle.survey()-1));
            assertEquals(1,Integer.bitCount(idle.roster(idle.survey())));
            assertEquals(2,Integer.bitCount(idle.roster(idle.acquire())));
            for (long t=active.deep()-48;t<active.deep()+6L*active.dwellTicks();t++) {
                int shown=0;
                for (int type=0;type<5;type++) {
                    float w=active.visibility(type,t,false);
                    assertTrue(w>=0 && w<=1);
                    if (w>0) shown++;
                    assertEquals((active.roster(t)&1<<type)==0 ? 0f : 1f,active.visibility(type,t,true));
                }
                assertTrue(shown<=3);
            }
        }
    }

    @Test void wireIsDetachedVersionCheckedAndClockIsBounded() {
        var plan=plan(3,-1);
        int[] raw=plan.encode();
        var q=ChaosSkyPlan.decode(raw);
        assertNotNull(q);
        raw[0]=42;
        assertNull(ChaosSkyPlan.decode(raw));
        assertEquals(plan.seed(),q.seed());
        var bad=plan.encode(); bad[7]=Integer.MAX_VALUE;
        assertNull(ChaosSkyPlan.decode(bad));
        assertNull(ChaosSkyPlan.decode(new int[22]));
        assertThrows(IllegalArgumentException.class,()->ChaosSkyPlan.javaWords(0,0,0,-1,-1));
        assertThrows(IllegalArgumentException.class,()->ChaosSkyPlan.javaWords(0,0,0,10,9));
        long nearEnd=Long.MAX_VALUE-4096;
        assertArrayEquals(ChaosSkyPlan.javaWords(0,0,0,nearEnd,-1),
                          ChaosSkyPlan.javaWords(0,0,0,nearEnd,Long.MAX_VALUE));
    }

    @Test void optionalNativeExportMatchesJvmAcross4096Plans() {
        var library=Path.of("build","gtbss-test-cache","native");
        assumeTrue(GTStructureNative.chaosSkyPlan(library,0,ORIGIN,DIM,EPOCH,-1)!=null);
        for (int i=0;i<4096;i++) {
            long seed=(i-2048)*0x9e3779b97f4a7c15L, origin=pos(3-i,61+i%60,-8+i);
            long first=(i%3==0)?-1:EPOCH+i%1200;
            var expected=ChaosSkyPlan.javaWords(seed,origin,DIM,EPOCH,first);
            var actual=GTStructureNative.chaosSkyPlan(library,seed,origin,DIM,EPOCH,first);
            assertArrayEquals(expected,actual,"seed vector "+i);
            assertNotNull(ChaosSkyPlan.decode(actual),"native payload validation "+i);
        }
    }
}
