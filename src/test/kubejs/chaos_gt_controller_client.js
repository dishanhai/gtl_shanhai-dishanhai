// Shut down the isolated client after observing the server's synchronized result.
;(function () {
    var BlockPos = Java.loadClass('net.minecraft.core.BlockPos')
    var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var controller = new BlockPos(5120, 166, 4096)
    var age = 0, operating = 0
    ClientEvents.tick(() => {
        var client = Minecraft.getInstance()
        if (!client.player || !client.level) return
        age++
        var entity = client.level.getBlockEntity(controller)
        if (entity != null && entity.getUpdateTag().getBoolean('formed')) {
            var state = entity.getUpdateTag().getString('state')
            if (state !== 'dormant' && state !== 'unformed' && ++operating === 90) {
                Screenshot.grab(client.gameDirectory, 'chaos-gt-controller.png', client.getMainRenderTarget(), () => {})
                console.info('[CHAOS-GT] CLIENT synced operating controller')
            }
        }
        if (operating >= 110 || age > 3500) client.stop()
    })
}())
