package com.dishanhai.gt_shanhai.common.machine.starlifter

import java.math.BigInteger
import java.util.random.RandomGenerator

internal object StellarLegacyReward {
    const val TOTAL_WEIGHT = 1_000_000

    enum class Tier(val weight: Int) {
        ORDINARY(580_001), ADVANCED(250_000), HIGH(100_000), TRANSDIMENSIONAL(40_000),
        UNIVERSAL(9_000), SINGULARITY(999), ASCENSION(20_000);

        companion object {
            @JvmStatic
            fun at(roll: Int): Tier {
                require(roll in 0 until TOTAL_WEIGHT) { "Stellar legacy roll outside pool" }
                var position = roll
                for (tier in entries) {
                    if (position < tier.weight) return tier
                    position -= tier.weight
                }
                error("Incomplete stellar legacy pool")
            }
        }
    }

    @JvmRecord
    data class Grant(val stage: Int, val technologies: List<String>, val points: BigInteger) {
        fun benefits(previousStage: Int) = stage > previousStage || technologies.isNotEmpty() || points.signum() > 0
    }

    @JvmStatic
    fun hasBenefit(rules: StellarEvolutionRules, progress: StellarEvolutionProgress): Boolean =
        progress.stage() < rules.stages().lastIndex || rules.technologies().any { (id, tech) ->
            progress.level(id) == 0 || tech.growth() > 0
        }

    @JvmStatic
    fun plan(tier: Tier, rules: StellarEvolutionRules, progress: StellarEvolutionProgress, random: RandomGenerator): Grant {
        val current = progress.stage()
        val target = minOf(rules.stages().lastIndex, when (tier) {
            Tier.ORDINARY, Tier.ADVANCED -> current
            Tier.HIGH -> current + 1
            Tier.TRANSDIMENSIONAL -> current + random.nextInt(2, 4)
            Tier.UNIVERSAL -> current + random.nextInt(4, 7)
            Tier.SINGULARITY -> maxOf(current, 13)
            Tier.ASCENSION -> rules.stages().lastIndex
        }).coerceAtLeast(current)
        val unlocked = linkedSetOf<String>()
        val visited = HashSet<String>()
        fun include(id: String) {
            if (!visited.add(id)) return
            rules.technologies().getValue(id).prerequisites().forEach(::include)
            if (progress.level(id) == 0) unlocked += id
        }
        for (stage in current + 1..target) include(rules.stages()[stage].prerequisite())
        if (tier == Tier.ASCENSION) {
            rules.technologies().keys.sorted().filter { rules.technologies().getValue(it).growth() == 0 }.forEach(::include)
        }
        val count = when (tier) {
            Tier.ORDINARY -> 1
            Tier.ADVANCED -> random.nextInt(2, 5)
            else -> 0
        }
        repeat(count) {
            val candidates = rules.technologies().filter { (id, tech) ->
                tech.growth() == 0 && tech.stage() <= current && progress.level(id) == 0 && id !in unlocked &&
                        tech.prerequisites().all { progress.level(it) > 0 || it in unlocked }
            }.keys.sorted()
            if (candidates.isNotEmpty()) unlocked += candidates[random.nextInt(candidates.size)]
        }
        val conversions = if (count > 0) count - unlocked.size else if (target == current && unlocked.isEmpty()) 1 else 0
        val points = if (conversions > 0) fallback(rules, progress, tier) * BigInteger.valueOf(conversions.toLong()) else BigInteger.ZERO
        return Grant(target, unlocked.toList(), points)
    }

    private fun fallback(rules: StellarEvolutionRules, progress: StellarEvolutionProgress, tier: Tier): BigInteger {
        val base = rules.technologies().mapNotNull { (id, tech) ->
            val level = progress.level(id)
            if (tech.stage() <= progress.stage() && (level == 0 || tech.growth() > 0)) tech.cost(level, 1) else null
        }.minOrNull()
        if (base == null && !hasBenefit(rules, progress)) return BigInteger.ZERO
        val value = base ?: BigInteger.ONE
        if (tier < Tier.HIGH) return value
        val stage = rules.stages()[minOf(progress.stage(), rules.stages().lastIndex)]
        return maxOf(stage.cost(), value) * BigInteger.valueOf(tier.ordinal - 1L)
    }
}
