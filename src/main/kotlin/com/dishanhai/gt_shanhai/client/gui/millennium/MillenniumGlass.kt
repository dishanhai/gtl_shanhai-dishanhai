package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.mojang.blaze3d.pipeline.RenderTarget
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import com.mojang.logging.LogUtils
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.client.event.RegisterShadersEvent
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL33C.*
import java.io.IOException

/** Sample only this presentation's colour target. Never capture the GUI or own a second camera. */
internal object MillenniumGlass {
    private val surfaces = StellarSceneGlass()
    private var shader: ShaderInstance? = null
    private var source: RenderTarget? = null
    private val viewport = IntArray(4)

    @JvmStatic
    fun register(event: RegisterShadersEvent) {
        shader = null
        source = null
        try {
            event.registerShader(ShaderInstance(event.resourceProvider,
                ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_glass"), DefaultVertexFormat.POSITION_TEX)) {
                shader = it
            }
        } catch (error: IOException) {
            fallback(error)
        } catch (error: RuntimeException) {
            fallback(error)
        }
    }

    private fun fallback(error: Exception) {
        shader = null
        LogUtils.getLogger().warn("Millennium glass unavailable; using direct panels until resource reload", error)
    }

    fun borrow(target: RenderTarget, bounds: IntArray) {
        source = target
        bounds.copyInto(viewport)
    }

    fun forget(target: RenderTarget) {
        if (source === target) source = null
    }

    // Session-only terminal preferences may strengthen, but never override, platform accessibility.
    var quality = 2
        private set
    private var still = false
    private var opaque = false
    private var systemStill = false
    private var systemOpaque = false
    val reduceMotion get() = still || systemStill
    val reduceTransparency get() = opaque || systemOpaque
    val effectiveQuality get() = quality

    fun locked(row: Int) = row == 1 && systemOpaque || row == 2 && systemStill

    fun change(row: Int, forward: Boolean) {
        if (locked(row)) return
        when (row) {
            0 -> quality = (quality + if (forward) 2 else 1) % 3
            1 -> opaque = !opaque
            2 -> still = !still
        }
    }

    private var cursorX = -1f
    private var cursorY = -1f

    fun begin(pointerX: Int = -1, pointerY: Int = -1) {
        source = null
        val preferences = UiPreferences.configured()
        systemStill = preferences.reducedMotion()
        systemOpaque = preferences.highContrast()
        cursorX = if (reduceMotion || quality < 2 || pointerY < 0) -1f else pointerX.toFloat()
        cursorY = pointerY.toFloat()
    }

    private fun optical(g: GuiGraphics, box: WorkbenchArea, scene: RenderTarget, pass: ShaderInstance,
                        layer: Int, press: Float, opacity: Float): Boolean {
        val texture = scene.colorTextureId
        if (texture <= 0 || scene.frameBufferId < 0 || scene.width <= 0 || scene.height <= 0) return false
        g.flush()
        RenderTargetBindings().use { bindings ->
            // The source is the observation FBO, never a texture attached to the destination.
            if (bindings.drawFramebuffer() == scene.frameBufferId ||
                bindings.drawFramebuffer() != 0 &&
                glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                    GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) == GL_TEXTURE &&
                glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                    GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME) == texture) return false
            val previous = RenderSystem.getShader()
            val program = glGetInteger(GL_CURRENT_PROGRAM)
            val vao = glGetInteger(GL_VERTEX_ARRAY_BINDING)
            val array = glGetInteger(GL_ARRAY_BUFFER_BINDING)
            val depth = glIsEnabled(GL_DEPTH_TEST)
            val blend = glIsEnabled(GL_BLEND)
            val src = glGetInteger(GL_BLEND_SRC_RGB)
            val dst = glGetInteger(GL_BLEND_DST_RGB)
            val srcA = glGetInteger(GL_BLEND_SRC_ALPHA)
            val dstA = glGetInteger(GL_BLEND_DST_ALPHA)
            val eq = glGetInteger(GL_BLEND_EQUATION_RGB)
            val eqA = glGetInteger(GL_BLEND_EQUATION_ALPHA)
            val caps = GL.getCapabilities()
            val sampler = if (caps.OpenGL33 || caps.GL_ARB_sampler_objects) glGetIntegeri(GL_SAMPLER_BINDING, 0) else 0
            bindings.useUnitZero()
            try {
                if (sampler != 0) glBindSampler(0, 0)
                RenderSystem.disableDepthTest()
                RenderSystem.enableBlend()
                RenderSystem.defaultBlendFunc()
                RenderSystem.blendEquation(GL_FUNC_ADD)
                RenderSystem.setShader { pass }
                pass.setSampler("Scene", texture)
                pass.safeGetUniform("Viewport").set(viewport[0].toFloat(), viewport[1].toFloat(),
                    viewport[2].toFloat(), viewport[3].toFloat())
                pass.safeGetUniform("Scale").set(1f / g.guiWidth(), 1f / g.guiHeight(), .5f / scene.width, .5f / scene.height)
                pass.safeGetUniform("Panel").set(box.width.toFloat(), box.height.toFloat(), if (layer == 0) 6f else 5f, layer.toFloat())
                pass.safeGetUniform("Optics").set(quality.toFloat(), 1f, press, 1f - opacity)
                pass.safeGetUniform("Pointer").set(cursorX, cursorY)
                val matrix = g.pose().last().pose()
                val quad = Tesselator.getInstance().builder
                quad.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX)
                quad.vertex(matrix, box.x.toFloat(), box.bottom.toFloat(), 0f).uv(0f, 1f).endVertex()
                quad.vertex(matrix, box.right.toFloat(), box.bottom.toFloat(), 0f).uv(1f, 1f).endVertex()
                quad.vertex(matrix, box.right.toFloat(), box.y.toFloat(), 0f).uv(1f, 0f).endVertex()
                quad.vertex(matrix, box.x.toFloat(), box.y.toFloat(), 0f).uv(0f, 0f).endVertex()
                BufferUploader.drawWithShader(quad.end())
            } finally {
                if (sampler != 0) glBindSampler(0, sampler)
                RenderSystem.setShader { previous }
                if (depth) RenderSystem.enableDepthTest()
                RenderSystem.blendFuncSeparate(src, dst, srcA, dstA)
                glBlendEquationSeparate(eq, eqA)
                if (!blend) RenderSystem.disableBlend()
                BufferUploader.reset()
                GlStateManager._glBindVertexArray(vao)
                GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, array)
                GlStateManager._glUseProgram(program)
            }
        }
        return true
    }

    fun draw(g: GuiGraphics, box: WorkbenchArea, layer: Int, pressure: Float, opacity: Float = 1f) {
        if (box.width <= 0 || box.height <= 0 || opacity <= 0f) return
        val alpha = opacity.coerceAtMost(1f)
        val press = if (quality == 0 || reduceMotion) 0f else pressure.coerceIn(0f, 1f)
        val scene = source
        val pass = shader
        // Layer 3 must clear previously drawn text even at the lowest scene quality.
        if ((quality > 0 || layer == 3) && !reduceTransparency && scene != null && pass != null) {
            try {
                if (optical(g, box, scene, pass, layer, press, alpha)) return
            } catch (error: RuntimeException) {
                fallback(error)
            }
        }
        if (layer == 3) {
            // No usable scene: don't let two sets of labels bleed through one another.
            box.plate(g, ((255 * alpha).toInt() shl 24) or 0x0b1422, M_LINE)
            return
        }
        if (layer == 2) {
            // A selected row is a local accent, not a second layer of dark panel chrome.
            val fill = (if (reduceTransparency) 118 else 47) + (32 * press).toInt()
            val rim = if (reduceTransparency) M_TITLE else 0x9cb9ceff.toInt()
            box.plate(g, ((fill * alpha).toInt() shl 24) or 0x688bce,
                (((rim ushr 24) * alpha).toInt() shl 24) or (rim and 0xffffff))
            return
        }
        val material = when {
            reduceTransparency -> Material.DEEP_SPACE_GLASS
            layer == 1 -> Material.DENSE
            else -> Material.FROSTED
        }
        val shape = StellarSceneGlass.geometry(box.x, box.y, box.width, box.height, material)
        // Direct fallback uses FROSTED (.60) / DENSE (.77) with the same thin film as the shader.
        val strength = if (reduceTransparency) 1f else if (layer == 1) .25f else .092f
        surfaces.panel(g, shape, material, 0f, alpha * strength)
    }
}
