package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalIcons;
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralScene;
import com.dishanhai.gt_shanhai.client.renderer.preview.ObservatorySky;
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalGlyphs;
import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners;
import net.minecraft.client.gui.GuiGraphics;


/** One short-lived owner and one background sample shared by every optical material. */
final class SpatialChrome implements AutoCloseable {
    private static final boolean TRACE=Boolean.getBoolean("gt_shanhai.terminal.trace");
    private static String navPath="unseen";
    static String navPath(){return navPath;}
    private static final String ROOT="/assets/gt_shanhai/textures/gui/";
    private final StellarSceneGlass glass=new StellarSceneGlass();
    private boolean simple,lastSimple=true,refresh=true;
    void dirty(){refresh=true;}
    void scene(GuiGraphics g,int w,int h,int mx,int my,long age,boolean low,boolean flat,boolean contrast,boolean reduced,Runnable renderSubject) {
        simple=low||flat||contrast;
        final float t=reduced?0:(age%3600000)/1000f;
        Runnable scene=()->{
            ObservatorySky.drawAstral(g,0,0,w,h,AstralScene.OBSERVATORY,low?0:1,t*.22f,0,0,.56f);
            g.fillGradient(0,0,w,h,0x4818202e,0x320a1220);g.flush();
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
        if(simple)RoundedCorners.draw(g,x,y,w,h,5,.65f,0x63778699,dense?0xed192333:0xd0182130);
        else{
            glass.panel(g,x,y,w,h,dense?StellarSceneGlass.Material.NAVIGATION_GLASS:StellarSceneGlass.Material.FLOATING_GLASS,.06f);
            RoundedCorners.draw(g,x,y,w,h,5,0f,0,dense?0x871a2434:0x541b2534);
        }
    }
    /** A brighter glass face and silver rim mark the primary command without a colored fill. */
    void command(GuiGraphics g,int x,int y,int w,int h,boolean active,boolean hover,boolean armed){
        if(active)panel(g,x,y,w,h,true);
        int edge=!active?0x4577879b:armed?0xdda47a58:hover?0xffb9cce4:0xbab6c7dd;
        int face=!active?0x50222d3d:armed?0x80504238:hover?0x8d7b8da6:0x746c7b91;
        RoundedCorners.draw(g,x,y,w,h,4,.75f,edge,face);
        if(active&&w>=24)g.fill(x+5,y+1,x+w-5,y+2,armed?0xaab58b62:0x87d7e1ee);
    }
    static String pageMesh(String name){return ROOT+"chaos_terminal/"+name+".svg";}
    static void pageIcon(GuiGraphics g,String name,int x,int y,int size,int color){
        boolean atlas=TerminalIcons.drawIfPresent(g,"chaos/"+name,x,y,size,color);
        if(TRACE&&name.equals("identity")&&size>=9)navPath=atlas?"coverage":"mesh";
        if(atlas)return;
        StarLifterTerminalGlyphs.drawResource(g,pageMesh(name),x,y,size,size,color,0);
    }
    // The legacy path is a single 16×16 outlined mesh, never a sprite sheet. Keeping both paths
    // in the actual UI type makes resource coverage exhaustive, including fallback before reload.
    enum Glyph {
        CONDITIONS("chaos/diagnostics","diagnostic"),FULL("chaos/fullscreen","fullscreen"),EXIT("chaos/exit-fullscreen","fullscreen"),
        FILTER("chaos/filter","distinct_io"),MODEL("chaos/orbit","horizon_model"),START("chaos/start","play"),STOP("chaos/stop","pause"),
        REFRESH("chaos/refresh","reset"),MANUAL("chaos/archive","archive"),DETAILS("chaos/inspector","workbench_panels"),TOOLS("parts","inventory");
        final String atlas,fallback;
        Glyph(String atlas,String mesh){this.atlas=atlas;fallback=ROOT+"star_lifter/"+mesh+".svg";}
    }
    static void toolIcon(GuiGraphics g,Glyph icon,int x,int y,int size,int color){
        if(!TerminalIcons.drawIfPresent(g,icon.atlas,x,y,size,color))
            StarLifterTerminalGlyphs.drawResource(g,icon.fallback,x,y,size,size,color,0);
    }
    @Override public void close(){glass.close();}
}
