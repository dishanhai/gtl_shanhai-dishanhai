package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalScroll
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumGeometry
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumOrderFrame
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumBuildOrders
import net.minecraft.Util
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Research
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWork
import com.dishanhai.gt_shanhai.common.machine.starlifter.WorkbenchArea
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.inventory.InventoryMenu

private fun orderText(id: String, vararg args: Any) =
    Component.translatable("gt_shanhai.millennium.ui.order." + id, *args)

private val polarEquipment = listOf("stellar.poles", "stellar.device.1", "stellar.device.2",
    "stellar.device.3", "stellar.device.4")

internal fun stagePolarEquipment(grade: Int): List<String> = if (grade == 6) polarEquipment else emptyList()

internal fun studyThreshold(grade: Int) = (0..13).first { MillenniumWork.gradeFor(it) == grade }

internal class MillenniumStageLayout(layout: MillenniumLayout) {
    private val space = layout.workspace
    private val gap = if (layout.sideBySide) 6 else 4
    private val height = (space.height / 6).coerceIn(27, 60)
    private val side = if (layout.sideBySide) layout.inspector.width else minOf(158, space.width / 2)
    val details = space.copy(x = space.right - side, width = side)
    val header = space.copy(width = space.width - side - gap, height = 32)
    val inline = header.width >= 290
    val switch = if (inline) header.copy(x = header.right - 124, width = 124, y = header.y + 5, height = 22)
        else header.copy(y = header.bottom - 16, height = 16)
    val title = if (inline) header.copy(y = header.y + 11, width = switch.x - header.x - 5, height = 20)
        else header.copy(height = 15)
    val strip = header.copy(y = space.bottom - height, height = height)
    val model = header.copy(y = header.bottom + gap, height = strip.y - header.bottom - 2 * gap)
    val stages = List(6) { index ->
        val start = strip.width * index / 6
        strip.copy(x = strip.x + start, width = strip.width * (index + 1) / 6 - start).inset(2)
    }
}

/** Preview state never contributes to a proposal. Only the board can issue a live command. */
internal class MillenniumStageView {
    val camera = MillenniumBenchCamera()
    private val selector = MillenniumMotion(235L)
    var grade = 1
        private set
    private var scroll = 0
    private var limit = 0
    private val track = TerminalScroll()
    val dragging get() = track.dragging
    fun press(x: Double, y: Double) {
        if (track.press(x, y)) scroll = track.position
    }
    fun drag(y: Double, release: Boolean = false) { scroll = track.drag(y, release) }
    fun cancelDrag() { if (dragging) scroll = track.cancel() }

    private class Material(val key: String, count: Int) {
        val name = key.substringAfterLast('.')
        val icon = ResourceLocation("gt_shanhai", "block/$name")
        val amount = Component.literal(grouped(count.toLong()))
    }
    private var materials = emptyList<Material>()
    private var ordered = emptyList<Material>()
    private var missing: String? = null
    private var supply = false
    private var node: String? = null
    private var changedAt = 0L
    private var previousReply: MillenniumOrderFrame? = null
    private var awaiting = false
    private var pauseRequestedAt = -10_000L
    private fun choose(level: Int) {
        track.hide()
        // Only cache immutable bill data. Resolve the atlas at draw time after a resource reload.
        materials = MillenniumWork.materials(level).map { Material(it.key, it.value) }
        ordered = materials
        missing = null
        grade = level
        supply = false
        scroll = 0
        limit = 0
    }

    fun open(sample: Research?, selection: String?) {
        selector.reset()
        node = selection
        val e = sample?.let(::MillenniumEvolution)
        choose(when {
            e == null -> 1
            e.building -> e.target
            e.active || e.complete -> e.grade
            else -> (e.grade + 1).coerceAtMost(6)
        })
        camera.focus(0)
    }

    fun scroll(delta: Double) {
        scroll = (scroll - (delta * 21).toInt()).coerceIn(0, limit)
    }

    fun draw(frame: MillenniumBenchFrame, record: Research?, stale: Boolean, actions: MillenniumActions, back: () -> Unit,
             review: (String, Boolean) -> Unit, observe: () -> Unit) = with(frame) {
        val layout = MillenniumStageLayout(a)
        val e = record?.takeIf { it.techIssue(stale) == null }?.let(::MillenniumEvolution)
        val current = e?.grade ?: 0
        val creative = Minecraft.getInstance().player?.isCreative == true
        val reply = actions.constructionReply?.takeIf { it.stage() == grade }
        val now = Util.getMillis()
        if (reply !== previousReply) {
            previousReply = reply
            awaiting = false
        }
        val editable = e != null && record?.access() == "write"
        val activeRequest = awaiting && now - changedAt < 25_000L || reply?.state() in listOf("planning", "building")
        fun send(kind: Int) {
            if (actions.construction(kind, grade, if (kind == MillenniumBuildOrders.SUBMIT) reply?.plan() else null)) {
                changedAt = now
                awaiting = true
            }
        }
        val star = camera.isolate == 6
        val switch = layout.switch
        val name = techText("step.$grade", gradeNumber(grade))
        if (layout.inline) text(layout.title.copy(y = layout.header.y, height = 11), wb("preview"), M_MUTED, 9)
        text(layout.title, wb("stage", name, stellarName(grade)), M_TITLE, if (layout.inline) 13 else 10, Role.TITLE)
        switch.glass(g, true)
        val half = switch.copy(width = switch.width / 2)
        action(half, "preview:assembly", wb("assembly"), !star) { camera.focus(0) }
        action(switch.copy(x = half.right, width = switch.right - half.right),
            "preview:star", techText("stellar"), star) { camera.focus(6) }
        camera(layout.model, camera, grade, true, observe)
        layout.strip.glass(g, true)
        val highlight = selector.frame(layout.stages[grade - 1], MillenniumGlass.reduceMotion, System.nanoTime())
        // The travelling indicator tracks the selected design. Installed status stays on its own card.
        g.fill(highlight.x + 2, highlight.bottom - 1, highlight.right - 2, highlight.bottom, stellarTint(grade))
        layout.stages.forEachIndexed { i, box ->
            val level = i + 1
            val caption = techText("step.$level", gradeNumber(level))
            val state = when {
                current == level -> techText("here")
                current > level -> techText("installed")
                else -> techText("studies", studyThreshold(level))
            }
            val showStar = box.width >= 52 && box.height >= 36
            val label = if (showStar) Component.empty() else Component.literal(gradeNumber(level))
            action(box, "stage:$level", wb("stage", caption, state), level == grade, label = label) {
                if (grade != level) {
                    if (!creative && grade in 2..4 && (activeRequest || reply?.plan() != null))
                        actions.construction(MillenniumBuildOrders.CANCEL, grade)
                    awaiting = false
                    choose(level)
                }
                MillenniumTechSounds.play("select")
                Minecraft.getInstance().narrator.sayNow(wb("stage", caption, stellarName(level)))
            }
            if (showStar) {
                val showState = box.height >= 46
                val captionY = box.bottom - if (showState) 26 else 13
                val inset = ((1f - selector.weight(box)) * 3f).toInt()
                drawMillenniumStar(g, box.copy(height = captionY - box.y).inset(inset), level)
                text(box.copy(y = captionY, height = 13), caption, if (level == grade) M_GOLD else M_TITLE,
                    9, center = true)
                if (showState) text(box.copy(y = box.bottom - 13, height = 12), state,
                    if (current == level) M_GOOD else M_MUTED, 9, center = true)
            }
        }

        val body = layout.details
        body.glass(g, true)
        val pad = if (compact) 4 else 6
        val inner = body.inset(pad)
        val h = if (compact) 17 else 21
        val backLabel = wb("toTree")
        val backWidth = minOf(inner.width * 45 / 100,
            maxOf(38, type.width(font, backLabel, if (compact) 9 else 10, Role.ACTION) + 8))
        val status = inner.copy(height = h, width = inner.width - backWidth)
        text(status, if (current == 0) techText(record.techIssue(stale) ?: "refresh")
            else techText(if (current < 4) "unprotected" else "protected", gradeNumber(current)),
            if (current < 4) M_WARN else M_GOOD, 10, Role.ACTION)
        if (hot(status) && current > 0) hint = protection(current)
        action(status.copy(x = status.right, width = backWidth), "preview:back", backLabel, run = back)
        val go = inner.copy(y = inner.bottom - h, height = h)
        val target = e?.work?.takeIf { it.busy() }?.node() ?: node ?: record?.current()?.suggestion("g1")?.id() ?: "x"
        val eligible = e != null && !e.active && e.building && e.target == grade &&
            record?.access() == "write" && record.current().status(target) == "ready"
        val caption = when {
            eligible -> wb("research", techName(target))
            e?.active == true -> wb("order", techName(target))
            else -> millenniumWorkLabel("research")
        }
        action(go, "preview:research", caption, primary = true) { review(target, eligible) }
        val viewport = inner.copy(y = status.bottom + 3, height = go.y - status.bottom - 6)
        var y = viewport.y - scroll
        val pitch = if (compact) 16 else if (viewport.height < 270) 19 else 22
        fun row(size: Int = pitch) = viewport.copy(y = y, height = size).also { y += size }
        clipped(viewport) {
            val shell = MillenniumGeometry.LAYERS.getOrNull(grade - 1)
            val threshold = studyThreshold(grade)
            val duration = if (grade == 1) null else MillenniumWork.duration(grade - 1, threshold - 1) / 20
            val spec = shell?.let { wb("shell", it.radius().toInt(), it.panels().size) } ?: gradeName(grade)
            text(row(), if (duration != null) wb("time", spec, duration) else spec, M_TITLE, 11, Role.ACTION)
            val description = if (e?.active == true && grade == e.target) {
                text(row(), wb("stage", e.state(), e.clock()), if (e.work.running()) M_GOOD else M_WARN)
                e.shortage() ?: if (!e.work.running()) techText("why." + e.work.state()) else e.forecast()
            } else wb("form.$grade")
            y += paragraph(viewport.copy(y = y + 2), description, if (e?.shortage() != null) M_WARN else M_MUTED, 4) + 8
            if (grade > current) text(row(), wb("threshold", threshold), M_GOLD)
            if (grade > current && (creative || ordered.isNotEmpty()) || reply != null) {
                if (creative && grade > current) {
                    val box = row()
                    if (viewport.contains(box)) action(box, "creative:$grade", orderText("creative"), primary = true,
                        run = if (editable && !activeRequest) ({ send(MillenniumBuildOrders.CREATIVE) }) else null)
                    y += paragraph(viewport.copy(y = y), orderText(if (e?.active == true) "creative_busy" else "creative_note"),
                        M_MUTED, 4) + 3
                } else if (grade > current && ordered.isNotEmpty()) {
                    val box = row()
                    val serverPlan = reply?.plan()
                    if (viewport.contains(box)) action(box, "ae-order:$grade", orderText("prepare"),
                        run = if (editable && !activeRequest && serverPlan == null) ({ send(MillenniumBuildOrders.PREVIEW) }) else null)
                    if (serverPlan != null && reply != null) {
                        y += paragraph(viewport.copy(y = y), orderText("review", reply.accepted(), reply.total()), M_TEXT, 4)
                        if (reply.outputs().isNotEmpty()) text(row(), orderText("outputs"), M_TITLE, 10, Role.ACTION)
                        for (output in reply.outputs()) y += paragraph(viewport.copy(y = y), output, M_TEXT, 4) + 2
                        if (reply.inputs().isNotEmpty()) text(row(), orderText("inputs"), M_TITLE, 10, Role.ACTION)
                        for (input in reply.inputs()) y += paragraph(viewport.copy(y = y), input, M_MUTED, 4) + 2
                        for (note in reply.notes()) y += paragraph(viewport.copy(y = y), note, M_WARN, 4) + 2
                        val confirm = row()
                        if (viewport.contains(confirm)) action(confirm, "ae-confirm:$serverPlan",
                            orderText(if (reply.accepted() < reply.total() || reply.notes().isNotEmpty()) "partial" else "submit"),
                            primary = true, run = if (editable && !activeRequest) ({ send(MillenniumBuildOrders.SUBMIT) }) else null)
                        val cancel = row()
                        if (viewport.contains(cancel)) action(cancel, "ae-cancel:$serverPlan", orderText("cancel"),
                            run = if (!activeRequest) ({ send(MillenniumBuildOrders.CANCEL) }) else null)
                    }
                }
                if (reply?.plan() == null && reply != null) {
                    y += paragraph(viewport.copy(y = y), orderText(reply.state(), reply.accepted(), reply.total()), M_MUTED, 4) + 3
                    for (note in reply.notes()) y += paragraph(viewport.copy(y = y), note, M_WARN, 4) + 2
                    if (reply.state() == "planning" && !awaiting) {
                        val cancel = row()
                        if (viewport.contains(cancel)) action(cancel, "ae-cancel:$grade", orderText("cancel"),
                            run = { send(MillenniumBuildOrders.CANCEL) })
                    }
                } else if (awaiting) text(row(), orderText("pending"), M_MUTED)
            }
            if (e?.work?.state() == "material" && grade == e.target) {
                y += paragraph(viewport.copy(y = y), orderText("retry_note"), M_MUTED, 4) + 2
                val pause = row()
                if (viewport.contains(pause)) action(pause, "construction-pause", orderText("pause"),
                    run = if (editable && now - pauseRequestedAt >= 5_000L) ({
                        if (actions.submitResearch(MillenniumProposal("pause", e.work.node(),
                            requireNotNull(record).current().revision(), e.work.id())) > 0) pauseRequestedAt = now
                    }) else null)
            } else pauseRequestedAt = -10_000L
            val shortage = e?.work?.missing()
            if (missing != shortage) {
                missing = shortage
                ordered = if (shortage.isNullOrEmpty()) materials else materials.sortedByDescending { it.key == shortage }
            }
            if (ordered.isEmpty()) {
                if (grade >= 5) {
                    text(row(), techText("deployed"), M_TEXT)
                    stagePolarEquipment(grade).forEachIndexed { i, note ->
                        y += paragraph(viewport.copy(y = y), techText(note), if (i == 0) M_MUTED else M_TEXT,
                            if (i == 0) 4 else 3) + 4
                    }
                } else y += paragraph(viewport.copy(y = y), wb("first"), lines = 5)
            } else {
                val bill = row()
                val lead = bill.copy(width = bill.width / 2)
                text(lead, wb("bill"), M_TITLE, 10, Role.ACTION)
                val toggle = lead.moved(lead.width, 0)
                if (viewport.contains(toggle)) action(toggle, "preview:supply", wb("source"), supply) {
                    supply = !supply
                } else text(toggle, wb("source"), M_GOLD, 9, center = true)
                if (supply) y += paragraph(viewport.copy(y = y + 2), techText("supplyDetail"), M_TEXT, 60) + 8
                for (item in ordered) {
                    val line = row()
                    if (!viewport.overlaps(line)) continue
                    val side = minOf(15, pitch - 3)
                    val sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(item.icon)
                    g.blit(line.x, line.y + (pitch - side) / 2, 0, side, side, sprite)
                    val amount = item.amount
                    val w = type.width(font, amount, 10, Role.FIGURE) + 3
                    val label = wb(item.name)
                    text(line.copy(x = line.x + side + 4, width = line.width - w - side - 5), label, M_TEXT, 10)
                    text(line.copy(x = line.right - w, width = w), amount,
                        if (item.key == shortage) M_WARN else M_TITLE, 10, Role.FIGURE, right = true)
                    g.fill(line.x, line.bottom - 1, line.right, line.bottom, 0x553b556d)
                    if (hot(line)) hint = Component.translatable(item.key)
                }
                if (!supply) y += paragraph(viewport.copy(y = y + 6), wb("supply"), lines = 6) + 6
            }
        }
        limit = (y + scroll - viewport.bottom).coerceAtLeast(0)
        scroll = scroll.coerceAtMost(limit)
        val bar = viewport.copy(x = viewport.right - 1, width = pad + 1)
        scroll = track.bind(bar, scroll, viewport.height, limit)
        track.draw(g, hot(bar), M_RULE, M_GOLD, M_TITLE)
        if (limit > 0 && hot(bar)) hint = Component.translatable("gt_shanhai.millennium.ui.diagnostics.scroll")
    }
}
