package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.ShaderProgramCache;
import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftAssembly.Layer.*;
import static com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftLens.*;
import static org.lwjgl.opengl.GL32C.*;

/** Window-owned, render-thread-only red-light assembly. No network, browser or image dependencies. */
final class HelioliftObservatory implements AutoCloseable {
    @FunctionalInterface
    interface Resources {
        InputStream open(String name) throws IOException;

        default String shader(String name) throws IOException {
            try (var input = open(name)) {
                return new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }

    record Frame(View view, Spectrum spectrum, float seconds, boolean overlay, boolean contrast,
                 int channels, int focus, float survey) {
        Frame {
            // A masked outlet has no visible core, endcap or beacon. Selecting its diagnostic
            // row must not trigger another accumulation of the unchanged optical scene.
            if (focus < 0 || focus >= 8 || (channels & (1 << focus)) == 0) focus = -1;
        }

        // Same camera and viewport are checked by draw(). The shell's slow surface variation
        // may span adjacent frames; never hold a scan change, rewind or a different spectrum.
        boolean retainsShell(Frame previous, float drawnAt) {
            return overlay && previous != null && previous.overlay && view == previous.view &&
                    spectrum == previous.spectrum && survey == previous.survey &&
                    seconds >= previous.seconds && seconds - drawnAt < 1f / 30f;
        }
    }

    /** Additional HLL1 inputs that cannot be inferred from the optical view and physical viewport. */
    record BlockView(HelioliftLayout layout, int material, float phase,
                     int left, int top, int right, int bottom, int diameter) {}

    private final HelioliftAssembly assembly = new HelioliftAssembly();
    private final boolean world;
    private final HelioliftFramebuffer targets = new HelioliftFramebuffer();
    private final HelioliftLens lens = new HelioliftLens();
    private final HelioliftBeamPicker picker = new HelioliftBeamPicker();
    private final List<Integer> programs = new ArrayList<>();
    private int volume, triangle;
    private Material sky, sun, stars, corona, streams, motes, beacons;
    private Armor armor, intact;
    private int resolve, down, threshold, step, compose, gain, delta, exposure, contrast;
    private int plate, overlay;
    private Frame cached;
    private BlockView cachedBlocks;
    private int lastWidth, lastHeight;
    private float lastYaw, lastPitch, lastZoom, shellTime;

    HelioliftObservatory() {
        this(false);
    }

    HelioliftObservatory(boolean world) {
        this.world = world;
    }

    private int link(Resources from, String fields, String name, String... attributes) throws IOException {
        String vertex = from.shader(name + ".vsh");
        String fragment = from.shader(name + ".fsh").replace("#include \"fields.glsl\"", fields);
        return program(name, vertex, fragment, attributes);
    }

    private int program(String name, String vertex, String fragment, String... attributes) throws IOException {
        int id = ShaderProgramCache.graphics("heliolift_" + name, vertex, fragment, "fragColor", attributes);
        programs.add(id);
        if (glGetFragDataLocation(id, "fragColor") != 0) throw new IOException(name + " missing colour output");
        for (int i = 0; i < attributes.length; i++) {
            if (glGetAttribLocation(id, attributes[i]) != i) {
                throw new IOException(name + " missing " + attributes[i]);
            }
        }
        return id;
    }

    private record Armor(Material surface, int kind, int survey) {
        Armor(int id) throws IOException {
            this(new Material(id), require(id, "uKind"), require(id, "survey"));
        }
    }

    private static int require(int program, String name) throws IOException {
        int location = input(program, name);
        if (location < 0) throw new IOException("Missing heliolift uniform " + name);
        return location;
    }

    /** Resource packs may supply linkable shaders with an incompatible uniform type or array size. */
    private static int input(int program, String name) throws IOException {
        int location = glGetUniformLocation(program, name);
        if (location < 0) return -1;
        int type = switch (name) {
            case "viewMatrix", "modelMatrix", "projectionMatrix" -> GL_FLOAT_MAT4;
            case "cameraPosition", "uLight" -> GL_FLOAT_VEC3;
            case "delta" -> GL_FLOAT_VEC2;
            case "channels", "focus" -> GL_INT;
            case "uField" -> GL_SAMPLER_3D;
            case "source", "b0", "b1", "b2", "b3", "b4", "b5" -> GL_SAMPLER_2D;
            case "samples" -> GL_SAMPLER_2D_MULTISAMPLE;
            default -> GL_FLOAT;
        };
        int index = glGetUniformIndices(program, name);
        if (index == GL_INVALID_INDEX || glGetActiveUniformsi(program, index, GL_UNIFORM_TYPE) != type ||
                glGetActiveUniformsi(program, index, GL_UNIFORM_SIZE) != 1)
            throw new IOException("Incompatible heliolift uniform " + name);
        return location;
    }

    private void load(Resources from) throws IOException {
        String fields = from.shader("fields.glsl");
        if (!world) sky = new Material(link(from, fields, "sky"));
        String vertex = from.shader("armor.vsh"), fragment = from.shader("armor.fsh");
        String include = "#include \"fields.glsl\"";
        if (!world) armor = new Armor(program("armor", vertex, fragment.replace(include, fields), "position", "detail"));
        // A discard anywhere in the shader can prevent early depth writes even on intact views.
        // Keep the section program and its cache entry independent of this opaque variant.
        intact = new Armor(program("armor_intact", vertex, fragment.replace(include,
                "#define HELIOLIFT_INTACT\n" + fields), "position", "detail"));
        sun = new Material(link(from, fields, "sun", "position"));
        if (!world) stars = new Material(link(from, fields, "stars", "position", "stellar"));
        corona = new Material(link(from, fields, "corona", "position"));
        streams = new Material(link(from, fields, "streams", "position", "tangent0", "path", "spec"));
        motes = new Material(link(from, fields, "motes", "position", "spec", "terminal"));
        beacons = new Material(link(from, fields, "beacons", "position", "info"));
        for (var material : List.of(streams, motes, beacons)) {
            if (material.channels < 0 || material.focus < 0) throw new IOException("Missing beam controls");
        }
        if (!world) {
            resolve = link(from, fields, "resolve");
            glUseProgram(resolve);
            glUniform1i(require(resolve, "samples"), 0);
        }
        down = link(from, fields, "down");
        glUseProgram(down);
        glUniform1i(require(down, "source"), 0);
        threshold = require(down, "threshold");
        step = require(down, "delta");
        compose = link(from, fields, "compose");
        glUseProgram(compose);
        glUniform1i(require(compose, "source"), 0);
        for (int i = 0; i < HelioliftFramebuffer.LEVELS; i++) glUniform1i(require(compose, "b" + i), i + 1);
        gain = require(compose, "gain");
        delta = require(compose, "delta");
        exposure = require(compose, "exposure");
        contrast = require(compose, "contrast");
        plate = require(compose, "plate");
        overlay = require(compose, "overlay");
        glUniform1f(input(compose, "worldPass"), world ? 1 : 0);
        try (var input = from.open("observatory.bin.gz")) {
            assembly.load(input, world);
        }
        triangle = glGenVertexArrays();
        turbulence();
    }

    /** A repeating 64³ volume shared by the plasma, layered cloud field and engraved alloy. */
    private void turbulence() {
        int rows = glGetInteger(GL_UNPACK_IMAGE_HEIGHT), skip = glGetInteger(GL_UNPACK_SKIP_IMAGES);
        var noise = MemoryUtil.memAlloc(64 * 64 * 64 * 4);
        try (var ignored = new TextureUnpack2D()) {
            int seed = 317;
            while (noise.hasRemaining()) {
                seed = 1664525 * seed + 1013904223;
                noise.put((byte) (seed >>> 24));
            }
            glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, 0);
            glPixelStorei(GL_UNPACK_SKIP_IMAGES, 0);
            glBindTexture(GL_TEXTURE_3D, volume = glGenTextures());
            glTexImage3D(GL_TEXTURE_3D, 0, GL_RGBA8, 64, 64, 64, 0, GL_RGBA, GL_UNSIGNED_BYTE, noise.flip());
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_S, GL_REPEAT);
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_T, GL_REPEAT);
            glTexParameteri(GL_TEXTURE_3D, GL_TEXTURE_WRAP_R, GL_REPEAT);
        } finally {
            MemoryUtil.memFree(noise);
            glPixelStorei(GL_UNPACK_IMAGE_HEIGHT, rows);
            glPixelStorei(GL_UNPACK_SKIP_IMAGES, skip);
        }
    }

    int hover(HelioliftDesk desk, HelioliftCamera camera, int count, int mask, int x, int y) {
        if (cached == null || cachedBlocks != null || !cached.overlay || !desk.inScene(x, y) ||
                camera.getDragging() || mask == 0) {
            picker.clear();
            return -1;
        }
        return picker.hover(lens, desk, camera, count, mask, x, y);
    }

    HelioliftLens draw(Resources resources, int x, int y, int width, int height, HelioliftCamera camera,
                       Frame frame) throws IOException {
        return draw(resources, x, y, width, height, camera, frame, null, null);
    }

    HelioliftLens draw(Resources resources, int x, int y, int width, int height, HelioliftCamera camera,
                       Frame frame, BlockView blocks, Runnable blueprint) throws IOException {
        if ((blocks == null) != (blueprint == null)) throw new IllegalArgumentException("Missing block view or draw");
        try (var scope = new HelioliftFramebuffer.Scope()) {
            if (volume == 0) load(resources);
            boolean sameCamera = width == lastWidth && height == lastHeight && camera.getYaw() == lastYaw &&
                    camera.getPitch() == lastPitch && camera.getZoom() == lastZoom;
            // Retain a stationary scene's HDR image, never the terminal sky or glass underneath.
            if (!sameCamera || !frame.equals(cached) || !Objects.equals(blocks, cachedBlocks)) {
                boolean embeddedStar = frame.overlay && blocks == null;
                boolean reuse = embeddedStar && sameCamera && cachedBlocks == null &&
                        frame.retainsShell(cached, shellTime);
                targets.begin(width, height, frame.overlay, reuse);
                if (blueprint != null) {
                    glBindVertexArray(scope.vao);
                    glEnable(GL_DEPTH_TEST);
                    glEnable(GL_BLEND);
                    glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
                    blueprint.run();
                } else {
                    if (!reuse) lens.update(width, height, frame.view, frame.spectrum, camera);
                    drawStar(frame, height, reuse);
                }
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_BLEND);
                glBindVertexArray(triangle);
                glUseProgram(resolve);
                targets.resolve(embeddedStar);
                glUseProgram(down);
                targets.downsample(step, threshold);
                lastWidth = width;
                lastHeight = height;
                lastYaw = camera.getYaw();
                lastPitch = camera.getPitch();
                lastZoom = camera.getZoom();
                cached = frame;
                cachedBlocks = blocks;
            }
            if (blueprint == null && frame.overlay) {
                glBindTexture(GL_TEXTURE_3D, volume);
                picker.test(assembly, targets, streams.id);
            } else picker.clear();
            glBindVertexArray(triangle);
            glUseProgram(compose);
            glUniform2f(delta, 1f / width, 1f / height);
            glUniform1f(gain, frame.contrast ? .09f : .225f);
            glUniform1f(exposure, frame.view.exposure);
            glUniform1f(contrast, frame.contrast ? 1 : 0);
            glUniform1f(overlay, frame.overlay ? 1 : 0);
            glUniform1f(plate, blueprint != null ? 1 : 0);
            targets.compose(scope.draw, x, y, frame.overlay);
            return lens;
        } catch (IOException | RuntimeException ex) {
            close();
            throw ex;
        }
    }

    /** The level owns depth and its camera can move through any part of the assembly.
     * Always submit solid geometry to this frame's target, independent of the terminal cache. */
    boolean drawWorld(Resources resources, Frame frame, Matrix4f view, Matrix4f projection, float radius)
            throws IOException {
        return drawWorld(resources, frame, view, projection, radius, null);
    }

    private boolean prepareWorld(HelioliftFramebuffer.Scope scope, Resources resources) throws IOException {
        if (!targets.beginWorld(scope)) return false;
        if (volume == 0) load(resources);
        return true;
    }

    boolean prepareWorld(Resources resources) throws IOException {
        try (var scope = new HelioliftFramebuffer.Scope()) {
            return prepareWorld(scope, resources);
        }
    }

    boolean drawWorld(Resources resources, Frame frame, Matrix4f view, Matrix4f projection, float radius,
                      Runnable foreground) throws IOException {
        if (foreground != null) {
            // Keep RenderSystem calls outside the raw GL scope. The prepared optical FBO
            // retains the level's depth attachment while the deck writes to the level.
            if (!prepareWorld(resources)) return false;
            foreground.run();
        }
        try (var scope = new HelioliftFramebuffer.Scope()) {
            if (foreground != null) targets.bindWorld();
            else if (!prepareWorld(scope, resources)) return false;
            lens.world(view, projection, radius);
            int[] rect = scope.viewport;
            // The original point sprites are calibrated for a 30.158 degree vertical lens.
            int pixels = Math.max(1, Math.round(rect[3] * Math.abs(projection.m11()) / 3.68f));
            drawStar(frame, pixels, false);
            glDisable(GL_DEPTH_TEST);
            glDepthMask(false);
            glDisable(GL_BLEND);
            targets.endWorld();
            glBindVertexArray(triangle);
            glUseProgram(down);
            targets.downsample(step, threshold);
            glUseProgram(compose);
            glUniform2f(delta, 1f / (rect[0] + rect[2]), 1f / (rect[1] + rect[3]));
            glUniform1f(gain, .225f);
            glUniform1f(exposure, frame.view.exposure);
            glUniform1f(contrast, 0);
            glUniform1f(overlay, 0);
            glUniform1f(plate, 0);
            targets.composeWorld(scope, lens);
            return true;
        }
    }

    // A tabletop display shares the level's depth buffer directly. It must never clear the
    // level, draw a sky, or allocate and downsample a full-screen glow target per exhibit.
    void drawMiniature(Resources resources, Frame frame, Matrix4f view, Matrix4f projection, float radius)
            throws IOException {
        drawDisplay(resources, frame, view, projection, radius, true, true);
    }

    void drawDisplay(Resources resources, Frame frame, Matrix4f view, Matrix4f projection, float radius,
                     boolean structure, boolean surface) throws IOException {
        try (var scope = new HelioliftFramebuffer.Scope()) {
            if (volume == 0) load(resources);
            lens.world(view, projection, radius);
            int pixels = Math.max(1, Math.round(scope.viewport[3] * Math.abs(projection.m11()) / 3.68f));
            drawStar(frame, pixels, false, true, structure, surface);
        }
    }

    private void drawStar(Frame frame, int height, boolean reuse) {
        drawStar(frame, height, reuse, false, true, true);
    }

    private void drawStar(Frame frame, int height, boolean reuse, boolean miniature,
                          boolean structure, boolean surface) {
        glBindTexture(GL_TEXTURE_3D, volume);
        if (!frame.overlay) {
            sky.use(lens, frame, height);
            glBindVertexArray(triangle);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        }
        glEnable(GL_DEPTH_TEST);
        // The photosphere closes at 1.061 radii. The narrow transition draws both sides so
        // the world's near clip plane cannot punch a hole when crossing its surface.
        float distance = world ? lens.eye.length() / lens.modelMatrix[0] : Float.POSITIVE_INFINITY;
        boolean inside = distance < 1.055f;
        if (structure && !reuse && !inside) {
            var shell = frame.overlay && frame.view.cut == 0 ? intact : armor;
            shell.surface.use(lens, frame, height);
            glUniform1f(shell.surface.miniature, miniature ? 1 : 0);
            glUniform1f(shell.survey, frame.survey);
            glUniform1f(shell.kind, 0);
            assembly.draw(RIG);
            glUniform1f(shell.kind, 1);
            assembly.draw(SHIELD);
        }
        if (!surface) return;

        if (inside || distance > 1.067f) {
            glEnable(GL_CULL_FACE);
            glCullFace(inside ? GL_FRONT : GL_BACK);
        }
        sun.use(lens, frame, height);
        glUniform1f(sun.miniature, miniature ? 1 : 0);
        if (!world && frame.overlay && !reuse) {
            // Zero out samples where the photosphere hides the far side of the shell. Preserve
            // their depth so both the animated sun and picking use the original MSAA coverage.
            glEnable(GL_BLEND);
            glBlendFunc(GL_ZERO, GL_ZERO);
            assembly.draw(SUN);
            glDisable(GL_BLEND);
            targets.storeShell();
            shellTime = frame.seconds;
        }
        assembly.draw(SUN);
        if (inside) {
            glDisable(GL_CULL_FACE);
            return;
        }

        // The photosphere and all emitters remain live even on a shell cache hit.
        glDepthMask(false);
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_ONE, GL_ONE, GL_ZERO, GL_ONE);
        if (!frame.overlay) {
            stars.use(lens, frame, height);
            assembly.draw(STARS);
        }
        glCullFace(GL_FRONT);
        corona.use(lens, frame, height);
        assembly.draw(CORONA);
        glDisable(GL_CULL_FACE);
        streams.use(lens, frame, height);
        assembly.draw(STREAMS);
        motes.use(lens, frame, height);
        assembly.draw(MOTES);
        beacons.use(lens, frame, height);
        assembly.draw(BEACONS);
    }

    @Override public void close() {
        cached = null;
        cachedBlocks = null;
        picker.close();
        assembly.close();
        targets.close();
        glDeleteTextures(volume);
        glDeleteVertexArrays(triangle);
        volume = triangle = 0;
        programs.forEach(id -> glDeleteProgram(id));
        programs.clear();
    }

    /** Uniforms shared by several stages may be optimised out (-1). Look them up only once per link. */
    private static final class Material {
        final int id, view, projection, model, eye, time, light, power, scale, pixels, cut, channels, focus, miniature;

        Material(int program) throws IOException {
            id = program;
            glUseProgram(id);
            view = require(id, "viewMatrix");
            projection = require(id, "projectionMatrix");
            model = input(id, "modelMatrix");
            eye = input(id, "cameraPosition");
            time = input(id, "uTime");
            light = input(id, "uLight");
            power = input(id, "uPower");
            scale = input(id, "uScale");
            miniature = input(id, "uMiniature");
            pixels = input(id, "uHeight");
            cut = input(id, "uCut");
            channels = input(id, "channels");
            focus = input(id, "focus");
            glUniform1i(input(id, "uField"), 0);
            glUniform1f(input(id, "uStage"), 5);
        }

        void use(HelioliftLens lens, Frame frame, int height) {
            glUseProgram(id);
            glUniformMatrix4fv(view, false, lens.viewMatrix);
            glUniformMatrix4fv(projection, false, lens.projectionMatrix);
            if (model >= 0) glUniformMatrix4fv(model, false, lens.modelMatrix);
            if (eye >= 0) glUniform3f(eye, lens.eye.x, lens.eye.y, lens.eye.z);
            if (time >= 0) glUniform1f(time, frame.seconds);
            var s = frame.spectrum;
            if (light >= 0) glUniform3f(light, s.red, s.green, s.blue);
            if (power >= 0) glUniform1f(power, s.energy);
            if (scale >= 0) glUniform1f(scale, lens.modelMatrix[0]);
            if (pixels >= 0) glUniform1f(pixels, height);
            if (cut >= 0) glUniform1f(cut, frame.view.cut);
            if (channels >= 0) glUniform1i(channels, frame.channels);
            if (focus >= 0) glUniform1i(focus, frame.focus);
        }
    }
}
