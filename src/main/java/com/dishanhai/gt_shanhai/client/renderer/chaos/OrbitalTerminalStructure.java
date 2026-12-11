package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalMesh;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.model.BakedModel;
import static org.lwjgl.opengl.GL33C.*;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import java.lang.Math;
import java.nio.ByteBuffer;
import java.util.BitSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Only this screen owns the GL buffer. Selection projects through exactly the matrix used to draw its mesh. */
public final class OrbitalTerminalStructure implements AutoCloseable {
    private static final int[][] CORNERS={{0,4,6,2},{1,3,7,5},{0,1,5,4},{2,6,7,3},{0,2,3,1},{4,5,7,6}};
    private static final float[] LIGHT={.74f,.94f,.54f,1.12f,.76f,1.01f};
    // 1.20.1 BufferBuilder uses raw native allocation and has no close method.
    // The render thread reuses this CPU staging allocation; it never owns a GL object.
    private static BufferBuilder staging;
    private final boolean rift;
    private final CompletableFuture<OrbitalTerminalMesh.Surface> source;
    private CompletableFuture<PackedArchive> packed;
    private final boolean textured;
    private OrbitalArchiveMaterials materials;
    private BakedModel resourceGeneration;
    private int archiveTexture;
    // Only the last viewed archive is retained, and UVs are scoped to the active resource reload.
    private record Detail(OrbitalTerminalMesh.Surface surface,BakedModel generation,OrbitalArchiveMaterials materials,
                          CompletableFuture<PackedArchive> packed){}
    private static Detail detailCache;
    record PackedArchive(ByteBuffer vertices, OrbitalArchiveFraming framing) {}
    private OrbitalArchiveFraming framing;
    private boolean frameProjected;
    private final Vector4f selectionMarker=new Vector4f();
    private boolean markerDirty=true,markerVisible;
    private final TerminalSceneQueue sliceJobs;
    private record PackedSlice(ByteBuffer vertices,BitSet modules,int faces,long packNanos){}
    private CompletableFuture<PackedSlice> pendingSlice;
    private final Matrix4f projected=new Matrix4f(),nextProjection=new Matrix4f(),model=new Matrix4f(),projection=new Matrix4f();
    private final Vector3f center=new Vector3f(),goal=new Vector3f();
    public OrbitalTerminalStructure() { this(false); }
    public OrbitalTerminalStructure(boolean rift) { this(rift,false); }
    public OrbitalTerminalStructure(boolean rift, boolean sealed) {
        this(rift,OrbitalTerminalMesh.request(rift,sealed),null,Util.backgroundExecutor());
    }
    OrbitalTerminalStructure(boolean rift,CompletableFuture<OrbitalTerminalMesh.Surface> source,
                             CompletableFuture<PackedArchive> packed,Executor sliceExecutor) {
        this.rift=rift;
        this.source=source;
        this.packed=packed;
        this.textured=packed==null;
        sliceJobs=new TerminalSceneQueue(sliceExecutor);
    }
    private VertexBuffer mesh,isolated;
    private Set<String> filter,uploadedFilter;
    private BitSet drawnModules;
    private int section,builtSection,drawnFaces;
    private float yaw=OrbitalArchiveFraming.YAW,pitch=OrbitalArchiveFraming.PITCH,zoom=1;
    private final OrbitalFocus focusMotion = new OrbitalFocus();
    private int selection=-1,blocks;
    public record View(float yaw,float pitch,float zoom,int selected,float cx,float cy,float cz,float gx,float gy,float gz){}
    public View view(){return new View(yaw,pitch,zoom,selection,center.x,center.y,center.z,goal.x,goal.y,goal.z);}
    public void view(View v){
        if(v==null){reset();center.zero();focusMotion.interrupt();return;}
        yaw=v.yaw;pitch=v.pitch;zoom=v.zoom;selection=v.selected;markerDirty=true;
        center.set(v.cx,v.cy,v.cz);goal.set(v.gx,v.gy,v.gz);focusMotion.begin(center,goal,System.nanoTime());
    }
    public void isolate(String module,int layer){
        showModules(module==null?null:Set.of(module),layer);
    }
    /** null means the complete archive, an empty set deliberately leaves no selectable geometry. */
    public void showModules(Set<String> modules,int layer){
        if(section==layer&&Objects.equals(filter,modules))return;
        cancelSlice();filter=modules==null?null:Set.copyOf(modules);section=layer;
    }
    public void sectionView(int layer){if(layer==1){yaw=0;pitch=1.46f;}else if(layer==2){yaw=0;pitch=.04f;}}
    boolean isolated(){return uploadedFilter!=null||builtSection!=0;}
    public boolean switchingGeometry(){return builtSection!=section||!Objects.equals(uploadedFilter,filter);}
    public String cameraState(){return yaw+","+pitch+","+zoom+","+selection;}
    public int selection(){return selection;}
    public void clearSelection(){selection=-1;markerDirty=true;}
    public int blocks(){return blocks;}
    public int detailStep(){var s=source.isCompletedExceptionally()?null:source.getNow(null);return s==null?0:s.step();}
    public int visibleQuads(){var meshView=source.isCompletedExceptionally()?null:source.getNow(null);
        if(meshView==null||!ready()||isolated()&&isolated==null)return 0;
        return isolated()?drawnFaces:meshView.faces().length;
    }
    public boolean failed(){return source.isCompletedExceptionally()||packed!=null&&packed.isCompletedExceptionally()
            ||pendingSlice!=null&&pendingSlice.isCompletedExceptionally();}
    public boolean ready(){return mesh!=null;}
    private void takeCamera(){if(focusMotion.interrupt())goal.set(center);}
    public void orbit(double dx,double dy){takeCamera();yaw+=(float)dx*.01f;pitch=Math.clamp(pitch+(float)dy*.012f,-1.47f,1.47f);}
    public void zoom(double delta){takeCamera();zoom=Math.clamp(zoom*(float)Math.pow(1.14,delta),.48f,3.1f);}
    public void reset(){clearSelection();goal.zero();focusMotion.begin(center,goal,System.nanoTime());zoom=1;yaw=OrbitalArchiveFraming.YAW;pitch=OrbitalArchiveFraming.PITCH;}
    public void select(int i,boolean focus){var list=OrbitalTerminalTopology.parts(rift);if(i<0||i>=list.size())return;if(selection!=i)markerDirty=true;selection=i;
        if(focus){
            var part=list.get(i);
            var p=part.offset(); goal.set(p.getX()+.5f,p.getY()+.5f,p.getZ()+.5f);
            var s=source.isCompletedExceptionally()?null:source.getNow(null);
            int module=s==null?-1:java.util.Arrays.asList(s.modules()).indexOf(part.module());
            // Multiple live anchors may share a module; use the exact anchor instead of centering
            // a different endpoint. Modules with one anchor use their actual archive extents.
            if(module>=0&&list.stream().filter(other->part.module().equals(other.module())).count()==1){
                int[] faces=s.slices()[section][module+1];
                if(faces.length>0){
                    int minX=Integer.MAX_VALUE,minY=minX,minZ=minX,maxX=Integer.MIN_VALUE,maxY=maxX,maxZ=maxX;
                    for(int face:faces){int id=face>>>3,x=id%s.side(),y=id/s.side()%s.side(),z=id/(s.side()*s.side());
                        minX=Math.min(x,minX);maxX=Math.max(x,maxX);minY=Math.min(y,minY);maxY=Math.max(y,maxY);
                        minZ=Math.min(z,minZ);maxZ=Math.max(z,maxZ);}
                    goal.set((minX+maxX+1)*.5f-s.half(),(minY+maxY+1)*.5f-s.half(),(minZ+maxZ+1)*.5f-s.half())
                            .mul(s.step());
                }
            }
            focusMotion.begin(center,goal,System.nanoTime());
        }}
    private String hitOwner="-";
    public String hitOwner(){return hitOwner;}
    /** Resolve the first rendered archive surface, never a projected anchor behind a different module. */
    public boolean pick(float x,float y,java.util.List<OrbitalTerminalTopology.Part> candidates){
        hitOwner="-";if(switchingGeometry()||!ready()||x<0||x>=1||y<0||y>=1)return false;
        var s=source.getNow(null);if(s==null)return false;
        var hit=trace(x,y,-1);
        if(hit==null)return false;String owner=s.modules()[hit.module()];hitOwner=owner+":"+hit.cell();
        var parts=OrbitalTerminalTopology.parts(rift);
        var chosen=nearestPart(hit,owner,candidates);
        if(chosen==null)return false;select(parts.indexOf(chosen),false);return true;
    }

    private OrbitalTerminalTopology.Part nearestPart(OrbitalTerminalMesh.Hit hit,String owner,
                                                    java.util.List<OrbitalTerminalTopology.Part> candidates){
        double best=Double.POSITIVE_INFINITY;OrbitalTerminalTopology.Part chosen=null;
        for(var p:candidates)if(owner.equals(p.module())&&(builtSection!=1||p.offset().getY()>=0)&&(builtSection!=2||p.offset().getZ()>=0)){
            double d=p.offset().distToCenterSqr(hit.x(),hit.y(),hit.z());
            if(d<best){best=d;chosen=p;}
        }
        return chosen;
    }

    /** Don't draw the selected label over an unselected foreground module or outside the scene. */
    public boolean projectSelection(Vector4f out){
        if(!frameProjected||selection<0||switchingGeometry())return false;
        if(markerDirty){
            markerVisible=resolveSelectionMarker();
            markerDirty=false;
        }
        if(markerVisible)out.set(selectionMarker);
        return markerVisible;
    }
    private boolean resolveSelectionMarker(){
        var parts=OrbitalTerminalTopology.parts(rift);
        if(selection>=parts.size())return false;
        var part=parts.get(selection);
        if(!project(part.offset(),selectionMarker)||selectionMarker.x<0||selectionMarker.x>=1
                ||selectionMarker.y<0||selectionMarker.y>=1)return false;
        var hit=trace(selectionMarker.x,selectionMarker.y,-1);
        return hit!=null && part.module().equals(source.getNow(null).modules()[hit.module()])
                && part.equals(nearestPart(hit,part.module(),parts))
                && project((float)hit.x(),(float)hit.y(),(float)hit.z(),selectionMarker);
    }

    private OrbitalTerminalMesh.Hit trace(float x,float y,int skip){
        if(!ready()||isolated()&&isolated==null)return null;
        var s=source.getNow(null);if(s==null)return null;
        var inverse=new Matrix4f(projected).invert();
        var near=inverse.transform(new Vector4f(2*x-1,1-2*y,-1,1));near.div(near.w);
        var far=inverse.transform(new Vector4f(2*x-1,1-2*y,1,1));far.div(far.w);
        return OrbitalTerminalMesh.hitSelected(s,near.x,near.y,near.z,far.x,far.y,far.z,builtSection,drawnModules,skip);
    }
    String verifyRay(float x,float y){
        var a=trace(x,y,-1);if(a==null)return "";var b=trace(x,y,a.module());if(b==null)return "";
        var s=source.getNow(null);String name=s.modules()[a.module()];
        if(OrbitalTerminalTopology.parts(rift).stream().noneMatch(p->name.equals(p.module())))return "";
        var point=projected.transform(new Vector4f((float)a.x(),(float)a.y(),(float)a.z(),1));
        return name+"|"+s.modules()[b.module()]+"|"+(point.z/point.w*.5f+.5f);
    }
    public boolean project(BlockPos p,Vector4f out){return !switchingGeometry()&&project(p.getX()+.5f,p.getY()+.5f,p.getZ()+.5f,out);}
    public boolean projectCore(Vector4f out){var p=OrbitalUniverse.terminalCenter();return project((float)p.x,(float)p.y,(float)p.z,out);}
    private boolean project(float x,float y,float z,Vector4f out){if(!ready())return false;
        projected.transform(out.set(x,y,z,1));
        if(out.w<=.001f)return false;out.set(out.x/out.w*.5f+.5f,.5f-out.y/out.w*.5f,out.z/out.w,1);return out.z>=-1&&out.z<=1;}
    void draw(float aspect,float clipX, boolean reduced){
        prepareGeometry();if(!ready())return;
        focusMotion.sample(center,goal,System.nanoTime(),reduced);
        float tanHalfAngle=framing.halfAngleTan(aspect)/zoom;
        projection.translation(clipX,0,0).perspective((float)(2*Math.atan(tanHalfAngle)),aspect,.5f,1150);
        model.identity().translate(0,0,-OrbitalArchiveFraming.DISTANCE).rotateX(pitch).rotateY(yaw).translate(-center.x,-center.y,-center.z);
        projection.mul(model,nextProjection);
        if(!projected.equals(nextProjection)){projected.set(nextProjection);markerDirty=true;}
        var visible=isolated()?isolated:mesh;
        frameProjected=visible!=null;
        if(!frameProjected)return;
        try(var timing=StarLifterProfile.begin("Chaos.Terminal.Structure",true)){
            if(!textured){
                visible.bind();
                try{visible.drawWithShader(model,projection,GameRenderer.getPositionColorShader());}
                finally{VertexBuffer.unbind();}
            }else drawTextured(visible);
        }
    }

    private void drawTextured(VertexBuffer visible){
        int texture=RenderSystem.getShaderTexture(0);
        int previous=glGetIntegeri(GL_SAMPLER_BINDING,0);
        float[] shaderColor=RenderSystem.getShaderColor();
        float red=shaderColor[0],green=shaderColor[1],blue=shaderColor[2],alpha=shaderColor[3];
        RenderSystem.setShaderColor(1,1,1,1);
        RenderSystem.setShaderTexture(0,archiveTexture);
        try{
            glBindSampler(0,0); // Sample the preview texture's own mip chain, not a bound world override.
            visible.bind();
            visible.drawWithShader(model,projection,GameRenderer.getPositionColorTexShader());
        }finally{
            VertexBuffer.unbind();
            glBindSampler(0,previous);
            RenderSystem.setShaderColor(red,green,blue,alpha);
            RenderSystem.setShaderTexture(0,texture);
        }
    }

    void prepareGeometry(){
        if(source.isCompletedExceptionally())return;
        var surface=source.getNow(null);if(surface==null)return;
        if(textured)prepareMaterials(surface);
        if(ready()&&!switchingGeometry())return;
        if(packed==null||!packed.isDone()||packed.isCompletedExceptionally())return;
        if(mesh==null){
            var prepared=packed.join();
            if(textured&&archiveTexture==0)archiveTexture=materials.atlas().upload();
            mesh=upload(prepared.vertices(),false,textured);framing=prepared.framing();blocks=surface.blocks();
        }
        if(!switchingGeometry())return;
        if(filter==null&&section==0){applySlice(null,null,0);return;}
        if(pendingSlice==null){
            int layer=section;
            BitSet included=filter==null?null:new BitSet(surface.modules().length);
            if(included!=null)for(int i=0;i<surface.modules().length;i++)if(filter.contains(surface.modules()[i]))included.set(i);
            var finish=materials;
            // Latest-wins, with only raw immutable CPU data captured by the worker.
            pendingSlice=sliceJobs.submit(()->{
                long start=System.nanoTime();
                var faces=OrbitalTerminalMesh.selectedFaces(surface,layer,included);
                var vertices=faces.length==0?null:pack(surface,faces,null,finish,layer,included);
                return new PackedSlice(vertices,included,faces.length,System.nanoTime()-start);
            });
        }
        if(!pendingSlice.isDone()||pendingSlice.isCompletedExceptionally())return;
        var prepared=pendingSlice.join(); // Completion already checked; no render-thread wait.
        StarLifterProfile.workerDuration("Chaos.Terminal.SlicePackWorker",prepared.packNanos());
        applySlice(prepared.vertices()==null?null:upload(prepared.vertices(),true,textured),prepared.modules(),prepared.faces());
    }

    private void prepareMaterials(OrbitalTerminalMesh.Surface surface){
        var game=Minecraft.getInstance();
        var generation=game.getModelManager().getMissingModel();
        if(packed!=null&&generation==resourceGeneration)return;
        resourceGeneration=generation;
        if(archiveTexture!=0){RenderSystem.deleteTexture(archiveTexture);archiveTexture=0;}
        if(mesh!=null){
            cancelSlice();
            mesh.close();mesh=null;
            if(isolated!=null){isolated.close();isolated=null;}
            uploadedFilter=null;drawnModules=null;drawnFaces=0;builtSection=0;frameProjected=false;markerDirty=true;
        }
        if(detailCache==null||detailCache.surface()!=surface||detailCache.generation()!=generation){
            var snapshot=OrbitalArchiveMaterials.capture(game,surface.palette());
            var pending=CompletableFuture.supplyAsync(()->packArchive(surface,snapshot));
            detailCache=new Detail(surface,generation,snapshot,pending);
        }
        materials=detailCache.materials();
        packed=detailCache.packed();
    }

    private void cancelSlice(){
        if(pendingSlice!=null){pendingSlice.cancel(false);pendingSlice=null;}
    }

    private void applySlice(VertexBuffer next,BitSet modules,int faces){
        var retired=isolated;
        isolated=next;uploadedFilter=filter;builtSection=section;pendingSlice=null;markerDirty=true;
        drawnModules=modules;drawnFaces=faces;
        if(retired!=null)retired.close();
    }
    Matrix4f model(){return model;}
    Matrix4f projection(){return projection;}
    private static int metal(String name){
        // Separate high-value ceramic/control faces, dark negative space in bracing and
        // restrained warm/cool functional accents. Colors never encode live power or acceptance.
        if(name.contains("ceramic"))return 0xc7c6c3;
        if(name.contains("controller"))return 0xc2c8cd;
        if(name.contains("emitter")||name.contains("injector")||name.contains("energy")
                ||name.contains("extractor")||name.contains("exchange"))return 0xa79171;
        if(name.contains("dyson")||name.contains("joint")||name.contains("sync"))return 0x878099;
        if(name.contains("duct")||name.contains("data")||name.contains("bus"))return 0x738994;
        if(name.contains("matrix")||name.contains("logic")||name.contains("parallel")||name.contains("compute"))return 0x7d8099;
        if(name.contains("beam")||name.contains("truss")||name.contains("sink"))return 0x565e6b;
        if(name.contains("armor")||name.contains("deck")||name.contains("panel"))return 0x9b9da4;
        return 0x787e88;
    }
    private static VertexBuffer upload(ByteBuffer bytes,boolean slice,boolean textured){
        try(var timing=StarLifterProfile.beginCritical(slice?"Chaos.Terminal.SliceUpload":"Chaos.Terminal.MeshUpload",true)){
            var uploaded=uploadPacked(bytes,slice,textured);
            StarLifterProfile.draw(timing,0,bytes.remaining()/(textured?24:16),bytes.remaining());
            return uploaded;
        }
    }

    static VertexBuffer uploadPacked(ByteBuffer bytes,boolean slice){return uploadPacked(bytes,slice,false);}

    private static VertexBuffer uploadPacked(ByteBuffer bytes,boolean slice,boolean textured){
        RenderSystem.assertOnRenderThread();
        BufferBuilder.RenderedBuffer transfer;
        try(var copying=StarLifterProfile.beginCritical(slice?"Chaos.Terminal.SliceStageCopy":"Chaos.Terminal.MeshStageCopy",false)){
            if(staging==null)staging=new BufferBuilder(bytes.remaining()/6+16);
            staging.begin(VertexFormat.Mode.QUADS,textured?DefaultVertexFormat.POSITION_COLOR_TEX:DefaultVertexFormat.POSITION_COLOR);
            try{
                staging.putBulkData(bytes.slice());
                transfer=staging.end();
            }finally{
                if(staging.building()){
                    var interrupted=staging.endOrDiscardIfEmpty();
                    if(interrupted!=null)interrupted.release();
                }
            }
        }
        VertexBuffer uploaded=null;
        boolean consumed=false,success=false;
        try(var submitting=StarLifterProfile.beginCritical(slice?"Chaos.Terminal.SliceSubmit":"Chaos.Terminal.MeshSubmit",false)){
            uploaded=new VertexBuffer(VertexBuffer.Usage.STATIC);
            uploaded.bind();
            consumed=true; // VertexBuffer.upload releases the transfer in its own finally block.
            uploaded.upload(transfer);
            success=true;
            return uploaded;
        }finally{
            if(!consumed)transfer.release();
            if(uploaded!=null){
                try{VertexBuffer.unbind();}finally{if(!success)uploaded.close();}
            }
        }
    }

    static PackedArchive packArchive(OrbitalTerminalMesh.Surface surface){return packArchive(surface,null);}

    static PackedArchive packArchive(OrbitalTerminalMesh.Surface surface,OrbitalArchiveMaterials textures){
        var measure=new OrbitalArchiveFraming.Measure();
        var vertices=pack(surface,surface.faces(),measure,textures,0,null);
        return new PackedArchive(vertices,measure.finish());
    }

    private static boolean occupied(OrbitalTerminalMesh.Surface s,int i,int layer,BitSet modules){
        return s.material(i)!=0&&(modules==null||modules.get(s.owner(i)))
                &&(layer!=1||i/s.side()%s.side()>=s.half())
                &&(layer!=2||i/(s.side()*s.side())>=s.half());
    }

    private static ByteBuffer pack(OrbitalTerminalMesh.Surface s,int[] faces,OrbitalArchiveFraming.Measure measure,
                                   OrbitalArchiveMaterials textures,int layer,BitSet modules){
        int[] colors=new int[s.palette().length+1];
        for(int i=0;i<s.palette().length;i++)colors[i+1]=metal(s.palette()[i]);
        int stride=s.side(),plane=stride*stride;int[] axis={1,stride,plane};
        var b=ByteBuffer.allocateDirect(Math.multiplyExact(faces.length,textures==null?64:96)).order(java.nio.ByteOrder.nativeOrder());
        for(int f:faces){
            int i=f>>>3,face=f&7,mat=s.material(i);
            int c=textures!=null&&!textures.fallback()[mat]?0xffffff:colors[mat];
            float[] uv=textures==null?null:textures.faces()[mat][face];
            int x=i%s.side()-s.half(),y=i/s.side()%s.side()-s.half(),z=i/(s.side()*s.side())-s.half();
            float shade=LIGHT[face];
            int normal=face/2,p=(normal+1)%3,t=(normal+2)%3,out=i+((face&1)==0?-axis[normal]:axis[normal]);
            // True neighboring archive occupancy shades corners; no per-frame structure walk.
            for(int q:CORNERS[face]){
                int u=((q>>p&1)==0?-1:1)*axis[p],v=((q>>t&1)==0?-1:1)*axis[t];
                int sideU=occupied(s,out+u,layer,modules)?1:0,sideV=occupied(s,out+v,layer,modules)?1:0;
                int occ=sideU+sideV+(sideU+sideV==2||occupied(s,out+u+v,layer,modules)?1:0);
                float lit=shade*(1-.094f*occ);
                float vx=(x+(q&1))*s.step(),vy=(y+(q>>1&1))*s.step(),vz=(z+(q>>2))*s.step();
                if(measure!=null)measure.include(vx,vy,vz);
                b.putFloat(vx).putFloat(vy).putFloat(vz)
                    .put((byte)Math.min(255,(int)((c>>16&255)*lit))).put((byte)Math.min(255,(int)((c>>8&255)*lit))).put((byte)Math.min(255,(int)((c&255)*lit))).put((byte)255);
                if(uv!=null)b.putFloat(uv[2*q]).putFloat(uv[2*q+1]);
            }
        }
        return b.flip().asReadOnlyBuffer();
    }
    public void close(){
        cancelSlice();
        if(isolated!=null){isolated.close();isolated=null;}
        if(mesh!=null){mesh.close();mesh=null;}
        if(archiveTexture!=0){RenderSystem.deleteTexture(archiveTexture);archiveTexture=0;}
        frameProjected=false;markerDirty=true;
        filter=uploadedFilter=null;drawnModules=null;drawnFaces=0;section=builtSection=0;
    }
}
