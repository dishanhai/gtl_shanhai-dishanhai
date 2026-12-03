package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterHudTarget
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive
import com.dishanhai.uge.ContextKey
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.KnowledgeIndex
import com.dishanhai.uge.SemanticObjectRef
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.events.ContainerEventHandler
import net.minecraft.client.gui.screens.ChatScreen
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.gui.screens.inventory.InventoryScreen
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.EntityHitResult
import net.minecraft.world.phys.HitResult
import net.minecraftforge.registries.ForgeRegistries
import java.util.function.BooleanSupplier
import com.dishanhai.gt_shanhai.client.guide.GuideContextApi.Source
import com.dishanhai.gt_shanhai.client.guide.GuideContextApi.Target
import com.dishanhai.gt_shanhai.client.guide.GuideContextApi.Type

internal object KnowledgeAccessContextManager {
    internal data class Active(val generation: Long, val screen: Screen?, val target: Target,
                               val indexes: List<KnowledgeIndex>)
    private data class LookupKey(val keys: Set<ContextKey>, val semantic: SemanticObjectRef?)
    private data class Identity(val type: Type, val token: Any, val lookup: LookupKey)
    private data class WorldBlock(val position: net.minecraft.core.BlockPos, val state: Any, val blockEntity: Any?)
    private data class StackIdentity(val slot: Any, val item: Any, val count: Int, val tag: CompoundTag?) {
        fun matches(stack: ItemStack) = item === stack.item && count == stack.count && tag == stack.tag
    }

    private val client get() = Minecraft.getInstance()
    private var generation = 0L
    private var scope: Any? = null
    private var level: Any? = null
    private var library: Any? = null
    private var revision: Any? = null
    private var identity: Identity? = null
    private var active: Active? = null
    private val lookupCache = object : LinkedHashMap<LookupKey, List<KnowledgeIndex>>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LookupKey, List<KnowledgeIndex>>) = size > 128
    }
    val recipeSearchFocus = mutableListOf<BooleanSupplier>()

    fun resolveCurrent(): Active? {
        val screen = client.screen
        val valid = client.isWindowActive && client.player != null && client.overlay == null
        val newScope = if (valid) screen ?: client.level else null
        val newLibrary = GuideResources.library
        val newRevision = GuideContextApi.indexRevision
        val indexChanged = newLibrary !== library || newRevision !== revision
        val scopeChanged = newScope !== scope || client.level !== level
        if (indexChanged || client.level !== level) lookupCache.clear()
        scope = newScope
        level = client.level
        library = newLibrary
        revision = newRevision
        val target = if (newScope != null) resolve(screen) else null
        val newIdentity = target?.let { Identity(it.type, it.identity, LookupKey(it.keys, it.semantic)) }
        if (scopeChanged || indexChanged || identity != newIdentity) {
            generation++
            identity = newIdentity
            active = if (target != null && newIdentity != null) {
                Active(generation, screen, target, lookupCache.getOrPut(newIdentity.lookup) { GuideContextApi.lookup(target) })
            } else null
        }
        return active
    }

    fun current(): Active? = active?.takeIf {
        client.isWindowActive && client.player != null && client.overlay == null && client.level === level &&
            client.screen === it.screen && (it.screen == null || !editing(it.screen)) &&
            GuideResources.library === library && GuideContextApi.indexRevision === revision
    }

    fun invalidate() {
        generation++
        scope = null
        identity = null
        active = null
    }

    fun matchesItem(target: Target, stack: ItemStack): Boolean {
        val item = target.identity as? StackIdentity ?: return false
        if (!item.matches(stack)) return false
        return when (target.type) {
            Type.INVENTORY_SLOT, Type.CONTAINER_SLOT -> (client.screen as? AbstractContainerScreen<*>)?.slotUnderMouse === item.slot
            else -> true
        }
    }

    fun matchesWorld(target: Target): Boolean {
        val hit = client.hitResult
        return when (val token = target.identity) {
            is WorldBlock -> hit is BlockHitResult && hit.type == HitResult.Type.BLOCK && token.position == hit.blockPos &&
                client.level?.getBlockState(token.position) === token.state
            is net.minecraft.world.entity.Entity -> hit is EntityHitResult && hit.entity === token && token.isAlive
            else -> true
        }
    }

    private fun resolve(screen: Screen?): Target? {
        if (screen == null) return GuideContextApi.resolve(Source.WORLD, null, 0, 0) ?: world()
        if (screen is KnowledgeSelector || screen is ConfirmScreen || screen is GuideNoteEditor || editing(screen)) return null

        val window = client.window
        val x = (client.mouseHandler.xpos() * window.guiScaledWidth / window.screenWidth).toInt()
        val y = (client.mouseHandler.ypos() * window.guiScaledHeight / window.screenHeight).toInt()
        (screen as? GuideContextApi.HoverTarget)?.hoveredKnowledge(x, y)?.let { return it }
        if (screen is StellarEngineeringArchive || screen is KnowledgeComponentScreen) return null
        GuideContextApi.resolve(Source.HOVERED, screen, x, y)?.let { return it }
        if (screen is AbstractContainerScreen<*>) {
            val slot = screen.slotUnderMouse
            // Forge exposes the last rendered slot. Verify it still contains the live pointer.
            if (slot != null && x in (screen.guiLeft + slot.x)..(screen.guiLeft + slot.x + 16) &&
                y in (screen.guiTop + slot.y)..(screen.guiTop + slot.y + 16)) {
                val type = if (screen is InventoryScreen || screen is CreativeModeInventoryScreen) Type.INVENTORY_SLOT
                    else Type.CONTAINER_SLOT
                if (slot.hasItem()) return item(slot.item, slot, type)
                return null
            }
        }
        GuideContextApi.resolve(Source.SCREEN, screen, x, y)?.let { return it }
        if (screen is ModularUIGuiContainer) {
            val holder = screen.modularUI.holder as? MetaMachineBlockEntity ?: return null
            val id = holder.metaMachine.definition.id
            return Target(screen.title, setOf(ContextKey("machine", GuideId.parse(id.toString()))), holder, Type.MACHINE_SCREEN)
        }
        return null
    }

    private fun world(): Target? {
        val level = client.level ?: return null
        val player = client.player ?: return null
        return when (val hit = client.hitResult) {
            is BlockHitResult -> {
                if (hit.type == HitResult.Type.MISS || !level.hasChunkAt(hit.blockPos) ||
                    !player.canReach(hit.blockPos, 0.0)) return null
                val state = level.getBlockState(hit.blockPos)
                if (state.isAir) return null
                val keys = linkedSetOf<ContextKey>()
                add(keys, "block", ForgeRegistries.BLOCKS.getKey(state.block))
                state.tags.forEach { add(keys, "tag", it.location()) }
                val blockEntity = level.getBlockEntity(hit.blockPos)
                if (blockEntity is MetaMachineBlockEntity) add(keys, "machine", blockEntity.metaMachine.definition.id)
                if (blockEntity != null) add(keys, "block_entity", ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(blockEntity.type))
                val role = StarLifterHudTarget.forClientBlock(state.block, blockEntity)
                if (role != null) {
                    keys.add(ContextKey("component", GuideId("gt_shanhai", "star_lifter/${role.key}")))
                    if (role == StarLifterHudTarget.CORE) keys.add(ContextKey("structure", StellarEngineeringArchive.STAR_LIFTER))
                }
                if (!state.fluidState.isEmpty) add(keys, "fluid", ForgeRegistries.FLUIDS.getKey(state.fluidState.type))
                Target(state.block.name, keys, WorldBlock(hit.blockPos.immutable(), state, blockEntity), Type.WORLD_BLOCK)
            }
            is EntityHitResult -> hit.entity.takeIf { it.isAlive && it.isPickable && player.canReach(it, 0.0) }?.let { entity ->
                Target(entity.displayName, buildSet { add(this, "entity", ForgeRegistries.ENTITY_TYPES.getKey(entity.type)) },
                    entity, Type.WORLD_ENTITY)
            }
            else -> null
        }
    }

    fun item(stack: ItemStack, slot: Any, type: Type): Target? {
        if (stack.isEmpty) return null
        val keys = linkedSetOf<ContextKey>()
        add(keys, "item", ForgeRegistries.ITEMS.getKey(stack.item))
        stack.tags.forEach { add(keys, "tag", it.location()) }
        (stack.item as? BlockItem)?.let { add(keys, "block", ForgeRegistries.BLOCKS.getKey(it.block)) }
        return Target(stack.hoverName, keys, StackIdentity(slot, stack.item, stack.count, stack.tag?.copy()), type)
    }

    fun matchesAim(hit: HitResult): Boolean {
        val aim = client.hitResult
        return when (hit) {
            is BlockHitResult -> aim is BlockHitResult && aim.type == HitResult.Type.BLOCK && aim.blockPos == hit.blockPos
            is EntityHitResult -> aim is EntityHitResult && aim.entity === hit.entity
            else -> false
        }
    }

    private fun add(keys: MutableSet<ContextKey>, type: String, id: ResourceLocation?) {
        if (id != null) keys.add(ContextKey(type, GuideId(id.namespace, id.path)))
    }

    private fun editing(screen: Screen): Boolean {
        if (screen is ChatScreen ||
            screen is ModularUIGuiContainer && screen.focused && screen.lastFocus is TextFieldWidget) return true
        var focus = screen.focused
        while (focus is ContainerEventHandler) focus = focus.focused
        return focus is EditBox || screen.children().any { it is EditBox && it.isVisible && it.isFocused } ||
            recipeSearchFocus.any { it.asBoolean }
    }
}
