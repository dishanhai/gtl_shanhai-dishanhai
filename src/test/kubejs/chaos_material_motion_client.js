;(() => {
    const Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    const Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const wall = new Pos(4670, 274, 4090)
    let age = 0, ready = 0
    ClientEvents.tick(() => {
        const game = Minecraft.getInstance(), player = game.player
        if (!game.level || !player) return
        if (game.screen) {
            game.setScreen(null)
            return
        }
        game.options.hideGui = true
        if (++age > 2400) {
            console.error('[ORBITAL-MOTION] specimen wall timed out')
            game.stop()
        }
        if (Math.floor(player.getX()) !== 4675 || Math.floor(player.getY()) !== 270
            || game.level.getBlockState(wall).isAir()) return
        if (++ready < 80 || (ready - 80) % 3 !== 0) return
        const frame = (ready - 80) / 3
        if (frame < 22) {
            Screenshot.grab(game.gameDirectory, 'motion-' + ('0' + frame).slice(-2) + '.png',
                            game.getMainRenderTarget(), () => {})
        } else if (frame === 33) {
            console.info('[ORBITAL-MOTION] COMPLETE (22 captures)')
            game.stop()
        }
    })
})()
