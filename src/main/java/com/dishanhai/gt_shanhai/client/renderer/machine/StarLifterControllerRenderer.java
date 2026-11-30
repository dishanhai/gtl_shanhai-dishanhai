package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterRelief;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterControllerMachine;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.client.renderer.machine.WorkableCasingMachineRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Keeps the GT cube and operating overlay on the block atlas. */
public final class StarLifterControllerRenderer extends WorkableCasingMachineRenderer {
    private static final ResourceLocation BASE = sprite("socket", 1);
    private static final ResourceLocation[] SIDES = tiers("controller_side");
    private static final ResourceLocation[] FRONTS = tiers("controller");
    private static final ResourceLocation[] TOPS = tiers("controller_top");
    private static final ResourceLocation[] BOTTOMS = tiers("controller_bottom");
    private final WorkableCasingMachineRenderer upgraded = new WorkableCasingMachineRenderer(BASE,
            new ResourceLocation("gt_shanhai", "block/star_lifter/controller_status"));
    private record Variant(BakedQuad quad, TextureAtlasSprite sprite) {}
    private final ConcurrentHashMap<Variant, List<BakedQuad>> variants = new ConcurrentHashMap<>();
    private volatile TextureAtlasSprite baseSprite;

    public StarLifterControllerRenderer() {
        super(BASE, new ResourceLocation("gt_shanhai", "block/star_lifter/controller_original"));
    }

    private static ResourceLocation[] tiers(String face) {
        return new ResourceLocation[] {sprite(face, 1), sprite(face, 2), sprite(face, 3), sprite(face, 4)};
    }

    private static ResourceLocation sprite(String face, int tier) {
        return new ResourceLocation("gt_shanhai", "block/star_lifter/" + face + (tier == 1 ? "" : "_" + tier));
    }

    @Override
    public void onPrepareTextureAtlas(ResourceLocation atlas, Consumer<ResourceLocation> sprite) {
        super.onPrepareTextureAtlas(atlas, sprite);
        upgraded.onPrepareTextureAtlas(atlas, sprite);
    }

    @Override
    public void renderMachine(List<BakedQuad> quads, MachineDefinition definition, MetaMachine machine, Direction front,
                              Direction side, RandomSource random, Direction modelFacing, ModelState transform) {
        int tier = machine instanceof StarLifterControllerMachine controller ? controller.materialTier() : 1;
        if (tier == 1) {
            super.renderMachine(quads, definition, machine, front, side, random, modelFacing, transform);
            return;
        }
        int start = quads.size();
        upgraded.renderMachine(quads, definition, machine, front, side, random, modelFacing, transform);
        if (side == null) return;
        var sprites = side == front ? FRONTS : switch (side) {
            case UP -> TOPS;
            case DOWN -> BOTTOMS;
            default -> SIDES;
        };
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var base = atlas.apply(BASE);
        if (baseSprite != base) {
            variants.clear();
            baseSprite = base;
        }
        var target = atlas.apply(sprites[tier - 1]);
        String profile = side == front ? "controller" : side.getAxis().isVertical() ? "cap" : "armor";
        for (int i = quads.size() - 1; i >= start; i--) {
            var quad = quads.get(i);
            if (quad.getSprite() != base) continue;
            var baked = variants.computeIfAbsent(new Variant(quad, target),
                    key -> StarLifterRelief.bakePanel(key.quad, key.sprite, profile, tier));
            quads.remove(i);
            quads.addAll(i, baked);
        }
    }
}
