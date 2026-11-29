package com.dishanhai.gt_shanhai.mixin.accessor;

import com.gregtechceu.gtceu.integration.ae2.machine.MEOutputBusPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.MEOutputHatchPartMachine;
import com.gregtechceu.gtceu.integration.ae2.utils.KeyStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = { MEOutputBusPartMachine.class, MEOutputHatchPartMachine.class }, remap = false)
public interface StellarAeOutputBufferAccessor {
    @Accessor("internalBuffer")
    KeyStorage gtShanhai$stellarOutputBuffer();
}
