package com.dishanhai.gt_shanhai.common.machine.starlifter

import java.math.BigInteger
import java.util.Locale

internal object StellarOperationalBudget {
    const val TECHNOLOGY = "energy_coupling"

    class Request(val desired: Long, val budgeted: Long) {
        fun admissionLimit(minimum: Long): String? = when {
            desired < minimum -> "capacity"
            budgeted < minimum -> "budget"
            else -> null
        }

        fun limit(limit: StellarBatchLedger.Limit): String =
            if (limit == StellarBatchLedger.Limit.REQUEST && budgeted < desired) "budget"
            else limit.name.lowercase(Locale.ROOT)
    }

    @JvmStatic
    fun request(theoretical: Long, playerLimit: Long, budget: BigInteger, energyPerJob: BigInteger): Request {
        val desired = minOf(theoretical, playerLimit)
        val budgeted = if (budget.signum() == 0) desired
        else minOf(desired, StellarBatchLedger.capacity(budget, energyPerJob))
        return Request(desired, budgeted)
    }
}
