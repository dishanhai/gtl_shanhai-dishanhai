package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import static org.lwjgl.opengl.GL33C.*;

/** Optional same-frame witness compiled into an instrumented local test JAR only. */
public final class OrbitalDepthTrace {
    private static String requested;
    private static int remaining;
    private static Path frame;

    private OrbitalDepthTrace() {}

    public static void request(String scene) {
        if (scene.matches("compat-depth-(clear|beam|wall|stairs)-(on|off)")) {
            requested = scene;
            remaining = 2;
        }
    }

    static void begin(RenderTarget world) {
        if (remaining == 0) return;
        frame = Path.of("phase3-depth-frames", requested, Integer.toString(3 - remaining));
        remaining--;
        capture(world, "entry");
    }

    static void finish(RenderTarget world) {
        try {
            capture(world, "exit");
        } finally {
            frame = null;
        }
    }

    static void capture(RenderTarget world, String stage) {
        if (frame == null) return;
        int fbo = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int pbo = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int row = glGetInteger(GL_PACK_ROW_LENGTH), align = glGetInteger(GL_PACK_ALIGNMENT);
        int xSkip = glGetInteger(GL_PACK_SKIP_PIXELS), ySkip = glGetInteger(GL_PACK_SKIP_ROWS);
        int width = world.viewWidth, height = world.viewHeight;
        ByteBuffer pixels = MemoryUtil.memAlloc(width * height * 4);
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, world.frameBufferId);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
            glPixelStorei(GL_PACK_ROW_LENGTH, 0);
            glPixelStorei(GL_PACK_ALIGNMENT, 1);
            glPixelStorei(GL_PACK_SKIP_PIXELS, 0);
            glPixelStorei(GL_PACK_SKIP_ROWS, 0);
            Files.createDirectories(frame);
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
            write(frame.resolve(stage + ".rgba"), pixels);
            pixels.clear();
            glReadPixels(0, 0, width, height, GL_DEPTH_COMPONENT, GL_FLOAT, pixels);
            write(frame.resolve(stage + ".depth"), pixels);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } finally {
            MemoryUtil.memFree(pixels);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, fbo);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, pbo);
            glPixelStorei(GL_PACK_ROW_LENGTH, row);
            glPixelStorei(GL_PACK_ALIGNMENT, align);
            glPixelStorei(GL_PACK_SKIP_PIXELS, xSkip);
            glPixelStorei(GL_PACK_SKIP_ROWS, ySkip);
        }
    }

    private static void write(Path file, ByteBuffer buffer) throws IOException {
        try (FileChannel output = FileChannel.open(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            while (buffer.hasRemaining()) output.write(buffer);
        }
    }
}
