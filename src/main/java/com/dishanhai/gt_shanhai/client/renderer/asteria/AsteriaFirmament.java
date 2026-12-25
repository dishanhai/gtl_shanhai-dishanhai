package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.loading.AsteriaSky;
import com.dishanhai.gt_shanhai.client.renderer.ShaderProgramCache;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.lwjgl.opengl.ARBImaging.GL_BLEND_COLOR;
import static org.lwjgl.opengl.GL32C.*;

/** One colour-only plate for the terminal. No world depth, texture units or Minecraft matrices are borrowed. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AsteriaFirmament {
    private static final String VERTEX = """
            #version 150
            void main() {
                gl_Position = vec4(gl_VertexID == 1 ? 3. : -1., gl_VertexID == 2 ? 3. : -1., 0., 1.);
            }
            """;
    private static final int[] CAPS = { GL_SCISSOR_TEST, GL_FRAMEBUFFER_SRGB, GL_CULL_FACE,
            GL_DEPTH_TEST, GL_STENCIL_TEST, GL_BLEND };
    private static final int[] PROGRAMS = new int[12];
    private static int vao, framebuffer, color, width, height, scene;
    private static float stamp, lastFocusX, lastFocusY;
    private static final Dissolve dissolve = new Dissolve();

    private AsteriaFirmament() {}

    /** Never dissolve from a hidden plate when backgrounds are enabled again. */
    public static void hide() {
        scene = 0;
        dissolve.finish();
    }

    @SubscribeEvent
    public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resources -> release());
    }

    public static void release() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(AsteriaFirmament::release);
            return;
        }
        for (int program : PROGRAMS) if (program > 0) glDeleteProgram(program);
        Arrays.fill(PROGRAMS, 0);
        if (vao != 0) glDeleteVertexArrays(vao);
        if (framebuffer != 0) glDeleteFramebuffers(framebuffer);
        if (color != 0) glDeleteRenderbuffers(color);
        vao = framebuffer = color = width = height = scene = 0;
        dissolve.finish();
    }

    /** Return false to keep the caller's solid background when a plate is unavailable. */
    public static boolean draw(GuiGraphics graphics, int sky, float seconds, boolean reduced) {
        return draw(graphics, sky, seconds, reduced, .20f, .31f);
    }

    public static boolean draw(GuiGraphics graphics, int sky, float seconds, boolean reduced, float focusX, float focusY) {
        if (sky < 1 || sky > PROGRAMS.length || PROGRAMS[sky - 1] < 0) {
            hide();
            return false;
        }
        graphics.flush();
        try (var stack = MemoryStack.stackPush()) {
            int program = PROGRAMS[sky - 1];
            if (program == 0) {
                program = ShaderProgramCache.graphics("asteria-terminal-" + sky, VERTEX,
                        source(sky), "outColor");
                PROGRAMS[sky - 1] = program;
            }
            var viewport = stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            int x = viewport.get(0), y = viewport.get(1), w = viewport.get(2), h = viewport.get(3);
            if (w <= 0 || h <= 0) return false;
            int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
            int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
            int enabled = 0;
            for (int i = 0; i < CAPS.length; i++) if (glIsEnabled(CAPS[i])) enabled |= 1 << i;
            try {
                for (int cap : CAPS) glDisable(cap);
                // A scaled blit into MSAA is illegal. Render directly on a multisampled GUI.
                float time = reduced || !Float.isFinite(seconds) ? 0 : seconds;
                if (glGetInteger(GL_SAMPLE_BUFFERS) != 0) {
                    scene = 0;
                    dissolve.finish();
                    paint(program, w, h, time, focusX, focusY);
                    return true;
                }
                // Retain the V2 plate's pixel budget and 24 Hz refresh independently of UI frame rate.
                double scale = Math.min(1., Math.sqrt(3_280_000. / ((double) w * h)));
                int sw = Math.max(1, (int) Math.round(w * scale)), sh = Math.max(1, (int) Math.round(h * scale));
                long now = net.minecraft.Util.getMillis();
                boolean changed = scene != sky || lastFocusX != focusX || lastFocusY != focusY;
                boolean snap = reduced && dissolve.partial();
                if (width != sw || height != sh || scene == 0 || reduced) dissolve.finish();
                else if (changed) dissolve.begin(now);
                if (width != sw || height != sh || changed || time < stamp || time - stamp >= 1f / 24 ||
                        dissolve.due(now) || snap) {
                    scene = 0;
                    bind(sw, sh);
                    glViewport(0, 0, sw, sh);
                    float amount = dissolve.sample(now);
                    if (amount >= 1f) paint(program, sw, sh, time, focusX, focusY);
                    else if (amount > 0f) blend(stack, amount, program, sw, sh, time, focusX, focusY);
                    lastFocusX = focusX;
                    lastFocusY = focusY;
                    scene = sky;
                    stamp = time;
                    glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
                }
                glBindFramebuffer(GL_READ_FRAMEBUFFER, framebuffer);
                glBlitFramebuffer(0, 0, sw, sh, x, y, x + w, y + h, GL_COLOR_BUFFER_BIT, GL_LINEAR);
                return true;
            } finally {
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
                glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
                glViewport(x, y, w, h);
                for (int i = 0; i < CAPS.length; i++) if ((enabled & (1 << i)) != 0) glEnable(CAPS[i]);
            }
        } catch (IOException | RuntimeException error) {
            scene = 0;
            if (PROGRAMS[sky - 1] > 0) glDeleteProgram(PROGRAMS[sky - 1]);
            PROGRAMS[sky - 1] = -1;
            GTDishanhaiMod.LOGGER.warn("ASTERIA terminal sky {} unavailable", sky, error);
            return false;
        }
    }

    // Keep the previous composite in the colour attachment. Reversing mid-fade
    // starts from exactly the visible pixels and never evaluates a second sky.
    static final class Dissolve {
        private static final long DURATION = 350L;
        private long start, last;
        private float applied = 1f;

        void finish() { applied = 1f; }
        void begin(long now) { start = last = now; applied = 0f; }
        boolean partial() { return applied < 1f; }
        boolean due(long now) {
            return partial() && (now < last || now - last >= 42 || now - start >= DURATION);
        }

        float sample(long now) {
            if (!partial() || now < last || now - start >= DURATION) {
                finish();
                return 1f;
            }
            last = now;
            float t = (now - start) / (float) DURATION;
            float weight = t * t * (3f - 2f * t);
            // old * (1 - applied) * (1 - alpha) = old * (1 - weight)
            float alpha = (weight - applied) / (1f - applied);
            applied = weight;
            return alpha;
        }
    }

    private static void blend(MemoryStack stack, float amount, int program, int w, int h,
                              float time, float focusX, float focusY) {
        var color = stack.mallocFloat(4);
        glGetFloatv(GL_BLEND_COLOR, color);
        int src = glGetInteger(GL_BLEND_SRC_RGB), dst = glGetInteger(GL_BLEND_DST_RGB);
        int srcA = glGetInteger(GL_BLEND_SRC_ALPHA), dstA = glGetInteger(GL_BLEND_DST_ALPHA);
        int rgb = glGetInteger(GL_BLEND_EQUATION_RGB), alpha = glGetInteger(GL_BLEND_EQUATION_ALPHA);
        try {
            glEnable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);
            glBlendColor(0, 0, 0, amount);
            glBlendFuncSeparate(GL_CONSTANT_ALPHA, GL_ONE_MINUS_CONSTANT_ALPHA, GL_ONE, GL_ZERO);
            paint(program, w, h, time, focusX, focusY);
        } finally {
            glBlendFuncSeparate(src, dst, srcA, dstA);
            glBlendEquationSeparate(rgb, alpha);
            glBlendColor(color.get(0), color.get(1), color.get(2), color.get(3));
            glDisable(GL_BLEND);
        }
    }

    private static void bind(int w, int h) {
        if (framebuffer == 0) framebuffer = glGenFramebuffers();
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
        if (width == w && height == h) return;
        if (color == 0) color = glGenRenderbuffers();
        int previous = glGetInteger(GL_RENDERBUFFER_BINDING);
        try {
            glBindRenderbuffer(GL_RENDERBUFFER, color);
            glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA8, w, h);
            glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, color);
            if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
                throw new IllegalStateException("Incomplete ASTERIA sky target");
            }
            width = w;
            height = h;
        } finally {
            glBindRenderbuffer(GL_RENDERBUFFER, previous);
        }
    }

    private static String source(int sky) throws IOException {
        var resources = Minecraft.getInstance().getResourceManager();
        if (sky <= 8) return AsteriaSky.terminal(resources, sky);
        boolean ink = sky <= 10;
        var id = new ResourceLocation(GTDishanhaiMod.MOD_ID, "shaders/include/terminal/" +
                (ink ? "illustration.glsl" : "realism.glsl"));
        try (var input = resources.open(id)) {
            return "#version 150\n" + new String(input.readAllBytes(), StandardCharsets.UTF_8) + """

                    uniform vec2 resolution;
                    uniform vec2 focusPoint;
                    uniform float seconds;
                    out vec4 outColor;
                    void main() {
                        vec2 uv = gl_FragCoord.xy / resolution;
                        outColor = vec4(%s(uv, resolution, mod(seconds, 120.), focusPoint, %d), 1.);
                    }
                    """.formatted(ink ? "illustration" : "observatory", (sky - 9) % 2);
        }
    }

    private static void paint(int program, int w, int h, float time, float focusX, float focusY) {
        int previous = glGetInteger(GL_CURRENT_PROGRAM);
        int array = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        try {
            if (vao == 0) vao = glGenVertexArrays();
            glBindVertexArray(vao);
            glUseProgram(program);
            glUniform2f(glGetUniformLocation(program, "resolution"), w, h);
            glUniform2f(glGetUniformLocation(program, "focusPoint"), focusX, focusY);
            glUniform1f(glGetUniformLocation(program, "seconds"), time);
            glUniform1f(glGetUniformLocation(program, "framing"), 1);
            glDrawArrays(GL_TRIANGLES, 0, 3);
        } finally {
            glUseProgram(previous);
            glBindVertexArray(array);
        }
    }
}

