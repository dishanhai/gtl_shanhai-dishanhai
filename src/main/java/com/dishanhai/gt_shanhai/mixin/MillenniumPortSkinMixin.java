package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumPortSkins;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControlPanel;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.client.renderer.machine.MachineRenderer;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

/** GT 的控制器外观接口仍会叠加原舱口图标。只替换世界中的机身绘制，接管点之后仍由 GT 绘制封面和管道。 */
@Mixin(value = MachineRenderer.class, remap = false)
abstract class MillenniumPortSkinMixin {
    @WrapWithCondition(method = "renderModel", at = @At(value = "INVOKE",
            target = "Lcom/gregtechceu/gtceu/client/renderer/machine/MachineRenderer;renderMachine(" +
                    "Ljava/util/List;Lcom/gregtechceu/gtceu/api/machine/MachineDefinition;" +
                    "Lcom/gregtechceu/gtceu/api/machine/MetaMachine;Lnet/minecraft/core/Direction;" +
                    "Lnet/minecraft/core/Direction;Lnet/minecraft/util/RandomSource;" +
                    "Lnet/minecraft/core/Direction;Lnet/minecraft/client/resources/model/ModelState;)V"),
            require = 1, remap = false)
    private boolean gtShanhai$renderOriginalPort(MachineRenderer original, List<BakedQuad> quads,
            MachineDefinition definition, MetaMachine machine, Direction front, @Nullable Direction side,
            RandomSource random, @Nullable Direction modelFacing, ModelState modelState) {
        if (!(machine instanceof IMultiPart part) || !part.isFormed()) return true;

        // GT 同步部件归属并触发区块重绘。手动暂停只停止演出，舱口仍属于成型的主机。
        for (var owner : part.getControllers()) {
            if (!(owner instanceof MillenniumControllerMachine host) || !host.isFormed()) continue;
            char role = MillenniumControlPanel.skinFor(definition.getBlock(), host, machine.getPos());
            var renderer = MillenniumPortSkins.renderer(role);
            if (renderer == null || renderer == original) continue;
            renderer.renderBaseModel(quads, definition, machine, front, side, random);
            return false;
        }
        return true;
    }
}
