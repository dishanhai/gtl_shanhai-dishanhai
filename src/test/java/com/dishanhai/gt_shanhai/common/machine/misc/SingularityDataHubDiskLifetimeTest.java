package com.dishanhai.gt_shanhai.common.machine.misc;

import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayItem;
import com.dishanhai.gt_shanhai.common.item.VirtualCellStorage;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SingularityDataHubDiskLifetimeTest {
    @Test
    void oldSlotRuntimeFlushesItsOwnCarrierRatherThanAReplacement() {
        var oldCarrier = new ItemStack(Items.STICK);
        var replacement = oldCarrier.copy();
        var virtualCell = new VirtualCellStorage(SuperDiskArrayItem.TYPE_ITEM, 2048, oldCarrier, 0);
        virtualCell.markDirty();
        var owned = new SingularityDataHubMachine.DiskRuntime(oldCarrier, null, List.of(virtualCell));

        assertTrue(owned.matches(oldCarrier));
        assertFalse(owned.matches(replacement));
        owned.persist();

        var stored = oldCarrier.getTag().getList(SuperDiskArrayItem.TAG_VIRTUAL_CELLS, Tag.TAG_COMPOUND);
        assertEquals(1, stored.size());
        assertEquals(2048, stored.getCompound(0).getLong(SuperDiskArrayItem.TAG_BYTES));
        assertFalse(virtualCell.isDirty());
        assertFalse(replacement.hasTag());
    }
}
