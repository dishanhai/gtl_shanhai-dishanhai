// Author: dishanhai
package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.renderer.preview.AstralPalette
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import net.minecraft.client.gui.GuiGraphics

/** Workbench materials share the archive's background capture and the existing UUK shape renderer. */
internal object NexusArchiveTheme {
    const val BACKGROUND = AstralPalette.DEEP_SPACE
    const val READING_SURFACE = AstralPalette.SPACE_ALLOY
    const val FLOATING_SURFACE = 0xff24384b.toInt()
    const val PRIMARY_TEXT = AstralPalette.PRIMARY_TEXT
    const val SECONDARY_TEXT = AstralPalette.SECONDARY_TEXT
    const val TECHNICAL = 0xff78ccd4.toInt()
    const val ORGANIZATION = 0xff8eade4.toInt()
    const val PRODUCT = 0xff83ccb1.toInt()
    const val HISTORY = 0xffddbb80.toInt()
    const val CIVILIZATION = 0xffb5a4dc.toInt()
    const val ARCHIVE_GOLD = AstralPalette.MEMORIAL_GOLD
    const val ERROR = 0xffd98181.toInt()
    const val HOME = ARCHIVE_GOLD
    const val PERSONAL = 0xffa9bacd.toInt()

    enum class Material(
        val fill: Int,
        val edge: Int,
        val radius: Float,
        val sample: StellarSceneGlass.Material? = null
    ) {
        ATMOSPHERIC_GLASS(0xd1101d2b.toInt(), 0x47566f83, 5f, StellarSceneGlass.Material.FROSTED),
        READING_GLASS(0xf0121c28.toInt(), 0x54566f83, 5f, StellarSceneGlass.Material.DENSE),
        INSTRUMENT_GLASS(0xd3101d2b.toInt(), 0x47566f83, 5f, StellarSceneGlass.Material.FROSTED),
        FLOATING_GLASS(0xfc142334.toInt(), 0xb086a3b9.toInt(), 6f, StellarSceneGlass.Material.MODAL),
        LANDING(0xff101926.toInt(), 0, 0f),
        INSET(0, 0, 0f),
        SPATIAL_DIVIDER(0xff566f83.toInt(), 0, 0f),
        INTERACTIVE_SURFACE(0xb024384b.toInt(), 0x74566f83, ArchiveDesign.CONTROL_RADIUS)
    }

    fun surface(g: GuiGraphics, x: Int, y: Int, width: Int, height: Int, material: Material,
                glass: StellarSceneGlass? = null) {
        if (width <= 0 || height <= 0 || material == Material.INSET) return
        val contrast = UiPreferences.configured().highContrast()
        if (material == Material.LANDING && !contrast) {
            g.fillGradient(x, y, x + width, y + height, 0x2507111e, 0xa40b1421.toInt())
            return
        }
        val sample = material.sample
        // Keep the reading tint present at every quality so focus and text remain legible over bright stars.
        if (glass != null && sample != null && !contrast) {
            glass.panel(g, StellarSceneGlass.Geometry(x, y, width, height, material.radius), sample, 0f)
            if (material == Material.READING_GLASS) {
                ArchiveDesign.box(g, x, y, width, height, 0x8c101926.toInt(), radius = material.radius)
            }
        } else {
            val fill = if (contrast) material.fill or 0xff000000.toInt() else material.fill
            val edge = if (contrast && material.edge != 0) SECONDARY_TEXT else material.edge
            ArchiveDesign.box(g, x, y, width, height, fill, edge, material.radius)
        }
    }
}
