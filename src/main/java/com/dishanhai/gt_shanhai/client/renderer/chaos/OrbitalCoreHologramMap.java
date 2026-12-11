
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import java.util.List;

/** Static map of the approved Rift hall, in blueprint-origin coordinates; this is not telemetry. */
public final class OrbitalCoreHologramMap {
    static final float X = 4.25f, Y = 34.42f, Z = 14.29f, W = 2.5f, H = 1.43f;
    private static final int OUTLINE = 0xa9c3e5a2, INK = 0xd7e4f7d4, FAINT = 0x7186a16b;
    private static final int ACTIVE_ROOM = 0xd2bcf5d9, RESERVE = 0xc7b68b96;

    enum Mode { OFF, MAP, SIGNAL }

    record Part(int x, int y, int z, String id) {}
    static final List<Part> PARTS = List.of(
            new Part(4, 32, 14, "chaos_beam"), new Part(5, 32, 14, "chaos_armor"),
            new Part(6, 32, 14, "chaos_beam"), new Part(4, 33, 14, "chaos_stabilizer"),
            new Part(5, 33, 14, "chaos_phase_crystal"), new Part(6, 33, 14, "chaos_stabilizer"));
    public record Room(int x, int z, boolean installed, String label) {}
    public static final List<Room> ROOMS = List.of(
            new Room(-15,-6,true,"C1"), new Room(8,-6,true,"C2"), new Room(-15,7,true,"C3"),
            new Room(-15,-15,false,"R1"), new Room(8,-15,false,"R2"), new Room(8,7,false,"R3"));

    private OrbitalCoreHologramMap() {}

    static Mode mode(boolean rift, boolean formed, boolean installed, boolean energized,
                     boolean recentWork, boolean reducedMotion, boolean lowDetail) {
        if (!rift || !formed || !installed) return Mode.OFF;
        return energized && recentWork && !reducedMotion && !lowDetail ? Mode.SIGNAL : Mode.MAP;
    }

    // A motion cue exists only if this sample actually progressed, not just because the controller
    // is energized. 64 is one complete work item, not a theoretical site clock or a GT power rate.
    static float chartFacing(double frontDistance) { return (float)Math.clamp((frontDistance-.08)/.22,0,1); }

    static float signal(Mode mode, int processed) {
        if (mode != Mode.SIGNAL || processed <= 0) return 0;
        return .45f + .55f * Math.min(processed,64) / 64f;
    }

    @FunctionalInterface interface Vertex {
        void add(float x, float y, float z, int rgba, float u, float v);
    }

    static void draw(Vertex v) {
        quad(v,.015f,.026f,.985f,.978f,0x080e224a);
        box(v,.015f,.026f,.985f,.978f,.005f,OUTLINE,false);
        box(v,.029f,.049f,.971f,.954f,.0024f,FAINT,false);
        line(v,.661f,.100f,.661f,.898f,.003f,FAINT);

        OrbitalCoreRelief.draw(v);
        text(v,.079f,.879f,"32",.013f,INK);

        // Upper gallery: two stairs at X ±18–19 and one rear crosswalk at Z 14–17.
        box(v,.704f,.555f,.928f,.868f,.0028f,FAINT,false);
        for(float u : new float[]{.734f,.898f}) {
            line(v,u,.790f,u,.612f,.014f,OUTLINE);
            for(int i=0;i<6;i++) line(v,u-.010f,.758f-.018f*i,u+.010f,.758f-.018f*i,.0025f,INK);
        }
        line(v,.734f,.612f,.898f,.612f,.024f,OUTLINE);
        text(v,.707f,.889f,"41",.011f,INK);

        // Three actual rings and eight retained structural node locations; no Dyson-shell route.
        box(v,.704f,.105f,.928f,.476f,.0028f,FAINT,false);
        for (int radius : new int[]{37,62,88}) ellipse(v,.816f,.281f,radius*.00101f,radius*.00157f,.0027f,OUTLINE);
        for(int i=0;i<8;i++) {
            double a=Math.PI*i/4;
            float x=.816f+(float)Math.cos(a)*.092f, y=.281f+(float)Math.sin(a)*.143f;
            box(v,x-.0052f,y-.009f,x+.0052f,y+.009f,.0030f,ACTIVE_ROOM,false);
        }
        text(v,.708f,.501f,"03",.011f,INK);

        // Two short emitter uplinks. Depth occlusion still applies to this visual-only light.
        for (float x : new float[]{4.5f, 6.5f}) {
            v.add(x-.020f,34.015f,Z,0xb9adf585,0,0);
            v.add(x+.020f,34.015f,Z,0xb9adf585,1,0);
            v.add(x+.012f,Y+.037f,Z,0xaaa1e622,1,1);
            v.add(x-.012f,Y+.037f,Z,0xaaa1e622,0,1);
        }
    }

    private static void ellipse(Vertex v,float x,float y,float rx,float ry,float width,int rgba) {
        final int n=20;
        for(int i=0;i<n;i++) {
            double a=2*Math.PI*i/n,b=2*Math.PI*(i+1)/n;
            line(v,x+rx*(float)Math.cos(a), y+ry*(float)Math.sin(a),
                    x+rx*(float)Math.cos(b), y+ry*(float)Math.sin(b),width,rgba);
        }
    }
    private static void quad(Vertex v,float x0,float y0,float x1,float y1,int c) {
        p(v,x0,y0,c); p(v,x1,y0,c); p(v,x1,y1,c); p(v,x0,y1,c);
    }
    private static void p(Vertex v,float u,float t,int c) { v.add(X+(1-u)*W,Y+t*H,Z,c,u,t); }
    private static void line(Vertex v,float u,float t,float x,float y,float w,int c) {
        float len=(float)Math.hypot(x-u,y-t);
        float dx=(y-t)*w/len,dy=(u-x)*w/len;
        p(v,u+dx,t+dy,c);p(v,x+dx,y+dy,c);p(v,x-dx,y-dy,c);p(v,u-dx,t-dy,c);
    }
    private static void box(Vertex v,float u,float t,float x,float y,float w,int c,boolean dash) {
        edge(v,u,t,x,t,w,c,dash); edge(v,x,t,x,y,w,c,dash);
        edge(v,x,y,u,y,w,c,dash); edge(v,u,y,u,t,w,c,dash);
    }
    private static void edge(Vertex v,float u,float t,float x,float y,float w,int c,boolean dash) {
        if(!dash){line(v,u,t,x,y,w,c);return;}
        for(int i=0;i<5;i+=2) {
            float a=i/5f,b=(i+1)/5f;
            line(v,u+(x-u)*a,t+(y-t)*a,u+(x-u)*b,t+(y-t)*b,w,c);
        }
    }

    // Low-cost vector glyphs, no baked menu texture, no font pass.
    private static final int[] GLYPHS = {0x3f,0x06,0x5b,0x4f,0x66,0x6d,0x39,0x73};
    private static final int[][] STROKES = {{0,2,1,2},{1,2,1,1},{1,1,1,0},{0,0,1,0},
            {0,1,0,0},{0,2,0,1},{0,1,1,1}};
    static void text(Vertex v,float x,float y,String text,float scale,int c) {
        for(int i=0;i<text.length();i++,x+=1.45f*scale) {
            char ch=text.charAt(i);
            int mask = ch=='C'?GLYPHS[6]:ch=='R'?GLYPHS[7]:GLYPHS[ch-'0'];
            for(int j=0;j<STROKES.length;j++) if((mask&(1<<j))!=0) {
                int[] p=STROKES[j];
                line(v,x+p[0]*scale,y+p[1]*scale,x+p[2]*scale,y+p[3]*scale,.0017f,c);
            }
            if(ch=='R') line(v,x,y+scale,x+scale,y, .0017f,c);
        }
    }
}
