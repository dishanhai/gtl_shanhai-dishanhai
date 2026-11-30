package com.dishanhai.uge

import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.sh_better_ui.kernel.api.richtext.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.Locale

class GuideRichContentTest {
    private val id = GuideId("gt_shanhai", "urte_test")
    private val compiler = GuideResources.compiler()

    @Test fun compilesSpansAndMultilineContainersWithoutChangingMarkdownLinks() {
        val document = compiler.compile(id, """
            :::uge:richtext {
              color="#A7D7ED"
              align="center"
            }

            [寰宇 **空想** [内层]{italic=true}]{
              class="archive-title"
              tooltip="提示"
            } [结构](#structure) `［代码］{bold=true}` \[原样]{bold=true}

            :::

            ## 结构 {#structure}
        """.trimIndent())
        assertTrue(document.diagnostics.isEmpty(), document.diagnostics.toString())
        val container = document.body.first()
        assertEquals(GuideKind.RICH_TEXT, container.kind)
        assertEquals(GuideTextStyle.Alignment.CENTER, container.richStyle.alignment)
        val paragraph = container.children.single()
        val span = paragraph.children.first()
        assertEquals(GuideKind.SPAN, span.kind)
        assertEquals("寰宇 空想 内层", span.plainText())
        assertEquals("提示", span.richStyle.tooltip)
        assertTrue(span.children.any { it.kind == GuideKind.STRONG })
        assertTrue(span.children.any { it.kind == GuideKind.SPAN && it.richStyle.italic == true })
        assertEquals("#structure", paragraph.children.single { it.kind == GuideKind.LINK }.target)
        assertEquals("［代码］{bold=true}", paragraph.children.single { it.kind == GuideKind.CODE }.text)
        assertTrue(paragraph.plainText().endsWith("[原样]{bold=true}"))
    }

    @Test fun resolvesThemePrecedenceAndKeepsPreciseDataBesideDisplayText() {
        val document = compiler.compile(id, """
            ---
            title: Test
            colors: {success: "#B0EEAF", warning: "#EDD185"}
            styles:
              number: {color: "#72D9FF", weight: 700}
              muted: {italic: true}
            ---
            [{{ stellar.parallel | compact }}]{class="number muted" color="{{ stellar.running ? theme.success : theme.warning }}"}
            [工程结构]{action="model.open" target="gt_shanhai:star_lifter"} @item[minecraft:stone]
        """.trimIndent())
        assertTrue(document.diagnostics.isEmpty(), document.diagnostics.toString())
        val values = mapOf("stellar.parallel" to Long.MAX_VALUE, "stellar.running" to true, "outside" to "ignored")
        val content = GuideRichContent.lower(document.body.single(), RichStyle.EMPTY, null, document.textTheme,
            values, "", "—") { null }
        val binding = content.document.nodes().filterIsInstance<BindingText>().single()
        assertEquals(mapOf(binding.source() to Long.MAX_VALUE), content.values)
        assertEquals(0xB0EEAF, binding.style().color())
        assertTrue(binding.style().bold())
        assertTrue(binding.style().italic())
        val context = RichTextContext(Locale.ROOT, content.values, emptyMap())
        assertEquals("9.223E18", context.resolve(binding).text())
        assertEquals(Long.MAX_VALUE.toString(), RichTextValues.format(content.values[binding.source()], "plain", Locale.ROOT))
        val link = content.annotations.values.single().action
        assertEquals(GuideTextAction(GuideTextAction.Type.MODEL, "gt_shanhai:star_lifter"), link)
        assertInstanceOf(RichObjectNode.Item::class.java, content.document.nodes().filterIsInstance<RichObjectNode>().single().content())
    }

    @Test fun rejectsInvalidAttributesWithoutRemovingText() {
        val doc = compiler.compile(id, "heading\n\n[保留文字]{color=wrong}\n\n[禁止命令]{action=command target=example}")
        assertEquals(listOf(3, 5), doc.diagnostics.map { it.line })
        assertEquals(listOf("heading", "保留文字", "禁止命令"), doc.body.map(GuideNode::plainText))
        assertTrue(doc.body.drop(1).all { it.children.single().richStyle == GuideTextStyle.EMPTY })
    }
}
