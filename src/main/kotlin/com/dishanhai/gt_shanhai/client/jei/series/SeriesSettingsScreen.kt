package com.dishanhai.gt_shanhai.client.jei.series

import com.dishanhai.gt_shanhai.config.JeiSeriesConfig
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.locale.Language
import net.minecraftforge.client.settings.KeyModifier
import org.lwjgl.glfw.GLFW
import kotlin.math.min

class SeriesSettingsScreen(private val parent: Screen?, private val series: SeriesRegistry.Definition? = null) :
    Screen(SeriesOverlay.text("settings")) {
    private data class Binding(val key: InputConstants.Key, val modifier: KeyModifier)
    private var bindingPage = series == null
    private var first = 0
    private var listening: SeriesKeys? = null
    private var pending = emptyMap<SeriesKeys, Binding>()
    private var preview = false
    private var feedback = emptyList<Component>()
    private var contentWidth = 0

    override fun init() {
        contentWidth = min(width - 12, 380)
        if (bindingPage) showBindings() else showSeries()
    }

    private fun showSeries() {
        val definition = series ?: return
        val id = definition.id
        val w = min(248, contentWidth)
        val x = (width - w) / 2
        fun option(label: String, state: Boolean, y: Int, change: () -> Unit) {
            button(x, y, w, SeriesOverlay.text(label, SeriesOverlay.text(if (state) "on" else "off"))) {
                change()
                JeiSeriesConfig.save()
                rebuildWidgets()
            }
        }
        option("series_enabled", !JeiSeriesConfig.Override.DISABLED.contains(id), 42) {
            JeiSeriesConfig.Override.DISABLED.set(id, !JeiSeriesConfig.Override.DISABLED.contains(id))
        }
        option("series_theme", !JeiSeriesConfig.Override.UNTHEMED.contains(id), 65) {
            JeiSeriesConfig.Override.UNTHEMED.set(id, !JeiSeriesConfig.Override.UNTHEMED.contains(id))
        }
        option("series_default_open", JeiSeriesConfig.defaultOpen(id), 88) {
            val open = !JeiSeriesConfig.defaultOpen(id)
            JeiSeriesConfig.Override.OPEN.set(id, open)
            JeiSeriesConfig.Override.COLLAPSED.set(id, !open)
        }
        button(x, 111, w, SeriesOverlay.text("restore_aggregation")) {
            SeriesInputEvents.current()?.restoreAggregation()
        }
        button(x, 134, w, SeriesOverlay.text("key_settings")) {
            bindingPage = true
            rebuildWidgets()
        }
        button(x, height - 25, w, Component.translatable("gui.done"), ::onClose)
    }

    private fun showBindings() {
        val x = (width - contentWidth) / 2
        val visible = ((height - 101) / 23).coerceIn(1, SeriesKeys.entries.size)
        first = first.coerceIn(0, (SeriesKeys.entries.size - visible).coerceAtLeast(0))
        val action = min(60, contentWidth / 5)
        val bind = min(106, contentWidth / 3)
        for ((offset, op) in SeriesKeys.entries.drop(first).take(visible).withIndex()) {
            val y = 34 + offset * 23
            button(x + contentWidth - bind - 2 * action - 6, y, bind,
                if (listening == op) SeriesOverlay.text("press_key") else pending[op]?.let(::label) ?: op.label()) {
                listening = op
                preview = false
                pending = emptyMap()
                feedback = emptyList()
                rebuildWidgets()
            }
            button(x + contentWidth - 2 * action - 3, y, action, SeriesOverlay.text("reset_key")) {
                propose(mapOf(op to Binding(InputConstants.UNKNOWN, KeyModifier.NONE)), false)
            }
            button(x + contentWidth - action, y, action, SeriesOverlay.text("clear_key")) {
                propose(mapOf(op to Binding(InputConstants.UNKNOWN, KeyModifier.NONE)), false)
            }
        }
        val cell = (contentWidth - 9) / 4
        val y = height - 49
        button(x, y, cell, SeriesOverlay.text("previous")) { first = (first - visible).coerceAtLeast(0); rebuildWidgets() }
        button(x + cell + 3, y, cell, SeriesOverlay.text("next")) { first += visible; rebuildWidgets() }
        button(x + (cell + 3) * 2, y, cell, SeriesOverlay.text("reset_keys")) {
            propose(SeriesKeys.entries.associateWith { Binding(InputConstants.UNKNOWN, KeyModifier.NONE) }, true)
        }
        button(x + (cell + 3) * 3, y, cell, SeriesOverlay.text("preset")) { propose(preset(), true) }
        if (pending.isNotEmpty()) {
            button(x, height - 25, (contentWidth - 3) / 2, SeriesOverlay.text("apply_keys"), ::applyPending)
            button(x + (contentWidth + 3) / 2, height - 25, (contentWidth - 3) / 2,
                Component.translatable("gui.cancel"), ::cancelPending)
        } else {
            button(x, height - 25, contentWidth, Component.translatable("gui.done"), ::onClose)
        }
    }

    private fun button(x: Int, y: Int, w: Int, message: Component, action: () -> Unit) {
        val caption = if (font.width(message) > w - 6)
            Component.literal(font.plainSubstrByWidth(message.string, (w - 12).coerceAtLeast(1)) + "…") else message
        val widget = Button.builder(caption) { action() }.bounds(x, y, w, 20).build()
        if (caption != message) widget.tooltip = net.minecraft.client.gui.components.Tooltip.create(message)
        addRenderableWidget(widget)
    }

    private fun propose(changes: Map<SeriesKeys, Binding>, showPreview: Boolean) {
        listening = null
        pending = changes
        preview = showPreview
        feedback = changes.flatMap { (op, binding) -> op.conflicts(binding.key, binding.modifier) }.distinct()
        if (feedback.isEmpty() && !showPreview) applyPending() else rebuildWidgets()
    }

    private fun applyPending() {
        pending.forEach { (operation, binding) ->
            operation.mapping.setKeyModifierAndCode(binding.modifier, binding.key)
        }
        net.minecraft.client.KeyMapping.resetMapping()
        minecraft?.options?.save()
        cancelPending()
    }

    private fun cancelPending() {
        pending = emptyMap()
        feedback = emptyList()
        preview = false
        listening = null
        rebuildWidgets()
    }

    private fun preset(): Map<SeriesKeys, Binding> {
        val keys = intArrayOf(GLFW.GLFW_KEY_E, GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE, GLFW.GLFW_KEY_P,
            GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP,
            GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_F)
        return SeriesKeys.entries.mapIndexed { index, op ->
            op to Binding(InputConstants.Type.KEYSYM.getOrCreate(keys[index]), KeyModifier.ALT)
        }.toMap()
    }

    private fun label(binding: Binding): Component =
        if (binding.key == InputConstants.UNKNOWN) SeriesOverlay.text("unbound")
        else binding.modifier.getCombinedName(binding.key, binding.key::getDisplayName)

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        val current = listening
        if (current == null) {
            if (key == GLFW.GLFW_KEY_ESCAPE && pending.isNotEmpty()) { cancelPending(); return true }
            return super.keyPressed(key, scan, modifiers)
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) { cancelPending(); return true }
        if (key in GLFW.GLFW_KEY_LEFT_SHIFT..GLFW.GLFW_KEY_RIGHT_SUPER) return true
        propose(mapOf(current to Binding(InputConstants.getKey(key, scan), KeyModifier.getActiveModifier())), false)
        return true
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        val current = listening ?: return super.mouseClicked(x, y, button)
        propose(mapOf(current to Binding(InputConstants.Type.MOUSE.getOrCreate(button), KeyModifier.getActiveModifier())), false)
        return true
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (!bindingPage || delta == 0.0 || listening != null) return super.mouseScrolled(x, y, delta)
        first += if (delta < 0) 1 else -1
        rebuildWidgets()
        return true
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        renderBackground(g)
        g.drawCenteredString(font, if (bindingPage) SeriesOverlay.text("key_settings") else series!!.title,
            width / 2, 13, 0xffdbe9f8.toInt())
        if (bindingPage) {
            val x = (width - contentWidth) / 2 + 2
            val visible = ((height - 101) / 23).coerceIn(1, SeriesKeys.entries.size)
            for ((offset, op) in SeriesKeys.entries.drop(first).take(visible).withIndex()) {
                val label = Component.translatable(op.mapping.name)
                val w = contentWidth - min(106, contentWidth / 3) - 2 * min(60, contentWidth / 5) - 12
                g.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(label, w.coerceAtLeast(0))),
                    x, 41 + offset * 23, 0xffe7edf7.toInt())
            }
            val summary = if (feedback.isNotEmpty()) feedback.first()
                else if (preview) SeriesOverlay.text("preset_preview") else SeriesOverlay.text("defaults_unbound")
            g.drawString(font, Language.getInstance().getVisualOrder(font.substrByWidth(summary, contentWidth)),
                x, height - 62, 0xffcfdded.toInt())
            if (feedback.isNotEmpty() && my in (height - 65)..(height - 51) && mx in x..(x + contentWidth)) {
                g.renderComponentTooltip(font, feedback, mx, my)
            }
        }
        super.render(g, mx, my, partial)
    }

    override fun onClose() {
        if (bindingPage && series != null) {
            bindingPage = false
            cancelPending()
        } else minecraft?.setScreen(parent)
    }
}
