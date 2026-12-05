package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.client.gui.GuiGraphics
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import java.math.BigDecimal
import java.math.BigInteger
import java.util.Locale

/** Palette and client-side history for the live observation terminal. */
internal object StellarTerminalPresentation {
    const val SPACE = 0xff090e18.toInt()
    const val SURFACE = 0xff121e2d.toInt()
    const val CHROME = 0xff19283b.toInt()
    const val HOVER = 0xff233a50.toInt()
    const val RULE = 0xff30465a.toInt()
    const val INK = 0xffe0edf7.toInt()
    const val MUTED = 0xffa6b8cc.toInt()
    const val CYAN = 0xff80dbe9.toInt()
    const val GOLD = 0xffefc686.toInt()
    const val VIOLET = 0xffbaa3ee.toInt()
    const val GREEN = 0xff88d9b7.toInt()
    const val WARNING = 0xffefa76c.toInt()
    const val FAULT = 0xfff3918d.toInt()

    @JvmStatic
    fun accent(stage: StarLifterLifecycle.Stage): Int = when (stage) {
        StarLifterLifecycle.Stage.STANDBY, StarLifterLifecycle.Stage.DORMANT,
        StarLifterLifecycle.Stage.SHUTDOWN -> MUTED
        StarLifterLifecycle.Stage.ACTIVE -> CYAN
        StarLifterLifecycle.Stage.HIGH_LOAD, StarLifterLifecycle.Stage.LIMIT_LOAD,
        StarLifterLifecycle.Stage.OVERLOAD -> WARNING
        StarLifterLifecycle.Stage.EMERGENCY, StarLifterLifecycle.Stage.DEPLETED -> FAULT
        else -> GOLD
    }

    @JvmStatic
    fun compact(value: BigInteger): String = StellarResearchTerminalNumbers.display(
        value, StellarResearchTerminalNumbers.Notation.AUTO
    )

    @JvmStatic
    fun networkAccessible(star: CompoundTag, displayAmount: String): Component {
        if (!star.getBoolean("available")) return networkText("unavailable_target")
        val exhausted = star.getString("accessible") == "0" && star.getString("remaining") != "0"
        return networkText(if (exhausted) "open_layers_exhausted" else "accessible", displayAmount)
    }

    @JvmStatic
    fun networkAccessibleDetail(star: CompoundTag): Component {
        val accessible = star.getString("accessible")
        if (!star.getBoolean("available")) return networkText("unavailable_target")
        val locked = star.getString("remaining").toBigInteger() - accessible.toBigInteger()
        return if (locked.signum() > 0) networkText("accessible_detail", accessible, locked.toString())
            else networkText("accessible", accessible)
    }

    fun reserveCostLabel(network: CompoundTag): Component? {
        if (!network.contains("reserveCostBands", Tag.TAG_LIST.toInt())) return null
        return if (network.contains("theoreticalReserveCostPercent"))
            networkText("reserve_cost_theoretical", reserveMultiplier(network.getInt("theoreticalReserveCostPercent")))
        else networkText("reserve_cost")
    }

    @JvmStatic
    fun reserveCostDetail(network: CompoundTag): Component {
        val text = networkText("reserve_cost_rule")
        if (network.contains("theoreticalReserveCostPercent")) {
            text.append("\n").append(networkText("reserve_cost_at_theoretical",
                String.format(Locale.ROOT, "%,d", network.getLong("theoreticalParallel")),
                reserveMultiplier(network.getInt("theoreticalReserveCostPercent"))))
        }
        val bands = network.getList("reserveCostBands", Tag.TAG_COMPOUND.toInt())
        for (index in bands.indices) {
            val band = bands.getCompound(index)
            val minimum = String.format(Locale.ROOT, "%,d", band.getLong("minimum"))
            text.append("\n").append(networkText("reserve_cost_band", minimum, reserveMultiplier(band.getInt("percent"))))
        }
        return text
    }

    private fun reserveMultiplier(percent: Int): String = BigDecimal.valueOf(percent.toLong(), 2).stripTrailingZeros().toPlainString()

    private fun networkText(key: String, vararg args: Any) =
        Component.translatable(StarLifterTerminal.TEXT + "evolution.network." + key, *args)
}

internal class StellarTerminalHistory {
    private val samples = FloatArray(48) { Float.NaN }
    private var cursor = 0
    private var lastTick: Long? = null
    private var peak = 0L

    fun observe(tick: Long, current: Int, duration: Int, parallel: Long) {
        peak = maxOf(peak, parallel)
        val previous = lastTick
        if (previous != null && tick - previous in 0..3) return
        if (previous != null && (tick < previous || tick - previous >= samples.size * 4)) samples.fill(Float.NaN)
        samples[cursor] = if (duration > 0) (current.toFloat() / duration).coerceIn(0f, 1f) else Float.NaN
        cursor = (cursor + 1) % samples.size
        lastTick = tick
    }

    fun peakParallel(): Long = peak

    fun hasSamples(): Boolean = samples.any { !it.isNaN() }

    fun draw(graphics: GuiGraphics, x: Int, y: Int, width: Int, height: Int, color: Int) {
        for (index in samples.indices) {
            val sample = samples[(cursor + index) % samples.size]
            if (sample.isNaN()) continue
            val left = x + index * width / samples.size
            val right = x + (index + 1) * width / samples.size
            val point = y + height - 1 - (sample * (height - 1)).toInt()
            if (right > left) graphics.fill(left, point, right, point + 1, color)
        }
    }
}
