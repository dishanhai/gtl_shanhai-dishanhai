package com.dishanhai.gt_shanhai.common.machine.primordial.guixu

import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase
import net.minecraft.network.chat.Component

/** Display values use the same geometry and production functions as the machine. */
object GuixuArchiveReadouts {
    const val TEXT = "gt_shanhai.guixu.archive."
    val localSlots = GuixuHostGeometry.SLOT_COUNT
    val remoteSlots = GuixuVisionCoreMachine.LINKED_ENGINE_MODULE_SLOTS
    val mountSlots = GuixuVisionCoreMachine.EXTRA_MOUNT_SLOT_COUNT
    val baseYield = GuixuVisionCoreMachine.productionMultiplierOf(0, GuixuVisionCoreMachine.PRODUCTION_BONUS_EXTRA)
    val matterMaximum = PrimordialOmegaEngineModuleBase.registeredModuleIds().size
    val matterYield = GuixuVisionCoreMachine.productionMultiplierOf(matterMaximum, GuixuVisionCoreMachine.PRODUCTION_BONUS_EXTRA)
    val standard = tier(GuixuContainmentBonus.STANDARD_STABILITY.toFloat())
    val elevated = tier(GuixuContainmentBonus.ELEVATED_STABILITY.toFloat())
    val peak = tier(1f)
    val matrix = GuixuEventHorizonMatrix.boost(standard, 0)
    val lock = GuixuVisionCoreMachine.CONTAINMENT_LOCK_TICKS / 20

    val knowledgeValues: Map<String, Any> = mapOf(
        "guixu.local_slots" to localSlots, "guixu.remote_slots" to remoteSlots,
        "guixu.linked_slots" to localSlots + remoteSlots, "guixu.all_slots" to GuixuVisionCoreMachine.SNAP_SLOTS,
        "guixu.mount_slots" to mountSlots, "guixu.base_yield" to baseYield, "guixu.full_yield" to matterYield,
        "guixu.full_field_yield" to matterYield + peak.extraOutput(),
        "guixu.full_matrix_yield" to matterYield + matrix.extraOutput(),
        "guixu.matter_level" to matterMaximum, "guixu.peak_parallel" to peak.parallelMultiplier(),
        "guixu.first_threshold" to GuixuContainmentBonus.STANDARD_STABILITY,
        "guixu.second_threshold" to GuixuContainmentBonus.ELEVATED_STABILITY,
        "guixu.lock_seconds" to lock, "guixu.supply_base" to GuixuContainmentField.BASE_SPACETIME_MB
    )

    @JvmStatic fun text(key: String, vararg args: Any): Component = Component.translatable(TEXT + key, *args)

    @JvmStatic fun bonus(bonus: GuixuContainmentBonus): Component = text("bonus", bonus.parallelMultiplier(),
        decimal(bonus.durationMultiplier()), bonus.extraOutput(), decimal(bonus.energyMultiplier()), bonus.matterCountMultiplier())

    @JvmStatic fun decimal(value: Double): String = java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

    private fun tier(stability: Float) = GuixuContainmentBonus.of(GuixuContainmentField.Status.CONTAINED, stability)
}
