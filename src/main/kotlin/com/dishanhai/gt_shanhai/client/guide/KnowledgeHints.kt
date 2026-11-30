package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchInk
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchGraphRenderer.Companion.CIRCLE
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeHintAnchor
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeHintMode
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.scaled.MusicHudLayout
import com.mojang.datafixers.util.Either
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.Rect2i
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.HitResult
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent
import net.minecraftforge.client.event.RenderGuiEvent
import net.minecraftforge.client.event.RenderTooltipEvent
import net.minecraftforge.client.event.ScreenEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.ModList
import kotlin.math.ceil
import kotlin.math.roundToInt

internal object KnowledgeHints {
    private const val INSET = 6
    private const val HEIGHT = 15
    private const val TEXT_LEFT = 17
    private const val MAX_WIDTH = 168
    private const val SURFACE = 0x101a27
    private const val INK = 0xe5edf5
    private const val ACCENT = 0x73d5e8
    private const val JADE_HANDOFF_MS = 120L
    private val client get() = Minecraft.getInstance()
    private val contexts = KnowledgeAccessContextManager
    private val jadeLoaded by lazy { ModList.get().isLoaded("jade") }
    private val occupied = arrayListOf<Bounds>()
    private var jadeDrawn = false
    private var jadeMissingSince: Long? = null
    private var generation = Long.MIN_VALUE
    private var shownSince = 0L
    private var lastFrame = 0L
    private var shownProgress = 0f
    private var ringTarget: KnowledgeAccessContextManager.Active? = null
    private var ringProgress = 0f
    private var ringFrame = 0L

    @JvmStatic @SubscribeEvent fun gatherTooltip(event: RenderTooltipEvent.GatherComponents) {
        val active = contexts.current()?.takeIf { it.screen != null && it.indexes.isNotEmpty() } ?: return
        val binding = KnowledgeAccess.guiKey
        if (binding.isUnbound) return
        if (!contexts.matchesItem(active.target, event.itemStack)) {
            if (!event.itemStack.isEmpty || active.target.type != GuideContextApi.Type.RECIPE_VIEW ||
                event.tooltipElements.firstOrNull()?.left()?.orElse(null)?.string != active.target.name.string) return
        }
        val label = line(active, binding.translatedKeyMessage)
        // Keep the extra line within the tooltip's available height at small GUI sizes.
        if ((event.tooltipElements.size + 1) * (client.font.lineHeight + 2) + 8 >= event.screenHeight) return
        event.tooltipElements.add(Either.left(label))
    }

    @JvmStatic @SubscribeEvent fun screenHint(event: ScreenEvent.Render.Post) {
        val active = contexts.current()?.takeIf { it.screen === event.screen && it.indexes.isNotEmpty() } ?: return
        val binding = KnowledgeAccess.guiKey
        drawHold(event.guiGraphics, active)
        if (binding.isUnbound || active.target.type != GuideContextApi.Type.MACHINE_SCREEN) return
        val label = line(active, binding.translatedKeyMessage)
        val width = minOf(MAX_WIDTH, client.font.width(label) + 10, event.guiGraphics.guiWidth() - INSET * 2)
        if (width <= TEXT_LEFT + INSET) return
        val placement = Bounds(event.guiGraphics.guiWidth() - width - INSET, INSET, width, HEIGHT)
        draw(event.guiGraphics, active, label, placement, 1f)
    }

    @JvmStatic @SubscribeEvent fun beginFrame(event: RenderGuiEvent.Pre) {
        occupied.clear()
        jadeDrawn = false
    }

    @JvmStatic @SubscribeEvent fun bossBar(event: CustomizeGuiOverlayEvent.BossEventProgress) {
        occupied.add(Bounds(event.x, event.y - 9, 182, 15))
    }

    // Jade renders at NORMAL and reports its occupied rectangle in its after-render callback.
    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST) fun worldHint(event: RenderGuiEvent.Post) {
        if (!client.options.hideGui && !client.options.renderDebug) contexts.current()
            ?.takeIf { it.screen == null && it.indexes.isNotEmpty() && Config.knowledgeWorldEnabled() }
            ?.let { drawHold(event.guiGraphics, it) }
        val active = if (jadeDrawn || client.options.hideGui || client.options.renderDebug) null else worldTarget()
        if (active == null) {
            jadeMissingSince = null
            return
        }
        if (jadeLoaded && prefersJade()) {
            // Jade may skip a row while its tick and the rendered crosshair change targets.
            val now = Util.getMillis()
            val missingSince = jadeMissingSince ?: now.also { jadeMissingSince = it }
            if (now - missingSince < JADE_HANDOFF_MS) return
        } else {
            jadeMissingSince = null
        }
        val label = worldLabel(active)
        val g = event.guiGraphics
        val scale = Config.knowledgeHintScale() / 100f
        val zoomedHeight = ceil(HEIGHT * scale).toInt()
        val zoomedWidth = ceil((client.font.width(label) + TEXT_LEFT + 4) * scale).toInt().coerceAtMost(MAX_WIDTH)
        val w = g.guiWidth()
        val h = g.guiHeight()
        if (w < zoomedWidth + INSET * 2 || h < zoomedHeight + INSET * 2) return
        // Reserve the vanilla HUD elements that have stable GUI-space bounds.
        occupied.add(Bounds(w / 2 - 126, (h - 56).coerceAtLeast(0), 252, 56))
        occupied.add(Bounds(w / 2 - 35, h / 2 - 25, 70, 50))
        if (client.player?.activeEffects?.isNotEmpty() == true) occupied.add(Bounds((w - 132).coerceAtLeast(0), 0, 132, 56))
        val chat = client.gui.chat
        if (chat.recentChat.isNotEmpty()) occupied.add(Bounds(0, (h - chat.height - 40).coerceAtLeast(0), chat.width + 8, chat.height))
        GuideContextApi.hudRegions(w, h, occupied)
        val right = anchored(w, h, zoomedWidth, zoomedHeight, 1.0, 1.0)
        val left = anchored(w, h, zoomedWidth, zoomedHeight, 0.0, 1.0)
        val upper = anchored(w, h, zoomedWidth, zoomedHeight, 1.0, .27)
        val preferred = when (Config.knowledgeHintAnchor()) {
            KnowledgeHintAnchor.BOTTOM_RIGHT -> right
            KnowledgeHintAnchor.BOTTOM_LEFT -> left
            KnowledgeHintAnchor.TOP_SIDE -> upper
            KnowledgeHintAnchor.CUSTOM -> anchored(w, h, zoomedWidth, zoomedHeight,
                Config.knowledgeHintX() / 100.0, Config.knowledgeHintY() / 100.0)
        }
        val candidates = listOf(preferred, right, left, upper,
            anchored(w, h, zoomedWidth, zoomedHeight, 0.0, .27),
            anchored(w, h, zoomedWidth, zoomedHeight, 1.0, .63),
            anchored(w, h, zoomedWidth, zoomedHeight, 0.0, .63))
        val placement = candidates.firstOrNull { candidate -> occupied.none { overlaps(candidate, it) } } ?: return
        draw(g, active, label, placement, scale)
    }

    private fun drawHold(g: GuiGraphics, active: KnowledgeAccessContextManager.Active) {
        if (ArchiveDesign.reduced() || Config.knowledgeHintMode() == KnowledgeHintMode.HIDDEN ||
            Config.nexusOpening() == Config.NexusOpening.OFF) return
        val source = KnowledgeAccess.source(active) ?: return
        val progress = KnowledgeAccess.progress(active)
        val now = ArchiveDesign.now()
        ringProgress = if (ringTarget !== active || now - ringFrame > 135 || progress >= ringProgress) progress
            else (ringProgress - (now - ringFrame) / ArchiveDesign.motionDuration(125f)).coerceAtLeast(progress)
        ringTarget = active
        ringFrame = now
        if (ringProgress <= 0f) return
        val x = (source.u * g.guiWidth()).toInt()
        val y = (source.v * g.guiHeight()).toInt()
        val ink = ResearchInk(g)
        ink.outline(CIRCLE, x.toDouble(), y.toDouble(), 7.0 + 2 * ringProgress,
            ArchiveDesign.alpha(ArchiveDesign.CYAN, .24f + .58f * ringProgress), .9, trim = ringProgress.toDouble())
    }

    @JvmStatic fun jadeLine(hit: HitResult): Component? {
        if (!prefersJade() || !contexts.matchesAim(hit)) return null
        val active = worldTarget(refreshAim = true) ?: return null
        return line(active, KnowledgeAccess.worldKey.translatedKeyMessage, minimal())
    }

    @JvmStatic fun jadeRendered(rect: Rect2i, hasEntry: Boolean) {
        occupied.add(Bounds(rect.x, rect.y, rect.width, rect.height))
        if (hasEntry) jadeDrawn = true
    }

    private fun prefersJade() = Config.knowledgeJade() && Config.knowledgeHintAnchor() != KnowledgeHintAnchor.CUSTOM

    private fun worldTarget(refreshAim: Boolean = false): KnowledgeAccessContextManager.Active? {
        if (!Config.knowledgeWorldEnabled() || KnowledgeAccess.worldKey.isUnbound) return null
        val mode = Config.knowledgeHintMode()
        if (mode == KnowledgeHintMode.HIDDEN) return null
        val current = contexts.current()?.takeIf { it.screen == null && contexts.matchesWorld(it.target) }
        // Collecting Jade's tooltip can precede UKN's END tick. Refresh only a missing or stale world snapshot.
        val active = current ?: (if (refreshAim && client.screen == null) contexts.resolveCurrent() else null)
            ?: return null
        if (active.indexes.isEmpty() || mode == KnowledgeHintMode.HOLD_ONLY && KnowledgeAccess.progress(active) <= 0f) return null
        return active
    }

    private fun minimal() = Config.knowledgeHintMode() == KnowledgeHintMode.MINIMAL

    private fun worldLabel(active: KnowledgeAccessContextManager.Active): Component =
        label(active, KnowledgeAccess.worldKey.translatedKeyMessage, minimal())

    private fun label(active: KnowledgeAccessContextManager.Active, binding: Component, minimal: Boolean): Component = when {
        minimal -> KnowledgeAccess.text("hint.key", binding)
        Config.knowledgeCount() -> KnowledgeAccess.text("hint.count", binding, active.indexes.size)
        else -> KnowledgeAccess.text("hint.access", binding)
    }

    private fun line(active: KnowledgeAccessContextManager.Active, binding: Component, minimal: Boolean = false): Component {
        val progress = KnowledgeAccess.progress(active)
        val icon = if (progress > 0f) listOf("◇", "◔", "◑", "◕", "◆")[(progress * 4).toInt()] else "◇"
        return Component.literal("$icon ").append(label(active, binding, minimal)).withStyle { it.withColor(ACCENT) }
    }

    private fun anchored(w: Int, h: Int, width: Int, height: Int, x: Double, y: Double): Bounds {
        val box = MusicHudLayout.anchored(w - INSET * 2, h - INSET * 2, width, height, x, y)
        return Bounds(box.x + INSET, box.y + INSET, width, height)
    }

    private fun overlaps(a: Bounds, b: Bounds) = a.x < b.right() && a.right() > b.x && a.y < b.bottom() && a.bottom() > b.y

    private fun draw(g: GuiGraphics, active: KnowledgeAccessContextManager.Active, label: Component, box: Bounds, scale: Float) {
        val now = Util.getMillis()
        val reduced = ArchiveDesign.reduced()
        val actual = KnowledgeAccess.progress(active)
        if (generation != active.generation) {
            if (now - lastFrame > 150) shownSince = now
            generation = active.generation
            shownProgress = actual
        }
        val elapsed = (now - lastFrame).coerceIn(0L, 100L)
        lastFrame = now
        shownProgress = if (reduced || actual >= shownProgress) actual
            else (shownProgress - elapsed / ArchiveDesign.motionDuration(130f)).coerceAtLeast(actual)
        val alpha = if (reduced) 1f else ((now - shownSince) / ArchiveDesign.motionDuration(110f)).coerceIn(.35f, 1f)
        val w = (box.width / scale).toInt()
        if (w <= TEXT_LEFT + 4) return
        val color = ((alpha * Config.knowledgeOpacity() * 2.55f).roundToInt() shl 24) or SURFACE
        g.pose().pushPose()
        try {
            g.pose().translate(box.x.toFloat(), box.y.toFloat(), 0f)
            g.pose().scale(scale, scale, 1f)
            g.fill(0, 0, w, HEIGHT, color)
            BrandClient.draw(g, BrandRegistry.GROUP, 3f, 2f, 11f)
            val font = client.font
            val shaped = Language.getInstance().getVisualOrder(font.substrByWidth(label, w - TEXT_LEFT - 4))
            g.drawString(font, shaped, TEXT_LEFT, 4, 0xff000000.toInt() or INK, false)
            if (shownProgress > 0f) g.fill(0, HEIGHT - 1, (shownProgress * w).roundToInt(), HEIGHT, 0xff000000.toInt() or ACCENT)
        } finally {
            g.pose().popPose()
        }
    }
}
