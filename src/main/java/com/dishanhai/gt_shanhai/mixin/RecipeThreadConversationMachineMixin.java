package com.dishanhai.gt_shanhai.mixin;

// Author: dishanhai
import appeng.api.config.Actionable;
import appeng.api.stacks.AEItemKey;
import appeng.api.storage.cells.StorageCell;
import com.dishanhai.gt_shanhai.common.machine.thread.NativeRecipeThreadRuntime;
import com.gtladd.gtladditions.common.machine.hatch.MEBlockConversationHatch;
import com.gtladd.gtladditions.common.machine.multiblock.controller.ConversationMachine;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.objectweb.asm.Opcodes;
import org.gtlcore.gtlcore.api.recipe.ingredient.LongIngredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Cap each lane at the point of use without changing the machine's reported capacity. */
@Mixin(value = ConversationMachine.class, remap = false)
public abstract class RecipeThreadConversationMachineMixin {
    // 3.6.9/10 simulate then settle; 3.6.12 debits the input while preparing the recipe.
    @ModifyExpressionValue(method = {"beforeWork", "afterWorking", "prepareConversionRecipe"},
            at = @At(value = "FIELD", opcode = Opcodes.GETFIELD,
                    target = "Lcom/gtladd/gtladditions/common/machine/multiblock/controller/ConversationMachine;parallel:J"),
            require = 2)
    private long shanhai$limitTransaction(long nativeParallel) {
        return NativeRecipeThreadRuntime.transactionParallel(this, nativeParallel);
    }

    // Only 3.6.12 has this method. The native caller discards the cell's return value.
    @WrapOperation(method = "flushPendingOutputs", require = 0, expect = 0,
            at = @At(value = "INVOKE", target = "Lcom/gtladd/gtladditions/common/machine/hatch/MEBlockConversationHatch;"
                    + "insertCell(Lappeng/api/storage/cells/StorageCell;Lappeng/api/stacks/AEItemKey;JLappeng/api/config/Actionable;)J"))
    private long shanhai$cellReceipt(MEBlockConversationHatch hatch, StorageCell cell, AEItemKey key,
                                     long amount, Actionable mode, Operation<Long> original, @Local LongIngredient row) {
        long accepted = original.call(hatch, cell, key, amount, mode);
        if (mode == Actionable.MODULATE) NativeRecipeThreadRuntime.recordCellInsertion(this, row, accepted);
        return accepted;
    }
}
