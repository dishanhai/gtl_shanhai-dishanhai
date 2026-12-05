// Author: dishanhai
// Capture consecutive frames from the actual Forge world and its server receipts.
;(() => {
    const Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    const Screens = Java.loadClass('net.minecraft.client.Screenshot')
    const Controller = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity')
    const Config = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig')
    const Network = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalDysonNetwork')
    let age = 0, clock, scene = '', frame = 0, changes = '', started = false, exit = 0
    ClientEvents.tick(() => {
        var game = Minecraft.getInstance()
        if (!game.level || !game.player) return
        if (game.screen) { game.setScreen(null); return }
        if (++age > 2800) {
            console.error('[DYSON-CAPTURE] timeout')
            game.stop()
            return
        }
        var x = game.player.getX(), z = game.player.getZ()
        if (started && Math.abs(x-4608.5)<2 && Math.abs(z-4096.5)<2) {
            if (++exit === 15) {
                console.info('[DYSON-CAPTURE] COMPLETE')
                game.stop()
            }
            return
        }
        var beam = Math.abs(x-4714)<2 && Math.abs(z-4105)<2
        var latch = Math.abs(x-4729)<2 && Math.abs(z-4111.5)<2
        if (!beam && !latch) return
        var receipts = Controller.visibleIn(game.level).iterator()
        if (!receipts.hasNext()) return
        var receipt = receipts.next()
        if (!receipt.formed()) return
        if (!clock) clock = game.level.getClass().getMethod('m_46467_')
        var key = beam ? 'transfer' : 'lock'
        if (key !== scene) {
            var renderSettings = Config.SPEC.getValues().valueMap()
            renderSettings.get('hdr').set(false)
            renderSettings.get('bloom').set(false)
            renderSettings.get('energyFields').set(beam)
            game.options.hideGui = true
            scene = key
            started = true
            frame = 0
            console.info('[DYSON-CAPTURE] scene '+scene)
        }
        // Fixed camera: capture every second client tick at the game's native framebuffer size.
        if ((age & 1) !== 0) return
        var tick = Number(clock.invoke(game.level))
        var at = receipt.drives().at(7).sample(tick)
        var name = 'dyson-'+scene+'-'+('0000'+frame++).slice(-4)
        Screens.grab(game.gameDirectory,name+'.png',game.getMainRenderTarget(),() => {})
        console.info('[DYSON-FRAME] '+name+','+tick+','+receipt.state()+','+receipt.dysonActive()
            +','+Network.delivered(receipt.dysonActive())+','+at.getSpeed()+','+at.getDeployment()+','+at.getLatchOpening())
    })
})()
