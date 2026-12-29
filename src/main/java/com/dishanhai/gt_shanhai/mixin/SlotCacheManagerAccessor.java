package com.dishanhai.gt_shanhai.mixin;

import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import net.minecraft.world.item.ItemStack;

import org.gtlcore.gtlcore.integration.ae2.handler.SlotCacheManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = SlotCacheManager.class, remap = false)
public interface SlotCacheManagerAccessor {

    @Accessor("itemBestMatchCache")
    Object2ObjectMap<?, ?> gtShanhai$getItemBestMatchCache();

    @Accessor("fluidBestMatchCache")
    Object2ObjectMap<?, ?> gtShanhai$getFluidBestMatchCache();

    @Accessor("circuitCache")
    void gtShanhai$setCircuitCacheRaw(int circuitCache);

    @Accessor("circuitStack")
    void gtShanhai$setCircuitStackRaw(ItemStack circuitStack);
}
