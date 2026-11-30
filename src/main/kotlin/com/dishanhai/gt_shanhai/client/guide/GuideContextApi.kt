package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.uge.*
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import java.util.concurrent.CopyOnWriteArrayList

/** Client API. A recognized but unindexed target still occupies its context priority. */
object GuideContextApi {
    enum class Type {
        NONE, WORLD_BLOCK, WORLD_ENTITY, INVENTORY_SLOT, CONTAINER_SLOT, RECIPE_VIEW, MACHINE_SCREEN,
        JADE, TECH_TREE, GUIDE_COMPONENT, MODEL_COMPONENT, TEXT_INPUT, MODAL_DIALOG, CUSTOM
    }

    data class Target @JvmOverloads constructor(val name: Component, val keys: Set<ContextKey>,
                                                val identity: Any = keys, val type: Type = Type.CUSTOM,
                                                val semantic: SemanticObjectRef? = null)
    enum class Source { HOVERED, SCREEN, WORLD }

    interface HoverTarget {
        fun hoveredKnowledge(x: Int, y: Int): Target?
    }

    fun interface Resolver {
        /** Called on the client thread. Return null when this source has no recognized target. */
        fun resolve(screen: Screen?, mouseX: Int, mouseY: Int): Target?
    }
    fun interface HudRegions {
        /** Supply occupied rectangles in GUI units for the current frame. */
        fun collect(width: Int, height: Int, occupied: MutableList<Bounds>)
    }

    private val resolvers = Source.entries.associateWith { CopyOnWriteArrayList<Resolver>() }
    private val hudProviders = CopyOnWriteArrayList<HudRegions>()
    @Volatile private var additions = KnowledgeLookup(emptyList())
    private val registered = linkedSetOf<KnowledgeIndex>()
    internal val indexRevision: Any get() = additions

    @JvmStatic fun registerContextResolver(source: Source, resolver: Resolver) {
        resolvers.getValue(source).addIfAbsent(resolver)
    }

    @JvmStatic fun registerHudRegions(provider: HudRegions) {
        hudProviders.addIfAbsent(provider)
    }

    internal fun hudRegions(width: Int, height: Int, occupied: MutableList<Bounds>) {
        hudProviders.forEach { it.collect(width, height, occupied) }
    }

    @JvmStatic @Synchronized fun registerKnowledgeIndex(entry: KnowledgeIndex) {
        if (registered.add(entry)) additions = KnowledgeLookup(registered)
    }

    internal fun resolve(source: Source, screen: Screen?, x: Int, y: Int): Target? =
        resolvers.getValue(source).firstNotNullOfOrNull { it.resolve(screen, x, y) }

    internal fun lookup(target: Target): List<KnowledgeIndex> {
        val context = GuideResources.library
        val primary = KnowledgeLookup.merge(context.knowledge.candidates(target.keys) + additions.candidates(target.keys))
            .filter { context.canOpen(it.destination) }
        val matched = primary + context.relatedIndexes(target.keys, primary)
        val semantic = target.semantic ?: return matched
        val known = matched.mapTo(hashSetOf(), KnowledgeIndex::destination)
        val key = ContextKey(semantic.type.protocol, semantic.id)
        return matched + context.backlinks(semantic).map { it.source }
            .filter { context.canOpen(it) && known.add(it) }.map { KnowledgeIndex(key, it, "backlink", Int.MIN_VALUE) }
    }
}
