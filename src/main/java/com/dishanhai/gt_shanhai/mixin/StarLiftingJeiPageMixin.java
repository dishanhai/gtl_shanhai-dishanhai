package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeScene;
import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeTheme;
import com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeWrapper;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import mezz.jei.api.gui.IRecipeLayoutDrawable;
import mezz.jei.common.gui.elements.DrawableNineSliceTexture;
import mezz.jei.common.util.ImmutableRect2i;
import mezz.jei.gui.elements.GuiIconButton;
import mezz.jei.gui.recipes.IRecipeGuiLogic;
import mezz.jei.gui.recipes.RecipeGuiLayouts;
import mezz.jei.gui.recipes.RecipesGui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.Rect2i;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = RecipesGui.class, remap = false)
abstract class StarLiftingJeiPageMixin {
    @Shadow @Final private IRecipeGuiLogic logic;
    @Shadow @Final private RecipeGuiLayouts layouts;
    @Shadow @Final private GuiIconButton previousPage;
    @Unique private ImmutableRect2i shanhai$lastArea;
    @Unique private IRecipeLayoutDrawable<?> shanhai$firstLayout;
    @Unique private IRecipeLayoutDrawable<?> shanhai$lastLayout;
    @Unique private Rect2i shanhai$mask;
    @Unique private EngineeringRecipeScene.IdentityPlacement shanhai$identity;

    @WrapOperation(method = {"render", "m_88315_"}, at = @At(value = "INVOKE",
            target = "Lmezz/jei/common/gui/elements/DrawableNineSliceTexture;draw(Lnet/minecraft/client/gui/GuiGraphics;Lmezz/jei/common/util/ImmutableRect2i;)V"))
    private void shanhai$drawEngineeringPage(DrawableNineSliceTexture background, GuiGraphics graphics,
                                             ImmutableRect2i area, Operation<Void> original, GuiGraphics frame,
                                             int mouseX, int mouseY, float partialTick) {
        var category = logic.getSelectedRecipeCategory();
        var type = category == null ? null : category.getRecipeType();
        boolean engineeringCategory = type != null && GTRecipeWrapper.class.isAssignableFrom(type.getRecipeClass());
        var theme = engineeringCategory ? EngineeringRecipeTheme.forType(type.getUid()) : null;
        var brand = engineeringCategory ? BrandRegistry.forRecipe(type.getUid()) : null;
        if (theme == null && brand == null) {
            original.call(background, graphics, area);
            return;
        }
        var visible = ((JeiRecipeGuiLayoutsAccessor) layouts).shanhai$visibleLayouts();
        var first = visible.isEmpty() ? null : visible.getFirst().getRecipeLayout();
        var last = visible.isEmpty() ? null : visible.getLast().getRecipeLayout();
        if (shanhai$lastArea != area || shanhai$firstLayout != first || shanhai$lastLayout != last) {
            shanhai$lastArea = area;
            shanhai$firstLayout = first;
            shanhai$lastLayout = last;
            var pager = previousPage.getArea();
            int bottom = area.y() + area.height();
            var firstCard = first == null ? null : first.getRectWithBorder();
            var lastCard = last == null ? null : last == first ? firstCard : last.getRectWithBorder();
            int firstY = firstCard == null ? bottom : firstCard.getY();
            int lastY = lastCard == null ? bottom : lastCard.getY() + lastCard.getHeight();
            shanhai$mask = firstCard == null ? null : new Rect2i(area.x(), firstY, area.width(), lastY - firstY);
            int above = pager.y() + pager.height();
            shanhai$identity = theme != null && theme.asteria()
                    ? EngineeringRecipeScene.IdentityPlacement.asteria(above, firstY, lastY, bottom)
                    : EngineeringRecipeScene.IdentityPlacement.inGaps(above, firstY, lastY, bottom);
        }
        if (theme == null) {
            original.call(background, graphics, area);
            if (shanhai$identity != null) {
                BrandClient.drawIdentity(graphics, brand, area.x() + 8, shanhai$identity.y(), area.width() - 16, 1);
            }
            return;
        }
        var recipe = first == null ? null : first.getRecipe();
        EngineeringRecipeScene.page(graphics, theme, recipe instanceof GTRecipeWrapper wrapper ? wrapper.recipe : null,
                mouseX, mouseY, false, shanhai$mask, null);
        if (theme.millennium() || theme.asteria()) {
            int x = area.x(), y = area.y(), right = x + area.width(), bottom = y + area.height();
            if (theme.asteria()) graphics.fillGradient(x, y, right, bottom, 0x3a081226, 0x24040914);
            else graphics.fillGradient(x, y, right, bottom, 0x92081226, 0x5c040914);
            graphics.fill(x, y, right, y + 1, 0x8a000000 | theme.accent());
            graphics.fill(x, bottom - 1, right, bottom, 0x52000000 | theme.accent());
        } else graphics.renderOutline(area.x(), area.y(), area.width(), area.height(), 0x7065849c);
        if (shanhai$identity != null) {
            EngineeringRecipeScene.identity(graphics, theme, area.x() + 8, shanhai$identity.y(), area.width() - 16,
                    shanhai$identity.compact());
        }
    }

    @Inject(method = {"render", "m_88315_"}, at = @At("RETURN"))
    private void shanhai$finishEngineeringPage(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        EngineeringRecipeScene.endPage();
    }
}
