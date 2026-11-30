// Copy to kubejs/client_scripts only in an isolated test world.
var gtrbClient = Java.loadClass('net.minecraft.client.Minecraft')
var gtrbJei = Java.loadClass('com.dishanhai.gt_shanhai.client.ShanhaiJEIPlugin')
var gtrbClientFixture = 'gt_shanhai:assembler/material_manipulation/assembler_gravel'
var gtrbClientId = Java.loadClass('net.minecraft.resources.ResourceLocation')
var gtrbClientRound = ''
var gtrbViewRound = ''
var gtrbPoll = 0

ClientEvents.tick(() => {
    var mc = gtrbClient.getInstance()
    if (mc.level == null || mc.player == null) return
    if (Date.now() - gtrbPoll < 1000) return
    gtrbPoll = Date.now()
    var config = JsonIO.read('kubejs/config/recipe-bin-qa.json')
    if (config && config.stop) {
        mc.stop()
        return
    }
    if (!config || !config.jei || gtrbJei.getRuntime() == null || config.round === gtrbClientRound) return
    var gtrbCategory = Java.loadClass('com.gregtechceu.gtceu.integration.jei.recipe.GTRecipeTypeCategory')
    var gtrbTypes = Java.loadClass('com.gregtechceu.gtceu.common.data.GTRecipeTypes')
    var gtrbSerializer = Java.loadClass('com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer')
    var gtrbJsonOps = Java.loadClass('com.mojang.serialization.JsonOps')
    var manager = gtrbJei.getRuntime().getRecipeManager()
    var type = gtrbCategory.TYPES.apply(gtrbTypes.ASSEMBLER_RECIPES)
    var recipes = manager.createRecipeLookup(type).get().iterator()
    var total = 0
    var wrappers = 0
    var output = 'minecraft:air'
    while (recipes.hasNext()) {
        var recipe = recipes.next().recipe
        wrappers++
        if (String(recipe.getId()) !== gtrbClientFixture) continue
        total++
        var json = gtrbSerializer.CODEC.encodeStart(gtrbJsonOps.INSTANCE, recipe).result().orElseThrow().getAsJsonObject()
        output = json.getAsJsonObject('outputs').getAsJsonArray('item').get(0).getAsJsonObject()
            .getAsJsonObject('content').getAsJsonObject('ingredient').get('item').getAsString()
    }
    if (gtrbViewRound !== config.round) {
        gtrbViewRound = config.round
        var synced = mc.level.recipeManager.byKey(new gtrbClientId(gtrbClientFixture))
        var hidden = manager.createRecipeLookup(type).includeHidden().get().filter(w => String(w.recipe.getId()) === gtrbClientFixture).count()
        console.info(`[GTRB-QA] jei-observed round=${config.round} wrappers=${wrappers} count=${total} output=${output} synced=${synced.isPresent()} includingHidden=${hidden}`)
    }
    if (total === (config.remove ? 0 : 1) && (config.remove || output === config.jei)) {
        gtrbClientRound = config.round
        console.info(`[GTRB-QA] jei-pass round=${config.round} count=${total} output=${output}`)
    }
})
