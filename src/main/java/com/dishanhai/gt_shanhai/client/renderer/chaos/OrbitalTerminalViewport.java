package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig;
import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings;
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.phys.Vec3;
import org.joml.*;
import java.io.IOException;
import java.lang.Math;
import static org.lwjgl.opengl.GL33C.*;

/** Independent GUI color/depth target; shaders and the underlying pocket pass stay owned by the world renderer. */
@Mod.EventBusSubscriber(modid=GTDishanhaiMod.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class OrbitalTerminalViewport implements AutoCloseable {
    private static ShaderInstance archivePresent;

    @SubscribeEvent
    public static void registerArchivePresent(RegisterShadersEvent event){
        archivePresent=null;
        try{
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID,"chaos_archive_present"),
                    DefaultVertexFormat.POSITION_TEX),shader->archivePresent=shader);
        }catch(IOException failure){
            GTDishanhaiMod.LOGGER.warn("Chaos archive present shader is unavailable",failure);
        }
    }

    private TextureTarget target;
    private final int[] parentViewport = new int[4];
    private final OrbitalTerminalTargets staging=new OrbitalTerminalTargets();
    private final OrbitalUniverse universe;
    private final Vector3f aim=new Vector3f(),goal=new Vector3f();
    private final OrbitalFocus focusMotion=new OrbitalFocus();
    private float offset;
    private final Matrix4f view=new Matrix4f(),projection=new Matrix4f(),projected=new Matrix4f();
    private float yaw=.6f,pitch=.25f,distance=49;
    private int selected=-1;
    private int inspected=-2;
    private long lastNanos;
    private float sceneTime;
    public record Target(String kind,float x,float y,float z,float radius){}
    private Target targetInfo,inspectedInfo;
    public boolean fromPointer(){return inspectedInfo!=null;}
    private final Vector3f near=new Vector3f(),far=new Vector3f();
    private final Matrix4f inverse=new Matrix4f();

    public Target targetInfo(){return ready?(inspectedInfo!=null?inspectedInfo:targetInfo):null;}
    public Target cameraTarget(){return ready?targetInfo:null;}
    private boolean ready,archiveMode,archiveCore;
    public boolean hasArchiveCore(){return ready&&archiveMode&&archiveCore;}
    /** A structure-only viewport never constructs a speculative universe or renders fake telemetry. */
    public OrbitalTerminalViewport(){universe=null;}
    public OrbitalTerminalViewport(long seed){universe=new OrbitalUniverse(seed,staging);}
    private void freeAim(){goal.set(aim);selected=-2;clearInspection();targetInfo=null;}
    private void takeCamera(){if(focusMotion.interrupt())freeAim();}
    public void orbit(double dx,double dy){takeCamera();yaw+=(float)dx*.012f;pitch=Math.clamp(pitch+(float)dy*.012f,-1.47f,1.47f);lastNanos=0;}
    public void zoom(double d){takeCamera();distance=Math.clamp(distance*(float)Math.pow(.87,d),2,135);lastNanos=0;}
    public void pan(double dx,double dy){focusMotion.interrupt();float s=distance*.0022f;aim.x-=dx*s*Math.cos(yaw);aim.z+=dx*s*Math.sin(yaw);aim.y+=dy*s;freeAim();lastNanos=0;}
    public String cameraState(){return yaw+","+pitch+","+distance+","+selected;}
    public int selection(){return selected;}
    public boolean isReady(){return ready;}
    public boolean observationFailed(){return universe!=null&&(!OrbitalUniverse.terminalShadersReady()||universe.terminalLoadFailed());}
    public void lock(int i){
        var info=universe==null?null:universe.terminalTarget(i,sceneTime);if(info==null)return;
        clearInspection();selected=i;targetInfo=info;goal.set(info.x(),info.y(),info.z());focusMotion.begin(aim,goal,System.nanoTime());lastNanos=0;
    }
    public void clearInspection(){inspected=-2;inspectedInfo=null;}
    public void lockInspection(){if(inspectedInfo!=null)lock(inspected);}
    public void unlock(){focusMotion.interrupt();freeAim();lastNanos=0;}
    public void reset(){yaw=.6f;pitch=.25f;distance=49;lock(-1);}
    public void center(float clipX){if(offset!=clipX){offset=clipX;lastNanos=0;}}
    public boolean focusPoint(Vector4f out){
        var object=targetInfo();
        // A catalogue lock can follow an LOD-culled or obscured target, but it cannot claim a visible pin.
        return projectObject(object,out)&&rayId(out.x,out.y)==(fromPointer()?inspected:selected);
    }
    public boolean corePoint(Vector4f out){
        return isCurrentObservation()&&projectObject(universe.terminalTarget(-1,sceneTime),out)&&rayId(out.x,out.y)==-1;
    }
    private boolean projectObject(Target object,Vector4f out){
        if(!isCurrentObservation()||object==null)return false;
        projected.transform(out.set(object.x(),object.y(),object.z(),1));if(out.w<=.001f)return false;
        out.set(out.x/out.w*.5f+.5f,.5f-out.y/out.w*.5f,out.z/out.w,1);
        return out.z>=-1&&out.z<=1;
    }
    /** Bounding radius of the actual projected sphere about its projected centre. For an
     * off-axis sphere include the shift between its perspective silhouette and centre. */
    public static int opticalExtent(double lateral,double depth,double radius,double focal){
        if(depth<=radius)return Integer.MAX_VALUE/4;
        double d2=depth*depth-radius*radius;
        return (int)Math.min(Integer.MAX_VALUE/4,Math.ceil(focal*radius*
            (Math.sqrt(d2+lateral*lateral)+lateral*radius/depth)/d2));
    }
    public int markerRadius(int height){
        return markerRadius(targetInfo(),height);
    }
    public int coreMarkerRadius(int height){
        return isCurrentObservation()?markerRadius(universe.terminalTarget(-1,sceneTime),height):0;
    }
    private int markerRadius(Target object,int height){
        if(object==null)return 0;
        // At this point view carries the archive-origin translation; target coordinates are core-relative.
        var center=OrbitalUniverse.terminalCenter();
        view.transformPosition(far.set(object.x()+(float)center.x,object.y()+(float)center.y,object.z()+(float)center.z));
        return opticalExtent(Math.hypot(far.x,far.y),-far.z,object.radius(),Math.abs(projection.m11())*height*.5);
    }
    public int count(){return universe==null?0:universe.terminalTargetCount();}
    public boolean isCurrentObservation(){return ready&&!archiveMode&&universe!=null&&universe.hasTerminalFrame();}
    public boolean pick(double ux,double uy){
        int hit=rayId(ux,uy);
        inspected=hit;
        inspectedInfo=universe==null?null:universe.terminalTarget(hit,sceneTime);
        return inspectedInfo!=null;
    }
    private int rayId(double ux,double uy){
        if(!ready||target==null||archiveMode||universe==null||ux<0||ux>=1||uy<0||uy>=1)return -2;
        inverse.set(projected).invert();
        float x=2*(float)ux-1,y=1-2*(float)uy;
        inverse.transformProject(near.set(x,y,-1));inverse.transformProject(far.set(x,y,1));
        return universe.pickTerminalFrame(near,far);
    }
    /** Opt-in CI probes, never on the player input/render path. A single private depth read is used
     * to independently verify the CPU front face against the actual OpenGL depth attachment. */
    public String traceWorldPoint(boolean drawn,int w,int h,int l,int t,int r,int b){
        if(!Boolean.getBoolean("gt_shanhai.terminal.trace")||!isCurrentObservation())return "";
        var clip=new Vector4f();
        for(int id=0;id<count();id++){
            if(universe.isInFrame(id)!=drawn)continue;var o=universe.terminalTarget(id,sceneTime);
            projected.transform(clip.set(o.x(),o.y(),o.z(),1));if(clip.w<=0||Math.abs(clip.z)>clip.w)continue;
            int x=Math.round((clip.x/clip.w*.5f+.5f)*w),y=Math.round((.5f-clip.y/clip.w*.5f)*h);
            if(x<l||x>=r||y<t||y>=b)continue;int hit=rayId(x/(double)w,y/(double)h);
            if(drawn?hit==id:hit==-2)return x+"|"+y+"|"+id+"|"+hit;
        }return "";
    }
    public String traceSolidPoint(OrbitalTerminalStructure s,int x0,int y0,int w,int h){
        if(!Boolean.getBoolean("gt_shanhai.terminal.trace")||!ready||target==null||!archiveMode||s==null)return "";
        for(int y=6;y<h-6;y+=4)for(int x=6;x<w-6;x+=4){
            float u=x/(float)w,v=y/(float)h;String sample=s.verifyRay(u,v);if(sample.isEmpty())continue;
            int previous=glGetInteger(GL_READ_FRAMEBUFFER_BINDING);float[] depth={1};
            try{glBindFramebuffer(GL_READ_FRAMEBUFFER,target.frameBufferId);
                glReadPixels(Math.min(target.width-1,(int)(u*target.width)),Math.min(target.height-1,(int)((1-v)*target.height)),1,1,GL_DEPTH_COMPONENT,GL_FLOAT,depth);
            }finally{glBindFramebuffer(GL_READ_FRAMEBUFFER,previous);}
            String[] parts=sample.split("\\|");if(depth[0]<1&&Math.abs(depth[0]-Float.parseFloat(parts[2]))<.00001f)
                return (x0+x)+"|"+(y0+y)+"|"+sample+"|"+depth[0];
        }return "";
    }
    public void draw(GuiGraphics g,int x,int y,int w,int h,float seconds,float core,float extraction,int mask,boolean low,boolean reduced){
        drawTarget(g,x,y,w,h,seconds,core,extraction,mask,low,reduced,null,0,null,w,h);
    }
    public void drawStable(GuiGraphics g,int x,int y,int w,int h,int surfaceW,int surfaceH,float seconds,
                           float core,float extraction,int mask,boolean low,boolean reduced){
        drawTarget(g,x,y,w,h,seconds,core,extraction,mask,low,reduced,null,0,null,surfaceW,surfaceH);
    }
    public void drawArchive(GuiGraphics g,int x,int y,int w,int h,OrbitalTerminalStructure structure,float seconds,float core,float extraction,int mask,boolean low,boolean reduced){
        drawArchive(g,x,y,w,h,structure,seconds,core,extraction,mask,low,reduced,null);
    }
    public void drawArchive(GuiGraphics g,int x,int y,int w,int h,OrbitalTerminalStructure structure,float seconds,
                            float core,float extraction,int mask,boolean low,boolean reduced,
                            TerminalArchiveBlit.Placement placement){
        drawTarget(g,x,y,w,h,seconds,core,extraction,mask,low,reduced,structure,0,placement,w,h);
    }
    public void invalidate(){lastNanos=0;}
    private void drawTarget(GuiGraphics g,int x,int y,int w,int h,float seconds,float core,float extraction,int mask,
                            boolean low,boolean reduced,OrbitalTerminalStructure structure,float clipX,
                            TerminalArchiveBlit.Placement placement,int rasterW,int rasterH){
        if(w<10||h<10||structure==null&&OrbitalClientConfig.quality()==OrbitalClientConfig.Quality.OFF)return;
        var quad=placement==null ? new TerminalArchiveBlit.Quad(x,y,x+w,y+h,0,1,1,0) : placement.visible();
        if(quad==null)return;
        g.flush();
        try (var bindings = new RenderTargetBindings()) {
            bindings.useUnitZero();
            drawFrame(g,x,y,w,h,seconds,core,extraction,mask,low,reduced,structure,clipX,bindings,quad,rasterW,rasterH,
                    placement==null ? 1f : placement.opacity());
        }
    }
    private int previousX,previousY,previousW,previousH;
    private void drawFrame(GuiGraphics g,int x,int y,int w,int h,float seconds,float core,float extraction,int mask,
                           boolean low,boolean reduced,OrbitalTerminalStructure structure,float clipX,RenderTargetBindings bindings,
                           TerminalArchiveBlit.Quad quad,int rasterW,int rasterH,float opacity){
        boolean modeChanged=archiveMode!=(structure!=null);
        if(modeChanged){archiveMode=structure!=null;archiveCore=false;invalidate();}
        var window=Minecraft.getInstance().getWindow();
        glGetIntegerv(GL_VIEWPORT,parentViewport);
        int maxEdge=low?420:archiveMode?1220:840;
        double density=TerminalViewport.rasterDensity(rasterW,rasterH,window.getGuiScaledWidth(),window.getGuiScaledHeight(),
                parentViewport[2],parentViewport[3],maxEdge);
        // Near-native sampling for detail, with explicit pixel and maximum-edge bounds.
        if(archiveMode&&!low){
            double budget=Math.sqrt(700_000/((double)w*h));
            density=Math.min(budget,Math.min(maxEdge/(double)Math.max(w,h),density*1.12));
        }
        int px=Math.max(1,(int)Math.round(rasterW*density)), py=Math.max(1,(int)Math.round(rasterH*density));
        boolean moved=!archiveMode&&(previousX!=x||previousY!=y||previousW!=w||previousH!=h);
        previousX=x;previousY=y;previousW=w;previousH=h;
        long now=System.nanoTime();
        boolean resize=target==null||target.width!=px||target.height!=py;
        if(resize||modeChanged||moved||now-lastNanos>(low?100_000_000:33_333_333)){
            double clearDepth=glGetDouble(GL_DEPTH_CLEAR_VALUE);
            var oldProj=new Matrix4f(RenderSystem.getProjectionMatrix());var sorting=RenderSystem.getVertexSorting();
            var shader=RenderSystem.getShader();int tex=RenderSystem.getShaderTexture(0);
            int[] vp=parentViewport;float[] clear=new float[4];glGetFloatv(GL_COLOR_CLEAR_VALUE,clear);
            boolean depth=glIsEnabled(GL_DEPTH_TEST),write=glGetBoolean(GL_DEPTH_WRITEMASK),blend=glIsEnabled(GL_BLEND),
                    cull=glIsEnabled(GL_CULL_FACE),scissor=glIsEnabled(GL_SCISSOR_TEST);
            int func=glGetInteger(GL_DEPTH_FUNC),s=glGetInteger(GL_BLEND_SRC_RGB),d=glGetInteger(GL_BLEND_DST_RGB),
                    sa=glGetInteger(GL_BLEND_SRC_ALPHA),da=glGetInteger(GL_BLEND_DST_ALPHA);
            int[] box=new int[4];if(scissor)glGetIntegerv(GL_SCISSOR_BOX,box);
            try(var timing=StarLifterProfile.begin(structure==null?"Chaos.Terminal.Observation":"Chaos.Terminal.ArchiveTarget",true)){
                if(scissor)RenderSystem.disableScissor();
                if(target==null)target=new TextureTarget(px,py,true,Minecraft.ON_OSX);
                else if(resize) {
                    bindings.retiring(target);
                    target.resize(px,py,Minecraft.ON_OSX);
                }
                if(resize||modeChanged)target.setFilterMode(archiveMode?GL_LINEAR:GL_NEAREST);
                RenderSystem.depthMask(true);
                target.setClearColor(0,0,0,0);
                target.clear(Minecraft.ON_OSX);
                target.bindWrite(true);
                if (structure == null) {
                    // The host is the actual local stellar atlas already drawn by the workbench, not a black
                    // rectangle. Copy to our private target before the pocket captures its refraction input.
                    double sx = vp[2] / (double)window.getGuiScaledWidth();
                    double sy = vp[3] / (double)window.getGuiScaledHeight();
                    int left = vp[0] + (int)Math.round(x * sx);
                    int right = vp[0] + (int)Math.round((x+w) * sx);
                    int bottom = vp[1] + vp[3] - (int)Math.round((y+h) * sy);
                    int top = vp[1] + vp[3] - (int)Math.round(y * sy);
                    glBindFramebuffer(GL_READ_FRAMEBUFFER,bindings.drawFramebuffer());
                    glBlitFramebuffer(left,bottom,right,top,0,0,px,py,GL_COLOR_BUFFER_BIT,GL_LINEAR);
                    glBindFramebuffer(GL_READ_FRAMEBUFFER,bindings.readFramebuffer());
                }
                if(structure!=null){
                    RenderSystem.enableDepthTest();RenderSystem.depthMask(true);RenderSystem.depthFunc(GL_LEQUAL);
                    RenderSystem.disableBlend();RenderSystem.disableCull();
                    archiveCore=false;structure.draw(px/(float)py,clipX,reduced);ready=structure.ready();
                    if(ready&&!structure.isolated()&&universe!=null&&core>0&&OrbitalClientConfig.quality()!=OrbitalClientConfig.Quality.OFF
                            &&!observationFailed()&&universe.ready()){
                        // Same seed, same archive-local camera and the opaque structure's private depth.
                        RenderSystem.setProjectionMatrix(structure.projection(),VertexSorting.DISTANCE_TO_ORIGIN);
                        RenderSystem.enableDepthTest();RenderSystem.depthMask(false);RenderSystem.enableBlend();
                        RenderSystem.blendFuncSeparate(GL_SRC_ALPHA,GL_ONE,GL_ONE,GL_ONE);
                        universe.drawPocket(target,structure.model(),low?3:2,reduced?0:seconds,core,.35f,extraction,mask,true,false,
                                OrbitalClientConfig.budget(low?OrbitalClientConfig.Quality.LOW:OrbitalClientConfig.quality(),0));archiveCore=true;
                    }
                }else{
                sceneTime=reduced?0:seconds;targetInfo=universe.terminalTarget(selected,sceneTime);
                inspectedInfo=universe.terminalTarget(inspected,sceneTime);
                if(targetInfo!=null)goal.set(targetInfo.x(),targetInfo.y(),targetInfo.z());
                focusMotion.sample(aim,goal,now,reduced);
                projection.translation(offset,0,0).perspective((float)Math.toRadians(56),w/(float)h,.12f,450f);
                view.identity().translate(0,0,-distance).rotateX(pitch).rotateY(yaw).translate(-aim.x,-aim.y,-aim.z);
                projected.set(projection).mul(view);
                Vec3 center=OrbitalUniverse.terminalCenter();view.translate(-(float)center.x,-(float)center.y,-(float)center.z);
                RenderSystem.setProjectionMatrix(projection,VertexSorting.DISTANCE_TO_ORIGIN);
                RenderSystem.enableDepthTest();RenderSystem.depthFunc(GL_LEQUAL);RenderSystem.depthMask(false);
                RenderSystem.disableCull();RenderSystem.enableBlend();RenderSystem.blendFuncSeparate(GL_SRC_ALPHA,GL_ONE,GL_ZERO,GL_ONE);
                ready=!observationFailed()&&universe.ready();
                if(ready){
                    var quality=low?OrbitalClientConfig.Quality.LOW:OrbitalClientConfig.quality();
                    if(OrbitalClientConfig.quality()!=OrbitalClientConfig.Quality.OFF)universe.drawPocket(target,view,low?2:0,reduced?0:seconds,core,.35f,extraction,mask,true,false,OrbitalClientConfig.budget(quality,0));
                    else ready=false;
                }
                }
                lastNanos=now;
            } finally {
                bindings.restoreFramebuffers();
                glClearDepth(clearDepth);RenderSystem.clearColor(clear[0],clear[1],clear[2],clear[3]);
                RenderSystem.viewport(vp[0],vp[1],vp[2],vp[3]);RenderSystem.setProjectionMatrix(oldProj,sorting);
                if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();RenderSystem.depthFunc(func);RenderSystem.depthMask(write);
                if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();RenderSystem.blendFuncSeparate(s,d,sa,da);
                if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
                if(scissor)RenderSystem.enableScissor(box[0],box[1],box[2],box[3]);
                RenderSystem.setShader(()->shader);RenderSystem.setShaderTexture(0,tex);
            }
        }
        var shader=RenderSystem.getShader();int tex=RenderSystem.getShaderTexture(0);
        boolean archive=structure!=null;
        boolean wasBlend=glIsEnabled(GL_BLEND);
        int src=glGetInteger(GL_BLEND_SRC_RGB),dst=glGetInteger(GL_BLEND_DST_RGB),srcA=glGetInteger(GL_BLEND_SRC_ALPHA),dstA=glGetInteger(GL_BLEND_DST_ALPHA);
        int equation=archive?glGetInteger(GL_BLEND_EQUATION_RGB):0;
        int equationA=archive?glGetInteger(GL_BLEND_EQUATION_ALPHA):0;
        int sampler=archive?glGetIntegeri(GL_SAMPLER_BINDING,0):0;
        float[] previousInk=null;
        try{
            if(archive){
                RenderSystem.enableBlend();
                // The shader declares these same factors: its cached BlendMode must never
                // override our premultiplied blit with vanilla position_tex SRC_ALPHA.
                RenderSystem.blendEquation(GL_FUNC_ADD);
                RenderSystem.blendFuncSeparate(GL_ONE,GL_ONE_MINUS_SRC_ALPHA,GL_ONE,GL_ONE_MINUS_SRC_ALPHA);
                glBindSampler(0,0);
                // Fade premultiplied RGB and coverage together, only on this last quad.
                // The private model target, its depth and its refresh cadence stay untouched.
                var ink=RenderSystem.getShaderColor();
                if(ink[0]!=opacity || ink[1]!=opacity || ink[2]!=opacity || ink[3]!=opacity){
                    previousInk=ink.clone();
                    RenderSystem.setShaderColor(opacity,opacity,opacity,opacity);
                }
            }
            RenderSystem.setShader(()->archive&&archivePresent!=null?archivePresent:GameRenderer.getPositionTexShader());
            RenderSystem.setShaderTexture(0,target.getColorTextureId());
            var m=g.pose().last().pose();var b=Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
            b.vertex(m,quad.left(),quad.bottom(),0).uv(quad.uLeft(),quad.vBottom()).endVertex();
            b.vertex(m,quad.right(),quad.bottom(),0).uv(quad.uRight(),quad.vBottom()).endVertex();
            b.vertex(m,quad.right(),quad.top(),0).uv(quad.uRight(),quad.vTop()).endVertex();
            b.vertex(m,quad.left(),quad.top(),0).uv(quad.uLeft(),quad.vTop()).endVertex();
            BufferUploader.drawWithShader(b.end());
        }finally{
            if(archive){
                if(previousInk!=null)RenderSystem.setShaderColor(previousInk[0],previousInk[1],previousInk[2],previousInk[3]);
                glBindSampler(0,sampler);
                glBlendEquationSeparate(equation,equationA);
                RenderSystem.blendFuncSeparate(src,dst,srcA,dstA);
                if(!wasBlend)RenderSystem.disableBlend();
            }
            RenderSystem.setShader(()->shader);RenderSystem.setShaderTexture(0,tex);
        }
    }
    @Override public void close() {
        try (var bindings = new RenderTargetBindings()) {
            try {
                ready = false;
                if (universe != null) universe.close();
                staging.close();
                if (target != null) {
                    var retired = target;
                    target = null;
                    bindings.retiring(retired);
                    retired.destroyBuffers();
                }
            } finally {
                bindings.forgetDeleted();
            }
        }
    }
}
