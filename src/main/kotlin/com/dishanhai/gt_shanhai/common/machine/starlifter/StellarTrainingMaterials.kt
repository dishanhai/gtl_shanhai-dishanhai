package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.model.BakedModel
import net.minecraft.core.Direction
import net.minecraft.util.RandomSource
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.Vec3
import net.minecraftforge.client.model.data.ModelData

/** Reads the same baked block states and tier overrides that the installed blocks use. */
internal class StellarTrainingMaterials {
    data class Vertex(val point: Vec3, val u: Float, val v: Float)
    data class Face(val normal: Vec3, val corners: List<Vertex>, val light: Float)
    private data class Mesh(val model: BakedModel, val faces: List<Face>)
    private val meshes = hashMapOf<StellarTrainingStructure.Part, Mesh>()

    fun faces(part: StellarTrainingStructure.Part): List<Face> {
        val base = if (part.symbol == '~') DShanhaiMachines.STAR_LIFTER.block.defaultBlockState()
            else StarLifterStructure.expectedBlock(part.symbol).defaultBlockState()
        val state = if (base.hasProperty(StellarTierBlock.TIER)) base.setValue(StellarTierBlock.TIER, part.tier) else base
        val model = Minecraft.getInstance().blockRenderer.getBlockModel(state)
        meshes[part]?.takeIf { it.model === model }?.let { return it.faces }
        val random = RandomSource.create(42)
        val faces = buildList {
            for (side in listOf(null) + Direction.values()) {
                random.setSeed(42)
                for (quad in model.getQuads(state, side, random, ModelData.EMPTY, null)) {
                    val raw = quad.vertices
                    val stride = raw.size / 4
                    val vertices = List(4) { corner ->
                        val index = corner * stride
                        Vertex(Vec3(Float.fromBits(raw[index]) - .5, Float.fromBits(raw[index + 1]) - .5,
                            Float.fromBits(raw[index + 2]) - .5), Float.fromBits(raw[index + 4]), Float.fromBits(raw[index + 5]))
                    }
                    val direction = quad.direction
                    val normal = Vec3(direction.stepX.toDouble(), direction.stepY.toDouble(), direction.stepZ.toDouble())
                    val light = when (direction.axis) {
                        Direction.Axis.Y -> if (direction == Direction.UP) 1f else .60f
                        Direction.Axis.Z -> .88f
                        Direction.Axis.X -> .76f
                    }
                    add(Face(normal, vertices, light))
                }
            }
        }
        meshes[part] = Mesh(model, faces)
        return faces
    }

    fun stack(part: StellarTrainingStructure.Part): ItemStack =
        if (part.symbol == '~') ItemStack(DShanhaiMachines.STAR_LIFTER.block)
        else (StarLifterStructure.expectedBlock(part.symbol) as StellarTierBlock).stackForTier(part.tier)
}
