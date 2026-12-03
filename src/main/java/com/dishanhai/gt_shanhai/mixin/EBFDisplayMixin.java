package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.machine.part.DShanhaiMaintenanceHatchMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.CoilWorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableElectricMultiblockMachine;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = WorkableElectricMultiblockMachine.class, remap = false)
public class EBFDisplayMixin {

    @Inject(method = "addDisplayText", at = @At("RETURN"), require = 1, remap = false)
    private void gtShanhai$infiniteTempDisplay(List<Component> tooltips, CallbackInfo ci) {
        if (!((Object) this instanceof CoilWorkableElectricMultiblockMachine machine)) return;
        boolean hasBypass = false;
        for (IMultiPart part : machine.getParts()) {
            if (part instanceof DShanhaiMaintenanceHatchMachine hatch && hatch.isTemperatureBypassEnabled()) {
                hasBypass = true;
                break;
            }
        }
        if (!hasBypass) return;

        for (int i = 0; i < tooltips.size(); i++) {
            Component line = tooltips.get(i);
            if (line.getContents() instanceof TranslatableContents contents
                    && contents.getKey().equals("gtceu.multiblock.blast_furnace.max_temperature")) {
                Component value = Component.translatable("gt_shanhai.machine.heat_capacity.infinite")
                        .withStyle(ChatFormatting.AQUA);
                tooltips.set(i, Component.translatable(contents.getKey(), value).setStyle(line.getStyle()));
                return;
            }
        }
    }
}
