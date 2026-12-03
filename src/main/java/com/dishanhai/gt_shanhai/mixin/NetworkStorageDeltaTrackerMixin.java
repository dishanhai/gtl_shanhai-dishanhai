package com.dishanhai.gt_shanhai.mixin;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.me.cells.BasicCellInventory;
import appeng.me.storage.DriveWatcher;
import com.dishanhai.gt_shanhai.api.ae2.AeStorageAmountMath;
import com.dishanhai.gt_shanhai.api.ae2.INetworkStorageDeltaSink;
import com.dishanhai.gt_shanhai.api.ae2.IStorageServiceDeltaRecorder;
import org.gtlcore.gtlcore.mixin.ae2.storage.MEInventoryHandlerDisplayAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.NavigableMap;
import java.util.Set;

/**
 * NetworkStorage insert/extract Hook：记录存储变化的 delta。
 */
@Mixin(targets = "appeng.me.storage.NetworkStorage", remap = false)
public abstract class NetworkStorageDeltaTrackerMixin implements INetworkStorageDeltaSink {
    @Shadow private boolean mountsInUse;
    @Shadow @Final private NavigableMap<Integer, List<MEStorage>> priorityInventory;

    @Unique
    private IStorageServiceDeltaRecorder gtShanhai$deltaRecorder;

    @Override
    public void gtShanhai$setDeltaRecorder(IStorageServiceDeltaRecorder recorder) {
        this.gtShanhai$deltaRecorder = recorder;
    }

    @Override
    public boolean gtShanhai$isInventoryBusy() {
        return this.mountsInUse;
    }

    @Override
    public boolean gtShanhai$hasExactCellInventory() {
        if (this.mountsInUse) return false;
        for (List<MEStorage> providers : this.priorityInventory.values()) {
            for (MEStorage provider : providers) {
                if (gtShanhai$plainCell(provider) == null) return false;
            }
        }
        return true;
    }

    @Override
    public boolean gtShanhai$readCellAmounts(Set<AEKey> keys, KeyCounter result) {
        if (!gtShanhai$hasExactCellInventory()) return false;
        IActionSource source = IActionSource.empty();
        for (List<MEStorage> providers : this.priorityInventory.values()) {
            for (MEStorage provider : providers) {
                BasicCellInventory cell = gtShanhai$plainCell(provider);
                for (AEKey key : keys) {
                    long amount = cell.extract(key, Long.MAX_VALUE, Actionable.SIMULATE, source);
                    AeStorageAmountMath.addSaturated(result, key, amount);
                }
            }
        }
        return true;
    }

    @Unique
    private static BasicCellInventory gtShanhai$plainCell(MEStorage provider) {
        if (provider.getClass() == DriveWatcher.class) {
            if (!(provider instanceof MEInventoryHandlerDisplayAccessor filters)
                    || filters.gtlcore$filtersDisplayContents() || filters.gtlcore$filtersDisplayExtraction()
                    || !filters.gtlcore$allowsDisplayExtraction()) {
                return null;
            }
            provider = ((DriveWatcher) provider).getCell();
        }
        return provider.getClass() == BasicCellInventory.class ? (BasicCellInventory) provider : null;
    }

    @Inject(method = "insert", at = @At("RETURN"), remap = false)
    private void gtShanhai$onInsert(AEKey what, long amount, Actionable mode, IActionSource src,
                                    CallbackInfoReturnable<Long> cir) {
        if (mode == Actionable.MODULATE && cir.getReturnValue() > 0) {
            recordDelta(what, cir.getReturnValue());
        }
    }

    @Inject(method = "extract", at = @At("RETURN"), remap = false)
    private void gtShanhai$onExtract(AEKey what, long amount, Actionable mode, IActionSource src,
                                      CallbackInfoReturnable<Long> cir) {
        if (mode == Actionable.MODULATE && cir.getReturnValue() > 0) {
            recordDelta(what, -cir.getReturnValue());
        }
    }

    private void recordDelta(AEKey key, long delta) {
        IStorageServiceDeltaRecorder recorder = gtShanhai$deltaRecorder;
        if (recorder != null) {
            recorder.gtShanhai$recordDelta(key, delta);
        }
    }
}
