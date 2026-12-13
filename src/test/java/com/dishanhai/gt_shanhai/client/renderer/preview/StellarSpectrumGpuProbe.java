package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap;
import com.electronwill.nightconfig.core.CommentedConfig;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.datafixers.util.Pair;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.ColorConvertOp;
import java.awt.image.DataBufferInt;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.system.MemoryUtil.memAllocInt;
import static org.lwjgl.system.MemoryUtil.memFree;

/** Deterministic offscreen images, forward depth checks and SHDT frame samples using the production renderer. */
public final class StellarSpectrumGpuProbe {
    private static final String[] STAGES = {"red-dwarf", "yellow-dwarf", "white-main-sequence", "blue-giant",
            "red-supergiant", "blue-supergiant", "supermassive", "universal-source"};
    private static final Color[] BOUNDARIES = {new Color(153, 230, 255), new Color(224, 158, 255),
            new Color(255, 211, 94), new Color(146, 255, 168), new Color(135, 170, 255),
            new Color(255, 167, 171), new Color(225, 240, 248), new Color(166, 207, 173)};
    private static final float EXPOSURE = 1.0f;
    private static final float FOV = (float) Math.toRadians(40);
    private static final float MID = 3.95f;
    private static final float ATMOSPHERE_DISTANCE = 2.55f;
    private static final float[] DISTANCES = {3.05f, MID, 10.70f};
    private static final String[] DISTANCE_NAMES = {"near", "mid", "far"};
    private static final double STILL_TICK = 171;
    private static final double RING_TICK = 50;
    private static final int ALL_RINGS = (1 << StarLifterGeometry.RINGS.size()) - 1;
    private static final boolean BASELINE = Boolean.getBoolean("stellar.capture.baseline");
    private static final boolean CORONA = Boolean.getBoolean("stellar.capture.corona");
    private static final Path REPORT = Path.of(System.getProperty("stellar.capture.report", "build/reports/stellar-spectrum"));
    private static final Quaternionf HEADING = new Quaternionf();

    private StellarSpectrumGpuProbe() {}

    public static void main(String[] args) throws IOException {
        if (!glfwInit()) throw new IllegalStateException("Could not initialize GLFW");
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            long window = glfwCreateWindow(32, 32, "Stellar Spectrum GPU probe", 0, 0);
            if (window == 0) throw new IllegalStateException("Could not create OpenGL context");
            try {
                glfwMakeContextCurrent(window);
                GL.createCapabilities();
                RenderSystem.initRenderThread();
                run();
            } finally {
                glfwDestroyWindow(window);
            }
        } finally {
            glfwTerminate();
        }
    }

    private static void run() throws IOException {
        VanillaTestBootstrap.initialize();
        var config = CommentedConfig.inMemory();
        ShanhaiUiClientConfig.SPEC.correct(config);
        ShanhaiUiClientConfig.SPEC.setConfig(config);
        Files.createDirectories(REPORT);
        Files.writeString(REPORT.resolve("scene.txt"), "GPU=" + glGetString(GL_RENDERER)
                + "\nOpenGL=" + glGetString(GL_VERSION) + "\nfield_of_view_degrees=40\n"
                + "camera_pitch_degrees=25\ncamera_yaw_degrees=21\nmid_distance=" + MID
                + "\nscene_tick=" + STILL_TICK + "\nring_tick=" + RING_TICK + "\nexposure=" + EXPOSURE
                + "\nmaterial_tier=4\nsource=" + (BASELINE ? "preserved compiled baseline" : "current built renderer") + "\n");
        var shaders = new ArrayList<Pair<ShaderInstance, Consumer<ShaderInstance>>>();
        try (var pack = new PathPackResources("Stellar Spectrum probe", Path.of("."), true)) {
            ResourceProvider resources = id -> {
                String path = "/assets/" + id.getNamespace() + "/" + id.getPath();
                var source = StellarSpectrumGpuProbe.class.getResource(path);
                return source == null ? Optional.empty() : Optional.of(new Resource(pack, source::openStream));
            };
            var event = new RegisterShadersEvent(resources, shaders);
            StarLifterEffects.registerShader(event);
            StarLifterRig.register(event);
            StarLifterStreams.register(event);
            StarLifterTerminalPreview.register(event);
            shaders.forEach(entry -> entry.getSecond().accept(entry.getFirst()));
            require(StarLifterEffects.hasPlasma() && StarLifterTerminalPreview.materialShader() != null,
                    "production stellar and ring shaders registered");
            if (!BASELINE) verifyBlackbodyUpload(shaders.getFirst().getFirst());
            try (var scene = new Scene(resources)) {
                int width = BASELINE ? 960 : Integer.getInteger("stellar.capture.width", 3840);
                int height = width * 9 / 16;
                if (CORONA) {
                    captureCorona(scene, width, height);
                } else {
                    capturePortraits(scene, width, height, !BASELINE, REPORT);
                }
                if (!BASELINE && !CORONA) {
                    capturePortraits(scene, 960, 540, false, REPORT.resolve("controlled-ldr"));
                    captureComparison();
                    verifyDepth(scene);
                    verifyProjectedRadii(scene);
                    captureStudy(scene);
                }
                if (!CORONA) benchmark(scene);
                require(glGetError() == GL_NO_ERROR, "no recorded OpenGL state error");
            } finally {
                glFinish();
                for (int i = 0; i < 4; i++) StarLifterProfile.startFrame();
                StarLifterProfile.finish();
                StarLifterTerminalPreview.release();
                StarLifterMaterialRender.release();
                StarLifterRig.release();
                StarLifterStreams.release();
                StarLifterEffects.release();
            }
        } finally {
            shaders.forEach(entry -> entry.getFirst().close());
        }
        System.out.println("Stellar Spectrum GPU probe finished: " + REPORT.toAbsolutePath());
    }

    private static void verifyBlackbodyUpload(ShaderInstance shader) {
        var expected = blackbodyPixels(shader);
        StellarSpectrum.release();
        int[] names = {GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_SKIP_PIXELS, GL_UNPACK_SKIP_ROWS,
                GL_UNPACK_SWAP_BYTES};
        int[] dirty = {8, 260, 2, 1, GL_TRUE};
        int[] previous = new int[names.length];
        for (int i = 0; i < names.length; i++) previous[i] = glGetInteger(names[i]);
        int previousBuffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int unpack = glGenBuffers();
        try {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
            glBufferData(GL_PIXEL_UNPACK_BUFFER, 8192L, GL_STREAM_DRAW);
            for (int i = 0; i < names.length; i++) glPixelStorei(names[i], dirty[i]);
            var actual = blackbodyPixels(shader);
            require(Arrays.equals(expected, actual), "blackbody upload preserves all texels with inherited unpack state");
            require(glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING) == unpack, "blackbody upload restores the unpack buffer");
            for (int i = 0; i < names.length; i++) {
                require(glGetInteger(names[i]) == dirty[i], "blackbody upload restores pixel store parameter " + names[i]);
            }
        } finally {
            for (int i = 0; i < names.length; i++) glPixelStorei(names[i], previous[i]);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, previousBuffer);
            glDeleteBuffers(unpack);
        }
    }

    private static float[] blackbodyPixels(ShaderInstance shader) {
        StellarSpectrum.profile(2, 4).apply(shader);
        var pixels = new float[256 * 4];
        shader.apply();
        int active = glGetInteger(GL_ACTIVE_TEXTURE);
        RenderSystem.activeTexture(GL_TEXTURE0);
        try {
            require(glGetError() == GL_NO_ERROR, "blackbody upload completes without an OpenGL error");
            glGetTexImage(GL_TEXTURE_2D, 0, GL_RGBA, GL_FLOAT, pixels);
            require(glGetError() == GL_NO_ERROR, "blackbody texture can be read back");
            return pixels;
        } finally {
            RenderSystem.activeTexture(active);
            shader.clear();
        }
    }

    private static void captureCorona(Scene scene, int width, int height) throws IOException {
        CoronaInspector.reset();
        try (var hero = new Targets(scene, width, height, true);
             var study = new Targets(scene, 960, 540, true);
             var animation = new Targets(scene, 640, 360, true)) {
            CoronaInspector.captureQuality = true;
            capturePortraits(scene, width, height, true, REPORT.resolve("full-installations"));
            CoronaInspector.bloom = false;
            var close = new ArrayList<BufferedImage>();
            var common = new ArrayList<BufferedImage>();
            for (int stage = 1; stage <= STAGES.length; stage++) {
                var activity = scene.activity(stage, STILL_TICK, RING_TICK, null);
                float distance = activity.photosphereRadius() * 6.1f;
                var image = scene.capture(hero, activity, STILL_TICK, distance, View.STELLAR);
                write(image, REPORT.resolve("ringless").resolve(stageId(stage) + ".png"));
                close.add(image);
                CoronaInspector.spectrum = new float[]{.90f, .94f, 1};
                var matched = scene.capture(study, activity, STILL_TICK, distance, View.STELLAR);
                write(matched, REPORT.resolve("matched-spectrum").resolve(stageId(stage) + ".png"));
                common.add(matched);
                CoronaInspector.spectrum = null;
            }
            contact(close, STAGES, 4, "ringless.png");
            contact(common, STAGES, 4, "matched-spectrum.png");
            captureMorphologies(scene, study);
            captureCoronaModes(scene, study);
            captureCoronaMotion(scene, animation);
            verifyDepth(scene);
            verifyCoronaDepth(scene, study);
            verifyCoronaMsaa(scene, study);
            CoronaDepth.release();
            scene.draw(study, scene.activity(8, STILL_TICK, RING_TICK, null), STILL_TICK, MID, View.PHOTOSPHERE);
            require(glGetError() == GL_NO_ERROR, "a surface pass does not bind a released corona depth texture");
            captureCoronaLod(scene, study);
            captureCoronaCosts(scene, study);
        } finally {
            CoronaInspector.reset();
        }
    }

    private static void captureMorphologies(Scene scene, Targets target) throws IOException {
        var morphologies = CoronaProfile.Morphology.values();
        var images = new ArrayList<BufferedImage>();
        var names = new String[morphologies.length];
        CoronaInspector.spectrum = new float[]{.90f, .94f, 1};
        int[] stages = {3, 1, 1, 5, 2, 2, 2, 2, 4, 6, 7, 7, 5, 8, 8, 8};
        for (var morphology : morphologies) {
            int index = morphology.ordinal();
            String id = morphology.name().toLowerCase(Locale.ROOT);
            names[index] = morphology.name();
            CoronaInspector.solo(morphology);
            if (morphology == CoronaProfile.Morphology.ERUPTIVE) {
                CoronaInspector.trigger(CoronaEvents.Kind.MASS_EJECTION, STILL_TICK - 33);
            }
            var activity = scene.activity(stages[index], STILL_TICK, RING_TICK, null);
            var image = scene.capture(target, activity, STILL_TICK, activity.radius().coronaRadius() * 3.34f, View.STELLAR);
            write(image, REPORT.resolve("morphologies").resolve(id + ".png"));
            images.add(image);
        }
        contact(images, names, 4, "morphologies.png");
        CoronaInspector.reset();
        CoronaInspector.captureQuality = true;
        CoronaInspector.bloom = false;
    }

    private static void captureCoronaModes(Scene scene, Targets target) throws IOException {
        var activity = scene.activity(8, STILL_TICK, RING_TICK, null);
        var toggles = new ArrayList<BufferedImage>();
        for (boolean bloom : new boolean[]{false, true}) {
            for (boolean corona : new boolean[]{false, true}) {
                CoronaInspector.visible = corona;
                CoronaInspector.bloom = bloom;
                toggles.add(scene.capture(target, activity, STILL_TICK, 3.25f, View.FULL));
            }
        }
        require(pixelDifference(toggles.get(0), toggles.get(1)) > .07, "corona independently visible with bloom off");
        require(pixelDifference(toggles.get(1), toggles.get(3)) > .001, "bloom can be toggled with the corona enabled");
        contact(toggles, new String[]{"Corona off / Bloom off", "Corona on / Bloom off", "Corona off / Bloom on",
                "Corona on / Bloom on"}, 2, "corona-and-bloom.png");
        CoronaInspector.bloom = false;
        CoronaInspector.visible = true;

        String[] states = {"Idle", "Starting", "Collecting", "Overload"};
        var operating = new ArrayList<BufferedImage>();
        var coupling = new ArrayList<BufferedImage>();
        for (int mode = 0; mode < states.length; mode++) {
            var state = scene.activity(8, STILL_TICK, RING_TICK, null, mode);
            operating.add(scene.capture(target, state, STILL_TICK, 3.25f, View.FULL));
            CoronaInspector.field = CoronaInspector.Field.COUPLING;
            coupling.add(scene.capture(target, state, STILL_TICK, 3.25f, View.FULL));
            CoronaInspector.field = CoronaInspector.Field.RADIANCE;
        }
        contact(operating, states, 2, "operating-states.png");
        contact(coupling, states, 2, "coupling-states.png");
        require(pixelDifference(coupling.get(0), coupling.get(2)) > .03, "four active rings change the coupling field");

        var fields = new ArrayList<BufferedImage>();
        var names = new ArrayList<String>();
        for (var field : CoronaInspector.Field.values()) {
            CoronaInspector.field = field;
            int stage = field == CoronaInspector.Field.SHOCK ? 7 : field == CoronaInspector.Field.COUPLING ? 8 : 2;
            fields.add(scene.capture(target, scene.activity(stage, STILL_TICK, RING_TICK, null), STILL_TICK, 1.55f,
                    field == CoronaInspector.Field.COUPLING ? View.FULL : View.ATMOSPHERE));
            names.add(field.name());
        }
        CoronaInspector.field = CoronaInspector.Field.RADIANCE;
        contact(fields, names.toArray(String[]::new), 4, "inspector-fields.png");
    }

    private static void captureCoronaMotion(Scene scene, Targets target) throws IOException {
        var transitions = new StringBuilder("sequence,frame,tick,transition_progress,photosphere_radius,max_rgb_delta,mean_rgb_delta\n");
        CoronaInspector.captureQuality = false;
        var coupled = new ArrayList<BufferedImage>();
        for (int frame = 0; frame < 64; frame++) {
            double tick = 150 + frame * 2.0;
            int mode = frame < 10 ? 0 : frame < 26 ? 1 : frame < 51 ? 2 : 3;
            double ringTick = 50 + frame * 12.0;
            var activity = scene.operatingRamp(8, tick, ringTick, mode, frame);
            var image = scene.capture(target, activity, tick, 2.92f, View.FULL);
            coupled.add(image);
            write(image, REPORT.resolve("coupling-motion").resolve(frameFile(frame)));
        }
        writeGif(coupled, REPORT.resolve("coupling-motion.gif"), 10);
        var evolution = new ArrayList<BufferedImage>();
        for (int stage = 1; stage < STAGES.length; stage++) {
            var radius = new StellarRadiusController();
            radius.sample(stage, 4, 100);
            radius.sample(stage + 1, 4, 101);
            BufferedImage previous = scene.capture(target, scene.activity(stage, 100, RING_TICK, null),
                    100, 1.47f, View.STELLAR);
            for (int frame = 0; frame <= 112; frame++) {
                double tick = 101 + frame;
                var size = radius.sample(stage + 1, 4, tick);
                var activity = scene.activity(stage + 1, tick, RING_TICK, size);
                var image = scene.capture(target, activity, tick, 1.47f, View.STELLAR);
                String id = stageId(stage) + "-to-" + stageId(stage + 1);
                double mean = measureMotion(transitions, id, frame, tick, size, previous, image);
                require(mean < 8, "stage transition did not jump to a different material " + id);
                if (frame % 4 == 0) evolution.add(image);
                if (stage == STAGES.length - 1 || frame % 4 == 0) {
                    write(image, REPORT.resolve("transitions").resolve(id).resolve(frameFile(frame)));
                }
                previous = image;
            }
        }
        writeGif(evolution, REPORT.resolve("stage-transitions.gif"), 9);
        Files.writeString(REPORT.resolve("frame-continuity.csv"), transitions);
    }

    private static void captureCoronaLod(Scene scene, Targets target) throws IOException {
        var images = new ArrayList<BufferedImage>();
        var names = new ArrayList<String>();
        var report = new StringBuilder("stage,lod,distance_model_units,corona_diameter_px,frames,gpu_p50_ms,gpu_p95_ms,cpu_p50_ms,cpu_p95_ms\n");
        int query = glGenQueries();
        try {
            for (int stage = 1; stage <= STAGES.length; stage++) {
                var activity = scene.activity(stage, STILL_TICK, RING_TICK, null);
                for (int lod = 0; lod < DISTANCES.length; lod++) {
                    int diameter = new int[]{200, 98, 41}[lod];
                    float distance = target.output.height * activity.radius().coronaRadius()
                            / (diameter * (float) Math.tan(FOV * .5f));
                    String id = stageId(stage) + "/" + DISTANCE_NAMES[lod];
                    System.setProperty("gt_shanhai.starLifter.profileScene", "corona/" + id);
                    var image = scene.capture(target, activity, STILL_TICK, distance, View.FULL);
                    write(image, REPORT.resolve("lod").resolve(id + ".png"));
                    images.add(image);
                    names.add(STAGES[stage - 1] + " / " + DISTANCE_NAMES[lod]);
                    for (int i = 0; i < 6; i++) scene.draw(target, activity, STILL_TICK + i, distance, View.FULL);
                    glFinish();
                    int count = 20;
                    var gpu = new double[count];
                    var cpu = new double[count];
                    for (int i = 0; i < count; i++) {
                        StarLifterProfile.startFrame();
                        long start = System.nanoTime();
                        glBeginQuery(GL_TIME_ELAPSED, query);
                        scene.draw(target, activity, STILL_TICK + i, distance, View.FULL);
                        glEndQuery(GL_TIME_ELAPSED);
                        cpu[i] = (System.nanoTime() - start) / 1e6;
                        gpu[i] = glGetQueryObjectui64(query, GL_QUERY_RESULT) / 1e6;
                        StarLifterProfile.endFrame();
                    }
                    report.append(String.format(Locale.ROOT, "%s,%s,%.2f,%d,%d,%.5f,%.5f,%.5f,%.5f%n", stageId(stage),
                            DISTANCE_NAMES[lod], distance, diameter, count, quantile(gpu, .50), quantile(gpu, .95),
                            quantile(cpu, .50), quantile(cpu, .95)));
                }
            }
        } finally {
            glDeleteQueries(query);
        }
        contact(images, names.toArray(String[]::new), 3, "lod.png");
        Files.writeString(REPORT.resolve("performance.csv"), report);
    }

    private static void captureCoronaCosts(Scene scene, Targets target) throws IOException {
        String[] cases = {"full-bloom-off", "full-bloom-on", "diffuse-only", "magnetic-loops-only"};
        var activity = scene.activity(2, STILL_TICK, RING_TICK, null);
        var report = new StringBuilder("case,frames,gpu_p50_ms,gpu_p95_ms\n");
        int query = glGenQueries();
        try {
            for (int test = 0; test < cases.length; test++) {
                CoronaInspector.reset();
                CoronaInspector.bloom = test == 1;
                if (test == 2) CoronaInspector.solo(CoronaProfile.Morphology.DIFFUSE);
                if (test == 3) CoronaInspector.solo(CoronaProfile.Morphology.CORONAL_LOOP);
                System.setProperty("gt_shanhai.starLifter.profileScene", "corona/cost/" + cases[test]);
                for (int i = 0; i < 8; i++) scene.draw(target, activity, STILL_TICK + i, 1.65f, View.FULL);
                glFinish();
                var gpu = new double[25];
                for (int i = 0; i < gpu.length; i++) {
                    StarLifterProfile.startFrame();
                    glBeginQuery(GL_TIME_ELAPSED, query);
                    scene.draw(target, activity, STILL_TICK + i, 1.65f, View.FULL);
                    glEndQuery(GL_TIME_ELAPSED);
                    gpu[i] = glGetQueryObjectui64(query, GL_QUERY_RESULT) / 1e6;
                    StarLifterProfile.endFrame();
                }
                report.append(String.format(Locale.ROOT, "%s,%d,%.5f,%.5f%n",
                        cases[test], gpu.length, quantile(gpu, .50), quantile(gpu, .95)));
            }
        } finally {
            glDeleteQueries(query);
            CoronaInspector.reset();
        }
        Files.writeString(REPORT.resolve("performance-stages.csv"), report);
    }

    private static void contact(java.util.List<BufferedImage> images, String[] labels, int columns, String name) throws IOException {
        int w = 480, h = 270;
        var sheet = new BufferedImage(columns * w, ((images.size() + columns - 1) / columns) * (h + 28), BufferedImage.TYPE_INT_RGB);
        var g = sheet.createGraphics();
        configure(g);
        g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 17));
        for (int i = 0; i < images.size(); i++) {
            int x = i % columns * w, y = i / columns * (h + 28);
            g.drawImage(images.get(i), x, y, w, h, null);
            g.setColor(new Color(222, 231, 242));
            g.drawString(labels[i], x + 12, y + h + 20);
        }
        g.dispose();
        write(sheet, REPORT.resolve(name));
    }

    private static double pixelDifference(BufferedImage a, BufferedImage b) {
        var pixelsA = ((DataBufferInt) a.getRaster().getDataBuffer()).getData();
        var pixelsB = ((DataBufferInt) b.getRaster().getDataBuffer()).getData();
        long difference = 0;
        for (int i = 0; i < pixelsA.length; i++) {
            for (int shift = 0; shift <= 16; shift += 8) {
                difference += Math.abs((pixelsA[i] >>> shift & 255) - (pixelsB[i] >>> shift & 255));
            }
        }
        return difference / (3.0 * pixelsA.length);
    }

    private static void writeGif(java.util.List<BufferedImage> frames, Path path, int delay) throws IOException {
        var writer = ImageIO.getImageWritersByFormatName("gif").next();
        try (var stream = ImageIO.createImageOutputStream(path.toFile())) {
            writer.setOutput(stream);
            writer.prepareWriteSequence(null);
            for (int i = 0; i < frames.size(); i++) {
                var image = frames.get(i);
                var metadata = writer.getDefaultImageMetadata(javax.imageio.ImageTypeSpecifier.createFromRenderedImage(image), null);
                String format = metadata.getNativeMetadataFormatName();
                var root = (javax.imageio.metadata.IIOMetadataNode) metadata.getAsTree(format);
                var control = (javax.imageio.metadata.IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
                control.setAttribute("delayTime", Integer.toString(delay));
                if (i == 0) {
                    var extensions = new javax.imageio.metadata.IIOMetadataNode("ApplicationExtensions");
                    var loop = new javax.imageio.metadata.IIOMetadataNode("ApplicationExtension");
                    loop.setAttribute("applicationID", "NETSCAPE");
                    loop.setAttribute("authenticationCode", "2.0");
                    loop.setUserObject(new byte[]{1, 0, 0});
                    extensions.appendChild(loop);
                    root.appendChild(extensions);
                }
                metadata.setFromTree(format, root);
                writer.writeToSequence(new javax.imageio.IIOImage(image, null, metadata), null);
            }
            writer.endWriteSequence();
        } finally {
            writer.dispose();
        }
    }

    private static void verifyCoronaDepth(Scene scene, Targets targets) throws IOException {
        var camera = camera(1.47f);
        var projection = projection(targets.output.width, targets.output.height);
        var activity = scene.activity(8, STILL_TICK, RING_TICK, null);
        var shots = new ArrayList<BufferedImage>();
        var bounds = new float[]{.10f, 1.44f, 2.35f};
        for (float distance : bounds) {
            scene.draw(targets, activity, STILL_TICK, 1.47f, View.BACKGROUND);
            targets.output.bindWrite(true);
            RenderSystem.depthMask(true);
            float clipZ = -distance * projection.m22() + projection.m32();
            float clipW = -distance * projection.m23();
            glClearDepth(.5 + .5 * clipZ / clipW);
            glClear(GL_DEPTH_BUFFER_BIT);
            scene.drawStellar(activity, STILL_TICK, camera, projection, View.ATMOSPHERE);
            shots.add(read(targets.output));
        }
        double frontToMiddle = pixelDifference(shots.get(0), shots.get(1));
        double middleToBack = pixelDifference(shots.get(1), shots.get(2));
        require(frontToMiddle > .03 && middleToBack > .03, "volume is integrated on both sides of an interior depth plane");
        contact(shots, new String[]{"Foreground depth", "Interior depth", "Behind the corona"}, 3, "depth-integration.png");
        Files.writeString(REPORT.resolve("depth-metrics.csv"), "comparison,mean_rgb_delta\nfront-to-middle," + frontToMiddle
                + "\nmiddle-to-back," + middleToBack + "\n");
    }

    private static void verifyCoronaMsaa(Scene scene, Targets targets) throws IOException {
        int width = targets.output.width, height = targets.output.height;
        var samples = new StarLifterPreviewSamples();
        var images = new ArrayList<BufferedImage>();
        try {
            samples.resize(width, height, 2, false);
            require(samples.multisampled(), "MSAA framebuffer for terminal corona test");
            glEnable(GL_MULTISAMPLE);
            var camera = camera(1.51f);
            var projection = new Matrix4f().setOrtho(-1.37f, 1.37f, -.77f, .77f, .10f, 5.0f);
            var activity = scene.activity(8, STILL_TICK, RING_TICK, null);
            for (float depth : new float[]{.055f, .30f, 1f}) {
                samples.bind();
                RenderSystem.viewport(0, 0, width, height);
                RenderSystem.depthMask(true);
                RenderSystem.colorMask(true, true, true, true);
                glClearColor(.012f, .023f, .044f, 1);
                glClearDepth(depth);
                glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                // Exercise the same active-viewport scissor and depth target as the terminal.
                RenderSystem.enableScissor(0, 0, width - 8, height - 8);
                try {
                    scene.drawStellar(activity, STILL_TICK, camera, projection, View.ATMOSPHERE);
                } finally {
                    RenderSystem.disableScissor();
                }
                samples.resolve(targets.output.frameBufferId, width, height);
                images.add(read(targets.output));
            }
            require(pixelDifference(images.get(0), images.get(1)) > .02
                            && pixelDifference(images.get(1), images.get(2)) > .02,
                    "MSAA depth resolves and truncates orthographic volume rays");
            require(glGetError() == GL_NO_ERROR, "MSAA depth resolve is valid");
            contact(images, new String[]{"MSAA foreground", "MSAA interior", "MSAA far"}, 3, "depth-msaa.png");
        } finally {
            glDisable(GL_MULTISAMPLE);
            targets.output.bindWrite(true);
            samples.close();
        }
    }

    private static void capturePortraits(Scene scene, int width, int height, boolean hdr, Path report) throws IOException {
        var contact = new BufferedImage(3840, 1080, BufferedImage.TYPE_INT_RGB);
        var graphics = contact.createGraphics();
        configure(graphics);
        var samples = new StringBuilder("stage,width,height,core_r,core_g,core_b,core_tones,photosphere_radius\n");
        try (var targets = new Targets(scene, width, height, hdr)) {
            for (int stage = 1; stage <= STAGES.length; stage++) {
                var activity = scene.activity(stage, STILL_TICK, RING_TICK, null);
                var image = scene.capture(targets, activity, STILL_TICK, MID, View.FULL);
                var id = stageId(stage);
                write(image, report.resolve("portraits").resolve(id + ".png"));
                int column = (stage - 1) % 4, row = (stage - 1) / 4;
                graphics.drawImage(image, 960 * column, 540 * row, 960, 540, null);
                coreSamples(samples, image, id, activity);
            }
        } finally {
            graphics.dispose();
        }
        write(contact, report.resolve("comparison-2x4.png"));
        Files.writeString(report.resolve("core-samples.csv"), samples);
    }

    private static void coreSamples(StringBuilder out, BufferedImage shot, String id, StarLifterEffects.Activity activity) {
        int width = shot.getWidth(), height = shot.getHeight();
        int radius = Math.max(5, width / 120);
        double r = 0, g = 0, b = 0;
        var tones = new java.util.HashSet<Integer>();
        for (int y = height / 2 - radius; y <= height / 2 + radius; y++) {
            for (int x = width / 2 - radius; x <= width / 2 + radius; x++) {
                int pixel = shot.getRGB(x, y);
                tones.add(pixel);
                r += (pixel >>> 16) & 255;
                g += (pixel >>> 8) & 255;
                b += pixel & 255;
            }
        }
        double count = (2.0 * radius + 1) * (2.0 * radius + 1);
        out.append(String.format(Locale.ROOT, "%s,%d,%d,%.2f,%.2f,%.2f,%d,%.6f%n", id, width, height,
                r / count, g / count, b / count, tones.size(), StarLifterGeometry.STAR_RADIUS * activity.stellarScale()));
    }

    private static void captureComparison() throws IOException {
        var baseline = REPORT.resolve("controlled-baseline/portraits");
        var current = REPORT.resolve("controlled-ldr/portraits");
        var manifest = baseline.getParent().resolve("scene.txt");
        if (!Files.isRegularFile(manifest)) return;
        if (!sceneSettings(manifest).equals(sceneSettings(REPORT.resolve("scene.txt")))) {
            System.out.println("Preserved baseline uses different camera or driver settings; skipping the matched sheet");
            return;
        }
        var sheet = new BufferedImage(3840, 1080, BufferedImage.TYPE_INT_RGB);
        var g = sheet.createGraphics();
        configure(g);
        try {
            for (int stage = 1; stage <= STAGES.length; stage++) {
                String name = stageId(stage) + ".png";
                var before = baseline.resolve(name);
                if (!Files.isRegularFile(before)) return;
                int x = (stage - 1) % 4 * 960, y = (stage - 1) / 4 * 540;
                g.drawImage(ImageIO.read(before.toFile()), x, y, 480, 270, null);
                g.drawImage(ImageIO.read(current.resolve(name).toFile()), x + 480, y, 480, 270, null);
                g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 20));
                g.setColor(new Color(190, 208, 232));
                g.drawString("Before", x + 23, y + 316);
                g.drawString("After", x + 503, y + 316);
                g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 25));
                g.setColor(new Color(226, 237, 248));
                g.drawString(stageId(stage).replace('-', ' '), x + 23, y + 393);
            }
        } finally {
            g.dispose();
        }
        write(sheet, REPORT.resolve("comparison-before-after.png"));
    }

    private static java.util.List<String> sceneSettings(Path path) throws IOException {
        return Files.readAllLines(path).stream().filter(line -> !line.startsWith("source=")).toList();
    }

    private static void captureStudy(Scene scene) throws IOException {
        var distances = new BufferedImage(3840, 810, BufferedImage.TYPE_INT_RGB);
        var distanceGraphics = distances.createGraphics();
        configure(distanceGraphics);
        var atmosphere = new BufferedImage(3840, 1080, BufferedImage.TYPE_INT_RGB);
        var atmosphereGraphics = atmosphere.createGraphics();
        var atmosphereSky = new StringBuilder("stage,pixels_brighter_than_sky,pixels_darker_than_sky\n");
        var motion = new StringBuilder("sequence,frame,tick,transition_progress,photosphere_radius,max_rgb_delta,mean_rgb_delta\n");
        try (var comparison = new Targets(scene, 960, 540, true);
             var close = new Targets(scene, 1920, 1080, true)) {
            var sky = scene.capture(comparison, scene.activity(1, STILL_TICK, RING_TICK, null),
                    STILL_TICK, ATMOSPHERE_DISTANCE, View.BACKGROUND);
            for (int stage = 1; stage <= STAGES.length; stage++) {
                var id = stageId(stage);
                var activity = scene.activity(stage, STILL_TICK, RING_TICK, null);
                write(scene.capture(close, activity, STILL_TICK, 1.32f, View.STELLAR), REPORT.resolve("close-ups").resolve(id + ".png"));
                Path stageDebug = REPORT.resolve("debug").resolve(id);
                write(scene.capture(comparison, activity, STILL_TICK, MID, View.PHOTOSPHERE), stageDebug.resolve("photosphere.png"));
                var outerLayers = scene.capture(comparison, activity, STILL_TICK, ATMOSPHERE_DISTANCE, View.ATMOSPHERE);
                write(outerLayers, stageDebug.resolve("atmosphere.png"));
                verifyAtmosphereSky(atmosphereSky, id, sky, outerLayers);
                atmosphereGraphics.drawImage(outerLayers, (stage - 1) % 4 * 960, (stage - 1) / 4 * 540, null);
                var safe = scene.capture(comparison, activity, STILL_TICK, MID, View.FULL);
                drawClearances(safe, StellarRadiusController.settled(stage, 4, STILL_TICK));
                write(safe, stageDebug.resolve("clearance.png"));
                for (int i = 0; i < DISTANCES.length; i++) {
                    var shot = scene.capture(comparison, activity, STILL_TICK, DISTANCES[i], View.FULL);
                    write(shot, REPORT.resolve("distance").resolve(id + "-" + DISTANCE_NAMES[i] + ".png"));
                    distanceGraphics.drawImage(shot, (stage - 1) * 480, i * 270, 480, 270, null);
                }
                captureMotion(scene, comparison, motion, stage);
                if (stage < STAGES.length) captureTransition(scene, comparison, motion, stage);
            }
        } finally {
            distanceGraphics.dispose();
            atmosphereGraphics.dispose();
        }
        write(distances, REPORT.resolve("distance-comparison.png"));
        write(atmosphere, REPORT.resolve("atmosphere-comparison-2x4.png"));
        var grayscale = new BufferedImage(atmosphere.getWidth(), atmosphere.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        new ColorConvertOp(null).filter(atmosphere, grayscale);
        write(grayscale, REPORT.resolve("atmosphere-comparison-grayscale.png"));
        Files.writeString(REPORT.resolve("atmosphere-sky.csv"), atmosphereSky);
        Files.writeString(REPORT.resolve("frame-continuity.csv"), motion);
    }

    private static void verifyAtmosphereSky(StringBuilder report, String stage, BufferedImage sky, BufferedImage atmosphere) {
        int[] background = ((DataBufferInt) sky.getRaster().getDataBuffer()).getData();
        int[] emitting = ((DataBufferInt) atmosphere.getRaster().getDataBuffer()).getData();
        int brightened = 0, darkened = 0;
        for (int i = 0; i < background.length; i++) {
            double difference = displayLuma(emitting[i]) - displayLuma(background[i]);
            if (difference > 2) brightened++;
            if (difference < -2) darkened++;
        }
        require(brightened > 50 && darkened < emitting.length * .03, "visible atmosphere emits with bounded extinction: "
                + stage + ", brighter=" + brightened + ", darker=" + darkened);
        report.append(stage).append(',').append(brightened).append(',').append(darkened).append('\n');
    }

    private static double displayLuma(int pixel) {
        return .2126 * (pixel >>> 16 & 255) + .7152 * (pixel >>> 8 & 255) + .0722 * (pixel & 255);
    }

    private static void captureMotion(Scene scene, Targets targets, StringBuilder motion, int stage) throws IOException {
        String id = stageId(stage);
        BufferedImage previous = null;
        double differences = 0;
        for (int frame = 0; frame < 16; frame++) {
            double tick = STILL_TICK + frame * 1.25;
            var radius = StellarRadiusController.settled(stage, 4, tick);
            var image = scene.capture(targets, scene.activity(stage, tick, RING_TICK, radius), tick, 1.40f, View.STELLAR);
            write(image, REPORT.resolve("animation").resolve(id).resolve(frameFile(frame)));
            differences += measureMotion(motion, id, frame, tick, radius, previous, image);
            previous = image;
        }
        require(differences > .05, "consecutive plasma frames change for " + id);
    }

    private static void captureTransition(Scene scene, Targets targets, StringBuilder motion, int stage) throws IOException {
        var controller = new StellarRadiusController();
        controller.sample(stage, 4, STILL_TICK - 1);
        String id = stageId(stage) + "-to-" + stageId(stage + 1);
        BufferedImage previous = null;
        float previousRadius = Float.NaN;
        StellarRadiusController.Snapshot radius = null;
        for (int frame = 0; frame <= 24; frame++) {
            double tick = STILL_TICK + frame * 6.0;
            radius = controller.sample(stage + 1, 4, tick);
            if (frame > 0) require(Math.abs(radius.photosphereRadius() - previousRadius) < .060,
                    "adjacent transition frames stay continuous for " + id);
            require(radius.photosphereRadius() <= radius.maxSafeRadius(), "transition obeys safe radius for " + id);
            var image = scene.capture(targets, scene.activity(stage + 1, tick, RING_TICK + 3 * frame, radius),
                    tick, MID, View.FULL);
            write(image, REPORT.resolve("evolution").resolve(id).resolve(frameFile(frame)));
            measureMotion(motion, id, frame, tick, radius, previous, image);
            previous = image;
            previousRadius = radius.photosphereRadius();
        }
        require(radius != null && radius.transitionProgress() >= .999f, "evolution settles for " + id);
    }

    private static double measureMotion(StringBuilder out, String id, int frame, double tick,
                                        StellarRadiusController.Snapshot radius, BufferedImage previous, BufferedImage next) {
        int max = 0, count = 0;
        long sum = 0;
        if (previous != null) {
            int[] a = ((DataBufferInt) previous.getRaster().getDataBuffer()).getData();
            int[] b = ((DataBufferInt) next.getRaster().getDataBuffer()).getData();
            for (int i = 0; i < a.length; i += 17) {
                int delta = 0;
                for (int shift = 0; shift <= 16; shift += 8) {
                    delta += Math.abs((a[i] >>> shift & 255) - (b[i] >>> shift & 255));
                }
                max = Math.max(max, delta);
                sum += delta;
                count++;
            }
        }
        double mean = count == 0 ? 0.0 : sum / (count * 3.0);
        out.append(String.format(Locale.ROOT, "%s,%d,%.2f,%.6f,%.6f,%d,%.5f%n",
                id, frame, tick, radius.transitionProgress(), radius.photosphereRadius(), max, mean));
        return mean;
    }

    private static void verifyDepth(Scene scene) throws IOException {
        try (var targets = new Targets(scene, 960, 540, false)) {
            scene.draw(targets, scene.activity(8, STILL_TICK, RING_TICK, null), STILL_TICK, 1.40f, View.BACKGROUND);
            targets.output.bindWrite(true);
            RenderSystem.depthMask(true);
            RenderSystem.enableScissor(487, 248, 53, 62);
            glClearColor(.12f, .16f, .19f, 1);
            glClearDepth(.08);
            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
            RenderSystem.disableScissor();
            var before = read(targets.output);
            scene.drawStellar(scene.activity(8, STILL_TICK, RING_TICK, null), STILL_TICK,
                    camera(1.40f), projection(960, 540), View.STELLAR);
            var after = read(targets.output);
            int changed = 0;
            for (int y = 230; y < 292; y++) {
                for (int x = 487; x < 540; x++) {
                    require(before.getRGB(x, y) == after.getRGB(x, y), "opaque foreground rejects stellar FX");
                }
                if (before.getRGB(470, y) != after.getRGB(470, y)) changed++;
            }
            require(changed > 20, "stellar FX drew outside the foreground occluder");
            write(after, REPORT.resolve("debug").resolve("depth-occlusion.png"));
        }
    }

    private static void verifyProjectedRadii(Scene scene) throws IOException {
        var report = new StringBuilder("stage,photosphere_radius,expected_diameter_px,measured_diameter_px\n");
        try (var targets = new Targets(scene, 960, 540, false)) {
            var background = scene.capture(targets, scene.activity(1, STILL_TICK, RING_TICK, null),
                    STILL_TICK, MID, View.BACKGROUND);
            int y = background.getHeight() / 2;
            for (int stage = 1; stage <= STAGES.length; stage++) {
                var activity = scene.activity(stage, STILL_TICK, RING_TICK, null);
                var image = scene.capture(targets, activity, STILL_TICK, MID, View.PHOTOSPHERE);
                int measured = 0;
                for (int x = 0; x < image.getWidth(); x++) {
                    int pixel = image.getRGB(x, y), sky = background.getRGB(x, y);
                    boolean star = false;
                    for (int shift = 0; shift <= 16; shift += 8) {
                        star |= (pixel >>> shift & 255) - (sky >>> shift & 255) > 45;
                    }
                    if (star) measured++;
                }
                double radius = activity.photosphereRadius();
                double expected = image.getHeight() * radius / (Math.tan(FOV / 2) * Math.sqrt(MID * MID - radius * radius));
                require(Math.abs(expected - measured) <= Math.max(5, expected * .08),
                        "projected radius mismatch at " + stageId(stage) + ": " + measured + " / " + expected);
                report.append(String.format(Locale.ROOT, "%s,%.6f,%.3f,%d%n", stageId(stage), radius, expected, measured));
            }
        }
        Files.writeString(REPORT.resolve("projected-radii.csv"), report);
    }

    private static void drawClearances(BufferedImage shot, StellarRadiusController.Snapshot data) {
        int width = shot.getWidth(), height = shot.getHeight();
        var geometry = StellarRadiusController.geometry();
        float[] clear = geometry.ringClearances();
        float[] radii = {data.photosphereRadius(), data.coronaRadius(), data.maxSafeRadius(), data.radiationRadius(),
                clear[0], clear[1], clear[2], clear[3]};
        String[] labels = {"Photosphere", "Corona", "Safe clearance", "Radiation",
                "Inner ring sweep", "Second ring sweep", "Third ring sweep", "Outer ring sweep"};
        var g = shot.createGraphics();
        configure(g);
        g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        for (int i = radii.length - 1; i >= 0; i--) {
            float r = radii[i];
            if (r >= MID) continue;
            g.setColor(BOUNDARIES[i]);
            g.setStroke(new BasicStroke(1.25f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1,
                    i >= 2 ? new float[]{5, 4} : null, 0));
            circle(g, width, height, r);
            String label = String.format(Locale.ROOT, "%s %.4f", labels[i], r);
            if (i >= 4) {
                var ring = geometry.rings().get(i - 4);
                double far = Math.hypot(ring.outer(), ring.halfHeight());
                circle(g, width, height, far);
                label += String.format(Locale.ROOT, "–%.4f", far);
            }
            g.drawString(label, 15, 24 + i * 19);
        }
        g.dispose();
    }

    private static void circle(Graphics2D g, int width, int height, double radius) {
        int pixel = (int) Math.round(height * .5 / Math.tan(FOV / 2) * radius / Math.sqrt(MID * MID - radius * radius));
        g.drawOval(width / 2 - pixel, height / 2 - pixel, 2 * pixel, 2 * pixel);
    }

    private static void benchmark(Scene scene) throws IOException {
        var csv = new StringBuilder("source,output,stage,frames,gpu_p50_ms,gpu_p95_ms,cpu_p50_ms,cpu_p95_ms,"
                + "frame_p50_ms,frame_p95_ms,frame_max_ms,target_bytes\n");
        try (var ldr = new Targets(scene, 960, 540, false)) {
            benchmark(scene, ldr, csv, "scene-ldr");
        }
        if (!BASELINE) {
            try (var hdr = new Targets(scene, 960, 540, true)) {
                benchmark(scene, hdr, csv, "scene-hdr");
            }
        }
        Files.writeString(REPORT.resolve("performance.csv"), csv);
    }

    private static void benchmark(Scene scene, Targets targets, StringBuilder csv, String output) {
        int query = glGenQueries();
        try {
            for (int stage = 1; stage <= STAGES.length; stage++) {
                System.setProperty("gt_shanhai.starLifter.profileScene", output + "/" + stageId(stage));
                var activity = scene.activity(stage, STILL_TICK, RING_TICK, null);
                for (int i = 0; i < 14; i++) scene.draw(targets, activity, STILL_TICK + i, MID, View.FULL);
                glFinish();
                int count = 30;
                var gpu = new double[count];
                var cpu = new double[count];
                var wall = new double[count];
                for (int i = 0; i < count; i++) {
                    StarLifterProfile.startFrame();
                    long start = System.nanoTime();
                    glBeginQuery(GL_TIME_ELAPSED, query);
                    scene.draw(targets, activity, STILL_TICK + i, MID, View.FULL);
                    glEndQuery(GL_TIME_ELAPSED);
                    cpu[i] = (System.nanoTime() - start) / 1e6;
                    gpu[i] = glGetQueryObjectui64(query, GL_QUERY_RESULT) / 1e6;
                    wall[i] = (System.nanoTime() - start) / 1e6;
                    StarLifterProfile.endFrame();
                }
                csv.append(String.format(Locale.ROOT, "%s,%s,%s,%d,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f,%.5f,%d%n",
                        BASELINE ? "before" : "after", output, stageId(stage), count, quantile(gpu, .50), quantile(gpu, .95),
                        quantile(cpu, .50), quantile(cpu, .95), quantile(wall, .50), quantile(wall, .95), quantile(wall, 1),
                        targets.attachmentBytes() + (targets.linear == null ? 0 : scene.hdr.storageBytes())));
            }
        } finally {
            glDeleteQueries(query);
        }
    }

    private static double quantile(double[] data, double p) {
        Arrays.sort(data);
        return data[Math.max(0, (int) Math.ceil(data.length * p) - 1)];
    }

    private enum View { FULL, STELLAR, PHOTOSPHERE, ATMOSPHERE, BACKGROUND }

    private static final class Scene implements AutoCloseable {
        private final StellarHdr hdr;
        private final SkyTransfer transfer = new SkyTransfer();
        private final ShaderInstance sky;
        private final ShaderInstance material = StarLifterTerminalPreview.materialShader();
        private final VertexBuffer skyQuad, sphere;
        private final VertexBuffer[] rings = new VertexBuffer[StarLifterGeometry.RINGS.size()];
        private final net.minecraft.client.renderer.texture.DynamicTexture atlas, sprites;

        Scene(ResourceProvider resources) throws IOException {
            hdr = BASELINE ? null : new StellarHdr(resources);
            atlas = StarLifterMaterialGpuProbe.atlas();
            sprites = StarLifterMaterialGpuProbe.sprites();
            sphere = StarLifterEffects.bakeSurface();
            for (int i = 0; i < rings.length; i++) rings[i] = mesh(i);
            sky = new ShaderInstance(resources, new ResourceLocation("gt_shanhai", "stellar_background"), DefaultVertexFormat.POSITION_TEX);
            skyQuad = StarLifterRenderer.uploadMesh(DefaultVertexFormat.POSITION_TEX, buffer -> {
                buffer.vertex(-1, -1, 0).uv(0, 1).endVertex();
                buffer.vertex(1, -1, 0).uv(1, 1).endVertex();
                buffer.vertex(1, 1, 0).uv(1, 0).endVertex();
                buffer.vertex(-1, 1, 0).uv(0, 0).endVertex();
            });
            StarLifterTerminalPreview.fixedMesh();
            RenderSystem.setShaderFogStart(1_000_000f);
            RenderSystem.setShaderFogEnd(2_000_000f);
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }

        StarLifterEffects.Activity activity(int stage, double tick, double ringTicks, StellarRadiusController.Snapshot size) {
            var state = new StarLifterEffects.Activity(.90f, .72f, 0, 0, 1, ringTicks, .68f, .56f, 0,
                    4, 0, .78f, 1, -1, 0, 0, 0, (1L << 60) - 1, 1, stage,
                    new StarLifterMaterialRender.Reconstruction(4, 4, 112));
            if (BASELINE) return state;
            return state.withRadius(size == null ? StellarRadiusController.settled(stage, 4, tick) : size);
        }

        StarLifterEffects.Activity activity(int stage, double tick, double ringTicks, StellarRadiusController.Snapshot size, int mode) {
            return operation(stage, tick, ringTicks, size, new float[]{0, .58f, .95f, 1}[mode],
                    new float[]{0, .09f, .79f, .98f}[mode], mode == 3 ? .93f : 0, mode == 0 ? 1 : 0);
        }

        StarLifterEffects.Activity operatingRamp(int stage, double tick, double ringTicks, int mode, int frame) {
            float ignition = Math.clamp((frame - 10f) / 17, 0, 1);
            float load = .87f * Math.clamp((frame - 24f) / 15, 0, 1);
            float fault = .93f * Math.clamp((frame - 49f) / 11, 0, 1);
            return operation(stage, tick, ringTicks, null, ignition, load, fault, mode == 0 ? 1 : 0);
        }

        private StarLifterEffects.Activity operation(int stage, double tick, double ringTicks, StellarRadiusController.Snapshot size,
                                                    float ignition, float load, float fault, float standby) {
            var state = new StarLifterEffects.Activity(ignition, load, fault, 0, 1, ringTicks,
                    ignition * .9f, load, 0, 4, ignition, ignition * .88f, 1, -1, 0, 0, standby, 0,
                    ignition, stage, new StarLifterMaterialRender.Reconstruction(4, 4, 112));
            return state.withRadius(size == null ? StellarRadiusController.settled(stage, 4, tick) : size);
        }

        BufferedImage capture(Targets targets, StarLifterEffects.Activity activity, double tick, float distance, View view) {
            draw(targets, activity, tick, distance, view);
            return read(targets.output);
        }

        void draw(Targets targets, StarLifterEffects.Activity activity, double tick, float distance, View view) {
            if (targets.linear == null) {
                drawScene(targets.output, targets.sky, activity, tick, distance, view, false);
            } else {
                try (var ignored = StellarHdr.beginLinear()) {
                    drawScene(targets.linear, targets.sky, activity, tick, distance, view, true);
                }
                hdr.resolve(targets.linear, targets.output, EXPOSURE);
            }
        }

        private void drawScene(TextureTarget target, TextureTarget skyTarget, StarLifterEffects.Activity activity,
                               double tick, float distance, View view, boolean linear) {
            target.bindWrite(true);
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            glClearDepth(1);
            glClear(GL_DEPTH_BUFFER_BIT);
            transfer.draw(skyTarget.getColorTextureId(), linear);
            var camera = camera(distance);
            var projection = projection(target.width, target.height);
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            if (view == View.FULL) drawStructure(camera, projection, activity, tick, distance);
            if (view != View.BACKGROUND) drawStellar(activity, tick, camera, projection, view);
        }

        private void drawStructure(Matrix4f camera, Matrix4f projection, StarLifterEffects.Activity activity,
                                   double tick, float distance) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL_LEQUAL);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.setShaderTexture(0, atlas.getId());
            material.setSampler("MaterialSprites", sprites.getId());
            material.safeGetUniform("WorldSurface").set(0);
            material.safeGetUniform("ObservationLight").set(.42f);
            material.safeGetUniform("MaterialTier").set(4f);
            material.safeGetUniform("MaterialTimeline").set(4f, 4f, 112f, 127f);
            var motion = new StarLifterMaterialRender.Animation(.40f, (float) tick / 20, activity.ignition(),
                    activity.load(), 1, 0, distance > 7 ? 1 : 4, true, 0, 0, .10f, 0);
            motion.bind(material);
            if (!BASELINE) StarLifterEffects.illuminate(material, activity);
            try (var sample = StarLifterProfile.begin("OffscreenStructure", true)) {
                var fixed = StarLifterTerminalPreview.fixedMesh();
                StarLifterMaterialRender.surface(material, -1);
                if (!BASELINE) StarLifterEffects.occluders(material, activity, null, -1);
                fixed.bind();
                fixed.drawWithShader(camera, projection, material);
                for (int i = 0; i < rings.length; i++) {
                    StarLifterMaterialRender.surface(material, i);
                    if (!BASELINE) StarLifterEffects.occluders(material, activity, null, i);
                    rings[i].bind();
                    rings[i].drawWithShader(new Matrix4f(camera).rotate(StarLifterGeometry.RINGS.get(i).orientation(activity.ringTicks())),
                            projection, material);
                }
                StarLifterProfile.draw(sample, 5, 0, 0);
            } finally {
                VertexBuffer.unbind();
            }
            StarLifterRig.drawWithAtlas(camera, projection, HEADING, activity, tick, distance > 7 ? 1 : 4,
                    ALL_RINGS, StarLifterGeometry.DEFAULT_RADIUS, atlas.getId(), sprites.getId(), motion);
        }

        void drawStellar(StarLifterEffects.Activity activity, double tick, Matrix4f camera, Matrix4f projection, View view) {
            Vec3 eye = new Vec3(camera.originAffine(new Vector3f()));
            Vec3 up = new Vec3(camera.positiveY(new Vector3f()));
            float detail = eye.length() >= 7 ? .9f : 4;
            if (BASELINE) {
                StarLifterEffects.drawPlasma(sphere, camera, projection, eye, up, HEADING, tick, activity, 1, detail);
            } else {
                StarLifterEffects.drawPlasma(sphere, camera, projection, eye, HEADING, tick, activity, 1, detail,
                        view != View.ATMOSPHERE, view != View.PHOTOSPHERE, view == View.FULL ? ALL_RINGS : 0, 0);
            }
            if (view == View.FULL || view == View.STELLAR && !CORONA) {
                try (var profile = StarLifterProfile.begin("OffscreenStreams", true)) {
                    boolean full = view == View.FULL;
                    if (BASELINE) {
                        int vertices = StarLifterStreams.draw(camera, projection, HEADING, tick, activity, detail,
                                full ? ALL_RINGS : 0, true, full, full);
                        StarLifterProfile.draw(profile, vertices > 0 ? 1 : 0, vertices, 0);
                    } else if (full) {
                        StarLifterStreams.draw(camera, projection, HEADING, tick, activity, detail, ALL_RINGS,
                                true, true, StarLifterRig.inlet(activity.reconstruction())).record(profile);
                    }
                }
            }
        }

        void drawSky(TextureTarget background) {
            background.bindWrite(true);
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();
            RenderSystem.disableBlend();
            RenderSystem.colorMask(true, true, true, true);
            sky.safeGetUniform("Scene").set(background.width / (float) background.height, 61, 1, 1);
            sky.safeGetUniform("Display").set(4, 3, 1, 0);
            skyQuad.bind();
            skyQuad.drawWithShader(new Matrix4f(), new Matrix4f(), sky);
            VertexBuffer.unbind();
        }

        @Override public void close() {
            if (hdr != null) hdr.close();
            for (var ring : rings) ring.close();
            skyQuad.close();
            sky.close();
            sphere.close();
            sprites.close();
            atlas.close();
            transfer.close();
        }
    }

    private static Matrix4f camera(float distance) {
        return new Matrix4f().translation(0, 0, -distance).rotateX((float) Math.toRadians(25))
                .rotateY((float) Math.toRadians(21));
    }

    private static Matrix4f projection(int width, int height) {
        return new Matrix4f().perspective(FOV, width / (float) height, .05f, 40);
    }

    private static VertexBuffer mesh(int ring) {
        return StarLifterRenderer.uploadMesh(DefaultVertexFormat.NEW_ENTITY, buffer ->
                StarLifterGeometry.ring(ring, (surface, a, b, c, d) -> {
                    var side = new Vec3(b.x() - a.x(), b.y() - a.y(), b.z() - a.z());
                    var diagonal = new Vec3(c.x() - a.x(), c.y() - a.y(), c.z() - a.z());
                    var normal = side.cross(diagonal).normalize();
                    int tone = (int) (213 + 34 * Math.max(0, normal.y()));
                    double arc = .5 * (Math.hypot(a.x(), a.z()) + Math.hypot(c.x(), c.z()));
                    int light = StarLifterRenderer.ringMetricLight(arc);
                    for (var point : new StarLifterGeometry.Point[]{a, b, c, d}) {
                        buffer.vertex(point.x(), point.y(), point.z()).color(tone, tone - surface.ordinal(), tone, 255)
                                .uv(0, 0).overlayCoords(0).uv2(light)
                                .normal((float) normal.x, (float) normal.y, (float) normal.z).endVertex();
                    }
                }));
    }

    private static final class Targets implements AutoCloseable {
        private final TextureTarget linear, output, sky;

        Targets(Scene scene, int width, int height, boolean hdr) {
            output = new TextureTarget(width, height, true, false);
            linear = hdr ? StellarHdr.createTarget(width, height, true) : null;
            sky = new TextureTarget(width, height, false, false);
            scene.drawSky(sky);
        }

        long attachmentBytes() {
            return (long) output.width * output.height * (linear == null ? 12 : 24);
        }

        @Override public void close() {
            output.destroyBuffers();
            if (linear != null) linear.destroyBuffers();
            sky.destroyBuffers();
        }
    }

    private static final class SkyTransfer implements AutoCloseable {
        private final int program = glCreateProgram();
        private final int vao = glGenVertexArrays();
        private final int linear;

        SkyTransfer() {
            int vertex = compile(GL_VERTEX_SHADER, """
                    #version 150
                    out vec2 uv;
                    void main() {
                        uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                        gl_Position = vec4(2.0 * uv - 1.0, 0, 1);
                    }
                    """);
            int fragment = compile(GL_FRAGMENT_SHADER, """
                    #version 150
                    uniform sampler2D Sky;
                    uniform int Linear;
                    in vec2 uv;
                    out vec4 fragColor;
                    void main() {
                        vec3 c = texture(Sky, uv).rgb;
                        if (Linear != 0) c = mix(c / 12.92, pow((c + .055) / 1.055, vec3(2.4)),
                                step(vec3(.04045), c));
                        fragColor = vec4(c, 1);
                    }
                    """);
            glAttachShader(program, vertex);
            glAttachShader(program, fragment);
            glLinkProgram(program);
            glDeleteShader(vertex);
            glDeleteShader(fragment);
            require(glGetProgrami(program, GL_LINK_STATUS) == GL_TRUE, glGetProgramInfoLog(program));
            linear = glGetUniformLocation(program, "Linear");
        }

        void draw(int texture, boolean outputLinear) {
            RenderSystem.disableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            GlStateManager._activeTexture(GL_TEXTURE0);
            GlStateManager._bindTexture(texture);
            glBindVertexArray(vao);
            glUseProgram(program);
            glUniform1i(linear, outputLinear ? 1 : 0);
            glDrawArrays(GL_TRIANGLES, 0, 3);
            glUseProgram(0);
            glBindVertexArray(0);
        }

        private static int compile(int kind, String source) {
            int shader = glCreateShader(kind);
            glShaderSource(shader, source);
            glCompileShader(shader);
            require(glGetShaderi(shader, GL_COMPILE_STATUS) == GL_TRUE, glGetShaderInfoLog(shader));
            return shader;
        }

        @Override public void close() {
            glDeleteProgram(program);
            glDeleteVertexArrays(vao);
        }
    }

    private static BufferedImage read(TextureTarget target) {
        int width = target.width, height = target.height;
        var pixels = memAllocInt(width * height);
        try {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
            glReadPixels(0, 0, width, height, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
            var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            int[] colors = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            for (int y = 0; y < height; y++) pixels.get((height - 1 - y) * width, colors, y * width, width);
            return image;
        } finally {
            memFree(pixels);
        }
    }

    private static void configure(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    }

    private static void write(BufferedImage image, Path file) throws IOException {
        Files.createDirectories(file.getParent());
        require(ImageIO.write(image, "png", file.toFile()), "PNG encoder registered");
    }

    private static String stageId(int stage) {
        return String.format(Locale.ROOT, "%02d-%s", stage, STAGES[stage - 1]);
    }

    private static String frameFile(int frame) {
        return String.format(Locale.ROOT, "%03d.png", frame);
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }
}
