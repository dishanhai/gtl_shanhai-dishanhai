// Uses the installed controller and real capture, energy and structure paths.
;(function () {
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Clip = Java.loadClass('net.minecraft.world.level.ClipContext')
    var BlockMode = Java.loadClass('net.minecraft.world.level.ClipContext$Block')
    var FluidMode = Java.loadClass('net.minecraft.world.level.ClipContext$Fluid')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var Integer = Java.loadClass('java.lang.Integer')
    var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalServerConfig')
    var originX = 5408
    var control = new Pos(originX, 166, 4096), capture = new Pos(originX + 126, 117, 4096)
    var age = 0, phase = 0, at = 0, stateAt = 0, branches, energy, state = '', placed = false

    function aim(level, player, server) {
        var center = Vec.atCenterOf(control)
        var eye = player.getEyeHeight()
        for (var offset of [[0, 0, -3], [0, 0, 3], [-3, 0, 0], [3, 0, 0],
                [0, 2, -2], [0, 2, 2], [-2, 2, 0], [2, 2, 0], [0, 3, 0]]) {
            var x = center.x() + offset[0], y = center.y() + offset[1], z = center.z() + offset[2]
            if (!level.getBlockState(Pos.containing(x, y, z)).isAir()) continue
            var start = new Vec(x, y + eye, z)
            var ray = level.clip(new Clip(start, center, BlockMode.OUTLINE, FluidMode.NONE, player))
            if (!ray.getBlockPos().equals(control)) continue
            var aimed = server.runCommandSilent('execute in minecraft:overworld anchored eyes run tp @a '
                + x + ' ' + y + ' ' + z + ' facing ' + center.x() + ' ' + center.y() + ' ' + center.z())
            if (aimed) {
                console.info('[SERIES-JADE] CAMERA ' + x + ',' + y + ',' + z + ' target=' + control)
                return true
            }
        }
        return false
    }

    ServerEvents.tick(event => {
        var server = event.server, list = server.getPlayerList().getPlayers()
        if (list.isEmpty() || phase === 7) return
        var player = list.get(0), level = server.overworld()
        var run = command => server.runCommandSilent('execute in minecraft:overworld run ' + command)
        function use(pos) {
            var block = level.getBlockState(pos)
            block.getBlock().use(block, level, pos, player, Hand.MAIN_HAND,
                new Hit(Vec.atCenterOf(pos), Direction.UP, pos, false))
        }
        function advance() { phase++; at = age }
        if (++age === 12) {
            run('time set 6000')
            run('gamerule doDaylightCycle false')
            run('weather clear')
            run('forceload add ' + (originX - 128) + ' 3968 ' + (originX + 128) + ' 4080')
            run('forceload add ' + (originX - 128) + ' 4096 ' + (originX + 128) + ' 4224')
            run('gamemode spectator @a')
            player.connection.teleport(originX - .5, 174, 4090.5, 0, 40)
        }
        if (age === 180) {
            if (level.getBlockEntity(control)) {
                run('setblock ' + (originX + 30) + ' 128 4096 gt_shanhai:chaos_extractor[facing=north]')
                var checked = run('execute positioned ' + originX + ' 128 4096 run shanhai chaos check')
                console.info('[SERIES-JADE] RECERTIFY accepted=' + checked)
            } else {
                var accepted = run('shanhai chaos build orbital_legacy ' + originX + ' 128 4096')
                console.info('[SERIES-JADE] BUILD accepted=' + accepted)
            }
        }
        if (age < 180) return
        var entity = level.getBlockEntity(control)
        if (!entity) return
        var tag = entity.getUpdateTag(), next = String(tag.getString('state'))
        if (state !== next) {
            state = next
            stateAt = age
            console.info('[SERIES-JADE] SERVER ' + state + ' load=' + tag.getInt('load') + ' pending=' + tag.getInt('pending'))
            if (tag.contains('fault')) console.info('[SERIES-JADE] DIAGNOSTIC ' + tag.getString('fault'))
        }
        if (!placed) {
            if (!tag.getBoolean('formed')) return
            placed = aim(level, player, server)
            if (!placed) return
            run('gamemode creative @a')
            player.getAbilities().flying = true
            player.onUpdateAbilities()
        }
        if (phase === 0 && tag.getBoolean('formed')) {
            if (state !== 'dormant' && state !== 'shutdown') {
                player.setShiftKeyDown(true); use(control); player.setShiftKeyDown(false)
            }
            advance()
        } else if (phase === 1 && state === 'dormant' && age - at >= 45) {
            branches = Config.BRANCHES_PER_SAMPLE.get()
            energy = Config.ENERGY_PER_EXTRACTOR.get()
            Config.BRANCHES_PER_SAMPLE.set(Integer.valueOf('1'))
            Config.ENERGY_PER_EXTRACTOR.set(Integer.valueOf('16'))
            run('gamemode survival @a')
            run('item replace entity @a weapon.mainhand with minecraft:amethyst_shard 16')
            for (var i = 0; i < 16 && !player.getMainHandItem().isEmpty(); i++) use(capture)
            var remaining = player.getMainHandItem().getCount()
            console.info('[SERIES-JADE] CAPTURE accepted=' + (16 - remaining))
            run('item replace entity @a weapon.mainhand with minecraft:air')
            run('gamemode creative @a')
            player.getAbilities().flying = true
            player.onUpdateAbilities()
            player.setShiftKeyDown(true); use(control); player.setShiftKeyDown(false)
            advance()
        } else if (phase === 2 && state === 'stable' && age - stateAt >= 70) {
            // Hold one low-demand receipt long enough for the client to see the stable state.
            Config.BRANCHES_PER_SAMPLE.set(Integer.valueOf('16'))
            advance()
        } else if (phase === 3 && state === 'limit' && age - at >= 65) {
            Config.ENERGY_PER_EXTRACTOR.set(Integer.valueOf('1'))
            advance()
        } else if (phase === 4 && state === 'protected' && age - at >= 60) {
            run('setblock ' + (originX + 30) + ' 128 4096 minecraft:air')
            advance()
        } else if (phase === 5 && state === 'fault') {
            Config.ENERGY_PER_EXTRACTOR.set(energy)
            Config.BRANCHES_PER_SAMPLE.set(branches)
            advance()
        } else if (phase === 6 && age - at >= 10) {
            advance()
        }
    })
})()
