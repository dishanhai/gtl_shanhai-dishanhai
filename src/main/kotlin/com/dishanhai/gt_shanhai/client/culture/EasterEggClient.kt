package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggBinary
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.*
import com.dishanhai.gt_shanhai.common.easteregg.*
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraftforge.fml.loading.FMLEnvironment
import java.util.HexFormat
import java.util.WeakHashMap

internal object EasterEggClient {
    class Result {
        var cue: String? = null
        var hint: Component? = null
        var opening = false
    }

    private val general = EasterEggEventDispatcher()
    private val screenDispatchers = WeakHashMap<Screen, EasterEggEventDispatcher>()
    private val session = EasterEggSession()
    private val hex = HexFormat.of()
    private val debug = !FMLEnvironment.production && java.lang.Boolean.getBoolean("gt_shanhai.eecc.dev")
    private val forced = if (debug) System.getProperty("gt_shanhai.terminal.forceObservation")
        ?.let { stableId("gt_shanhai:terminal/$it") } else null

    fun reset() {
        general.reset()
        screenDispatchers.clear()
        session.clear()
    }

    fun tick() = session.tick(Util.getMillis())

    fun key(id: Long) = "eecc." + hex.toHexDigits(id)

    fun component(key: String, vararg args: Any): MutableComponent {
        val hidden = key.startsWith("eecc.")
        val id = if (hidden) key.substring(5).toULongOrNull(16)?.toLong() ?: return Component.empty()
        else EasterEggManager.parameter(key)
        val selected = Minecraft.getInstance().languageManager.selected
        val locale = if (selected == "zh_hk") "zh_tw" else selected
        val fallback = EasterEggManager.text(id, locale)
        return if (fallback != null) Component.translatableWithFallback(key, fallback, *args)
        else if (hidden) Component.empty() else Component.translatable(key, *args)
    }

    fun dispatch(event: Event, target: String = "", number: Long = 0, now: Long = Util.getMillis(),
                 dispatcher: EasterEggEventDispatcher? = null): Result? {
        if (EasterEggManager.snapshot?.index()?.containsKey(event) != true) return null
        val context = dispatcher ?: Minecraft.getInstance().screen?.let {
            screenDispatchers.getOrPut(it, ::EasterEggEventDispatcher)
        } ?: general
        return dispatch(event, EasterEggManager.parameter(target), number, now, context)
    }

    private fun dispatch(event: Event, target: Long, number: Long, now: Long,
                         dispatcher: EasterEggEventDispatcher): Result? {
        val data = EasterEggManager.snapshot ?: return null
        if (!data.index().containsKey(event)) return null
        val rule = dispatcher.dispatch(data, event, target, number, now, session, CultureClient.discoveryStore,
            server = false, forced = forced, allowed = ::allowed) ?: return null
        val result = Result()
        val client = Minecraft.getInstance()
        val parent: Screen? = client.screen
        val connection = client.connection
        val scheduledAt = Util.getMillis()
        var completed = false
        EasterEggActionExecutor.execute(rule, scheduledAt, session, valid = {
            EasterEggManager.snapshot === data && client.connection === connection &&
                (rule.scope() != Scope.SCREEN || client.screen === parent) && allowed(rule)
        }, complete = { elapsed ->
            completed = true
            val completedAt = now + elapsed
            if (dispatcher.commit(rule, completedAt, session, CultureClient.discoveryStore) &&
                data.index().containsKey(Event.DISCOVERY)) {
                session.discovery { dispatch(Event.DISCOVERY, rule.id(), 0, completedAt, dispatcher) }
            }
        }) { action, elapsed -> perform(data, rule, action, now + elapsed, result) }
        return result.takeIf { completed || it.hint != null || it.cue != null || it.opening }
    }

    private fun allowed(rule: Entry): Boolean {
        val account = CultureClient.hasAccount()
        if (!account && (rule.scope() == Scope.PLAYER || rule.scope() == Scope.LOCAL)) return false
        val config = CultureDisplayConfig.get()
        return when (rule.gate()) {
            Gate.NONE -> true
            Gate.CARE -> config.care()
            Gate.RARE -> config.humor() && config.rareInteractions()
            Gate.INTERACTION -> config.humor() && config.interactions()
            Gate.OPENING -> StarHarvesterOpening.enabled()
            Gate.INTERACTIONS_ONLY -> config.interactions()
        } && (account || rule.actions().none { it.effect() == Effect.RESPONSE })
    }

    private fun perform(data: EasterEggBinary.Snapshot, rule: Entry, action: Action, now: Long, result: Result): Boolean {
        when (action.effect()) {
            Effect.RESPONSE, Effect.LOCAL_RESPONSE -> return CultureClient.eggResponse(data, rule, action, now)
            Effect.NOTE -> CultureClient.localNote(key(action.value()), HexFormat.of().toHexDigits(rule.id()),
                if (rule.category() == Category.TERMINAL) "terminal_interaction" else "terminal_observation")
            Effect.CUE -> result.cue = when (action.value()) {
                1L -> "stellar"
                2L -> "rings"
                3L -> "emblem"
                else -> null
            }
            Effect.HINT -> result.hint = component(key(action.value()))
            Effect.PERSONNEL_SOUND -> com.dishanhai.gt_shanhai.client.personnel.PersonnelClient.playEasterEggCue()
            Effect.OPENING -> result.opening = true
            Effect.SERVER_MESSAGE -> return false
        }
        return true
    }
}
