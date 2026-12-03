// Copy only into a disposable Forge instance. Feed it the selected KubeJS export payloads.
// priority: -100000
var migrationId = Java.loadClass('net.minecraft.resources.ResourceLocation')
var migrationCodec = Java.loadClass('com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer').CODEC
var migrationOps = Java.loadClass('com.mojang.serialization.JsonOps').INSTANCE
var migrationList = Java.loadClass('java.util.ArrayList')
var migrationChecked = false
var migrationReceipt = 'kubejs/config/gtsh-migrated-recipes-receipt.json'

function checkMigratedRecipe(condition, message) {
    if (!condition) throw new Error(message)
}

ServerEvents.tick(event => {
    if (migrationChecked || JsonIO.read(migrationReceipt)) return
    migrationChecked = true
    var reference = JsonIO.readJson('kubejs/config/gtsh-migrated-recipes-fixture.json').getAsJsonObject()
    var ids = new migrationList(reference.keySet()).toArray()
    var server = event.server
    for (var i = 0; i < ids.length; i++) {
        var id = String(ids[i])
        checkMigratedRecipe(RecipeModAPI.hasMigratedKubeJsRecipe(id), 'ID is absent from migration manifest: ' + id)
        var actual = server.recipeManager.byKey(new migrationId(id)).orElseThrow()
        var source = migrationCodec.parse(migrationOps, reference.get(id)).result().orElseThrow()
        var expected = migrationCodec.encodeStart(migrationOps, source).result().orElseThrow()
        var received = migrationCodec.encodeStart(migrationOps, actual).result().orElseThrow()
        checkMigratedRecipe(received.equals(expected), 'Recipe payload differs: ' + id + '\nexpected=' + expected + '\nactual=' + received)
    }
    console.info('[GTSH-KJS-MIGRATION] payloads=' + ids.length)

    var first = String(ids[0])
    var type = 'gtceu:primordial_matter_deconstruction'
    var baselineLookup = RecipeModAPI.findLookupRecipeById(type, first)
    // GTLCore normalizes sized ingredients to its long-count representation on copy.
    var originalExpected = migrationCodec.encodeStart(migrationOps, baselineLookup.copy()).result().orElseThrow()
    var patch = RecipeModAPI.patchRecipe(type, first, '{"duration":275,"eut":64}')
    checkMigratedRecipe(String(patch.status()) === 'SUCCESS', String(patch))
    var edited = RecipeModAPI.findLookupRecipeById(type, first)
    var editedJson = migrationCodec.encodeStart(migrationOps, edited).result().orElseThrow().getAsJsonObject()
    var energy = editedJson.getAsJsonObject('tickInputs').getAsJsonArray('eu').get(0).getAsJsonObject().get('content').getAsLong()
    checkMigratedRecipe(edited.duration === 275 && Number(energy) === 64, 'Live patch did not update duration and EU/t')
    var rejected = RecipeModAPI.clearRecipePatch('gtceu:assembler', first)
    checkMigratedRecipe(String(rejected.status()) === 'VALIDATION_ERROR', 'Wrong-type clear succeeded')
    var rollback = RecipeModAPI.clearRecipePatch(type, first)
    checkMigratedRecipe(String(rollback.status()) === 'SUCCESS', String(rollback))
    var original = RecipeModAPI.findLookupRecipeById(type, first)
    var originalJson = migrationCodec.encodeStart(migrationOps, original).result().orElseThrow()
    checkMigratedRecipe(originalJson.equals(originalExpected), 'Rollback did not restore the original payload: ' + first
        + '\nexpected=' + originalExpected + '\nactual=' + originalJson)
    JsonIO.write(migrationReceipt, { passed: true })
    console.info('[GTSH-KJS-MIGRATION] live-patch-pass=' + first)
})
