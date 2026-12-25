
;(function () {
    var MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Bundle = Java.loadClass('com.dishanhai.gt_shanhai.common.item.SelectedRecipePattern')
    var Contents = Java.loadClass('com.dishanhai.gt_shanhai.common.item.SelectedRecipePattern$Contents')
    var PatternTypes = Java.loadClass('com.dishanhai.gt_shanhai.common.item.PatternRecipeTypeHelper')
    var AEItemKey = Java.loadClass('appeng.api.stacks.AEItemKey')
    var GenericStack = Java.loadClass('appeng.api.stacks.GenericStack')
    var GTRecipe = Java.loadClass('com.gregtechceu.gtceu.api.recipe.GTRecipe')
    var GTMaterials = Java.loadClass('com.gregtechceu.gtceu.common.data.GTMaterials')
    var Bridge = Java.loadClass('com.dishanhai.gt_shanhai.common.item.WildcardPatternBridge')
    var Logic = Java.loadClass('org.leodreamer.wildcard_pattern.wildcard.WildcardPatternLogic')
    var SimpleIO = Java.loadClass('org.leodreamer.wildcard_pattern.wildcard.impl.SimpleIOComponent')
    var ArrayList = Java.loadClass('java.util.ArrayList')
    var at = new Pos(0, 80, 0)
    var placed = false
    var done = false
    var age = 0

    function check(ok, why) { if (!ok) throw new Error(why) }
    function list(element) { var items = new ArrayList(); items.add(element); return items }
    function itemKey(id) { return AEItemKey['of(net.minecraft.world.item.ItemStack)'](Item.of(id)) }
    function slot(machine, id) {
        for (var i = 0; i < machine.gtShanhai$getPatternSlotCount(); i++) {
            var item = machine.gtShanhai$getPatternStack(i)
            if (!item.isEmpty() && String(PatternTypes.readRecipeId(item)) === id) return i
        }
        return -1
    }

    ServerEvents.tick(function (event) {
        if (done || ++age < 100) return
        var server = event.server
        var level = server.overworld()
        if (!placed) {
            server.runCommandSilent('execute in minecraft:overworld run forceload add 0 0')
            server.runCommandSilent('execute in minecraft:overworld run setblock 0 80 0 gt_shanhai:recipe_type_pattern_buffer')
            placed = true
            return
        }
        var machine = MetaMachine.getMachine(level, at)
        if (machine == null && age < 600) return
        done = true
        try {
            check(machine != null, 'registered machine unavailable')
            var ids = []
            var bundles = []
            var recipes = level.getRecipeManager().getRecipes().iterator()
            while (recipes.hasNext() && ids.length < 2) {
                var recipe = recipes.next()
                if (!(recipe instanceof GTRecipe)) continue
                var bundle = Bundle.create(new Contents(1, 1, '', list(String(recipe.getId()))))
                if (bundle.isEmpty()) continue
                var expanded = Bundle.expand(bundle, level)
                if (expanded.size() !== 1) continue
                ids.push(String(PatternTypes.readRecipeId(expanded.get(0).stack())))
                bundles.push(bundle)
            }
            check(ids.length === 2 && ids[0] !== ids[1], 'could not build two selected patterns')
            check(machine.gtShanhai$setWildcardMotherPattern(0, bundles[0], 0), 'install first mother')
            check(machine.gtShanhai$setWildcardMotherPattern(1, bundles[1], 0), 'install second mother')
            var first = slot(machine, ids[0])
            check(first >= 0 && slot(machine, ids[1]) >= 0, 'both local patterns published')
            check(machine.gtShanhai$getActiveSlots().length === 0, 'idle patterns counted as active')
            var key = itemKey('minecraft:stick')
            check(machine.gtShanhai$addToSlot(first, key, 37), 'slot seed failed')
            var inventory = machine.gtShanhai$getSlotItemInventory(first)
            check(machine.gtShanhai$getActiveSlots().length === 1, 'slot did not enter active lookup')
            check(machine.gtShanhai$getActiveSlots()[0] === first, 'wrong active slot')
            check(machine.gtShanhai$setWildcardMotherCircuit(1, 4), 'edit second mother circuit')
            check(slot(machine, ids[0]) === first, 'unrelated first address moved')
            check(machine.gtShanhai$getSlotItemInventory(first).getLong(key) === 37, 'unrelated first order refunded')
            check(inventory.getLong(key) === 37, 'unrelated first slot was replaced')
            check(machine.gtShanhai$setWildcardMotherPattern(2, bundles[0], 0), 'install duplicate first mother')
            check(slot(machine, ids[0]) === first, 'dedup changed first address')
            check(machine.getAvailablePatterns().size() === 2, 'duplicate published twice')
            inventory.removeLong(key)
            check(machine.gtShanhai$getActiveSlots().length === 0, 'depleted slot stayed active')

            var raw = Item.of('wildcard_pattern:wildcard_pattern')
            raw.getOrCreateTag()
            var logic = Logic.on(raw)
            var modern = typeof logic.setData === 'function'
            if (modern) {
                var Data = Java.loadClass('org.leodreamer.wildcard_pattern.wildcard.WildcardPatternData')
                var HashSet = Java.loadClass('java.util.HashSet')
                var GTAPI = Java.loadClass('com.gregtechceu.gtceu.api.GTCEuAPI')
                var blocked = new HashSet(GTAPI.materialManager.getRegisteredMaterials())
                check(blocked.remove(GTMaterials.Iron), 'fixture requires registered iron')
                logic.setData(new Data(list(new SimpleIO(key, 1)),
                    list(new SimpleIO(itemKey('minecraft:paper'), 1)), blocked))
            } else {
                var Side = Java.loadClass('org.leodreamer.wildcard_pattern.wildcard.WildcardPatternLogic$IO')
                var SimpleFilter = Java.loadClass('org.leodreamer.wildcard_pattern.wildcard.impl.SimpleFilterComponent')
                logic.setIOComponents(Side.IN, list(new SimpleIO(new GenericStack(key, 1))))
                logic.setIOComponents(Side.OUT, list(new SimpleIO(new GenericStack(itemKey('minecraft:paper'), 1))))
                logic.setFilterComponents(list(new SimpleFilter(GTMaterials.Iron, true)))
            }
            var original = Logic.on(raw).generateAllPatterns(level).toList()
            var candidate = Bridge.expandPatterns(raw, level)
            check(original.size() === 1 && original.equals(candidate), 'material bridge differs from pinned dependency')
            if (modern) {
                check(logic.setMaterialEnabled(GTMaterials.Iron, false), 'could not disable last material')
                check(Logic.on(raw).generateAllPatterns(level).count() === 0 && Bridge.expandPatterns(raw, level).isEmpty(),
                    'disabled material leaked into StarLaw slot')
            }
            console.info('[GTSH-WILDCARD-SMOKE] PASS retained address, paid material, dedup, active index, material bridge')
        } catch (error) {
            console.error('[GTSH-WILDCARD-SMOKE] FAIL ' + error)
        }
    })
}())
