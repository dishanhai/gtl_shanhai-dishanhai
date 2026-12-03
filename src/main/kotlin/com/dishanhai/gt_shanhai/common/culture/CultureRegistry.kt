package com.dishanhai.gt_shanhai.common.culture

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggCultureCodec
import com.dishanhai.gt_shanhai.common.easteregg.EasterEggManager
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import com.mojang.logging.LogUtils
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import java.io.IOException
import java.math.BigDecimal
import java.time.MonthDay
import java.time.format.DateTimeParseException

internal enum class CultureScope { PLAYER, DEVICE, WORLD }

internal enum class CultureRarity(val chance: Double) {
    DAILY(0.10), SPECIAL(0.01), RARE(0.001), VERY_RARE(0.0001),
    LEGENDARY(0.00001), FANTASY(0.000001), UNIQUE(1.0)
}

internal data class CultureEntry(
    val id: ResourceLocation, val category: String, val department: String, val rarity: CultureRarity,
    val priority: Int, val weight: Double, val probability: Double, val pool: String,
    val scope: CultureScope, val once: Boolean, val cooldown: Int, val group: String?, val groupCooldown: Int,
    val trigger: String, val target: String?, val conditions: List<CultureCondition>,
    val presentation: CulturePresentation, val archives: Set<ResourceLocation>, val achievements: Set<ResourceLocation>
) {
    fun notice(stamp: CultureHistory.Stamp?, preview: Boolean = false) = CultureNotice(
        id, category, department, rarity.name.lowercase(), rarity.ordinal, presentation.type,
        presentation.title, presentation.content, presentation.icon, presentation.animation, presentation.sound,
        presentation.duration, presentation.dismissible, stamp?.count ?: 0, stamp?.first ?: 0, stamp?.last ?: 0, preview
    )
}

internal data class CulturePresentation(
    val type: String, val title: String, val content: String, val icon: String,
    val animation: String, val sound: String, val duration: Int, val dismissible: Boolean
)

internal sealed interface CultureCondition {
    val diagnostic: String
    fun matches(context: CultureContext): Boolean

    data class Count(val comparison: Comparison, val value: BigDecimal) : CultureCondition {
        override val diagnostic = "interaction_count ${comparison.symbol} $value"
        override fun matches(context: CultureContext) =
            comparison.satisfies(BigDecimal.valueOf(context.interactions).compareTo(value))
    }

    data class Attribute(val key: String, val comparison: Comparison, val value: Any) : CultureCondition {
        override val diagnostic = "attribute $key ${comparison.symbol} $value"
        override fun matches(context: CultureContext): Boolean {
            val actual = context.attribute(key)
            val order = when {
                actual is Number && value is BigDecimal -> actual.toString().toBigDecimalOrNull()?.compareTo(value)
                actual is String && value is String -> actual.compareTo(value)
                actual is Boolean && value is Boolean -> actual.compareTo(value)
                else -> null
            }
            return order != null && comparison.satisfies(order)
        }
    }

    data class Dimension(val id: ResourceLocation) : CultureCondition {
        override val diagnostic = "dimension $id"
        override fun matches(context: CultureContext) = context.dimension == id
    }

    data class Date(val date: MonthDay) : CultureCondition {
        override val diagnostic = "date $date"
        override fun matches(context: CultureContext) = context.date == date
    }

    data class Discovered(val scope: CultureScope, val id: ResourceLocation, val expected: Boolean) : CultureCondition {
        override val diagnostic = "event_${if (expected) "triggered" else "missing"} ${scope.name.lowercase()} $id"
        override fun matches(context: CultureContext) =
            (context.history.stamp(scope, context.player, context.device, id) != null) == expected
    }
}

internal enum class Comparison(val symbol: String) {
    EQUAL("=="), DIFFERENT("!="), LESS("<"), LESS_OR_EQUAL("<="), GREATER(">"), GREATER_OR_EQUAL(">=");

    fun satisfies(order: Int): Boolean = when (this) {
        EQUAL -> order == 0
        DIFFERENT -> order != 0
        LESS -> order < 0
        LESS_OR_EQUAL -> order <= 0
        GREATER -> order > 0
        GREATER_OR_EQUAL -> order >= 0
    }
}

internal class CultureRegistry(entries: Collection<CultureEntry>) {
    data class Pool(val tiers: List<List<CultureEntry>>)
    private data class Trigger(val any: List<Pool>, val targets: Map<String, List<Pool>>)

    val byId = entries.associateBy { it.id }
    val worldviewTransmissions = entries.filter { entry ->
        entry.id.namespace == "gt_shanhai" && entry.id.path.startsWith("worldview/") &&
            entry.target != null && entry.once && entry.scope == CultureScope.PLAYER && entry.probability == 1.0 &&
            entry.conditions.isEmpty() && entry.group == null && entry.presentation.type == "archive_only" &&
            entry.achievements.isEmpty() && entry.archives.singleOrNull()?.let { archive ->
                archive.namespace == "gt_shanhai" && archive.path.startsWith("archives/worldview/")
            } == true
    }
    private val index = entries.groupBy { it.trigger }.mapValues { (_, entries) ->
        val any = entries.filter { it.target == null }
        val targets = entries.filter { it.target != null }.groupBy { requireNotNull(it.target) }
        Trigger(pools(any), targets.mapValues { (_, entries) -> pools(any + entries) })
    }

    fun candidates(type: String, target: String): List<Pool> =
        index[type]?.let { it.targets[target] ?: it.any } ?: emptyList()

    private fun pools(entries: List<CultureEntry>): List<Pool> =
        entries.groupBy { it.pool }.values.map { pool ->
            Pool(pool.sortedWith(compareByDescending<CultureEntry> { it.priority }.thenByDescending { it.rarity })
                .groupBy { it.priority to it.rarity }.values.toList())
        }
}

internal class CultureReload : SimplePreparableReloadListener<CultureRegistry>() {
    override fun prepare(manager: ResourceManager, profiler: ProfilerFiller): CultureRegistry {
        val entries = linkedMapOf<ResourceLocation, CultureEntry>()
        val resources = manager.listResources(DIRECTORY) { it.path.endsWith(".json") }
        for ((file, resource) in resources.toSortedMap()) {
            try {
                val bytes = resource.open().use { it.readNBytes(MAX_FILE_BYTES + 1) }
                require(bytes.size <= MAX_FILE_BYTES) { "Culture event exceeds $MAX_FILE_BYTES bytes" }
                val value = JsonParser.parseString(bytes.toString(Charsets.UTF_8))
                val parsed = parse(file, value)
                require(entries.putIfAbsent(parsed.id, parsed) == null) { "Duplicate event id ${parsed.id}" }
            } catch (error: IllegalArgumentException) {
                LOGGER.warn("Skipping culture event {} from {}: {}", file, resource.sourcePackId(), error.message)
            } catch (error: JsonParseException) {
                LOGGER.warn("Skipping malformed culture event {} from {}: {}", file, resource.sourcePackId(), error.message)
            } catch (error: IOException) {
                LOGGER.warn("Cannot read culture event {} from {}", file, resource.sourcePackId(), error)
            }
        }
        val snapshot = EasterEggManager.snapshot
        if (snapshot != null) {
            val builtins = linkedMapOf<ResourceLocation, CultureEntry>()
            try {
                for (record in snapshot.cultureEvents()) {
                    val file = ResourceLocation("gt_shanhai", "$DIRECTORY/${snapshot.strings().get(record.path())}")
                    if (file in resources) continue
                    val entry = parse(file, EasterEggCultureCodec.decode(record, snapshot.strings()))
                    if (entry.id !in entries) require(builtins.putIfAbsent(entry.id, entry) == null)
                }
                entries.putAll(builtins)
            } catch (_: RuntimeException) {
                LOGGER.warn("EECC built-in culture definitions rejected. Data pack events are still available.")
            } catch (_: IOException) {
                LOGGER.warn("EECC built-in culture section is unreadable. Data pack events are still available.")
            }
        }
        return CultureRegistry(entries.values)
    }

    override fun apply(registry: CultureRegistry, manager: ResourceManager, profiler: ProfilerFiller) {
        current = registry
        LOGGER.info("Loaded {} culture events", registry.byId.size)
    }

    companion object {
        private val LOGGER = LogUtils.getLogger()
        private const val DIRECTORY = "culture/events"
        private const val MAX_FILE_BYTES = 32_768
        private val IDENTIFIER = Regex("[a-z0-9_.:/-]{1,160}")
        private val TRANSLATION_KEY = Regex("[a-z0-9_.-]{1,160}")
        private const val MAX_COOLDOWN = 24 * 60 * 60 * 20 * 30

        @Volatile
        var current = CultureRegistry(emptyList())
            private set

        fun parse(file: ResourceLocation, value: JsonElement): CultureEntry {
            val root = value.objectValue("event")
            require(root.integer("schema_version", 1, 1..1) == 1)
            val id = root.text("id", null)?.let(::resourceId)
                ?: resourceId("${file.namespace}:${file.path.removePrefix("$DIRECTORY/").removeSuffix(".json")}")
            val rarity = when (val name = root.key("rarity", "daily")) {
                "common" -> CultureRarity.DAILY
                "uncommon" -> CultureRarity.SPECIAL
                "epic" -> CultureRarity.VERY_RARE
                else -> enumValue<CultureRarity>(name)
            }
            val trigger = requireNotNull(root.get("trigger")) { "Missing trigger" }.objectValue("trigger")
            val type = requireNotNull(trigger.key("type"))
            val rawPresentation = requireNotNull(root.get("presentation")) { "Missing presentation" }.objectValue("presentation")
            val display = requireNotNull(rawPresentation.key("type", "terminal_notification"))
            require(display in setOf("terminal_notification", "chat", "archive_only", "fullscreen")) {
                "Invalid presentation type: $display"
            }
            val actions = root.array("actions", 16).map {
                val action = it.objectValue("action")
                val kind = requireNotNull(action.key("type"))
                require(kind == "unlock_archive" || kind == "unlock_achievement") { "Unknown action: $kind" }
                kind to resourceId(requireNotNull(action.text("id", null)))
            }
            val once = root.flag("once", rarity == CultureRarity.UNIQUE)
            val cooldown = root.integer("cooldown_ticks", if (once) 0 else 1200, 0..MAX_COOLDOWN)
            return CultureEntry(
                id, requireNotNull(root.key("category", type)), requireNotNull(root.key("department")),
                rarity, root.integer("priority", 0, -1000..1000), root.decimal("weight", 1.0, 0.0001..10_000.0),
                root.decimal("probability", rarity.chance, 0.0..1.0), requireNotNull(root.key("pool", type)),
                enumValue<CultureScope>(root.key("scope", if (rarity == CultureRarity.UNIQUE) "world" else "player")),
                once, cooldown, root.key("group", null), root.integer("group_cooldown_ticks", cooldown, 0..MAX_COOLDOWN),
                type, trigger.key("target", null), root.array("conditions", 16).map(::condition),
                CulturePresentation(display, rawPresentation.translation("title"), rawPresentation.translation("content"),
                    rawPresentation.key("icon", "")!!, rawPresentation.key("animation", "")!!,
                    rawPresentation.key("sound", "")!!, rawPresentation.integer("duration_ticks", 100, 20..600),
                    rawPresentation.flag("dismissible", true)),
                actions.filter { it.first == "unlock_archive" }.mapTo(linkedSetOf()) { it.second },
                actions.filter { it.first == "unlock_achievement" }.mapTo(linkedSetOf()) { it.second }
            )
        }

        private fun condition(element: JsonElement): CultureCondition {
            val json = element.objectValue("condition")
            val type = json.key("type")
            return when (type) {
                "interaction_count" -> CultureCondition.Count(json.comparison(">="),
                    BigDecimal.valueOf(json.integer("value", null, 1..Int.MAX_VALUE).toLong()))
                "attribute" -> {
                    val value = json.primitive("value")
                    val comparison = json.comparison("==")
                    val expected = when {
                        value.isNumber -> value.asBigDecimal
                        value.isBoolean -> value.asBoolean
                        else -> value.asString
                    }
                    require(value.isNumber || comparison == Comparison.EQUAL || comparison == Comparison.DIFFERENT) {
                        "Use == or != for a string or boolean attribute"
                    }
                    CultureCondition.Attribute(requireNotNull(json.key("key")), comparison, expected)
                }
                "dimension" -> CultureCondition.Dimension(resourceId(requireNotNull(json.text("value", null))))
                "date" -> {
                    val value = requireNotNull(json.text("value", null))
                    val date = try {
                        MonthDay.parse("--$value")
                    } catch (error: DateTimeParseException) {
                        throw IllegalArgumentException("Expected date MM-dd: $value", error)
                    }
                    CultureCondition.Date(date)
                }
                "event_triggered", "event_missing" -> CultureCondition.Discovered(
                    enumValue<CultureScope>(json.key("scope", "player")),
                    resourceId(requireNotNull(json.text("id", null))), type == "event_triggered"
                )
                else -> throw IllegalArgumentException("Unknown condition: $type")
            }
        }

        fun isKey(value: String): Boolean = IDENTIFIER.matches(value)

        private fun resourceId(value: String): ResourceLocation =
            requireNotNull(if (value.length <= 192 && ':' in value) ResourceLocation.tryParse(value) else null) {
                "Invalid namespaced id: $value"
            }

        private inline fun <reified T : Enum<T>> enumValue(value: String?): T =
            requireNotNull(enumValues<T>().firstOrNull { it.name.equals(value, ignoreCase = true) }) {
                "Unknown ${T::class.java.simpleName}: $value"
            }

        private fun JsonElement.objectValue(field: String): JsonObject =
            requireNotNull(this as? JsonObject) { "$field must be an object" }

        private fun JsonObject.primitive(field: String): JsonPrimitive =
            requireNotNull(get(field) as? JsonPrimitive) { "$field must be a primitive value" }

        private fun JsonObject.text(field: String, default: String? = null): String? =
            if (!has(field)) default else primitive(field).also { require(it.isString) { "$field must be a string" } }.asString

        private fun JsonObject.key(field: String): String = requireNotNull(key(field, null)) { "Missing $field" }

        private fun JsonObject.key(field: String, default: String?): String? = text(field, default)?.also {
            require(it == "" && default == "" || isKey(it)) { "Invalid $field: $it" }
        }

        private fun JsonObject.translation(field: String): String = requireNotNull(text(field)).also {
            require(TRANSLATION_KEY.matches(it)) { "Invalid translation key for $field: $it" }
        }

        private fun JsonObject.flag(field: String, default: Boolean): Boolean =
            if (!has(field)) default else primitive(field).also { require(it.isBoolean) { "$field must be boolean" } }.asBoolean

        private fun JsonObject.integer(field: String, default: Int?, bounds: IntRange): Int {
            val number = if (!has(field)) requireNotNull(default) { "Missing $field" } else {
                val value = primitive(field)
                require(value.isNumber) { "$field must be a number" }
                try {
                    value.asBigDecimal.intValueExact()
                } catch (error: ArithmeticException) {
                    throw IllegalArgumentException("$field must be an integer", error)
                }
            }
            require(number in bounds) { "$field must be in $bounds" }
            return number
        }

        private fun JsonObject.decimal(field: String, default: Double, bounds: ClosedFloatingPointRange<Double>): Double {
            val number = if (!has(field)) default else primitive(field)
                .also { require(it.isNumber) { "$field must be a number" } }.asDouble
            require(number.isFinite() && number in bounds) { "$field must be in $bounds" }
            return number
        }

        private fun JsonObject.array(field: String, max: Int): JsonArray {
            if (!has(field)) return JsonArray()
            return requireNotNull(get(field) as? JsonArray) { "$field must be an array" }
                .also { require(it.size() <= max) { "$field exceeds $max entries" } }
        }

        private fun JsonObject.comparison(default: String): Comparison {
            val symbol = text("operator", default)
            return requireNotNull(Comparison.entries.firstOrNull { it.symbol == symbol }) { "Unknown operator: $symbol" }
        }
    }
}
