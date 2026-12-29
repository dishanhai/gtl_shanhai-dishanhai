package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.client.gui.millennium.millenniumWorkLabel as ui
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.Snapshot
import com.dishanhai.gt_shanhai.common.machine.millennium.PulseLedger
import com.dishanhai.gt_shanhai.common.machine.millennium.PulseMining
import net.minecraft.Util
import net.minecraft.network.chat.Component
import java.math.BigInteger
import java.util.Locale

internal fun pulseText(key: String, vararg args: Any) =
    Component.translatable("gt_shanhai.millennium.ui.pulse." + key, *args)

internal class MiningEntry(
    val key: String, val name: Component, val value: Component,
    val extra: List<Component> = emptyList(), val action: Pair<Component, () -> Unit>? = null,
    val denied: Component? = null, val disabledLabel: Component? = null,
    val miningOrder: MiningOrder? = null, val fill: Float? = null, val warn: Boolean = false,
)

/** Both sheets use one menu snapshot. No rates, payment or purchases are advanced by rendering. */
internal class MillenniumMiningPage(
    private val sample: Snapshot, private val plan: MillenniumMiningPlan, private val busy: Boolean,
    private val now: Long = Util.getMillis(),
    private val submit: (MiningOrder, Boolean) -> Unit,
) {
    private val tag = sample.mining()
    private val owner = sample.research().access() == "write"
    private val edit = sample.canControl() && owner
    private val status = tag.getString("Status")
    private val revision = tag.getLong("Revision")
    private val balance = if (owner) tag.getString("Balance").toBigIntegerOrNull() else null
    val purse = balance?.let { coins("%,d".format(Locale.ROOT, it)) } ?: ui("unknown")
    private val hashes = tag.getInt("Hashes")
    private val boards = tag.getInt("Boards")
    private val slots = tag.getInt("Slots")
    private val maxTier = tag.getInt("MaxTier").coerceIn(0, 2)
    private val lock = if (slots <= 0) pulseText("requires", techName("c1")) else null
    private val limit = tag.getLong("Limit")
    private val charts = tag.getInt("Charts")
    private val paid = tag.getInt("Projections")
    private val collected = pulseText("count", charts.countOneBits(), PulseLedger.CHARTS)
    private val goal = pulseText("collect", PulseMining.THRESHOLD * 100 / PulseMining.HASHES)

    init { plan.update(tag, edit, sample.tick(), now) }

    private fun pair(a: Component, b: Component) = ui("pair", a, b)
    private fun coins(value: String) = pulseText("coins", value)
    private fun price(product: Int) = coins(grouped(PulseLedger.price(product).toLong()))
    private fun state(on: Boolean) = pulseText(if (on) "on" else "off")
    private fun source(index: Int) = pulseText(if (index in 0..2) "source.$index" else "empty")
    private fun chart(index: Int) = pulseText("chart", (index + 1).toString().padStart(2, '0'))
    private fun tier(index: Int) = pulseText("tier.$index")
    private fun strategy(index: Int) = pulseText("strategy.$index")
    private fun costs(index: Int) = pulseText("costs", PulseMining.rate(index),
        grouped(PulseMining.cwuPerHash(index).toLong()), grouped(PulseMining.euPerHash(index).toLong()))
    private fun receipt() = pulseText("receipt." + plan.feedback)

    fun heading(atlas: Boolean): Component = when {
        plan.review != null -> pulseText("review")
        plan.showFeedback(now) -> receipt()
        !owner -> ui("readonly")
        status.isBlank() -> ui("unknown")
        !atlas -> pulseText("heading", pulseText("status.$status"), pulseText("rate", hashes))
        balance == null -> ui("readonly")
        else -> pulseText("holdings", purse, collected)
    }

    private fun command(key: String, name: Component, value: Component, details: List<Component>,
                        action: String, target: Int, label: Component, blocked: Component? = null,
                        warn: Boolean = false, selected: Boolean = false): MiningEntry {
        val order = MiningOrder("pulse.$key", action, target, revision)
        val confirming = plan.review == order
        val denied = when {
            !edit -> ui("readonly")
            busy || plan.pending -> ui("pending")
            plan.review != null && !confirming -> pulseText("review")
            !order.current(tag) -> ui("unavailable")
            else -> blocked
        }
        val click = if (confirming) techText("confirm") else label
        val lines = buildList {
            if (confirming) add(if (order.purchase) pulseText("confirm_cost", value) else pulseText("confirm_start"))
            if (plan.showFeedback(now) && plan.submitted?.key == order.key)
                add(receipt())
            addAll(details)
        }
        return MiningEntry(order.key, name, value, lines,
            if (denied == null && !selected) click to { submit(order, confirming) } else null,
            warn = warn || confirming, denied = denied, disabledLabel = click, miningOrder = order)
    }

    /** A segment selects an absolute target. Never advance from a possibly stale display value. */
    fun choice(tier: Boolean, index: Int): MiningEntry {
        require(index in 0..2)
        val key = if (tier) "tier" else "strategy"
        val title = if (tier) this.tier(index) else strategy(index)
        val detail = if (tier) costs(index) else pulseText("rule.$index")
        val selected = tag.getInt(if (tier) "Tier" else "Strategy") == index
        val blocked = lock ?: if (tier && index > maxTier)
            pulseText("requires", techName(if (index == 1) "c4" else "c6")) else null
        return command("$key:$index", title, title, listOf(detail), key, index,
            if (selected) title else pulseText("switch", title), blocked, selected = selected)
    }

    fun rows(atlas: Boolean): List<MiningEntry> {
        if (!owner) return listOf(MiningEntry("pulse.private", ui(if (atlas) "charts" else "mining"),
            ui("readonly"), listOf(pulseText("private"))))
        if (status.isBlank() || atlas && balance == null) return listOf(MiningEntry("pulse.empty", ui("mining"), ui("unknown")))
        return if (atlas) collection() else mine()
    }

    private fun mine() = buildList {
        val enabled = tag.getBoolean("Enabled")
        val rate = pulseText("rate", hashes)
        val reading = pulseText("status.$status")
        val setup = listOf(pulseText("setup"), pulseText("install"), pulseText("priority"))
        val work = quantity(tag.getLong("Cwu"), "cwu")
        val power = quantity(tag.getLong("Eu"), "eut")
        val cell = tag.getInt("Cell")
        val progress = tag.getInt("Progress")
        val cursor = pulseText("cell", cell, PulseMining.CELLS)
        val meter = pulseText("meter", grouped(progress.toLong()), grouped(PulseMining.HASHES.toLong()))
        val running = if (enabled) "pause" else "review_start"
        add(command("enable", pair(pulseText("mining"), state(enabled)), reading, listOf(
            pair(pulseText("hashes"), rate), pair(pulseText("cap"), quantity(limit, "eut")),
            pair(pulseText("boards"), pulseText("count", boards, slots))
        ) + setup, "enable", if (enabled) 0 else 1, pulseText(running), if (!enabled) lock else null,
            status != "off" && status != "running"))
        val strategy = tag.getInt("Strategy")
        add(MiningEntry("pulse.strategy", pulseText("strategy"), strategy(strategy),
            listOf(pulseText("rule.$strategy"))))
        val tier = tag.getInt("Tier")
        add(MiningEntry("pulse.tier", pulseText("tier"), tier(tier), buildList {
            add(costs(tier))
            if (lock != null) add(lock)
            else if (maxTier < 2) add(pulseText("requires_next", techName(if (maxTier == 0) "c4" else "c6")))
        }))
        val stored = pair(ui("buffer"), quantity(tag.getLong("Stored"), "eu"))
        for (raise in listOf(false, true)) {
            val cap = miningLimit(limit, raise)
            val caption = pulseText(if (raise) "raise" else "lower")
            val adjusted = quantity(cap.toLong(), "eut")
            add(command(if (raise) "up" else "down", caption, adjusted,
                listOf(pair(pulseText("cap"), quantity(limit, "eut")), pair(pulseText("draw"), power),
                    stored, pulseText("power_note")), "limit", cap, caption,
                if (cap.toLong() == limit) pulseText("boundary") else lock))
        }
        add(MiningEntry("pulse.boards", pulseText("boards"), pulseText("count", boards, slots),
            listOf(pulseText("hatches", tag.getInt("Hatches")), costs(tier)) + setup))
        add(MiningEntry("pulse.rate", pulseText("hashes"), rate, listOf(costs(tier), pulseText("rate_note"))))
        add(MiningEntry("pulse.compute", pulseText("spend"), work, listOf(pulseText("priority"), costs(tier))))
        add(MiningEntry("pulse.power", pulseText("draw"), power,
            listOf(pair(pulseText("cap"), quantity(limit, "eut")), stored, pulseText("power_note"))))
        add(MiningEntry("pulse.block", cursor, meter, listOf(pulseText("settle"), pulseText("bonus",
            tag.getInt("Bonus"), tag.getInt("Carry"))), fill = progress.toFloat() / PulseMining.HASHES))
        for (i in 0..2) {
            val amount = tag.getInt("Enhanced$i")
            val color = source(tag.getInt("Source$i"))
            add(MiningEntry("pulse.$i", pulseText("pulse.$i"), pulseText("capture", amount * 100 / PulseMining.HASHES, color),
                listOf(pulseText("rule_pulse.$i"), pulseText("meter", grouped(amount.toLong()), grouped(PulseMining.HASHES.toLong())),
                    goal, pulseText("colors")), fill = amount.toFloat() / PulseMining.HASHES))
        }
        add(MiningEntry("pulse.blocks", pulseText("blocks"), Component.literal(grouped(tag.getLong("Blocks"))),
            listOf(pulseText("settle"), pulseText("bonus", tag.getInt("Bonus"), tag.getInt("Carry")))))
        if (balance != null) {
            val last = tag.getInt("LastChart")
            add(MiningEntry("pulse.paid", pulseText("last"),
                if (tag.getInt("LastCoins") > 0) coins(tag.getInt("LastCoins").toString()) else pulseText("empty"),
                listOfNotNull(if (last in 0 until PulseLedger.CHARTS) chart(last) else null,
                    pair(pulseText("balance"), purse), pulseText("settle"))))
        }
    }

    private fun purchase(key: String, name: Component, product: Int, details: List<Component>,
                         action: String, index: Int = 0, gate: Component? = null): MiningEntry {
        val cost = price(product)
        val denied = gate ?: if (requireNotNull(balance) < BigInteger.valueOf(PulseLedger.price(product).toLong()))
            pulseText("receipt.funds") else null
        return command(key, name, cost, listOf(pair(pulseText("balance"), purse)) + details + pulseText("purchase_note"),
            action, index, pulseText("review_buy", cost), denied)
    }

    private fun toggle(key: String, name: Component, active: Boolean, details: List<Component>, gate: Component? = null) =
        command(key, name, state(active), details, key, if (active) 0 else 1, pulseText(if (active) "hide" else "show"), gate)

    private fun collection() = buildList {
        add(MiningEntry("pulse.account", pulseText("balance"), purse, listOf(
            pair(ui("charts"), collected), pulseText("acquired", paid.countOneBits()),
            goal, pulseText("colors"), pulseText("private"))))
        val batches = tag.getInt("AutoBatches")
        val tuningEnabled = tag.getBoolean("Auto")
        val tuningLock = if (sample.research().current().has("x")) null else pulseText("requires", techName("x"))
        val tune = pulseText("auto")
        val auto = listOf(pulseText("remaining", batches), pulseText("auto_note", PulseLedger.AUTO_BATCHES), pulseText("auto_cost"))
        if (tuningEnabled || batches > 0) {
            add(toggle("auto", tune, tuningEnabled, auto, if (tuningEnabled) null else tuningLock))
        } else add(purchase("auto", tune, PulseLedger.AUTO, auto, "buyAuto", gate = tuningLock))
        fun effect(key: String, product: Int, flag: String, active: String, buy: String, gate: Component? = null) {
            val title = pulseText(key)
            val detail = listOf(pulseText("about.$key"))
            if (tag.getBoolean(flag)) add(toggle(key, title, tag.getBoolean(active), detail))
            else add(purchase(key, title, product, detail, buy, gate = gate))
        }
        effect("ring", PulseLedger.SPECTRUM, "Spectrum", "RingOn", "buyRing")
        effect("core", PulseLedger.CORE, "Core", "CoreOn", "buyCore")
        effect("rotate", PulseLedger.GALLERY, "Gallery", "Rotate", "buyGallery",
            if (paid.countOneBits() < 2) pulseText("need_pair") else null)
        val projection = tag.getInt("Projection")
        val ids = (0 until PulseLedger.CHARTS).sortedByDescending { charts and (1 shl it) != 0 }
        for (i in ids) {
            val key = "chart:$i"
            val title = chart(i)
            val tones = miningColors(i).map(::source)
            val sequence = pulseText("sequence", tones[0], tones[1], tones[2])
            val detail = listOf(sequence, pulseText("about.chart"), pulseText("colors"))
            if (charts and (1 shl i) == 0) {
                add(MiningEntry("pulse.$key", title, pulseText("missing"), listOf(sequence, goal, pulseText("colors"))))
            } else if (paid and (1 shl i) == 0) {
                add(purchase(key, title, PulseLedger.PROJECTION, detail, "buyChart", i))
            } else {
                val active = i == projection && !tag.getBoolean("Rotate")
                add(command(key, title, pulseText(if (active) "projected" else "owned"), detail,
                    "project", if (active) -1 else i, pulseText(if (active) "hide" else "project")))
            }
        }
    }
}
