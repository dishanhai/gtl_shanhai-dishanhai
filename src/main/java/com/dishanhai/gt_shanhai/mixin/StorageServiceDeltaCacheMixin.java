package com.dishanhai.gt_shanhai.mixin;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.me.helpers.InterestManager;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.dishanhai.gt_shanhai.api.ae2.INetworkStorageDeltaSink;
import com.dishanhai.gt_shanhai.api.ae2.IStorageServiceDeltaRecorder;
import com.dishanhai.gt_shanhai.api.ae2.IStorageServiceRevisionAccess;
import it.unimi.dsi.fastutil.objects.Object2LongMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

@Mixin(targets = "appeng.me.service.StorageService", remap = false)
public abstract class StorageServiceDeltaCacheMixin implements IStorageServiceDeltaRecorder, IStorageServiceRevisionAccess {
    @Unique private static final int MAX_DIRTY_KEYS = 16;

    @Shadow private boolean cachedStacksNeedUpdate;
    @Shadow @Final private KeyCounter cachedAvailableStacks;
    @Shadow @Final private Object2LongMap<AEKey> cachedAvailableAmounts;
    @Shadow @Final private appeng.me.storage.NetworkStorage storage;
    @Shadow @Final private InterestManager<?> interestManager;

    @Shadow protected abstract void postWatcherUpdate(AEKey what, long newAmount);

    @Unique
    private long gtShanhai$inventoryRevision;
    @Unique
    private Set<AEKey> gtShanhai$lastChangedKeys;
    /** 本网格经历的服务端 tick 数（onServerEndTick 每 tick 自增），供 per-tick 去抖比对 */
    @Unique
    private long gtShanhai$tickCounter;
    /** 最近一次全量重扫发生在哪个 tick（去抖：同 tick 内至多一次全扫，向原版语义收敛） */
    @Unique
    private long gtShanhai$lastFullSyncTick = Long.MIN_VALUE;
    /** 强制全扫安全网倒计时（覆盖存储总线外部容器等不经 insert/extract 的变化） */
    @Unique
    private int gtShanhai$forceRescanCountdown;
    @Unique
    private boolean gtShanhai$needsFullSync = true;
    @Unique
    private final Set<AEKey> gtShanhai$dirtyKeys = new LinkedHashSet<>();
    @Unique
    private final KeyCounter gtShanhai$changedAmounts = new KeyCounter();

    @Unique
    private void gtShanhai$ensureState() {
        if (this.gtShanhai$lastChangedKeys == null) {
            this.gtShanhai$lastChangedKeys = Collections.emptySet();
        }
    }

    @Inject(method = "<init>", at = @At("RETURN"), remap = false)
    private void gtShanhai$attachDeltaRecorder(CallbackInfo ci) {
        gtShanhai$ensureState();
        if (this.storage instanceof INetworkStorageDeltaSink sink) {
            sink.gtShanhai$setDeltaRecorder(this);
        }
    }

    @Inject(method = "onServerEndTick", at = @At("HEAD"), cancellable = true, remap = false)
    private void gtShanhai$keepCacheWarmWithoutWatchers(CallbackInfo ci) {
        gtShanhai$ensureState();
        gtShanhai$tickCounter++;

        boolean enabled = DShanhaiConfig.COMMON.aeStorageDeltaCacheEnabled.get();
        // 强制全扫安全网：存储总线背后的外部容器被管道/漏斗/玩家直改时不经 insert/extract
        // 记录路径，增量缓存无法感知（原版 AE2 靠每 tick 全扫兜底、被本 mixin 取消）。
        // 每 N tick 无条件标脏一次，把陈旧窗口从无界压到 N tick。
        if (enabled && ++gtShanhai$forceRescanCountdown >= DShanhaiConfig.COMMON.aeStorageForceRescanTicks.get()) {
            gtShanhai$forceRescanCountdown = 0;
            gtShanhai$invalidateInventory();
        }

        if (!this.interestManager.isEmpty()) {
            return;
        }

        if (!enabled) {
            return;
        }

        if (!this.cachedStacksNeedUpdate) {
            gtShanhai$publishRevision(null);
        }
        ci.cancel();
    }

    @Inject(method = "updateCachedStacks", at = @At("HEAD"), cancellable = true, remap = false)
    private void gtShanhai$updateCachedStacksIncrementally(CallbackInfo ci) {
        gtShanhai$ensureState();
        boolean enabled = DShanhaiConfig.COMMON.aeStorageDeltaCacheEnabled.get();
        INetworkStorageDeltaSink network = (INetworkStorageDeltaSink) this.storage;
        if (network.gtShanhai$isInventoryBusy()) {
            ci.cancel();
            return;
        }
        if (this.cachedStacksNeedUpdate || !enabled) {
            // per-tick 去抖：AE2 部件普遍在循环内读写交错（如输出总线逐槽 读→extract→读），
            // 事件驱动标脏会把全量重扫放大到 O(部件数×槽位数)/tick。同 tick 内已扫过就直接
            // 返回既有快照（脏标记保留，下一 tick 首次读取时重扫）——tick 内陈旧与原版语义
            // 一致（原版同样每 tick 至多一次全扫）。配置关闭时不去抖，行为完全回归原版。
            if (enabled && gtShanhai$lastFullSyncTick == gtShanhai$tickCounter) {
                ci.cancel();
                return;
            }
            if (!enabled || gtShanhai$needsFullSync || gtShanhai$dirtyKeys.isEmpty()
                    || !gtShanhai$refreshDirtyKeys(network)) {
                gtShanhai$lastFullSyncTick = gtShanhai$tickCounter;
                gtShanhai$fullSyncUpdate();
            }
            ci.cancel();
            return;
        }

        gtShanhai$publishRevision(null);
        ci.cancel();
    }

    @Unique
    private boolean gtShanhai$refreshDirtyKeys(INetworkStorageDeltaSink network) {
        this.gtShanhai$changedAmounts.clear();
        this.gtShanhai$changedAmounts.removeEmptySubmaps();
        if (!network.gtShanhai$readCellAmounts(this.gtShanhai$dirtyKeys, this.gtShanhai$changedAmounts)) {
            return false;
        }

        LinkedHashSet<AEKey> changed = null;
        for (AEKey key : this.gtShanhai$dirtyKeys) {
            long amount = this.gtShanhai$changedAmounts.get(key);
            if (amount == this.cachedAvailableAmounts.getLong(key)) continue;
            if (changed == null) changed = new LinkedHashSet<>();
            changed.add(key);
            if (amount == 0L) {
                this.cachedAvailableStacks.remove(key);
                this.cachedAvailableAmounts.removeLong(key);
            } else {
                this.cachedAvailableStacks.set(key, amount);
                this.cachedAvailableAmounts.put(key, amount);
            }
        }
        this.gtShanhai$dirtyKeys.clear();
        this.cachedStacksNeedUpdate = false;
        gtShanhai$publishChanges(changed);
        return true;
    }

    @Unique
    private void gtShanhai$fullSyncUpdate() {
        gtShanhai$ensureState();
        this.cachedStacksNeedUpdate = false;
        this.gtShanhai$needsFullSync = false;
        this.gtShanhai$dirtyKeys.clear();

        this.cachedAvailableStacks.clear();
        this.storage.getAvailableStacks(this.cachedAvailableStacks);
        this.cachedAvailableStacks.removeEmptySubmaps();

        LinkedHashSet<AEKey> changedKeys = null;
        int visibleKeys = 0;
        for (Object2LongMap.Entry<AEKey> entry : this.cachedAvailableStacks) {
            AEKey what = entry.getKey();
            long newAmount = entry.getLongValue();
            if (newAmount == 0L) continue;
            visibleKeys++;
            long previous = this.cachedAvailableAmounts.put(what, newAmount);
            if (newAmount != previous) {
                if (changedKeys == null) changedKeys = new LinkedHashSet<>();
                changedKeys.add(what);
            }
        }

        if (this.cachedAvailableAmounts.size() != visibleKeys) {
            var previousKeys = this.cachedAvailableAmounts.keySet().iterator();
            while (previousKeys.hasNext()) {
                AEKey what = previousKeys.next();
                if (this.cachedAvailableStacks.get(what) != 0L) continue;
                previousKeys.remove();
                if (changedKeys == null) changedKeys = new LinkedHashSet<>();
                changedKeys.add(what);
            }
        }
        gtShanhai$publishChanges(changedKeys);
    }

    @Override
    public void gtShanhai$recordDelta(AEKey key, long delta) {
        if (key == null || delta == 0L) return;
        // 配置关闭时必须不标脏：原版本来就每 tick 末标脏一次，这里再按写入频率标脏
        // 会让"关闭优化"比原版更慢（每次读写交错都触发全扫），管理员无法有效回滚
        if (!DShanhaiConfig.COMMON.aeStorageDeltaCacheEnabled.get()) return;
        gtShanhai$ensureState();
        this.cachedStacksNeedUpdate = true;
        if (!this.gtShanhai$needsFullSync && this.gtShanhai$dirtyKeys.add(key)
                && this.gtShanhai$dirtyKeys.size() > MAX_DIRTY_KEYS) {
            gtShanhai$invalidateInventory();
        }
    }

    @Unique
    private void gtShanhai$invalidateInventory() {
        this.cachedStacksNeedUpdate = true;
        this.gtShanhai$needsFullSync = true;
        this.gtShanhai$dirtyKeys.clear();
    }

    // addNode/removeNode/refresh*StorageProvider 改变的是挂载的 MEStorage 拓扑结构，不是单个 key 的数量——
    // NetworkStorageDeltaTrackerMixin 只盯 insert/extract，挂载变化不会翻动 cachedStacksNeedUpdate，
    // getCachedInventory() 就会一直吐挂载变化之前的旧快照（AE2 的 NetworkCraftingSimulationState
    // 直接拿 getCachedInventory() 播种合成计划计算，这就是"材料不足"要等别的操作恰好触发一次
    // delta 才会消失的根因）。
    @Inject(method = "addNode", at = @At("TAIL"), remap = false)
    private void gtShanhai$dirtyOnAddNode(CallbackInfo ci) {
        gtShanhai$invalidateInventory();
    }

    @Inject(method = "removeNode", at = @At("TAIL"), remap = false)
    private void gtShanhai$dirtyOnRemoveNode(CallbackInfo ci) {
        gtShanhai$invalidateInventory();
    }

    @Inject(method = "refreshNodeStorageProvider", at = @At("TAIL"), remap = false)
    private void gtShanhai$dirtyOnRefreshNodeProvider(CallbackInfo ci) {
        gtShanhai$invalidateInventory();
    }

    @Inject(method = "refreshGlobalStorageProvider", at = @At("TAIL"), remap = false)
    private void gtShanhai$dirtyOnRefreshGlobalProvider(CallbackInfo ci) {
        gtShanhai$invalidateInventory();
    }

    @Inject(method = "addGlobalStorageProvider", at = @At("TAIL"), remap = false)
    private void gtShanhai$dirtyOnAddGlobalProvider(CallbackInfo ci) {
        gtShanhai$invalidateInventory();
    }

    @Inject(method = "removeGlobalStorageProvider", at = @At("TAIL"), remap = false)
    private void gtShanhai$dirtyOnRemoveGlobalProvider(CallbackInfo ci) {
        gtShanhai$invalidateInventory();
    }

    @Unique
    private void gtShanhai$publishRevision(Set<AEKey> changedKeys) {
        gtShanhai$ensureState();
        if (changedKeys == null || changedKeys.isEmpty()) {
            this.gtShanhai$lastChangedKeys = Collections.emptySet();
            return;
        }
        this.gtShanhai$inventoryRevision++;
        this.gtShanhai$lastChangedKeys = Collections.unmodifiableSet(changedKeys);
    }

    @Unique
    private void gtShanhai$publishChanges(Set<AEKey> changedKeys) {
        gtShanhai$publishRevision(changedKeys);
        if (changedKeys != null && !this.interestManager.isEmpty()) {
            for (AEKey key : changedKeys) postWatcherUpdate(key, this.cachedAvailableAmounts.getLong(key));
        }
    }

    @Override
    public boolean gtShanhai$isInventorySnapshotCurrent() {
        return DShanhaiConfig.COMMON.aeStorageDeltaCacheEnabled.get() && !this.cachedStacksNeedUpdate;
    }

    @Override
    public long gtShanhai$getInventoryRevision() {
        gtShanhai$ensureState();
        return gtShanhai$inventoryRevision;
    }

    @Override
    public Set<AEKey> gtShanhai$getLastChangedKeys() {
        gtShanhai$ensureState();
        return gtShanhai$lastChangedKeys;
    }
}
