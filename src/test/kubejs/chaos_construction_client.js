// Capture the disposable Forge world at fixed camera positions.
;(function () {
    const Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    const Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    let phase = '', started = 0, captures = 0, fps = [], reachedOverview = false
    ClientEvents.tick(() => {
        const game = Minecraft.getInstance()
        if (!game.player) return
        const x = game.player.getX()
        const y = game.player.getY()
        let name = ''
        if (Math.abs(x-4301.5)<.01) {
            name = 'standard'
            reachedOverview = true
        }
        if (reachedOverview && Math.abs(x-4108.5)<.01) {
            name = y<126.05 ? 'dormant' : y<126.2 ? 'running' : 'converging'
        }
        if (!name) return
        game.options.hideGui = true
        if (name !== phase) {
            phase = name
            captures = 0
            fps = []
            started = Date.now()
            console.info('[CHAOS-QA-CLIENT] camera=' + name + ' screen=' + game.screen + ' epoch_ms=' + started)
            if (game.screen) game.setScreen(null)
        }
        fps.push(game.getFps())
        const delay = phase === 'standard' ? 7700 : 3500
        if (captures<3 && Date.now()-started > delay+captures*400) {
            captures++
            Screenshot.grab(game.gameDirectory, 'chaos-' + phase + '-' + captures + '.png', game.getMainRenderTarget(), () => {})
            if (captures === 3) {
                fps.sort((a,b) => a-b)
                console.info('[CHAOS-QA-CLIENT] ' + phase + ' fps_p50=' + fps[Math.floor(fps.length/2)] +
                    ' samples=' + fps.length + ' epoch_ms=' + Date.now())
            }
        }
    })
}())
