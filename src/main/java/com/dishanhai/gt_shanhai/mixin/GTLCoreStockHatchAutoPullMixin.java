package com.dishanhai.gt_shanhai.mixin;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.dishanhai.gt_shanhai.api.ae2.INetworkStorageDeltaSink;
import com.dishanhai.gt_shanhai.api.ae2.IStorageServiceRevisionAccess;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import org.gtlcore.gtlcore.common.machine.multiblock.part.MEDualHatchStockPartMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MEDualHatchStockPartMachine.class, remap = false)
public abstract class GTLCoreStockHatchAutoPullMixin {
    @Shadow private void refreshList() { throw new AssertionError(); }

    @Redirect(method = "autoIO", at = @At(value = "INVOKE", target =
            "Lorg/gtlcore/gtlcore/common/machine/multiblock/part/MEDualHatchStockPartMachine;refreshList()V"))
    private void gtShanhai$replaceNestedAutoPull(MEDualHatchStockPartMachine machine) {
        // 自动拉取使用自己的错峰周期，避免两层取模条件互斥。
    }

    @Inject(method = "autoIO", at = @At("RETURN"))
    private void gtShanhai$tickAutoPull(CallbackInfo ci) {
        MEDualHatchStockPartMachine machine = (MEDualHatchStockPartMachine) (Object) this;
        if (!machine.isWorkingEnabled() || machine.getAutoPullMode() == 0) return;
        int interval = machine.getOffset();
        if (interval == 0) interval = 50;
        long phase = Integer.toUnsignedLong(machine.getPos().hashCode());
        if ((machine.getOffsetTimer() + phase) % interval == 0) refreshList();
    }

    @WrapOperation(method = "refreshList", at = @At(value = "INVOKE",
            target = "Lappeng/api/networking/storage/IStorageService;getCachedInventory()Lappeng/api/stacks/KeyCounter;"))
    private KeyCounter gtShanhai$readAutoPullInventory(IStorageService service, Operation<KeyCounter> original,
            @Share("exactInventory") LocalBooleanRef exactInventory) {
        KeyCounter snapshot = original.call(service);
        exactInventory.set(service.getInventory() instanceof INetworkStorageDeltaSink network
                && service instanceof IStorageServiceRevisionAccess revision
                && revision.gtShanhai$isInventorySnapshotCurrent()
                && network.gtShanhai$hasExactCellInventory());
        return snapshot;
    }

    @WrapOperation(method = "refreshList", at = @At(value = "INVOKE",
            target = "Lappeng/api/storage/MEStorage;extract(Lappeng/api/stacks/AEKey;JLappeng/api/config/Actionable;Lappeng/api/networking/security/IActionSource;)J"))
    private long gtShanhai$validateAutoPullStock(MEStorage network, AEKey key, long amount, Actionable mode,
            IActionSource source, Operation<Long> original, @Share("exactInventory") LocalBooleanRef exactInventory) {
        if (mode == Actionable.SIMULATE && exactInventory.get()) return amount;
        return original.call(network, key, amount, mode, source);
    }
}
