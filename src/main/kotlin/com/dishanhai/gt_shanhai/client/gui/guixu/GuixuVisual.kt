package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.uge.GuideId
import net.minecraft.client.gui.GuiGraphics

object GuixuVisual {
    const val SPACE = GuixuMaterials.SPACE
    const val CYAN = GuixuMaterials.CYAN
    const val TEXT = GuixuMaterials.TEXT

    private val process = arrayOf("matter", "energy", "paradigm").map {
        GuideId("gt_shanhai", "guide/shared/blueprints/guixu_$it.svg")
    }
    internal val environment = GuideId("gt_shanhai", "guide/shared/blueprints/guixu_environment.svg")

    @JvmStatic fun processIcon(g: GuiGraphics, scene: Int, time: Double, x: Int, y: Int, width: Int, height: Int): Boolean {
        val id = process.getOrNull(scene - 5) ?: return false
        return draw(g, id, time, x, y, width, height)
    }

    internal fun draw(g: GuiGraphics, id: GuideId, time: Double, x: Int, y: Int, width: Int, height: Int,
                      bindings: Map<String, Any> = emptyMap()): Boolean {
        val vector = GuideResources.vector(id) ?: return false
        return vector.draw(g, time, x.toFloat(), y.toFloat(), width.toFloat(), height.toFloat(),
            x, y, x + width, y + height, bindings)
    }
}

