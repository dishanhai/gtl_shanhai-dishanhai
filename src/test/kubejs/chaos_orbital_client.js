// The companion server harness moves the camera through the device views.
;(function () {
    var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var BlockPos = Java.loadClass('net.minecraft.core.BlockPos')
    var controller = new BlockPos(4608, 166, 4096)
    var age = 0, afterFault = 0, shown = {}
    ClientEvents.tick(() => {
        var client = Minecraft.getInstance()
        var player = client.player
        if (!player || !client.level) return
        age++
        if (age === 1) client.options.hideGui = true
        var blockEntity = client.level.getBlockEntity(controller)
        if (blockEntity != null) {
            var tag = blockEntity.getUpdateTag()
            var state = tag.getString('state')
            if (state && state !== 'unformed' && !shown[state]) {
                shown[state] = true
                Screenshot.grab(client.gameDirectory, 'orbital-' + state + '.png', client.getMainRenderTarget(), () => {})
                console.info('[CHAOS-ORBITAL] CLIENT ' + state)
            }
        }
        if (shown.fault && ++afterFault > 100) client.stop()
        if (age > 4200) client.stop()
    })
}())
