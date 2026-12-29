package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.common.machine.MachineSaveFiles
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.*
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Target
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallSpearPulse.*
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard
import com.mojang.logging.LogUtils
import net.minecraft.SharedConstants
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.saveddata.SavedData
import net.minecraft.world.level.storage.LevelResource
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

/** Chart, debits, in-flight orders and unclaimed recoveries share the overworld's save boundary. */
internal class StarfallData : SavedData() {
    val campaigns = linkedMapOf<UUID, StarfallCampaign>()
    // Derived only from paid orders. A reconstructed console cannot evade the site's cooldown.
    val active = sortedMapOf<StarfallSite, StarfallStation>(compareBy({ it.dimension }, { it.position }))
    var writable = true
        private set
    private var unreadable: CompoundTag? = null

    fun station(owner: UUID, site: StarfallSite, seed: Long): StarfallStation {
        check(writable)
        val c = campaigns.getOrPut(owner) {
            setDirty()
            StarfallCampaign(owner, seed xor owner.mostSignificantBits xor owner.leastSignificantBits)
        }
        return c.stations.getOrPut(site) { StarfallStation(c, site) }
    }

    fun changed(s: StarfallStation) {
        if (s.phase == Phase.IDLE) active.remove(s.site, s)
        else check(active.putIfAbsent(s.site, s)?.let { it === s } != false)
        setDirty()
    }

    fun recall(local: StarfallStation, mask: Int, revision: Long): StarfallStation? {
        val c = local.campaign
        if (!writable || campaigns[c.owner] !== c || c.stations[local.site] !== local ||
            c.revision != revision || active.containsKey(local.site)) return null
        val remote = c.remoteOrders(local)[mask] ?: return null
        if (active[remote.site] !== remote || remote.control(Action.CANCEL, 0) != Notice.CANCELLED) return null
        changed(remote)
        return remote
    }

    override fun save(file: File) {
        if (!writable || !isDirty || !ReplaySaveGuard.allowsMutation()) return
        try {
            checkpoint(file.toPath())
        } catch (failure: Exception) {
            log.error("Could not save Starfall records. Retaining the dirty flag for retry.", failure)
        }
    }

    fun checkpoint(file: Path) {
        check(writable && ReplaySaveGuard.allowsMutation())
        val image = CompoundTag()
        image.put("data", save(CompoundTag()))
        image.putInt("DataVersion", SharedConstants.getCurrentVersion().dataVersion.version)
        MachineSaveFiles.writeAtomic(file, image)
        setDirty(false)
    }

    override fun save(tag: CompoundTag): CompoundTag {
        unreadable?.let { return it.copy() }
        check(writable)
        tag.putInt("version", VERSION)
        tag.put("operators", tags(campaigns.values) { c ->
            putUUID("owner", c.owner)
            putLong("seed", c.seed)
            putInt("sector", c.sector)
            putInt("known", c.known)
            putInt("points", c.points)
            putLong("revision", c.revision)
            putIntArray("tech", c.tech.copyOf())
            putIntArray("loot", c.loot.copyOf())
            c.pending?.let { put("transfer", it.save()) }
            put("chart", tags(c.nodes.asIterable()) { n ->
                putInt("spectrum", n.spectrum())
                putInt("rings", n.rings())
                putInt("planets", n.planets())
                putInt("broken", n.broken())
                putInt("protected", n.protectedMask())
                putBoolean("fleet", n.fleet())
                putBoolean("crisis", n.crisis())
                putBoolean("sealed", n.sealed())
                putInt("storm", n.storm())
                putString("fate", n.fate().name)
            })
            put("sites", tags(c.stations.values.filter {
                it.phase != Phase.IDLE || it.receipt != null || it.spectrum != 0
            }) { s ->
                putString("dimension", s.site.dimension.toString())
                putLong("position", s.site.position)
                putString("phase", s.phase.name)
                putInt("spectrum", s.spectrum)
                putInt("charged", s.charged)
                putInt("pulse", s.pulse)
                putInt("cooldown", s.cooldown)
                putLong("lastTick", s.lastTick)
                s.plan?.let { put("plan", writePlan(it)) }
                s.receipt?.let { put("receipt", writePlan(it)) }
            })
        })
        return tag
    }

    companion object {
        private const val VERSION = 1
        private const val NAME = "gt_shanhai_starfall"
        private val log = LogUtils.getLogger()

        fun file(server: MinecraftServer): Path = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("$NAME.dat")

        fun get(server: MinecraftServer): StarfallData = server.overworld().dataStorage.computeIfAbsent(
            ::load, {
                StarfallData().apply {
                    if (!Files.notExists(file(server))) {
                        writable = false
                        log.error("Starfall data could not be read. Retaining the existing file and disabling operations.")
                    }
                }
            }, NAME)

        private fun <T> tags(values: Iterable<T>, write: CompoundTag.(T) -> Unit) = ListTag().apply {
            for (v in values) add(CompoundTag().apply { write(v) })
        }

        private fun CompoundTag.entries(key: String, max: Int): List<CompoundTag> {
            val entries = getList(key, Tag.TAG_COMPOUND.toInt())
            require(entries.size <= max)
            return entries.map { it as CompoundTag }
        }

        private fun writePlan(p: Plan) = CompoundTag().apply {
            putString("program", p.program().name)
            putInt("range", p.range())
            putInt("matter", p.matter())
            putInt("space", p.spacetime())
            putInt("plasma", p.plasma())
            putInt("ticks", p.ticks())
            putInt("cooldown", p.cooldown())
            put("targets", tags(p.targets()) { putTarget(it) })
            put("hits", tags(p.hits()) { h ->
                putTarget(h.target())
                putBoolean("absorbed", h.intercepted())
                putInt("rings", h.ringsAfter())
                putString("fate", h.fate().name)
                h.reward()?.let { putString("reward", it.name) }
                putInt("amount", h.amount())
            })
        }

        private fun CompoundTag.putTarget(t: Target) {
            putInt("system", t.system())
            putInt("planet", t.planet())
        }

        private fun CompoundTag.target() = Target(getInt("system"), getInt("planet")).also { require(it.valid()) }

        private fun readPlan(t: CompoundTag): Plan {
            val p = Program.valueOf(t.getString("program"))
            val targets = t.entries("targets", StarfallOrder.MAX_SELECTION).map { it.target() }
            val hits = t.entries("hits", StarfallOrder.SYSTEMS).map { h ->
                Hit(h.target(), h.getBoolean("absorbed"), h.getInt("rings"), Fate.valueOf(h.getString("fate")),
                    if (h.contains("reward")) Reward.valueOf(h.getString("reward")) else null, h.getInt("amount"))
            }
            val plan = Plan(p, t.getInt("range"), targets, hits, t.getInt("matter"), t.getInt("space"),
                t.getInt("plasma"), t.getInt("ticks"), t.getInt("cooldown"))
            require(targets.isNotEmpty() && targets.size == targets.distinct().size &&
                hits.map { it.target() }.let { it.size == it.distinct().size && it.take(targets.size) == targets } &&
                hits.all { it.ringsAfter() in 0..8 && it.amount() in 0..9 &&
                    (it.reward() == null) == (it.amount() == 0) && (it.target().planet() >= 0) == p.planetary() })
            require(plan.range() in 0..5 && plan.matter() in 48..2880 && plan.spacetime() == 64_000 &&
                plan.ticks() == 120 * (2 + p.weight * hits.size) && plan.cooldown() in 180..7200 &&
                plan.plasma() == (if (p.terminal()) 102_400 * hits.size else 0))
            return plan
        }

        private fun readNode(i: Int, t: CompoundTag): Node {
            val n = Node(i, t.getInt("spectrum"), t.getInt("rings"), t.getInt("planets"), t.getInt("broken"),
                t.getInt("protected"), t.getBoolean("fleet"), t.getBoolean("crisis"), t.getBoolean("sealed"),
                t.getInt("storm"), false, Fate.valueOf(t.getString("fate")))
            require(n.planets() in 3..5 && n.spectrum() in 0..6 && n.rings() in 0..8 && n.storm() in 0..3)
            require(n.broken() and n.protectedMask() == 0 && (n.broken() or n.protectedMask()) in 0 until (1 shl n.planets()))
            require(n.fate() == Fate.NORMAL || n.sealed() && !n.crisis() && !n.fleet() && n.intact() == 0)
            return n
        }

        private fun readSite(c: StarfallCampaign, t: CompoundTag): StarfallStation {
            val site = StarfallSite(requireNotNull(ResourceLocation.tryParse(t.getString("dimension"))), t.getLong("position"))
            val s = StarfallStation(c, site)
            require(c.stations.put(site, s) == null)
            s.spectrum = t.getInt("spectrum")
            s.charged = t.getInt("charged")
            s.cooldown = t.getInt("cooldown")
            s.pulse = t.getInt("pulse")
            s.phase = Phase.valueOf(t.getString("phase"))
            s.lastTick = t.getLong("lastTick")
            if (t.contains("receipt")) s.receipt = readPlan(t.getCompound("receipt"))
            if (t.contains("plan")) s.plan = readPlan(t.getCompound("plan"))
            require(s.spectrum in 0..6 && s.lastTick in -1 until Long.MAX_VALUE)
            require((s.phase == Phase.IDLE) == (s.plan == null))
            val plan = s.plan
            if (plan == null) require(s.charged == 0 && s.pulse == 0 && s.cooldown == 0)
            else {
                require(s.lastTick >= 0 && s.charged in 1..plan.ticks())
                if (s.phase != Phase.COOLING) require(s.cooldown == 0)
                when (s.phase) {
                    Phase.CHARGING, Phase.PAUSED -> require(s.pulse == 0)
                    Phase.PULSE -> require(s.pulse in 0 until GATE_TICK && s.charged == plan.ticks())
                    Phase.TRANSIT -> require(s.pulse in GATE_TICK until DURATION_TICKS && s.charged == plan.ticks())
                    Phase.COOLING -> require(s.pulse == DURATION_TICKS && s.cooldown in 1..plan.cooldown() &&
                        s.charged == plan.ticks())
                    else -> error("invalid active site")
                }
                if (s.pulse >= IMPACT_TICK) require(s.receipt == plan)
            }
            return s
        }

        fun load(tag: CompoundTag): StarfallData = try {
            require(tag.getInt("version") == VERSION)
            val data = StarfallData()
            for (t in tag.entries("operators", 1_000_000)) {
                val c = StarfallCampaign(t.getUUID("owner"), t.getLong("seed"))
                require(data.campaigns.put(c.owner, c) == null)
                c.sector = t.getInt("sector")
                c.known = t.getInt("known")
                c.points = t.getInt("points")
                c.revision = t.getLong("revision")
                require(c.sector > 0 && c.known in 3..StarfallOrder.SYSTEMS && c.points >= 0 && c.revision in 0 until Long.MAX_VALUE)
                t.getIntArray("tech").copyInto(c.tech)
                t.getIntArray("loot").copyInto(c.loot)
                require(Tech.values().all { c.level(it) in 0..it.max() } && c.loot.all { it >= 0 })
                c.nodes = t.entries("chart", StarfallOrder.SYSTEMS).mapIndexed(::readNode).toTypedArray()
                require(c.nodes.size == StarfallOrder.SYSTEMS)
                for (record in t.entries("sites", 1_000_000)) {
                    val s = readSite(c, record)
                    if (s.phase != Phase.IDLE) require(data.active.put(s.site, s) == null)
                }
                if (t.contains("transfer")) c.pending = StarfallTransfer.load(t.getCompound("transfer"), c)
                for (s in c.stations.values) if (s.reserving()) {
                    val p = checkNotNull(s.plan)
                    val order = StarfallOrder(Action.FIRE, 0, p.program(), p.range(), p.targets())
                    require(c.quote(order, s).plan == p)
                }
            }
            // Exact round trip also catches absent, mistyped, truncated and unknown fields.
            require(data.save(CompoundTag()) == tag)
            data
        } catch (failure: RuntimeException) {
            log.error("Invalid Starfall save. Preserving original records and disabling operations.", failure)
            StarfallData().apply { writable = false; unreadable = tag.copy() }
        }
    }
}
