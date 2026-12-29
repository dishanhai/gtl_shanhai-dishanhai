// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterRefraction;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Budget;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.CosmicQuality;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.VolumeQuality;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.util.List;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE;
import static org.lwjgl.opengl.GL13.GL_TEXTURE0;
import static org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER;
import static org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING;
import static org.lwjgl.opengl.GL30.GL_R8;
import static org.lwjgl.opengl.GL30.GL_R32F;
import static org.lwjgl.opengl.GL30.GL_RGBA32F;
import static org.lwjgl.opengl.GL31.glDrawArraysInstanced;
import static org.lwjgl.opengl.GL32.GL_PROGRAM_POINT_SIZE;

/** Renders a cached local universe during the opaque world pass, before hands and overlays. */
final class OrbitalUniverse implements AutoCloseable {
    private static final float RADIUS = OrbitalCosmicScene.RADIUS;
    private static final float CLOCK_PERIOD = 18_000f;
    private static final int[] VOLUME_STEPS = {64, 48, 34, 24, 18};
    static final int VOLUME = 1, WEB = 2, GALAXIES = 4, STARS = 8, BOUNDARY = 16, DENSITY = 32, SAMPLES = 64,
            TRANSMISSION = 128, NEBULA = 256;
    private static final AABB FIELD_BOUNDS = new AABB(-RADIUS, -RADIUS, -RADIUS, RADIUS, RADIUS, RADIUS);
    static final int ALL_LAYERS = VOLUME | WEB | GALAXIES | STARS | BOUNDARY;
    private static final int ALL_EXTRACTORS = 0x3f;
    private static final long QUALITY_TRANSITION_NS = 220_000_000;
    private static final BufferBuilder UPLOAD = new BufferBuilder(256 * 1024);
    private static ShaderInstance starShader, volumeShader, boundaryShader, galaxyShader, resolveShader, pocketShader;
    private static ShaderInstance primordialShader,genesisShader;
    private static ShaderInstance stellarSurface, compactBody, nebulaDetail, planetSurface, transientEvent;
    static final OrbitalVolumeTarget VOLUME_TARGET = new OrbitalVolumeTarget();
    private static final OrbitalPocketTarget POCKET_TARGET = new OrbitalPocketTarget();
    private static RenderTarget protectedTarget;
    private static ShaderInstance[] protectedGeometry;
    private static Mesh quad;

    private record PreparedUniverse(OrbitalCosmicScene scene, OrbitalGalaxySelection selection,
                                    OrbitalCosmicEvents events,OrbitalGenesisNetwork genesis,
                                    OrbitalCelestialSelection celestials) {}

    private record MatterAtlases(byte[] density, byte[] emission, byte[] occupied) {}

    private CompletableFuture<PreparedUniverse> pending;
    private final Matrix4f clip = new Matrix4f(), inverseClip = new Matrix4f(), pocketPose = new Matrix4f();
    private final Vector4f lensPosition = new Vector4f(), lensProjection = new Vector4f();
    private final int[] textures = new int[4];
    private final long seed;
    private final float skySeed;
    private OrbitalPrimordialCore primordial;
    private OrbitalGenesisNetwork genesis;
    private OrbitalCelestialSelection celestials;
    private int primaryClouds;
    private final float[] pointDetail = new float[16], hostDetail = new float[16];
    private OrbitalGenesisRenderer genesisRenderer;
    private Points stars, background, web;
    private int densityTexture, nebulaTexture, occupiedTexture, orbitTexture, galaxyOrderTexture, galaxyCount;
    private Vector3f[] galaxyCenters;
    private List<OrbitalCosmicScene.Galaxy> terminalGalaxies=List.of();
    private long[] galaxyOrder;
    private OrbitalGalaxySelection galaxySelection;
    private OrbitalCosmicEvents events;
    private OrbitalCosmicScene.Galaxy gravityWell;
    private MatterAtlases fullMatter, primaryMatter, activeMatter;
    private final Vector3f lastOrderDirection = new Vector3f();
    private int lastOrderedCount;
    private final DetailTransition backdropQuality = new DetailTransition();
    private final DetailTransition webQuality = new DetailTransition();
    private final DetailTransition galaxyDensity = new DetailTransition();
    private final DetailTransition galaxyInterior = new DetailTransition();
    private final DetailTransition volumeQuality = new DetailTransition();

    private final OrbitalTerminalTargets terminalTargets;
    private final OrbitalPocketTarget pocketTarget;
    private final OrbitalVolumeTarget volumeTarget;
    OrbitalUniverse(long seed) {this(seed,null);}
    OrbitalUniverse(long seed,OrbitalTerminalTargets targets) {
        terminalTargets=targets;pocketTarget=targets==null?POCKET_TARGET:targets.pocket;volumeTarget=targets==null?VOLUME_TARGET:targets.volume;
        this.seed = seed;
        skySeed = ((seed ^ (seed >>> 32)) & 0xffffL) / 65536f;
        java.util.function.Supplier<PreparedUniverse> make=()->{
            try{
                var scene=new OrbitalCosmicScene(seed);
                return new PreparedUniverse(scene,new OrbitalGalaxySelection(scene),new OrbitalCosmicEvents(scene,seed),
                        new OrbitalGenesisNetwork(scene,OrbitalPrimordialCore.fromSeed(seed,PocketBounds.RADIUS)),new OrbitalCelestialSelection(seed,scene));
            }catch(RuntimeException failure){GTDishanhaiMod.LOGGER.warn("Could not generate the Chaos Computation universe",failure);return null;}
        };
        pending=targets==null?CompletableFuture.supplyAsync(make,Util.backgroundExecutor()):TerminalJobs.QUEUE.submit(make);
    }
    private static final class TerminalJobs { static final TerminalSceneQueue QUEUE=new TerminalSceneQueue(Util.backgroundExecutor()); }

    static void resetShaders() {
        starShader = volumeShader = boundaryShader = galaxyShader = resolveShader = pocketShader = primordialShader = genesisShader = null;
        stellarSurface = compactBody = nebulaDetail = planetSurface = transientEvent = null;
        OrbitalHdr.shader(null);
        OrbitalCaptureVolume.shader(null);
    }

    static void registerShaders(RegisterShadersEvent event) throws IOException {
        register(event, "chaos_boundary", DefaultVertexFormat.POSITION, shader -> boundaryShader = shader);
        register(event, "chaos_pocket", DefaultVertexFormat.POSITION, shader -> pocketShader = shader);
        register(event, "chaos_primordial", DefaultVertexFormat.POSITION, shader -> primordialShader = shader);
        register(event, "chaos_stellar_surface", DefaultVertexFormat.POSITION, shader -> stellarSurface = shader);
        register(event, "chaos_compact", DefaultVertexFormat.POSITION, shader -> compactBody = shader);
        register(event, "chaos_nebula_detail", DefaultVertexFormat.POSITION, shader -> nebulaDetail = shader);
        register(event, "chaos_planet", DefaultVertexFormat.POSITION, shader -> planetSurface = shader);
        register(event, "chaos_transient", DefaultVertexFormat.POSITION, shader -> transientEvent = shader);
        register(event, "chaos_genesis", DefaultVertexFormat.POSITION, shader -> genesisShader = shader);
        register(event, "chaos_stars", DefaultVertexFormat.POSITION_COLOR_TEX, shader -> starShader = shader);
        register(event, "chaos_cosmic_volume", DefaultVertexFormat.POSITION, shader -> volumeShader = shader);
        register(event, "chaos_volume_resolve", DefaultVertexFormat.POSITION, shader -> resolveShader = shader);
        register(event, "chaos_capture", DefaultVertexFormat.POSITION, OrbitalCaptureVolume::shader);
        register(event, "chaos_galaxies", DefaultVertexFormat.POSITION, shader -> galaxyShader = shader);
        register(event, "chaos_composite", DefaultVertexFormat.POSITION, OrbitalHdr::shader);
    }

    private static void register(RegisterShadersEvent event, String name, VertexFormat format,
                                 Consumer<ShaderInstance> setter) {
        try {
            event.registerShader(new OrbitalSceneShader(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, name), format), setter);
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("Could not load Chaos Computation shader {}", name, failure);
        }
    }

    static void clearShared() {
        if (quad != null) quad.close();
        quad = null;
        OrbitalCaptureVolume.close();
        VOLUME_TARGET.close();
        POCKET_TARGET.close();
        OrbitalHdr.close();
    }

    private static final class PocketBounds {
        static final OrbitalEffectTopology.Anchor MODEL = OrbitalEffectTopology.get()
                .anchors(OrbitalEffectTopology.Kind.MICROCOSM_BOUNDARY).getFirst();
        static final float RADIUS = (float) MODEL.aperture();
        static final AABB LOCAL = MODEL.bounds().move(MODEL.position().scale(-1));
    }

    static Vec3 terminalCenter(){return PocketBounds.MODEL.position();}
    static boolean terminalShadersReady(){return pocketShader!=null&&primordialShader!=null;}
    boolean terminalLoadFailed(){return pending!=null&&pending.isCompletedExceptionally();}
    int terminalTargetCount() {return terminalGalaxies.size()+(celestials==null?0:celestials.stars.size());}
    OrbitalTerminalViewport.Target terminalTarget(int index,float time){
        if(index==-1 && primordial!=null)return new OrbitalTerminalViewport.Target("primordial",0,0,0,primordial.radius());
        if(celestials==null || index<0 || index>=terminalTargetCount())return null;
        if(index<celestials.stars.size()){
            var star=celestials.terminalStar(index);
            var point=star.position(time,new Vector3f());
            return new OrbitalTerminalViewport.Target(star.body().kind().name(),point.x,point.y,point.z,star.radius());
        }
        var galaxy=terminalGalaxies.get(index-celestials.stars.size());var point=galaxy.center();
        return new OrbitalTerminalViewport.Target(galaxy.type().name(),point.x,point.y,point.z,galaxy.radius());
    }

    // Only a screen's private universe retains evidence of what the last pocket pass actually submitted.
    // Point-LOD stars, faded/culled galaxies and unsubmitted catalogue entries remain keyboard-browsable only.
    private static final class TerminalFrame {
        final float[] spheres=new float[17*4]; final int[] ids=new int[17];
        boolean composed; int n, galaxies, focus, hosts;float cutoff,fade,pixels;
        final float[] suppressed=new float[16];
        final Matrix4f camera=new Matrix4f();
        void reset(){composed=false;n=galaxies=hosts=0;focus=-1;}
        void sphere(int id,float x,float y,float z,float r){if(n==ids.length)return;int a=n*4;ids[n++]=id;spheres[a]=x;spheres[a+1]=y;spheres[a+2]=z;spheres[a+3]=r;}
    }
    private TerminalFrame inspected;
    static float raySphere(Vector3f o,Vector3f d,float x,float y,float z,float r){
        float a=o.x-x,b=o.y-y,c=o.z-z,along=-(a*d.x+b*d.y+c*d.z);
        float det=r*r-(a*a+b*b+c*c-along*along);
        if(det<0)return Float.POSITIVE_INFINITY;float h=(float)Math.sqrt(det);
        return along+h<=0?Float.POSITIVE_INFINITY:Math.max(0,along-h);
    }
    boolean hasTerminalFrame(){return inspected!=null&&inspected.composed;}
    boolean isInFrame(int id){
        var t=inspected;if(t==null||!t.composed)return false;
        for(int i=0;i<t.n;i++)if(t.ids[i]==id)return true;
        int g=id-celestials.stars.size();if(g<0||g>=terminalGalaxies.size())return false;
        int rank=galaxySelection.rank(g);
        return (t.focus>=0?t.focus==g:rank<t.galaxies)&&(t.cutoff<=0||t.cutoff-rank>=Math.max(1f,t.fade*.5f));
    }
    int pickTerminalFrame(Vector3f near,Vector3f far){
        var t=inspected;if(t==null||!t.composed)return -2;
        var dir=new Vector3f(far).sub(near);float distance=dir.length();if(distance<=0)return -2;dir.div(distance);
        float best=distance;int id=-2;
        for(int i=0;i<t.n;i++){int a=i*4;float v=raySphere(near,dir,t.spheres[a],t.spheres[a+1],t.spheres[a+2],t.spheres[a+3]);
            if(v<best){best=v;id=t.ids[i];}}
        for(int rank=0;rank<t.galaxies;rank++){
            int i=t.focus>=0?t.focus:galaxySelection.id(rank);var g=terminalGalaxies.get(i);
            // This compact hit area identifies the bright galaxy nucleus, not its translucent bounding sphere.
            if(!g.type().isGalaxy()||t.cutoff>0&&t.cutoff-rank<Math.max(1f,t.fade*.5f))continue;
            var p=g.center();float z=-(t.camera.m02()*p.x+t.camera.m12()*p.y+t.camera.m22()*p.z+t.camera.m32());
            if(z<=0||g.radius()*t.pixels/z<3)continue;
            boolean suppressed=false;
            for(int h=0;h<t.hosts;h++){float detail=t.suppressed[h];if((int)detail==i+1&&2f*(detail-(int)detail)>.45f){suppressed=true;break;}}
            if(suppressed)continue;
            float v=raySphere(near,dir,p.x,p.y,p.z,g.radius()*.14f);
            if(v<best){best=v;id=celestials.stars.size()+i;}
        }
        return id;
    }
    static AABB modelBounds() { return PocketBounds.MODEL.bounds(); }

    Vec3 collectionSource(int port) {
        var node = genesis == null ? null : genesis.pickup(port);
        return node == null ? null : PocketBounds.MODEL.position().add(node.x, node.y, node.z);
    }

    void drawPocket(RenderTarget target, Matrix4f sitePose, int detail, float time, float intensity,
                    float boundaryStrength, float extraction, int extractorMask, boolean trustedDepth, boolean bloom) {
        drawPocket(target, sitePose, detail, time, intensity, boundaryStrength, extraction, extractorMask, trustedDepth,
                bloom, detail, false);
    }

    void drawPocket(RenderTarget target, Matrix4f sitePose, int detail, float time, float intensity,
                    float boundaryStrength, float extraction, int extractorMask, boolean trustedDepth, boolean bloom,
                    int volumeDetail, boolean ultraVolume) {
        drawPocket(target, sitePose, detail, time, intensity, boundaryStrength, extraction, extractorMask, trustedDepth,
                bloom, OrbitalClientConfig.pocketRefraction(), OrbitalClientConfig.galacticLens(),
                detail, 0, detail, volumeDetail, ultraVolume, -1, CosmicQuality.DEFAULT,
                OrbitalCelestialSelection.frameLimit(detail, ultraVolume));
    }

    void drawPocket(RenderTarget target, Matrix4f sitePose, int projected, float time, float intensity,
                    float boundaryStrength, float extraction, int extractorMask, boolean trustedDepth, boolean bloom,
                    Budget budget) {
        drawPocket(target, sitePose, projected, time, intensity, boundaryStrength, extraction, extractorMask,
                trustedDepth, bloom, budget, OrbitalCelestialSelection.frameLimit(budget.universeDetail(),
                        budget.volume() == VolumeQuality.ULTRA));
    }

    void drawPocket(RenderTarget target, Matrix4f sitePose, int projected, float time, float intensity,
                    float boundaryStrength, float extraction, int extractorMask, boolean trustedDepth, boolean bloom,
                    Budget budget, int siteShare) {
        drawPocket(target, sitePose, Math.max(projected, budget.universeDetail()), time, intensity, boundaryStrength,
                extraction, extractorMask, trustedDepth, bloom, OrbitalClientConfig.pocketRefraction(),
                OrbitalClientConfig.galacticLens(), Math.max(projected, budget.webDetail()), budget.galaxyDensity(),
                Math.max(projected, budget.galaxyInterior()), Math.max(projected, budget.nebulaSampling()),
                budget.volume() == VolumeQuality.ULTRA && budget.nebulaSampling() == 0,
                OrbitalClientConfig.primordialDetail(projected), budget.cosmic(), siteShare);
    }

    void drawPocket(RenderTarget target, Matrix4f sitePose, int detail, float time, float intensity, float boundaryStrength,
                    float extraction, int extractorMask, boolean trustedDepth, boolean bloom, float refraction, float lensing) {
        drawPocket(target, sitePose, detail, time, intensity, boundaryStrength, extraction, extractorMask, trustedDepth,
                bloom, refraction, lensing, detail, 0, detail, detail, false, -1, CosmicQuality.DEFAULT,
                OrbitalCelestialSelection.frameLimit(detail, false));
    }

    private void drawPocket(RenderTarget target, Matrix4f sitePose, int universeDetail, float time, float intensity,
                            float boundaryStrength, float extraction, int extractorMask, boolean trustedDepth,
                            boolean bloom, float refraction, float lensing, int webDetail, int densityDetail,
                            int interiorDetail, int volumeDetail, boolean ultraVolume, int primordialDetail,
                            CosmicQuality cosmic, int siteShare) {
        if(terminalTargets!=null){if(inspected==null)inspected=new TerminalFrame();inspected.reset();}
        if (pocketShader == null || (intensity <= 0 && boundaryStrength <= 0)) return;
        time %= CLOCK_PERIOD;
        if (time < 0) time += CLOCK_PERIOD;
        var center = PocketBounds.MODEL.position();
        pocketPose.set(sitePose).translate((float) center.x, (float) center.y, (float) center.z);
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        clip.set(projection).mul(pocketPose);
        inverseClip.set(clip).invert();
        var region = ScreenRegion.project(clip, PocketBounds.LOCAL, target);
        if (!region.visible()) return;
        int activeTexture = saveTextures();
        int framebuffer = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        lensPosition.zero();
        pocketShader.safeGetUniform("PocketQuality").set(cosmic.parallax(), cosmic.boundary(), cosmic.lens());
        pocketShader.safeGetUniform("ExtractorMask").set(extractorMask);
        if(terminalTargets!=null)OrbitalSceneShader.beginTerminal();
        try (var ignored = StarLifterProfile.begin("Chaos.PocketUniverse", true)) {
            boolean depth = trustedDepth && (terminalTargets==null ? OrbitalPocketTarget.snapshot(target, region, pocketShader,
                    volumeShader, galaxyShader, resolveShader, primordialShader, genesisShader,
                    stellarSurface, compactBody, nebulaDetail, planetSurface, transientEvent) : terminalTargets.capture(target, region, pocketShader,
                    volumeShader, galaxyShader, resolveShader, primordialShader, genesisShader,
                    stellarSurface, compactBody, nebulaDetail, planetSurface, transientEvent));
            if(terminalTargets!=null&&!depth)return;
            if(!depth)pocketShader.setSampler("SceneColor",0); // this pass has no sampled world color
            boolean staged = pocketTarget.bind(target, region, framebuffer, depth);
            if (staged) {
                pocketTarget.background(target, region, pocketShader, clip, inverseClip, PocketBounds.RADIUS, skySeed, depth);
                if (intensity > .001f) {
                    long now = System.nanoTime();
                    var sampling = new OrbitalCelestialFrame.Sampling(backdropQuality.at(universeDetail, now),
                            webQuality.at(webDetail, now), galaxyInterior.at(interiorDetail, now),
                            galaxyDensity.at(densityDetail, now), volumeQuality.at(volumeDetail, now), volumeDetail,
                            ultraVolume, primordialDetail);
                    boolean available=ready();
                    var frame = new OrbitalCelestialFrame(seed, target, pocketPose, projection, clip, inverseClip, region,
                            PocketBounds.RADIUS, time, intensity, extraction, extractorMask, depth || protectedTarget == target,
                            cosmic, sampling, genesis);
                    if (available) drawCelestials(frame, lensing, universeDetail >= 4 ? 0 : siteShare);
                    else drawCore(frame);
                }
                if (depth) drawBoundary(target, region, time, boundaryStrength, extraction, extractorMask, true,
                        PocketBounds.RADIUS, false);
                pocketTarget.finish(framebuffer);
            }
            if (!depth && protectedTarget != target) {
                try (var guard = StarLifterProfile.begin("Chaos.PocketUniverse.CompatibilityDepth", true)) {
                    if (!StarLifterRefraction.sampleNativeDepthRegion(target, region.left(), region.bottom(),
                            region.right(), region.top(), pocketShader, boundaryShader)) return;
                    StarLifterProfile.draw(guard, 0, 0, 0);
                }
            }
            pocketTarget.composite(target, region, pocketShader, clip, inverseClip, PocketBounds.RADIUS, skySeed,
                    depth, bloom, staged, time, boundaryStrength, extraction, refraction, lensPosition);
            if(inspected!=null)inspected.composed=staged;
            if (!depth || !staged) {
                drawBoundary(target, region, time, boundaryStrength, extraction, extractorMask, false, PocketBounds.RADIUS, !depth);
            }
        } finally {
            if(terminalTargets!=null)OrbitalSceneShader.endTerminal();
            pocketTarget.finish(framebuffer);
            restoreTextures(activeTexture);
        }
    }

    /** All sites in this final pass share the immutable depth captured before the first moving part. */
    static boolean beginFinalDepth(RenderTarget world, ShaderInstance kinetic, ShaderInstance light, ShaderInstance ring) {
        if (pocketShader == null) return false;
        try (var guard = StarLifterProfile.begin("Chaos.PocketUniverse.CompatibilityDepth", true)) {
            if (!StarLifterRefraction.sampleNativeDepthRegion(world, 0, 0, world.viewWidth, world.viewHeight,
                    pocketShader, boundaryShader, kinetic, light, ring, volumeShader, galaxyShader, resolveShader,
                    primordialShader, genesisShader, stellarSurface, compactBody, nebulaDetail, planetSurface, transientEvent))
                return false;
            protectedGeometry = new ShaderInstance[]{kinetic, light, ring};
            protectedTarget = world;
            for (var shader : protectedGeometry)
                if (shader != null) shader.safeGetUniform("CompatibilityDepth").set(1);
            StarLifterProfile.draw(guard, 0, 0, 0);
            return true;
        }
    }

    static void endFinalDepth() {
        if (protectedGeometry != null) {
            for (var shader : protectedGeometry) {
                if (shader == null) continue;
                shader.safeGetUniform("CompatibilityDepth").set(0);
                shader.setSampler("SceneDepth", 0);
            }
        }
        protectedGeometry = null;
        protectedTarget = null;
    }

    private void drawCore(OrbitalCelestialFrame frame) {
        if (primordialShader == null) return;
        if (primordial == null) primordial = OrbitalPrimordialCore.fromSeed(seed, frame.radius());
        var area = OrbitalPrimordialRenderer.area(frame, primordial);
        if (!area.visible()) return;
        var optical = OrbitalPrimordialRenderer.lensArea(frame, primordial);
        float lens = frame.quality().lens();
        int source = lens > 0 && optical.visible() ? pocketTarget.snapshotInternal(optical) : 0;
        OrbitalPrimordialRenderer.draw(primordialShader, frame, primordial, area, optical, source, lens, frame.primordialSteps(),volumeTarget);
        if(inspected!=null)inspected.sphere(-1,0,0,0,primordial.radius()*.83f);
    }

    private static boolean supported(OrbitalCelestialSelection.Subject s) {
        return switch (s) {
            case OrbitalCelestialSelection.Stellar ignored -> stellarSurface != null;
            case OrbitalCelestialSelection.Compact ignored -> compactBody != null;
            case OrbitalCelestialSelection.Cloud ignored -> nebulaDetail != null;
            case OrbitalCelestialSelection.Planet ignored -> planetSurface != null;
            case OrbitalCelestialSelection.Event ignored -> transientEvent != null;
        };
    }

    private void drawCelestials(OrbitalCelestialFrame frame, float lensing, int siteShare) {
        var quality = frame.quality();
        useMatter(quality.nebulaCompanions());
        float volumeWeight = volumeShader == null ? 0 : frame.volumeWeight();
        if (volumeWeight > 0) {
            drawVolume(frame.target(), frame.region(), frame.volumeSteps(), frame.seconds(), frame.intensity() * volumeWeight,
                    true, ALL_LAYERS, frame.volumeLod(), true, frame.sceneDepth(), frame.extraction(), frame.extractorMask(), quality);
        }
        if(genesisRenderer!=null && genesisShader!=null && frame.volumeWeight()>.16f)
            genesisRenderer.draw(genesisShader,frame,frame.intensity()*frame.volumeWeight()*.65f);
        var sampling = frame.sampling();
        float pixels = frame.pixelsPerRadian();
        float domain = frame.radius() * pixels / Math.max(frame.radius(), -frame.localToView().m32());
        int limit = frame.sceneDepth() ? Math.min(siteShare,
                OrbitalCelestialSelection.detailLimit(sampling.volumeDetail(), sampling.ultraVolume(), domain)) : 0;
        float compactLens = quality.specialPhenomena() ? lensing * quality.lens() : 0;
        int count = celestials.select(frame.localToView(), frame.projection(), pixels, frame.seconds(), limit,
                quality.specialPhenomena(), quality.nebulaCompanions(), primaryClouds,
                s -> supported(s) && OrbitalCelestialSelection.enabled(s, quality, compactLens));
        updateProxies(count);
        drawPointLayers(frame, ALL_LAYERS, volumeWeight);
        drawGalaxyLayer(frame, lensing);
        // All resolved layers (including the unique central core) compose back-to-front in pocket-local space.
        int i = 0;
        while (i < count && celestials.visible[i].depth >= -frame.localToView().m32())
            drawResolved(frame, celestials.visible[i++], compactLens);
        drawCore(frame);
        while (i < count) drawResolved(frame, celestials.visible[i++], compactLens);
    }

    private void updateProxies(int count) {
        Arrays.fill(pointDetail, 0);
        int hosts = 0;
        for (int i = 0; i < count; i++) {
            var s = celestials.visible[i];
            if (s.point >= 0) pointDetail[s.point] = s.opacity;
            if (s.galaxy >= 0) hostDetail[hosts++] = s.galaxy + 1 + .5f * s.opacity;
        }
        if (starShader != null) starShader.safeGetUniform("PointDetail").set(pointDetail);
        if (galaxyShader != null) {
            galaxyShader.safeGetUniform("HostCount").set(hosts);
            if (hosts > 0) galaxyShader.safeGetUniform("HostDetail").set(hostDetail);
        }
    }

    private void drawResolved(OrbitalCelestialFrame frame, OrbitalCelestialSelection.Slot slot, float compactLens) {
        if (slot.opacity < .001f) return;
        int steps = OrbitalCelestialSelection.samples(frame.sampling().volumeDetail(), frame.sampling().ultraVolume(), slot.pixels);
        switch (slot.subject) {
            case OrbitalCelestialSelection.Stellar s -> {
                stellarSurface.safeGetUniform("DetailOpacity").set(slot.opacity);
                if(OrbitalStellarRenderer.draw(stellarSurface, frame, s.body(), slot.position, steps)&&inspected!=null&&slot.opacity>.25f){
                    var p=slot.position;inspected.sphere(slot.point>=0?slot.point:-2,p.x,p.y,p.z,s.radius());
                }
            }
            case OrbitalCelestialSelection.Compact c -> {
                var body = c.pair() == null ? c.body() : c.body().at(slot.position);
                var area = OrbitalCompactRenderer.area(frame, body);
                int src = body.kind() == OrbitalCompactBody.Kind.KERR && compactLens > 0 && area.visible()
                        ? pocketTarget.snapshotInternal(area) : 0;
                compactBody.safeGetUniform("DetailOpacity").set(slot.opacity);
                if(inspected!=null&&area.visible()&&slot.opacity>.25f)inspected.sphere(-2,slot.position.x,slot.position.y,slot.position.z,body.radius()*.7f);
                OrbitalCompactRenderer.draw(compactBody, frame, body, src, compactLens,
                        Math.round(steps * frame.quality().energeticDetail()));
            }
            case OrbitalCelestialSelection.Cloud c ->
                    OrbitalNebulaRenderer.draw(nebulaDetail, frame, c.detail(),
                            Math.round(steps * frame.quality().nebulaLayers()), slot.opacity);
            case OrbitalCelestialSelection.Planet p -> {
                planetSurface.safeGetUniform("DetailOpacity").set(slot.opacity);
                if(OrbitalPlanetRenderer.draw(planetSurface, frame, p.body(), slot.position, steps)&&inspected!=null&&slot.opacity>.25f){
                    var at=slot.position;inspected.sphere(-2,at.x,at.y,at.z,p.radius());}
            }
            case OrbitalCelestialSelection.Event e -> {
                var area = OrbitalTransientRenderer.area(frame, e.body());
                int src = e.body().kind() == OrbitalPlanetarySystems.Phenomenon.CLUSTER_LENS && area.visible()
                        ? pocketTarget.snapshotInternal(area) : 0;
                transientEvent.safeGetUniform("DetailOpacity").set(slot.opacity);
                OrbitalTransientRenderer.draw(transientEvent, frame, e.body(), src, steps, compactLens);
            }
        }
    }

    void drawPointLayers(OrbitalCelestialFrame frame, int layers, float volumeWeight) {
        if (starShader == null) return;
        var sampling = frame.sampling();
        inverseClip.set(frame.clipToLocal());
        drawStellarPoints(frame.target(), frame.localToView(), frame.projection(), sampling.backdrop(), sampling.web(),
                sampling.galaxyInterior(), frame.seconds(), frame.intensity(), frame.pixelsPerRadian(),
                true, layers, volumeWeight, true, frame.quality());
    }

    void drawGalaxyLayer(OrbitalCelestialFrame frame, float lensing) {
        if (galaxyShader != null) {
            var sampling = frame.sampling();
            var quality = frame.quality();
            float pixels = frame.pixelsPerRadian();
            drawGalaxies(frame.target(), frame.localToView(), frame.projection(), sampling.galaxyInterior(), sampling.galaxyDensity(),
                    frame.seconds(), frame.intensity(), pixels, true, frame.sceneDepth(), true, lensing, quality);
            if (focusedGalaxy < 0 && lensing > 0 && quality.specialPhenomena()) projectGravityWell(frame.target(), pixels, lensing);
        }
    }

    /** Renders to an explicitly bound offscreen color/depth target. */
    void draw(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
              float boundaryStrength, float extraction) {
        draw(target, pose, detail, time, intensity, boundaryStrength, extraction, ALL_EXTRACTORS);
    }

    void draw(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
              float boundaryStrength, float extraction, int extractorMask) {
        draw(target, pose, detail, time, intensity, boundaryStrength, extraction, extractorMask, true);
    }

    private void draw(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
                      float boundaryStrength, float extraction, int extractorMask, boolean capture) {
        draw(target, pose, detail, time, intensity, boundaryStrength, extraction, extractorMask, capture, ALL_LAYERS);
    }

    void draw(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
              float boundaryStrength, float extraction, int extractorMask, boolean capture, int layers) {
        if (intensity <= 0 && boundaryStrength <= 0) return;
        updateProxies(0);
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm", true)) {
            drawScene(target, pose, Math.max(0, Math.min(detail, VOLUME_STEPS.length - 1)),
                    time % CLOCK_PERIOD, intensity, boundaryStrength, extraction, extractorMask, capture, layers);
        }
    }

    private void drawScene(RenderTarget target, Matrix4f pose, int detail, float time, float intensity,
                           float boundaryStrength, float extraction, int extractorMask, boolean capture, int layers) {
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        clip.set(projection).mul(pose);
        var region = ScreenRegion.project(clip, FIELD_BOUNDS, target);
        if (!region.visible()) return;
        boolean linear = OrbitalHdr.active();
        boolean visibleVolume = false;
        inverseClip.set(clip).invert();
        int activeTexture = saveTextures();
        try {
            if (intensity > .001f && ready()) {
                useMatter(true);
                float quality = backdropQuality.at(detail, System.nanoTime());
                float pixels = target.viewHeight * Math.abs(projection.m11()) * .5f;
                float radiusPixels = RADIUS * pixels / Math.max(RADIUS, -pose.m32());
                float volumeWeight = Math.clamp((radiusPixels - 3) / 9, 0, 1);
                boolean volumes = (layers & (VOLUME | DENSITY | SAMPLES | TRANSMISSION | NEBULA)) != 0
                        && volumeShader != null && volumeWeight > 0;
                boolean depth = false;
                if (capture && volumeShader != null && (volumes || (layers & GALAXIES) != 0)) {
                    try (var profile = StarLifterProfile.begin("Chaos.Microcosm.DepthSnapshot", true)) {
                        depth = region.sampleDepth(target, volumeShader, linear, galaxyShader, resolveShader);
                    }
                }
                if (depth && volumes) {
                    float budget = Math.min(quality, 3.999f);
                    int lower = (int) budget;
                    int steps = Math.round(VOLUME_STEPS[lower] + (VOLUME_STEPS[lower + 1] - VOLUME_STEPS[lower])
                            * (budget - lower));
                    drawVolume(target, region, steps, time, intensity * volumeWeight, linear, layers, detail, false, true,
                            extraction, extractorMask, CosmicQuality.DEFAULT);
                    visibleVolume = true;
                }
                if ((layers & GALAXIES) != 0 && galaxyShader != null) {
                    drawGalaxies(target, pose, projection, quality, 0, time, intensity, pixels, linear, depth, false, 0,
                            CosmicQuality.DEFAULT);
                }
                if (starShader != null && (layers & (STARS | WEB)) != 0)
                    drawStellarPoints(target, pose, projection, quality, quality, quality, time, intensity, pixels, linear, layers,
                            visibleVolume ? volumeWeight : 0, false, CosmicQuality.DEFAULT);
            }
            if ((layers & BOUNDARY) != 0)
                drawBoundary(target, region, time, boundaryStrength, extraction, extractorMask, linear, RADIUS, false);
        } finally {
            restoreTextures(activeTexture);
        }
    }

    private int saveTextures() {
        int active = glGetInteger(GL_ACTIVE_TEXTURE);
        for (int i = 0; i < textures.length; i++) {
            RenderSystem.activeTexture(GL_TEXTURE0 + i);
            textures[i] = glGetInteger(GL_TEXTURE_BINDING_2D);
        }
        RenderSystem.activeTexture(GL_TEXTURE0);
        return active;
    }

    private void restoreTextures(int active) {
        VertexBuffer.unbind();
        for (int i = 0; i < textures.length; i++) {
            RenderSystem.activeTexture(GL_TEXTURE0 + i);
            RenderSystem.bindTexture(textures[i]);
        }
        RenderSystem.activeTexture(active);
    }

    private void drawBoundary(RenderTarget target, ScreenRegion region, float time, float strength,
                              float extraction, int mask, boolean linear, float radius, boolean compatibilityDepth) {
        if (boundaryShader == null || strength <= .001f) return;
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.Boundary", true)) {
            region.configure(target, boundaryShader, clip, inverseClip);
            boundaryShader.safeGetUniform("Field").set(time, strength, extraction, radius);
            boundaryShader.safeGetUniform("ExtractorMask").set(mask);
            boundaryShader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
            boundaryShader.safeGetUniform("CompatibilityDepth").set(compatibilityDepth ? 1 : 0);
            if (!compatibilityDepth) boundaryShader.setSampler("SceneDepth", 0);
            drawFieldQuad(boundaryShader, false);
            StarLifterProfile.draw(profile, 1, 4, 0);
        }
    }

    private void drawStellarPoints(RenderTarget target, Matrix4f pose, Matrix4f projection, float backdrop,
                                   float network, float interior, float time, float intensity, float pixels, boolean linear, int layers,
                                   float volumeWeight, boolean pocket, CosmicQuality cosmic) {
        float screenRadius = RADIUS * pixels / Math.max(RADIUS, -pose.m32());
        float footprint = Math.clamp((screenRadius - 20) / 100, 0, 1);
        float projectedTier = footprint * footprint * (3 - 2 * footprint);
        boolean pointSize = glIsEnabled(GL_PROGRAM_POINT_SIZE);
        if (!pointSize) glEnable(GL_PROGRAM_POINT_SIZE);
        try {
            starShader.setSampler("GalaxyFrames", orbitTexture);
            starShader.setSampler("MatterAtlas", densityTexture);
            starShader.safeGetUniform("MatterGrid").set((float) OrbitalCosmicScene.LAYERS, (float) OrbitalCosmicScene.COLUMNS);
            starShader.safeGetUniform("MatterWeight").set(volumeWeight);
            starShader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
            starShader.safeGetUniform("Viewport").set((float) target.viewWidth, (float) target.viewHeight);
            starShader.safeGetUniform("PocketRadius").set(pocket ? PocketBounds.RADIUS : 0);
            starShader.safeGetUniform("ClipToLocal").set(inverseClip);
            starShader.safeGetUniform("ClusterTier").set((float) (4 - cosmic.stellarClusterDetail()));
            applyCosmicEvent(starShader, time, cosmic.events());
            if ((layers & WEB) != 0) {
                starShader.safeGetUniform("ProxyShape").set(.66f, 3.8f);
                drawPoints("Chaos.Microcosm.CosmicWeb", web, pose, projection, (4 - network) * projectedTier,
                        time, intensity * (1 - .75f * volumeWeight), pixels);
            }
            if ((layers & STARS) != 0 && focusedGalaxy < 0) {
                starShader.safeGetUniform("ProxyShape").set(.74f, 4.4f);
                drawPoints("Chaos.Microcosm.DistantBackground", background, pose, projection,
                        (4 - backdrop) * projectedTier, time, intensity, pixels);
            }
            if ((layers & STARS) != 0) {
                starShader.safeGetUniform("ProxyShape").set(1f, 10f);
                drawPoints("Chaos.Microcosm.SecondaryStars", stars, pose, projection,
                        (4 - interior) * projectedTier, time, intensity, pixels);
            }
        } finally {
            if (!pointSize) glDisable(GL_PROGRAM_POINT_SIZE);
        }
    }

    static int pocketSteps(float detail, boolean ultra) {
        return Math.round((ultra ? 20 : 10) + (4 - detail) * 7);
    }

    private static final class DetailTransition {
        private int target = -1;
        private float start;
        private long changed;

        float at(int detail, long now) {
            detail = Math.clamp(detail, 0, VOLUME_STEPS.length - 1);
            if (target < 0) {
                target = detail;
                start = detail;
                changed = now;
                return detail;
            }
            float t = Math.min(1, (now - changed) / (float) QUALITY_TRANSITION_NS);
            float fade = t * t * (3 - 2 * t);
            float current = start + (target - start) * fade;
            if (target != detail) {
                target = detail;
                start = current;
                changed = now;
            }
            return current;
        }
    }

    boolean ready() {
        if (stars != null) return true;
        var baked = pending == null ? null : pending.getNow(null);
        if (baked == null) return false;
        OrbitalCosmicScene scene = baked.scene();
        StarLifterProfile.workerDuration("Chaos.Microcosm.SceneGeneration", scene.generationNanos);
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.ResourceAllocation", false)) {
            fullMatter = new MatterAtlases(scene.atlas, scene.nebulaAtlas, scene.occupied);
            primaryMatter = scene.primaryMatterAtlas == scene.atlas ? fullMatter
                    : new MatterAtlases(scene.primaryMatterAtlas, scene.primaryNebulaAtlas, scene.primaryOccupied);
            galaxySelection = baked.selection();
            celestials = baked.celestials();
            primaryClouds = scene.primaryNebulaCount;
            events = baked.events();
            genesis=baked.genesis();
            genesisRenderer=new OrbitalGenesisRenderer(genesis);
            gravityWell = scene.galaxies.stream().filter(galaxy -> galaxy.family() == OrbitalCelestialBody.Family.OPTICAL)
                    .max(java.util.Comparator.comparingDouble(OrbitalCelestialBody::radius)).orElse(null);
            orbitTexture = uploadOrbits(scene, galaxySelection);
            if(terminalTargets!=null)terminalGalaxies=List.copyOf(scene.galaxies);
            galaxyCount = scene.galaxies.size();
            galaxyCenters = scene.galaxies.stream().map(OrbitalCosmicScene.Galaxy::center).toArray(Vector3f[]::new);
            galaxyOrder = new long[galaxyCount];
            var starIds = new java.util.HashMap<Vector3f, Integer>();
            for (int i = 0; i < celestials.stars.size(); i++) starIds.put(celestials.stars.get(i).center(), i + 1);
            web = uploadPoints(scene.web, null);
            stars = uploadPoints(java.util.Arrays.stream(scene.stars).filter(p -> p.galaxy() >= 0)
                    .toArray(OrbitalCosmicScene.Point[]::new), starIds);
            background = uploadPoints(java.util.Arrays.stream(scene.stars).filter(p -> p.galaxy() < 0)
                    .toArray(OrbitalCosmicScene.Point[]::new), null);
            int pointCount = scene.stars.length + scene.web.length;
            int upload = galaxyCount * 7 * 16
                    + pointCount * DefaultVertexFormat.POSITION_COLOR_TEX.getVertexSize();
            StarLifterProfile.draw(profile, 0, pointCount, upload);
        } catch (RuntimeException | Error failure) {
            // A later mesh may fail after stars has been set. Keep the prepared scene for a clean retry.
            releaseUploaded();
            throw failure;
        }
        pending = null;
        return true;
    }

    // Diagnostic selection uses the same frame texture, shaders, and draw path as the site.
    private int focusedGalaxy = -1;
    private final Vector4f nebulaFocus = new Vector4f();

    void focusGalaxy(int index) { focusedGalaxy = index; }

    void focusNebula(OrbitalNebulae.Nebula subject) {
        if (subject == null) {
            nebulaFocus.zero();
        } else {
            var center = subject.center();
            nebulaFocus.set(center.x, center.y, center.z, subject.radius());
        }
    }

    boolean uploaded() { return stars != null; }

    boolean catalogueReady() { return uploaded() || (pending != null && pending.getNow(null) != null); }

    // Read-only inspection of the most recently composed pocket, never a second selection pass.
    OrbitalCelestialSelection detailSelection() { return celestials; }

    private void applyCosmicEvent(ShaderInstance shader, float time, boolean enabled) {
        var event = events.sample(enabled ? time : 0);
        if(enabled && event.intensity()<=0 && genesis!=null) {
            var local=genesis.localEvent(time);
            if(local!=null) event=local;
        }
        shader.safeGetUniform("CosmicEvent").set(event.x(), event.y(), event.z(), event.radius());
        shader.safeGetUniform("CosmicActivity").set(event.intensity(), (float) event.kind());
    }

    private void projectGravityWell(RenderTarget target, float pixels, float lensing) {
        if (gravityWell == null) return;
        var center = gravityWell.center();
        clip.transform(lensProjection.set(center.x, center.y, center.z, 1));
        if (lensProjection.w <= .05f) return;
        float radius = Math.min(48, gravityWell.radius() * pixels / lensProjection.w);
        float fade = Math.clamp((radius - 1.25f) / 2.5f, 0, 1);
        if (fade == 0) return;
        float x = (lensProjection.x / lensProjection.w * .5f + .5f) * target.viewWidth;
        float y = (lensProjection.y / lensProjection.w * .5f + .5f) * target.viewHeight;
        float padding = 2.6f * radius;
        if (x < -padding || x > target.viewWidth + padding || y < -padding || y > target.viewHeight + padding) return;
        for (int i = 0; celestials != null && i < celestials.count(); i++) {
            var s = celestials.visible[i];
            if (s.galaxy >= 0 && galaxyCenters[s.galaxy].equals(center)) fade *= 1 - s.opacity;
        }
        lensPosition.set(x, y, radius, fade * lensing);
    }

    private void drawVolume(RenderTarget target, ScreenRegion region, int steps, float time,
                            float intensity, boolean linear, int layers, int detail, boolean pocket, boolean hasSceneDepth,
                            float extraction, int extractorMask, CosmicQuality cosmic) {
        if (region.area() > 700_000) steps = Math.min(steps, 40);
        if (region.area() > 1_500_000) steps = Math.min(steps, 30);
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.NebulaVolume", true)) {
            volumeShader.setSampler("DensityAtlas", densityTexture);
            volumeShader.setSampler("NebulaAtlas", nebulaTexture);
            volumeShader.setSampler("OccupiedBricks", occupiedTexture);
            volumeShader.safeGetUniform("HasSceneDepth").set(hasSceneDepth ? 1 : 0);
            if (!hasSceneDepth) volumeShader.setSampler("SceneDepth", 0);
            region.configure(target, volumeShader, clip, inverseClip.set(clip).invert());
            float radius = pocket ? PocketBounds.RADIUS : RADIUS;
            volumeShader.safeGetUniform("Field").set(time, intensity, extraction, radius);
            volumeShader.safeGetUniform("ExtractorMask").set(extractorMask);
            volumeShader.safeGetUniform("NebulaQuality").set(cosmic.nebulaLayers(), cosmic.color());
            applyCosmicEvent(volumeShader, time, cosmic.events());
            volumeShader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
            volumeShader.safeGetUniform("VolumeDiagnostic").set((layers & SAMPLES) != 0 ? 2 : (layers & DENSITY) != 0 ? 1
                    : (layers & TRANSMISSION) != 0 ? 3 : (layers & NEBULA) != 0 ? 4 : 0);
            volumeShader.safeGetUniform("NebulaFocus").set(nebulaFocus.x, nebulaFocus.y, nebulaFocus.z, nebulaFocus.w);
            volumeShader.safeGetUniform("March").set(steps, RADIUS, OrbitalCosmicScene.LAYERS, OrbitalCosmicScene.COLUMNS);
            boolean scaled = detail > 0 && region.area() >= 18_000 && resolveShader != null
                    && (layers & (DENSITY | SAMPLES | TRANSMISSION | NEBULA)) == 0;
            if (scaled) {
                volumeTarget.draw(target, region, volumeShader, resolveShader, clip, inverseClip, radius, pocket,
                        hasSceneDepth);
            } else {
                volumeShader.safeGetUniform("VolumeGrid").set(0f, 0f, 1f, 1f);
                drawFieldQuad(volumeShader, true, pocket || linear);
            }
            StarLifterProfile.draw(profile, 1, 4, 0);
            StarLifterProfile.effectCounts(profile, steps, 0);
        }
    }

    static void drawFieldQuad(ShaderInstance shader, boolean volume) {
        drawFieldQuad(shader, volume, OrbitalHdr.active());
    }

    static void drawFieldQuad(ShaderInstance shader, boolean volume, boolean opticalAlpha) {
        drawFieldQuad(shader, volume, opticalAlpha, false);
    }

    static void replaceFieldQuad(ShaderInstance shader) {
        drawFieldQuad(shader, false, false, true);
    }

    static void drawFieldInstances(ShaderInstance shader,int count) {
        ensureQuad();
        quad.buffer.bind();
        shader.apply();
        try {
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            glDrawArraysInstanced(GL_TRIANGLE_STRIP,0,4,count);
        } finally {
            shader.clear();
            VertexBuffer.unbind();
            additiveBlend();
        }
    }

    private static void drawFieldQuad(ShaderInstance shader, boolean volume, boolean opticalAlpha, boolean replace) {
        ensureQuad();
        quad.buffer.bind();
        shader.apply();
        try {
            if (replace) {
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            } else if (volume) {
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE,
                        GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        opticalAlpha ? GlStateManager.SourceFactor.ONE : GlStateManager.SourceFactor.ZERO,
                        opticalAlpha ? GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA : GlStateManager.DestFactor.ONE);
            } else additiveBlend();
            quad.buffer.draw();
        } finally {
            shader.clear();
            VertexBuffer.unbind();
            additiveBlend();
        }
    }

    record ScreenRegion(int left, int bottom, int right, int top) {
        ScreenRegion intersect(ScreenRegion other) {
            return new ScreenRegion(Math.max(left, other.left), Math.max(bottom, other.bottom),
                    Math.min(right, other.right), Math.min(top, other.top));
        }

        static ScreenRegion project(Matrix4f clip, AABB bounds, RenderTarget target) {
            float minX = 1, minY = 1, maxX = -1, maxY = -1;
            var projected = new Vector4f();
            int width = target.viewWidth, height = target.viewHeight;
            for (int i = 0; i < 8; i++) {
                clip.transform(projected.set((float) ((i & 1) == 0 ? bounds.minX : bounds.maxX),
                        (float) ((i & 2) == 0 ? bounds.minY : bounds.maxY),
                        (float) ((i & 4) == 0 ? bounds.minZ : bounds.maxZ), 1));
                if (projected.w <= .01f) return new ScreenRegion(0, 0, width, height);
                float x = projected.x / projected.w, y = projected.y / projected.w;
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
            }
            return new ScreenRegion(Math.max(0, (int) Math.floor((minX * .5f + .5f) * width) - 3),
                    Math.max(0, (int) Math.floor((minY * .5f + .5f) * height) - 3),
                    Math.min(width, (int) Math.ceil((maxX * .5f + .5f) * width) + 3),
                    Math.min(height, (int) Math.ceil((maxY * .5f + .5f) * height) + 3));
        }

        boolean visible() { return right - left >= 2 && top - bottom >= 2; }
        long area() { return (long) (right - left) * (top - bottom); }

        void configure(RenderTarget target, ShaderInstance shader, Matrix4f clip, Matrix4f inverse) {
            float width = target.viewWidth, height = target.viewHeight;
            shader.safeGetUniform("LocalToClip").set(clip);
            shader.safeGetUniform("ClipToLocal").set(inverse);
            shader.safeGetUniform("ClipRect").set(2 * left / width - 1, 2 * bottom / height - 1,
                    2 * right / width - 1, 2 * top / height - 1);
            shader.safeGetUniform("Viewport").set(width, height);
        }

        boolean sampleDepth(RenderTarget target, ShaderInstance shader, boolean linear, ShaderInstance... additional) {
            if (linear) OrbitalHdr.restoreWorld(target);
            try {
                return StarLifterRefraction.sampleDepthRegion(target, left, bottom, right, top, shader, additional);
            } finally {
                if (linear) GlStateManager._glBindFramebuffer(GL_DRAW_FRAMEBUFFER, OrbitalHdr.target());
            }
        }
    }

    private static void ensureQuad() {
        if (quad != null) return;
        quad = mesh(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION, buffer -> {
            buffer.vertex(0, 0, 0).endVertex();
            buffer.vertex(1, 0, 0).endVertex();
            buffer.vertex(1, 1, 0).endVertex();
            buffer.vertex(0, 1, 0).endVertex();
        });
    }

    private void drawGalaxies(RenderTarget target, Matrix4f pose, Matrix4f projection, float quality, float density,
                              float time, float strength, float pixels, boolean linear, boolean depth, boolean pocket,
                              float lensing, CosmicQuality cosmic) {
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.GalaxyInstances", true)) {
            ensureQuad();
            clip.set(projection).mul(pose);
            galaxyShader.setSampler("GalaxyFrames", orbitTexture);
            galaxyShader.safeGetUniform("GalaxyFocus").set(focusedGalaxy);
            galaxyShader.safeGetUniform("LocalToClip").set(clip);
            galaxyShader.safeGetUniform("ClipToLocal").set(inverseClip.set(clip).invert());
            galaxyShader.safeGetUniform("Viewport").set((float) target.viewWidth, (float) target.viewHeight);
            galaxyShader.safeGetUniform("GalaxyMotion").set(time, strength, pixels, quality);
            galaxyShader.safeGetUniform("LinearTarget").set(linear ? 1 : 0);
            galaxyShader.safeGetUniform("HasSceneDepth").set(depth ? 1 : 0);
            galaxyShader.safeGetUniform("PocketRadius").set(pocket ? PocketBounds.RADIUS : 0);
            galaxyShader.safeGetUniform("LensStrength").set(cosmic.specialPhenomena() ? lensing : 0);
            galaxyShader.safeGetUniform("GalaxyQuality").set(cosmic.galaxyTypes(), cosmic.energeticDetail(),
                    cosmic.specialPhenomena() ? 1f : 0f, cosmic.color());
            applyCosmicEvent(galaxyShader, time, cosmic.events());
            int count = focusedGalaxy >= 0 ? 1 : galaxySelection.count((int) density);
            float cutoff = density == 0 || focusedGalaxy >= 0 ? 0 : galaxySelection.cutoff(density);
            galaxyShader.safeGetUniform("GalaxyCutoff").set(cutoff, galaxySelection.fadeWidth(cutoff));
            if (pocket && focusedGalaxy < 0) {
                orderGalaxies(pose, count);
                galaxyShader.setSampler("GalaxyOrder", galaxyOrderTexture);
            }
            galaxyShader.setSampler("DensityAtlas", densityTexture);
            galaxyShader.safeGetUniform("CosmicField").set(RADIUS, OrbitalCosmicScene.LAYERS,
                    OrbitalCosmicScene.COLUMNS, strength);
            galaxyShader.MODEL_VIEW_MATRIX.set(pose);
            galaxyShader.PROJECTION_MATRIX.set(projection);
            quad.buffer.bind();
            try {
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE,
                        GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
                if (profile == null || pocket) {
                    drawGalaxyBatch(count, 0, pocket);
                    if(pocket&&inspected!=null){
                        inspected.galaxies=count;inspected.focus=focusedGalaxy;inspected.cutoff=cutoff;inspected.fade=galaxySelection.fadeWidth(cutoff);inspected.pixels=pixels;inspected.camera.set(pose);
                        inspected.hosts=0;for(int v=0;v<celestials.count();v++)if(celestials.visible[v].galaxy>=0)inspected.suppressed[inspected.hosts++]=celestials.visible[v].galaxy+1+.5f*celestials.visible[v].opacity;
                    }
                } else {
                    // Time the real fragment LOD paths separately on SHDT sample frames.
                    // Both draws visit the instance vertices, but their fragment sets are disjoint.
                    try (var high = StarLifterProfile.begin("Chaos.Microcosm.ResolvedGalaxies", true)) {
                        drawGalaxyBatch(count, 1, false);
                        StarLifterProfile.draw(high, 1, count * 4, 0);
                    }
                    try (var low = StarLifterProfile.begin("Chaos.Microcosm.OtherGalaxies", true)) {
                        drawGalaxyBatch(count, 2, false);
                        StarLifterProfile.draw(low, 1, count * 4, 0);
                    }
                }
            } finally {
                galaxyShader.clear();
                additiveBlend();
            }
            StarLifterProfile.draw(profile, pocket ? 1 : 2, count * (pocket ? 4 : 8), 0);
            StarLifterProfile.effectCounts(profile, count, 0);
        }
    }

    private void orderGalaxies(Matrix4f pose, int count) {
        float x = pose.m02(), y = pose.m12(), z = pose.m22();
        if (galaxyOrderTexture != 0 && count == lastOrderedCount
                && lastOrderDirection.x * x + lastOrderDirection.y * y + lastOrderDirection.z * z > .99996f) return;
        lastOrderDirection.set(x, y, z);
        lastOrderedCount = count;
        // Center depth is a stable ordering for the broad, translucent ellipsoids.
        // Each fragment still integrates its own ray and dust at native resolution.
        for (int rank = 0; rank < count; rank++) {
            int i = galaxySelection.id(rank);
            Vector3f p = galaxyCenters[i];
            float depth = 64 + p.x * x + p.y * y + p.z * z;
            galaxyOrder[rank] = ((long) Float.floatToRawIntBits(depth) << 32) | i;
        }
        Arrays.sort(galaxyOrder, 0, count);
        try (var memory = MemoryStack.stackPush(); var unpack = new TextureUnpack2D()) {
            var indices = memory.mallocFloat(count);
            for (int i = 0; i < count; i++) indices.put((int) galaxyOrder[i]);
            indices.flip();
            if (galaxyOrderTexture == 0) {
                galaxyOrderTexture = GlStateManager._genTexture();
                texture(galaxyOrderTexture, GL_NEAREST);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_R32F, galaxyCount, 1, 0, GL_RED, GL_FLOAT, (ByteBuffer) null);
            } else {
                RenderSystem.bindTexture(galaxyOrderTexture);
            }
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, count, 1, GL_RED, GL_FLOAT, indices);
        }
    }

    private static void drawGalaxyBatch(int count, int lodPass, boolean pocket) {
        galaxyShader.safeGetUniform("LodPass").set(lodPass);
        galaxyShader.apply();
        if (pocket) RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, count);
    }

    private static void additiveBlend() {
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
    }

    private void drawPoints(String stage, Points points, Matrix4f view, Matrix4f projection, float tier,
                            float time, float strength, float pixels) {
        int count = points.counts[(int) Math.ceil(tier)];
        if (count == 0) return;
        try (var profile = StarLifterProfile.begin(stage, true)) {
            starShader.safeGetUniform("Motion").set(time, strength, pixels, RADIUS);
            starShader.safeGetUniform("DetailTier").set(tier);
            starShader.safeGetUniform("GalaxyFocus").set(focusedGalaxy);
            starShader.MODEL_VIEW_MATRIX.set(view);
            starShader.PROJECTION_MATRIX.set(projection);
            points.mesh.buffer.bind();
            starShader.apply();
            try {
                glDrawArrays(GL_POINTS, 0, count);
            } finally {
                starShader.clear();
            }
            StarLifterProfile.draw(profile, 1, count, 0);
            StarLifterProfile.effectCounts(profile, 0, count);
        }
    }

    private static Points uploadPoints(OrbitalCosmicScene.Point[] points, java.util.Map<Vector3f, Integer> resolvedIds) {
        int[] counts = new int[5];
        var mesh = mesh(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR_TEX, buffer -> {
            for (var point : points) {
                int color = point.color();
                var p = point.position();
                int id = resolvedIds == null ? 0 : resolvedIds.getOrDefault(p, 0);
                buffer.vertex(p.x, p.y, p.z)
                        .color(color >> 16 & 255, color >> 8 & 255, color & 255, (int) (point.opacity() * 255))
                        .uv(point.galaxy() + 1 + (point.tier() + (point.clustered() ? 8 : 0)) / 16f + id / 512f,
                                point.size()).endVertex();
                for (int tier = point.tier(); tier < counts.length; tier++) counts[tier]++;
            }
        });
        return new Points(mesh, counts);
    }

    void useMatter(boolean companions) {
        var matter = companions ? fullMatter : primaryMatter;
        if (matter == activeMatter) return;
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.VolumeUpload", false)) {
            activeMatter = null;
            int side = OrbitalCosmicScene.LAYERS, columns = OrbitalCosmicScene.COLUMNS;
            densityTexture = uploadAtlas(densityTexture, matter.density(), side, columns, GL_RGBA8, GL_RGBA, GL_LINEAR);
            nebulaTexture = uploadAtlas(nebulaTexture, matter.emission(), side, columns, GL_RGBA8, GL_RGBA, GL_LINEAR);
            occupiedTexture = uploadAtlas(occupiedTexture, matter.occupied(), OrbitalCosmicScene.BRICKS,
                    OrbitalCosmicScene.BRICK_COLUMNS, GL_R8, GL_RED, GL_NEAREST);
            activeMatter = matter;
            StarLifterProfile.draw(profile, 0, 0, matter.density().length + matter.emission().length + matter.occupied().length);
        }
    }

    private static int uploadAtlas(int tex, byte[] data, int side, int columns, int format, int transfer, int filter) {
        boolean allocate = tex == 0;
        var image = MemoryUtil.memAlloc(data.length);
        int width = side * columns, height = side * side / columns;
        try (var ignored = new TextureUnpack2D()) {
            image.put(data).flip();
            if (allocate) {
                tex = GlStateManager._genTexture();
                texture(tex, filter);
                glTexImage2D(GL_TEXTURE_2D, 0, format, width, height, 0, transfer, GL_UNSIGNED_BYTE, image);
            } else {
                RenderSystem.bindTexture(tex);
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, width, height, transfer, GL_UNSIGNED_BYTE, image);
            }
        } catch (RuntimeException | Error failure) {
            if (allocate && tex != 0) GlStateManager._deleteTexture(tex);
            throw failure;
        } finally {
            MemoryUtil.memFree(image);
        }
        return tex;
    }

    private static int uploadOrbits(OrbitalCosmicScene scene, OrbitalGalaxySelection selection) {
        int tex = 0;
        var frames = MemoryUtil.memAllocFloat(scene.galaxies.size() * 7 * 4);
        try (var ignored = new TextureUnpack2D()) {
            for (var galaxy : scene.galaxies) {
                var p = galaxy.center();
                frames.put(p.x).put(p.y).put(p.z).put(galaxy.radius());
            }
            for (var galaxy : scene.galaxies) {
                var axis = galaxy.axis();
                frames.put(axis.x).put(axis.y).put(axis.z).put(galaxy.angularSpeed());
            }
            var axis = new Vector3f();
            for (int i = 0; i < scene.galaxies.size(); i++) {
                var galaxy = scene.galaxies.get(i);
                galaxy.orientation().transform(axis.set(1, 0, 0));
                frames.put(axis.x).put(axis.y).put(axis.z).put(selection.rank(i));
            }
            for (var galaxy : scene.galaxies) {
                galaxy.orientation().transform(axis.set(0, 0, 1));
                frames.put(axis.x).put(axis.y).put(axis.z).put(0);
            }
            for (var galaxy : scene.galaxies) {
                frames.put(galaxy.type().shaderId).put(galaxy.thickness()).put(galaxy.arms()).put(galaxy.winding());
            }
            int index = 0;
            for (var galaxy : scene.galaxies) {
                frames.put(galaxy.angularSpeed()).put(galaxy.dust()).put(galaxy.disturbance())
                        .put((index++ * 2.399963f) % ((float) Math.PI * 2));
            }
            for (var galaxy : scene.galaxies) {
                int tint = galaxy.color();
                frames.put(linear(tint >> 16 & 255)).put(linear(tint >> 8 & 255)).put(linear(tint & 255))
                        .put(galaxy.luminosity());
            }
            frames.flip();
            tex = GlStateManager._genTexture();
            texture(tex, GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32F, scene.galaxies.size(), 7, 0, GL_RGBA, GL_FLOAT, frames);
        } catch (RuntimeException | Error failure) {
            if (tex != 0) GlStateManager._deleteTexture(tex);
            throw failure;
        } finally {
            MemoryUtil.memFree(frames);
        }
        return tex;
    }

    private static float linear(int channel) {
        float value = channel / 255f;
        return value <= .04045f ? value / 12.92f : (float) Math.pow((value + .055f) / 1.055f, 2.4);
    }

    private static void texture(int name, int filter) {
        RenderSystem.bindTexture(name);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    private static Mesh mesh(VertexFormat.Mode mode, VertexFormat format, Consumer<BufferBuilder> emit) {
        UPLOAD.begin(mode, format);
        emit.accept(UPLOAD);
        var data = UPLOAD.end();
        int count = data.drawState().vertexCount();
        return new Mesh(OrbitalMeshUpload.upload(data), count);
    }

    private record Mesh(VertexBuffer buffer, int count) implements AutoCloseable {
        void draw(Matrix4f pose, Matrix4f projection, ShaderInstance shader) {
            buffer.bind();
            buffer.drawWithShader(pose, projection, shader);
        }

        @Override public void close() { buffer.close(); }
    }

    private record Points(Mesh mesh, int[] counts) {}

    @Override
    public void close() {
        if (pending != null) pending.cancel(false);
        pending = null;
        releaseUploaded();
    }

    private void releaseUploaded() {
        try (var profile = StarLifterProfile.begin("Chaos.Microcosm.ResourceRelease", false)) {
            if (stars != null) stars.mesh.close();
            if (web != null) web.mesh.close();
            if (background != null) background.mesh.close();
            if (densityTexture != 0) GlStateManager._deleteTexture(densityTexture);
            if (nebulaTexture != 0) GlStateManager._deleteTexture(nebulaTexture);
            if (occupiedTexture != 0) GlStateManager._deleteTexture(occupiedTexture);
            if (orbitTexture != 0) GlStateManager._deleteTexture(orbitTexture);
            if (galaxyOrderTexture != 0) GlStateManager._deleteTexture(galaxyOrderTexture);
            stars = web = background = null;
            densityTexture = nebulaTexture = occupiedTexture = orbitTexture = galaxyOrderTexture = 0;
            galaxySelection = null;
            celestials = null;
            primaryClouds = 0;
            galaxyCenters = null;terminalGalaxies=List.of();
            galaxyOrder = null;
            events = null;
            if(genesisRenderer!=null) genesisRenderer.close();
            genesisRenderer=null;
            genesis=null;
            gravityWell = null;
            fullMatter = primaryMatter = activeMatter = null;
        }
    }
}
