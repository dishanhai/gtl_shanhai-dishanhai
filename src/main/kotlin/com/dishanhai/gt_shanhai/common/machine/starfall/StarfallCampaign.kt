package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.*
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.SYSTEMS
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import java.util.Random
import java.util.UUID

/** One operator's remote chart. The simulation never resolves a target into world coordinates. */
internal class StarfallCampaign(val owner: UUID, val seed: Long) {
    var sector = 1
    var known = 3
    var points = 0
    var revision = 0L
    var pending: StarfallTransfer? = null
    val tech = IntArray(Tech.values().size)
    val loot = IntArray(Reward.values().size)
    var nodes = generate()
    val stations = linkedMapOf<StarfallSite, StarfallStation>()

    private fun generate(): Array<Node> {
        val rng = Random(seed xor (sector * -7046029254386353131L))
        val first = rng.nextInt(7)
        return Array(SYSTEMS) { i ->
            val rings = when (i) {
                0, 2 -> 0
                1 -> 4
                8 -> 8
                else -> rng.nextInt(9)
            }
            Node(i, (first + i * 3) % 7, rings, 3 + rng.nextInt(3), 0, 0,
                i == 0 || i == 2 || rng.nextBoolean(), i == 2 || i == 7, false, 0, false, Fate.NORMAL)
        }
    }

    fun level(t: Tech) = tech[t.ordinal]
    fun planetLimit() = 2 + minOf(level(Tech.TARGETING), 3)
    fun systemLimit() = 1 + maxOf(0, level(Tech.TARGETING) - 3)
    fun research() = Tech.values().map { Research(it, level(it), price(it), it == Tech.RANGE) }
    fun rewards() = Reward.values().map { Loot(it, loot[it.ordinal]) }
    private fun price(t: Tech) = if (level(t) == t.max()) 0 else 1 + level(t)
    private fun inFlight() = stations.values.any { it.reserving() }

    /** All orbits in a system share its rings. Reserve the whole system, including range hits. */
    fun reserved(except: StarfallStation? = null): Int {
        var mask = 0
        for (station in stations.values) if (station !== except && station.reserving()) {
            val plan = station.plan!!
            mask = mask or routes(plan.targets(), plan.range())
        }
        return mask
    }

    /** One disjoint route per cancellable order. No coordinates or foreign campaigns leave the server. */
    fun remoteOrders(local: StarfallStation): Map<Int, StarfallStation> {
        if (local.campaign !== this || local.phase != Phase.IDLE) return emptyMap()
        return stations.values.filter { it !== local && it.reserving() && it.phase != Phase.TRANSIT }
            .associateBy { station -> station.plan!!.let { routes(it.targets(), it.range()) } }
    }

    fun chart(): List<Node> {
        val locks = reserved()
        return nodes.mapIndexed { i, n ->
            when {
                i >= known -> Node(i, 0, 0, 0, 0, 0, false, false, false, 0, false, Fate.NORMAL)
                locks and (1 shl i) != 0 -> n.update(locked = true)
                else -> n
            }
        }
    }

    fun survey(pay: () -> Notice): Notice {
        if (known == SYSTEMS) return Notice.FINISH
        if (nodes[0].crisis()) return Notice.CRISIS
        if (inFlight()) return Notice.BUSY
        val result = pay()
        if (result != Notice.NONE) return result
        known++
        revision++
        return Notice.SURVEYED
    }

    fun archiveBlocked(): Notice {
        if (known != SYSTEMS) return Notice.FINISH
        if (stations.values.any { it.phase != Phase.IDLE }) return Notice.BUSY
        if (sector == Int.MAX_VALUE) return Notice.CAPACITY
        return Notice.NONE
    }

    fun archive(): Notice {
        val reason = archiveBlocked()
        if (reason != Notice.NONE) return reason
        sector++
        known = 3
        nodes = generate()
        stations.values.forEach { it.receipt = null }
        revision++
        return Notice.ARCHIVED
    }

    fun learn(id: Int, prediction: () -> Boolean): Notice {
        val t = Tech.values().getOrNull(id) ?: return Notice.INVALID
        if (inFlight()) return Notice.BUSY
        val cost = price(t)
        if (cost == 0) return Notice.FINISH
        if (points < cost) return Notice.POINTS
        if (t == Tech.RANGE && !prediction()) return Notice.PREDICTION
        points -= cost
        tech[id]++
        revision++
        return Notice.LEARNED
    }

    fun claim(id: Int, deliver: (Reward, Int) -> Boolean): Notice {
        val reward = Reward.values().getOrNull(id) ?: return Notice.INVALID
        val amount = minOf(64, loot[id])
        if (amount == 0) return Notice.UNAVAILABLE
        if (!deliver(reward, amount)) return Notice.INVENTORY
        loot[id] -= amount
        revision++
        return Notice.CLAIMED
    }

    data class Quote(val reason: Notice, val plan: Plan? = null)

    fun quote(order: StarfallOrder, except: StarfallStation? = null): Quote {
        val p = order.program()
        val direct = order.targets()
        if (order.action() != Action.PREVIEW && order.action() != Action.FIRE ||
            direct.isEmpty() || direct.size != direct.distinct().size || order.value() != 0 ||
            order.range() !in 0..5 || order.range() > 0 && (p.planetary() || p.terminal())) return Quote(Notice.INVALID)
        if (order.range() > level(Tech.RANGE) || p == Program.SACRIFICE && level(Tech.SHROUD) == 0 ||
            p == Program.STRANGE && level(Tech.SUPERNOVA) == 0) return Quote(Notice.RESEARCH)
        if (direct.size > (if (p.planetary()) planetLimit() else systemLimit())) return Quote(Notice.CAPACITY)
        for (target in direct) {
            if (!target.valid() || p.planetary() != (target.planet() >= 0)) return Quote(Notice.INVALID)
            if (target.system() >= known) return Quote(Notice.UNKNOWN)
            if (!eligible(p, target)) return Quote(Notice.UNAVAILABLE)
        }
        val targets = linkedSetOf<Target>()
        targets.addAll(direct)
        val routeMask = routes(direct, order.range())
        if (order.range() > 0) for (i in 0 until known) {
            val target = Target(i, -1)
            if (routeMask and (1 shl i) != 0 && eligible(p, target)) targets.add(target)
        }
        val locks = reserved(except)
        if (routeMask and locks != 0) return Quote(Notice.LOCKED)

        // Determine interception in selection order, against a private copy, before quoting a salvo.
        val rings = IntArray(SYSTEMS) { nodes[it].rings() }
        val hits = targets.map { target ->
            val i = target.system()
            val required = if (p.planetary()) 1 else 4
            if (rings[i] >= required) {
                rings[i] -= required
                Hit(target, true, rings[i], Fate.NORMAL, null, 0)
            } else forecast(p, target, rings[i])
        }
        // Admit new orders only if every outstanding result fits, including simultaneous shots.
        val allHits = stations.values.filter { it !== except && it.reserving() }.flatMap { it.plan!!.hits() } + hits
        if (points.toLong() + allHits.size * 3 > Int.MAX_VALUE ||
            Reward.values().any { r -> loot[r.ordinal].toLong() + (pending?.reserved(r) ?: 0) +
                allHits.sumOf { if (it.reward() == r) it.amount() else 0 } > Int.MAX_VALUE })
            return Quote(Notice.CAPACITY)
        val n = targets.size
        val base = if (p.planetary()) 64 else 320
        val matter = (base * n * (100 - 5 * level(Tech.TUNING)) + 99) / 100
        val ticks = 120 * (2 + p.weight * n)
        val seconds = if (hits.any { it.intercepted() }) (if (p.planetary()) 36 else 360) else p.seconds
        val speed = 5 + level(Tech.MAINTENANCE)
        val cooldown = (seconds * 100 + speed - 1) / speed
        return Quote(Notice.PREVIEW, Plan(p, order.range(), direct, hits, matter, 64_000,
            if (p.terminal()) 102_400 * n else 0, ticks, cooldown))
    }

    private fun route(a: Int, b: Int) = b in 0 until known && !nodes[a].sealed() && !nodes[b].sealed()

    // Reserve intermediate lanes as well. An isolation order cannot cut a quoted route in flight.
    private fun routes(direct: List<Target>, range: Int): Int {
        var mask = 0
        for (origin in direct) {
            mask = mask or (1 shl origin.system())
            for (step in intArrayOf(-1, 1)) {
                var at = origin.system()
                for (hop in 1..range) {
                    if (!route(at, at + step)) break
                    at += step
                    mask = mask or (1 shl at)
                }
            }
        }
        return mask
    }

    private fun eligible(p: Program, target: Target): Boolean {
        val n = nodes[target.system()]
        if (n.fate() != Fate.NORMAL) return false
        return when (p) {
            Program.CRACK, Program.SHIELD -> target.planet() in 0 until n.planets() &&
                (n.broken() or n.protectedMask()) and (1 shl target.planet()) == 0
            Program.ISOLATE -> !n.sealed()
            Program.SHOCK -> n.fleet()
            else -> true
        }
    }

    private fun forecast(p: Program, target: Target, rings: Int): Hit {
        val n = nodes[target.system()]
        val base = 1 + n.intact()
        val yield = base + level(Tech.SUPERNOVA)
        fun result(fate: Fate, reward: Reward?, amount: Int) = Hit(target, false, rings, fate, reward, amount)
        return when (p) {
            Program.CRACK -> result(Fate.NORMAL, Reward.DEBRIS, 1)
            Program.SHOCK -> result(Fate.NORMAL, Reward.RELIC, 1)
            Program.FALL -> result(Fate.BLACK_HOLE, Reward.SINGULARITY, yield)
            Program.STRANGE -> result(if (n.spectrum() < 3) Fate.PULSAR else Fate.NEUTRON, Reward.NEUTRON, yield)
            Program.SACRIFICE -> result(Fate.SHROUD, Reward.SHROUD, base + level(Tech.SHROUD) - 1)
            else -> result(Fate.NORMAL, null, 0)
        }
    }

    /** A result is applied only on the pre-impact -> post-impact transition of the station. */
    fun impact(station: StarfallStation) {
        val plan = checkNotNull(station.plan)
        val frozen = reserved(station)
        val stormSeeds = mutableSetOf<Int>()
        val cleared = BooleanArray(known)
        var gained = 0
        for (hit in plan.hits()) {
            val i = hit.target().system()
            val n = nodes[i].update(rings = hit.ringsAfter())
            val orbit = if (hit.target().planet() < 0) 0 else 1 shl hit.target().planet()
            nodes[i] = if (hit.intercepted()) n else when (plan.program()) {
                Program.CRACK -> { gained++; n.update(broken = n.broken() or orbit) }
                Program.SHIELD -> { gained += 2; n.update(protected = n.protectedMask() or orbit, crisis = false) }
                Program.ISOLATE -> { gained++; n.update(sealed = true, crisis = false) }
                Program.SHOCK -> { gained += 2; cleared[i] = true; n.update(fleet = false, crisis = false) }
                Program.STORM -> { stormSeeds.add(i); n }
                else -> {
                    gained += 3
                    n.update(fate = hit.fate(), fleet = false, sealed = true, crisis = false, storm = 0,
                        broken = ((1 shl n.planets()) - 1) xor n.protectedMask())
                }
            }
            val reward = hit.reward() ?: continue
            loot[reward.ordinal] = Math.addExact(loot[reward.ordinal], hit.amount())
        }
        points = Math.addExact(points, gained)
        // The crisis moves one known lane per salvo. Suppression is measured in actions, never wall time.
        val calm = BooleanArray(known)
        for (i in stormSeeds) {
            calm[i] = true
            for (j in intArrayOf(i - 1, i + 1)) if (route(i, j)) calm[j] = true
        }
        val before = nodes.copyOf()
        for (i in 0 until known) {
            if (frozen and (1 shl i) != 0) continue
            val n = before[i]
            val storm = if (calm[i]) 3 else maxOf(0, n.storm() - 1)
            val spread = !cleared[i] && !n.sealed() && n.storm() == 0 && (n.broken() or n.protectedMask()) != (1 shl n.planets()) - 1 &&
                n.protectedMask() == 0 && intArrayOf(i - 1, i + 1).any { j ->
                    route(i, j) && !calm[j] && before[j].crisis() && before[j].storm() == 0
                }
            nodes[i] = n.update(storm = storm, crisis = storm == 0 && (n.crisis() || spread))
        }
        revision++
    }

    private fun Node.update(rings: Int = rings(), broken: Int = broken(), protected: Int = protectedMask(),
                            fleet: Boolean = fleet(), crisis: Boolean = crisis(), sealed: Boolean = sealed(),
                            storm: Int = storm(), locked: Boolean = locked(), fate: Fate = fate()) =
        Node(id(), spectrum(), rings, planets(), broken, protected, fleet, crisis, sealed, storm, locked, fate)
}
