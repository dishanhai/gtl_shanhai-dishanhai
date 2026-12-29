package com.dishanhai.gt_shanhai.common.recipe;

import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayInventory;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Arrays;
import java.util.function.Predicate;

/** Resolve both piggy templates at recipe load, after startup scripts and item registration. */
public final class PiggyPackageOutput {
    private static final ResourceLocation OLD = ResourceLocation.parse("gtladditions:light_hunter_space_station");
    private static final String HUB = "gtladditions:subspace_corridor_hub_industrial_array";
    private static final ResourceLocation NEXUS =
            ResourceLocation.parse("gtladditions:subspace_corridor_nexus_industrial_array");

    private PiggyPackageOutput() {}

    public static JsonObject adapt(ResourceLocation id, JsonObject recipe) {
        return adapt(id, recipe, key -> ForgeRegistries.ITEMS.containsKey(key));
    }

    static JsonObject adapt(ResourceLocation id, JsonObject recipe, Predicate<ResourceLocation> registered) {
        if (!"assembler/piggy_big_package".equals(id.getPath())
                || !("gt_shanhai".equals(id.getNamespace()) || "dishanhai".equals(id.getNamespace()))
                || !registered.test(NEXUS) || registered.test(OLD)) return recipe;
        var disk = diskIngredient(recipe);
        if (disk == null || !(disk.get("nbt") instanceof JsonPrimitive nbt) || !nbt.isString()) return recipe;
        CompoundTag template;
        try {
            template = TagParser.parseTag(nbt.getAsString());
        } catch (CommandSyntaxException malformed) {
            return recipe;
        }
        if (!replaceControllers(template)) return recipe;
        JsonObject copy = recipe.deepCopy();
        diskIngredient(copy).addProperty("nbt", template.toString());
        return copy;
    }

    private static JsonObject diskIngredient(JsonObject recipe) {
        if (!new JsonPrimitive("gtceu:assembler").equals(recipe.get("type"))
                || !(recipe.get("outputs") instanceof JsonObject outputs)
                || !(outputs.get("item") instanceof JsonArray items) || items.size() != 1
                || !(items.get(0) instanceof JsonObject slot)
                || !(slot.get("content") instanceof JsonObject content)
                || !(content.get("ingredient") instanceof JsonObject ingredient)
                || !new JsonPrimitive("forge:nbt").equals(ingredient.get("type"))
                || !new JsonPrimitive("gt_shanhai:super_disk_array").equals(ingredient.get("item"))) return null;
        return ingredient;
    }

    private static boolean replaceControllers(CompoundTag template) {
        if (template.contains(SuperDiskArrayInventory.TAG_RUNTIME_UUID)
                || !template.hasUUID(SuperDiskArrayInventory.TAG_UUID)) return false;
        var keys = template.getList("keys", Tag.TAG_COMPOUND);
        long[] amounts = template.getLongArray("amts");
        if (keys.size() != amounts.length || keys.size() != template.getLong("ic")) return false;

        // Only plain item keys participate. Preserve all other keys, including nested AE2 records.
        ListTag updated = new ListTag();
        int controller = -1;
        boolean changed = false;
        for (int i = 0; i < keys.size(); i++) {
            var key = keys.getCompound(i);
            long count = amounts[i];
            String id = key.getString("id");
            if (key.size() == 2 && "ae2:i".equals(key.getString("#c"))
                    && (OLD.toString().equals(id) || HUB.equals(id) || NEXUS.toString().equals(id))) {
                if (count <= 0) return false;
                changed |= !NEXUS.toString().equals(id);
                if (controller >= 0) {
                    if (Long.MAX_VALUE - amounts[controller] < count) return false;
                    amounts[controller] += count;
                    continue;
                }
                controller = updated.size();
                key.putString("id", NEXUS.toString());
            }
            amounts[updated.size()] = count;
            updated.add(key);
        }
        if (!changed) return false;
        template.put("keys", updated);
        template.putLongArray("amts", Arrays.copyOf(amounts, updated.size()));
        template.putLong("ic", updated.size());
        if (updated.size() != keys.size()) {
            var lore = template.getCompound("display").getList("Lore", Tag.TAG_STRING);
            for (int i = 0; i < lore.size(); i++) {
                var line = lore.getString(i);
                lore.set(i, StringTag.valueOf(line.replace("§e" + keys.size() + "§7", "§e" + updated.size() + "§7")));
            }
        }
        template.putUUID(SuperDiskArrayInventory.TAG_UUID, SuperDiskArrayInventory.generateDeterministicUUID(template));
        return true;
    }
}
