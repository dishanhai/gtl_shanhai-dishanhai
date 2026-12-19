// Author: dishanhai
package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.jei.series.SeriesRegistry;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.common.gui.JeiTooltip;
import mezz.jei.gui.overlay.ingredients.IngredientGridTooltipHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IngredientGridTooltipHelper.class, remap = false)
public abstract class JeiSeriesTooltipAliasesMixin {
    @Inject(method = "addIngredientAliasesToTooltip", at = @At("HEAD"), cancellable = true, require = 0)
    private <T> void gtShanhai$compactAliases(JeiTooltip tooltip, ITypedIngredient<T> ingredient,
                                             IIngredientManager manager, CallbackInfo ci) {
        if (!(ingredient.getIngredient() instanceof ItemStack stack)) return;
        var options = ShanhaiUiClientConfig.SERIES_TOOLTIP.settings();
        if (!options.themed() || !options.compactCompatibility() || stack.isEmpty()) return;
        var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id == null || SeriesRegistry.INSTANCE.memberships(id).isEmpty()) return;
        var aliases = manager.getIngredientAliases(ingredient);
        if (!aliases.isEmpty()) {
            tooltip.add(Component.translatable("jei.tooltip.item.search.aliases")
                    .append(" ").append(String.join(" · ", aliases)).withStyle(ChatFormatting.GRAY));
        }
        ci.cancel();
    }
}
