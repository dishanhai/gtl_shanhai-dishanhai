package com.dishanhai.gt_shanhai.integration.jei;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.pack.DShanhaiPackRegistry;
import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayInventory;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.registration.IExtraIngredientRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** JEI entry point for SDA packs and the read-only Heliolift catalogue. */
@JeiPlugin
public class DShanhaiJEIPlugin implements IModPlugin {

    private static final ResourceLocation UID = new ResourceLocation(GTDishanhaiMod.MOD_ID, "sda_jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        HelioliftJeiCategory.registerCategories(registration);
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        HelioliftJeiCategory.registerRecipes(registration);
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        HelioliftJeiCategory.registerCatalysts(registration);
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        // 已认领 SDA 按 UUID 区分；无 UUID 的基础展示模板额外按电量区分。
        registration.registerSubtypeInterpreter(
                VanillaTypes.ITEM_STACK,
                net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                        new ResourceLocation("gt_shanhai", "super_disk_array")),
                (ingredient, context) -> {
                    var tag = ingredient.getTag();
                    return SuperDiskArrayInventory.getJeiSubtypeKey(tag);
                }
        );
    }

    @Override
    public void registerExtraIngredients(IExtraIngredientRegistration registration) {
        // 注册 SDA 包本身到 JEI 物品列表
        var packs = DShanhaiPackRegistry.getAll();
        if (packs != null && !packs.isEmpty()) {
            Map<String, ItemStack> uniqueStacks = new LinkedHashMap<>();
            packs.stream()
                    .map(pack -> {
                        try {
                            // 使用 pack 的 NBT 字符串构建 SDA ItemStack
                            String nbt = pack.nbt();
                            if (nbt == null || nbt.isEmpty()) return ItemStack.EMPTY;

                            // 解析 NBT 并创建 ItemStack
                            net.minecraft.nbt.CompoundTag tag = net.minecraft.nbt.TagParser.parseTag(nbt);
                            ItemStack stack = new ItemStack(
                                    net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(
                                            new ResourceLocation("gt_shanhai", "super_disk_array")));
                            stack.setTag(tag);
                            return stack;
                        } catch (Exception e) {
                            return ItemStack.EMPTY;
                        }
                    })
                    .filter(stack -> !stack.isEmpty())
                    .forEach(stack -> uniqueStacks.put(getSdaSubtypeKey(stack), stack));
            List<ItemStack> sdaPackStacks = uniqueStacks.values().stream().collect(Collectors.toList());

            if (!sdaPackStacks.isEmpty()) {
                registration.addExtraIngredients(VanillaTypes.ITEM_STACK, sdaPackStacks);
            }
        }
    }

    private static String getSdaSubtypeKey(ItemStack stack) {
        return SuperDiskArrayInventory.getJeiSubtypeKey(stack.getTag());
    }
}
