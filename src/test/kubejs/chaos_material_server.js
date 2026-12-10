// Material screenshot fixture. Run inside a disposable copy of the orbital Forge world.
;(() => {
    var age = 0, formedAt = 0, oldState = ''
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec3 = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var control = new Pos(4608, 166, 4096)
    var capture = new Pos(4734, 117, 4096)
    function use(level, player, pos) {
        var state = level.getBlockState(pos)
        state.getBlock().use(state, level, pos, player, Hand.MAIN_HAND,
            new Hit(Vec3.atCenterOf(pos), Direction.UP, pos, false))
    }
    ServerEvents.tick(event => {
        var server = event.server
        var players = server.getPlayerList().getPlayers()
        if (players.isEmpty()) return
        var player = players.get(0), level = server.overworld()
        var run = cmd => server.runCommandSilent('execute in minecraft:overworld run ' + cmd)
        var camera = view => run('tp @a ' + view)
        age++
        if (age === 20) {
            run('gamerule doDaylightCycle false')
            run('gamerule doMobSpawning false')
            run('time set 6500')
            run('weather clear')
            run('gamemode spectator @a')
            camera('4798.5 261 4285.5 135 26')
            run('forceload add 4480 3968 4736 4080')
            run('forceload add 4480 4096 4736 4224')
        }
        if (age === 180) {
            var found = level.getBlockEntity(control)
            var status = found == null ? null : found.getUpdateTag()
            if (status == null || !status.getBoolean('formed')) {
                var result = run('shanhai chaos build orbital_legacy 4608 128 4096')
                console.info('[ORBITAL-MATERIAL] build dispatched ' + result)
                if (result === 0) run('shanhai chaos resume')
            }
        }
        if (age < 180) return
        var be = level.getBlockEntity(control)
        var tag = be == null ? null : be.getUpdateTag()
        if (tag == null || !tag.getBoolean('formed')) return
        if (!formedAt) {
            formedAt = age
            console.info('[ORBITAL-MATERIAL] formed')
        }
        var t = age - formedAt
        if (t === 20) {
            if (tag.getString('state') !== 'dormant') {
                player.setShiftKeyDown(true)
                use(level, player, control)
                player.setShiftKeyDown(false)
            }
            camera('4798.5 261 4285.5 135 26')
        }
        if (t === 160) camera('4736.5 219 4172.5 121 29')
        if (t === 300) camera('4649.5 141 4086.5 36 12')
        if (t === 440) camera('4664.5 160 4143.5 138 16')
        if (t === 570) {
            run('gamemode survival @a')
            camera('4734.5 119 4096.5 90 0')
            run('item replace entity @a weapon.mainhand with minecraft:amethyst_shard 48')
            for (var i = 0; i < 48; i++) use(level, player, capture)
            camera('4608.5 166 4095.5 0 0')
            player.setShiftKeyDown(true)
            use(level, player, control)
            player.setShiftKeyDown(false)
            run('gamemode spectator @a')
            camera('4649.5 141 4086.5 36 12')
        }
        if (t === 820) camera('4736.5 219 4172.5 121 29')
        if (t === 970) camera('4798.5 261 4285.5 135 26')
        if (t === 1160) {
            run('forceload remove 4480 3968 4736 4080')
            run('forceload remove 4480 4096 4736 4224')
            console.info('[ORBITAL-MATERIAL] COMPLETE')
        }
        var stateName = tag.getString('state')
        if (stateName !== oldState) {
            oldState = stateName
            console.info('[ORBITAL-MATERIAL] state ' + stateName)
        }
    })
})()
