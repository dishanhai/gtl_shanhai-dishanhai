// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.google.gson.JsonParser
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import java.util.Locale

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
internal object ReposeEnvironments : SimplePreparableReloadListener<ReposeEnvironments.Content>() {
    enum class Preset {
        DAILY, NIGHT, DAWN, QUIET, BLUE, MEMORIAL, IMMERSIVE;

        val key = name.lowercase(Locale.ROOT)
        val label = reposeText("environment.$key")
    }

    enum class Track(val key: String) { STILL_LIGHT("still_light"), NIGHT_WINDOW("night_window") }
    data class Frame(val values: FloatArray, val track: Track)
    class Content(val frames: Map<Preset, Frame>, val layout: ReposeCamera.Layout?)
    private val empty = Content(emptyMap(), null)
    private var content = empty
    val frames get() = content.frames
    val layout get() = content.layout

    @JvmStatic @SubscribeEvent
    fun register(event: RegisterClientReloadListenersEvent) = event.registerReloadListener(this)

    override fun prepare(resources: ResourceManager, profiler: ProfilerFiller): Content = try {
        val id = ResourceLocation(GTDishanhaiMod.MOD_ID, "repose/environments.json")
        val json = resources.openAsReader(id).use { JsonParser.parseReader(it).asJsonObject }
        val frames = Preset.entries.associateWith { preset ->
            val node = json.getAsJsonObject(if (preset == Preset.IMMERSIVE && !json.has(preset.key)) Preset.QUIET.key else preset.key)
            val values = FloatArray(28)
            values[0] = node.get("lamp").asFloat
            values[1] = node.get("exposure").asFloat
            values[2] = node.get("light").asFloat
            values[3] = node.get("cloud").asFloat
            node.getAsJsonArray("near").forEachIndexed { i, v -> require(i < 3); values[4 + i] = v.asFloat }
            node.getAsJsonArray("tint").forEachIndexed { i, v -> require(i < 3); values[7 + i] = v.asFloat }
            require(values.take(10).all { it.isFinite() && it in 0f..2f } && values[6] > 0f)
            val body = node.get("body").asInt
            require(body in 0..14)
            values[10 + body] = 1f
            values[25] = node.get("ambient")?.asFloat ?: .48f
            values[26] = node.get("accent")?.asFloat ?: .75f
            values[27] = node.get("warmth")?.asFloat ?: .62f
            require((25..27).all { values[it].isFinite() && values[it] in 0f..2f })
            Frame(values, Track.entries.first { it.key == node.get("score").asString })
        }
        val camera = ResourceLocation(GTDishanhaiMod.MOD_ID, "repose/camera.json")
        val layout = resources.openAsReader(camera).use { ReposeCamera.Layout(JsonParser.parseReader(it).asJsonObject) }
        Content(frames, layout)
    } catch (error: Exception) {
        GTDishanhaiMod.LOGGER.error("Could not prepare Interstellar Repose environments", error)
        empty
    }

    override fun apply(prepared: Content, resources: ResourceManager, profiler: ProfilerFiller) {
        if (prepared !== empty) content = prepared
    }
}
