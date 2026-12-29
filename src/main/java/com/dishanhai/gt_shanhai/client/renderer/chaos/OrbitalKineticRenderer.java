// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.pack.RuntimeAssetPack;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Budget;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.MechanicalView;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalKinematics;
import com.google.gson.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.*;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL31.glDrawArraysInstanced;

/** Immutable atlas meshes shared by every site. Only rigid transforms are uploaded during playback. */
final class OrbitalKineticRenderer {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int[][] FACES = {{0,1,3,2},{4,6,7,5},{0,4,5,1},{2,3,7,6},{0,2,6,4},{1,5,7,3}};
    private static final int[] TRIANGLES = {0,1,2,0,2,3};
    private static final int BATCH = 32;
    private static final int LODS = 3;
    private static final FloatBuffer MATRICES = BufferUtils.createFloatBuffer(BATCH * 16);
    private static final ResourceLocation LAYOUT = key("kinetic/layout.json");
    private static final ResourceLocation MESHES = key("kinetic/meshes.json");
    private static ShaderInstance shader;
    static ShaderInstance shader() { return shader; }
    private static int partsUniform;
    private static final Assets EMPTY = new Assets(List.of(), List.of(), List.of(), new Geometry[0]);
    private static Assets assets = EMPTY;
    private static Mesh[] meshes = {};
    private static final Residency RESIDENCY = new Residency();
    private static Atlas atlas;
    private static BufferBuilder staging;
    private static int stagingCapacity;
    private static long residentBytes;

    private record Mesh(VertexBuffer gpu, int vertices, int firstEmissive) {}

    record Assets(List<Node> nodes, List<Coupling> couplings, List<String> materials, Geometry[] geometry) {}

    record Coupling(Vec3 face, Vec3 axis, AABB bounds, int ring, Track track) {}

    /** Angular station of a fixed data coupler on the corresponding rotating track. */
    record Track(int rotorIndex, Vec3 pivot, double radius, double angle, AABB bounds) {
        static final double SPAN = .21;

        float visibility(double eyeY) {
            // Fade before switching surfaces as the observer passes through the rotor's plane.
            double height = Math.max(eyeY - bounds.maxY, bounds.minY - eyeY);
            return (float) Math.clamp(height / 2.5, 0, 1);
        }

        private static Track at(int rotorIndex, Node rotor, Vec3 face) {
            double angle = Math.atan2(face.z - rotor.pivot.z, face.x - rotor.pivot.x);
            double radius = rotor.scale.x;
            double x = rotor.pivot.x + radius * Math.cos(angle), z = rotor.pivot.z + radius * Math.sin(angle);
            var box = new AABB(x, rotor.bounds.minY, z, x, rotor.bounds.maxY, z).inflate(radius * SPAN + 1, 0, radius * SPAN + 1);
            return new Track(rotorIndex, rotor.pivot, radius, angle, box);
        }
    }

    static List<Coupling> couplings() { return assets.couplings; }
    private record Node(String id, String kind, String name, int index, int mesh, int parent, Matrix4f rest,
                        Vector3f axis, Vector3f scale, float rpm, float travel, float slide, AABB bounds, Vec3 pivot) {
        int drive() { return kind.equals("ring") ? 1+index : kind.equals("panel") ? 3 : 0; }
    }

    static void resetShader() {
        shader = null;
        partsUniform = -1;
    }

    static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), key("chaos_kinetic"),
                DefaultVertexFormat.NEW_ENTITY), loaded -> {
            partsUniform = glGetUniformLocation(loaded.getId(), "Parts[0]");
            shader = loaded;
        });
    }

    private static ResourceLocation key(String path) { return new ResourceLocation(GTDishanhaiMod.MOD_ID,path); }

    static final SimplePreparableReloadListener<Assets> RELOAD = new SimplePreparableReloadListener<>() {
        @Override protected Assets prepare(ResourceManager resources, ProfilerFiller profiler) {
            return readPack(resources);
        }

        @Override protected void apply(Assets prepared, ResourceManager resources, ProfilerFiller profiler) {
            install(prepared);
        }
    };

    static Assets readPack(ResourceProvider resources) {
        try (var layout = resources.getResourceOrThrow(LAYOUT).openAsReader();
             var meshes = resources.getResourceOrThrow(MESHES).openAsReader()) {
            return read(layout, meshes);
        } catch (IOException | RuntimeException failure) {
            LOGGER.warn("Could not prepare orbital pack geometry; using built-in assets", failure);
            try (var layout = builtin(LAYOUT); var meshes = builtin(MESHES)) {
                return read(layout, meshes);
            } catch (IOException | RuntimeException fallbackFailure) {
                LOGGER.warn("Could not prepare built-in orbital geometry; skipping mechanical overlays", fallbackFailure);
                return EMPTY;
            }
        }
    }

    private static Reader builtin(ResourceLocation id) throws IOException {
        var stream = RuntimeAssetPack.openBuiltin(id);
        if (stream == null) throw new IOException("Missing built-in orbital asset " + id);
        return new InputStreamReader(stream, StandardCharsets.UTF_8);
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

    record Atlas(TextureAtlasSprite[] coats, TextureAtlasSprite[] masks) {}

    private static Atlas resolveAtlas(List<String> materials) {
        var sprites = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var coats = new TextureAtlasSprite[materials.size()];
        var masks = new TextureAtlasSprite[materials.size()];
        for(int i=0;i<coats.length;i++) {
            var path="block/chaos/"+materials.get(i);
            coats[i]=sprites.apply(key(path));
            masks[i]=sprites.apply(key(path+"_emissive"));
        }
        return new Atlas(coats, masks);
    }

    /** CPU only. The reload preparation thread does not touch Minecraft, the stitched atlas, or GL. */
    static Assets read(Reader layoutSource, Reader meshSource) {
        var layout = JsonParser.parseReader(layoutSource).getAsJsonObject();
        var input = JsonParser.parseReader(meshSource).getAsJsonObject();
        var materials = input.getAsJsonArray("materials").asList().stream().map(JsonElement::getAsString).toList();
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
                    n.get("index").getAsInt(),keys.indexOf(name)*LODS,parent,rest,vector(n,"axis"),
                    vector(n,"scale"),n.get("rpm").getAsFloat(),n.get("travel").getAsFloat(),
                    n.has("slide") ? n.get("slide").getAsFloat() : 0,
                    new AABB(b[0],b[1],b[2],b[3],b[4],b[5]),new Vec3(global.m30(),global.m31(),global.m32())));
        }
        var sockets = new ArrayList<Coupling>();
        for (Node n : loaded) {
            int split = n.id.indexOf("_coupler_");
            if (split < 0) continue;
            var axis = new Vec3(0, Math.signum(n.pivot.y), 0);
            var face = n.pivot.add(axis.scale(n.scale.y * .5));
            Track track = null;
            if (n.index == 1) {
                String rotor = n.id.substring(0, split);
                for (int i = 0; i < loaded.size(); i++) {
                    if (!loaded.get(i).id.equals(rotor)) continue;
                    track = Track.at(i, loaded.get(i), face);
                    break;
                }
            }
            sockets.add(new Coupling(face, axis, new AABB(face, face).inflate(.75), n.index, track));
        }
        var definitions = input.getAsJsonObject("meshes");
        var geometry = new Geometry[keys.size() * LODS];
        for (int i = 0; i < keys.size(); i++) {
            var levels = definitions.getAsJsonArray(keys.get(i));
            for (int lod = 0; lod < LODS; lod++) {
                geometry[i * LODS + lod] = bake(levels.get(lod).getAsJsonArray(), materials.size());
            }
        }
        return new Assets(List.copyOf(loaded), List.copyOf(sockets), materials, geometry);
    }

    record Geometry(List<Triangle> triangles, int firstEmissive) {
        int vertices() { return triangles.size() * 3; }
        int bytes() { return vertices() * DefaultVertexFormat.NEW_ENTITY.getVertexSize(); }

        BufferBuilder.RenderedBuffer pack(BufferBuilder builder, Atlas atlas) {
            builder.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.NEW_ENTITY);
            for (var triangle : triangles) {
                var coat = atlas.coats[triangle.material];
                var mask = atlas.masks[triangle.material];
                put(builder, coat, mask, triangle.a, triangle.normal, triangle.light, triangle.corner);
                put(builder, coat, mask, triangle.b, triangle.normal, triangle.light, triangle.corner + 1);
                put(builder, coat, mask, triangle.c, triangle.normal, triangle.light, triangle.corner + 2);
            }
            return builder.end();
        }
    }

    private record Triangle(Vector3f a, Vector3f b, Vector3f c, Vector3f normal, int material, int light, int corner) {}

    static Geometry bake(JsonArray parts, int materials) {
        // Store the masked pieces at the tail so the energy pass can skip the unlit armor entirely.
        var ordered = new ArrayList<>(parts.asList());
        ordered.sort(Comparator.comparingDouble(item -> item.getAsJsonObject().get("light").getAsDouble()));
        var triangles = new ArrayList<Triangle>();
        int firstEmissive = -1;
        for(var item:ordered) {
            var box=item.getAsJsonObject();
            var points=box.getAsJsonArray("corners");
            var p=new Vector3f[8];
            for(int i=0;i<8;i++){
                var a=points.get(i).getAsJsonArray();
                p[i]=new Vector3f(a.get(0).getAsFloat(),a.get(1).getAsFloat(),a.get(2).getAsFloat());
            }
            int material = Objects.checkIndex(box.get("material").getAsInt(), materials);
            float light=box.get("light").getAsFloat();
            if (light > 0 && firstEmissive < 0) firstEmissive = triangles.size() * 3;
            int red = Math.round(light * 255);
            int mask=box.get("faces").getAsInt();
            for(int side=0;side<6;side++){
                if ((mask & (1<<side))==0) continue;
                int[] f=FACES[side];
                // The second triangle can have a different normal on beveled spherical caps.
                for(int t=0;t<6;t+=3){
                    var a=p[f[TRIANGLES[t]]];
                    var b=p[f[TRIANGLES[t+1]]];
                    var c=p[f[TRIANGLES[t+2]]];
                    var normal=new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
                    if(normal.lengthSquared()<1e-18f) continue;
                    normal.normalize();
                    triangles.add(new Triangle(a, b, c, normal, material, red, t));
                }
            }
        }
        return new Geometry(List.copyOf(triangles), firstEmissive < 0 ? triangles.size() * 3 : firstEmissive);
    }

    private static void put(BufferBuilder builder, TextureAtlasSprite coat, TextureAtlasSprite mask,
                            Vector3f position, Vector3f normal, int light, int vertex) {
        int corner = TRIANGLES[vertex];
        float u = corner == 1 || corner == 2 ? 15.98f : .02f;
        float v = corner >= 2 ? 15.98f : .02f;
        builder.vertex(position.x, position.y, position.z).color(light, 255, 255, 255)
                .uv(coat.getU(u), coat.getV(v)).overlayCoords(0, 0)
                .uv2(Math.round(mask.getU(u) * 32767), Math.round(mask.getV(v) * 32767))
                .normal(normal.x, normal.y, normal.z).endVertex();
    }

    static void install(Assets prepared) {
        close();
        assets = prepared;
        meshes = new Mesh[prepared.geometry.length];
        int largest = Arrays.stream(prepared.geometry).mapToInt(Geometry::bytes).max().orElse(0);
        // BufferBuilder grows in 2 MiB chunks. Budget one staging buffer including the endVertex lookahead.
        stagingCapacity = (largest + DefaultVertexFormat.NEW_ENTITY.getVertexSize() + 5) / 6;
    }

    static void beginFrame() { RESIDENCY.beginFrame(); }

    /** Only one VBO may be submitted per world frame across all sites. Cover visible shapes cheaply first. */
    static final class Residency {
        private final BitSet ready = new BitSet(), failed = new BitSet();
        private boolean mayUpload;

        void beginFrame() { mayUpload = true; }
        void installed(int group) { ready.set(group); }
        void failed(int group) { failed.set(group); }

        int request(int[] wanted) {
            if (!mayUpload) return -1;
            for (int group : wanted) {
                if (group < 0 || drawable(group) >= 0) continue;
                for (int i = endOfFamily(group); i >= group; i--) {
                    if (!failed.get(i)) return take(i);
                }
            }
            for (int group : wanted) {
                if (group >= 0 && !ready.get(group) && !failed.get(group)) return take(group);
            }
            return -1;
        }

        private int take(int group) { mayUpload = false; return group; }

        int drawable(int group) {
            if (group < 0) return -1;
            int next = ready.nextSetBit(group);
            return next >= 0 && next <= endOfFamily(group) ? next : -1;
        }

        private static int endOfFamily(int group) { return group - group % LODS + LODS - 1; }

        void clear() { ready.clear(); failed.clear(); mayUpload = false; }
    }

    /** Atlas lookup, vertex encoding and OpenGL stay on the render thread. */
    static void upload(int group, Atlas sprites) {
        var geometry = assets.geometry[group];
        int bytes = geometry.bytes();
        var gpu = new VertexBuffer(VertexBuffer.Usage.STATIC);
        try {
            if (staging == null) staging = new BufferBuilder(stagingCapacity);
            gpu.bind();
            gpu.upload(geometry.pack(staging, sprites));
            meshes[group] = new Mesh(gpu, geometry.vertices(), geometry.firstEmissive);
            RESIDENCY.installed(group);
            residentBytes += bytes;
        } catch (RuntimeException | Error failure) {
            gpu.close();
            staging = null;
            throw failure;
        } finally {
            VertexBuffer.unbind();
        }
    }

    private static void makeVisible(int[] groups) {
        int requested = RESIDENCY.request(groups);
        if (requested >= 0) {
            try (var profile = StarLifterProfile.beginCritical("Chaos.Kinetic.MeshUpload", false)) {
                if (atlas == null) atlas = resolveAtlas(assets.materials);
                upload(requested, atlas);
                StarLifterProfile.draw(profile, 0, 0, assets.geometry[requested].bytes());
            } catch (RuntimeException ex) {
                RESIDENCY.failed(requested);
                LOGGER.warn("Could not upload orbital mechanical mesh group " + requested, ex);
            }
        }
        for (int i = 0; i < groups.length; i++) groups[i] = RESIDENCY.drawable(groups[i]);
    }

    static Vec3 anchor(String kind,int index) {
        for(var n:assets.nodes) if(n.kind.equals(kind)&&n.index==index&&(n.rpm!=0||n.travel!=0)) return n.pivot;
        return null;
    }

    static Vec3 nearestRing(int index, Vec3 eye) {
        Vec3 best=null;
        double distance=Double.POSITIVE_INFINITY;
        for(var n:assets.nodes) if(n.kind.equals("ring") && n.index==index && n.rpm!=0) {
            double a=Math.atan2(eye.z-n.pivot.z,eye.x-n.pivot.x);
            var p=n.pivot.add(n.scale.x*Math.cos(a),0,n.scale.z*Math.sin(a));
            double d=p.distanceToSqr(eye);
            if(d<distance){ distance=d; best=p; }
        }
        return best;
    }

    /** Frames are owned by each site. Batches only reference the current site's matrices. */
    static final class Frame {
        private final Assets source;
        final Matrix4f[] joints, models;
        final OrbitalKinematics.Sample[] states = new OrbitalKinematics.Sample[4];
        final Matrix4f[][] gyro = new Matrix4f[8][3];
        final int[][] gyroIndex = new int[8][3];
        final float[][] gyroRadius = new float[8][3];
        final AABB[] swept;
        final int[] groups;
        Frame(Assets source){
            this.source = source;
            var nodes = source.nodes;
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
        var nodes = assets.nodes;
        if (shader == null || nodes.isEmpty()) return null;
        if (frame == null || frame.source != assets) frame = new Frame(assets);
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
                frame.groups[i]=detail>4?-1:n.mesh+Math.min(LODS-1,detail/2);
            }
        }
        makeVisible(frame.groups);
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
        if (frame == null || frame.source != assets || shader == null || residentBytes == 0) return;
        int atlas = Minecraft.getInstance().getTextureManager().getTexture(InventoryMenu.BLOCK_ATLAS).getId();
        draw(frame, view, field, daylight, debug, atlas);
    }

    static void draw(Frame frame, Matrix4f view, boolean field, float daylight, MechanicalView debug, int atlas) {
        if (frame == null || frame.source != assets || shader == null || residentBytes == 0) return;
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
                if (mesh == null) continue;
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
        Arrays.fill(meshes, null);
        RESIDENCY.clear();
        atlas = null;
        staging = null;
        residentBytes = 0;
    }
}
