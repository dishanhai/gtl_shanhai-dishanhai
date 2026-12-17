package com.dishanhai.gt_shanhai.client.renderer;

import org.lwjgl.opengl.GL;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL43C.*;

public final class ShaderProgramCacheGpuProbe {
    private static final Path RESOURCES = Path.of("src/main/resources/assets/gt_shanhai/shaders");
    private static final FileTime MARK = FileTime.fromMillis(1700000000000L);

    private record Shader(String slot, String vertex, String fragment, String compute, String output, String... attributes) {
        int link(Path cache) {
            return ShaderProgramCache.link(cache, slot, vertex, fragment, compute, output, attributes);
        }
    }

    public static void main(String[] args) throws Exception {
        require(glfwInit(), "GLFW initialization failed");
        long window = 0;
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 4);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            window = glfwCreateWindow(64, 64, "GTSH shader program cache probe", 0, 0);
            require(window != 0, "OpenGL context creation failed");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            require(glGetInteger(GL_NUM_PROGRAM_BINARY_FORMATS) > 0, "Driver does not support program binaries");
            Path cache = Files.createTempDirectory("gtsh-gpu-bin-");
            var shaders = new ArrayList<Shader>();
            String path = "loading/star_harvester/";
            String fullscreen = read(path + "fullscreen.vsh");
            String shared = read(path + "shared.glsl");
            for (String name : new String[]{"nebula", "scene", "composite"}) {
                String fragment = read(path + name + ".fsh").replace("#include \"shared.glsl\"", shared)
                        .replace("#moj_import <gt_shanhai:stellar_radiance.glsl>", read("include/stellar_radiance.glsl"));
                shaders.add(new Shader("harvester-" + name, fullscreen, fragment, null, "color"));
            }
            String dir = "loading/millennium_stars/";
            for (String name : new String[]{"editorial", "editorial_vortex", "editorial_aurora", "editorial_tides"}) {
                String code = read(dir + "editorial_common.glsl") + "\n" + read(dir + name + ".glsl");
                shaders.add(new Shader("millennium-" + name, fullscreen,
                        read(dir + "sky.fsh").replace("// @world-sky", code), null, "color"));
            }
            for (String name : new String[]{"post", "whitehole"}) {
                shaders.add(new Shader(name + "-bright", read(name + "/bright_pass.vsh"),
                        read(name + "/bright_pass.fsh"), null, "outBright"));
            }
            for (String name : new String[]{"particle_atlas", "particle_update"})
                shaders.add(new Shader(name, null, null, read("whitehole/" + name + ".comp"), null));
            for (String name : new String[]{"blackhole", "laser"})
                shaders.add(new Shader("containment-" + name, read("core/" + name + ".vsh"),
                        read("core/" + name + ".fsh"), null, null, "Position", "TexCoord0"));

            long first = run(shaders, cache);
            long bytes = 0;
            for (var shader : shaders) {
                Path file = cache.resolve(shader.slot + ".bin");
                require(Files.size(file) > 48, "No binary for " + shader.slot);
                bytes += Files.size(file);
                Files.setLastModifiedTime(file, MARK);
            }
            var uncached = new long[7];
            var cached = new long[7];
            for (int i = 0; i < 7; i++) {
                uncached[i] = run(shaders, null);
                cached[i] = run(shaders, cache);
            }
            for (var shader : shaders)
                require(Files.getLastModifiedTime(cache.resolve(shader.slot + ".bin")).equals(MARK), "Cache missed: " + shader.slot);

            var last = shaders.getLast();
            Path changed = cache.resolve(last.slot + ".bin");
            byte[] corrupt = Files.readAllBytes(changed);
            corrupt[corrupt.length - 1] ^= 1;
            Files.write(changed, corrupt);
            run(java.util.List.of(last), cache);
            require(!Arrays.equals(corrupt, Files.readAllBytes(changed)), "Corrupt cache was not replaced");
            Files.setLastModifiedTime(changed, MARK);
            var newer = new Shader(last.slot, last.vertex + "\n// cache key change\n",
                    last.fragment, null, last.output, last.attributes);
            run(java.util.List.of(newer), cache);
            require(!Files.getLastModifiedTime(changed).equals(MARK), "Source change did not invalidate the cache");

            Arrays.sort(uncached);
            Arrays.sort(cached);
            System.out.printf(Locale.ROOT, "%s / %s%nprograms=%d bytes=%d first_compile_and_write_ms=%.3f source_median_ms=%.3f bin_median_ms=%.3f%n",
                    glGetString(GL_RENDERER), glGetString(GL_VERSION), shaders.size(), bytes,
                    first / 1e6, uncached[3] / 1e6, cached[3] / 1e6);
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private static long run(java.util.List<Shader> shaders, Path cache) {
        long begin = System.nanoTime();
        for (var shader : shaders) {
            int program = shader.link(cache);
            require(glGetProgrami(program, GL_LINK_STATUS) != GL_FALSE, shader.slot + " did not link");
            glDeleteProgram(program);
        }
        require(glGetError() == GL_NO_ERROR, "Unexpected OpenGL error");
        return System.nanoTime() - begin;
    }

    private static String read(String path) throws Exception {
        return Files.readString(RESOURCES.resolve(path));
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }
}

