package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchWorkspace.Companion.area
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component

/** Resolves lesson targets against the controls actually visible in this frame. */
internal class StellarTrainingGraphGuide(
    private val workspace: StellarResearchWorkspace,
    private val canvas: StellarResearchCanvas,
    private val cue: (String, String) -> ResearchArea?,
    private val findButton: (String, Boolean) -> ResearchArea?,
    private val action: (String) -> (() -> Unit)?
) {
    private fun button(id: String, enabled: Boolean = false) = findButton(id, enabled)

    fun draw(g: GuiGraphics, desk: StellarTrainingDesk, w: Int, h: Int, guideTop: Int, graphTop: Int,
             document: Boolean, immersive: Boolean, systemView: Boolean, reduced: Boolean,
             viewport: ResearchArea?, inspector: ResearchArea?, search: ResearchArea?): Component? {
        val goal = desk.graphGoal()
        var instruction: Component? = null
        if (goal != null) {
            val anchor = desk.graphAnchor(goal)
            val target = desk.graphNode(goal).takeIf(canvas.graph.byId::containsKey).orEmpty()
            val selected = target.isNotEmpty() && canvas.selected == target
            val node = nodeArea(target, viewport)
            val related = goal.related.mapNotNull { cue(it, target) }.toMutableList()
            val context = listOfNotNull(button("back"), button("orientation_entry"),
                area(0, guideTop, w, if (document || immersive) 24 else graphTop - guideTop)).toMutableList()
            val control = when (goal.type) {
                StellarTrainingEvent.Type.ZOOM -> "zoom_in"
                StellarTrainingEvent.Type.QUEUE_CHANGED -> "queue_one_$target"
                StellarTrainingEvent.Type.RESEARCH -> "research_1_$target"
                else -> anchor
            }
            val restore = when {
                document -> button("desk_back")
                immersive -> button("immersive")
                else -> null
            }
            val focus = when {
                restore != null -> {
                    instruction = StellarTrainingDesk.text("guide.return_graph")
                    restore
                }
                systemView && (target.isNotEmpty() || anchor in GRAPH_GESTURES || anchor == "tree") -> {
                    instruction = StellarTrainingDesk.text("guide.return_graph")
                    button("view_stellar")
                }
                anchor == "cert_diagnose" && button(anchor, true) == null -> {
                    instruction = StellarTrainingDesk.text("guide.return_diagnostics")
                    button("orientation_entry", true)
                }
                goal.type == StellarTrainingEvent.Type.SEARCH -> {
                    node?.let(related::add)
                    search
                }
                goal.type == StellarTrainingEvent.Type.ZOOM -> {
                    button("zoom_out", true)?.let { related.add(it) }
                    button(control, true) ?: viewport
                }
                target.isNotEmpty() && (!selected || goal.type == StellarTrainingEvent.Type.SELECT && node == null) -> {
                    instruction = if (node == null) StellarTrainingDesk.text("guide.find_node", StellarResearchCanvas.name(target))
                        else StellarTrainingDesk.text("guide.select_node", StellarResearchCanvas.name(target))
                    node ?: search
                }
                target.isNotEmpty() && goal.type == StellarTrainingEvent.Type.INSPECT -> {
                    node?.let(related::add)
                    if (inspector == null) instruction = StellarTrainingDesk.text("guide.open_details")
                    inspector ?: button("details", true)
                }
                target.isNotEmpty() && anchor == target && goal.type != StellarTrainingEvent.Type.RESEARCH ->
                    node ?: inspector
                control == "dependency" -> button("locate_prerequisite", true)
                    ?: button("path", true)
                else -> cue(control, target.ifEmpty { canvas.selected })
                    ?: when {
                        control == "favorite" || selected && control in INSPECTOR_TRAINING_ACTIONS ||
                            selected && goal.type in RESEARCH_TRAINING_ACTIONS -> {
                            val details = button("details", true)
                            instruction = StellarTrainingDesk.text(if (inspector == null) "guide.open_details"
                                else "guide.scroll_details")
                            inspector ?: details
                        }
                        else -> null
                    }
            }
            val entry = focus ?: button("orientation_entry", true)?.takeIf { !canvas.loading }?.let {
                instruction = StellarTrainingDesk.text("return_desk")
                it
            }
            if (entry != null) {
                if (inspector != null && (selected || control == "favorite" || control == "cert_diagnose"))
                    context.add(inspector)
                if (control == "dependency") button("path", true)?.let { related.add(it) }
                if (goal.type in RESEARCH_TRAINING_ACTIONS) context.add(area(0, 29, w, 13))
                StellarTrainingFocus.draw(g, area(0, 0, w, h), listOf(entry) + related,
                    desk.strongFocus(), if (reduced) .7 else 1.0, context = context)
            }
        }
        if (goal == null && (document || immersive)) return null
        return desk.graphHeading(instruction)
    }

    fun applyCue(id: String, target: String, viewport: ResearchArea?, desk: StellarTrainingDesk?,
                 executionMenu: Boolean): Boolean {
        when (id) {
            "graph_exit" -> desk?.returnFromGraph()
            "technology" -> {
                workspace.focusTrainingNode(target)
                workspace.selectedCue()
            }
            "search" -> if (target.isNotBlank()) {
                canvas.finishSearch()
                workspace.focusTrainingNode(target)
            }
            "zoom" -> workspace.zoom(1.0)
            "pan" -> viewport?.let { workspace.release(it.cx + 18, it.cy + 8, 2) }
            "dependency" -> {
                val locate = action("locate_prerequisite")
                if (locate != null) locate()
                else canvas.graph.byId[target]?.dependencies?.firstOrNull()?.let(workspace::focusLinked)
            }
            "filter" -> action("training_filter")?.invoke()
            else -> {
                val control = action(id)
                if (control == null) {
                    if (id.startsWith("queue_one_") && !executionMenu) action("execution_options")?.invoke()
                    return false
                }
                control()
            }
        }
        return true
    }

    fun advanceGesture(cue: String, target: String, previous: Double, fraction: Double,
                       viewport: ResearchArea?) {
        when (cue) {
            "pan" -> {
                val view = viewport ?: return
                if (fraction < .45) return
                if (previous < .45) workspace.press(view.cx, view.cy, 2)
                val current = ((fraction - .45) / .55).coerceIn(0.0, 1.0)
                val step = current - ((previous - .45) / .55).coerceIn(0.0, 1.0)
                workspace.drag(view.cx + 18 * current, view.cy + 8 * current, 2, 18 * step, 8 * step)
            }
            "search" -> {
                if (fraction < .45) return
                if (previous < .45) canvas.focusSearch()
                val query = StellarResearchCanvas.name(target).string.take(32)
                fun letters(value: Double) = (((value - .45) / .55).coerceIn(0.0, 1.0) * query.length + .0001).toInt()
                for (index in letters(previous) until letters(fraction)) canvas.typed(query[index], 0)
            }
        }
    }

    private fun nodeArea(id: String, viewport: ResearchArea?): ResearchArea? {
        val node = canvas.graph.byId[id] ?: return null
        val hit = cue(id, "") ?: return null
        val size = (node.radius * canvas.camera.pose.scale + 4).coerceIn(10.0, 42.0)
        val label = Minecraft.getInstance().font.width(StellarResearchCanvas.name(id)).coerceAtMost(190) * .5 + 3
        val half = maxOf(size, label)
        return viewport?.intersect(ResearchArea(hit.cx - half, hit.cy - size, hit.cx + half, hit.cy + size + 24))
    }

    private companion object {
        private val GRAPH_GESTURES = setOf("search", "zoom", "pan")
        private val INSPECTOR_TRAINING_ACTIONS = setOf("cert_scan", "cert_promote")
        private val RESEARCH_TRAINING_ACTIONS = setOf(StellarTrainingEvent.Type.QUEUE_CHANGED, StellarTrainingEvent.Type.RESEARCH)
    }
}
