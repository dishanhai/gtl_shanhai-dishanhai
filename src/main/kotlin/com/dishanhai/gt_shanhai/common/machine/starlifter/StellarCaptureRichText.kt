package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.client.visual.RichTextComponents
import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichDocument
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichObjectNode
import net.minecraft.client.gui.Font
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

internal class StellarCaptureRichText {
    data class Row(val id: String, val item: ItemStack, val material: StellarCaptureSupply.Material,
                   val block: NativeRichTextBlock)

    private var language: Language? = null
    private var font: Font? = null
    private var width = 0
    private var materials = emptyList<StellarCaptureSupply.Material>()
    private var rows = emptyList<Row>()

    fun prepare(materials: List<StellarCaptureSupply.Material>, font: Font, width: Int): List<Row> {
        val language = Language.getInstance()
        if (this.materials == materials && this.font === font && this.width == width && this.language === language) return rows
        this.materials = materials
        this.font = font
        this.width = width
        this.language = language
        rows = materials.map { material ->
            val stack = ItemStack(material.item())
            val itemId = BuiltInRegistries.ITEM.getKey(material.item())
            val caption = RichTextComponents.resolve(UiId("gt_shanhai", "capture/material"),
                Component.literal("  ").append(material.description()).visualOrderText)
            val icon = RichObjectNode(UiId("gt_shanhai", "capture/item"),
                RichObjectNode.Item(UiId.parse(itemId.toString()), 1), 16, 16, 16, stack.hoverName.string)
            val document = RichDocument(listOf(icon) + caption.document().nodes())
            Row("modal.material.$itemId", stack, material,
                NativeRichTextBlock.prepare(RichTextComponents.Snapshot(document, caption.nativeStyles(), caption.visualOrder()),
                    font, width))
        }
        return rows
    }
}
