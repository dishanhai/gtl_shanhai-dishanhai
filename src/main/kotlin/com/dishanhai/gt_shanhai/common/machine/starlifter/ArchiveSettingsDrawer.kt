package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.gt_shanhai.client.guide.KnowledgeTypography
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveEffect
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ArchiveQuality
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeLayout
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeMotion
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeWidth
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiSlider
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW
import java.util.Locale
import kotlin.math.roundToInt
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D

/** The Forge GUI layer owns focus while the archive underneath applies live changes. */
internal class ArchiveSettingsDrawer(
    private val selectLayout: (KnowledgeLayout) -> Unit,
    private val refreshArchive: () -> Unit,
    private val openKeys: () -> Unit,
    private val fullscreen: () -> Boolean
) : Screen(D.ui("settings")) {
    private val reveal = motion().layeredMotion(280, 220)
    private var closing = false
    private var query = ""
    private lateinit var pane: ArchivePane
    private lateinit var search: UiTextField
    private lateinit var close: ArchiveButton
    private var span = 0
    private var left = 0
    private var progress = 0f

    override fun init() {
        font = KnowledgeTypography.font
        span = (width - 12).coerceIn(40, 316)
        pane = ArchivePane(font, title, { D.CYAN }, flat = true)
        search = D.field(font, 0, 31, span - 20, 18, text("search")).also {
            it.value = query
            it.setOnChange { value -> query = value; refreshRows(false); pane.jump(0.0) }
        }
        close = D.button(font, 0, 7, 20, 19, Component.translatable("gui.back"), "ukn_close", ::onClose)
        addRenderableWidget(pane)
        addRenderableWidget(search)
        addRenderableWidget(close)
        setInitialFocus(search)
        advance()
        refreshRows(false)
    }

    private fun advance() {
        val now = D.now()
        val reduced = D.reduced()
        reveal.setShown(!closing, now, reduced)
        progress = reveal.tick(now, Config.knowledgeMotionSpeed() / 100.0, reduced)
        left = width - ((span + 7) * progress).roundToInt()
        search.x = left + 10
        close.x = left + span - 26
        pane.place(left + 2, 55, span - 4, height - 63)
    }

    private fun refreshRows(keepAnchor: Boolean) {
        val w = pane.contentWidth - 7
        val rows = mutableListOf<ArchivePane.Block>()
        var pendingHeading: String? = null
        var group = ""
        fun group(key: String) { group = key; pendingHeading = key }
        fun row(id: String, label: Component, value: Component?, selected: Boolean, build: (Int) -> List<ArchivePane.Action>) {
            if (query.isNotBlank() && listOf(label.string, value?.string.orEmpty(), text(group).string)
                    .none { it.contains(query.trim(), ignoreCase = true) }) return
            pendingHeading?.let { key ->
                rows += ArchivePane.Block("group:$key", 22, emptyList()) { g, x, y, _, _, _ ->
                    D.label(g, font, text(key), x, y + 6, w, D.CYAN)
                    g.fill(x, y + 19, x + w, y + 20, D.LINE)
                }
                pendingHeading = null
            }
            val labelWidth = if (value == null) w else w * 3 / 5
            val lines = font.split(label, (labelWidth - 10).coerceAtLeast(1))
            val h = maxOf(22, lines.size * 10 + 8)
            val actions = build(h)
            rows += ArchivePane.Block(id, h + 2, actions) { g, x, y, mx, my, now ->
                for (action in actions) pane.hover(action, g, x, y, mx, my, now, selected = selected,
                    drawLabel = action.id != id, flatChrome = true)
                lines.forEachIndexed { i, line ->
                    g.drawString(font, line, x + 5, y + 4 + i * 10, if (selected) D.CYAN else D.TEXT, false)
                }
                if (value != null) D.label(g, font, value, x + labelWidth, y + (h - 8) / 2,
                    (w - labelWidth - if (actions.size == 2) 40 else 4).coerceAtLeast(1), D.MUTED)
                g.fill(x, y + h, x + w, y + h + 1, D.alpha(D.LINE, .52f))
            }
        }
        fun choice(id: String, label: Component, value: Component? = null, selected: Boolean = false,
                   run: () -> Unit) = row(id, label, value, selected) { h ->
            val name = if (value == null) label else label.copy().append(" · ").append(value)
            listOf(ArchivePane.Action(id, name, 0, 0, w, h) { run(); Config.SPEC.save(); refreshRows(true) }.also {
                it.tooltip = value != null
            })
        }
        fun number(id: String, value: Int, low: Int, high: Int, step: Int, unit: String,
                   apply: (Int) -> Unit) {
            val label = text(id)
            choice(id, label, Component.literal("$value$unit")) {
                ForgeHooksClient.pushGuiLayer(minecraft, SliderScreen(label, value, low, high, step, unit, apply) {
                    refreshRows(true)
                })
            }
        }
        fun effect(key: String, effect: ArchiveEffect) =
            choice(key, text(key), text(if (effect.enabled()) "on" else "off"), effect.enabled()) { effect.toggle() }
        group("workspace")
        for (layout in KnowledgeLayout.entries.filter { it != KnowledgeLayout.FULLSCREEN }) {
            val key = layout.name.lowercase(Locale.ROOT)
            choice("layout:$key", Component.translatable("gt_shanhai.ukn.layout.$key"),
                selected = Config.knowledgeLayout() == layout) { selectLayout(layout) }
        }
        choice("fullscreen", Component.translatable("gt_shanhai.ukn.graph.fullscreen"),
            text(if (fullscreen()) "on" else "off"), fullscreen()) { selectLayout(KnowledgeLayout.FULLSCREEN) }
        group("typography")
        val widthMode = Config.knowledgeWidth()
        choice("width", text("width"), Component.translatable("gt_shanhai.ukn.width.${widthMode.name.lowercase(Locale.ROOT)}")) {
            Config.setKnowledgeWidth(KnowledgeWidth.entries[(widthMode.ordinal + 1) % KnowledgeWidth.entries.size])
            refreshArchive()
        }
        number("scale", Config.knowledgeUiScale(), 100, 150, 10, "%") { Config.setKnowledgeUiScale(it); refreshArchive() }
        number("type", Config.knowledgeTextScale(), 85, 160, 5, "%") { Config.setKnowledgeTextScale(it); refreshArchive() }
        number("zoom", Config.knowledgeReadingZoom(), Config.MIN_READING_ZOOM, Config.MAX_READING_ZOOM, 10, "%") {
            Config.setKnowledgeReadingZoom(it); refreshArchive()
        }
        number("line_spacing", Config.knowledgeLineSpacing(), 0, 12, 1, "") {
            Config.setKnowledgeLineSpacing(it); refreshArchive()
        }
        number("paragraph_spacing", Config.knowledgeParagraphSpacing(), 3, 24, 1, "") {
            Config.setKnowledgeParagraphSpacing(it); refreshArchive()
        }
        group("rendering")
        choice("quality", text("quality"), D.ui("quality." + ArchiveQuality.current().name.lowercase(Locale.ROOT))) {
            ArchiveQuality.current().cycle()
        }
        effect("shader", ArchiveEffect.SHADER)
        group("animation")
        val motion = Config.knowledgeMotion()
        choice("motion", text("motion"), text("motion." + motion.name.lowercase(Locale.ROOT))) {
            if (ArchiveEffect.REDUCED.enabled()) ArchiveEffect.REDUCED.toggle()
            Config.setKnowledgeMotion(KnowledgeMotion.entries[(motion.ordinal + 1) % KnowledgeMotion.entries.size])
        }
        number("speed", Config.knowledgeMotionSpeed(), 0, 200, 25, "%", Config::setKnowledgeMotionSpeed)
        effect("startup", ArchiveEffect.STARTUP)
        val opening = Config.nexusOpening()
        choice("nexus_opening", text("nexus_opening"), text("nexus_opening." + opening.name.lowercase(Locale.ROOT))) {
            Config.setNexusOpening(Config.NexusOpening.entries[(opening.ordinal + 1) % Config.NexusOpening.entries.size])
        }
        number("nexus_vector", Config.nexusVector(), 0, 100, 10, "%", Config::setNexusVector)
        number("nexus_blur", Config.nexusBlur(), 0, 100, 5, "%", Config::setNexusBlur)
        effect("page_motion", ArchiveEffect.PAGE)
        effect("model_motion", ArchiveEffect.MODEL)
        effect("vector_motion", ArchiveEffect.VECTOR)
        effect("environment_motion", ArchiveEffect.ENVIRONMENT)
        group("input")
        effect("sound", ArchiveEffect.SOUND)
        number("nexus_volume", Config.nexusVolume(), 0, 100, 5, "%", Config::setNexusVolume)
        choice("keys", Component.translatable("gt_shanhai.ukn.navigation.keybinds"), run = openKeys)
        number("hold", Config.knowledgeHold(), 150, 2000, 50, " ms", Config::setKnowledgeHold)
        choice("reset", text("reset")) {
            Config.setKnowledgeWidth(KnowledgeWidth.AUTO)
            Config.setKnowledgeUiScale(100)
            Config.setKnowledgeTextScale(100)
            Config.setKnowledgeReadingZoom(Config.DEFAULT_READING_ZOOM)
            Config.setKnowledgeMotion(KnowledgeMotion.BALANCED)
            Config.setKnowledgeMotionSpeed(100)
            Config.setNexusOpening(Config.NexusOpening.AUTO)
            Config.setNexusVector(100)
            Config.setNexusBlur(25)
            Config.setNexusVolume(45)
            if (ArchiveEffect.REDUCED.enabled()) ArchiveEffect.REDUCED.toggle()
            if (!ArchiveEffect.SHADER.enabled()) ArchiveEffect.SHADER.toggle()
            if (!ArchiveEffect.STARTUP.enabled()) ArchiveEffect.STARTUP.toggle()
            for (effect in listOf(ArchiveEffect.PAGE, ArchiveEffect.MODEL, ArchiveEffect.VECTOR,
                ArchiveEffect.ENVIRONMENT, ArchiveEffect.SOUND)) if (!effect.enabled()) effect.toggle()
            ArchiveQuality.set(ArchiveQuality.AUTO)
            Config.setKnowledgeHold(450)
            if (Config.knowledgeLayout() == KnowledgeLayout.STANDARD) refreshArchive()
            else selectLayout(KnowledgeLayout.STANDARD)
        }
        pane.replace(rows, keepAnchor)
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        advance()
        g.fill(0, 0, width, height, D.alpha(0x99060c15.toInt(), progress))
        g.enableScissor(0, 0, width, height)
        try {
            D.box(g, left, 4, span, height - 8, D.HEADER, D.LINE, 6f)
            D.label(g, font, title, left + 11, 13, span - 42, D.TEXT, 1.15f)
            if (closing) super.render(g, -1, -1, partial) else super.render(g, mx, my, partial)
        } finally {
            g.disableScissor()
        }
        if (!closing) pane.hoverLabel(mx, my)?.let {
            g.renderTooltip(font, font.split(it, minOf(span - 12, 230)), mx, my)
        }
    }

    override fun tick() {
        if (closing) {
            reveal.tick(D.now(), Config.knowledgeMotionSpeed() / 100.0, D.reduced())
            if (reveal.settled()) ForgeHooksClient.popGuiLayer(minecraft)
        }
    }

    override fun mouseClicked(mx: Double, my: Double, button: Int): Boolean {
        if (!closing) {
            if (mx < left || mx >= left + span) onClose() else super.mouseClicked(mx, my, button)
        }
        return true
    }

    override fun mouseReleased(mx: Double, my: Double, button: Int): Boolean {
        isDragging = false
        return closing || focused?.mouseReleased(mx, my, button) == true
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int) = closing || super.keyPressed(key, scan, modifiers)
    override fun charTyped(value: Char, modifiers: Int) = closing || super.charTyped(value, modifiers)
    override fun isPauseScreen() = false
    override fun removed() = reveal.close()
    override fun onClose() {
        if (closing) return
        closing = true
        advance()
        if (D.reduced()) ForgeHooksClient.popGuiLayer(minecraft)
    }

    private fun text(key: String) = Component.translatable("gt_shanhai.ukn.drawer.$key")

    private class SliderScreen(title: Component, private var value: Int, private val low: Int,
                               private val high: Int, private val step: Int, private val unit: String,
                               private val preview: (Int) -> Unit, private val refresh: () -> Unit) : Screen(title) {
        private lateinit var slider: UiSlider
        private var panelWidth = 0
        private var left = 0
        private var top = 0

        override fun init() {
            font = KnowledgeTypography.font
            if (::slider.isInitialized) slider.cancelEdit()
            panelWidth = minOf(292, width - 24)
            left = (width - panelWidth) / 2
            top = (height - 98) / 2
            slider = UiSlider(Bounds(left + 12, top + 34, panelWidth - 24, 22),
                low, high, step, value, UiPreferences.configured(),
                { next -> title.copy().append("  $next$unit") },
                { next -> preview(next) })
            slider.setOnCommit({ next ->
                value = next
                Config.SPEC.save()
            }, { prior -> preview(prior) })
            addRenderableWidget(slider)
            addRenderableWidget(D.button(font, left + panelWidth - 90, top + 66, 78, 20,
                Component.translatable("gui.done"), action = ::onClose))
            setInitialFocus(slider)
        }

        override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
            g.fill(0, 0, width, height, 0x88080e19.toInt())
            D.box(g, left - 4, top + 4, panelWidth + 8, 98, 0x94000000.toInt(), radius = 10f)
            D.box(g, left, top, panelWidth, 98, D.HEADER, D.LINE, 8f)
            D.label(g, font, title, left + 12, top + 13, panelWidth - 24, D.TEXT, 1.12f)
            super.render(g, mx, my, partial)
        }

        override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
            if (key == GLFW.GLFW_KEY_ESCAPE && slider.isEditing) {
                slider.cancelEdit()
                return true
            }
            return super.keyPressed(key, scan, modifiers)
        }

        override fun onClose() {
            slider.cancelEdit()
            ForgeHooksClient.popGuiLayer(minecraft)
            refresh()
        }

        override fun removed() { slider.cancelEdit() }
        override fun isPauseScreen() = false
    }
}
