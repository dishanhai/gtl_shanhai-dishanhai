// Run alongside series_tooltip_jade_server.js in a disposable certified site.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Shot = Java.loadClass('net.minecraft.client.Screenshot')
    var Integer = Java.loadClass('java.lang.Integer')
    var control = new Pos(5408, 166, 4096)
    var states = ['dormant', 'stable', 'limit', 'protected', 'fault']
    var seen = new Set()
    var age = 0, last = '', held = 0, ready = false, aimed = false, finalWait = 0

    ClientEvents.tick(() => {
        var game = MC.getInstance()
        if (!game.level || !game.player || game.getOverlay()) return
        if (++age > 6000) {
            console.error('[SERIES-JADE] FAIL states=' + Array.from(seen).join(',')
                + ' crosshair=' + game.hitResult + ' position=' + game.player.blockPosition())
            game.stop()
            return
        }
        if (!ready) {
            game.options.guiScale().set(Integer.valueOf('2'))
            game.options.hideGui = false
            game.resizeDisplay()
            ready = true
        }
        if (game.screen) {
            console.info('[SERIES-JADE] DISMISS ' + game.screen.getClass().getSimpleName())
            game.setScreen(null)
            return
        }
        if (!(game.hitResult instanceof Hit) || !game.hitResult.getBlockPos().equals(control)) return
        if (!aimed) {
            console.info('[SERIES-JADE] CLIENT targeted ' + control)
            aimed = true
        }
        var entity = game.level.getBlockEntity(control)
        if (!entity) return
        var tag = entity.getUpdateTag(), state = String(tag.getString('state'))
        if (state !== last) { last = state; held = 0 }
        if (++held >= 3 && states.includes(state) && !seen.has(state)) {
            Shot.grab(game.gameDirectory, 'jade-' + state + '.png', game.getMainRenderTarget(), unused => {})
            seen.add(state)
            console.info('[SERIES-JADE] FRAME ' + state + ' load=' + tag.getInt('load')
                + ' completed=' + tag.getLong('completed') + ' fault=' + tag.contains('faultPos'))
        }
        if (seen.size === states.length && ++finalWait >= 30) {
            console.info('[SERIES-JADE] PASS all requested states')
            game.stop()
        }
    })
})()
