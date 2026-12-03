package com.dishanhai.gt_shanhai.client.branding

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.loading.BrandLoading
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Brand
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.mojang.datafixers.util.Either
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.inventory.tooltip.TooltipComponent
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent
import net.minecraftforge.client.event.RenderTooltipEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.registries.ForgeRegistries

class BrandInspection {
    private val playback = BrandPlayback(BrandPlayback.Use.INSPECTION)
    private var last: Any? = null
    private var seen = 0L

    fun progress(key: Any): Float {
        val now = BrandLoading.now()
        val reduced = BrandLoading.reducedMotion() || UiPreferences.configured().reducedMotion()
        if (last != key || now - seen > 250) {
            playback.play(now, BrandPlayback.Motion.STATIC, 0f)
            playback.play(now, if (reduced) BrandPlayback.Motion.STATIC else BrandPlayback.Motion.FULL, 1f)
        }
        if (reduced) playback.skip()
        last = key
        seen = now
        return playback.progress(now)
    }

    class ItemPlate(private val id: ResourceLocation, private val brand: Brand) : TooltipComponent, ClientTooltipComponent {
        override fun getHeight() = 17
        override fun getWidth(font: Font) = font.width(brand.affiliation()) + 21
        override fun renderImage(font: Font, x: Int, y: Int, graphics: GuiGraphics) {
            val mark = BrandRegistry.markForMachine(id) ?: brand
            BrandClient.drawAnimated(graphics, mark, x.toFloat(), y.toFloat(), 16f, tooltipMotion.progress(id), 1f)
            graphics.drawString(font, brand.affiliation(), x + 20, y + 4, (0xff shl 24) or brand.highlight, false)
        }
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
    object ItemEvents {
        @JvmStatic
        @SubscribeEvent(priority = EventPriority.HIGH)
        fun tooltip(event: RenderTooltipEvent.GatherComponents) {
            val id = ForgeRegistries.ITEMS.getKey(event.itemStack.item) ?: return
            val brand = BrandRegistry.forMachine(id) ?: return
            if (id == com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity.ENGINE ||
                com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog.product(id) != null) return
            // The dossier has its own header and uses the same brand renderer.
            if (com.dishanhai.gt_shanhai.client.gui.starlifter.StarLifterTooltip.hasDossier(event.itemStack)) return
            event.tooltipElements.add(Either.right(ItemPlate(id, brand)))
        }
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT], bus = Mod.EventBusSubscriber.Bus.MOD)
    object Factories {
        @JvmStatic
        @SubscribeEvent
        fun register(event: RegisterClientTooltipComponentFactoriesEvent) {
            event.register(ItemPlate::class.java) { it }
        }
    }

    companion object {
        private val tooltipMotion = BrandInspection()
    }
}
