package com.dishanhai.gt_shanhai.common.machine.chaos;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;

final class OrbitalTerminalMeshTest {
    @Test void rayChoosesFrontSurfaceNotRearAnchorAndHonoursRealCuts(){
        int n=7,h=3;byte[] cells=new byte[n*n*n];short[] owners=new short[cells.length];int rear=3+n*(3+n*4),front=3+n*(3+n*2);
        cells[rear]=1;owners[rear]=1;cells[front]=1;owners[front]=0;
        var s=new OrbitalTerminalMesh.Surface(1,n,h,new int[0],cells,owners,new String[]{"shell"},new String[]{"front","back"},new int[0][][],2);
        assertEquals(front,OrbitalTerminalMesh.hit(s,.5,.5,-20,.5,.5,20,0,-1).cell());
        assertEquals(rear,OrbitalTerminalMesh.hit(s,.5,.5,20,.5,.5,-20,0,-1).cell());
        assertEquals(rear,OrbitalTerminalMesh.hit(s,.5,.5,-20,.5,.5,20,2,-1).cell());
        assertEquals(rear,OrbitalTerminalMesh.hit(s,.5,.5,-20,.5,.5,20,0,1).cell());
        assertNull(OrbitalTerminalMesh.hit(s,2.5,.5,-20,2.5,.5,20,0,-1));
    }
    @Test void realOrbitalArchiveOnlyEmitsExposedNonAirFaces() throws Exception {
        var path=Path.of(System.getProperty("gt_shanhai.chaos.legacyResources"),"orbital.cts");
        final ChaosStructure archive;
        try(var in=Files.newInputStream(path)){archive=ChaosStructure.read(in);}
        var before=System.nanoTime();var surf=OrbitalTerminalMesh.surface(archive,2);
        int original=0;for(var sec:archive.sections)if(sec.stage()!=ChaosStructure.CLEARANCE)
            for(int e:sec.entries())if(ChaosStructure.Section.material(e)!=0)original++;
        assertEquals(original,surf.blocks());assertTrue(original>100_000);
        var cells=surf.materials();int side=surf.side();int[] d={-1,1,-side,side,-side*side,side*side};
        var visited=new java.util.BitSet(cells.length*6);
        int[] kinds=new int[6];for(int face:surf.faces()){
            int cell=face>>>3,dir=face&7;assertTrue(dir<6);
            assertEquals(0,cells[cell+d[dir]]);
            int mat=cells[cell]&255;assertTrue(mat>0&&mat<=surf.palette().length);
            int key=cell*6+dir;assertFalse(visited.get(key));visited.set(key);kinds[dir]++;
        }
        for(int n:kinds)assertTrue(n>0);
        assertEquals(3,surf.slices().length);
        for(int layer=1;layer<=2;layer++){
            assertEquals(archive.parts.length+1,surf.slices()[layer].length);
            var slice=surf.slices()[layer][0];assertTrue(slice.length>0&&slice.length<surf.faces().length);
            int cuts=0;
            for(int face:slice){int c=face>>>3,direction=face&7,v=layer==1?c/side%side:c/(side*side);
                assertTrue(v>=surf.half());
                if(cells[c+d[direction]]!=0){assertEquals(surf.half(),v);assertEquals(layer==1?2:4,direction);cuts++;}
            }
            assertTrue(cuts>0);
        }
        int n=java.util.Arrays.asList(surf.modules()).indexOf("computation_ring")+1;
        assertTrue(n>0);assertTrue(surf.slices()[0][n].length>0);
        assertTrue(surf.slices()[0][n].length<surf.faces().length);

        System.out.printf("Archive geometry %d blocks / %d exposed faces, %.2f ms including checks%n",
            original,surf.faces().length,(System.nanoTime()-before)/1e6);
    }
}
