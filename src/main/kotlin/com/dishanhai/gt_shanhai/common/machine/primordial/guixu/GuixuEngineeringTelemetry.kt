package com.dishanhai.gt_shanhai.common.machine.primordial.guixu

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts.text
import com.gregtechceu.gtceu.api.capability.recipe.IO
import com.gregtechceu.gtceu.api.machine.MetaMachine
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import java.util.Locale
import kotlin.math.ceil
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal.Link
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal.Supply

/** Presentation reads the existing server snapshot and augments it with live link and field diagnostics. */
object GuixuEngineeringTelemetry {
    private const val KEY = "gtShanhaiGuixuEngineering"

    @JvmStatic fun write(data: CompoundTag, machine: MetaMachine) {
        val archive = EngineeringCatalog.builtinArchive(machine.definition.id) ?: return
        val tag = CompoundTag()
        tag.putString("archive", archive.id)
        when (machine) {
            is GuixuVisionCoreMachine -> writeHost(tag, machine)
            is GuixuPenroseContainmentModule -> writeField(tag, machine)
        }
        data.put(KEY, tag)
    }

    @JvmStatic fun append(lines: MutableList<Component>, data: CompoundTag): Boolean {
        val tag = data.getCompound(KEY)
        if (tag.isEmpty) return false
        lines.add(text("telemetry_title", tag.getString("archive")))
        if (tag.contains("formed")) {
            lines.add(text(if (tag.getBoolean("formed")) "formed" else "unformed"))
        }
        if (tag.contains("mode")) {
            val formed = tag.getBoolean("formed")
            val status = GuixuArStatus.fromWire(tag.getLongArray("statusWire"))
            GuixuStatusDisplay.alert(formed, status)?.let {
                lines.add(GuixuStatusDisplay.diagnostic(it, status))
                lines.add(GuixuStatusDisplay.guidance(it))
            }
            appendHost(lines, tag)
        }
        if (tag.contains("status")) appendField(lines, tag)
        return true
    }

    @JvmStatic fun appendSummary(lines: MutableList<Component>, data: CompoundTag): Boolean {
        val tag = data.getCompound(KEY)
        if (tag.isEmpty) return false
        lines.add(text("telemetry_title", tag.getString("archive")))
        if (tag.contains("formed")) lines.add(text(if (tag.getBoolean("formed")) "formed" else "unformed"))
        if (tag.contains("mode")) {
            val formed = tag.getBoolean("formed")
            val status = GuixuArStatus.fromWire(tag.getLongArray("statusWire"))
            lines.add(GuixuStatusDisplay.operation(formed, status))
            if (formed && status.known()) {
                lines.add(text("industrial.capacity", GuixuStatusDisplay.installed(status), tag.getInt("capacity")))
                lines.add(text("workbench.mounts", tag.getInt("mounts"), GuixuArchiveReadouts.mountSlots))
                val rate = tag.getLong("usedPower")
                if (tag.contains("usedPower")) lines.add(text("industrial.consumption", GuixuTelemetryFormat.number(rate.toBigInteger())))
            }
            GuixuStatusDisplay.alert(formed, status)?.let {
                lines.add(GuixuStatusDisplay.diagnostic(it, status))
            }
        } else if (tag.contains("status")) {
            lines.add(text("field_state", text("field_state.${tag.getString("status")}")))
        }
        return true
    }

    private fun writeHost(tag: CompoundTag, host: GuixuVisionCoreMachine) {
        tag.putBoolean("formed", host.isFormed)
        tag.putString("mode", if (!host.isFormed || !host.recipeLogic.isWorkingEnabled) "disabled"
            else host.operationState.name.lowercase(Locale.ROOT))
        tag.putInt("capacity", host.maxModuleCount)
        val snapshot = GuixuArStatus.fromWire(host.hostArStatus())
        if (snapshot.known()) tag.putLongArray("statusWire", host.hostArStatus())
        val consumption = host.hostTotalEuUsedPerTick()
        if (consumption >= 0) tag.putLong("usedPower", consumption)
        if (host.isFormed && snapshot.known()) {
            tag.putIntArray("modules", intArrayOf(snapshot.localModules(), snapshot.remoteModules(), snapshot.echoModules(), snapshot.activeModules()))
        }
        tag.putInt("rewrite", host.hostMatterLevelOverride)
        tag.putInt("mounts", (0 until GuixuArchiveReadouts.mountSlots).count { !host.getExtraMountStack(it).isEmpty })
        tag.putInt("matter", host.moduleSlotBonus())
        tag.putInt("yield", host.productionMultiplier())
        tag.putInt("floor", host.getLimitedDuration())
        tag.putInt("lock", host.containmentLockSeconds)
        val field = host.effectiveContainment
        if (field != null && host.isFormed) writeField(tag, field, host.containmentBonus)
        else tag.putString("status", "absent")

        if (!host.hasEngineLink()) {
            tag.putString("link", "unbound")
            return
        }
        tag.putString("dimension", host.linkedEngineDim)
        tag.putString("position", host.linkedEnginePos.toShortString())
        val target = GuixuEngineLink.resolve(host.level?.server, host.linkedEngineDim, host.linkedEnginePos.asLong())
        val engine = target.engine()
        val status = linkState(host, target)
        tag.putString("link", status.name.lowercase(Locale.ROOT))
        engine?.let { tag.putString("target", it.definition.block.descriptionId) }
        if (status == Link.READY) {
            val selection = host.myriadSelection
            if (selection.candidates() > 1) {
                tag.putInt("myriad", selection.candidates())
                tag.putInt("myriadMultiplier", selection.multiplier())
            }
        }
    }

    private fun linkState(host: GuixuVisionCoreMachine, target: GuixuEngineLink.Resolved): Link {
        val engine = target.engine()
        return when (target.state()) {
            GuixuEngineLink.State.UNLOADED -> Link.UNLOADED
            GuixuEngineLink.State.MISSING -> Link.MISSING
            GuixuEngineLink.State.READY -> when {
                engine == null -> Link.MISSING
                host.isFormed && host.isEngineLinkReady && engine.linkedGuixuHost === host -> Link.READY
                host.isEngineClaimedByOther(engine) -> Link.CONFLICT
                else -> Link.PENDING
            }
        }
    }

    internal fun link(host: GuixuVisionCoreMachine): Link {
        if (!host.hasEngineLink()) return Link.UNBOUND
        val target = GuixuEngineLink.resolve(host.level?.server, host.linkedEngineDim, host.linkedEnginePos.asLong())
        return linkState(host, target)
    }

    @JvmStatic fun sampleJournal(host: GuixuVisionCoreMachine, tick: Long, status: GuixuArStatus): Int {
        val link = link(host)
        val supply = when (host.effectiveContainment?.recentSpacetimeSupply()) {
            true -> Supply.OK
            false -> Supply.SHORT
            null -> Supply.UNKNOWN
        }
        host.engineeringJournal.sample(tick, host.isFormed, status, link, supply, host.containmentBonus.parallelMultiplier())
        return link.ordinal or (supply.ordinal shl 3)
    }

    /** Status used by the existing AR wire format. A stored address alone is not a live connection. */
    @JvmStatic fun engineLinkSnapshot(host: GuixuVisionCoreMachine): Int {
        if (!host.hasEngineLink()) return 0
        if (!host.isFormed || !host.isEngineLinkReady) return 1
        val target = GuixuEngineLink.resolve(host.level?.server, host.linkedEngineDim, host.linkedEnginePos.asLong())
        return if (target.state() == GuixuEngineLink.State.READY && target.engine()?.linkedGuixuHost === host) 2 else 1
    }

    private fun writeField(tag: CompoundTag, module: GuixuPenroseContainmentModule, applied: GuixuContainmentBonus? = null) {
        val host = module.host as? GuixuVisionCoreMachine
        val active = module.isFormed && host?.isFormed == true && host.effectiveContainment === module
        if (!tag.contains("formed")) tag.putBoolean("formed", module.isFormed)
        tag.putBoolean("selected", active)
        val field = module.field()
        val status = field.status()
        tag.putString("status", status.name.lowercase(Locale.ROOT))
        tag.putInt("stability", field.stability().toInt())
        tag.putLong("supply", if (active && host!!.isMatrixSource(module))
            GuixuEventHorizonMatrix.spacetimeCost(field.requiredSpacetime()) else field.requiredSpacetime())
        if (active) module.recentSpacetimeSupply()?.let { tag.putBoolean("supplied", it) }
        if (host != null) tag.putInt("lock", host.containmentLockSeconds)
        if (status == GuixuContainmentField.Status.UNSTABLE) {
            tag.putInt("collapse", ceil(field.stability() - GuixuContainmentField.COLLAPSE_STABILITY).toInt())
            tag.putString("swallow", GuixuArchiveReadouts.decimal(
                kotlin.math.round(GuixuContainmentBonus.swallowChanceAt(field.stability()) * 1000.0) / 10.0))
        }
        val bonus = applied ?: if (active) host!!.containmentBonus else GuixuContainmentBonus.NONE
        tag.putLong("parallel", bonus.parallelMultiplier())
        tag.putDouble("duration", bonus.durationMultiplier())
        tag.putInt("extra", bonus.extraOutput())
        tag.putDouble("energy", bonus.energyMultiplier())
        tag.putInt("count", bonus.matterCountMultiplier())
    }

    private fun appendHost(lines: MutableList<Component>, tag: CompoundTag) {
        lines.add(text("operation", text("operation.${tag.getString("mode")}")))
        val modules = tag.getIntArray("modules")
        if (modules.size == 4) {
            lines.add(text("installed", modules[0], modules[1], modules[2], modules[3], tag.getInt("capacity")))
        } else if (tag.getBoolean("formed")) {
            lines.add(text("synchronizing"))
        }
        if (tag.getBoolean("formed")) {
            lines.add(text("yield_sources", tag.getInt("yield"), GuixuVisionCoreMachine.PRODUCTION_BONUS_EXTRA,
                tag.getInt("matter"), tag.getInt("extra")))
            lines.add(text("environment_state", tag.getInt("rewrite"), tag.getInt("mounts"), GuixuArchiveReadouts.mountSlots))
            lines.add(text("floor", tag.getInt("floor")))
        }
        val link = tag.getString("link")
        lines.add(text("link_state", text("link_state.$link")))
        if (tag.contains("dimension")) {
            val name = if (tag.contains("target")) Component.translatable(tag.getString("target")) else text("target_unknown")
            lines.add(text("target", name, tag.getString("dimension"), tag.getString("position")))
        }
        if (link == "ready") lines.add(text("link_granted", GuixuArchiveReadouts.remoteSlots))
        if (tag.contains("myriad")) lines.add(text("myriad", tag.getInt("myriad"), tag.getInt("myriadMultiplier")))
    }

    private fun appendField(lines: MutableList<Component>, tag: CompoundTag) {
        val state = tag.getString("status")
        val lock = tag.getInt("lock")
        lines.add(text("field_state", text("field_state.$state")))
        if (lock > 0) lines.add(text("locked", lock))
        if (state == "absent") return
        if (!tag.getBoolean("selected")) lines.add(text("field_unselected"))
        lines.add(text("stability", tag.getInt("stability"), GuixuContainmentField.MAX_STABILITY.toInt()))
        val risk = when {
            lock > 0 -> "locked"
            state == "unstable" -> "critical"
            tag.contains("supplied") && !tag.getBoolean("supplied") -> "caution"
            state == "contained" && tag.getLong("parallel") > GuixuArchiveReadouts.standard.parallelMultiplier() -> "notice"
            else -> "normal"
        }
        lines.add(text("risk", text("risk.$risk")))
        if (state == "contained") {
            val supply = if (!tag.contains("supplied")) "unknown" else if (tag.getBoolean("supplied")) "ok" else "short"
            lines.add(text("supply", tag.getLong("supply"), text("supply.$supply")))
        }
        if (tag.contains("collapse")) lines.add(text("swallow", tag.getString("swallow"), tag.getInt("collapse")))
        if (tag.getBoolean("selected") && lock == 0 && (state == "contained" || state == "hyperstable")) {
            lines.add(text("bonus", tag.getLong("parallel"), GuixuArchiveReadouts.decimal(tag.getDouble("duration")),
                tag.getInt("extra"), GuixuArchiveReadouts.decimal(tag.getDouble("energy")), tag.getInt("count")))
        }
    }

    @JvmStatic fun hostLines(host: GuixuVisionCoreMachine): List<Component> {
        if (host.isRemote) return listOf(text("synchronizing"))
        val payload = CompoundTag()
        write(payload, host)
        return buildList {
            append(this, payload)
            if (host.isFormed) {
                val input = host.getGuixuHatchPower(IO.IN)
                val output = host.getGuixuHatchPower(IO.OUT)
                add(text("budget", power(input), power(output)))
            }
        }
    }

    private fun power(power: GuixuHatchPower): Component = when {
        power.unlimited() -> text("unlimited")
        else -> Component.literal(GuixuTelemetryFormat.number(power.power()))
    }
}

