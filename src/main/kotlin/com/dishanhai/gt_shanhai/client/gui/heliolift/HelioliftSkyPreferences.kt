package com.dishanhai.gt_shanhai.client.gui.heliolift

import com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import org.apache.logging.log4j.LogManager
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** The file uses stable names. Only a resolved illustration supplies an id to the shader. */
internal enum class SkyStyle(val key: String, val id: Int) {
    AUTO("auto", -1), CLOUDS("clouds", 0), ARCS("arcs", 1), GRID("grid", 2), BANDS("bands", 3), LIMB("limb", 4),
    FLUX("flux", 5), SHELL("shell", 6), FOCUS("focus", 7), WIND("wind", 8);

    fun resolve(page: StationPage): SkyStyle = if (this == AUTO) entries.first { it.id == page.sky } else this
}

/** A screen may preview a copy without mutating its saved choices or the global UI preferences. */
internal data class HelioliftSkyPreferences(
    val reducedMotion: Boolean = false,
    private val site: SkyStyle = SkyStyle.AUTO,
    private val paths: SkyStyle = SkyStyle.AUTO,
    private val plan: SkyStyle = SkyStyle.AUTO,
    private val stars: SkyStyle = SkyStyle.AUTO,
    private val theory: SkyStyle = SkyStyle.AUTO
) {
    fun style(page: StationPage) = when (page) {
        StationPage.SITE -> site
        StationPage.PATHS -> paths
        StationPage.PLAN -> plan
        StationPage.STARS -> stars
        StationPage.THEORY -> theory
    }

    fun withStyle(page: StationPage, style: SkyStyle) = when (page) {
        StationPage.SITE -> copy(site = style)
        StationPage.PATHS -> copy(paths = style)
        StationPage.PLAN -> copy(plan = style)
        StationPage.STARS -> copy(stars = style)
        StationPage.THEORY -> copy(theory = style)
    }

    fun save(path: Path? = clientFile()): Boolean {
        if (path == null) return false
        val pages = JsonObject()
        for (page in StationPage.entries) pages.addProperty(page.key, style(page).key)
        val root = JsonObject().apply {
            add("pages", pages)
            addProperty("reducedMotion", reducedMotion)
        }
        try {
            val target = path.toAbsolutePath()
            if (Files.exists(target, NOFOLLOW_LINKS) && !Files.isRegularFile(target, NOFOLLOW_LINKS)) return false
            val directory = Files.createDirectories(target.parent)
            val temp = Files.createTempFile(directory, "heliolift_sky-", ".tmp")
            var committed = false
            try {
                Files.writeString(temp, root.toString())
                // Keep the previous file if this filesystem cannot commit an atomic replacement.
                Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING)
                committed = true
            } finally {
                if (!committed) Files.deleteIfExists(temp)
            }
            return true
        } catch (failure: IOException) {
            log.warn("Unable to save Heliolift sky preferences", failure)
        } catch (failure: SecurityException) {
            log.warn("Access denied saving Heliolift sky preferences", failure)
        }
        return false
    }

    companion object {
        private const val MAX_BYTES = 8192
        private val log = LogManager.getLogger("gt_shanhai:heliolift")

        private fun clientFile(): Path? = try {
            ShanhaiConfigPaths.clientDir().resolve("heliolift_sky.json")
        } catch (failure: RuntimeException) {
            // A missing Forge configuration root must not prevent the terminal from opening.
            log.warn("Unable to resolve the Heliolift sky preference path", failure)
            null
        }

        fun load(path: Path? = clientFile()): HelioliftSkyPreferences {
            val defaults = HelioliftSkyPreferences()
            try {
                if (path == null || !Files.isRegularFile(path, NOFOLLOW_LINKS)) return defaults
                val bytes = Files.newInputStream(path).use { it.readNBytes(MAX_BYTES + 1) }
                if (bytes.size > MAX_BYTES) return defaults
                val root = JsonParser.parseString(bytes.decodeToString(throwOnInvalidSequence = true)) as? JsonObject
                    ?: return defaults
                val quiet = root["reducedMotion"] as? JsonPrimitive
                var result = defaults.copy(reducedMotion = quiet?.isBoolean == true && quiet.asBoolean)
                val pages = root["pages"] as? JsonObject ?: return result
                for (page in StationPage.entries) {
                    val choice = pages[page.key] as? JsonPrimitive ?: continue
                    if (!choice.isString) continue
                    val style = SkyStyle.entries.firstOrNull { it.key == choice.asString } ?: continue
                    result = result.withStyle(page, style)
                }
                return result
            } catch (failure: JsonParseException) {
                log.warn("Invalid Heliolift sky preferences", failure)
            } catch (failure: IOException) {
                log.warn("Unable to read Heliolift sky preferences", failure)
            } catch (failure: SecurityException) {
                log.warn("Access denied reading Heliolift sky preferences", failure)
            }
            return defaults
        }
    }
}
