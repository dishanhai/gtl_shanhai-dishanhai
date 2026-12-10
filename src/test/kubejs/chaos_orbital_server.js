// Run in a disposable Forge instance with the orbital candidate installed.
;(function () {
    var BlockPos = Java.loadClass('net.minecraft.core.BlockPos')
    var BlockHitResult = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Vec3 = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var controller = new BlockPos(4608, 166, 4096)
    var capture = new BlockPos(4734, 117, 4096)
    var age = 0, phase = 0, began = 0, stageAt = 0, peak = 0, buildTime = 0
    var samples = []
    var seen = {}

    function assert(condition, message) {
        if (!condition) throw new Error(message)
    }
    function log(message) { console.info('[CHAOS-ORBITAL] ' + message) }
    function use(level, player, position) {
        var state = level.getBlockState(position)
        state.getBlock().use(state, level, position, player, Hand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(position), Direction.UP, position, false))
    }
    function summarize() {
        samples.sort((a,b) => a-b)
        return 'sampleCount=' + samples.length + ' p50=' + samples[Math.floor(samples.length*0.5)].toFixed(3) +
            'ms p95=' + samples[Math.floor(samples.length*0.95)].toFixed(3) + 'ms'
    }
    ServerEvents.tick(event => {
        if (phase < 0) return
        var server = event.server
        var players = server.getPlayerList().getPlayers()
        if (players.isEmpty()) return
        var player = players.get(0)
        var level = server.overworld()
        var cmd = raw => server.runCommandSilent('execute in minecraft:overworld run ' + raw)
        var now = Date.now()
        age++
        if (began > 0 && phase <= 3) {
            var tick = Number(server.getAverageTickTime())
            samples.push(tick)
            peak = Math.max(peak,tick)
        }
        try {
            if (age === 20) {
                cmd('gamerule doMobSpawning false')
                cmd('gamerule doDaylightCycle false')
                cmd('time set 13500')
                cmd('gamemode spectator @a')
                cmd('tp @a 4757 227 4245 135 23')
                cmd('forceload add 4480 3968 4736 4080')
                cmd('forceload add 4480 4096 4736 4224')
            } else if (age === 180) {
                assert(cmd('shanhai chaos build orbital_legacy 4608 32 4096') === 0, 'negative height test')
                assert(cmd('shanhai chaos build orbital_legacy 4609 128 4096') === 1, 'old site registration')
                assert(cmd('execute positioned 4609 166 4096 run shanhai chaos pause') === 1, 'old site pause')
                assert(cmd('shanhai chaos build orbital_legacy 4608 128 4096') === 1, 'construction blocked by the old site bounds')
                assert(cmd('shanhai chaos build orbital_legacy 4608 128 4096') === 0, 'duplicate active job accepted')
                began = now
                phase = 1
                log('START orbital construction')
            } else if (phase >= 1 && age%10 === 0) {
                var entity = level.getBlockEntity(controller)
                var data = entity == null ? null : entity.getUpdateTag()
                if (phase === 1 && data != null && data.getBoolean('formed')) {
                    buildTime = (now-began)/1000
                    assert(level.getBlockState(new BlockPos(4608,128,4096)).isAir(), 'core clearance occupied')
                    assert(level.getBlockState(new BlockPos(4639, 135, 4099)).isAir(), 'legacy controller position occupied')
                    assert(String(level.getBlockState(new BlockPos(4596, 160, 4093)).getBlock()) ===
                        'Block{gt_shanhai:chaos_storage}', 'central data bay missing')
                    assert(String(level.getBlockState(new BlockPos(4619, 160, 4093)).getBlock()) ===
                        'Block{gt_shanhai:chaos_decomposer}', 'central sample bay missing')
                    assert(String(level.getBlockState(new BlockPos(4608, 179, 4096)).getBlock()) ===
                        'Block{gt_shanhai:chaos_vacuum_duct}', 'upper polar duct interrupted')
                    assert(String(level.getBlockState(new BlockPos(4608, 166, 4099)).getBlock()) ===
                        'Block{gt_shanhai:chaos_vacuum_duct}', 'polar bypass missing behind the host')
                    assert(String(level.getBlockState(new BlockPos(4641, 135, 4095)).getBlock()) ===
                        'Block{gt_shanhai:chaos_service_ladder}', 'central access ladder missing')
                    log('PASS construction and verification in ' + buildTime.toFixed(3) + 's; ' + summarize())
                    phase = 2
                    stageAt = age
                } else if (phase === 2 && age-stageAt === 100) {
                    cmd('gamemode survival @a')
                    cmd('tp @a 4734.5 119 4096.5')
                    cmd('item replace entity @a weapon.mainhand with minecraft:amethyst_shard 16')
                    for (var i=0; i<16; i++) use(level,player,capture)
                    assert(player.getMainHandItem().isEmpty(), 'sixteen feed items were not consumed')
                    player.setShiftKeyDown(true)
                    cmd('tp @a 4608.5 166 4095.5')
                    use(level,player,controller)
                    player.setShiftKeyDown(false)
                    cmd('gamemode spectator @a')
                    cmd('tp @a 4608.5 139 4137.5 180 8')
                    stageAt = age
                    phase = 3
                    log('PASS capture port consumed 16 samples and player activated controller')
                } else if (phase === 3 && data != null) {
                    var state = data.getString('state')
                    if (!seen[state]) {
                        log('STATE ' + state)
                        seen[state] = true
                    }
                    if (data.getInt('completed') >= 2 && !seen.receipt) {
                        seen.receipt = true
                        log('PASS calculation receipt completed=' + data.getLong('completed') + ' paths=' + data.getInt('lastPaths'))
                    }
                    if (seen.receipt && age-stageAt >= 360) {
                        assert(seen.initializing && seen.cluster_sync && seen.limit && seen.high, 'missing operating states')
                        cmd('setblock 4638 128 4096 minecraft:air')
                        phase = 4
                        stageAt = age
                    }
                } else if (phase === 4 && age-stageAt >= 60) {
                    assert(data != null && data.getString('state') === 'fault', 'missing required extractor did not isolate site')
                    log('PASS missing anchor isolated the computation network')
                    assert(peak > 0, 'no server tick samples')
                    log('COMPLETE')
                    cmd('tp @a 4608.5 162 4139.5 180 20')
                    cmd('forceload remove 4480 3968 4736 4080')
                    cmd('forceload remove 4480 4096 4736 4224')
                    phase = -1
                }
            }
            if (age > 3600 && phase >= 0) throw new Error('timed out in phase ' + phase)
        } catch (error) {
            console.error('[CHAOS-ORBITAL] FAIL ' + error)
            phase = -1
        }
    })
}())
