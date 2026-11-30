package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchWorkspace.Companion.label
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchWorkspace.Companion.stage
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import java.math.BigInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal class StellarResearchReadout {
    data class Condition(val key: String, val title: Component, val current: BigInteger, val target: BigInteger,
                         val technology: String? = null, val stageNumber: Boolean = false) {
        val missing = StellarResearchTerminalNumbers.deficit(current, target)
        val ready = missing.signum() == 0
        val progress = if (stageNumber && !ready) 0 else StellarResearchTerminalNumbers.permille(current, target)
        private fun display(value: BigInteger): Any =
            if (stageNumber) stageName(value) else StellarResearchWorkspace.format(value)
        val values = if (ready) label("v4.condition_met", display(current), display(target))
            else label("v4.condition_missing", display(current), display(target), StellarResearchWorkspace.format(missing))
    }

    data class Summary(val balance: BigInteger, val conditions: List<Condition>, val promotion: List<Condition>,
                       val promotionCost: BigInteger, val promotionMissing: BigInteger,
                       val batch: Int, val batchCost: BigInteger, val maxCost: BigInteger)

    private var state: CompoundTag? = null
    private var engineering: CompoundTag? = null
    private var selection: StellarResearchCanvas.Selection? = null
    private var cached: Summary? = null
    private val identity = motion().animation(Spring.PANEL, 1f)
    private var technology = ""
    private var status = ""
    private var structureFrom = 0.0
    private var structureTo = 0.0
    private val confirmation = HashMap<String, Long>()
    private val completed = HashSet<String>()
    private val capacity = HashMap<String, CountTransition>()

    private class CountTransition(var target: BigInteger, var started: Long) {
        var initial = target
        fun value(now: Long) = StellarResearchTerminalNumbers.interpolate(initial, target, now - started, 210)
    }

    fun update(canvas: StellarResearchCanvas, node: StellarResearchCanvas.Selection, state: CompoundTag,
               engineering: CompoundTag, nextStage: Boolean, now: Long): Summary {
        if (this.state === state && this.engineering === engineering && selection === node) return requireNotNull(cached)
        this.state = state
        this.engineering = engineering
        selection = node
        val tech = node.technology
        val balance = state.getString("research").toBigInteger()
        val gate = canvas.graph.landmark(tech.stage())?.id?.takeUnless { it == node.id }
        val conditions = buildList {
            add(Condition("stage", label("v4.stage"), state.getInt("stage").toBigInteger(), tech.stage().toBigInteger(), gate, true))
            add(Condition("structure", label("v4.operating"), state.getInt("operating").toBigInteger(), tech.stage().toBigInteger(), stageNumber = true))
            add(Condition("tier", label("v4.tech_tier"), state.getInt("operatingTier").toBigInteger(), tech.tier().toBigInteger()))
            add(Condition("points", label("v4.points"), balance, node.cost))
            if (tech.effect() == "parallel" && tech.growth() > 0 && state.getInt("operating") >= tech.stage()) {
                val parallel = state.getLong("theoretical").toBigInteger()
                val limit = state.getLong("parallelCap").toBigInteger()
                val headroom = if (parallel.signum() > 0) StellarResearchTerminalNumbers.deficit(parallel, limit) else BigInteger.ZERO
                add(Condition("headroom", label("v4.tech_cap"), headroom, BigInteger.ONE))
            }
            for (id in tech.prerequisites()) add(Condition("tech_$id", StellarResearchCanvas.name(id),
                canvas.level(id).toBigInteger(), BigInteger.ONE, id))
        }
        val cost = if (nextStage) engineering.getString("cost").toBigInteger() else BigInteger.ZERO
        val promotion = if (nextStage) buildList {
            add(Condition("promotion_points", label("v4.promotion_points"), balance, cost))
            for (entry in engineering.getList("roles", Tag.TAG_COMPOUND.toInt())) {
                val role = entry as CompoundTag
                val key = role.getString("role")
                add(Condition("role_$key", StellarResearchWorkspace.evolution("engineering.role.$key"),
                    role.getInt("qualified").toBigInteger(), role.getInt("needed").toBigInteger()))
            }
        } else emptyList()
        if (technology != node.id) {
            confirmation.clear()
            completed.clear()
        } else {
            for (entry in conditions + promotion) if (entry.ready && entry.key !in completed) confirmation[entry.key] = now
        }
        completed.clear()
        for (entry in conditions + promotion) if (entry.ready) completed += entry.key else confirmation.remove(entry.key)
        val batch = minOf(10, node.maximum)
        return Summary(balance, conditions, promotion, cost, StellarResearchTerminalNumbers.deficit(balance, cost),
            batch, tech.cost(node.level, batch), tech.cost(node.level, node.maximum)).also { cached = it }
    }

    fun confirmation(key: String, ready: Boolean, now: Long, reduced: Boolean): Double {
        if (!ready || reduced) return 1.0
        val start = confirmation[key] ?: return 1.0
        return ((now - start) / 290.0).coerceIn(0.0, 1.0)
    }

    fun projected(card: StellarResearchComparison.Metric, now: Long, reduced: Boolean): Component {
        val target = card.afterCount ?: return card.after
        val previous = capacity.getOrPut(card.key) { CountTransition(target, now) }
        if (previous.target != target || reduced) {
            previous.initial = if (reduced) target else previous.value(now)
            previous.target = target
            previous.started = now
        }
        val value = previous.value(now)
        return if (value == target) card.after else Component.literal(StellarResearchWorkspace.format(value))
    }

    fun identity(g: GuiGraphics, node: StellarResearchCanvas.Selection, host: StellarResearchGraph.Node,
                 pending: Boolean, x: Int, y: Int, size: Int, now: Long, reduced: Boolean): ResearchArea {
        val key = if (pending) "pending" else node.status
        val switched = technology != node.id
        var progress = identity.sample(now, reduced).toDouble()
        if (switched || status != key) {
            structureFrom += (structureTo - structureFrom) * progress
            structureTo = when (key) {
                "complete", "capped" -> 1.0
                "available", "repeatable" -> .76
                "pending" -> .50
                else -> .18
            }
            technology = node.id
            status = key
            identity.snapTo(if (reduced) 1f else 0f)
            if (!reduced) identity.blendTo(1f, now, 0, 310, SMOOTHSTEP)
            progress = identity.value().toDouble()
        }
        val color = when (key) {
            "complete", "capped" -> StellarResearchWorkspace.GOLD
            "pending" -> StellarResearchWorkspace.CYAN
            else -> host.branch.color
        }
        val opening = structureFrom + (structureTo - structureFrom) * progress
        val reveal = .60 + progress * .40
        StellarResearchVectors.control(g, "insignia", x.toDouble(), y.toDouble(), size.toDouble(), color, opening, reveal)
        val inset = size * (.27 - .08 * opening)
        val icon = if (StellarResearchVectors.hasIcon(node.id)) node.id else host.branch.icon
        val side = size - inset * 2
        StellarResearchVectors.iconPath(g, icon, x + inset, y + inset, side, 255, 1.0)
        return ResearchArea(x + inset, y + inset, x + size - inset, y + size - inset)
    }

    fun reset() {
        state = null
        engineering = null
        selection = null
        cached = null
        technology = ""
        status = ""
        completed.clear()
        confirmation.clear()
        capacity.clear()
        identity.snapTo(1f)
    }

    fun close() = identity.close()

    companion object {
        private val dial = DoubleArray(48) { i ->
            val angle = i / 2 * (PI * 2 / 24) - PI / 2
            if (i % 2 == 0) cos(angle) else sin(angle)
        }

        fun gauge(g: GuiGraphics, x: Double, y: Double, value: Float, color: Int) {
            val ink = ResearchInk(g)
            ink.outline(dial, x, y, 7.0, 0xff3b515c.toInt(), 1.1)
            ink.outline(dial, x, y, 7.0, color, 1.15, segments = (value.coerceIn(0f, 1f) * 24).toInt())
        }

        private fun stageName(value: BigInteger): Any =
            if (value.signum() < 0) label("v4.uncertified") else stage(value.toInt())
    }
}
