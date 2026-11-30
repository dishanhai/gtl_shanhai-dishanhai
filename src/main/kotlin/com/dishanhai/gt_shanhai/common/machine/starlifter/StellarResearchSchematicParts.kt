package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchSystems.Module

/** Module callouts are authored in the SVG tile's local 256 × 128 ViewBox. */
internal object StellarResearchSchematicParts {
    data class Part(val module: Module, val x: Int, val y: Int)

    fun parse(metadata: String): List<Part> = metadata.split(';').mapNotNull { record ->
        val fields = record.trim().split(' ')
        if (fields.size != 3) return@mapNotNull null
        val module = Module.entries.firstOrNull { it.key == fields[0] } ?: return@mapNotNull null
        val x = fields[1].toIntOrNull()?.takeIf { it in 0..256 } ?: return@mapNotNull null
        val y = fields[2].toIntOrNull()?.takeIf { it in 0..128 } ?: return@mapNotNull null
        Part(module, x, y)
    }
}
