package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeScene;
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeTheme;
import com.dishanhai.gt_shanhai.integration.jei.AsteriaJeiView;
import mezz.jei.api.recipe.category.IRecipeCategory;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mezz.jei.api.gui.drawable.IScalableDrawable;
import mezz.jei.library.gui.recipes.RecipeLayout;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = RecipeLayout.class, remap = false)
abstract class StarLiftingJeiCardMixin {
    @Shadow @Final private Object recipe;

    @ModifyVariable(method = "create", at = @At("HEAD"), argsOnly = true, index = 2)
    private static Object shanhai$collectionLayout(Object value, IRecipeCategory<?> category) {
        return value instanceof GTRecipeWrapper ? AsteriaJeiView.layout(category.getRecipeType(), value) : value;
    }

    @WrapOperation(method = "drawRecipe", at = @At(value = "INVOKE",
            target = "Lmezz/jei/api/gui/drawable/IScalableDrawable;draw(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/Rect2i;)V"))
    private void shanhai$drawEngineeringCard(IScalableDrawable background, GuiGraphics graphics,
                                            Rect2i area, Operation<Void> original) {
        var theme = recipe instanceof GTRecipeWrapper wrapper ? EngineeringRecipeTheme.forType(AsteriaJeiView.displayType(wrapper)) : null;
        if (theme != null) {
            if (theme.millennium()) return; // Its glass card includes the rim.
            if (!EngineeringRecipeScene.isPage(graphics)) {
                graphics.fill(area.getX(), area.getY(), area.getX() + area.getWidth(), area.getY() + area.getHeight(), 0xff0b1424);
            }
            graphics.renderOutline(area.getX(), area.getY(), area.getWidth(), area.getHeight(), 0x6265849c);
            return;
        }
        original.call(background, graphics, area);
    }
}
