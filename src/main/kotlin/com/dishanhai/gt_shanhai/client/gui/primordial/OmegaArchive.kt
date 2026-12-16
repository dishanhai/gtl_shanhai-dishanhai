package com.dishanhai.gt_shanhai.client.gui.primordial

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.branding.BrandClient
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeCard
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipePass
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeTheme
import com.dishanhai.gt_shanhai.client.gui.recipe.RecipeSceneMotion
import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.text
import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi
import com.dishanhai.sh_better_ui.client.gui.scaled.UiLayeredMotion
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.gregtechceu.gtceu.api.recipe.GTRecipe
import com.gregtechceu.gtceu.api.recipe.GTRecipeType
import com.gregtechceu.gtceu.integration.GTRecipeWidget
import com.lowdragmc.lowdraglib.gui.texture.IGuiTexture
import com.lowdragmc.lowdraglib.gui.widget.ButtonWidget
import com.lowdragmc.lowdraglib.gui.widget.DraggableScrollableWidgetGroup
import com.lowdragmc.lowdraglib.gui.widget.ImageWidget
import com.lowdragmc.lowdraglib.gui.widget.SceneWidget
import com.lowdragmc.lowdraglib.gui.widget.WidgetGroup
import com.lowdragmc.lowdraglib.jei.ModularWrapper
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.ScreenEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import org.gtlcore.gtlcore.api.gui.PatternPreviewWidget
import org.gtlcore.gtlcore.client.preview.PreviewHeaderBounds
import org.lwjgl.glfw.GLFW
import java.util.Locale
import java.lang.ref.WeakReference

internal class OmegaArchive(
    parent: Screen?,
    private val types: Array<GTRecipeType>,
    private var page: ArchivePage,
    private val brand: BrandRegistry.Brand = BrandRegistry.IMAGINATION,
    initialType: GTRecipeType? = null,
    source: OmegaMonitor? = null,
) : OmegaDetail(parent, source, text("header")), PreviewHeaderBounds {
    companion object {
        @JvmStatic
        fun openStructure() {
            val client = net.minecraft.client.Minecraft.getInstance()
            val types = DShanhaiMachines.PRIMORDIAL_OMEGA_ENGINE.recipeTypes.filterNotNull().toTypedArray()
            client.setScreen(OmegaArchive(client.screen, types, ArchivePage.STRUCTURE))
        }
    }

    private val motion = RecipeSceneMotion()
    private val catalog = mutableMapOf<GTRecipeType, List<GTRecipe>>()
    private var wrapper: ModularWrapper<out WidgetGroup>? = null
    private var scene: SceneWidget? = null
    private var cameraMove: CameraMove? = null
    private var fitZoom = 1f
    private var materialStrip: DraggableScrollableWidgetGroup? = null
    private var viewportWidth = 0
    private var viewportHeight = 0
    private var craft = types.indexOf(initialType).coerceAtLeast(0)
    private var recipeIndex = 0
    private val theoryChapters = listOf("theory", "history", "protocol.1", "protocol.2", "protocol.3", "protocol.4", "protocol.5", "protocol.6")
    private var theoryPage = 0
    private var theoryScroll = 0
    private var search = ""
    private var shown = emptyList<GTRecipe>()
    private var recipeControls = emptyList<Button>()
    private var recipeSearch: EditBox? = null
    private var viewFailure = false

    override fun init() {
        val done = font.width(CommonComponents.GUI_DONE).coerceAtLeast(40) + 14
        button(width - done - 6, 5, done, CommonComponents.GUI_DONE) { onClose() }
        button(width - done - 92, 5, 82, text("knowledge_entry")) {
            val anchor = when (page) {
                ArchivePage.RECIPES -> types.getOrNull(craft)?.let(OmegaProtocol::find)?.path ?: "protocols"
                ArchivePage.STRUCTURE -> "structure"
                ArchivePage.THEORY -> "overview"
            }
            OmegaConsole.openGuide(anchor)
        }
        val length = ((width - 12) / ArchivePage.entries.size).coerceAtMost(116)
        ArchivePage.entries.forEachIndexed { index, tab ->
            button(6 + index * length, 29, length - 2, text("page.${tab.key}")) {
                if (page != tab) {
                    page = tab
                    rebuildWidgets()
                }
            }.active = tab != page
        }
        when (page) {
            ArchivePage.RECIPES -> recipePage()
            ArchivePage.STRUCTURE -> structurePage()
            ArchivePage.THEORY -> {
                button(6, height - 25, 28, Component.literal("‹")) { turnTheory(-1) }
                button(width - 34, height - 25, 28, Component.literal("›")) { turnTheory(1) }
            }
        }
    }

    private fun button(x: Int, y: Int, w: Int, label: Component, h: Int = 18, action: () -> Unit): Button =
        addRenderableWidget(object : Button(x, y, w, h, label, { action() }, { narration -> narration.get() }) {
            override fun renderWidget(g: GuiGraphics, mx: Int, my: Int, delta: Float) {
                OmegaConsole.surface(g, this.x, this.y, width, height, isHoveredOrFocused || !active)
                val textWidth = font.width(message)
                val labelX = this.x + ((width - textWidth) / 2).coerceAtLeast(4)
                OmegaConsole.fit(g, message, labelX, this.y + (height - 8) / 2, this.x + width - labelX - 3,
                    if (active) OmegaConsole.WHITE else OmegaConsole.GOLD)
            }
        })

    private fun recipePage() {
        val span = ((width - 12) / types.size).coerceAtMost(106)
        types.forEachIndexed { index, type ->
            button(6 + index * span, 50, span - 2, OmegaProtocol.name(type)) {
                craft = index
                recipeIndex = 0
                rebuildWidgets()
            }.active = index != craft
        }
        val field = addRenderableWidget(EditBox(font, 42, 76, width - 84, 12, text("recipe_search")))
        field.setBordered(false)
        field.setSuggestion(if (search.isEmpty()) text("recipe_search").string else "")
        field.value = search
        field.setResponder {
            search = it
            field.setSuggestion(if (it.isEmpty()) text("recipe_search").string else "")
            recipeIndex = 0
            refreshRecipe()
        }
        recipeSearch = field
        val back = button(6, 71, 26, Component.literal("‹")) { turnRecipe(-1) }
        val forward = button(width - 32, 71, 26, Component.literal("›")) { turnRecipe(1) }
        recipeControls = listOf(back, forward)
        refreshRecipe()
    }

    private fun refreshRecipe() {
        val type = types[craft]
        val all = catalog.getOrPut(type) {
            val manager = minecraft?.level?.recipeManager ?: return
            (manager.getAllRecipesFor(type) + type.proxyRecipes.values.flatten())
                .distinctBy { it.id }.sortedBy { it.id.toString() }
        }
        val query = search.trim().lowercase(Locale.ROOT)
        shown = if (query.isEmpty()) all else all.filter { recipe ->
            query in recipe.id.toString() || OmegaProtocol.name(recipe.recipeType).string.contains(query, true)
        }
        recipeControls.forEach { it.active = shown.size > 1 }
        recipeIndex = recipeIndex.coerceIn(0, (shown.size - 1).coerceAtLeast(0))
        showRecipe()
    }

    private fun turnRecipe(direction: Int) {
        if (shown.size < 2) return
        recipeIndex = Math.floorMod(recipeIndex + direction, shown.size)
        showRecipe()
    }

    private fun showRecipe() {
        viewFailure = false
        wrapper = null
        val recipe = shown.getOrNull(recipeIndex) ?: return
        try {
            val widget = GTRecipeWidget(recipe)
            EngineeringRecipeCard.apply(recipe, widget, null, EngineeringRecipeTheme.PRIMORDIAL, true)
            val anchor = if (width >= 400) (width * .30).toInt() else width / 2
            widget.setSelfPosition((anchor - widget.sizeWidth / 2).coerceAtLeast(25),
                ((height + 106 - widget.sizeHeight) / 2).coerceAtLeast(110))
            wrapper = wrap(widget)
        } catch (error: RuntimeException) {
            viewFailure = true
            com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.warn("Unable to preview primordial recipe {}", recipe.id, error)
        }
    }

    private fun structurePage() {
        if (scene != null && wrapper != null && viewportWidth == width && viewportHeight == height) {
            structureControls()
            return
        }
        releasePreview()
        viewFailure = false
        try {
            val pattern = PatternPreviewWidget.getPatternWidget(DShanhaiMachines.PRIMORDIAL_OMEGA_ENGINE)
            val view = pattern.widgets.filterIsInstance<SceneWidget>().first()
            scene = view
            viewportWidth = width
            viewportHeight = height
            pattern.setSize(width - 12, height - 58)
            pattern.setSelfPosition(6, 51)
            pattern.setBackground(IGuiTexture.EMPTY)
            view.setSelfPosition(0, 0)
            view.setSize(width - 12, (height - 89).coerceAtLeast(36))
            view.setClearColor(OmegaConsole.BLACK).setRenderSelect(true)
            layoutMaterialStrip(pattern)
            OmegaFrame.themeWidgets(pattern)
            pattern.widgets.filterIsInstance<ImageWidget>().firstOrNull()?.setVisible(false)
            pattern.widgets.filterIsInstance<ButtonWidget>().forEachIndexed { index, widget ->
                widget.setSelfPosition(width - 37, 14 + index * 20)
            }
            pattern.previewControls.expandButton().setVisible(false)
            wrapper = wrap(pattern)
            fitZoom = view.zoom
            moveCamera(OmegaDeck.ELEVATION, OmegaDeck.AZIMUTH, fitZoom, 350)
            structureControls()
        } catch (error: RuntimeException) {
            releasePreview()
            viewFailure = true
            com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.warn("Unable to open the Omega structure preview", error)
        }
    }

    private fun layoutMaterialStrip(pattern: PatternPreviewWidget) {
        val strip = pattern.widgets.firstOrNull { it is DraggableScrollableWidgetGroup } as? DraggableScrollableWidgetGroup
        if (strip == null || strip === materialStrip) return
        materialStrip = strip
        strip.setSelfPosition(0, height - 84)
        strip.setSize(width - 12, 22)
        pattern.previewControls.layout()
    }

    private fun structureControls() {
        // The native blueprint annotation begins at y=65. Keep the whole toolbar above it.
        fun camera(x: Int, label: String, key: String, action: () -> Unit) {
            button(x, 49, 25, Component.literal(label), 15, action).tooltip = Tooltip.create(text("deck.camera.$key"))
        }
        camera(8, "‹", "left") { orbit(-35f) }
        camera(35, "›", "right") { orbit(35f) }
        camera(62, "+", "in") { zoom(true) }
        camera(89, "−", "out") { zoom(false) }
        button(116, 49, 44, text("deck.reset"), 15, ::resetCamera).tooltip = Tooltip.create(text("deck.camera.reset"))
    }

    private fun orbit(degrees: Float) {
        val view = scene ?: return
        val move = cameraMove
        // LDLib 1.0.33.b uses rotationPitch for horizontal drag and rotationYaw for elevation.
        // Changing rotationYaw here would tip the ring on edge and cross the vertical singularity.
        moveCamera(move?.yaw ?: view.rotationYaw, (move?.pitch ?: view.rotationPitch) + degrees, move?.zoom ?: view.zoom, 230)
    }

    private fun resetCamera() {
        val view = scene ?: return
        moveCamera(OmegaDeck.ELEVATION, OmegaDeck.resetAzimuth(view.rotationPitch), fitZoom, 260)
    }

    private fun zoom(closer: Boolean) {
        val view = scene ?: return
        val move = cameraMove
        val target = OmegaDeck.stepZoom(move?.zoom ?: view.zoom, closer)
        moveCamera(move?.yaw ?: view.rotationYaw, move?.pitch ?: view.rotationPitch, target, 165)
    }

    private data class CameraMove(val start: Long, val duration: Int, val fromYaw: Float, val fromPitch: Float,
                                  val fromZoom: Float, val yaw: Float, val pitch: Float, val zoom: Float)

    private fun moveCamera(yaw: Float, pitch: Float, zoom: Float, duration: Int) {
        val view = scene ?: return
        if (UiPreferences.configured().reducedMotion()) {
            cameraMove = null
            view.setCameraYawAndPitch(yaw, pitch)
            if (zoom != view.zoom) view.setZoom(zoom)
        } else {
            cameraMove = CameraMove(ShBetterUiApi.motion().nowMs(), duration, view.rotationYaw, view.rotationPitch,
                view.zoom, yaw, pitch, zoom)
        }
    }

    private fun updateCamera(now: Long, reduced: Boolean) {
        val view = scene ?: return
        val move = cameraMove ?: return
        val progress = if (reduced) 1f else UiLayeredMotion.window((now - move.start).toDouble() / move.duration, 0.0, 1.0).toFloat()
        view.setCameraYawAndPitch(move.fromYaw + (move.yaw - move.fromYaw) * progress,
            move.fromPitch + (move.pitch - move.fromPitch) * progress)
        if (move.zoom != move.fromZoom) view.setZoom(move.fromZoom + (move.zoom - move.fromZoom) * progress)
        if (progress >= 1f) cameraMove = null
    }

    private fun <T : WidgetGroup> wrap(widget: T): ModularWrapper<T> =
        ModularWrapper(widget).apply {
            setRecipeWidget(0, 0)
            setShouldRenderTooltips(true)
        }

    override fun `gtlcore$headerBottom`() = 48

    override fun render(g: GuiGraphics, mx: Int, my: Int, partialTick: Float) {
        val recipe = shown.getOrNull(recipeIndex)
        val reduced = UiPreferences.configured().reducedMotion()
        val now = ShBetterUiApi.motion().nowMs()
        motion.sample(now, OmegaConsole.SCENE,
            page to if (page == ArchivePage.RECIPES) recipe?.id else theoryPage, reduced, 0f, 0f, .26f)
        val center = if (width >= 400 && width * 2 >= height * 3 && page == ArchivePage.RECIPES) .63f else .5f
        EngineeringRecipePass.drawPrimordial(g, 0, 0, width, height, motion, center, .62f)
        g.fill(0, 0, width, 48, OmegaConsole.PANEL)
        BrandClient.draw(g, brand, 6f, 3f, 22f)
        OmegaConsole.fit(g, title, 33, 5, width - 186, OmegaConsole.GOLD)
        OmegaConsole.fit(g, PrimordialIdentity.designation(), 33, 16, width - 186, OmegaConsole.WHITE)
        if (page == ArchivePage.RECIPES && recipe != null) {
            OmegaConsole.fit(g, Component.literal("${recipeIndex + 1} / ${shown.size}   ${recipe.id}"),
                8, 94, width - 16, OmegaConsole.GOLD)
        }
        if (page == ArchivePage.RECIPES) {
            OmegaConsole.surface(g, 37, 71, width - 74, 18, recipeSearch?.isFocused == true)
            wrapper?.widget?.let { card ->
                val left = (card.positionX - 29).coerceAtLeast(4)
                val right = (card.positionX + card.sizeWidth + 18).coerceAtMost(width - 4)
                OmegaConsole.surface(g, left, card.positionY - 4, right - left, card.sizeHeight + 16, false)
            }
        }
        if (page == ArchivePage.THEORY) renderTheory(g)
        if (viewFailure || page == ArchivePage.RECIPES && recipe == null) {
            g.drawCenteredString(font, text(if (viewFailure) "preview_failed" else "no_recipes"), width / 2, height / 2, OmegaConsole.WHITE)
        }
        (wrapper?.widget as? PatternPreviewWidget)?.let(::layoutMaterialStrip)
        updateCamera(now, reduced)
        wrapper?.draw(g, mx, my, partialTick)
        super.render(g, mx, my, partialTick)
        if (page == ArchivePage.RECIPES && recipe != null && mx in 8 until width - 8 && my in 93 until 104) {
            g.renderTooltip(font, Component.literal(recipe.id.toString()), mx, my)
        }
    }

    private fun renderTheory(g: GuiGraphics) {
        val x = ((width - 346) / 2).coerceAtLeast(10)
        val w = width - x * 2
        val heading = theoryChapters[theoryPage]
        val left = x + 9
        val right = x + w - 9
        OmegaConsole.surface(g, x, 54, w, (height - 85).coerceAtLeast(35), false)
        OmegaConsole.fit(g, text(heading), left, 63, right - left, OmegaConsole.GOLD)
        val lore = font.split(text("$heading.lore"), right - left)
        val spec = font.split(text("$heading.detail"), right - left)
        val maxScroll = (80 + (lore.size + spec.size) * 12 + 40 - (height - 32)).coerceAtLeast(0)
        theoryScroll = theoryScroll.coerceIn(0, maxScroll)
        g.enableScissor(left, 77, right, (height - 32).coerceAtLeast(78))
        try {
            var cursor = 81 - theoryScroll
            for ((section, lines) in listOf("archive_lore" to lore, "archive_spec" to spec)) {
                OmegaConsole.fit(g, text(section), left, cursor, right - left, OmegaConsole.GOLD)
                cursor += 14
                for (line in lines) {
                    g.drawString(font, line, left, cursor, OmegaConsole.WHITE, false)
                    cursor += 12
                }
                cursor += 6
            }
        } finally {
            g.disableScissor()
        }
        g.drawCenteredString(font, "${theoryPage + 1} / ${theoryChapters.size}", width / 2, height - 19, OmegaConsole.GOLD)
    }

    private fun turnTheory(direction: Int) {
        theoryPage = Math.floorMod(theoryPage + direction, theoryChapters.size)
        theoryScroll = 0
    }

    override fun mouseClicked(x: Double, y: Double, button: Int): Boolean =
        super.mouseClicked(x, y, button) || wrapper?.widget?.mouseClicked(x, y, button) == true

    override fun mouseDragged(x: Double, y: Double, button: Int, dx: Double, dy: Double): Boolean {
        if (super.mouseDragged(x, y, button, dx, dy)) return true
        val dragged = wrapper?.widget?.mouseDragged(x, y, button, dx, dy) == true
        if (dragged) cameraMove = null
        return dragged
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        val released = wrapper?.widget?.mouseReleased(x, y, button) == true
        return super.mouseReleased(x, y, button) || released
    }

    override fun mouseScrolled(x: Double, y: Double, delta: Double): Boolean {
        if (page == ArchivePage.THEORY && y in 77.0..(height - 32.0) && delta != 0.0) {
            theoryScroll = (theoryScroll - (delta * 24).toInt()).coerceAtLeast(0)
            return true
        }
        if (page == ArchivePage.STRUCTURE && y in 48.0..<65.0) return true
        if (wrapper?.widget?.mouseWheelMove(x, y, delta) == true) {
            cameraMove = null
            return true
        }
        if (page != ArchivePage.RECIPES || y < 91 || delta == 0.0 || shown.size < 2) return super.mouseScrolled(x, y, delta)
        turnRecipe(if (delta < 0) 1 else -1)
        return true
    }

    override fun keyPressed(key: Int, scanCode: Int, modifiers: Int): Boolean {
        if (page == ArchivePage.STRUCTURE) {
            when (key) {
                GLFW.GLFW_KEY_LEFT -> orbit(-35f)
                GLFW.GLFW_KEY_RIGHT -> orbit(35f)
                GLFW.GLFW_KEY_HOME -> resetCamera()
                GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> zoom(true)
                GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> zoom(false)
                else -> return super.keyPressed(key, scanCode, modifiers)
            }
            return true
        }
        return super.keyPressed(key, scanCode, modifiers)
    }

    private fun releasePreview() {
        scene?.releaseCacheBuffer()
        scene = null
        cameraMove = null
        materialStrip = null
        wrapper = null
    }

    override fun rebuildWidgets() {
        recipeSearch = null
        if (page != ArchivePage.STRUCTURE) releasePreview()
        super.rebuildWidgets()
    }

    override fun removed() { releasePreview() }
    override fun departingTo(parent: Screen) {
        if (!UiPreferences.configured().reducedMotion()) ArchiveDeparture.begin(parent, width, height)
    }
}

/** The archive releases its native scene and restores input before this short overlay is drawn. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
internal object ArchiveDeparture {
    private data class Frame(val parent: WeakReference<Screen>, val width: Int, val height: Int, val start: Long)
    private var frame: Frame? = null

    fun begin(parent: Screen, width: Int, height: Int) {
        frame = Frame(WeakReference(parent), width, height, ShBetterUiApi.motion().nowMs())
    }

    @JvmStatic
    @SubscribeEvent
    fun draw(event: ScreenEvent.Render.Post) {
        val exit = frame ?: return
        val progress = (ShBetterUiApi.motion().nowMs() - exit.start) / 165.0
        if (exit.parent.get() !== event.screen || progress >= 1 || UiPreferences.configured().reducedMotion()) {
            frame = null
            return
        }
        val phase = UiLayeredMotion.window(progress, 0.0, 1.0)
        val x = (exit.width * .37 * phase).toInt()
        val y = (exit.height * .45 * phase).toInt()
        val width = exit.width - 2 * x
        val height = exit.height - 2 * y
        val alpha = ((1.0 - phase) * 111).toInt() shl 24
        val g = event.guiGraphics
        g.fill(x, y, x + width, y + height, alpha or 0x211910)
        g.renderOutline(x, y, width, height, alpha or 0xb18a58)
    }
}
