package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import java.util.Iterator;
import org.jetbrains.annotations.Nullable;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/** 山海：庫原件的唯讀視圖與權威租約；執行材料仍由星律保存。 */
public interface StellarCloudSource {
    record Entry(UUID id, ItemStack original, CompoundTag configuration) {}
    String sourceId();
    /** A server-thread view scoped to one poll after checking grid, library and runtime identity. */
    interface Poll {
        void refreshClassification();
        long revision();
        /** Negative means that ownership must be checked directly on every poll. */
        default long leaseRevision() { return -1L; }
        Iterator<UUID> candidates(Set<String> recipeTypes);
        @Nullable Entry entry(UUID entryId);
        boolean owns(UUID entryId);
        boolean claim(UUID entryId);
    }

    @Nullable Poll openPoll(UUID executorId);
    boolean owns(UUID executorId, UUID entryId);
    Predicate<UUID> checkOwnership(UUID executorId);
    void release(UUID executorId, UUID entryId);
    default CompoundTag saveBinding() { return new CompoundTag(); }
    default void loadBinding(CompoundTag binding) {}
    default void unload() {}
    /** 呼叫端先完成所有材料的安全收尾，才能刪除執行端。 */
    default void removed() { unload(); }
}
