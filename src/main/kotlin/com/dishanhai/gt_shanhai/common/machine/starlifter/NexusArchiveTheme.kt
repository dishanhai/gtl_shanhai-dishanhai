// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.gui.GuiGraphics

/** Workbench materials share the archive's background capture and the existing UUK shape renderer. */
internal object NexusArchiveTheme {
    const val BACKGROUND = 0xff09111c.toInt()
    const val READING_SURFACE = 0xff142131.toInt()
    const val FLOATING_SURFACE = 0xff24384b.toInt()
    const val PRIMARY_TEXT = 0xffdce7ef.toInt()
    const val SECONDARY_TEXT = 0xff8fa5b8.toInt()
    const val TECHNICAL = 0xff78ccd4.toInt()
    const val ORGANIZATION = 0xff8eade4.toInt()
    const val PRODUCT = 0xff83ccb1.toInt()
    const val HISTORY = 0xffddbb80.toInt()
    const val CIVILIZATION = 0xffb5a4dc.toInt()
    const val ARCHIVE_GOLD = 0xffc8ae85.toInt()
    const val ERROR = 0xffd98181.toInt()
    const val HOME = ARCHIVE_GOLD
    const val PERSONAL = 0xffa9bacd.toInt()

    enum class Material(
        val fill: Int,
        val edge: Int,
        val radius: Float,
        val sample: StellarSceneGlass.Material? = null
    ) {
        ATMOSPHERIC_GLASS(0xd6142131.toInt(), 0x68566f83, 4f, StellarSceneGlass.Material.FROSTED),
        READING_GLASS(0xf0142131.toInt(), 0x71566f83, 5f, StellarSceneGlass.Material.DENSE),
        INSTRUMENT_GLASS(0xe4132030.toInt(), 0x7a566f83, 4f, StellarSceneGlass.Material.FROSTED),
        FLOATING_GLASS(0xfa24384b.toInt(), 0x9b8fa5b8.toInt(), 6f, StellarSceneGlass.Material.MODAL),
        ARCHIVE_ALLOY(0xff1a2230.toInt(), 0x94c8ae85.toInt(), 3f),
        SPATIAL_DIVIDER(0xff566f83.toInt(), 0, 0f),
        INTERACTIVE_SURFACE(0xb024384b.toInt(), 0x74566f83, ArchiveDesign.CONTROL_RADIUS)
    }

    fun surface(g: GuiGraphics, x: Int, y: Int, width: Int, height: Int, material: Material,
                glass: StellarSceneGlass? = null) {
        if (width <= 0 || height <= 0) return
        val contrast = UiPreferences.configured().highContrast()
        val sample = material.sample
        // Keep the reading tint present at every quality so focus and text remain legible over bright stars.
        if (glass != null && sample != null && !contrast) {
            glass.panel(g, StellarSceneGlass.Geometry(x, y, width, height, material.radius), sample, 0f)
            if (material == Material.READING_GLASS) {
                ArchiveDesign.box(g, x, y, width, height, 0x50142131, radius = material.radius)
            }
        } else {
            val fill = if (contrast) material.fill or 0xff000000.toInt() else material.fill
            val edge = if (contrast && material.edge != 0) SECONDARY_TEXT else material.edge
            ArchiveDesign.box(g, x, y, width, height, fill, edge, material.radius)
        }
    }
}
