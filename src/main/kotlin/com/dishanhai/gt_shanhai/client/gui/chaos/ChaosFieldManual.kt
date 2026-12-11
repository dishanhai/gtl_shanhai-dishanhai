package com.dishanhai.gt_shanhai.client.gui.chaos

import net.minecraft.network.chat.Component
import java.math.BigInteger

/** A read-only notebook belonging to one terminal screen, never a second machine ledger. */
internal class ChaosTrial {
    internal data class Observation(val tick: Long, val completed: Long, val cursor: Int) {
        init { require(tick >= 0 && completed >= 0 && cursor in 0..63) }

        /** N completed samples plus a partial head. Keep the multiplication exact even at the ledger ceiling. */
        fun advancedFrom(earlier: Observation): BigInteger? {
            if (tick <= earlier.tick || completed < earlier.completed) return null
            val total = BigInteger.valueOf(completed - earlier.completed).shiftLeft(6)
                .add(BigInteger.valueOf((cursor - earlier.cursor).toLong()))
            return total.takeIf { it.signum() >= 0 }
        }
    }

    private var mark: Observation? = null
    private fun observation(live: TerminalTelemetry, nowMs: Long): Observation? {
        if (!live.valid(nowMs)) return null
        val done = live.number("completed")?.takeIf { it >= 0 } ?: return null
        val head = live.number("branchCursor")?.takeIf { it in 0L..63 } ?: return null
        return Observation(live.sampled, done, head.toInt())
    }

    fun baseline(): Observation? = mark
    fun current(live: TerminalTelemetry, nowMs: Long): Observation? = observation(live,nowMs)

    fun canCapture(live: TerminalTelemetry, nowMs: Long): Boolean =
        observation(live, nowMs)?.let { mark?.tick != it.tick } == true

    fun capture(live: TerminalTelemetry, nowMs: Long): Boolean {
        val next = observation(live, nowMs) ?: return false
        if (mark?.tick == next.tick) return false
        mark = next
        return true
    }

    fun rows(live: TerminalTelemetry, nowMs: Long): List<Component> {
        val old = mark ?: return listOf(manual("trial.empty"))
        val origin = manual("trial.mark", old.tick.toString(), old.completed.toString(), old.cursor)
        val now = observation(live, nowMs) ?: return listOf(origin, manual("trial.noWindow"))
        if (now.tick == old.tick) return listOf(origin, manual("trial.same"))
        val branches = now.advancedFrom(old) ?: return listOf(origin, manual("trial.invalid"))
        return listOf(origin, manual("trial.delta", (now.tick-old.tick).toString(), branches.toString(), (now.completed-old.completed).toString()))
    }
}

internal data class ChaosFieldPage(val title: Component, val lines: List<Component>)

private fun manual(key: String, vararg args: Any): Component = chaosText("manual.$key", *args)

internal object ChaosFieldManual {
    const val RESEARCH = 4
    const val COUNT = 6

    /** No research toll, stars/other machines/previous clicks never affect commissioning or production. */
    fun page(index: Int, live: TerminalTelemetry, nowMs: Long, trial: ChaosTrial): ChaosFieldPage {
        val current = live.valid(nowMs)
        val completed = if (current) live.number("completed")?.takeIf { it >= 0 } else null
        val chapter = index.coerceIn(0, COUNT-1)
        if (chapter == RESEARCH) return ChaosEngineeringResearch.page(live, nowMs)
        val key = if (chapter == COUNT-1) 4 else chapter
        val evidence = when (key) {
            0 -> listOf(when {
                !live.controllerCurrent(nowMs) || !live.data.contains("formed") -> manual("unreported")
                live.data.getBoolean("formed") -> manual("certified")
                else -> manual("checkStructure")
            })
            1 -> listOf(when {
                completed == null -> manual("unreported")
                completed > 0 -> manual("settled",completed.toString())
                !live.data.contains("computing") -> manual("unreported")
                live.data.getBoolean("computing") -> manual("observedWork")
                else -> manual("notYet")
            })
            2 -> listOf(when {
                completed == null -> manual("unreported")
                completed == 0L -> manual("noReceipt")
                else -> live.number("lastPaths")?.takeIf { it in 0L..64 }
                    ?.let { paths ->
                        val version = live.number("lastKernelVersion")?.takeIf { it == 1L || it == 2L }
                        val receipt = manual("paths", paths, completed.toString())
                        if (version == null) receipt else receipt.copy().append(" · v$version")
                    } ?: manual("unreported")
            })
            3 -> listOf(when {
                !live.controllerCurrent(nowMs) -> manual("unreported")
                live.operatorEvidence(nowMs)=="fault" -> manual("faultObserved")
                live.operatorEvidence(nowMs)=="structure" -> manual("checkStructure")
                else -> manual("noFaultAssertion")
            })
            else -> trial.rows(live, nowMs)
        }
        return ChaosFieldPage(manual("chapter.$key"), listOf(manual("purpose.$key"),manual("action.$key"),chaosText("shell.siteEvidence").withStyle(net.minecraft.ChatFormatting.BOLD))+evidence)
    }
}
