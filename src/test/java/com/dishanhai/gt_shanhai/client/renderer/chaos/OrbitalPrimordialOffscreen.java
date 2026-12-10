package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.CosmicQuality;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

import static org.lwjgl.opengl.GL33C.*;
import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalCelestialOffscreen.*;

/** Isolated production optical pass over a known star field. No world or simulated machine is loaded. */
final class OrbitalPrimordialOffscreen {
    private static final float DOMAIN = OrbitalCosmicScene.RADIUS;
    private record Camera(String name, Vector3f eye, Vector3f target, float fov) {}

    private OrbitalPrimordialOffscreen() {}

    static void run(Path output, ShaderInstance shader, int width, int height, long seed, String mode,
                    boolean captureRelease) throws Exception {
        var core = OrbitalPrimordialCore.fromSeed(seed, DOMAIN);
        var axis = new Vector3f(core.axisX(), core.axisY(), core.axisZ());
        var side = new Vector3f(axis).cross(0, 0, 1).normalize();
        var front = new Vector3f(side).cross(axis).normalize();
        float r = core.radius();
        Camera[] views = {
                new Camera("front", new Vector3f(front).mul(12*r).fma(4*r, axis), new Vector3f(), 54),
                new Camera("side", new Vector3f(side).mul(13*r), new Vector3f(), 54),
                new Camera("near", new Vector3f(front).mul(5.25f*r).fma(1.9f*r, axis), new Vector3f(), 51),
                new Camera("horizon", new Vector3f(front).mul(2.8f*r).fma(.62f*r, axis), new Vector3f(axis).mul(.15f*r), 46),
                new Camera("jets", new Vector3f(side).mul(7.6f*r).fma(2.6f*r, axis), new Vector3f(axis).mul(2.65f*r), 46),
                new Camera("lens", new Vector3f(front).mul(7.6f*r).fma(1.7f*r, axis), new Vector3f(), 54),
                new Camera("galaxy-lens", new Vector3f(front).mul(7.6f*r).fma(1.7f*r, axis), new Vector3f(), 54),
                new Camera("pole", new Vector3f(axis).mul(12*r).fma(.8f*r, side), new Vector3f(), 48)
        };
        var scene = new TextureTarget(width, height, true, false);
        var target = new TextureTarget(width, height, true, false);
        FloatBuffer pixels = MemoryUtil.memAllocFloat(width * height * 4);
        try (var timings = Files.newBufferedWriter(output.resolve("gpu.csv"));
             var cameras = Files.newBufferedWriter(output.resolve("views.tsv"))) {
            linear(scene); linear(target);
            timings.write("view,frame,gpu_ns\n");
            cameras.write("view\tseed\teye_x\teye_y\teye_z\tlook_x\tlook_y\tlook_z\tfov\tradius\tsteps\tseconds\n");
            int steps = mode.equals("ldr") ? 42 : 80;
            for (var camera : views) {
                var view = new Matrix4f().lookAt(camera.eye(), camera.target(), new Vector3f(0, 1, 0));
                var projection = new Matrix4f().perspective((float) Math.toRadians(camera.fov()), width / (float) height, .05f, 600);
                var clip = new Matrix4f(projection).mul(view);
                var region = new OrbitalUniverse.ScreenRegion(0, 0, width, height);
                var sampling = new OrbitalCelestialFrame.Sampling(2, 2, 2, 0, 2, 2, false);
                var frame = new OrbitalCelestialFrame(seed, target, view, projection, clip, new Matrix4f(clip).invert(), region,
                        DOMAIN, 4.25f, 1, 0, 0, true, CosmicQuality.DEFAULT, sampling);
                var eye = camera.eye(); var look = camera.target();
                cameras.write(String.format(Locale.ROOT, "%s\t%d\t%.8f\t%.8f\t%.8f\t%.8f\t%.8f\t%.8f\t%.3f\t%.8f\t%d\t%.3f%n",
                        camera.name(), seed, eye.x, eye.y, eye.z, look.x, look.y, look.z, camera.fov(), r, steps, frame.seconds()));
                boolean chart = camera.name().equals("lens");
                boolean galaxy = camera.name().equals("galaxy-lens");
                background(scene, frame, pixels, chart, galaxy);
                if (galaxy) save(output.resolve("galaxy-reference.png"), width, height, read(scene, pixels));
                for (int i = -4; i < 18; i++) {
                    long ns = render(shader, frame, core, scene, steps, 1);
                    if (i >= 0) timings.write(camera.name() + "," + i + "," + ns + "\n");
                }
                int[] reference = read(target, pixels);
                save(output.resolve(camera.name() + ".png"), width, height, reference);
                if (chart || galaxy) {
                    render(shader, frame, core, scene, steps, 0);
                    int[] plain = read(target, pixels);
                    save(output.resolve(camera.name() + "-disabled.png"), width, height, plain);
                    int changed = 0;
                    for (int i = 0; i < plain.length; i++) {
                        int before = plain[i], after = reference[i];
                        int delta = Math.max(Math.abs((before >> 16) - (after >> 16)), Math.max(
                                Math.abs(((before >> 8) & 255) - ((after >> 8) & 255)),
                                Math.abs((before & 255) - (after & 255))));
                        if (delta >= 3) changed++;
                    }
                    if (changed < width * height / 600) throw new AssertionError("Unresolved optical deflection: " + changed);
                    System.out.println("LENS CONTROL " + camera.name() + " " + changed + " pixels with channel delta >= 3");
                    if (chart) foreground(shader, frame, core, scene, steps, pixels);
                }
                if (camera.name().equals("front") || camera.name().equals("near") || camera.name().equals("jets")) {
                    motion(output.resolve(camera.name() + "-motion"), shader, frame, core, scene, steps, pixels);
                }
                if (captureRelease && camera.name().equals("front")) {
                    release(output, shader, frame, core, scene, steps, pixels);
                }
            }
        } finally {
            MemoryUtil.memFree(pixels);
            target.destroyBuffers();
            scene.destroyBuffers();
        }
        System.out.printf(Locale.ROOT, "PRIMORDIAL ISOLATION %s, %dx%d, seed %d, radius %.8f%n", mode, width, height, seed, r);
    }

    private static void release(Path output, ShaderInstance shader, OrbitalCelestialFrame f, OrbitalPrimordialCore core,
                                TextureTarget scene, int steps, FloatBuffer pixels) throws Exception {
        var network = new OrbitalGenesisNetwork(new OrbitalCosmicScene(f.seed()), core);
        float period = OrbitalGenesisNetwork.period(network.phase);
        double seedTurn = network.phase / (2 * Math.PI);
        try (var report = Files.newBufferedWriter(output.resolve("release.tsv"))) {
            report.write("distance_in_core_radii\ttime_seconds\tdistance_blocks\tchanged_pixels\n");
            for (float radius : new float[]{1.45f, 2.25f, 3.7f, 5.1f}) {
                float distance = radius * core.radius();
                float time = (float) (period * (1 - seedTurn) + (distance + 1.2f) / 1.38f);
                float observed = OrbitalGenesisNetwork.waveDistance(time, network.phase);
                if (Math.abs(distance - observed) > .002f) throw new AssertionError("Release clock drifted from the network");
                var without = new OrbitalCelestialFrame(f.seed(), f.target(), f.localToView(), f.projection(), f.localToClip(),
                        f.clipToLocal(), f.region(), f.radius(), time, f.intensity(), f.extraction(), f.extractorMask(),
                        f.sceneDepth(), f.quality(), f.sampling());
                var with = new OrbitalCelestialFrame(f.seed(), f.target(), f.localToView(), f.projection(), f.localToClip(),
                        f.clipToLocal(), f.region(), f.radius(), time, f.intensity(), f.extraction(), f.extractorMask(),
                        f.sceneDepth(), f.quality(), f.sampling(), network);
                render(shader, without, core, scene, steps, 1);
                int[] control = read((TextureTarget) f.target(), pixels);
                render(shader, with, core, scene, steps, 1);
                int[] image = read((TextureTarget) f.target(), pixels);
                int changed = 0;
                for (int i = 0; i < image.length; i++) if (image[i] != control[i]) changed++;
                if (changed < 20) throw new AssertionError("The propagating release did not affect the image at radius " + radius);
                String name = String.format(Locale.ROOT, "release-%.2f", radius);
                save(output.resolve(name + ".png"), scene.width, scene.height, image);
                save(output.resolve(name + "-control.png"), scene.width, scene.height, control);
                report.write(String.format(Locale.ROOT, "%.2f\t%.6f\t%.6f\t%d%n", radius, time, observed, changed));
            }
        }
    }

    static long render(ShaderInstance shader, OrbitalCelestialFrame frame, OrbitalPrimordialCore core,
                               TextureTarget scene, int samples, float lens) {
        var dest = frame.target();
        glBindFramebuffer(GL_READ_FRAMEBUFFER, scene.frameBufferId);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, dest.frameBufferId);
        glBlitFramebuffer(0,0,scene.width,scene.height,0,0,scene.width,scene.height,GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT,GL_NEAREST);
        dest.bindWrite(true);
        RenderSystem.enableDepthTest(); RenderSystem.depthFunc(GL_LEQUAL); RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        shader.setSampler("SceneDepth", scene.getDepthTextureId());
        shader.safeGetUniform("CopyRect").set(0f, 0f, (float) scene.width, (float) scene.height);
        shader.safeGetUniform("CopyUv").set(1f, 1f);
        int query = glGenQueries();
        try {
            glBeginQuery(GL_TIME_ELAPSED, query);
            OrbitalPrimordialRenderer.draw(shader, frame, core, OrbitalPrimordialRenderer.area(frame, core),
                    OrbitalPrimordialRenderer.lensArea(frame,core), scene.getColorTextureId(), lens, samples, OrbitalUniverse.VOLUME_TARGET);
            glEndQuery(GL_TIME_ELAPSED);
            return glGetQueryObjectui64(query, GL_QUERY_RESULT);
        } finally {
            glDeleteQueries(query);
            RenderSystem.depthMask(true);
        }
    }

    private static void foreground(ShaderInstance shader, OrbitalCelestialFrame frame, OrbitalPrimordialCore core,
                                   TextureTarget scene, int steps, FloatBuffer pixels) {
        int w=scene.width, h=scene.height;
        scene.bindWrite(true);
        RenderSystem.enableScissor(w/3,h/3,w/3,h/3);
        glClearColor(.026f,.051f,.085f,1); glClearDepth(.20); RenderSystem.depthMask(true);
        glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
        RenderSystem.disableScissor(); glClearDepth(1);
        int[] source = read(scene,pixels);
        render(shader,frame,core,scene,steps,1);
        int[] result = read((TextureTarget) frame.target(),pixels);
        for(int y=h/3+2;y<2*h/3-3;y++) for(int x=w/3+2;x<2*w/3-3;x++) {
            if(source[y*w+x]!=result[y*w+x]) throw new AssertionError("Foreground color changed");
        }
        System.out.println("INDEPENDENT FOREGROUND preserved");
    }

    private static void motion(Path output, ShaderInstance shader, OrbitalCelestialFrame f, OrbitalPrimordialCore core,
                               TextureTarget scene, int steps, FloatBuffer pixels) throws Exception {
        Files.createDirectories(output);
        int[] first = null;
        for (int i=0; i<48; i++) {
            var frame = new OrbitalCelestialFrame(f.seed(), f.target(), f.localToView(), f.projection(), f.localToClip(), f.clipToLocal(),
                    f.region(), f.radius(), f.seconds()+i/16f, f.intensity(), f.extraction(), f.extractorMask(), f.sceneDepth(), f.quality(), f.sampling());
            render(shader,frame,core,scene,steps,1);
            int[] image=read((TextureTarget)frame.target(),pixels);
            if(i==0) first=image;
            if(i==47 && Arrays.equals(first,image)) throw new AssertionError("Static radiation flow");
            save(output.resolve(String.format(Locale.ROOT,"%03d.png",i)),scene.width,scene.height,image);
        }
    }
}
