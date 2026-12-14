package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Pair;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = BlockPattern.class, remap = false)
abstract class MillenniumTerminalMixin {
    // GT's survival builder scans inventory order first. A stack of housing in an early
    // slot would otherwise fill every optional socket and starve the mandatory walls.
    @WrapOperation(method = "autoBuild", at = @At(value = "INVOKE",
            target = "Lcom/gregtechceu/gtceu/api/pattern/BlockPattern;getMatchStackWithHandler(" +
                    "Ljava/util/List;Lnet/minecraftforge/common/util/LazyOptional;)Lcom/mojang/datafixers/util/Pair;"),
            require = 1, remap = false)
    private Pair<Integer, IItemHandler> gtShanhai$preferInstalledParts(List<ItemStack> candidates,
            LazyOptional<IItemHandler> inventory, Operation<Pair<Integer, IItemHandler>> original,
            @Local IMultiController controller) {
        if (controller instanceof MillenniumControllerMachine) {
            // The sphere has over eleven million unconstrained cells. An empty candidate
            // list cannot match any item, even inside a container in the player's inventory.
            if (candidates.isEmpty()) return null;
            if (candidates.size() == 1) return original.call(candidates, inventory);
            var wall = DShanhaiBlocks.MILLENNIUM_DOCK.get().asItem();
            var parts = candidates.stream().filter(stack -> !stack.is(wall)).toList();
            var match = original.call(parts, inventory);
            if (match != null) return match;
        }
        return original.call(candidates, inventory);
    }
}
