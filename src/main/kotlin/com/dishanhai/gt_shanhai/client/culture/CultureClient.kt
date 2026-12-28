package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggBinary
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.*
import com.dishanhai.gt_shanhai.common.easteregg.EasterEggDiscoveryStore
import com.dishanhai.gt_shanhai.common.easteregg.EasterEggManager
import java.util.HexFormat
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap
import java.util.concurrent.ThreadLocalRandom
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.personnel.PersonnelClient
import com.dishanhai.gt_shanhai.client.personnel.PersonnelScreen
import com.dishanhai.gt_shanhai.common.culture.CultureNetwork
import com.dishanhai.gt_shanhai.common.culture.CultureNotice
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.NexusVisits
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import com.dishanhai.gt_shanhai.network.PersonnelNetwork
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.ClientPlayerNetworkEvent
import net.minecraftforge.client.event.InputEvent
import net.minecraftforge.client.event.RenderGuiEvent
import net.minecraftforge.client.event.ScreenEvent
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.fml.common.Mod
import org.lwjgl.glfw.GLFW

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
object CultureClient {
    private const val MAX_PENDING = 8
    private const val ACTIVE_REST_TICKS = 20 * 60 * 60
    private val records = linkedMapOf<ResourceLocation, CultureNotice>()
    private val queue = ArrayDeque<CultureNotice>()
    private val archives = hashSetOf<ResourceLocation>()
    private val achievements = hashSetOf<ResourceLocation>()
    private val localArchives = hashSetOf<ResourceLocation>()
    private val localAchievements = hashSetOf<ResourceLocation>()
    private val eggDiscoveries = Long2IntOpenHashMap()
    internal val discoveryStore = object : EasterEggDiscoveryStore {
        override fun count(scope: Scope, id: Long) = eggDiscoveries.get(id)
        override fun record(scope: Scope, id: Long, count: Int) {
            if (activeAccount == null) return
            eggDiscoveries.put(id, count)
            val prefix = "eecc|${HexFormat.of().toHexDigits(id)}|"
            val accountPrefix = "$activeAccount|$prefix"
            val config = CultureDisplayConfig.get()
            config.setClientRecords(config.clientRecords().filterNot { it.startsWith(accountPrefix) } + "$accountPrefix$count")
            revision++
        }
    }
    private var terminalNoticeAt = 0L
    private var clock = 0L
    private var next = 0L
    private var input = -1200L
    private val held = hashMapOf<Int, Long>()
    private var activeTicks = 0
    private var restShown = false
    private var shown: CultureToast? = null
    private var fullscreenCue: Pair<CultureNotice, Long>? = null
    private var welcomed = false
    private var activeAccount: String? = null
    private var firstVisit = false
    private val unreadAnnouncements = mutableSetOf<ResourceLocation>()
    internal var revision = 0L
        private set

    internal fun text(key: String, vararg arguments: Any): Component =
        Component.translatable("gt_shanhai.culture.ui.$key", *arguments)

    @JvmStatic
    fun receive(notices: List<CultureNotice>, snapshot: Boolean, unlockedArchives: Set<ResourceLocation>,
                unlockedAchievements: Set<ResourceLocation>) {
        if (snapshot) {
            records.clear()
            archives.clear()
            achievements.clear()
        }
        archives += unlockedArchives
        achievements += unlockedAchievements
        notices.forEach { notice ->
            val previous = records[notice.id()]
            if (!notice.preview() && (previous == null || notice.lastTick() >= previous.lastTick())) {
                records[notice.id()] = notice
                if (!snapshot && notice.category() == "announcement" &&
                    (previous == null || notice.lastTick() > previous.lastTick()))
                    unreadAnnouncements += notice.id()
            }
            if (!snapshot) enqueue(notice)
        }
        revision++
    }

    internal fun hasVisibleNotice(): Boolean = shown?.let { !it.finished && visible(it.notice) } == true

    private fun visible(notice: CultureNotice): Boolean {
        val options = CultureDisplayConfig.get()
        if (notice.preview()) return true
        if (notice.type() == "archive_only") return false
        return notice.rarityRank() >= options.minimumRarity() && when (notice.category()) {
            "care", "humanistic", "employee_care" -> options.care()
            "terminal_rare" -> options.humor() && options.rareInteractions()
            "terminal_observation" -> options.humor() && options.interactions()
            "announcement" -> options.announcements()
            else -> options.humor()
        }
    }

    private fun enqueue(notice: CultureNotice) {
        if (!visible(notice) || queue.any { it.id() == notice.id() } ||
            shown?.let { !it.finished && it.notice.id() == notice.id() } == true) return
        if (queue.size == MAX_PENDING) {
            val minimum = queue.minBy(CultureNotice::rarityRank)
            if (minimum.rarityRank() > notice.rarityRank()) return
            queue.remove(minimum)
        }
        queue.addLast(notice)
    }

    internal fun history() = records.values.sortedByDescending(CultureNotice::lastTick)
    internal fun unreadAnnouncements() = unreadAnnouncements.size
    internal fun readAnnouncements() = unreadAnnouncements.clear()
    internal fun hasArchive(id: ResourceLocation) = id in archives || id in localArchives
    internal fun hasAchievement(id: ResourceLocation) = id in achievements || id in localAchievements

    @JvmStatic fun open() {
        val client = Minecraft.getInstance()
        if (client.player != null) CultureNetwork.requestSnapshot()
        KnowledgeScreens.open(client, CultureScreen())
    }

    @JvmStatic fun localInteraction(trigger: String) {
        val event = if (trigger.startsWith("handbook/")) Event.KNOWLEDGE else Event.LOCAL_INTERACTION
        EasterEggClient.dispatch(event, trigger)
    }

    internal fun hasAccount() = activeAccount != null

    internal fun unlockedDefinitions(section: String): List<CultureCatalog.Entry> {
        val data = EasterEggManager.snapshot ?: return emptyList()
        return when (section) {
            "archives" -> archives + localArchives
            "achievements" -> localAchievements
            else -> return emptyList()
        }.mapNotNull { definition(data, it) }.sortedBy { it.id }
    }

    private fun definition(data: EasterEggBinary.Snapshot, id: ResourceLocation): CultureCatalog.Entry? {
        val entry = data.catalog().definitions()[EasterEggManager.parameter(id.toString())] ?: return null
        return CultureCatalog.Entry(id, EasterEggClient.key(entry.title()), EasterEggClient.key(entry.content()),
            string(data, entry.department()), string(data, entry.category()), string(data, entry.icon()),
            string(data, entry.signature()), null)
    }

    private fun string(data: EasterEggBinary.Snapshot, index: Int): String =
        if (index < 0) "" else EasterEggManager.string(data, index).orEmpty()

    private fun reference(data: EasterEggBinary.Snapshot, index: Int): ResourceLocation? =
        if (index < 0) null else ResourceLocation.tryParse(string(data, index))?.takeIf(::localId)

    internal fun eggResponse(data: EasterEggBinary.Snapshot, rule: Entry, action: Action, now: Long): Boolean {
        val terminal = action.effect() == Effect.RESPONSE
        if (terminal && now < terminalNoticeAt) return false
        val pool = data.catalog().responses()[action.value()].orEmpty()
        val messages = pool.filter { it.content() != 0L }
        val random = ThreadLocalRandom.current()
        val chosen = if (terminal) {
            val fresh = messages.filter { reference(data, it.archive())?.let { id -> id !in localArchives } == true }
            val candidates = fresh.ifEmpty { messages }
            if (candidates.isEmpty()) return false
            var roll = random.nextInt(candidates.sumOf { it.weight() })
            candidates.first { roll -= it.weight(); roll < 0 }
        } else messages.randomOrNull()
        val archive = (if (terminal) chosen?.let { reference(data, it.archive()) }
            else pool.firstNotNullOfOrNull { reference(data, it.archive()) })?.takeIf(localArchives::add)
        val achievement = (if (terminal) chosen?.let { reference(data, it.achievement()) }
            else pool.firstNotNullOfOrNull { reference(data, it.achievement()) })?.takeIf(localAchievements::add)
        if (archive != null || achievement != null) {
            remember(buildList {
                archive?.let { add("archive|$it") }
                achievement?.let { add("achievement|$it") }
            })
            revision++
        }
        val noticeId = ResourceLocation(GTDishanhaiMod.MOD_ID, "culture/local/" + HexFormat.of().toHexDigits(rule.id()))
        val discovered = archive ?: achievement
        if (!terminal && discovered == null) {
            chosen?.let { localNote(EasterEggClient.key(it.content()), noticeId.path.substringAfterLast('/'), "terminal_interaction") }
            return true
        }
        val definition = if (terminal) null else discovered?.let { definition(data, it) }
        val title = chosen?.title()?.takeIf { it != 0L }?.let(EasterEggClient::key) ?: definition?.title
            ?: "gt_shanhai.culture.ui.notification"
        val content = chosen?.content()?.takeIf { it != 0L }?.let(EasterEggClient::key) ?: definition?.content
        if (content.isNullOrBlank()) return !terminal
        val care = rule.gate() == Gate.CARE
        val rare = rule.gate() == Gate.RARE || !terminal
        if (terminal) terminalNoticeAt = now + 4_000
        enqueue(CultureNotice(if (terminal) noticeId else discovered ?: noticeId,
            if (care) "employee_care" else if (!terminal) "terminal_interaction" else if (rare) "terminal_rare" else "terminal_observation",
            chosen?.let { string(data, it.department()) }?.takeIf(String::isNotBlank) ?: definition?.department.orEmpty(),
            if (rare) "rare" else "daily", if (rare) 2 else 0, "terminal_notification", title, content, definition?.icon.orEmpty(),
            if (!terminal || rule.actions().any { it.effect() == Effect.CUE }) "orbit" else "",
            if (care) "care" else if (terminal && rare) "rare" else "interaction",
            110, true, 1, clock, clock, false))
        return true
    }

    private fun localId(id: ResourceLocation) = id.namespace == GTDishanhaiMod.MOD_ID && id.path.startsWith("culture/local/")

    internal fun dismiss() {
        shown?.takeIf { it.notice.dismissible() }?.dismissed = true
        fullscreenCue = null
    }

    internal fun play(notice: CultureNotice) {
        val options = CultureDisplayConfig.get()
        if (!options.sounds() || options.volume() <= 0) return
        val variant = when (notice.sound()) {
            "daily", "interaction", "rare", "archive", "department", "imagination", "care" -> notice.sound()
            else -> when {
                notice.category() in setOf("care", "humanistic", "employee_care") -> "care"
                notice.category() == "announcement" -> "department"
                notice.rarityRank() >= 5 -> "imagination"
                notice.rarityRank() >= 2 -> "rare"
                else -> "daily"
            }
        }
        val event = SoundEvent.createVariableRangeEvent(ResourceLocation(GTDishanhaiMod.MOD_ID, "culture.$variant"))
        Minecraft.getInstance().soundManager.play(SimpleSoundInstance.forUI(event, 1f, options.volume()))
    }

    @JvmStatic @SubscribeEvent
    fun tick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val client = Minecraft.getInstance()
        if (client.player == null || client.isPaused) return
        EasterEggClient.tick()
        clock++
        val stellar = com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay.workbench(client.screen)
        val reserveTerminal = (com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumTerminal.active(client.screen) || com.dishanhai.gt_shanhai.client.gui.asteria.AsteriaTerminal.active(client.screen)) ||
            (client.screen as? PersonnelScreen)?.reservesCultureToastArea() == true ||
            (stellar != null && !stellar.mayShowCultureNotice())
        shown?.pause(reserveTerminal)
        if (!welcomed && firstVisit && clock == 40L) {
            welcomed = true
            if (client.connection?.connection?.let(PersonnelNetwork::supported) != true) {
                CultureCatalog.loadingKey("first_join")?.let { localNote(it, "first_join", "announcement") }
            }
        }
        if (!restShown && CultureDisplayConfig.get().care() && clock - input < 1200 && ++activeTicks == ACTIVE_REST_TICKS) {
            restShown = true
            val key = if (PersonnelClient.snapshot?.getString("employeeId").isNullOrEmpty())
                CultureCatalog.current.sections["care"].orEmpty()
                .filter { it.category == "rest" && it.requiresArchive == null }.randomOrNull()?.content
                ?: "gt_shanhai.culture.ui.session_rest" else "gt_shanhai.personnel.care.rest"
            localNote(key, "rest", "care")
        }
        if (NewYearClient.tick(client, shown?.finished != false && !reserveTerminal)) return
        if (reserveTerminal || clock < next || shown?.finished == false ||
            client.overlay != null || client.options.hideGui || queue.isEmpty() ||
            client.screen is SkeletonOpeningScreen) return
        val notice = queue.removeFirst()
        if (!visible(notice)) return
        if (notice.type() == "chat" && !notice.preview()) {
            client.gui.chat.addMessage(EasterEggClient.component(notice.title()).append(" · ")
                .append(EasterEggClient.component(notice.content())))
        } else {
            shown = CultureToast(notice)
        }
        if (notice.type() == "fullscreen" && CultureDisplayConfig.get().fullscreen() && !CultureArt.reduced() &&
            client.screen == null) fullscreenCue = notice to D.now()
        next = clock + maxOf(CultureDisplayConfig.get().intervalTicks(), notice.durationTicks())
        play(notice)
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST)
    fun renderScreen(event: ScreenEvent.Render.Post) {
        val client = Minecraft.getInstance()
        if (client.player != null && client.screen === event.screen && client.overlay == null && !client.options.hideGui &&
            event.screen !is SkeletonOpeningScreen &&
            !(com.dishanhai.gt_shanhai.client.gui.millennium.MillenniumTerminal.active(event.screen) || com.dishanhai.gt_shanhai.client.gui.asteria.AsteriaTerminal.active(event.screen)) &&
            (event.screen as? PersonnelScreen)?.reservesCultureToastArea() != true) {
            renderToast(event.guiGraphics, worldHud = false)
        }
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST)
    fun renderHud(event: RenderGuiEvent.Post) {
        val client = Minecraft.getInstance()
        if (client.screen == null && client.overlay == null && !client.options.hideGui) {
            val g = event.guiGraphics
            renderCue(g)
            renderToast(g, worldHud = true)
            NewYearClient.render(g)
        } else {
            fullscreenCue = null
        }
    }

    private fun renderToast(g: GuiGraphics, worldHud: Boolean) {
        val toast = shown?.takeIf { !it.finished && visible(it.notice) } ?: return
        g.flush()
        g.pose().pushPose()
        try {
            // Keep notices readable over chat and inventory tooltips. Native toasts use z=800.
            g.pose().translate(0f, 0f, 600f)
            val stellar = if (worldHud) null else com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay.workbench(Minecraft.getInstance().screen)
            if (stellar == null) toast.render(g, worldHud)
            else stellar.cultureNoticeArea?.let { area ->
                toast.render(g, false, CultureToast.Layout(area.x, area.y, area.width,
                    ((area.height - 32) / Minecraft.getInstance().font.lineHeight).coerceAtLeast(1), 32, 0))
            }
            g.flush()
        } finally {
            g.pose().popPose()
        }
    }

    private fun renderCue(g: GuiGraphics) {
        val (notice, started) = fullscreenCue ?: return
        val elapsed = D.now() - started
        if (elapsed >= 2100 || CultureArt.reduced() || !CultureDisplayConfig.get().fullscreen()) {
            fullscreenCue = null
            return
        }
        val width = g.guiWidth()
        val height = g.guiHeight()
        val light = (minOf(elapsed / 280f, (2100 - elapsed) / 480f)).coerceIn(0f, 1f)
        val ink = D.alpha(D.VIOLET, light * .42f)
        g.fillGradient(0, 0, width, height / 6, D.alpha(D.VIOLET, light * .13f), 0)
        g.fillGradient(0, height * 5 / 6, width, height, 0, D.alpha(D.VIOLET, light * .19f))
        g.fill(0, 0, width, 1, ink)
        g.fill(0, height - 1, width, height, ink)
        val side = (minOf(width, height) / 4).coerceIn(24, 96)
        CultureArt.draw(g, 10, height - side - 13, side, elapsed / 1000.0, notice.icon(), "imagination")
    }

    internal fun localNote(key: String, id: String, category: String) {
        enqueue(CultureNotice(ResourceLocation(GTDishanhaiMod.MOD_ID, "culture/local/$id"), category, "", "daily", 0,
            "terminal_notification", "gt_shanhai.culture.ui.notification", key, "", "", "", 120, true,
            1, clock, clock, false))
    }

    @JvmStatic @SubscribeEvent
    fun key(event: InputEvent.Key) {
        if (event.action != GLFW.GLFW_PRESS) return
        if (event.key == GLFW.GLFW_KEY_BACKSPACE && Minecraft.getInstance().screen == null) NewYearClient.dismiss()
        input = clock
        if (Minecraft.getInstance().screen == null) EasterEggClient.dispatch(Event.KEY, event.key.toString())
    }

    @JvmStatic @SubscribeEvent
    fun screenKey(event: ScreenEvent.KeyPressed.Post) {
        EasterEggClient.dispatch(Event.KEY, event.keyCode.toString())
    }

    @JvmStatic @SubscribeEvent
    fun click(event: InputEvent.MouseButton.Post) {
        val button = event.button
        val now = net.minecraft.Util.getMillis()
        if (event.action == GLFW.GLFW_PRESS) {
            input = clock
            if (EasterEggManager.snapshot?.index()?.containsKey(Event.HOLD) == true) held[button] = now
        } else if (event.action == GLFW.GLFW_RELEASE) {
            held.remove(button)?.let { EasterEggClient.dispatch(Event.HOLD, button.toString(), now - it, now) }
        }
    }

    @JvmStatic @SubscribeEvent
    fun login(event: ClientPlayerNetworkEvent.LoggingIn) {
        activeAccount = NexusVisits.account().toString()
        val prefix = "$activeAccount|"
        val saved = CultureDisplayConfig.get().clientRecords().filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }
        localArchives.clear()
        localAchievements.clear()
        eggDiscoveries.clear()
        firstVisit = "visited" !in saved
        saved.forEach { entry ->
            if (entry.startsWith("eecc|")) {
                val fields = entry.split('|', limit = 3)
                val id = fields.getOrNull(1)?.toULongOrNull(16)?.toLong()
                val count = fields.getOrNull(2)?.toIntOrNull()?.takeIf { it > 0 }
                if (id != null && count != null) eggDiscoveries.put(id, count)
                return@forEach
            }
            val id = ResourceLocation.tryParse(entry.substringAfter('|', ""))
                ?.takeIf { it.namespace == GTDishanhaiMod.MOD_ID && it.path.startsWith("culture/local/") } ?: return@forEach
            when (entry.substringBefore('|')) {
                "archive" -> localArchives += id
                "achievement" -> localAchievements += id
                "event" -> eggDiscoveries.putIfAbsent(stableId(id.toString()), 1)
            }
        }
        if (firstVisit) remember(listOf("visited"))
        revision++
    }

    private fun remember(records: List<String>) {
        val account = activeAccount ?: return
        val options = CultureDisplayConfig.get()
        val additions = records.map { "$account|$it" }
        val old = options.clientRecords().filterNot { it in additions }
        val discoveries = old.filter { it.substringAfter('|').let { record -> record.startsWith("eecc|") || record.startsWith("event|") } }
        options.setClientRecords(discoveries + (old - discoveries.toSet() + additions).takeLast(1024))
    }

    @JvmStatic @SubscribeEvent
    fun logout(event: ClientPlayerNetworkEvent.LoggingOut) {
        NewYearClient.reset()
        shown?.dismissed = true
        shown = null
        fullscreenCue = null
        records.clear()
        unreadAnnouncements.clear()
        archives.clear()
        achievements.clear()
        localArchives.clear()
        localAchievements.clear()
        eggDiscoveries.clear()
        EasterEggClient.reset()
        held.clear()
        terminalNoticeAt = 0L
        queue.clear()
        clock = 0
        next = 0
        activeTicks = 0
        input = -1200
        restShown = false
        welcomed = false
        firstVisit = false
        activeAccount = null
        TerminalPersonality.reset()
        revision++
    }
}
