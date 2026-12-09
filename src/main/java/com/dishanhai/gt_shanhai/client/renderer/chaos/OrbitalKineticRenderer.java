// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Budget;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.MechanicalView;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics;
import com.google.gson.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.*;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.system.MemoryStack;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.*;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL31.glDrawArraysInstanced;

/** Immutable atlas meshes shared by every site. Only rigid transforms are uploaded during playback. */
final class OrbitalKineticRenderer {
    private static final int[][] FACES = {{0,1,3,2},{4,6,7,5},{0,4,5,1},{2,3,7,6},{0,2,6,4},{1,5,7,3}};
    private static final int[] TRIANGLES = {0,1,2,0,2,3};
    private static final int BATCH = 32;
    private static final FloatBuffer MATRICES = BufferUtils.createFloatBuffer(BATCH * 16);
    private static ShaderInstance shader;
    static ShaderInstance shader() { return shader; }
    private static int partsUniform;
    private static List<Node> nodes = List.of();
    private static List<String> meshNames = List.of();
    private static List<Coupling> couplings = List.of();
    private static Mesh[] meshes = {};
    private static long residentBytes;

    private record Mesh(VertexBuffer gpu, int vertices, int firstEmissive) {}

    record Coupling(Vec3 face, Vec3 axis, AABB bounds, int ring) {}

    static List<Coupling> couplings() { return couplings; }
    private record Node(String id, String kind, String name, int index, int mesh, int parent, Matrix4f rest,
                        Vector3f axis, Vector3f scale, float rpm, float travel, float slide, AABB bounds, Vec3 pivot) {
        int drive() { return kind.equals("ring") ? 1+index : kind.equals("panel") ? 3 : 0; }
    }

    static void register(RegisterShadersEvent event) throws IOException {
        shader = null;
        try (var reader = event.getResourceProvider().getResourceOrThrow(key("kinetic/layout.json")).openAsReader()) {
            loadLayout(JsonParser.parseReader(reader).getAsJsonObject());
        }
        event.registerShader(new ShaderInstance(event.getResourceProvider(), key("chaos_kinetic"),
                DefaultVertexFormat.NEW_ENTITY), loaded -> {
            shader = loaded;
            partsUniform = glGetUniformLocation(loaded.getId(), "Parts[0]");
        });
    }

    private static ResourceLocation key(String path) { return new ResourceLocation(GTDishanhaiMod.MOD_ID,path); }

    private static JsonObject json(String name) throws IOException {
        var manager = Minecraft.getInstance().getResourceManager();
        try (var r = manager.getResourceOrThrow(key("kinetic/"+name+".json")).openAsReader()) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    private static float[] array(JsonObject obj,String name) {
        var a = obj.getAsJsonArray(name);
        float[] v = new float[a.size()];
        for (int i=0;i<v.length;i++) v[i]=a.get(i).getAsFloat();
        return v;
    }

    private static Vector3f vector(JsonObject o,String name) {
        var v=array(o,name);
        return new Vector3f(v[0],v[1],v[2]);
    }

    private static void initialize() throws IOException {
        var input=json("meshes");
        var materials=input.getAsJsonArray("materials");
        var atlas=Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var coats=new TextureAtlasSprite[materials.size()];
        var masks=new TextureAtlasSprite[materials.size()];
        for(int i=0;i<coats.length;i++) {
            var path="block/chaos/"+materials.get(i).getAsString();
            coats[i]=atlas.apply(key(path));
            masks[i]=atlas.apply(key(path+"_emissive"));
        }
        var definitions=input.getAsJsonObject("meshes");
        meshes=new Mesh[meshNames.size()*3];
        for(int i=0;i<meshNames.size();i++) {
            var levels=definitions.getAsJsonArray(meshNames.get(i));
            for(int lod=0;lod<3;lod++) meshes[i*3+lod]=bake(levels.get(lod).getAsJsonArray(),coats,masks);
        }
    }

    private static void loadLayout(JsonObject layout) {
        var keys=new ArrayList<String>();
        var loaded=new ArrayList<Node>();
        var parked=new ArrayList<Matrix4f>();
        for(var item:layout.getAsJsonArray("nodes")) {
            var n=item.getAsJsonObject();
            var pos=vector(n,"position");
            var q=array(n,"orientation");
            var rest=new Matrix4f().translation(pos).rotate(new Quaternionf(q[0],q[1],q[2],q[3]));
            int parent=n.get("parent").getAsInt();
            var global=parent<0 ? new Matrix4f(rest) : new Matrix4f(parked.get(parent)).mul(rest);
            parked.add(global);
            var b=array(n,"bounds");
            var name=n.get("mesh").getAsString();
            if(!keys.contains(name)) keys.add(name);
            loaded.add(new Node(n.get("id").getAsString(),n.get("kind").getAsString(),name,
                    n.get("index").getAsInt(),keys.indexOf(name)*3,parent,rest,vector(n,"axis"),
                    vector(n,"scale"),n.get("rpm").getAsFloat(),n.get("travel").getAsFloat(),
                    n.has("slide") ? n.get("slide").getAsFloat() : 0,
                    new AABB(b[0],b[1],b[2],b[3],b[4],b[5]),new Vec3(global.m30(),global.m31(),global.m32())));
        }
        nodes=List.copyOf(loaded);
        meshNames=List.copyOf(keys);
        var sockets = new ArrayList<Coupling>();
        for (Node n : nodes) {
            if (!n.id.contains("_coupler_")) continue;
            var axis = new Vec3(0, Math.signum(n.pivot.y), 0);
            var face = n.pivot.add(axis.scale(n.scale.y * .5));
            sockets.add(new Coupling(face, axis, new AABB(face, face).inflate(.75), n.index));
        }
        couplings = List.copyOf(sockets);
    }

    private static Mesh bake(JsonArray parts,TextureAtlasSprite[] coats,TextureAtlasSprite[] masks) {
        var b=new BufferBuilder(32768);
        b.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.NEW_ENTITY);
        // Store the masked pieces at the tail so the energy pass can skip the unlit armor entirely.
        var ordered = new ArrayList<>(parts.asList());
        ordered.sort(Comparator.comparingDouble(item -> item.getAsJsonObject().get("light").getAsDouble()));
        int emitted = 0, firstEmissive = -1;
        for(var item:ordered) {
            var box=item.getAsJsonObject();
            var points=box.getAsJsonArray("corners");
            var p=new Vector3f[8];
            for(int i=0;i<8;i++){
                var a=points.get(i).getAsJsonArray();
                p[i]=new Vector3f(a.get(0).getAsFloat(),a.get(1).getAsFloat(),a.get(2).getAsFloat());
            }
            int material=box.get("material").getAsInt();
            float light=box.get("light").getAsFloat();
            if (light > 0 && firstEmissive < 0) firstEmissive = emitted;
            int mask=box.get("faces").getAsInt();
            for(int side=0;side<6;side++){
                if ((mask & (1<<side))==0) continue;
                int[] f=FACES[side];
                // The second triangle can have a different normal on beveled spherical caps.
                for(int t=0;t<6;t+=3){
                    var a=p[f[TRIANGLES[t]]];
                    var ab=new Vector3f(p[f[TRIANGLES[t+1]]]).sub(a);
                    var ac=new Vector3f(p[f[TRIANGLES[t+2]]]).sub(a);
                    var normal=ab.cross(ac);
                    if(normal.lengthSquared()<1e-18f) continue;
                    normal.normalize();
                    for(int j=t;j<t+3;j++){
                        int corner=TRIANGLES[j];
                        var v=p[f[corner]];
                        float u=corner==1||corner==2?15.98f:.02f;
                        float w=corner>=2?15.98f:.02f;
                        b.vertex(v.x,v.y,v.z).color(Math.round(light*255),255,255,255)
                                .uv(coats[material].getU(u),coats[material].getV(w)).overlayCoords(0,0)
                                .uv2(Math.round(masks[material].getU(u)*32767),Math.round(masks[material].getV(w)*32767))
                                .normal(normal.x,normal.y,normal.z).endVertex();
                        emitted++;
                    }
                }
            }
        }
        var packed=b.end();
        int count=packed.drawState().vertexCount();
        var gpu=new VertexBuffer(VertexBuffer.Usage.STATIC);
        gpu.bind();
        try { gpu.upload(packed); } finally { VertexBuffer.unbind(); }
        residentBytes+=(long)count*DefaultVertexFormat.NEW_ENTITY.getVertexSize();
        return new Mesh(gpu,count,firstEmissive < 0 ? count : firstEmissive);
    }

    static Vec3 anchor(String kind,int index) {
        for(var n:nodes) if(n.kind.equals(kind)&&n.index==index&&(n.rpm!=0||n.travel!=0)) return n.pivot;
        return null;
    }

    static Vec3 nearestRing(int index, Vec3 eye) {
        Vec3 best=null;
        double distance=Double.POSITIVE_INFINITY;
        for(var n:nodes) if(n.kind.equals("ring") && n.index==index && n.rpm!=0) {
            double a=Math.atan2(eye.z-n.pivot.z,eye.x-n.pivot.x);
            var p=n.pivot.add(n.scale.x*Math.cos(a),0,n.scale.z*Math.sin(a));
            double d=p.distanceToSqr(eye);
            if(d<distance){ distance=d; best=p; }
        }
        return best;
    }

    /** Frames are owned by each site. Batches only reference the current site's matrices. */
    static final class Frame {
        final Matrix4f[] joints, models;
        final OrbitalKinematics.Sample[] states = new OrbitalKinematics.Sample[4];
        final Matrix4f[][] gyro = new Matrix4f[8][3];
        final int[][] gyroIndex = new int[8][3];
        final float[][] gyroRadius = new float[8][3];
        final AABB[] swept;
        final int[] groups;
        Frame(){
            int size=nodes.size();
            joints=new Matrix4f[size]; models=new Matrix4f[size]; groups=new int[size];
            swept=new AABB[size];
            int[] orbits=new int[gyro.length];
            for(int i=0;i<size;i++){
                joints[i]=new Matrix4f();models[i]=new Matrix4f();
                var n=nodes.get(i);
                if (n.name.equals("gyro")) {
                    int orbit=orbits[n.index]++;
                    gyro[n.index][orbit]=joints[i];
                    gyroIndex[n.index][orbit]=i;
                    gyroRadius[n.index][orbit]=n.scale.x;
                }
            }
        }
    }

    static Frame prepare(Frame frame,OrbitalRenderer.View view,VisualState receipt,double tick,boolean reduced) {
        int floor = view.floor();
        return prepare(frame, view, receipt, tick, reduced, floor, floor, floor);
    }

    static Frame prepare(Frame frame, OrbitalRenderer.View view, VisualState receipt, double tick, boolean reduced,
                         Budget budget) {
        return prepare(frame, view, receipt, tick, reduced, budget.ringDetail(), budget.shellDetail(), budget.nodeDetail());
    }

    private static Frame prepare(Frame frame, OrbitalRenderer.View view, VisualState receipt, double tick,
                                 boolean reduced, int ringDetail, int shellDetail, int nodeDetail) {
        if(shader==null) return null;
        if(meshes.length==0){
            try(var profile=StarLifterProfile.begin("Chaos.Kinetic.MeshUpload",false)){
                initialize();
                StarLifterProfile.draw(profile,0,0,Math.toIntExact(residentBytes));
            } catch(IOException | RuntimeException ex){
                close();
                shader=null;
                GTDishanhaiMod.LOGGER.error("Could not initialize orbital mechanical assemblies",ex);
                return null;
            }
        }
        if(frame==null) frame=new Frame();
        try(var p=StarLifterProfile.begin("Chaos.Kinetic.Motion",false)){
            for(int i=0;i<4;i++) frame.states[i]=view.site().state.sampleDrive(i, receipt, tick);
        }
        try(var p=StarLifterProfile.begin("Chaos.Kinetic.SweptBounds",false)){
            for(int i=0;i<nodes.size();i++){
                var n=nodes.get(i);
                // The old opaque proxies would redraw the removed shell with both shell masks zero.
                // Keep the registered inner-node blocks and shared ring animation in Rift Hall.
                if (receipt.rift() && !n.kind.equals("ring")) {
                    frame.groups[i] = -1;
                    continue;
                }
                double extent=Math.max(n.bounds.getXsize(),Math.max(n.bounds.getYsize(),n.bounds.getZsize()));
                // Project the size of an armor segment. A 176-block ring still fills the screen
                // after the individual servers and coupling teeth have shrunk to a few pixels.
                if (n.kind.equals("ring") && n.rpm != 0) extent = n.scale.x * .10;
                if(frame.swept[i]==null) frame.swept[i]=view.site().assemblyPose.bounds(n.bounds);
                int floor = switch (n.kind) {
                    case "ring" -> ringDetail;
                    case "node" -> nodeDetail;
                    default -> shellDetail;
                };
                int detail = view.detail(frame.swept[i], 460, extent, floor);
                frame.groups[i]=detail>4?-1:n.mesh+Math.min(2,detail/2);
            }
        }
        try(var p=StarLifterProfile.begin("Chaos.Kinetic.InstanceMatrices",false)){
            for(int i=0;i<nodes.size();i++){
                var n=nodes.get(i);
                var state=frame.states[n.drive()];
                double phase=n.kind.equals("node") && n.parent>=0 ? state.getInnerPhase():state.getPhase();
                double lag=(n.index%8)*.022+(n.name.equals("wing")?.16:0);
                double deploy=Math.clamp((state.getDeployment()-lag)/(1-.154-(n.name.equals("wing")?.16:0)),0,1);
                double angle=reduced?0:(phase*n.rpm%1)*Math.PI*2+Math.toRadians(n.travel*deploy);
                var j=frame.joints[i];
                if(n.parent<0) view.site().assemblyPose.setRoot(j,n.rest); else j.set(frame.joints[n.parent]).mul(n.rest);
                if (n.slide != 0 && !reduced) {
                    float travel = n.slide * (float) state.getLatchOpening();
                    j.translate(n.axis.x * travel, n.axis.y * travel, n.axis.z * travel);
                }
                j.rotate((float)angle,n.axis);
                int mask=switch(n.kind){case "ring"->receipt.ringMask();case "node"->receipt.dysonNodeMask();default->receipt.dysonActive();};
                double pulse=.83+.17*Math.cos(2*Math.PI*(phase*n.rpm+n.index*.137));
                float glow=(mask&(1<<n.index))!=0?(float)(state.getGlow()*(reduced?1:pulse)):0;
                frame.models[i].set(j).scale(n.scale).m03(glow)
                        .m13(reduced ? 0f : (float)(phase % 1))
                        .m23(n.name.equals("core") ? 1 : 0);
            }
        }
        return frame;
    }

    static void draw(Frame frame, Matrix4f view,boolean field,float daylight){
        draw(frame, view, field, daylight, MechanicalView.NORMAL);
    }

    static void draw(Frame frame, Matrix4f view, boolean field, float daylight, MechanicalView debug) {
        if (frame == null || shader == null) return;
        int atlas = Minecraft.getInstance().getTextureManager().getTexture(InventoryMenu.BLOCK_ATLAS).getId();
        draw(frame, view, field, daylight, debug, atlas);
    }

    static void draw(Frame frame, Matrix4f view, boolean field, float daylight, MechanicalView debug, int atlas) {
        if (frame == null || shader == null) return;
        shader.safeGetUniform("ModelViewMat").set(view);
        shader.safeGetUniform("ProjMat").set(RenderSystem.getProjectionMatrix());
        shader.safeGetUniform("Field").set(field?1:0);
        shader.safeGetUniform("LinearTarget").set(field && OrbitalHdr.active() ? 1 : 0);
        shader.safeGetUniform("Daylight").set(debug == MechanicalView.NORMAL ? daylight : 1);
        shader.safeGetUniform("DebugView").set(debug.ordinal());
        shader.setSampler("Atlas", atlas);
        shader.apply();
        if(field){
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL_SRC_ALPHA,GL_ONE,GL_ZERO,GL_ONE);
        } else RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL_LEQUAL);
        RenderSystem.depthMask(!field);
        boolean wireframe = debug == MechanicalView.WIREFRAME;
        int polygonMode = GL_FILL;
        if (wireframe) {
            try (var stack = MemoryStack.stackPush()) {
                var modes = stack.mallocInt(2);
                glGetIntegerv(GL_POLYGON_MODE, modes);
                polygonMode = modes.get(0);
            }
            glPolygonMode(GL_FRONT_AND_BACK, GL_LINE);
        }
        try(var p=StarLifterProfile.begin(field?"Chaos.Kinetic.Fields":"Chaos.Kinetic.Opaque",true)){
            int instances=0;
            for(int group=0;group<meshes.length;group++){
                var mesh=meshes[group];
                int first = field ? mesh.firstEmissive : 0;
                if(first == mesh.vertices) continue;
                int count=0;
                for(int i=0;i<frame.groups.length;i++) {
                    if(frame.groups[i]!=group || field && frame.models[i].m03()<=0) continue;
                    if(count==0){mesh.gpu.bind(); MATRICES.clear();}
                    frame.models[i].get(count*16,MATRICES);
                    count++;
                    instances++;
                    if(count==BATCH){flush(mesh,first,count,p);count=0;}
                }
                if(count>0) flush(mesh,first,count,p);
            }
            StarLifterProfile.effectCounts(p,instances,0);
            StarLifterProfile.triangleMesh(p,residentBytes);
        } finally {
            if (wireframe) glPolygonMode(GL_FRONT_AND_BACK, polygonMode);
            VertexBuffer.unbind();
            shader.clear();
        }
    }

    private static void flush(Mesh mesh,int first,int count,StarLifterProfile p){
        MATRICES.limit(count*16);
        glUniformMatrix4fv(partsUniform,false,MATRICES);
        glDrawArraysInstanced(GL_TRIANGLES,first,mesh.vertices-first,count);
        StarLifterProfile.draw(p,1,count*(mesh.vertices-first),count*64);
    }

    static void close(){
        for(var mesh:meshes) if(mesh!=null) mesh.gpu.close();
        meshes=new Mesh[0]; residentBytes=0;
    }
}
