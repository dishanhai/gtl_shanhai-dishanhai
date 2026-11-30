package com.dishanhai.uge

import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextGraphemes
import java.util.UUID

internal data class GuideNote(
    val id: String = UUID.randomUUID().toString(),
    val document: String,
    val anchor: String?,
    val node: String?,
    val quote: GuideNoteQuote?,
    val body: String,
    val revision: String? = null,
    val ranges: List<GuideTextAnchor>? = null,
    val type: GuideNoteType? = null,
    val color: GuideNoteColor? = null,
    val tags: List<String>? = null,
    val createdAt: Long = 0,
    val modifiedAt: Long = 0,
    val reference: String? = null,
    val appearance: GuideMarkStyle? = null,
    val bodyMarks: List<GuideNoteBodyMark>? = null
) {
    val kind get() = type ?: GuideNoteType.NOTE
    val excerpt get() = ranges?.joinToString("\n") { it.quote.text } ?: quote?.text.orEmpty()
}

internal enum class GuideNoteType { NOTE, HIGHLIGHT, MARKER, FAVORITE, REFERENCE }
internal enum class GuideNoteColor(val rgb: Int) { GOLD(0xe5bd82), CYAN(0x68d9dc), VIOLET(0xbba5f0) }
internal enum class GuideMarkStyle { FILL, UNDERLINE, DASH, EDGE }

internal data class GuideNoteBodyMark(val start: Int, val end: Int, val quote: GuideNoteQuote,
                                     val style: GuideMarkStyle, val color: GuideNoteColor, val explanation: String? = null) {
    fun resolve(body: String): IntRange? {
        if (GuideNoteQuote.capture(body, start, end) == quote) return start until end
        return quote.resolve(body, requireContext = true)
    }
}

/** Offsets are logical UTF-16 grapheme boundaries in the authored block. */
internal data class GuideTextAnchor(val block: String, val section: String?, val start: Int, val end: Int,
                                    val quote: GuideNoteQuote) {
    fun resolve(source: String, unchangedBlock: Boolean): IntRange? {
        if (unchangedBlock && GuideNoteQuote.capture(source, start, end) == quote) return start until end
        return quote.resolve(source, requireContext = true)
    }

    fun resolveInStableBlock(source: String): IntRange? {
        return resolve(source, true) ?: quote.resolve(source, requireContext = true, allowPartialContext = true)
    }
}

/** Quotes are persisted with grapheme-bounded context. An ambiguous edit requires manual reassociation. */
internal data class GuideNoteQuote(val text: String, val before: String, val after: String, val fingerprint: String) {
    fun resolve(source: String, requireContext: Boolean = false, allowPartialContext: Boolean = false): IntRange? {
        if (text.isEmpty() || fingerprint != AnnotationRange.fingerprint(text)) return null
        val boundaries = boundaries(source).toHashSet()
        val matches = generateSequence(source.indexOf(text).takeIf { it >= 0 }) { position ->
            source.indexOf(text, position + 1).takeIf { it >= 0 }
        }.filter { it in boundaries && it + text.length in boundaries }.toList()
        fun beforeMatches(at: Int) = before.isNotEmpty() && source.startsWith(before, at - before.length)
        fun afterMatches(at: Int) = after.isNotEmpty() && source.startsWith(after, at + text.length)
        val contextual = matches.filter { (before.isEmpty() || beforeMatches(it)) && (after.isEmpty() || afterMatches(it)) }
            .takeUnless { before.isEmpty() && after.isEmpty() }.orEmpty()
        val position = when {
            contextual.size == 1 -> contextual.single()
            contextual.isNotEmpty() -> null
            !requireContext -> matches.singleOrNull()
            allowPartialContext -> matches.singleOrNull()?.takeIf { beforeMatches(it) || afterMatches(it) }
            else -> null
        }
        if (position == null) return null
        return position until position + text.length
    }

    companion object {
        private fun boundaries(text: String) = intArrayOf(0) + RichTextGraphemes.ends(text)

        fun capture(source: String, start: Int, end: Int): GuideNoteQuote? {
            if (start !in 0 until end || end > source.length || end - start > 2048) return null
            val bounds = boundaries(source)
            val first = bounds.binarySearch(start)
            val last = bounds.binarySearch(end)
            if (first < 0 || last < 0) return null
            val chosen = source.substring(start, end)
            if (chosen.isBlank()) return null
            return GuideNoteQuote(chosen, source.substring(bounds[(first - 16).coerceAtLeast(0)], start),
                source.substring(end, bounds[(last + 16).coerceAtMost(bounds.lastIndex)]), AnnotationRange.fingerprint(chosen))
        }
    }
}

internal fun GuideNode.stableId(): String? = when (kind) {
    GuideKind.HEADING -> target
    else -> structured["id"] as? String ?: (arguments["id"] as? GuideValue.Text)?.value
}

internal fun GuideNode.annotationBlockId() = stableId()?.let { "id:$it" }
    ?: "text:${AnnotationRange.fingerprint(plainText())}"
