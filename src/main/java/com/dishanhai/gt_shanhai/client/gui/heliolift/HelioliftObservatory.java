package com.dishanhai.gt_shanhai.client.gui.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.ShaderProgramCache;
import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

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
                 int channels, int focus, float survey) {}

    private final HelioliftAssembly assembly = new HelioliftAssembly();
    private final HelioliftFramebuffer targets = new HelioliftFramebuffer();
    private final HelioliftLens lens = new HelioliftLens();
    private final HelioliftBeamPicker picker = new HelioliftBeamPicker();
    private final List<Integer> programs = new ArrayList<>();
    private int volume, triangle;
    private Material sky, armor, sun, stars, corona, streams, motes, beacons;
    private int kind, survey, resolve, down, threshold, step, compose, gain, delta, exposure, contrast;
    private int plate, overlay;
    private Frame cached;
    private int lastWidth, lastHeight;
    private float lastYaw, lastPitch, lastZoom;

    private int link(Resources from, String fields, String name, String... attributes) throws IOException {
        String vertex = from.shader(name + ".vsh");
        String fragment = from.shader(name + ".fsh").replace("#include \"fields.glsl\"", fields);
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
        sky = new Material(link(from, fields, "sky"));
        armor = new Material(link(from, fields, "armor", "position", "detail"));
        kind = require(armor.id, "uKind");
        survey = require(armor.id, "survey");
        sun = new Material(link(from, fields, "sun", "position"));
        stars = new Material(link(from, fields, "stars", "position", "stellar"));
        corona = new Material(link(from, fields, "corona", "position"));
        streams = new Material(link(from, fields, "streams", "position", "tangent0", "path", "spec"));
        motes = new Material(link(from, fields, "motes", "position", "spec", "terminal"));
        beacons = new Material(link(from, fields, "beacons", "position", "info"));
        for (var material : List.of(streams, motes, beacons)) {
            if (material.channels < 0 || material.focus < 0) throw new IOException("Missing beam controls");
        }
        resolve = link(from, fields, "resolve");
        glUseProgram(resolve);
        glUniform1i(require(resolve, "samples"), 0);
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
        try (var input = from.open("observatory.bin.gz")) {
            assembly.load(input);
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
        if (cached == null || !cached.overlay || !desk.inScene(x, y) || camera.getDragging() || mask == 0) {
            picker.clear();
            return -1;
        }
        return picker.hover(lens, desk, camera, count, mask, x, y);
    }

    HelioliftLens draw(Resources resources, int x, int y, int width, int height, HelioliftCamera camera,
                       Frame frame) throws IOException {
        return draw(resources, x, y, width, height, camera, frame, null);
    }

    HelioliftLens draw(Resources resources, int x, int y, int width, int height, HelioliftCamera camera,
                       Frame frame, Runnable blueprint) throws IOException {
        try (var scope = new HelioliftFramebuffer.Scope()) {
            if (volume == 0) load(resources);
            // A stationary, reduced-motion scene retains its resolved light, but the terminal sky
            // and panels underneath can still change. Never cache a survey or a block selection.
            if (blueprint != null || !frame.equals(cached) || width != lastWidth || height != lastHeight ||
                    camera.getYaw() != lastYaw || camera.getPitch() != lastPitch || camera.getZoom() != lastZoom) {
                targets.begin(width, height);
                if (blueprint != null) {
                    glBindVertexArray(scope.vao);
                    glEnable(GL_DEPTH_TEST);
                    glEnable(GL_BLEND);
                    glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
                    blueprint.run();
                } else {
                    lens.update(width, height, frame.view, frame.spectrum, camera);
                    drawStar(frame, height);
                }
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_BLEND);
                glBindVertexArray(triangle);
                glUseProgram(resolve);
                targets.resolve();
                glUseProgram(down);
                targets.downsample(step, threshold);
                lastWidth = width;
                lastHeight = height;
                lastYaw = camera.getYaw();
                lastPitch = camera.getPitch();
                lastZoom = camera.getZoom();
                cached = blueprint == null ? frame : null;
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

    private void drawStar(Frame frame, int height) {
            glBindTexture(GL_TEXTURE_3D, volume);
            if (!frame.overlay) {
                sky.use(lens, frame, height);
                glBindVertexArray(triangle);
                glDrawArrays(GL_TRIANGLES, 0, 3);
            }
            glEnable(GL_DEPTH_TEST);
            armor.use(lens, frame, height);
            glUniform1f(survey, frame.survey);
            glUniform1f(kind, 0);
            assembly.draw(RIG);
            glUniform1f(kind, 1);
            assembly.draw(SHIELD);

            glEnable(GL_CULL_FACE);
            glCullFace(GL_BACK);
            sun.use(lens, frame, height);
            assembly.draw(SUN);

            // All light passes test against the intact shell, trusses and photosphere. They add
            // radiance but cannot overwrite coverage or mask the next emitter.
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
        final int id, view, projection, model, eye, time, light, power, scale, pixels, cut, channels, focus;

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
            glUniformMatrix4fv(model, false, lens.modelMatrix);
            glUniform3f(eye, lens.eye.x, lens.eye.y, lens.eye.z);
            glUniform1f(time, frame.seconds);
            var s = frame.spectrum;
            glUniform3f(light, s.red, s.green, s.blue);
            glUniform1f(power, s.energy);
            glUniform1f(scale, lens.modelMatrix[0]);
            glUniform1f(pixels, height);
            glUniform1f(cut, frame.view.cut);
            glUniform1i(channels, frame.channels);
            glUniform1i(focus, frame.focus);
        }
    }
}
