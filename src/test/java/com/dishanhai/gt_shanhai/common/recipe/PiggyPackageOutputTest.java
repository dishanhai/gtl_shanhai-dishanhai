package com.dishanhai.gt_shanhai.common.recipe;

import com.dishanhai.gt_shanhai.common.item.SuperDiskArrayInventory;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class PiggyPackageOutputTest {
    private static final ResourceLocation BUILTIN = ResourceLocation.parse("gt_shanhai:assembler/piggy_big_package");
    private static final ResourceLocation SCRIPT = ResourceLocation.parse("dishanhai:assembler/piggy_big_package");
    private static final ResourceLocation NEXUS =
            ResourceLocation.parse("gtladditions:subspace_corridor_nexus_industrial_array");
    private static final String HUNTER = "gtladditions:light_hunter_space_station";
    private static final String HUB = "gtladditions:subspace_corridor_hub_industrial_array";

    @Test
    void packagedTemplatePreservesEveryAmountAndDoesNotEnableDisabledRecipe() throws Exception {
        var recipe = template();
        var before = readDisk(recipe);
        var result = PiggyPackageOutput.adapt(BUILTIN, recipe, NEXUS::equals);
        var after = readDisk(result);
        assertEquals(template(), recipe);
        assertEquals(recipe.get("conditions"), result.get("conditions"));
        assertEquals(115, after.getLong("ic"));
        assertEquals(2, after.getLongArray("amts")[46]);
        assertEquals(HUNTER, before.getList("keys", Tag.TAG_COMPOUND).getCompound(46).getString("id"));
        before.getList("keys", Tag.TAG_COMPOUND).getCompound(46).putString("id", NEXUS.toString());
        assertNotEquals(before.getUUID("shanhai_sda_uuid"), after.getUUID("shanhai_sda_uuid"));
        before.putUUID("shanhai_sda_uuid", SuperDiskArrayInventory.generateDeterministicUUID(before));
        assertEquals(before, after);
        assertSame(result, PiggyPackageOutput.adapt(BUILTIN, result, NEXUS::equals));
    }

    @Test
    void subspaceScriptCombinesBothStationsWithoutLosingAdjacentItemsOrTaggedKeys() throws Exception {
        var recipe = template();
        var disk = readDisk(recipe);
        var keys = disk.getList("keys", Tag.TAG_COMPOUND);
        var amounts = disk.getLongArray("amts");
        keys.getCompound(45).putString("id", HUB);
        amounts[45] = amounts[46] = 1;
        keys.getCompound(44).putString("id", HUNTER);
        keys.getCompound(44).put("tag", new CompoundTag());
        disk.putLongArray("amts", amounts);
        output(recipe).addProperty("type", "gtceu:sized");
        output(recipe).remove("actualAmount");
        output(recipe).addProperty("count", 1);
        setDisk(recipe, disk);
        var result = readDisk(PiggyPackageOutput.adapt(SCRIPT, recipe, NEXUS::equals));
        var migrated = result.getList("keys", Tag.TAG_COMPOUND);
        assertEquals(114, migrated.size());
        assertEquals(114, result.getLong("ic"));
        assertEquals(keys.get(44), migrated.get(44));
        assertEquals(NEXUS.toString(), migrated.getCompound(45).getString("id"));
        assertEquals(2, result.getLongArray("amts")[45]);
        assertEquals(keys.get(47), migrated.get(46));
        assertEquals(amounts[47], result.getLongArray("amts")[46]);
        assertEquals(Arrays.stream(amounts).sum(), Arrays.stream(result.getLongArray("amts")).sum());
        assertTrue(result.getCompound("display").getList("Lore", Tag.TAG_STRING).getString(2).contains("§e114§7"));
    }

    @Test
    void legacyRegistryAndOtherRecipeIdsKeepTheOriginal() throws IOException {
        var recipe = template();
        assertSame(recipe, PiggyPackageOutput.adapt(BUILTIN, recipe, key -> false));
        assertSame(recipe, PiggyPackageOutput.adapt(SCRIPT, recipe, key -> true));
        assertSame(recipe, PiggyPackageOutput.adapt(ResourceLocation.parse("user:assembler/piggy_big_package"),
                recipe, key -> fail()));
        assertSame(recipe, PiggyPackageOutput.adapt(ResourceLocation.parse("gt_shanhai:assembler/other"),
                recipe, key -> fail()));
    }

    @Test
    void claimedDisksAndBrokenTemplatesAreNeverRewritten() throws Exception {
        var recipe = template();
        var disk = readDisk(recipe);
        disk.putBoolean(SuperDiskArrayInventory.TAG_RUNTIME_UUID, true);
        setDisk(recipe, disk);
        assertSame(recipe, PiggyPackageOutput.adapt(SCRIPT, recipe, NEXUS::equals));
        disk.remove(SuperDiskArrayInventory.TAG_RUNTIME_UUID);
        disk.remove("amts");
        setDisk(recipe, disk);
        assertSame(recipe, PiggyPackageOutput.adapt(SCRIPT, recipe, NEXUS::equals));
        output(recipe).getAsJsonObject("ingredient").addProperty("nbt", "{");
        assertSame(recipe, PiggyPackageOutput.adapt(SCRIPT, recipe, NEXUS::equals));
    }

    private static JsonObject template() throws IOException {
        return JsonParser.parseString(Files.readString(Path.of(
                "src/main/resources/data/gt_shanhai/recipes/assembler/piggy_big_package.json"))).getAsJsonObject();
    }

    private static JsonObject output(JsonObject recipe) {
        return recipe.getAsJsonObject("outputs").getAsJsonArray("item").get(0).getAsJsonObject().getAsJsonObject("content");
    }

    private static CompoundTag readDisk(JsonObject recipe) throws Exception {
        return TagParser.parseTag(output(recipe).getAsJsonObject("ingredient").get("nbt").getAsString());
    }

    private static void setDisk(JsonObject recipe, CompoundTag disk) {
        output(recipe).getAsJsonObject("ingredient").addProperty("nbt", disk.toString());
    }
}
