package com.dishanhai.gt_shanhai.client.renderer.chaos;

import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Real production hologram mesh + both actual GLSL files in a hidden GL surface. This is an
 * optical fixture on a neutral field, not Minecraft, not a photographed player or live telemetry.
 * Arguments: shader/core directory, output directory, optionally "movie" to write 120 frames. */
public final class OrbitalHologramOffscreen {
    private static final int W=800,H=500;
    private final int program;
    private final int count;
    private final float[] projection=new Matrix4f().perspective((float)Math.toRadians(36),W/(float)H,.05f,24).get(new float[16]);
    private final ByteBuffer pixels=BufferUtils.createByteBuffer(W*H*4);
    private OrbitalHologramOffscreen(Path dir) throws Exception {
        program=glCreateProgram();
        int vs=source(dir.resolve("chaos_core_hologram.vsh"), GL_VERTEX_SHADER);
        int fs=source(dir.resolve("chaos_core_hologram.fsh"), GL_FRAGMENT_SHADER);
        glAttachShader(program,vs);glAttachShader(program,fs);glLinkProgram(program);
        if(glGetProgrami(program,GL_LINK_STATUS)==GL_FALSE)throw new IllegalStateException(glGetProgramInfoLog(program));
        glDeleteShader(vs);glDeleteShader(fs);glUseProgram(program);
        var v=new ArrayList<float[]>();
        OrbitalCoreHologramMap.draw((x,y,z,c,u,w)->v.add(new float[]{x,y,z,(c>>>24)/255f, (c>>>16&255)/255f,(c>>>8&255)/255f,(c&255)/255f,u,w}));
        count=v.size()/4*6;
        var data=BufferUtils.createFloatBuffer(count*9);
        for(int i=0;i<v.size();i+=4)for(int j:new int[]{0,1,2,0,2,3})data.put(v.get(i+j));
        data.flip();
        glBindVertexArray(glGenVertexArrays()); glBindBuffer(GL_ARRAY_BUFFER,glGenBuffers());
        glBufferData(GL_ARRAY_BUFFER,data,GL_STATIC_DRAW);
        attr("Position",3,0);attr("Color",4,12);attr("UV0",2,28);
        glUniformMatrix4fv(glGetUniformLocation(program,"ProjMat"),false,projection);
        glUniform1f(glGetUniformLocation(program,"HologramOpacity"),.94f);
        glEnable(GL_DEPTH_TEST); glDepthFunc(GL_LEQUAL);glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA,GL_ZERO,GL_ONE);
        glViewport(0,0,W,H);glClearColor(.026f,.035f,.055f,1);
    }
    private static int source(Path f,int type)throws Exception{
        int id=glCreateShader(type);glShaderSource(id,Files.readString(f));glCompileShader(id);
        if(glGetShaderi(id,GL_COMPILE_STATUS)==GL_FALSE)throw new IllegalStateException(f+": "+glGetShaderInfoLog(id));
        return id;
    }
    private void attr(String name,int n,int offs){
        int at=glGetAttribLocation(program,name);
        if(at<0)throw new AssertionError(name);
        glEnableVertexAttribArray(at);glVertexAttribPointer(at,n,GL_FLOAT,false,36,offs);
    }
    private void draw(float yaw,float clock,float signal,boolean sealed,boolean foreground){
        glDepthMask(true);glClearDepth(1);glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
        if(foreground){glEnable(GL_SCISSOR_TEST);glScissor(W/3,0,W/3,H);glClearDepth(.02);glClear(GL_DEPTH_BUFFER_BIT);glDisable(GL_SCISSOR_TEST);}
        glDepthMask(false);
        float cx=5.50f,cy=34.95f,cz=14.26f, radius=3.65f;
        float[] view=new Matrix4f().lookAt(cx+(float)Math.sin(yaw)*radius, cy+.14f,cz-(float)Math.cos(yaw)*radius,cx,cy,cz,0,1,0).get(new float[16]);
        glUniformMatrix4fv(glGetUniformLocation(program,"ModelViewMat"),false,view);
        glUniform1f(glGetUniformLocation(program,"HologramTime"),clock);
        glUniform1f(glGetUniformLocation(program,"HologramActivity"),signal);
        glUniform1f(glGetUniformLocation(program,"ChartFacing"),OrbitalCoreHologramMap.chartFacing(OrbitalCoreRelief.NEAR_Z-(cz-Math.cos(yaw)*radius)));
        glUniform1f(glGetUniformLocation(program,"SealedHall"),sealed?1:0);
        glDrawArrays(GL_TRIANGLES,0,count);
    }
    private int[] read(){
        glReadPixels(0,0,W,H,GL_RGBA,GL_UNSIGNED_BYTE,pixels);int[] a=new int[W*H];
        for(int y=0;y<H;y++)for(int x=0;x<W;x++){
            int o=(y*W+x)*4;
            a[(H-y-1)*W+x]=0xff000000|((pixels.get(o)&255)<<16)|((pixels.get(o+1)&255)<<8)|(pixels.get(o+2)&255);
        }return a;
    }
    private static void save(Path f,int[] a)throws Exception{
        var image=new BufferedImage(W,H,BufferedImage.TYPE_INT_RGB);image.setRGB(0,0,W,H,a,0,W);ImageIO.write(image,"PNG",f.toFile());
    }
    private static int changed(int[] a,int[] b){int n=0;for(int i=0;i<a.length;i++)if(a[i]!=b[i])n++;return n;}
    public static void main(String[] args)throws Exception{
        Path out=Path.of(args[1]);Files.createDirectories(out);
        if(!glfwInit())throw new IllegalStateException("No GLFW context");
        glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);glfwWindowHint(GLFW_DOUBLEBUFFER,GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,3);
        glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);glfwWindowHint(GLFW_DEPTH_BITS,24);
        long window=glfwCreateWindow(W,H,"GTSH isolated optics QA",0,0);
        if(window==0){glfwTerminate();throw new IllegalStateException("GLFW window unavailable");}
        try{
            glfwMakeContextCurrent(window);GL.createCapabilities();
            int depthBits=glGetFramebufferAttachmentParameteri(GL_FRAMEBUFFER,GL_DEPTH,GL_FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE);
            if(depthBits<16)throw new AssertionError("Missing depth");
            var f=new OrbitalHologramOffscreen(Path.of(args[0]));
            f.draw(0,0,0,true,false);int[] rest=f.read();save(out.resolve("01-sealed-rest.png"),rest);
            f.draw(.58f,0,0,true,false);int[] side=f.read();save(out.resolve("02-sealed-oblique.png"),side);
            f.draw(.58f,1.3f,0,true,false);if(!Arrays.equals(side,f.read()))throw new AssertionError("static drift");
            f.draw(.58f,1f,OrbitalCoreHologramMap.signal(OrbitalCoreHologramMap.Mode.SIGNAL,8),true,false);
            int[] active=f.read();save(out.resolve("03-eight-branches.png"),active);
            f.draw(.58f,0,0,false,false);int[] open=f.read();save(out.resolve("04-open-rift.png"),open);
            f.draw(.58f,0,0,true,true);int[] occluded=f.read();save(out.resolve("05-occluded.png"),occluded);
            int front=rest[0], occludedCount=0;
            for(int y=0;y<H;y++)for(int x=0;x<W;x++){int i=y*W+x;
                if(x>=W/3&&x<W/3+W/3){if(occluded[i]!=front)throw new AssertionError("depth leak");
                    if(side[i]!=front)occludedCount++;}
                else if(occluded[i]!=side[i])throw new AssertionError("unoccluded pixels changed");}
            int motion=changed(side,active),survey=changed(side,open);
            if(motion<64||motion>W*H/12||survey<32||occludedCount<1000)throw new AssertionError("missing image difference "+motion+" "+survey+" "+occludedCount);
            f.draw((float)Math.PI,0,0,true,false);int[] rear=f.read();save(out.resolve("06-rear-emitter-only.png"),rear);
            int rearInk=0;for(int pixel:rear)if(pixel!=front)rearInk++;
            if(rearInk<=64||rearInk>occludedCount/3)throw new AssertionError("back face should show only the apparatus: "+rearInk);
            long[] gpu=new long[60];int q=glGenQueries();
            for(int i=-15;i<gpu.length;i++){
                glBeginQuery(GL_TIME_ELAPSED,q);f.draw(.58f,i*.05f,.55f,true,false);glEndQuery(GL_TIME_ELAPSED);
                long ns=glGetQueryObjecti64(q,GL_QUERY_RESULT);if(i>=0)gpu[i]=ns;
            }
            glDeleteQueries(q);Arrays.sort(gpu);
            Files.writeString(out.resolve("measurements.txt"),String.format(Locale.ROOT,
                "fixture=production mesh and GLSL; isolated hidden context, no Minecraft, no live machine%nGPU=%s%nOpenGL=%s%nviewport=%dx%d%ndepth_bits=%d%nquad_vertices=%d%ndraw_calls=1%nstatic_motion_diff=0%nactive_changed_px=%d%nsealed_open_changed_px=%d%ndepth_rejected_px=%d%ndepth_leaked_px=0%nback_face_apparatus_pixels=%d%nGPU clear+draw isolated median_us=%.3f p95_us=%.3f samples=%d%n",
                glGetString(GL_RENDERER),glGetString(GL_VERSION),W,H,depthBits,f.count/6*4,motion,survey,occludedCount,rearInk,gpu[29]/1000.,gpu[56]/1000.,gpu.length));
            if(args.length>2&&args[2].equals("movie")){
                Path frames=out.resolve("frames");Files.createDirectories(frames);
                for(int i=0;i<120;i++){float k=i/24f;f.draw(.6f*(float)Math.sin(Math.PI*i/119),k,.52f,true,false);
                    save(frames.resolve(String.format(Locale.ROOT,"%03d.png",i)),f.read());}
            }
            if(glGetError()!=GL_NO_ERROR)throw new AssertionError("GL error");
        }finally{glfwDestroyWindow(window);glfwTerminate();}
    }
}
