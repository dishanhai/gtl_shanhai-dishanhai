package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.gt_shanhai.client.personnel.PersonnelTraining
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition
import com.gregtechceu.gtceu.api.registry.GTRegistries
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget
import com.lowdragmc.lowdraglib.gui.widget.SceneWidget
import com.lowdragmc.lowdraglib.jei.ModularWrapper
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.client.ForgeHooksClient
import org.gtlcore.gtlcore.api.gui.PatternPreviewWidget

/** Hosts the same pattern scene used by the native cross-sections and material list. */
internal class GuideStructureScreen(private val definition: MultiblockMachineDefinition) :
    Screen(Component.translatable(definition.block.descriptionId)) {
    private var scene: SceneWidget? = null
    private var wrapper: ModularWrapper<PatternPreviewWidget>? = null

    override fun init() {
        font = KnowledgeTypography.font
        release()
        val pattern = PatternPreviewWidget.getPatternWidget(definition)
        val view = pattern.widgets.filterIsInstance<SceneWidget>().first()
        scene = view
        pattern.setSize(width - 12, height - 65)
        pattern.setSelfPosition(6, 40)
        pattern.setBackground(IGuiTexture.EMPTY)
        view.setSelfPosition(0, 0)
        view.setSize(width - 12, (height - 98).coerceAtLeast(20))
        view.setClearColor(ArchiveDesign.SPACE).setRenderSelect(true)
        view.setCameraYawAndPitch(35f, 24f)
        pattern.widgets.filterIsInstance<ImageWidget>().firstOrNull()?.setVisible(false)
        pattern.widgets.filterIsInstance<ButtonWidget>().forEachIndexed { index, button ->
            button.setSelfPosition(width - 37, 14 + index * 20)
        }
        pattern.widgets.filterIsInstance<DraggableScrollableWidgetGroup>().firstOrNull()?.apply {
            setSelfPosition(0, height - 95)
            setSize(width - 12, 22)
        }
        pattern.previewControls.expandButton().setVisible(false)
        pattern.previewControls.layout()
        wrapper = ModularWrapper(pattern).apply {
            setRecipeWidget(0, 0)
            setShouldRenderTooltips(true)
        }
        addRenderableWidget(ArchiveDesign.button(font, 8, height - 24, 78, 18,
            Component.translatable("gui.back"), "ukn_close", ::onClose))
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTicks: Float) {
        g.fill(0, 0, width, height, ArchiveDesign.SPACE)
        wrapper?.draw(g, mouseX, mouseY, partialTicks)
        ArchiveDesign.label(g, font, title, 94, height - 20, (width - 106).coerceAtLeast(1), ArchiveDesign.TEXT)
        super.render(g, mouseX, mouseY, partialTicks)
        PersonnelTraining.focus(g, "structure_preview", 6, 40, width - 12, (height - 98).coerceAtLeast(20))
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean =
        super.mouseClicked(x, y, button) || wrapper?.widget?.mouseClicked(x, y, button) == true

    override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (wrapper?.widget?.mouseDragged(x, y, button, dx, dy) != true) {
            return super.mouseDragged(x, y, button, dx, dy)
        }
        if (button == 0 && (dx != 0.0 || dy != 0.0) && x >= 6 && x < width - 6 && y >= 40 && y < height - 58) {
            PersonnelTraining.observe("structure_preview")
        }
        return true
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean =
        wrapper?.widget?.mouseReleased(x, y, button) == true || super.mouseReleased(x, y, button)

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean =
        wrapper?.widget?.mouseWheelMove(x, y, delta) == true || super.mouseScrolled(x, y, delta)

    private fun release() {
        scene?.releaseCacheBuffer()
        scene = null
        wrapper = null
    }

    override fun removed() = release()
    override fun isPauseScreen() = false
    override fun onClose() { minecraft?.let(ForgeHooksClient::popGuiLayer) }

    companion object {
        fun definition(value: String): MultiblockMachineDefinition? = ResourceLocation.tryParse(value)
            ?.let(GTRegistries.MACHINES::get) as? MultiblockMachineDefinition

        fun open(definition: MultiblockMachineDefinition) {
            KnowledgeScreens.open(Minecraft.getInstance(), GuideStructureScreen(definition))
        }
    }
}
