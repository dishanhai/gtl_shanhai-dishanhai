package com.dishanhai.gt_shanhai.common.machine.primordial.guixu

import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text
import net.minecraft.network.chat.Component

/** Read-only status labels shared by the projection, Jade and the machine terminal. */
object GuixuStatusDisplay {
    private val operationKeys = listOf("idle", "processing", "generating", "blocked")

    enum class Alert {
        LOCKED, UNSTABLE, BLOCKED
    }

    @JvmStatic fun operationKey(formed: Boolean, status: GuixuArStatus): String = when {
        !formed -> "disabled"
        !status.known() -> "unknown"
        !status.enabled() -> "disabled"
        else -> operationKeys[status.operation()]
    }

    @JvmStatic fun operation(formed: Boolean, status: GuixuArStatus): Component =
        text("operation.${operationKey(formed, status)}")

    @JvmStatic fun installed(status: GuixuArStatus): Int =
        status.localModules() + status.remoteModules() + status.echoModules()

    @JvmStatic fun alert(formed: Boolean, status: GuixuArStatus): Alert? = when {
        !formed || !status.known() -> null
        status.lockSeconds() > 0 -> Alert.LOCKED
        status.containment() == GuixuContainmentField.Status.UNSTABLE.ordinal -> Alert.UNSTABLE
        status.enabled() && status.operation() == GuixuOperationState.BLOCKED.ordinal -> Alert.BLOCKED
        else -> null
    }

    @JvmStatic fun diagnostic(alert: Alert, status: GuixuArStatus): Component = when (alert) {
        Alert.LOCKED -> text("locked", status.lockSeconds())
        Alert.UNSTABLE -> text("field_state.unstable")
        Alert.BLOCKED -> text("operation.blocked")
    }

    @JvmStatic fun guidance(alert: Alert): Component = when (alert) {
        Alert.LOCKED, Alert.UNSTABLE -> text("industrial.inspect_field")
        Alert.BLOCKED -> text("industrial.inspect_production")
    }
}
