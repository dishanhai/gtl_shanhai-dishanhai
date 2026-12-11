package com.dishanhai.gt_shanhai.client.renderer.chaos;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalArchiveAtlasTest {
    @Test void noNeighbourBleedOnAnyFaceThroughMipFour() {
        int h=OrbitalArchiveAtlas.heightFor(17);
        int w=OrbitalArchiveAtlas.WIDTH;
        int[] pixels=new int[w*h];
        int[] red=new int[256], blue=new int[256], green=new int[256];
        Arrays.fill(red,0xffff0000);Arrays.fill(blue,0xff0000ff);Arrays.fill(green,0xff00ff00);
        OrbitalArchiveAtlas.copyTile(pixels,0,red);
        OrbitalArchiveAtlas.copyTile(pixels,1,blue);
        OrbitalArchiveAtlas.copyTile(pixels,16,green);
        for(int mip=0;mip<=OrbitalArchiveAtlas.MAX_MIP;mip++){
            int step=1<<mip;
            for(int slot:new int[]{0,1,16})for(float x:new float[]{0,1})for(float y:new float[]{0,1}){
                // Both bilinear samples at each UV extreme remain in their tile, even for 2x2 mip cells.
                int left=(int)Math.floor(OrbitalArchiveAtlas.coordinate(slot,x,h,false)*w/step-.5);
                int top=(int)Math.floor(OrbitalArchiveAtlas.coordinate(slot,y,h,true)*h/step-.5);
                int wanted=slot==0?red[0]:slot==1?blue[0]:green[0];
                for(int i=0;i<2;i++)for(int j=0;j<2;j++)
                    assertEquals(wanted,pixels[(top+j)*step*w+(left+i)*step],"mip "+mip+" slot "+slot);
            }
        }
    }

    @Test void authoredPixelsAreNotBlurredIntoTheFullResolutionApron() {
        int[] pixels=new int[OrbitalArchiveAtlas.WIDTH*OrbitalArchiveAtlas.heightFor(1)];
        int[] colors=new int[256];
        for(int i=0;i<colors.length;i++)colors[i]=i|0xff000000;
        OrbitalArchiveAtlas.copyTile(pixels,0,colors);
        for(int y=0;y<16;y++)for(int x=0;x<16;x++)
            assertEquals(colors[16*y+x],pixels[(8+y)*OrbitalArchiveAtlas.WIDTH+8+x]);
        assertEquals(colors[0],pixels[0]);
        assertEquals(colors[255],pixels[31+31*OrbitalArchiveAtlas.WIDTH]);
    }
}
