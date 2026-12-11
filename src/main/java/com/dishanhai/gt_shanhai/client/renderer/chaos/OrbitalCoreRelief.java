package com.dishanhai.gt_shanhai.client.renderer.chaos;

import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCoreHologramMap.*;

/** The field map uses the same origin and east/north axes as the structure archive.
 *  Depth is physical: the two galleries separate in oblique views, not via a time-varying texture. */
final class OrbitalCoreRelief {
    // The fractional UV is a map coordinate; its two-unit X band flags optional static batches.
    static final int ALWAYS = 0, SEALED_WALL = 2, LIFT = 4, PLATEN = 6, STATOR = 8;
    static final float NEAR_Z = 13.86f, FAR_Z = 14.93f, LIFT_Y = .043f;
    static final int HOST = 0xffe3abff, ROOM = 0xc4cfebe5, RESERVED = 0xa8b5c79a,
            PATH = 0xffdba8db, EDGE = 0xbacde6b4, GALLERY = 0xafa1d3c4, FIELD = 0xb9a8e6d0;
    record Turn(int x, int z) {}
    // Walkable centerline, starting just inside the east-facing arrow.
    static final java.util.List<Turn> HOST_ROUTE = java.util.List.of(
            new Turn(16,0), new Turn(16,1), new Turn(0,1), new Turn(0,7));
    private OrbitalCoreRelief() {}

    private static float u(float x, float z) { return .340f + x*.0118f + z*.0018f; }
    private static float t(float y, float z) { return .517f - z*.0161f + (y-32)*.0097f; }
    private static float depth(float y, float z) { return 14.27f - z*.0069f - (y-32)*.023f; }

    private static void put(Vertex v, float a, float b, float depth, int role, int color) {
        v.add(X+(1-a)*W, Y+b*H, depth, color, role+a, b);
    }
    // Pixel-like strokes have a camera-independent width in the readable front plane. Endpoints
    // retain their real section depth, including the upper stair landings.
    private static void stroke(Vertex v,int role,int c,float width,
                               float x1,float y1,float z1,float x2,float y2,float z2) {
        float a=u(x1,z1), b=t(y1,z1), e=u(x2,z2), f=t(y2,z2);
        float dx=(e-a)*W, dy=(f-b)*H;
        float len=(float)Math.hypot(dx,dy);
        if(len<.0001f) return;
        float ox=-dy*width/(len*W), oy=dx*width/(len*H);
        put(v,a+ox,b+oy,depth(y1,z1),role,c); put(v,e+ox,f+oy,depth(y2,z2),role,c);
        put(v,e-ox,f-oy,depth(y2,z2),role,c); put(v,a-ox,b-oy,depth(y1,z1),role,c);
    }
    private static void line(Vertex v,float y,float x,float z,float ex,float ez,int c) {
        stroke(v,ALWAYS,c,.0057f,x,y,z,ex,y,ez);
    }
    private static void edge(Vertex v,float x,float z,float ex,float ez,float y,int c,boolean dash) {
        if(!dash){line(v,y,x,z,ex,ez,c);return;}
        for(int k=0;k<5;k+=2){
            float a=k/5f, b=(k+1)/5f;
            line(v,y,x+(ex-x)*a,z+(ez-z)*a,x+(ex-x)*b,z+(ez-z)*b,c);
        }
    }
    private static void wall(Vertex v,float x,float z,float ex,float ez) {
        stroke(v,SEALED_WALL,0x8a9ab389,.0044f,x,35,z,ex,35,ez);
    }
    static void draw(Vertex v){
        // Y32: solid occupied chambers, interrupted empty reserve outlines. No room has an
        // invented inventory/online sensor. The rim above the deck is SEALED-only.
        line(v,32,-21,-17,21,-17,EDGE); line(v,32,-21,-17,-21,18,EDGE);
        line(v,32,-21,18,21,18,EDGE);
        line(v,32,21,-17,21,-1.5f,EDGE); line(v,32,21,1.5f,21,18,EDGE);
        wall(v,-21,-17,21,-17); wall(v,-21,-17,-21,18); wall(v,-21,18,21,18);
        wall(v,21,-17,21,-1.5f); wall(v,21,1.5f,21,18);
        for(Room r:ROOMS){
            int x=r.x(),z=r.z(),c=r.installed()?ROOM:RESERVED;
            float y=r.installed()?32.6f:32.05f;
            if(r.installed()){
                for(int a:new int[]{x,x+8}) for(int b:new int[]{z,z+7})
                    stroke(v,ALWAYS,0x8f9cb99b,.0040f,a,32,b,a,y,b);
            }
            edge(v,x,z,x+8,z,y,c,!r.installed()); edge(v,x+8,z,x+8,z+7,y,c,!r.installed());
            edge(v,x+8,z+7,x,z+7,y,c,!r.installed()); edge(v,x,z+7,x,z,y,c,!r.installed());
            float legendDepth=depth(y,z+3.5f)-.012f;
            Vertex legend=(wx,wy,wz,color,uu,vv)->v.add(wx,wy,legendDepth,color,uu,vv);
            text(legend,u(x+1,z+3),t(y,z+4),r.label(),.0100f,c);
        }
        // East gate and service route end just before the north-facing controller (0,32,9).
        stroke(v,SEALED_WALL,PATH,.0072f,22.7f,32,0,16.5f,32,0);
        stroke(v,SEALED_WALL,PATH,.0072f,18.6f,32,-1.2f,16.5f,32,0);
        stroke(v,SEALED_WALL,PATH,.0072f,18.6f,32,1.2f,16.5f,32,0);
        // The south edge of the sample bay is solid at z=0: follow the walkable row z=1.
        for(int i=1;i<HOST_ROUTE.size();i++){
            Turn a=HOST_ROUTE.get(i-1), b=HOST_ROUTE.get(i);
            line(v,32,a.x,a.z,b.x,b.z,0xe8cc9caa);
        }
        for(int s:new int[]{-1,1}){
            line(v,32,0,8,s*1.4f,9,HOST); line(v,32,s*1.4f,9,0,10,HOST);
            // Two side stairs meet a single rear crosswalk, not two more exterior exits.
            stroke(v,ALWAYS,GALLERY,.0062f,s*18.5f,32,3,s*18.5f,41,14);
            line(v,41,s*18.5f,14,s*18.5f,17,GALLERY);
        }
        line(v,41,-18.5f,15.5f,18.5f,15.5f,GALLERY);
        // Cutaway key: a floating stack over two fixed stabilizer prongs. This is an activity
        // symbol for the aggregate branch receipt, not a physical fourth room or a sensor.
        for(int i=0;i<3;i++){
            float a=.774f, b=.711f+i*.020f, c=.853f, d=.722f+i*.020f;
            put(v,a,b,14.04f,LIFT,FIELD);put(v,a+.031f,b+.013f,14.08f,LIFT,FIELD);
            put(v,c,d,14.05f,LIFT,FIELD);put(v,c-.031f,d-.013f,14.01f,LIFT,FIELD);
        }
        // A second, physically mounted set of three floating dies sits over the real phase
        // crystal between the two real stabilizers. It occupies only the optional fixture
        // headroom. It is neither a new inventory nor a moving/hard-colliding world block.
        for(int i=0;i<3;i++)die(34.145f+i*.090f,.34f-i*.035f,v);
        for(int side:new int[]{-1,1}) {
            float x=5.5f+.95f*side;
            bracket(v,x,side,14.48f);
            bracket(v,x,side,14.72f);
        }
    }
    private static void corner(Vertex v,float x,float y,float z,int role,int c){
        v.add(x,y,z,c,role+.5f,.5f);
    }
    // A cropped octagonal die, drawn with luminous thin sides and a readable dark-metal top.
    private static final float[] X8={-.72f,.72f,1,1,.72f,-.72f,-1,-1};
    private static final float[] Z8={-1,-1,-.70f,.70f,1,1,.70f,-.70f};
    private static void die(float h,float r,Vertex v){
        final float cx=5.5f, cz=14.57f, dz=.61f*r;
        for(int i=0;i<8;i++){
            int j=(i+1)&7;
            float ax=cx+X8[i]*r, bx=cx+X8[j]*r, az=cz+Z8[i]*dz, bz=cz+Z8[j]*dz;
            int c=(i%3==0)?0xe7dabcf2:0xaaa8d4c0;
            corner(v,ax,h,az,PLATEN,c);corner(v,bx,h,bz,PLATEN,c);
            corner(v,bx,h+.024f,bz,PLATEN,c);corner(v,ax,h+.024f,az,PLATEN,c);
            // Hollow octagonal top bezel; the center stays optically open from overhead.
            corner(v,ax,h+.024f,az,PLATEN,0xbbc2e1b3);corner(v,bx,h+.024f,bz,PLATEN,0xbbc2e1b3);
            corner(v,cx+.76f*(bx-cx),h+.024f,cz+.76f*(bz-cz),PLATEN,0x71809ea3);
            corner(v,cx+.76f*(ax-cx),h+.024f,cz+.76f*(az-cz),PLATEN,0x71809ea3);
        }
    }
    private static void bracket(Vertex v,float x,int sign,float z){
        float a=x-.16f*sign, b=x-.32f*sign;
        corner(v,x,34.012f,z,STATOR,0x8398aa80);corner(v,x-.044f*sign,34.012f,z,STATOR,0x8398aa80);
        corner(v,a-.044f*sign,34.23f,z,STATOR,0xc9d4e3cb);corner(v,a,34.23f,z,STATOR,0xc9d4e3cb);
        corner(v,a,34.23f,z,STATOR,0xc9d4e3cb);corner(v,b,34.23f,z,STATOR,0xe6d6bde6);
        corner(v,b,34.26f,z,STATOR,0xe6d6bde6);corner(v,a,34.26f,z,STATOR,0xc9d4e3cb);
    }
}
