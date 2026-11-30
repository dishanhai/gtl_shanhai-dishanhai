package com.dishanhai.uge

import java.net.URI
import java.util.Locale

/** Client guide resources and logical knowledge targets share this grammar. */
data class ResourceReference(val type: Type, val id: GuideId? = null, val fragment: String? = null, val url: URI? = null) {
    enum class Type(val protocol: String) {
        RESOURCE(""), DOCUMENT("doc"), KNOWLEDGE("knowledge"), COMPONENT("component"), GRAPH_NODE("node"),
        FLOW_NODE("flow"), ITEM("item"), BLOCK("block"), FLUID("fluid"), ENTITY("entity"),
        RECIPE("recipe"), MACHINE("machine"), STRUCTURE("structure"), MODEL("model"),
        TEXTURE("texture"), SVG("svg"), TECHNOLOGY("tech"), SCENE("scene"), DEMO("demo"),
        SIMULATION("simulation"), DEPARTMENT("department"), ANNOTATION("annotation"), EXTERNAL("https")
    }
}

data class ResolveContext(
    val document: GuideId,
    val resource: GuideId,
    val root: String = "guide",
    val language: String = "en_us"
)

data class GuideResourceOrigin(val resource: GuideId, val provider: String, val pointer: String = "")

data class GuideResolutionFailure(
    val code: String,
    val expression: String,
    val context: ResolveContext,
    val normalized: GuideId? = null,
    val expected: ResourceReference.Type? = null,
    val trace: List<GuideId> = emptyList()
) {
    val suggestedFix: String? get() = when (code) {
        "invalid-id", "invalid-path" -> "Use a lowercase guide resource path or a namespaced logical document ID."
        "outside-root" -> "Use a path inside guide/ or an explicit cross-namespace guide reference."
        "missing-resource", "missing-document" -> "Check the resource filename, extension, namespace and language."
        "missing-anchor" -> "Use a stable explicit heading ID or component anchor."
        "type-mismatch" -> "Use a resource of the expected type."
        "resource-cycle" -> "Remove the recursive include or template reference shown in the trace."
        "access-denied" -> "Use a public resource for inclusion in a public document."
        else -> null
    }
}

class GuideResolutionException(val failure: GuideResolutionFailure, message: String) : IllegalArgumentException(message)

object GuideResourceResolver {
    private val types = ResourceReference.Type.entries.associateBy { it.protocol }
    private val pathSegment = Regex("[a-z0-9_.-]+")
    private val drive = Regex("^[a-zA-Z]:[/\\\\]")

    @JvmStatic
    fun parse(expression: String, context: ResolveContext): ResourceReference {
        fun fail(code: String, message: String): Nothing =
            throw GuideResolutionException(GuideResolutionFailure(code, expression, context), message)
        if (expression.length !in 1..2048 || expression.any { it.isISOControl() }) {
            fail("invalid-reference", "Invalid resource reference length or characters")
        }
        if (expression.startsWith("https:", true) || expression.startsWith("http:", true)) {
            val url = runCatching { URI.create(expression) }.getOrNull()
            if (url?.host == null || url.userInfo != null || '\\' in expression) {
                fail("invalid-url", "Expected an HTTP(S) URL with a valid host")
            }
            return ResourceReference(ResourceReference.Type.EXTERNAL, url = url)
        }
        if (drive.containsMatchIn(expression) || expression.startsWith('\\')) {
            fail("invalid-path", "Expected a guide path")
        }
        val path = expression.substringBefore('#').replace('\\', '/')
        val fragment = expression.substringAfter('#', "").takeIf { '#' in expression }
        if (fragment != null && (fragment.isEmpty() || '#' in fragment)) fail("invalid-fragment", "Invalid fragment")
        if (path.isEmpty()) return ResourceReference(ResourceReference.Type.RESOURCE, context.resource, fragment)
        val protocol = path.substringBefore(':')
        val remainder = path.substringAfter(':', "")
        val explicit = types[protocol]?.takeIf { ':' in path && ':' in remainder }
        if (explicit != null && explicit != ResourceReference.Type.EXTERNAL) {
            val id = runCatching { GuideId.parse(remainder) }.getOrElse { fail("invalid-id", "Invalid target identifier") }
            return ResourceReference(explicit, id, fragment)
        }
        if (path.startsWith("//") || ':' in remainder || "://" in path) {
            fail("invalid-path", "Expected a local guide path or a supported protocol")
        }
        val namespaced = ':' in path
        val namespace = if (namespaced) protocol else context.resource.namespace
        val raw = if (namespaced) remainder else path
        val root = context.root.split('/')
        val base = when {
            namespaced && (raw == context.root || raw.startsWith("${context.root}/")) -> emptyList()
            namespaced || raw.startsWith('/') -> root
            else -> context.resource.path.split('/').dropLast(1)
        }
        val parts = base.toMutableList()
        for (part in raw.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> {
                    if (parts.size <= root.size) fail("outside-root", "Reference leaves the guide resource root")
                    parts.removeAt(parts.lastIndex)
                }
                else -> {
                    if (!pathSegment.matches(part)) fail("invalid-path", "Expected a lowercase guide path")
                    parts += part
                }
            }
        }
        if (parts.size <= root.size || parts.take(root.size) != root) {
            fail("outside-root", "Reference leaves the guide resource root")
        }
        val id = runCatching { GuideId(namespace, parts.joinToString("/")) }
            .getOrElse { fail("invalid-id", "Invalid resource identifier") }
        return ResourceReference(ResourceReference.Type.RESOURCE, id, fragment)
    }

    internal fun locales(language: String, default: String?, fallback: List<String>): List<String> =
        (listOfNotNull(language, default) + fallback + "en_us").map { it.lowercase(Locale.ROOT) }
            .filter(locale::matches).distinct()

    internal fun documentPath(resource: GuideId): Pair<GuideId, String>? {
        val path = resource.path.removePrefix("guide/documents/")
        if (path == resource.path || '/' !in path || !locale.matches(path.substringBefore('/'))) return null
        val file = path.substringAfter('/')
        if (file.substringAfterLast('.') !in documentExtensions || file.substringBeforeLast('.').endsWith(".fragment")) return null
        val id = runCatching { GuideId(resource.namespace, file.substringBeforeLast('.')) }.getOrNull() ?: return null
        return id to path.substringBefore('/')
    }

    internal val documentExtensions = setOf("md", "ugm", "json", "ugb")
    internal val vectorExtensions = setOf("svg", "svgz")
    private val locale = Regex("[a-z]{2,3}_[a-z0-9]{2,8}")
}
