// Author: dishanhai
package com.dishanhai.gt_shanhai.client.branding

import com.dishanhai.gt_shanhai.client.astral.AstralBackdrop
import com.dishanhai.gt_shanhai.client.loading.BrandLoading
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralPalette
import com.dishanhai.gt_shanhai.client.renderer.preview.AstralScene
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.personnel.PersonnelScreen
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Brand
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.sh_better_ui.client.gui.scaled.UiKeyframeAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.uge.GuideId
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractButton
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import org.lwjgl.glfw.GLFW
import kotlin.math.hypot
import kotlin.math.roundToInt

class BrandAtlasScreen private constructor() : Screen(brandText("atlas")) {
    private data class View(val branch: Brand, val zoom: Float, val x: Float, val y: Float)
    private data class Drag(val x: Double, val y: Double, val panX: Float, val panY: Float, var moved: Boolean = false)

    private var branch = BrandRegistry.GROUP
    private val trail = ArrayDeque<View>()
    private var selected: Brand? = null
    private var wall = false
    private var zoom = 1f
    private var target = 1f
    private var scale = 1f
    private var panX = 0f
    private var panY = 0f
    private var drag: Drag? = null
    private var expansion: UiKeyframeAnimation? = null
    private var zoomMotion: UiKeyframeAnimation? = null
    private var map = BrandCollection.graph(branch)
    private val nodes = LinkedHashMap<Brand, NodeButton>()
    private var docButton: ArchiveButton? = null
    private var footerY = 0
    private var dense = false
    private val backdrop = AstralBackdrop()

    override fun init() {
        nodes.clear()
        footerY = height - 25
        dense = height < 220 || width < 250 || map.nodes.size > 24
        val labels = listOf("back", if (wall || dense) "atlas.radial" else "atlas.wall",
            "opening.main", "opening.archive")
        val cell = ((width - 12) / labels.size).coerceIn(3, 136)
        val left = (width - cell*labels.size) / 2
        for ((index, key) in labels.withIndex()) {
            val text = if (index == 0) Component.translatable("gui.back") else brandText(key)
            val button = control(text, left + cell*index, footerY, cell-2) {
                when (index) {
                    0 -> onClose()
                    1 -> { wall = !wall; rebuild(selected?.id) }
                    2 -> BrandOpeningScreen.openEpic(false)
                    3 -> BrandOpeningScreen.openEpic(true)
                }
            }
            if (dense && index == 1) button.active = false
        }
        val document = brandText("atlas.details")
        docButton = control(document, width/2-106, footerY-23, 104) { selected?.let(::openDocument) }
        docButton?.visible = selected?.let(::hasDocument) == true
        control(brandText("opening.engineering"), width/2+2, footerY-23, 104) {
            selected?.let(BrandOpeningScreen::engineering)
        }.visible = branch != BrandRegistry.GROUP && selected != null
        for (node in map.nodes) {
            val button = NodeButton(node)
            nodes[node.brand] = addRenderableWidget(button)
        }
        layoutNodes()
    }

    private fun control(label: Component, x: Int, y: Int, w: Int, action: () -> Unit): ArchiveButton =
        addRenderableWidget(ArchiveDesign.button(font, x, y, w, 18, label, action = action).also {
            it.flat = false
            it.reduceMotion = ::reducedMotion
            it.tooltip = Tooltip.create(label)
        })

    private fun layoutNodes() {
        val diameter = diameter()
        val cy = centerY()
        val grid = wall || dense
        val columns = ((width - 16)/62).coerceIn(3, 7)
        val rows = (nodes.size+columns-1)/columns
        val boxWidth = (width - 16)/columns
        val boxHeight = ((footerY-50)/rows.coerceAtLeast(1)).coerceIn(12, 68)
        val wallTop = 28 + ((footerY-52)-rows*boxHeight).coerceAtLeast(0)/2
        for ((index, node) in map.nodes.withIndex()) {
            val button = nodes.getValue(node.brand)
            val side = (node.side*diameter).roundToInt().coerceAtLeast(14)
            if (grid) {
                button.x = 8 + index % columns * boxWidth
                button.y = wallTop + index/columns * boxHeight
                button.width = boxWidth-2
                button.height = boxHeight-1
            } else {
                button.x = (centerX() + node.x*diameter - side*.5f).roundToInt()
                button.y = (cy + node.y*diameter - side*.5f).roundToInt()
                button.width = side
                button.height = side
            }
        }
    }

    private val viewTop = 26
    private val viewBottom get() = footerY - 26
    private fun radial() = !wall && !dense
    private fun inside(x: Double, y: Double) = x >= 8 && x < width - 8 && y >= viewTop && y < viewBottom
    private fun diameter() = minOf(width - 24f, viewBottom - viewTop.toFloat()).coerceAtLeast(42f)*scale
    private fun centerX() = width/2f + panX
    private fun centerY() = (viewTop + viewBottom)/2f + panY
    internal fun brandCenterX() = nodes[branch]?.let { it.x + it.width/2f } ?: width/2f
    internal fun brandCenterY() = nodes[branch]?.let { it.y + it.height/2f } ?: centerY()
    internal fun brandSize() = nodes[branch]?.let { minOf(it.width, it.height).toFloat() } ?: map.core.side * diameter()

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partial: Float) {
        val now = Util.getMillis()
        val reduced = reducedMotion()
        val progress = expansion?.sample(now, reduced) ?: 1f
        scale = zoomMotion?.sample(now, reduced) ?: target
        layoutNodes()
        val sky = when (branch) {
            BrandRegistry.GUIXU, BrandRegistry.HORIZON -> AstralScene.HORIZON
            BrandRegistry.STELLAR, BrandRegistry.STAR_HARVESTER -> AstralScene.HARVESTER
            BrandRegistry.IMAGINATION -> AstralScene.IMAGINARY
            BrandRegistry.OBSERVATORY -> AstralScene.OBSERVATORY
            else -> AstralScene.UNITED
        }
        backdrop.draw(g, width, height, sky, now, reduced, if (radial()) .10f else .48f)
        val heading = if (branch == BrandRegistry.GROUP) title else branch.label()
        val contrast = UiPreferences.configured().highContrast()
        val edge = if (contrast) AstralPalette.CIVILIZATION_SILVER
            else AstralPalette.withOpacity(AstralPalette.CIVILIZATION_SILVER, 0x49)
        ArchiveDesign.box(g, 8, 3, width - 16, 21,
            AstralPalette.withOpacity(AstralPalette.SPACE_ALLOY, if (contrast) 0xff else 0xdc), edge, 3f)
        BrandClient.drawMark(g, BrandRegistry.GROUP, 12f, 5f, 17f, 1f, 1f, BrandClient.Tone.MONO_LIGHT, false)
        ArchiveDesign.label(g, font, heading, 36, 10, width - 50, AstralPalette.PRIMARY_TEXT)
        val hot = nodes.values.firstOrNull { it.isMouseOver(mouseX.toDouble(), mouseY.toDouble()) || it.isFocused }?.node?.brand
            ?: selected
        if (radial()) {
            g.enableScissor(8, viewTop, width - 8, viewBottom)
            StarLifterProfile.begin("BrandAtlas.Radial", true).use {
                try {
                    BrandCollection.draw(g, map, centerX(), centerY(), diameter(), progress, hot)
                } finally {
                    g.disableScissor()
                }
            }
        }
        val hint = hot?.let { brand ->
            if (brand.status == "research") brand.label().copy().append(" · ").append(brandText("atlas.research"))
            else brand.label()
        }
        if (hint != null && docButton?.visible != true) {
            val ink = if (hot == BrandRegistry.GROUP) AstralPalette.IMAGINARY_GOLD else AstralPalette.CIVILIZATION_SILVER
            g.drawCenteredString(font, font.plainSubstrByWidth(hint.string, width-16), width/2, footerY-14, ink)
        }
        super.render(g, mouseX, mouseY, partial)
    }

    private fun select(brand: Brand) {
        if (brand == branch && branch != BrandRegistry.GROUP) {
            val old = branch.id
            val view = trail.removeLast()
            branch = view.branch
            restoreView(view.zoom, view.x, view.y)
            selected = brand
            changeBranch(old)
        } else if (brand != branch && BrandRegistry.subsidiaries(brand).isNotEmpty()) {
            trail.addLast(View(branch, zoom, panX, panY))
            branch = brand
            restoreView(1f, 0f, 0f)
            selected = brand
            changeBranch(brand.id)
        } else if (hasDocument(brand)) {
            selected = brand
            docButton?.visible = true
            openDocument(brand)
        }
    }

    private fun hasDocument(brand: Brand) = brand.document != null || brand == BrandRegistry.OBSERVATORY

    private fun openDocument(brand: Brand) {
        if (brand == BrandRegistry.OBSERVATORY) {
            PersonnelScreen.openPublicObservatory()
        } else if (brand.document != null) {
            StellarEngineeringArchive.openPublic(GuideId("gt_shanhai", brand.document.substringBefore('#')),
                brand.document.substringAfter('#', "").ifEmpty { null })
        }
    }

    private fun changeBranch(focus: String) {
        ArchiveDesign.feedback(ArchiveDesign.Cue.SELECT)
        map = BrandCollection.graph(branch)
        expansion?.close()
        expansion = animate(0f, 1f, 320)
        rebuild(focus)
    }

    private fun rebuild(focus: String?) {
        rebuildWidgets()
        val button = nodes.entries.firstOrNull { it.key.id == focus }?.value ?: nodes[branch]
        if (button != null) setInitialFocus(button)
    }

    private fun pan(x: Float, y: Float) {
        val span = minOf(width - 24f, viewBottom - viewTop.toFloat()).coerceAtLeast(0f) * .38f
        panX = x.coerceIn(-span, span)
        panY = y.coerceIn(-span, span)
        layoutNodes()
    }

    private fun restoreView(zoom: Float, x: Float, y: Float) {
        zoomMotion?.close()
        zoomMotion = null
        this.zoom = zoom
        target = zoom
        scale = zoom
        panX = x
        panY = y
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
        if (!radial() || button != GLFW.GLFW_MOUSE_BUTTON_LEFT || !inside(x, y)) {
            return super.mouseClicked(x, y, button)
        }
        drag = Drag(x, y, panX, panY)
        return true
    }

    override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        val start = drag ?: return super.mouseDragged(x, y, button, dx, dy)
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false
        start.moved = start.moved || hypot(x - start.x, y - start.y) >= 3
        if (start.moved) pan(start.panX + (x - start.x).toFloat(), start.panY + (y - start.y).toFloat())
        return true
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        val start = drag
        if (start == null || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return super.mouseReleased(x, y, button)
        drag = null
        if (!start.moved && hypot(x - start.x, y - start.y) < 3) {
            nodes.values.firstOrNull { it.isMouseOver(x, y) }?.let {
                setFocused(it)
                it.onPress()
            }
        }
        return true
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (!radial() || !inside(x, y)) return super.mouseScrolled(x, y, delta)
        if (drag != null) return true
        zoomBy(delta.toFloat())
        return true
    }

    private fun zoomBy(delta: Float) {
        zoom = (zoom + delta*.1f).coerceIn(.73f, 1.75f)
        setZoom(zoom)
    }

    override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
        if (radial() && (key == GLFW.GLFW_KEY_EQUAL || key == GLFW.GLFW_KEY_MINUS)) {
            if (drag == null) zoomBy(if (key == GLFW.GLFW_KEY_EQUAL) 1f else -1f)
            return true
        }
        if (radial() && key == GLFW.GLFW_KEY_0 && drag == null) {
            pan(0f, 0f)
            zoom = 1f
            setZoom(1f)
            return true
        }
        return super.keyPressed(key, scan, modifiers)
    }

    private fun setZoom(next: Float) {
        target = next
        zoomMotion?.close()
        zoomMotion = animate(scale, target, 165)
    }

    private fun animate(from: Float, to: Float, elapsed: Long) = UiKeyframeAnimation(listOf(
        UiKeyframeAnimation.Keyframe(0, from),
        UiKeyframeAnimation.Keyframe(elapsed, to, UiKeyframeAnimation.Easing.SMOOTHSTEP)
    )).also { it.restart(Util.getMillis()); if (reducedMotion()) it.finish() }

    override fun onClose() {
        drag?.let {
            drag = null
            pan(it.panX, it.panY)
            return
        }
        if (branch != BrandRegistry.GROUP) select(branch)
        else ForgeHooksClient.popGuiLayer(minecraft!!)
    }

    override fun removed() {
        backdrop.close()
        drag = null
        expansion?.close()
        zoomMotion?.close()
        super.removed()
    }

    override fun isPauseScreen() = false
    private fun reducedMotion() = BrandLoading.reducedMotion() || UiPreferences.configured().reducedMotion()

    private inner class NodeButton(val node: BrandCollection.Node) : AbstractButton(0, 0, 16, 16, node.brand.label()) {
        init { tooltip = Tooltip.create(message) }
        override fun onPress() = select(node.brand)
        override fun isMouseOver(x: Double, y: Double) =
            (!radial() || inside(x, y)) && super.isMouseOver(x, y)

        override fun setFocused(focused: Boolean) {
            super.setFocused(focused)
            if (focused && radial() && !inside(x + width/2.0, y + height/2.0)) {
                pan(-node.x * diameter(), -node.y * diameter())
            }
        }

        override fun updateWidgetNarration(output: NarrationElementOutput) = defaultButtonNarrationText(output)
        override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
            isHovered = isMouseOver(mx.toDouble(), my.toDouble())
            if (wall || dense) {
                val icon = minOf(height-2, width-4).coerceAtLeast(1)
                BrandClient.draw(g, node.brand, x + (width-icon)/2f, y + 1f, icon.toFloat())
            }
            if (isHoveredOrFocused) {
                val left = if (radial()) x.coerceAtLeast(8) else x
                val top = if (radial()) y.coerceAtLeast(viewTop) else y
                val right = if (radial()) (x + width).coerceAtMost(this@BrandAtlasScreen.width - 8) else x + width
                val bottom = if (radial()) (y + height).coerceAtMost(viewBottom) else y + height
                if (right > left && bottom > top) g.renderOutline(left, top, right - left, bottom - top, 0xffd5b77b.toInt())
            }
        }
    }

    companion object {
        @JvmStatic fun open() {
            val client = Minecraft.getInstance()
            if (client.screen is BrandAtlasScreen) return
            ForgeHooksClient.pushGuiLayer(client, BrandAtlasScreen())
        }
    }
}
