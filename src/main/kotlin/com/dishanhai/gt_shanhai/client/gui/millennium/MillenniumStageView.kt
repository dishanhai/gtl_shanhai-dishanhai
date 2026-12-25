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

internal fun MillenniumOrderFrame.aeStage() = stage().takeIf { state() == "planning" || plan() != null }

internal fun MillenniumOrderFrame.completeSupply() = notes().isEmpty() &&
    (state() == "covered" || state() == "submitted" && accepted() > 0 && accepted() == total())

/** Each subscription owns one AE quote. A timeout alone cannot unlock its old submit button. */
internal class MillenniumBuildRequest(val kind: Int, val stage: Int, private val previous: MillenniumOrderFrame?,
                                     private val subscription: Int, private val sentAt: Long) {
    fun waiting(latest: MillenniumOrderFrame?, fence: Int): Boolean {
        if (subscription != fence) return false
        if (latest === previous || latest?.stage() != stage) return true
        // An offer may already be travelling when the player cancels a calculation.
        return kind == MillenniumBuildOrders.CANCEL && latest.aeStage() != null
    }

    fun timedOut(now: Long) = now - sentAt > 25_000L
}

/** The creative job owns the entire controller. Its progress is independent of the browsed design. */
internal class MillenniumStageStatus(selected: Int, work: MillenniumWork?, reply: MillenniumOrderFrame?,
                                     pendingCreative: Int = 0) {
    private val building = reply?.takeIf { it.state() == "building" }
    val destination = building?.stage() ?: pendingCreative.takeIf { it > 0 }
    val percent = building?.takeIf { it.total() > 0 }?.let {
        (it.accepted() * 100L / it.total()).coerceIn(0, 99).toInt()
    }
    // The receipt can arrive before the next research sample. Don't offer to build a certified layer again.
    val syncing = reply?.state() == "built" && (work?.grade() ?: 0) < reply.stage()
    val busy = destination != null || syncing
    val order = work?.takeIf { !busy && it.busy() && it.target() == selected }
    val shortage = order?.takeIf { it.state() == "material" }?.missing()
}

private data class CreativeReview(val installed: Int, val destination: Int, val workId: Long)

internal class MillenniumStageLayout(layout: MillenniumLayout) {
    private val space = layout.workspace
    private val gap = if (layout.sideBySide) 6 else 4
    private val height = (space.height / 6).coerceIn(if (space.height >= 185) 41 else 29, 60)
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

/** Browsing a stage never installs it. Creative placement requires a separate, reviewed request. */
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
    private var request: MillenniumBuildRequest? = null
    private var unsent = false
    private var reviewing: CreativeReview? = null
    private fun choose(level: Int) {
        track.hide()
        reviewing = null
        unsent = false
        // Only cache immutable bill data. Resolve the atlas at draw time after a resource reload.
        materials = MillenniumWork.materials(level).map { Material(it.key, it.value) }
        ordered = materials
        missing = null
        grade = level
        supply = false
        scroll = 0
        limit = 0
    }

    fun open(sample: Research?, selection: String?, latest: MillenniumOrderFrame? = null) {
        selector.reset()
        node = selection
        val e = sample?.let(::MillenniumEvolution)
        choose(latest?.aeStage() ?: latest?.takeIf { it.state() == "building" }?.stage() ?: request?.stage ?: when {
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

    fun draw(frame: MillenniumBenchFrame, record: Research?, stale: Boolean, actions: MillenniumActions,
             plan: MillenniumTechPlan, back: () -> Unit,
             review: (String, Boolean) -> Unit, observe: () -> Unit) = with(frame) {
        val layout = MillenniumStageLayout(a)
        val e = record?.takeIf { it.techIssue(stale) == null }?.let(::MillenniumEvolution)
        val current = e?.grade ?: 0
        val creative = Minecraft.getInstance().player?.isCreative == true
        val latest = actions.constructionReply
        val now = Util.getMillis()
        val pending = request?.takeIf { it.waiting(latest, actions.constructionSubscription) }
        request = pending
        val awaiting = pending != null
        val timedOut = pending?.timedOut(now) == true
        val aeStage = pending?.takeUnless { it.kind == MillenniumBuildOrders.CREATIVE }?.stage ?: latest?.aeStage()
        val reply = latest?.takeIf { it.stage() == grade && !awaiting }
        val stage = MillenniumStageStatus(grade, e?.work, latest,
            pending?.takeIf { it.kind == MillenniumBuildOrders.CREATIVE }?.stage ?: 0)
        val editable = e != null && record?.access() == "write"
        val activeRequest = awaiting || stage.busy || aeStage != null || plan.pending
        val canBuild = current in 1 until grade && !stage.busy
        val proposal = if (creative && editable && canBuild && !activeRequest)
            CreativeReview(current, grade, e.work.id()) else null
        if (reviewing != proposal) reviewing = null
        fun send(kind: Int) {
            if (request != null) return
            val id = if (kind == MillenniumBuildOrders.SUBMIT) reply?.plan() else null
            unsent = actions.constructionReply !== latest || !actions.construction(kind, grade, id)
            if (unsent) {
                Minecraft.getInstance().narrator.sayNow(techText("receipt.unsent"))
            } else {
                request = MillenniumBuildRequest(kind, grade, latest, actions.constructionSubscription, Util.getMillis())
            }
            reviewing = null
            scroll = 0
        }
        val star = camera.isolate == 6
        val switch = layout.switch
        val name = techText("step.$grade", gradeNumber(grade))
        if (layout.inline) text(layout.title.copy(y = layout.header.y, height = 11), wb("preview"), M_MUTED, 9)
        text(layout.title, wb("stage", name, stellarName(grade)), M_TITLE, if (layout.inline) 13 else 10, Role.TITLE)
        switch.glass(g, true)
        val half = switch.copy(width = switch.width / 2)
        action(half, "preview:assembly", wb("assembly"), !star, run = if (cameraReady) ({ camera.focus(0) }) else null)
        action(switch.copy(x = half.right, width = switch.right - half.right),
            "preview:star", techText("stellar"), star, run = if (cameraReady) ({ camera.focus(6) }) else null)
        camera(layout.model, camera, grade, true, observe)
        layout.strip.glass(g, true)
        val highlight = selector.frame(layout.stages[grade - 1], MillenniumGlass.reduceMotion, System.nanoTime())
        val workTarget = e?.work?.takeIf { !stage.busy && it.building() }?.target()
        layout.stages.forEachIndexed { i, box ->
            val level = i + 1
            val caption = techText("step.$level", gradeNumber(level))
            val state = when {
                stage.destination == level -> stage.percent?.let { millenniumWorkLabel("percent", it) }
                    ?: orderText(if (awaiting) "pending" else "building")
                aeStage == level -> orderText("prepare")
                e != null && workTarget == level -> e.state()
                current == level -> techText("here")
                current > level -> techText("installed")
                else -> techText("studies", studyThreshold(level))
            }
            val description = wb("stage", caption, state)
            action(box, "stage:$level", description, level == grade, label = Component.empty()) {
                if (grade != level) choose(level)
                MillenniumTechSounds.play("select")
                Minecraft.getInstance().narrator.sayNow(description)
            }
            val ink = when {
                level == stage.destination || level == aeStage || level == workTarget -> M_WARN
                level <= current -> M_GOOD
                else -> M_MUTED
            }
            val wide = box.width >= 52 && box.height >= 46
            val showState = wide || box.width >= 32 && box.height >= 35
            val top = box.copy(height = box.height - if (showState) 13 else 0)
            val titleInk = if (level == grade) M_GOLD else M_TITLE
            if (wide) {
                val inset = ((1f - selector.weight(box)) * 2f).toInt()
                drawMillenniumStar(g, top.copy(height = top.height - 12).inset(inset), level)
                text(top.copy(y = top.bottom - 12, height = 12), caption, titleInk, 9, center = true)
            } else {
                val side = if (top.width >= 32) minOf(top.height, top.width - 14) else 0
                if (side > 0) drawMillenniumStar(g, top.copy(width = side), level)
                text(top.copy(x = top.x + side, width = top.width - side), Component.literal(gradeNumber(level)),
                    if (showState) titleInk else ink, 9, Role.ACTION, center = true)
            }
            if (showState) text(box.copy(y = box.bottom - 13, height = 12), state, ink, 9, center = true)
            else if (ink != M_MUTED) g.fill(box.x + 2, box.bottom - 2, box.right - 2, box.bottom - 1, ink)
            if (hot(box)) hint = description
        }
        g.fill(highlight.x + 3, highlight.y, highlight.right - 3, highlight.y + 1, stellarTint(grade))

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
        val eligible = e != null && !stage.busy && !e.active && e.building && e.target == grade &&
            record?.access() == "write" && record.current().status(target) == "ready"
        val caption = when {
            eligible -> wb("research", techName(target))
            e?.active == true -> wb("order", techName(target))
            else -> millenniumWorkLabel("research")
        }
        val direct = creative && canBuild && aeStage == null
        val prepare = !creative && canBuild && aeStage == null && materials.isNotEmpty()
        val serverPlan = reply?.plan()
        g.fill(go.x, go.y - 2, go.right, go.y - 1, M_RULE)
        when {
            reviewing != null -> {
                // Keep a second click at the original button's centre off the confirm target.
                val cancel = go.copy(width = (go.width - 4) / 2)
                val confirm = go.copy(x = cancel.right + 4, width = go.right - cancel.right - 4)
                action(cancel, "creative-cancel:$grade", techText("cancel")) { reviewing = null; scroll = 0 }
                action(confirm, "creative-confirm:$grade", wb("stage", techText("confirm"), gradeNumber(grade)),
                    primary = true) { send(MillenniumBuildOrders.CREATIVE) }
            }
            aeStage != null && aeStage != grade -> action(go, "ae-return:$aeStage",
                orderText("return_plan", gradeNumber(aeStage)), primary = true) { choose(aeStage) }
            awaiting -> text(go, if (timedOut) techText("receipt.timeout") else orderText("pending"),
                if (timedOut) M_WARN else M_TEXT, center = true)
            aeStage != null -> action(go, "ae-cancel:$grade", orderText("cancel"),
                run = if (editable) ({ send(MillenniumBuildOrders.CANCEL) }) else null)
            direct -> action(go, "creative:$grade", orderText("creative"), primary = true,
                run = if (proposal == null) null else ({ reviewing = proposal; scroll = 0; unsent = false }))
            prepare -> action(go, "ae-order:$grade", orderText("prepare"), primary = true,
                run = if (editable && !activeRequest) ({ send(MillenniumBuildOrders.PREVIEW) }) else null)
            else -> action(go, "preview:research", caption, primary = !stage.busy) { review(target, eligible) }
        }
        val viewport = inner.copy(width = inner.width - 3, y = status.bottom + 3, height = go.y - status.bottom - 6)
        var y = viewport.y - scroll
        val pitch = if (compact) 16 else if (viewport.height < 270) 19 else 22
        fun row(size: Int = pitch) = viewport.copy(y = y, height = size).also { y += size }
        fun note(message: Component, ink: Int = M_MUTED) {
            y += paragraph(viewport.copy(y = y + 3), message, ink, Int.MAX_VALUE) + 7
        }
        fun progress(percent: Int) {
            val bar = row(7)
            g.fill(bar.x, bar.y, bar.right, bar.y + 2, M_RULE)
            g.fill(bar.x, bar.y, bar.x + bar.width * percent / 100, bar.y + 2, M_GOLD)
        }
        clipped(viewport) {
            val shell = MillenniumGeometry.LAYERS.getOrNull(grade - 1)
            val threshold = studyThreshold(grade)
            val duration = if (grade == 1) null else MillenniumWork.duration(grade - 1, threshold - 1) / 20
            val spec = shell?.let { wb("shell", it.radius().toInt(), it.panels().size) } ?: gradeName(grade)
            if (reviewing != null) {
                text(row(), wb("stage", orderText("creative"), name), M_GOLD, 11, Role.TITLE)
                val comparison = row(if (compact) 42 else 62)
                val left = comparison.copy(width = (comparison.width - 16) / 2)
                val right = left.moved(left.width + 16, 0)
                fun showGrade(area: WorkbenchArea, level: Int, color: Int) {
                    drawMillenniumStar(g, area.copy(height = area.height - 13), level)
                    text(area.copy(y = area.bottom - 13, height = 13), techText("step.$level", gradeNumber(level)),
                        color, 9, Role.ACTION, center = true)
                }
                showGrade(left, current, M_GOOD)
                showGrade(right, grade, M_GOLD)
                text(comparison.copy(x = left.right, width = 16), Component.literal("→"), M_TITLE, center = true)
                val rule = row(4)
                g.fill(rule.x, rule.y + 2, rule.right, rule.y + 3, M_RULE)
                note(orderText("creative_note"), M_TEXT)
                if (e?.active == true) note(orderText("creative_busy"), M_WARN)
                return@clipped
            }
            if (unsent) note(techText("receipt.unsent"), M_WARN)
            val researchInfo = !stage.busy && serverPlan == null
            val certified = reply?.state() == "built"
            text(row(), if (researchInfo && current < grade && duration != null) wb("time", spec, duration) else spec,
                M_TITLE, 11, Role.ACTION)
            if (certified) note(orderText("built", grouped(reply.accepted().toLong())), M_GOOD)
            if (stage.destination != null) {
                val targetName = techText("step.${stage.destination}", gradeNumber(stage.destination))
                val label = wb("stage", orderText("creative"), targetName)
                val line = row()
                if (stage.percent == null) text(line, label, M_GOLD, 10, Role.ACTION)
                else {
                    val value = millenniumWorkLabel("percent", stage.percent)
                    val width = type.width(font, value, 10, Role.FIGURE) + 3
                    text(line.copy(width = line.width - width), label, M_GOLD, 10, Role.ACTION)
                    text(line.copy(x = line.right - width, width = width), value, M_GOLD, 10, Role.FIGURE, right = true)
                    progress(stage.percent)
                }
                if (!awaiting) note(orderText("building"), M_TEXT)
                if (e?.active == true) note(orderText("creative_busy"))
            } else if (stage.syncing) {
                text(row(), techText("refresh"), M_MUTED)
            } else if (stage.order != null && e != null && researchInfo) {
                if (!stage.order.building()) {
                    note(wb("stage", millenniumWorkLabel("tech_study"), techName(stage.order.node())), M_TITLE)
                }
                text(row(), wb("stage", e.state(), e.clock()), if (e.work.running()) M_GOOD else M_WARN)
                progress(100 * e.work.ticks() / e.work.duration())
                if (!e.work.running()) note(e.shortage() ?: techText("why." + e.work.state()), M_WARN)
            } else if (researchInfo) note(wb("form.$grade"))
            if (canBuild && researchInfo && stage.order == null) text(row(), wb("threshold", threshold), M_GOLD)
            if (serverPlan != null) {
                note(orderText("review", reply.accepted(), reply.total()), M_TEXT)
                if (reply.outputs().isNotEmpty()) text(row(), orderText("outputs"), M_TITLE, 10, Role.ACTION)
                for (output in reply.outputs()) note(output, M_TEXT)
                if (reply.inputs().isNotEmpty()) text(row(), orderText("inputs"), M_TITLE, 10, Role.ACTION)
                for (input in reply.inputs()) note(input)
                for (warning in reply.notes()) note(warning, M_WARN)
                val confirm = row(h)
                if (viewport.contains(confirm)) action(confirm, "ae-confirm:$serverPlan",
                    orderText(if (reply.accepted() < reply.total() || reply.notes().isNotEmpty()) "partial" else "submit"),
                    primary = true, run = if (editable && canBuild && !creative && !plan.pending)
                        ({ send(MillenniumBuildOrders.SUBMIT) }) else null)
                return@clipped
            }
            if (!certified && reply != null && stage.destination == null) {
                val ink = when {
                    reply.completeSupply() -> M_GOOD
                    reply.state() == "planning" || reply.state() == "cancelled" -> M_MUTED
                    else -> M_WARN
                }
                note(orderText(reply.state(), reply.accepted(), reply.total()), ink)
                for (warning in reply.notes()) note(warning, M_WARN)
            }
            val shortage = stage.shortage.takeIf { researchInfo }
            val pause = plan.submitted?.takeIf { it.action == "pause" && it.workId == stage.order?.id() }
            if (pause != null) {
                val result = plan.result
                note(techText(if (result.isEmpty()) "pending" else "receipt.$result"), when (result) {
                    "paused" -> M_GOOD
                    "" -> M_TEXT
                    else -> M_WARN
                })
            }
            if (shortage != null && e != null && record != null) {
                note(orderText("retry_note"))
                val button = row(h)
                if (viewport.contains(button)) action(button, "construction-pause", orderText("pause"),
                    run = if (editable && !plan.pending && !awaiting) ({
                        val pauseRequest = MillenniumProposal("pause", e.work.node(), record.current().revision(), e.work.id())
                        plan.review(pauseRequest, record)
                        if (plan.quote === pauseRequest) plan.confirm(actions.snapshot?.tick() ?: 0L,
                            Util.getMillis(), actions::submitResearch)
                    }) else null)
            }
            if ((direct || prepare) && (eligible || e?.active == true)) {
                val link = row(h)
                if (viewport.contains(link)) action(link, "preview:research", caption) { review(target, eligible) }
            }
            if (missing != shortage) {
                missing = shortage
                ordered = if (shortage.isNullOrEmpty()) materials else materials.sortedByDescending { it.key == shortage }
            }
            if (ordered.isEmpty()) {
                if (grade >= 5) {
                    if (!stage.busy && !certified && current >= 4) text(row(), techText("deployed"), M_TEXT)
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
        val bar = viewport.copy(x = viewport.right + 1, width = pad + 2)
        scroll = track.bind(bar, scroll, viewport.height, limit)
        track.draw(g, hot(bar), M_RULE, M_GOLD, M_TITLE)
        if (limit > 0 && hot(bar)) hint = Component.translatable("gt_shanhai.millennium.ui.diagnostics.scroll")
    }
}
