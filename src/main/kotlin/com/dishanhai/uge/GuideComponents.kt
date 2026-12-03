package com.dishanhai.uge

/** Shared compiler contracts used by the loader adapters and offline precompiler. */
object GuideComponents {
    private val requiredText = GuideParameter(GuideValue.Text::class.java, required = true)
    private val text = GuideParameter(GuideValue.Text::class.java)

    @JvmStatic fun standard(): Map<GuideId, GuideComponent> = buildMap {
        for (name in listOf("lang", "item", "block", "fluid", "entity", "doc", "badge", "rich", "math")) {
            put(GuideId("uge", name), GuideComponent(true, mapOf("value" to requiredText)))
        }
        put(GuideId("uge", "value"), GuideComponent(true, mapOf("value" to requiredText, "format" to text)))
        put(GuideId("uge", "callout"), GuideComponent(false, mapOf("title" to text, "type" to text)))
        put(GuideId("uge", "fold"), GuideComponent(false, mapOf("id" to requiredText, "title" to requiredText)))
        put(GuideId("ukn", "archive-header"), GuideComponent(false, emptyMap()))
        put(GuideId("gt_shanhai", "engineering"), GuideComponent(false, mapOf("view" to requiredText)))
        put(GuideId("gt_shanhai", "structure-preview"), GuideComponent(false, mapOf("machine" to requiredText)))
        put(GuideId("uge", "mindmap"), GuideComponent(false, mapOf("id" to requiredText, "title" to text,
            "layout" to text)))
        put(GuideId("uge", "flowchart"), GuideComponent(false, mapOf("id" to requiredText, "title" to text,
            "direction" to text, "layout" to text)))
        put(GuideId("uge", "interactive-demo"), GuideComponent(false, mapOf("id" to requiredText, "scenario" to requiredText)))
        put(GuideId("uge", "svg"), GuideComponent(false, mapOf("src" to requiredText, "title" to text)))
    }
}
