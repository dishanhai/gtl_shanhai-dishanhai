package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.renderer.RenderTargetBindings
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RegisterShadersEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL33C.*
import java.io.IOException

/** One screen at a time on the render thread. The game owns the shader; the observation pass owns the texture. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
internal object MillenniumGlass {
    private var shader: ShaderInstance? = null
    private var scene = -1
    // Session-only terminal preferences may strengthen, but never override, platform accessibility.
    var quality = 2
        private set
    private var still = false
    private var opaque = false
    private var systemStill = false
    private var systemOpaque = false
    val reduceMotion get() = still || systemStill
    val reduceTransparency get() = opaque || systemOpaque
    val effectiveQuality get() = when {
        shader == null -> 0
        quality == 2 && (scene <= 0 || reduceTransparency) -> 1
        else -> quality
    }

    fun locked(row: Int) = row == 1 && systemOpaque || row == 2 && systemStill

    fun change(row: Int, forward: Boolean) {
        if (locked(row)) return
        when (row) {
            0 -> quality = (quality + if (forward) 2 else 1) % 3
            1 -> opaque = !opaque
            2 -> still = !still
        }
    }

    @JvmStatic @SubscribeEvent
    fun register(event: RegisterShadersEvent) {
        shader = null
        clearScene()
        try {
            val id = requireNotNull(ResourceLocation.tryBuild(GTDishanhaiMod.MOD_ID, "millennium_glass"))
            event.registerShader(ShaderInstance(event.resourceProvider, id, DefaultVertexFormat.POSITION_TEX)) {
                shader = it
            }
        } catch (failure: IOException) {
            GTDishanhaiMod.LOGGER.warn("Millennium glass unavailable; using solid panels", failure)
        }
    }

    fun begin() {
        clearScene()
        val preferences = UiPreferences.configured()
        systemStill = preferences.reducedMotion()
        systemOpaque = preferences.highContrast()
    }

    fun clearScene() {
        if (scene > 0) shader?.setSampler("Scene", -1)
        scene = -1
    }

    /** The viewport describes the actual destination of the presentation blit, not the logical model rectangle. */
    fun scene(textureId: Int, texW: Int, texH: Int, guiW: Int, guiH: Int,
              viewportX: Int, viewportY: Int, viewportW: Int, viewportH: Int) {
        val program = shader ?: return
        if (quality != 2 || reduceTransparency || textureId <= 0 || scene > 0) return
        scene = textureId
        program.setSampler("Scene", textureId)
        program.safeGetUniform("Viewport").set(viewportX.toFloat(), viewportY.toFloat(), viewportW.toFloat(), viewportH.toFloat())
        program.safeGetUniform("Scale").set(1f / guiW, 1f / guiH, 0.5f / texW, 0.5f / texH)
    }

    fun draw(g: GuiGraphics, box: WorkbenchArea, layer: Int, pressure: Float) {
        if (box.width <= 0 || box.height <= 0) return
        val program = shader
        val selected = layer == 2
        if (program == null) {
            box.plate(g, if (selected) 0xff333958.toInt() else M_SURFACE, if (selected) M_ACCENT else M_LINE)
            return
        }
        val tier = effectiveQuality
        val radius = if (selected) 11f else if (box.height < 38 || box.width < 94) 10f else 13f
        val press = if (tier == 0 || reduceMotion) 0f else pressure
        program.safeGetUniform("Panel").set(box.width.toFloat(), box.height.toFloat(), radius, layer.toFloat())
        program.safeGetUniform("Optics").set(tier.toFloat(), if (tier == 2) 1f else 0f, press,
            if (reduceTransparency) 1f else 0f)
        // Flush pending GUI batches before borrowing the immediate uploader. Scissor, stencil,
        // viewport, depth mask and colour mask are inherited, not disabled or recomputed here.
        val depth = glIsEnabled(GL_DEPTH_TEST)
        g.flush()
        val oldShader = RenderSystem.getShader()
        val oldProgram = glGetInteger(GL_CURRENT_PROGRAM)
        val vao = glGetInteger(GL_VERTEX_ARRAY_BINDING)
        val array = glGetInteger(GL_ARRAY_BUFFER_BINDING)
        val blend = glIsEnabled(GL_BLEND)
        val src = glGetInteger(GL_BLEND_SRC_RGB)
        val dst = glGetInteger(GL_BLEND_DST_RGB)
        val srcA = glGetInteger(GL_BLEND_SRC_ALPHA)
        val dstA = glGetInteger(GL_BLEND_DST_ALPHA)
        val eq = glGetInteger(GL_BLEND_EQUATION_RGB)
        val eqA = glGetInteger(GL_BLEND_EQUATION_ALPHA)
        val caps = GL.getCapabilities()
        val sampler = if (caps.OpenGL33 || caps.GL_ARB_sampler_objects) glGetIntegeri(GL_SAMPLER_BINDING, 0) else 0
        RenderTargetBindings().use { bindings ->
            try {
                bindings.useUnitZero()
                if (sampler != 0) glBindSampler(0, 0)
                RenderSystem.disableDepthTest()
                RenderSystem.enableBlend()
                RenderSystem.blendEquation(GL_FUNC_ADD)
                RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
                RenderSystem.setShader { program }
                val matrix = g.pose().last().pose()
                val b = Tesselator.getInstance().builder
                b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX)
                b.vertex(matrix, box.x.toFloat(), box.bottom.toFloat(), 0f).uv(0f, 1f).endVertex()
                b.vertex(matrix, box.right.toFloat(), box.bottom.toFloat(), 0f).uv(1f, 1f).endVertex()
                b.vertex(matrix, box.right.toFloat(), box.y.toFloat(), 0f).uv(1f, 0f).endVertex()
                b.vertex(matrix, box.x.toFloat(), box.y.toFloat(), 0f).uv(0f, 0f).endVertex()
                BufferUploader.drawWithShader(b.end())
            } finally {
                if (sampler != 0) glBindSampler(0, sampler)
                RenderSystem.blendFuncSeparate(src, dst, srcA, dstA)
                glBlendEquationSeparate(eq, eqA)
                if (blend) RenderSystem.enableBlend() else RenderSystem.disableBlend()
                if (depth) RenderSystem.enableDepthTest() else RenderSystem.disableDepthTest()
                RenderSystem.setShader { oldShader }
                BufferUploader.reset()
                GlStateManager._glBindVertexArray(vao)
                GlStateManager._glBindBuffer(GL_ARRAY_BUFFER, array)
                GlStateManager._glUseProgram(oldProgram)
            }
        }
    }
}
