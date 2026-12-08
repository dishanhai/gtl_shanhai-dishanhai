package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.client.renderer.preview.AstralScene;
import com.dishanhai.gt_shanhai.client.renderer.preview.ObservatorySky;
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalGlyphs;
import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners;
import net.minecraft.client.gui.GuiGraphics;


/** One short-lived owner and one background sample shared by every optical material. */
final class SpatialChrome implements AutoCloseable {
    private static final String ROOT="/assets/gt_shanhai/textures/gui/";
    private final StellarSceneGlass glass=new StellarSceneGlass();
    private boolean simple,lastSimple=true,refresh=true;
    void dirty(){refresh=true;}
    void scene(GuiGraphics g,int w,int h,int mx,int my,long age,boolean low,boolean flat,boolean contrast,boolean reduced,Runnable renderSubject) {
        simple=low||flat||contrast;
        final float t=reduced?0:(age%3600000)/1000f;
        Runnable scene=()->{
            ObservatorySky.drawAstral(g,0,0,w,h,AstralScene.OBSERVATORY,low?0:1,t*.22f,0,0,.56f);
            renderSubject.run();
        };
        // One scaled sharp texture in economy mode; zero blur pyramids. Input forces refresh.
        glass.appearance(mx/(float)Math.max(w,1),my/(float)Math.max(h,1),!simple&&!reduced,contrast,age);
        glass.drawScene(g,w,h,low?460_000:1_100_000,simple?0:36,101,!simple,2,1,age,
                low?12:30,refresh||lastSimple!=simple,true,scene);
        lastSimple=simple;refresh=false;
    }
    void panel(GuiGraphics g,int x,int y,int w,int h,boolean dense){
        if(w<1||h<1)return;
        if(simple)RoundedCorners.draw(g,x,y,w,h,4,.7f,0x9d75869f,dense?0xf1131b2a:0xde121d2d);
        else glass.panel(g,x,y,w,h,dense?StellarSceneGlass.Material.NAVIGATION_GLASS:StellarSceneGlass.Material.FLOATING_GLASS,.06f);
    }
    static void pageIcon(GuiGraphics g,String name,int x,int y,int size,int color){
        StarLifterTerminalGlyphs.drawResource(g,ROOT+"chaos_terminal/"+name+".svg",x,y,size,size,color,0);
    }
    static void toolIcon(GuiGraphics g,String name,int x,int y,int size,int color){
        StarLifterTerminalGlyphs.drawResource(g,ROOT+"star_lifter/"+name+".svg",x,y,size,size,color,0);
    }
    @Override public void close(){glass.close();}
}
