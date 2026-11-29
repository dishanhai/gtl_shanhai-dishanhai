package com.dishanhai.gt_shanhai.client.renderer.machine;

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

/** Keeps the GT cube and operating overlay on the block atlas. */
public final class StarLifterControllerRenderer extends WorkableCasingMachineRenderer {
    private static final ResourceLocation BASE = sprite("controller_side", 1);
    private static final ResourceLocation[] SIDES = tiers("controller_side");
    private static final ResourceLocation[] FRONTS = tiers("controller");
    private static final ResourceLocation[] TOPS = tiers("controller_top");
    private static final ResourceLocation[] BOTTOMS = tiers("controller_bottom");
    private record Variant(BakedQuad quad, TextureAtlasSprite sprite) {}
    private final ConcurrentHashMap<Variant, BakedQuad> variants = new ConcurrentHashMap<>();
    private volatile TextureAtlasSprite baseSprite;

    public StarLifterControllerRenderer() {
        super(BASE, new ResourceLocation("gt_shanhai", "block/star_lifter/controller_status"));
    }

    private static ResourceLocation[] tiers(String face) {
        return new ResourceLocation[] {sprite(face, 1), sprite(face, 2), sprite(face, 3), sprite(face, 4)};
    }

    private static ResourceLocation sprite(String face, int tier) {
        return new ResourceLocation("gt_shanhai", "block/star_lifter/" + face + (tier == 1 ? "" : "_" + tier));
    }

    @Override
    public void renderMachine(List<BakedQuad> quads, MachineDefinition definition, MetaMachine machine, Direction front,
                              Direction side, RandomSource random, Direction modelFacing, ModelState transform) {
        int start = quads.size();
        super.renderMachine(quads, definition, machine, front, side, random, modelFacing, transform);
        int tier = machine instanceof StarLifterControllerMachine controller ? controller.materialTier() : 1;
        if (side == null) return;
        var sprites = side == front ? FRONTS : switch (side) {
            case UP -> TOPS;
            case DOWN -> BOTTOMS;
            default -> SIDES;
        };
        if (sprites[tier - 1].equals(BASE)) return;
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var base = atlas.apply(BASE);
        if (baseSprite != base) {
            variants.clear();
            baseSprite = base;
        }
        var target = atlas.apply(sprites[tier - 1]);
        for (int i = start; i < quads.size(); i++) {
            var quad = quads.get(i);
            if (quad.getSprite() == base) quads.set(i, variants.computeIfAbsent(new Variant(quad, target),
                    key -> retexture(key.quad, key.sprite)));
        }
    }

    private static BakedQuad retexture(BakedQuad quad, TextureAtlasSprite target) {
        var vertices = quad.getVertices().clone();
        var base = quad.getSprite();
        int stride = vertices.length / 4;
        for (int i = 4; i < vertices.length; i += stride) {
            float u = (Float.intBitsToFloat(vertices[i]) - base.getU0()) / (base.getU1() - base.getU0());
            float v = (Float.intBitsToFloat(vertices[i + 1]) - base.getV0()) / (base.getV1() - base.getV0());
            vertices[i] = Float.floatToRawIntBits(target.getU0() + u * (target.getU1() - target.getU0()));
            vertices[i + 1] = Float.floatToRawIntBits(target.getV0() + v * (target.getV1() - target.getV0()));
        }
        return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), target, quad.isShade(), quad.hasAmbientOcclusion());
    }
}
