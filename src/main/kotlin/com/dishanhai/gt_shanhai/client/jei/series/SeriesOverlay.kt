package com.dishanhai.gt_shanhai.client.jei.series

import com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipCatalog
import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltips
import com.dishanhai.gt_shanhai.client.gui.primordial.OmegaSound
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences
import com.dishanhai.gt_shanhai.config.JeiSeriesConfig
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig
import com.dishanhai.gt_shanhai.config.JeiSeriesConfig.Option.*
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.scaled.UiStyle
import com.dishanhai.sh_better_ui.client.gui.search.SearchField
import com.dishanhai.sh_better_ui.client.gui.search.SearchIndex
import mezz.jei.api.recipe.RecipeIngredientRole
import mezz.jei.common.input.IInternalKeyMappings
import mezz.jei.common.util.ImmutablePoint2i
import mezz.jei.common.util.ImmutableRect2i
import mezz.jei.gui.input.IDragHandler
import mezz.jei.gui.input.IUserInputHandler
import mezz.jei.gui.input.handlers.NullDragHandler
import mezz.jei.gui.input.handlers.NullInputHandler
import mezz.jei.gui.overlay.IngredientListOverlay
import mezz.jei.gui.overlay.ScreenPropertiesCache
import mezz.jei.gui.overlay.elements.IElement
import mezz.jei.gui.overlay.ingredients.IIngredientGridSource
import mezz.jei.gui.overlay.ingredients.IngredientGridWithNavigation
import mezz.jei.gui.overlay.ingredients.IngredientListSlot
import mezz.jei.gui.recipes.RecipesGui
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.locale.Language
import org.lwjgl.glfw.GLFW
import kotlin.math.max
import kotlin.math.min

class SeriesOverlay(
    private val jei: IngredientListOverlay,
    private val grid: IngredientGridWithNavigation,
    private val source: SeriesGridSource,
    private val screens: ScreenPropertiesCache,
    private val relayout: Runnable,
    private val keys: IInternalKeyMappings
) {
    private data class Command(val bounds: ImmutableRect2i, val label: Component, val run: () -> Unit)
    private val client get() = Minecraft.getInstance()
    private val gridAccess = grid as SeriesJeiPlatform.PageGrid
    private val directorySource = object : IIngredientGridSource {
        override fun getElements() = source.directoryElements()
        override fun addSourceListChangedListener(listener: IIngredientGridSource.SourceListChangedListener) =
            source.addSourceListChangedListener(listener)
    }
    private val directoryGrid by lazy { gridAccess.`gtShanhai$createSeriesDrawer`(directorySource) }
    private var separateInput: IUserInputHandler? = null
    private var separateDrag: IDragHandler? = null
    val drawer: IngredientGridWithNavigation? get() =
        if (source.active != null && source.drawSeparate && source.available()) directoryGrid else null
    val drawerInput: IUserInputHandler get() = if (drawer == null) NullInputHandler.INSTANCE
        else separateInput ?: directoryGrid.createInputHandler().also { separateInput = it }
    val drawerDrag: IDragHandler get() = if (drawer == null) NullDragHandler.INSTANCE
        else separateDrag ?: directoryGrid.createDragHandler().also { separateDrag = it }
    private val activeGrid get() = drawer ?: grid

    private var panel = ImmutableRect2i.EMPTY
    private var header = 0
    private var footer = 0
    private var controls = emptyList<Command>()
    private var menu = emptyList<Command>()
    private var local: SearchField<String>? = null
    private val open = linkedSetOf<SeriesRegistry.Definition>()
    private val pinned = hashSetOf<String>()
    private val categories = hashMapOf<String, String>()
    private val anchors = hashMapOf<String, IElement<*>>()
    private var globalAnchor: IElement<*>? = null
    private var screen: Screen? = null
    private var focused = false
    private var navigation = -1
    private var focusedItem: IngredientListSlot? = null
    private var lastButton = -1
    private val handledKeys = hashSetOf<Int>()
    private var hover: SeriesGridSource.SeriesSlot? = null
    private var hoverSince = 0L
    private var lastClickTime = -1000L
    private var lastClickId: String? = null
    private var lastClickX = -100.0
    private var lastClickY = -100.0
    private var preferences = Long.MIN_VALUE
    private var initialized = false
    private var restorePinned: SeriesRegistry.Definition? = null
    private var laidOut = false
    private var updatingSearch = false
    private val transition = InterruptibleAnimation(Spring.PANEL)
    private var closingPanel = ImmutableRect2i.EMPTY
    private var closingAccent = 0
    private var title = Component.empty()
    private var affiliation = Component.empty()
    private var summary: SeriesSummary? = null
    private var footerCount = -1
    private var footerPage = -1
    private var footerPages = -1
    private var footerLabel: Component = Component.empty()
    private var visibleCounts = emptyMap<String, Int>()

    fun layout(area: ImmutableRect2i, exclusions: Set<ImmutableRect2i>, mouse: ImmutablePoint2i?) {
        try {
            updateBounds(area, exclusions, mouse)
        } catch (ex: RuntimeException) {
            source.fail(ex)
            clearInput()
            grid.updateBounds(area, exclusions, mouse)
        } catch (ex: LinkageError) {
            source.fail(ex)
            clearInput()
            grid.updateBounds(area, exclusions, mouse)
        }
    }

    private fun updateBounds(area: ImmutableRect2i, exclusions: Set<ImmutableRect2i>, mouse: ImmutablePoint2i?) {
        laidOut = true
        panel = ImmutableRect2i.EMPTY
        val active = source.active
        val wasSeparate = source.drawSeparate
        source.drawSeparate = false
        // Forge Opening runs before Minecraft switches screens. JEI already has the target properties.
        val properties = screens.guiProperties.orElse(null)
        source.suspended = !acceptsScreenClass(properties?.screenClass)
        if (active == null || !source.available() || source.suspended) {
            grid.updateBounds(area, exclusions, mouse)
            if (wasSeparate) directoryGrid.close()
            return
        }
        val candidate = if (properties != null && JeiSeriesConfig.LAYOUT.get() != JeiSeriesConfig.Layout.INLINE) {
            source.drawSeparate = true
            grid.updateBounds(area, exclusions, mouse)
            SeriesLayout.drawer(grid.backgroundArea.takeUnless { it.isEmpty } ?: area,
                properties.guiLeft, properties.guiTop, properties.guiXSize,
                properties.guiYSize, properties.screenWidth, properties.screenHeight, exclusions,
                (ShanhaiJEIPlugin.getRuntime()?.bookmarkOverlay as? mezz.jei.gui.overlay.bookmarks.BookmarkOverlay)
                    ?.isListDisplayed == true)
        } else ImmutableRect2i.EMPTY
        if (!candidate.isEmpty) {
            configurePanel(candidate, true)
            directoryGrid.updateBounds(candidate.cropTop(header).cropBottom(footer), exclusions, null)
            if (directoryGrid.hasRoom()) {
                directoryGrid.updateLayoutKeepingPageAnchorVisible(anchors[active.id])
                return
            }
            directoryGrid.close()
        }
        source.drawSeparate = false
        if (wasSeparate) directoryGrid.close()
        val inline = SeriesLayout.inline(area, exclusions, ENABLE_LOCAL_SEARCH.enabled(), ENABLE_CATEGORY_BAR.enabled())
        configurePanel(inline, false)
        val available = if (panel.isEmpty) area else area.cropTop(header).cropBottom(footer)
        grid.updateBounds(available, exclusions, mouse)
        if (!grid.hasRoom() || panel.isEmpty) {
            open.clear()
            source.active = null
            panel = ImmutableRect2i.EMPTY
            grid.updateBounds(area, exclusions, mouse)
        }
    }

    private fun configurePanel(bounds: ImmutableRect2i, separate: Boolean) {
        panel = bounds
        val full = SeriesLayout.full(bounds.width, bounds.height)
        source.filtersAvailable = full
        val search = full && ENABLE_LOCAL_SEARCH.enabled()
        val tabs = full && ENABLE_CATEGORY_BAR.enabled()
        header = SeriesLayout.header(full, search, tabs)
        footer = if (full) 22 else 0
        val current = source.active ?: return
        visibleCounts = source.slots.getValue(current).counts
        title = if (client.font.width(current.title) <= bounds.width - 61) current.title.copy() else current.shortTitle.copy()
        affiliation = Component.translatable(current.key + ".department").copy()
        val x = bounds.x
        val y = bounds.y
        val right = x + bounds.width
        val commands = ArrayList<Command>()
        commands += Command(rect(x + 3, y + 3, 16, 15), text("back")) { collapse(false) }
        commands += Command(rect(right - 19, y + 3, 16, 15), text("close")) { collapse(true) }
        if (tabs) {
            val row = y + 30
            val category = current.categories.firstOrNull { it.id == source.category }
            commands += Command(rect(x + 4, row, 15, 13), text("previous")) { cycleCategory(-1) }
            val count = if (category == null) visibleCounts.values.sum() else visibleCounts[category.id] ?: 0
            val label = (category?.title ?: text("all")).copy().append("  $count")
            commands += Command(rect(x + 20, row, bounds.width - 40, 13), label) { cycleCategory(1) }
            commands += Command(rect(right - 19, row, 15, 13), text("next")) { cycleCategory(1) }
        }
        if (search) {
            val field = local ?: SearchField(client.font, x + 4, y, bounds.width - 8, 19,
                SearchIndex<String>(emptyList()), UiStyle.LIQUID_GLASS, UiPreferences.configured()).also {
                it.setMessage(text("local_search"))
                it.setHint(Component.empty())
                it.setSampleBackground(false)
                it.setResponder { value ->
                    if (!updatingSearch) {
                        source.query = value
                        filterDirectory()
                    }
                }
                local = it
            }
            field.x = x + 4
            field.y = y + header - 21
            field.width = bounds.width - 8
            field.isVisible = true
        } else {
            local?.isFocused = false
            local?.isVisible = false
        }
        controls = commands
        if (separate && local?.isVisible == true) local?.setSampleBackground(false)
    }

    fun tick() {
        safely {
            val next = client.screen
            val changedScreen = next !== screen
            if (changedScreen) {
                val previous = screen
                screen = next
                clearInput()
                if (previous != null && next !is RecipesGui && previous !is RecipesGui &&
                    next !is SeriesSettingsScreen && previous !is SeriesSettingsScreen && CLOSE_ON_SCREEN_CHANGE.enabled()) {
                    rememberPinned()
                    dismiss()
                }
            }
            if (!client.isWindowActive) clearInput()
            if (!accepts(next) || !jei.isListDisplayed) {
                if (accepts(next) && CLOSE_ON_OVERLAY_HIDE.enabled()) {
                    rememberPinned()
                    dismiss()
                }
                return
            }
            val flags = preferenceFlags()
            if (preferences != flags) {
                preferences = flags
                if (!source.available() || source.active?.let { JeiSeriesConfig.Override.DISABLED.contains(it.id) } == true)
                    dismiss()
                source.invalidateMembershipDisplay()
                refresh(true)
            }
            if (!source.available()) return
            source.active?.let { current ->
                if (!source.hasMembers(current)) {
                    dismiss()
                    return@let
                }
                val counts = source.slots.getValue(current).counts
                val selected = source.category
                // AUTO layout may already have published the new counts before this tick.
                val staleSelection = selected != null && selected !in counts &&
                    source.filtersAvailable && ENABLE_CATEGORY_BAR.enabled()
                if (counts != visibleCounts || staleSelection) {
                    if (selected !in counts) {
                        source.category = null
                        filterDirectory()
                    }
                    configurePanel(panel, source.drawSeparate)
                }
            }
            val restore = restorePinned
            if (restore != null && source.active == null) {
                restorePinned = null
                source.elements
                if (source.hasMembers(restore)) select(restore, false)
            }
            if (!initialized && laidOut && ShanhaiJEIPlugin.getRuntime() != null) {
                initialized = true
                source.elements
                val saved = if (REMEMBER_EXPANDED_STATE.enabled()) JeiSeriesConfig.EXPANDED.get() else emptyList()
                val defaults = SeriesRegistry.definitions.filter {
                    source.hasMembers(it) && (it.id in saved || saved.isEmpty() && JeiSeriesConfig.defaultOpen(it.id))
                }
                if (ALLOW_MULTIPLE_EXPANDED.enabled()) open.addAll(defaults)
                defaults.firstOrNull()?.let { select(it, false) }
            }
            local?.takeIf { it.isVisible }?.tick()
            drawer?.tick()
            val hovered = hover
            if (ENABLE_HOVER_AUTO_EXPAND.enabled() && hovered != null && source.active == null && menu.isEmpty() &&
                Util.getMillis() - hoverSince >= JeiSeriesConfig.HOVER_DELAY.get()) select(hovered.definition)
        }
    }

    private fun preferenceFlags(): Long {
        // Include live override changes made on the config screen, even while JEI was hidden.
        var flags = JeiSeriesConfig.LAYOUT.get().ordinal.toLong()
        for (option in JeiSeriesConfig.Option.values()) flags = (flags shl 1) or if (option.enabled()) 1L else 0L
        for (definition in SeriesRegistry.definitions) {
            for (override in JeiSeriesConfig.Override.values()) {
                flags = 31 * flags + if (override.contains(definition.id)) 1L else 0L
            }
        }
        return flags
    }

    private fun refresh(bounds: Boolean) {
        if (!laidOut) return
        val anchor = grid.pageAnchorElement
        source.invalidateProjection()
        if (bounds) relayout.run()
        grid.updateLayoutKeepingPageAnchorVisible(anchor)
        drawer?.updateLayoutKeepingPageAnchorVisible(anchors[source.active?.id])
    }

    private fun filterDirectory() {
        source.invalidateDirectory()
        focusedItem = null
        activeGrid.updateLayoutToFirstPage()
    }

    private fun rememberPosition() {
        val current = source.active ?: return
        if (REMEMBER_SCROLL_POSITION.enabled()) activeGrid.pageAnchorElement?.let { anchors[current.id] = it }
        if (REMEMBER_CATEGORY.enabled()) {
            val category = source.category
            if (category == null) categories.remove(current.id) else categories[current.id] = category
        }
    }

    private fun select(definition: SeriesRegistry.Definition, animate: Boolean = true) {
        if (!source.hasMembers(definition)) return
        rememberPosition()
        if (source.active == null) globalAnchor = grid.pageAnchorElement
        closingPanel = ImmutableRect2i.EMPTY
        if (!ALLOW_MULTIPLE_EXPANDED.enabled()) open.clear()
        open.add(definition)
        source.active = definition
        source.category = categories[definition.id]?.takeIf {
            REMEMBER_CATEGORY.enabled() && it in source.slots.getValue(definition).counts
        }
        updatingSearch = true
        try { local?.value = "" } finally { updatingSearch = false }
        source.query = ""
        menu = emptyList()
        focused = true
        navigation = -1
        focusedItem = null
        if (animate) {
            motion(1f, SeriesRegistry.theme(definition).duration)
            cue(OmegaSound.ENABLE)
        } else snapMotion(1f)
        refresh(true)
        activeGrid.updateLayoutKeepingPageAnchorVisible(anchors[definition.id].takeIf { REMEMBER_SCROLL_POSITION.enabled() })
        saveExpanded()
    }

    private fun dismiss() {
        if (source.active == null) return
        rememberPosition()
        open.clear()
        source.active = null
        source.invalidateDirectory()
        clearInput()
        relayout.run()
        grid.updateLayoutKeepingPageAnchorVisible(globalAnchor)
    }

    private fun rememberPinned() {
        source.active?.takeIf { it.id in pinned }?.let { restorePinned = it }
    }

    private fun collapse(all: Boolean) {
        val current = source.active ?: return
        open.remove(current)
        val other = if (all) null else open.lastOrNull(source::hasMembers)
        if (other != null) select(other)
        else {
            closingPanel = panel.keepTop(header)
            closingAccent = theme(current).accent
            motion(0f, 175)
            cue(OmegaSound.DISABLE)
            dismiss()
            saveExpanded()
        }
    }

    private fun toggle(definition: SeriesRegistry.Definition) {
        if (source.active == definition) collapse(false) else select(definition)
    }

    private fun saveExpanded() {
        if (!REMEMBER_EXPANDED_STATE.enabled() || !JeiSeriesConfig.SPEC.isLoaded) return
        JeiSeriesConfig.EXPANDED.set(open.map { it.id })
        JeiSeriesConfig.save()
    }

    private fun cycleSeries(direction: Int) {
        val choices = SeriesRegistry.definitions.filter(source::hasMembers)
        if (choices.isNotEmpty()) select(choices[Math.floorMod(choices.indexOf(source.active) + direction, choices.size)])
    }

    private fun cycleCategory(direction: Int) {
        val current = source.active ?: return
        if (!ENABLE_CATEGORY_BAR.enabled()) return
        if (!source.filtersAvailable) return
        val counts = source.slots.getValue(current).counts
        val choices = listOf(null) + current.categories.map { it.id }.filter { it in counts }
        source.category = choices[Math.floorMod(choices.indexOf(source.category) + direction, choices.size)]
        cue(OmegaSound.NAVIGATE)
        configurePanel(panel, source.drawSeparate)
        filterDirectory()
    }

    private fun motion(target: Float, duration: Long) {
        if (!ENABLE_ANIMATIONS.enabled() || reducedMotion()) snapMotion(target)
        else transition.blendTo(target, Util.getMillis(), 0,
            (duration / JeiSeriesConfig.ANIMATION_SPEED.get()).toLong(), InterruptibleAnimation.BlendCurve.SMOOTHSTEP)
    }

    private fun snapMotion(target: Float) {
        transition.transitionTo(target, Util.getMillis(), InterruptibleAnimation.Policy.IMMEDIATE, 0)
    }

    private fun reducedMotion() = REDUCED_MOTION.enabled() || ShanhaiLoadingPreferences.reduceMotion()

    private fun cue(sound: OmegaSound) {
        if (ENABLE_SOUNDS.enabled()) sound.play(JeiSeriesConfig.SOUND_VOLUME.get().toFloat())
    }

    fun draw(g: GuiGraphics, x: Int, y: Int, partial: Float) = safely {
        if (!active()) return@safely
        val hovered = slotAt(x.toDouble(), y.toDouble())
        if (hovered !== hover) {
            hover = hovered
            hoverSince = Util.getMillis()
        }
        val area = gridAccess.`gtShanhai$ingredientGrid`().area
        g.enableScissor(area.x, area.y, area.x + area.width, area.y + area.height)
        try {
            grid.slots.forEach { slot ->
                val virtual = slot.element as? SeriesGridSource.SeriesSlot ?: return@forEach
                drawSlot(g, slot, virtual, virtual === hovered)
            }
        } finally { g.disableScissor() }
        val definition = source.active
        if (definition != null && !panel.isEmpty) {
            if (source.drawSeparate) {
                val theme = theme(definition)
                g.fill(panel.x, panel.y, panel.x + panel.width, panel.y + panel.height,
                    0xdd000000.toInt() or theme.background)
                if (themed(definition) && panel.height - header - footer >= 51) {
                    image(g, definition.pattern, panel.x + panel.width - 50,
                        panel.y + panel.height - footer - 50, 48, 64)
                }
                drawer?.draw(client, g, x, y, partial)
            }
            drawPanel(g, definition, x, y, partial)
        }
        if (!closingPanel.isEmpty) {
            val phase = if (reducedMotion() || !ENABLE_ANIMATIONS.enabled()) 0f else transition.sample(Util.getMillis())
            if (phase <= 0f) closingPanel = ImmutableRect2i.EMPTY
            else {
                val edge = closingPanel.y + closingPanel.height - 1
                g.fill(closingPanel.x, edge, closingPanel.x + (closingPanel.width * phase).toInt(), edge + 1,
                    (phase * 180).toInt() shl 24 or closingAccent)
            }
        }
        if (menu.isNotEmpty()) {
            g.pose().pushPose()
            try {
                g.pose().translate(0f, 0f, 210f)
                for ((i, command) in menu.withIndex()) drawCommand(g, command, x, y, navigation == i)
            } finally { g.pose().popPose() }
        }
    }

    private fun drawSlot(g: GuiGraphics, slot: IngredientListSlot, entry: SeriesGridSource.SeriesSlot, highlighted: Boolean) {
        val r = slot.renderArea
        val theme = theme(entry.definition)
        val accent = opaque(theme.accent)
        if (highlighted || entry.definition == source.active) {
            g.fill(r.x - 1, r.y - 1, r.x + 17, r.y + 17, 0x55283249)
            g.renderOutline(r.x - 1, r.y - 1, 18, 18, accent)
        }
        image(g, entry.definition.icon, r.x, r.y, 16)
        val indicator = if (entry.definition.id in pinned) PIN else if (entry.definition == source.active) OPEN else CLOSED
        image(g, indicator, r.x + 12, r.y, 4)
        val visible = if (entry.searching && SHOW_SEARCH_MATCH_COUNT.enabled()) entry.matched
            else if (SHOW_SERIES_COUNT.enabled()) entry.total else 0
        if (visible > 0) {
            val count = if (visible > 99) "99+" else visible.toString()
            val badge = (client.font.width(count) * .625f).toInt() + 2
            g.fill(r.x + 16 - badge, r.y + 10, r.x + 16, r.y + 16, 0xed090e16.toInt())
            g.pose().pushPose()
            g.pose().translate(r.x + 15.5f, r.y + 11f, 1f)
            g.pose().scale(.625f, .625f, 1f)
            g.drawString(client.font, count, -client.font.width(count), 0, opaque(theme.light), false)
            g.pose().popPose()
        }
    }

    private fun drawPanel(g: GuiGraphics, series: SeriesRegistry.Definition, mx: Int, my: Int, partial: Float) {
        val theme = theme(series)
        val x = panel.x
        val y = panel.y
        val right = x + panel.width
        val bottom = y + panel.height
        val progress = if (reducedMotion() || !ENABLE_ANIMATIONS.enabled()) 1f
            else transition.sample(Util.getMillis()).coerceIn(0f, 1f)
        g.fill(x, y, right, y + header, opaque(theme.background))
        val decorationLeft = right - 72
        val showDecoration = themed(series) && decorationLeft - x >= 130
        val decorationRight = min(right - 22, x + (panel.width * progress).toInt())
        if (showDecoration && decorationRight > decorationLeft) {
            g.enableScissor(decorationLeft, y + 1, decorationRight, y + 20)
            try {
                image(g, series.pattern, right - 72, y - 8, 50)
            } finally { g.disableScissor() }
        }
        g.fill(x, y + header - 1, x + (panel.width * progress).toInt(), y + header, opaque(theme.accent))
        val showIcon = panel.width >= 92
        if (showIcon) image(g, series.icon32, x + 21, y + 3, 15, 32)
        val titleRight = if (showDecoration) decorationLeft - 4 else right - 22
        val titleX = if (showIcon) x + 39 else x + 21
        clipped(g, title, titleX, y + 7, titleRight - titleX, opaque(theme.light))
        if (header > 21) clipped(g, affiliation, x + 5, y + 20, panel.width - 10, 0xffc2cedc.toInt())
        for ((i, command) in controls.withIndex()) drawCommand(g, command, mx, my, focused && menu.isEmpty() && navigation == i)
        local?.takeIf { it.isVisible }?.let { field ->
            field.render(g, mx, my, partial)
            if (focused && navigation == controls.size && menu.isEmpty() && !field.isFocused) {
                g.renderOutline(field.x, field.y, field.width, field.height, opaque(theme.light))
            }
            if (field.value.isEmpty() && !field.isFocused) {
                clipped(g, field.message, field.x + 4, field.y + (field.height - 8) / 2,
                    field.innerWidth, 0xffb3c5d9.toInt())
            }
        }
        if (footer > 0) {
            g.fill(x, bottom - footer, right, bottom, opaque(theme.background))
            val page = activeGrid.pageDelegate
            val count = source.directoryElements().size
            val currentPage = page.pageNumber + 1
            val pageCount = page.pageCount
            if (count != footerCount || currentPage != footerPage || pageCount != footerPages) {
                footerCount = count
                footerPage = currentPage
                footerPages = pageCount
                footerLabel = if (count == 0) text("empty") else text("directory_count", count, currentPage, pageCount)
            }
            clipped(g, footerLabel, x + 5, bottom - 20, panel.width - 10, opaque(theme.light))
            clipped(g, actionHints(), x + 5, bottom - 9, panel.width - 10, 0xffc2cedc.toInt())
        }
        val item = focusedItem
        if (focused && item?.element != null) {
            val r = item.area
            if (activeGrid.isMouseOver(r.x + r.width * .5, r.y + r.height * .5)) {
                g.renderOutline(r.x, r.y, r.width, r.height, opaque(theme.light))
            }
        }
    }

    fun drawTooltips(g: GuiGraphics, x: Int, y: Int) = safely {
        if (!active() || menu.isNotEmpty()) return@safely
        drawer?.drawTooltips(client, g, x, y)
        if (source.active != null && footer > 0 && panel.keepBottom(11).contains(x.toDouble(), y.toDouble())) {
            g.renderTooltip(client.font, actionHints(), x, y)
            return@safely
        }
        val virtual = slotAt(x.toDouble(), y.toDouble()) ?: return@safely
        if (!SHOW_SERIES_TOOLTIP.enabled()) return@safely
        val series = virtual.definition
        val style = SeriesTooltipCatalog.style(series)
        val material = SeriesTooltips.material(style, g.guiWidth(), g.guiHeight())
        val width = (min(material.maximumWidth(), g.guiWidth() - 8) - material.padding() * 2).coerceAtLeast(1)
        val settings = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings()
        val shortcut = SeriesKeys.ToggleHovered.takeUnless { it.mapping.isUnbound }?.label()
        val state = SeriesSummary.State(series, virtual.counts, virtual.matched, virtual.total,
            series == source.active, shortcut, style, material, width, g.guiHeight(), client.font, Language.getInstance(),
            settings.themed() && themed(series), settings.proxy())
        if (summary?.state != state) summary = SeriesSummary(state)
        summary?.draw(g, x, y)
    }

    private fun drawCommand(g: GuiGraphics, command: Command, x: Int, y: Int, focus: Boolean) {
        val r = command.bounds
        val highlighted = r.contains(x.toDouble(), y.toDouble())
        g.fill(r.x, r.y, r.x + r.width, r.y + r.height, if (highlighted) 0xff30445a.toInt() else 0xff202a36.toInt())
        if (focus) g.renderOutline(r.x, r.y, r.width, r.height, 0xffe2eefc.toInt())
        val offset = if (menu.isEmpty()) max(3, (r.width - client.font.width(command.label)) / 2) else 3
        clipped(g, command.label, r.x + offset, r.y + (r.height - 8) / 2, r.width - 6, 0xfff2f6fb.toInt())
    }

    private fun clipped(g: GuiGraphics, value: Component, x: Int, y: Int, width: Int, color: Int) {
        if (width <= 0) return
        val font = client.font
        val caption = if (font.width(value) <= width) value
            else Component.literal(font.plainSubstrByWidth(value.string, (width - font.width("…")).coerceAtLeast(0)) + "…")
        g.drawString(font, caption, x, y, color, false)
    }

    private fun actionHints(): Component = text("native_actions", binding(keys.showRecipe), binding(keys.showUses), binding(keys.bookmark))
    private fun binding(key: mezz.jei.api.runtime.IJeiKeyMapping) =
        if (key.isUnbound) text("unbound") else key.translatedKeyMessage

    private fun themed(series: SeriesRegistry.Definition) = ENABLE_SERIES_THEMES.enabled() &&
        !JeiSeriesConfig.Override.UNTHEMED.contains(series.id)
    private fun theme(series: SeriesRegistry.Definition) = if (themed(series)) SeriesRegistry.theme(series) else NEUTRAL

    private fun slotAt(x: Double, y: Double): SeriesGridSource.SeriesSlot? {
        if (!grid.isMouseOver(x, y)) return null
        return grid.slots.filter { it.area.contains(x, y) && it.element is SeriesGridSource.SeriesSlot }
            .findFirst().orElse(null)?.element as? SeriesGridSource.SeriesSlot
    }

    private fun menu(series: SeriesRegistry.Definition, px: Int, py: Int) {
        val options = listOf(
            (if (series == source.active) "collapse" else "expand") to { toggle(series) },
            (if (series.id in pinned) "unpin" else "pin") to { pin(series) },
            "view_all" to { select(series); source.category = null; filterDirectory(); configurePanel(panel, source.drawSeparate) },
            "temporary_flat" to {
                source.flat.add(series.id)
                source.invalidateMembershipDisplay()
                if (source.active == series) collapse(false)
                refresh(true)
            },
            "settings" to { client.setScreen(SeriesSettingsScreen(client.screen, series)) },
            "copy_id" to { client.keyboardHandler.clipboard = series.id },
            "reset_series" to {
                JeiSeriesConfig.reset(series.id)
                source.flat.remove(series.id)
                source.invalidateMembershipDisplay()
                pinned.remove(series.id)
                if (restorePinned == series) restorePinned = null
                categories.remove(series.id)
                anchors.remove(series.id)
                if (source.active == series) collapse(false)
                if (JeiSeriesConfig.defaultOpen(series.id)) select(series) else refresh(true)
            }
        )
        val width = min(client.window.guiScaledWidth, options.maxOf { client.font.width(text(it.first)) } + 18)
        val row = min(16, (client.window.guiScaledHeight / options.size).coerceAtLeast(1))
        val x = px.coerceIn(0, (client.window.guiScaledWidth - width).coerceAtLeast(0))
        val y = py.coerceIn(0, (client.window.guiScaledHeight - options.size * row).coerceAtLeast(0))
        menu = options.mapIndexed { i, (label, action) -> Command(rect(x, y + i * row, width, row), text(label), action) }
        navigation = -1
        focused = true
        local?.isFocused = false
    }

    fun mouse(x: Double, y: Double, button: Int): Boolean = input {
        val commands = menu
        if (commands.isNotEmpty()) {
            val command = commands.firstOrNull { it.bounds.contains(x, y) }
            menu = emptyList()
            navigation = -1
            if (command != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                cue(OmegaSound.NAVIGATE)
                command.run()
                lastButton = button
                return@input true
            }
        }
        if (textFocused()) return@input false
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && Util.getMillis() - lastClickTime <= 250 &&
            kotlin.math.abs(lastClickX - x) < 3 && kotlin.math.abs(lastClickY - y) < 3) {
            lastButton = button
            return@input true
        }
        val field = local?.takeIf { it.isVisible }
        if (source.active != null && field != null && field.mouseClicked(x, y, button)) {
            field.isFocused = true
            focused = true
            lastButton = button
            return@input true
        }
        field?.isFocused = false
        if (source.active != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            val control = controls.firstOrNull { it.bounds.contains(x, y) }
            if (control != null) {
                focused = true
                control.run()
                lastButton = button
                return@input true
            }
        }
        val series = slotAt(x, y)?.definition
        if (series != null && !Screen.hasControlDown() && !Screen.hasAltDown()) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && !Screen.hasShiftDown()) {
                lastButton = button
                menu(series, x.toInt(), y.toInt())
                return@input true
            }
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && (!Screen.hasShiftDown() || ENABLE_MODIFIER_CLICK_PIN.enabled())) {
                val now = Util.getMillis()
                if (Screen.hasShiftDown()) pin(series)
                else if (lastClickId != series.id || now - lastClickTime > 250) toggle(series)
                lastClickId = series.id
                lastClickTime = now
                lastClickX = x
                lastClickY = y
                lastButton = button
                return@input true
            }
        }
        val operation = SeriesKeys.matchMouse(button)
        if (operation != null && custom(operation, series)) {
            lastButton = button
            return@input true
        }
        focused = source.active != null && panel.contains(x, y)
        if (!focused) navigation = -1
        false
    }

    fun release(button: Int): Boolean {
        if (button != lastButton) return false
        lastButton = -1
        return !(com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumTerminal.active(client.screen) || com.dishanhai.gt_shanhai.client.gui.asteria.AsteriaTerminal.active(client.screen))
    }

    fun charTyped(code: Char, modifiers: Int): Boolean = input {
        local?.takeIf { source.active != null && it.isVisible && it.isFocused }?.charTyped(code, modifiers) ?: false
    }

    fun keyboard(key: Int, scan: Int, modifiers: Int, x: Double, y: Double): Boolean = input(allowDisabled = true) {
        if (key in handledKeys && local?.isFocused != true) return@input true
        val handled = handleKey(key, scan, modifiers, x, y)
        if (handled && local?.isFocused != true) handledKeys.add(key)
        handled
    }

    fun keyReleased(code: Int) { handledKeys.remove(code) }

    private fun handleKey(key: Int, scan: Int, modifiers: Int, x: Double, y: Double): Boolean {
        if (!source.available()) {
            if (textFocused() || SeriesKeys.matchKey(key, scan) != SeriesKeys.ToggleMode) return false
            return custom(SeriesKeys.ToggleMode, null)
        }
        val localFocused = local?.isFocused == true
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            when {
                menu.isNotEmpty() -> { menu = emptyList(); navigation = -1 }
                localFocused -> local?.isFocused = false
                textFocused() -> return false
                focused && source.active != null -> collapse(false)
                else -> return false
            }
            return true
        }
        if (localFocused) {
            if (key == GLFW.GLFW_KEY_TAB && controls.isNotEmpty()) {
                local?.isFocused = false
                navigation = controls.size
                moveFocus(key, controls, modifiers)
            } else local?.keyPressed(key, scan, modifiers)
            return true
        }
        if (textFocused()) return false
        val commands = if (menu.isNotEmpty()) menu else if (source.active != null && focused) controls else emptyList()
        if (commands.isNotEmpty()) {
            when (key) {
                GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> {
                    moveFocus(key, commands, modifiers)
                    return true
                }
                GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                    if (activateFocus(commands)) return true
                }
            }
        }
        val operation = SeriesKeys.matchKey(key, scan) ?: return false
        return custom(operation, slotAt(x, y)?.definition)
    }

    private fun moveFocus(key: Int, commands: List<Command>, modifiers: Int) {
        val panelNavigation = menu.isEmpty()
        val backwards = key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_LEFT ||
            key == GLFW.GLFW_KEY_TAB && modifiers and GLFW.GLFW_MOD_SHIFT != 0
        val slots = if (panelNavigation) activeGrid.slots.filter { it.element != null }.toList() else emptyList()
        val item = focusedItem
        if (key != GLFW.GLFW_KEY_TAB && item != null && item in slots) {
            val origin = item.area
            val vertical = key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN
            val next = slots.asSequence().filter {
                val delta = if (vertical) it.area.y - origin.y else it.area.x - origin.x
                if (backwards) delta < 0 else delta > 0
            }.minByOrNull {
                val dx = kotlin.math.abs(it.area.x - origin.x)
                val dy = kotlin.math.abs(it.area.y - origin.y)
                if (vertical) (dy * 4 + dx) else (dx + dy * 4)
            }
            if (next != null) focusedItem = next
            return
        }
        val extra = (if (panelNavigation && local?.isVisible == true) 1 else 0) + (if (slots.isNotEmpty()) 1 else 0)
        val index = if (navigation < 0) if (backwards) commands.size + extra - 1 else 0
            else Math.floorMod(navigation + if (backwards) -1 else 1, commands.size + extra)
        navigation = index
        focusedItem = if (index >= commands.size && index == commands.size + extra - 1) slots.firstOrNull() else null
    }

    private fun activateFocus(commands: List<Command>): Boolean {
        val command = commands.getOrNull(navigation)
        if (command != null) {
            menu = emptyList()
            command.run()
            return true
        }
        val typed = focusedItem?.element?.typedIngredient
        if (typed != null) {
            val runtime = ShanhaiJEIPlugin.getRuntime() ?: return false
            runtime.recipesGui.show(listOf(runtime.jeiHelpers.focusFactory.createFocus(RecipeIngredientRole.OUTPUT, typed)))
            return true
        }
        if (navigation >= controls.size && local?.isVisible == true) {
            local?.isFocused = true
            return true
        }
        return false
    }

    private fun custom(operation: SeriesKeys, hovered: SeriesRegistry.Definition?): Boolean {
        val current = source.active
        when (operation) {
            SeriesKeys.ToggleHovered -> toggle(hovered ?: return false)
            SeriesKeys.CloseCurrent -> { if (current == null) return false; collapse(false) }
            SeriesKeys.CloseAll -> { if (current == null) return false; collapse(true) }
            SeriesKeys.Pin -> pin(hovered ?: current?.takeIf { focused } ?: return false)
            SeriesKeys.ToggleMode -> {
                ENABLED.set(!ENABLED.enabled())
                if (ENABLED.enabled()) source.flat.clear()
                source.invalidateMembershipDisplay()
                JeiSeriesConfig.save()
                if (!ENABLED.enabled()) dismiss()
                refresh(true)
            }
            SeriesKeys.PreviousSeries, SeriesKeys.NextSeries -> {
                if (current == null || !focused) return false
                cycleSeries(if (operation == SeriesKeys.PreviousSeries) -1 else 1)
            }
            SeriesKeys.PreviousCategory, SeriesKeys.NextCategory -> {
                if (current == null || !focused || !ENABLE_CATEGORY_BAR.enabled()) return false
                cycleCategory(if (operation == SeriesKeys.PreviousCategory) -1 else 1)
            }
            SeriesKeys.FocusSearch -> {
                if (current == null || local?.isVisible != true) return false
                local?.isFocused = true
                focused = true
            }
        }
        return true
    }

    private fun pin(series: SeriesRegistry.Definition) {
        if (!pinned.add(series.id)) pinned.remove(series.id) else if (source.active != series) select(series)
    }

    fun restoreAggregation() {
        source.flat.clear()
        source.invalidateMembershipDisplay()
        refresh(true)
    }

    private fun clearInput() {
        local?.isFocused = false
        menu = emptyList()
        navigation = -1
        focused = false
        focusedItem = null
        lastButton = -1
        handledKeys.clear()
        hover = null
    }

    private fun textFocused(): Boolean = jei.hasKeyboardFocus() || (client.screen?.focused as? EditBox)?.isFocused == true
    private fun accepts(screen: Screen?) = acceptsScreenClass(screen?.javaClass)
    private fun acceptsScreenClass(type: Class<out Screen>?) = type != null &&
        !RecipesGui::class.java.isAssignableFrom(type) && !SeriesSettingsScreen::class.java.isAssignableFrom(type)
    private fun active() = source.available() && accepts(client.screen) && jei.isListDisplayed
    private inline fun input(allowDisabled: Boolean = false, action: () -> Boolean): Boolean {
        if ((com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumTerminal.active(client.screen) || com.dishanhai.gt_shanhai.client.gui.asteria.AsteriaTerminal.active(client.screen))) return false
        if (!active() && !(allowDisabled && accepts(client.screen) && jei.isListDisplayed)) return false
        return try { action() } catch (ex: RuntimeException) { fail(ex); false }
        catch (ex: LinkageError) { fail(ex); false }
    }
    private inline fun safely(action: () -> Unit) {
        try { action() } catch (ex: RuntimeException) { fail(ex) } catch (ex: LinkageError) { fail(ex) }
    }
    private fun fail(ex: Throwable) {
        source.fail(ex)
        clearInput()
        relayout.run()
    }

    companion object {
        private val NEUTRAL = SeriesRegistry.Theme(0x9faec0, 0xe2eefc, 0xa9b6c5, 0x18212a, 210)
        private val OPEN = indicator("open")
        private val CLOSED = indicator("closed")
        private val PIN = indicator("pin")
        private fun indicator(name: String) = ResourceLocation("gt_shanhai", "textures/gui/jei/series/indicators/$name.png")
        private fun opaque(color: Int) = 0xff000000.toInt() or color
        internal fun rect(x: Int, y: Int, w: Int, h: Int) = ImmutableRect2i(x, y, w, h)
        internal fun text(key: String, vararg args: Any) = Component.translatable(SeriesRegistry.TEXT + key, *args)
        private fun image(g: GuiGraphics, id: ResourceLocation, x: Int, y: Int, pixels: Int, resolution: Int = pixels) {
            g.blit(id, x, y, pixels, pixels, 0f, 0f, resolution, resolution, resolution, resolution)
        }
    }
}
