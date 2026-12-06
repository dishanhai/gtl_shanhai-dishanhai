// Captures the actual presented main render target, with no replacement framebuffer.
;(() => {
    const Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    const Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    const Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    const Config = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig')
    const Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig$Quality')
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const control = new Pos(4608, 166, 4096)
    const values = Config.SPEC.getValues().valueMap()
    let age = 0, pending = null, showHand = false
    NetworkEvents.dataReceived('chaos_v6_camera', event => {
        pending = [String(event.data.getString('name')), event.data.getInt('frame')]
    })
    ClientEvents.tick(() => {
        const game = Minecraft.getInstance()
        if (!game.level || !game.player) return
        if (game.screen) { game.setScreen(null); return }
        if (++age > 4700) { console.error('[CHAOS-V6] TIMEOUT'); game.stop(); return }
        game.options.hideGui = !showHand
        if (!pending) return
        const name = pending[0], step = pending[1]
        pending = null
        if (name === 'complete') {
            console.info('[CHAOS-V6] COMPLETE live comparison')
            game.stop()
            return
        }
        if (step === 30 || (name === 'crossing' && step === 0)) {
            showHand = name === 'hand'
            values.get('quality').set(name === 'low-quality' ? Quality.VERY_LOW
                : name === 'high-quality' ? Quality.VERY_HIGH : Quality.MEDIUM)
            values.get('hdr').set(name.indexOf('hdr-') === 0)
            values.get('bloom').set(name === 'hdr-bloom')
        }
        if (step === 48 && name !== 'crossing') {
            Profile.mark('Chaos.V6TestStart.' + name)
            return
        }
        if (step !== 75 && name !== 'crossing') return
        const suffix = name === 'crossing' ? '-' + ('000' + step).slice(-3) : ''
        Screenshot.grab(game.gameDirectory, 'chaos-v6-' + name + suffix + '.png', game.getMainRenderTarget(), () => {})
        if (name !== 'crossing') {
            Profile.mark('Chaos.V6TestEnd.' + name)
            var controller = game.level.getBlockEntity(control)
            var tag = controller.getUpdateTag()
            var camera = game.gameRenderer.getMainCamera().getPosition()
            console.info('[CHAOS-V6] ' + name + ' state=' + tag.getString('state') + ' seed='
                + tag.get('seed') + ' load=' + tag.getInt('load') + ' tick=' + game.level.getDayTime()
                + ' camera=' + camera + ' quality=' + values.get('quality').get()
                + ' hdr=' + values.get('hdr').get() + ' bloom=' + values.get('bloom').get()
                + ' graphics=' + game.options.graphicsMode().get())
        }
    })
})()
