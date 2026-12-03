// Forge fixture. Supply file/gtsh-empty-trinium-tag after the tag-present marker.
var dynamicId = Java.loadClass('net.minecraft.resources.ResourceLocation')
var dynamicLists = Java.loadClass('java.util.ArrayList')
var dynamicFuture = Java.loadClass('java.util.concurrent.CompletableFuture')
var dynamicTagKey = Java.loadClass('net.minecraft.tags.TagKey')
var dynamicRegistries = Java.loadClass('net.minecraft.core.registries.Registries')
var dynamicItems = Java.loadClass('net.minecraft.core.registries.BuiltInRegistries').ITEM
var dynamicRoot = 'shanhai:primordial_matter_deconstruction/pmd_ore/'
var dynamicTagId = new dynamicId(dynamicRoot + 'trinium_compound_ore')
var dynamicFallbackId = new dynamicId(dynamicRoot + 'gtceu_trinium_compound_ore')
var dynamicState = 'kubejs/config/gtsh-dynamic-recipe-state.json'
var dynamicPack = 'file/gtsh-empty-trinium-tag'

function triniumVariant(server, fallback) {
    var tagRecipe = server.recipeManager.byKey(dynamicTagId).isPresent()
    var fallbackRecipe = server.recipeManager.byKey(dynamicFallbackId).isPresent()
    if (tagRecipe !== !fallback || fallbackRecipe !== fallback) {
        var tag = dynamicItems.getTag(dynamicTagKey.create(dynamicRegistries.ITEM, new dynamicId('forge:ores/trinium_compound')))
        var sources = server.getResourceManager().getResourceStack(new dynamicId('forge:tags/items/ores/trinium_compound.json'))
        var sourceIds = []
        var layers = new dynamicLists(sources).toArray()
        for (var i = 0; i < layers.length; i++) sourceIds.push(layers[i].sourcePackId())
        throw new Error('Wrong trinium variants: tag=' + tagRecipe + ', fallback=' + fallbackRecipe
            + ', tagSize=' + (tag.isPresent() ? tag.get().size() : 0) + ', sourcePacks=' + sourceIds.join(',')
            + ', selected=' + server.getPackRepository().getSelectedIds())
    }
}

function reloadTrinium(server, empty) {
    JsonIO.write(dynamicState, { phase: 'reloading' })
    var packs = server.getPackRepository()
    packs.reload()
    var selection = new dynamicLists(packs.getSelectedIds())
    if (empty) selection.add(dynamicPack)
    else selection.remove(dynamicPack)
    dynamicFuture.runAsync(() => {
        server.reloadResources(selection).whenComplete((unused, error) => {
            JsonIO.write(dynamicState, { phase: error == null ? (empty ? 'empty' : 'restored') : 'failed' })
            if (error != null) console.error('[GTSH-DYNAMIC-RECIPE] reload failed: ' + error)
        })
    })
}

ServerEvents.tick(event => {
    var state = JsonIO.read(dynamicState)
    if (state == null) {
        triniumVariant(event.server, false)
        JsonIO.write(dynamicState, { phase: 'waiting' })
        console.info('[GTSH-DYNAMIC-RECIPE] tag-present')
    } else if (state.phase === 'waiting' && JsonIO.read('kubejs/config/gtsh-dynamic-pack-ready.json')) {
        reloadTrinium(event.server, true)
    } else if (state.phase === 'empty') {
        JsonIO.write(dynamicState, { phase: 'checking-empty' })
        triniumVariant(event.server, true)
        console.info('[GTSH-DYNAMIC-RECIPE] fallback-active')
        reloadTrinium(event.server, false)
    } else if (state.phase === 'restored') {
        JsonIO.write(dynamicState, { phase: 'checking-restored' })
        triniumVariant(event.server, false)
        JsonIO.write(dynamicState, { phase: 'done' })
        console.info('[GTSH-DYNAMIC-RECIPE] reload-pass')
    }
})
