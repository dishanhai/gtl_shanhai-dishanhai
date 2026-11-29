package com.dishanhai.gt_shanhai.common.machine.starlifter

import java.util.Locale

internal enum class StellarStarPriority {
    BALANCED, RESEARCH, RESERVE;

    fun id(): String = name.lowercase(Locale.ROOT)

    companion object {
        @JvmStatic
        fun parse(id: String): StellarStarPriority? = entries.firstOrNull { it.id() == id }
    }
}
