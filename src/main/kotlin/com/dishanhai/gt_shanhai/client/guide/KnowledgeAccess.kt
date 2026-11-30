package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusCue
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusSound
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusSource
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig as Config
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeWorldKey
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig.KnowledgeLayout
import com.dishanhai.uge.GuideDestination
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.HitResult
import net.minecraft.world.item.ItemStack
import net.minecraftforge.client.event.InputEvent
import net.minecraftforge.client.event.RegisterKeyMappingsEvent
import net.minecraftforge.client.event.ScreenEvent
import net.minecraftforge.client.settings.KeyConflictContext
import net.minecraftforge.client.settings.KeyModifier
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import org.lwjgl.glfw.GLFW
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.ReadingPosition

internal object KnowledgeAccess {
    private val client get() = Minecraft.getInstance()
    private val contexts = KnowledgeAccessContextManager
    private val hold = KnowledgeHold()
    private val pressedScancodes = mutableSetOf<Int>()
    private var heldKey: InputConstants.Key? = null
    private var checkedOptions = false
    private var sampledTarget: InputTarget? = null

    val guiKey = KeyMapping("key.gt_shanhai.ukn_hover", KeyConflictContext.GUI,
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_D, "key.categories.gt_shanhai")
    val worldKey = KeyMapping("key.gt_shanhai.ukn_world", KeyConflictContext.IN_GAME,
        KeyModifier.ALT, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_HOME, "key.categories.gt_shanhai")
    val searchKey = shortcut("search", KeyModifier.CONTROL, GLFW.GLFW_KEY_K)
    val noteKey = shortcut("new_note", KeyModifier.ALT, GLFW.GLFW_KEY_N)
    val notebookKey = shortcut("notebook", KeyModifier.ALT, GLFW.GLFW_KEY_J)
    val backKey = shortcut("back", KeyModifier.ALT, GLFW.GLFW_KEY_LEFT)
    val forwardKey = shortcut("forward", KeyModifier.ALT, GLFW.GLFW_KEY_RIGHT)

    private fun shortcut(id: String, modifier: KeyModifier, key: Int) =
        KeyMapping("key.gt_shanhai.ukn_$id", KeyConflictContext.GUI, modifier,
            InputConstants.Type.KEYSYM, key, "key.categories.gt_shanhai")

    private data class Stroke(val key: InputConstants.Key, val modifier: KeyModifier)
    private data class InputTarget(val generation: Long, val stroke: Stroke, val duration: Int)

    @JvmStatic fun register(event: RegisterKeyMappingsEvent) {
        event.register(guiKey)
        event.register(worldKey)
        for (shortcut in listOf(searchKey, noteKey, notebookKey, backKey, forwardKey)) event.register(shortcut)
    }

    @JvmStatic @SubscribeEvent fun observeKey(event: InputEvent.Key) {
        when (event.action) {
            GLFW.GLFW_PRESS -> pressedScancodes.add(event.scanCode)
            GLFW.GLFW_RELEASE -> {
                pressedScancodes.remove(event.scanCode)
                if (heldKey?.let { !physicalDown(it) } == true) {
                    hold.release()
                    heldKey = null
                } else if (sampledTarget?.stroke?.modifier?.matches(InputConstants.getKey(event.key, event.scanCode)) == true) {
                    hold.cancel()
                }
            }
        }
    }

    @JvmStatic @SubscribeEvent fun onOpening(event: ScreenEvent.Opening) {
        contexts.invalidate()
        hold.cancel()
    }

    @JvmStatic @SubscribeEvent fun tick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        if (client.player == null) {
            contexts.invalidate()
            hold.cancel()
            return
        }
        if (!checkedOptions) {
            migrateBinding()
            checkedOptions = true
        }
        val focused = client.isWindowActive
        if (!focused) pressedScancodes.clear()
        val active = contexts.resolveCurrent()
        val screen = client.screen
        val mapping = if (screen == null) worldKey else guiKey
        val stroke = Stroke(mapping.key, mapping.keyModifier)
        val live = focused && client.overlay == null && mapping.keyConflictContext.isActive &&
            !mapping.isUnbound && (screen != null || Config.knowledgeWorldEnabled())
        val down = live && exactModifier(stroke.modifier) && physicalDown(stroke.key)
        val oldKeyDown = heldKey?.let(::physicalDown) == true
        if (!oldKeyDown) heldKey = null
        if (down && heldKey == null) heldKey = stroke.key
        val indexed = active?.takeIf { it.indexes.isNotEmpty() }
        val duration = Config.knowledgeHold()
        val subject = indexed?.let { InputTarget(it.generation, stroke, duration) }
        sampledTarget = subject
        if (!hold.sample(System.nanoTime(), down, focused, subject, duration, oldKeyDown || down) || indexed == null) return
        if (contexts.current() !== indexed) return

        val selected = indexed.indexes.singleOrNull()
        if (selected != null) {
            openDirect(selected.destination, false, source(indexed))
        } else if (KnowledgeScreens.open(client, KnowledgeSelector(indexed.target, indexed.indexes, screen == null)) &&
            Config.knowledgeSound()) {
            NexusSound.play(NexusCue.INDEX_READY)
        }
    }

    internal fun pointer(): NexusSource? {
        val window = client.window
        val x = client.mouseHandler.xpos() / window.screenWidth
        val y = client.mouseHandler.ypos() / window.screenHeight
        return if (x in 0.0..<1.0 && y in 0.0..<1.0) NexusSource(x.toFloat(), y.toFloat()) else null
    }

    internal fun source(target: KnowledgeAccessContextManager.Active): NexusSource? {
        if (contexts.current() !== target) return null
        if (target.screen != null) return pointer()
        val type = target.target.type
        return if ((type == GuideContextApi.Type.WORLD_BLOCK || type == GuideContextApi.Type.WORLD_ENTITY) &&
            client.hitResult?.type?.let { it != HitResult.Type.MISS } == true && contexts.matchesWorld(target.target))
            NexusSource(.5f, .5f) else null
    }

    fun progress(active: KnowledgeAccessContextManager.Active): Float =
        if (sampledTarget?.generation == active.generation && hold.isTracking(sampledTarget)) hold.progress else 0f

    @JvmStatic fun item(stack: ItemStack, token: Any): GuideContextApi.Target? =
        contexts.item(stack, token, GuideContextApi.Type.RECIPE_VIEW)

    @JvmStatic fun setRecipeSearchFocus(predicate: java.util.function.BooleanSupplier) {
        contexts.recipeSearchFocus.add(predicate)
    }

    private fun exactModifier(modifier: KeyModifier): Boolean =
        Screen.hasAltDown() == (modifier == KeyModifier.ALT) &&
            Screen.hasShiftDown() == (modifier == KeyModifier.SHIFT) &&
            Screen.hasControlDown() == (modifier == KeyModifier.CONTROL) &&
            (Minecraft.ON_OSX || !keyDown(GLFW.GLFW_KEY_LEFT_SUPER) && !keyDown(GLFW.GLFW_KEY_RIGHT_SUPER))

    private fun keyDown(key: Int) = InputConstants.isKeyDown(client.window.window, key)

    private fun physicalDown(key: InputConstants.Key): Boolean = when (key.type) {
        InputConstants.Type.KEYSYM -> key.value != GLFW.GLFW_KEY_UNKNOWN && keyDown(key.value)
        InputConstants.Type.MOUSE -> GLFW.glfwGetMouseButton(client.window.window, key.value) == GLFW.GLFW_PRESS
        else -> key.value in pressedScancodes
    }

    private fun migrateBinding() {
        if (Config.knowledgeBindingMigrated()) return
        val mode = Config.knowledgeWorldKey()
        if (!worldKey.isUnbound && (mode != KnowledgeWorldKey.BINDING ||
                worldKey.key.value == GLFW.GLFW_KEY_K && worldKey.keyModifier == KeyModifier.NONE)) {
            if (mode == KnowledgeWorldKey.BINDING) worldKey.setToDefault()
            else worldKey.setKeyModifierAndCode(
                if (mode == KnowledgeWorldKey.SHIFT_D) KeyModifier.SHIFT else KeyModifier.NONE,
                InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_D))
            KeyMapping.resetMapping()
            client.options.save()
        }
        Config.finishKnowledgeBindingMigration()
    }

    private fun targetPrefix(target: GuideContextApi.Target) = target.keys.firstOrNull()?.let { "${it.type}|${it.target}=" }
    fun defaultEntry(target: GuideContextApi.Target): String? {
        val prefix = targetPrefix(target) ?: return null
        return Config.knowledgeDefaults().firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix)
    }

    fun setDefault(target: GuideContextApi.Target, destination: GuideDestination) {
        val prefix = targetPrefix(target) ?: return
        val values = Config.knowledgeDefaults()
        val remaining = values.filterNot { it.startsWith(prefix) }
        Config.knowledgeDefaults((if (defaultEntry(target) == destination.toString()) remaining
            else listOf(prefix + destination) + remaining).take(256))
    }

    fun open(destination: GuideDestination, replaceRoot: Boolean = false): Boolean =
        StellarEngineeringArchive.openPublic(destination.document, destination.anchor, replaceRoot)

    fun openDirect(destination: GuideDestination, replaceRoot: Boolean, source: NexusSource?): Boolean =
        StellarEngineeringArchive.openDirect(destination, replaceRoot, source)

    fun recordVisit(destination: GuideDestination) {
        val key = destination.toString()
        val history = Config.knowledgeHistory()
        if (history.firstOrNull() != key) Config.knowledgeHistory((listOf(key) + history.filterNot { it == key }).take(128))
    }

    private fun readingKey(destination: GuideDestination, workspace: KnowledgeLayout, comparison: Boolean): String {
        val prefix = when {
            comparison -> "COMPARISON|"
            workspace == KnowledgeLayout.STANDARD -> ""
            else -> "${workspace.name}|"
        }
        return "$prefix${client.languageManager.selected}|$destination="
    }

    fun readingPosition(destination: GuideDestination, workspace: KnowledgeLayout, comparison: Boolean = false): ReadingPosition? {
        val prefix = readingKey(destination, workspace, comparison)
        val value = Config.knowledgeReadingOffsets().firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix) ?: return null
        val parts = value.split('|', limit = 5)
        val pixels = parts[0].toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: return null
        if (parts.size != 5) return ReadingPosition(pixels)
        return ReadingPosition(pixels, parts[1].ifBlank { null }, parts[2].toIntOrNull(),
            parts[3].toIntOrNull()?.coerceAtLeast(0) ?: 0, parts[4].toDoubleOrNull()?.takeIf(Double::isFinite) ?: 0.0)
    }

    fun remember(destination: GuideDestination, workspace: KnowledgeLayout, position: ReadingPosition, comparison: Boolean = false) {
        if (!position.pixels.isFinite() || position.pixels < 0 || readingPosition(destination, workspace, comparison) == position) return
        val key = readingKey(destination, workspace, comparison)
        val offsets = Config.knowledgeReadingOffsets().filterNot { it.startsWith(key) }
        val mark = position.block?.takeUnless { '|' in it }?.let {
            "|${it}|${position.textHash ?: ""}|${position.character}|${position.displacement}"
        }.orEmpty()
        Config.knowledgeReadingOffsets((listOf(key + position.pixels + mark) + offsets).take(128))
    }

    fun text(key: String, vararg args: Any) = Component.translatable("gt_shanhai.ukn.$key", *args)
}
