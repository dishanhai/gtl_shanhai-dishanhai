package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.TypeStyle
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchVectors
import com.gregtechceu.gtceu.api.gui.GuiTextures
import com.lowdragmc.lowdraglib.gui.texture.GuiTextureGroup
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture
import com.lowdragmc.lowdraglib.gui.util.ClickData
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget
import com.lowdragmc.lowdraglib.gui.widget.PhantomSlotWidget
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW
import java.util.function.Consumer
import java.util.function.Supplier

object GuixuWidgetSkin {
    private val nativeMaterials by lazy {
        mapOf(GuiTextures.BACKGROUND.imageLocation to Type.TITANIUM,
            GuiTextures.BACKGROUND_INVERSE.imageLocation to Type.SMOKED_CRYSTAL,
            GuiTextures.DISPLAY.imageLocation to Type.TELEMETRY,
            GuiTextures.BUTTON.imageLocation to Type.CONTROL,
            GuiTextures.VANILLA_BUTTON.imageLocation to Type.CONTROL)
    }

    @JvmStatic fun apply(widget: Widget) {
        when {
            widget is SlotWidget && widget !is PhantomSlotWidget -> {
                if (widget.backgroundTexture !is SlotFace) widget.setBackground(SlotFace(widget))
                widget.setDrawHoverOverlay(false)
                widget.setHoverTexture(IGuiTexture.EMPTY)
            }
            else -> {
                val background = widget.backgroundTexture
                val themed = replace(background)
                if (themed != null && themed !== background) {
                    widget.setBackground(themed)
                    if (widget is ButtonWidget) replace(background, true)?.let { widget.setHoverTexture(it) }
                }
                if (widget is ImageWidget) {
                    val image = replace(widget.image)
                    if (image != null && image !== widget.image) widget.setImage(image)
                }
            }
        }
        if (widget is DraggableScrollableWidgetGroup) widget.setYBarStyle(GuixuMaterials.texture(Type.RECESSED_SLOT),
            GuixuMaterials.texture(Type.CONTROL))
        if (widget is WidgetGroup) widget.widgets.forEach(::apply)
    }

    private fun replace(texture: IGuiTexture?, hover: Boolean = false): IGuiTexture? = when (texture) {
        is ResourceTexture -> nativeMaterials[texture.imageLocation]?.let {
            GuixuMaterials.texture(if (hover && it == Type.CONTROL) Type.ACTIVE_CONTROL else it)
        } ?: texture
        is GuiTextureGroup -> {
            val themed = texture.textures.map { replace(it, hover) ?: it }
            if (themed.indices.any { themed[it] !== texture.textures[it] }) GuiTextureGroup(*themed.toTypedArray()) else texture
        }
        else -> texture
    }

    private class SlotFace(private val widget: SlotWidget) : IGuiTexture {
        override fun draw(g: GuiGraphics, mx: Int, my: Int, x: Float, y: Float, w: Int, h: Int) {
            StarLifterProfile.begin("GuixuTerminal.SlotSkin", false).use { drawFace(g, mx, my, x.toInt(), y.toInt(), w, h) }
        }

        private fun drawFace(g: GuiGraphics, mx: Int, my: Int, px: Int, py: Int, w: Int, h: Int) {
            val hover = widget.isEnabled && GuixuMaterials.contains(Type.RECESSED_SLOT, px, py, w, h, mx.toDouble(), my.toDouble())
            val menu = Minecraft.getInstance().player?.containerMenu
            val carried = menu?.carried
            val handler = widget.handler
            val canPlace = if ((hover || !widget.isPlayerContainer) && widget.isEnabled &&
                handler != null && carried != null && !carried.isEmpty) handler.mayPlace(carried) else null
            val edge = when (canPlace) {
                true -> GuixuMaterials.CYAN
                false -> if (hover) GuixuMaterials.ALERT else Type.RECESSED_SLOT.edge
                null -> Type.RECESSED_SLOT.edge
            }
            GuixuMaterials.draw(g, Type.RECESSED_SLOT, px, py, w, h, if (hover) .62f else 0f,
                down = hover && Minecraft.getInstance().mouseHandler.isLeftPressed, edge = edge)
        }
    }

    /** Uses LDLib's ButtonWidget transport for server-owned actions. */
    class Control(x: Int, y: Int, w: Int, h: Int, private val label: Supplier<Component>,
                  private val glyph: String?, private val material: Type, private val selected: Supplier<Boolean>,
                  action: Consumer<ClickData>) : ButtonWidget(x, y, w, h, IGuiTexture.EMPTY, action) {
        private val response = GuixuMaterials.Response()
        private var held = false

        init { setHoverTooltips(label.get()) }

        override fun isMouseOverElement(x: Double, y: Double): Boolean = isVisible && isActive &&
            GuixuMaterials.contains(material, positionX, positionY, sizeWidth, sizeHeight, x, y)

        override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
            if (button != 0 || !isMouseOverElement(x, y)) return false
            held = true
            setFocus(true)
            return true
        }

        override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
            if (button != 0 || !held) return false
            held = false
            if (isMouseOverElement(x, y)) {
                super.mouseClicked(x, y, button)
                setHoverTooltips(label.get())
            }
            return true
        }

        override fun keyPressed(key: Int, scan: Int, modifiers: Int): Boolean {
            if (!isFocus || !isActive || !isVisible || key != GLFW.GLFW_KEY_ENTER && key != GLFW.GLFW_KEY_SPACE) return false
            val activated = super.mouseClicked(positionX + sizeWidth / 2.0, positionY + sizeHeight / 2.0, 0)
            if (activated) setHoverTooltips(label.get())
            return activated
        }

        override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
            val hover = isMouseOverElement(mx.toDouble(), my.toDouble())
            val focus = isFocus && Minecraft.getInstance().lastInputType.isKeyboard
            val down = held && hover
            val x = positionX
            val y = positionY
            val w = sizeWidth
            val h = sizeHeight
            val type = if (!isActive) Type.DISABLED else if (selected.get()) Type.ACTIVE_CONTROL else material
            GuixuMaterials.draw(g, type, x, y, w, h, response.hover(hover || focus), down, material.radius)
            if (focus) GuixuMaterials.draw(g, Type.FOCUS, x, y, w, h, radius = material.radius)
            val inset = if (glyph != null) 18 else 6
            val nudge = if (down) 1 else 0
            glyph?.let { StellarResearchVectors.icon(g, it, (x + if (w < 32) (w - 11) / 2 else 4).toDouble(),
                y + (h - 11) / 2.0 + nudge, 11.0) }
            if (glyph == null || w >= 36) {
                val caption = label.get()
                val width = w - inset - 4
                val left = x + inset
                val clip = Minecraft.getInstance().font.width(caption) > width
                if (clip) g.enableScissor(left, y + 2, left + width, y + h - 2)
                try {
                    GuixuMaterials.label(g, caption, left, y + (h - 8) / 2 + nudge, width,
                        if (material == Type.ARCHIVE) TypeStyle.ARCHIVE else TypeStyle.BODY)
                } finally {
                    if (clip) g.disableScissor()
                }
            }
        }
    }
}
