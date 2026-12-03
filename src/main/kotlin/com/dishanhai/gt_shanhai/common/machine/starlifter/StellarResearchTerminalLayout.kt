package com.dishanhai.gt_shanhai.common.machine.starlifter

import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

internal class StellarResearchTerminalLayout(left: Int, top: Int, paneWidth: Int, height: Int, document: Boolean) {
    val x = left + 6
    val y = top + 5
    val width = (paneWidth - 12).coerceAtLeast(1)
    private val fullNavHeight = if (width >= 330) 17 else 32
    private val fullAccountingHeight = if (width >= 142) 47 else 27
    val compact = height - (5 + 49 + fullNavHeight + 19 + fullAccountingHeight + 4) < 64
    val expandedActions = !compact && width >= 142
    val identitySize = if (compact) 24 else 33
    val navY = y + if (compact) 28 else 49
    val bodyTop = navY + if (compact) 17 else fullNavHeight
    val primaryY = top + height - 19
    val secondaryY = primaryY - 16
    val accountingY = primaryY - if (compact) 12 else fullAccountingHeight
    val bodyBottom = maxOf(bodyTop + 1, accountingY - 4)
    val bodyWidth = if (document) minOf(width, 640) else width

    companion object {
        // Move the floating pane below the header gradually instead of losing a header's worth of space at once.
        @JvmStatic
        fun inspectorTop(screenHeight: Int, headerBottom: Int) =
            (screenHeight - 198).coerceIn(6, headerBottom + 4)
    }
}

internal class StellarEngineeringWorkspaceLayout(private val width: Int, private val height: Int,
                                                  private val navigationOpen: Boolean, private val inspectorOpen: Boolean,
                                                  private val inspectorFraction: Double?, private val immersive: Boolean) {
    private val compact = height < 178
    private val top = if (immersive) 24 else if (compact) 36 else 48
    private val bottom = if (immersive) height else height - if (compact) 40 else 48
    val header = rectangle(0, 0, width, top)
    val footer = rectangle(0, bottom, width, height)
    val rail = width < 510 || !navigationOpen
    private val railWidth = if (immersive) 0 else if (rail) 23 else (width / 5).coerceIn(98, 162)
    val navigation = rectangle(0, top, railWidth, bottom).takeUnless { immersive }
    val floatingInspector = width < 510
    private val inspectorWidth = if (immersive || !inspectorOpen) 0 else if (floatingInspector) minOf(width - 27, 176)
        else ((inspectorFraction ?: .25) * width).toInt().coerceIn(138, minOf(320, width - railWidth - 210))
    val inspector = if (inspectorWidth > 0) rectangle(width - inspectorWidth, top, width, bottom) else null
    val center = rectangle(railWidth, top, width - if (floatingInspector) 0 else inspectorWidth, bottom)

    fun matches(width: Int, height: Int, navigationOpen: Boolean, inspectorOpen: Boolean, inspectorFraction: Double?,
                immersive: Boolean) = width == this.width && height == this.height && navigationOpen == this.navigationOpen &&
        inspectorOpen == this.inspectorOpen && inspectorFraction == this.inspectorFraction && immersive == this.immersive

    private fun rectangle(left: Int, top: Int, right: Int, bottom: Int) =
        ResearchArea(left.toDouble(), top.toDouble(), right.toDouble(), maxOf(top + 1, bottom).toDouble())
}

internal object StellarResearchTerminalNumbers {
    private val THOUSAND = BigInteger.valueOf(1000)
    enum class Notation { AUTO, EXACT, SCIENTIFIC, ENGINEERING }

    fun display(amount: BigInteger, mode: Notation): String {
        val digits = amount.abs().toString()
        if (mode == Notation.EXACT || mode == Notation.AUTO && digits.length <= 7)
            return StellarResearchWorkspace.format(amount)
        val exponent = digits.length - 1
        val integral = if (mode == Notation.ENGINEERING) exponent % 3 + 1 else 1
        val fraction = digits.substring(integral, minOf(digits.length, integral + 3)).trimEnd('0')
        val sign = if (amount.signum() < 0) "-" else ""
        return sign + digits.substring(0, integral) + (if (fraction.isBlank()) "" else ".$fraction") +
            "e" + (exponent - integral + 1)
    }

    fun deficit(current: BigInteger, target: BigInteger): BigInteger = (target - current).max(BigInteger.ZERO)

    fun permille(current: BigInteger, target: BigInteger): Int = when {
        target.signum() <= 0 || current >= target -> 1000
        current.signum() <= 0 -> 0
        else -> (current * THOUSAND / target).toInt()
    }

    fun fraction(value: BigDecimal, scale: BigDecimal): Float =
        if (scale.signum() == 0) 0f else value.abs().divide(scale, 6, RoundingMode.DOWN).toFloat()

    fun ratio(before: BigDecimal, after: BigDecimal): BigDecimal? =
        if (before.signum() == 0) null else after.divide(before, 2, RoundingMode.HALF_UP)

    fun interpolate(before: BigInteger, after: BigInteger, elapsed: Long, duration: Long): BigInteger {
        if (elapsed >= duration || before == after) return after
        if (elapsed <= 0) return before
        return before + (after - before) * BigInteger.valueOf(elapsed) / BigInteger.valueOf(duration)
    }
}
