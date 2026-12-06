        // Appended to the certified-world fixture by orbital_v6_forge.py.
        const front = [15, 11, 28, 151.821, 21.668]
        const lowView = [14, 3, 32, 156.371, 7.0]
        const farView = [152, 98, 152, 135, 24.865]
        const backdropView = [35, 55, 50, 145.008, 42.5]
        const backdropsOnly = Java.loadClass('java.lang.Boolean').getBoolean('gt_shanhai.chaosV6.backdropsOnly')
        const scenes = backdropsOnly ? [
            ['grass', 6000, backdropView], ['building-behind', 6000, backdropView]
        ] : [
            ['day', 6000, front], ['night', 18000, front],
            ['sunrise', 23000, front], ['sunset', 12000, front], ['rain', 6000, front],
            ['grass', 6000, front], ['building-behind', 6000, lowView],
            ['machine-front', 6000, lowView], ['machine-inside', 6000, lowView],
            ['boundary', 6000, [10, 4, 22, 155.556, 10.7]],
            ['inside', 6000, [7, 3, 5, 125.538, 28.239]],
            ['low-quality', 6000, front], ['high-quality', 6000, front],
            ['hdr-no-bloom', 6000, front], ['hdr-bloom', 6000, front],
            ['far', 6000, farView], ['hand', 6000, [7, 3, 5, 125.538, 28.239]],
            ['outside-away', 6000, [16, 5, 28, 335, 0]]
        ]
        const packet = (name, frame) => {
            const tag = new (Java.loadClass('net.minecraft.nbt.CompoundTag'))()
            tag.putString('name', name)
            tag.putInt('frame', frame)
            player.sendData('chaos_v6_camera', tag)
        }
        const display = (block, x, y, z, sx, sy, sz) => run(
            'summon minecraft:block_display ' + (4608.5 + x) + ' ' + (128 + y) + ' ' + (4096.5 + z)
            + ' {Tags:["gtsh_v6_fixture"],'
            + 'block_state:{Name:"' + block + '"},transformation:'
            + '{translation:[0.0f,0.0f,0.0f],left_rotation:[0.0f,0.0f,0.0f,1.0f],'
            + 'right_rotation:[0.0f,0.0f,0.0f,1.0f],scale:[' + sx + '.0f,' + sy + '.0f,' + sz + '.0f]}}')
        const hold = 92
        if (elapsed < scenes.length * hold) {
            var scheduledView = scenes[Math.floor(elapsed / hold)]
            var name = scheduledView[0], step = elapsed % hold
            if (step === 0) {
                run('kill @e[tag=gtsh_v6_fixture]')
                run('weather ' + (name === 'rain' ? 'rain' : 'clear'))
                run('time set ' + scheduledView[1])
                if (name === 'grass') {
                    if (backdropsOnly) check(run('fill 4538 98 4011 4678 98 4166 minecraft:grass_block replace minecraft:air')
                            > 1000, 'the grass terrain was not laid in the disposable world')
                    else display('minecraft:grass_block', -42, -19, -60, 86, 1, 78)
                }
                if (name === 'building-behind' || name === 'machine-front' || name === 'machine-inside') {
                    if (backdropsOnly) check(run('fill 4546 66 4059 4662 112 4059 minecraft:smooth_quartz replace minecraft:air')
                            > 1000, 'the quartz backdrop was not placed in the disposable world')
                    else display('minecraft:smooth_quartz', -30, -19, -30, 60, 43, 2)
                }
                if (name === 'machine-front') display('minecraft:iron_block', 8, -2, 26, 3, 14, 3)
                if (name === 'machine-inside') display('minecraft:iron_block', 0, -3, 9, 4, 13, 3)
                if (name === 'hand') {
                    run('gamemode creative @a')
                    player.getAbilities().flying = true
                    player.onUpdateAbilities()
                    run('item replace entity @a weapon.mainhand with minecraft:amethyst_shard')
                } else run('gamemode spectator @a')
                var pose = scheduledView[2]
                view(pose[0], pose[1], pose[2], pose[3], pose[4])
            }
            if (step === 30 || step === 48 || step === 75) packet(name, step)
            return
        }
        if (backdropsOnly) {
            packet('complete', 0)
            done = true
            return
        }
        const travel = elapsed - scenes.length * hold
        if (travel === 0) {
            run('gamemode spectator @a')
            run('item replace entity @a weapon.mainhand with minecraft:air')
        }
        if (travel < 121) {
            // Radial path off the six mechanical axes. Both clients receive the same poses.
            var routeZ = 32 - travel * .235
            view(routeZ * .39, 4, routeZ, 158.694, 7)
            packet('crossing', travel)
        } else if (travel === 136) {
            packet('complete', 0)
            done = true
        }
