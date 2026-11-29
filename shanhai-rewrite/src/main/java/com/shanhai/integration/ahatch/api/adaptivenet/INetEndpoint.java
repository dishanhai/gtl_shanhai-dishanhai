// Ported from GTMAdvancedHatch (MIT) - https://github.com/xingmot/GTMAdvancedHatch-loom
package com.shanhai.integration.ahatch.api.adaptivenet;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

public interface INetEndpoint {
   ServerLevel getServerLevel();

   BlockPos getBlockPos();

   Supplier<? extends CompoundTag> getData();

   boolean encodeData(CompoundTag tag);

   boolean isEndpointRemoved();
}
