// priority: -99999
// Copy to kubejs/server_scripts only in an isolated test world.
var gtrbPos = Java.loadClass('net.minecraft.core.BlockPos')
var gtrbId = Java.loadClass('net.minecraft.resources.ResourceLocation')
var gtrbFixture = 'gt_shanhai:assembler/material_manipulation/assembler_gravel'
var gtrbCircuit = 'gt_shanhai:assembler/circuit_conversion/uhv_to_uv'
var gtrbConfig = 'kubejs/config/recipe-bin-qa.json'
var gtrbStep = 0
var gtrbLast = 0
var gtrbEvents = 0
var gtrbOriginalEnergy = 0
var gtrbMachineStarted = 0
var gtrbRound = ''
var gtrbCommand = ''
var gtrbPlayerReady = false

ServerEvents.recipes(event => {
    var mode = JsonIO.read(gtrbConfig)
    if (!mode) return
    gtrbEvents++
    var target = {id: gtrbFixture}
    var original = ''
    event.forEachRecipe(target, recipe => {
        original = recipe.json.getAsJsonObject('outputs').getAsJsonArray('item').get(0).getAsJsonObject()
            .getAsJsonObject('content').getAsJsonObject('ingredient').get('item').getAsString()
    })
    if (original === 'minecraft:clay') event.replaceOutput(target, 'minecraft:clay', 'minecraft:brick')
    if (mode.remove) event.remove(target)
    console.info(`[GTRB-QA] script=${gtrbEvents} original=${original} remove=${mode.remove}`)
})

function gtrbCheck(condition, message) {
    if (!condition) throw new Error(message)
}

ServerEvents.tick(event => {
    var now = Date.now()
    if (now - gtrbLast < 1000) return
    gtrbLast = now
    var mode = JsonIO.read(gtrbConfig)
    if (!mode) return
    var server = event.server
    var player = server.players[0]
    if (!player) return
    if (!gtrbPlayerReady) {
        gtrbPlayerReady = true
        console.info('[GTRB-QA] player-ready')
    }
    if (mode.command && gtrbCommand !== mode.round) {
        gtrbCommand = mode.round
        var receipt = 'kubejs/config/recipe-bin-qa-receipt.json'
        var previous = JsonIO.read(receipt)
        if (previous && previous.round === mode.round) return
        JsonIO.write(receipt, { round: mode.round })
        if (mode.command === 'clientScripts') {
            server.runCommandSilent(`execute as ${player.username} at @s run kubejs reload client_scripts`)
            return
        }
        if (mode.command === 'patch' || mode.command === 'rollback') {
            var type = 'gtceu:assembler'
            var result = mode.command === 'patch'
                ? RecipeModAPI.patchRecipe(type, gtrbFixture, '{"duration":80}')
                : RecipeModAPI.clearRecipePatch(type, gtrbFixture)
            gtrbCheck(String(result.status()) === 'SUCCESS', String(result))
            var duration = RecipeModAPI.findLookupRecipeById(type, gtrbFixture).duration
            console.info(`[GTRB-QA] reload round=${mode.round} error=null`)
            console.info(`[GTRB-QA] live-${mode.command} duration=${duration}`)
            return
        }
        var started = Date.now()
        var repository = server.getPackRepository()
        repository.reload()
        var selected = Java.loadClass('java.util.ArrayList')
        var packs = new selected(repository.getSelectedIds())
        if (mode.command === 'disable') packs.remove('file/recipe-bin-qa')
        if (mode.command === 'enable' && !packs.contains('file/recipe-bin-qa')) packs.add('file/recipe-bin-qa')
        var future = Java.loadClass('java.util.concurrent.CompletableFuture')
        future.runAsync(() => {
            server.reloadResources(packs).whenComplete((unused, error) => {
                console.info(`[GTRB-QA] reload round=${mode.round} wallMs=${Date.now() - started} error=${error}`)
            })
        })
        return
    }
    if (!mode.machine) return
    if (mode.round !== gtrbRound) {
        gtrbRound = mode.round
        gtrbStep = 0
    }
    if (gtrbStep >= 3) return
    var gtrbMetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var circuit = mode.circuit && Java.loadClass('com.gregtechceu.gtceu.common.item.IntCircuitBehaviour')
    var level = player.level
    var position = new gtrbPos(mode.x, mode.y, mode.z)
    var recipeId = mode.circuit ? gtrbCircuit : gtrbFixture
    if (gtrbStep === 0) {
        gtrbStep++
        var recipe = server.recipeManager.byKey(new gtrbId(recipeId))
        gtrbCheck(recipe.isPresent() === !mode.remove, 'unexpected RecipeManager membership for ' + recipeId)
        if (mode.remove) {
            console.info('[GTRB-QA] removed id absent from RecipeManager')
            gtrbStep = 3
            return
        }
        server.runCommandSilent(`execute as ${player.username} at @s run setblock ${mode.x} ${mode.y} ${mode.z} minecraft:air`)
        server.runCommandSilent(`execute as ${player.username} at @s run setblock ${mode.x} ${mode.y} ${mode.z} gtceu:lv_assembler`)
        var placed = gtrbMetaMachine.getMachine(level, position)
        gtrbCheck(placed != null, 'assembler block not available')
        placed.energyContainer.setEnergyStored(1800)
        gtrbOriginalEnergy = Number(placed.energyContainer.getEnergyStored())
        placed.importItems.setStackInSlot(0, Item.of(mode.input))
        placed.importItems.setStackInSlot(1, Item.of(mode.circuit ? 'dishanhai:wzcz2' : 'dishanhai:wzcz1'))
        if (circuit) placed.getCircuitInventory().setStackInSlot(0, circuit.stack(7))
        gtrbMachineStarted = now
        console.info(`[GTRB-QA] machine-start id=${recipeId} input=${mode.input} expected=${mode.output} eu=${gtrbOriginalEnergy}`)
    } else {
        var machine = gtrbMetaMachine.getMachine(level, position)
        var output = machine.exportItems.getStackInSlot(0)
        if (output.isEmpty() && now - gtrbMachineStarted < (mode.output === 'minecraft:air' ? 4000 : 15000)) return
        gtrbStep = 3
        var consumed = Number(machine.energyContainer.getEnergyStored()) < gtrbOriginalEnergy
        var catalyst = machine.importItems.getStackInSlot(1)
        gtrbCheck(catalyst.count === 1, 'catalyst was consumed')
        if (circuit) gtrbCheck(circuit.getCircuitConfiguration(machine.getCircuitInventory().getStackInSlot(0)) === 7, 'circuit changed')
        if (mode.output === 'minecraft:air') {
            gtrbCheck(!consumed && output.isEmpty() && machine.importItems.getStackInSlot(0).count === 1, 'removed tag member executed')
        } else {
            gtrbCheck(String(output.id) === mode.output && output.count === (mode.circuit ? 16 : 1), 'wrong machine output ' + output)
            gtrbCheck(consumed && machine.importItems.getStackInSlot(0).isEmpty(), 'input or tick energy was not consumed')
        }
        console.info(`[GTRB-QA] machine-pass id=${recipeId} output=${output.id} count=${output.count} energyUsed=${gtrbOriginalEnergy - Number(machine.energyContainer.getEnergyStored())}`)
    }
})
