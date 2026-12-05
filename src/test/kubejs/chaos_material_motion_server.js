// Install in a disposable Forge client instance alongside the motion client fixture.
;(() => {
    const rows = [
        ['logic', 'switch', 'sync', 'parallel', 'storage', 'matrix'],
        ['converter', 'extractor', 'capture', 'decomposer', 'confinement', 'stabilizer'],
        ['controller', 'phase_crystal', 'exchange', 'data_bus', 'vacuum_duct', 'matter_duct']
    ]
    let age = 0
    ServerEvents.tick(event => {
        const server = event.server
        if (server.getPlayerList().getPlayers().isEmpty()) return
        const run = cmd => server.runCommandSilent('execute in minecraft:overworld run ' + cmd)
        if (++age === 20) run('forceload add 4668 4080 4683 4091')
        if (age !== 70) return
        run('gamerule doDaylightCycle false')
        run('time set 6000')
        run('weather clear')
        run('gamemode spectator @a')
        run('tp @a 4675.5 270.85 4080 0 0')
        run('fill 4668 268 4091 4683 276 4091 minecraft:gray_concrete')
        rows.forEach((row, j) => row.forEach((key, i) => {
            const x = 4670 + 2*i, y = 274 - 2*j
            run('setblock ' + x + ' ' + y + ' 4090 gt_shanhai:chaos_' + key)
            if (key.endsWith('_duct') || key === 'data_bus') {
                run('setblock ' + x + ' ' + y + ' 4089 gt_shanhai:chaos_' + key)
                run('setblock ' + x + ' ' + (y + 1) + ' 4090 gt_shanhai:chaos_' + key)
            }
        }))
        console.info('[ORBITAL-MOTION] specimen wall placed')
    })
})()
