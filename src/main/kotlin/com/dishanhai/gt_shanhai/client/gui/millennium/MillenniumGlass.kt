package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings
import com.dishanhai.sh_better_ui.client.gui.scaled.RoundedCorners
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.StellarSceneOption
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.WorkbenchEffect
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
    private var shader: ShaderInstance? = null
    private var source: RenderTarget? = null
    private val shared = StellarSceneGlass()
    private var owner: RenderTarget? = null
    private var sharedReady = false
    private var prepared = false
    private var frameStamp = 0L
    private var sharedFailed = false
    private val viewport = IntArray(4)

    @JvmStatic
    fun register(event: RegisterShadersEvent) {
        shared.close()
        sharedFailed = false
        owner = null
        sharedReady = false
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

    fun borrow(target: RenderTarget, bounds: IntArray, stamp: Long) {
        source = target
        owner = target
        frameStamp = stamp
        bounds.copyInto(viewport)
    }

    fun forget(target: RenderTarget) {
        if (source === target) source = null
        if (owner === target) {
            owner = null
            shared.close()
            sharedReady = false
        }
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
    val optical get() = quality > 0 && !reduceTransparency && source != null && (sharedReady || shader != null)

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
    private var density = 100
    private var blur = 0
    private var refraction = false

    fun begin(pointerX: Int = -1, pointerY: Int = -1) {
        source = null
        prepared = false
        sharedReady = false
        val preferences = UiPreferences.configured()
        systemStill = preferences.reducedMotion()
        systemOpaque = preferences.highContrast() || WorkbenchEffect.HIGH_CONTRAST.enabled()
        val detail = quality >= 2 && !reduceTransparency
        density = StellarSceneOption.DENSITY.current()
        blur = if (detail && preferences.backgroundBlur()) StellarSceneOption.BLUR.current() else 0
        refraction = detail && WorkbenchEffect.GLASS_REFRACTION.enabled()
        cursorX = if (detail && !reduceMotion && pointerY >= 0 && WorkbenchEffect.POINTER_REFLECTION.enabled())
            pointerX.toFloat() else -1f
        cursorY = pointerY.toFloat()
    }

    private fun prepare(g: GuiGraphics, target: RenderTarget) {
        prepared = true
        // The shared shader samples the whole viewport. Offset subviews keep the original
        // viewport-aware optics. Both paths use the exact same private pre-UI colour target.
        if (sharedFailed || viewport[0] != 0 || viewport[1] != 0) return
        g.flush()
        RenderTargetBindings().use { state ->
            if (state.drawFramebuffer() == target.frameBufferId || state.drawFramebuffer() != 0 &&
                glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                    GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) == GL_TEXTURE &&
                glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                    GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME) == target.colorTextureId) return
            state.useUnitZero()
            val now = net.minecraft.Util.getMillis()
            shared.appearance(cursorX / g.guiWidth(), cursorY / g.guiHeight(),
                cursorX >= 0, systemOpaque, now)
            sharedReady = shared.borrowScene(g, target, viewport[2], viewport[3], blur, density,
                refraction, M_GOLD, frameStamp, now)
        }
    }

    private fun optical(g: GuiGraphics, box: WorkbenchArea, scene: RenderTarget, pass: ShaderInstance,
                        layer: Int, radius: Float, press: Float, opacity: Float): Boolean {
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
                pass.safeGetUniform("Panel").set(box.width.toFloat(), box.height.toFloat(), radius, layer.toFloat())
                pass.safeGetUniform("Optics").set(quality.toFloat(), 1f, press, 1f - opacity)
                pass.safeGetUniform("Millennium").set(layer.toFloat(), density * .01f, blur * .01f,
                    if (refraction) 1f else 0f)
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
        // Floating sheets must replace the previous labels even on the first frame of their reveal.
        val alpha = if (layer == 3) 1f else opacity.coerceAtMost(1f)
        val face = when (layer) {
            0 -> Material.FROSTED
            2 -> Material.CLEAR
            3 -> Material.MODAL
            else -> Material.DENSE
        }
        val shape = StellarSceneGlass.geometry(box.x, box.y, box.width, box.height, face)
        val radius = shape.radius()
        val press = if (quality == 0 || reduceMotion) 0f else pressure.coerceIn(0f, 1f)
        val scene = source
        if (quality > 0 && !reduceTransparency && scene != null && !sharedFailed) {
            try {
                if (!prepared) prepare(g, scene)
                if (sharedReady && shared.millenniumPanel(g, shape, layer, press, alpha))
                    return shade(g, box, layer, radius, alpha)
            } catch (error: RuntimeException) {
                sharedFailed = true
                sharedReady = false
                shared.close()
                LogUtils.getLogger().warn("Millennium workbench glass unavailable until resource reload", error)
            }
        }
        val pass = shader
        if (quality > 0 && !reduceTransparency && scene != null && pass != null) {
            try {
                if (optical(g, box, scene, pass, layer, radius, press, alpha))
                    return shade(g, box, layer, radius, alpha)
            } catch (error: RuntimeException) {
                fallback(error)
            }
        }
        if (layer == 2) {
            // A selected row is a local accent, not a second layer of dark panel chrome.
            val fill = if (reduceTransparency) 255 else 66 + (36 * press).toInt()
            val rim = if (reduceTransparency) M_TITLE else 0x41ffc479
            box.plate(g, ((fill * alpha).toInt() shl 24) or (if (reduceTransparency) 0x443421 else 0x9a6b42),
                (((rim ushr 24) * alpha).toInt() shl 24) or (rim and 0xffffff))
            return
        }
        // Low, reduced transparency and a missing scene all mean the same thing: solid ink bed
        // with no scene reads, including floating sheets. Only an explicit transition may fade it.
        val opacityByte = (255 * alpha).toInt() shl 24
        val faceColor = when {
            systemOpaque -> 0x090f20
            layer == 0 -> 0x111d32
            else -> 0x0e192c
        }
        RoundedCorners.draw(g, box.x.toFloat(), box.y.toFloat(), box.width.toFloat(), box.height.toFloat(),
            radius, if (systemOpaque) 1f else .65f, opacityByte or (if (systemOpaque) 0xa7cef0 else 0x334966),
            opacityByte or faceColor)
    }

    /** Tint the sampled glass in its own mask. Leave moving lenses and the scene outside the frame clear. */
    private fun shade(g: GuiGraphics, box: WorkbenchArea, layer: Int, radius: Float, alpha: Float) {
        if (layer == 2) return
        val density = when (layer) {
            0 -> 112
            1 -> 164
            3 -> 193
            else -> 145
        }
        val tint = (if (layer == 1) stellarChrome.base else stellarChrome.panel) and 0xffffff
        RoundedCorners.draw(g, box.x.toFloat(), box.y.toFloat(), box.width.toFloat(), box.height.toFloat(),
            radius, 0f, 0, ((density * alpha).toInt() shl 24) or tint)
    }
}
