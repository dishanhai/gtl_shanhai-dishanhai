package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipePass
import com.dishanhai.gt_shanhai.client.gui.recipe.RecipeSceneMotion
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.machine.primordial.OmegaTelemetry
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget
import com.lowdragmc.lowdraglib.gui.widget.SlotWidget
import com.lowdragmc.lowdraglib.gui.widget.Widget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import com.lowdragmc.lowdraglib.misc.ItemStackTransfer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW

object OmegaConsole {
    internal const val ID = "omega_terminal"
    internal const val WIDTH = OmegaFrame.WIDTH - 8
    internal const val HEIGHT = OmegaFrame.HEIGHT - 94
    internal const val SCENE = 4
    internal const val BLACK = 0xff100e0c.toInt()
    internal const val PANEL = 0xef18140f.toInt()
    internal const val GOLD = PrimordialIdentity.GOLD
    internal const val WHITE = PrimordialIdentity.WHITE
    private const val CORE_WIDTH = 72
    private const val CORE_TOP = 28
    private const val BOOT_SECONDS = 2.7

    @JvmStatic
    fun create(engine: PrimordialOmegaEngineMachine, thread: ItemStackTransfer, matter: ItemStackTransfer): Widget {
        val panel = Console(engine)
        val controls = WidgetGroup(0, 0, WIDTH, HEIGHT)
        controls.setId(ID)
        controls.addWidget(panel)
        controls.addWidget(Widget(4, 1, 175, 22).setClientSideWidget()
            .setHoverTooltips(PrimordialIdentity.affiliation(), PrimordialIdentity.designation()))
        controls.addWidget(panel.diagnostics)
        controls.addWidget(slot(198, 80, thread, "thread_slot"))
        controls.addWidget(slot(217, 80, matter, "matter_slot"))

        engine.allSelectableRecipeTypes.forEachIndexed { index, type ->
            val protocol = OmegaProtocol.find(type)
            val name = OmegaProtocol.name(type)
            controls.addWidget(object : ButtonWidget(4 + 46 * index, 104, 44, 14, IGuiTexture.EMPTY, { click ->
                if (!click.isRemote) engine.setRecipeTypeSelected(type, !engine.isRecipeTypeSelected(type))
            }) {
                override fun drawInBackground(g: GuiGraphics, mx: Int, my: Int, ticks: Float) {
                    val selected = engine.isRecipeTypeSelected(type)
                    surface(g, positionX, positionY, sizeWidth, sizeHeight, selected || isMouseOverElement(mx.toDouble(), my.toDouble()))
                    protocol?.mark?.draw(g, positionX + 2f, positionY + 1f, 12f, 1f, if (selected) 1f else .62f)
                    fit(g, name, positionX + 15, positionY + 3, 27, if (selected) GOLD else WHITE)
                    if (selected) g.fill(positionX + 13, positionY + 12, positionX + 40, positionY + 13, 0xff70c5ff.toInt())
                }
            }.setHoverTooltips(name, text("mode_action")))
        }

        controls.addWidget(localButton(4, 122, 55, "nav_protocols", EngineeringMarks.OMEGA_ASSEMBLY) { panel.openProtocols() })
        ArchivePage.entries.forEachIndexed { index, page ->
            controls.addWidget(localButton(62 + index * 58, 122, 55, "page.${page.key}", page.mark) { panel.open(page) })
        }
        controls.addWidget(panel.skipButton)
        return controls
    }

    private fun slot(x: Int, y: Int, storage: ItemStackTransfer, key: String): SlotWidget =
        SlotWidget(storage, 0, x, y, true, true).apply {
            setId("omega_resource")
            setHoverTooltips(text(key), text("$key.detail"))
        }

    private fun localButton(x: Int, y: Int, width: Int, key: String, mark: EngineeringMarks? = null, action: () -> Unit): Widget {
        val title = text(key)
        val lettering = OmegaSkin.label(title, mark)
        return ButtonWidget(x, y, width, 14, IGuiTexture.EMPTY) { click -> if (click.isRemote) action() }
            .setButtonTexture(OmegaSkin.panel, lettering).setHoverTexture(OmegaSkin.highlight, lettering)
            .setClientSideWidget().setHoverTooltips(title)
    }

    internal fun surface(g: GuiGraphics, x: Int, y: Int, w: Int, h: Int, active: Boolean) {
        if (w < 2 || h < 2) return
        g.fill(x, y, x + w, y + h, if (active) 0xff30231a.toInt() else PANEL)
        g.fill(x + 1, y + 1, x + w - 1, y + 2, if (active) 0xff6b4a2c.toInt() else 0xff2c2219.toInt())
        g.renderOutline(x, y, w, h, if (active) 0xffc59a62.toInt() else OmegaSkin.EDGE)
    }

    internal fun fit(g: GuiGraphics, label: Component, x: Int, y: Int, width: Int, color: Int) {
        val font = Minecraft.getInstance().font
        if (font.width(label) <= width) g.drawString(font, label, x, y, color, false)
        else if (width >= font.width("…")) g.drawString(font,
            font.substrByWidth(label, width - font.width("…")).string + "…", x, y, color, false)
    }

    private class Console(private val engine: PrimordialOmegaEngineMachine) : Widget(0, 0, WIDTH, HEIGHT) {
        private val visual by lazy { RecipeSceneMotion(BOOT_SECONDS) }
        private val title = engine.definition.item.description
        private val institute = text("header")
        private val code = PrimordialIdentity.designation()
        private val theoretical = text("design_short")
        private val resourcePorts = text("ports")
        private val brand = BrandRegistry.IMAGINATION
        private var nextSample = Long.MIN_VALUE
        private var data = CompoundTag()
        private var state = "syncing"
        private var visualTarget = ""
        private var status = text("state.syncing")
        private var rows = emptyList<Component>()
        private var skipped = false
        private var opened = false
        private var openedAt = 0L
        val diagnostics: Widget = Widget(80, CORE_TOP, 116, 73).setClientSideWidget()
        val skipButton: Widget = localButton(190, 0, 44, "skip", action = ::skip).setVisible(false).setActive(false)

        override fun detectAndSendChanges() {
            super.detectAndSendChanges()
            val time = engine.level?.gameTime ?: return
            if (time < nextSample) return
            nextSample = time + 5
            val next = OmegaTelemetry.capture(engine)
            if (next != data) {
                data = next
                writeUpdateInfo(1) { it.writeNbt(next) }
            }
        }

        override fun readUpdateInfo(id: Int, buffer: FriendlyByteBuf) {
            if (id != 1) {
                super.readUpdateInfo(id, buffer)
                return
            }
            val next = buffer.readNbt() ?: return
            data = next
            state = next.getString("state")
            status = text("state.$state")
            val parallel = next.getLong("parallel")
            val protocols = next.getList("protocols", 8)
            val selected = Component.empty()
            for (i in protocols.indices) {
                if (i > 0) selected.append(" · ")
                selected.append(text("craft.${protocols.getString(i)}"))
            }
            visualTarget = "$state:${next.getLong("done")}:$protocols"
            rows = listOf(
                text("parallel_live", if (parallel < 0) text("unknown") else "%,d".format(parallel)),
                text("thread_live", next.getInt("running"), "%,d".format(next.getLong("configured"))),
                text("grid_draw", next.getString("draw")),
                text("grid_balance", next.getString("balance").ifEmpty { "—" }),
                text("items_io", next.getInt("itemsIn"), next.getInt("itemsOut")),
                text("fluids_io", next.getInt("fluidsIn"), next.getInt("fluidsOut")),
                text("protocol_count", protocols.size, engine.allSelectableRecipeTypes.size),
            )
            val tips = mutableListOf<Component>(status, text("theoretical"), text("thread_effective",
                "%,d".format(next.getLong("capacity"))))
            tips.addAll(rows)
            tips.add(text("grid_supply", next.getString("supply")))
            tips.add(text("io_detail"))
            tips.add(text("active_protocols", if (protocols.isEmpty()) text("no_protocols") else selected))
            tips.add(text("connected_modules", next.getInt("modules")))
            if (next.contains("reason")) Component.Serializer.fromJson(next.getString("reason"))?.let(tips::add)
            diagnostics.setHoverTooltips(tips)
        }

        fun open(page: ArchivePage) {
            skip()
            val mc = Minecraft.getInstance()
            mc.setScreen(OmegaArchive(mc.screen, engine.allSelectableRecipeTypes, page, brand))
        }

        fun openProtocols() {
            skip()
            (gui.mainGroup.widgets.firstOrNull() as? OmegaFrame)?.openProtocols()
        }

        private fun skip() {
            skipped = true
            skipButton.setActive(false).setVisible(false)
        }

        override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE && skipButton.isVisible) {
                skip()
                return true
            }
            if (modifiers == GLFW.GLFW_MOD_ALT && keyCode in GLFW.GLFW_KEY_1..GLFW.GLFW_KEY_3) {
                open(ArchivePage.entries[keyCode - GLFW.GLFW_KEY_1])
                return true
            }
            return super.keyPressed(keyCode, scanCode, modifiers)
        }

        override fun drawInBackground(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTicks: Float) {
            val x = positionX
            val y = positionY
            val now = ShBetterUiApi.motion().nowMs()
            val reduced = UiPreferences.configured().reducedMotion()
            val power = when (state) {
                "unformed", "syncing" -> 0f
                "paused" -> .08f
                "waiting" -> .20f
                "low_power", "fault" -> .04f
                "loaded" -> 1f
                "running" -> .69f
                else -> .36f
            }
            val first = !opened
            if (first) {
                opened = true
                openedAt = now
                skipped = lastOpen != Long.MIN_VALUE && now - lastOpen < 4500
            }
            lastOpen = now
            val speed = if (state == "running" || state == "loaded") .35f + .65f * visual.load() else visual.load() * .45f
            visual.sample(now, SCENE, visualTarget, reduced, 0f, 0f, power, !first, speed)
            // A render hitch pauses decorative motion, while the terminal's startup deadline still advances.
            visual.advanceBootTo(if (skipped) 1.0 else (now - openedAt) / (1000 * BOOT_SECONDS))
            val boot = visual.bootProgress()
            val canSkip = !skipped && !reduced && boot < 1f
            skipButton.setVisible(canSkip).setActive(canSkip)

            val frame = gui.mainGroup.widgets.firstOrNull() as? OmegaFrame
            if (frame != null) {
                EngineeringRecipePass.drawPrimordial(g, frame.positionX, frame.positionY, frame.sizeWidth, frame.sizeHeight,
                    visual, -.8f, .42f)
                val reveal = ((boot - .04f) / .20f).coerceIn(0f, 1f)
                val width = (frame.sizeWidth * reveal).toInt()
                val height = (frame.sizeHeight * reveal).toInt()
                if (width > 0) {
                    g.fill(frame.positionX, frame.positionY, frame.positionX + width, frame.positionY + 1, OmegaSkin.EDGE)
                    g.fill(frame.positionX, frame.positionY, frame.positionX + 1, frame.positionY + height, OmegaSkin.EDGE)
                    g.fill(frame.positionX + frame.sizeWidth - 1, frame.positionY + frame.sizeHeight - height,
                        frame.positionX + frame.sizeWidth, frame.positionY + frame.sizeHeight, OmegaSkin.EDGE)
                    g.fill(frame.positionX + frame.sizeWidth - width, frame.positionY + frame.sizeHeight - 1,
                        frame.positionX + frame.sizeWidth, frame.positionY + frame.sizeHeight, OmegaSkin.EDGE)
                }
            }
            g.fill(x + 4, y + 24, x + WIDTH - 4, y + 25, OmegaSkin.EDGE)
            BrandClient.draw(g, brand, x + 5f, y + 1f, 21f)
            g.fill(x + 29, y + 3, x + 30, y + 20, OmegaSkin.EDGE)
            fit(g, title, x + 34, y + 2, if (canSkip) 154 else 200, GOLD)
            fit(g, institute, x + 34, y + 14, 96, WHITE)
            fit(g, code, x + 131, y + 14, 103, GOLD)

            val coreX = x + 4
            val coreY = y + CORE_TOP
            EngineeringRecipePass.drawPrimordial(g, coreX, coreY, CORE_WIDTH, 62, visual, .50f, .50f)
            g.fill(coreX, coreY + 62, coreX + CORE_WIDTH, coreY + CORE_WIDTH, PANEL)
            g.renderOutline(coreX, coreY, CORE_WIDTH, CORE_WIDTH, OmegaSkin.EDGE)
            EngineeringMarks.OMEGA.draw(g, coreX + 25f, coreY + 20f, 22f,
                ((boot - .79f) / .19f).coerceIn(0f, 1f), if (power == 0f) .42f else .88f)
            fit(g, theoretical, coreX + 4, coreY + 63, CORE_WIDTH - 8, GOLD)

            surface(g, x + 80, coreY, 154, 73, false)
            val tone = when (state) {
                "running", "loaded" -> 0x93dfff
                "unformed", "low_power", "fault" -> 0xff9b7d
                else -> GOLD
            }
            fit(g, status, x + 84, coreY + 3, 145, tone)
            for (index in rows.indices) {
                val ink = if (index > 3) GOLD else WHITE
                fit(g, rows[index], x + 84, coreY + 12 + 8 * index, if (index > 3) 110 else 145, ink)
            }
            fit(g, resourcePorts, x + 198, y + 70, 37, GOLD)
        }
    }

    private var lastOpen = Long.MIN_VALUE
}

internal enum class ArchivePage(val key: String, val mark: EngineeringMarks) {
    RECIPES("recipes", EngineeringMarks.OMEGA_ARCHIVE),
    STRUCTURE("structure", EngineeringMarks.OMEGA_BLUEPRINT),
    THEORY("theory", EngineeringMarks.OMEGA_THEORY)
}
