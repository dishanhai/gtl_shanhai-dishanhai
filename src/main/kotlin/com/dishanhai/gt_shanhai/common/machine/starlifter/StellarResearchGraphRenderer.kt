package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.client.renderer.preview.StellarResearchNodePass
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.ResearchEffect
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchPresentation.Beat
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchPresentation.Kind
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchWorkspace.Companion.GOLD
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi.motion
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation.BlendCurve.SMOOTHSTEP
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.mojang.blaze3d.vertex.VertexConsumer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.renderer.LightTexture
import net.minecraft.client.renderer.RenderType
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import org.joml.Matrix4f
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal class StellarResearchGraphRenderer {
    data class Show(val event: StellarResearchPresentation.Event?, val frame: StellarResearchPresentation.Frame?,
                    val paths: Set<String>, val startup: StellarResearchStartup? = null,
                    val returning: String? = null, val returnProgress: Double = 1.0)
    private val nodes = ArrayList<StellarResearchGraph.Node>()
    private val edges = ArrayList<StellarResearchGraph.Edge>()
    private val labels = ArrayList<ResearchArea>()
    private val names = HashMap<String, String>()
    private var language: Language? = null
    private val instances = StellarResearchNodePass()
    private var lastGraph: StellarResearchGraph? = null
    private var lastVisible: ResearchArea? = null
    private var lastOverview = false
    private var lastMorphing = false
    private var lastPath: Set<String> = emptySet()
    private var lastSignals: Set<String> = emptySet()
    private var lastPending = ""
    private var lastGuided = false
    private var lastFocus = ""
    private var lastFocusStage = -1
    private val selectionGlow = motion().springTable<String>(Spring.HOVER)
    private val pathMotion = motion().animation(Spring.PANEL, 1f)
    private var selectedPath: Set<String> = emptySet()
    private var outgoingPath: Set<String> = emptySet()
    private var selectedId = ""
    private var hovered = ""
    private var formerlyHovered = ""

    fun release() = instances.close()

    fun draw(g: GuiGraphics, canvas: StellarResearchCanvas, mx: Double, my: Double, now: Long, reduced: Boolean,
             pending: String, show: Show?, budget: StellarResearchRenderBudget?) {
        val quality = budget?.quality ?: 0
        val instanced = budget != null && instances.available()
        val moteLimit = budget?.motes ?: 12
        val softLimit = budget?.softNodes ?: 0
        val event = show?.event
        val frame = show?.frame
        val kind = event?.kind
        val targets = event?.ids.orEmpty()
        val energized = show?.paths.orEmpty()
        val stageReveal = frame?.stageReveal ?: -1
        val revealing = stageReveal != -1
        val wave = frame?.wave ?: -1.0
        val charge = frame?.charge ?: 0.0
        val phase = frame?.beat
        val unlock = kind == Kind.UNLOCK
        val singularity = kind == Kind.OMEGA || kind == Kind.ASCENSION
        val resonant = kind == Kind.PROMOTION || singularity
        val legacy = event?.legacy != null
        val view = canvas.view
        val camera = canvas.camera
        val scale = camera.pose.scale
        val lod = camera.lod
        val overview = lod < .58 && canvas.graph.nodes.size > 100
        val distant = scale < .19
        val guided = !canvas.showAllLinks
        val morphing = canvas.morphing && canvas.graph.nodes.size <= 500
        val startup = show?.startup
        val reveal = startup?.graph ?: 1.0
        val fadeOnly = startup?.mode == StellarResearchStartup.Mode.STILL
        val light = budget?.startupLight == true
        fun nodeReveal(node: StellarResearchGraph.Node, x: Double, y: Double): Double {
            if (reveal >= 1.0 || fadeOnly) return reveal
            val delay = StellarResearchStartup.nodeDelay(node, canvas.graph, view, x, y)
            return ((reveal - delay) / .31).coerceIn(0.0, 1.0)
        }
        fun nodeRadius(node: StellarResearchGraph.Node, selected: Boolean, progress: Double): Double =
            maxOf(if (selected) 3.8 else 1.6, node.radius * scale) * if (fadeOnly) 1.0 else (.91 + progress * .09)
        fun offset(progress: Double) = if (fadeOnly) 0.0 else (1 - progress) * 4
        fun opacity(color: Int, progress: Double) = alpha(color, ((color ushr 24) * progress).roundToInt())
        val visible = camera.visible(view).expand(40 / scale)
        val pathIds = if (canvas.pathEnabled && !guided) canvas.visualPath else emptySet()
        if (selectedPath !== pathIds || selectedId != canvas.selected) {
            outgoingPath = selectedPath
            selectedPath = pathIds
            selectedId = canvas.selected
            pathMotion.snapTo(if (reduced) 1f else 0f)
            if (!reduced) pathMotion.blendTo(1f, now, 0, 260, SMOOTHSTEP)
        }
        val pathMix = pathMotion.sample(now, reduced).coerceIn(0f, 1f)
        if (pathMix >= 1f) outgoingPath = emptySet()
        val focusStage = minOf(canvas.activeStage + 1, canvas.graph.stages.lastIndex.coerceAtLeast(0))
        if (lastGraph !== canvas.graph || visible != lastVisible || overview != lastOverview || lastMorphing != morphing ||
            guided != lastGuided || guided && (lastFocus != canvas.selected || lastFocusStage != focusStage) ||
            (overview || guided) && (lastPath !== pathIds || lastSignals !== energized || pending != lastPending)) {
            StarLifterProfile.begin("stellar.research.visible_query", false).use {
                if (morphing) {
                    nodes.clear()
                    nodes.addAll(canvas.graph.nodes)
                    edges.clear()
                    if (!guided) edges.addAll(canvas.graph.allEdges())
                    else {
                        edges.addAll(canvas.graph.allEdges().filter(StellarResearchGraph.Edge::guide))
                        edges.addAll(canvas.graph.focusEdges(canvas.selected, focusStage, distant).filterNot(StellarResearchGraph.Edge::guide))
                    }
                } else {
                    canvas.graph.visibleNodes(visible, nodes)
                    if (guided) {
                        val focus = canvas.graph.focusEdges(canvas.selected, focusStage, distant)
                        canvas.graph.visibleGuidedEdges(visible, edges, focus)
                        if (energized.isNotEmpty() || pending.isNotEmpty())
                            canvas.graph.addEmphasizedEdges(visible, edges, energized + pending, true)
                    } else {
                        canvas.graph.visibleEdges(visible, edges, overview)
                        if (overview) canvas.graph.addEmphasizedEdges(visible, edges, pathIds + outgoingPath + energized + pending)
                    }
                }
            }
            lastGraph = canvas.graph
            lastVisible = visible
            lastOverview = overview
            lastMorphing = morphing
            lastPath = pathIds
            lastSignals = energized
            lastPending = pending
            lastGuided = guided
            lastFocus = canvas.selected
            lastFocusStage = focusStage
        }
        val hover = canvas.hit(mx, my)?.id
        if (hover.orEmpty() != hovered) {
            formerlyHovered = hovered
            hovered = hover.orEmpty()
        }
        selectionGlow.sweep(now)
        val time = (now % 100_000) / 1000.0 * ShanhaiUiClientConfig.researchMotion()
        val flowing = !reduced && quality >= 1 && ResearchEffect.LINKS.enabled()
        val glow = quality >= 2 && ResearchEffect.GLOW.enabled()
        val ripple = !reduced && ResearchEffect.RIPPLE.enabled()
        val shadows = quality >= 2 && ResearchEffect.SHADOW.enabled()
        val svg = StellarResearchMaterials.ready
        val font = Minecraft.getInstance().font
        val currentLanguage = Language.getInstance()
        if (language !== currentLanguage) {
            names.clear()
            language = currentLanguage
        }
        g.flush()
        try {
            var ink = ResearchInk(g)
            if (budget != null) StellarResearchStartupArt.grid(ink, view, camera, startup, light)
            if (reveal <= 0.0) return
            for ((index, radius) in canvas.graph.orbits.withIndex()) {
                if (radius == 0.0) continue
                val x = camera.screenX(view, 0.0)
                val y = camera.screenY(view, 0.0)
                ink.outline(CIRCLE, x, y, radius * scale, opacity(0x3a627eab + index * 0x00040603, reveal), .75)
                if (resonant && wave >= 0 && (kind != Kind.PROMOTION || index == (event!!.stage / 4).coerceIn(0, 3))) {
                    val strength = (1 - kotlin.math.abs(wave - (.15 + index * .18)) * 2.0).coerceAtLeast(0.0)
                    ink.outline(CIRCLE, x, y, radius * scale + 3, alpha(0xfff8d99b.toInt(), (strength * 195).toInt()),
                        1.7, wave * PI / 2, 24)
                }
            }
            val labelRadius = canvas.graph.orbits.first() - 40
            if (lod < 1 && labelRadius > 0) {
                for (branch in StellarResearchGraph.Branch.entries.drop(1)) {
                    val x = camera.screenX(view, cos(branch.angle) * labelRadius)
                    val y = camera.screenY(view, sin(branch.angle) * labelRadius)
                    ink.outline(HEX, x, y, 3.0, opacity(branch.color, reveal), .7)
                }
            }
            StarLifterProfile.begin("stellar.research.motion.path", false).use {
            var motes = 0
            for (edge in edges) {
                if (!canvas.shows(edge.from) || !canvas.shows(edge.to)) continue
                val path = edge.to.id in pathIds && edge.from.id in pathIds
                val leaving = edge.to.id in outgoingPath && edge.from.id in outgoingPath
                val pathWeight = when {
                    path && leaving -> 1f
                    path -> pathMix
                    leaving -> 1f - pathMix
                    else -> 0f
                }
                val active = canvas.level(edge.from.id) > 0 && (!revealing || edge.from.id !in targets || edge.from.stage <= stageReveal)
                val completed = active && canvas.level(edge.to.id) > 0 &&
                        (!revealing || edge.to.id !in targets || edge.to.stage <= stageReveal)
                val signal = edge.to.id == pending || edge.to.id in energized && phase != null &&
                        (!revealing || edge.to.stage <= stageReveal) &&
                        (phase >= Beat.CONVERGE || !unlock) &&
                        (!unlock || edge.to.id in targets || phase >= Beat.REVEAL)
                val selectedLink = edge.from.id == canvas.selected || edge.to.id == canvas.selected
                if (overview && !guided && pathWeight <= 0f && !edge.principal && !edge.promotion && !signal) continue
                val link = if (reveal >= 1.0 || fadeOnly) 1.0 else {
                    val parent = StellarResearchStartup.nodeDelay(edge.from, canvas.graph, view,
                        canvas.screenX(edge.from), canvas.screenY(edge.from))
                    val child = StellarResearchStartup.nodeDelay(edge.to, canvas.graph, view,
                        canvas.screenX(edge.to), canvas.screenY(edge.to))
                    val starts = maxOf(parent + .08, child - .14)
                    ((reveal - starts) / .22).coerceIn(0.0, 1.0)
                }
                val extent = if (link >= 1.0) edge.x.lastIndex.toDouble() else edge.position(link)
                if (extent <= 0.0) continue
                val engineering = edge.from.engineeringNode || edge.to.engineeringNode
                val advancement = edge.to.kind == StellarEngineeringCertification.Kind.STAGE_ADVANCEMENT ||
                        edge.to.kind == StellarEngineeringCertification.Kind.OPERATION_PERMISSION
                val affected = engineering && (canvas.certificate(edge.from.id) == StellarEngineeringCertification.State.INVALIDATED ||
                        canvas.certificate(edge.to.id) == StellarEngineeringCertification.State.INVALIDATED)
                val baseColor = when {
                    signal -> alpha(edge.to.branch.color, 225)
                    guided && !selectedLink -> if (affected) 0x63ed886d else 0x7cb5a380
                    affected -> 0xdded886d.toInt()
                    advancement || edge.promotion -> if (completed) 0xffebcc88.toInt() else 0xffa8926b.toInt()
                    engineering && completed -> 0xc276d795.toInt()
                    engineering && edge.from.engineeringNode -> 0x967ad4dd.toInt()
                    engineering -> 0xa7b2a2ee.toInt()
                    completed -> 0x9a66e5e1.toInt()
                    active -> alpha(edge.from.branch.color, 113)
                    else -> 0x65566e91
                }
                val tinted = if (!affected && !signal && pathWeight > 0f) StellarResearchControls.mix(baseColor,
                    if (active) 0xff9ce7fa.toInt() else 0xffedb888.toInt(), pathWeight) else baseColor
                val color = if (fadeOnly) opacity(tinted, reveal) else tinted
                val dashed = (!guided || selectedLink) && !edge.promotion && !advancement &&
                        (affected || !active || edge.crossBranch) && pathWeight <= 0f && !signal && lod >= .5
                val dashTravel = if (dashed && active && flowing && !light) (time * 16) % 8 else 0.0
                for (i in 0 until kotlin.math.ceil(extent).toInt()) {
                    val x = canvas.edgeX(edge, i)
                    val y = canvas.edgeY(edge, i)
                    val fill = minOf(1.0, extent - i)
                    val ex = x + (canvas.edgeX(edge, i + 1) - x) * fill
                    val ey = y + (canvas.edgeY(edge, i + 1) - y) * fill
                    ink.edge(view, x, y, ex, ey, color, if (edge.promotion) 1.45 else .85 + .6 * pathWeight, dashed,
                        if (dashed) dashTravel - edge.distanceAt(i) * scale else 0.0)
                }
                if (extent == edge.x.lastIndex.toDouble() && (!guided || selectedLink || signal) &&
                    (edge.promotion || lod >= .83 && (path || active || !overview))) {
                    val i = edge.x.lastIndex
                    val x = canvas.edgeX(edge, i)
                    val y = canvas.edgeY(edge, i)
                    if (view.contains(x, y)) ink.arrow(x, y, x - canvas.edgeX(edge, i - 1), y - canvas.edgeY(edge, i - 1), color)
                }
                val certificationPulse = if (!reduced && engineering) canvas.certificationPulse(edge.from.id, now) else null
                if ((flowing && (!guided || selectedLink && !distant) || certificationPulse != null || signal && !reduced) &&
                    active && motes < moteLimit && !fadeOnly) {
                    val f = certificationPulse ?: if (signal && wave >= 0) wave else if (startup != null && link < 1.0) link else
                        (time * (if (signal) 1.5 else .33 + edge.from.branch.ordinal * .025) +
                                (edge.to.id.hashCode() and 31) * .0625) % 1
                    val sample = edge.position(f)
                    if (sample > extent) continue
                    val a = sample.toInt()
                    val b = minOf(a + 1, edge.x.lastIndex)
                    val ax = canvas.edgeX(edge, a)
                    val ay = canvas.edgeY(edge, a)
                    val x = ax + (canvas.edgeX(edge, b) - ax) * (sample - a)
                    val y = ay + (canvas.edgeY(edge, b) - ay) * (sample - a)
                    if (view.contains(x, y)) {
                        ink.fill(DIAMOND, x, y, if (signal || certificationPulse != null) 2.7 else 1.65,
                            if (certificationPulse == null) alpha(edge.to.branch.color, 225) else 0xff90f0b8.toInt())
                        motes++
                    }
                }
            }
            }
            var shadowsLeft = softLimit
            val textureNodes = svg && !fadeOnly
            if (textureNodes) {
                if (reveal >= 1.0 && shadows && lod > 1.5) for (node in nodes) {
                    if (shadowsLeft == 0) break
                    if (!canvas.shows(node) || node.radius * scale < 4) continue
                    val x = canvas.screenX(node)
                    val y = canvas.screenY(node)
                    if (!overlaps(view, x + 2, y + 3, node.radius * scale + 1)) continue
                    ink.fill(shape(node), x + 2, y + 3, node.radius * scale + 1, 0x63101626)
                    shadowsLeft--
                }
                val batch = if (instanced) null else {
                    g.flush()
                    StellarResearchMaterials.batch(g)
                }
                for (node in nodes) {
                    if (!canvas.shows(node)) continue
                    val selected = node.id == canvas.selected
                    val x = canvas.screenX(node)
                    val baseY = canvas.screenY(node)
                    val progress = nodeReveal(node, x, baseY)
                    if (progress < .36) continue
                    val radius = nodeRadius(node, selected, progress)
                    if (radius < 4 && !selected && node.id != hover && node.id != pending && node.id !in energized) continue
                    val tint = when {
                        selected -> 0xff2a526d.toInt()
                        node.id == pending -> 0xff424556.toInt()
                        revealing && node.stage > stageReveal -> 0xff19263a.toInt()
                        node.id in energized && wave >= 0 -> 0xff3f5873.toInt()
                        canvas.level(node.id) > 0 || canvas.status(node.id).available -> 0xff234153.toInt()
                        else -> 0xff1c2c42.toInt()
                    }
                    val y = baseY + offset(progress)
                    if (!overlaps(view, x, y, radius * 1.04)) continue
                    val material = opacity(tint, ((progress - .36) / .64).coerceIn(0.0, 1.0))
                    if (batch != null) batch.node(x, y, radius, node, material)
                    else instances.add(x, y, radius * 1.04, StellarResearchMaterials.nodeTile(node), material)
                }
                if (instanced) instances.draw(g, StellarResearchMaterials.textureId())
                else g.flush()
                ink = ResearchInk(g)
            }
            var glowsLeft = softLimit
            for (node in nodes) {
                if (!canvas.shows(node)) continue
                val x = canvas.screenX(node)
                val baseY = canvas.screenY(node)
                val progress = nodeReveal(node, x, baseY)
                if (progress <= 0.0) continue
                val y = baseY + offset(progress)
                val selected = node.id == canvas.selected
                val shown = !revealing || node.id !in targets || node.stage <= stageReveal
                val stagedUnlock = unlock || legacy && kind != Kind.ASCENSION
                val unlocked = !stagedUnlock || node.id !in targets || phase == null || phase >= Beat.REVEAL
                val highlighted = selected || node.id == hover || node.id == pending ||
                        node.id in energized && shown && (node.id in targets || phase != null && phase >= Beat.REVEAL)
                val shape = shape(node)
                val radius = nodeRadius(node, selected, progress)
                if (!overlaps(view, x, y, radius + if (highlighted) 35 else 8)) continue
                val status = if (shown && unlocked) canvas.status(node.id) else StellarResearchCanvas.Status.DEPENDENCIES
                val lit = shown && unlocked && (status.available || status == StellarResearchCanvas.Status.COMPLETE ||
                        status == StellarResearchCanvas.Status.CAPPED)
                val complete = status == StellarResearchCanvas.Status.COMPLETE || status == StellarResearchCanvas.Status.CAPPED
                val insufficient = status == StellarResearchCanvas.Status.POINTS || status == StellarResearchCanvas.Status.STRUCTURE ||
                        status == StellarResearchCanvas.Status.DEPENDENCIES
                val relevant = !canvas.pathEnabled || node.id in pathIds || node.id in canvas.forward || highlighted
                val color = when {
                    node.engineeringNode -> when (canvas.certificate(node.id)) {
                        StellarEngineeringCertification.State.CERTIFIED -> 0xff74e1a3.toInt()
                        StellarEngineeringCertification.State.SCANNING, StellarEngineeringCertification.State.VERIFYING,
                        StellarEngineeringCertification.State.REVALIDATING -> 0xff72dfeb.toInt()
                        StellarEngineeringCertification.State.INVALIDATED, StellarEngineeringCertification.State.FAILED -> 0xffef9571.toInt()
                        StellarEngineeringCertification.State.LOCKED -> 0xff7185a1.toInt()
                        else -> node.branch.color
                    }
                    selected -> 0xffffe7af.toInt()
                    complete -> 0xffefd39a.toInt()
                    status.available -> 0xff79d6ea.toInt()
                    insufficient -> 0xffcbaa73.toInt()
                    lit || highlighted -> node.branch.color
                    else -> 0xff69819f.toInt()
                }
                val hoverStrength = when {
                    reduced -> if (highlighted) 1f else 0f
                    selected || node.id == hovered -> selectionGlow.follow(node.id, 1f, now)
                    node.id == formerlyHovered -> selectionGlow.follow(node.id, 0f, now)
                    else -> 0f
                }
                val rim = opacity(alpha(color, (if (highlighted) 243 else if (lit) 215 else if (relevant) 145 else 104) +
                        (12 * hoverStrength).roundToInt() - if (relevant) 0 else (42 * pathMix).roundToInt()),
                    if (fadeOnly || radius < 4) progress else minOf(1.0, progress * 2))
                if (radius < 4 && !highlighted) {
                    val extent = radius * .67
                    if (instanced) {
                        if (overlaps(view, x, y, extent)) instances.add(x, y, extent, 0, rim)
                    } else ink.mark(x, y, extent, rim)
                    continue
                }
                if (progress >= 1.0 && !textureNodes && shadows && lod > 1.5 && shadowsLeft > 0 && overlaps(view, x + 2, y + 3, radius + 2)) {
                    ink.fill(shape, x + 2, y + 3, radius + 2, 0x77101626)
                    shadowsLeft--
                }
                if (progress >= 1.0 && glow && lod > .65 && (highlighted ||
                        status.available && glowsLeft > 0 && overlaps(view, x, y, radius + 6))) {
                    ink.outline(shape, x, y, radius + 2.5, alpha(color, 40 + (24 * hoverStrength).roundToInt()), 1.2)
                    ink.outline(shape, x, y, radius + 4.5, alpha(color, 20 + (15 * hoverStrength).roundToInt()), 1.6)
                    if (!highlighted) glowsLeft--
                }
                if (!textureNodes) ink.fill(shape, x, y, radius,
                    opacity(if (highlighted) 0xff193752.toInt() else if (lit) 0xff132a3c.toInt() else 0xff101b2c.toInt(), progress))
                ink.outline(shape, x, y, radius, rim, if (highlighted) 1.5 else .85, trim = if (fadeOnly) 1.0 else progress)
                if (selected) ink.outline(OCTAGON, x, y, radius + 2 + 4 * pathMix,
                    opacity(alpha(color, (115 + 105 * pathMix).roundToInt()), progress), 1.2, trim = if (fadeOnly) 1.0 else progress)
                if (lod > .52 && radius >= 5) {
                    val iconProgress = if (fadeOnly) progress else ((progress - .18) / .82).coerceIn(0.0, 1.0)
                    val handoff = if (node.id == show?.returning)
                        StellarResearchStartup.ease(((show.returnProgress - .82) / .18).coerceIn(0.0, 1.0)) else 1.0
                    val opacity = (((lod - .5) * 350).toInt().coerceIn(0, if (lit || highlighted) 255 else 152) *
                        iconProgress * handoff).roundToInt()
                    val side = radius * 1.45
                    if (opacity > 0 && !StellarResearchVectors.iconPath(g, node.id, x - side * .5, y - side * .58,
                            side, opacity, if (fadeOnly || light) 1.0 else iconProgress)) {
                        drawGlyph(ink, node.branch, x, y, radius * .61, alpha(color, opacity))
                    }
                }
                if (startup != null && !fadeOnly && lit && canvas.graph.layers.layer(node.id) == 0 && progress < 1.0) {
                    ink.outline(CIRCLE, x, y, radius + 3 + 23 * progress, opacity(0xa966e5e1.toInt(), 1.0 - progress),
                        if (light) .8 else 1.15)
                }
                if (progress < .74) continue
                if (node.engineeringNode && radius >= 6) {
                    ink.outline(HEX, x, y, radius * .78, alpha(color, 150), .8)
                    if (selected && !reduced && canvas.certificate(node.id) in SCANNING)
                        ink.outline(CIRCLE, x, y, radius * 1.14, alpha(color, 190), 1.0, time * 2.0, 12)
                }
                if (node.promotes == 14 && radius >= 6) {
                    ink.outline(CIRCLE, x, y, radius * 1.16, alpha(color, 132), .85, if (reduced) 0.0 else time * .25, 22)
                    if (lod > 1.1) ink.outline(OCTAGON, x, y, radius * .69, alpha(color, 105), .85,
                        if (reduced) 0.0 else -time * .20)
                    if (charge > 0 && singularity) {
                        val ring = radius * (1.28 + .65 * charge)
                        ink.fill(CIRCLE, x, y, radius * .57, 0xff060a13.toInt())
                        ink.outline(CIRCLE, x, y, ring, alpha(0xfff8d99b.toInt(), (222 * charge).toInt()), 1.8, time * 2, 24)
                        ink.outline(OCTAGON, x, y, ring * 1.27, alpha(0xfff8d99b.toInt(), (163 * charge).toInt()), 1.15, -time)
                        ink.outline(HEX, x, y, ring * .83, alpha(0xfffff1ce.toInt(), (205 * charge).toInt()), 1.1, time * 1.5)
                    }
                }
                if (node.growth > 0 && lod > .85) {
                    val marks = 4 + (canvas.level(node.id) % 25)
                    ink.outline(CIRCLE, x, y, radius + 2, alpha(color, 128), .8, if (reduced) 0.4 else time * .14, marks)
                }
                if ((selected || node.id == hover) && !reduced && lod > .82 && radius >= 8)
                    branchMotion(ink, node.branch, x, y, radius, time, alpha(color, (105 * hoverStrength).roundToInt()))
                if (radius > 8 && progress >= .85) {
                    val markY = y + radius * .60
                    when (status) {
                        StellarResearchCanvas.Status.COMPLETE, StellarResearchCanvas.Status.CAPPED -> {
                            val seal = if (startup != null) opacity(GOLD, .67 + .33 * sin(progress * PI)) else rim
                            ink.line(x - 4, markY, x - 1, markY + 2, seal, 1.0)
                            ink.line(x - 1, markY + 2, x + 4, markY - 2, seal, 1.0)
                        }
                        StellarResearchCanvas.Status.STRUCTURE -> for (i in 0 until node.tier) {
                            val markX = x - (node.tier - 1) * 1.6 + i * 3.2
                            ink.line(markX, markY, markX, markY + 3, 0xffeeb88c.toInt(), .9)
                        }
                        StellarResearchCanvas.Status.POINTS -> ink.outline(DIAMOND, x, markY, 2.6, 0xffd1af71.toInt(), .8)
                        StellarResearchCanvas.Status.DEPENDENCIES -> {
                            ink.line(x - 3, markY, x - .8, markY, rim, .95)
                            ink.line(x + .8, markY, x + 3, markY, rim, .95)
                        }
                        else -> Unit
                    }
                }
                if (node.id == pending || canvas.queued(node.id)) {
                    // The queue reports ordered levels and pause state. A dashed orbit indicates work without a completion estimate.
                    val rotating = !reduced && (!canvas.queuePaused || node.id == pending)
                    val ringColor = if (canvas.queuePaused && node.id != pending) 0xffad936d.toInt() else 0xff91e4ed.toInt()
                    ink.outline(CIRCLE, x, y, radius + 5, opacity(ringColor, progress), 1.15,
                        if (rotating) time * (if (node.id == pending) 3.5 else .7) else 0.0, 23)
                } else if (node.id in targets && shown && charge > 0) {
                    ink.outline(shape, x, y, radius + 2 + (1 - charge) * 7,
                        alpha(color, (233 * charge).toInt()), 1.75)
                    ink.fill(shape, x, y, radius * (.23 + charge * .32), alpha(color, (205 * charge).toInt()))
                }
                if (ripple && node.id in energized && shown && wave >= 0) {
                    ink.outline(CIRCLE, x, y, radius + 4 + wave * 28, alpha(color, (192 * (1 - wave)).toInt()), 1.5)
                }
                if (legacy && shown && node.id in targets && phase == Beat.CONVERGE && !reduced && view.contains(x, y)) {
                    val progress = frame?.fraction ?: 0.0
                    val fromX = view.cx + (x - view.cx) * .34
                    val fromY = view.top + 16
                    ink.edge(view, fromX, fromY, x, y, alpha(0xffeed1ff.toInt(), 153), .9, true)
                    ink.fill(DIAMOND, fromX + (x - fromX) * progress, fromY + (y - fromY) * progress, 2.4, color)
                }
            }
            if (instanced) instances.draw(g, StellarResearchMaterials.textureId())
            g.flush()
            val pose = g.pose().last().pose()
            val textBuffer = g.bufferSource()
            fun drawCaption(text: Component, x: Int, y: Int, color: Int, shadow: Boolean) {
                font.drawInBatch(text, x.toFloat(), y.toFloat(), color, shadow, pose, textBuffer,
                    Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT)
            }
            fun drawCaption(text: String, x: Int, y: Int, color: Int, shadow: Boolean) {
                font.drawInBatch(text, x.toFloat(), y.toFloat(), color, shadow, pose, textBuffer,
                    Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT, font.isBidirectional)
            }
            if (reveal > .6 && lod < 1.25 && scale > .10) {
                for ((index, radius) in canvas.graph.orbits.withIndex()) {
                    if (radius <= 0.0) continue
                    val x = camera.screenX(view, radius * .82).roundToInt()
                    val y = camera.screenY(view, -radius * .572).roundToInt()
                    if (view.contains(x.toDouble(), y.toDouble())) {
                        val caption = StellarResearchCanvas.label("orbit.$index")
                        drawCaption(caption, x + 3, y - 11, opacity(0xbd8db2ce.toInt(), reveal), false)
                    }
                }
            }
            if (lod < 1.12 && labelRadius > 0) for (branch in StellarResearchGraph.Branch.entries.drop(1)) {
                val x = camera.screenX(view, cos(branch.angle) * labelRadius)
                val y = camera.screenY(view, sin(branch.angle) * labelRadius)
                if (view.contains(x, y)) {
                    val title = StellarResearchCanvas.label("branch." + branch.name.lowercase(java.util.Locale.ROOT))
                    if (scale >= .10) drawCaption(title, x.roundToInt() - font.width(title) / 2, y.roundToInt() + 5,
                        alpha(branch.color, ((1.12 - lod) * 300).toInt().coerceIn(5, 220)), false)
                }
            }
            if (reveal > .70 && !canvas.morphing && canvas.graph.view == StellarResearchGraph.View.ROUTE) {
                val stageSpacing = 168 * scale
                val step = kotlin.math.ceil((font.width("T13") + 5) / stageSpacing).toInt().coerceAtLeast(1)
                for (stage in canvas.graph.stages) {
                    if (stage.value != 14 && (stage.value % step != 0 || step > 1 && 14 - stage.value < step)) continue
                    val x = camera.screenX(view, stage.value * 168.0).roundToInt()
                    val y = camera.screenY(view, -58.0).roundToInt()
                    if (x < view.left - 60 || x > view.right + 60) continue
                    val stageName = StellarResearchWorkspace.stage(stage.value)
                    val heading = StellarResearchCanvas.label("route.heading", stageName, StellarResearchWorkspace.roman(stage.tier))
                    val caption = if (font.width(heading) + 6 < stageSpacing) heading else
                        net.minecraft.network.chat.Component.literal(stageName)
                    val color = if (canvas.activeStage == stage.value) 0xfff0d39e.toInt() else 0xff94bbd3.toInt()
                    drawCaption(caption, x - font.width(caption) / 2, y, color, true)
                    if (scale >= .66 && stage.value > 0 && (stage.value % 4 == 0 || stage.value == 14)) {
                        val gate = StellarResearchCanvas.label("route.gate", stage.coverage)
                        drawCaption(gate, x - font.width(gate) / 2, y + 11, color, false)
                    }
                }
            }
            labels.clear()
            StarLifterProfile.begin("stellar.research.label_collision", false).use {
            val selectedNode = canvas.graph.byId[canvas.selected]
            val hoverNode = hover?.let(canvas.graph.byId::get)
            fun title(node: StellarResearchGraph.Node) {
                if (!canvas.shows(node)) return
                val emphasize = node.id == canvas.selected || node.id == hover
                val xAt = canvas.screenX(node)
                val yAt = canvas.screenY(node)
                val activation = nodeReveal(node, xAt, yAt)
                val textAlpha = ((if (emphasize && scale > .12) 255 else ((lod - .97) * 260).toInt().coerceIn(0, 235)) *
                    (if (fadeOnly) activation else ((activation - .54) / .46).coerceIn(0.0, 1.0))).roundToInt()
                if (textAlpha < 8) return
                val x = xAt.roundToInt()
                val y = (yAt + offset(activation) + nodeRadius(node, emphasize, activation)).roundToInt() + 3
                if (!view.expand(45.0).contains(x.toDouble(), y.toDouble())) return
                val title = names.getOrPut(node.id) { StellarResearchCanvas.name(node.id).string }
                val available = if (emphasize) 190 else (scale * 105).roundToInt().coerceIn(47, 190)
                val name = if (font.width(title) <= available) title else font.plainSubstrByWidth(title, available - 6) + "…"
                val cost = !node.engineeringNode && lod > 2.08 && canvas.status(node.id) != StellarResearchCanvas.Status.COMPLETE
                val half = font.width(name) / 2
                val bounds = ResearchArea(x - half - 2.0, y - 1.0, x + half + 2.0, y + if (cost) 20.0 else 10.0)
                if (labels.any(bounds::overlaps)) return
                labels.add(bounds)
                drawCaption(name, x - half, y, alpha(0xffdae9f8.toInt(), textAlpha), true)
                if (cost) {
                    val amount = StellarResearchWorkspace.compact(canvas.cost(node.id))
                    drawCaption(amount, x - font.width(amount) / 2, y + 10, 0xffa7c2d8.toInt(), false)
                }
                if (!node.engineeringNode && canvas.graph.view == StellarResearchGraph.View.ENGINEERING && node.dependencies.size > 1) {
                    val gate = StellarResearchCanvas.label("route.and")
                    drawCaption(gate, x - font.width(gate) / 2, y - (node.radius * scale * 2).roundToInt() - 14,
                        0xffb7d6e7.toInt(), false)
                }
            }
            selectedNode?.let(::title)
            if (hoverNode !== selectedNode) hoverNode?.let(::title)
            for (node in nodes) if (node !== selectedNode && node !== hoverNode) title(node)
            }
        } finally {
            g.flush()
        }
    }

    private fun overlaps(view: ResearchArea, x: Double, y: Double, extent: Double) =
        x + extent > view.left && x - extent < view.right && y + extent > view.top && y - extent < view.bottom

    private fun branchMotion(ink: ResearchInk, branch: StellarResearchGraph.Branch, x: Double, y: Double,
                             radius: Double, time: Double, color: Int) {
        val r = radius * 1.23
        val cycle = time * .43 % 1.0
        when (branch) {
            StellarResearchGraph.Branch.PARALLEL -> for (i in -1..1) {
                val dx = i * r * .48
                val dy = r * (.66 + .24 * cos(time * 3 + i * .8))
                ink.outline(DIAMOND, x + dx, y + dy, 2.6, color, .85)
                ink.line(x, y, x + dx, y + dy, color, .7)
            }
            StellarResearchGraph.Branch.ENERGY -> {
                ink.outline(HEX, x, y, r, color, 1.0, time * 1.7, 4)
                ink.outline(HEX, x, y, r * 1.12, color, .7, -time * .85, 3)
            }
            StellarResearchGraph.Branch.MINING -> for (i in 0..2) {
                val f = (cycle + i / 3.0) % 1.0
                ink.mark(x + r * f, y - r * f * f, 1.6 + 1.5 * f, color)
            }
            StellarResearchGraph.Branch.INFORMATION -> {
                val scan = (cycle * 2 - 1) * r
                val span = kotlin.math.sqrt(maxOf(0.0, r * r - scan * scan))
                ink.line(x - span, y + scan, x + span, y + scan, color, .9)
            }
            StellarResearchGraph.Branch.SPACETIME -> {
                val fold = r * (.45 + .42 * kotlin.math.abs(sin(time * 2.4)))
                ink.line(x - r, y - fold, x + r, y + fold, color, .85)
                ink.line(x - r, y + fold, x + r, y - fold, color, .85)
            }
            StellarResearchGraph.Branch.GRAVITY -> {
                ink.outline(CIRCLE, x, y, r * (1.04 + .08 * sin(time * 2.2)), color, .85)
                ink.outline(CIRCLE, x, y, r * (1.19 - .08 * sin(time * 2.2)), color, .65, -time * .55, 29)
            }
            StellarResearchGraph.Branch.RESOURCES -> for (i in 0..3) {
                val angle = i * PI / 2 + .5
                if ((cycle + i / 4.0) % 1 < .55)
                    ink.outline(HEX, x + r * cos(angle), y + r * sin(angle), 3.1, color, .85)
            }
            StellarResearchGraph.Branch.CORE, StellarResearchGraph.Branch.CERTIFICATION -> {
                ink.outline(OCTAGON, x, y, r, color, 1.0, time * .31)
                ink.outline(HEX, x, y, r * .72, color, .8, -time * .48)
            }
        }
    }

    private fun drawGlyph(ink: ResearchInk, branch: StellarResearchGraph.Branch, x: Double, y: Double, r: Double, c: Int) {
        val left = x - r * .68
        val right = x + r * .68
        val top = y - r * .63
        val bottom = y + r * .43
        when (branch) {
            StellarResearchGraph.Branch.CORE, StellarResearchGraph.Branch.CERTIFICATION -> {
                ink.outline(DIAMOND, x, y - r * .12, r * .72, c, 1.05)
                ink.fill(DIAMOND, x, y - r * .12, r * .28, c)
            }
            StellarResearchGraph.Branch.PARALLEL -> for (i in -1..1) {
                ink.line(x + i * r * .5, top, x + i * r * .5, bottom, c, 1.0)
                ink.line(left, y, right, y, c, .85)
            }
            StellarResearchGraph.Branch.ENERGY -> {
                ink.line(x + r * .2, top, left, y, c, 1.1)
                ink.line(left, y, right, y, c, 1.1)
                ink.line(right, y, x - r * .2, bottom, c, 1.1)
            }
            StellarResearchGraph.Branch.MINING -> {
                ink.line(left, top, x, bottom, c, 1.1)
                ink.line(right, top, x, bottom, c, 1.1)
                ink.line(left, top, right, top, c, 1.1)
            }
            StellarResearchGraph.Branch.INFORMATION -> for (i in 0..2) {
                val row = top + i * r * .48
                ink.line(left, row, right - i * r * .22, row, c, 1.15)
            }
            StellarResearchGraph.Branch.SPACETIME -> {
                ink.line(left, top, right, bottom, c, 1.0)
                ink.line(left, bottom, right, top, c, 1.0)
                ink.line(left, top, right, top, c, 1.15)
                ink.line(left, bottom, right, bottom, c, 1.15)
            }
            StellarResearchGraph.Branch.GRAVITY -> {
                ink.outline(HEX, x, y - r * .12, r * .70, c, 1.05)
                ink.outline(HEX, x, y - r * .12, r * .36, c, .8)
            }
            StellarResearchGraph.Branch.RESOURCES -> for (i in 0..2) {
                val row = top + i * r * .44
                ink.line(left, row, x, row + r * .28, c, 1.05)
                ink.line(x, row + r * .28, right, row, c, 1.05)
            }
        }
    }

    companion object {
        internal val HEX = points(6, 0.0)
        internal val OCTAGON = points(8, PI / 8)
        private val DIAMOND = points(4, 0.0)
        internal val CIRCLE = points(36, 0.0)

        private val SCANNING = setOf(StellarEngineeringCertification.State.SCANNING,
            StellarEngineeringCertification.State.VERIFYING, StellarEngineeringCertification.State.REVALIDATING)

        private fun shape(node: StellarResearchGraph.Node) = when {
            node.engineeringNode -> HEX
            node.promotes == 14 -> CIRCLE
            node.promotes > 0 || node.growth > 0 -> OCTAGON
            else -> HEX
        }

        fun contains(node: StellarResearchGraph.Node, x: Double, y: Double, minimum: Double): Boolean {
            val vertices = shape(node)
            val r = maxOf(node.radius, minimum)
            val dx = (x - node.x) / r
            val dy = (y - node.y) / r
            for (index in vertices.indices step 2) {
                val next = (index + 2) % vertices.size
                val ax = vertices[index]
                val ay = vertices[index + 1]
                if ((vertices[next] - ax) * (dy - ay) - (vertices[next + 1] - ay) * (dx - ax) < 0) return false
            }
            return true
        }

        private fun points(count: Int, angle: Double) = DoubleArray(count * 2) {
            val phi = (it / 2) * 2 * PI / count + angle
            if (it % 2 == 0) cos(phi) else sin(phi)
        }

        internal fun alpha(color: Int, alpha: Int) = (color and 0xffffff) or (alpha.coerceIn(0, 255) shl 24)
    }
}

internal class ResearchInk(g: GuiGraphics) {
    fun arrow(x: Double, y: Double, dx: Double, dy: Double, color: Int) {
        val length = hypot(dx, dy)
        if (length <= .001) return
        val ux = dx / length
        val uy = dy / length
        line(x - ux * 5 - uy * 2.7, y - uy * 5 + ux * 2.7, x, y, color, 1.15)
        line(x - ux * 5 + uy * 2.7, y - uy * 5 - ux * 2.7, x, y, color, 1.15)
    }
    private val buffer: VertexConsumer = g.bufferSource().getBuffer(RenderType.gui())
    private val matrix: Matrix4f = g.pose().last().pose()

    fun rect(left: Int, top: Int, right: Int, bottom: Int, color: Int) {
        vertex(right.toDouble(), bottom.toDouble(), color)
        vertex(right.toDouble(), top.toDouble(), color)
        vertex(left.toDouble(), top.toDouble(), color)
        vertex(left.toDouble(), bottom.toDouble(), color)
    }

    fun rectOutline(x: Int, y: Int, width: Int, height: Int, color: Int) {
        rect(x, y, x + width, y + 1, color)
        rect(x, y + height - 1, x + width, y + height, color)
        if (height > 2) {
            rect(x, y + 1, x + 1, y + height - 1, color)
            rect(x + width - 1, y + 1, x + width, y + height - 1, color)
        }
    }

    fun mark(x: Double, y: Double, size: Double, color: Int) {
        vertex(x + size, y - size, color)
        vertex(x - size, y - size, color)
        vertex(x - size, y + size, color)
        vertex(x + size, y + size, color)
    }

    fun edge(view: ResearchArea, x: Double, y: Double, right: Double, bottom: Double, color: Int, weight: Double,
             dashed: Boolean, dashOffset: Double = 0.0) {
        val dx = right - x
        val dy = bottom - y
        if (maxOf(x, right) < view.left || minOf(x, right) > view.right ||
            maxOf(y, bottom) < view.top || minOf(y, bottom) > view.bottom) return
        var first = 0.0
        var last = 1.0
        if (dx > 0) {
            first = maxOf(first, (view.left - x) / dx)
            last = minOf(last, (view.right - x) / dx)
        } else if (dx < 0) {
            first = maxOf(first, (view.right - x) / dx)
            last = minOf(last, (view.left - x) / dx)
        }
        if (dy > 0) {
            first = maxOf(first, (view.top - y) / dy)
            last = minOf(last, (view.bottom - y) / dy)
        } else if (dy < 0) {
            first = maxOf(first, (view.bottom - y) / dy)
            last = minOf(last, (view.top - y) / dy)
        }
        if (first >= last) return
        if (!dashed) {
            line(x + dx * first, y + dy * first, x + dx * last, y + dy * last, color, weight)
            return
        }
        val length = hypot(dx, dy)
        if (length < 0.01) return
        val stride = 8 / length
        val offset = (dashOffset % 8) / length
        var a = kotlin.math.floor((first - offset) / stride) * stride + offset
        while (a < last) {
            val b = minOf(last, a + stride * .57)
            val begin = maxOf(first, a)
            if (begin < b) line(x + dx * begin, y + dy * begin, x + dx * b, y + dy * b, color, weight)
            a += stride
        }
    }

    fun line(x: Double, y: Double, right: Double, bottom: Double, color: Int, weight: Double) {
        val dx = right - x
        val dy = bottom - y
        val length = hypot(dx, dy)
        if (length < .01) return
        val px = dy * weight / (2 * length)
        val py = -dx * weight / (2 * length)
        vertex(x + px, y + py, color)
        vertex(x - px, y - py, color)
        vertex(right - px, bottom - py, color)
        vertex(right + px, bottom + py, color)
    }

    fun fill(shape: DoubleArray, x: Double, y: Double, radius: Double, color: Int) {
        for (i in 2 until shape.size - 2 step 2) {
            vertex(x + radius * shape[0], y + radius * shape[1], color)
            vertex(x + radius * shape[i + 2], y + radius * shape[i + 3], color)
            vertex(x + radius * shape[i], y + radius * shape[i + 1], color)
            vertex(x + radius * shape[i], y + radius * shape[i + 1], color)
        }
    }

    fun outline(shape: DoubleArray, x: Double, y: Double, radius: Double, color: Int, weight: Double,
                radians: Double = 0.0, segments: Int = shape.size / 2, trim: Double = 1.0) {
        val c = cos(radians) * radius
        val s = sin(radians) * radius
        val extent = segments * trim
        for (step in 0 until kotlin.math.ceil(extent).toInt()) {
            val i = step * 2
            val next = (i + 2) % shape.size
            val fraction = (extent - step).coerceAtMost(1.0)
            val endX = shape[i] + (shape[next] - shape[i]) * fraction
            val endY = shape[i + 1] + (shape[next + 1] - shape[i + 1]) * fraction
            line(x + c * shape[i] - s * shape[i + 1], y + s * shape[i] + c * shape[i + 1],
                x + c * endX - s * endY, y + s * endX + c * endY, color, weight)
        }
    }

    private fun vertex(x: Double, y: Double, color: Int) {
        buffer.vertex(matrix, x.toFloat(), y.toFloat(), 0f)
            .color((color ushr 16) and 255, (color ushr 8) and 255, color and 255, color ushr 24).endVertex()
    }
}
