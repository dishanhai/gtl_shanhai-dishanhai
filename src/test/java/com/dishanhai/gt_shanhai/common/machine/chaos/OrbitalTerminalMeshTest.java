package com.dishanhai.gt_shanhai.common.machine.chaos;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.*;
import org.junit.jupiter.api.Test;

final class OrbitalTerminalMeshTest {
    @Test void multiModuleFiltersShareExactlyTheSurfaceUsedForPicking() {
        int n=7,h=3, a=3+n*(3+n*2), b=3+n*(3+n*3), c=3+n*(3+n*4);
        byte[] cells=new byte[n*n*n]; short[] owners=new short[cells.length];
        for(int id:new int[]{a,b,c})cells[id]=1;
        owners[b]=1; owners[c]=2;
        int[] A={a<<3|4,a<<3|5}, B={b<<3|4,b<<3|5}, C={c<<3|4,c<<3|5};
        int[][][] faces={{{a<<3|4,c<<3|5},A,B,C},{{a<<3|4,c<<3|5},A,B,C},{{b<<3|4,c<<3|5},new int[0],B,C}};
        var surf=new OrbitalTerminalMesh.Surface(1,n,h,faces[0][0],cells,owners,new String[]{"surface"},
                new String[]{"front","middle","rear"},faces,3);
        var midAndRear=new java.util.BitSet(); midAndRear.set(1,3);
        assertArrayEquals(new int[]{b<<3|4,c<<3|5},OrbitalTerminalMesh.selectedFaces(surf,0,midAndRear));
        assertEquals(b,OrbitalTerminalMesh.hitSelected(surf,.5,.5,-20,.5,.5,20,0,midAndRear,-1).cell());
        assertEquals(c,OrbitalTerminalMesh.hitSelected(surf,.5,.5,20,.5,.5,-20,0,midAndRear,-1).cell());
        var frontAndMiddle=new java.util.BitSet(); frontAndMiddle.set(0,2);
        assertArrayEquals(B,OrbitalTerminalMesh.selectedFaces(surf,2,frontAndMiddle),"cut exposes a face even across an otherwise retained module");
        assertEquals(b,OrbitalTerminalMesh.hitSelected(surf,.5,.5,-20,.5,.5,20,2,frontAndMiddle,-1).cell());
        var empty=new java.util.BitSet();
        assertArrayEquals(new int[0],OrbitalTerminalMesh.selectedFaces(surf,0,empty));
        assertNull(OrbitalTerminalMesh.hitSelected(surf,.5,.5,-20,.5,.5,20,0,empty,-1));
    }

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

    @Test void oneBlockMeshesPreserveTheThreeRealStructureLayoutsAndTheirHoles() {
        for(var layout:OrbitalLayout.values()){
            var blueprint=ChaosConstruction.orbitalStructure(layout);
            var start=System.nanoTime();
            var exact=OrbitalTerminalMesh.request(layout.rift(),layout==OrbitalLayout.SEALED).join();
            var coarse=OrbitalTerminalMesh.surface(blueprint,2);
            int side=exact.side(),half=exact.half(),count=0,holes=0,preserved=0;
            int[] directions={-1,1,-side,side,-side*side,side*side};
            for(var section:blueprint.sections){
                if(section.stage()==ChaosStructure.CLEARANCE)continue;
                for(int entry:section.entries()){
                    int mat=ChaosStructure.Section.material(entry),cell=ChaosStructure.Section.cell(entry);
                    if(mat==0)continue;
                    int x=section.x()*16+(cell&15)+half,y=section.y()*16+(cell>>8)+half,
                            z=section.z()*16+(cell>>4&15)+half;
                    int i=x+side*(y+side*z);
                    assertEquals(mat,exact.material(i));assertEquals(ChaosStructure.Section.part(entry),exact.owner(i));
                    count++;
                }
            }
            for(int face:exact.faces()){
                int i=face>>>3,d=face&7,n=i+directions[d];
                assertNotEquals(0,exact.material(i));
                assertEquals(0,exact.material(n),"no faces between two occupied blocks in the full view");
                int x=n%side-half,y=n/side%side-half,z=n/(side*side)-half;
                int cs=coarse.side(),ch=coarse.half();
                int c=Math.floorDiv(x,2)+ch+cs*(Math.floorDiv(y,2)+ch+cs*(Math.floorDiv(z,2)+ch));
                if(coarse.material(c)!=0)holes++;
            }
            for(int layer=1;layer<=2;layer++){
                for(int face:exact.slices()[layer][0]){
                    int i=face>>>3,d=face&7;
                    if(exact.material(i+directions[d])!=0){
                        assertEquals(half,layer==1?i/side%side:i/(side*side));
                        assertEquals(layer==1?2:4,d);preserved++;
                    }
                }
            }
            assertEquals(1,exact.step());
            assertEquals(count,exact.blocks());
            assertTrue(holes>0,"coarse phantom coverage must not fill real spaces");
            assertTrue(preserved>0,"the exact cut exposes the original interfaces");
            assertTrue(exact.faces().length>2*coarse.faces().length);
            assertTrue(96L*exact.faces().length < 32L*1024*1024,"single archive VBO kept within its reviewed budget");
            System.out.printf("%s: %,d blocks / %,d exact quads vs %,d coarse; %,d exposed air interfaces lost at 2x, %,d cut interfaces; %.2f ms including checks%n",
                    layout,count,exact.faces().length,coarse.faces().length,holes,preserved,(System.nanoTime()-start)/1e6);
        }
    }
}
