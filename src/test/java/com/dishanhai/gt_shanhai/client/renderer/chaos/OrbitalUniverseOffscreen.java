// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.datafixers.util.Pair;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL33.*;
import static com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalInstallationEffects.Pass.*;

/** Optional driver check. Run from the project root with the Forge client classpath and LWJGL natives. */
public final class OrbitalUniverseOffscreen {
    private static final int WIDTH = 800, HEIGHT = 600;
    private static final long SEED = 439661L;
    private static boolean hdr = true, bloomPreview, isolatedGalaxy;

    public static void main(String[] args) throws Exception {
        Path output = args.length == 0 ? Path.of("build/chaos-universe-probe/frames") : Path.of(args[0]);
        String mode = args.length < 2 ? "hdr" : args[1];
        if (!Set.of("ldr", "hdr", "bloom", "loading-texture").contains(mode)) {
            throw new IllegalArgumentException("Unknown mode " + mode);
        }
        hdr = !mode.equals("ldr");
        bloomPreview = mode.equals("bloom");
        Path resourceRoot = args.length < 3 ? Path.of("src/main/resources") : Path.of(args[2]);
        Files.createDirectories(output);
        if (!glfwInit()) throw new AssertionError("GLFW initialization failed");
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            long window = glfwCreateWindow(WIDTH, HEIGHT, "Chaos Computation offscreen", 0, 0);
            if (window == 0) throw new AssertionError("OpenGL context creation failed");
            try {
                glfwMakeContextCurrent(window);
                GL.createCapabilities();
                RenderSystem.initRenderThread();
                System.out.println(glGetString(GL_RENDERER) + " / " + glGetString(GL_VERSION));
                checkLoadingTextureUpload();
                if (mode.equals("loading-texture")) return;
                System.out.println("MODE " + mode);
                render(output, resourceRoot, args.length < 4 ? "field" : args[3]);
            } finally {
                glfwDestroyWindow(window);
            }
        } finally {
            glfwTerminate();
        }
    }

    private static void checkLoadingTextureUpload() throws Exception {
        var factory = Class.forName("com.dishanhai.gt_shanhai.client.loading.GenesisPass")
                .getDeclaredMethod("uploadFireField", byte[].class);
        factory.setAccessible(true);
        int planeComponents = 1280 * 720 * 4;
        var records = ByteBuffer.allocate(planeComponents * 3);
        records.putInt(0, 0x315A7BC8).putInt(planeComponents * 2, 0x1A79CDFF);
        int buffer = glGenBuffers();
        int texture = 0;
        var readback = MemoryUtil.memAlloc(planeComponents * 3);
        try {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, buffer);
            glBufferData(GL_PIXEL_UNPACK_BUFFER, 32, GL_STATIC_DRAW);
            glPixelStorei(GL_UNPACK_ROW_LENGTH, 127);
            glPixelStorei(GL_UNPACK_SKIP_PIXELS, 3);
            glPixelStorei(GL_UNPACK_SKIP_ROWS, 5);
            glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, 777);
            glPixelStorei(GL_UNPACK_SKIP_IMAGES, 2);
            texture = (int) factory.invoke(null, records.array());
            if (glGetError() != GL_NO_ERROR || glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING) != buffer
                    || glGetInteger(GL_UNPACK_ROW_LENGTH) != 127 || glGetInteger(GL_UNPACK_SKIP_PIXELS) != 3
                    || glGetInteger(GL_UNPACK_SKIP_ROWS) != 5
                    || glGetInteger(GL_UNPACK_IMAGE_HEIGHT) != 777 || glGetInteger(GL_UNPACK_SKIP_IMAGES) != 2) {
                throw new AssertionError("Genesis upload failed or changed the caller's pixel unpack state");
            }
            glGetTexImage(GL_TEXTURE_2D_ARRAY, 0, GL_RGBA, GL_UNSIGNED_BYTE, readback);
            if (readback.order(ByteOrder.BIG_ENDIAN).getInt(0) != 0x315A7BC8
                    || readback.getInt(planeComponents * 2) != 0x1A79CDFF) {
                throw new AssertionError("Genesis upload read the wrong start of the emblem field");
            }
            System.out.println("GPU TEXTURE UPLOAD PASSED: non-default pixel strides, skips and unpack buffer restored");
        } finally {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            glPixelStorei(GL_UNPACK_ROW_LENGTH, 0);
            glPixelStorei(GL_UNPACK_SKIP_PIXELS, 0);
            glPixelStorei(GL_UNPACK_SKIP_ROWS, 0);
            glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, 0);
            glPixelStorei(GL_UNPACK_SKIP_IMAGES, 0);
            glDeleteBuffers(buffer);
            glDeleteTextures(texture);
            MemoryUtil.memFree(readback);
        }
    }

    private static void render(Path output, Path resourceRoot, String stage) throws Exception {
        var shaders = new ArrayList<Pair<ShaderInstance, Consumer<ShaderInstance>>>();
        try (var pack = new PathPackResources("chaos-test", resourceRoot, false)) {
            net.minecraft.server.packs.resources.ResourceProvider resources = id -> Optional.ofNullable(
                    pack.getResource(PackType.CLIENT_RESOURCES, id)).map(source -> new Resource(pack, () -> {
                        if (!id.getPath().endsWith(".fsh") && !id.getPath().endsWith(".vsh")) return source.get();
                        // A plain JVM has no Forge registry loader. Expand the
                        // local includes before passing the source to ShaderInstance.
                        try (var input = source.get()) {
                            String shader = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                            for (String include : new String[]{"chaos_color.glsl", "chaos_orbit.glsl", "chaos_pocket_ray.glsl"}) {
                                String line = "#moj_import <gt_shanhai:" + include + ">";
                                if (shader.contains(line)) {
                                    var file = resourceRoot.resolve("assets/gt_shanhai/shaders/include").resolve(include);
                                    shader = shader.replace(line, Files.readString(file));
                                }
                            }
                            return new ByteArrayInputStream(shader.getBytes(StandardCharsets.UTF_8));
                        }
                    }));
            var event = new RegisterShadersEvent(resources, shaders);
            OrbitalUniverse.registerShaders(event);
            var light = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_light"),
                    DefaultVertexFormat.POSITION_COLOR);
            event.registerShader(light, shader -> {});
            event.registerShader(new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_ring"),
                    DefaultVertexFormat.POSITION_TEX), OrbitalRingMesh::shader);
            int expected = Files.exists(resourceRoot.resolve("assets/gt_shanhai/shaders/core/chaos_volume_resolve.fsh")) ? 9 : 8;
            if (Files.exists(resourceRoot.resolve("assets/gt_shanhai/shaders/core/chaos_pocket.fsh"))) expected++;
            if (shaders.size() != expected) throw new AssertionError("Expected " + expected + " Chaos Computation shader programs");
            shaders.forEach(entry -> entry.getSecond().accept(entry.getFirst()));
            var target = new TextureTarget(WIDTH, HEIGHT, true, false);
            try (var universe = new OrbitalUniverse(SEED)) {
                switch (stage) {
                    case "single" -> single(output, target, universe);
                    case "device" -> installation(output, target, universe, light, true);
                    case "glow" -> inspectGlow(output, target, universe);
                    case "perf" -> profileInstallation(target, universe, light);
                    case "pocket" -> pocket(output, target, universe);
                    case "field" -> {
                        inspect(output, target, universe);
                        installation(output, target, universe, light, false);
                    }
                    default -> throw new IllegalArgumentException("Unknown stage " + stage);
                }
            } finally {
                OrbitalRingMesh.close();
                OrbitalUniverse.clearShared();
                target.destroyBuffers();
            }
        } finally {
            shaders.forEach(entry -> entry.getFirst().close());
        }
    }

    private static void pocket(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        // This driver also compiles against the frozen V4/V5 sources.
        var draw = OrbitalUniverse.class.getDeclaredMethod("drawPocket", RenderTarget.class, Matrix4f.class,
                int.class, float.class, float.class, float.class, float.class, int.class, boolean.class, boolean.class);
        var projection = new Matrix4f().perspective((float) Math.toRadians(63), WIDTH / (float) HEIGHT, .1f, 700);
        var external = new Matrix4f().translation(0, 0, -70);
        long deadline = System.nanoTime() + 10_000_000_000L;
        while (!universe.uploaded() && System.nanoTime() < deadline) {
            prepareTarget(target, projection, false, true);
            draw.invoke(universe, target, external, 1, 0f, .91f, .9f, .66f, 0x3f, true, false);
            if (!universe.uploaded()) Thread.sleep(10);
        }
        if (!universe.uploaded()) throw new AssertionError("The V5 galaxy scene did not upload");
        int[] day = read();
        prepareTarget(target, projection, false, false);
        draw.invoke(universe, target, external, 1, 0f, .91f, .9f, .66f, 0x3f, true, false);
        int[] night = read();
        int x = WIDTH / 2, y = HEIGHT / 2;
        int center = y * WIDTH + x;
        if (day[center] != night[center] || day[0] == night[0])
            throw new AssertionError("The host color changed a complete domain ray or the pass extended past its boundary");
        save(output, "pocket-day.png", day);
        save(output, "pocket-night.png", night);

        prepareTarget(target, projection, true, true);
        int shield = y * WIDTH + WIDTH * 5 / 12, shieldColor = read()[shield];
        draw.invoke(universe, target, external, 1, 0f, .91f, .9f, .66f, 0x3f, true, false);
        if (read()[shield] != shieldColor) throw new AssertionError("Foreground depth was overwritten");
        prepareTarget(target, projection, true, true);
        draw.invoke(universe, target, external, 4, 0f, .91f, .9f, .66f, 0x3f, false, false);
        int[] proxy = read();
        if (proxy[shield] != shieldColor || proxy[center + 20] == proxy[0])
            throw new AssertionError("The compatibility proxy lost its sky or ignored hardware depth");
        save(output, "pocket-depth-proxy.png", proxy);

        prepareTarget(target, projection, false, true);
        draw.invoke(universe, target, new Matrix4f().translation(0, 0, -8), 1, 0f, .91f, .9f, .66f, 0x3f, true, false);
        int[] inside = read();
        if (inside[center] == day[0]) throw new AssertionError("The inside ray lost the deep-space background");
        save(output, "pocket-inside.png", inside);
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("OpenGL rejected a pocket-universe pass");
        System.out.println("POCKET PASSED: day/night isolation, miss, foreground depth, inner view and depth-tested proxy");
    }

    private static void single(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        var featured = new OrbitalCosmicScene(SEED).galaxies.getFirst();
        isolatedGalaxy = true;
        universe.focusGalaxy(0);
        var face = galaxyCamera(featured, 0, 3.6f, 0, 0);
        var layers = OrbitalUniverse.GALAXIES | OrbitalUniverse.STARS;
        for (int i = 0; !universe.uploaded() && i < 240; i++) {
            draw(universe, target, face, 36, 0, 0, false, false, 0x3f, layers, false, null);
            Thread.sleep(16);
        }
        if (!universe.uploaded()) throw new AssertionError("Single galaxy did not upload");
        try (var cameras = Files.newBufferedWriter(output.resolve("cameras.csv"))) {
            cameras.write("shot,tilt_deg,distance_r,target_x_r,target_z_r,fov_deg,detail,time\n");
            // Offsets are in the galaxy's disk basis. All versions use the same anchor and frame.
            float[][] shots = {{0,3.6f,0,0}, {48,3.6f,0,0}, {90,3.6f,0,0},
                    {18,1.38f,0,0}, {21,1.35f,.45f,.24f}, {72,1.42f,.27f,.13f},
                    {34,9f,0,0}, {34,3.0f,0,0}};
            String[] names = {"01-front","02-oblique","03-side","04-nucleus","05-arm","06-dust","07-far","08-near"};
            for (int i = 0; i < shots.length; i++) {
                var p = shots[i];
                var cam = galaxyCamera(featured,p[0],p[1],p[2],p[3]);
                draw(universe, target, cam, 36, 0, 0, false, false, 0x3f, layers, false,
                        hdr && !bloomPreview && i == 0 ? output.resolve("linear") : null);
                var pixels = read();
                if (Arrays.stream(pixels).filter(v -> (v & 255) > 38).count() < 12)
                    throw new AssertionError("Missing galaxy in " + names[i]);
                save(output, names[i] + ".png", pixels);
                cameras.write(String.format(java.util.Locale.ROOT, "%s,%f,%f,%f,%f,36,0,0%n", names[i],p[0],p[1],p[2],p[3]));
            }
        }
        for (int q = 0; q < 5; q++) {
            draw(universe, target, face, 36, q, 0, false, false, 0x3f, layers, false, null);
            Thread.sleep(245);
            draw(universe, target, face, 36, q, 0, false, false, 0x3f, layers, false, null);
            save(output, "quality-" + q + ".png", read());
        }
        draw(universe, target, face, 36, 0, 0, false, false, 0x3f, layers, false, null);
        Thread.sleep(245);
        var tilt = Files.createDirectories(output.resolve("tilt"));
        for (int i = 0; i < 25; i++) {
            var cam = galaxyCamera(featured, i * 90f / 24, 3.6f, 0, 0);
            draw(universe, target, cam, 36, 0, i / 12f, false, false, 0x3f, layers, false, null);
            save(tilt, String.format(java.util.Locale.ROOT, "%02d.png", i), read());
        }
        universe.focusGalaxy(-1);
        isolatedGalaxy = false;
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("Single galaxy GL error");
        System.out.printf("SINGLE PASSED center=%s axis=%s orientation=%s radius=%f%n",
                featured.center(), featured.axis(), featured.orientation(), featured.radius());
    }

    private static Matrix4f galaxyCamera(OrbitalCosmicScene.Galaxy galaxy, float angle, float distance,
                                         float x, float z) {
        var tangent = galaxy.orientation().transform(new org.joml.Vector3f(1, 0, 0));
        var up = galaxy.orientation().transform(new org.joml.Vector3f(0, 0, 1));
        var center = new org.joml.Vector3f(galaxy.center()).fma(x * galaxy.radius(), tangent)
                .fma(z * galaxy.radius(), up);
        var eye = new org.joml.Vector3f(center)
                .fma(distance * galaxy.radius() * (float) Math.cos(Math.toRadians(angle)), galaxy.axis())
                .fma(distance * galaxy.radius() * (float) Math.sin(Math.toRadians(angle)), tangent);
        return new Matrix4f().lookAt(eye, center, up);
    }

    private static void inspect(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        var frontal = new Matrix4f().lookAt(0, 0, 64, 0, 0, 0, 0, 1, 0);
        var oblique = new Matrix4f().lookAt(51, 23, 24, 0, 0, 0, 0, 1, 0);
        var polar = new Matrix4f().lookAt(0, 53, 0, 0, 0, 0, 0, 0, -1);
        var side = new Matrix4f().lookAt(64, 0, 0, 0, 0, 0, 0, 1, 0);
        var inside = new Matrix4f().lookAt(0, 0, 9, 0, 0, 0, 0, 1, 0);
        int[] front = new int[0];
        for (int attempt = 0; attempt < 180; attempt++) {
            draw(universe, target, frontal, 63, 0, 0, false);
            if (universe.uploaded()) {
                front = read();
                break;
            }
            Thread.sleep(16);
        }
        if (Arrays.stream(front).filter(pixel -> (pixel & 255) > (hdr ? 90 : 42)).count() < 30) {
            throw new AssertionError("The generated galaxy layer did not become visible");
        }
        save(output, "01-front.png", front);
        draw(universe, target, frontal, 63, 0, 0, false);
        if (!Arrays.equals(front, read())) throw new AssertionError("A repeated frame changed");
        draw(universe, target, frontal, 63, 0, 18_000f, false);
        if (!Arrays.equals(front, read())) throw new AssertionError("The animation clock wrap changed the phase");
        draw(universe, target, frontal, 63, 0, 0, false, false, 0x1f);
        int[] offline = read();
        if (Arrays.equals(front, offline)) throw new AssertionError("The +Z extractor did not stop perturbing the boundary");
        save(output, "08-plus-z-offline.png", offline);
        draw(universe, target, oblique, 50, 0, 18, false);
        save(output, "02-oblique.png", read());
        draw(universe, target, polar, 42, 0, 20, false);
        save(output, "03-polar.png", read());
        draw(universe, target, side, 63, 0, 0, false);
        save(output, "03-side.png", read());
        draw(universe, target, inside, 103, 0, 22, false);
        save(output, "04-inside-wide.png", read());
        draw(universe, target, frontal, 63, 3, 16, false);
        Thread.sleep(245);
        draw(universe, target, frontal, 63, 3, 16, false);
        save(output, "05-low.png", read());
        save(output, "09-low.png", read());
        draw(universe, target, frontal, 63, 0, 16, false);
        Thread.sleep(245);
        draw(universe, target, frontal, 63, 0, 16, true);
        int[] blocked = read();
        save(output, "06-depth-occluded.png", blocked);
        verifyOccluder(blocked);
        draw(universe, target, frontal, 63, 2, 16, true);
        verifyOccluder(read());
        save(output, "debug-depth-occluded-medium.png", read());
        draw(universe, target, oblique, 60, 0, 18, false, true);
        Thread.sleep(245);
        draw(universe, target, oblique, 60, 0, 18, false, true);
        save(output, "07-daylight.png", read());
        if (hdr && !bloomPreview) {
            draw(universe, target, frontal, 63, 0, 0, false, false, 0x3f,
                    OrbitalUniverse.ALL_LAYERS, true, output);
            int[] bloom = read();
            if (Arrays.equals(front, bloom)) throw new AssertionError("Bloom did not affect any bright region");
            save(output, "09-bloom-on.png", bloom);
        }
        draw(universe, target, frontal, 63, 0, 0, true, false, 0x3f,
                OrbitalUniverse.ALL_LAYERS, false, output.resolve("occluded"));
        draw(universe, target, frontal, 63, 0, 0, false, false, 0x3f,
                OrbitalUniverse.ALL_LAYERS & ~OrbitalUniverse.BOUNDARY, false, null);
        save(output, "10-interior-no-boundary.png", read());
        draw(universe, target, frontal, 63, 0, 0, false, false, 0x3f,
                OrbitalUniverse.BOUNDARY, false, null);
        save(output, "11-boundary-only.png", read());
        draw(universe, target, oblique, 50, 0, 18, false, false, 0x3f,
                OrbitalUniverse.DENSITY, false, null);
        save(output, "12-volume-density.png", read());
        draw(universe, target, frontal, 63, 0, 0, false, false, 0x3f,
                OrbitalUniverse.GALAXIES | OrbitalUniverse.STARS | OrbitalUniverse.BOUNDARY, false, null);
        save(output, "13-emission.png", read());
        var scene = new OrbitalCosmicScene(SEED);
        long background = Arrays.stream(scene.stars).filter(star -> star.galaxy() < 0).count();
        System.out.printf("SCENE clusters=%d branches=%d galaxies=%d stars=%d background=%d web=%d RGBA8=%d R8=%d%n",
                scene.clusters, scene.branches, scene.galaxies.size(), scene.stars.length, background, scene.web.length,
                scene.atlas.length, scene.occupied.length);
        System.out.printf(java.util.Locale.ROOT, "SCENE generation=%.3f ms%n", scene.generationNanos / 1e6);
        exportPositions(output, scene);
        var featured = scene.galaxies.getFirst();
        var focusCenter = featured.center();
        var normal = featured.axis();
        var tangent = featured.orientation().transform(new org.joml.Vector3f(1, 0, 0));
        var focusUp = featured.orientation().transform(new org.joml.Vector3f(0, 0, 1));
        for (int i = 0; i < 18; i++) {
            float angle = i * (float) (Math.PI / 34);
            var eye = new org.joml.Vector3f(focusCenter).fma(4.8f * featured.radius() * (float) Math.cos(angle), normal)
                    .fma(4.8f * featured.radius() * (float) Math.sin(angle), tangent);
            var view = new Matrix4f().lookAt(eye, focusCenter, focusUp);
            draw(universe, target, view, 34, 0, i * .083f, false, false, 0x3f,
                    OrbitalUniverse.GALAXIES | OrbitalUniverse.STARS, false, null);
            save(output, String.format(java.util.Locale.ROOT, "galaxy-tilt-%02d.png", i), read());
        }
        diagnostic(output, target, universe, inside, 103, "debug-galaxies-only", OrbitalUniverse.GALAXIES | OrbitalUniverse.STARS);
        diagnostic(output, target, universe, inside, 103, "debug-filaments-only", OrbitalUniverse.VOLUME | OrbitalUniverse.WEB);
        diagnostic(output, target, universe, inside, 103, "debug-interior-no-boundary", OrbitalUniverse.ALL_LAYERS & ~OrbitalUniverse.BOUNDARY);
        diagnostic(output, target, universe, inside, 103, "debug-transmittance", OrbitalUniverse.TRANSMISSION);
        diagnostic(output, target, universe, inside, 103, "debug-nebula-only", OrbitalUniverse.NEBULA);
        draw(universe, target, frontal, 63, 0, 16, false);
        save(output, "10-high.png", read());
        draw(universe, target, frontal, 63, 0, 0, false, false, 0x3f, OrbitalUniverse.SAMPLES, false,
                output.resolve("sample-count"));
        var dense = new org.joml.Vector3f(4.63f, 1.06f, 13.38f);
        var filamentView = new Matrix4f().lookAt(new org.joml.Vector3f(dense).add(3.8f, 2.5f, 6.5f),
                dense, new org.joml.Vector3f(0, 1, 0));
        draw(universe, target, filamentView, 56, 0, 0, false, false, 0x3f,
                OrbitalUniverse.VOLUME | OrbitalUniverse.WEB | OrbitalUniverse.GALAXIES, false, null);
        save(output, "06-cosmic-filaments.png", read());
        var voidView = new Matrix4f().lookAt(-14, 10, -9, -10, 14, 3, 0, 1, 0);
        draw(universe, target, voidView, 80, 0, 0, false, false, 0x3f,
                OrbitalUniverse.VOLUME | OrbitalUniverse.GALAXIES, false, null);
        save(output, "07-cosmic-void.png", read());
        var galaxyView = new Matrix4f().lookAt(6, 2, 2, -3, -1, -2, 0, 1, 0);
        draw(universe, target, galaxyView, 57, 0, 22, false);
        save(output, "05-inside-galaxy.png", read());
        diagnostic(output, target, universe, oblique, 50, "08-boundary", OrbitalUniverse.BOUNDARY);
        for (var type : OrbitalCosmicScene.Morphology.values()) {
            var galaxy = scene.galaxies.stream().filter(candidate -> candidate.type() == type).findFirst().orElseThrow();
            var center = galaxy.center();
            var eye = new org.joml.Vector3f(center).fma(galaxy.radius() * 4.8f, galaxy.axis());
            var up = galaxy.orientation().transform(new org.joml.Vector3f(0, 0, 1));
            var closeup = new Matrix4f().lookAt(eye, center, up);
            draw(universe, target, closeup, 34, 0, 0, false, false, 0x3f,
                    OrbitalUniverse.GALAXIES | OrbitalUniverse.STARS, false, null);
            save(output, "galaxy-" + galaxy.type().name().toLowerCase(java.util.Locale.ROOT) + ".png", read());
        }
        for (int i = 0; i < 48; i++) {
            float a = i * .025f;
            var orbit = new Matrix4f().lookAt(52 * (float) Math.sin(a), 8, 52 * (float) Math.cos(a),
                    0, 0, 0, 0, 1, 0);
            draw(universe, target, orbit, 67, 0, 22 + i * .066f, false);
            save(output, String.format(java.util.Locale.ROOT, "orbit-%02d.png", i), read());
        }
        for (int i = 0; i < 5; i++) {
            var entry = new Matrix4f().lookAt(0, 0, 25 - i * 1.5f, 0, 0, 0, 0, 1, 0);
            draw(universe, target, entry, 95, 0, 22 + i * .055f, false);
            save(output, String.format(java.util.Locale.ROOT, "entry-%02d.png", i), read());
        }
        for (int detail = 0; detail <= 4; detail++) {
            profile(universe, target, frontal, detail);
            draw(universe, target, frontal, 63, detail, 16, false, false, 0x3f,
                    OrbitalUniverse.ALL_LAYERS, false, output.resolve("quality-" + detail));
            save(output, "quality-" + detail + ".png", read());
        }
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("OpenGL reported an error");
        System.out.println("GPU OFFSCREEN PASSED: production shaders, fixed frame and clock wrap, camera angles, interior, foreground depth");
    }

    private static void diagnostic(Path output, TextureTarget target, OrbitalUniverse universe, Matrix4f view,
                                   float fov, String name, int layers) throws java.io.IOException {
        draw(universe, target, view, fov, 0, 22, false, false, 0x3f, layers, false, null);
        save(output, name + ".png", read());
    }

    private static void inspectGlow(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        var view = new Matrix4f().lookAt(0, 0, 64, 0, 0, 0, 0, 1, 0);
        for (int i = 0; !universe.uploaded() && i < 240; i++) {
            draw(universe, target, view, 63, 0, 0, false);
            Thread.sleep(16);
        }
        if (!universe.uploaded() || !hdr || bloomPreview) throw new AssertionError("Glow requires ready HDR");
        var production = OrbitalHdr.class.getDeclaredMethod("composite", com.mojang.blaze3d.pipeline.RenderTarget.class,
                boolean.class, int.class);
        var glowTarget = OrbitalHdr.class.getDeclaredMethod("glowTarget");
        String[] names = {"off","on","extracted","narrow","medium","wide","sum"};
        for (int i = 0; i < names.length; i++) {
            prepareTarget(target, new Matrix4f().perspective((float) Math.toRadians(63), WIDTH / (float) HEIGHT,
                    .1f, 700), false, false);
            if (!OrbitalHdr.begin(target)) throw new AssertionError("Glow HDR allocation");
            universe.draw(target, view, 0, 0, .91f, .9f, .66f, 0x3f, true, OrbitalUniverse.ALL_LAYERS);
            if (i == 0) dumpHdr(output.resolve("source"));
            production.invoke(null, target, i != 0, i >= 2 ? i : 0);
            if (i <= 1) save(output, names[i] + ".png", read());
            if (i >= 2) {
                int fbo = (int) glowTarget.invoke(null);
                if (fbo == 0) throw new AssertionError("Glow buffer unavailable");
                int previous = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
                glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo);
                var raw = MemoryUtil.memAlloc(WIDTH * HEIGHT * 4 * Float.BYTES);
                try {
                    glReadPixels(0, 0, WIDTH, HEIGHT, GL_RGBA, GL_FLOAT, raw);
                    try (var ch = java.nio.channels.FileChannel.open(output.resolve(names[i] + ".rgba32f"),
                            java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING,
                            java.nio.file.StandardOpenOption.WRITE)) {
                        while (raw.hasRemaining()) ch.write(raw);
                    }
                } finally {
                    MemoryUtil.memFree(raw);
                    glBindFramebuffer(GL_READ_FRAMEBUFFER, previous);
                }
            }
        }
        draw(universe, target, view, 63, 0, 0, true, false, 0x3f, OrbitalUniverse.ALL_LAYERS, true, null);
        verifyOccluder(read());
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("Glow GL error");
        System.out.println("GLOW PASSED: production linear buffers, additive sum, foreground occlusion");
    }

    private static void exportPositions(Path output, OrbitalCosmicScene scene) throws java.io.IOException {
        try (var csv = Files.newBufferedWriter(output.resolve("galaxy-distribution.csv"))) {
            csv.write("morphology,x,y,z,r_over_R,radius\n");
            for (var galaxy : scene.galaxies) {
                var p = galaxy.center();
                csv.write(String.format(java.util.Locale.ROOT, "%s,%.6f,%.6f,%.6f,%.6f,%.6f%n", galaxy.type(),
                        p.x, p.y, p.z, p.length() / OrbitalCosmicScene.RADIUS, galaxy.radius()));
            }
        }
        Files.write(output.resolve("density-atlas-rgba8.raw"), scene.atlas);
    }

    private static void installation(Path output, TextureTarget target, OrbitalUniverse universe, ShaderInstance light,
                                     boolean devicesOnly)
            throws java.io.IOException {
        var dir = Files.createDirectories(output.resolve("installation"));
        var topology = OrbitalEffectTopology.get();
        var nodes = topology.anchors(OrbitalEffectTopology.Kind.DYSON_NODE_CENTER);
        var shells = topology.anchors(OrbitalEffectTopology.Kind.DYSON_SHELL_SURFACE);
        System.out.printf("TOPOLOGY powered nodes=%d/%d powered shells=%d/%d%n",
                nodes.stream().filter(OrbitalEffectTopology.Anchor::powered).count(), nodes.size(),
                shells.stream().filter(OrbitalEffectTopology.Anchor::powered).count(), shells.size());
        Vec3 far = new Vec3(280, 188, 280);
        Vec3 medium = new Vec3(160, 98, 160);
        var looks = new Vec3(0, 0, 0);
        if (devicesOnly) {
            var node = nodes.get(1).position();
            var shell = shells.getFirst().position();
            installationFrame(dir,"node",target,universe,light,node.add(12,7,16),node,34,0,Set.of(NODE),0);
            installationFrame(dir,"shell",target,universe,light,shell.add(10,9,12),shell,41,0,Set.of(SHELL),0);
            var intake = new Vec3(145,0,0);
            installationFrame(dir,"capture",target,universe,light,new Vec3(177,44,52),intake,40,0,Set.of(CAPTURE),0);
            var cluster = topology.anchors(OrbitalEffectTopology.Kind.COMPUTE_CLUSTER).getFirst().position();
            installationFrame(dir,"compute",target,universe,light,cluster.add(11,7,13),cluster,41,0,Set.of(COMPUTE),0);
            var path = topology.paths(OrbitalEffectTopology.Kind.ENERGY_EXTRACTION_PORT).getFirst();
            var lip = path.points().getLast();
            var center = lip.scale(.85);
            installationFrame(dir,"extractor",target,universe,light,center.add(14,9,13),center,42,0,
                    Set.of(EXTRACTION),0);
            if (hdr && !bloomPreview) {
                for (int i = 0; i < 24; i++) {
                    var frames = Files.createDirectories(dir.resolve(String.format(java.util.Locale.ROOT,"motion/%02d",i)));
                    float time = i * .12f;
                    installationFrame(frames,"capture",target,universe,light,new Vec3(177,44,52),intake,40,0,
                            Set.of(CAPTURE),0,time,false);
                    installationFrame(frames,"shell",target,universe,light,shell.add(10,9,12),shell,41,0,
                            Set.of(SHELL),0,time,false);
                    installationFrame(frames,"node",target,universe,light,node.add(12,7,16),node,34,0,
                            Set.of(NODE),0,time,false);
                    installationFrame(frames,"extractor",target,universe,light,center.add(14,9,13),center,42,0,
                            Set.of(EXTRACTION),0,time,false);
                    installationFrame(frames,"compute",target,universe,light,cluster.add(11,7,13),cluster,41,0,
                            Set.of(COMPUTE),0,time,false);
                }
            }
            return;
        }
        installationFrame(dir, "01-causal-ring", target, universe, light, medium, looks, 58, 2, Set.of(CAUSAL_RING), 0);
        installationFrame(dir, "02-data-ring", target, universe, light, medium, looks, 58, 2, Set.of(DATA_RING), 0);
        installationFrame(dir, "03-expansion-ring", target, universe, light, medium, looks, 58, 2, Set.of(EXPANSION_RING), 0);
        var node = nodes.get(1).position();
        installationFrame(dir, "04-dyson-node", target, universe, light, node.add(12, 7, 16), node, 34, 0, Set.of(NODE), 0);
        installationFrame(dir, "05-dyson-shell", target, universe, light, medium, looks, 58, 1, Set.of(SHELL), 0);
        installationFrame(dir, "06-energy-network", target, universe, light, new Vec3(89, 38, 80), looks, 59, 0,
                Set.of(ENERGY_DUCT), 0);
        installationFrame(dir, "07-capture", target, universe, light, new Vec3(177, 44, 52), new Vec3(145, 0, 0),
                51, 0, Set.of(CAPTURE), 0);
        installationFrame(dir, "08-extraction-six-directions", target, universe, light, new Vec3(53, 40, 52),
                looks, 59, 0, Set.of(CONFINEMENT, EXTRACTION), OrbitalUniverse.BOUNDARY);
        installationFrame(dir, "09-all-effects-medium", target, universe, light, medium, looks, 58, 1,
                Set.of(OrbitalInstallationEffects.Pass.values()), OrbitalUniverse.ALL_LAYERS);
        installationFrame(dir, "10-all-effects-far-no-micro-particles", target, universe, light, far, looks, 57, 4,
                Set.of(OrbitalInstallationEffects.Pass.values()), OrbitalUniverse.VOLUME | OrbitalUniverse.BOUNDARY | OrbitalUniverse.GALAXIES);
        installationFrame(output, "11-energy-extraction", target, universe, light, new Vec3(53, 40, 52),
                looks, 59, 0, Set.of(CONFINEMENT, EXTRACTION), OrbitalUniverse.BOUNDARY);
        installationFrame(output, "12-star-rings", target, universe, light, medium, looks, 58, 2,
                Set.of(CAUSAL_RING, DATA_RING, EXPANSION_RING), 0);
        installationFrame(output, "13-dyson", target, universe, light, node.add(12, 7, 16), node, 34, 0,
                Set.of(NODE, SHELL), 0);
        installationFrame(output, "14-capture", target, universe, light, new Vec3(177, 44, 52), new Vec3(145, 0, 0),
                51, 0, Set.of(CAPTURE), 0);
        var cluster = topology.anchors(OrbitalEffectTopology.Kind.COMPUTE_CLUSTER).getFirst().position();
        installationFrame(output, "15-compute", target, universe, light, cluster.add(11, 7, 13), cluster,
                41, 0, Set.of(COMPUTE, DATA_DUCT), 0);
        installationFrame(output, "16-running-isometric", target, universe, light, medium, looks, 58, 1,
                Set.of(OrbitalInstallationEffects.Pass.values()), OrbitalUniverse.ALL_LAYERS);
        installationFrame(output, "debug-capture-density", target, universe, light, new Vec3(177, 44, 52),
                new Vec3(145, 0, 0), 51, 0, Set.of(CAPTURE), 0);
        installationFrame(output, "debug-capture-occluded", target, universe, light, new Vec3(177, 44, 52),
                new Vec3(145, 0, 0), 51, 0, Set.of(CAPTURE), 0, 0, true);
        var motion = Files.createDirectories(output.resolve("facility-motion"));
        for (int i = 0; i < 32; i++) {
            double angle = .72 + i * .007;
            var eye = new Vec3(229 * Math.cos(angle), 98, 229 * Math.sin(angle));
            installationFrame(motion, String.format(java.util.Locale.ROOT, "frame-%02d", i), target, universe, light,
                    eye, looks, 58, 1, Set.of(OrbitalInstallationEffects.Pass.values()), OrbitalUniverse.ALL_LAYERS,
                    i * .075f, false);
        }
    }

    private static void installationFrame(Path dir, String name, TextureTarget target, OrbitalUniverse universe,
                                          ShaderInstance light, Vec3 eye, Vec3 at, float fov, int detail,
                                          Set<OrbitalInstallationEffects.Pass> passes, int universeLayers)
            throws java.io.IOException {
        installationFrame(dir, name, target, universe, light, eye, at, fov, detail, passes, universeLayers, 0, false);
    }

    private static void installationFrame(Path dir, String name, TextureTarget target, OrbitalUniverse universe,
                                          ShaderInstance light, Vec3 eye, Vec3 at, float fov, int detail,
                                          Set<OrbitalInstallationEffects.Pass> passes, int universeLayers,
                                          float time, boolean occluder) throws java.io.IOException {
        var view = new Matrix4f().lookAt(eye.toVector3f(), at.toVector3f(), new org.joml.Vector3f(0, 1, 0));
        var site = new OrbitalRenderer.Site(BlockPos.ZERO, SEED);
        var topology = OrbitalEffectTopology.get();
        int extractors = name.equals("extractor") ? 1 << topology.paths(OrbitalEffectTopology.Kind.ENERGY_EXTRACTION_PORT).getFirst().index() : 0x3f;
        int nodes = name.equals("node") ? 1 << topology.anchors(OrbitalEffectTopology.Kind.DYSON_NODE_CENTER).get(1).index() : 0xff;
        int shells = name.equals("shell") ? 1 << topology.anchors(OrbitalEffectTopology.Kind.DYSON_SHELL_SURFACE).getFirst().index() : 0xffffff;
        int clusters = name.equals("compute") ? 1 << topology.anchors(OrbitalEffectTopology.Kind.COMPUTE_CLUSTER).getFirst().index() : -1;
        int intakes = name.equals("capture") ? 1 : 0x55;
        var receipt = new VisualState(BlockPos.ZERO, SEED, "limit", true, 8, 100, 64, 12, 0, 0, -1,
                extractors, nodes, shells, clusters, intakes, intakes, 7, 1, true, true, true, true, null);
        site.state.update(receipt, 400, false);
        var projection = new Matrix4f().perspective((float) Math.toRadians(fov), WIDTH / (float) HEIGHT, .1f, 900);
        var rotation = new Matrix4f(view).setTranslation(0, 0, 0);
        var frustum = new Frustum(rotation, projection);
        var atWorld = eye.add(site.origin);
        frustum.prepare(atWorld.x, atWorld.y, atWorld.z);
        var camera = new OrbitalRenderer.View(site, atWorld, frustum, HEIGHT * Math.abs(projection.m11()) * .5f, detail);
        prepareTarget(target, projection, occluder, false);
        if (hdr && !OrbitalHdr.begin(target)) throw new AssertionError("RGBA16F target unavailable");
        try {
            universe.draw(target, view, detail, time, .92f, .90f, .71f, 0x3f, true, universeLayers);
            boolean diagnostic = name.equals("debug-capture-density");
            if (passes.contains(CAPTURE)) {
                OrbitalCaptureVolume.draw(target, view, camera, receipt, time,
                        site.state.get(OrbitalEffectState.Layer.MATTER), diagnostic);
            }
            if (!diagnostic) OrbitalInstallationEffects.draw(view, light, site, camera, receipt, time, passes);
            if (hdr) OrbitalHdr.composite(target, bloomPreview);
            if (dir == null) return;
            int[] frame = read();
            if (Arrays.stream(frame).map(pixel -> pixel & 255).max().orElse(0) <= 28) {
                throw new AssertionError("Missing installation layer in " + name);
            }
            if (occluder) verifyOccluder(frame);
            save(dir, name + ".png", frame);
        } finally {
            site.close();
            OrbitalHdr.restoreWorld(target);
        }
    }

    private static void profileInstallation(TextureTarget target, OrbitalUniverse universe, ShaderInstance light)
            throws Exception {
        var type = com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile.class;
        var start = type.getDeclaredMethod("startFrame");
        var end = type.getDeclaredMethod("endFrame");
        var finish = type.getDeclaredMethod("finish");
        start.setAccessible(true);
        end.setAccessible(true);
        finish.setAccessible(true);
        var passes = Set.of(OrbitalInstallationEffects.Pass.values());
        var eye = new Vec3(160,98,160);
        for (int i = 0; !universe.uploaded() && i < 240; i++) {
            installationFrame(null, "warmup", target, universe, light, eye, Vec3.ZERO, 58, 2, passes,
                    OrbitalUniverse.ALL_LAYERS);
            Thread.sleep(16);
        }
        if (!universe.uploaded()) throw new AssertionError("Profile universe unavailable");
        try {
            for (int detail : new int[]{0,2}) {
                for (var position : new Vec3[]{eye, new Vec3(0,0,64), new Vec3(177,44,52)}) {
                    boolean capture = position.x == 177;
                    var aim = capture ? new Vec3(145,0,0) : Vec3.ZERO;
                    String camera = capture ? "capture" : position.x == 0 ? "core" : "isometric";
                    for (int frame = -12; frame < 61; frame++) {
                        System.setProperty("gt_shanhai.starLifter.profileScene", frame < 0 ? "" : camera + "-q" + detail);
                        start.invoke(null);
                        installationFrame(null, "profile", target, universe, light, position, aim, capture ? 51 : 58,
                                detail, passes, OrbitalUniverse.ALL_LAYERS, 18 + frame * .033f, false);
                        end.invoke(null);
                        glFinish();
                        if (frame == -12) Thread.sleep(245);
                    }
                }
            }
        } finally {
            System.setProperty("gt_shanhai.starLifter.profileScene", "");
            for (int i = 0; i < 4; i++) start.invoke(null);
            finish.invoke(null);
        }
        System.out.println("PROFILE PASSED: 61 frames per camera and quality");
    }

    private static void verifyOccluder(int[] blocked) {
        for (int y = HEIGHT / 3 + 2; y < 2 * HEIGHT / 3 - 2; y++) {
            for (int x = WIDTH / 3 + 2; x < WIDTH / 2 - 2; x++) {
                int pixel = blocked[y * WIDTH + x];
                if (Math.abs((pixel >> 16 & 255) - 44) > 1 || Math.abs((pixel >> 8 & 255) - 51) > 1
                        || Math.abs((pixel & 255) - 59) > 1) throw new AssertionError("Foreground was modified");
            }
        }
    }

    private static void profile(OrbitalUniverse universe, TextureTarget target, Matrix4f view, int detail)
            throws InterruptedException {
        draw(universe, target, view, 63, detail, 16, false);
        Thread.sleep(245);
        for (int i = 0; i < 12; i++) draw(universe, target, view, 63, detail, 16 + i * .04f, false);
        long[] samples = new long[61];
        long[] cpu = new long[samples.length];
        int query = glGenQueries();
        try {
            for (int i = 0; i < samples.length; i++) {
                glBeginQuery(GL_TIME_ELAPSED, query);
                long start = System.nanoTime();
                draw(universe, target, view, 63, detail, 17 + i * .04f, false);
                cpu[i] = System.nanoTime() - start;
                glEndQuery(GL_TIME_ELAPSED);
                samples[i] = glGetQueryObjectui64(query, GL_QUERY_RESULT);
            }
        } finally {
            glDeleteQueries(query);
        }
        Arrays.sort(samples);
        Arrays.sort(cpu);
        System.out.printf(java.util.Locale.ROOT, "OFFSCREEN detail=%d GPU P95/P99=%.3f/%.3f ms CPU P95/P99=%.3f/%.3f ms%n",
                detail, samples[57] / 1e6, samples[60] / 1e6, cpu[57] / 1e6, cpu[60] / 1e6);
    }

    private static void draw(OrbitalUniverse universe, TextureTarget target, Matrix4f view, float fov, int detail,
                             float time, boolean occluder) {
        draw(universe, target, view, fov, detail, time, occluder, false);
    }

    private static void draw(OrbitalUniverse universe, TextureTarget target, Matrix4f view, float fov, int detail,
                             float time, boolean occluder, boolean daylight) {
        draw(universe, target, view, fov, detail, time, occluder, daylight, 0x3f);
    }

    private static void draw(OrbitalUniverse universe, TextureTarget target, Matrix4f view, float fov, int detail,
                             float time, boolean occluder, boolean daylight, int extractors) {
        try {
            draw(universe, target, view, fov, detail, time, occluder, daylight, extractors,
                    OrbitalUniverse.ALL_LAYERS, false, null);
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private static void draw(OrbitalUniverse universe, TextureTarget target, Matrix4f view, float fov, int detail,
                             float time, boolean occluder, boolean daylight, int extractors, int layers,
                             boolean bloom, Path diagnostics) throws java.io.IOException {
        var projection = new Matrix4f().perspective((float) Math.toRadians(fov),
                WIDTH / (float) HEIGHT, .1f, 700);
        prepareTarget(target, projection, occluder, daylight);
        if (hdr && !OrbitalHdr.begin(target)) throw new AssertionError("RGBA16F target was unavailable");
        try {
            universe.draw(target, view, detail, time, .91f, .9f, .66f, extractors, !isolatedGalaxy, layers);
            if (diagnostics != null && hdr) dumpHdr(diagnostics);
            if (hdr) OrbitalHdr.composite(target, bloom || bloomPreview);
        } finally {
            OrbitalHdr.restoreWorld(target);
        }
    }

    private static void prepareTarget(TextureTarget target, Matrix4f projection, boolean occluder, boolean daylight) {
        if (daylight) target.setClearColor(.52f, .65f, .84f, 1);
        else target.setClearColor(.019f, .026f, .044f, 1);
        RenderSystem.depthMask(true);
        target.clear(false);
        target.bindWrite(true);
        if (occluder) {
            RenderSystem.enableScissor(WIDTH / 3, HEIGHT / 3, WIDTH / 6, HEIGHT / 3);
            RenderSystem.clearColor(44 / 255f, 51 / 255f, 59 / 255f, 1);
            RenderSystem.clearDepth(.996f);
            RenderSystem.clear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT, false);
            RenderSystem.clearDepth(1);
            RenderSystem.disableScissor();
        }
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
    }

    private static void dumpHdr(Path output) throws java.io.IOException {
        Files.createDirectories(output);
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        var raw = MemoryUtil.memAlloc(WIDTH * HEIGHT * 4 * Float.BYTES).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        var depth = MemoryUtil.memAllocFloat(WIDTH * HEIGHT);
        var alpha = new int[WIDTH * HEIGHT];
        var z = new int[WIDTH * HEIGHT];
        var rgb = new int[WIDTH * HEIGHT];
        float peak = 0;
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, OrbitalHdr.target());
            glReadPixels(0, 0, WIDTH, HEIGHT, GL_RGBA, GL_FLOAT, raw);
            glReadPixels(0, 0, WIDTH, HEIGHT, GL_DEPTH_COMPONENT, GL_FLOAT, depth);
            for (int i = 0; i < alpha.length; i++) {
                float r = raw.getFloat(), g = raw.getFloat(), b = raw.getFloat(), a = raw.getFloat();
                peak = Math.max(peak, Math.max(r, Math.max(g, b)));
                rgb[i] = previewChannel(r) << 16 | previewChannel(g) << 8 | previewChannel(b);
                alpha[i] = Math.round(Math.clamp(a, 0, 1) * 255) * 0x010101;
                float relativeDepth = (1 - depth.get(i)) * 200;
                z[i] = Math.round(Math.clamp(relativeDepth, 0, 1) * 255) * 0x010101;
            }
            raw.rewind();
            try (var file = java.nio.channels.FileChannel.open(output.resolve("pre-compose-rgba32f-le.raw"),
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING,
                    java.nio.file.StandardOpenOption.WRITE)) {
                while (raw.hasRemaining()) file.write(raw);
            }
            save(output, "debug-linear-color.png", rgb);
            save(output, "debug-alpha.png", alpha);
            save(output, "debug-opaque-depth.png", z);
            System.out.printf(java.util.Locale.ROOT, "HDR PEAK %.4f%n", peak);
        } finally {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            MemoryUtil.memFree(raw);
            MemoryUtil.memFree(depth);
        }
    }

    private static int previewChannel(float linear) {
        return Math.round((float) Math.pow(Math.clamp(linear, 0, 1), 1 / 2.2) * 255);
    }

    private static int[] read() {
        var read = MemoryUtil.memAlloc(WIDTH * HEIGHT * 4);
        try {
            glReadPixels(0, 0, WIDTH, HEIGHT, GL_RGBA, GL_UNSIGNED_BYTE, read);
            int[] rgba = new int[WIDTH * HEIGHT];
            for (int i = 0; i < rgba.length; i++) {
                rgba[i] = (read.get() & 255) << 16 | (read.get() & 255) << 8
                        | (read.get() & 255) | (read.get() & 255) << 24;
            }
            return rgba;
        } finally {
            MemoryUtil.memFree(read);
        }
    }

    private static void save(Path output, String name, int[] pixels) throws java.io.IOException {
        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < HEIGHT; y++) {
            image.setRGB(0, HEIGHT - y - 1, WIDTH, 1, pixels, y * WIDTH, WIDTH);
        }
        ImageIO.write(image, "png", output.resolve(name).toFile());
    }
}
