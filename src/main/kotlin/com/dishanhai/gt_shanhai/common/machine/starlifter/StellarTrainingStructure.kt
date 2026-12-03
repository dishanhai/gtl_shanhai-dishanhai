package com.dishanhai.gt_shanhai.common.machine.starlifter

import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import org.joml.Vector3f
import kotlin.random.Random

/** The real template backed by per-session block deltas and incremental tier counts. */
internal class StellarTrainingStructure(private val baseTier: Int, private val materialCapacity: Int = 8192) {
    data class Part(val symbol: Char, val tier: Int)
    data class Fault(val position: BlockPos, val part: Part?)
    data class Placement(val changed: Int, val upgraded: Int)
    private data class Edit(val before: List<Fault>, val after: List<Fault>, val paidBefore: Set<BlockPos>, val paidAfter: Set<BlockPos>)

    private val parts = symbols.associateWith { Part(it, baseTier) }
    private val edits = linkedMapOf<BlockPos, Part?>()
    private val mismatches = linkedSetOf<BlockPos>()
    private val degraded = linkedSetOf<BlockPos>()
    private val paid = hashSetOf<BlockPos>()
    private val undo = ArrayDeque<Edit>()
    private val redo = ArrayDeque<Edit>()
    val tiers = StellarStructureTiers()
    var revision = 0L
        private set
    val formed get() = mismatches.isEmpty()
    val hasFaults get() = mismatches.isNotEmpty() || degraded.isNotEmpty()
    val faults: Set<BlockPos> get() = mismatches + degraded
    val materialsRemaining get() = materialCapacity - paid.size
    val changes get() = edits.size

    init {
        require(baseTier in 1..StellarReserve.DEPTHS)
        require(materialCapacity >= 0)
        for (symbol in symbols) StarLifterStructure.role(symbol)?.let { role ->
            tiers.change(role, baseTier, StarLifterStructure.templateCount(symbol))
        }
    }

    fun target(position: BlockPos): Part? =
        parts[StarLifterStructure.previewSymbol(position.x, position.y, position.z).uppercaseChar()]

    fun actual(position: BlockPos): Part? =
        if (edits.containsKey(position)) edits[position] else target(position)

    fun section(center: BlockPos, radius: Int): List<BlockPos> = buildList {
        require(radius in 0..8)
        for (y in -radius..radius) for (z in -radius..radius) for (x in -radius..radius) {
            val position = center.offset(x, y, z)
            if (target(position) != null) add(position)
        }
    }

    fun worksite(ring: Int): BlockPos = worksites[ring]

    fun worksiteFor(position: BlockPos): Int = ringFor(StarLifterMaterialLayout.positions().get(position.asLong()))
        ?: worksites.indices.minBy { worksites[it].distSqr(position) }

    fun componentSite(symbol: Char): BlockPos? = fixedSites[symbol]

    fun componentName(symbol: Char): Component = when (symbol) {
        '~' -> Component.translatable("block.gt_shanhai.star_lifter")
        else -> StarLifterStructure.expectedBlock(symbol).name
    }

    fun seedFaults(seed: Long, count: Int, kinds: List<StellarTrainingFault> = emptyList()): List<Fault> {
        if (count == 0) return emptyList()
        val work = worksites.flatMap { section(it, 3) }.distinct()
            .filter { target(it)?.symbol != '~' && it !in mismatches && it !in degraded }
            .shuffled(Random(seed)).toMutableList()
        return buildList {
            for (index in 0 until count) {
                val kind = if (kinds.isEmpty()) {
                    if (index % 2 == 0) StellarTrainingFault.MISSING else StellarTrainingFault.WRONG_TYPE
                } else kinds[index % kinds.size]
                val compute = componentSite('J')?.takeIf { kind == StellarTrainingFault.COMPUTE &&
                    it !in mismatches && none { fault -> fault.position == it } }
                val pos = compute ?: work.removeFirstOrNull() ?: break
                val expected = target(pos)!!
                add(Fault(pos, when (kind) {
                    StellarTrainingFault.WRONG_TYPE -> Part(if (expected.symbol == 'B') 'C' else 'B', expected.tier)
                    StellarTrainingFault.LOW_TIER -> expected.takeIf { it.tier > 1 }?.copy(tier = expected.tier - 1)
                    else -> null
                }))
            }
        }
    }

    fun inject(faults: List<Fault>) {
        if (faults.isEmpty()) return
        apply(faults)
        undo.clear()
        redo.clear()
    }

    fun replace(positions: Collection<BlockPos>, part: Part?): Placement? {
        if (part != null && (part.symbol !in symbols || part.tier !in 1..StellarReserve.DEPTHS)) return null
        val after = positions.asSequence().distinct().filter { position ->
            val expected = target(position) ?: return@filter false
            if (expected.symbol == '~' || part?.symbol == '~') {
                if (part?.symbol != expected.symbol) return@filter false
            }
            actual(position) != part
        }.take(MAX_REGION + 1).map { Fault(it, part) }.toList()
        if (after.size !in 1..MAX_REGION || edits.size + after.count { it.position !in edits && target(it.position) != part } > MAX_EDITS) {
            return null
        }
        val before = after.map { Fault(it.position, actual(it.position)) }
        val oldPaid = after.map(Fault::position).filterTo(hashSetOf()) { it in paid }
        val newPaid = if (part == null) emptySet() else after.mapTo(hashSetOf(), Fault::position)
        if (newPaid.size - oldPaid.size > materialsRemaining) return null
        val upgraded = if (part == null) 0 else before.count { it.part?.symbol == part.symbol && it.part.tier < part.tier }
        val edit = Edit(before, after, oldPaid, newPaid)
        replay(edit, true)
        undo.addLast(edit)
        if (undo.size > 64) undo.removeFirst()
        redo.clear()
        return Placement(after.size, upgraded)
    }

    fun undo(): Boolean = undo.removeLastOrNull()?.let { replay(it, false); redo.addLast(it); true } ?: false
    fun redo(): Boolean = redo.removeLastOrNull()?.let { replay(it, true); undo.addLast(it); true } ?: false

    private fun replay(edit: Edit, forward: Boolean) {
        paid.removeAll(if (forward) edit.paidBefore else edit.paidAfter)
        paid.addAll(if (forward) edit.paidAfter else edit.paidBefore)
        apply(if (forward) edit.after else edit.before)
    }

    private fun apply(faults: List<Fault>) {
        for ((position, part) in faults) {
            val expected = target(position) ?: continue
            val before = actual(position)
            val matches = part?.symbol == expected.symbol
            if (matches) mismatches.remove(position) else mismatches.add(position)
            if (matches && part!!.tier < expected.tier) degraded.add(position) else degraded.remove(position)
            StarLifterStructure.role(expected.symbol)?.let { role ->
                if (before?.symbol == expected.symbol) tiers.change(role, before.tier, -1)
                if (matches) tiers.change(role, part!!.tier, 1)
            }
            if (part == expected) edits.remove(position) else edits[position] = part
        }
        revision++
    }

    fun save() = CompoundTag().apply {
        edits.forEach { (position, part) -> putInt(position.asLong().toString(), encode(part)) }
    }

    fun saveHistory() = CompoundTag().apply {
        fun write(edits: Collection<Edit>) = ListTag().apply {
            for (edit in edits) add(CompoundTag().apply {
                putLongArray("pos", edit.before.map { it.position.asLong() })
                putIntArray("before", edit.before.map { encode(it.part) })
                putIntArray("after", edit.after.map { encode(it.part) })
                putLongArray("paidBefore", edit.paidBefore.map(BlockPos::asLong))
                putLongArray("paidAfter", edit.paidAfter.map(BlockPos::asLong))
            })
        }
        put("undo", write(undo))
        put("redo", write(redo))
    }

    fun restoreHistory(data: CompoundTag) {
        fun read(key: String): List<Edit> = data.getList(key, Tag.TAG_COMPOUND.toInt()).take(64).map { raw ->
            val tag = raw as CompoundTag
            val positions = tag.getLongArray("pos").map(BlockPos::of)
            require(positions.size in 1..MAX_REGION && positions.toSet().size == positions.size)
            require(positions.all { target(it)?.symbol?.let { s -> s != '~' } == true })
            fun changes(name: String): List<Fault> {
                val parts = tag.getIntArray(name)
                require(parts.size == positions.size)
                return positions.zip(parts.map(::decode), ::Fault).also { changes ->
                    require(changes.all { it.part?.symbol != '~' })
                }
            }
            fun paid(name: String) = tag.getLongArray(name).map(BlockPos::of).toSet().also {
                require(positions.containsAll(it))
            }
            Edit(changes("before"), changes("after"), paid("paidBefore"), paid("paidAfter"))
        }
        undo.clear()
        undo.addAll(read("undo"))
        redo.clear()
        redo.addAll(read("redo"))
    }

    private fun encode(part: Part?): Int = if (part == null) 0 else (part.symbol.code shl 4) or part.tier

    private fun decode(value: Int): Part? =
        if (value == 0) null else Part((value ushr 4).toChar(), value and 15).also {
            require(it.symbol in symbols && it.tier in 1..StellarReserve.DEPTHS)
        }

    fun savePaid(): LongArray = paid.map(BlockPos::asLong).sorted().toLongArray()

    fun restorePaid(data: LongArray) {
        require(data.size <= materialCapacity && data.size <= MAX_EDITS)
        val positions = data.map(BlockPos::of).toSet()
        require(positions.all { target(it) != null })
        paid.clear()
        paid.addAll(positions)
    }

    fun restore(data: CompoundTag) {
        require(data.allKeys.size <= MAX_EDITS)
        val replacements = data.allKeys.map { key ->
            val position = BlockPos.of(key.toLong())
            val value = data.getInt(key)
            val part = decode(value)
            val expected = requireNotNull(target(position))
            require(expected.symbol != '~' && part?.symbol != '~' || part?.symbol == expected.symbol)
            Fault(position, part)
        }
        inject(edits.keys.filter { !data.contains(it.asLong().toString()) }.map { Fault(it, target(it)) } + replacements)
    }

    companion object {
        private const val MAX_EDITS = 8192
        private const val MAX_REGION = 512
        val symbols: Set<Char> = (('B'..'M').filter { it != 'I' } + '~').toSet()

        private val fixedSites by lazy {
            buildMap {
                StarLifterStructure.forEachFixedPreviewBlock { x, y, z, symbol ->
                    putIfAbsent(symbol.uppercaseChar(), BlockPos(x, y, z))
                }
            }
        }

        private val worksites by lazy {
            val rings = StarLifterGeometry.RINGS
            val sites = LongArray(rings.size)
            val distances = DoubleArray(rings.size) { Double.POSITIVE_INFINITY }
            val anchors = rings.map {
                it.orientation(0.0).transform(Vector3f(it.radius().toFloat() * StarLifterGeometry.DEFAULT_RADIUS, 0f, 0f))
            }
            val entries = StarLifterMaterialLayout.positions().long2IntEntrySet().fastIterator()
            while (entries.hasNext()) {
                val entry = entries.next()
                val index = ringFor(entry.intValue) ?: continue
                val address = entry.longKey
                val anchor = anchors[index]
                val distance = (anchor.x - BlockPos.getX(address)).toDouble().let { it * it } +
                    (anchor.y - BlockPos.getY(address)).toDouble().let { it * it } +
                    (anchor.z - BlockPos.getZ(address)).toDouble().let { it * it }
                if (distance < distances[index] || distance == distances[index] && address < sites[index]) {
                    distances[index] = distance
                    sites[index] = address
                }
            }
            require(distances.all(Double::isFinite)) { "A training ring has no editable template cells" }
            sites.map(BlockPos::of)
        }

        private fun ringFor(slot: Int): Int? = slot.takeIf { it in 0 until StarLifterMaterialLayout.FIXED_START }
            ?.div(StarLifterMaterialLayout.RING_SURFACES * StarLifterMaterialLayout.SECTORS)
    }
}
