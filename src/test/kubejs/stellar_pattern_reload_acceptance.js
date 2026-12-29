// Disposable dedicated server only. Install in kubejs/server_scripts for BOTH boots.
// Supply {"phase":"seed","buffer":"add","delayed":true,"idle":true} as
// kubejs/config/gtsh_pattern_reload.json. Switch only phase to "verify" on restart.
;(function () {
    var cfg = JsonIO.read('kubejs/config/gtsh_pattern_reload.json')
    if (!cfg || (String(cfg.phase) !== 'seed' && String(cfg.phase) !== 'verify')) return
    var phase = String(cfg.phase)
    var tag = '[GTSH-PATTERN-RELOAD] '
    var Meta = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Types = Java.loadClass('com.gregtechceu.gtceu.common.data.GTRecipeTypes')
    var Api = Java.loadClass('com.dishanhai.gt_shanhai.api.DShanhaiRecipeModifierAPI')
    var Patterns = Java.loadClass('com.dishanhai.gt_shanhai.common.item.SelectedRecipePattern')
    var Contents = Java.loadClass('com.dishanhai.gt_shanhai.common.item.SelectedRecipePattern$Contents')
    var Metadata = Java.loadClass('com.dishanhai.gt_shanhai.common.item.PatternRecipeTypeHelper')
    var Runner = Java.loadClass('org.gtlcore.gtlcore.api.recipe.RecipeRunnerHelper')
    var Circuit = Java.loadClass('com.gregtechceu.gtceu.common.item.IntCircuitBehaviour')
    var SlotState = Java.loadClass('com.dishanhai.gt_shanhai.common.item.VirtualPatternBufferSlotState')
    var ItemKey = Java.loadClass('appeng.api.stacks.AEItemKey')
    var KeyCounter = Java.loadClass('appeng.api.stacks.KeyCounter')
    var ArrayList = Java.loadClass('java.util.ArrayList')
    var id = 'gtsh_qa:pattern_reload_17'
    var type = 'gtceu:implosion_compressor'
    var inputId = 'minecraft:snowball'
    var outputId = 'minecraft:blue_ice'
    var delayed = cfg.delayed === true
    var idle = cfg.idle === true
    var recover = cfg.recover === true
    if (recover && (phase !== 'verify' || idle || delayed || cfg.live === true)) throw new Error('invalid recovery mode')
    if (idle && cfg.live === true) throw new Error('online reload requires a suspended order')
    var kind = String(cfg.buffer || 'stellar')
    var blockId = {stellar:'gt_shanhai:recipe_type_pattern_buffer',
        add:'gtladditions:me_super_pattern_buffer', core:'gtceu:me_extend_pattern_buffer'}[kind]
    if (!blockId) throw new Error('unknown test buffer')
    var proxy = cfg.proxy === true
    if (proxy && kind !== 'stellar') throw new Error('the test proxy requires a stellar buffer')
    var center = delayed || recover ? 8200 : 8
    var controller = new Pos(center, 180, 8)
    var port = new Pos(center - 1, 180, 8)
    var bufferX = proxy ? center - 3 : center - 1
    var buffer = new Pos(bufferX, 180, 8)
    var output = new Pos(center + 1, 180, 8)
    var power = new Pos(center, 179, 8)
    var age = 0, entered = 0, formedAt = 0, step = 'start', done = false
    var machine, hatch, bus, energy, recipe, recipeId, input, product

    function check(ok, why) { if (!ok) throw new Error(why) }
    function log(text) { console.info(tag + text) }
    function next(name) { entered = age; step = name }
    function key(name) { return ItemKey['of(net.minecraft.world.item.ItemStack)'](Item.of(name)) }
    function rawCircuit() { return Number(hatch.getInternalInventory()[0].getCacheManager().getCircuitCache()) }
    function amount() { return Number(hatch.getInternalInventory()[0].getItemInventory().getLong(input)) }
    function buffered() {
        if (kind !== 'add') return Number(hatch.getBuffer().getLong(product))
        var value = hatch.widePending().get(product)
        return value == null ? 0 : Number(value.longValueExact())
    }
    function count() {
        // No ME storage is attached. The pattern buffer can accept output before the bus.
        var inventory = bus.getInventory(), products = kind === 'add' ? hatch.widePending() : hatch.getBuffer()
        var total = buffered()
        check(products.size() === (total > 0 ? 1 : 0), 'unexpected return stack in ME buffer')
        for (var i = 0; i < inventory.getSlots(); ++i) {
            var stack = inventory.getStackInSlot(i)
            if (stack.isEmpty()) continue
            check(product.equals(ItemKey['of(net.minecraft.world.item.ItemStack)'](stack)), 'unexpected output ' + stack)
            total += Number(stack.getCount())
        }
        return total
    }

    // Register before any world is loaded. The identity function activates the registration
    // path without altering the recipe, paying inputs or reloading lookup tables during the test.
    Api.register(type, function (machine, recipe) { return recipe })
    ServerEvents.recipes(function (event) {
        event.recipes.gtceu.implosion_compressor(id)
            .itemInputs('2x ' + inputId).circuit(17).itemOutputs(outputId).EUt(30).duration(40)
    })
    log('ARMED phase=' + phase + ' buffer=' + blockId + ' rule=' + Api.hasRuntimeJSModifiers(type))

    function findRecipe(level) {
        var all = level.getRecipeManager().getAllRecipesFor(Types.IMPLOSION_RECIPES).iterator()
        while (all.hasNext()) {
            var candidate = all.next()
            var candidateId = String(candidate.getId())
            if (candidateId !== id && candidateId !== 'gtsh_qa:implosion_compressor/pattern_reload_17') continue
            check(!recipe, 'duplicate fixture recipes')
            recipe = candidate
            recipeId = candidateId
        }
        check(!!recipe, 'fixture recipe unavailable ' + id)
    }

    function build(level, server) {
        check(phase === 'seed', 'refusing to build on verification boot')
        // A fresh air volume is mandatory. Do not replace a partially loaded structure.
        for (var x = bufferX; x <= center + 1; x++) for (var y = 179; y <= 181; y++) for (var z = 7; z <= 10; z++) {
            check(level.isEmptyBlock(new Pos(x, y, z)), 'occupied test volume at ' + [x, y, z].join(','))
        }
        function place(command) {
            check(server.runCommandSilent(command) > 0, 'command failed ' + command)
        }
        place('fill ' + (center - 1) + ' 179 8 ' + (center + 1) + ' 181 10 gtceu:solid_machine_casing hollow')
        place('setblock ' + bufferX + ' 180 8 ' + blockId + '[facing=north]')
        place('setblock ' + bufferX + ' 180 7 ae2:creative_energy_cell')
        if (proxy) {
            place('setblock ' + (center - 1) + ' 180 8 gt_shanhai:recipe_type_pattern_buffer_proxy[facing=north]')
            Meta.getMachine(level, port).setBuffer(buffer)
        }
        place('setblock ' + (center + 1) + ' 180 8 gtceu:lv_output_bus[facing=north]')
        place('setblock ' + center + ' 179 8 gtceu:hv_energy_input_hatch[facing=north]')
        place('setblock ' + center + ' 181 8 gtceu:lv_muffler_hatch[facing=north]')
        place('setblock ' + (center + 1) + ' 181 8 gtceu:auto_maintenance_hatch[facing=north]')
        place('setblock ' + center + ' 180 8 gtceu:implosion_compressor[facing=north]')
    }

    function observe(where, expectedInput, expectedOutput) {
        // Read the cache BEFORE asking for patterns. A read-triggered refresh must not mask the bug.
        var circuit = rawCircuit(), stored = amount(), produced = count()
        log(where + ' circuit=' + circuit + ' input=' + stored + ' output=' + produced +
            ' buffered=' + buffered() +
            ' EU=' + energy.getEnergyStored() + ' state=' + machine.getRecipeLogic().getStatus())
        check(circuit === 17, where + ' expected getCircuitCache()=17, got ' + circuit)
        check(Number(Circuit.getCircuitConfiguration(hatch.getCircuitForRecipe(0))) === 17, 'circuit stack mismatch')
        check(stored === expectedInput && produced === expectedOutput, where + ' incorrect payment/delivery')
        var slot = hatch.getInternalInventory()[0], inventory = slot.getItemInventory()
        var circuitKey = ItemKey['of(net.minecraft.world.item.ItemStack)'](hatch.getCircuitForRecipe(0))
        var virtualCount = Number(SlotState.getVirtualTargets(inventory).getLong(circuitKey))
        check((virtualCount === 0 || virtualCount === 1) && Number(inventory.getLong(circuitKey)) === virtualCount,
            'unexpected physical or duplicated virtual circuit')
        check(inventory.size() === (stored > 0 ? 1 : 0) + virtualCount, 'unexpected extra input ' + inventory)
        if (phase === 'verify' && stored === 0) {
            check(virtualCount === 0 && Number(SlotState.getVirtualCircuit(inventory)) === -1,
                'completed order left a virtual circuit')
            check(!slot.isActive(), 'depleted slot still active')
        }
        check(String(Metadata.readRecipeId(hatch.getPatternInventory().getStackInSlot(0))) === recipeId, 'pattern identity changed')
        check(hatch.getAvailablePatterns().size() === 1, 'missing/duplicate published pattern')
        if (stored > 0) check(slot.isActive(), 'loaded material not in the active slot')
    }

    function push() {
        check(amount() === 0, 'pending input would overlap this push')
        var details = new ArrayList(hatch.getAvailablePatterns()).get(0)
        var inputs = details.getInputs(), outputs = details.getOutputs()
        check(inputs.length === 1, 'the circuit was exposed as an AE input')
        var variants = inputs[0].getPossibleInputs()
        check(variants.length === 1 && input.equals(variants[0].what()) &&
            Number(variants[0].amount()) * Number(inputs[0].getMultiplier()) === 2, 'wrong AE request')
        check(outputs.length === 1 && product.equals(outputs[0].what()) && Number(outputs[0].amount()) === 1,
            'wrong AE output')
        var keys = new KeyCounter()
        keys.add(input, 2)
        check(hatch.pushPattern(details, [keys]), 'provider rejected pushPattern')
        check(amount() === 2, 'pushPattern did not put two snowballs in slot zero')
    }

    function simulate() {
        check(Runner.matchRecipeInputNocache(machine, recipe), 'GTLCore rejected the paid input')
        check(amount() === 2 && rawCircuit() === 17, 'simulation mutated payment or circuit')
    }

    function ready(level) {
        machine = Meta.getMachine(level, controller)
        hatch = Meta.getMachine(level, buffer)
        bus = Meta.getMachine(level, output)
        var source = Meta.getMachine(level, power)
        if (!machine || !hatch || !bus || !source || !machine.isFormed() || !hatch.getMainNode().isActive()) {
            formedAt = 0
            return false
        }
        // Core can finish installing its handles after isFormed has already become true.
        if (formedAt === 0) formedAt = age
        if (age - formedAt < 25) return false
        check(String(level.getBlock(buffer).id) === blockId, 'wrong buffer in test world')
        if (proxy) {
            check(buffer.equals(Meta.getMachine(level, port).getBufferPos()), 'proxy lost its target')
            check(hatch.getBoundProxyPositions().contains(port), 'buffer lost its proxy')
            log(phase === 'seed' ? 'PROXY bound on initial build' : 'PROXY bound without re-linking on verification')
        }
        energy = source.energyContainer
        var handles = machine.getMEPatternRecipeHandleParts().size()
        check(handles === 1, 'expected one controller pattern handle, got ' + handles)
        return true
    }

    ServerEvents.tick(function (event) {
        if (done || ++age < (delayed ? 180 : 60)) return
        var server = event.server, level = server.overworld()
        try {
            check(age - entered < 600, 'timeout at ' + step)
            if (step === 'start') {
                check(Api.hasRuntimeJSModifiers(type), 'missing JS modifier at world load')
                input = key(inputId)
                product = key(outputId)
                findRecipe(level)
                if (delayed) {
                    check(!level.hasChunkAt(controller), 'remote chunk already loaded')
                    log('DELAYED previously unloaded x=' + center + ' tick=' + age)
                }
                if (phase === 'seed' || delayed) server.runCommandSilent('forceload add ' + center + ' 8')
                next('chunk')
            } else if (step === 'chunk') {
                if (!level.hasChunkAt(controller)) return
                if (phase === 'seed') build(level, server)
                next('form')
            } else if (step === 'form') {
                if (!ready(level)) return
                if (phase === 'verify') {
                    if (recover) {
                        check(machine.isWorkingEnabled(), 'stuck order was not enabled at boot')
                        log('AUTOMATIC circuit=' + rawCircuit() + ' input=' + amount() + ' output=' + count() +
                            ' EU=' + energy.getEnergyStored())
                        next('resume')
                        return
                    }
                    check(machine.isWorkingEnabled() === idle, 'working state did not survive restart')
                    if (idle) {
                        check(count() === 1 && amount() === 0, 'first post-restart order not starting empty')
                        log('EMPTY circuit=' + rawCircuit() + ' input=' + amount() + ' output=' + count())
                        push()
                        log('ACCEPTED circuit=' + rawCircuit() + ' input=' + amount() + ' output=' + count())
                    }
                    if (rawCircuit() !== 17) {
                        log('LOST circuit=' + rawCircuit() + ' input=' + amount() + ' output=' + count() +
                            ' EU=' + energy.getEnergyStored())
                        if (!idle) machine.setWorkingEnabled(true)
                        next('diagnose')
                        return
                    }
                    observe('RESTORED', 2, 1)
                    check(energy.getEnergyStored() > 0, 'input hatch lost its charge')
                    if (cfg.live === true) {
                        var part = new ArrayList(machine.getMEPatternRecipeHandleParts()).get(0)
                        var rev = Number(Api.getPatternCacheRevision())
                        for (var attempt = 1; attempt <= 2; attempt++) {
                            Api.invalidatePatternCaches('qa-live-' + attempt)
                            check(Number(Api.getPatternCacheRevision()) === rev + attempt, 'unexpected revision')
                            var current = new ArrayList(machine.getMEPatternRecipeHandleParts())
                            check(current.size() === 1 && part.equals(current.get(0)), 'replaced or duplicated ME handle')
                            observe('RELOAD' + attempt, 2, 1)
                        }
                        check(!machine.isWorkingEnabled(), 'reload overrode suspended state')
                        if (proxy) check(hatch.getBoundProxyPositions().contains(port), 'reload dropped the proxy')
                    }
                    if (!idle) machine.setWorkingEnabled(true)
                    next('resume')
                    return
                }
                energy.changeEnergy(energy.getEnergyCapacity())
                check(energy.getEnergyStored() >= 7200, 'insufficient initial EU')
                var ids = new ArrayList()
                ids.add(recipeId)
                var expanded = Patterns.expand(Patterns.create(new Contents(1, 1, '', ids)), level)
                check(expanded.size() === 1, 'cannot encode the test recipe')
                hatch.getTerminalPatternInventory().setItemDirect(0, expanded.get(0).stack())
                next('publish')
            } else if (step === 'publish') {
                if (age - entered < 10) return
                observe('PUBLISHED', 0, 0)
                push()
                observe('PUSHED', 2, 0)
                simulate()
                log('SIMULATED')
                next('warmup')
            } else if (step === 'warmup') {
                if ((age - entered) % 100 === 0) log('WARMUP circuit=' + rawCircuit() + ' input=' + amount() +
                    ' output=' + count() + ' EU=' + energy.getEnergyStored() + ' state=' + machine.getRecipeLogic().getStatus())
                if (count() < 1) return
                observe('WARM', 0, 1)
                if (!idle) {
                    machine.setWorkingEnabled(false)
                    check(!machine.isWorkingEnabled(), 'could not suspend controller before saving')
                    push()
                }
                hatch.markDirty()
                machine.markDirty()
                next('hold')
            } else if (step === 'hold') {
                if (age - entered < 60) return
                observe(idle ? 'EMPTY' : 'PENDING', idle ? 0 : 2, 1)
                if (delayed) check(server.runCommandSilent('forceload remove ' + center + ' 8') > 0,
                    'could not release chunk ticket')
                done = true
                log('SEEDED ready for save-all flush and stop')
            } else if (step === 'diagnose') {
                if (age - entered < 120) return
                log('PROBE ticks=120 circuit=' + rawCircuit() + ' input=' + amount() + ' output=' + count() +
                    ' enabled=' + machine.isWorkingEnabled() + ' state=' + machine.getRecipeLogic().getStatus() +
                    ' EU=' + energy.getEnergyStored() + ' match=' + Runner.matchRecipeInputNocache(machine, recipe))
                check(false, 'circuit was lost on restart')
            } else if (step === 'resume') {
                // No manual recipe lookup on the recovered order, only normal machine ticks.
                if (count() < 2) return
                observe('CONSUMED', 0, 2)
                push()
                observe('FRESH', 2, 2)
                simulate()
                next('finish')
            } else if (step === 'finish') {
                if (count() < 3) return
                observe('DELIVERED', 0, 3)
                next('settle')
            } else if (step === 'settle' && age - entered >= 80) {
                observe('SETTLED', 0, 3)
                done = true
                log('PASS ' + (idle ? 'two fresh orders' : 'persisted order and fresh order') +
                    ' each consumed 2 and delivered 1, circuit=17')
            }
        } catch (error) {
            done = true
            console.error(tag + 'FAIL phase=' + phase + ' step=' + step + ' age=' + age + ' ' + error)
            if (hatch && machine) log('DIAG formed=' + machine.isFormed() + ' online=' + hatch.getMainNode().isActive() +
                ' circuit=' + rawCircuit() + ' input=' + amount() + ' state=' + machine.getRecipeLogic().getStatus())
        }
    })
})()
