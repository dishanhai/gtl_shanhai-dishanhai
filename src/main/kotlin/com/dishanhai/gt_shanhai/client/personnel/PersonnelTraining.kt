package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.guide.GuideResources
import com.dishanhai.gt_shanhai.client.guide.GuideStructureScreen
import com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign
import com.dishanhai.gt_shanhai.common.machine.starlifter.ResearchArea
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTrainingFocus
import com.dishanhai.gt_shanhai.common.personnel.TrainingRuntime
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideId
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.ItemStack
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RenderGuiEvent
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.registries.ForgeRegistries
import java.util.function.BooleanSupplier
import kotlin.math.sin

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.FORGE)
object PersonnelTraining {
    private const val PREFIX = "gt_shanhai.personnel.training."
    private val terminalStates = setOf("PASSED", "OBSERVED", "SKIPPED")
    private val observed = setOf("PASSED", "OBSERVED")
    private val knowledgeDestination = GuideDestination(GuideId.parse(TrainingRuntime.KNOWLEDGE_DOCUMENT))
    private val structurePreviews = listOf("gtceu:primitive_blast_furnace", "gtceu:steam_grinder", "gt_shanhai:star_lifter")
    private val worldSteps = setOf("terminal_exit", "research_open", "research_verified", "research_committed", "industrial_craft",
        "structure_scan", "structure_certify", "stellar_training_certification", "stellar_training_start",
        "stellar_training_harvest", "guixu_nyarlathotep_linked", "guixu_engine_linked", "guixu_horizon_inverted")
    private val pending = linkedSetOf<String>()
    private var pendingSession: String? = null
    private var inFlight: String? = null
    private var sentAt = 0L
    private var lastSnapshot: CompoundTag? = null
    private var lastReceipt = 0L
    private var exitRequested = false
    private var targetId = ""
    private var targetStack = ItemStack.EMPTY

    // The JEI plug-in registers this handler when its own runtime is available.
    @JvmStatic
    var recipeOpener: BooleanSupplier? = null

    @JvmStatic
    var recipeReadiness: BooleanSupplier? = null

    internal fun recipeViewerAvailable() = recipeReadiness?.asBoolean == true

    @JvmStatic
    fun targetItem(): ItemStack {
        val id = PersonnelClient.snapshot?.getCompound("targets")?.getString("industrial_craft").orEmpty()
        if (id != targetId) {
            targetId = id
            targetStack = id.takeIf(String::isNotEmpty)?.let(ResourceLocation::tryParse)?.let(ForgeRegistries.ITEMS::getValue)
                ?.let(::ItemStack) ?: ItemStack.EMPTY
        }
        return targetStack
    }

    fun stepLabel(id: String): Component = when {
        id == "knowledge_search" -> Component.translatable(PREFIX + "step." + id,
            Component.translatable(PREFIX + "declaration"))
        id == "recipe_open" || id == "industrial_craft" -> Component.translatable(PREFIX + "step." + id,
            targetItem().takeUnless(ItemStack::isEmpty)?.hoverName ?: Component.translatable(PREFIX + "unavailable"))
        else -> Component.translatable(PREFIX + "step." + id)
    }

    private fun course(snapshot: CompoundTag?) = snapshot?.getCompound("courses")
        ?.takeIf { it.getString("active").isNotEmpty() }

    internal fun activeCourseId(snapshot: CompoundTag?) = course(snapshot)?.getString("active")

    @JvmStatic
    fun recipeAttempt() = recipeAttempt(PersonnelClient.snapshot)

    internal fun recipeAttempt(snapshot: CompoundTag?): String? {
        course(snapshot)?.let { return it.getString("session") }
        return snapshot?.let(::lastOnboardingArchive)?.takeIf { it > 0L }?.toString()
    }

    private fun lastOnboardingArchive(snapshot: CompoundTag): Long {
        val runs = snapshot.getList("trainingRuns", Tag.TAG_COMPOUND.toInt())
        return if (runs.isEmpty()) 0L else runs.getCompound(runs.lastIndex).getLong("archivedAt")
    }

    internal fun onboardingNext(snapshot: CompoundTag?): String? {
        val state = snapshot?.takeIf { it.getString("phase") == "TRAINING_IN_PROGRESS" && !it.getBoolean("paused") }
            ?: return null
        val statuses = state.getCompound("training")
        return TrainingRuntime.steps.firstOrNull { statuses.getString(it.id) !in terminalStates }?.id
    }

    private fun running(snapshot: CompoundTag?) = course(snapshot)?.getBoolean("running")
        ?: (snapshot != null && snapshot.getString("phase") == "TRAINING_IN_PROGRESS" && !snapshot.getBoolean("paused"))

    private fun assistance() = course(PersonnelClient.snapshot)?.let {
        if (it.getBoolean("assessing")) "independent" else it.getString("assistance")
    } ?: "full"

    @JvmStatic
    fun next(): String? {
        val state = PersonnelClient.snapshot ?: return null
        val active = course(state) ?: return onboardingNext(state)
        return active.getString("next").takeIf { active.getBoolean("running") && it.isNotEmpty() }
    }

    @JvmStatic
    fun needs(id: String): Boolean {
        val state = PersonnelClient.snapshot ?: return false
        if (!running(state)) return false
        course(state)?.let { return it.getString("next") == id }
        return TrainingRuntime.steps.any { it.id == id } && state.getCompound("training").getString(id) !in terminalStates
    }

    internal fun guides(id: String) = next() == id && assistance() != "independent"

    @JvmStatic
    fun observe(id: String) {
        if (!TrainingRuntime.acceptsObservation(id) || !needs(id)) return
        val session = course(PersonnelClient.snapshot)?.getString("session")
        if (pendingSession != session) {
            pending.clear()
            inFlight = null
            pendingSession = session
        }
        pending.add(id)
    }

    internal data class DemonstrationAttempt(val employee: String, val session: String?, val onboardingArchiveAt: Long)

    internal fun demonstrationAttempt(): DemonstrationAttempt? {
        val state = PersonnelClient.snapshot ?: return null
        val active = course(state)
        if (!running(state) || active?.getBoolean("assessing") == true) return null
        val archivedAt = if (active != null) 0L else lastOnboardingArchive(state)
        return DemonstrationAttempt(state.getString("employeeId"), active?.getString("session"), archivedAt)
    }

    internal fun recordDemonstration(attempt: DemonstrationAttempt?, cues: List<String>) {
        if (attempt == null || attempt != demonstrationAttempt()) return
        val steps = mapOf("tree" to "research_open", "zoom" to "research_zoom", "pan" to "research_pan",
            "technology" to "research_node", "dependency" to "research_dependency", "scan" to "structure_scan",
            "select_fault" to "structure_fault", "wait_certification" to "structure_certify")
        val state = PersonnelClient.snapshot ?: return
        val current = course(state)
        if (current != null) {
            cues.mapNotNull(steps::get).distinct().filterNot(current.getCompound("demonstrations")::contains).forEach {
                PersonnelClient.send("course_demonstrate", "${attempt.session}/$it")
            }
        } else {
            cues.mapNotNull(steps::get).distinct().filterNot(state.getCompound("training")::contains).forEach {
                PersonnelClient.send("demonstrate", it)
            }
        }
    }

    @JvmStatic
    fun terminalClosing() {
        exitRequested = needs("terminal_exit")
    }

    @JvmStatic
    fun openKnowledge(): Boolean {
        if (!KnowledgeAccess.open(knowledgeDestination)) return false
        if (next() == "knowledge_search") {
            (Minecraft.getInstance().screen as? StellarEngineeringArchive)?.revealGuideSearch()
        }
        return true
    }

    internal fun knowledgeAvailable() = GuideResources.library.canOpen(knowledgeDestination)

    @JvmStatic
    fun openRecipe(): Boolean {
        val opener = recipeOpener ?: return false
        if (!recipeViewerAvailable() || targetItem().isEmpty) return false
        return opener.asBoolean
    }

    @JvmStatic
    fun openStructurePreview(): Boolean {
        val definition = structureDefinition() ?: return false
        GuideStructureScreen.open(definition)
        return true
    }

    internal fun structurePreviewAvailable() = structureDefinition() != null

    private fun structureDefinition() = structurePreviews.firstNotNullOfOrNull { GuideStructureScreen.definition(it) }

    @JvmStatic
    @SubscribeEvent
    fun worldHint(event: RenderGuiEvent.Post) {
        val mc = Minecraft.getInstance()
        if (mc.screen != null || mc.overlay != null || mc.player == null || mc.options.hideGui) return
        val assistance = assistance()
        val assessing = course(PersonnelClient.snapshot)?.getBoolean("assessing") == true
        if (assistance == "light" || assistance == "independent" && !assessing) return
        val step = next()?.takeIf(worldSteps::contains) ?: return
        val graphics = event.guiGraphics
        val maxWidth = minOf(270, graphics.guiWidth() - 16)
        if (maxWidth <= 24) return
        val lines = mc.font.split(stepLabel(step), maxWidth)
        graphics.fill(4, 6, maxWidth + 12, 13 + lines.size * 10, ArchiveDesign.WELL)
        lines.forEachIndexed { index, line -> graphics.drawString(mc.font, line, 8, 10 + index * 10, ArchiveDesign.TEXT, false) }
    }

    @JvmStatic
    @SubscribeEvent
    fun tick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val mc = Minecraft.getInstance()
        val state = PersonnelClient.snapshot
        if (mc.player == null || state == null) {
            pending.clear()
            pendingSession = null
            inFlight = null
            lastSnapshot = null
            lastReceipt = 0L
            exitRequested = false
            return
        }
        if (state.getBoolean("unavailable") || state.getBoolean("archiveWritePending")) return
        val previous = lastSnapshot
        val current = course(state)
        if (state !== previous) {
            val previousCourse = course(previous)
            if (previousCourse?.getString("session") != current?.getString("session")) {
                if (pendingSession != current?.getString("session")) pending.clear()
                inFlight = null
                exitRequested = false
                lastReceipt = 0L
                if (previousCourse != null && current == null) {
                    completionCue(previousCourse, previous, state)?.let(PersonnelClient::sound)
                }
            } else if (current != null) {
                val receipts = current.getCompound("receipts")
                val priorReceipts = previousCourse?.getCompound("receipts")
                if (priorReceipts != null && receipts.allKeys.any {
                        !priorReceipts.contains(it) && receipts.getCompound(it).getString("type") != "skipped"
                    }) {
                    lastReceipt = Util.getMillis()
                    PersonnelClient.sound(PersonnelClient.Cue.SUCCESS)
                }
                pending.removeIf { it != current.getString("next") }
            } else {
                val statuses = state.getCompound("training")
                if (previous != null && running(previous) &&
                    statuses.allKeys.any { statuses.getString(it) in observed &&
                        previous.getCompound("training").getString(it) !in observed }) {
                    lastReceipt = Util.getMillis()
                }
                pending.removeIf { statuses.getString(it) in terminalStates }
            }
            if (inFlight?.let(pending::contains) != true) inFlight = null
            lastSnapshot = state
        }
        if (!running(state)) {
            pending.clear()
            pendingSession = null
            inFlight = null
            exitRequested = false
            return
        }
        if (exitRequested && mc.screen == null && mc.overlay == null) {
            exitRequested = false
            observe("terminal_exit")
        }
        val now = Util.getMillis()
        if (pending.isNotEmpty() && now - sentAt >= if (inFlight == null) 150L else 3000L) {
            val step = pending.first()
            inFlight = step
            sentAt = now
            if (current == null) PersonnelClient.send("observe", step)
            else PersonnelClient.send("course_observe", current.getString("session") + "/" + step)
        }
    }

    internal fun completionCue(attempt: CompoundTag, previous: CompoundTag?, current: CompoundTag): PersonnelClient.Cue? {
        if (current.getBoolean("archiveWritePending")) return null
        val id = attempt.getString("active").takeIf(String::isNotEmpty) ?: return null
        val entry = current.getCompound("courses").records("catalog").firstOrNull { it.getString("id") == id } ?: return null
        val result = entry.getCompound(if (attempt.getBoolean("assessing")) "exam" else "guided")
        if (!result.hasUUID("session") || result.getUUID("session").toString() != attempt.getString("session") ||
            result.getLong("finishedAt") == 0L) return null
        val receipts = result.getCompound("receipts")
        if (receipts.allKeys.any { receipts.getCompound(it).getString("type") == "skipped" }) return null
        val oldEntry = previous?.getCompound("courses").records("catalog").firstOrNull { it.getString("id") == id }
        val certificate = entry.getString("certificateId")
        return if (certificate.isNotEmpty() && certificate != oldEntry?.getString("certificateId"))
            PersonnelClient.Cue.TRAINING_COMPLETE else PersonnelClient.Cue.SUCCESS
    }

    @JvmStatic
    fun focus(g: GuiGraphics, id: String, x: Int, y: Int, w: Int, h: Int) =
        focus(g, id, ResearchArea(x.toDouble(), y.toDouble(), (x + w).toDouble(), (y + h).toDouble()))

    internal fun focus(g: GuiGraphics, id: String, target: ResearchArea) {
        if (next() != id || target.width < 2 || target.height < 2) return
        val assistance = assistance()
        val intensity = com.dishanhai.gt_shanhai.config.CultureDisplayConfig.get().personnelHighlightPercent()
        if (assistance == "independent" || intensity == 0) return
        val area = ResearchArea(0.0, 0.0, g.guiWidth().toDouble(), g.guiHeight().toDouble())
        val reduced = ShanhaiLoadingPreferences.reduceMotion() || ArchiveDesign.reduced()
        val pulse = if (reduced) .8 else .85 + .15 * sin(Util.getMillis() / 240.0)
        if (assistance == "light" || intensity <= 25) {
            StellarTrainingFocus.draw(g, area, listOf(target), false, pulse)
            return
        }
        val font = Minecraft.getInstance().font
        val label = stepLabel(id)
        val recent = lastReceipt != 0L && Util.getMillis() - lastReceipt < 550L
        val tint = if (recent) 0xff9ee4ae.toInt() else ArchiveDesign.TEXT
        val noteLeft = target.right.toInt() + 19
        val noteWidth = g.guiWidth() - noteLeft - 6
        if (assistance == "full" && noteWidth >= 116 && target.height <= 40) {
            val lines = font.split(label, noteWidth - 12)
            val noteTop = (target.cy.toInt() - 7).coerceAtLeast(4)
            val noteBottom = noteTop + 8 + lines.size * 10
            if (noteBottom < g.guiHeight() - 3) {
                val note = ResearchArea(noteLeft.toDouble(), noteTop.toDouble(), (noteLeft + noteWidth).toDouble(),
                    noteBottom.toDouble())
                StellarTrainingFocus.draw(g, area, listOf(target), intensity >= 75, pulse, origin = note)
                g.fill(noteLeft, noteTop, noteLeft + noteWidth, noteBottom, ArchiveDesign.WELL)
                lines.forEachIndexed { i, line -> g.drawString(font, line, noteLeft + 6, noteTop + 4 + i * 10, tint, false) }
                return
            }
        }
        val above = target.top >= 17
        val below = target.bottom <= g.guiHeight() - 17
        val y = if (above) (target.top - 15).toInt() else (target.bottom + 3).toInt()
        StellarTrainingFocus.draw(g, area, listOf(target), assistance == "full" && intensity >= 75 && (above || below), pulse)
        if (above || below) {
            g.fill(4, y, g.guiWidth() - 4, y + 12, ArchiveDesign.WELL)
            ArchiveDesign.label(g, font, label, 8, y + 2, g.guiWidth() - 16, tint)
        }
    }
}
