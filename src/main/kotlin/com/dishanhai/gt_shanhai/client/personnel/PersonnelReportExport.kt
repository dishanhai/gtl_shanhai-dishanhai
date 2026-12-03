// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.google.gson.GsonBuilder
import net.minecraft.Util
import net.minecraft.client.Minecraft
import net.minecraft.nbt.CompoundTag
import java.awt.Color
import java.awt.Font
import java.awt.GradientPaint
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.Locale
import java.util.concurrent.CompletableFuture
import javax.imageio.ImageIO

/** Local exports are constructed from an allow-list. The raw report NBT never enters an export. */
internal object PersonnelReportExport {
    enum class Format(val extension: String) {
        MARKDOWN("md"), JSON("json"), POSTER("png"), SECTION("png"), LONG_IMAGE("png")
    }
    data class Privacy(val preciseDates: Boolean = false, val amounts: Boolean = false)

    private data class Scope(val from: String, val toExclusive: String, val generatedAt: String, val coverageFrom: String?)
    private data class Metric(val type: String, val label: String, val count: String)
    private data class Measurement(val type: String, val label: String, val quantity: String)
    private data class Event(val type: String, val label: String, val date: String?, val amount: String?)
    private data class Document(
        val schemaVersion: Int,
        val period: String,
        val sealed: Boolean,
        val partial: Boolean,
        val scope: Scope?,
        val counts: List<Metric>,
        val measurements: List<Measurement>,
        val timeline: List<Event>
    )

    private val gson = GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create()
    private val production = setOf("recipe_executed", "industrial_craft", "item_crafted", "stellar_harvest_completed",
        "research_points_earned", "research_points_spent")

    fun write(client: Minecraft, report: CompoundTag, privacy: Privacy, format: Format, label: (String) -> String,
              section: String?, allowedTypes: Set<String>?, done: (Path?) -> Unit) {
        val document = capture(report, privacy, label, allowedTypes)
        val title = section ?: careerText("report_title", careerText("period." + document.period),
            careerText(if (document.sealed) "report_sealed" else "report_preview")).string
        val headings = listOf("chapter.timeline", "coverage_export", "empty_export", "export_measurements").map { careerText(it).string }
        val directory = client.gameDirectory.toPath().resolve("gt_shanhai").resolve("personnel-reports")
        CompletableFuture.supplyAsync({
            Files.createDirectories(directory)
            val output = Files.createTempFile(directory, "personnel-report-", "." + format.extension)
            try {
                when (format) {
                    Format.MARKDOWN -> Files.writeString(output, markdown(document, title, headings))
                    Format.JSON -> Files.writeString(output, json(document))
                    Format.POSTER, Format.SECTION -> poster(document, title, headings, output, false)
                    Format.LONG_IMAGE -> poster(document, title, headings, output, true)
                }
                output
            } catch (error: Exception) {
                Files.deleteIfExists(output)
                throw error
            }
        }, Util.ioPool()).whenCompleteAsync({ path, failure ->
            if (failure != null) GTDishanhaiMod.LOGGER.warn("Could not export the personnel report", failure)
            done(path)
        }, client)
    }

    private fun capture(report: CompoundTag, privacy: Privacy, label: (String) -> String,
                        allowedTypes: Set<String>?): Document {
        val zone = personnelReportZone(report.getString("zone"))
        fun date(key: String) = report.getLong(key).takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(zone).toString() }
        val scope = if (privacy.preciseDates) Scope(date("from").orEmpty(), date("to").orEmpty(),
            date("generatedAt").orEmpty(), date("coverageFrom")) else null
        fun includedType(raw: String) = type(raw)?.takeIf { (allowedTypes == null || it in allowedTypes) && (privacy.amounts || it !in production) }
        val counts = reportCounts(report).mapNotNull { (key, count) ->
            includedType(key)?.let { Metric(it, label(it), count.toString()) }
        }
        val amounts = report.getCompound("amounts")
        val measurements = if (privacy.amounts) counts.flatMap { count ->
            val quantities = amounts.getCompound(count.type)
            quantities.allKeys.sorted().mapNotNull { key ->
                quantities.getString(key).toBigIntegerOrNull()?.let { Measurement(count.type, count.label, it.toString()) }
            }
        } else emptyList()
        val timeline = if (privacy.preciseDates || privacy.amounts) report.records("events").mapNotNull { event ->
            val key = includedType(event.getString("type")) ?: return@mapNotNull null
            val time = event.getLong("at").takeIf { privacy.preciseDates && it > 0 }
                ?.let { Instant.ofEpochMilli(it).atZone(zone).toString() }
            val amount = event.getString("amount").takeIf { privacy.amounts }?.toBigIntegerOrNull()?.toString()
            if (time == null && amount == null) return@mapNotNull null
            Event(key, label(key), time, amount)
        } else emptyList()
        return Document(1, type(report.getString("kind")) ?: "custom", report.getBoolean("sealed"),
            report.getBoolean("partial"), scope, counts, measurements, timeline)
    }

    private fun json(document: Document): String = gson.toJson(document)

    internal fun privacyJson(report: CompoundTag, privacy: Privacy): String =
        json(capture(report, privacy, { it }, null))

    private val safeType = Regex("[a-z0-9_]{1,64}")
    private fun type(value: String): String? = value.lowercase(Locale.ROOT).takeIf(safeType::matches)

    private fun markdown(document: Document, title: String, headings: List<String>): String = buildString {
        appendLine("# " + escape(title))
        if (document.partial) appendLine("\n" + escape(headings[1]))
        document.scope?.let {
            appendLine("\n`" + it.from + "` — `" + it.toExclusive + "`")
            appendLine("\n`" + it.generatedAt + "`")
        }
        if (document.counts.isEmpty()) appendLine("\n" + escape(headings[2]))
        else for (metric in document.counts) appendLine("\n- " + escape(metric.label) + " · " + metric.count)
        if (document.measurements.isNotEmpty()) {
            appendLine("\n## " + escape(headings[3]))
            document.measurements.forEach { appendLine("- " + escape(it.label) + " · " + it.quantity) }
        }
        if (document.timeline.isNotEmpty()) {
            appendLine("\n## " + escape(headings[0]))
            document.timeline.forEach { event ->
                val values = listOfNotNull(event.date, escape(event.label), event.amount).joinToString(" · ")
                appendLine("- " + values)
            }
        }
    }

    private fun escape(text: String): String = buildString(text.length) {
        for (char in text) when {
            char.isISOControl() -> append(' ')
            char in "\\<>&`*_[#|!]" -> { append('\\'); append(char) }
            else -> append(char)
        }
    }

    private fun poster(document: Document, title: String, headings: List<String>, output: Path, timeline: Boolean) {
        val width = 1200
        val metrics = document.counts.take(32)
        val timelineRows = if (timeline) document.timeline.take(112) else emptyList()
        val header = 218 + if (document.scope == null) 0 else 36
        val timelineOffset = header + metrics.size * 52
        val height = maxOf(530, timelineOffset + timelineRows.size * 33 + (if (timelineRows.isEmpty()) 0 else 44) + 74)
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = image.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.paint = GradientPaint(0f, 0f, Color(0x091321), 850f, height.toFloat(), Color(0x242039))
            g.fillRect(0, 0, width, height)
            g.color = Color(0x496180)
            repeat(56) { star -> g.fillOval((star * 107 + 13) % width, (star * 199 + 73) % height, 3, 3) }
            g.color = Color(0xBDA3E8)
            g.drawRoundRect(42, 42, width - 84, height - 84, 24, 24)
            val languageSamples = title + metrics.joinToString("") { it.label }
            val fontFamily = GraphicsEnvironment.getLocalGraphicsEnvironment().allFonts.firstOrNull {
                it.canDisplayUpTo(languageSamples) < 0
            }?.family ?: Font.SANS_SERIF
            g.font = Font(fontFamily, Font.BOLD, 47).let { font ->
                val titleWidth = g.getFontMetrics(font).stringWidth(title)
                font.deriveFont((47f * minOf(1.0, 1020.0 / maxOf(1, titleWidth))).coerceAtLeast(16.0).toFloat())
            }
            g.color = Color(0xF5ECFF)
            g.drawString(title, 82, 126)
            g.font = Font(fontFamily, Font.PLAIN, 21)
            g.color = Color(0xC8B8E6)
            if (document.partial) g.drawString(headings[1], 82, 174)
            document.scope?.let { g.drawString(it.from + " — " + it.toExclusive, 82, header - 34) }
            if (metrics.isEmpty()) g.drawString(headings[2], 82, 231)
            metrics.forEachIndexed { line, metric ->
                val y = header + line * 52
                g.color = Color(0x232B42)
                g.fillRoundRect(80, y, 1040, 44, 8, 8)
                g.color = Color(0xF5ECFF)
                g.drawString(metric.label, 96, y + 29)
                val count = metric.count
                val metrics = g.fontMetrics
                if (metrics.stringWidth(count) <= 500) g.drawString(count, 1105 - metrics.stringWidth(count), y + 29)
                else {
                    val shown = count.take(20) + "…"
                    g.drawString(shown, 1105 - metrics.stringWidth(shown), y + 29)
                }
            }
            if (timelineRows.isNotEmpty()) {
                g.color = Color(0xF5ECFF)
                g.drawString(headings[0], 82, timelineOffset + 26)
                timelineRows.forEachIndexed { index, event ->
                    val row = listOfNotNull(event.date?.take(10), event.label, event.amount?.take(28)).joinToString(" · ")
                    g.drawString(row.take(130), 96, timelineOffset + 62 + index * 33)
                }
            }
        } finally {
            g.dispose()
        }
        if (!ImageIO.write(image, "png", output.toFile())) throw IOException("PNG writer unavailable")
    }
}
