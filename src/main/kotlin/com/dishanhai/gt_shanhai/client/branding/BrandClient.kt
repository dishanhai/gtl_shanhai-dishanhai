package com.dishanhai.gt_shanhai.client.branding

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.loading.BrandLoading
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Asset
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Brand
import com.mojang.blaze3d.platform.NativeImage
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.BufferBuilder
import com.mojang.blaze3d.vertex.BufferUploader
import com.mojang.blaze3d.vertex.DefaultVertexFormat
import com.mojang.blaze3d.vertex.Tesselator
import com.mojang.blaze3d.vertex.VertexFormat
import net.minecraft.Util
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.client.renderer.texture.DynamicTexture
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.ResourceManagerReloadListener
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import org.joml.Matrix4f
import org.lwjgl.opengl.GL11
import java.awt.image.DataBufferInt
import java.io.InputStream
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** GTSH branding presentation. SVG parsing and coverage generation run off the render thread. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
object BrandClient {
    enum class Tone { DARK_SURFACE, LIGHT_SURFACE, MONO_LIGHT, MONO_DARK, FOUNDING, INDUSTRIAL, FANTASIA }

    private data class Source(val brand: Brand, val asset: Asset) {
        val layered get() = asset == Asset.MARK || asset == Asset.COMPACT || asset == Asset.CEREMONIAL
    }
    private data class Key(val source: Source, val size: Int)
    private data class Prepared(
        val pixels: NativeImage, val cells: List<BrandArtwork.Cell>, val animation: BrandAnimation?
    )
    private data class Atlas(
        val texture: DynamicTexture, val width: Int, val height: Int,
        val cells: List<BrandArtwork.Cell>, val animation: BrandAnimation?
    ) {
        val byteSize get() = width.toLong() * height * 4
        val primary get() = cells.first()
        val hasPrimary = cells.asSequence().drop(1).any { it.ink == null && it.name != BrandArtwork.ACCENT }
        val colors = cells.filter { it.name == BrandArtwork.ACCENT || it.ink != null }
        val tracks = animation?.tracks?.associateBy(BrandAnimation.Track::layer).orEmpty()
    }

    private const val COMPACT_MAX = 48f
    private const val BUDGET = 80L * 1024 * 1024
    private val SWEEP_CORNERS = floatArrayOf(.5f, 0f, 1f, 0f, 1f, 1f, 0f, 1f, 0f, 0f)
    private val cached = LinkedHashMap<Key, Atlas>(16, .75f, true)
    private val pending = HashMap<Key, CompletableFuture<Prepared?>>()
    private val failed = HashSet<Key>()
    private var allocated = 0L
    private var artwork = ConcurrentHashMap<Source, BrandArtwork>()
    private var resources: ResourceManager? = null

    @JvmStatic
    @SubscribeEvent
    fun register(event: RegisterClientReloadListenersEvent) {
        event.registerReloadListener(ResourceManagerReloadListener(::reload))
    }

    private fun reload(manager: ResourceManager) {
        cached.values.forEach { it.texture.close() }
        cached.clear()
        allocated = 0L
        pending.values.forEach { future -> future.thenAccept { it?.pixels?.close() } }
        pending.clear()
        failed.clear()
        artwork = ConcurrentHashMap()
        resources = manager
    }

    @JvmStatic fun draw(g: GuiGraphics, brand: Brand, x: Float, y: Float, side: Float) =
        drawAnimated(g, brand, x, y, side, 1f, 1f)

    @JvmStatic fun drawIdentity(g: GuiGraphics, brand: Brand, x: Int, y: Int, width: Int, progress: Float) {
        if (width < 26) return
        drawAnimated(g, brand, x.toFloat(), y.toFloat(), 16f, progress, 1f)
        val font = net.minecraft.client.Minecraft.getInstance().font
        val label = brand.affiliation()
        val text = if (font.width(label) <= width - 19) label else net.minecraft.network.chat.Component.literal(brand.code)
        g.drawString(font, text, x + 19, y + 4, 0xff000000.toInt() or brand.highlight, false)
    }

    @JvmStatic fun drawAnimated(g: GuiGraphics, brand: Brand, x: Float, y: Float, side: Float,
                                progress: Float, opacity: Float) =
        drawMark(g, brand, x, y, side, progress, opacity, Tone.DARK_SURFACE, false)

    @JvmStatic fun drawMark(g: GuiGraphics, brand: Brand, x: Float, y: Float, side: Float,
                            progress: Float, opacity: Float, tone: Tone, exiting: Boolean) =
        mark(g, brand, x, y, side, progress, opacity, tone, exiting, null)

    @JvmStatic fun drawCeremonial(g: GuiGraphics, x: Float, y: Float, side: Float, tone: Tone, opacity: Float) =
        mark(g, BrandRegistry.GROUP, x, y, side, 1f, opacity, tone, false, Asset.CEREMONIAL)

    @JvmStatic fun prefetch(g: GuiGraphics, brand: Brand, side: Float) {
        val physical = physicalPixels(g, side)
        val asset = if (physical <= COMPACT_MAX) Asset.COMPACT else Asset.MARK
        atlas(Source(brand, asset), BrandArtwork.tier(physical).coerceAtMost(512))
    }

    private fun mark(g: GuiGraphics, brand: Brand, x: Float, y: Float, side: Float,
                     progress: Float, opacity: Float, tone: Tone, exiting: Boolean, edition: Asset?) {
        if (side <= 0f || opacity <= 0f) return
        val physical = physicalPixels(g, side)
        val asset = edition ?: if (physical <= COMPACT_MAX) Asset.COMPACT else Asset.MARK
        val tier = BrandArtwork.tier(physical).coerceAtMost(if (edition == null) 512 else 1024)
        val atlas = atlas(Source(brand, asset), tier) ?: return
        val reduced = BrandLoading.reducedMotion()
        val time = if (reduced) 1f else progress.coerceIn(0f, 1f)
        val animation = requireNotNull(atlas.animation)
        val alpha = if (exiting) opacity * animation.opacity(if (reduced) progress else time, !reduced) else opacity
        if (alpha <= 0f) return
        val base = primary(brand, tone)
        val accent = when (tone) {
            Tone.DARK_SURFACE -> brand.highlight
            Tone.LIGHT_SURFACE -> darken(brand.highlight)
            Tone.FANTASIA -> 0xb8a5d8
            else -> base
        }
        fun ink(cell: BrandArtwork.Cell): Int = cell.ink?.let {
            when (tone) {
                Tone.DARK_SURFACE -> it
                Tone.LIGHT_SURFACE -> darken(it)
                Tone.FANTASIA -> if (cell.name == BrandArtwork.ACCENT) accent else base
                else -> base
            }
        } ?: if (cell.name == BrandArtwork.ACCENT) accent else base
        submit(g, atlas) { buffer, matrix ->
            if (time >= animation.lock) {
                if (atlas.hasPrimary)
                    quad(buffer, matrix, atlas, atlas.primary, x, y, side, side, base, alpha)
                for (cell in atlas.colors) quad(buffer, matrix, atlas, cell, x, y, side, side, ink(cell), alpha)
            } else for (cell in atlas.cells) {
                val track = atlas.tracks[cell.name] ?: continue
                val fraction = track.fraction(time)
                if (fraction <= 0f) continue
                val remaining = 1f - fraction
                val scale = 1 + (track.scale - 1) * remaining
                val originX = x + side * (.5f + track.x * remaining / 1024f - scale * .5f)
                val originY = y + side * (.5f + track.y * remaining / 1024f - scale * .5f)
                quad(buffer, matrix, atlas, cell, originX, originY, side * scale, side * scale,
                    ink(cell), alpha * fraction,
                    track.rotation * remaining, track.reveal, fraction)
            }
        }
    }

    @JvmStatic fun drawSignature(g: GuiGraphics, brand: Brand, asset: Asset, x: Float, y: Float,
                                 width: Float, height: Float, tone: Tone, opacity: Float): Boolean {
        require(asset != Asset.MARK && asset != Asset.COMPACT)
        if (width <= 0 || height <= 0 || opacity <= 0) return false
        val source = Source(brand, asset)
        // The limiting dimension is used after the aspect is known. The initial request also warms that vector.
        val shape = artwork[source]
        val available = if (shape == null) maxOf(width, height) else shape.fitLongSide(width, height)
        val atlas = atlas(source, BrandArtwork.tier(physicalPixels(g, available))) ?: return false
        val cell = atlas.primary
        val scale = minOf(width / cell.width, height / cell.height)
        val w = cell.width * scale
        val h = cell.height * scale
        submit(g, atlas) { buffer, matrix ->
            quad(buffer, matrix, atlas, cell, x + (width - w) / 2, y + (height - h) / 2, w, h,
                primary(brand, tone), opacity)
        }
        return true
    }

    private fun primary(brand: Brand, tone: Tone) = when (tone) {
        Tone.DARK_SURFACE -> brand.ink
        Tone.LIGHT_SURFACE, Tone.MONO_DARK -> BrandRegistry.PALETTE.space.substring(1).toInt(16)
        Tone.MONO_LIGHT -> BrandRegistry.PALETTE.white.substring(1).toInt(16)
        Tone.FOUNDING -> 0xd5b77b
        Tone.INDUSTRIAL -> 0xc4cfda
        Tone.FANTASIA -> 0xe2e9f0
    }

    private fun darken(rgb: Int) = ((rgb shr 16 and 255) * 2 / 5 shl 16) or
        ((rgb shr 8 and 255) * 2 / 5 shl 8) or ((rgb and 255) * 2 / 5)

    private fun physicalPixels(g: GuiGraphics, logical: Float): Float {
        val window = net.minecraft.client.Minecraft.getInstance().window
        val matrix = g.pose().last().pose()
        val scaleX = window.width.toFloat() / g.guiWidth()
        val scaleY = window.height.toFloat() / g.guiHeight()
        return logical * maxOf(hypot(matrix.m00() * scaleX, matrix.m01() * scaleY),
            hypot(matrix.m10() * scaleX, matrix.m11() * scaleY))
    }

    private fun atlas(source: Source, size: Int): Atlas? {
        val key = Key(source, size)
        cached[key]?.let { return it }
        if (key !in failed) {
            val vectors = artwork
            val manager = resources
            val future = pending.getOrPut(key) {
                CompletableFuture.supplyAsync({
                    val shape = vectors.computeIfAbsent(source) { load(manager, it) }
                    prepare(shape.rasterize(size))
                }, Util.backgroundExecutor()).exceptionally { error ->
                    GTDishanhaiMod.LOGGER.warn("Unable to prepare brand {} at {} px", source.brand.id, size, error)
                    null
                }
            }
            if (future.isDone) {
                pending.remove(key)
                val prepared = future.getNow(null)
                if (prepared == null) failed.add(key)
                else {
                    val width = prepared.pixels.width
                    val height = prepared.pixels.height
                    val texture = DynamicTexture(prepared.pixels)
                    texture.setFilter(true, false)
                    val made = Atlas(texture, width, height, prepared.cells, prepared.animation)
                    allocated += made.byteSize
                    cached[key] = made
                    val iterator = cached.entries.iterator()
                    while (allocated > BUDGET && cached.size > 1) {
                        val oldest = iterator.next().value
                        allocated -= oldest.byteSize
                        oldest.texture.close()
                        iterator.remove()
                    }
                    return made
                }
            }
        }
        // Keep the previous density visible while the new native-size atlas is prepared.
        val nearest = cached.keys.filter { it.source.brand == source.brand &&
            (it.source.asset == source.asset || source.layered && it.source.layered) }
            .minByOrNull { abs(size - it.size) }
        return if (key !in failed || nearest != null && nearest.size >= size) nearest?.let(cached::get) else null
    }

    private fun load(manager: ResourceManager?, source: Source): BrandArtwork {
        fun open(id: ResourceLocation): InputStream = manager?.open(id) ?:
            requireNotNull(BrandClient::class.java.getResourceAsStream("/assets/${id.namespace}/${id.path}"))
        return open(source.brand.asset(source.asset)).use { svg ->
            if (!source.layered) BrandArtwork.load(svg, null, false)
            else open(source.brand.animation()).use { BrandArtwork.load(svg, it, true) }
        }
    }

    private fun prepare(raster: BrandArtwork.Raster): Prepared {
        val image = raster.image
        val pixels = NativeImage(image.width, image.height, false)
        try {
            val colors = (image.raster.dataBuffer as DataBufferInt).data
            for (y in 0 until image.height) for (x in 0 until image.width) {
                pixels.setPixelRGBA(x, y, colors[y * image.width + x] or 0xffffff)
            }
            return Prepared(pixels, raster.cells, raster.animation)
        } catch (failure: Throwable) {
            pixels.close()
            throw failure
        }
    }

    private inline fun submit(g: GuiGraphics, atlas: Atlas, draw: (BufferBuilder, Matrix4f) -> Unit) {
        g.flush()
        val previous = RenderSystem.getShader()
        val texture = RenderSystem.getShaderTexture(0)
        val blend = GL11.glIsEnabled(GL11.GL_BLEND)
        RenderSystem.enableBlend()
        RenderSystem.defaultBlendFunc()
        try {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader)
            RenderSystem.setShaderTexture(0, atlas.texture.id)
            val buffer = Tesselator.getInstance().builder
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR)
            draw(buffer, g.pose().last().pose())
            buffer.endOrDiscardIfEmpty()?.let(BufferUploader::drawWithShader)
        } finally {
            RenderSystem.setShaderTexture(0, texture)
            RenderSystem.setShader { previous }
            if (!blend) RenderSystem.disableBlend()
        }
    }

    private fun quad(buffer: BufferBuilder, matrix: Matrix4f, atlas: Atlas, cell: BrandArtwork.Cell,
                     x: Float, y: Float, w: Float, h: Float, rgb: Int, opacity: Float, angle: Float = 0f,
                     reveal: String = "none", fraction: Float = 1f) {
        val half = fraction / 2
        val left = when (reveal) {
            "right" -> 1 - fraction
            "horizontal", "center" -> .5f - half
            else -> 0f
        }
        val top = if (reveal == "vertical" || reveal == "center") .5f - half else 0f
        val right = when (reveal) {
            "left" -> fraction
            "horizontal", "center" -> .5f + half
            else -> 1f
        }
        val bottom = when (reveal) {
            "top" -> fraction
            "vertical", "center" -> .5f + half
            else -> 1f
        }
        val radians = Math.toRadians(angle.toDouble())
        val c = if (angle == 0f) 1f else cos(radians).toFloat()
        val s = if (angle == 0f) 0f else sin(radians).toFloat()
        val alpha = Math.round(opacity.coerceIn(0f, 1f) * 255)
        fun vertex(u: Float, v: Float) {
            val dx = (u - .5f) * w
            val dy = (v - .5f) * h
            buffer.vertex(matrix, x + w / 2 + dx * c - dy * s, y + h / 2 + dx * s + dy * c, 0f)
                .uv((cell.x + u * cell.width) / atlas.width, (cell.y + v * cell.height) / atlas.height)
                .color(rgb shr 16 and 255, rgb shr 8 and 255, rgb and 255, alpha).endVertex()
        }
        if (reveal == "sweep" && fraction < 1f) {
            // The sector travels along the actual orbit mask. No sampled outline or substitute path is stored.
            fun triangle(fromX: Float, fromY: Float, toX: Float, toY: Float) {
                vertex(.5f, .5f)
                vertex(toX, toY)
                vertex(fromX, fromY)
                vertex(fromX, fromY)
            }
            var index = 0
            while (index < 4 && fraction >= .125f + .25f * index) {
                triangle(SWEEP_CORNERS[index * 2], SWEEP_CORNERS[index * 2 + 1],
                    SWEEP_CORNERS[index * 2 + 2], SWEEP_CORNERS[index * 2 + 3])
                index++
            }
            val theta = fraction * Math.PI * 2
            val ux = sin(theta).toFloat()
            val uy = -cos(theta).toFloat()
            val scale = .5f / maxOf(abs(ux), abs(uy))
            triangle(SWEEP_CORNERS[index * 2], SWEEP_CORNERS[index * 2 + 1], .5f + ux * scale, .5f + uy * scale)
            return
        }
        vertex(left, top)
        vertex(left, bottom)
        vertex(right, bottom)
        vertex(right, top)
    }
}
