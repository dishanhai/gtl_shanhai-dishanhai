package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.github.weisj.jsvg.parser.LoaderContext
import com.github.weisj.jsvg.parser.SVGLoader
import com.github.weisj.jsvg.parser.resources.ResourcePolicy
import com.github.weisj.jsvg.view.ViewBox
import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import org.joml.Matrix4f
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.awt.image.DataBufferInt
import java.io.IOException
import java.util.Optional

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
internal object StellarResearchMaterials {
    private const val TILE = 256
    private const val WIDTH = 5 * TILE
    private val source = ResourceLocation(GTDishanhaiMod.MOD_ID, "textures/gui/star_lifter/research_materials.svg")
    private val atlas = ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter/research_materials")
    var ready = false
        private set

    @JvmStatic
    @SubscribeEvent
    fun register(event: RegisterClientReloadListenersEvent) {
        event.registerReloadListener(object : SimplePreparableReloadListener<Optional<NativeImage>>() {
            override fun prepare(resources: ResourceManager, profiler: ProfilerFiller): Optional<NativeImage> = try {
                Optional.of(resources.open(source).use { input ->
                    val policy = LoaderContext.builder().externalResourcePolicy(ResourcePolicy.DENY_ALL).build()
                    val svg = SVGLoader().load(input, null, policy) ?: throw IOException(source.toString())
                    val image = BufferedImage(WIDTH, TILE, BufferedImage.TYPE_INT_ARGB)
                    val graphics = image.createGraphics()
                    try {
                        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
                        svg.render(null, graphics, ViewBox(0f, 0f, WIDTH.toFloat(), TILE.toFloat()))
                    } finally {
                        graphics.dispose()
                    }
                    val data = (image.raster.dataBuffer as DataBufferInt).data
                    NativeImage(WIDTH, TILE, false).also { pixels ->
                        data.forEachIndexed { index, color ->
                            pixels.setPixelRGBA(index % WIDTH, index / WIDTH,
                                color and 0xff00ff00.toInt() or ((color and 255) shl 16) or ((color ushr 16) and 255))
                        }
                    }
                })
            } catch (error: Exception) {
                GTDishanhaiMod.LOGGER.warn("Unable to load SVG research materials {}", source, error)
                Optional.empty()
            }

            override fun apply(image: Optional<NativeImage>, resources: ResourceManager, profiler: ProfilerFiller) {
                val textures = Minecraft.getInstance().textureManager
                if (ready) textures.release(atlas)
                ready = image.isPresent
                image.ifPresent { pixels ->
                    val texture = DynamicTexture(pixels)
                    texture.setFilter(true, false)
                    textures.register(atlas, texture)
                }
            }
        })
    }

    fun panel(graphics: GuiGraphics, bounds: ResearchArea, glass: Int, bezel: Int) {
        graphics.flush()
        val batch = batch(graphics)
        batch.frame(bounds, 0, glass)
        batch.frame(bounds, 4, bezel)
        graphics.flush()
    }

    fun batch(graphics: GuiGraphics) =
        Batch(graphics.bufferSource().getBuffer(RenderType.text(atlas)), graphics.pose().last().pose())

    fun textureId() = if (ready) Minecraft.getInstance().textureManager.getTexture(atlas).id else 0

    fun nodeTile(node: StellarResearchGraph.Node) = when {
        node.promotes == 14 -> 3
        node.promotes > 0 || node.tech.growth() > 0 -> 2
        else -> 1
    }

    class Batch(private val buffer: VertexConsumer, private val matrix: Matrix4f) {
        fun node(x: Double, y: Double, radius: Double, node: StellarResearchGraph.Node, tint: Int) {
            val padding = radius * 1.04
            quad(x - padding, y - padding, x + padding, y + padding, nodeTile(node), 0, 0, TILE, TILE, tint)
        }

        fun frame(area: ResearchArea, tile: Int, tint: Int) {
            val x = minOf(6.0, area.width * .5)
            val y = minOf(6.0, area.height * .5)
            val columns = doubleArrayOf(area.left, area.left + x, area.right - x, area.right)
            val rows = doubleArrayOf(area.top, area.top + y, area.bottom - y, area.bottom)
            val texels = intArrayOf(0, 48, TILE - 48, TILE)
            for (row in 0..2) for (col in 0..2) {
                quad(columns[col], rows[row], columns[col + 1], rows[row + 1], tile,
                    texels[col], texels[row], texels[col + 1], texels[row + 1], tint)
            }
        }

        private fun quad(left: Double, top: Double, right: Double, bottom: Double, tile: Int,
                         u0: Int, v0: Int, u1: Int, v1: Int, color: Int) {
            val u = (tile * TILE + u0.coerceIn(1, TILE - 1)).toFloat() / WIDTH
            val v = v0.coerceIn(1, TILE - 1).toFloat() / TILE
            val endU = (tile * TILE + u1.coerceIn(1, TILE - 1)).toFloat() / WIDTH
            val endV = v1.coerceIn(1, TILE - 1).toFloat() / TILE
            vertex(left, top, u, v, color)
            vertex(left, bottom, u, endV, color)
            vertex(right, bottom, endU, endV, color)
            vertex(right, top, endU, v, color)
        }

        private fun vertex(x: Double, y: Double, u: Float, v: Float, color: Int) {
            buffer.vertex(matrix, x.toFloat(), y.toFloat(), 0f)
                .color(color ushr 16 and 255, color ushr 8 and 255, color and 255, color ushr 24)
                .uv(u, v).uv2(LightTexture.FULL_BRIGHT).endVertex()
        }
    }
}
