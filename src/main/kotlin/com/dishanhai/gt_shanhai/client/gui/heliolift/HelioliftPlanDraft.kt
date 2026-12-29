package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Group
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Order
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Plan
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProgram.Policy
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftRecipe
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftUpgrades

/** One local draft. Neither visiting another order nor refreshing live progress mutates the stored plan. */
internal class HelioliftPlanDraft @JvmOverloads constructor(
    val tier: Tier, unlocked: Int, val slot: Int, val base: Plan?, branches: Int = -1
) {
    var unlocked = unlocked
        private set
    private data class Document(val name: String, val orders: List<Order>, val cursor: Int)
    private val original = Document(base?.name() ?: "P${slot + 1}", base?.orders().orEmpty(), 0)
    private var document = original
    private val history = ArrayDeque<Document>()
    val name get() = document.name
    val orders get() = document.orders
    val cursor get() = document.cursor
    val order get() = orders.getOrNull(cursor)
    val recipe get() = order?.let { HelioliftRecipe.find(it.recipe()) }
    val slots get() = orders.sumOf { it.groups().sumOf { group -> group.mask().countOneBits() } }
    val dirty get() = name != original.name || orders != original.orders
    val canUndo get() = history.isNotEmpty()
    val plan get() = if (orders.isEmpty()) null else Plan(name, orders)
    // A full 96-order validation walks the legal beam sets. Re-evaluate only after an edit.
    private var checked: Document? = null
    private var accepted = false
    var branches = branches
        private set
    fun progress(mask: Int) {
        if (mask == branches) return
        require(mask >= 0 && branches >= 0)
        branches = mask
        checked = null
    }

    fun unlocked(recipe: HelioliftRecipe): Boolean = recipe.minimum() <= tier &&
        (if (branches < 0) !HelioliftUpgrades.nodeOf(recipe).specialty()
        else HelioliftUpgrades.nodeOf(recipe).available(unlocked, branches))

    private fun allowed(plan: Plan) = HelioliftProgram.valid(plan, tier, unlocked) &&
        (if (branches < 0) HelioliftUpgrades.original(plan) else HelioliftUpgrades.allowed(plan, unlocked, branches))

    val valid: Boolean get() {
        if (checked !== document) {
            accepted = plan?.let(::allowed) == true
            checked = document
        }
        return accepted
    }

    /** Every previously valid mask stays legal when this same station finishes building more slots. */
    fun extend(slots: Int) {
        require(slots > unlocked)
        unlocked = slots
        checked = null
    }

    /** Carry the unsaved document only. Undo records and previous validation belong to the old revision. */
    fun copyAfterExpansion(slots: Int, mask: Int): HelioliftPlanDraft {
        require(slots > unlocked && (mask < 0) == (branches < 0))
        return HelioliftPlanDraft(tier, slots, slot, base, mask).also { it.document = document }
    }

    fun focus(index: Int) {
        if (index in orders.indices) document = document.copy(cursor = index)
    }

    fun undo() {
        if (history.isNotEmpty()) document = history.removeLast()
    }

    private fun change(next: Document) {
        if (next == document) return
        if (history.size >= 96) history.removeFirst()
        history.addLast(document)
        document = next
    }

    fun rename(next: String) {
        if (next.isNotBlank() && next.length <= 24 && next.none { it.isISOControl() || it == '§' })
            change(document.copy(name = next))
    }

    fun preset(plan: Plan) {
        if (allowed(plan)) change(Document(plan.name(), plan.orders(), 0))
    }

    private fun replace(next: Order?) {
        if (order == null) return
        val updated = orders.toMutableList()
        if (next == null) updated.removeAt(cursor) else updated[cursor] = next
        change(document.copy(orders = updated.toList(), cursor = minOf(cursor, updated.lastIndex).coerceAtLeast(0)))
    }

    fun remove() = replace(null)

    fun policy(policy: Policy, product: Int, target: Long) {
        val current = order ?: return
        if (product !in (recipe ?: return).outputs().indices) return
        if (policy == Policy.LOOP && target != 0L || policy != Policy.LOOP && target <= 0L) return
        replace(Order(current.recipe(), current.groups(), policy, product, target))
    }

    /** Several four-beam masks are valid alternatives on the same layer. Choose disjoint pairs only. */
    fun available(recipe: HelioliftRecipe): List<Group> {
        if (!unlocked(recipe)) return emptyList()
        val occupied = IntArray(13)
        fun reserve(group: Group): Boolean {
            if (occupied[group.layer()] and group.mask() != 0) return false
            occupied[group.layer()] = occupied[group.layer()] or group.mask()
            return true
        }
        orders.forEach { order -> order.groups().forEach { reserve(it) } }
        return HelioliftProgram.groups(tier, unlocked, recipe.beams()).filter(::reserve)
    }

    /** Fill only free slots so mixing a second recipe never clobbers the first order. */
    fun add(recipe: HelioliftRecipe, fill: Boolean = false, once: Boolean = false): Boolean {
        if (once && fill) return false
        val free = available(recipe)
        if (free.isEmpty()) return false
        val next = if (once) Order(recipe.id(), free.take(1), Policy.BATCHES, 0, 1L)
            else Order(recipe.id(), if (fill) free else free.take(1), Policy.LOOP, 0, 0L)
        change(document.copy(orders = orders + next, cursor = orders.size))
        return true
    }

    fun fill() {
        val current = order ?: return
        val free = available(recipe ?: return)
        if (free.isNotEmpty()) replace(Order(current.recipe(), current.groups() + free, current.policy(),
            current.product(), current.target()))
    }

    fun removeGroup(index: Int) {
        val current = order ?: return
        if (index !in current.groups().indices) return
        if (current.groups().size == 1) return remove()
        replace(Order(current.recipe(), current.groups().filterIndexed { i, _ -> index != i },
            current.policy(), current.product(), current.target()))
    }

    /** The common validator is authoritative for opposing pairs, four-beam combinations and unlocked layers. */
    fun setGroup(index: Int, layer: Int, mask: Int): Boolean {
        val current = order ?: return false
        if (layer !in 1..12 || mask !in 1..255 || index !in 0..current.groups().size) return false
        val edited = current.groups().toMutableList()
        if (index == edited.size) edited.add(Group(layer, mask)) else edited[index] = Group(layer, mask)
        val next = Order(current.recipe(), edited.toList(), current.policy(), current.product(), current.target())
        val candidate = Plan(name, orders.mapIndexed { i, item -> if (i == cursor) next else item })
        if (!allowed(candidate)) return false
        replace(next)
        return true
    }
}

/** Complete rows only. Scrolled-out controls have no pointer target or keyboard stop. */
internal class HelioliftPlanGrid(d: HelioliftDesk, val connection: Boolean = false) {
    data class Area(val x: Int, val y: Int, val w: Int, val h: Int) {
        val right get() = x + w
        val bottom get() = y + h
        val cx get() = x + w / 2
        val cy get() = y + h / 2
        fun contains(px: Double, py: Double) = px >= x && px < right && py >= y && py < bottom
        fun inset(n: Int) = Area(x + n, y + n, w - n * 2, h - n * 2)
        fun clip(frame: Area): Area? {
            val left = maxOf(x, frame.x)
            val top = maxOf(y, frame.y)
            val width = minOf(right, frame.right) - left
            val height = minOf(bottom, frame.bottom) - top
            return if (width > 0 && height > 0) Area(left, top, width, height) else null
        }
    }

    private val gap = d.u(if (d.short) 2 else 3)
    private val inset = d.pad
    val width = (d.width - 2 * d.margin).coerceAtMost(d.u(if (connection) 348 else 672))
    val x = (d.width - width) / 2
    val pitch = d.u(if (d.short) 16 else if (d.narrow) 18 else 21)
    private val available = ((d.height - 2 * (d.margin + inset) + gap) / pitch).coerceAtLeast(5)
    val rows = if (connection) minOf(7, available) else available
    val height = 2 * inset + rows * pitch - gap
    val y = if (connection) (d.height - height) / 2 else d.margin
    // The access window reserves a separate retry row even when the explanations wrap.
    val capacity = rows - if (connection) 4 else 3
    fun cell(row: Int, col: Int = 0, columns: Int = 1, span: Int = 1): Area {
        val step = width - 2 * inset + gap
        val left = col * step / columns
        return Area(x + inset + left, y + inset + row * pitch, (col + span) * step / columns - left - gap, pitch - gap)
    }

    fun offset(offset: Int, total: Int) = offset.coerceIn(0, (total - capacity).coerceAtLeast(0))
}
