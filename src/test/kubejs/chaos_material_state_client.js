;(() => {
    var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var ModelData = Java.loadClass('net.minecraftforge.client.model.data.ModelData')
    var Random = Java.loadClass('net.minecraft.util.RandomSource')
    var control = new Pos(4608, 166, 4096)
    var specimens = [control, new Pos(4668, 135, 4110), new Pos(4665, 136, 4111), new Pos(4673, 151, 4118)]
    var age = 0, held = 0, previous = '', hasRun = false
    var passed = {}
    function glowSprites(game, pos) {
        var state = game.level.getBlockState(pos)
        var model = game.getBlockRenderer().getBlockModel(state)
        var data = model.getModelData(game.level, pos, state, ModelData.EMPTY)
        var sprites = []
        var directions = Direction.values()
        for (var i = -1; i < directions.length; i++) {
            var side = i < 0 ? null : directions[i]
            model.getQuads(state, side, Random.create(1), data, null).forEach(quad => {
                var path = '' + quad.getSprite().contents().name().getPath()
                if (path.endsWith('_emissive')) sprites.push(path)
            })
        }
        return sprites
    }
    function inspect(game, pos) {
        var sprites = glowSprites(game, pos)
        if (sprites.length === 0) return 'missing'
        if (sprites.every(path => path.includes('chaos_idle/'))) return 'idle'
        if (sprites.every(path => path.includes('chaos/'))) return 'running'
        return 'mixed'
    }
    ClientEvents.tick(() => {
        var game = Minecraft.getInstance()
        if (!game.level || !game.player) return
        if (game.screen) { game.setScreen(null); return }
        game.options.hideGui = true
        if (++age > 2000) {
            console.error('[ORBITAL-STATE] test timeout or missing playback transition')
            game.stop()
            return
        }
        var entity = game.level.getBlockEntity(control)
        if (entity == null || !entity.getUpdateTag().getBoolean('formed') || Math.floor(game.player.getX()) !== 4673) return
        var state = entity.getUpdateTag().getString('state')
        if (state !== previous) { previous = state; held = 0 }
        if (++held < 38) return
        var active = ['stable', 'high', 'limit'].indexOf(state) >= 0
        if (!active && state !== 'dormant') return
        var phase = active ? 'running' : hasRun ? 'stopped' : 'dormant'
        if (!passed[phase]) {
            var observed = specimens.map(pos => inspect(game, pos))
            if (!observed.slice(0,3).every(value => value === (active ? 'running' : 'idle')) || observed[3] !== 'idle') {
                if (held === 65) console.error('[ORBITAL-STATE] ' + phase + ' unexpected ' + observed.join('/'))
                return
            }
            console.info('[ORBITAL-STATE] ' + phase + ' ' + observed.join('/'))
            passed[phase] = held
            hasRun = hasRun || active
        }
        var offset = held - passed[phase]
        if (offset < 36 && offset % 6 === 0) {
            Screenshot.grab(game.gameDirectory, 'state-' + phase + '-' + offset + '.png', game.getMainRenderTarget(), () => {})
        }
        if (offset === 45 && passed.stopped && passed.dormant && passed.running) {
            var tee = glowSprites(game, new Pos(4675, 153, 4120)).filter(path => path.endsWith('data_bus_joint_emissive')).length
            var sealed = glowSprites(game, new Pos(4675, 153, 4124)).filter(path => path.endsWith('data_bus_joint_emissive')).length
            if (tee !== 31 || sealed !== 0) {
                console.error('[ORBITAL-STATE] unexpected joint quads ' + tee + '/' + sealed)
            } else {
                console.info('[ORBITAL-STATE] connected/isolated joint quads ' + tee + '/' + sealed)
                console.info('[ORBITAL-STATE] COMPLETE')
            }
            game.stop()
        }
    })
})()
