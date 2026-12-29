package com.dishanhai.gt_shanhai.mixin;

import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachineBase;
import org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferProxyPartMachine;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 扣料收尾只读代理已经绑定的总成，避免 getBuffer() 触发重新绑定和控制器刷新。 */
@Mixin(value = MEPatternBufferProxyPartMachine.class, remap = false)
public interface MEPatternBufferProxyAccessor {
    @Accessor("buffer")
    @Nullable MEPatternBufferPartMachineBase gtShanhai$getBoundBuffer();
}
