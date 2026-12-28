package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftPlanService.View
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.COIL
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.MATRIX
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.SYNC
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.sample
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe.Family

/** First-use materials for the listed processes. The server decides which groups can actually start each tick. */
internal object HelioliftFirstSupply {
    data class Line(val id: String, val fluid: Boolean, val required: Long, val stored: Long) {
        val missing: Long get() = (required - stored).coerceAtLeast(0L)
    }

    /** Null means no complete station reading. An empty list means no first-use materials are needed. */
    fun quote(view: View, recipes: List<HelioliftRecipe>): List<Line>? {
        val industry = view.machine()?.industrial() ?: return null
        val seen = view.calibrated().toHashSet()
        val first = recipes.filter { it.family() != Family.SEPARATION && seen.add(it.id()) }
        if (first.isEmpty()) return emptyList()

        val required = linkedMapOf<String, Long>()
        if (!industry.coil()) required[COIL] = 1L
        if (!industry.sync() && first.any { it.family() == Family.RING }) required[SYNC] = 1L
        required[MATRIX] = first.size.toLong()
        for (recipe in first) for (product in recipe.outputs()) {
            val id = product.id()
            required[id] = required.getOrDefault(id, 0L) + sample(product)
        }

        // A shared sample is paid once per process. Deduct the station's input balance once per resource.
        return required.map { (id, amount) ->
            val input = industry.stock()[id] ?: return null
            Line(id, input.fluid(), amount, input.balance())
        }
    }
}
