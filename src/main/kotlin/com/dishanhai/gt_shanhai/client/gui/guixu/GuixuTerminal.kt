package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.ShanhaiStructureHighlightClient
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.guide.GuideSvgScreen
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts as Readouts
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArStatus
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuContainmentField
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineeringJournal.Link
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuStatusDisplay
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import com.dishanhai.gt_shanhai.network.ShanhaiStructureHighlightPacket
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.visual.DynamicSvg
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import com.gregtechceu.gtceu.api.gui.fancy.FancyMachineUIWidget
import com.gregtechceu.gtceu.api.gui.fancy.IFancyUIProvider
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.texture.ResourceTexture
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.Item
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.Type
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMaterials.TypeStyle
import java.util.Locale
import java.util.function.Supplier
import kotlin.math.hypot

/** The LDLib menu retains its server widget tree and inventory. The expanded map uses the shared UKN SVG controls. */
class GuixuTerminal(private val host: GuixuVisionCoreMachine, private val matter: ItemStackTransfer,
                    private val rewrite: ItemStackTransfer, private val mounts: ItemStackTransfer) : IFancyUIProvider {
    private val archive = requireNotNull(EngineeringCatalog.archive(host.definition.id))
    private val art = GuideId.parse(archive.vector)
    private val destination = GuideDestination(GuideId.parse(archive.document), "overview")
    private val state = GuideSvgScreen.State(art)
    private val labels = (0 until GuixuVisionCoreMachine.SNAP_SLOTS).associate { slotId(it) to "" }
    private var filter = Filter.ALL
    private var sampleTick = Long.MIN_VALUE
    private var sampleFilter: Filter? = null
    private var sampleSelection: String? = null
    private var sample = emptyMap<String, Any>()
    private val telemetryState = GuixuTelemetryWidget.ViewState()

    override fun getTitle(): Component = Readouts.text("terminal")
    override fun getTabIcon(): IGuiTexture = ResourceTexture("gt_shanhai:textures/gui/guixu_mark.png")

    override fun createMainPage(widget: FancyMachineUIWidget): Widget = Page(widget as? GuixuWorkbench)

    internal inner class Page(private val workbench: GuixuWorkbench?) : WidgetGroup(0, 0, 272, 144), GuixuWorkspacePage {
        private val data = GuixuTerminalData(host)
        private val map = Topology(data) { slot -> if (slot < Readouts.localSlots) workbench?.inspectModule(slot) }
        private val telemetry = GuixuTelemetryWidget(host, data, telemetryState)
        private val slots = mutableListOf<SlotWidget>()
        private val detail = control("workbench.details", "ukn_layers", selected = { telemetry.expanded }) {
            telemetry.expanded = !telemetry.expanded
        }
        private val filterButton = control("filter.all", "ukn_structure", label = ::filterText, action = ::cycleFilter)
        private val reset = control("workbench.reset", "ukn_reset", action = state::resetView)
        private val inspect = control("workbench.modules", "ukn_structure") {
            state.selected?.let(::index)?.takeIf { it < Readouts.localSlots }?.let { workbench?.inspectModule(it) }
        }
        private val locate = control("locate", "ukn_mindmap") { state.selected?.let { locate(data, index(it)) } }
        private val actions = listOf(
            control("topology", "ukn_fullscreen", Type.ACTIVE_CONTROL) { openTopology(data, workbench) },
            control("knowledge", "ukn_document", Type.ARCHIVE) { KnowledgeAccess.open(destination) },
            control("field_action", "ukn_structure") {
                openDiagram("containment", "guixu_penrose_containment_field", "operation", Readouts.text("field_action"))
            },
            control("link_action", "ukn_mindmap") {
                openDiagram("link", "guixu_hyperdimensional_link", "binding", Readouts.text("link_action"))
            },
            control("memorial", "ukn_history", Type.ARCHIVE, { Component.translatable("gt_shanhai.guixu.memorial.title") }) {
                GuixuMemorialScreen.open(operationLabel())
            }
        )

        init {
            addWidget(data)
            addWidget(map)
            addWidget(telemetry)
            addWidget(filterButton)
            addWidget(reset)
            addWidget(inspect)
            addWidget(locate)
            addWidget(detail)
            fun slot(storage: ItemStackTransfer, index: Int, title: Component) {
                val slot = SlotWidget(storage, index, 0, 0, true, true)
                slot.setHoverTooltips(title)
                slots.add(slot)
                addWidget(slot)
            }
            slot(matter, 0, Readouts.text("slot.yield"))
            slot(rewrite, 0, Readouts.text("slot.rewrite"))
            for (index in 0 until Readouts.mountSlots) slot(mounts, index, Readouts.text("slot.mount", index + 1))
            actions.forEach(::addWidget)
            arrange(272, 144)
        }

        fun openJournal() {
            GuixuSound.ARCHIVE.play()
            KnowledgeScreens.open(Minecraft.getInstance(), GuixuJournalScreen(data) {
                KnowledgeAccess.open(GuideDestination(GuideId("gt_shanhai", "guixu_penrose_containment_field"), "safety"))
            })
        }

        override fun arrange(width: Int, height: Int) {
            val w = width
            val h = height
            if (sizeWidth != w || sizeHeight != h) setSize(w, h)
            val right = (w * .36).toInt().coerceIn(82, 166)
            val left = w - right - 4
            val workspace = h - 42
            map.setSize(left, workspace)
            telemetry.setSelfPosition(left + 4, 0)
            telemetry.setSize(right, workspace)
            val filterWidth = if (left >= 144) 88 else 20
            filterButton.setSelfPosition(left - filterWidth - 4, 4)
            filterButton.setSize(filterWidth, 15)
            reset.setSelfPosition(left - filterWidth - 26, 4)
            reset.setSize(20, 15)
            inspect.setSelfPosition(left - 43, workspace - 19)
            inspect.setSize(19, 15)
            locate.setSelfPosition(left - 22, workspace - 19)
            locate.setSize(19, 15)
            detail.setSelfPosition(w - 23, 4)
            detail.setSize(19, 15)
            slots.forEachIndexed { index, slot -> slot.setSelfPosition(2 + index * 20, workspace + 2) }
            actions.forEachIndexed { index, action ->
                val x = index * (w + 4) / actions.size
                action.setSelfPosition(x, h - 18)
                action.setSize((index + 1) * (w + 4) / actions.size - x - 4, 18)
            }
        }

        override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
            val selected = state.selected?.let(::index)
            val showLocate = selected != null
            val showInspect = selected != null && selected < Readouts.localSlots && workbench != null
            if (locate.isVisible != showLocate) locate.setVisible(showLocate).setActive(showLocate)
            if (inspect.isVisible != showInspect) inspect.setVisible(showInspect).setActive(showInspect)
            super.drawInBackground(g, mx, my, partialTicks)
            val afterSlots = slots.size * 20 + 8
            GuixuMaterials.label(g, Readouts.text("workbench.components"), positionX + afterSlots,
                positionY + sizeHeight - 35, sizeWidth - afterSlots, TypeStyle.SUPPORT)
        }
    }

    internal fun machineControls(native: Widget): Widget = GuixuMachinePage(host, native)

    internal fun selectLocalSlot(slot: Int) {
        if (!visible(slot)) filter = Filter.ALL
        state.selected = slotId(slot)
    }

    fun headerStatus(): Component {
        val operation = operationLabel() ?: return Readouts.text("workbench.pending")
        return operation
    }

    fun deviceSummary(): List<Component> {
        val status = GuixuArStatus.fromWire(host.hostArStatus())
        if (!status.known()) return listOf(Readouts.text("workbench.pending"))
        if (!host.isHostFormedSync) return listOf(Readouts.text("unformed"))
        return listOf(Readouts.text("workbench.connections", status.localModules() + status.remoteModules() + status.echoModules()),
            Readouts.text("workbench.capacity", host.maxModuleCount), headerStatus())
    }

    private fun control(key: String, glyph: String, type: Type = Type.CONTROL,
                        label: () -> Component = { Readouts.text(key) }, selected: () -> Boolean = { false },
                        action: () -> Unit) =
        GuixuWidgetSkin.Control(0, 0, 20, 16, Supplier(label), glyph, type, Supplier(selected)) { click ->
            if (click.isRemote) {
                if (type == Type.ARCHIVE) GuixuSound.ARCHIVE.play() else GuixuSound.SELECT.play()
                action()
            }
        }.also { it.setClientSideWidget() }

    private enum class Filter { ALL, LOCAL, REMOTE, INSTALLED, WORKING, BLOCKED }
    private fun index(id: String) = id.substringAfter("slot-").toInt() - 1
    private fun filterText() = Readouts.text("filter.${filter.name.lowercase(Locale.ROOT)}")
    private fun cycleFilter() {
        filter = Filter.entries[(filter.ordinal + 1) % Filter.entries.size]
        if (state.selected?.let { visible(index(it)) } == false) state.selected = null
    }

    private fun visible(slot: Int): Boolean {
        val installed = host.isHostFormedSync && host.hostModuleMask() and (1L shl slot) != 0L
        val reason = host.hostModReason().getOrNull(slot) ?: GuixuVisionCoreMachine.REASON_NONE
        return when (filter) {
            Filter.ALL -> true
            Filter.LOCAL -> slot < Readouts.localSlots
            Filter.REMOTE -> slot in Readouts.localSlots until Readouts.localSlots + Readouts.remoteSlots
            Filter.INSTALLED -> installed
            Filter.WORKING -> installed && reason == GuixuVisionCoreMachine.REASON_WORKING
            Filter.BLOCKED -> installed && reason >= GuixuVisionCoreMachine.REASON_NO_POWER
        }
    }

    private fun mapValues(data: GuixuTerminalData): Map<String, Any> {
        val tick = host.level?.gameTime ?: 0L
        val selection = state.selected
        if (sampleTick == tick && sampleFilter == filter && sampleSelection == selection) return sample
        sampleTick = tick
        sampleFilter = filter
        sampleSelection = selection
        val base = bindings(host)
        val formed = host.isHostFormedSync
        val loaded = data.loadedLocalSlots
        val next = buildMap<String, Any> {
            putAll(base)
            for (id in labels.keys) {
                val slot = index(id)
                if (filter != Filter.ALL) put("$id.visible", if (visible(slot)) 1 else 0)
                val offline = formed && when {
                    slot < Readouts.localSlots -> loaded != null && loaded and (1L shl slot) == 0L
                    slot < Readouts.localSlots + Readouts.remoteSlots ->
                        data.remote?.slots?.getOrNull(slot - Readouts.localSlots)?.loaded == false
                    else -> host.hasNyarlathotepLink() && !host.isNyarlathotepLinkLoaded
                }
                val linked = formed && !offline && host.hostModuleMask() and (1L shl slot) != 0L && when {
                    slot < Readouts.localSlots -> true
                    slot < Readouts.localSlots + Readouts.remoteSlots -> base["link.ready"] == 1
                    else -> host.isNyarlathotepLinkReady
                }
                if (linked) put("$id.linked", 1)
                if (offline) {
                    put("slot.${slot + 1}.offline", 1)
                    remove("slot.${slot + 1}.present")
                    remove("slot.${slot + 1}.working")
                    remove("slot.${slot + 1}.blocked")
                }
                if (id == selection) {
                    put("$id.selected", 1)
                    if (linked) put("$id.trace", 1)
                }
            }
        }
        if (next != sample) sample = next
        return sample
    }

    private fun operationLabel(): Component? {
        val status = GuixuArStatus.fromWire(host.hostArStatus())
        return when {
            !status.known() -> null
            !host.isHostFormedSync -> Readouts.text("unformed")
            else -> GuixuStatusDisplay.operation(true, status)
        }
    }

    private fun openTopology(data: GuixuTerminalData, workbench: GuixuWorkbench?) {
        val cachedLabels = mutableMapOf<Int, String>()
        var labelTick = Long.MIN_VALUE
        val telemetry = GuixuTelemetryWidget(host, data)
        val viewer = GuideSvgScreen(state, labels, { mapValues(data) }, null, { GuixuSound.SELECT.play() }, {
            KnowledgeAccess.open(GuideDestination(destination.document,
                if (index(it) < Readouts.localSlots) "structure" else "telemetry"))
        }, GuideSvgScreen.Overlay(
            { id ->
                val tick = host.level?.gameTime ?: 0L
                if (tick != labelTick) {
                    labelTick = tick
                    cachedLabels.clear()
                }
                val slot = index(id)
                cachedLabels.getOrPut(slot) { slotLabel(host, slot) + "\n" + addressLabel(data, slot).string }
            },
            { visible(index(it)) }, ::filterText, ::cycleFilter, { locate(data, index(it)) },
            inspect = workbench?.let { panel -> { id ->
                val client = Minecraft.getInstance()
                net.minecraftforge.client.ForgeHooksClient.popGuiLayer(client)
                panel.inspectModule(index(id))
            } },
            canInspect = { index(it) < Readouts.localSlots },
            searchPrompt = Readouts.text("industrial.search_nodes")
        ), Readouts.text("topology"), telemetry::drawAt)
        KnowledgeScreens.open(Minecraft.getInstance(), viewer)
    }

    private inner class Topology(private val data: GuixuTerminalData, private val inspect: (Int) -> Unit) : Widget(0, 0, 158, 94) {
        private var drawn: GuideSvgScreen.Drawing? = null
        private var values = emptyMap<String, Any>()
        private var hover: String? = null
        private var time = 0.0
        private var lastHoverBox: GuideSvgScreen.Drawing? = null
        private var lastHoverValues: Map<String, Any>? = null
        private var lastHoverScene: DynamicSvg? = null
        private var lastHoverX = Double.NaN
        private var lastHoverY = Double.NaN
        private var lastHoverTime = Double.NaN
        private var lastHoverResult: String? = null
        private var displayValues: Map<String, Any> = emptyMap()
        private var displayBase: Map<String, Any>? = null
        private var displayHover: String? = null
        private var panStart: Pair<Double, Double>? = null
        private var moved = false
        private var lastClick = Long.MIN_VALUE

        init { setClientSideWidget() }

        override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, partialTicks: Float) {
            val x = positionX
            val y = positionY
            val w = sizeWidth
            val h = sizeHeight
            GuixuMaterials.draw(g, Type.SMOKED_CRYSTAL, x, y, w, h)
            val scene = GuideResources.vector(art)
            val viewHeight = h - 41
            if (scene != null && viewHeight > 0) {
                val box = state.fit(x + 4, y + 20, w - 8, viewHeight, scene.aspectRatio())
                drawn = box
                values = mapValues(data)
                val clock = state.playback.sample(GuixuMaterials.reducedControls())
                time = if (values["link.flow"] == 1) clock else 0.0
                hover = pick(mx.toDouble(), my.toDouble(), scene)
                val highlight = hover?.takeIf { it != state.selected }
                if (displayBase !== values || displayHover != highlight) {
                    displayBase = values
                    displayHover = highlight
                    displayValues = if (highlight == null) values else values + ("$highlight.selected" to 1) +
                        ("$highlight.trace" to (values["$highlight.linked"] ?: 0))
                }
                StarLifterProfile.begin("GuixuTerminal.Topology", true).use {
                    scene.draw(g, time, box.x.toFloat(), box.y.toFloat(), box.width.toFloat(), box.height.toFloat(),
                        x + 4, y + 20, x + w - 4, y + h - 21, displayValues)
                }
            } else drawn = null
            GuixuMaterials.label(g, Readouts.text("workbench.map"), x + 7, y + 7, w - if (w >= 144) 122 else 55, TypeStyle.SECTION)
            val subject = hover ?: state.selected
            GuixuMaterials.label(g, if (subject == null) Readouts.text("workbench.legend")
                else Component.literal(slotLabel(host, index(subject))), x + 7, y + h - 15,
                w - if (state.selected == null) 14 else 51, TypeStyle.SUPPORT)
        }

        private fun inView(x: Double, y: Double) = x >= positionX + 4 && x < positionX + sizeWidth - 4 &&
            y >= positionY + 20 && y < positionY + sizeHeight - 21

        private fun pick(x: Double, y: Double, scene: DynamicSvg? = GuideResources.vector(art)): String? {
            val box = drawn ?: return null
            if (!inView(x, y) || moved || scene == null) return null
            if (box != lastHoverBox || values !== lastHoverValues || scene !== lastHoverScene ||
                x != lastHoverX || y != lastHoverY || time != lastHoverTime) {
                lastHoverBox = box
                lastHoverValues = values
                lastHoverScene = scene
                lastHoverX = x
                lastHoverY = y
                lastHoverTime = time
                lastHoverResult = scene.hit(time, box.width, box.height, x - box.x, y - box.y, labels.keys, values)
            }
            return lastHoverResult?.takeIf { visible(index(it)) }
        }

        override fun mouseClicked(x: Double, y: Double, button: Int): Boolean {
            if (button != 0 || !inView(x, y) || drawn == null) return false
            panStart = x to y
            moved = false
            return true
        }

        override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
            val start = panStart ?: return false
            if (button != 0) return false
            moved = moved || hypot(x - start.first, y - start.second) >= 3
            if (moved) {
                state.panX += dx
                state.panY += dy
            }
            return true
        }

        override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
            val start = panStart ?: return false
            if (button != 0) return false
            if (!moved && hypot(x - start.first, y - start.second) < 3) pick(x, y)?.let {
                val now = ShBetterUiApi.motion().nowMs()
                val open = state.selected == it && lastClick != Long.MIN_VALUE && now - lastClick < 330
                state.selected = it
                lastClick = now
                GuixuSound.SELECT.play()
                if (open) inspect(index(it))
            }
            panStart = null
            moved = false
            return true
        }

        override fun mouseWheelMove(x: Double, y: Double, delta: Double): Boolean {
            if (!inView(x, y)) return false
            if (panStart == null) state.zoomAt(x - positionX - sizeWidth / 2.0, y - positionY - (sizeHeight - 1) / 2.0, delta)
            return true
        }
    }

    private fun address(data: GuixuTerminalData, slot: Int): Pair<ResourceLocation, GuixuTerminalData.Address>? {
        if (!host.isHostFormedSync) return null
        val world = host.level ?: return null
        if (slot < Readouts.localSlots) {
            val pos = host.moduleScanPositions[slot]
            return world.dimension().location() to GuixuTerminalData.Address(pos, world.hasChunkAt(pos))
        }
        if (slot < Readouts.localSlots + Readouts.remoteSlots) {
            if (GuixuArStatus.fromWire(host.hostArStatus()).engineLink() != 2) return null
            val remote = data.remote ?: return null
            return remote.slots.getOrNull(slot - Readouts.localSlots)?.let { remote.dimension to it }
        }
        if (!host.isNyarlathotepLinkReady) return null
        val dimension = ResourceLocation.tryParse(host.linkedNyarlathotepDim) ?: return null
        return dimension to GuixuTerminalData.Address(host.linkedNyarlathotepPos, host.isNyarlathotepLinkLoaded)
    }

    private fun addressLabel(data: GuixuTerminalData, slot: Int): Component {
        val (dimension, position) = address(data, slot) ?: return Readouts.text("locate.unknown")
        return Readouts.text("locate.address", dimension.toString(), position.position.toShortString(),
            Readouts.text(if (position.loaded) "locate.loaded" else "locate.unloaded"))
    }

    private fun locate(data: GuixuTerminalData, slot: Int) {
        val game = Minecraft.getInstance()
        val (dimension, target) = address(data, slot) ?: run {
            game.gui.setOverlayMessage(Readouts.text("locate.unknown"), false)
            return
        }
        val key = ResourceKey.create(Registries.DIMENSION, dimension)
        val pos: BlockPos = target.position
        game.keyboardHandler.clipboard = "$dimension ${pos.x} ${pos.y} ${pos.z}"
        if (target.loaded && game.level?.dimension() == key && game.level?.hasChunkAt(pos) == true) {
            ShanhaiStructureHighlightClient.highlight(key, System.currentTimeMillis() + 15_000L,
                listOf(ShanhaiStructureHighlightPacket.Marker(pos, GuixuVisual.CYAN)))
        }
        game.gui.setOverlayMessage(Readouts.text("locate.copied"), false)
        GuixuSound.SELECT.play()
    }

    private fun openDiagram(name: String, document: String, anchor: String, title: Component,
                            live: () -> Map<String, Any> = { bindings(host) }) {
        val labels = if (name == "containment") mapOf("containment" to title.string)
            else mapOf("origin" to host.definition.item.description.string, "target" to Readouts.text("class.link").string)
        val viewer = GuideSvgScreen(GuideSvgScreen.State(GuideId("gt_shanhai", "guide/shared/blueprints/guixu_$name.svg")),
            labels, live, null, {}, {
                KnowledgeAccess.open(GuideDestination(GuideId("gt_shanhai", document), anchor))
            }, guixuTitle = title)
        KnowledgeScreens.open(Minecraft.getInstance(), viewer)
    }

    companion object {
        private fun slotId(index: Int) = "slot-${index + 1}"
        private fun slotLabel(host: GuixuVisionCoreMachine, index: Int): String {
            val label = when {
                index < Readouts.localSlots -> Readouts.text("slot.local", index + 1)
                index < Readouts.localSlots + Readouts.remoteSlots -> Readouts.text("slot.remote", index + 1 - Readouts.localSlots)
                else -> Readouts.text("slot.echo")
            }
            val item = host.hostModMachineItems().getOrNull(index)?.takeIf { it > 0 }?.let { Item.byId(it).description }
            return "${label.string} · ${item?.string ?: Readouts.text("slot.empty").string}"
        }

        private fun bindings(host: GuixuVisionCoreMachine): Map<String, Any> = buildMap {
            val snapshot = GuixuArStatus.fromWire(host.hostArStatus())
            if (!snapshot.known() || !host.isHostFormedSync) return@buildMap
            val mask = host.hostModuleMask()
            val reasons = host.hostModReason()
            for (i in 0 until GuixuVisionCoreMachine.SNAP_SLOTS) {
                if (mask and (1L shl i) == 0L) continue
                val reason = reasons.getOrNull(i)?.toInt() ?: continue
                val suffix = when {
                    reason == GuixuVisionCoreMachine.REASON_WORKING.toInt() && snapshot.enabled() -> "working"
                    reason >= GuixuVisionCoreMachine.REASON_NO_POWER.toInt() -> "blocked"
                    else -> "present"
                }
                put("slot.${i + 1}.$suffix", 1)
            }
            val risk = if (snapshot.lockSeconds() > 0) 1f else if (
                snapshot.containment() == GuixuContainmentField.Status.UNSTABLE.ordinal
            ) (snapshot.bonus().swallowChance() * .65 + .35).toFloat() else 0f
            put("field.risk", risk)
            val conflict = host.engineeringAudioState >= 0 && host.engineeringAudioState and 7 == Link.CONFLICT.ordinal
            put("link.ready", if (!conflict && snapshot.engineLink() == 2) 1 else 0)
            if (!conflict && snapshot.engineLink() == 2 && snapshot.enabled() &&
                (Readouts.localSlots until Readouts.localSlots + Readouts.remoteSlots).any {
                    mask and (1L shl it) != 0L && reasons.getOrNull(it) == GuixuVisionCoreMachine.REASON_WORKING
                }) put("link.flow", 1)
            put("link.conflict", if (conflict) 1 else 0)
        }
    }
}

