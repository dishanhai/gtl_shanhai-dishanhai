package com.dishanhai.uge

import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle

data class GuideTextAction(val type: Type, val target: String) {
    enum class Type(val id: String) {
        DOCUMENT("document.open"), MODEL("model.open"), DEMO("demo.open"), LINK("link.open")
    }
}

data class GuideTextStyle(
    val classes: List<String> = emptyList(),
    val color: Color? = null,
    val font: UiId? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underline: Boolean? = null,
    val strike: Boolean? = null,
    val obfuscated: Boolean? = null,
    val alignment: Alignment? = null,
    val action: GuideTextAction? = null,
    val tooltip: String? = null
) {
    enum class Alignment { LEFT, CENTER, RIGHT }

    internal fun overlay(higher: GuideTextStyle) = GuideTextStyle(
        classes + higher.classes, higher.color ?: color, higher.font ?: font,
        higher.bold ?: bold, higher.italic ?: italic, higher.underline ?: underline,
        higher.strike ?: strike, higher.obfuscated ?: obfuscated, higher.alignment ?: alignment,
        higher.action ?: action, higher.tooltip ?: tooltip)

    sealed interface Color {
        data class Rgb(val value: Int) : Color
        data class Variable(val name: String) : Color
        data class Conditional(val field: String, val yes: String, val no: String) : Color
    }

    fun resolve(inherited: RichStyle, theme: GuideTextTheme, values: Map<String, Any>): RichStyle {
        val named = classes.fold(inherited) { style, name -> theme.styles[name]?.apply(style, theme, values) ?: style }
        return apply(named, theme, values)
    }

    private fun apply(base: RichStyle, theme: GuideTextTheme, values: Map<String, Any>): RichStyle {
        val rgb = when (val paint = color) {
            is Color.Rgb -> paint.value
            is Color.Variable -> theme.colors[paint.name]
            is Color.Conditional -> (values[paint.field] as? Boolean)?.let { theme.colors[if (it) paint.yes else paint.no] }
            null -> null
        }
        return RichStyle(rgb ?: base.color(), bold ?: base.bold(), italic ?: base.italic(),
            underline ?: base.underlined(), strike ?: base.strikethrough(), obfuscated ?: base.obfuscated(),
            font ?: base.font())
    }

    companion object {
        val EMPTY = GuideTextStyle()
        internal val namePattern = Regex("[a-z][a-z0-9_.-]{0,95}")
        private val rgbPattern = Regex("#[0-9a-fA-F]{6}")
        private val conditional = Regex("\\{\\{\\s*([a-z][a-z0-9_.-]*)\\s*\\?\\s*theme\\.([a-z][a-z0-9_.-]*)\\s*:\\s*theme\\.([a-z][a-z0-9_.-]*)\\s*}}")

        internal fun rgb(value: String): Int {
            require(rgbPattern.matches(value)) { "Expected #RRGGBB color" }
            return value.substring(1).toInt(16)
        }

        internal fun read(arguments: Map<String, GuideValue>, named: Boolean = false): GuideTextStyle {
            fun string(key: String): String? = arguments[key]?.let {
                require(it is GuideValue.Text) { "Expected text for $key" }
                it.value
            }
            fun flag(key: String): Boolean? = arguments[key]?.let {
                require(it is GuideValue.Flag) { "Expected true or false for $key" }
                it.value
            }
            val known = setOf("color", "font", "weight", "bold", "italic", "underline", "strike", "obfuscated", "decoration", "align")
            val extra = arguments.keys - if (named) known else known + setOf("class", "action", "target", "tooltip")
            require(extra.isEmpty()) { "Unsupported rich text attribute: ${extra.first()}" }
            val classes = string("class")?.trim()?.split(Regex("\\s+")) ?: emptyList()
            require(classes.size <= 16 && classes.all(namePattern::matches)) { "Invalid rich text class list" }
            val color = string("color")?.let { value ->
                when {
                    value.startsWith("\$theme.") -> Color.Variable(value.removePrefix("\$theme.").also {
                        require(namePattern.matches(it)) { "Invalid theme color name" }
                    })
                    value.startsWith("{{") -> {
                        val match = requireNotNull(conditional.matchEntire(value)) { "Expected a boolean theme color expression" }
                        Color.Conditional(match.groupValues[1], match.groupValues[2], match.groupValues[3])
                    }
                    else -> Color.Rgb(rgb(value))
                }
            }
            val weight = arguments["weight"]?.let {
                require(it is GuideValue.Number && it.value.stripTrailingZeros().scale() <= 0 &&
                    it.value >= 100.toBigDecimal() && it.value <= 900.toBigDecimal()) { "Expected font weight from 100 to 900" }
                it.value.toInt()
            }
            val decoration = string("decoration")
            require(decoration == null || decoration in setOf("underline", "strikethrough", "none")) { "Invalid decoration" }
            val alignment = string("align")?.let { value ->
                requireNotNull(Alignment.entries.firstOrNull { it.name.equals(value, true) }) { "Invalid text alignment" }
            }
            val target = string("target")
            val action = string("action")?.let { id ->
                val type = requireNotNull(GuideTextAction.Type.entries.firstOrNull { it.id == id }) { "Unknown rich text action: $id" }
                require(!target.isNullOrBlank() && target.length <= 2048) { "A rich text action needs a target" }
                GuideTextAction(type, target)
            }
            require(target == null || action != null) { "A rich text target needs an action" }
            return GuideTextStyle(classes, color, string("font")?.let(UiId::parse), flag("bold") ?: weight?.let { it >= 600 },
                flag("italic"), flag("underline") ?: decoration?.let { it == "underline" },
                flag("strike") ?: decoration?.let { it == "strikethrough" }, flag("obfuscated"), alignment, action, string("tooltip"))
        }
    }
}

data class GuideTextTheme(val colors: Map<String, Int>, val styles: Map<String, GuideTextStyle>) {
    fun overlay(higher: GuideTextTheme) = GuideTextTheme(colors + higher.colors, styles + higher.styles.mapValues { (name, style) ->
        styles[name]?.overlay(style) ?: style
    })

    companion object {
        val EMPTY = GuideTextTheme(emptyMap(), emptyMap())

        internal fun read(metadata: Map<*, *>): GuideTextTheme {
            fun entries(key: String): Map<*, *> = metadata[key]?.let {
                require(it is Map<*, *>) { "Expected a mapping for $key" }
                it
            }.orEmpty()
            fun checkName(key: Any?): String {
                require(key is String && GuideTextStyle.namePattern.matches(key)) { "Invalid theme key: $key" }
                return key
            }
            val colors = entries("colors").entries.associate { (key, value) ->
                require(value is String) { "Expected a color string for $key" }
                checkName(key) to GuideTextStyle.rgb(value)
            }
            val styles = entries("styles").entries.associate { (key, value) ->
                require(value is Map<*, *>) { "Expected a style mapping for $key" }
                val attributes = value.entries.associate { (attribute, raw) ->
                    checkName(attribute) to when (raw) {
                        is String -> GuideValue.Text(raw)
                        is Number -> GuideValue.Number(raw.toString().toBigDecimal())
                        is Boolean -> GuideValue.Flag(raw)
                        else -> throw IllegalArgumentException("Invalid style attribute $attribute in $key")
                    }
                }
                checkName(key) to GuideTextStyle.read(attributes, named = true)
            }
            return GuideTextTheme(colors, styles)
        }
    }
}
