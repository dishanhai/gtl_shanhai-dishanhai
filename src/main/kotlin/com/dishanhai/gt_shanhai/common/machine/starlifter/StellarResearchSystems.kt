package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchSystems.Module.*
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import kotlin.math.roundToInt

internal object StellarResearchSystems {
    enum class Flow(val color: Int) {
        DATA(0xff74c6ec.toInt()), ENERGY(0xffe9b867.toInt()), MATTER(0xff66cfac.toInt()), CONTROL(0xffb29ce8.toInt())
    }

    enum class Module(val schematic: String, val role: String? = null) {
        NETWORK("network", "network"), RESERVE("layers"), EXTRACTION("harvesting", "extraction"),
        ENERGY("energy", "energy"), INPUT("matter"), LEDGER("system", "controller"), OUTPUT("matter", "transfer"),
        RESEARCH("research"), TECHNOLOGY("modifiers"), CERTIFICATION("certification", "controller"),
        MATRIX("matrix", "parallel"), COMPUTE("matrix", "compute"), STABILITY("gravity", "stability"),
        OMEGA("omega");

        val key get() = name.lowercase(java.util.Locale.ROOT)
        val title get() = label("module.$key")
    }

    data class Diagram(val id: String, val rows: List<List<Module>>, val links: List<Pair<Module, Module>>) {
        val title get() = label("diagram.$id")
    }

    private fun chain(id: String, vararg modules: Module) =
        Diagram(id, modules.map { listOf(it) }, modules.toList().zipWithNext())

    val diagrams = listOf(
        Diagram("system", listOf(listOf(NETWORK, CERTIFICATION), listOf(RESERVE, MATRIX),
            listOf(EXTRACTION, INPUT, ENERGY), listOf(LEDGER), listOf(OUTPUT, RESEARCH)),
            listOf(NETWORK to RESERVE, RESERVE to EXTRACTION, CERTIFICATION to MATRIX, MATRIX to LEDGER,
                EXTRACTION to LEDGER, INPUT to LEDGER, ENERGY to LEDGER, LEDGER to OUTPUT, LEDGER to RESEARCH)),
        chain("harvesting", NETWORK, RESERVE, EXTRACTION, LEDGER, OUTPUT),
        chain("layers", CERTIFICATION, RESERVE, EXTRACTION),
        Diagram("matrix", listOf(listOf(CERTIFICATION, TECHNOLOGY), listOf(COMPUTE, STABILITY, NETWORK),
            listOf(MATRIX), listOf(LEDGER)), listOf(CERTIFICATION to MATRIX, TECHNOLOGY to MATRIX,
            COMPUTE to MATRIX, STABILITY to MATRIX, NETWORK to MATRIX, MATRIX to LEDGER)),
        chain("energy", ENERGY, LEDGER),
        chain("matter", INPUT, LEDGER, OUTPUT),
        chain("research", RESERVE, EXTRACTION, LEDGER, RESEARCH, TECHNOLOGY),
        chain("certification", TECHNOLOGY, CERTIFICATION, MATRIX),
        chain("network", TECHNOLOGY, CERTIFICATION, NETWORK, RESERVE, LEDGER),
        chain("modifiers", TECHNOLOGY, CERTIFICATION, MATRIX, LEDGER),
        chain("omega", TECHNOLOGY, CERTIFICATION, OMEGA, MATRIX, LEDGER)
    )

    fun forEffect(effect: String, promotes: Int): Module = when {
        promotes == 14 -> Module.OMEGA
        effect == "parallel" -> Module.MATRIX
        effect == "energy" -> Module.ENERGY
        effect == "research" -> Module.RESEARCH
        effect == "yield" -> Module.EXTRACTION
        effect == "transfer" || effect == "speed" -> Module.OUTPUT
        effect == "synergy" -> Module.STABILITY
        effect == "network" || effect == "depth" -> Module.NETWORK
        else -> Module.CERTIFICATION
    }

    fun flow(from: Module, to: Module) = when {
        from == ENERGY -> Flow.ENERGY
        from == RESERVE || from == EXTRACTION || from == INPUT || to == OUTPUT -> Flow.MATTER
        from == RESEARCH || to == RESEARCH || from == NETWORK && to == RESERVE -> Flow.DATA
        else -> Flow.CONTROL
    }

    fun label(key: String, vararg args: Any): Component = StellarResearchCanvas.label("system.$key", *args)

    fun values(module: Module, state: CompoundTag): List<Component> {
        fun count(key: String) = StellarResearchWorkspace.format(state.getLong(key))
        fun stored(key: String) = StellarResearchWorkspace.format(state.getString(key).ifEmpty { "0" }.toBigInteger())
        return when (module) {
            Module.NETWORK -> listOf(label("targets", state.getInt("targets")), label("connections", state.getInt("connections")))
            Module.RESERVE -> buildList {
                add(label("reserve", stored("remaining")))
                add(label("accessible", stored("accessible")))
                val layers = state.getList("layers", Tag.TAG_COMPOUND.toInt())
                for (i in layers.indices) {
                    val layer = layers.getCompound(i)
                    add(label("layers", StellarResearchWorkspace.roman(i + 1),
                        StellarResearchWorkspace.format(layer.getString("remaining").toBigInteger()),
                        StellarResearchWorkspace.format(layer.getString("original").toBigInteger())))
                }
            }
            Module.EXTRACTION -> listOf(label("accessible", stored("accessible")))
            Module.ENERGY -> listOf(label("energy", stored("energyBuffered")))
            Module.INPUT -> listOf(label("inputs", state.getInt("inputKeys")))
            Module.LEDGER -> listOf(label("batch", count("batch")), label("actual", count("parallel")))
            Module.OUTPUT -> listOf(label("output", stored("outputBuffered")))
            Module.RESEARCH -> listOf(StellarResearchCanvas.label("balance", stored("research")),
                StellarResearchCanvas.label("rate", stored("rate")))
            Module.CERTIFICATION -> listOf(label("operating", StellarResearchWorkspace.stage(state.getInt("operating"))),
                label("tier", StellarResearchWorkspace.roman(state.getInt("tier"))))
            Module.MATRIX, Module.TECHNOLOGY, Module.OMEGA -> listOf(label("theoretical", count("theoretical")),
                StellarResearchCanvas.label("capacity", count("parallelCap")))
            else -> emptyList()
        }
    }

    fun boxes(diagram: Diagram, area: ResearchArea): Map<Module, ResearchArea> = buildMap {
        val rowHeight = area.height / diagram.rows.size
        val buttonHeight = minOf(23.0, rowHeight * .58)
        diagram.rows.forEachIndexed { row, modules ->
            val cell = area.width / modules.size
            val width = minOf(132.0, cell - 6).coerceAtLeast(1.0)
            val y = (area.top + rowHeight * (row + .5) - buttonHeight / 2).roundToInt().toDouble()
            modules.forEachIndexed { index, module ->
                val x = (area.left + cell * (index + .5) - width / 2).roundToInt().toDouble()
                put(module, ResearchArea(x, y, x + width, y + buttonHeight))
            }
        }
    }
}
