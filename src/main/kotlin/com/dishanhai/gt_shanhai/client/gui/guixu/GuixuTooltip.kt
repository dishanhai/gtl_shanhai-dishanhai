package com.dishanhai.gt_shanhai.client.gui.guixu

import com.dishanhai.gt_shanhai.client.gui.tooltip.SeriesTooltipInput
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts as Readouts
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuContainmentBonus
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuContainmentField
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuRecipeMath
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.event.entity.player.ItemTooltipEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.registries.ForgeRegistries

@Mod.EventBusSubscriber(modid = "gt_shanhai", value = [Dist.CLIENT])
object GuixuTooltip {
    @JvmStatic @SubscribeEvent
    fun append(event: ItemTooltipEvent) {
        val archive = EngineeringCatalog.archive(ForgeRegistries.ITEMS.getKey(event.itemStack.item)) ?: return
        val full = SeriesTooltipInput.details()
        val lines = event.toolTip
        fun line(key: String, vararg args: Any) {
            lines.add(Readouts.text(key, *args).copy().withStyle(ChatFormatting.GRAY))
        }
        lines.add(Readouts.text("class.${archive.classification}").copy().withStyle(ChatFormatting.AQUA))
        archive.quote?.let { lines.add(Component.translatable(it).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)) }
        when (archive.classification) {
            "core" -> {
                lines.add(Component.translatable("gt_shanhai.multiblock.guixu_vision_core.tooltip.1"))
                line("capacity", Readouts.localSlots, Readouts.remoteSlots, Readouts.localSlots + Readouts.remoteSlots)
                if (full) {
                    line("mounts", Readouts.mountSlots)
                    line("yield", GuixuVisionCoreMachine.PRODUCTION_BONUS_EXTRA, Readouts.baseYield, Readouts.matterYield)
                    line("echo_capacity", GuixuVisionCoreMachine.SNAP_SLOTS)
                    line("matter_power", Readouts.matterMaximum, Readouts.decimal(GuixuRecipeMath.reductionFactor(Readouts.matterMaximum)))
                    line("rewrite")
                    line("environments")
                    line("duration")
                    line("types")
                }
            }
            "containment" -> {
                line("seed")
                line("base_supply", GuixuContainmentField.BASE_SPACETIME_MB)
                line("field_peak", Readouts.peak.parallelMultiplier(), Readouts.decimal(Readouts.peak.durationMultiplier()))
                if (full) {
                    line("thresholds", GuixuContainmentBonus.STANDARD_STABILITY, GuixuContainmentBonus.ELEVATED_STABILITY)
                    lines.add(Readouts.bonus(Readouts.standard))
                    lines.add(Readouts.bonus(Readouts.elevated))
                    lines.add(Readouts.bonus(Readouts.peak))
                    line("matrix_bonus", Readouts.bonus(Readouts.matrix))
                    line("decay", GuixuContainmentField.CATALYSIS_PER_DOUBLING)
                    line("collapse", Readouts.lock)
                    line("safe_close")
                }
            }
            "link" -> {
                line("capacity", Readouts.localSlots, Readouts.remoteSlots, Readouts.localSlots + Readouts.remoteSlots)
                line("link_requirements")
                line("link_share")
                if (full) {
                    line("link_use")
                    line("link_unbind")
                    line("link_authority")
                }
            }
        }
        lines.add(Readouts.text("code", archive.id).copy().withStyle(ChatFormatting.DARK_AQUA))
        lines.add(Readouts.text("manufactured", Component.translatable(EngineeringCatalog.organization(archive.manufacturer).textKey)))
        val provider = requireNotNull(BrandRegistry.find(archive.technologyProvider))
        lines.add(Readouts.text("licensed", BrandRegistry.GROUP.label(), provider.label()))
        // KnowledgeHints owns the configured key and the multiple-index indicator.
    }
}

