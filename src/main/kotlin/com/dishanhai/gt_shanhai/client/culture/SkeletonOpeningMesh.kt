// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import com.mojang.blaze3d.vertex.BufferBuilder
import org.joml.Matrix4f
import org.joml.Quaternionf
import org.joml.Vector3f
import java.io.DataInputStream
import java.io.InputStream
import kotlin.math.PI
import kotlin.math.cos

/** Triangulated Blockbench parts with bone-local coordinates and per-material RGB flags. */
internal class SkeletonOpeningMesh private constructor(private val parts: Map<String, Part>) {
    private data class Part(val pivot: Vector3f, val faces: List<Triangle>)
    private class Triangle(val vertices: FloatArray, val normal: Vector3f, val color: Int, val flags: Int) {
        val projected = FloatArray(9)
        val field = FloatArray(3)
        val rainbow = (flags and 1) != 0
        var depth = 0f
        var ink = 0
    }

    private val visible = ArrayList<Triangle>(parts.values.sumOf { it.faces.size })
    private val point = Vector3f()
    private val normal = Vector3f()
    private val joint = Matrix4f()
    private val pelvisPose = Matrix4f()
    private val chestPose = Matrix4f()
    private val headPose = Matrix4f()
    private val stagePose = Matrix4f()
    private val hip = Vector3f()
    private val knee = Vector3f()
    private val ankle = Vector3f()
    private val axis = Vector3f()
    private val bend = Vector3f()
    private val rotation = Quaternionf()
    private var torch = 0f
    private val depthOrder = compareBy<Triangle> { it.depth }

    fun draw(buffer: BufferBuilder, canvas: Matrix4f, pose: SkeletonDance.Pose, dancer: Int, feet: Float,
             flow: Float, shader: Boolean, low: Boolean, torchLight: Float) {
        visible.clear()
        torch = torchLight * if (dancer == 0) .33f else 1f
        val pelvis = parts.getValue("pelvis")
        val spine = parts.getValue("spine")
        val torso = parts.getValue("torso")
        val head = parts.getValue("head")
        val hat = parts.getValue("hat")
        val glasses = parts.getValue("glasses")
        stagePose.identity().translate(pose.slide, 0f, 0f)
            .translate(0f, 10f, 0f).rotateZ(pose.fall).translate(0f, -10f, 0f)
        pelvisPose.identity().translate(pose.hips * 3.7f, -pose.sink, 0f).translate(pelvis.pivot)
            .rotateY(pose.facing + pose.hips).rotateZ(pose.hips * .44f)
        project(pelvis, joint.set(stagePose).mul(pelvisPose), low)
        pivot(spine, pelvis).rotateZ(pose.spine).rotateX(pose.chest * .49f)
        project(spine, joint, low)
        pivot(torso, spine).rotateZ(pose.chest).rotateY(-pose.hips * .92f)
        chestPose.set(joint)
        project(torso, joint, low)
        pivot(head, torso).rotateX(pose.head).rotateY(-pose.hips * .42f).rotateZ(-pose.spine * .72f)
        headPose.set(joint)
        project(head, joint, low)
        pivot(hat, head).rotateZ(pose.hat).rotateX(pose.hat * .47f)
        project(hat, joint, low)
        joint.set(headPose)
        pivot(glasses, head)
        project(glasses, joint, low)
        for (side in -1..1 step 2) {
            val suffix = if (side < 0) "left" else "right"
            val arm = parts.getValue("upper_arm_$suffix")
            val forearm = parts.getValue("forearm_$suffix")
            val thigh = parts.getValue("thigh_$suffix")
            val shin = parts.getValue("shin_$suffix")
            val foot = parts.getValue("foot_$suffix")
            joint.set(chestPose)
            pivot(arm, torso).rotateZ(side * (.74f + pose.arms)).rotateX(-pose.arms * .24f)
            project(arm, joint, low)
            pivot(forearm, arm).rotateZ(-side * (1.66f - pose.arms * .93f)).rotateX(-.30f)
            project(forearm, joint, low)
            val lift = if (side < 0) pose.leftLift else pose.rightLift
            pelvisPose.transformPosition(hip.set(thigh.pivot).sub(pelvis.pivot))
            ankle.set(side * 4.25f, foot.pivot.y + lift, foot.pivot.z + lift * .71f)
            SkeletonDance.knee(hip, ankle, thigh.pivot.y - shin.pivot.y, shin.pivot.y - foot.pivot.y + .31f,
                knee, axis, bend)
            project(thigh, limb(hip, knee), low)
            project(shin, limb(knee, ankle), low)
            project(foot, joint.set(stagePose).translate(ankle).rotateX(lift * .054f), low)
        }
        visible.sortWith(depthOrder)
        val center = 320 + dancer * 75f
        val scale = if (dancer == 0) 2.64f else 2.46f
        val floorShift = if (pose.fall == 0f) -.50f else visible.minOf {
            minOf(it.projected[1] - it.projected[2] * TILT, it.projected[4] - it.projected[5] * TILT,
                it.projected[7] - it.projected[8] * TILT)
        }
        for (face in visible) {
            val field = dancer == 0 && face.rainbow
            val positions = face.projected
            for (i in 0..6 step 3) {
                val height = face.field[i / 3]
                val color = if (field && !shader) colorCycle(flow, height, (face.ink and 255) / 255f) else face.ink
                val vertex = buffer.vertex(canvas, center + positions[i] * scale,
                    feet - (positions[i + 1] - positions[i + 2] * TILT - floorShift) * scale, 0f)
                    .color(color ushr 16 and 255, color ushr 8 and 255, color and 255, 255)
                if (shader) vertex.uv(if (field) 1f else 0f, height)
                vertex.endVertex()
            }
        }
    }

    private fun pivot(child: Part, parent: Part): Matrix4f =
        joint.translate(point.set(child.pivot).sub(parent.pivot))

    private fun limb(from: Vector3f, to: Vector3f): Matrix4f {
        axis.set(to).sub(from).normalize()
        rotation.rotationTo(0f, -1f, 0f, axis.x, axis.y, axis.z)
        return joint.set(stagePose).translate(from).rotate(rotation)
    }

    private fun project(part: Part, pose: Matrix4f, low: Boolean) {
        for (face in part.faces) {
            if (low && (face.flags and 2) != 0) continue
            pose.transformDirection(face.normal, normal)
            if (normal.z + normal.y * TILT <= 0f) continue
            val key = (-normal.x * .24f + normal.y * .59f + normal.z * .76f).coerceAtLeast(0f)
            val rim = (normal.x * .86f - normal.z * .50f).coerceAtLeast(0f)
            val light = .49f + key * .49f + rim * .15f
            fun shade(shift: Int, gain: Float) = (((face.color ushr shift and 255) * (light + rim * gain))
                .toInt().coerceAtMost(255))
            face.ink = (shade(16, 0f) shl 16) or
                ((shade(8, .07f) + (torch * rim * 38).toInt()).coerceAtMost(255) shl 8) or shade(0, .03f)
            val coordinates = face.vertices
            var depth = 0f
            for (i in 0..6 step 3) {
                pose.transformPosition(point.set(coordinates[i], coordinates[i + 1], coordinates[i + 2]))
                face.projected[i] = point.x
                face.projected[i + 1] = point.y
                face.projected[i + 2] = point.z
                depth += point.z + point.y * TILT
            }
            face.depth = depth
            visible += face
        }
    }

    private fun colorCycle(time: Float, height: Float, shade: Float): Int {
        fun channel(offset: Float) = ((.63f + .34f * cos(time * 3.4f - height * 9 + offset)) * shade * 255).toInt()
        return (channel(0f) shl 16) or (channel(TAU / 3) shl 8) or channel(TAU * 2 / 3)
    }

    companion object {
        private const val TILT = .13f
        private const val TAU = (2 * PI).toFloat()
        private val names = setOf("pelvis", "spine", "torso", "head", "hat", "glasses", "upper_arm_left", "upper_arm_right",
            "forearm_left", "forearm_right", "thigh_left", "thigh_right", "shin_left", "shin_right",
            "foot_left", "foot_right")

        fun read(input: InputStream): SkeletonOpeningMesh {
            val data = DataInputStream(input.buffered())
            require(data.readInt() == 0x47534832) { "Unknown skeleton opening mesh format" }
            val count = data.readUnsignedByte()
            require(count == names.size) { "Invalid skeleton rig size" }
            val parts = buildMap {
                repeat(count) {
                    val name = String(data.readNBytes(data.readUnsignedByte()), Charsets.US_ASCII)
                    val pivot = Vector3f(data.readFloat(), data.readFloat(), data.readFloat())
                    val triangles = data.readInt()
                    require(name in names && name !in this && triangles in 1..12_000) { "Invalid skeleton mesh: $name" }
                    put(name, Part(pivot, List(triangles) {
                        val vertices = FloatArray(9) { data.readFloat() }
                        val normal = Vector3f(data.readFloat(), data.readFloat(), data.readFloat())
                        val color = (data.readUnsignedByte() shl 16) or (data.readUnsignedByte() shl 8) or data.readUnsignedByte()
                        Triangle(vertices, normal, color, data.readUnsignedByte()).also { face ->
                            for (i in 0..2) {
                                val vertex = i * 3
                                face.field[i] = (vertices[vertex + 1] + pivot.y + (vertices[vertex] + pivot.x) * .43f +
                                    (vertices[vertex + 2] + pivot.z) * .34f) / 57f
                            }
                        }
                    }))
                }
            }
            return SkeletonOpeningMesh(parts)
        }
    }
}
