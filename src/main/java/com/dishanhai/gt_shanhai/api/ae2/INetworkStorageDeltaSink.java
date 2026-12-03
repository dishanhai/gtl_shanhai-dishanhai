package com.dishanhai.gt_shanhai.api.ae2;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;

import java.util.Set;

public interface INetworkStorageDeltaSink {

    void gtShanhai$setDeltaRecorder(IStorageServiceDeltaRecorder recorder);

    boolean gtShanhai$isInventoryBusy();

    boolean gtShanhai$hasExactCellInventory();

    boolean gtShanhai$readCellAmounts(Set<AEKey> keys, KeyCounter result);
}
