package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.gui.scaled.PinyinSearchBridge
import net.minecraft.nbt.CompoundTag
import java.util.Locale

internal object StellarResearchGuidance {
    private val separator = Regex("[^\\p{L}\\p{N}]+|(?<=\\p{IsHan})(?=[a-z\\d])|(?<=[a-z\\d])(?=\\p{IsHan})")

    fun matchScore(query: String, id: String, title: String, alias: String = ""): Int? {
        val name = title.lowercase(Locale.ROOT)
        val alternative = alias.lowercase(Locale.ROOT)
        val terms = query.split(separator).filter(String::isNotEmpty)
        return when {
            terms.isEmpty() -> null
            query == name || query == id -> 0
            name.startsWith(query) || id.startsWith(query) -> 1
            query in name || query in id -> 2
            terms.all { it in name || it in id } -> 3
            terms.all { it in name || it in id || PinyinSearchBridge.contains(title, it) } -> 4
            alternative.isNotBlank() && terms.all { it in alternative || it in id || PinyinSearchBridge.contains(alias, it) } -> 5
            else -> null
        }
    }

    // Conditions arrive in preorder. A satisfied group makes every branch beneath it optional.
    fun blockingRows(rows: List<CompoundTag>): Set<Int> = buildSet {
        var hiddenDepth = Int.MAX_VALUE
        for ((index, row) in rows.withIndex()) {
            val depth = row.getInt("depth")
            if (depth > hiddenDepth) continue
            hiddenDepth = Int.MAX_VALUE
            if (!row.getBoolean("met")) add(index)
            if (row.getBoolean("met") || row.getString("group") == "not") hiddenDepth = depth
        }
    }
}
