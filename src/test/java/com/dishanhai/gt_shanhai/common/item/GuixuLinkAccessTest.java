package com.dishanhai.gt_shanhai.common.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.Event.Result;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GuixuLinkAccessTest {
    @Test
    void deniedBlockCannotFallThroughToLinkModuleUseOn() {
        for (var module : List.of(GuixuHyperdimensionalLinkModuleItem.class,
                GuixuNyarlathotepLinkModuleItem.class, NyarlathotepEchoLinkModuleItem.class)) {
            for (var block : Result.values()) {
                for (var item : Result.values()) {
                    assertEquals(block == Result.DENY ? Result.DENY : item,
                            GuixuLinkAccess.itemUse(module, block, item));
                }
            }
        }
    }

    @Test
    void unrelatedItemsKeepTheirOwnInteractionPolicy() {
        for (var block : Result.values()) {
            for (var item : Result.values()) {
                assertEquals(item, GuixuLinkAccess.itemUse(Item.class, block, item));
                assertEquals(item, GuixuLinkAccess.itemUse(EternalGregTechWorkshopDataModuleItem.class, block, item));
            }
        }
    }

    @Test
    void addressAloneCannotAuthorizeASamePositionReplacement() {
        var binding = new CompoundTag();
        binding.putString("dimension", "minecraft:the_end");
        binding.putLong("position", 42L);
        var host = UUID.randomUUID();
        assertFalse(GuixuLinkAccess.matches(binding, host));
        GuixuLinkAccess.record(binding, host);
        assertTrue(GuixuLinkAccess.matches(binding.copy(), host));
        assertFalse(GuixuLinkAccess.matches(binding.copy(), UUID.randomUUID()));
        binding.putIntArray("sourceInstance", new int[]{1, 2, 3});
        assertFalse(GuixuLinkAccess.matches(binding, host));
    }
}
