package com.dishanhai.gt_shanhai.client.renderer.item;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineModuleBase;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** KubeJS 的资源包优先于模组资源。用独立模型让原版按新动画的轮廓生成侧面。 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MatterModuleModels {
    private MatterModuleModels() {}

    private static ResourceLocation model(ResourceLocation item) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, "item/matter_module/" + item.getPath());
    }

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional event) {
        for (String id : PrimordialOmegaEngineModuleBase.registeredModuleIds()) {
            event.register(model(new ResourceLocation(id)));
        }
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (String id : PrimordialOmegaEngineModuleBase.registeredModuleIds()) {
            var item = new ResourceLocation(id);
            var inventory = new ModelResourceLocation(item, "inventory");
            BakedModel original = models.get(inventory);
            if (original == null || original.isCustomRenderer() || original.isGui3d()) continue;
            if (!originalTexture(item.getPath()).equals(original.getParticleIcon(ModelData.EMPTY).contents().name())) continue;

            var key = model(item);
            BakedModel replacement = models.get(key);
            if (replacement != null && key.equals(replacement.getParticleIcon(ModelData.EMPTY).contents().name())) {
                models.put(inventory, replacement);
            }
        }
    }

    // 只替换 KJS 注册的默认贴图，保留指向其他资源的自定义模型。
    private static ResourceLocation originalTexture(String id) {
        String name = switch (id) {
            case "wzcz1" -> "wzmk1";
            case "wzcz3" -> "wzmk3";
            case "create_mk" -> "czmk";
            default -> id;
        };
        return new ResourceLocation("dishanhai_item", "item/" + name);
    }
}
