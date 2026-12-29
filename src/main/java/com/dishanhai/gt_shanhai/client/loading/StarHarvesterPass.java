package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.renderer.ShaderProgramCache;
import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaRenderer;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.CompactHdrPostProcessing;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterLoadingRenderer;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Control.*;
import static com.dishanhai.gt_shanhai.client.loading.StarHarvesterSettings.Layer.*;
import static org.lwjgl.opengl.GL33C.*;

/** Sky, shared megastructure renderers and final composition within the existing loading backdrop. */
final class StarHarvesterPass implements AutoCloseable {
    static final String SHADERS = "shaders/loading/star_harvester/";
    private static final int[] CAPS = {GL_DEPTH_TEST, GL_BLEND, GL_CULL_FACE, GL_SCISSOR_TEST,
            GL_STENCIL_TEST, GL_FRAMEBUFFER_SRGB, GL_DITHER, GL_MULTISAMPLE};

    @FunctionalInterface
    interface Source {
        InputStream open(String path) throws IOException;

        default String read(String path) throws IOException {
            try (var stream = open(path)) { return new String(stream.readAllBytes(), StandardCharsets.UTF_8); }
        }
    }

    final WorldLoadingScene sceneChoice;
    private final Source source;
    private final MillenniumLoadingPass millennium;
    private final StellarLoadingPass stellar;
    private final CompactHdrPostProcessing hdr;
    private final StarLifterLoadingRenderer.Assets assets;
    private final int asteriaAtlas;
    private final Target sky = new Target(), scene = new Target();
    private final MultisampleTarget multisample = new MultisampleTarget();
    private final Matrix3f camera = new Matrix3f();
    private final Matrix4f view = new Matrix4f(), projection = new Matrix4f();
    private final Vector3f eye = new Vector3f(), right = new Vector3f(), up = new Vector3f(), forward = new Vector3f();
    private Program nebulaProgram, sceneProgram, compositeProgram;
    private int vao, skyQuality, bloom, adaptive = 2, timerStart, timerEnd, maxSamples;
    private boolean timerPending, sceneValid, measured, sampledScene;
    private float exposure = 1, pressure, spare, gpuMs, cpuMs;
    private float tanX, tanY, framing, radius, skyAspect;
    private long lastDraw;
    private StarHarvesterSettings previousSettings;
    private boolean previousReduced;
    private int previousTier, previousSpectrum;
    private float previousFlow, previousField, previousNodes, previousReserve;

    StarHarvesterPass(Source source, WorldLoadingScene choice) {
        this(source, choice, null, 0);
    }

    StarHarvesterPass(Source source, WorldLoadingScene choice, StarLifterLoadingRenderer.Assets assets, int asteriaAtlas) {
        this.assets = assets;
        this.asteriaAtlas = asteriaAtlas;
        this.source = source;
        this.sceneChoice = choice;
        this.millennium = choice.model() == WorldLoadingScene.Model.MILLENNIUM ? new MillenniumLoadingPass() : null;
        this.stellar = switch (choice.model()) {
            case STARFALL_SPEAR, HELIOLIFT, STELLAR_FOUNDRY -> new StellarLoadingPass(choice.model());
            default -> null;
        };
        hdr = new CompactHdrPostProcessing(extension -> source.read("shaders/post/bright_pass." + extension));
    }

    void layout(int guiWidth, int guiHeight) {
        if (millennium != null && millennium.layout(guiWidth, guiHeight)) sceneValid = false;
        if (sceneChoice.model() == WorldLoadingScene.Model.ASTERIA || stellar != null) {
            float inset = ShanhaiLoadingLayout.artworkInset(guiWidth, guiHeight);
            if (framing != inset) sceneValid = false;
            framing = inset;
        }
    }

    void draw(StarHarvesterSettings cfg, StarHarvesterMotion motion, long now, int width, int height,
              boolean focused, boolean reduced, boolean expanded, float opacity) throws IOException {
        boolean adaptiveMode = cfg.quality == StarHarvesterSettings.Quality.ADAPTIVE;
        int quality = adaptiveMode ? adaptive : cfg.quality.ordinal();
        int fps = focused ? cfg.value(FPS) : Math.min(10, cfg.value(FPS));
        if (adaptiveMode && adaptive <= 1) fps = Math.min(fps, adaptive == 0 ? 20 : 30);
        boolean resized = scene.width != width || scene.height != height;
        boolean dirty = !sceneValid || resized || cfg != previousSettings || reduced != previousReduced;
        boolean activityChanged = sceneChoice.harvester() && (Math.abs(motion.flow - previousFlow) > .02f
                || Math.abs(motion.field - previousField) > .02f || Math.abs(motion.nodes - previousNodes) > .02f
                || Math.abs(motion.reserve - previousReserve) > .01f || motion.tier != previousTier
                || motion.spectrum != previousSpectrum);
        boolean update = dirty || (adaptiveMode && !measured)
                || ((!reduced || activityChanged) && now - lastDraw >= 1_000_000_000L / fps);
        try (var stack = MemoryStack.stackPush()) {
            var state = new GlState(stack);
            try {
                if (vao == 0) initialize();
                glColorMask(true, true, true, true);
                glDisable(GL_BLEND);
                glDisable(GL_CULL_FACE);
                glDisable(GL_SCISSOR_TEST);
                glDisable(GL_STENCIL_TEST);
                glDisable(GL_FRAMEBUFFER_SRGB);
                glDisable(GL_DITHER);
                var matrices = stack.mallocFloat(36);
                if (update) {
                    long start = System.nanoTime();
                    pollTimer();
                    boolean query = timerStart != 0 && !timerPending;
                    if (query) glQueryCounter(timerStart, GL_TIMESTAMP);
                    updateScene(cfg, motion, width, height, quality, matrices, now, state, reduced);
                    if (query) {
                        glQueryCounter(timerEnd, GL_TIMESTAMP);
                        timerPending = true;
                    }
                    cpuMs = (System.nanoTime() - start) * 1e-6f;
                    if (adaptiveMode) adjustBudget(motion.delta, fps, focused);
                    previousSettings = cfg;
                    previousReduced = reduced;
                    previousFlow = motion.flow;
                    previousField = motion.field;
                    previousNodes = motion.nodes;
                    previousReserve = motion.reserve;
                    previousTier = motion.tier;
                    previousSpectrum = motion.spectrum;
                    lastDraw = now;
                }
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, state.framebuffer);
                glViewport(state.viewport.get(0), state.viewport.get(1), state.viewport.get(2), state.viewport.get(3));
                if ((state.capabilities & (1 << 3)) != 0) glEnable(GL_SCISSOR_TEST);
                if ((state.capabilities & (1 << 6)) != 0) glEnable(GL_DITHER);
                if ((state.capabilities & (1 << 7)) == 0) glDisable(GL_MULTISAMPLE);
                glDisable(GL_DEPTH_TEST);
                glDepthMask(false);
                blend();
                compositeProgram.use();
                bind(0, GL_TEXTURE_2D, scene.color);
                bind(1, GL_TEXTURE_2D, scene.depth);
                bind(3, GL_TEXTURE_2D, bloom != 0 ? bloom : scene.color);
                compositeProgram.i4("uFeatures", 0, bloom == 0 ? 0 : hdr.lastLevel() + 1,
                        cfg.layer(POST), sampledScene ? 1 : 0);
                compositeProgram.f4("uPost", exposure, cfg.ratio(BLOOM) * (.25f + .75f * cfg.layer(POST) / 4f),
                        opacity, expanded ? .52f : .08f);
                fullScreen();
            } finally {
                state.restore();
            }
        }
    }

    // Evaluate the expensive density field just once per combination of viewport and quality.
    private void prepareWorldClouds(int width, int height, int detail) {
        if (detail == 0 || sceneChoice.backdrop() != WorldLoadingScene.UNIVERSE) return;
        float aspect = width / (float) height;
        int longest = Math.min(512 + detail * 224, Math.max(width, height));
        int w = Math.max(1, Math.round(longest * Math.min(aspect, 1f)));
        int h = Math.max(1, Math.round(longest / Math.max(aspect, 1f)));
        if (sky.width == w && sky.height == h && skyQuality == detail && skyAspect == aspect) return;
        sky.bind(w, h, false, GL_R11F_G11F_B10F, true);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glDisable(GL_DEPTH_TEST);
        nebulaProgram.use();
        nebulaProgram.i("uKind", sceneChoice.sky());
        nebulaProgram.f("uSeed", sceneChoice.seed());
        nebulaProgram.f("uAspect", aspect);
        nebulaProgram.i("uDetail", detail);
        fullScreen();
        skyQuality = detail;
        skyAspect = aspect;
    }

    private void bindWorldSky(StarHarvesterSettings cfg, StarHarvesterMotion motion,
                              int width, int height, int detail) {
        sceneProgram.i("uDetail", detail);
        sceneProgram.f("uDensity", cfg.ratio(NEBULA));
        float phase = motion.phase();
        if (sceneChoice.backdrop() == WorldLoadingScene.ASTERIA) {
            sceneProgram.f2("resolution", width, height);
            sceneProgram.f("seconds", (float) motion.seconds);
            sceneProgram.f("framing", .78f);
        } else if (sceneChoice.backdrop() == WorldLoadingScene.EDITORIAL) {
            sceneProgram.f2("uResolution", width, height);
            sceneProgram.f("uInkPhase", phase);
        } else if (sceneChoice.backdrop() == WorldLoadingScene.UNIVERSE) {
            bind(0, GL_TEXTURE_2D, sky.color);
            sceneProgram.f2("uResolution", width, height);
            sceneProgram.f3("uMotion", motion.x, motion.y, phase);
            sceneProgram.f("uSeed", sceneChoice.seed());
        } else {
            float x = millennium == null ? .5f + .5f * framing : millennium.centerX();
            sceneProgram.f4("Stage", width, height, x, .5f);
            sceneProgram.f2("Tide", (float) Math.sin(phase), (float) Math.cos(phase));
            sceneProgram.f("Epoch", (float) ((motion.seconds % 120) / 120));
            sceneProgram.i("Theme", sceneChoice.backdrop());
        }
    }

    private void updateScene(StarHarvesterSettings cfg, StarHarvesterMotion motion, int width, int height,
                             int quality, FloatBuffer matrices, long now, GlState state, boolean reduced) {
        int space = Math.min(cfg.layer(SPACE), quality + 1);
        prepareWorldClouds(width, height, space);
        if (!sceneChoice.harvester()) {
            beginScene(width, height, true);
            sceneProgram.use();
            bindWorldSky(cfg, motion, width, height, space);
            fullScreen();
            if (millennium != null) millennium.render(cfg, motion, width, height, matrices);
            else if (stellar != null) {
                stellar.camera(cfg, motion, width, height, framing, view, projection);
                drawRegistered(state, () -> stellar.render(cfg, motion, view, projection, reduced));
            }
            else drawAsteria(cfg, motion, width, height, state, reduced);
            resolveScene(width, height);
            finishScene(cfg, width, height, now);
            return;
        }
        setupCamera(cfg, motion, width, height);
        boolean newSky = sky.color == 0 || space != skyQuality;
        if (sceneChoice == WorldLoadingScene.HARVESTER && space > 0 && newSky) {
            int size = space > 1 ? 1024 : 512;
            sky.bind(size, size / 2, false, GL_R11F_G11F_B10F, true);
            nebulaProgram.use();
            nebulaProgram.i("uSpaceQuality", space);
            glDisable(GL_DEPTH_TEST);
            fullScreen();
            skyQuality = space;
        }
        beginScene(width, height, true);
        sceneProgram.use();
        common(sceneProgram, motion, matrices);
        sceneProgram.i4("uLayers", space, 0, cfg.layer(REFRACTION), cfg.layer(ENGINEERING));
        if (sceneChoice == WorldLoadingScene.HARVESTER) {
            bind(0, GL_TEXTURE_2D, sky.color);
            sceneProgram.f("uNebulaDensity", cfg.ratio(NEBULA));
        } else bindWorldSky(cfg, motion, width, height, space);
        fullScreen();

        drawLifter(cfg, motion, quality, state);
        resolveScene(width, height);
        finishScene(cfg, width, height, now);
    }

    private void drawAsteria(StarHarvesterSettings cfg, StarHarvesterMotion motion, int width, int height,
                             GlState state, boolean reduced) {
        boolean rings = cfg.layer(STRUCTURE) > 0, ore = cfg.layer(SURFACE) > 0;
        if (!rings && !ore) return;
        // World-space block units keep the laser thickness and glow consistent with the real machine.
        // Keep the line of sight off the tilted cutting ring's plane so the ore remains visible.
        float yaw = -.52f + motion.x * .18f + motion.orbit * .42f * (float) Math.sin(motion.phase() * 2);
        float pitch = .436f + motion.y * .18f + motion.orbit * .26f * (float) Math.sin(motion.phase() * 3);
        float distance = 510 + (cfg.value(DISTANCE) - 340) * .65f;
        float radius = 158;
        float fit = .45f * Math.min(height, width * (1 - framing)) * Math.min(1f, 340f / cfg.value(DISTANCE));
        float focal = fit * (float) Math.sqrt(distance * distance - radius * radius) / radius;
        projection.setPerspective(2f * (float) Math.atan(.5f * height / focal), width / (float) height, 50, 1100)
                .m20(-framing);
        view.identity().translate(0, 0, -distance).rotateX(pitch).rotateY(yaw);
        drawRegistered(state, () -> AsteriaRenderer.drawLoading(view, projection, motion.seconds * cfg.ratio(RING_SPEED),
                reduced, asteriaAtlas, rings, ore, rings && ore && cfg.layer(TRANSPORT) > 0));
    }

    private void drawLifter(StarHarvesterSettings cfg, StarHarvesterMotion motion, int quality, GlState state) {
        var frame = new StarLifterLoadingRenderer.Frame(motion.seconds * 20, motion.ringTicks,
                motion.reveal, motion.star, motion.scan, motion.nodes, motion.field * cfg.ratio(MAGNETISM),
                motion.flow * cfg.ratio(HARVEST), motion.stress, motion.reserve, motion.tier, motion.spectrum,
                cfg.value(TEMPERATURE), cfg.ratio(BRIGHTNESS), cfg.value(RING_COUNT),
                cfg.layer(SURFACE), cfg.layer(STRUCTURE), Math.min(cfg.layer(FIELD), quality + 1),
                Math.min(cfg.layer(TRANSPORT), quality + 1), quality);
        drawRegistered(state, () -> StarLifterLoadingRenderer.draw(view, projection, frame, assets));
    }

    // The sky is raw GL. Return its bindings to Minecraft before the registered
    // world shaders run, and restore both RenderSystem's cache and raw GL afterwards.
    private void drawRegistered(GlState state, Runnable render) {
        var modelView = RenderSystem.getModelViewStack();
        var oldProjection = RenderSystem.getProjectionMatrix();
        var sorting = RenderSystem.getVertexSorting();
        var shader = RenderSystem.getShader();
        var color = RenderSystem.getShaderColor().clone();
        int atlas = RenderSystem.getShaderTexture(0);
        float fogStart = RenderSystem.getShaderFogStart(), fogEnd = RenderSystem.getShaderFogEnd();
        modelView.pushPose();
        try {
            modelView.last().pose().identity();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.setShaderFogStart(1_000_000f);
            RenderSystem.setShaderFogEnd(2_000_000f);
            glUseProgram(0);
            glBindVertexArray(0);
            glDepthFunc(GL_LEQUAL);
            glEnable(GL_CULL_FACE);
            glBlendEquation(GL_FUNC_ADD);
            state.restoreTextures();
            RenderSystem.activeTexture(GL_TEXTURE0);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.disableBlend();
            withTightPixels(render);
        } finally {
            modelView.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, sorting);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, atlas);
            RenderSystem.setShaderColor(color[0], color[1], color[2], color[3]);
            state.restoreGameState();
            glDisable(GL_BLEND);
            glDisable(GL_CULL_FACE);
            glColorMask(true, true, true, true);
        }
    }

    static void withTightPixels(Runnable upload) {
        // Minecraft atlas and glyph uploads can leave strides and offsets for a different image.
        int[] names = {GL_UNPACK_ALIGNMENT, GL_UNPACK_ROW_LENGTH, GL_UNPACK_IMAGE_HEIGHT,
                GL_UNPACK_SKIP_PIXELS, GL_UNPACK_SKIP_ROWS, GL_UNPACK_SKIP_IMAGES};
        int[] previous = new int[names.length];
        for (int i = 0; i < names.length; i++) previous[i] = glGetInteger(names[i]);
        try {
            for (int i = 0; i < names.length; i++) glPixelStorei(names[i], i == 0 ? 1 : 0);
            upload.run();
        } finally {
            for (int i = 0; i < names.length; i++) glPixelStorei(names[i], previous[i]);
        }
    }

    private int sampleCount(int width, int height) {
        long pixels = (long) width * height;
        return Math.min(maxSamples, pixels <= 2_600_000 ? 4 : pixels <= 4_400_000 ? 2 : 1);
    }

    private void beginScene(int width, int height, boolean geometry) {
        scene.bind(width, height, true, GL_R11F_G11F_B10F, false);
        int samples = sampleCount(width, height);
        sampledScene = geometry && samples > 1 && multisample.bind(width, height, samples);
        if (sampledScene) glEnable(GL_MULTISAMPLE);
        else glBindFramebuffer(GL_DRAW_FRAMEBUFFER, scene.fbo);
        glEnable(GL_DEPTH_TEST);
        glDepthMask(true);
        glDepthFunc(GL_ALWAYS);
    }

    private void resolveScene(int width, int height) {
        if (sampledScene) multisample.resolve(scene);
        else if (sampleCount(width, height) < 2) multisample.close();
        glDisable(GL_DEPTH_TEST);
        glDepthMask(false);
    }

    private void finishScene(StarHarvesterSettings cfg, int width, int height, long now) {
        double dt = lastDraw == 0 ? 0 : Math.clamp((now - lastDraw) * 1e-9, 0, .12);
        boolean post = cfg.layer(POST) > 0;
        // Only Star Lifter emits linear radiance. The other models return display colour.
        boolean meter = sceneChoice.harvester() && cfg.layer(POST) >= 2;
        exposure = sceneChoice.harvester() ? hdr.adaptExposure(post ? .94f : 1, dt, meter) : cfg.ratio(BRIGHTNESS);
        bloom = post && (cfg.value(BLOOM) > 0 || meter) ? hdr.draw(scene.color, width, height, exposure) : 0;
        sceneValid = true;
    }

    private void setupCamera(StarHarvesterSettings cfg, StarHarvesterMotion motion, int width, int height) {
        float angle = motion.phase();
        float yaw = .64f + motion.x * .24f + motion.orbit * .77f * (float) Math.sin(angle * 2);
        float pitch = .39f + motion.y * .18f + motion.orbit * .49f * (float) Math.sin(angle * 3);
        float distance = cfg.ratio(DISTANCE);
        float horizontal = distance * (float) Math.cos(pitch);
        eye.set(horizontal * (float) Math.sin(yaw), distance * (float) Math.sin(pitch), horizontal * (float) Math.cos(yaw));
        eye.negate(forward).normalize();
        right.set(-forward.z, 0, forward.x).normalize();
        right.cross(forward, up).normalize();
        camera.setColumn(0, right).setColumn(1, up).setColumn(2, forward);
        float aspect = width / (float) height;
        tanY = Math.max(Math.max(.47f, .55f / aspect), 1.28f / distance);
        tanX = tanY * aspect;
        framing = .32f * Math.clamp((aspect - 1.1f) * 1.5f, 0, 1);
        view.setLookAt(eye.x, eye.y, eye.z, 0, 0, 0, 0, 1, 0);
        projection.setPerspective(2f * (float) Math.atan(tanY), aspect, .05f, 40f).m20(-framing);
        radius = (float) StarLifterGeometry.STAR_RADIUS * StarLifterGeometry.photosphereScale(motion.reserve);
    }

    private void common(Program program, StarHarvesterMotion motion, FloatBuffer matrices) {
        program.matrix("uCamera", camera, matrices);
        program.f3("uEye", eye.x, eye.y, eye.z);
        program.f3("uFrame", tanX, tanY, framing);
        program.f("uStarRadius", radius);
        program.f("uPhase", motion.phase());
        program.f4("uReveals", motion.space, motion.star, motion.scan, 0);
        program.f4("uActivity", motion.nodes, 0, 0, motion.stress);
    }

    private void pollTimer() {
        if (!timerPending || glGetQueryObjecti(timerEnd, GL_QUERY_RESULT_AVAILABLE) == GL_FALSE) return;
        long elapsed = glGetQueryObjectui64(timerEnd, GL_QUERY_RESULT) - glGetQueryObjectui64(timerStart, GL_QUERY_RESULT);
        gpuMs = Math.max(0, elapsed * 1e-6f);
        timerPending = false;
        measured = true;
    }

    private void adjustBudget(float delta, int fps, boolean focused) {
        if (!focused) return;
        float budget = Math.min(9, 380f / fps);
        float work = Math.max(gpuMs, cpuMs);
        boolean busy = work > budget || delta > .063f;
        pressure = busy ? pressure + delta : Math.max(0, pressure - 2 * delta);
        spare = work < budget * .42f && delta < .038f ? spare + delta : 0;
        if (adaptive > 0 && pressure > .46f) {
            adaptive--;
            pressure = spare = 0;
        } else if (adaptive < 3 && spare > 3f) {
            adaptive++;
            pressure = spare = 0;
        }
    }

    private void initialize() throws IOException {
        String fullScreen = shader("fullscreen.vsh");
        if (sceneChoice == WorldLoadingScene.HARVESTER) {
            nebulaProgram = new Program("harvester-nebula", fullScreen, shader("nebula.fsh"));
            sceneProgram = new Program("harvester-scene", fullScreen, shader("scene.fsh"));
            sceneProgram.use();
            sceneProgram.i("uNebula", 0);
        } else {
            String dir = MillenniumLoadingPass.SHADERS;
            String sky = switch (sceneChoice.backdrop()) {
                case WorldLoadingScene.UNIVERSE -> "universe";
                case WorldLoadingScene.EDITORIAL -> WorldLoadingScene.PRINTS.get(sceneChoice.sky());
                case WorldLoadingScene.ASTERIA -> "asteria-" + AsteriaSky.VIEWS.get(sceneChoice.sky());
                default -> "terminal";
            };
            String shell = sceneChoice.harvester() ? shader("scene.fsh") : source.read(dir + "sky.fsh");
            String slot = (sceneChoice.harvester() ? "harvester-" : "millennium-") + sky;
            if (!shell.contains("// @world-sky")) throw new IOException("Missing world sky hook: " + slot);
            String skyCode = sceneChoice.backdrop() == WorldLoadingScene.ASTERIA
                    ? AsteriaSky.code(source, sceneChoice.sky()) : source.read(dir + sky + ".glsl");
            if (sceneChoice.backdrop() == WorldLoadingScene.EDITORIAL) {
                skyCode = source.read(dir + "editorial_common.glsl") + "\n" + skyCode;
            }
            sceneProgram = new Program(slot, fullScreen,
                    shell.replace("// @world-sky", skyCode));
            if (sceneChoice.backdrop() == WorldLoadingScene.UNIVERSE) {
                nebulaProgram = new Program("millennium-clouds", fullScreen, source.read(dir + "clouds.fsh"));
                sceneProgram.use();
                sceneProgram.i("uClouds", 0);
            }
        }
        if (!sceneChoice.harvester()) {
            if (millennium != null) millennium.initialize(source);
            compositeProgram = new Program("millennium-composite", fullScreen,
                    source.read(MillenniumLoadingPass.SHADERS + "composite.fsh"));
        } else {
            String composite = shader("composite.fsh").replace("#moj_import <gt_shanhai:stellar_radiance.glsl>",
                    source.read("shaders/include/stellar_radiance.glsl"));
            compositeProgram = new Program("harvester-composite", fullScreen, composite);
        }
        compositeProgram.use();
        compositeProgram.i("uScene", 0);
        compositeProgram.i("uDepth", 1);
        compositeProgram.i("uBloom", 3);
        vao = glGenVertexArrays();
        maxSamples = glGetInteger(GL_MAX_SAMPLES);
        glActiveTexture(GL_TEXTURE0);
        if (GL.getCapabilities().OpenGL33) {
            timerStart = glGenQueries();
            timerEnd = glGenQueries();
        } else {
            measured = true;
        }
    }

    private String shader(String name) throws IOException {
        String code = source.read(SHADERS + name);
        return code.contains("#include \"shared.glsl\"")
                ? code.replace("#include \"shared.glsl\"", source.read(SHADERS + "shared.glsl")) : code;
    }

    private void fullScreen() {
        glBindVertexArray(vao);
        glDrawArrays(GL_TRIANGLES, 0, 3);
    }

    private static void bind(int unit, int target, int texture) {
        glActiveTexture(GL_TEXTURE0 + unit);
        glBindTexture(target, texture);
    }

    private static void blend() {
        glEnable(GL_BLEND);
        glBlendEquation(GL_FUNC_ADD);
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
    }

    @Override
    public void close() {
        if (nebulaProgram != null) nebulaProgram.close();
        if (sceneProgram != null) sceneProgram.close();
        if (compositeProgram != null) compositeProgram.close();
        sky.close();
        scene.close();
        multisample.close();
        if (millennium != null) millennium.close();
        if (stellar != null) stellar.close();
        hdr.close();
        glDeleteVertexArrays(vao);
        glDeleteQueries(timerStart);
        glDeleteQueries(timerEnd);
    }

    private static final class MultisampleTarget implements AutoCloseable {
        private int fbo, color, depth, width, height, samples;
        private boolean unavailable;

        boolean bind(int w, int h, int count) {
            if (unavailable) return false;
            if (fbo == 0) {
                fbo = glGenFramebuffers();
                color = glGenRenderbuffers();
                depth = glGenRenderbuffers();
            }
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo);
            if (w != width || h != height || count != samples) {
                width = w;
                height = h;
                samples = count;
                attachment(color, GL_R11F_G11F_B10F, GL_COLOR_ATTACHMENT0);
                attachment(depth, GL_DEPTH_COMPONENT24, GL_DEPTH_ATTACHMENT);
                if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                    close();
                    unavailable = true;
                    return false;
                }
            }
            return true;
        }

        private void attachment(int id, int format, int attachment) {
            glBindRenderbuffer(GL_RENDERBUFFER, id);
            glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, format, width, height);
            glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, attachment, GL_RENDERBUFFER, id);
        }

        void resolve(Target target) {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target.fbo);
            glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT, GL_NEAREST);
        }

        @Override
        public void close() {
            glDeleteFramebuffers(fbo);
            glDeleteRenderbuffers(color);
            glDeleteRenderbuffers(depth);
            fbo = color = depth = width = height = samples = 0;
        }
    }

    static final class Target implements AutoCloseable {
        int fbo, color, depth, width, height;

        void bind(int w, int h, boolean depthNeeded, int format, boolean pano) {
            if (fbo == 0) fbo = glGenFramebuffers();
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, fbo);
            if (width != w || height != h) {
                width = w;
                height = h;
                if (color == 0) color = glGenTextures();
                allocate(color, w, h, format, GL_RGBA, pano ? GL_LINEAR : GL_NEAREST,
                        pano ? GL_REPEAT : GL_CLAMP_TO_EDGE, GL_FLOAT);
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color, 0);
                if (depthNeeded) {
                    if (depth == 0) depth = glGenTextures();
                    allocate(depth, w, h, GL_DEPTH_COMPONENT24, GL_DEPTH_COMPONENT, GL_NEAREST, GL_CLAMP_TO_EDGE, GL_UNSIGNED_INT);
                    glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, depth, 0);
                }
                if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                    throw new IllegalStateException("Incomplete Star Harvester framebuffer (" + width + "x" + height + ")");
                }
            }
            glViewport(0, 0, w, h);
        }

        private static void allocate(int id, int w, int h, int format, int channel, int filter, int wrap, int type) {
            StarHarvesterPass.bind(0, GL_TEXTURE_2D, id);
            glTexImage2D(GL_TEXTURE_2D, 0, format, w, h, 0, channel, type, 0L);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        }

        @Override
        public void close() {
            glDeleteFramebuffers(fbo);
            glDeleteTextures(color);
            glDeleteTextures(depth);
        }
    }

    static final class Program implements AutoCloseable {
        private final int id;
        private final Map<String, Integer> uniforms = new HashMap<>();

        Program(String slot, String vertex, String fragment) throws IOException {
            this(slot, vertex, fragment, "color");
        }

        Program(String slot, String vertex, String fragment, String output, String... inputs) throws IOException {
            try {
                id = ShaderProgramCache.graphics(slot, vertex, fragment, output, inputs);
            } catch (IllegalStateException error) {
                throw new IOException(error.getMessage(), error);
            }
        }

        void use() { glUseProgram(id); }
        int location(String name) {
            Integer known = uniforms.get(name);
            if (known != null) return known;
            int result = glGetUniformLocation(id, name);
            uniforms.put(name, result);
            return result;
        }
        void i(String n, int x) { glUniform1i(location(n), x); }
        void i4(String n, int x, int y, int z, int w) { glUniform4i(location(n), x, y, z, w); }
        void f(String n, float x) { glUniform1f(location(n), x); }
        void f2(String n, float x, float y) { glUniform2f(location(n), x, y); }
        void f3(String n, float x, float y, float z) { glUniform3f(location(n), x, y, z); }
        void f4(String n, float x, float y, float z, float w) { glUniform4f(location(n), x, y, z, w); }
        void matrix(String n, Matrix3f matrix, FloatBuffer scratch) {
            matrix.get(0, scratch);
            scratch.limit(9);
            glUniformMatrix3fv(location(n), false, scratch);
            scratch.clear();
        }
        @Override public void close() { glDeleteProgram(id); }
    }

    private static final class GlState {
        final int framebuffer = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        final int readFramebuffer = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        final int renderbuffer = glGetInteger(GL_RENDERBUFFER_BINDING);
        final int vao = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        final int array = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        final int program = glGetInteger(GL_CURRENT_PROGRAM);
        final int active = glGetInteger(GL_ACTIVE_TEXTURE);
        final int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        final int depth = glGetInteger(GL_DEPTH_FUNC);
        final boolean writeDepth = glGetBoolean(GL_DEPTH_WRITEMASK);
        final int srcRgb = glGetInteger(GL_BLEND_SRC_RGB), dstRgb = glGetInteger(GL_BLEND_DST_RGB);
        final int srcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA), dstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        final int rgb = glGetInteger(GL_BLEND_EQUATION_RGB), alpha = glGetInteger(GL_BLEND_EQUATION_ALPHA);
        final java.nio.IntBuffer viewport, textures;
        final java.nio.ByteBuffer mask;
        int capabilities;

        GlState(MemoryStack stack) {
            viewport = stack.mallocInt(4);
            textures = stack.mallocInt(4);
            mask = stack.malloc(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            glGetBooleanv(GL_COLOR_WRITEMASK, mask);
            for (int i = 0; i < CAPS.length; i++) if (glIsEnabled(CAPS[i])) capabilities |= 1 << i;
            for (int i = 3; i >= 0; i--) {
                glActiveTexture(GL_TEXTURE0 + i);
                textures.put(i, glGetInteger(GL_TEXTURE_BINDING_2D));
            }
            if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
        }

        void restoreTextures() {
            for (int i = 3; i >= 0; i--) bind(i, GL_TEXTURE_2D, textures.get(i));
            glActiveTexture(active);
        }

        void restoreGameState() {
            if ((capabilities & 1) != 0) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if ((capabilities & 2) != 0) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if ((capabilities & 4) != 0) RenderSystem.enableCull(); else RenderSystem.disableCull();
            RenderSystem.depthMask(writeDepth);
            RenderSystem.depthFunc(depth);
            RenderSystem.blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            RenderSystem.colorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
            for (int i = 3; i >= 0; i--) {
                RenderSystem.activeTexture(GL_TEXTURE0 + i);
                GlStateManager._bindTexture(textures.get(i));
            }
            RenderSystem.activeTexture(active);
        }

        void restore() {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, readFramebuffer);
            glBindRenderbuffer(GL_RENDERBUFFER, renderbuffer);
            glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
            glColorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
            for (int i = 0; i < CAPS.length; i++) {
                if ((capabilities & (1 << i)) != 0) glEnable(CAPS[i]); else glDisable(CAPS[i]);
            }
            glDepthMask(writeDepth);
            glDepthFunc(depth);
            glBlendEquationSeparate(rgb, alpha);
            glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            restoreTextures();
            glUseProgram(program);
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, array);
            if (unpack != 0) glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
        }
    }
}
