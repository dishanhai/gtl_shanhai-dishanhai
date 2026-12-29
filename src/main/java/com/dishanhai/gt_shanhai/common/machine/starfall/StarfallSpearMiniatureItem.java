package com.dishanhai.gt_shanhai.common.machine.starfall;

import com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallSpearMiniatureItemRenderer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

import java.util.function.Consumer;

public final class StarfallSpearMiniatureItem extends BlockItem {
    public StarfallSpearMiniatureItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new StarfallSpearMiniatureItemRenderer();
                return renderer;
            }
        });
    }
}
