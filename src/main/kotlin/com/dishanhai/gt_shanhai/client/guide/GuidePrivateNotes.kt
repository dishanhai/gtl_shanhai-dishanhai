package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.client.personnel.PersonnelObservatory
import com.dishanhai.gt_shanhai.client.personnel.PersonnelTraining
import com.dishanhai.gt_shanhai.client.renderer.preview.StellarSceneGlass.Material
import com.dishanhai.gt_shanhai.common.personnel.TrainingRuntime

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.uge.GuideNote
import com.dishanhai.uge.GuideId
import com.dishanhai.uge.GuideDestination
import com.dishanhai.uge.GuideNoteColor
import com.dishanhai.uge.GuideNoteType
import com.dishanhai.uge.GuideNoteBodyMark
import com.dishanhai.uge.GuideNoteQuote
import com.dishanhai.uge.GuideMarkStyle
import com.google.gson.GsonBuilder
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import net.minecraft.client.Minecraft
import net.minecraft.Util
import net.minecraft.client.gui.GuiGraphics
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveTextMarks
import com.dishanhai.sh_better_ui.client.gui.scaled.UiTextField
import com.dishanhai.sh_better_ui.client.visual.NativeRichTextBlock
import com.dishanhai.sh_better_ui.kernel.api.UiId
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichStyle
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichText
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextContext
import net.minecraft.client.gui.components.MultiLineEditBox
import net.minecraft.client.gui.components.Tooltip
import net.minecraft.client.gui.screens.ConfirmLinkScreen
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import net.minecraftforge.fml.loading.FMLPaths
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.Path
import java.nio.channels.FileChannel
import java.util.UUID
import java.io.Reader
import java.io.StringReader
import java.lang.ref.WeakReference
import java.net.URI
import java.util.Locale
import java.util.WeakHashMap
import java.util.concurrent.CompletableFuture

internal object GuidePrivateNotes {
    const val MAX_BODY_MARKS = 128
    private const val MAX_NOTES = 2048
    private const val MAX_BYTES = 16 * 1024 * 1024
    private const val VERSION = 3
    private data class Store(val version: Int, val notes: List<GuideNote>)
    private val gson = GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create()
    private data class Snapshot(val notes: List<GuideNote>, val failed: Boolean = false)
    private class Profile(val scope: NexusPersonalWorkspace.Scope, val path: Path?) {
        @Volatile var snapshot: Snapshot? = null
        private var pending = CompletableFuture.runAsync({ snapshot = path?.let(::read) ?: Snapshot(emptyList()) }, Util.ioPool())

        fun <T> submit(operation: (Snapshot) -> T?, done: (T?) -> Unit) {
            val task = pending.thenApplyAsync({ snapshot?.takeUnless(Snapshot::failed)?.let(operation) }, Util.ioPool())
            pending = task.handle { _, error ->
                if (error != null) GTDishanhaiMod.LOGGER.warn("UKN note operation failed for {}", path, error)
                null
            }
            task.whenCompleteAsync({ result, _ -> done(result) }, Minecraft.getInstance())
        }
    }
    private val profiles = WeakHashMap<NexusPersonalWorkspace.Scope, WeakReference<Profile>>()
    private var active: Profile? = null
    private fun profile(workspace: NexusPersonalWorkspace.Profile): Profile {
        val scope = workspace.scope
        if (active?.scope == scope) return requireNotNull(active)
        return (profiles[scope]?.get() ?: Profile(scope, if (scope.durable) FMLPaths.CONFIGDIR.get()
            .resolve("gt_shanhai/ukn-notes/${scope.account}/${scope.key}.json") else null).also {
            profiles[scope] = WeakReference(it)
        }).also { active = it }
    }

    @JvmOverloads fun forDocument(document: String, workspace: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current()) =
        all(workspace).filter { it.document == document }

    @JvmOverloads fun all(workspace: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current()): List<GuideNote> =
        profile(workspace).snapshot?.notes.orEmpty()
    @JvmOverloads fun loading(workspace: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current()) = profile(workspace).snapshot == null
    fun failed(workspace: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current()) = profile(workspace).snapshot?.failed == true

    fun export(workspace: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current(), done: (String?) -> Unit) {
        profile(workspace).submit({ gson.toJson(Store(VERSION, it.notes)) }, done)
    }

    fun import(source: String, workspace: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current(), done: (Int?) -> Unit) {
        if (source.length > MAX_BYTES) { done(null); return }
        val store = profile(workspace)
        store.submit({ snapshot ->
            val incoming = try {
                decode(StringReader(source))
            } catch (error: RuntimeException) {
                if (!invalidData(error)) throw error
                return@submit null
            }
            store.merge(snapshot, incoming)
        }, done)
    }

    fun importLegacy(workspace: NexusPersonalWorkspace.Profile, done: (Int?) -> Unit) {
        val legacy = FMLPaths.CONFIGDIR.get().resolve("gt_shanhai/ukn-notes/${workspace.scope.account}.json")
        val store = profile(workspace)
        store.submit({ snapshot ->
            val old = read(legacy)
            if (old.failed) null else store.merge(snapshot, old.notes)
        }, done)
    }

    private fun Profile.merge(snapshot: Snapshot, incoming: List<GuideNote>): Int? {
        val existing = snapshot.notes.mapTo(hashSetOf()) { it.id }
        val additions = incoming.filter { it.id !in existing }
        return if (additions.isEmpty() || save(snapshot.notes + additions)) additions.size else null
    }

    private fun invalidData(error: Exception) = error is JsonParseException || error is IllegalArgumentException ||
        error is IllegalStateException || error is NullPointerException

    fun update(note: GuideNote, delete: Boolean, workspace: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current(),
               done: (Boolean) -> Unit) {
        val store = profile(workspace)
        store.submit({ snapshot ->
            val now = System.currentTimeMillis()
            val remaining = snapshot.notes.filterNot { it.id == note.id }
            val next = if (delete) remaining else remaining + note.copy(
                createdAt = note.createdAt.takeIf { it > 0 } ?: now, modifiedAt = now)
            store.save(next)
        }) { done(it == true) }
    }

    private fun read(file: Path): Snapshot {
        return try {
            if (!Files.exists(file)) Snapshot(emptyList()) else {
                require(Files.size(file) <= MAX_BYTES) { "Private notes exceed the storage limit" }
                Snapshot(Files.newBufferedReader(file).use(::decode))
            }
        } catch (error: Exception) {
            if (error !is IOException && !invalidData(error)) throw error
            GTDishanhaiMod.LOGGER.warn("Unable to read UKN private notes {}", file, error)
            Snapshot(emptyList(), failed = true)
        }
    }

    private fun decode(reader: Reader): List<GuideNote> {
        val json = JsonParser.parseReader(reader)
        val array = if (json.isJsonArray) json.asJsonArray else {
            require(json.isJsonObject && json.asJsonObject.get("version")?.asInt in 2..VERSION) { "Unsupported note version" }
            json.asJsonObject.getAsJsonArray("notes") ?: throw IllegalArgumentException("Missing notes")
        }
        require(array.size() <= MAX_NOTES) { "Too many private notes" }
        val decoded = gson.fromJson(array, Array<GuideNote>::class.java).toList()
        val ids = hashSetOf<String>()
        require(decoded.all { note ->
            UUID.fromString(note.id).toString() == note.id && ids.add(note.id) &&
                GuideId.parse(note.document).toString() == note.document && note.body.length <= 1024 &&
                (note.kind != GuideNoteType.NOTE || note.body.isNotBlank()) &&
                note.tags.orEmpty().let { it.size <= 16 && it.all { tag -> tag.isNotBlank() && tag.length <= 40 } } &&
                note.bodyMarks.orEmpty().let { marks -> marks.size <= MAX_BODY_MARKS && marks.all { mark ->
                    mark.start >= 0 && mark.end > mark.start && mark.end <= 1024 &&
                        mark.end - mark.start == mark.quote.text.length && mark.style in GuideMarkStyle.entries &&
                        mark.color in GuideNoteColor.entries && mark.explanation.orEmpty().length <= 160
                } } &&
                note.ranges.orEmpty().let { ranges -> ranges.size <= 256 && ranges.all { range ->
                    range.block.isNotBlank() && range.start >= 0 && range.end > range.start &&
                        range.end - range.start == range.quote.text.length && range.quote.text.length in 1..2048 &&
                        range.quote.before.length <= 2048 && range.quote.after.length <= 2048
                } }
        }) { "Invalid private note data" }
        return decoded
    }

    private fun Profile.save(next: List<GuideNote>): Boolean {
        if (next.size > MAX_NOTES) return false
        val file = path
        if (file == null) {
            snapshot = Snapshot(next)
            return true
        }
        return try {
            Files.createDirectories(file.parent)
            val temp = Files.createTempFile(file.parent, "notes-", ".json")
            try {
                Files.newBufferedWriter(temp).use { gson.toJson(Store(VERSION, next), it) }
                if (Files.size(temp) > MAX_BYTES) return false
                FileChannel.open(temp, StandardOpenOption.WRITE).use { it.force(true) }
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                Files.deleteIfExists(temp)
            }
            snapshot = Snapshot(next)
            true
        } catch (error: IOException) {
            GTDishanhaiMod.LOGGER.warn("Unable to save UKN private notes {}", file, error)
            false
        }
    }
}

internal class GuideNoteEditor(private val note: GuideNote, private val saved: () -> Unit,
                               private val reassociate: (() -> Unit)? = null,
                               private val observatory: PersonnelObservatory? = null,
                               private val workspace: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current()) : Screen(text("notes.title")) {
    private data class Draft(val note: GuideNote, val body: String, val tags: String, val explanation: String,
                             val color: GuideNoteColor, val appearance: GuideMarkStyle, val marks: List<GuideNoteBodyMark>)
    private val draftKey = workspace.scope to note.document
    private val initialDraft = drafts[draftKey]?.takeIf { it.note.id == note.id }
    private lateinit var field: MultiLineEditBox
    private lateinit var tags: UiTextField
    private lateinit var explanation: UiTextField
    private val preview by lazy { ArchivePane(font, text("notes.preview"), { D.GOLD }) }
    private var color = initialDraft?.color ?: note.color ?: GuideNoteColor.GOLD
    private var appearance = initialDraft?.appearance ?: note.appearance ?: GuideMarkStyle.UNDERLINE
    private var marks = initialDraft?.marks ?: note.bodyMarks.orEmpty()
    private var pendingMessage: Component? = null
    private val pending get() = pendingMessage != null
    private var committed = false
    private var errorMessage: Component? = null
    private var unresolved = 0
    private var hover: Component? = null
    private var hoverStart = 0L
    private var overlayLeft = 0
    private var overlayWidth = 0
    private lateinit var markButton: ArchiveButton
    private lateinit var unmarkButton: ArchiveButton

    override fun init() {
        font = KnowledgeTypography.font
        val span = (width - 20).coerceIn(1, 684)
        val left = (width - span) / 2
        overlayLeft = left
        overlayWidth = span
        val top = 34
        val sideBySide = span >= 410
        val bottom = height - if (sideBySide) 64 else 84
        val editorWidth = if (sideBySide) (span - 8) / 2 else span
        val editorHeight = if (sideBySide) bottom - top else (bottom - top - 5) / 2
        val previewLeft = if (sideBySide) left + editorWidth + 8 else left
        val previewTop = if (sideBySide) top else top + editorHeight + 5
        val previousBody = if (::field.isInitialized) field.value else initialDraft?.body ?: note.body
        val previousTags = if (::tags.isInitialized) tags.value else initialDraft?.tags ?: note.tags.orEmpty().joinToString(", ")
        val previousExplanation = if (::explanation.isInitialized) explanation.value else initialDraft?.explanation.orEmpty()
        val hadPreviewFocus = focused === preview
        field = addRenderableWidget(MultiLineEditBox(font, left, top, editorWidth, editorHeight.coerceAtLeast(12),
            text("notes.body"), title).also {
            it.setCharacterLimit(1024)
            it.value = previousBody
            it.setValueListener {
                errorMessage = null
                refreshPreview()
            }
        })
        preview.place(previewLeft, previewTop, left + span - previewLeft, bottom - previewTop)
        preview.backdrop = observatory?.glass
        addRenderableWidget(preview)
        tags = addRenderableWidget(D.field(font, left, bottom + 4, editorWidth, 17, text("notes.tags"), 640).also {
            it.value = previousTags
        })
        val detailLeft = if (sideBySide) previewLeft else left
        val detailTop = bottom + if (sideBySide) 4 else 23
        explanation = addRenderableWidget(D.field(font, detailLeft, detailTop, left + span - detailLeft, 17,
            text("notes.explanation"), 160).also { it.value = previousExplanation })
        fun controls(y: Int, actions: List<Pair<Component, () -> Unit>>) = actions.mapIndexed { index, (label, run) ->
            val x = left + index * span / actions.size
            val w = (index + 1) * span / actions.size - index * span / actions.size - 2
            addRenderableWidget(D.button(font, x, y, w, 17, label, action = run))
        }
        val formatting = controls(height - 44, listOf(
            styleLabel() to {
                appearance = GuideMarkStyle.entries[(appearance.ordinal + 1) % GuideMarkStyle.entries.size]
                refreshLabels()
            },
            colorLabel() to {
                color = GuideNoteColor.entries[(color.ordinal + 1) % GuideNoteColor.entries.size]
                refreshLabels()
            },
            text("notes.mark_body") to ::markSelection,
            text("notes.unmark_body") to ::unmarkSelection
        ))
        styleButton = formatting[0]
        colorButton = formatting[1]
        markButton = formatting[2]
        unmarkButton = formatting[3]
        val actions = buildList<Pair<Component, () -> Unit>> {
            add(text("notes.save") to { store(false) })
            add(Component.translatable("gui.cancel") to ::discard)
            add(text("notes.keep_draft") to ::onClose)
            if (note.createdAt > 0 || note.body.isNotEmpty()) add(text("notes.delete") to {
                ForgeHooksClient.pushGuiLayer(minecraft, ConfirmScreen({ confirm ->
                    ForgeHooksClient.popGuiLayer(minecraft)
                    if (confirm) store(true)
                }, text("notes.delete"), Component.literal(note.body.ifBlank { note.excerpt }.take(160))))
            })
            if (reassociate != null) add(text("notes.reassociate") to { onClose(); reassociate.invoke() })
        }
        saveButton = controls(height - 22, actions).first()
        refreshPreview()
        setInitialFocus(if (hadPreviewFocus) preview else field)
    }

    private lateinit var styleButton: ArchiveButton
    private lateinit var saveButton: ArchiveButton
    private lateinit var colorButton: ArchiveButton

    fun isObservatory() = observatory != null

    private fun styleLabel() = text("notes.style.${appearance.name.lowercase(Locale.ROOT)}")
    private fun colorLabel() = text("notes.color.${color.name.lowercase(Locale.ROOT)}")
    private fun refreshLabels() {
        styleButton.message = styleLabel()
        styleButton.tooltip = Tooltip.create(styleLabel())
        colorButton.message = colorLabel()
        colorButton.tooltip = Tooltip.create(colorLabel())
    }

    private data class NoteLine(val index: Int, val offset: Int)

    private fun refreshPreview() {
        val body = field.value
        val resolved = marks.mapIndexedNotNull { index, mark -> mark.resolve(body)?.let { Triple(it, mark, index.toLong()) } }
        unresolved = marks.size - resolved.size
        var offset = 0
        val rows = body.split('\n').mapIndexed { index, line ->
            val id = NoteLine(index, offset)
            offset += line.length + 1
            val local = resolved.mapNotNull { (range, mark, order) ->
                val start = maxOf(0, range.first - id.offset)
                val end = minOf(line.length, range.last + 1 - id.offset)
                if (start < end) Triple(start until end, mark, order) else null
            }
            previewLine(id, line, local)
        }
        preview.replace(rows)
    }

    private fun previewLine(id: NoteLine, line: String,
                            marks: List<Triple<IntRange, GuideNoteBodyMark, Long>>): ArchivePane.Block {
        val links = noteLink.findAll(line).mapNotNull { hit -> linkAction(hit.value)?.let { hit.range to it } }.toList()
        val cuts = (listOf(0, line.length) + links.flatMap { (range, _) -> listOf(range.first, range.last + 1) } +
            marks.filter { it.second.explanation != null }.flatMap { (range, _) -> listOf(range.first, range.last + 1) })
            .distinct().sorted()
        val document = RichText.document(UiId("uge", "private_note"))
        val handlers = mutableMapOf<UiId, () -> Unit>()
        val tips = mutableMapOf<UiId, Component>()
        for ((from, to) in cuts.zipWithNext()) {
            val run = UiId("uge", "private_note/run_$from")
            val open = links.firstOrNull { from in it.first }?.second
            if (open != null) handlers[run] = open
            marks.lastOrNull { from in it.first && it.second.explanation != null }?.second?.explanation?.let {
                tips[run] = Component.literal(it)
            }
            document.text(run, line.substring(from, to), if (open == null) RichStyle.EMPTY
                else RichStyle(D.CYAN and 0xffffff, false, false, true, false, false, null))
        }
        val locale = Locale.forLanguageTag(Minecraft.getInstance().languageManager.selected.replace('_', '-'))
        val block = NativeRichTextBlock.prepare(document.build(), RichTextContext(locale, emptyMap<UiId, Any>(), emptyMap()), font,
            preview.contentWidth, NativeRichTextBlock.Align.LEFT, D.TEXT_LEADING)
        val marksLayout = ArchiveTextMarks.layout(block, marks.map { (range, mark, order) ->
            ArchiveTextMarks.Mark(range, mark.style, mark.color, order)
        })
        val area = ArchivePane.TextArea(id, block, 0, tips)
        val actions = block.layout().lines().flatMap { row ->
            row.fragments().mapNotNull { fragment ->
                val open = handlers[fragment.node().id()] ?: return@mapNotNull null
                val box = fragment.bounds()
                ArchivePane.Action(id to box, Component.literal(fragment.text()), box.x(), box.y(), box.width(), box.height(), open)
            }
        }
        return ArchivePane.Block(id, maxOf(font.lineHeight, block.layout().height()) + 5, actions, listOf(area)) { g, x, y, _, _, _ ->
            ArchiveTextMarks.draw(g, x, y, marksLayout)
            block.draw(g, x, y, D.BODY, preview.selectionFor(area), D.LINE)
        }
    }

    private fun linkAction(target: String): (() -> Unit)? {
        if (target.startsWith("doc:")) {
            val link = runCatching { GuideResources.library.resolveLink(target, GuideId.parse(note.document)) }.getOrNull()
            val destination: GuideDestination = link?.destinations?.singleOrNull() ?: return null
            return { KnowledgeAccess.open(destination) }
        }
        val uri = runCatching { URI(target) }.getOrNull()?.takeIf { it.scheme == "https" && it.host != null } ?: return null
        return { ForgeHooksClient.pushGuiLayer(minecraft, ConfirmLinkScreen({ confirmed ->
            ForgeHooksClient.popGuiLayer(minecraft)
            if (confirmed) Util.getPlatform().openUri(uri)
        }, uri.toString(), true)) }
    }

    private fun selectedRanges(): List<IntRange> = preview.selectedBlocks().map { picked ->
        val offset = (picked.id as NoteLine).offset
        (offset + picked.offsets.first)..(offset + picked.offsets.last)
    }

    private fun markSelection() {
        val body = field.value
        val additions = selectedRanges().mapNotNull { range ->
            GuideNoteQuote.capture(body, range.first, range.last + 1)?.let { quote ->
                GuideNoteBodyMark(range.first, range.last + 1, quote, appearance, color, explanation.value.ifBlank { null })
            }
        }.filterNot { it in marks }
        if (marks.size + additions.size > GuidePrivateNotes.MAX_BODY_MARKS) {
            errorMessage = text("notes.mark_limit", GuidePrivateNotes.MAX_BODY_MARKS)
            return
        }
        errorMessage = null
        marks = marks + additions
        refreshPreview()
        setFocused(preview)
    }

    private fun unmarkSelection() {
        errorMessage = null
        val body = field.value
        val ranges = selectedRanges()
        marks = marks.filter { mark ->
            val range = mark.resolve(body)
            if (ranges.isEmpty()) range != null
            else range == null || ranges.none { it.first <= range.last && it.last >= range.first }
        }
        refreshPreview()
        setFocused(preview)
    }

    private fun store(delete: Boolean) {
        if (pending) return
        val body = field.value
        if (!delete && body.isBlank() && note.kind == GuideNoteType.NOTE) {
            errorMessage = text("notes.body_required")
            return
        }
        val labels = tags.value.split(',').map { it.trim().take(40) }.filter { it.isNotEmpty() }.distinct().take(16)
        pendingMessage = text(if (delete) "notes.deleting" else "notes.saving")
        errorMessage = null
        val connection = Minecraft.getInstance().connection
        GuidePrivateNotes.update(note.copy(body = body, tags = labels, color = color,
            appearance = appearance, bodyMarks = marks.takeIf { it.isNotEmpty() }), delete, workspace) { success ->
            pendingMessage = null
            if (!success) errorMessage = text(if (delete) "notes.delete_error" else "notes.error")
            if (success) {
                if (!delete && connection != null && Minecraft.getInstance().connection === connection &&
                    note.createdAt <= 0L && note.document == TrainingRuntime.KNOWLEDGE_DOCUMENT &&
                    note.kind == GuideNoteType.NOTE && note.ranges.orEmpty().isNotEmpty()) {
                    PersonnelTraining.observe("knowledge_note")
                }
                committed = true
                clearDraft()
                val active = Minecraft.getInstance().screen === this
                if (active) onClose()
                if (active || NexusPersonalWorkspace.current().scope == workspace.scope) saved()
            }
        }
    }

    override fun render(g: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        if (observatory == null) g.fill(0, 0, width, height, 0xef0b1725.toInt())
        else {
            observatory.draw(g, width, height, mouseX, mouseY, PersonnelObservatory.View.NOTES, D.reduced())
            observatory.glass.panel(g, overlayLeft, 3, overlayWidth, 28, Material.FROSTED, 0f)
            observatory.glass.panel(g, field.x, field.y, field.width, field.height, Material.DENSE, 0f)
            observatory.glass.panel(g, overlayLeft, height - 46, overlayWidth, 45, Material.FROSTED, 0f)
        }
        D.label(g, font, title, overlayLeft, 6, overlayWidth, D.GOLD)
        val status = errorMessage ?: pendingMessage ?: when {
            unresolved > 0 -> text("notes.body_unresolved", unresolved)
            else -> Component.literal(note.excerpt.substringBefore('\n'))
        }
        D.label(g, font, status, overlayLeft, 20, overlayWidth, if (errorMessage != null) 0xffff9b85.toInt() else D.MUTED)
        markButton.active = !pending && preview.hasSelection
        unmarkButton.active = !pending && (preview.hasSelection || unresolved > 0)
        super.render(g, if (pending) -1 else mouseX, if (pending) -1 else mouseY, partialTick)
        if (!pending && note.document == TrainingRuntime.KNOWLEDGE_DOCUMENT && note.kind == GuideNoteType.NOTE) {
            val target = if (field.value.isBlank()) field else saveButton
            PersonnelTraining.focus(g, "knowledge_note", target.x, target.y, target.width, target.height)
        }
        val tip = preview.hoverLabel(mouseX, mouseY)
        if (tip != hover) {
            hover = tip
            hoverStart = D.now()
        }
        if (tip != null && (D.reduced() || D.now() - hoverStart >= 300))
            g.renderTooltip(font, font.split(tip, minOf(width - 16, 212)), mouseX, mouseY)
    }

    override fun mouseClicked(x: Double, y: Double, button: Int) = pending || super.mouseClicked(x, y, button)
    override fun keyPressed(key: Int, scan: Int, flags: Int) = pending || super.keyPressed(key, scan, flags)
    override fun charTyped(char: Char, flags: Int) = pending || super.charTyped(char, flags)

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() {
        if (pending) return
        keepDraft()
        ForgeHooksClient.popGuiLayer(minecraft)
    }

    private fun dirty() = field.value != note.body || tags.value != note.tags.orEmpty().joinToString(", ") ||
            marks != note.bodyMarks.orEmpty() || color != (note.color ?: GuideNoteColor.GOLD) ||
            appearance != (note.appearance ?: GuideMarkStyle.UNDERLINE) || explanation.value.isNotEmpty()

    private fun keepDraft() {
        if (!::field.isInitialized || committed) return
        if (dirty()) {
            drafts[draftKey] = Draft(note, field.value, tags.value, explanation.value, color, appearance, marks)
            if (drafts.size > 32) drafts.remove(drafts.keys.first())
        } else clearDraft()
    }

    private fun clearDraft() {
        if (drafts[draftKey]?.note?.id == note.id) drafts.remove(draftKey)
    }

    private fun discard() {
        if (pending) return
        if (dirty() && !committed) ForgeHooksClient.pushGuiLayer(minecraft, ConfirmScreen({ discard ->
            ForgeHooksClient.popGuiLayer(minecraft)
            if (discard) {
                committed = true
                clearDraft()
                ForgeHooksClient.popGuiLayer(minecraft)
            }
        }, text("notes.discard"), Component.empty()))
        else ForgeHooksClient.popGuiLayer(minecraft)
    }

    override fun removed() = keepDraft()
    override fun isPauseScreen() = false

    companion object {
        private val drafts = LinkedHashMap<Pair<NexusPersonalWorkspace.Scope, String>, Draft>()
        internal fun resume(document: String, saved: () -> Unit,
                            workspace: NexusPersonalWorkspace.Profile = NexusPersonalWorkspace.current()): GuideNoteEditor? =
            drafts[workspace.scope to document]?.let { GuideNoteEditor(it.note, saved, workspace = workspace) }
        private val noteLink = Regex("""(?:doc:[a-z0-9_.-]+:[a-z0-9_./-]+(?:#[a-zA-Z0-9_.-]+)?|https://[^\s<>]+)""")
        private fun text(key: String, vararg args: Any) = Component.translatable("gt_shanhai.ukn.$key", *args)
    }
}
