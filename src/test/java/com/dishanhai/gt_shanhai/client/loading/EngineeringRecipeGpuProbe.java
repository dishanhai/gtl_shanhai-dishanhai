package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.gui.recipe.RecipeSceneMotion;
import com.dishanhai.gt_shanhai.client.gui.recipe.MillenniumRecipeAtlas;
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeScene;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.client.loading.StellarResearchGpuProbe.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Runs the production sky bake and composite in a hidden OpenGL context. */
public final class EngineeringRecipeGpuProbe {
    private static final int FRAMES = 1200;
    private static final Path ASSETS = Path.of("src/main/resources/assets/gt_shanhai/shaders");
    private static final Path REPORT = Path.of("build/reports/engineering-recipe");

    private record Target(int fbo, int texture, int width, int height) implements AutoCloseable {
        static Target create(int width, int height) {
            int fbo = glGenFramebuffers(), texture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D, texture);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) throw new AssertionError("Framebuffer incomplete");
            return new Target(fbo, texture, width, height);
        }

        void bind() {
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glViewport(0, 0, width, height);
        }

        @Override public void close() {
            glDeleteTextures(texture);
            glDeleteFramebuffers(fbo);
        }
    }

    private record Uniforms(int bake, int sceneIds, int themes, int scene, int reveal, int camera, int maskA, int maskB,
                            int primordialBoot) {
        Uniforms(int program) {
            this(uniform(program, "Bake"), uniform(program, "SceneIds"), uniform(program, "Themes"), uniform(program, "Scene"), uniform(program, "Reveal"),
                    uniform(program, "Camera"), uniform(program, "MaskA"), uniform(program, "MaskB"),
                    uniform(program, "PrimordialBoot"));
        }

        void draw(Target target, RecipeSceneMotion motion, float scale, boolean fullscreen, boolean masked, float quality) {
            target.bind();
            update(target, motion, scale, quality, fullscreen ? .61f : .68f, .52f);
            if (!masked) glUniform4f(maskA, 0, 0, 0, 0);
            else if (fullscreen) glUniform4f(maskA, .023f, .16f, .32f, .80f);
            else glUniform4f(maskA, .225f, .075f, .60f, .93f);
            if (masked && fullscreen) glUniform4f(maskB, .75f, .21f, .98f, .88f);
            else glUniform4f(maskB, 0, 0, 0, 0);
            glDrawArrays(GL_TRIANGLES, 0, 6);
        }

        void update(Target target, RecipeSceneMotion motion, float scale, float quality, float centerX, float centerY) {
            var w = motion.getWeights();
            var ids = motion.getSceneIds();
            glUniform4i(sceneIds, ids[0], ids[1], ids[2], ids[3]);
            glUniform4f(themes, w[0], w[1], w[2], w[3]);
            int guiWidth = (int) Math.ceil(target.width / scale), guiHeight = (int) Math.ceil(target.height / scale);
            glUniform4f(scene, guiWidth / (float) guiHeight, (float) motion.getPhase(), motion.load(), quality);
            glUniform4f(reveal, motion.sky(), motion.coordinates(), motion.structure(), motion.pulse());
            glUniform1f(primordialBoot, motion.bootProgress());
            glUniform4f(camera, motion.getPointerX() * .024f, motion.getPointerY() * .018f, centerX, centerY);
        }
    }

    public static void main(String[] args) throws Exception {
        if (!glfwInit()) throw new IllegalStateException("GLFW initialization failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = 0;
        try {
            window = glfwCreateWindow(32, 32, "Engineering recipe GPU probe", 0, 0);
            if (window == 0) throw new IllegalStateException("OpenGL 3.3 unavailable");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            Files.createDirectories(REPORT);
            run();
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private static void run() throws Exception {
        long start = System.nanoTime();
        var fragment = Files.readString(ASSETS.resolve("core/engineering_recipe.fsh"));
        for (String include : new String[]{"stellar_photosphere.glsl", "distant_stellar_field.glsl",
                "primordial_mechanism.glsl", "millennium_recipe.glsl", "asteria_recipe.glsl"}) {
            fragment = fragment.replace("#moj_import <gt_shanhai:" + include + ">",
                    Files.readString(ASSETS.resolve("include").resolve(include)));
        }
        int vertex = compile(GL_VERTEX_SHADER, Files.readString(ASSETS.resolve("core/engineering_recipe.vsh")));
        int programFragment = compile(GL_FRAGMENT_SHADER, fragment);
        int program = link(vertex, programFragment);
        var report = new StringBuilder(glGetString(GL_RENDERER)).append(" / ").append(glGetString(GL_VERSION));
        report.append(String.format(Locale.ROOT, "%ncompile_link_wall_ms,%.3f%n", millis(start)));
        int vao = glGenVertexArrays(), vbo = glGenBuffers();
        try (var shell = Target.create(MillenniumRecipeAtlas.SIZE, MillenniumRecipeAtlas.SIZE);
             var atlas = Target.create(1536, 1536); var regular = Target.create(1280, 720);
             var full = Target.create(1920, 1080); var portrait = Target.create(900, 1440);
             var wide = Target.create(2560, 1080); var ultra = Target.create(3840, 2160);
             var feedback = Target.create(2560, 1600)) {
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            // Same winding as the QUADS uploaded by EngineeringRecipePass in the client.
            glBufferData(GL_ARRAY_BUFFER, new float[]{0, 1, 1, 1, 1, 0, 0, 1, 1, 0, 0, 0}, GL_STATIC_DRAW);
            for (String attribute : new String[]{"UV0", "Position"}) {
                int location = glGetAttribLocation(program, attribute);
                glEnableVertexAttribArray(location);
                glVertexAttribPointer(location, 2, GL_FLOAT, false, 0, 0L);
            }
            glUniformMatrix4fv(uniform(program, "ModelViewMat"), false,
                    new float[]{1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1});
            glUniformMatrix4fv(uniform(program, "ProjMat"), false,
                    new float[]{2,0,0,0, 0,-2,0,0, 0,0,1,0, -1,1,0,1});
            var uniforms = new Uniforms(program);
            byte[] plates = MillenniumRecipeAtlas.bake();
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, shell.texture);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, shell.width, shell.height, GL_RGBA, GL_UNSIGNED_BYTE,
                    BufferUtils.createByteBuffer(plates.length).put(plates).flip());
            glUniform1i(uniform(program, "Shell"), 1);
            glActiveTexture(GL_TEXTURE0);
            var motion = new RecipeSceneMotion();
            atlas.bind();
            glEnable(GL_CULL_FACE);
            glClearColor(1, 1, 1, 0);
            glClear(GL_COLOR_BUFFER_BIT);
            glBindTexture(GL_TEXTURE_2D, 0);
            glUniform1i(uniforms.bake, 1);
            start = System.nanoTime();
            glDrawArrays(GL_TRIANGLES, 0, 6);
            glFinish();
            report.append(String.format(Locale.ROOT, "cold_bake_wall_ms,%.3f%n", millis(start)));
            checkBakedSky(atlas);
            glUniform1i(uniforms.bake, 0);
            glBindTexture(GL_TEXTURE_2D, atlas.texture);
            glUniform1i(uniform(program, "Sky"), 0);
            motion.sample(1, 0, "a", false, 0, 0, .6f);
            start = System.nanoTime();
            uniforms.draw(regular, motion, 2, false, true, 1);
            glFinish();
            report.append(String.format(Locale.ROOT, "first_composite_wall_ms,%.3f%n", millis(start)));
            report.append("case,frames,gpu_p50_ms,gpu_p95_ms,gpu_p99_ms,gpu_p999_ms,gpu_max_ms,gpu_worst_1pct_mean_ms,gpu_worst_0_1pct_mean_ms,cpu_submit_p99_ms,cpu_submit_p999_ms,cpu_submit_max_ms\n");
            measure("opening", uniforms, regular, regular, 0, report);
            measure("recipe-and-theme-switch", uniforms, regular, regular, 1, report);
            measure("regular-fullscreen", uniforms, regular, full, 2, report);
            measure("resize-gui-scale", uniforms, wide, portrait, 3, report);
            measure("1080p-sustained", uniforms, full, full, 4, report);
            measure("1080p-reduced", uniforms, full, full, 5, report);
            measure("4k-adaptive-low", uniforms, ultra, ultra, 6, report);
            measure("primordial-1080p", uniforms, full, full, 7, report);
            measure("primordial-4k-low", uniforms, ultra, ultra, 8, report);
            measure("guixu-previous-kerr-1080p", uniforms, full, full, 9, report);
            measure("guixu-decompression-1080p", uniforms, full, full, 10, report);
            measure("guixu-extraction-1080p", uniforms, full, full, 11, report);
            measure("guixu-paradigm-1080p", uniforms, full, full, 12, report);
            measure("millennium-generation-1080p", uniforms, full, full, 13, report);
            measure("millennium-synthesis-1080p", uniforms, full, full, 14, report);
            measure("asteria-mining-1080p", uniforms, full, full, 15, report);
            measure("asteria-collection-1080p", uniforms, full, full, 16, report);
            for (int scene = 5; scene <= 9; scene++) {
                motion.sample(1800L + 1900L * scene, scene, null, true, 0, 0, .6f);
                uniforms.draw(full, motion, 2, true, true, 1);
                String prefix = scene >= 8 ? "millennium" : "guixu";
                ImageIO.write(read(full.width, full.height), "png", REPORT.resolve(prefix + "-scene-" + scene + ".png").toFile());
            }
            for (int scene = 8; scene <= 9; scene++) {
                motion.sample(30000L + scene, scene, null, true, 0, 0, .6f);
                feedback.bind();
                uniforms.update(feedback, motion, 4, 1, .1586f, .5f);
                glUniform4f(uniforms.maskA, .3172f, .26f, .6828f, .88f);
                glUniform4f(uniforms.maskB, 0, 0, 0, 0);
                glDrawArrays(GL_TRIANGLES, 0, 6);
                var image = read(feedback.width, feedback.height);
                int core = image.getRGB(406, 800) >> 16 & 255;
                int itemList = image.getRGB(1950, 800) >> 16 & 255;
                if (core < itemList + 100) throw new AssertionError("Millennium core behind the JEI ingredient list");
                ImageIO.write(image, "png", REPORT.resolve("millennium-jei-" + scene + ".png").toFile());
                var panel = EngineeringRecipeScene.millenniumPreview(640, 400, 198, 102);
                float cx = panel.getX() / 1280f;
                uniforms.update(feedback, motion, 4, 1, cx, .53f);
                glUniform4f(uniforms.maskA, panel.getX() / 640f, panel.getY() / 400f,
                        (panel.getX() + panel.getWidth()) / 640f, (panel.getY() + panel.getHeight()) / 400f);
                glDrawArrays(GL_TRIANGLES, 0, 6);
                var expanded = read(feedback.width, feedback.height);
                int nucleus = brightness(expanded.getRGB(Math.round(cx * feedback.width), 848));
                int behindCard = brightness(expanded.getRGB(4 * panel.getX() + 396, 4 * panel.getY() + 204));
                if (nucleus <= behindCard + 100) throw new AssertionError("Preview obscures the stellar core");
                ImageIO.write(expanded, "png", REPORT.resolve("millennium-full-" + scene + ".png").toFile());
            }
            renderSamples(uniforms, regular, full, portrait, wide);
            renderMining(uniforms, feedback);
            renderStellarLayouts(uniforms, feedback);
            renderPrimordial(uniforms, full);
            if (glGetError() != GL_NO_ERROR) throw new AssertionError("OpenGL error");
        } finally {
            glDeleteVertexArrays(vao);
            glDeleteBuffers(vbo);
            glDeleteProgram(program);
            glDeleteShader(vertex);
            glDeleteShader(programFragment);
        }
        Files.writeString(REPORT.resolve("gpu.csv"), report);
        System.out.print(report);
    }

    private static void renderMining(Uniforms uniforms, Target target) throws Exception {
        var motion = new RecipeSceneMotion();
        for (int scene = 10; scene <= 11; scene++) {
            motion.sample(1 + scene, scene, null, true, 0, 0, .6f);
            target.bind();
            uniforms.update(target, motion, 4, 1, .1586f, .5f);
            glUniform4f(uniforms.maskA, .3172f, .26f, .6828f, .88f);
            glUniform4f(uniforms.maskB, 0, 0, 0, 0);
            glDrawArrays(GL_TRIANGLES, 0, 6);
            var image = read(target.width, target.height);
            int lit = 0;
            for (int y = 500; y < 1100; y++) {
                for (int x = 50; x < 762; x++) if (brightness(image.getRGB(x, y)) > 350) lit++;
            }
            if (lit < 3000) throw new AssertionError("Missing Asteria survey to left of JEI card: " + lit);
            ImageIO.write(image, "png", REPORT.resolve("asteria-jei-" + scene + ".png").toFile());
        }
    }

    private static void checkBakedSky(Target atlas) {
        try (var stack = MemoryStack.stackPush()) {
            var pixel = stack.malloc(4);
            for (int x : new int[]{0, atlas.width - 1}) {
                for (int y : new int[]{0, atlas.height - 1}) {
                    glReadPixels(x, y, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
                    int rgb = (pixel.get(0) & 255) << 16 | (pixel.get(1) & 255) << 8 | (pixel.get(2) & 255);
                    if ((pixel.get(3) & 255) != 255 || brightness(rgb) >= 96) {
                        throw new AssertionError("Sky bake left a bright or unwritten corner with back-face culling: #"
                                + Integer.toHexString(rgb));
                    }
                }
            }
        }
    }

    private static void measure(String name, Uniforms uniforms, Target a, Target b, int scenario, StringBuilder report) {
        var motion = new RecipeSceneMotion();
        int[] queries = new int[FRAMES];
        double[] gpu = new double[FRAMES], cpu = new double[FRAMES];
        glGenQueries(queries);
        try {
            for (int i = 0; i < FRAMES; i++) {
                boolean alternate = i / 24 % 2 != 0;
                int theme = scenario >= 10 ? scenario - 5 : scenario == 9 ? 2 : scenario >= 7 ? 4
                        : scenario == 1 ? i / 23 % 4 : scenario % 4;
                long now = 1L + i * 16L + (scenario == 0 ? i / 78 * 1800L : 0);
                long start = System.nanoTime();
                motion.sample(now, theme, scenario == 1 && alternate ? "b" : "a", scenario == 5,
                        .6f, -.3f, alternate ? .7f : .4f);
                glBeginQuery(GL_TIME_ELAPSED, queries[i]);
                uniforms.draw(alternate ? b : a, motion, scenario == 3 ? alternate ? 4 : 1 : 2,
                        scenario >= 2 && (scenario != 2 || alternate), true, scenario == 6 || scenario == 8 ? 0 : 1);
                glEndQuery(GL_TIME_ELAPSED);
                cpu[i] = millis(start);
                // Keep submissions bounded without placing a blocking wait inside the reported CPU interval.
                if (i >= 3) gpu[i - 3] = glGetQueryObjectui64(queries[i - 3], GL_QUERY_RESULT) * 1e-6;
            }
            for (int i = FRAMES - 3; i < FRAMES; i++) gpu[i] = glGetQueryObjectui64(queries[i], GL_QUERY_RESULT) * 1e-6;
        } finally {
            glDeleteQueries(queries);
        }
        Arrays.sort(gpu);
        Arrays.sort(cpu);
        report.append(String.format(Locale.ROOT, "%s,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f%n",
                name, FRAMES, percentile(gpu, .5), percentile(gpu, .95), percentile(gpu, .99), percentile(gpu, .999),
                gpu[FRAMES - 1], tailMean(gpu, .01), tailMean(gpu, .001), percentile(cpu, .99), percentile(cpu, .999), cpu[FRAMES - 1]));
    }

    private static void renderSamples(Uniforms uniforms, Target regular, Target full, Target portrait, Target wide) throws Exception {
        String[] names = {"star-lifting", "stellar-deconstruction", "kerr", "white"};
        Target[] targets = {regular, full, wide, portrait};
        int[] centers = new int[4];
        for (int i = 0; i < names.length; i++) {
            var target = targets[i];
            var motion = new RecipeSceneMotion();
            motion.sample(1, i, null, true, 0, 0, .6f);
            uniforms.draw(target, motion, i + 1, i != 0, true, 1);
            BufferedImage image = read(target.width, target.height);
            int cx = Math.round(target.width * (i == 0 ? .68f : i == 3 ? .522f : .61f));
            int cy = Math.round(target.height * .52f);
            centers[i] = brightness(image.getRGB(cx, cy));
            if (image.getRGB(0, 0) == image.getRGB(target.width - 1, target.height - 1)) {
                throw new AssertionError("Missing full-viewport sky: " + names[i]);
            }
            ImageIO.write(image, "png", REPORT.resolve(names[i] + ".png").toFile());
        }
        if (centers[0] < 150 || centers[2] >= 80 || centers[3] <= centers[0]) {
            throw new AssertionError("Emitter/horizon core contrast: " + Arrays.toString(centers));
        }
        var motion = new RecipeSceneMotion();
        motion.sample(1, 3, null, true, 0, 0, .6f);
        uniforms.draw(regular, motion, 2, false, true, 1);
        int masked = brightness(read(regular.width, regular.height).getRGB(regular.width / 2, regular.height / 2));
        uniforms.draw(regular, motion, 2, false, false, 1);
        int unobstructed = brightness(read(regular.width, regular.height).getRGB(regular.width / 2, regular.height / 2));
        if (masked >= unobstructed) throw new AssertionError("Mask did not reduce background contrast");
    }

    private static void renderStellarLayouts(Uniforms uniforms, Target target) throws Exception {
        var motion = new RecipeSceneMotion();
        motion.sample(1, 1, null, true, 0, 0, .6f);
        for (boolean fullscreen : new boolean[]{false, true}) {
            target.bind();
            glClear(GL_COLOR_BUFFER_BIT);
            float cx = fullscreen ? .66f : .736f, cy = fullscreen ? .76f : .54f;
            uniforms.update(target, motion, 4, 1, cx, cy);
            if (fullscreen) {
                glUniform4f(uniforms.maskA, .005f, .205f, .23f, .39f);
                glUniform4f(uniforms.maskB, .26f, .205f, .99f, .56f);
            } else {
                glUniform4f(uniforms.maskA, .317f, .377f, .681f, .775f);
                glUniform4f(uniforms.maskB, 0, 0, 0, 0);
            }
            glDrawArrays(GL_TRIANGLES, 0, 6);
            var image = read(target.width, target.height);
            int sky = brightness(image.getRGB(40, 40));
            int structure = brightness(image.getRGB(Math.round(target.width * cx), Math.round(target.height * cy)));
            String mode = fullscreen ? "fullscreen" : "jei";
            if (sky >= 96 || structure <= sky + 60) throw new AssertionError(mode + " sky or stellar cutaway washed out");
            ImageIO.write(image, "png", REPORT.resolve("stellar-deconstruction-" + mode + ".png").toFile());
        }
        // Ordinary JEI framing leaves the left-side bodies outside the primary model and recipe card.
        for (int scene = 0; scene < 2; scene++) {
            motion.sample(1 + scene, scene, null, true, 0, 0, .6f);
            uniforms.update(target, motion, 2, 1, .736f, .54f);
            glUniform4f(uniforms.maskA, .315f, .115f, .681f, .96f);
            glUniform4f(uniforms.maskB, 0, 0, 0, 0);
            glDrawArrays(GL_TRIANGLES, 0, 6);
            var normal = read(target.width, target.height);
            int left = Math.round(target.width * .18f), top = Math.round(target.height * .26f);
            int star = brightness(normal.getRGB(left, top));
            int sky = brightness(normal.getRGB(left, top - Math.round(target.height * .09f)));
            if (star <= sky + 100) throw new AssertionError("Distant photosphere missing in engineering scene " + scene);
            glUniform4f(uniforms.maskB, .10f, .15f, .26f, .38f);
            glDrawArrays(GL_TRIANGLES, 0, 6);
            int masked = brightness(read(target.width, target.height).getRGB(left, top));
            if (masked >= star / 2) throw new AssertionError("Recipe mask did not dim the distant photosphere");
            ImageIO.write(normal, "png", REPORT.resolve(scene == 0 ? "star-lifting-jei.png" : "stellar-deconstruction-jei.png").toFile());
        }
    }

    private static int brightness(int rgb) { return ((rgb >>> 16) & 255) + ((rgb >>> 8) & 255) + (rgb & 255); }

    private static void renderPrimordial(Uniforms uniforms, Target target) throws Exception {
        var motion = new RecipeSceneMotion(2.7);
        motion.sample(1, 4, "boot", false, 0, 0, 0);
        uniforms.draw(target, motion, 3, true, false, 1);
        int initial = read(target.width, target.height).getRGB(target.width * 61 / 100, target.height * 52 / 100);
        for (int frame = 1; frame <= 172; frame++) {
            motion.sample(1 + 16L * frame, 4, "running", false, 0, 0, .63f);
        }
        uniforms.draw(target, motion, 3, true, false, 1);
        var image = read(target.width, target.height);
        int core = image.getRGB(target.width * 61 / 100, target.height * 52 / 100);
        if (brightness(core) < brightness(initial) + 180 || (core & 255) <= ((core >>> 16) & 255)) {
            throw new AssertionError("Primordial boot did not illuminate the blue core");
        }
        if (brightness(image.getRGB(0, 0)) >= 150 || brightness(image.getRGB(target.width - 1, target.height - 1)) >= 150) {
            throw new AssertionError("Primordial full viewport is not dark at both corners");
        }
        ImageIO.write(image, "png", REPORT.resolve("primordial-omega.png").toFile());
    }

    private static double tailMean(double[] values, double share) {
        int count = (int) Math.ceil(values.length * share);
        double sum = 0;
        for (int i = values.length - count; i < values.length; i++) sum += values[i];
        return sum / count;
    }

    private static double millis(long start) { return (System.nanoTime() - start) * 1e-6; }
}
