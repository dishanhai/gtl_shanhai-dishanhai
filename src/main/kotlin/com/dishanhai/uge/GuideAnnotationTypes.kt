package com.dishanhai.uge

import java.util.concurrent.ConcurrentHashMap

/** Registered during client setup. Navigation remains owned by the guide host. */
object GuideAnnotationTypes {
    data class Type(val color: Int? = null, val underline: Boolean = true, val italic: Boolean = false) {
        init { require(color == null || color in 0..0xffffff) { "Expected an RGB annotation color" } }
    }

    private val extensions = ConcurrentHashMap<String, Type>()
    private val builtins = mapOf("warning" to Type(0xffbe72), "theory" to Type(0xcbbcf2, italic = true),
        "cite" to Type(0xa3cbee, underline = false), "note" to Type(0xe5bd82)) +
        GuideNoteColor.entries.associate { "private_${it.name.lowercase(java.util.Locale.ROOT)}" to Type(it.rgb) }

    @JvmStatic fun register(id: GuideId, type: Type) {
        require(extensions.putIfAbsent(id.toString(), type) == null) { "Annotation type already registered: $id" }
    }

    @JvmStatic fun find(id: String): Type? = builtins[id] ?: extensions[id]
}
