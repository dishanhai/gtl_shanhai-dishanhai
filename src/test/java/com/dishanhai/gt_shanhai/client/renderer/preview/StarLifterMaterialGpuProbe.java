package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.system.MemoryUtil.memAlloc;
import static org.lwjgl.system.MemoryUtil.memFree;

/** Offscreen tests of the production vertex format, texture lookup, tier transition, and LOD. */
public final class StarLifterMaterialGpuProbe {
    private static final Path REPORT = Path.of("build/reports/star-lifter-structure-materials/gpu");
    private static final Path SHADERS = Path.of("src/main/resources/assets/gt_shanhai/shaders");
    private static final int WIDTH = 960, HEIGHT = 540;
    private static final String[] ROLES = {"beam", "armor", "ceramic", "socket", "conduit", "magnet", "extractor",
            "stellar", "terminal", "interface", "manifold", "inner_latch", "controller",
            "controller_side", "controller_top", "controller_bottom", "interface_top", "interface_bottom",
            "conduit_cap", "ring/beam", "ring/armor", "ring/conduit", "beam_cap", "inner_latch_cap",
            "terminal_cap"};
    private static final int TILE = 16;
    private static final int ATLAS_WIDTH = 512, ATLAS_HEIGHT = 128;
    private static final Matrix4f VIEW = new Matrix4f().translation(0, 0, -4).rotateX(.8f);
    private static final Matrix4f PROJECTION = new Matrix4f().perspective(.70f, WIDTH / (float) HEIGHT, .1f, 40);

    private StarLifterMaterialGpuProbe() {}

    public static void main(String[] args) throws IOException {
        if (!glfwInit()) throw new IllegalStateException("Could not initialize GLFW");
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            long window = glfwCreateWindow(32, 32, "Star Lifter material probe", 0, 0);
            if (window == 0) throw new IllegalStateException("Could not create OpenGL context");
            try {
                glfwMakeContextCurrent(window);
                GL.createCapabilities();
                RenderSystem.initRenderThread();
                verify();
            } finally {
                glfwDestroyWindow(window);
            }
        } finally {
            glfwTerminate();
        }
    }

    private static void verify() throws IOException {
        com.dishanhai.gt_shanhai.testutil.VanillaTestBootstrap.initialize();
        Files.createDirectories(REPORT);
        try (var program = new Program(SHADERS.resolve("core/star_lifter_observation.vsh"),
                SHADERS.resolve("core/star_lifter_observation.fsh")); var baseline = baseline()) {
            var target = new TextureTarget(WIDTH, HEIGHT, true, false);
            try (var mesh = ring(); var sprites = sprites(); var cells = cells(); var atlas = atlas()) {
                target.bindWrite(true);
                program.use();
                program.sampler("Sampler0", 0, atlas.getId());
                program.sampler("MaterialCells", 1, cells.getId());
                program.sampler("MaterialSprites", 2, sprites.getId());
                glEnable(GL_DEPTH_TEST);
                mesh.bind();
                configureRing(program);
                glUniform1i(program.location("LegacySurface"), 1);
                setup(program, 1, 1, 112, 127, 0);
                draw(mesh);
                int legacy = capture("tier-1-original");
                glUniform4f(program.location("MaterialMotion"), 12, 42, 1, 1);
                draw(mesh);
                if (legacy != capture("tier-1-original-running")) {
                    throw new AssertionError("The original tier-one material animates during operation");
                }
                glUniform1f(program.location("StructureTransparency"), 1);
                draw(mesh);
                if (legacy == capture("tier-1-transparent")) throw new AssertionError("Structure coverage is unchanged");
                glUniform1f(program.location("StructureTransparency"), 0);
                draw(mesh);
                if (legacy != capture("tier-1-opacity-restored")) throw new AssertionError("Opaque coverage was not restored");
                glUniform1i(program.location("LegacySurface"), 0);
                glUniform4f(program.location("MaterialMotion"), 0, 0, 0, 0);
                int prior = 0;
                for (int tier = 1; tier <= 4; tier++) {
                    setup(program, tier, tier, 112, 127, 2);
                    draw(mesh);
                    int digest = capture("tier-" + tier);
                    if (prior == digest) throw new AssertionError("Identical adjacent tier renders");
                    prior = digest;
                }
                setup(program, -1, 4, 0, 0, 2);
                draw(mesh);
                int early = capture("upgrade-start");
                setup(program, -1, 4, 54, 54, 2);
                draw(mesh);
                int during = capture("upgrade-wave");
                setup(program, -1, 4, 112, 127, 2);
                draw(mesh);
                int after = capture("mixed-structure");
                if (early == during || early == after || during == after) throw new AssertionError("Upgrade phases are identical");
                setup(program, -1, 4, 112, 127, 0);
                draw(mesh);
                capture("mixed-low");
                double[] baselineMs = new double[5], high = new double[5], low = new double[5];
                Arrays.fill(baselineMs, Double.NaN);
                for (int i = 0; i < high.length; i++) {
                    if (baseline != null) {
                        baseline.use();
                        baseline.sampler("Sampler0", 0, atlas.getId());
                        baseline.sampler("MaterialCells", 1, cells.getId());
                        baseline.sampler("MaterialSprites", 2, sprites.getId());
                        configureRing(baseline);
                        setup(baseline, -1, 4, 112, 127, 2);
                        baselineMs[i] = benchmark(mesh);
                    }
                    program.use();
                    setup(program, -1, 4, 112, 127, 3);
                    high[i] = benchmark(mesh);
                    setup(program, -1, 4, 112, 127, 1);
                    low[i] = benchmark(mesh);
                }
                if (baseline != null) {
                    baseline.use();
                    draw(mesh);
                    capture("baseline");
                }
                String timing = String.format(Locale.ROOT, "gpu,baseline_ms,high_ms,low_ms%n%s,%.4f,%.4f,%.4f%n",
                        glGetString(GL_RENDERER), median(baselineMs), median(high), median(low));
                Files.writeString(REPORT.resolve("gpu.csv"), timing);
                System.out.println("Star Lifter material ring 960x540: " + timing.strip());
                verifyInterfaceMask(program);
                verifyAnimationSamples(program);
                verifyRelief(program);
                if (glGetError() != GL_NO_ERROR) throw new AssertionError("Material pass left an OpenGL error");
            } finally {
                VertexBuffer.unbind();
                target.destroyBuffers();
            }
        }
    }

    private static void verifyInterfaceMask(Program program) throws IOException {
        program.use();
        glUniformMatrix4fv(program.location("ModelViewMat"), false,
                new Matrix4f().translation(0, 0, -3).get(new float[16]));
        glUniform1i(program.location("MaterialRing"), -1);
        glUniform1i(program.location("WorldSurface"), 2);
        glUniform1f(program.location("FogEnd"), 256);
        glUniform4f(program.location("MaterialMotion"), 0, 0, 1, .8f);
        try (var face = StarLifterMeshUpload.upload(DefaultVertexFormat.NEW_ENTITY, buffer -> {
            fixtureVertex(buffer, -1, -1, 0, 1);
            fixtureVertex(buffer, 1, -1, 1, 1);
            fixtureVertex(buffer, 1, 1, 1, 0);
            fixtureVertex(buffer, -1, 1, 0, 0);
        })) {
            face.bind();
            var rgba = memAlloc(4);
            try {
                for (int tier = 1; tier <= 4; tier++) {
                    setup(program, tier, tier, 112, 127, 2);
                    draw(face);
                    try (var mask = readTile("emission/interface", tier - 1)) {
                        int lit = 0;
                        for (int y = 0; y < TILE; y++) for (int x = 0; x < TILE; x++) {
                            float planeX = (x + .5f) * (2f / TILE) - 1;
                            float planeY = 1 - (y + .5f) * (2f / TILE);
                            int screenX = (int) ((planeX * PROJECTION.m00() / 3 + 1) * WIDTH / 2);
                            int screenY = (int) ((planeY * PROJECTION.m11() / 3 + 1) * HEIGHT / 2);
                            glReadPixels(screenX, screenY, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, rgba);
                            boolean emitted = (rgba.get(0) & 255) > 32;
                            boolean expected = (mask.getPixelRGBA(x, y) >>> 24) != 0;
                            if (emitted != expected) {
                                throw new AssertionError("Tier " + tier + " emission mismatch at " + x + "," + y);
                            }
                            if (emitted) lit++;
                        }
                        if (lit == 0) throw new AssertionError("Tier " + tier + " has no emission nodes");
                    }
                    capture("interface-mask-" + tier);
                }
            } finally {
                memFree(rgba);
            }
        }
    }

    private static void fixtureVertex(com.mojang.blaze3d.vertex.BufferBuilder buffer, int x, int y, int u, int v) {
        buffer.vertex(x, y, 0).color(222, 222, 222, 255).uv(u, v).overlayCoords(0, 9)
                .uv2(0).normal(0, 0, 1).endVertex();
    }

    private static void verifyAnimationSamples(Program program) throws IOException {
        program.use();
        glUniformMatrix4fv(program.location("ModelViewMat"), false, new Matrix4f().get(new float[16]));
        glUniform1i(program.location("MaterialRing"), -1);
        glUniform1i(program.location("WorldSurface"), 0);
        int[] roles = {0, 1, 2, 3, 4, 5, 6, 8, 9, 11, 7, 12};
        glUniformMatrix4fv(program.location("ProjMat"), false,
                new Matrix4f().ortho(-6.2f / 68, 6.2f / 68, -3.4875f / 68, 3.4875f / 68, -1, 1).get(new float[16]));
        var boards = new VertexBuffer[4];
        try {
            for (int column = 0; column < boards.length; column++) {
                float top = 2.05f - column * 1.05f;
                boards[column] = StarLifterMeshUpload.upload(DefaultVertexFormat.NEW_ENTITY, buffer -> {
                    for (int index = 0; index < roles.length; index++) {
                        float left = index - 5.96f;
                        animationVertex(buffer, left, top - .85f, 0, 1, roles[index]);
                        animationVertex(buffer, left + .91f, top - .85f, 1, 1, roles[index]);
                        animationVertex(buffer, left + .91f, top, 1, 0, roles[index]);
                        animationVertex(buffer, left, top, 0, 0, roles[index]);
                    }
                });
            }
            int first = 0, changed = 0;
            for (int frame = 0; frame < 40; frame++) {
                float elapsed = frame * .3f;
                glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
                glUniform4f(program.location("MaterialMotion"), elapsed / 3, elapsed, 1, .74f);
                glUniform4f(program.location("MaterialSignal"), frame < 10 ? .35f : 0, 0, .11f, 0);
                for (int column = 0; column < boards.length; column++) {
                    setup(program, column + 1, column + 1, 112, 127, 4);
                    boards[column].bind();
                    boards[column].draw();
                }
                int digest = capture(String.format(Locale.ROOT, "animation-%02d", frame));
                if (frame == 0) first = digest;
                if (digest != first) changed++;
            }
            if (changed < 33) throw new AssertionError("Sample motions did not yield distinct frames");
            int off = drawStaticSamples(program, boards, 0);
            if (off != drawStaticSamples(program, boards, 37)) throw new AssertionError("OFF changes the displayed material");
        } finally {
            for (var board : boards) if (board != null) board.close();
        }
    }

    private static void animationVertex(com.mojang.blaze3d.vertex.BufferBuilder buffer, float x, float y, int u, int v, int role) {
        buffer.vertex(x / 68, y / 68, 0).color(222, 222, 222, 255).uv(u, v).overlayCoords(0, role)
                .uv2(0).normal(0, 0, 1).endVertex();
    }

    private static int drawStaticSamples(Program program, VertexBuffer[] boards, int time) throws IOException {
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        glUniform4f(program.location("MaterialMotion"), time, time, 1, 1);
        for (int column = 0; column < boards.length; column++) {
            setup(program, column + 1, column + 1, 112, 127, 0);
            boards[column].bind();
            boards[column].draw();
        }
        return capture("motion-off");
    }

    private static void verifyRelief(Program program) throws IOException {
        program.use();
        glUniformMatrix4fv(program.location("ModelViewMat"), false, new Matrix4f().rotateY(.9f).rotateX(.25f).get(new float[16]));
        glUniformMatrix4fv(program.location("ProjMat"), false,
                new Matrix4f().ortho(-.012f, .012f, -.00675f, .00675f, -1, 1).get(new float[16]));
        glUniform1i(program.location("MaterialRing"), -1);
        glUniform1i(program.location("WorldSurface"), 0);
        var profile = StarLifterRelief.quads("extractor");
        try (var relief = reliefFace(profile, true); var flat = reliefFace(profile, false)) {
            setup(program, 4, 4, 112, 127, 0);
            flat.bind();
            draw(flat);
            int base = capture("relief-flat-reference");
            relief.bind();
            draw(relief);
            int inset = capture("relief-extractor");
            if (base == inset) throw new AssertionError("The fixture mesh ignored its recessed surface");

            setup(program, 1, 1, 112, 127, 0);
            flat.bind();
            draw(flat);
            base = capture("relief-t1-flat-reference");
            relief.bind();
            draw(relief);
            if (base != capture("relief-t1")) throw new AssertionError("The original tier gained recessed geometry");
        }
    }

    private static VertexBuffer reliefFace(java.util.List<StarLifterRelief.Quad> profile, boolean recessed) {
        return StarLifterMeshUpload.upload(DefaultVertexFormat.NEW_ENTITY, buffer -> {
            for (var quad : profile) {
                if (!recessed && quad.wall()) continue;
                for (var vertex : quad.vertices()) {
                    var normal = quad.normal();
                    buffer.vertex((vertex.x - 8) / (16 * 68), (8 - vertex.y) / (16 * 68), 0)
                            .color(210, 210, 210, 255)
                            .uv(quad.wall() ? .03125f : (float) vertex.x / 16, quad.wall() ? .03125f : (float) vertex.y / 16)
                            .overlayCoords(0, 6).uv2(recessed ? (int) vertex.z : 0, 16 | 3 | (quad.wall() ? 8 : 0))
                            .normal((float) normal.x, -(float) normal.y, (float) normal.z).endVertex();
                }
            }
        });
    }

    private static Program baseline() throws IOException {
        Path root = Path.of("tmp/star-lifter-animation/observation-baseline");
        return Files.exists(root.resolve("star_lifter_observation.fsh"))
                ? new Program(root.resolve("star_lifter_observation.vsh"), root.resolve("star_lifter_observation.fsh")) : null;
    }

    private static void configureRing(Program program) {
        glUniform1i(program.location("MaterialRing"), 3);
        glUniform1f(program.location("MetricScale"), 34);
        glUniform3f(program.location("RingSection"), 1.18f, .175f, .142f);
        glUniform4f(program.location("MaterialMotion"), .3f, .08f, .9f, .8f);
    }

    private static void setup(Program shader, float tier, float network, float age, float elapsed, int detail) {
        glUniform1f(shader.location("MaterialTier"), tier);
        glUniform4f(shader.location("MaterialTimeline"), tier < 0 ? 1 : network, network, age, elapsed);
        glUniform4f(shader.location("MaterialOptions"), 1, 0, detail, 1);
    }

    private static final class Program implements AutoCloseable {
        private static final Pattern INCLUDE = Pattern.compile("#moj_import <gt_shanhai:([^>]+)>");
        private final int id;

        private Program(Path vsh, Path fsh) throws IOException {
            int vertex = compile(GL_VERTEX_SHADER, vsh);
            int fragment = compile(GL_FRAGMENT_SHADER, fsh);
            id = glCreateProgram();
            try {
                glAttachShader(id, vertex);
                glAttachShader(id, fragment);
                String[] attributes = {"Position", "Color", "UV0", "UV1", "UV2", "Normal"};
                for (int i = 0; i < attributes.length; i++) glBindAttribLocation(id, i, attributes[i]);
                glLinkProgram(id);
                if (glGetProgrami(id, GL_LINK_STATUS) == GL_FALSE) throw new AssertionError(glGetProgramInfoLog(id));
            } finally {
                glDeleteShader(vertex);
                glDeleteShader(fragment);
            }
            use();
            glUniformMatrix4fv(location("ModelViewMat"), false, VIEW.get(new float[16]));
            glUniformMatrix4fv(location("ProjMat"), false, PROJECTION.get(new float[16]));
            glUniform4f(location("ColorModulator"), 1, 1, 1, 1);
            glUniform1f(location("ObservationLight"), .5f);
            glUniform1f(location("RingSweep"), 1);
            glUniform1f(location("MaterialSweep"), 1);
            glUniform1f(location("SelectionSweep"), 1);
        }

        private static int compile(int type, Path source) throws IOException {
            String glsl = expandIncludes(source, new java.util.HashSet<>());
            int shader = glCreateShader(type);
            glShaderSource(shader, glsl);
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) throw new AssertionError(source + "\n" + glGetShaderInfoLog(shader));
            return shader;
        }

        private static String expandIncludes(Path source, java.util.Set<String> included) throws IOException {
            String glsl = Files.readString(source);
            var imports = INCLUDE.matcher(glsl);
            var expanded = new StringBuilder();
            int offset = 0;
            while (imports.find()) {
                expanded.append(glsl, offset, imports.start());
                String name = imports.group(1);
                if (included.add(name)) expanded.append(expandIncludes(SHADERS.resolve("include").resolve(name), included));
                offset = imports.end();
            }
            return expanded.append(glsl, offset, glsl.length()).toString();
        }

        private int location(String name) { return glGetUniformLocation(id, name); }
        private void use() { glUseProgram(id); }

        private void sampler(String name, int unit, int texture) {
            glActiveTexture(GL_TEXTURE0 + unit);
            glBindTexture(GL_TEXTURE_2D, texture);
            glUniform1i(location(name), unit);
        }

        @Override public void close() { glDeleteProgram(id); }
    }

    private static VertexBuffer ring() {
        return StarLifterMeshUpload.upload(DefaultVertexFormat.NEW_ENTITY, buffer ->
                StarLifterGeometry.ring(3, (surface, a, b, c, d) -> {
                    double radius = .5 * (Math.hypot(a.x(), a.z()) + Math.hypot(c.x(), c.z()));
                    int metric = StarLifterRenderer.ringMetricLight(radius);
                    var normal = new Vec3(b.x() - a.x(), b.y() - a.y(), b.z() - a.z())
                            .cross(new Vec3(c.x() - a.x(), c.y() - a.y(), c.z() - a.z())).normalize();
                    buffer.vertex(a.x(), a.y(), a.z()).color(222, 222 - surface.ordinal(), 222, 255)
                            .uv(0, 0).overlayCoords(0).uv2(metric).normal((float) normal.x, (float) normal.y, (float) normal.z).endVertex();
                    buffer.vertex(b.x(), b.y(), b.z()).color(222, 222 - surface.ordinal(), 222, 255)
                            .uv(.24f, 0).overlayCoords(0).uv2(metric).normal((float) normal.x, (float) normal.y, (float) normal.z).endVertex();
                    buffer.vertex(c.x(), c.y(), c.z()).color(222, 222 - surface.ordinal(), 222, 255)
                            .uv(.24f, 1).overlayCoords(0).uv2(metric).normal((float) normal.x, (float) normal.y, (float) normal.z).endVertex();
                    buffer.vertex(d.x(), d.y(), d.z()).color(222, 222 - surface.ordinal(), 222, 255)
                            .uv(0, 1).overlayCoords(0).uv2(metric).normal((float) normal.x, (float) normal.y, (float) normal.z).endVertex();
                }));
    }

    static DynamicTexture sprites() {
        var pixels = new NativeImage(ROLES.length * 2, 8, true);
        for (int tier = 0; tier < 4; tier++) for (int role = 0; role < ROLES.length; role++) {
            if (tier == 0 && role >= 22) continue;
            writeUv(pixels, role, tier);
            if (hasMask(role, tier)) writeUv(pixels, role, tier + 4);
        }
        return new DynamicTexture(pixels);
    }

    private static void writeUv(NativeImage pixels, int role, int row) {
        int x = role * TILE, y = row * TILE;
        pixels.setPixelRGBA(role * 2, row, pack(x, y));
        pixels.setPixelRGBA(role * 2 + 1, row, pack(x + TILE, y + TILE));
    }

    private static boolean hasMask(int role, int tier) {
        return StarLifterMaterialRender.hasMask(role, tier + 1);
    }

    private static int pack(int x, int y) {
        return Math.round(x * 65535f / ATLAS_WIDTH) | Math.round(y * 65535f / ATLAS_HEIGHT) << 16;
    }

    private static DynamicTexture cells() {
        var pixels = new NativeImage(128, 16, false);
        for (int i = 0; i < 2048; i++) pixels.setPixelRGBA(i % 128, i / 128, (i % 64) < 24 ? 0xff002001 : 0xff002004);
        return new DynamicTexture(pixels);
    }

    static DynamicTexture atlas() throws IOException {
        var pixels = new NativeImage(ATLAS_WIDTH, ATLAS_HEIGHT, true);
        for (int tier = 0; tier < 4; tier++) for (int role = 0; role < ROLES.length; role++) {
            if (tier == 0 && role >= 22) continue;
            try (var image = readTile(ROLES[role], tier)) { copyTile(pixels, image, role, tier); }
            if (hasMask(role, tier)) {
                try (var mask = readTile("emission/" + ROLES[role], tier)) { copyTile(pixels, mask, role, tier + 4); }
            }
        }
        return new DynamicTexture(pixels);
    }

    private static NativeImage readTile(String role, int tier) throws IOException {
        String name = role + (tier == 0 ? "" : "_" + (tier + 1));
        var image = NativeImage.read(StarLifterMaterialGpuProbe.class.getResourceAsStream(
                "/assets/gt_shanhai/textures/block/star_lifter/" + name + ".png"));
        boolean originalStrip = tier == 0 && (role.equals("conduit") || role.equals("stellar"));
        if (image.getWidth() != TILE || (originalStrip
                ? image.getHeight() < TILE || image.getHeight() % TILE != 0
                : image.getHeight() != TILE)) {
            image.close();
            throw new AssertionError("Unexpected texture dimensions: " + name);
        }
        return image;
    }

    private static void copyTile(NativeImage atlas, NativeImage tile, int role, int row) {
        for (int x = 0; x < TILE; x++) for (int y = 0; y < TILE; y++) {
            atlas.setPixelRGBA(role * TILE + x, row * TILE + y, tile.getPixelRGBA(x, y));
        }
    }

    private static void draw(VertexBuffer mesh) {
        glClearColor(.018f, .025f, .04f, 1);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        mesh.draw();
    }

    private static double benchmark(VertexBuffer mesh) {
        for (int i = 0; i < 16; i++) draw(mesh);
        int query = glGenQueries();
        glBeginQuery(GL_TIME_ELAPSED, query);
        for (int frame = 0; frame < 60; frame++) draw(mesh);
        glEndQuery(GL_TIME_ELAPSED);
        double ms = glGetQueryObjectui64(query, GL_QUERY_RESULT) / 60_000_000.0;
        glDeleteQueries(query);
        return ms;
    }

    private static double median(double[] samples) {
        Arrays.sort(samples);
        return samples[samples.length / 2];
    }

    private static int capture(String name) throws IOException {
        var bytes = memAlloc(WIDTH * HEIGHT * 4);
        try {
            glReadPixels(0, 0, WIDTH, HEIGHT, GL_RGBA, GL_UNSIGNED_BYTE, bytes);
            int[] pixels = new int[WIDTH * HEIGHT];
            for (int y = 0; y < HEIGHT; y++) for (int x = 0; x < WIDTH; x++) {
                int offset = ((HEIGHT - y - 1) * WIDTH + x) * 4;
                pixels[y * WIDTH + x] = (bytes.get(offset) & 255) << 16 | (bytes.get(offset + 1) & 255) << 8 | bytes.get(offset + 2) & 255;
            }
            var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
            image.setRGB(0, 0, WIDTH, HEIGHT, pixels, 0, WIDTH);
            ImageIO.write(image, "png", REPORT.resolve(name + ".png").toFile());
            return Arrays.hashCode(pixels);
        } finally {
            memFree(bytes);
        }
    }
}
