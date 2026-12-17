package com.dishanhai.gt_shanhai.client.renderer.preview;

import org.lwjgl.opengl.GL;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;

/** Run as a standalone process with LWJGL natives. No world, Forge client or test JVM's GL state is required. */
public final class MillenniumGlassOffscreen {
    private static final Path ROOT = Path.of("src/main/resources/assets/gt_shanhai/shaders");
    private static final int W = 256, H = 144;
    private static final float[] IDENTITY = {1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1};

    private static int program(String name) throws IOException {
        int p = glCreateProgram();
        String coating = Files.readString(ROOT.resolve("include/millennium_glass.glsl"));
        for (String ext : new String[]{"vsh", "fsh"}) {
            int s = glCreateShader(ext.equals("vsh") ? GL_VERTEX_SHADER : GL_FRAGMENT_SHADER);
            glShaderSource(s, Files.readString(ROOT.resolve("core/" + name + "." + ext))
                    .replace("#moj_import <gt_shanhai:millennium_glass.glsl>", coating));
            glCompileShader(s);
            if (glGetShaderi(s, GL_COMPILE_STATUS) == 0) throw new AssertionError(name + ": " + glGetShaderInfoLog(s));
            glAttachShader(p, s);
            glDeleteShader(s);
        }
        glBindAttribLocation(p, 0, "Position");
        glBindAttribLocation(p, 1, "UV0");
        glLinkProgram(p);
        if (glGetProgrami(p, GL_LINK_STATUS) == 0) throw new AssertionError(glGetProgramInfoLog(p));
        if (glGetUniformLocation(p, "Millennium") < 0) throw new AssertionError(name + " missing coating");
        glUseProgram(p);
        glUniformMatrix4fv(glGetUniformLocation(p,"ModelViewMat"), false, IDENTITY);
        glUniformMatrix4fv(glGetUniformLocation(p,"ProjMat"), false, IDENTITY);
        return p;
    }

    private static int[] draw(int p, int layer, int... background) {
        boolean shared = glGetUniformLocation(p, "Mode") >= 0;
        glUseProgram(p);
        glUniform4f(glGetUniformLocation(p, "Millennium"), layer, 1, 1, 1);
        boolean solid = background.length == 1;
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, solid ? 1 : W, solid ? 1 : H, 0,
                GL_RGBA, GL_UNSIGNED_BYTE, background);
        glClearColor(1, 0, 1, 1);
        glClear(GL_COLOR_BUFFER_BIT);
        float top = shared ? 1 : 0, bottom = 1 - top;
        if (shared) {
            glUniform1i(glGetUniformLocation(p,"Mode"), 5);
            glUniform1f(glGetUniformLocation(p,"SceneOpacity"), 1);
            glUniform2f(glGetUniformLocation(p,"OutputSize"), W, H);
            glUniform2f(glGetUniformLocation(p,"PanelSize"), W / 4f, H / 4f);
            glUniform1f(glGetUniformLocation(p,"Corner"), 6);
        } else {
            glUniform4f(glGetUniformLocation(p,"Panel"), W / 4f, H / 4f, 6, layer);
            glUniform4f(glGetUniformLocation(p,"Viewport"), 0, 0, W, H);
            glUniform4f(glGetUniformLocation(p,"Optics"), 2, 1, 0, 0);
            glUniform4f(glGetUniformLocation(p,"Scale"), 4f/W, 4f/H, .5f/W, .5f/H);
            glUniform2f(glGetUniformLocation(p,"Pointer"), -1, -1);
        }
        glBufferData(GL_ARRAY_BUFFER, new float[]{-1,-1,0,0,bottom, 1,-1,0,1,bottom,
                -1,1,0,0,top, 1,1,0,1,top}, GL_STATIC_DRAW);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        int[] result = new int[W * H];
        glReadPixels(0, 0, W, H, GL_RGBA, GL_UNSIGNED_BYTE, result);
        int error = glGetError();
        if (error != GL_NO_ERROR) throw new AssertionError("GL error " + error);
        return result;
    }

    private static int green(int pixel) { return pixel >> 8 & 255; }

    private static void checkTransmission(int program, String path, int layer) {
        // Compare the same pixels so a reflection gradient cannot masquerade as scene detail.
        int[] shadow = draw(program, layer, 0xff080808);
        int[] grey = draw(program, layer, 0xff202020);
        int cast = 0, contrast = 255;
        for (int y = 20; y < H - 20; y += 4) {
            for (int x = 20; x < W - 20; x += 4) {
                int i = y * W + x;
                for (int pixel : new int[]{shadow[i], grey[i]}) {
                    int r = pixel & 255, g = green(pixel), b = pixel >> 16 & 255;
                    cast = Math.max(cast, Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)));
                }
                contrast = Math.min(contrast, green(grey[i]) - green(shadow[i]));
            }
        }
        // Reading panes, floating sheets and zoom controls deliberately attenuate more light.
        int minimum = switch (layer) {
            case 0 -> 18;
            case 3 -> 7;
            case 4 -> 12;
            default -> 15;
        };
        String label = path + " layer " + layer;
        if (cast > 3 || contrast < minimum)
            throw new AssertionError(label + " grey cast " + cast + ", shadow contrast " + contrast);

        // Cyclic permutations of RGB (54, 27, 9). A neutral additive reflection cancels
        // in channel differences, and peak compression should preserve their ratio.
        int[] colours = {0xff091b36, 0xff1b3609, 0xff36091b};
        int[] bands = new int[W * H];
        for (int i = 0; i < bands.length; i++) bands[i] = colours[i % W * 3 / W];
        int[] result = draw(program, layer, bands);
        int chroma = 255;
        for (int band = 0; band < 3; band++) {
            int rgb = result[H / 2 * W + (2 * band + 1) * W / 6];
            int high = rgb >> (8 * band) & 255;
            int mid = rgb >> (8 * ((band + 1) % 3)) & 255;
            int low = rgb >> (8 * ((band + 2) % 3)) & 255;
            chroma = Math.min(chroma, high - low);
            if (high - low < minimum * 3 / 2 || Math.abs((mid - low) - .4 * (high - low)) > 3)
                throw new AssertionError(label + " lost colour on band " + band + ": " + Integer.toHexString(rgb));
        }
        System.out.println(label + " grey cast " + cast + ", shadow contrast " + contrast + ", chroma " + chroma);
    }

    private static void check() throws IOException {
        glBindVertexArray(glGenVertexArrays());
        glBindBuffer(GL_ARRAY_BUFFER, glGenBuffers());
        glVertexAttribPointer(0, 3, GL_FLOAT, false, 20, 0L);
        glVertexAttribPointer(1, 2, GL_FLOAT, false, 20, 12L);
        glEnableVertexAttribArray(0);
        glEnableVertexAttribArray(1);
        glBindTexture(GL_TEXTURE_2D, glGenTextures());
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glDisable(GL_DITHER);
        glViewport(0, 0, W, H);
        int shared = program("stellar_scene_glass"), local = program("millennium_glass");
        int middle = W * (H / 2) + W / 2;
        for (int layer = 0; layer < 5; layer++) {
            int[] night = draw(shared, layer, 0xff181009);
            int[] fallback = draw(local, layer, 0xff181009);
            int[] flare = draw(shared, layer, 0xffffffff);
            for (int i = 0; i < night.length; i++) {
                for (int shift = 0; shift < 24; shift += 8) {
                    if (Math.abs((night[i] >> shift & 255) - (fallback[i] >> shift & 255)) > 2)
                        throw new AssertionError("Different glass at layer " + layer + ", pixel " + i);
                }
            }
            int dark = green(night[middle]), bright = green(flare[middle]);
            if (night[0] != 0xffff00ff || bright <= dark || bright > 86)
                throw new AssertionError("Rounded coverage or contrast: " + layer + ", " + dark + " to " + bright);
            if (green(night[(H - 2) * W + W/4]) < dark + 20)
                throw new AssertionError("Missing highlight on upper edge");
            if (layer == 3 && (night[middle] & 255) > 50) throw new AssertionError("Previous ink visible");
            System.out.println("Layer " + layer + " centre green (night to white): " + dark + " to " + bright);
            checkTransmission(shared, "shared", layer);
            checkTransmission(local, "local", layer);
        }
        int[] sky = new int[W * H];
        Arrays.fill(sky, 0xff181009);
        sky[middle] = 0xff805b50;
        int faint = W * (H / 3) + W / 4, bright = W * (2 * H / 3) + 3 * W / 4;
        sky[faint] = 0xff242424;
        sky[bright] = 0xffffffff;
        // At this scale a one-pixel star contributes little to the filtered levels.
        // Keep these separate from Scene so the shared path must preserve the original ray.
        glActiveTexture(GL_TEXTURE1);
        glBindTexture(GL_TEXTURE_2D, glGenTextures());
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, 1, 1, 0, GL_RGBA, GL_UNSIGNED_BYTE, new int[]{sky[0]});
        glActiveTexture(GL_TEXTURE0);
        glUseProgram(shared);
        glUniform1i(glGetUniformLocation(shared, "Soft"), 1);
        glUniform1i(glGetUniformLocation(shared, "Dense"), 1);
        for (int path : new int[]{shared, local}) {
            int[] star = draw(path, 0, sky);
            int blueDelta = green(star[middle]) - green(star[middle + 1]);
            int faintDelta = green(star[faint]) - green(star[faint + 1]);
            int brightDelta = green(star[bright]) - green(star[bright + 1]);
            System.out.println((path == shared ? "shared" : "local") + " star contrast (blue, faint, bright): "
                    + blueDelta + ", " + faintDelta + ", " + brightDelta);
            if (blueDelta < 16 || faintDelta < 12 || brightDelta < 32)
                throw new AssertionError("The star behind the glass disappeared");
        }
        // The regular scene-present mode must not retain the Millennium coating.
        glUseProgram(shared);
        glUniform1i(glGetUniformLocation(shared, "Mode"), 0);
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        int[] centre = new int[1];
        glReadPixels(W / 2, H / 2, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, centre);
        if (centre[0] != sky[middle] || glGetError() != GL_NO_ERROR) throw new AssertionError("Scene colour leaked");
    }

    public static void main(String[] args) throws IOException {
        if (!glfwInit()) throw new IllegalStateException("GLFW unavailable");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        long window = glfwCreateWindow(W, H, "Millennium glass", 0, 0);
        try {
            if (window == 0) throw new IllegalStateException("GL 3.2 unavailable");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            check();
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
