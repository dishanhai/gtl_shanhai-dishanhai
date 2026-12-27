package com.dishanhai.gt_shanhai.common.machine.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import java.security.MessageDigest
import java.util.HexFormat

/** Order is part of the persisted account schema. Only exact, untagged registry IDs are accepted. */
enum class LiftSupply(val id: String) {
    TITANIUM("gtceu:titanium_ingot"),
    POLYETHYLENE("gtceu:polyethylene"),
    COPPER("minecraft:copper_ingot"),
    GLASS("minecraft:glass"),
    SENSOR("gtceu:uhv_sensor"),
    FIELD("gtceu:uev_field_generator"),
    PUMP("gtceu:uhv_electric_pump"),
    PIPE("gtceu:normal_optical_pipe"),
    PLATINUM("gtceu:raw_platinum"),
    MONAZITE("gtceu:raw_monazite"),
    BASTNASITE("gtceu:raw_bastnasite"),
    SCHEELITE("gtceu:raw_scheelite"),
    WATER("gtceu:distilled_water"),
    EU("eu")
}

enum class LiftProduct(val id: String, val pieces: Int) {
    IRON("minecraft:raw_iron", 64), NICKEL("gtceu:raw_nickel", 48), COPPER("minecraft:raw_copper", 16)
}

/** One tariff per physical layout. No recipe lookup, overclocking, research multipliers or SU. */
class HelioliftTariff private constructor(val tier: Tier) {
    val layout: HelioliftLayout = HelioliftLayout.of(tier)
    val beams = layout.beams().size
    val ranks = when (tier) {
        Tier.STANDARD -> 1
        Tier.AB -> 3
        Tier.O -> 12
    }
    val slots = beams * ranks
    val quota = slots * 7_200
    val waterRate = (0 until ranks).sumOf { weight(it) } * beams
    val power = UNIT * waterRate
    val fabrication = UNIT * 20 * layout.size()
    val fingerprint: String
    private val shell = LongArray(LiftSupply.entries.size)

    init {
        shell[LiftSupply.TITANIUM.ordinal] = layout.size().toLong()
        shell[LiftSupply.POLYETHYLENE.ordinal] = 144L * layout.size()
        for (i in 0 until layout.size()) {
            when (layout.material(i)) {
                "port", "circuit", "flare", "red", "node" -> shell[LiftSupply.COPPER.ordinal] += 2L
                "amber", "ice", "violet" -> shell[LiftSupply.GLASS.ordinal]++
            }
        }
        val path = "/data/gt_shanhai/heliolift/${tier.name.lowercase()}.bin.gz"
        val file = requireNotNull(HelioliftLayout::class.java.getResourceAsStream(path))
        fingerprint = file.use { HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(it.readBytes())) }
    }

    fun nextLimit(unlocked: Int): Int = when {
        unlocked < beams -> beams
        unlocked < 3 * beams -> minOf(slots, 3 * beams)
        else -> slots
    }

    fun powerBill(count: Int): Long {
        require(count in 0..slots)
        return fabrication + SLOT_EU * count
    }

    fun shellCost(key: LiftSupply): Long = shell[key.ordinal]

    /** Cumulative ceilings telescope. In particular 72 O slots cost exactly 384 scheelite. */
    fun installation(key: LiftSupply, count: Int): Long {
        require(count in 0..slots)
        val first = minOf(count, beams).toLong()
        val second = (count - beams).coerceIn(0, 2 * beams).toLong()
        val third = maxOf(0L, count - 3L * beams)
        return when (key) {
            LiftSupply.SENSOR -> 4L * count
            LiftSupply.FIELD -> 2L * count
            LiftSupply.PUMP -> 16L * count
            LiftSupply.PIPE -> 32L * count
            LiftSupply.PLATINUM -> first * 96 / beams + second * 18 + third * 16
            LiftSupply.MONAZITE, LiftSupply.BASTNASITE -> second * 12 + third * 8
            LiftSupply.SCHEELITE -> (third * 16 + 2) / 3
            else -> shellCost(key)
        }
    }

    fun service(key: LiftSupply): Boolean = when (key) {
        LiftSupply.PLATINUM -> true
        LiftSupply.MONAZITE, LiftSupply.BASTNASITE -> tier != Tier.STANDARD
        LiftSupply.SCHEELITE -> tier == Tier.O
        else -> false
    }

    companion object {
        const val SCHEMA = 1
        const val UNIT = 524_288L
        const val SLOT_EU = 301_989_888_000L
        const val DURATION = 240
        const val PACK = 60
        private val prices = Tier.entries.map { lazy { HelioliftTariff(it) } }

        @JvmStatic fun of(tier: Tier): HelioliftTariff = prices[tier.ordinal].value
        @JvmStatic fun weight(rank: Int): Int = when (rank) {
            0 -> 5
            1, 2 -> 6
            in 3..11 -> 7
            else -> error("Invalid Heliolift rank")
        }
    }
}
