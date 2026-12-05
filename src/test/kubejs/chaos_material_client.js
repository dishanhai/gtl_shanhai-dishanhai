;(() => {
    var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var control = new Pos(4608, 166, 4096)
    var ticks = 0, current = '', delay = 0, shots = {}, farActiveAt = 0
    ClientEvents.tick(() => {
        var game = Minecraft.getInstance(), player = game.player
        if (!game.level || !player) return
        if (game.screen) {
            game.setScreen(null)
            return
        }
        game.options.hideGui = true
        ticks++
        if (ticks > 8000 || (farActiveAt && ticks > farActiveAt + 172)) {
            game.stop()
            return
        }
        var controller = game.level.getBlockEntity(control)
        if (controller == null) return
        var tag = controller.getUpdateTag(), state = tag.getString('state')
        if (!tag.getBoolean('formed')) return
        var x = Math.floor(player.getX())
        var camera = {4798:'far',4736:'medium',4649:'near',4664:'cluster'}[x]
        if (!camera) return
        var active = ['limit','high','precision','low','cluster_sync'].indexOf(state) >= 0
        var name = (active ? 'active' : state) + '-' + camera
        if (name !== current) {
            current = name
            delay = 0
        }
        if (++delay !== 36 || shots[name]) return
        shots[name] = true
        Screenshot.grab(game.gameDirectory, name + '.png', game.getMainRenderTarget(), () => {})
        console.info('[ORBITAL-MATERIAL] capture ' + name + ' (' + state + ')')
        if (name === 'active-far') farActiveAt = ticks
    })
})()

