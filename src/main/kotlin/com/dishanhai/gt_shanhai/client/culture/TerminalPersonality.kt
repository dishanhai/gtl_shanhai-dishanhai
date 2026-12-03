package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Event
import com.dishanhai.gt_shanhai.common.easteregg.EasterEggEventDispatcher
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import net.minecraft.network.chat.Component

/** Adapts terminal input and preserves the existing visual feedback. */
class TerminalPersonality {
    private var lastPress = Long.MIN_VALUE
    private var hoveredAt = -1L
    private var hoverHint: Component? = null
    private var hintUntil = 0L
    private var hint: Component? = null
    private var clicks = 0
    private var disabledTarget: String? = null
    private var disabledPress = -1L
    private var disabledCount = 0
    private val events = EasterEggEventDispatcher()
    private val openingClicks = SkeletonOpeningClicks()
    private val opening by lazy(SkeletonOpeningScript::compiled)

    internal fun event(event: Event, now: Long, target: String = ""): String? =
        EasterEggClient.dispatch(event, target, now = now, dispatcher = events)?.cue

    internal fun resetObservations() = events.clearProgress()

    fun press(now: Long) { emblem(now) }

    internal fun emblem(now: Long): String? {
        val options = CultureDisplayConfig.get()
        if (!options.interactions() || !options.humor()) return null
        val script = opening
        if (script != null && StarHarvesterOpening.enabled() && openingClicks.press(now, StarHarvesterOpening.mousePress, script) &&
            EasterEggClient.dispatch(Event.OPENING_EMBLEM, now = now, dispatcher = events)?.opening == true) {
            StarHarvesterOpening.fromLogo()
            return null
        }
        if (lastPress >= 0 && now - lastPress < 100) return null
        if (lastPress < 0 || now - lastPress > 4500) clicks = 0
        lastPress = now
        EasterEggClient.dispatch(Event.EMBLEM_HINT, number = (++clicks).toLong(), now = now, dispatcher = events)?.hint?.let {
            hint = it
            hintUntil = now + 4000
        }
        return event(Event.EMBLEM, now)
    }

    fun disabled(id: String, now: Long) {
        if (!CultureDisplayConfig.get().interactions()) return
        if (id != disabledTarget || now - disabledPress > 4500) {
            disabledCount = 0
            disabledTarget = id
        }
        if (now - disabledPress < 180 && disabledCount > 0) return
        disabledPress = now
        event(Event.DISABLED, now, id)
        EasterEggClient.dispatch(Event.DISABLED_REPEAT, id, (++disabledCount).toLong(), now, events)
    }

    fun hover(inside: Boolean, now: Long): Component? {
        val options = CultureDisplayConfig.get()
        if (!options.interactions() || !options.humor()) return null
        if (!inside) {
            hoveredAt = -1
            hoverHint = null
            return null
        }
        if (now < hintUntil) return hint
        if (hoveredAt < 0) hoveredAt = now
        if (hoverHint == null)
            hoverHint = EasterEggClient.dispatch(Event.HOVER, number = now - hoveredAt, now = now, dispatcher = events)?.hint
        return hoverHint
    }

    companion object {
        private var lastClose = -1L
        private var closes = 0

        @JvmStatic fun closed(now: Long) {
            val options = CultureDisplayConfig.get()
            if (!options.interactions() || !options.humor()) return
            if (lastClose < 0 || now - lastClose > 18000) closes = 0
            lastClose = now
            EasterEggClient.dispatch(Event.TERMINAL_CLOSE, number = (++closes).toLong(), now = now)
        }

        internal fun reset() {
            lastClose = -1
            closes = 0
        }
    }
}
