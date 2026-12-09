package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.lwjgl.opengl.GL;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Real-GL checks use a hidden context, opt-in on a render-capable development machine. */
@EnabledIfSystemProperty(named="gt_shanhai.test.terminalGL",matches="true")
class OrbitalTerminalLifecycleGlTest {
    private static long window;

    @BeforeAll static void context() {
        assertTrue(glfwInit(), "GLFW initialization");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        window = glfwCreateWindow(32, 32, "Orbital lifecycle fixture", 0, 0);
        assertNotEquals(0, window, "hidden OpenGL context");
        glfwMakeContextCurrent(window);
        GL.createCapabilities();
        RenderSystem.initRenderThread();
        System.out.println("Terminal GL test: " + glGetString(GL_RENDERER) + " " + glGetString(GL_VERSION));
    }

    @AfterAll static void releaseContext() {
        if (window != 0) {
            glfwMakeContextCurrent(0);
            GL.setCapabilities(null);
            glfwDestroyWindow(window);
        }
        glfwTerminate();
    }

    private static void install(OrbitalTerminalViewport viewport, TextureTarget attachment) throws Exception {
        var field = OrbitalTerminalViewport.class.getDeclaredField("target");
        field.setAccessible(true);
        field.set(viewport, attachment);
    }

    @Test void aRetiredReadAttachmentStaysUnboundAndCallerStateSurvivesFailedResizeScope() {
        var old = new TextureTarget(8, 8, true, false);
        var parent = new TextureTarget(16, 16, true, false);
        var expected = new IllegalStateException("test callback interrupted");
        try {
            RenderSystem.activeTexture(GL_TEXTURE0);
            RenderSystem.bindTexture(old.getColorTextureId());
            RenderSystem.activeTexture(GL_TEXTURE3);
            RenderSystem.bindTexture(parent.getColorTextureId());
            glBindFramebuffer(GL_READ_FRAMEBUFFER, old.frameBufferId);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, parent.frameBufferId);
            assertSame(expected, assertThrows(IllegalStateException.class, () -> {
                try (var bindings = new RenderTargetBindings()) {
                    bindings.useUnitZero();
                    bindings.retiring(old);
                    old.resize(12, 12, false);
                    RenderSystem.activeTexture(GL_TEXTURE1);
                    throw expected;
                }
            }));
            assertEquals(0, glGetInteger(GL_READ_FRAMEBUFFER_BINDING));
            assertEquals(parent.frameBufferId, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
            assertEquals(GL_TEXTURE3, glGetInteger(GL_ACTIVE_TEXTURE));
            assertEquals(parent.getColorTextureId(), glGetInteger(GL_TEXTURE_BINDING_2D));
            RenderSystem.activeTexture(GL_TEXTURE0);
            assertEquals(0, glGetInteger(GL_TEXTURE_BINDING_2D));
            assertEquals(GL_NO_ERROR, glGetError());
        } finally {
            old.destroyBuffers();
            parent.destroyBuffers();
            RenderSystem.activeTexture(GL_TEXTURE0);
        }
    }

    @Test void closingPreviewKeepsDistinctParentReadAndDrawAndTheActiveTexture() throws Exception {
        var preview = new OrbitalTerminalViewport();
        var attachment = new TextureTarget(12, 11, true, false);
        install(preview, attachment);
        var read = new TextureTarget(16, 13, true, false);
        var draw = new TextureTarget(19, 17, true, false);
        int released = attachment.frameBufferId;
        try {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read.frameBufferId);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw.frameBufferId);
            RenderSystem.activeTexture(GL_TEXTURE3);
            RenderSystem.bindTexture(draw.getColorTextureId());
            preview.close();
            assertAll(
                    () -> assertFalse(glIsFramebuffer(released), "retired private surface"),
                    () -> assertEquals(read.frameBufferId, glGetInteger(GL_READ_FRAMEBUFFER_BINDING)),
                    () -> assertEquals(draw.frameBufferId, glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING)),
                    () -> assertEquals(GL_TEXTURE3, glGetInteger(GL_ACTIVE_TEXTURE)),
                    () -> assertEquals(draw.getColorTextureId(), glGetInteger(GL_TEXTURE_BINDING_2D)),
                    () -> assertEquals(GL_NO_ERROR, glGetError()));
        } finally {
            preview.close();
            read.destroyBuffers();
            draw.destroyBuffers();
            RenderSystem.activeTexture(GL_TEXTURE0);
        }
    }
}
