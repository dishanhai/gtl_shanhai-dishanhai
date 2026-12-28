// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import me.jellysquid.mods.sodium.client.render.chunk.RenderSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Invoker;

@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.render.chunk.RenderSectionManager", remap = false)
public interface HelioliftEmbeddiumSectionsAccessor {
    @Invoker("getRenderSection")
    RenderSection gtShanhai$section(int x, int y, int z);
}
