// Run only in a disposable copy of the certified Chaos-Verification world.
;(() => {
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    const Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    const Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    const Direction = Java.loadClass('net.minecraft.core.Direction')
    const equalV2 = Java.loadClass('java.lang.Boolean').getBoolean('gt_shanhai.chaosFxV2.test')
    const renderComparison = Java.loadClass('java.lang.Boolean').getBoolean('gt_shanhai.chaosFxV5.compare')
    const control = new Pos(4608, 166, 4096)
    const capture = new Pos(4734, 117, 4096)
    const extractor = new Pos(4638, 128, 4096)
    let age = 0, ready = 0, runsAt = 0, before = '', extracted = 0
    let launched = false, candidate = false, done = false, restoring = false
    let firstTick = -1, phaseTick = -1, checkedStage = 0, accepted = 0, completedBefore = 0
    let savedExtractor, seed, workAtFault = -1
    let energySetting, originalEnergy, protectionAt = 0, protectionReleased = false
    let branchSetting, originalBranches

    function check(condition, message) {
        if (!condition) throw new Error('[CHAOS-FX] ' + message)
    }

    ServerEvents.tick(event => {
        if (done) return
        const server = event.server
        const players = server.getPlayerList().getPlayers()
        if (players.isEmpty()) return
        const player = players.get(0), level = server.overworld()
        const run = command => server.runCommandSilent('execute in minecraft:overworld run ' + command)
        const view = (x, y, z, yaw, pitch) => {
            player.connection.teleport(4608.5+x, 128+y, 4096.5+z, yaw, pitch)
        }
        const use = pos => {
            const state = level.getBlockState(pos)
            state.getBlock().use(state, level, pos, player, Hand.MAIN_HAND,
                new Hit(Vec.atCenterOf(pos), Direction.UP, pos, false))
        }
        const toggle = () => {
            player.setShiftKeyDown(true)
            use(control)
            player.setShiftKeyDown(false)
        }
        const info = message => console.info('[CHAOS-FX] ' + message)
        if (++age === 20) {
            run('gamerule doDaylightCycle false')
            run('time set 13500')
            run('weather clear')
            run('gamemode spectator @a')
            view(152,98,152,135,24.865)
            run('forceload add 4480 3968 4736 4080')
            run('forceload add 4480 4096 4736 4224')
        }
        if (equalV2 && age === 240) {
            info('current blueprint verification command=' + run('execute positioned 4608 128 4096 run shanhai chaos check'))
        }
        if (age < (equalV2 ? 485 : 140)) return
        const entity = level.getBlockEntity(control)
        if (entity == null) return
        const data = entity.getUpdateTag()
        if (!data.getBoolean('formed') && data.getString('state') !== 'fault') return
        if (equalV2 && !ready && !data.getBoolean('formed')) return
        if (!ready) {
            ready = age
            candidate = data.contains('startupSince')
        }
        const state = data.getString('state')
        if (state !== before) {
            before = state
            info('state ' + state + ' stage=' + data.getInt('stage'))
        }
        if (age === ready + 10 && state !== 'dormant' && state !== 'shutdown') toggle()
        if (age === ready + 100) {
            run('gamemode survival @a')
            run('item replace entity @a weapon.mainhand with minecraft:amethyst_shard 64')
            for (let n = 0; n < (equalV2 ? 34 : 64) && !player.getMainHandItem().isEmpty(); n++) use(capture)
            accepted = 64 - player.getMainHandItem().getCount()
            if (candidate) check(accepted > 0, 'capture port issued no sample')
            info('capture accepted=' + accepted)
            run('item replace entity @a weapon.mainhand with minecraft:air')
            completedBefore = Number(data.getLong('completed'))
            seed = String(data.getLong('seed'))
            toggle()
            launched = true
            run('gamemode spectator @a')
        }
        if (!launched) return
        if (candidate && data.getLong('startupSince') >= 0) {
            var stage = data.getInt('stage')
            var startupSince = Number(data.getLong('startupSince'))
            var stageSince = Number(data.getLong('stageSince'))
            var stateSince = Number(data.getLong('stateSince'))
            check(startupSince <= stageSince && stateSince >= startupSince, 'invalid commissioning timestamps')
            if (!checkedStage) firstTick = startupSince
            check(firstTick === startupSince && stage >= checkedStage, 'unchanged startup changed its server epoch')
            if (checkedStage === stage) check(phaseTick === stageSince, 'repeated snapshot reset phase clock')
            if (stage > checkedStage) {
                if (stage >= 3) {
                    check(data.getBoolean('energized') && data.getInt('extracted') > 0, 'startup skipped actual extraction')
                    check(data.getInt('extractorMask') === 63, 'startup is missing one or more extraction ports')
                }
                info('PASS server phase ' + stage + ' since=' + stageSince + ' extracted=' + data.getInt('extracted'))
            }
            checkedStage = stage
            phaseTick = stageSince
        }
        const running = state === 'stable' || state === 'high' || state === 'limit'
        if (running && !runsAt) {
            runsAt = age
            if (candidate) {
                check(checkedStage === 8, 'running before final server phase')
                var duration = Number(data.getLong('stateSince')) - firstTick
                check(duration === 500 || duration === 160, 'unexpected commissioning duration ' + duration)
                check(data.getBoolean('computing') && data.getBoolean('energized'), 'running without computation or supply')
                check(data.getInt('nodeMask') === 255 && data.getInt('shellMask') === 16777215 &&
                    data.getInt('clusterMask') === -1 && data.getInt('ringMask') === 7, 'complete plan missing loaded facility modules')
                check((data.getInt('captureWorkingMask') & 1) !== 0 && data.getBoolean('materialWorking'),
                    'accepted samples did not activate their actual source port')
                info('PASS running reached after ' + duration + ' server ticks with loaded modules and tracked capture sector')
            }
        }
        if (!runsAt) return
        // With the camera stationary, compare the actual building in day and night.
        if (equalV2 && !restoring && age === runsAt + 109) {
            run('time set 6000')
            branchSetting = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalServerConfig').BRANCHES_PER_SAMPLE
            originalBranches = branchSetting.get()
            branchSetting.set(Java.loadClass('java.lang.Integer').valueOf('1'))
        }
        if (equalV2 && !restoring && age === runsAt + 152) {
            run('time set 13500')
            branchSetting.set(originalBranches)
        }
        if (restoring) {
            if (energySetting && !protectionReleased) {
                if (state === 'protected' && protectionAt === 0) {
                    check(!data.getBoolean('computing') && data.getInt('throughput') === 0, 'protection allowed computation')
                    protectionAt = age
                    info('PASS insufficient energy entered protection')
                }
                if (protectionAt && age - protectionAt >= 70) {
                    energySetting.set(originalEnergy)
                    protectionReleased = true
                }
                return
            }
            if (!running || !data.getBoolean('formed')) return
            check(String(data.getLong('seed')) === seed && data.getInt('extractorMask') === 63, 'repair changed seed or missed port')
            check(data.getLong('startupSince') < 0 && data.getBoolean('computing'), 'repair replayed the full commissioning')
            check(!data.contains('faultPos') && Number(data.getLong('completed')) >= workAtFault, 'repair retained a fault or lost receipts')
            if (!energySetting && data.getInt('pending') > 0) {
                info('PASS repaired extractor and recertified without repeating commissioning')
                energySetting = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalServerConfig').ENERGY_PER_EXTRACTOR
                originalEnergy = energySetting.get()
                energySetting.set(Java.loadClass('java.lang.Integer').valueOf('1'))
                return
            }
            info(energySetting ? 'PASS resumed after protection' : 'PASS repaired extractor and retained receipts')
            run('forceload remove 4480 3968 4736 4080')
            run('forceload remove 4480 4096 4736 4224')
            info('SERVER COMPLETE')
            done = true
            return
        }
        const elapsed = age - runsAt
        const faultAt = equalV2 ? 915 : 835
        if (elapsed === 160) view(0,25,196,180,4.847)
        if (elapsed === 235) view(192,23,0,90,4.354)
        if (elapsed === 310) view(1,196,0,90,89.710)
        if (elapsed === 385) view(15,11,28,151.821,21.668)
        if (elapsed === 535) view(7,3,5,125.538,28.239)
        if (equalV2 && elapsed === 585) run('time set 18000')
        if (elapsed === 610) view(162,7,-11,74.982,25.908)
        if (elapsed === 685) view(92,20,93,136.042,29.066)
        if (elapsed === 760) view(67,17,36,159.444,21.177)
        if (equalV2 && elapsed === 835) view(236,142,236,135,23.25)
        if (renderComparison && elapsed >= faultAt) {
            run('forceload remove 4480 3968 4736 4080')
            run('forceload remove 4480 4096 4736 4224')
            info('SERVER COMPLETE render comparison')
            done = true
            return
        }
        if (elapsed === faultAt) {
            view(15,11,28,151.821,21.668)
            extracted = data.getInt('extracted')
            savedExtractor = level.getBlockState(extractor)
            if (candidate) check(Number(data.getLong('completed')) > completedBefore, 'no settled computation receipt')
            run('setblock 4638 128 4096 minecraft:air')
        }
        if (candidate && elapsed === faultAt + 40) {
            check(state === 'fault' && data.getBoolean('certifiedBefore'), 'missing extractor did not invalidate certification')
            check((data.getInt('extractorMask') & 2) === 0 &&
                Number(data.getLong('faultPos')) === Number(extractor.asLong()), 'missing extractor was not localized')
            check(!data.getBoolean('computing') && !data.getBoolean('energized') && !data.getBoolean('materialWorking') &&
                data.getInt('extracted') === 0, 'fault site still supplies work or material')
            workAtFault = Number(data.getLong('completed'))
            info('PASS missing +X extractor isolated source and all active flows')
        }
        if (elapsed === faultAt + 95) {
            info('end extracted=' + extracted + ' faultState=' + data.getString('state') +
                ' completed=' + data.getLong('completed'))
            if (candidate) {
                check(Number(data.getLong('completed')) === workAtFault, 'computation continued during fault')
                check(level.setBlock(extractor, savedExtractor, 3), 'could not restore the original extraction block state')
                check(run('execute positioned 4608 128 4096 run shanhai chaos check') === 1, 'repair did not start recertification')
                restoring = true
                return
            }
            run('forceload remove 4480 3968 4736 4080')
            run('forceload remove 4480 4096 4736 4224')
            done = true
        }
    })
})()
