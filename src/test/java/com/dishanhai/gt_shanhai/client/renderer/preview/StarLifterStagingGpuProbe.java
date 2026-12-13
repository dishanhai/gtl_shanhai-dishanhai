package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.datafixers.util.Pair;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.electronwill.nightconfig.core.CommentedConfig;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER;
import static org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER_BINDING;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL33.*;

public final class StarLifterStagingGpuProbe {
    private static final Path REPORTS = Path.of(System.getProperty("starLifter.staging.report", "build/reports/star-lifter-sers"));
    private static int atlasId, spritesId;
    private StarLifterStagingGpuProbe() {}

    public static void main(String[] args) throws IOException {
        if (!glfwInit()) throw new IllegalStateException("GLFW initialization failed");
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            long window = glfwCreateWindow(32, 32, "Star Lifter staging probe", 0, 0);
            if (window == 0) throw new IllegalStateException("OpenGL context creation failed");
            try {
                glfwMakeContextCurrent(window);
                GL.createCapabilities();
                RenderSystem.initRenderThread();
                verifyCompositeDepthMask();
                if (java.util.Arrays.asList(args).contains("--depth-only")) return;
                verifyReuse();
                verifyRefractionCapture();
                verifySersPasses();
            } finally {
                glfwDestroyWindow(window);
            }
        } finally {
            glfwTerminate();
        }
    }

    private static void verifyCompositeDepthMask() {
        com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap.initialize();
        var interrupted = new IllegalStateException("draw interrupted");
        for (boolean before : new boolean[] {false, true}) {
            for (boolean fail : new boolean[] {false, true}) {
                RenderSystem.depthMask(before);
                try {
                    StarLifterRenderer.withOpaqueDepth(() -> {
                        require(glGetBoolean(GL_DEPTH_WRITEMASK), "opaque pass writes depth");
                        if (fail) throw interrupted;
                    });
                    require(!fail, "draw interruption propagated");
                } catch (IllegalStateException failure) {
                    if (failure != interrupted) throw failure;
                }
                require(glGetBoolean(GL_DEPTH_WRITEMASK) == before, "caller depth mask restored");
            }
        }
        System.out.println("Oculus composite depth mask: both caller states restored after normal and interrupted draws.");
    }

    private static void verifySersPasses() throws IOException {
        com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap.initialize();
        var shaders = new ArrayList<Pair<ShaderInstance, Consumer<ShaderInstance>>>();
        Path reports = Files.createDirectories(REPORTS);
        try (var pack = new PathPackResources("SERS GPU probe", Path.of("."), true)) {
            var event = new RegisterShadersEvent(id -> {
                String path = "assets/" + id.getNamespace() + "/" + id.getPath();
                var source = StarLifterStagingGpuProbe.class.getResource("/" + path);
                return source == null ? Optional.empty() : Optional.of(new Resource(pack, source::openStream));
            }, shaders);
            StarLifterRig.register(event);
            StarLifterEffects.registerShader(event);
            StarLifterStreams.register(event);
            StarLifterRefraction.register(event);
            require(shaders.size() == 4, "registered all SERS shader programs");
            shaders.forEach(entry -> entry.getSecond().accept(entry.getFirst()));
            var config = CommentedConfig.inMemory();
            ShanhaiUiClientConfig.SPEC.correct(config);
            ShanhaiUiClientConfig.SPEC.setConfig(config);
            var target = new TextureTarget(960, 540, true, false);
            var camera = new Matrix4f().translation(0f, 0f, -5f).rotateX((float) Math.toRadians(28));
            var projection = new Matrix4f().perspective((float) Math.toRadians(38), target.width / (float) target.height, .05f, 40);
            var heading = new Quaternionf();
            RenderSystem.setShaderFogStart(1000);
            RenderSystem.setShaderFogEnd(2000);
            int query = glGenQueries();
            try (var photosphere = StarLifterEffects.bakeSurface();
                 var atlas = StarLifterMaterialGpuProbe.atlas(); var sprites = StarLifterMaterialGpuProbe.sprites()) {
                atlasId = atlas.getId();
                spritesId = sprites.getId();
                var idle = activity(0, 0, 1, 0, 0, 1, 0);
                var active = activity(1, 1, 4, 0, 1, .29f, 0);
                var isolatedFault = activity(1, 1, 4, 0, 1, .29f, 1);
                for (var sample : java.util.Map.of("dormant", idle, "rated", active, "local-fault", isolatedFault).entrySet()) {
                    target.bindWrite(true);
                    clear();
                    render(camera, projection, heading, sample.getValue(), photosphere, 4);
                    writeCapture(target, reports.resolve(sample.getKey() + ".png"));
                }
                require(Files.mismatch(reports.resolve("rated.png"), reports.resolve("local-fault.png")) >= 0,
                        "local interlock changes the drawn equipment and flows");
                require(Files.mismatch(reports.resolve("rated.png"), reports.resolve("dormant.png")) >= 0,
                        "dormant and rated render differently");
                verifyCollectorStreams(target, projection, heading, config, active, reports);
                verifySpectra(target, camera, projection, heading, photosphere, reports);
                verifyLens(target, camera, projection, heading, active);
                var timing = new StringBuilder("instances,detail,gpu_ms_per_frame\n");
                for (int count : new int[]{1, 2, 4, 8}) {
                    var views = new Matrix4f[count];
                    for (int n = 0; n < count; n++) {
                        views[n] = new Matrix4f(camera).translate((n % 4 - 1.5f) * .37f, (n / 4) * .46f, -n * .25f);
                    }
                    for (int detail : new int[]{0, 4}) {
                        for (int frame = 0; frame < 30; frame++) {
                            renderFrame(views, projection, heading, active, photosphere, detail);
                        }
                        glFinish();
                        double[] repeats = new double[5];
                        for (int run = 0; run < repeats.length; run++) {
                            glBeginQuery(GL_TIME_ELAPSED, query);
                            for (int frame = 0; frame < 48; frame++) {
                                renderFrame(views, projection, heading, active, photosphere, detail);
                            }
                            glEndQuery(GL_TIME_ELAPSED);
                            repeats[run] = glGetQueryObjectui64(query, GL_QUERY_RESULT) / 48_000_000.0;
                        }
                        Arrays.sort(repeats);
                        double gpuMs = repeats[2];
                        require(gpuMs > 0, "positive submitted GPU time");
                        timing.append(String.format(Locale.ROOT, "%d,%d,%.4f%n", count, detail, gpuMs));
                    }
                }
                require(glGetError() == GL_NO_ERROR, "equipment, plasma, streams and lens GL state");
                Files.writeString(reports.resolve("gpu.csv"), timing);
                System.out.println("SERS " + glGetString(GL_RENDERER) + "\n" + timing);
            } finally {
                glDeleteQueries(query);
                StarLifterRig.release();
                StarLifterMaterialRender.release();
                StarLifterStreams.release();
                StarLifterEffects.release();
                StarLifterRefraction.release();
                target.destroyBuffers();
            }
        } finally {
            shaders.forEach(entry -> entry.getFirst().close());
        }
    }

    private static StarLifterEffects.Activity activity(float charge, float load, float tier, float scan,
                                                       float field, float wave, int nodes) {
        return activity(charge, load, tier, scan, field, wave, nodes, 0);
    }

    private static StarLifterEffects.Activity activity(float charge, float load, float tier, float scan,
                                                       float field, float wave, int nodes, int spectrum) {
        return new StarLifterEffects.Activity(charge, load, 0, 0, .86f, 105, .62f, .4f, 0,
                tier, scan, field, wave, -1, 103, nodes, 0, (1L << 60) - 1, 1, spectrum,
                new StarLifterMaterialRender.Reconstruction(tier, tier, 112));
    }

    private static void render(Matrix4f camera, Matrix4f projection, Quaternionf heading, StarLifterEffects.Activity activity,
                               com.mojang.blaze3d.vertex.VertexBuffer photosphere, int detail) {
        var motion = new StarLifterMaterialRender.Animation(.4f, 6f, activity.ignition(), activity.load(), 1,
                activity.fault(), detail, true, activity.scan(), 0, .10f, activity.nodeFaults());
        StarLifterRig.drawWithAtlas(camera, projection, heading, activity, 130, detail, 15, 68, atlasId, spritesId, motion);
        StarLifterEffects.drawPlasma(photosphere, camera, projection, new Vec3(camera.originAffine(new org.joml.Vector3f())),
                new Vec3(camera.positiveY(new org.joml.Vector3f())), heading, 130, activity, 1, detail);
        StarLifterStreams.draw(camera, projection, heading, 130, activity, detail, 15, true, false, true);
    }

    private static void verifyCollectorStreams(TextureTarget target, Matrix4f projection, Quaternionf heading,
                                               CommentedConfig config, StarLifterEffects.Activity active,
                                               Path reports) throws IOException {
        var camera = new Matrix4f().translation(0, 0, -2.15f).rotateX(.6f);
        var scan = activity(0, 0, 4, 1, .58f, 1, 0);
        var locked = activity(0, 0, 4, 1, .58f, 1, 1);
        var blocked = activity(1, 1, 4, 0, 1, 1, 0xfff);
        var inlet = StarLifterRig.inlet(active.reconstruction());
        clear();
        int[] background = pixels(target);
        StarLifterEffects.drawCollectors(camera, projection, heading, 130, active, 4, 15, true, true, false, inlet);
        require(Arrays.equals(background, pixels(target)), "hidden collection leaves no visible trace");
        var dormant = StarLifterStreams.draw(camera, projection, heading, 130, active.withoutOperations(),
                4, 15, true, false, inlet);
        require(dormant.draws() == 0 && dormant.vertices() == 0 && Arrays.equals(background, pixels(target)),
                "dormant streams submit no geometry");
        var scanning = StarLifterStreams.draw(camera, projection, heading, 130, scan, 4, 1, true, false, inlet);
        int[] sweep = pixels(target);
        require(scanning.draws() == 1 && !Arrays.equals(background, sweep), "scanning without motes");
        writeCapture(target, reports.resolve("scan.png"));

        // Looking down the collector axis used to hide the entire sweep behind the star for half a cycle.
        var pole = new Matrix4f().translation(0, 0, -2.15f).rotateX((float) Math.PI / 2)
                .rotate(StarLifterGeometry.RINGS.getFirst().orientation(scan.ringTicks()).conjugate());
        int center = target.height / 2 * target.width + target.width / 2;
        for (double tick : new double[]{21, 65}) {
            clear();
            StarLifterStreams.draw(pole, projection, heading, tick, scan, 4, 1, true, false, inlet);
            require(pixels(target)[center] != background[center], "the calibration arc crosses the visible pole");
        }

        clear();
        StarLifterStreams.draw(camera, projection, heading, 130, locked, 4, 1, true, false, inlet);
        int[] warning = pixels(target);
        int red = 0, unchanged = 0;
        for (int i = 0; i < warning.length; i++) {
            if (warning[i] == sweep[i] && sweep[i] != background[i]) unchanged++;
            if (warning[i] != sweep[i] && (warning[i] & 255) > 90
                    && (warning[i] & 255) > 2 * (warning[i] >> 8 & 255)) red++;
        }
        require(red > 0 && unchanged > red, "a local interlock marks its own bay while other traces remain");
        writeCapture(target, reports.resolve("scan-interlock.png"));

        clear();
        var rated = StarLifterStreams.draw(camera, projection, heading, 130, active, 4, 15, true, false, inlet);
        int[] frame = pixels(target);
        require(rated.draws() == 2 && rated.vertices() > scanning.vertices(), "rated curves and motes");
        clear();
        StarLifterStreams.draw(camera, projection, heading, 130 + StarLifterEffects.PLASMA_PERIOD,
                active, 4, 15, true, false, inlet);
        require(Arrays.equals(frame, pixels(target)), "the same wrapped phases reproduce the same picture");
        clear();
        StarLifterStreams.draw(camera, projection, heading, 141, active, 4, 15, true, false, inlet);
        require(!Arrays.equals(frame, pixels(target)), "collection advances with the game clock");
        clear();
        glClearDepth(0);
        glClear(GL_DEPTH_BUFFER_BIT);
        StarLifterStreams.draw(camera, projection, heading, 130, active, 4, 15, true, false, inlet);
        require(Arrays.equals(background, pixels(target)), "opaque foreground blocks every stream");
        clear();
        StarLifterStreams.draw(camera, projection, heading, 130, active, 4, 15, true, false, StarLifterRig.Inlet.BARE);
        require(!Arrays.equals(frame, pixels(target)), "a hidden rig moves the receiver to the bare ring");
        clear();
        var far = StarLifterStreams.draw(camera, projection, heading, 130, active, 0, 15, true, false, inlet);
        require(far.draws() == 1 && far.vertices() < scanning.vertices() && !Arrays.equals(background, pixels(target)),
                "far detail keeps the primary traces with a smaller mesh");
        require(StarLifterStreams.draw(camera, projection, heading, 130, active, 4, 14, true, false, inlet).draws() == 1,
                "an invisible collector ring submits no motes");
        require(StarLifterStreams.draw(camera, projection, heading, 130, blocked, 4, 15, true, false, inlet).draws() == 1,
                "interlocking every bay skips the particle pass");
        try {
            config.set("starLifter.effects.particles", false);
            config.set("starLifter.effects.calibration", false);
            ShanhaiUiClientConfig.SPEC.setConfig(config);
            clear();
            var curves = StarLifterStreams.draw(camera, projection, heading, 130, active, 4, 15, true, false, inlet);
            require(curves.equals(scanning) && !Arrays.equals(background, pixels(target)),
                    "particle switch preserves the curves");
            clear();
            StarLifterStreams.draw(pole, projection, heading, 65, scan, 4, 1, true, false, inlet);
            require(pixels(target)[center] == background[center], "calibration switch hides the sweep");
        } finally {
            config.set("starLifter.effects.particles", true);
            config.set("starLifter.effects.calibration", true);
            ShanhaiUiClientConfig.SPEC.setConfig(config);
        }
        System.out.println("Collector stream submissions: far=" + far + ", scanning=" + scanning + ", rated=" + rated);
    }

    private static int[] pixels(TextureTarget target) {
        int[] pixels = new int[target.width * target.height];
        glReadPixels(0, 0, target.width, target.height, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
        return pixels;
    }

    private static void verifySpectra(TextureTarget target, Matrix4f camera, Matrix4f projection, Quaternionf heading,
                                      com.mojang.blaze3d.vertex.VertexBuffer photosphere, Path reports) throws IOException {
        for (int spectrum : new int[]{1, 2, 4}) {
            clear();
            render(camera, projection, heading, activity(.8f, .6f, 3, 0, .7f, 1, 0, spectrum), photosphere, 2);
            Path path = reports.resolve("spectrum-" + spectrum + ".png");
            writeCapture(target, path);
            var image = ImageIO.read(path.toFile());
            int red = 0, blue = 0, clipped = 0;
            var tones = new java.util.HashSet<Integer>();
            int centerY = image.getHeight() / 2;
            for (int y = centerY - 20; y < centerY + 20; y++) {
                for (int x = image.getWidth() / 2 - 20; x < image.getWidth() / 2 + 20; x++) {
                    int pixel = image.getRGB(x, y);
                    int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
                    red += r;
                    blue += b;
                    if (r == 255 || g == 255 || b == 255) clipped++;
                    tones.add(pixel);
                }
            }
            require(spectrum == 4 ? blue > red : red > blue, "spectral color reaches the photosphere");
            require(clipped < 16 && tones.size() > 100, "photosphere retains highlights and convection detail"
                    + " (stage=" + spectrum + ", clipped=" + clipped + ", tones=" + tones.size() + ")");
        }
    }

    private static void renderFrame(Matrix4f[] views, Matrix4f projection, Quaternionf heading,
                                    StarLifterEffects.Activity activity, com.mojang.blaze3d.vertex.VertexBuffer photosphere,
                                    int detail) {
        clear();
        for (var view : views) render(view, projection, heading, activity, photosphere, detail);
    }

    private static void clear() {
        RenderSystem.depthMask(true);
        RenderSystem.colorMask(true, true, true, true);
        glClearColor(.018f, .024f, .042f, 1);
        glClearDepth(1);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
    }

    private static void verifyLens(TextureTarget target, Matrix4f camera, Matrix4f projection,
                                   Quaternionf heading, StarLifterEffects.Activity activity) throws IOException {
        clear();
        for (int x = 0; x < target.width; x += 6) {
            RenderSystem.enableScissor(x, 0, 3, target.height);
            glClearColor(.12f, .24f, .4f, 1);
            glClear(GL_COLOR_BUFFER_BIT);
        }
        RenderSystem.enableScissor(target.width / 2 + 65, target.height / 2 - 18, 14, 36);
        glClearDepth(.25);
        glClearColor(.8f, .1f, .11f, 1);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        RenderSystem.disableScissor();
        Path reports = REPORTS;
        writeCapture(target, reports.resolve("lens-source.png"));
        glColorMask(false, true, false, true);
        try {
            require(StarLifterRefraction.draw(target, camera, projection, heading, activity, 1), "bounded lens draw");
            int[] mask = new int[4];
            glGetIntegerv(GL_COLOR_WRITEMASK, mask);
            require(Arrays.equals(mask, new int[]{0, 1, 0, 1}), "lens draw restored the caller color mask");
        } finally {
            glColorMask(true, true, true, true);
        }
        writeCapture(target, reports.resolve("lens.png"));
        int protectedX = target.width / 2 + 70, protectedY = target.height / 2;
        var before = ImageIO.read(reports.resolve("lens-source.png").toFile());
        var after = ImageIO.read(reports.resolve("lens.png").toFile());
        require(before.getRGB(protectedX, protectedY) == after.getRGB(protectedX, protectedY), "opaque foreground pixel is protected");
        require(before.getRGB(8, 8) == after.getRGB(8, 8), "pixels outside the compact lens are unchanged");
        require(Files.mismatch(reports.resolve("lens-source.png"), reports.resolve("lens.png")) >= 0, "background was deflected");

        var unsupported = new TextureTarget(target.width, target.height, true, false);
        try {
            RenderSystem.bindTexture(unsupported.getColorTextureId());
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGB8, unsupported.width, unsupported.height, 0, GL_RGB, GL_UNSIGNED_BYTE, 0L);
            unsupported.bindWrite(true);
            glColorMask(true, false, false, true);
            require(!StarLifterRefraction.draw(unsupported, camera, projection, heading, activity, 1), "lens declined an unsupported source color format");
            int[] mask = new int[4];
            glGetIntegerv(GL_COLOR_WRITEMASK, mask);
            require(Arrays.equals(mask, new int[]{1, 0, 0, 1}), "failed lens capture restored the caller color mask");
        } finally {
            glColorMask(true, true, true, true);
            unsupported.destroyBuffers();
            target.bindWrite(true);
        }
    }

    private static void writeCapture(TextureTarget target, Path path) throws IOException {
        var data = org.lwjgl.system.MemoryUtil.memAlloc(target.width * target.height * 4);
        try {
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, target.frameBufferId);
            glReadPixels(0, 0, target.width, target.height, GL_RGBA, GL_UNSIGNED_BYTE, data);
            var image = new BufferedImage(target.width, target.height, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < target.height; y++) for (int x = 0; x < target.width; x++) {
                int offset = ((target.height - 1 - y) * target.width + x) * 4;
                image.setRGB(x, y, (data.get(offset) & 255) << 16 | (data.get(offset + 1) & 255) << 8 | data.get(offset + 2) & 255);
            }
            ImageIO.write(image, "png", path.toFile());
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(data);
        }
    }

    private static void verifyRefractionCapture() {
        var target = new TextureTarget(32, 32, true, false);
        int unpack = glGenBuffers();
        try (var stack = MemoryStack.stackPush()) {
            target.bindWrite(true);
            glClearColor(.2f, .4f, .6f, 1f);
            glClearDepth(.38);
            glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
            int priorRead = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
            glBufferData(GL_PIXEL_UNPACK_BUFFER, 4, GL_STREAM_DRAW);
            int cropped = StarLifterRefraction.capture(target, 2, 3, 20, 24);
            require(cropped != 0, "refraction capture target");
            require(glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING) == unpack, "restored caller unpack buffer");
            require(glGetInteger(GL_READ_FRAMEBUFFER_BINDING) == priorRead, "restored read target");
            require(glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) == target.frameBufferId, "restored world target");
            GlStateManager._glBindFramebuffer(GL_READ_FRAMEBUFFER, cropped);
            var color = stack.mallocFloat(4);
            var depth = stack.mallocFloat(1);
            glReadPixels(7, 7, 1, 1, GL_RGBA, GL_FLOAT, color);
            glReadPixels(7, 7, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, depth);
            require(Math.abs(color.get(1) - .4f) < .01, "copied scene color");
            require(Math.abs(depth.get(0) - .38f) < .001, "copied scene depth");
            require(glGetError() == GL_NO_ERROR, "OpenGL capture");
        } finally {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            glDeleteBuffers(unpack);
            GlStateManager._glBindFramebuffer(GL_FRAMEBUFFER, 0);
            StarLifterRefraction.release();
            target.destroyBuffers();
        }
        System.out.println("Star Lifter: one region blit copies world color and depth and restores both framebuffer bindings.");
    }

    private static void verifyReuse() {
        BufferBuilder[] owner = new BufferBuilder[1];
        try (var mesh = StarLifterMeshUpload.upload(DefaultVertexFormat.NEW_ENTITY, builder -> {
            owner[0] = builder;
            writeStructure(builder);
        })) {
            require(!mesh.isInvalid(), "first structure upload");
        }
        try {
            StarLifterMeshUpload.upload(DefaultVertexFormat.NEW_ENTITY, builder -> {
                writeStructure(builder);
                throw new IllegalStateException("interrupted bake");
            });
            throw new AssertionError("interruption was swallowed");
        } catch (IllegalStateException error) {
            require(error.getMessage().equals("interrupted bake"), "bake failure preserved");
        }
        for (int i = 0; i < 32; i++) {
            try (var structure = StarLifterMeshUpload.upload(DefaultVertexFormat.NEW_ENTITY, builder -> {
                require(builder == owner[0], "structure staging resource changed");
                writeStructure(builder);
            }); var effect = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_TEX_COLOR, builder -> {
                require(builder == owner[0], "effect staging resource changed");
                for (int j = 0; j < 4; j++) builder.vertex(0, 0, 0).uv(0, 0).color(255, 255, 255, 255).endVertex();
            })) {
                require(structure.getFormat() == DefaultVertexFormat.NEW_ENTITY, "structure format");
                require(effect.getFormat() == DefaultVertexFormat.POSITION_TEX_COLOR, "effect format");
                require(!structure.isInvalid() && !effect.isInvalid(), "mesh rebuild");
                require(glGetError() == GL_NO_ERROR, "OpenGL upload");
            }
        }
        System.out.println("Star Lifter: 32 alternating mesh rebuilds reuse one staging buffer and recover after interruption.");
    }

    private static void writeStructure(BufferBuilder builder) {
        for (int i = 0; i < 4; i++) {
            builder.vertex(0, 0, 0).color(255, 255, 255, 255).uv(0, 0).overlayCoords(0).uv2(0).normal(0, 1, 0).endVertex();
        }
    }

    private static void require(boolean expected, String message) {
        if (!expected) throw new AssertionError(message);
    }
}
