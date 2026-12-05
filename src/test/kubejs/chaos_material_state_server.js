// Install in an isolated copy of the certified Chaos-Verification world.
;(() => {
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const Vec3 = Java.loadClass('net.minecraft.world.phys.Vec3')
    const Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    const Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    const Direction = Java.loadClass('net.minecraft.core.Direction')
    const control = new Pos(4608, 166, 4096)
    let age = 0, formedAt = 0, previous = ''
    ServerEvents.tick(event => {
        const server = event.server
        const players = server.getPlayerList().getPlayers()
        if (players.isEmpty()) return
        const player = players.get(0), level = server.overworld()
        const run = cmd => server.runCommandSilent('execute in minecraft:overworld run ' + cmd)
        const toggle = () => {
            const state = level.getBlockState(control)
            player.setShiftKeyDown(true)
            state.getBlock().use(state, level, control, player, Hand.MAIN_HAND,
                new Hit(Vec3.atCenterOf(control), Direction.UP, control, false))
            player.setShiftKeyDown(false)
        }
        if (++age === 20) {
            run('gamerule doDaylightCycle false')
            run('time set 6500')
            run('weather clear')
            run('gamemode spectator @a')
            run('tp @a 4673.5 148 4128.5 170 25')
            run('forceload add 4480 3968 4736 4080')
            run('forceload add 4480 4096 4736 4224')
        }
        if (age === 110) {
            run('setblock 4673 151 4118 gt_shanhai:chaos_switch')
            run('setblock 4675 153 4120 gt_shanhai:chaos_data_bus')
            run('setblock 4674 153 4120 gt_shanhai:chaos_data_bus')
            run('setblock 4676 153 4120 gt_shanhai:chaos_data_bus')
            run('setblock 4675 153 4119 gt_shanhai:chaos_data_bus')
            run('setblock 4677 153 4120 gt_shanhai:chaos_logic')
            run('setblock 4675 153 4124 gt_shanhai:chaos_data_bus')
        }
        if (age < 180) return
        const entity = level.getBlockEntity(control)
        if (entity == null || !entity.getUpdateTag().getBoolean('formed')) return
        if (!formedAt) formedAt = age
        const state = entity.getUpdateTag().getString('state')
        if (state !== previous) {
            previous = state
            console.info('[ORBITAL-STATE] server ' + state)
        }
        const elapsed = age - formedAt
        if (elapsed === 40 && state !== 'dormant') toggle()
        if (elapsed === 170 || elapsed === 575) toggle()
        if (elapsed === 760) {
            run('forceload remove 4480 3968 4736 4080')
            run('forceload remove 4480 4096 4736 4224')
        }
    })
})()
