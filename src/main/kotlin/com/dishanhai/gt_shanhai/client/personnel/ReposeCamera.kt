// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.sh_better_ui.client.gui.scaled.Spring
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.joml.Vector2f
import org.joml.Vector3f
import org.joml.Vector3fc
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

internal class ReposeCamera {
    enum class View { PANORAMA, SEATED, QUIET, MEMORY, DRINK, ECOLOGY, IMMERSIVE }

    class Pose(val eye: Vector3fc, val yaw: Float, val pitch: Float, val lens: Float) {
        private val right = Vector3f(cos(yaw), 0f, -sin(yaw))
        private val forward = Vector3f(sin(yaw) * cos(pitch), sin(pitch), cos(yaw) * cos(pitch))
        private val up = forward.cross(right, Vector3f())

        fun project(point: Vector3fc, aspect: Float): Vector2f? = projectDirection(Vector3f(point).sub(eye), aspect)

        fun projectDirection(direction: Vector3fc, aspect: Float): Vector2f? {
            val depth = direction.dot(forward)
            if (depth <= .08f) return null
            val scale = .5f / (depth * lens)
            return Vector2f(.5f + scale * direction.dot(right) / aspect, .5f - scale * direction.dot(up))
        }

        fun ray(x: Float, y: Float, aspect: Float): Vector3f = Vector3f(forward)
            .fma((x - .5f) * 2f * lens * aspect, right).fma((.5f - y) * 2f * lens, up)
    }

    class Layout(json: JsonObject) {
        private val viewNodes = json.getAsJsonObject("views")
        val views = View.entries.associateWith { view ->
            val node = viewNodes.getAsJsonObject(view.name.lowercase(Locale.ROOT))
            val eye = point(node.getAsJsonArray("eye"))
            val direction = point(node.getAsJsonArray("at")).sub(eye)
            val yaw = atan2(direction.x, direction.z)
            val pitch = atan2(direction.y, direction.horizontalLength())
            val fov = node.get("fov").asFloat
            require(fov.isFinite() && fov in 30f..70f)
            Pose(eye, yaw, pitch, tan(Math.toRadians(fov * .5).toFloat()))
        }
        val anchors = json.getAsJsonObject("anchors").entrySet().associate { it.key to point(it.value.asJsonArray) }

        private fun point(array: JsonArray): Vector3f {
            require(array.size() == 3)
            val coordinates = array.map { it.asFloat }
            require(coordinates.all { it.isFinite() && it in -16f..16f })
            return Vector3f(coordinates[0],coordinates[1],coordinates[2])
        }
    }

    private val channels = Array(6) { Spring(Spring.FLUID_PANEL) }
    private var initialized = false
    private val panX = Spring(Spring.HOVER)
    private val panY = Spring(Spring.HOVER)

    fun advance(target: Pose, x: Float, y: Float, panelYaw: Float, still: Boolean, now: Long): Pose {
        fun step(index: Int, goal: Float) = reposeSpring(channels[index], goal, now, still || !initialized)
        val eye = Vector3f(step(0, target.eye.x()), step(1, target.eye.y()), step(2, target.eye.z()))
        val yaw = step(3, target.yaw + panelYaw) + reposeSpring(panX, x, now, still)
        val pitch = step(4, target.pitch) + reposeSpring(panY, y, now, still)
        val lens = step(5, target.lens)
        initialized = true
        return Pose(eye, yaw, pitch, lens)
    }

    private companion object {
        fun Vector3fc.horizontalLength() = kotlin.math.sqrt(x() * x() + z() * z())
    }
}
