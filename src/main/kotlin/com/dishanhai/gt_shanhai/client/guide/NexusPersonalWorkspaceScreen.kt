// Author: dishanhai
package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveDesign as D
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveButton
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Action
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchivePane.Block
import com.dishanhai.uge.GuideDestination
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.ConfirmScreen
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraftforge.client.ForgeHooksClient
import java.text.NumberFormat
import java.util.Locale

internal class NexusPersonalWorkspaceScreen(private val trace: List<GuideDestination>,
                                            private val open: (GuideDestination) -> Unit,
                                            private val openNotes: () -> Unit,
                                            initialTab: Tab = Tab.RECENT,
                                            private val resume: (GuideDestination) -> Unit = open) : Screen(text("title")) {
    enum class Tab { FAVORITES, RECENT, NOTES, PROGRESS, TRACE }

    private val profile = NexusPersonalWorkspace.current()
    private var tab = initialTab
    private var selectedFolder: String? = null
    private var undo: (() -> Unit)? = null
    private var status: Component? = null
    private var pendingImport = false
    private var seenRevision = -1L
    private var noteCount = -1
    private var library = GuideResources.library
    private var noteLoading = true
    private var noteFailed = false
    private var left = 0
    private var span = 0
    private lateinit var list: ArchivePane
    private lateinit var migration: ArchiveButton
    private lateinit var undoButton: ArchiveButton
    private lateinit var retry: ArchiveButton

    override fun init() {
        font = KnowledgeTypography.font
        span = (width - 20).coerceIn(1, 670)
        left = (width - span) / 2
        list = ArchivePane(font, title, { D.GOLD }, true)
        list.place(left, 48, span, (height - 94).coerceAtLeast(1))
        Tab.entries.forEachIndexed { index, item ->
            val x = left + index * span / Tab.entries.size
            val next = left + (index + 1) * span / Tab.entries.size
            val label = text(item.name.lowercase(Locale.ROOT))
            addRenderableWidget(ArchiveButton(font, x, 25, (next - x - 2).coerceAtLeast(1), 19,
                label, { D.GOLD }, { tab == item }) {
                tab = item
                list.jump(0.0)
                refresh()
            }.also { it.tooltip = net.minecraft.client.gui.components.Tooltip.create(label); it.flat = true })
        }
        addRenderableWidget(list)
        val buttonWidth = (span / 4 - 3).coerceAtLeast(1)
        migration = addRenderableWidget(D.button(font, left, height - 25, buttonWidth, 19,
            text("legacy_import"), action = ::confirmImport))
        undoButton = addRenderableWidget(D.button(font, left + span / 4, height - 25, buttonWidth, 19, text("undo")) {
            undo?.invoke()
            undo = null
            refresh()
        })
        retry = addRenderableWidget(D.button(font, left + span / 2, height - 25, buttonWidth, 19,
            text("retry"), action = profile::retry))
        addRenderableWidget(D.button(font, left + span * 3 / 4, height - 25, buttonWidth, 19,
            Component.translatable("gui.back"), action = ::onClose))
        setInitialFocus(list)
        refresh()
    }

    override fun tick() {
        val notes = if (tab == Tab.NOTES) GuidePrivateNotes.all(profile) else emptyList()
        val loading = tab == Tab.NOTES && GuidePrivateNotes.loading(profile)
        val failed = tab == Tab.NOTES && GuidePrivateNotes.failed(profile)
        if (seenRevision != profile.revision() || noteCount != notes.size || noteLoading != loading ||
            noteFailed != failed || library !== GuideResources.library) {
            seenRevision = profile.revision()
            noteCount = notes.size
            noteLoading = loading
            noteFailed = failed
            library = GuideResources.library
            refresh()
        }
        retry.visible = profile.retryable()
    }

    private fun refresh() {
        migration.visible = profile.scope.durable && !profile.state().legacyImported
        migration.active = !profile.loading() && !profile.failed() && !pendingImport
        undoButton.visible = undo != null
        retry.visible = profile.retryable()
        val state = profile.state()
        val rows = when (tab) {
            Tab.FAVORITES -> favoriteRows(state)
            Tab.RECENT -> state.recent.mapIndexed { index, raw ->
                targetRow("recent-$index", raw, change = text(if (raw in state.favorites) "remove_favorite" else "add_favorite")) {
                    markFavorite(raw, raw in state.favorites)
                }
            }
            Tab.NOTES -> listOf(message("note-count", when {
                noteLoading -> notesText("loading")
                noteFailed -> text("storage_error")
                else -> text("notes_count", noteCount.coerceAtLeast(0))
            }), control("notebook", text("open_notes")) { onClose(); openNotes() })
            Tab.PROGRESS -> {
                val locale = Locale.forLanguageTag(Minecraft.getInstance().languageManager.selected.replace('_', '-'))
                val percent = NumberFormat.getPercentInstance(locale)
                state.positions.asSequence().filter { it.view != "COMPARISON" }.distinctBy { it.target }.map {
                    val detail = it.progress?.let { value -> text("reading_percent", percent.format(value)) }
                        ?: text("reading_position")
                    targetRow(it.target, it.target, detail, progress = it.progress)
                }.toList()
            }
            Tab.TRACE -> trace.mapIndexed { index, destination ->
                targetRow("step-$index", destination.toString(), step = index + 1)
            }
        }
        list.replace(rows.ifEmpty { listOf(message("empty", if (profile.loading()) notesText("loading") else text("empty"))) })
    }

    private fun favoriteRows(value: NexusPersonalWorkspace.Entries): List<Block> = buildList {
        val folder = value.folders.firstOrNull { it.id == selectedFolder }
        val selected = folder?.entries ?: value.favorites.asReversed()
        if (folder == null) {
            add(control("folder-new", text("new_folder")) { editFolder(null) })
            value.folders.forEach { next -> add(control(next.id, Component.literal(next.name)) {
                selectedFolder = next.id
                refresh()
                list.jump(0.0)
            }) }
        } else {
            add(control("folders", text("all")) { selectedFolder = null; refresh(); list.jump(0.0) })
            add(control("rename", text("rename_folder")) { editFolder(folder) })
            add(control("delete", text("delete_folder")) {
                confirm(text("delete_folder"), text("confirm_delete_folder", folder.name)) {
                    profile.removeFolder(folder.id)
                    selectedFolder = null
                    refresh()
                }
            })
        }
        if (selected.isEmpty()) add(message("folder-empty", text("empty")))
        selected.forEachIndexed { index, raw ->
            val change = text(if (folder == null) "remove_favorite" else "remove_from_folder")
            add(targetRow("favorite-$index", raw, change = change) {
                if (folder == null) markFavorite(raw, true) else {
                    profile.toggleMember(folder.id, raw)
                    undo = { if (profile.state().folders.firstOrNull { it.id == folder.id }?.entries?.contains(raw) == false)
                        profile.toggleMember(folder.id, raw) }
                    refresh()
                }
            })
        }
        if (folder != null) {
            val candidates = (value.favorites.asReversed() + value.recent).distinct().filterNot { it in selected }
            if (candidates.isNotEmpty()) add(message("candidates", text("folder_candidates")))
            candidates.forEachIndexed { index, raw -> add(targetRow("candidate-$index", raw, change = text("add_to_folder")) {
                profile.toggleMember(folder.id, raw)
                refresh()
            }) }
        }
    }

    private fun markFavorite(raw: String, remove: Boolean) {
        if ((raw in profile.state().favorites) == remove) profile.toggleFavorite(raw)
        if (remove) undo = { if (raw !in profile.state().favorites) profile.toggleFavorite(raw) }
        refresh()
    }

    private fun editFolder(folder: NexusPersonalWorkspace.Folder?) {
        ForgeHooksClient.pushGuiLayer(minecraft, FolderNameScreen(profile, folder) {
            if (folder == null) selectedFolder = profile.state().folders.lastOrNull()?.id
            refresh()
        })
    }

    private fun confirmImport() = confirm(text("legacy_import"), text("legacy_confirm")) {
        pendingImport = true
        val legacy = NexusPersonalWorkspace.legacy(profile)
        refresh()
        GuidePrivateNotes.importLegacy(profile) { count ->
            // Each half is idempotent so a failed note import can be retried without duplicating records.
            profile.edit { it.withLegacy(legacy).copy(legacyImported = count != null) }
            profile.afterSave { success ->
                pendingImport = false
                if (minecraft?.screen === this) {
                    status = text(if (count == null || !success) "legacy_failed" else "legacy_done")
                    refresh()
                }
            }
        }
    }

    private fun confirm(title: Component, detail: Component, action: () -> Unit) {
        ForgeHooksClient.pushGuiLayer(minecraft, ConfirmScreen({ accepted ->
            ForgeHooksClient.popGuiLayer(minecraft)
            if (accepted) action()
        }, title, detail))
    }

    private fun message(id: String, label: Component) = Block(id, 22, emptyList()) { g, x, y, _, _, _ ->
        D.label(g, font, label, x + 7, y + 7, list.contentWidth - 14, D.MUTED)
    }

    private fun control(id: String, label: Component, run: () -> Unit): Block {
        val action = Action(id, label, 0, 0, list.contentWidth, 20, run)
        return Block(id, 24, listOf(action)) { g, x, y, mx, my, now -> list.hover(action, g, x, y, mx, my, now) }
    }

    private fun targetRow(id: String, raw: String, description: Component? = null, progress: Float? = null,
                          step: Int? = null, change: Component? = null, update: (() -> Unit)? = null): Block {
        val dest = NexusPersonalWorkspace.destination(raw)
        val doc = dest?.let { library.documents[it.document] }
        val openable = dest?.takeIf(library::canOpen)
        val document = dest?.let { GuideDestination(it.document) }?.takeIf(library::canOpen)
        val target = openable ?: document
        val details = when {
            document == null -> text("unavailable")
            openable == null -> text("relocate")
            description != null -> description
            else -> Component.literal(raw)
        }
        val name = doc?.takeIf { document != null }?.let { entry ->
            entry.headings.firstOrNull { it.anchor == openable?.anchor }?.title ?: entry.title
        } ?: raw
        val rowWidth = list.contentWidth
        val side = if (change == null) 0 else (rowWidth / 3).coerceIn(1, 144)
        val inset = if (step == null) 0 else 22
        val main = Action(id, Component.literal(name), inset, 0, (rowWidth - side - inset - 2).coerceAtLeast(1), 20) {
            if (target != null) {
                onClose()
                if (tab == Tab.RECENT || tab == Tab.PROGRESS) resume(target) else open(target)
            }
        }.also { it.available = { target != null }; it.tooltip = true; it.hint = details }
        val secondary = if (change == null || update == null) null else Action("$id-action", change,
            rowWidth - side, 0, side, 20, update).also { it.tooltip = true }
        return Block(id, if (progress == null) 35 else 39, listOfNotNull(main, secondary)) { g, x, y, mx, my, now ->
            if (step != null) {
                g.fill(x + 9, y, x + 10, y + 35, D.LINE)
                D.label(g, font, Component.literal(step.toString()), x + 2, y + 5, 20, D.GOLD)
            }
            list.hover(main, g, x, y, mx, my, now)
            secondary?.let { list.hover(it, g, x, y, mx, my, now) }
            D.label(g, font, details, x + inset + 7, y + 22, rowWidth - inset - 14, D.MUTED)
            if (progress != null) {
                g.fill(x + 7, y + 33, x + rowWidth - 7, y + 35, D.LINE)
                g.fill(x + 7, y + 33, x + 7 + ((rowWidth - 14) * progress).toInt(), y + 35, D.GOLD)
            }
        }
    }

    override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
        g.fill(0, 0, width, height, 0xef0b1725.toInt())
        D.box(g, left - 5, 5, span + 10, height - 10, D.HEADER, D.LINE)
        g.drawCenteredString(font, title, width / 2, 13, D.TEXT)
        val notice = if (profile.failed()) text("storage_error") else status
        if (notice != null) D.label(g, font, notice, left + 3, height - 40, span - 6, D.MUTED)
        super.render(g, mx, my, partial)
    }

    override fun mouseReleased(x: Double, y: Double, button: Int): Boolean {
        isDragging = false
        return focused?.mouseReleased(x, y, button) == true
    }

    override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
    override fun isPauseScreen() = false

    private class FolderNameScreen(private val profile: NexusPersonalWorkspace.Profile,
                                   private val folder: NexusPersonalWorkspace.Folder?,
                                   private val changed: () -> Unit) : Screen(text(if (folder == null) "new_folder" else "rename_folder")) {
        private var value = folder?.name.orEmpty()
        private var error: Component? = null

        override fun init() {
            font = KnowledgeTypography.font
            val span = (width - 20).coerceIn(1, 294)
            val left = (width - span) / 2
            val top = height / 2
            val field = addRenderableWidget(D.field(font, left, top - 13, span, 19, text("folder_name"), 40).also {
                it.value = value
                it.setOnChange { input -> value = input; error = null }
            })
            val half = span / 2
            addRenderableWidget(D.button(font, left, top + 11, half - 2, 19, notesText("save"), action = ::save))
            addRenderableWidget(D.button(font, left + half, top + 11, half, 19,
                Component.translatable("gui.cancel"), action = ::onClose))
            setInitialFocus(field)
        }

        private fun save() {
            val name = value.trim()
            if (name.isEmpty()) { error = text("folder_name"); return }
            val folders = profile.state().folders
            if (folders.any { it.id != folder?.id && it.name.equals(name, true) }) {
                error = text("folder_name_taken")
                return
            }
            if (folder == null && !profile.createFolder(name)) { error = text("folder_limit"); return }
            if (folder != null) profile.renameFolder(folder.id, name)
            onClose()
            changed()
        }

        override fun render(g: GuiGraphics, mx: Int, my: Int, partial: Float) {
            g.fill(0, 0, width, height, 0xed0b1725.toInt())
            g.drawCenteredString(font, title, width / 2, height / 2 - 32, D.TEXT)
            error?.let { g.drawCenteredString(font, it, width / 2, height / 2 + 40, D.GOLD) }
            super.render(g, mx, my, partial)
        }

        override fun onClose() = ForgeHooksClient.popGuiLayer(minecraft)
        override fun isPauseScreen() = false
    }

    private companion object {
        fun text(key: String, vararg args: Any) = Component.translatable("gt_shanhai.ukn.personal.$key", *args)
        fun notesText(key: String) = Component.translatable("gt_shanhai.ukn.notes.$key")
    }
}
