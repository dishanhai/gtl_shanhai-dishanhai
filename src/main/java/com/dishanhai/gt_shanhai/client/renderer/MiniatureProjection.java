package com.dishanhai.gt_shanhai.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.CompositeModel;
import net.minecraftforge.client.model.data.ModelData;

/** The pedestal already belongs to the chunk. Resolve only the projection from the current resource pack. */
public final class MiniatureProjection {
    private final ModelResourceLocation item;

    public MiniatureProjection(ResourceLocation block) {
        item = new ModelResourceLocation(block, "inventory");
    }

    /** Only opt in when the item's model still supplies both parts. Respect resource pack replacements. */
    public void useItemRenderer(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        if (models.get(item) instanceof CompositeModel.Baked model
                && model.getPart("pedestal") != null && model.getPart("projection") != null) {
            models.put(item, new DisplayModel(model));
        }
    }

    private static final class DisplayModel extends BakedModelWrapper<CompositeModel.Baked> {
        DisplayModel(CompositeModel.Baked base) { super(base); }

        @Override public boolean isCustomRenderer() { return true; }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            var transformed = originalModel.applyTransform(context, pose, leftHand);
            return transformed == originalModel ? this : transformed;
        }

        CompositeModel.Baked parts() { return originalModel; }
    }

    public void render(PoseStack pose, MultiBufferSource buffers, int overlay) {
        renderPart("projection", pose, buffers, LightTexture.FULL_BRIGHT, overlay);
    }

    public void renderPedestal(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        renderPart("pedestal", pose, buffers, light, overlay);
    }

    private void renderPart(String name, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var game = Minecraft.getInstance();
        BakedModel baked = game.getModelManager().getModel(item);
        if (baked instanceof DisplayModel display) baked = display.parts();
        if (!(baked instanceof CompositeModel.Baked model)) return;
        var part = model.getPart(name);
        if (part == null) return;
        game.getBlockRenderer().getModelRenderer().renderModel(pose.last(),
                buffers.getBuffer(Sheets.solidBlockSheet()), null, part, 1, 1, 1, light, overlay, ModelData.EMPTY, null);
    }
}
