// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import net.minecraft.Util
import net.minecraft.core.BlockPos
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceLocation
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.ClientPlayerNetworkEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
object PersonnelArchiveRoute {
    data class Target(
        val kind: String,
        val node: String,
        val dimension: ResourceLocation,
        val position: BlockPos,
        val deadline: Long
    )

    private var target: Target? = null

    fun receive(data: CompoundTag) {
        if (!data.contains("position", Tag.TAG_LONG.toInt())) return
        val dimension = ResourceLocation.tryParse(data.getString("dimension")) ?: return
        target = Target(data.getString("kind"), data.getString("node"), dimension,
            BlockPos.of(data.getLong("position")), Util.getMillis() + 10_000L)
    }

    @JvmStatic
    fun forTerminal(dimension: ResourceLocation, position: BlockPos): Target? {
        val current = target ?: return null
        if (Util.getMillis() >= current.deadline) {
            target = null
            return null
        }
        return current.takeIf { it.dimension == dimension && it.position == position }
    }

    @JvmStatic
    fun consume(delivered: Target) {
        if (target === delivered) target = null
    }

    @JvmStatic @SubscribeEvent
    fun logout(event: ClientPlayerNetworkEvent.LoggingOut) {
        target = null
    }
}
