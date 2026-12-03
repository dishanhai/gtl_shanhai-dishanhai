package com.dishanhai.gt_shanhai.common.recipe;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinaryArchive;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinarySchema;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.crafting.CraftingHelper;
import net.minecraftforge.common.crafting.conditions.ICondition;
import net.minecraftforge.fml.loading.FMLPaths;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DShanhaiRecipeEnabledConditionTest {
    private static final ResourceLocation LEGACY_ID = new ResourceLocation("dishanhai", "test_placeholder");

    public static void main(String[] args) throws Exception {
        DShanhaiRecipeEnabledConditionTest test = new DShanhaiRecipeEnabledConditionTest();
        test.missingOverrideKeepsDefaultDisabled();
        test.configOverridesTheDefault();
        test.serializerPreservesIdAndDefault();
        test.forgeRejectsDisabledRecipeBeforeParsing();
        test.jsonStatisticsRespectsRecipeOverride();
        test.jsonFailureHintNamesMissingItemAndFluid();
        test.jsonFailureHintReportsUnknownRecipeType();
        test.jsonFailureHintFallsBackWhenIdsResolve();
    }

    @Test
    void missingOverrideKeepsDefaultDisabled() {
        assertFalse(DShanhaiRecipeEnabledCondition.isEnabled(LEGACY_ID, false, new JsonObject()));
        assertTrue(DShanhaiRecipeEnabledCondition.isEnabled(LEGACY_ID, true, new JsonObject()));
    }

    @Test
    void configOverridesTheDefault() {
        JsonObject config = new JsonObject();
        config.addProperty("test_placeholder", true);
        assertTrue(DShanhaiRecipeEnabledCondition.isEnabled(LEGACY_ID, false, config));

        config.addProperty("dishanhai:test_placeholder", false);
        assertFalse(DShanhaiRecipeEnabledCondition.isEnabled(LEGACY_ID, false, config));
    }

    @Test
    void serializerPreservesIdAndDefault() {
        JsonObject json = new JsonObject();
        DShanhaiRecipeEnabledCondition.Serializer.INSTANCE.write(
                json, new DShanhaiRecipeEnabledCondition(LEGACY_ID, false));

        assertTrue(json.has("recipeId"));
        assertFalse(json.get("defaultEnabled").getAsBoolean());
        DShanhaiRecipeEnabledCondition restored =
                DShanhaiRecipeEnabledCondition.Serializer.INSTANCE.read(json);
        JsonObject encodedAgain = new JsonObject();
        DShanhaiRecipeEnabledCondition.Serializer.INSTANCE.write(encodedAgain, restored);
        assertEquals(json, encodedAgain);
    }

    @Test
    void forgeRejectsDisabledRecipeBeforeParsing() throws Exception {
        FMLPaths.loadAbsolutePaths(Path.of("build", "test-game-dir"));
        CraftingHelper.register(DShanhaiRecipeEnabledCondition.Serializer.INSTANCE);

        try (var input = Objects.requireNonNull(getClass().getResourceAsStream("/data/gt_shanhai/recipe_binary/recipes.bin"))) {
            var archive = RecipeBinaryArchive.decode(RecipeBinaryArchive.readBytes(input), RecipeBinarySchema.ADAPTER);
            var recipe = archive.read(Objects.requireNonNull(archive.find("gt_shanhai:assembler/test_placeholder/test_placeholder")));
            assertFalse(CraftingHelper.processConditions(recipe, "conditions", ICondition.IContext.EMPTY));
        }
    }

    @Test
    void jsonStatisticsRespectsRecipeOverride() {
        JsonObject recipe = JsonParser.parseString("""
                {"conditions":[{"type":"gt_shanhai:recipe_enabled",
                "recipeId":"dishanhai:test_placeholder","defaultEnabled":false}]}
                """).getAsJsonObject();
        assertTrue(DShanhaiJsonRecipeStats.isDisabled(recipe, new JsonObject()));

        JsonObject enabledConfig = new JsonObject();
        enabledConfig.addProperty("test_placeholder", true);
        assertFalse(DShanhaiJsonRecipeStats.isDisabled(recipe, enabledConfig));
        assertEquals(
                "gt_shanhai:assembler/test_placeholder [dishanhai:test_placeholder]",
                DShanhaiJsonRecipeStats.disabledLabel(
                        "gt_shanhai:assembler/test_placeholder", recipe));
    }

    @Test
    void jsonFailureHintNamesMissingItemAndFluid() {
        JsonObject recipe = JsonParser.parseString("""
                {"type":"gtceu:electric_implosion_compressor",
                 "inputs":{"item":[{"content":{"ingredient":{"item":"4x kubejs:quantum_chromodynamic_charge"}}}],
                           "fluid":[{"content":{"value":[{"fluid":"gtceu:missing_plasma"}]}}]},
                 "outputs":{"item":[{"content":{"ingredient":{"item":"dishanhai:quantum_chromodynamic_charge_super"}}}]}}
                """).getAsJsonObject();
        String hint = DShanhaiJsonRecipeStats.explainLoadFailure(
                recipe,
                "gtceu:electric_implosion_compressor",
                id -> "kubejs:quantum_chromodynamic_charge".equals(id),
                id -> false,
                id -> true);
        assertTrue(hint.contains("未知物品 dishanhai:quantum_chromodynamic_charge_super"));
        assertFalse(hint.contains("kubejs:quantum_chromodynamic_charge"));
        assertTrue(hint.contains("未知流体 gtceu:missing_plasma"));
        assertFalse(hint.contains("未知配方类型"));
    }

    @Test
    void jsonFailureHintReportsUnknownRecipeType() {
        JsonObject recipe = JsonParser.parseString("{\"type\":\"gtceu:no_such_machine\"}").getAsJsonObject();
        String hint = DShanhaiJsonRecipeStats.explainLoadFailure(
                recipe, "gtceu:no_such_machine", id -> true, id -> true, id -> false);
        assertEquals("未知配方类型 gtceu:no_such_machine", hint);
    }

    @Test
    void jsonFailureHintFallsBackWhenIdsResolve() {
        JsonObject recipe = JsonParser.parseString(
                "{\"outputs\":{\"item\":[{\"content\":{\"ingredient\":{\"item\":\"minecraft:stone\"}}}]}}")
                .getAsJsonObject();
        String hint = DShanhaiJsonRecipeStats.explainLoadFailure(
                recipe, "gtceu:electric_implosion_compressor", id -> true, id -> true, id -> true);
        assertEquals("已写入资料包，但没有进入配方表", hint);
    }

    @Test
    void jsonFailureHintNamesDuplicateRecipe() {
        JsonObject withCatalyst = JsonParser.parseString("""
                {"type":"gtceu:precision_laser_engraver",
                 "inputs":{"item":[
                   {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"kubejs:pm_wafer"}},"chance":10000},
                   {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"dishanhai:wzcz1"}},"chance":0},
                   {"content":{"type":"gtceu:circuit","configuration":1},"chance":0}
                 ]},
                 "outputs":{"item":[
                   {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"kubejs:fm_wafer"}},"chance":10000}
                 ]}}
                """).getAsJsonObject();
        JsonObject sameBody = JsonParser.parseString("""
                {"type":"gtceu:precision_laser_engraver",
                 "inputs":{"item":[
                   {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"kubejs:pm_wafer"}},"chance":10000}
                 ]},
                 "outputs":{"item":[
                   {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"kubejs:fm_wafer"}},"chance":10000}
                 ]}}
                """).getAsJsonObject();
        JsonObject withFluid = JsonParser.parseString("""
                {"type":"gtceu:precision_laser_engraver",
                 "inputs":{"item":[
                   {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"kubejs:pm_wafer"}},"chance":10000}
                 ],"fluid":[
                   {"content":{"amount":100,"value":[{"fluid":"gtceu:gamma_rays_photoresist"}]},"chance":10000}
                 ]},
                 "outputs":{"item":[
                   {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"kubejs:fm_wafer"}},"chance":10000}
                 ]}}
                """).getAsJsonObject();
        assertFalse(DShanhaiJsonRecipeStats.consumedBody(sameBody).equals(DShanhaiJsonRecipeStats.consumedBody(withCatalyst)));
        assertTrue(DShanhaiJsonRecipeStats.consumedBody(withCatalyst).contains("dishanhai:wzcz1"));
        assertTrue(DShanhaiJsonRecipeStats.consumedBody(withCatalyst).contains("circuit 1#c0"));
        assertFalse(DShanhaiJsonRecipeStats.consumedBody(withFluid).equals(DShanhaiJsonRecipeStats.consumedBody(withCatalyst)));
        String hint = DShanhaiJsonRecipeStats.explainLoadFailure(
                "gt_shanhai:precision_laser_engraver/wafer/fm_wafer",
                withCatalyst,
                "gtceu:precision_laser_engraver",
                id -> true,
                id -> true,
                id -> true);
        assertEquals("已写入资料包，但没有进入配方表", hint);
        assertFalse(hint.contains("重复"));
        hint = DShanhaiJsonRecipeStats.explainLoadFailure(
                "gt_shanhai:precision_laser_engraver/wafer/fm_wafer",
                withCatalyst,
                "gtceu:precision_laser_engraver",
                id -> true,
                id -> true,
                id -> true,
                List.of("lens_module:precision/fm_wafer5"));
        assertEquals("与 lens_module:precision/fm_wafer5 输入（含不消耗材料）和产物相同，被当成重复配方移除", hint);
    }

    @Test
    void jsonFailureHintNamesOversizedSizedIngredient() {
        JsonObject recipe = JsonParser.parseString("""
                {"type":"gtceu:distort",
                 "inputs":{"item":[
                   {"content":{"type":"gtceu:sized","count":1,"ingredient":{"item":"dishanhai:wzcz2"}},"chance":0},
                   {"content":{"type":"gtceu:sized","count":10000,"ingredient":{"item":"gtceu:platinum_group_sludge_dust"}}}
                 ]},
                 "outputs":{"item":[
                   {"content":{"type":"gtceu:sized","count":10000,"ingredient":{"item":"gtceu:osmium_dust"}}}
                 ]},
                 "conditions":[{"type":"gt_shanhai:recipe_enabled","recipeId":"gt_shanhai:wzcz2_iridium_dust","defaultEnabled":true}]}
                """).getAsJsonObject();
        String hint = DShanhaiJsonRecipeStats.explainLoadFailure(
                "gt_shanhai:distort/wzcz2_iridium_dust",
                recipe,
                "gtceu:distort",
                id -> true,
                id -> true,
                id -> true);
        assertTrue(hint.contains("已写入资料包，但没有进入配方表"));
        assertTrue(hint.contains("万数量用了 gtceu:sized"));
        assertTrue(hint.contains("gtceu:osmium_dust"));
        assertTrue(hint.contains("gtceu:long 的 actualAmount"));
        assertTrue(hint.contains("gtceu:distort 缺少 data.ebf_temp"));
        assertTrue(hint.contains("recipe_enabled 写成 gt_shanhai:wzcz2_iridium_dust"));
        assertTrue(hint.contains("档案 id 是 gt_shanhai:distort/wzcz2_iridium_dust"));
    }

    @Test
    void jsonFailureHintNamesIllegalIdAndMissingActualAmount() {
        JsonObject recipe = JsonParser.parseString("""
                {"type":"gtceu:distort","data":{"ebf_temp":3000},
                 "inputs":{"item":[
                   {"content":{"type":"gtceu:long","ingredient":{"item":"Minecraft:Stone"}}},
                   {"content":{"type":"gtceu:item","count":1,"ingredient":{"item":"minecraft:stick"}}}
                 ]}}
                """).getAsJsonObject();
        String hint = DShanhaiJsonRecipeStats.explainLoadFailure(
                recipe, "gtceu:distort", id -> true, id -> true, id -> true);
        assertTrue(hint.contains("非法 id Minecraft:Stone"));
        assertFalse(hint.contains("未知物品 Minecraft:Stone"));
        assertTrue(hint.contains("gtceu:long 缺少 actualAmount"));
        assertTrue(hint.contains("未知原料类型 gtceu:item"));
        assertFalse(hint.contains("缺少 data.ebf_temp"));
    }
}
