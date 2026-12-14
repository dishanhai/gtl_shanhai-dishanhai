package com.dishanhai.gt_shanhai.common.machine.millennium

/** The operating stage, not the highest unlocked certification, determines the grant. */
internal object MillenniumResearch {
    const val REQUIRED_STAGE = 8
    const val CWU_PER_TICK = 64

    @JvmStatic
    fun bonusPercent(stage: Int): Int = when {
        stage >= 12 -> 80
        stage >= 10 -> 50
        stage >= REQUIRED_STAGE -> 20
        else -> 0
    }
}
