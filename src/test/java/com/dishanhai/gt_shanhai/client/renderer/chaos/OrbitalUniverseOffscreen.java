// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.datafixers.util.Pair;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalEffectTopology;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalDrives;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Budget;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.CosmicQuality;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig.VolumeQuality;
import com.electronwill.nightconfig.core.CommentedConfig;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.common.ForgeConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.Locale;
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
    private static final int WIDTH = Integer.getInteger("chaos.probe.width", 800);
    private static final int HEIGHT = Integer.getInteger("chaos.probe.height", 600);
    private static final long SEED = Long.getLong("chaos.probe.seed", 439661L);
    private static final float NEBULA_ATLAS_FOV = 42;
    private static final int NEBULA_ATLAS_FPS = 12;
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
        if (args.length > 3 && args[3].equals("production-celestials")) {
            System.setProperty("gt_shanhai.starLifter.profile", output.resolve("dispatch.csv").toAbsolutePath().toString());
            System.setProperty("gt_shanhai.starLifter.profileStride", "1");
        }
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
                String stage = args.length < 4 ? "field" : args[3];
                if (stage.equals("resolution")) verifyResolution(output);
                else render(output, resourceRoot, stage, mode);
            } finally {
                glfwDestroyWindow(window);
            }
        } finally {
            glfwTerminate();
        }
    }

    private static void verifyResolution(Path output) throws Exception {
        verifyResolution(output, false, "");
        // The independent LWJGL host does not load Forge's client TOML through FML.
        var clientSpec = ForgeConfig.class.getDeclaredField("clientSpec");
        clientSpec.setAccessible(true);
        var spec = (ForgeConfigSpec) clientSpec.get(null);
        var config = CommentedConfig.inMemory();
        spec.correct(config);
        spec.setConfig(config);
        try {
            verifyResolution(output, true, "-stencil");
            ForgeConfig.CLIENT.useCombinedDepthStencilAttachment.set(true);
            verifyResolution(output, true, "-combined-stencil");
        } finally {
            spec.setConfig(null);
        }
    }

    private static void verifyResolution(Path output, boolean stencil, String suffix) throws java.io.IOException {
        int sourceWidth = Math.round(WIDTH * .65f);
        int sourceHeight = Math.round(HEIGHT * .65f);
        var scaled = new TextureTarget(sourceWidth, sourceHeight, true, false);
        var nativeTarget = new TextureTarget(WIDTH, HEIGHT, true, false);
        try {
            if (stencil) {
                scaled.enableStencil();
                nativeTarget.enableStencil();
            }
            int[] colors = {0x993311, 0x114488, 0x237722, 0x664422};
            float[] depths = {.11f, .42f, .63f, .83f};
            int[] stencilValues = {3, 37, 93, 184};
            int clearMask = GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT | (stencil ? GL_STENCIL_BUFFER_BIT : 0);
            scaled.bindWrite(true);
            RenderSystem.depthMask(true);
            glStencilMask(0xff);
            int halfX = sourceWidth / 2, halfY = sourceHeight / 2;
            for (int i = 0; i < colors.length; i++) {
                boolean right = (i & 1) != 0, top = (i & 2) != 0;
                RenderSystem.enableScissor(right ? halfX : 0, top ? halfY : 0,
                        right ? sourceWidth - halfX : halfX, top ? sourceHeight - halfY : halfY);
                int color = colors[i];
                RenderSystem.clearColor((color >>> 16) / 255f, (color >>> 8 & 255) / 255f, (color & 255) / 255f, 1);
                RenderSystem.clearDepth(depths[i]);
                if (stencil) glClearStencil(stencilValues[i]);
                RenderSystem.clear(clearMask, false);
            }
            nativeTarget.setClearColor(0, 0, 0, 1);
            RenderSystem.disableScissor();
            nativeTarget.clear(false);
            RenderSystem.enableScissor(0, 0, 1, 1);
            OrbitalWorldResolution.resolve(scaled, nativeTarget);
            int[] viewport = new int[4];
            glGetIntegerv(GL_VIEWPORT, viewport);
            if (!glIsEnabled(GL_SCISSOR_TEST) || glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != nativeTarget.frameBufferId
                    || !Arrays.equals(viewport, new int[]{0, 0, WIDTH, HEIGHT})) {
                throw new AssertionError("World resolve did not restore scissor and the native presentation viewport");
            }
            RenderSystem.disableScissor();
            glBindFramebuffer(GL_READ_FRAMEBUFFER, nativeTarget.frameBufferId);
            int[] resolved = read();
            try (var report = Files.newBufferedWriter(output.resolve("resolution" + suffix + ".tsv"))) {
                report.write("source_width\tsource_height\tnative_width\tnative_height\tsample_x\tsample_y\tcolor\tdepth\tstencil\n");
                for (int i = 0; i < colors.length; i++) {
                    int x = (i & 1) == 0 ? WIDTH / 4 : WIDTH * 3 / 4;
                    int y = (i & 2) == 0 ? HEIGHT / 4 : HEIGHT * 3 / 4;
                    int color = resolved[y * WIDTH + x] & 0xffffff;
                    float[] depth = new float[1];
                    glReadPixels(x, y, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, depth);
                    if (color != colors[i] || Math.abs(depth[0] - depths[i]) > .0001f) {
                        throw new AssertionError("The native framebuffer lost scaled color or depth in quadrant " + i);
                    }
                    var stencilValue = new int[1];
                    if (stencil) {
                        glReadPixels(x, y, 1, 1, GL_STENCIL_INDEX, GL_UNSIGNED_INT, stencilValue);
                        if (stencilValue[0] != stencilValues[i]) {
                            throw new AssertionError("The native framebuffer lost scaled stencil in quadrant " + i);
                        }
                    }
                    report.write(String.format(Locale.ROOT, "%d\t%d\t%d\t%d\t%d\t%d\t%06x\t%.5f\t%s%n",
                            sourceWidth, sourceHeight, WIDTH, HEIGHT, x, y, color, depth[0], stencil ? stencilValue[0] : "N/A"));
                }
            }
            int boundary = Math.round(halfX * (float) WIDTH / sourceWidth);
            int left = resolved[HEIGHT / 4 * WIDTH + boundary - 1] & 0xffffff;
            int right = resolved[HEIGHT / 4 * WIDTH + boundary] & 0xffffff;
            if (left == colors[0] && right == colors[1] || glGetError() != GL_NO_ERROR) {
                throw new AssertionError("Scaled colors did not interpolate across the test edge");
            }
            save(output, "debug-world-resolve" + suffix + ".png", resolved);
            System.out.printf(Locale.ROOT, "WORLD RESOLVE PASSED: %dx%d to %dx%d, interpolated color, nearest depth%s, native viewport%n",
                    sourceWidth, sourceHeight, WIDTH, HEIGHT, stencil ? " and stencil (" + suffix.substring(1) + ")" : "");
        } finally {
            RenderSystem.disableScissor();
            RenderSystem.clearDepth(1);
            glClearStencil(0);
            scaled.destroyBuffers();
            nativeTarget.destroyBuffers();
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

    private static void render(Path output, Path resourceRoot, String stage, String mode) throws Exception {
        var shaders = new ArrayList<Pair<ShaderInstance, Consumer<ShaderInstance>>>();
        try (var pack = new PathPackResources("chaos-test", resourceRoot, false)) {
            net.minecraft.server.packs.resources.ResourceProvider resources = id -> Optional.ofNullable(
                    pack.getResource(PackType.CLIENT_RESOURCES, id)).map(source -> new Resource(pack, () -> {
                        if (!id.getPath().endsWith(".fsh") && !id.getPath().endsWith(".vsh")) return source.get();
                        // A plain JVM has no Forge registry loader. Expand the
                        // local includes before passing the source to ShaderInstance.
                        try (var input = source.get()) {
                            String shader = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                            for (String include : new String[]{"chaos_color.glsl", "chaos_orbit.glsl", "chaos_pocket_ray.glsl",
                                    "chaos_celestial.glsl", "stellar_photosphere.glsl", "stellar_plasma_field.glsl"}) {
                                String line = "#moj_import <gt_shanhai:" + include + ">";
                                if (shader.contains(line)) {
                                    var file = resourceRoot.resolve("assets/gt_shanhai/shaders/include").resolve(include);
                                    shader = shader.replace(line, Files.readString(file));
                                }
                            }
                            return new ByteArrayInputStream(shader.getBytes(StandardCharsets.UTF_8));
                        }
                    }));
            if (stage.equals("phase-continuity")) {
                try (var core = new ShaderInstance(resources,new ResourceLocation("gt_shanhai","chaos_primordial"),DefaultVertexFormat.POSITION);
                     var star = new ShaderInstance(resources,new ResourceLocation("gt_shanhai","chaos_stellar_surface"),DefaultVertexFormat.POSITION)) {
                    OrbitalPhaseOffscreen.run(output,core,star,WIDTH,HEIGHT,SEED);
                } finally { OrbitalUniverse.clearShared(); }
                return;
            }
            if (stage.equals("primordial") || stage.equals("primordial-release")) {
                try (var shader = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_primordial"),
                        DefaultVertexFormat.POSITION)) {
                    OrbitalPrimordialOffscreen.run(output, shader, WIDTH, HEIGHT, SEED, mode, stage.equals("primordial-release"));
                } finally {
                    OrbitalUniverse.clearShared();
                }
                return;
            }
            if (stage.equals("stellar-surfaces")) {
                try (var shader = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_stellar_surface"),
                        DefaultVertexFormat.POSITION)) {
                    OrbitalStellarOffscreen.run(output, shader, WIDTH, HEIGHT, SEED, mode);
                }
                return;
            }
            if (stage.equals("compact-bodies")) {
                try (var shader = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_compact"),
                        DefaultVertexFormat.POSITION)) {
                    OrbitalCompactOffscreen.run(output,shader,WIDTH,HEIGHT,SEED,mode);
                }
                return;
            }
            if (stage.equals("rare-systems")) {
                try(var transientShader=new ShaderInstance(resources,new ResourceLocation("gt_shanhai","chaos_transient"),DefaultVertexFormat.POSITION);
                    var stellar=new ShaderInstance(resources,new ResourceLocation("gt_shanhai","chaos_stellar_surface"),DefaultVertexFormat.POSITION);
                    var compact=new ShaderInstance(resources,new ResourceLocation("gt_shanhai","chaos_compact"),DefaultVertexFormat.POSITION)) {
                    OrbitalSystemOffscreen.wonders(output,transientShader,stellar,compact,WIDTH,HEIGHT,SEED,mode);
                }
                return;
            }
            if (stage.equals("planets")) {
                try (var shader = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_planet"),
                        DefaultVertexFormat.POSITION)) {
                    OrbitalSystemOffscreen.planets(output,shader,WIDTH,HEIGHT,SEED,mode);
                }
                return;
            }
            if (stage.equals("genesis-network")) {
                try (var shader = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_genesis"),
                        DefaultVertexFormat.POSITION)) {
                    OrbitalOpticalOffscreen.genesis(output,shader,WIDTH,HEIGHT,SEED,mode);
                }
                return;
            }
            if (stage.equals("nebula-detail")) {
                try (var shader = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_nebula_detail"),
                        DefaultVertexFormat.POSITION)) {
                    OrbitalOpticalOffscreen.run(output,shader,WIDTH,HEIGHT,mode,OrbitalOpticalOffscreen.nebulae(SEED,shader),44,80);
                }
                return;
            }
            var event = new RegisterShadersEvent(resources, shaders);
            OrbitalUniverse.registerShaders(event);
            var light = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_light"),
                    DefaultVertexFormat.POSITION_COLOR);
            event.registerShader(light, shader -> {});
            var ring = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "chaos_ring"),
                    DefaultVertexFormat.POSITION_TEX);
            event.registerShader(ring, OrbitalRingMesh::shader);
            int expected = Files.exists(resourceRoot.resolve("assets/gt_shanhai/shaders/core/chaos_volume_resolve.fsh")) ? 9 : 8;
            if (Files.exists(resourceRoot.resolve("assets/gt_shanhai/shaders/core/chaos_pocket.fsh"))) expected++;
            if (Files.exists(resourceRoot.resolve("assets/gt_shanhai/shaders/core/chaos_primordial.fsh"))) expected++;
            if (Files.exists(resourceRoot.resolve("assets/gt_shanhai/shaders/core/chaos_genesis.fsh"))) expected++;
            for (var name : java.util.List.of("chaos_stellar_surface", "chaos_compact", "chaos_nebula_detail", "chaos_planet", "chaos_transient"))
                if (Files.exists(resourceRoot.resolve("assets/gt_shanhai/shaders/core/" + name + ".fsh"))) expected++;
            if (shaders.size() != expected) throw new AssertionError("Expected " + expected + " Chaos Computation shader programs");
            shaders.forEach(entry -> entry.getSecond().accept(entry.getFirst()));
            var target = new TextureTarget(WIDTH, HEIGHT, true, false);
            try (var universe = new OrbitalUniverse(SEED)) {
                switch (stage) {
                    case "single" -> single(output, target, universe);
                    case "celestial-atlas" -> celestialAtlas(output, target, universe);
                    case "galaxy-surfaces" -> OrbitalGalaxyOffscreen.run(output, target, universe, SEED, mode);
                    case "merging-system" -> OrbitalGalaxyOffscreen.run(output,target,universe,SEED,mode,
                            java.util.List.of(OrbitalCosmicScene.Morphology.MERGER));
                    case "nebula-atlas" -> {
                        nebulaAtlas(output, target, universe, mode);
                        pocket(Files.createDirectories(output.resolve("depth-proxy")), target, universe);
                    }
                    case "macro-atlas" -> {
                        if (!mode.equals("ldr")) throw new IllegalArgumentException("macro-atlas requires ldr mode");
                        macroAtlas(output, target, universe);
                    }
                    case "seed-atlas" -> {
                        if (!mode.equals("ldr")) throw new IllegalArgumentException("seed-atlas requires ldr mode");
                        seedAtlas(output, target);
                    }
                    case "cosmic-motion", "cosmic-motion-final" -> {
                        if (!mode.equals("ldr")) throw new IllegalArgumentException("cosmic-motion requires ldr mode");
                        cosmicMotion(output, target, universe, stage.equals("cosmic-motion-final"));
                    }
                    case "composite-atlas" -> compositeAtlas(output, target, universe, light);
                    case "device" -> installation(output, target, universe, light, true);
                    case "glow" -> inspectGlow(output, target, universe);
                    case "perf" -> profileInstallation(target, universe, light);
                    case "pocket" -> pocket(output, target, universe);
                    case "quality" -> quality(output, target, universe);
                    case "cosmic-quality" -> {
                        if (!mode.equals("ldr")) throw new IllegalArgumentException("cosmic-quality requires ldr mode");
                        cosmicQuality(output, target, universe);
                    }
                    case "optics" -> {
                        optics(output, target, universe);
                        pocket(Files.createDirectories(output.resolve("depth-probe")), target, universe);
                        boundaryMotion(Files.createDirectories(output.resolve("motion")), target, universe);
                    }
                    case "boundary-motion" -> boundaryMotion(output, target, universe);
                    case "shell-mask" -> shellMask(output, target, ring);
                    case "transport" -> transportTimeline(output, target, universe, light);
                    case "extraction-channels" -> extractionChannels(output, target, universe, light);
                    case "production-celestials" -> OrbitalProductionCelestialsOffscreen.run(output, target, universe, SEED);
                    case "celestial-composition" -> celestialComposition(output, target, universe, mode);
                    case "composition-day", "composition-night" ->
                        composition(output, target, universe, light, stage.equals("composition-day"));
                    case "fixed-day", "fixed-night" -> fixedViews(output, target, universe, mode, stage.equals("fixed-day"));
                    case "fixed" -> {
                        fixedViews(Files.createDirectories(output.resolve("bright-ldr")), target, universe, "ldr", true);
                        fixedViews(Files.createDirectories(output.resolve("dark-ldr")), target, universe, "ldr", false);
                        fixedViews(Files.createDirectories(output.resolve("dark-bloom")), target, universe, "bloom", false);
                        pocket(Files.createDirectories(output.resolve("depth-probe")), target, universe);
                    }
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

    private static void celestialAtlas(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        var scene = new OrbitalCosmicScene(SEED);
        var unseen = java.util.EnumSet.allOf(OrbitalCosmicScene.Morphology.class);
        var manifest = new StringBuilder("name\tseed\tindex\tradius\n");
        try {
            isolatedGalaxy = true;
            atlasGalaxies(output, target, universe, scene, SEED, unseen, manifest);
            var clusters = Files.createDirectories(output.resolve("stars"));
            for (var kind : OrbitalStarClusters.Kind.values()) {
                var cluster = scene.stellarClusters.stream().filter(candidate -> candidate.kind() == kind)
                        .findFirst().orElseThrow();
                var host = scene.galaxies.get(cluster.galaxy());
                var center = cluster.center();
                var tangent = host.orientation().transform(new org.joml.Vector3f(0, 0, 1));
                var eye = new org.joml.Vector3f(center).fma(cluster.radius() * 4, host.axis());
                var view = new Matrix4f().lookAt(eye, center, tangent);
                universe.focusGalaxy(cluster.galaxy());
                draw(universe, target, view, 43, 0, 0, false, false, 0, OrbitalUniverse.STARS, false, null);
                String name = "stars/" + kind.name().toLowerCase(Locale.ROOT);
                saveAtlas(clusters, kind.name().toLowerCase(Locale.ROOT), read());
                manifest.append(name).append('\t').append(SEED).append('\t').append(cluster.galaxy())
                        .append('\t').append(cluster.radius()).append('\n');
            }
            for (long offset = 1; !unseen.isEmpty() && offset <= 40; offset++) {
                long seed = SEED + offset;
                var sample = new OrbitalCosmicScene(seed);
                if (sample.galaxies.stream().noneMatch(galaxy -> unseen.contains(galaxy.type()))) continue;
                try (var example = new OrbitalUniverse(seed)) {
                    atlasGalaxies(output, target, example, sample, seed, unseen, manifest);
                }
            }
            if (!unseen.isEmpty()) throw new AssertionError("Missing naturally generated atlas objects: " + unseen);
            Files.writeString(output.resolve("atlas.tsv"), manifest);
            System.out.println("ATLAS PASSED: galaxy morphologies, hosted star clusters and rare bodies");
        } finally {
            universe.focusGalaxy(-1);
            isolatedGalaxy = false;
        }
    }

    private static void atlasGalaxies(Path output, TextureTarget target, OrbitalUniverse universe, OrbitalCosmicScene scene,
                                      long seed, java.util.EnumSet<OrbitalCosmicScene.Morphology> unseen,
                                      StringBuilder manifest) throws Exception {
        var types = unseen.clone();
        for (var type : types) {
            int subject = -1;
            float largest = 0;
            for (int index = 0; index < scene.galaxies.size(); index++) {
                var galaxy = scene.galaxies.get(index);
                if (galaxy.type() == type && galaxy.radius() > largest) {
                    subject = index;
                    largest = galaxy.radius();
                }
            }
            if (subject < 0) continue;
            universe.focusGalaxy(subject);
            var galaxy = scene.galaxies.get(subject);
            int layers = OrbitalUniverse.GALAXIES | OrbitalUniverse.STARS;
            float tilt = type.isGalaxy() ? 24 : 65;
            var view = galaxyCamera(galaxy, tilt, 3.65f, 0, 0);
            for (int attempt = 0; !universe.uploaded() && attempt < 360; attempt++) {
                draw(universe, target, view, 39, 0, 0, false, false, 0, layers, false, null);
                Thread.sleep(16);
            }
            if (!universe.uploaded()) throw new AssertionError("Atlas universe did not upload for " + seed);
            String name = type.name().toLowerCase(Locale.ROOT);
            draw(universe, target, view, 39, 0, 0, false, false, 0, layers, false, null);
            saveAtlas(output, name, read());
            view = galaxyCamera(galaxy, type.isGalaxy() ? 75 : 34, 3.65f, 0, 0);
            draw(universe, target, view, 39, 0, 0, false, false, 0, layers, false, null);
            saveAtlas(output, name + "-alternate", read());
            manifest.append(name).append('\t').append(seed).append('\t').append(subject)
                    .append('\t').append(largest).append('\n');
            unseen.remove(type);
        }
    }

    private static void saveAtlas(Path directory, String name, int[] pixels) throws IOException {
        long visible = Arrays.stream(pixels).filter(pixel -> Math.max(pixel >>> 16 & 255,
                Math.max(pixel >>> 8 & 255, pixel & 255)) >= 42).limit(24).count();
        if (visible < 24) throw new AssertionError("No rendered atlas subject: " + name);
        save(directory, name + ".png", pixels);
    }

    private static void nebulaAtlas(Path output, TextureTarget target, OrbitalUniverse universe, String mode)
            throws Exception {
        var scene = new OrbitalCosmicScene(SEED);
        var subjects = new EnumMap<OrbitalNebulae.Kind, OrbitalNebulae.Nebula>(OrbitalNebulae.Kind.class);
        for (var nebula : scene.nebulae) {
            // Prefer the largest natural specimen of each type so the far view still resolves its structure.
            subjects.merge(nebula.kind(), nebula, (a, b) -> nebulaSize(a) >= nebulaSize(b) ? a : b);
        }
        if (subjects.size() != OrbitalNebulae.Kind.values().length) {
            throw new AssertionError("Atlas seed " + SEED + " supplied " + subjects.keySet());
        }
        var first = subjects.values().iterator().next();
        var warmup = nebulaCamera(first, new Vector3f(0, 0, 1), 3f);
        for (int attempt = 0; !universe.uploaded() && attempt < 360; attempt++) {
            nebulaFrame(universe, target, warmup.view(), 0, false, OrbitalUniverse.NEBULA);
            Thread.sleep(16);
        }
        if (!universe.uploaded()) throw new AssertionError("Atlas universe did not upload for " + SEED);
        int[] blank = nebulaFrame(universe, target, warmup.view(), 0, false, 0);

        var distances = new float[]{3f, 5f, 8f};
        var distanceNames = new String[]{"near", "medium", "far"};
        var directions = new Vector3f[]{new Vector3f(0, 0, 1), new Vector3f(.62f, .36f, 1).normalize(),
                new Vector3f(1, 0, 0)};
        var directionNames = new String[]{"front", "oblique", "side"};
        int environmentLayers = OrbitalUniverse.VOLUME | OrbitalUniverse.WEB | OrbitalUniverse.GALAXIES
                | OrbitalUniverse.STARS;
        try (var atlas = Files.newBufferedWriter(output.resolve("atlas.tsv"));
             var motion = Files.newBufferedWriter(output.resolve("motion.tsv"))) {
            atlas.write("shot\tseed\tkind\thost\tmode\tbloom\ttime_s\tdetail\tfov_deg\twidth\theight\tdistance_r\tdistance_world"
                    + "\teye_xyz\tcenter_xyz\tup_xyz\torientation_xyzw\tradii_xyz\treference_xyz\treference_xy_px"
                    + "\tnebula_changed_pixels\tenvironment_changed_pixels\n");
            motion.write("path\ttime_s\tchange_from_zero_pixels\tchange_from_previous_pixels\n");
            for (var entry : subjects.entrySet()) {
                var kind = entry.getKey();
                var nebula = entry.getValue();
                universe.focusNebula(nebula);
                String name = kind.name().toLowerCase(Locale.ROOT);
                var directory = Files.createDirectories(output.resolve(name));
                var center = nebula.center();
                var orientation = nebula.orientation();
                var reference = nebula.host() >= 0 ? scene.galaxies.get(nebula.host()).center() : new Vector3f();
                for (int distance = 0; distance < distances.length; distance++) {
                    for (int direction = 0; direction < directions.length; direction++) {
                        String shot = distanceNames[distance] + "-" + directionNames[direction];
                        float factor = distances[distance];
                        var camera = nebulaCamera(nebula, directions[direction], factor);
                        int[] subject = nebulaFrame(universe, target, camera.view(), 0, false, OrbitalUniverse.NEBULA);
                        int visible = nebulaChangedPixels(subject, blank);
                        if (visible < 24) throw new AssertionError("Missing nebula projection in " + name + "/" + shot);
                        save(directory, shot + "-nebula.png", subject);
                        int[] environment = nebulaFrame(universe, target, camera.view(), 0, false, environmentLayers);
                        int surroundings = nebulaChangedPixels(environment, subject);
                        if (surroundings < 24) throw new AssertionError("Missing environment in " + name + "/" + shot);
                        save(directory, shot + "-environment.png", environment);
                        atlas.write(String.format(Locale.ROOT,
                                "%s/%s\t%d\t%s\t%d\t%s\t%b\t0\t0\t%.1f\t%d\t%d\t%.2f\t%.6f\t%s\t%s\t%s"
                                        + "\t%.6f,%.6f,%.6f,%.6f\t%s\t%s\t%s\t%d\t%d%n",
                                name, shot, SEED, kind, nebula.host(), mode, bloomPreview, NEBULA_ATLAS_FOV, WIDTH, HEIGHT,
                                factor, camera.eye().distance(center), coordinates(camera.eye()), coordinates(center),
                                coordinates(camera.up()), orientation.x, orientation.y, orientation.z, orientation.w,
                                coordinates(nebula.radii()), coordinates(reference), nebulaReferencePixel(camera.view(), reference),
                                visible, surroundings));
                    }
                }
                var camera = nebulaCamera(nebula, directions[0], distances[0]);
                saveNebulaMotion(directory, name, universe, target, camera.view(), blank, motion);
                if (kind == OrbitalNebulae.Kind.DARK || kind == OrbitalNebulae.Kind.MOLECULAR) {
                    // A matched brighter background directly exposes transmission by the dark material.
                    int[] backdrop = nebulaFrame(universe, target, camera.view(), 0, true, 0);
                    int[] absorption = nebulaFrame(universe, target, camera.view(), 0, true, OrbitalUniverse.NEBULA);
                    if (nebulaChangedPixels(absorption, backdrop, kind == OrbitalNebulae.Kind.DARK) < 24) {
                        throw new AssertionError("Missing nebula transmission in " + name);
                    }
                    save(directory, "transmission-backdrop.png", backdrop);
                    save(directory, "transmission-nebula.png", absorption);
                }
            }
        } finally {
            universe.focusNebula(null);
        }
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("Nebula atlas GL error");
        System.out.printf("NEBULA ATLAS PASSED: %d natural types, 9 static camera pairs and 36 real-time samples per type%n",
                subjects.size());
    }

    private record NebulaCamera(Matrix4f view, Vector3f eye, Vector3f up) {}

    private static NebulaCamera nebulaCamera(OrbitalNebulae.Nebula nebula, Vector3f direction, float distance) {
        var offset = nebula.orientation().transform(direction, new Vector3f());
        var eye = new Vector3f(nebula.center()).fma(distance * nebulaSize(nebula), offset);
        var up = nebula.orientation().transform(new Vector3f(0, 1, 0));
        return new NebulaCamera(new Matrix4f().lookAt(eye, nebula.center(), up), eye, up);
    }

    private static float nebulaSize(OrbitalNebulae.Nebula nebula) {
        var radii = nebula.radii();
        return Math.max(radii.x, Math.max(radii.y, radii.z));
    }

    private static String coordinates(Vector3f position) {
        return String.format(Locale.ROOT, "%.6f,%.6f,%.6f", position.x, position.y, position.z);
    }

    private static String nebulaReferencePixel(Matrix4f view, Vector3f reference) {
        var projection = new Matrix4f().perspective((float) Math.toRadians(NEBULA_ATLAS_FOV),
                WIDTH / (float) HEIGHT, .1f, 700).mul(view);
        var pixel = projection.transform(new Vector4f(reference, 1));
        if (pixel.w <= 0) return "behind-camera";
        return String.format(Locale.ROOT, "%.3f,%.3f",
                (.5f + .5f * pixel.x / pixel.w) * WIDTH, (.5f - .5f * pixel.y / pixel.w) * HEIGHT);
    }

    private static int[] nebulaFrame(OrbitalUniverse universe, TextureTarget target, Matrix4f view,
                                     float time, boolean daylight, int layers) throws IOException {
        draw(universe, target, view, NEBULA_ATLAS_FOV, 0, time, false, daylight, 0, layers, false, null);
        return read();
    }

    private static int nebulaChangedPixels(int[] first, int[] second) {
        return nebulaChangedPixels(first, second, false);
    }

    private static int nebulaChangedPixels(int[] first, int[] second, boolean darkened) {
        int changed = 0;
        // The camera centers the selected specimen. Exclude the frame edges where other objects can enter.
        for (int y = HEIGHT / 4; y < 3 * HEIGHT / 4; y++) {
            for (int x = WIDTH / 4; x < 3 * WIDTH / 4; x++) {
                int i = x + y * WIDTH;
                if (darkened ? nebulaBrightness(first[i]) < nebulaBrightness(second[i])
                        : ((first[i] ^ second[i]) & 0xFFFFFF) != 0) changed++;
            }
        }
        return changed;
    }

    private static int nebulaBrightness(int pixel) {
        return (pixel >>> 16 & 255) + (pixel >>> 8 & 255) + (pixel & 255);
    }

    private static void saveNebulaMotion(Path directory, String kind, OrbitalUniverse universe, TextureTarget target,
                                         Matrix4f view, int[] blank, BufferedWriter receipt) throws IOException {
        var folder = Files.createDirectories(directory.resolve("motion"));
        int[] zero = nebulaFrame(universe, target, view, 0, false, OrbitalUniverse.NEBULA);
        int[] previous = zero;
        for (int frame = 0; frame < NEBULA_ATLAS_FPS * 3; frame++) {
            float time = (float) frame / NEBULA_ATLAS_FPS;
            int[] pixels = frame == 0 ? zero : nebulaFrame(universe, target, view, time, false, OrbitalUniverse.NEBULA);
            String file = String.format(Locale.ROOT, "frame-%03d.png", frame);
            if (nebulaChangedPixels(pixels, blank) < 24) throw new AssertionError("Missing " + kind + "/" + file);
            save(folder, file, pixels);
            receipt.write(String.format(Locale.ROOT, "%s/motion/%s\t%.6f\t%d\t%d%n", kind, file, time,
                    nebulaChangedPixels(pixels, zero), nebulaChangedPixels(pixels, previous)));
            previous = pixels;
        }
        boolean advanced = false;
        for (int time : new int[]{24, 72, 18_000}) {
            int[] pixels = nebulaFrame(universe, target, view, time, false, OrbitalUniverse.NEBULA);
            if (time == 18_000 && !Arrays.equals(pixels, zero)) throw new AssertionError("Nebula clock wrap changed " + kind);
            int changed = nebulaChangedPixels(pixels, zero);
            advanced |= changed > 0;
            String file = String.format(Locale.ROOT, "reference-%05ds.png", time);
            save(folder, file, pixels);
            receipt.write(String.format(Locale.ROOT, "%s/motion/%s\t%d\t%d\t%n", kind, file, time, changed));
        }
        if (!advanced) throw new AssertionError("Nebula animation stuck at phase zero for " + kind);
    }

    private static void quality(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        Vec3 eye = new Vec3(15, 12.12, 28);
        Vec3 aim = eye.add(Vec3.directionFromRotation(21.668f, 151.821f));
        var view = new Matrix4f().lookAt(eye.toVector3f(), aim.toVector3f(), new org.joml.Vector3f(0, 1, 0));
        var projection = new Matrix4f().perspective((float) Math.toRadians(70), WIDTH / (float) HEIGHT, .1f, 900);
        var fine = new Budget(0, 0, VolumeQuality.MEDIUM, 416);
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            qualityFrame(target, universe, view, projection, fine);
            if (!universe.uploaded()) Thread.sleep(10);
        } while (!universe.uploaded() && System.nanoTime() < deadline);
        if (!universe.uploaded()) throw new AssertionError("Quality comparison universe did not upload");
        int[] reference = qualityFrame(target, universe, view, projection, fine);
        save(output, "control.png", reference);
        String[] axes = {"universe", "cosmic-web", "galaxy-density", "galaxy-interior", "volume-samples"};
        try (var report = Files.newBufferedWriter(output.resolve("quality.tsv"))) {
            report.write("axis\tchanged_pixels\twidth\theight\tseed\ttime_s\tfield_state\teye\tyaw\tpitch\tfov\n");
            for (int axis = 0; axis < axes.length; axis++) {
                var coarse = new Budget(0, 0, axis == 4 ? VolumeQuality.VERY_LOW : VolumeQuality.MEDIUM, 416,
                        axis == 0 ? 4 : 0, axis == 1 ? 4 : 0, axis == 2 ? 4 : 0, axis == 3 ? 4 : 0,
                        0, 0, 0, 0, 0, 0, 0, true);
                qualityFrame(target, universe, view, projection, coarse);
                Thread.sleep(250);
                int[] raster = qualityFrame(target, universe, view, projection, coarse);
                int changed = 0;
                for (int i = 0; i < reference.length; i++) {
                    if ((reference[i] & 0xffffff) != (raster[i] & 0xffffff)) changed++;
                }
                if (changed == 0 || glGetError() != GL_NO_ERROR) {
                    throw new AssertionError("Production quality axis had no visible effect: " + axes[axis]);
                }
                save(output, axes[axis] + ".png", raster);
                report.write(String.format(Locale.ROOT, "%s\t%d\t%d\t%d\t%d\t1.375\tsimulated limit/100\t15,12.12,28\t151.821\t21.668\t70%n",
                        axes[axis], changed, WIDTH, HEIGHT, SEED));
                qualityFrame(target, universe, view, projection, fine);
                Thread.sleep(250);
                if (!Arrays.equals(reference, qualityFrame(target, universe, view, projection, fine))) {
                    throw new AssertionError("Restoring the prior quality changed the seeded universe: " + axes[axis]);
                }
            }
            int[] bloom = qualityFrame(target, universe, view, projection, fine, true);
            int changed = 0;
            for (int i = 0; i < reference.length; i++) {
                if ((reference[i] & 0xffffff) != (bloom[i] & 0xffffff)) changed++;
            }
            if (changed == 0 || OrbitalHdr.active() || glGetError() != GL_NO_ERROR) {
                throw new AssertionError("Local Bloom did not alter the LDR view independently of world HDR");
            }
            save(output, "pocket-bloom-without-world-hdr.png", bloom);
            report.write(String.format(Locale.ROOT, "local-bloom-without-world-hdr\t%d\t%d\t%d\t%d\t1.375\tsimulated limit/100\t15,12.12,28\t151.821\t21.668\t70%n",
                    changed, WIDTH, HEIGHT, SEED));
        }
        System.out.println("QUALITY PASSED: five independent cosmic axes, deterministic full-quality return and pocket-only LDR Bloom");
    }

    private record CosmicQualityShot(String axis, MacroAtlasView camera, float fov, float time, CosmicQuality alternate) {}

    private static void cosmicQuality(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        for (int offset = 0; offset < 16; offset++) {
            long seed = SEED + offset;
            var scene = new OrbitalCosmicScene(seed);
            var lens = scene.galaxies.stream().filter(galaxy -> switch (galaxy.type()) {
                case BLACK_HOLE, SUPERMASSIVE_BLACK_HOLE, QUASAR -> true;
                default -> false;
            }).max(Comparator.comparingDouble(OrbitalCosmicScene.Galaxy::radius));
            if (lens.isEmpty() || scene.nebulae.size() <= scene.primaryNebulaCount) continue;
            if (offset == 0) {
                cosmicQuality(output, target, universe, seed, scene, lens.get());
            } else {
                try (var specimenUniverse = new OrbitalUniverse(seed)) {
                    cosmicQuality(output, target, specimenUniverse, seed, scene, lens.get());
                }
            }
            return;
        }
        throw new AssertionError("No seed with both a gravity well and companion nebula in the cosmic-quality range from " + SEED);
    }

    private static void cosmicQuality(Path output, TextureTarget target, OrbitalUniverse universe, long seed,
                                      OrbitalCosmicScene scene, OrbitalCosmicScene.Galaxy lens) throws Exception {
        var boundary = OrbitalEffectTopology.get().anchors(OrbitalEffectTopology.Kind.MICROCOSM_BOUNDARY).getFirst();
        var center = boundary.position().toVector3f();
        var up = new Vector3f(0, 1, 0);
        var exterior = new MacroAtlasView("exterior", new Vector3f(center).add(0, 0, 2.05f * (float) boundary.aperture()), center, up);
        var interior = new MacroAtlasView("interior", new Vector3f(center).add(6, 3, 14), center, up);
        var nebula = scene.nebulae.stream().filter(body -> body.host() >= 0)
                .max(Comparator.comparingDouble(OrbitalUniverseOffscreen::nebulaSize)).orElseThrow();
        var cloud = cosmicQualityCamera("hosted-" + nebula.kind().name(), center, nebula.center(), nebulaSize(nebula));
        var companion = scene.nebulae.subList(scene.primaryNebulaCount, scene.nebulae.size()).stream()
                .max(Comparator.comparingDouble(OrbitalUniverseOffscreen::nebulaSize)).orElseThrow();
        var companionView = cosmicQualityCamera("companion-" + companion.kind().name(), center, companion.center(), nebulaSize(companion));
        var active = scene.galaxies.stream().filter(galaxy -> switch (galaxy.type()) {
            case ACTIVE_NUCLEUS, QUASAR, SUPERMASSIVE_BLACK_HOLE, PULSAR, STARBURST -> true;
            default -> false;
        }).max(Comparator.comparingDouble(OrbitalCosmicScene.Galaxy::radius)).orElse(lens);
        var activeView = cosmicQualityCamera(active.type().name(), center, active.center(), active.radius());
        var rare = scene.galaxies.stream().filter(galaxy -> !galaxy.type().isGalaxy() && galaxy != lens)
                .max(Comparator.comparingDouble(OrbitalCosmicScene.Galaxy::radius)).orElse(lens);
        var rareView = cosmicQualityCamera(rare.type().name(), center, rare.center(), rare.radius());
        var cluster = scene.stellarClusters.stream().max(Comparator.comparingInt(OrbitalStarClusters.Cluster::members)).orElseThrow();
        var clusterView = cosmicQualityCamera(cluster.kind().name() + "-cluster", center, cluster.center(), cluster.radius());
        var lensView = cosmicQualityCamera(lens.type().name() + "-lens", center, lens.center(), lens.radius());
        var timeline = new OrbitalCosmicEvents(scene, seed);
        var event = timeline.windows().stream().filter(window -> window.kind() == 1).findFirst().orElse(timeline.windows().getFirst());
        var eventView = cosmicQualityCamera("event-" + event.kind(), center,
                new Vector3f(event.x(), event.y(), event.z()), event.radius());
        float phase = 1.375f;
        float minimumDetail = .35f;
        var control = new CosmicQuality(1, true, 1, 1, true, 0, 1, 1, 1, true, 1);
        var shots = new CosmicQualityShot[]{
                new CosmicQualityShot("galaxy-types", exterior, 70, phase, new CosmicQuality(minimumDetail, true, 1, 1, true, 0, 1, 1, 1, true, 1)),
                new CosmicQualityShot("nebula-companions", companionView, 48, phase, new CosmicQuality(1, false, 1, 1, true, 0, 1, 1, 1, true, 1)),
                new CosmicQualityShot("nebula-layers", cloud, 48, phase, new CosmicQuality(1, true, minimumDetail, 1, true, 0, 1, 1, 1, true, 1)),
                new CosmicQualityShot("energetic-detail", activeView, 48, phase, new CosmicQuality(1, true, 1, minimumDetail, true, 0, 1, 1, 1, true, 1)),
                new CosmicQualityShot("special-phenomena", rareView, 48, phase, new CosmicQuality(1, true, 1, 1, false, 0, 1, 1, 1, true, 1)),
                new CosmicQualityShot("stellar-cluster-detail", clusterView, 48, phase, new CosmicQuality(1, true, 1, 1, true, 4, 1, 1, 1, true, 1)),
                new CosmicQualityShot("parallax", interior, 70, phase, new CosmicQuality(1, true, 1, 1, true, 0, minimumDetail, 1, 1, true, 1)),
                new CosmicQualityShot("boundary", exterior, 70, phase, new CosmicQuality(1, true, 1, 1, true, 0, 1, minimumDetail, 1, true, 1)),
                new CosmicQualityShot("lens", lensView, 48, phase, new CosmicQuality(1, true, 1, 1, true, 0, 1, 1, minimumDetail, true, 1)),
                new CosmicQualityShot("events", eventView, 48, event.peak(), new CosmicQuality(1, true, 1, 1, true, 0, 1, 1, 1, false, 1)),
                new CosmicQualityShot("color", exterior, 70, phase, new CosmicQuality(1, true, 1, 1, true, 0, 1, 1, 1, true, .65f))
        };
        var budget = OrbitalClientConfig.budget(OrbitalClientConfig.Quality.MEDIUM, 0).withCosmic(control);
        var warmupView = exterior.pose();
        var warmupProjection = motionProjection(70);
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            qualityFrame(target, universe, warmupView, warmupProjection, budget, phase, false);
            if (!universe.uploaded()) Thread.sleep(10);
        } while (!universe.uploaded() && System.nanoTime() < deadline);
        if (!universe.uploaded()) throw new AssertionError("The cosmic-quality universe did not upload");
        try (var report = Files.newBufferedWriter(output.resolve("quality.tsv"))) {
            report.write("axis\tseed\ttime_s\tquality\tmode\tbloom\twidth\theight\tview\teye_xyz\taim_xyz\tup_xyz\tfov_deg"
                    + "\tview_column_major\tprojection_column_major\tcontrol\talternate\ton_file\toff_file\tdiff_file"
                    + "\trgb_changed_pixels\tmean_absolute_rgb\trestored_exactly\n");
            for (var shot : shots) {
                var camera = shot.camera();
                var view = camera.pose();
                var projection = motionProjection(shot.fov());
                int[] on = qualityFrame(target, universe, view, projection, budget, shot.time(), false);
                int[] off = qualityFrame(target, universe, view, projection, budget.withCosmic(shot.alternate()), shot.time(), false);
                int changed = macroChangedPixels(on, off);
                boolean restored = Arrays.equals(on, qualityFrame(target, universe, view, projection, budget, shot.time(), false));
                String onFile = shot.axis() + "-on.png", offFile = shot.axis() + "-off.png", diffFile = shot.axis() + "-diff.png";
                save(output, onFile, on);
                save(output, offFile, off);
                save(output, diffFile, absoluteRgbDifference(on, off));
                report.write(String.format(Locale.ROOT, "%s\t%d\t%.6f\tMEDIUM\tldr\tfalse\t%d\t%d\t%s\t%s\t%s\t%s\t%.2f"
                                + "\t%s\t%s\t%s\t%s\t%s\t%s\t%s\t%d\t%.7f\t%b%n", shot.axis(), seed, shot.time(), WIDTH, HEIGHT,
                        camera.name(), coordinates(camera.eye()), coordinates(camera.aim()), coordinates(camera.up()), shot.fov(),
                        Arrays.toString(view.get(new float[16])), Arrays.toString(projection.get(new float[16])), control, shot.alternate(),
                        onFile, offFile, diffFile, changed, meanRgbChange(on, off), restored));
                if (changed == 0 || !restored || glGetError() != GL_NO_ERROR) {
                    throw new AssertionError("Cosmic quality axis did not visibly change and restore: " + shot.axis()
                            + " (pixels=" + changed + ", restored=" + restored + ")");
                }
            }
        }
        System.out.printf("COSMIC QUALITY PASSED: %d independent image differences and exact restores for seed %d%n", shots.length, seed);
    }

    private static MacroAtlasView cosmicQualityCamera(String name, Vector3f center, Vector3f local, float radius) {
        var aim = new Vector3f(center).add(local);
        var outward = local.lengthSquared() > .001f ? new Vector3f(local).normalize() : new Vector3f(0, 0, 1);
        var up = Math.abs(outward.y) < .95f ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, 1);
        return new MacroAtlasView(name, new Vector3f(aim).fma(Math.max(.85f, 3.4f * radius), outward), aim, up);
    }

    private static int[] absoluteRgbDifference(int[] first, int[] second) {
        var difference = new int[first.length];
        for (int i = 0; i < first.length; i++) {
            for (int shift = 0; shift <= 16; shift += 8) {
                difference[i] |= Math.abs((first[i] >>> shift & 255) - (second[i] >>> shift & 255)) << shift;
            }
        }
        return difference;
    }

    private static int[] qualityFrame(TextureTarget target, OrbitalUniverse universe, Matrix4f view, Matrix4f projection,
                                      Budget budget) {
        return qualityFrame(target, universe, view, projection, budget, false);
    }

    private static int[] qualityFrame(TextureTarget target, OrbitalUniverse universe, Matrix4f view, Matrix4f projection,
                                      Budget budget, boolean bloom) {
        return qualityFrame(target, universe, view, projection, budget, 1.375f, bloom);
    }

    private static int[] qualityFrame(TextureTarget target, OrbitalUniverse universe, Matrix4f view, Matrix4f projection,
                                      Budget budget, float seconds, boolean bloom) {
        prepareTarget(target, projection, false, false);
        universe.drawPocket(target, view, 0, seconds, .92f, .90f, .71f, 0x3f, true, bloom, budget);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
        return read();
    }

    private static void shellMask(Path output, TextureTarget target, ShaderInstance ring) throws Exception {
        var geometry = new BufferBuilder(1024);
        geometry.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        // Two test fixtures in clip space. Preserve the production flags for the first and last shell panels.
        for (int panel : new int[]{0, 23}) {
            float side = panel == 0 ? -.95f : .05f;
            int flags = panel * 64 + 32 + 12 + 1;
            geometry.vertex(side, -.8, 0).uv(0, flags).endVertex();
            geometry.vertex(side + .9f, -.8, 0).uv(6, flags).endVertex();
            geometry.vertex(side + .9f, .8, 0).uv(6, flags).endVertex();
            geometry.vertex(side, .8, 0).uv(0, flags).endVertex();
        }
        try (var mesh = new VertexBuffer(VertexBuffer.Usage.STATIC)) {
            mesh.bind();
            mesh.upload(geometry.end());
            VertexBuffer.unbind();
            int[] first = shellMaskFrame(target, ring, mesh, 1, .3f);
            int[] later = shellMaskFrame(target, ring, mesh, 1, 2.4f);
            int[] other = shellMaskFrame(target, ring, mesh, 1 << 23, .3f);
            int[] otherLater = shellMaskFrame(target, ring, mesh, 1 << 23, 2.4f);
            int left = 0, right = 0;
            for (int i = 0; i < first.length; i++) {
                boolean onLeft = i % WIDTH < WIDTH / 2;
                if (onLeft ? other[i] != otherLater[i] : first[i] != later[i]) {
                    throw new AssertionError("Inactive shell panel moved at " + i);
                }
                if (onLeft && first[i] != later[i]) left++;
                if (!onLeft && other[i] != otherLater[i]) right++;
            }
            if (left == 0 || right == 0 || glGetError() != GL_NO_ERROR) {
                throw new AssertionError("Expected motion on both selected shell panels");
            }
            save(output, "diagnostic-panel-00-active.png", first);
            save(output, "diagnostic-panel-23-active.png", other);
            System.out.printf("SHELL MASK PASSED: %d and %d moving pixels, inactive panels stayed fixed%n", left, right);
        }
    }

    private static int[] shellMaskFrame(TextureTarget target, ShaderInstance ring, VertexBuffer mesh,
                                        int transfer, float time) {
        var identity = new Matrix4f();
        prepareTarget(target, identity, false, false);
        ring.safeGetUniform("Mode").set(3);
        ring.safeGetUniform("PanelMask").set(1 | (1 << 23));
        ring.safeGetUniform("TransferMask").set(transfer);
        ring.safeGetUniform("LinearTarget").set(0);
        ring.safeGetUniform("Rail").set(time, 1, 0, 0);
        mesh.bind();
        try {
            mesh.drawWithShader(identity, identity, ring);
        } finally {
            VertexBuffer.unbind();
        }
        return read();
    }

    private record FixedView(String name, float x, float y, float z, float yaw, float pitch) {
        Matrix4f pose() {
            var look = Vec3.directionFromRotation(pitch, yaw);
            return new Matrix4f().lookAlong(look.toVector3f(), new org.joml.Vector3f(0, 1, 0)).translate(-x, -y, -z);
        }
    }

    private static void fixedViews(Path output, TextureTarget target, OrbitalUniverse universe,
                                   String mode, boolean daylight) throws Exception {
        var projection = new Matrix4f().perspective((float) Math.toRadians(70), WIDTH / (float) HEIGHT, .05f, 700);
        var cameras = new FixedView[]{
                new FixedView("front", 15, 12.12f, 28, 151.821f, 21.668f),
                new FixedView("boundary", 10, 5.12f, 22, 155.556f, 10.7f),
                new FixedView("interior", 7, 4.12f, 5, 125.538f, 28.239f),
                new FixedView("parallax-west", -29, 10, 24, -130, 14),
                new FixedView("parallax-east", 29, 10, 24, 130, 14),
                new FixedView("far", 152, 99.12f, 152, 135, 24.865f)
        };
        String sheet = "file\tseed\tstate\tload\tdetail\tphase\tbackground\tmode\twidth\theight\tfov\tnear\tfar"
                + "\tx\ty\tz\tyaw\tpitch\n";
        var metadata = new StringBuilder(sheet);
        // Keep the old diagnostic driver compilable against the frozen V4/V5 scene sources.
        var draw = pocketDraw();
        boolean bloom = mode.equals("bloom");
        long deadline = System.nanoTime() + 10_000_000_000L;
        var warmupPose = cameras[0].pose();
        do {
            prepareTarget(target, projection, false, daylight);
            draw.invoke(universe, target, warmupPose, 2, 0f, .91f, .9f, .66f, 0x3f, true, bloom);
            if (!universe.uploaded()) Thread.sleep(10);
        } while (!universe.uploaded() && System.nanoTime() < deadline);
        if (!universe.uploaded()) throw new AssertionError("The fixed-view universe did not upload");

        for (var camera : cameras) {
            prepareTarget(target, projection, false, daylight);
            draw.invoke(universe, target, camera.pose(), 2, 0f, .91f, .9f, .66f, 0x3f, true, bloom);
            String image = camera.name + ".png";
            save(output, image, read());
            fixedMetadata(metadata, camera, image, daylight, mode);
        }
        if (!daylight && mode.equals("ldr")) {
            var camera = cameras[0];
            var diagnostic = Files.createDirectories(output.resolve("diagnostics"));
            prepareTarget(target, projection, false, false);
            universe.draw(target, camera.pose(), 2, 0f, .91f, 0, 0, 0, true,
                    OrbitalUniverse.WEB | OrbitalUniverse.VOLUME);
            save(diagnostic, "macro-web.png", read());
            fixedMetadata(metadata, camera, "diagnostics/macro-web.png", false, "ldr-web-and-volume-only");
        }
        Files.writeString(output.resolve("views.tsv"), metadata);
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("OpenGL rejected a fixed-view pass");
    }

    private static void fixedMetadata(StringBuilder metadata, FixedView camera, String image, boolean daylight, String mode) {
        metadata.append(String.format(Locale.ROOT,
                "%s\t%d\tsimulated-visual-input\t100\t2\t0\t%s\t%s\t%d\t%d\t70\t0.05\t700\t%f\t%f\t%f\t%f\t%f%n",
                image, SEED, daylight ? "clear-bright" : "clear-dark", mode, WIDTH, HEIGHT,
                camera.x, camera.y, camera.z, camera.yaw, camera.pitch));
    }

    private record MacroAtlasView(String name, Vector3f eye, Vector3f aim, Vector3f up) {
        Matrix4f pose() {
            return new Matrix4f().lookAt(eye, aim, up);
        }
    }

    private static void macroAtlas(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        var boundary = OrbitalEffectTopology.get().anchors(OrbitalEffectTopology.Kind.MICROCOSM_BOUNDARY).getFirst();
        var center = boundary.position().toVector3f();
        float radius = (float) boundary.aperture();
        float outside = radius * 2.05f;
        float fov = 70, near = .05f, far = 700;
        var projection = new Matrix4f().perspective((float) Math.toRadians(fov), WIDTH / (float) HEIGHT, near, far);
        var up = new Vector3f(0, 1, 0);
        var polarUp = new Vector3f(0, 0, -1);
        var cameras = new MacroAtlasView[]{
                new MacroAtlasView("external-pos-x", new Vector3f(center).add(outside, 0, 0), center, up),
                new MacroAtlasView("external-neg-x", new Vector3f(center).add(-outside, 0, 0), center, up),
                new MacroAtlasView("external-pos-y", new Vector3f(center).add(0, outside, 0), center, polarUp),
                new MacroAtlasView("external-neg-y", new Vector3f(center).add(0, -outside, 0), center, polarUp),
                new MacroAtlasView("external-pos-z", new Vector3f(center).add(0, 0, outside), center, up),
                new MacroAtlasView("external-neg-z", new Vector3f(center).add(0, 0, -outside), center, up),
                interiorMacroView("interior-west", center, up, radius, -.22f),
                interiorMacroView("interior-center", center, up, radius, 0),
                interiorMacroView("interior-east", center, up, radius, .22f)
        };
        var budget = new Budget(VolumeQuality.MEDIUM.detail, VolumeQuality.MEDIUM.detail, VolumeQuality.MEDIUM, 416);
        long deadline = System.nanoTime() + 10_000_000_000L;
        var warmupPose = cameras[0].pose();
        do {
            qualityFrame(target, universe, warmupPose, projection, budget);
            if (!universe.uploaded()) Thread.sleep(10);
        } while (!universe.uploaded() && System.nanoTime() < deadline);
        if (!universe.uploaded()) throw new AssertionError("The macro atlas universe did not upload");

        prepareTarget(target, projection, false, false);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
        int[] background = read();
        int[][] frames = new int[cameras.length][];
        for (int i = 0; i < cameras.length; i++) {
            frames[i] = qualityFrame(target, universe, cameras[i].pose(), projection, budget);
        }
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("OpenGL rejected a macro atlas pass");

        int minimumChanged = Math.max(24, WIDTH * HEIGHT / 200);
        String projectionMatrix = Arrays.toString(projection.get(new float[16]));
        try (var report = Files.newBufferedWriter(output.resolve("views.tsv"))) {
            report.write("file\tseed\ttime_s\tmode\tbloom\twidth\theight\tfov_deg\tnear\tfar\tbackground_rgba"
                    + "\tuniverse_detail\tweb_detail\tgalaxy_density\tgalaxy_interior\tvolume_quality\tintensity"
                    + "\tboundary_strength\textraction\textractor_mask\ttrusted_depth\tpocket_radius\tpocket_center_xyz"
                    + "\teye_xyz\taim_xyz\tup_xyz\tview_column_major\tprojection_column_major"
                    + "\tchanged_from_background\tminimum_changed_from_other_views\n");
            for (int i = 0; i < cameras.length; i++) {
                var camera = cameras[i];
                int visible = macroChangedPixels(frames[i], background);
                if (visible < minimumChanged) throw new AssertionError("Blank macro atlas view: " + camera.name());
                int minimumOther = WIDTH * HEIGHT;
                for (int j = 0; j < cameras.length; j++) {
                    if (i == j) continue;
                    int difference = macroChangedPixels(frames[i], frames[j]);
                    if (difference < minimumChanged) {
                        throw new AssertionError("Macro atlas views match: " + camera.name() + " and " + cameras[j].name());
                    }
                    minimumOther = Math.min(minimumOther, difference);
                }
                String file = camera.name() + ".png";
                save(output, file, frames[i]);
                report.write(String.format(Locale.ROOT,
                        "%s\t%d\t1.375\tldr\tfalse\t%d\t%d\t%.2f\t%.2f\t%.2f\t0.019,0.026,0.044,1"
                                + "\t%d\t%d\t%d\t%d\t%s\t0.92\t0.90\t0.71\t0x3f\ttrue\t%.6f\t%s"
                                + "\t%s\t%s\t%s\t%s\t%s\t%d\t%d%n",
                        file, SEED, WIDTH, HEIGHT, fov, near, far, budget.universeDetail(), budget.webDetail(),
                        budget.galaxyDensity(), budget.galaxyInterior(), budget.volume(), radius, coordinates(center),
                        coordinates(camera.eye()), coordinates(camera.aim()), coordinates(camera.up()),
                        Arrays.toString(camera.pose().get(new float[16])), projectionMatrix, visible, minimumOther));
            }
        }
        System.out.printf("MACRO ATLAS PASSED: %d nonblank, distinct production LDR views%n", cameras.length);
    }

    private static MacroAtlasView interiorMacroView(String name, Vector3f center, Vector3f up, float radius,
                                                    float offset) {
        // Translate the eye and its aim together so the three frames differ by position alone.
        var eye = new Vector3f(center).add(offset * radius, .12f * radius, .39f * radius);
        return new MacroAtlasView(name, eye, new Vector3f(eye).add(0, 0, -radius), up);
    }

    private static int macroChangedPixels(int[] first, int[] second) {
        int changed = 0;
        for (int i = 0; i < first.length; i++) {
            if (((first[i] ^ second[i]) & 0xFFFFFF) != 0) changed++;
        }
        return changed;
    }

    private static void seedAtlas(Path output, TextureTarget target) throws Exception {
        int candidateCount = 128, samplesPerTendency = 2;
        var seeds = new EnumMap<OrbitalUniverseProfile.Tendency, ArrayList<Long>>(OrbitalUniverseProfile.Tendency.class);
        for (var tendency : OrbitalUniverseProfile.Tendency.values()) seeds.put(tendency, new ArrayList<>());
        for (int offset = 0; offset < candidateCount; offset++) {
            long seed = SEED + offset;
            var group = seeds.get(OrbitalUniverseProfile.fromSeed(seed).tendency());
            if (group.size() < samplesPerTendency) group.add(seed);
        }
        for (var group : seeds.entrySet()) {
            if (group.getValue().size() != samplesPerTendency) {
                throw new AssertionError("Not enough seed atlas samples for " + group.getKey() + " from " + SEED);
            }
        }

        var boundary = OrbitalEffectTopology.get().anchors(OrbitalEffectTopology.Kind.MICROCOSM_BOUNDARY).getFirst();
        var center = boundary.position().toVector3f();
        float radius = (float) boundary.aperture();
        float fov = 70, near = .05f, far = 700;
        var camera = new MacroAtlasView("external-pos-z", new Vector3f(center).add(0, 0, radius * 2.05f),
                center, new Vector3f(0, 1, 0));
        var view = camera.pose();
        var projection = new Matrix4f().perspective((float) Math.toRadians(fov), WIDTH / (float) HEIGHT, near, far);
        var viewMatrix = Arrays.toString(view.get(new float[16]));
        var projectionMatrix = Arrays.toString(projection.get(new float[16]));
        var quality = OrbitalClientConfig.Quality.MEDIUM;
        var budget = OrbitalClientConfig.budget(quality, 0);
        prepareTarget(target, projection, false, false);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
        int[] background = read();
        int minimumChanged = Math.max(24, WIDTH * HEIGHT / 200);
        var frames = new ArrayList<int[]>();
        try (var report = Files.newBufferedWriter(output.resolve("seeds.tsv"))) {
            report.write("file\tseed\ttendency\tsample\tfirst_candidate_seed\tcandidate_count\tquality\tvolume_quality"
                    + "\tuniverse_detail\tweb_detail\tgalaxy_density_detail\tgalaxy_interior_detail\ttime_s\tmode\tbloom"
                    + "\twidth\theight\tfov_deg\tnear\tfar\tview\teye_xyz\taim_xyz\tup_xyz\tview_column_major\tprojection_column_major"
                    + "\tmatter_density\tgalaxy_formation\tcluster_scale\tfilament_density\tvoid_scale\tnebula_formation"
                    + "\tenergetic_chance\ttemperature\tdust_density\tactivity\tscale_mapping\trare_budget"
                    + "\tgalaxies\tprimary_galaxies\tstars\tfilaments\tvoids\tnebulae\tstellar_clusters"
                    + "\tchanged_from_background\tminimum_changed_from_previous_seeds\n");
            for (var group : seeds.entrySet()) {
                var tendency = group.getKey();
                int sample = 0;
                for (long seed : group.getValue()) {
                    String file = String.format(Locale.ROOT, "%s-%02d.png", tendency.name().toLowerCase(Locale.ROOT), ++sample);
                    int[] pixels;
                    try (var universe = new OrbitalUniverse(seed)) {
                        long deadline = System.nanoTime() + 10_000_000_000L;
                        do {
                            pixels = qualityFrame(target, universe, view, projection, budget);
                            if (!universe.uploaded()) Thread.sleep(10);
                        } while (!universe.uploaded() && System.nanoTime() < deadline);
                        if (!universe.uploaded()) throw new AssertionError("Seed atlas universe did not upload: " + seed);
                    }
                    if (glGetError() != GL_NO_ERROR) throw new AssertionError("Seed atlas GL error: " + seed);
                    int visible = macroChangedPixels(pixels, background);
                    if (visible < minimumChanged) throw new AssertionError("Blank seed atlas view: " + seed);
                    int minimumPrevious = WIDTH * HEIGHT;
                    for (var previous : frames) {
                        minimumPrevious = Math.min(minimumPrevious, macroChangedPixels(pixels, previous));
                    }
                    if (minimumPrevious < minimumChanged) throw new AssertionError("Repeated seed atlas view: " + seed);
                    var profile = OrbitalUniverseProfile.fromSeed(seed);
                    var scene = new OrbitalCosmicScene(seed);
                    save(output, file, pixels);
                    report.write(String.format(Locale.ROOT,
                            "%s\t%d\t%s\t%d\t%d\t%d\t%s\t%s\t%d\t%d\t%d\t%d\t1.375\tldr\tfalse"
                                    + "\t%d\t%d\t%.2f\t%.2f\t%.2f\t%s\t%s\t%s\t%s\t%s\t%s"
                                    + "\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%.6f\t%d"
                                    + "\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%s%n",
                            file, seed, tendency, sample, SEED, candidateCount, quality, budget.volume(), budget.universeDetail(),
                            budget.webDetail(), budget.galaxyDensity(), budget.galaxyInterior(), WIDTH, HEIGHT, fov, near, far,
                            camera.name(), coordinates(camera.eye()), coordinates(camera.aim()), coordinates(camera.up()),
                            viewMatrix, projectionMatrix, profile.matterDensity(), profile.galaxyFormation(), profile.clusterScale(),
                            profile.filamentDensity(), profile.voidScale(), profile.nebulaFormation(), profile.energeticChance(),
                            profile.temperature(), profile.dustDensity(), profile.activity(), profile.scaleMapping(), profile.rareBudget(),
                            scene.galaxies.size(), scene.primaryCount, scene.stars.length, scene.network.size(), scene.voidRegions.size(),
                            scene.nebulae.size(), scene.stellarClusters.size(), visible,
                            frames.isEmpty() ? "" : Integer.toString(minimumPrevious)));
                    frames.add(pixels);
                }
            }
        }
        System.out.printf("SEED ATLAS PASSED: %d nonblank, distinct production LDR views across %d tendencies%n",
                frames.size(), seeds.size());
    }

    private static void cosmicMotion(Path output, TextureTarget target, OrbitalUniverse universe,
                                     boolean recordAllEvents) throws Exception {
        var timeline = new OrbitalCosmicEvents(new OrbitalCosmicScene(SEED), SEED);
        String[] kinds = {"stellar-brightening", "cloud-ionization", "core-activity", "cluster-current", "remnant"};
        var selected = new OrbitalCosmicEvents.Window[kinds.length];
        for (var window : timeline.windows()) {
            if (selected[window.kind()] == null) selected[window.kind()] = window;
        }
        var boundary = OrbitalEffectTopology.get().anchors(OrbitalEffectTopology.Kind.MICROCOSM_BOUNDARY).getFirst();
        var center = boundary.position().toVector3f();
        var up = new Vector3f(0, 1, 0);
        var macro = new MacroAtlasView("macro", new Vector3f(center).add(0, 0, (float) boundary.aperture() * 2.05f),
                center, up);
        var budget = OrbitalClientConfig.budget(OrbitalClientConfig.Quality.MEDIUM, 0);
        var macroView = macro.pose();
        var macroProjection = motionProjection(70);
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            qualityFrame(target, universe, macroView, macroProjection, budget, 0, false);
            if (!universe.uploaded()) Thread.sleep(10);
        } while (!universe.uploaded() && System.nanoTime() < deadline);
        if (!universe.uploaded()) throw new AssertionError("The cosmic motion universe did not upload");

        int events = 0;
        try (var frames = Files.newBufferedWriter(output.resolve("motion.tsv"));
             var cues = Files.newBufferedWriter(output.resolve("events.tsv"));
             var cameras = Files.newBufferedWriter(output.resolve("cameras.tsv"))) {
            frames.write("file\tcamera\ttime_s\tkind\tevent_intensity\tchanged_from_reference\n");
            cues.write("camera\tkind\tstart_s\tpeak_s\tend_s\tlocal_center_xyz\tradius\tamplitude\tregion_radius_px"
                    + "\tpeak_from_start_region_px\tpeak_from_end_region_px\n");
            cameras.write("camera\tseed\tquality\tmode\tbloom\tbackground\twidth\theight\tfov_deg\tnear\tfar"
                    + "\teye_xyz\taim_xyz\tup_xyz\tview_column_major\tprojection_column_major\n");
            recordMotionCamera(cameras, macro, macroProjection, 70);
            // Use a step exactly representable on both sides of the float clock boundary.
            float period = 18_000, step = 1f / 16;
            float quietTime = Math.min(24, timeline.windows().getFirst().start() * .5f);
            float[] quietTimes = {0, quietTime, period - step, period, step, period + step};
            String[] quietFiles = {"quiet-start", "quiet-later", "wrap-before", "wrap-exact", "wrap-after", "wrap-after-next-cycle"};
            int[][] quiet = new int[quietTimes.length][];
            for (int i = 0; i < quietTimes.length; i++) {
                float time = quietTimes[i];
                if (timeline.sample(time).kind() != -1) throw new AssertionError("Expected a quiet sample at " + time);
                quiet[i] = qualityFrame(target, universe, macroView, macroProjection, budget, time, false);
                saveMotionFrame(output, frames, macro, quietFiles[i] + ".png", timeline, time, quiet[i], quiet[0]);
            }
            if (!Arrays.equals(quiet[0], quiet[3]) || !Arrays.equals(quiet[4], quiet[5])) {
                throw new AssertionError("The production pocket clock changed at the cycle boundary");
            }
            if (macroChangedPixels(quiet[0], quiet[1]) < 24) throw new AssertionError("Quiet-age motion did not advance");
            double before = meanRgbChange(quiet[2], quiet[0]);
            double after = meanRgbChange(quiet[0], quiet[4]);
            if (before > Math.max(1.0, 4 * after)) throw new AssertionError("Discontinuous pocket motion at cycle boundary: " + before);
            Files.writeString(output.resolve("wrap.tsv"), String.format(Locale.ROOT,
                    "before_to_zero_mean_rgb\tzero_to_after_mean_rgb\tcrossing_mean_rgb%n%.6f\t%.6f\t%.6f%n",
                    before, after, meanRgbChange(quiet[2], quiet[4])));

            for (int kind = 0; kind < kinds.length; kind++) {
                var window = selected[kind];
                if (window == null) continue;
                float start = window.start(), peak = window.peak(), end = window.end();
                if (timeline.sample(start).kind() != -1 || timeline.sample(end).kind() != -1
                        || timeline.sample(peak).kind() != kind || timeline.sample(peak).intensity() <= 0) {
                    throw new AssertionError("Event envelope did not rise and return to silence: " + kinds[kind]);
                }
                var local = new Vector3f(window.x(), window.y(), window.z());
                var focus = new Vector3f(center).add(local);
                var outward = local.lengthSquared() > .001f ? new Vector3f(local).normalize() : new Vector3f(0, 0, 1);
                float distance = Math.max(.85f, 3.4f * window.radius());
                var camera = new MacroAtlasView(kinds[kind], new Vector3f(focus).fma(distance, outward), focus,
                        Math.abs(outward.y) < .95f ? up : new Vector3f(0, 0, 1));
                var view = camera.pose();
                var projection = motionProjection(48);
                recordMotionCamera(cameras, camera, projection, 48);
                int[] initial = qualityFrame(target, universe, view, projection, budget, start, false);
                int[] maximum = qualityFrame(target, universe, view, projection, budget, peak, false);
                int[] finalFrame = qualityFrame(target, universe, view, projection, budget, end, false);
                saveMotionFrame(output, frames, camera, camera.name() + "-start.png", timeline, start, initial, initial);
                saveMotionFrame(output, frames, camera, camera.name() + "-peak.png", timeline, peak, maximum, initial);
                saveMotionFrame(output, frames, camera, camera.name() + "-end.png", timeline, end, finalFrame, initial);
                int regionRadius = Math.max(8, (int) Math.ceil(.5 * HEIGHT * projection.m11() * window.radius()
                        / Math.sqrt(distance * distance - window.radius() * window.radius())));
                int peakFromStart = centralChangedPixels(initial, maximum, regionRadius);
                int peakFromEnd = centralChangedPixels(finalFrame, maximum, regionRadius);
                if (peakFromStart < 24 || peakFromEnd < 24) {
                    throw new AssertionError("No event-region motion in " + camera.name());
                }
                cues.write(String.format(Locale.ROOT, "%s\t%d\t%.6f\t%.6f\t%.6f\t%s\t%.6f\t%.6f\t%d\t%d\t%d%n",
                        camera.name(), kind, start, peak, end, coordinates(local), window.radius(), window.amplitude(),
                        regionRadius, peakFromStart, peakFromEnd));
                if (events < 2 || recordAllEvents) {
                    String folder = switch (events) {
                        case 0 -> "continuous";
                        case 1 -> "continuous-secondary";
                        default -> "continuous-" + camera.name();
                    };
                    Files.createDirectories(output.resolve(folder));
                    for (int frame = 0; frame < 36; frame++) {
                        float time = frame < 35 ? start + (end - start) * (frame / 35f) : end;
                        int[] pixels = qualityFrame(target, universe, view, projection, budget, time, false);
                        String file = String.format(Locale.ROOT, "%s/frame-%03d.png", folder, frame);
                        saveMotionFrame(output, frames, camera, file, timeline, time, pixels, initial);
                    }
                }
                events++;
            }
        }
        if (events < 2) throw new AssertionError("At least two event types are required for cosmic motion");
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("OpenGL rejected a cosmic motion pass");
        System.out.printf("COSMIC MOTION PASSED: %d event types, %d 36-frame sequences and a continuous clock boundary%n",
                events, recordAllEvents ? events : 2);
    }

    private static Matrix4f motionProjection(float fov) {
        return new Matrix4f().perspective((float) Math.toRadians(fov), WIDTH / (float) HEIGHT, .05f, 700);
    }

    private static void recordMotionCamera(BufferedWriter cameras, MacroAtlasView camera, Matrix4f projection, float fov)
            throws IOException {
        cameras.write(String.format(Locale.ROOT, "%s\t%d\tMEDIUM\tldr\tfalse\tclear-dark\t%d\t%d\t%.2f\t0.05\t700"
                        + "\t%s\t%s\t%s\t%s\t%s%n", camera.name(), SEED, WIDTH, HEIGHT, fov, coordinates(camera.eye()),
                coordinates(camera.aim()), coordinates(camera.up()), Arrays.toString(camera.pose().get(new float[16])),
                Arrays.toString(projection.get(new float[16]))));
    }

    private static void saveMotionFrame(Path output, BufferedWriter report, MacroAtlasView view, String file,
                                        OrbitalCosmicEvents timeline, float time, int[] pixels, int[] reference)
            throws IOException {
        save(output, file, pixels);
        var sample = timeline.sample(time);
        report.write(String.format(Locale.ROOT, "%s\t%s\t%.6f\t%d\t%.6f\t%d%n",
                file, view.name(), time, sample.kind(), sample.intensity(), macroChangedPixels(pixels, reference)));
    }

    private static int centralChangedPixels(int[] first, int[] second, int radius) {
        int changes = 0;
        int centerX = WIDTH / 2, centerY = HEIGHT / 2;
        int radiusSquared = radius * radius;
        for (int y = Math.max(0, centerY - radius); y < Math.min(HEIGHT, centerY + radius); y++) {
            for (int x = Math.max(0, centerX - radius); x < Math.min(WIDTH, centerX + radius); x++) {
                int dx = x - centerX, dy = y - centerY;
                int pixel = x + y * WIDTH;
                if (dx * dx + dy * dy < radiusSquared && ((first[pixel] ^ second[pixel]) & 0xFFFFFF) != 0) changes++;
            }
        }
        return changes;
    }

    private static double meanRgbChange(int[] first, int[] second) {
        long difference = 0;
        for (int i = 0; i < first.length; i++) {
            for (int shift = 0; shift <= 16; shift += 8) {
                difference += Math.abs((first[i] >>> shift & 255) - (second[i] >>> shift & 255));
            }
        }
        return difference / (3.0 * first.length);
    }

    private static java.lang.reflect.Method pocketDraw() throws NoSuchMethodException {
        return OrbitalUniverse.class.getDeclaredMethod("drawPocket", RenderTarget.class, Matrix4f.class,
                int.class, float.class, float.class, float.class, float.class, int.class, boolean.class, boolean.class);
    }

    private static void optics(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        var draw = OrbitalUniverse.class.getDeclaredMethod("drawPocket", RenderTarget.class, Matrix4f.class,
                int.class, float.class, float.class, float.class, float.class, int.class, boolean.class, boolean.class,
                float.class, float.class);
        var projection = new Matrix4f().perspective((float) Math.toRadians(63), WIDTH / (float) HEIGHT, .1f, 700);
        float radius = 22.5f;
        float distance = 70;
        int rim = (int) (WIDTH * .5 + HEIGHT * .5 * projection.m11() * radius
                / Math.sqrt(distance * distance - radius * radius));
        var pose = new Matrix4f().translation(0, 0, -distance);
        opticalBackground(target, projection, rim);
        int[] host = read();
        draw.invoke(universe, target, pose, 2, 0f, 0f, .9f, .8f, 0x3f, true, false, 0f, 0f);
        int[] disabled = read();
        float[] depth = readDepth();
        opticalBackground(target, projection, rim);
        draw.invoke(universe, target, pose, 2, 0f, 0f, .9f, .8f, 0x3f, true, false, 1f, 0f);
        int[] enabled = read();
        if (!Arrays.equals(depth, readDepth())) throw new AssertionError("Refraction changed scene depth");
        int differences = 0;
        for (int i = 0; i < enabled.length; i++) {
            if (enabled[i] == disabled[i]) continue;
            differences++;
            int red = enabled[i] >> 16 & 255;
            if (disabled[i] == host[i] || red > (disabled[i] >> 16 & 255) + 22) {
                throw new AssertionError("Refraction escaped the rim or included foreground color at " + i);
            }
        }
        if (differences == 0) throw new AssertionError("Refraction did not move the patterned background");
        save(output, "diagnostic-refraction-disabled.png", disabled);
        save(output, "diagnostic-refraction-enabled.png", enabled);

        opticalBackground(target, projection, rim);
        draw.invoke(universe, target, pose, 2, 0f, 0f, .9f, .8f, 0x3f, false, false, 0f, 0f);
        int[] proxy = read();
        float[] proxyDepth = readDepth();
        opticalBackground(target, projection, rim);
        draw.invoke(universe, target, pose, 2, 0f, 0f, .9f, .8f, 0x3f, false, false, 1f, 0f);
        if (!Arrays.equals(proxy, read()) || !Arrays.equals(proxyDepth, readDepth())) {
            throw new AssertionError("Refraction changed the no-snapshot proxy");
        }

        var origin = new Vec3(29_000_000.5, 180.25, -29_000_000.5);
        var relative = origin.subtract(origin.add(0, 0, distance));
        opticalBackground(target, projection, rim);
        draw.invoke(universe, target, new Matrix4f().translation(relative.toVector3f()), 2,
                0f, 0f, .9f, .8f, 0x3f, true, false, 1f, 0f);
        if (!Arrays.equals(enabled, read()) || !Arrays.equals(depth, readDepth()) || glGetError() != GL_NO_ERROR) {
            throw new AssertionError("The camera-relative domain changed at large coordinates");
        }
        System.out.println("OPTICS PASSED: " + differences + " patterned background pixels, scene depth and proxy preserved");

        var galaxyPose = new FixedView("lens", 29, 10, 24, 130, 14).pose();
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            prepareTarget(target, projection, false, true);
            draw.invoke(universe, target, galaxyPose, 0, 0f, .91f, .9f, .66f, 0x3f, true, false, 0f, 0f);
            if (!universe.uploaded()) Thread.sleep(10);
        } while (!universe.uploaded() && System.nanoTime() < deadline);
        if (!universe.uploaded()) throw new AssertionError("The lens scene did not upload");
        int[] straight = read();
        float[] straightDepth = readDepth();
        prepareTarget(target, projection, false, true);
        draw.invoke(universe, target, galaxyPose, 0, 0f, .91f, .9f, .66f, 0x3f, true, false, 0f, 1f);
        int[] lensed = read();
        if (Arrays.equals(straight, lensed) || !Arrays.equals(straightDepth, readDepth())) {
            throw new AssertionError("Galaxy lensing must change emitted light while preserving depth");
        }
        save(output, "galactic-lens-disabled.png", straight);
        save(output, "galactic-lens-enabled.png", lensed);
        System.out.println("LENS PASSED: emitted radiance changed without a depth change");
    }

    private static void opticalBackground(TextureTarget target, Matrix4f projection, int rim) {
        prepareTarget(target, projection, false, false);
        for (int x = 0; x < WIDTH; x += 12) {
            RenderSystem.enableScissor(x, 0, Math.min(6, WIDTH - x), HEIGHT);
            RenderSystem.clearColor(0, .68f, .83f, 1);
            RenderSystem.clear(GL_COLOR_BUFFER_BIT, false);
        }
        RenderSystem.enableScissor(rim, HEIGHT / 3, 2, HEIGHT / 3);
        RenderSystem.clearColor(1, 0, 0, 1);
        RenderSystem.clearDepth(.992f);
        RenderSystem.depthMask(true);
        RenderSystem.clear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT, false);
        RenderSystem.depthMask(false);
        RenderSystem.clearDepth(1);
        RenderSystem.disableScissor();
    }

    private static float[] readDepth() {
        var buffer = MemoryUtil.memAllocFloat(WIDTH * HEIGHT);
        try {
            glReadPixels(0, 0, WIDTH, HEIGHT, GL_DEPTH_COMPONENT, GL_FLOAT, buffer);
            var pixels = new float[buffer.remaining()];
            buffer.get(pixels);
            return pixels;
        } finally {
            MemoryUtil.memFree(buffer);
        }
    }

    private static void boundaryMotion(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        var projection = new Matrix4f().perspective((float) Math.toRadians(70), WIDTH / (float) HEIGHT, .05f, 700);
        var draw = pocketDraw();
        var sequence = new StringBuilder("frame\tx\ty\tz\tyaw\tpitch\n");
        int frames = 61;
        for (int frame = 0; frame < frames; frame++) {
            // The live fixture traverses the same radial route at twice the spatial sampling rate.
            float z = 32 - frame * .47f;
            var camera = new FixedView("crossing", z * .39f, 5.12f, z, 158.694f, 7);
            var pose = camera.pose();
            long deadline = System.nanoTime() + 10_000_000_000L;
            do {
                prepareTarget(target, projection, false, true);
                draw.invoke(universe, target, pose, 2, 0f, .91f, .9f, .66f, 0x3f, true, false);
                if (!universe.uploaded()) Thread.sleep(10);
            } while (!universe.uploaded() && System.nanoTime() < deadline);
            if (!universe.uploaded()) throw new AssertionError("The boundary sequence did not upload");
            save(output, String.format(Locale.ROOT, "crossing-%03d.png", frame), read());
            sequence.append(String.format(Locale.ROOT, "%d\t%f\t%f\t%f\t%f\t%f%n",
                    frame, camera.x, camera.y, camera.z, camera.yaw, camera.pitch));
        }
        Files.writeString(output.resolve("motion.tsv"), sequence);
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("OpenGL rejected a boundary sequence pass");
    }

    private static void pocket(Path output, TextureTarget target, OrbitalUniverse universe) throws Exception {
        var draw = pocketDraw();
        var projection = new Matrix4f().perspective((float) Math.toRadians(63), WIDTH / (float) HEIGHT, .1f, 700);
        var external = new Matrix4f().translation(0, 0, -70);
        RenderSystem.depthFunc(GL_LESS);
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            prepareTarget(target, projection, false, true);
            draw.invoke(universe, target, external, 1, 0f, .91f, .9f, .66f, 0x3f, true, false);
            if (!universe.uploaded()) Thread.sleep(10);
        } while (!universe.uploaded() && System.nanoTime() < deadline);
        if (!universe.uploaded()) throw new AssertionError("The V5 galaxy scene did not upload");
        var daylight = readComposite(target);
        int[] day = daylight.colors();
        prepareTarget(target, projection, false, false);
        draw.invoke(universe, target, external, 1, 0f, .91f, .9f, .66f, 0x3f, true, false);
        int[] night = read();
        int x = WIDTH / 2, y = HEIGHT / 2;
        int center = y * WIDTH + x;
        if (day[center] != night[center] || day[0] == night[0])
            throw new AssertionError("The host color changed a complete domain ray or the pass extended past its boundary");
        double radius = OrbitalCosmicScene.RADIUS;
        double tangent = projection.m00() * radius / Math.sqrt(70 * 70 - radius * radius);
        int grazing = y * WIDTH + (int) (WIDTH * .5 * (1 - .89 * tangent));
        if (day[grazing] == day[0] || day[grazing] == night[grazing] || daylight.depth()[grazing] != 1.0f)
            throw new AssertionError("A grazing ray must blend with the host while keeping its world depth");
        if (glGetInteger(GL_DEPTH_FUNC) != GL_LESS) throw new AssertionError("Pocket changed the caller's depth function");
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

    static Matrix4f galaxyCamera(OrbitalCosmicScene.Galaxy galaxy, float angle, float distance,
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
            if (!type.isGalaxy()) continue;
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

    private static void extractionChannels(Path out, TextureTarget target, OrbitalUniverse universe, ShaderInstance light)
            throws Exception {
        var port = OrbitalEffectTopology.get().paths(OrbitalEffectTopology.Kind.ENERGY_EXTRACTION_PORT).getFirst();
        Vec3 lip = port.points().getLast(), center = lip.scale(.82), eye = center.add(7, 5, 10);
        for (int i = 0; i < 240 && !universe.uploaded(); i++) {
            installationFrame(null, "warmup", target, universe, light, eye, center, 42, 1, Set.of(), 0);
            Thread.sleep(16);
        }
        if (!universe.uploaded()) throw new AssertionError("Transport source unavailable");
        for (int load : new int[]{20, 100}) {
            var path = Files.createDirectories(out.resolve("load-" + load));
            var receipt = new VisualState(BlockPos.ZERO, SEED, load == 100 ? "limit" : "stable", true, 8, load,
                    Math.max(1, 64 * load / 100), 12, 0, 0, -1, 1 << port.index(), 0xff, 0xffffff, -1,
                    1, 1, 7, 1, true, true, true, true, null, OrbitalDrives.legacy(0, true, 8, load),
                    0, 1, 64 * load / 100, 0, false, false, 400);
            for (int i = 0; i < 32; i++)
                installationFrame(path, String.format(Locale.ROOT, "%03d", i), target, universe, light, eye, center,
                        42, 1, Set.of(EXTRACTION), 0, i / 12f, false, receipt, false, false);
        }
    }

    private static void celestialComposition(Path output, TextureTarget target, OrbitalUniverse universe, String mode)
            throws Exception {
        record Shot(String name, Vec3 eye, Vec3 aim) {}
        var shots = java.util.List.of(new Shot("external", new Vec3(48, 37, 64), Vec3.ZERO),
                new Shot("middle", new Vec3(15, 12.12, 28), Vec3.ZERO),
                new Shot("near-core", new Vec3(-3.2, 3.8, 6.9), Vec3.ZERO),
                new Shot("inside-north", new Vec3(2, 1, 4), new Vec3(1, 2, -16)),
                new Shot("inside-east", new Vec3(2, 1, 4), new Vec3(20, 4, 2)),
                new Shot("inside-up", new Vec3(2, 1, 4), new Vec3(-3, 19, 1)));
        boolean enhanced = mode.equals("hdr");
        var budget = new Budget(enhanced ? 0 : 2, enhanced ? 0 : 2,
                enhanced ? VolumeQuality.ULTRA : VolumeQuality.MEDIUM, 416);
        var projection = new Matrix4f().perspective((float)Math.toRadians(70), WIDTH/(float)HEIGHT, .05f, 700);
        for (int i=0; !universe.ready() && i<600; i++) Thread.sleep(20);
        if (!universe.uploaded()) throw new AssertionError("No baked catalogue");
        try (var poses = Files.newBufferedWriter(output.resolve("cameras.tsv"));
             var choices = Files.newBufferedWriter(output.resolve("selection.tsv"))) {
            poses.write("view\teye\taim\tseed\tfov\tseconds\tselected\tgpu_ns\n");
            choices.write("view\tid\tclass\tcenter\tradius\tview_depth\tpixels\tweight\topacity\n");
            for (var shot : shots) {
                var view = new Matrix4f().lookAt(shot.eye.toVector3f(),shot.aim.toVector3f(),new org.joml.Vector3f(0,1,0));
                int query=glGenQueries();
                try {
                    for(int rep=0; rep<18; rep++) {
                        prepareTarget(target,projection,false,false);
                        glBeginQuery(GL_TIME_ELAPSED,query);
                        universe.drawPocket(target,view,2,0,.92f,.90f,.71f,0x3f,true,false,budget);
                        glEndQuery(GL_TIME_ELAPSED);
                        long gpu=org.lwjgl.opengl.GL33.glGetQueryObjectui64(query,GL_QUERY_RESULT);
                        if(rep<3) continue;
                        var selection = universe.detailSelection();
                        if (rep == 3) {
                            for (int i=0; i<selection.count(); i++) {
                                var s=selection.visible[i];
                                choices.write(String.format(Locale.ROOT,"%s\t%d\t%s\t%.6f,%.6f,%.6f\t%.6f\t%.6f\t%.4f\t%.6f\t%.6f%n",
                                        shot.name,s.id,s.subject.getClass().getSimpleName(),s.position.x,s.position.y,s.position.z,
                                        s.subject.radius(),s.depth,s.pixels,s.weight,s.opacity));
                            }
                        }
                        if(gpu<=0) throw new AssertionError("Empty composition query");
                        poses.write(String.format(Locale.ROOT,"%s\t%s\t%s\t%d\t70\t0\t%d\t%d%n",
                                shot.name,shot.eye,shot.aim,SEED,selection.count(),gpu));
                    }
                    glBindFramebuffer(GL_READ_FRAMEBUFFER,target.frameBufferId);
                    save(output,shot.name+".png",read());
                } finally { glDeleteQueries(query); }
            }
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
        var topology = OrbitalEffectTopology.get();
        int extractors = name.equals("extractor") ? 1 << topology.paths(OrbitalEffectTopology.Kind.ENERGY_EXTRACTION_PORT).getFirst().index() : 0x3f;
        int nodes = name.equals("node") ? 1 << topology.anchors(OrbitalEffectTopology.Kind.DYSON_NODE_CENTER).get(1).index() : 0xff;
        int shells = name.equals("shell") ? 1 << topology.anchors(OrbitalEffectTopology.Kind.DYSON_SHELL_SURFACE).getFirst().index() : 0xffffff;
        int clusters = name.equals("compute") ? 1 << topology.anchors(OrbitalEffectTopology.Kind.COMPUTE_CLUSTER).getFirst().index() : -1;
        int intakes = name.equals("capture") ? 1 : 0x55;
        var receipt = new VisualState(BlockPos.ZERO, SEED, "limit", true, 8, 100, 64, 12, 0, 0, -1,
                extractors, nodes, shells, clusters, intakes, intakes, 7, 1, true, true, true, true, null,
                OrbitalDrives.legacy(0, true, 8, 100), 0, 1, 64, 0, false, false, 400);
        installationFrame(dir, name, target, universe, light, eye, at, fov, detail, passes, universeLayers,
                time, occluder, receipt, false, false);
    }

    private static VisualState simulatedLimit() {
        return new VisualState(BlockPos.ZERO, SEED, "limit", true, 8, 100, 64, 32, 0, 0, -1,
                0x3f, 0xff, 0xffffff, -1, 0x0f, 1, 7, 1, true, true, true, true, null,
                OrbitalDrives.legacy(0, true, 8, 100), 0xffffff, 1, 64, 0, false, false, 400);
    }

    private static void composition(Path output, TextureTarget target, OrbitalUniverse universe, ShaderInstance light,
                                    boolean daylight) throws Exception {
        var receipt = simulatedLimit();
        var passes = Set.of(OrbitalInstallationEffects.Pass.values());
        var cameras = new FixedView[]{
                new FixedView("front", 15, 12.12f, 28, 151.821f, 21.668f),
                new FixedView("far", -111.527f, 125.438f, 166.912f, -146.25f, 32),
                new FixedView("intake", 173, 44, 49, 112, 41)
        };
        var fixed = cameras[0];
        var eye = new Vec3(fixed.x, fixed.y, fixed.z);
        var at = eye.add(Vec3.directionFromRotation(fixed.pitch, fixed.yaw));
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            installationFrame(null, "warmup", target, universe, light, eye, at, 70, 2, passes,
                    OrbitalUniverse.ALL_LAYERS, 0, false, receipt, true, daylight);
            if (!universe.uploaded()) Thread.sleep(10);
        } while (!universe.uploaded() && System.nanoTime() < deadline);
        if (!universe.uploaded()) throw new AssertionError("The composition scene did not upload");
        for (var camera : cameras) {
            var position = new Vec3(camera.x, camera.y, camera.z);
            var aim = position.add(Vec3.directionFromRotation(camera.pitch, camera.yaw));
            installationFrame(output, camera.name, target, universe, light, position, aim, 70, 2, passes,
                    OrbitalUniverse.ALL_LAYERS, 0, false, receipt, true, daylight);
        }
        if (glGetError() != GL_NO_ERROR) throw new AssertionError("Installation composition reported a GL error");
        System.out.printf("COMPOSITION PASSED: %s, matched simulated limit scene with three fixed cameras%n",
                daylight ? "day" : "night");
    }

    private static void transportTimeline(Path output, TextureTarget target, OrbitalUniverse universe,
                                          ShaderInstance light) throws Exception {
        var receipt = simulatedLimit();
        var far = new Vec3(152, 99.12, 152);
        var face = new Vec3(0, 0, 0);
        var passes = Set.of(OrbitalInstallationEffects.Pass.values());
        long deadline = System.nanoTime() + 10_000_000_000L;
        do {
            installationFrame(null, "warmup", target, universe, light, far, face, 70, 2, passes,
                    OrbitalUniverse.ALL_LAYERS, 0, false, receipt, true, false);
            if (!universe.uploaded()) Thread.sleep(10);
        } while (!universe.uploaded() && System.nanoTime() < deadline);
        if (!universe.uploaded()) throw new AssertionError("The transport scene did not upload");
        try (var trace = Files.newBufferedWriter(output.resolve("transport.tsv"))) {
            trace.write("frame\ttime_s\tvisual_state\tseed\teye\tfov\n");
            for (int frame = 0; frame <= 48; frame++) {
                float time = .5f * frame;
                String name = String.format(Locale.ROOT, "flow-%03d", frame);
                installationFrame(output, name, target, universe, light, far, face, 70, 2, passes,
                        OrbitalUniverse.ALL_LAYERS, time, false, receipt, true, false);
                trace.write(name + "\t" + time + "\tsimulated limit/100\t" + SEED + "\t152,99.12,152\t70\n");
            }
        }
        var relayEye = new Vec3(30, 29, 32);
        var relay = new Vec3(27, 17, -1);
        installationFrame(output, "relay-dispatch", target, universe, light, relayEye, relay, 57, 0,
                Set.of(DATA_DUCT, COMPUTE), 0, .75f, false, receipt, false, false);
        installationFrame(output, "relay-reply", target, universe, light, relayEye, relay, 57, 0,
                Set.of(DATA_DUCT, COMPUTE), 0, 5.4f, false, receipt, false, false);
        System.out.println("TRANSPORT PASSED: 24 seconds using the production passes and marked simulated receipts");
    }

    private record CompositeMode(String name, boolean trustedDepth, boolean localBloom, boolean worldHdr, boolean worldBloom) {}

    private record CompositeCapture(int[] colors, float[] depth) {}

    private static void compositeAtlas(Path output, TextureTarget target, OrbitalUniverse universe,
                                       ShaderInstance light) throws Exception {
        var boundary = OrbitalEffectTopology.get().anchors(OrbitalEffectTopology.Kind.MICROCOSM_BOUNDARY).getFirst();
        var center = boundary.position().toVector3f();
        var up = new Vector3f(0, 1, 0);
        float radius = (float) boundary.aperture(), fov = 70, time = 1.375f;
        var projection = motionProjection(fov);
        float[] offsets = {2.05f * radius, -2.05f * radius, radius + .75f, radius - .75f, 8};
        String[] viewNames = {"front-external", "reverse-external", "crossing-outside", "crossing-inside", "interior"};
        var modes = new CompositeMode[]{
                new CompositeMode("trusted-ldr", true, false, false, false),
                new CompositeMode("trusted-local-bloom", true, true, false, false),
                new CompositeMode("trusted-world-hdr", true, false, true, false),
                new CompositeMode("trusted-world-hdr-bloom", true, true, true, true),
                new CompositeMode("oculus-proxy-ldr", false, false, false, false),
                new CompositeMode("oculus-proxy-local-bloom", false, true, false, false)
        };
        var budget = OrbitalClientConfig.budget(OrbitalClientConfig.Quality.MEDIUM, 0);
        var receipt = simulatedLimit();
        int frames = 0;
        long localBloomChanges = 0, hdrChanges = 0, hdrBloomChanges = 0;
        try (var site = new OrbitalRenderer.Site(BlockPos.ZERO, SEED);
             var report = Files.newBufferedWriter(output.resolve("composite.tsv"))) {
            site.state.update(receipt, 400, false);
            report.write("file\tfixture\tseed\ttime_s\tquality\tview\teye_xyz\taim_xyz\tup_xyz\twidth\theight\tfov_deg"
                    + "\tview_column_major\tprojection_column_major\tbackground\ttrusted_depth\tlocal_bloom\tworld_hdr\tworld_bloom"
                    + "\tforeground_pixels\tforeground_color_changes\tforeground_depth_changes\tchanged_rgb_from_host\tchanged_depth_from_host"
                    + "\tchanged_rgb_from_ldr\n");
            for (int i = 0; i < offsets.length; i++) {
                var camera = new MacroAtlasView(viewNames[i], new Vector3f(center).add(0, 0, offsets[i]), center, up);
                var view = camera.pose();
                var eye = new Vec3(camera.eye().x, camera.eye().y, camera.eye().z).add(site.origin);
                var frustum = new Frustum(new Matrix4f(view).setTranslation(0, 0, 0), projection);
                frustum.prepare(eye.x, eye.y, eye.z);
                var siteView = new OrbitalRenderer.View(site, eye, frustum, HEIGHT * Math.abs(projection.m11()) * .5f,
                        budget.geometryDetail(), budget.visibleDistance(), budget.lodBias());
                if (i == 0) {
                    long deadline = System.nanoTime() + 10_000_000_000L;
                    do {
                        compositePocket(target, universe, view, projection, budget, time, true);
                        if (!universe.uploaded()) Thread.sleep(10);
                    } while (!universe.uploaded() && System.nanoTime() < deadline);
                    if (!universe.uploaded()) throw new AssertionError("The composite atlas did not upload");
                    verifyFinalDepthHoles(output,target,universe,view,projection,budget,time);
                    verifyDepthTargetSwitch(target,universe,view,projection,budget,time,light);
                    var bright = compositePocket(target, universe, view, projection, budget, time, true);
                    var dark = compositePocket(target, universe, view, projection, budget, time, false);
                    int middle = WIDTH * (HEIGHT / 2) + WIDTH / 2;
                    if (bright[middle] != dark[middle] || bright[0] == dark[0]) {
                        throw new AssertionError("The pocket exterior did not isolate complete rays from the host background");
                    }
                    save(output, "pocket-bright-exterior.png", bright);
                    save(output, "pocket-dark-exterior.png", dark);
                } else if (i >= 2) {
                    String name = i == 2 ? "close" : i == 3 ? "crossed-inside" : "interior";
                    save(output, "pocket-" + name + ".png", compositePocket(target, universe, view, projection, budget, time, false));
                }

                for (boolean daylight : new boolean[]{true, false}) {
                    String background = daylight ? "clear-bright" : "clear-dark";
                    prepareCompositeHost(target, projection, daylight);
                    var host = readComposite(target);
                    verifyCompositeForeground(host, host, camera.name());
                    var captures = new CompositeCapture[modes.length];
                    for (int j = 0; j < modes.length; j++) {
                        var mode = modes[j];
                        String file = camera.name() + "-" + background + "-" + mode.name() + ".png";
                        prepareCompositeHost(target, projection, daylight);
                        universe.drawPocket(target, view, 0, time, .92f, .90f, .71f, receipt.extractorMask(),
                                mode.trustedDepth(), mode.localBloom(), budget);
                        if (mode.worldHdr() && !OrbitalHdr.begin(target)) throw new AssertionError("World HDR unavailable for " + file);
                        try {
                            if (mode.trustedDepth()) {
                                OrbitalCaptureVolume.draw(target, view, siteView.withFloor(budget.volume().detail), receipt,
                                        time, site.state.get(OrbitalEffectState.Layer.MATTER), false);
                            }
                            OrbitalInstallationEffects.draw(view, light, site, siteView.withFloor(budget.flowDetail()), receipt, time, budget);
                            if (mode.worldHdr()) OrbitalHdr.composite(target, mode.worldBloom());
                        } finally {
                            OrbitalHdr.restoreWorld(target);
                        }
                        var capture = readComposite(target);
                        int protectedPixels = verifyCompositeForeground(host, capture, file);
                        int changedColor = macroChangedPixels(host.colors(), capture.colors());
                        int changedDepth = changedDepthPixels(host.depth(), capture.depth());
                        if (changedColor < 24 || changedDepth < 24) throw new AssertionError("Missing pocket composition in " + file);
                        captures[j] = capture;
                        var ldr = captures[mode.trustedDepth() ? 0 : 4];
                        if (!Arrays.equals(ldr.depth(), capture.depth())) {
                            throw new AssertionError("HDR or Bloom changed the world depth in " + file);
                        }
                        save(output, file, capture.colors());
                        report.write(String.format(Locale.ROOT,
                                "%s\t%s\t%d\t%.6f\tMEDIUM\t%s\t%s\t%s\t%s\t%d\t%d\t%.2f\t%s\t%s\t%s\t%b\t%b\t%b\t%b"
                                        + "\t%d\t0\t0\t%d\t%d\t%d%n", file,
                                mode.trustedDepth() ? "offscreen-trusted-world-depth" : "offscreen-oculus-compatible-proxy",
                                SEED, time, camera.name(), coordinates(camera.eye()), coordinates(camera.aim()), coordinates(up),
                                WIDTH, HEIGHT, fov, Arrays.toString(view.get(new float[16])), Arrays.toString(projection.get(new float[16])),
                                background, mode.trustedDepth(), mode.localBloom(), mode.worldHdr(), mode.worldBloom(),
                                protectedPixels, changedColor, changedDepth, macroChangedPixels(ldr.colors(), capture.colors())));
                        frames++;
                    }
                    localBloomChanges += macroChangedPixels(captures[0].colors(), captures[1].colors());
                    hdrChanges += macroChangedPixels(captures[0].colors(), captures[2].colors());
                    hdrBloomChanges += macroChangedPixels(captures[2].colors(), captures[3].colors());
                }
            }
        }
        if (Math.min(localBloomChanges, Math.min(hdrChanges, hdrBloomChanges)) == 0 || glGetError() != GL_NO_ERROR) {
            throw new AssertionError("A composite atlas light path had no visible effect or produced a GL error");
        }
        System.out.printf("COMPOSITE ATLAS PASSED: %d offscreen views, protected RGBA and depth, local/HDR/HDR+Bloom differences %d/%d/%d%n",
                frames, localBloomChanges, hdrChanges, hdrBloomChanges);
    }

    private static int[] compositePocket(TextureTarget target, OrbitalUniverse universe, Matrix4f view, Matrix4f projection,
                                         Budget budget, float time, boolean daylight) {
        prepareTarget(target, projection, false, daylight);
        universe.drawPocket(target, view, 0, time, .92f, .90f, .71f, 0x3f, true, false, budget);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
        return read();
    }

    private static void prepareCompositeHost(TextureTarget target, Matrix4f projection, boolean daylight) {
        prepareTarget(target, projection, false, daylight);
        RenderSystem.depthMask(true);
        paintForeground(0);
        RenderSystem.depthMask(false);
    }

    private static void verifyFinalDepthHoles(Path output, TextureTarget target, OrbitalUniverse universe,
                                             Matrix4f view, Matrix4f projection, Budget budget, float time) throws IOException {
        prepareCompositeHost(target,projection,true);
        int x = WIDTH / 3 + WIDTH / 12, y = HEIGHT / 2;
        RenderSystem.depthMask(true);
        try {
            RenderSystem.enableScissor(x - 12, y - 6, 25, 13);
            glClearDepth(.99);
            glClear(GL_DEPTH_BUFFER_BIT);
            glClearDepth(1);
            for (int offset : new int[]{-8, -4, 0}) {
                RenderSystem.enableScissor(x + offset, y, 1, 1);
                glClear(GL_DEPTH_BUFFER_BIT);
            }
            RenderSystem.enableScissor(x + 4, y - 4, 3, 9);
            glClear(GL_DEPTH_BUFFER_BIT);
        } finally {
            RenderSystem.disableScissor();
            RenderSystem.depthMask(false);
        }
        var host = readComposite(target);
        universe.drawPocket(target,view,0,time,.92f,.90f,.71f,0x3f,false,false,budget);
        var draw = readComposite(target);
        for (int offset : new int[]{-8,-4,0}) {
            int pixel=x+offset+y*WIDTH;
            if (host.depth()[pixel]!=1 || draw.depth()[pixel]!=1 || host.colors()[pixel]!=draw.colors()[pixel])
                throw new AssertionError("Isolated final-depth hole changed foreground at " + offset);
        }
        int opening=x+5+y*WIDTH;
        if (draw.depth()[opening]>=1 || draw.colors()[opening]==host.colors()[opening])
            throw new AssertionError("A real narrow opening was filled by the compatibility depth filter");
        save(output,"depth-holes-foreground.png",host.colors());
        save(output,"depth-holes-composited.png",draw.colors());
        System.out.println("FINAL DEPTH HOLES PASSED: three isolated far samples protected, three-pixel opening visible");
    }

    private static CompositeCapture readComposite(TextureTarget target) {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
        return new CompositeCapture(read(), readDepth());
    }

    private static void verifyDepthTargetSwitch(TextureTarget original, OrbitalUniverse universe, Matrix4f view,
                                               Matrix4f projection, Budget budget, float time, ShaderInstance light) {
        var resized = new TextureTarget(original.viewWidth + 37, original.viewHeight - 11, true, false);
        try (var memory = org.lwjgl.system.MemoryStack.stackPush()) {
            var pixel = memory.mallocFloat(1);
            for (var world : new TextureTarget[]{original, resized, original}) {
                world.bindWrite(true);
                RenderSystem.depthMask(true);
                glClearDepth(world == resized ? .01 : 1);
                glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                RenderSystem.depthMask(false);
                int x = world.viewWidth / 2, y = world.viewHeight / 2;
                glBindFramebuffer(GL_READ_FRAMEBUFFER, world.frameBufferId);
                glReadPixels(x,y,1,1,GL_DEPTH_COMPONENT,GL_FLOAT,pixel);
                float before = pixel.get(0);
                if (!OrbitalUniverse.beginFinalDepth(world,null,light,null))
                    throw new AssertionError("Missing native depth for resized target");
                try {
                    universe.drawPocket(world,view,0,time,.92f,.90f,.71f,0x3f,false,false,budget);
                } finally {
                    OrbitalUniverse.endFinalDepth();
                }
                if (glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != world.frameBufferId
                        || glGetInteger(GL_READ_FRAMEBUFFER_BINDING) != world.frameBufferId)
                    throw new AssertionError("Read/draw target bindings changed after the pocket");
                glReadPixels(x,y,1,1,GL_DEPTH_COMPONENT,GL_FLOAT,pixel);
                if (world == resized ? pixel.get(0) != before : pixel.get(0) >= before)
                    throw new AssertionError("Depth was stale across a target switch");
            }
            System.out.println("FINAL DEPTH TARGET SWITCH PASSED: old, resized, old; correct depth and FBOs each time");
        } finally {
            glClearDepth(1);
            resized.destroyBuffers();
            original.bindWrite(true);
        }
    }

    private static int verifyCompositeForeground(CompositeCapture host, CompositeCapture capture, String name) {
        int checked = 0;
        for (int y = HEIGHT / 3; y < 2 * (HEIGHT / 3); y++) {
            for (int x = WIDTH / 3; x < WIDTH / 3 + WIDTH / 6; x++) {
                int pixel = x + y * WIDTH;
                if (host.depth()[pixel] != 0 || host.colors()[pixel] != 0xFF2C333B) {
                    throw new AssertionError("Could not paint the foreground fixture in " + name);
                }
                if (host.colors()[pixel] != capture.colors()[pixel] || host.depth()[pixel] != capture.depth()[pixel]) {
                    throw new AssertionError("Foreground RGBA or depth changed in " + name + " at " + x + "," + y);
                }
                checked++;
            }
        }
        return checked;
    }

    private static int changedDepthPixels(float[] first, float[] second) {
        int changes = 0;
        for (int i = 0; i < first.length; i++) {
            if (first[i] != second[i]) changes++;
        }
        return changes;
    }

    private static void installationFrame(Path dir, String name, TextureTarget target, OrbitalUniverse universe,
                                          ShaderInstance light, Vec3 eye, Vec3 at, float fov, int detail,
                                          Set<OrbitalInstallationEffects.Pass> passes, int universeLayers,
                                          float time, boolean occluder, VisualState receipt, boolean pocket, boolean daylight)
            throws java.io.IOException {
        var view = new Matrix4f().lookAt(eye.toVector3f(), at.toVector3f(), new org.joml.Vector3f(0, 1, 0));
        var site = new OrbitalRenderer.Site(BlockPos.ZERO, SEED);
        site.state.update(receipt, 400, false);
        var projection = new Matrix4f().perspective((float) Math.toRadians(fov), WIDTH / (float) HEIGHT, .1f, 900);
        var rotation = new Matrix4f(view).setTranslation(0, 0, 0);
        var frustum = new Frustum(rotation, projection);
        var atWorld = eye.add(site.origin);
        frustum.prepare(atWorld.x, atWorld.y, atWorld.z);
        var camera = new OrbitalRenderer.View(site, atWorld, frustum, HEIGHT * Math.abs(projection.m11()) * .5f, detail);
        prepareTarget(target, projection, occluder, daylight);
        if (pocket) {
            universe.drawPocket(target, view, detail, time, .92f, .90f, .71f, 0x3f, true, hdr && bloomPreview);
        }
        if (hdr && !OrbitalHdr.begin(target)) throw new AssertionError("RGBA16F target unavailable");
        try {
            if (!pocket) universe.draw(target, view, detail, time, .92f, .90f, .71f, 0x3f, true, universeLayers);
            boolean diagnostic = name.equals("debug-capture-density");
            if (passes.contains(CAPTURE)) {
                OrbitalCaptureVolume.draw(target, view, camera, receipt, time,
                        site.state.get(OrbitalEffectState.Layer.MATTER), diagnostic);
            }
            // This explicit-pass overload uses the fixture's scripted transaction phases.
            if (!diagnostic) {
                site.universe = universe;
                try {
                    OrbitalInstallationEffects.draw(view, light, site, camera, receipt, time, passes);
                } finally {
                    site.universe = null;
                }
            }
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

    static void prepareTarget(TextureTarget target, Matrix4f projection, boolean occluder, boolean daylight) {
        if (daylight) target.setClearColor(.52f, .65f, .84f, 1);
        else target.setClearColor(.019f, .026f, .044f, 1);
        RenderSystem.depthMask(true);
        target.clear(false);
        target.bindWrite(true);
        if (occluder) paintForeground(.996f);
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
    }

    static void paintForeground(float depth) {
        RenderSystem.enableScissor(WIDTH / 3, HEIGHT / 3, WIDTH / 6, HEIGHT / 3);
        RenderSystem.clearColor(44 / 255f, 51 / 255f, 59 / 255f, 1);
        RenderSystem.clearDepth(depth);
        RenderSystem.clear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT, false);
        RenderSystem.clearDepth(1);
        RenderSystem.disableScissor();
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

    static int[] read() {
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

    static void save(Path output, String name, int[] pixels) throws java.io.IOException {
        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < HEIGHT; y++) {
            image.setRGB(0, HEIGHT - y - 1, WIDTH, 1, pixels, y * WIDTH, WIDTH);
        }
        ImageIO.write(image, "png", output.resolve(name).toFile());
    }
}
