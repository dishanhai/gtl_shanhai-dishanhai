package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.mojang.blaze3d.pipeline.TextureTarget
import com.mojang.blaze3d.platform.GlStateManager
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.Minecraft
import net.minecraft.client.renderer.ShaderInstance
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RegisterShadersEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL30
import java.io.IOException
import kotlin.math.min

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
internal class ArchiveBackground {
    private val weights = Array(4) { Spring(Spring.STAGGER, if (it == 0) 1f else 0f) }
    private val pointerX = Spring(Spring.SCROLL)
    private val pointerY = Spring(Spring.SCROLL)
    private var previous = 0L
    private var sampleStart = 0L
    private var average = 16.7
    private var auto = ArchiveQuality.HIGH
    private var cache: TextureTarget? = null
    private var cacheShader: ShaderInstance? = null
    private var cacheQuality: ArchiveQuality? = null
    private var cacheTime = -1f
    private val viewport = IntArray(4)

    fun select(page: Int, now: Long) {
        cacheTime = -1f
        weights.forEachIndexed { i, spring -> spring.setTarget(if (i == page) 1f else 0f, now) }
    }

    fun quality(requested: ArchiveQuality, now: Long, pixels: Long): ArchiveQuality {
        if (requested != ArchiveQuality.AUTO) {
            previous = 0
            sampleStart = 0
            return requested
        }
        if (previous == 0L) {
            auto = if (shader == null || pixels > 5_000_000) ArchiveQuality.MEDIUM else ArchiveQuality.HIGH
            sampleStart = now
            average = 16.7
        } else {
            average += (min(100, now - previous) - average) * .045
            if (now - sampleStart > 1800) {
                val level = auto.ordinal
                auto = when {
                    average > 25 && level > 0 -> LEVELS[level - 1]
                    average < 16 && shader != null && level < (if (pixels <= 3_000_000) 3 else 2) ->
                        LEVELS[level + 1]
                    else -> auto
                }
                sampleStart = now
            }
        }
        previous = now
        return auto
    }

    fun draw(g: GuiGraphics, w: Int, h: Int, mx: Int, my: Int, now: Long, quality: ArchiveQuality,
             reduced: Boolean, enabled: Boolean, reveal: Float, clipped: Boolean = false) {
        val active = shader
        if (!enabled || active == null) {
            close()
            g.fillGradient(0, 0, w, h, ArchiveDesign.SPACE, ArchiveDesign.HEADER)
            return
        }
        for (track in weights) if (reduced) track.snap(track.target()) else track.update(now)
        val moving = !reduced && quality.rate > 0
        if (moving) {
            pointerX.setTarget(mx.toFloat() / w - .5f, now)
            pointerY.setTarget(my.toFloat() / h - .5f, now)
        } else {
            pointerX.snap(0f)
            pointerY.snap(0f)
        }
        val time = if (moving) ((now % 240000) * quality.rate / 1000) / quality.rate.toFloat() else 0f
        val transition = reveal < .999f || weights.any { !it.settled() }
        val retain = !clipped && !transition && (!moving || quality != ArchiveQuality.MAX)
        g.flush()
        val old = RenderSystem.getShader()
        val depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST)
        RenderSystem.disableDepthTest()
        try {
            RenderSystem.setShader { active }
            active.safeGetUniform("Scene").set(w.toFloat() / h, time, quality.ordinal.toFloat(), reveal)
            active.safeGetUniform("Pointer").set(pointerX.value(), pointerY.value())
            active.safeGetUniform("Weights").set(weights[0].value(), weights[1].value(), weights[2].value(), weights[3].value())
            if (!retain) {
                if (transition) cacheTime = -1f
                active.safeGetUniform("Mode").set(0)
                quad(g, w, h)
            } else {
                val window = Minecraft.getInstance().window
                val divisor = if (quality == ArchiveQuality.LOW || quality == ArchiveQuality.MEDIUM) 2 else 1
                val fw = (window.width / divisor).coerceIn(1, 3840)
                val fh = (window.height / divisor).coerceIn(1, 2160)
                var frame = cache
                val resize = frame == null || frame.width != fw || frame.height != fh
                if (resize || cacheQuality != quality || cacheTime != time || cacheShader !== active) {
                    val read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)
                    val draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
                    GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport)
                    try {
                        if (resize) {
                            frame?.destroyBuffers()
                            frame = TextureTarget(fw, fh, false, Minecraft.ON_OSX)
                            frame.setFilterMode(GL11.GL_LINEAR)
                            cache = frame
                        }
                        requireNotNull(frame).bindWrite(true)
                        active.safeGetUniform("Mode").set(1)
                        quad(g, w, h)
                        cacheTime = time
                        cacheQuality = quality
                        cacheShader = active
                    } finally {
                        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read)
                        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw)
                        GlStateManager._viewport(viewport[0], viewport[1], viewport[2], viewport[3])
                    }
                }
                active.safeGetUniform("Mode").set(2)
                active.setSampler("ArchiveFrame", requireNotNull(frame).colorTextureId)
                quad(g, w, h)
                active.setSampler("ArchiveFrame", 0)
            }
        } finally {
            RenderSystem.setShader { old }
            if (depth) RenderSystem.enableDepthTest()
        }
    }

    private fun quad(g: GuiGraphics, w: Int, h: Int) {
        val buffer = Tesselator.getInstance().builder
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX)
        val pose = g.pose().last().pose()
        buffer.vertex(pose, 0f, 0f, 0f).uv(0f, 0f).endVertex()
        buffer.vertex(pose, 0f, h.toFloat(), 0f).uv(0f, 1f).endVertex()
        buffer.vertex(pose, w.toFloat(), h.toFloat(), 0f).uv(1f, 1f).endVertex()
        buffer.vertex(pose, w.toFloat(), 0f, 0f).uv(1f, 0f).endVertex()
        BufferUploader.drawWithShader(buffer.end())
    }

    fun close() {
        val frame = cache ?: return
        val read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)
        val draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
        try {
            frame.destroyBuffers()
        } finally {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read)
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw)
        }
        cache = null
        cacheShader = null
    }

    companion object {
        private val LEVELS = ArchiveQuality.values()
        private var shader: ShaderInstance? = null

        @SubscribeEvent
        @JvmStatic
        fun register(event: RegisterShadersEvent) {
            shader = null
            try {
                event.registerShader(ShaderInstance(event.resourceProvider, ResourceLocation(GTDishanhaiMod.MOD_ID,
                    "engineering_archive"), DefaultVertexFormat.POSITION_TEX)) { shader = it }
            } catch (error: IOException) {
                GTDishanhaiMod.LOGGER.warn("Unable to load engineering archive background", error)
            }
        }
    }
}
