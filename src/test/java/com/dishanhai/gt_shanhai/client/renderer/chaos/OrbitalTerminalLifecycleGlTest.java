package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalMesh;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.core.BlockPos;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.lwjgl.opengl.GL;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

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

    @Test void archiveAtlasOwnsFourMipLevelsAndRestoresTextureAndUnpackState() {
        int parent=glGenTextures();
        RenderSystem.activeTexture(GL_TEXTURE0);
        RenderSystem.bindTexture(parent);
        RenderSystem.pixelStore(GL_UNPACK_ROW_LENGTH,39);
        RenderSystem.pixelStore(GL_UNPACK_SKIP_PIXELS,2);
        RenderSystem.pixelStore(GL_UNPACK_SKIP_ROWS,1);
        int[] pixels=new int[OrbitalArchiveAtlas.WIDTH*OrbitalArchiveAtlas.heightFor(1)];
        int[] white=new int[256];java.util.Arrays.fill(white,0xffffffff);
        OrbitalArchiveAtlas.copyTile(pixels,0,white);
        int texture=0;
        try{
            texture=new OrbitalArchiveAtlas(OrbitalArchiveAtlas.heightFor(1),pixels).upload();
            assertEquals(parent,glGetInteger(GL_TEXTURE_BINDING_2D));
            assertEquals(39,glGetInteger(GL_UNPACK_ROW_LENGTH));
            assertEquals(2,glGetInteger(GL_UNPACK_SKIP_PIXELS));
            assertEquals(1,glGetInteger(GL_UNPACK_SKIP_ROWS));
            RenderSystem.bindTexture(texture);
            assertEquals(GL_LINEAR_MIPMAP_LINEAR,glGetTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER));
            assertEquals(OrbitalArchiveAtlas.MAX_MIP,glGetTexParameteri(GL_TEXTURE_2D,org.lwjgl.opengl.GL12.GL_TEXTURE_MAX_LEVEL));
            for(int level=0;level<=OrbitalArchiveAtlas.MAX_MIP;level++)
                assertEquals(OrbitalArchiveAtlas.WIDTH>>level,glGetTexLevelParameteri(GL_TEXTURE_2D,level,GL_TEXTURE_WIDTH));
            assertEquals(GL_NO_ERROR,glGetError());
        }finally{
            RenderSystem.pixelStore(GL_UNPACK_ROW_LENGTH,0);
            RenderSystem.pixelStore(GL_UNPACK_SKIP_PIXELS,0);
            RenderSystem.pixelStore(GL_UNPACK_SKIP_ROWS,0);
            if(texture!=0)RenderSystem.deleteTexture(texture);
            RenderSystem.deleteTexture(parent);
        }
    }

    @Test void archiveAndSliceReuseOneNativeStagingAndKeepExactVertexBytes() throws Exception {
        var staging = OrbitalTerminalStructure.class.getDeclaredField("staging");
        staging.setAccessible(true);
        // Includes the byte count from the historical first-open sample and a distinct small slice.
        var whole = ByteBuffer.allocateDirect(4_184_448);
        var slice = ByteBuffer.allocateDirect(128);
        for (int i = 0; i < whole.capacity(); i++) whole.put(i, (byte)(i * 37));
        for (int i = 0; i < slice.capacity(); i++) slice.put(i, (byte)~i);
        var readback = ByteBuffer.allocateDirect(whole.capacity());
        Object firstOwner = null;
        for (int i = 0; i < 16; i++) {
            var expected = i % 2 == 0 ? whole : slice;
            int vbo;
            try (var mesh = OrbitalTerminalStructure.uploadPacked(expected.asReadOnlyBuffer(), i % 2 == 1)) {
                if (i == 0) firstOwner = staging.get(null);
                assertNotNull(firstOwner);
                assertSame(firstOwner, staging.get(null), "all uploads share the bounded render-thread staging owner");
                assertSame(DefaultVertexFormat.POSITION_COLOR, mesh.getFormat());
                assertEquals(0, glGetInteger(GL_VERTEX_ARRAY_BINDING), "submit did not leave its VAO bound");
                mesh.bind();
                try {
                    vbo = glGetVertexAttribi(0, GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING);
                    glBindBuffer(GL_ARRAY_BUFFER, vbo);
                    assertEquals(expected.capacity(), glGetBufferParameteri(GL_ARRAY_BUFFER, GL_BUFFER_SIZE));
                    readback.clear().limit(expected.capacity());
                    glGetBufferSubData(GL_ARRAY_BUFFER, 0, readback);
                    assertTrue(expected.equals(readback), "uploaded data and order must be unchanged");
                } finally {
                    VertexBuffer.unbind();
                }
            }
            assertFalse(glIsBuffer(vbo), "screen-owned VBO was deleted on close");
        }
        assertEquals(GL_NO_ERROR, glGetError());
    }

    @Test void switchingCutKeepsTheDrawnSurfaceAndDiscardsSupersededOrClosedRequests() throws Exception {
        var queue = new ArrayDeque<Runnable>();
        int a = 3 + 7 * (3 + 7 * 3), b = 2 + 7 * (3 + 7 * 3);
        int[] first = {a << 3}, second = {b << 3, (b << 3) | 1}, all = {a << 3, b << 3};
        var cells = new byte[343];
        cells[a] = cells[b] = 1;
        var owners = new short[cells.length];
        owners[b] = 1;
        int[][][] cuts = {{all, first, second},{all, first, second},{all, first, second}};
        var surface = new OrbitalTerminalMesh.Surface(1,7,3,all,cells,owners,
                new String[]{"controller"},new String[]{"alpha","beta"},cuts,2);
        var resident = OrbitalTerminalStructure.class.getDeclaredField("isolated");
        resident.setAccessible(true);
        var filter = OrbitalTerminalStructure.class.getDeclaredField("uploadedFilter");
        filter.setAccessible(true);
        try (var screen = new OrbitalTerminalStructure(false, CompletableFuture.completedFuture(surface),
                CompletableFuture.completedFuture(OrbitalTerminalStructure.packArchive(surface)),queue::addLast)) {
            screen.prepareGeometry();
            assertTrue(screen.ready());
            screen.isolate("alpha",1);
            screen.prepareGeometry();
            assertTrue(screen.switchingGeometry());
            assertFalse(screen.isolated(), "whole archive remains active until a cut is uploaded");
            assertNull(resident.get(screen));
            screen.isolate("beta",2);
            screen.prepareGeometry();
            assertEquals(1,queue.size(), "only one queued pump for latest selection");
            queue.removeFirst().run();
            screen.prepareGeometry();
            assertTrue(screen.isolated());
            assertFalse(screen.switchingGeometry());
            assertEquals(Set.of("beta"),filter.get(screen), "drawn geometry and pick filter switch together");
            assertFalse(screen.pick(.25f,.25f,List.of())); // No selectable anchor, but still traces the surface.
            assertEquals("beta:"+b,screen.hitOwner());
            assertTrue(screen.project(new BlockPos(-1,0,0),new Vector4f()));
            var old = (VertexBuffer)resident.get(screen);
            assertNotNull(old);
            old.bind();
            try {
                glBindBuffer(GL_ARRAY_BUFFER,glGetVertexAttribi(0,GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING));
                assertEquals(second.length * 64,glGetBufferParameteri(GL_ARRAY_BUFFER,GL_BUFFER_SIZE));
            } finally { VertexBuffer.unbind(); }

            screen.isolate("alpha",1);
            screen.prepareGeometry();
            assertSame(old,resident.get(screen), "old cut retained while the new one is pending");
            assertEquals(Set.of("beta"),filter.get(screen));
            assertFalse(screen.pick(.25f,.25f,List.of()));
            assertEquals("-",screen.hitOwner(), "input cannot pick a stale cut while switching");
            assertFalse(screen.project(new BlockPos(-1,0,0),new Vector4f()));
            screen.isolate(null,0);
            screen.prepareGeometry();
            assertFalse(screen.isolated());
            assertFalse(screen.switchingGeometry());
            assertTrue(old.isInvalid(), "superseded cut released when the preloaded full archive returns");

            screen.isolate("alpha",1);
            screen.prepareGeometry();
            screen.close();
            queue.removeFirst().run();
            assertTrue(queue.isEmpty());
            assertFalse(screen.ready());
            assertNull(resident.get(screen), "closed screen never uploads a pending cut");
        }
        assertEquals(GL_NO_ERROR, glGetError());
    }
}
