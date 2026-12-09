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
    private boolean sampled, solid, refresh = true;
    String materialState() { return sampled ? "sampled" : solid ? "flat" : "unavailable"; }
    void dirty(){refresh=true;}
    void scene(GuiGraphics g,int w,int h,int mx,int my,long age,boolean low,boolean flat,boolean contrast,boolean reduced,Runnable renderSubject) {
        solid = flat;
        final float t=reduced?0:(age%3600000)/1000f;
        Runnable scene=()->{
            ObservatorySky.drawAstral(g,0,0,w,h,AstralScene.OBSERVATORY,low?0:1,t*.22f,0,0,.56f);
            g.fillGradient(0, 0, w, h, 0x43161718, 0x32101112);
            g.flush();
            renderSubject.run();
        };
        // Keep one cached scene. The shader softens it only inside glass surfaces.
        glass.appearance(mx / (float) Math.max(w, 1), my / (float) Math.max(h, 1), !solid && !reduced, contrast, age);
        glass.drawScene(g, w, h, low ? 460_000 : 1_100_000, 0, 100, true, 2, 1, age,
                low ? 12 : 30, refresh, true, scene);
        sampled = !solid && glass.sceneAvailable();
        refresh = false;
    }
    void panel(GuiGraphics g,int x,int y,int w,int h,boolean dense){
        if(w<1||h<1)return;
        if (sampled) glass.panel(g, x, y, w, h, StellarSceneGlass.Material.TERMINAL_SMOKE, dense ? .52f : 0);
        else RoundedCorners.draw(g, x, y, w, h, 7, .5f, 0x4f9b9b9b, dense ? 0xff222223 : 0xff1b1b1c);
    }
    void command(GuiGraphics g, int x, int y, int w, int h, boolean active, boolean hover, boolean armed) {
        int edge = !active ? 0x507f7f7f : armed ? 0xb4e3a366 : hover ? 0xbde8e8ea : 0x8ed7d7db;
        int face = !active ? 0x2b1b1b1c : armed ? 0x985d3b24 : hover ? 0x796f6f74 : 0x505e5e63;
        RoundedCorners.draw(g, x, y, w, h, 4, .65f, edge, face);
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
