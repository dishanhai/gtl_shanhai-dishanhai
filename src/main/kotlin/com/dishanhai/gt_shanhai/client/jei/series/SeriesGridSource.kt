package com.dishanhai.gt_shanhai.client.jei.series

import com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin
import com.dishanhai.gt_shanhai.client.shop.ClientShopJeiMode
import com.dishanhai.gt_shanhai.client.shop.ShopJeiProductGridSource
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTierBlock
import com.dishanhai.gt_shanhai.config.JeiSeriesConfig
import com.dishanhai.gt_shanhai.config.JeiSeriesConfig.Option.*
import mezz.jei.api.ingredients.IIngredientHelper
import mezz.jei.api.ingredients.IIngredientRenderer
import mezz.jei.api.ingredients.ITypedIngredient
import mezz.jei.api.constants.VanillaTypes
import mezz.jei.api.recipe.RecipeIngredientRole
import mezz.jei.api.runtime.IRecipesGui
import mezz.jei.common.gui.JeiTooltip
import mezz.jei.gui.overlay.elements.IElement
import mezz.jei.gui.overlay.ingredients.IIngredientGridSource
import mezz.jei.gui.overlay.ingredients.IngredientGridTooltipHelper
import mezz.jei.gui.util.FocusUtil
import net.minecraft.world.item.BlockItem
import net.minecraftforge.registries.ForgeRegistries
import org.apache.logging.log4j.LogManager
import java.util.Optional

/** The only list containing virtual elements is the right-hand JEI display source. */
class SeriesGridSource(
    private val realSource: IIngredientGridSource,
    private val groupedSource: IIngredientGridSource?,
    private val invalidateGrouping: Runnable?
) : IIngredientGridSource {
    data class Member(val element: IElement<*>, val rule: SeriesRegistry.Membership, val tier: Int)

    class SeriesSlot(val definition: SeriesRegistry.Definition) : IElement<Void> {
        var matched: Int = 0
            internal set
        var total: Int = 0
            internal set
        var counts: Map<String, Int> = emptyMap()
            internal set
        var searching: Boolean = false
            internal set

        override fun getTypedIngredient(): ITypedIngredient<Void> =
            error("ESC display slot ${definition.id} has no real ingredient")

        override fun getBookmark() = Optional.empty<mezz.jei.gui.bookmarks.IBookmark>()
        override fun createRenderOverlay() = null
        override fun show(gui: IRecipesGui, focus: FocusUtil, roles: List<RecipeIngredientRole>) = Unit
        override fun getTooltip(tooltip: JeiTooltip, helper: IngredientGridTooltipHelper,
                                renderer: IIngredientRenderer<Void>, ingredient: IIngredientHelper<Void>) = Unit
        override fun isVisible() = true
        override fun tick() = Unit
    }

    val slots = SeriesRegistry.definitions.associateWith(::SeriesSlot)
    var active: SeriesRegistry.Definition? = null
    var category: String? = null
    var query: String = ""
    var drawSeparate = false
    var suspended = false
    val flat = linkedSetOf<String>()
    private var native: List<IElement<*>>? = null
    private var display: List<IElement<*>>? = null
    private var totals: Map<SeriesRegistry.Definition, Map<String, Int>>? = null
    private var rulesByElement = emptyMap<IElement<*>, List<SeriesRegistry.Membership>>()
    private var members = emptyMap<SeriesRegistry.Definition, List<Member>>()
    private var folded: List<IElement<*>> = emptyList()
    private var directory: List<IElement<*>> = emptyList()
    private var filterText = ""
    private var directoryDirty = true
    private var projectionDirty = true
    private var failed = false
    private val shopSource = ShopJeiProductGridSource(realSource)

    fun available() = ENABLED.enabled() && !failed && !ClientShopJeiMode.isEnabled()

    override fun getElements(): List<IElement<*>> =
        groupedSource?.elements ?: project(realSource.elements)

    fun project(unfolded: List<IElement<*>>): List<IElement<*>> {
        if (ClientShopJeiMode.isEnabled()) return shopSource.elements
        if (!available() || ShanhaiJEIPlugin.getRuntime() == null) return unfolded
        return runSafely(unfolded) {
            prepare(realSource.elements, unfolded)
            if (!suspended && !drawSeparate && active != null) directoryElements() else folded
        }
    }

    fun directoryElements(): List<IElement<*>> {
        if (!available()) return emptyList()
        return runSafely(emptyList()) {
            val raw = realSource.elements
            if (raw !== native) prepare(raw, raw)
            if (directoryDirty) {
                directoryDirty = false
                val current = members[active].orEmpty().asSequence()
                val text = SeriesRegistry.normalize(query).takeIf { ENABLE_LOCAL_SEARCH.enabled() }.orEmpty()
                val selectedCategory = category.takeIf { ENABLE_CATEGORY_BAR.enabled() }
                val filtered = current.filter {
                    (selectedCategory == null || it.rule.category == selectedCategory) &&
                        (text.isEmpty() || matchesLocal(it.element, text))
                }
                val ordered = if (CUSTOM_SORT.enabled()) filtered.sortedWith(
                    compareBy<Member> { it.rule.rank }.thenBy(Member::tier)
                ) else filtered
                directory = ordered.map(Member::element).toList()
            }
            directory
        }
    }

    fun hasMembers(definition: SeriesRegistry.Definition): Boolean =
        members[definition].orEmpty().isNotEmpty() && definition.id !in flat &&
            !JeiSeriesConfig.Override.DISABLED.contains(definition.id)

    fun invalidateDirectory() { directoryDirty = true }
    fun invalidateProjection() { projectionDirty = true; directoryDirty = true }
    fun invalidateMembershipDisplay() {
        totals = null
        invalidateProjection()
        invalidateGrouping?.run()
    }

    /** GTL must keep these stacks individually visible until ESC builds its own projection. */
    fun reservesFromTagGrouping(element: IElement<*>): Boolean = available() && runSafely(false) {
        val stack = element.typedIngredient.itemStack.orElse(null) ?: return@runSafely false
        val id = ForgeRegistries.ITEMS.getKey(stack.item) ?: return@runSafely false
        collapsibleOwner(SeriesRegistry.memberships(id)) != null
    }

    private fun collapsibleOwner(entries: List<SeriesRegistry.Membership>): SeriesRegistry.Definition? {
        val owner = entries.singleOrNull()?.takeUnless { it.shared }?.series ?: return null
        return owner.takeUnless { it.id in flat || JeiSeriesConfig.Override.DISABLED.contains(it.id) }
    }

    override fun addSourceListChangedListener(listener: IIngredientGridSource.SourceListChangedListener) {
        realSource.addSourceListChangedListener {
            val currentText = ShanhaiJEIPlugin.getRuntime()?.ingredientFilter?.filterText.orEmpty()
            if (currentText == filterText) totals = null
            listener.onSourceListChanged()
        }
    }

    private inline fun <T> runSafely(fallback: T, action: () -> T): T =
        try { action() } catch (ex: RuntimeException) { fail(ex); fallback }
        catch (ex: LinkageError) { fail(ex); fallback }

    fun fail(ex: Throwable) {
        if (!failed) LOGGER.error("ESC disabled for this JEI runtime after a display failure", ex)
        failed = true
        active = null
        native = null
        display = null
        totals = null
        members = emptyMap()
        rulesByElement = emptyMap()
        folded = emptyList()
        directory = emptyList()
        invalidateGrouping?.run()
    }

    private fun prepare(list: List<IElement<*>>, unfolded: List<IElement<*>>) {
        val runtime = ShanhaiJEIPlugin.getRuntime() ?: return
        if (list !== native) {
            if (filterText == runtime.ingredientFilter.filterText) totals = null
            native = list
            filterText = runtime.ingredientFilter.filterText
            val matches = LinkedHashMap<SeriesRegistry.Definition, MutableList<Member>>()
            val rules = HashMap<IElement<*>, List<SeriesRegistry.Membership>>()
            for (element in list) {
                val stack = element.typedIngredient.itemStack.orElse(null) ?: continue
                val id = ForgeRegistries.ITEMS.getKey(stack.item) ?: continue
                val entries = SeriesRegistry.memberships(id)
                if (entries.isEmpty()) continue
                rules[element] = entries
                val tier = if ((stack.item as? BlockItem)?.block is StellarTierBlock) StellarTierBlock.itemTier(stack) else 0
                for (entry in entries) {
                    matches.getOrPut(entry.series, ::ArrayList).add(Member(element, entry, tier))
                }
            }
            members = matches
            rulesByElement = rules
            invalidateProjection()
        }
        if (display !== unfolded) {
            display = unfolded
            projectionDirty = true
        }
        if (!projectionDirty) return
        if (filterText.isBlank()) totals = members.mapValues { (_, entries) ->
            entries.groupingBy { it.rule.category }.eachCount()
        }
        val visible = totals ?: buildMap<SeriesRegistry.Definition, MutableMap<String, Int>> {
            val visibility = runtime.ingredientVisibility
            for (stack in runtime.ingredientManager.allItemStacks) {
                val id = ForgeRegistries.ITEMS.getKey(stack.item) ?: continue
                val entries = SeriesRegistry.memberships(id)
                if (entries.isEmpty() || !visibility.isIngredientVisible(VanillaTypes.ITEM_STACK, stack)) continue
                for (entry in entries) {
                    getOrPut(entry.series, ::HashMap).merge(entry.category, 1, Int::plus)
                }
            }
        }.also { totals = it }
        for ((definition, slot) in slots) {
            slot.matched = members[definition]?.size ?: 0
            slot.counts = visible[definition].orEmpty()
            slot.total = slot.counts.values.sum()
            slot.searching = filterText.isNotBlank()
        }
        folded = if (EXACT_MATCH_UNWRAP.enabled() && list.size == 1 && isExact(list.first())) unfolded
        else fold(unfolded) { ingredient ->
            slots[collapsibleOwner(rulesByElement[ingredient].orEmpty())]
        }
        projectionDirty = false
    }

    private fun isExact(element: IElement<*>): Boolean {
        val stack = element.typedIngredient.itemStack.orElse(null) ?: return false
        val query = SeriesRegistry.normalize(filterText).removeSurrounding("\"")
        return query.isNotEmpty() && (query == SeriesRegistry.normalize(stack.hoverName.string) ||
            query == ForgeRegistries.ITEMS.getKey(stack.item)?.toString())
    }

    private fun matchesLocal(element: IElement<*>, text: String): Boolean {
        val stack = element.typedIngredient.itemStack.orElse(null) ?: return false
        val id = ForgeRegistries.ITEMS.getKey(stack.item)
        return SeriesRegistry.normalize(stack.hoverName.string).contains(text) || id.toString().contains(text)
    }

    companion object {
        private val LOGGER = LogManager.getLogger("gt_shanhai:jei_series")

        /** The first hidden member supplies the virtual slot's native ordering position. */
        @JvmStatic
        fun <T> fold(elements: List<T>, replacement: (T) -> T?): List<T> {
            val emitted = HashSet<T>()
            return buildList(elements.size) {
                for (element in elements) {
                    val grouped = replacement(element)
                    if (grouped == null) add(element)
                    else if (emitted.add(grouped)) add(grouped)
                }
            }
        }
    }
}
