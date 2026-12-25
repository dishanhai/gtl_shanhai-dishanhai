package com.dishanhai.gt_shanhai.client.renderer.item;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.model.IDynamicBakedModel;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.pipeline.QuadBakingVertexConsumer;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.util.List;

/** 世线板的静态字保留在 KJS 原图上。仅在支持动态显示时重绘字面。 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WorldlineGrade {
    // Each 16x16 cell of worldline_grade.png contains only the foreground of the label.
    private static final List<String> TIERS = List.of("ulv", "lv", "mv", "hv", "ev", "iv", "luv", "zpm",
            "uv", "uhv", "uev", "uiv", "uxv", "opv", "max", "eternal");
    private static final ResourceLocation MASK = new ResourceLocation(GTDishanhaiMod.MOD_ID, "textures/gui/worldline_grade.png");
    private static ShaderInstance shader;
    private static final List<RenderType> LAYERS = List.of(RenderType.create("shanhai_worldline_grade",
            DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 2048, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(WorldlineGrade::currentShader))
                    .setTextureState(new RenderStateShard.TextureStateShard(MASK, false, false))
                    .createCompositeState(false)));

    private WorldlineGrade() {}

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) {
        shader = null;
        if (event.getResourceProvider().getResource(MASK).isEmpty()) return;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "worldline_grade"), DefaultVertexFormat.NEW_ENTITY),
                    loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("Using static worldline circuit grades", error);
        }
    }

    private static ShaderInstance currentShader() {
        // Set time when the batch is applied. Different tiers in one draw share only the clock.
        shader.safeGetUniform("Phase").set((Util.getMillis() % 4800L) / 4800f);
        return shader;
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        for (int i = 0; i < TIERS.size(); i++) {
            var key = new ModelResourceLocation(new ResourceLocation("dishanhai", "wl_board_" + TIERS.get(i)), "inventory");
            BakedModel model = event.getModels().get(key);
            if (model != null && !model.isCustomRenderer() && !model.isGui3d() && !(model instanceof Board)) {
                event.getModels().put(key, new Board(model, i));
            }
        }
    }

    // JEI must retain the two passes when it caches item models.
    private static final class Board extends BakedModelWrapper<BakedModel> implements IDynamicBakedModel {
        private final List<BakedModel> passes;

        Board(BakedModel base, int tier) {
            super(base);
            passes = List.of(base, new Lettering(base, tier));
        }

        @Override
        public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            BakedModel transformed = originalModel.applyTransform(context, pose, leftHand);
            return transformed == originalModel ? this : transformed;
        }

        @Override
        public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            List<BakedModel> base = originalModel.getRenderPasses(stack, fabulous);
            if (shader == null || base.size() != 1 || base.get(0) != originalModel) return base;
            var prefs = UiPreferences.configured();
            return prefs.reducedMotion() || prefs.highContrast() ? base : passes;
        }
    }

    private static final class Lettering extends BakedModelWrapper<BakedModel> {
        private final List<BakedQuad> faces;

        Lettering(BakedModel base, int tier) {
            super(base);
            faces = List.of(face(tier, Direction.SOUTH), face(tier, Direction.NORTH));
        }

        @Override
        public List<RenderType> getRenderTypes(ItemStack stack, boolean fabulous) {
            return LAYERS;
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random) {
            return side == null ? faces : List.of();
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                        ModelData data, RenderType type) {
            return getQuads(state, side, random);
        }

        private BakedQuad face(int tier, Direction side) {
            var quad = new QuadBakingVertexConsumer.Buffered();
            quad.setSprite(originalModel.getParticleIcon());
            quad.setShade(false);
            quad.setDirection(side);
            int sign = side.getStepZ();
            // Generated items occupy z=7.5..8.5 texels. Keep both faces just outside the sprite.
            float z = 0.5f + sign * (0.5f / 16f + 1f / 1024f);
            for (int corner = 0; corner < 4; corner++) {
                float x = ((corner < 2) == (sign > 0)) ? 0 : 11 / 16f;
                float y = (corner == 1 || corner == 2) ? 5 / 16f : 0;
                quad.vertex(x, 1 - y, z).color(255, 255, 255, 255)
                        .uv(x, (tier + y) / TIERS.size()).normal(0, 0, sign).endVertex();
            }
            return quad.getQuad();
        }
    }
}
