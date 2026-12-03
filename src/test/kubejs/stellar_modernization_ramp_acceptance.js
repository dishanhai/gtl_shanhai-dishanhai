// Run only on a disposable SHDT-TierRoundTrip copy with a bound shop grid and the fixture position list.
;(function () {
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    var Items = Java.loadClass('net.minecraft.world.item.Items')
    var AEItem = Java.loadClass('appeng.api.stacks.AEItemKey')
    var Actionable = Java.loadClass('appeng.api.config.Actionable')
    var ActionSource = Java.loadClass('appeng.api.networking.security.IActionSource')
    var material = AEItem['of(net.minecraft.world.item.ItemStack)'](Item.of('minecraft:dragon_breath'))
    var controller = new Pos(602, 204, 514)
    var shopPos = new Pos(610, 204, 520)
    var expected = [16, 32, 64, 128, 256, 512, 16, 32, 44]
    var phase = 'setup', age = 0, tick = 0, last = 0, lastChange = 0, batch = 0
    var site, projectField, storage, access, positions
    var tickTimes, tickCount, measuredTick, measuredBatch

    function check(value, message) {
        if (value) return
        phase = 'done'
        throw new Error('[STC-RAMP] FAIL ' + message)
    }

    function method(type, name, args) {
        var found = type.getDeclaredMethod(name, args)
        found.setAccessible(true)
        return found
    }

    ServerEvents.tick(event => {
        if (phase === 'done' || event.server.getPlayerList().getPlayers().isEmpty()) return
        var server = event.server
        var player = server.getPlayerList().getPlayers().get(0)
        var level = player.serverLevel()
        var machine = MetaMachine.getMachine(level, controller)
        var shop = MetaMachine.getMachine(level, shopPos)
        tick++
        var serverTick = tickCount == null ? 0 : Number(tickCount.invoke(server))
        if (measuredTick != null && measuredTick !== serverTick) {
            var duration = Number(tickTimes[measuredTick % tickTimes.length]) / 1000000
            console.info('[STC-RAMP] TIMING batch=' + measuredBatch + ' serverTickMs=' + duration.toFixed(1))
            measuredTick = null
        }
        var commands = server.getCommands()
        function project(operation) {
            return commands.performPrefixedCommand(player.createCommandSourceStack(),
                'shanhai stellar_evolution 602 204 514 project ' + operation)
        }
        function aeStock() { return Number(storage.extract(material, 2048, Actionable.SIMULATE, access)) }
        function seed(count) {
            check(Number(storage.insert(material, count, Actionable.MODULATE, access)) === count, 'shop accepted ' + count)
        }

        if (phase === 'setup') {
            if (++age < 80) return
            phase = 'done'
            check(machine != null && machine.stellarEvolutionSummary(level).getInt('tier') === 4, 'formed Ω fixture')
            check(shop != null && shop.isOnline() && shop.servesPlayer(player), 'owner-linked shop is online')
            check(player.getInventory().countItem(Items.DRAGON_BREATH) === 0, 'empty inventory')
            machine.setWorkingEnabled(false)
            storage = shop.storage()
            access = ActionSource.ofPlayer(player, shop)
            check(aeStock() === 0, 'empty shop grid')
            var serverType = server.getClass().getSuperclass()
            var tickField = serverType.getDeclaredField('f_129748_')
            tickField.setAccessible(true)
            tickTimes = tickField.get(server)
            tickCount = method(serverType, 'm_129921_', [])
            var runtime = method(machine.getClass(), 'evolution', []).invoke(machine)
            site = method(runtime.getClass(), 'site', [level.getClass()]).invoke(runtime, level)
            projectField = site.getClass().getDeclaredField('modernization')
            projectField.setAccessible(true)
            positions = JsonIO.read('kubejs/config/stellar_modernization_positions.json').positions
            check(positions.length === 1100, 'prepared 1100 real tiered positions')
            for (var pos of positions) {
                var block = level.getBlock(pos[0], pos[1], pos[2])
                check(String(block.getProperties().get('stellar_tier')) === '4', 'fixture tier at ' + pos)
                block.set(block.getId(), {stellar_tier: '3'})
            }
            phase = 'start'
            age = 0
            return
        }

        if (phase === 'start') {
            if (++age < 40) return
            seed(1000)
            server.runCommandSilent('give ' + player.getGameProfile().getName() + ' minecraft:dragon_breath 8')
            check(player.getInventory().countItem(Items.DRAGON_BREATH) === 8, 'seed eight units in the player inventory')
            if (projectField.get(site) != null) check(project('cancel') === 1, 'clear previous fixture project')
            check(project('start ae') === 1, 'start authorized AE modernization')
            phase = 'running'
            lastChange = tick
            return
        }

        check(tick - lastChange < 140, 'no project progress')
        var progress = projectField.get(site)
        var steps = Number(progress.getSteps())
        if (steps !== last) {
            check(steps - last === expected[batch], 'batch ' + batch + ' expected ' + expected[batch] + ', got ' + (steps - last))
            var available = batch < 6 ? 1008 - steps : 1100 - steps
            check(aeStock() === available, 'exact AE debit at step ' + steps)
            measuredTick = serverTick
            measuredBatch = steps - last
            console.info('[STC-RAMP] PASS batch=' + (steps - last) + ' total=' + steps + ' tick=' + tick)
            lastChange = tick
            last = steps
            batch++
        }
        if (phase === 'running' && last === 1008 && tick - lastChange >= 25) {
            check(project('pause') === 1, 'pause after an empty pass')
            seed(92)
            phase = 'paused'
        } else if (phase === 'paused' && tick - lastChange >= 50) {
            check(steps === 1008 && aeStock() === 92, 'paused project preserves progress and stock')
            check(project('resume') === 1, 'resume at the initial speed')
            phase = 'resumed'
        } else if (phase === 'resumed' && String(progress.getState()) === 'COMPLETE') {
            check(last === 1100 && aeStock() === 0, 'all real upgrades were charged once')
            for (var pos of positions) {
                var block = level.getBlock(pos[0], pos[1], pos[2])
                check(String(block.getProperties().get('stellar_tier')) === '4', 'restored tier IV at ' + pos)
            }
            check(player.getInventory().countItem(Items.DRAGON_BREATH) === 0, 'inventory supplied exactly the first eight units')
            console.info('[STC-RAMP] COMPLETE 1100 persisted steps')
            phase = 'done'
            server.runCommandSilent('save-all flush')
        }
    })
})()
