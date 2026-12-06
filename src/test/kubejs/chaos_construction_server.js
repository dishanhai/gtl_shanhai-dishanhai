// Isolated Forge acceptance only. Uses a clean copy of the engineering world.
;(function () {
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    let stage = 0, since = 0, hold = 0, age = 0
    let metrics = []
    const origin = '4096 128 4096'
    const structuralBlock = '4072 104 4120'
    const marker = new Pos(4072, 104, 4120)
    const coreTruss = 'minecraft:polished_deepslate'
    const site = new Pos(4096, 128, 4096)
    function ensure(value, why) { if (!value) throw new Error(why) }
    function say(line) { console.info('[CHAOS-QA] ' + line + ' epoch_ms=' + Date.now()) }
    function enter(next) { stage = next; since = Date.now(); metrics = [] }
    function result(label) {
        metrics.sort((a,b) => a-b)
        say(label + ' seconds=' + ((Date.now()-since)/1000).toFixed(3) +
            ' mspt_p50=' + metrics[Math.floor(metrics.length*.5)] +
            ' mspt_p95=' + metrics[Math.min(metrics.length-1, Math.floor(metrics.length*.95))] +
            ' samples=' + metrics.length)
    }
    ServerEvents.tick(event => {
        if (stage < 0 || ++age < 80 || event.server.getPlayerList().getPlayers().isEmpty()) return
        const server = event.server
        const level = server.overworld()
        const cmd = line => server.runCommandSilent('execute in minecraft:overworld run ' + line)
        const chaos = line => cmd('shanhai chaos ' + line)
        try {
            metrics.push(server.getAverageTickTime())
            if (stage === 0) {
                if (level.hasChunkAt(marker) && String(level.getBlockState(marker).getBlock()).includes(coreTruss)) {
                    ensure(chaos('check') === 1, 'restart verification of saved structure')
                    enter(5)
                    say('saved construction reopened in a new client process')
                    return
                }
                ensure(chaos('build full ' + origin) === 0, 'short dimension accepted a full structure')
                ensure(chaos('build standard 4096 0 4096') === 0, 'height preflight accepted out-of-bounds')
                cmd('worldborder center 4096 4096')
                cmd('worldborder set 160')
                ensure(chaos('build standard ' + origin) === 0, 'world border preflight')
                cmd('worldborder set 59999968')
                cmd('gamerule doMobSpawning false')
                cmd('gamerule doDaylightCycle false')
                cmd('gamerule spectatorsGenerateChunks true')
                cmd('gamerule doImmediateRespawn true')
                cmd('weather clear 1000000')
                cmd('time set 1000')
                cmd('gamemode spectator @a')
                cmd('tp @a 4096.5 149 4096.5 135 18')
                cmd('forceload add 4096 4096')
                hold = age+160
                enter(1)
                say('PASS height and world border rejection')
            } else if (stage === 1 && age >= hold && level.hasChunkAt(site)) {
                ensure(cmd('setblock ' + structuralBlock + ' minecraft:stone') === 1, 'occupation fixture placement')
                ensure(chaos('build standard ' + origin + ' 1') === 1, 'start obstruction check')
                hold = age+160
                enter(2)
            } else if (stage === 2 && age >= hold) {
                server.runCommand('shanhai chaos status')
                ensure(String(level.getBlockState(marker).getBlock()).includes('stone'), 'construction overwrote the obstacle')
                ensure(!level.getBlockState(new Pos(4072,104,4072)).isAir(), 'obstruction prevented other placements')
                cmd('setblock ' + structuralBlock + ' minecraft:air')
                ensure(chaos('build standard ' + origin) === 1, 'start standard')
                ensure(chaos('pause') === 1, 'pause failed')
                hold = age+30
                enter(3)
                say('PASS construction skipped the occupied block and placed elsewhere')
            } else if (stage === 3 && age >= hold) {
                ensure(level.getBlockState(marker).isAir(), 'paused construction progressed')
                ensure(chaos('resume') === 1, 'resume failed')
                enter(4)
                say('PASS pause and resume')
            } else if (stage === 4) {
                if (age%200 === 0) server.runCommand('shanhai chaos status')
                if (age%20 !== 0 || chaos('mode dormant') !== 1 || chaos('mode running') !== 1) return
                ensure(String(level.getBlockState(marker).getBlock()).includes(coreTruss), 'core truss missing')
                ensure(level.getBlockState(new Pos(4111,126,4102)).isAir(), 'removed annex still has a fixture')
                server.runCommand('shanhai chaos status')
                result('PASS complete standard construction and automatic verification')
                ensure(chaos('check') === 1, 'start full verification')
                enter(5)
            } else if (stage === 5 && age%20 === 0 && chaos('mode running') === 1) {
                server.runCommand('shanhai chaos status')
                result('PASS manual S09 full verification')
                chaos('mode dormant')
                cmd('tp @a 4301.5 289 4310.5 136 28')
                hold = age+240
                enter(6)
            } else if (stage === 6 && age >= hold) {
                chaos('mode dormant')
                cmd('tp @a 4108.5 126 4096.5 -90 0')
                hold = age+120
                enter(7)
            } else if (stage === 7 && age >= hold) {
                ensure(chaos('mode running') === 1, 'running selection failed')
                cmd('tp @a 4108.5 126.15 4096.5 -90 0')
                hold = age+120
                enter(8)
            } else if (stage === 8 && age >= hold) {
                ensure(chaos('mode converging') === 1, 'converging selection failed')
                cmd('tp @a 4108.5 126.3 4096.5 -90 0')
                hold = age+120
                enter(9)
            } else if (stage === 9 && age >= hold) {
                cmd('setblock ' + structuralBlock + ' minecraft:air')
                ensure(chaos('check') === 1, 'start damaged check')
                hold = age+100
                enter(10)
            } else if (stage === 10 && age >= hold) {
                server.runCommand('shanhai chaos status')
                ensure(chaos('mode running') === 0, 'damaged structure visual was permitted')
                cmd('setblock ' + structuralBlock + ' ' + coreTruss)
                cmd('forceload remove 4096 4096')
                cmd('save-all')
                say('PASS damage diagnostics and animation gating')
                stage = -1
            }
        } catch (error) {
            console.error('[CHAOS-QA] FAIL stage=' + stage + ' ' + error)
            stage = -1
        }
    })
}())
