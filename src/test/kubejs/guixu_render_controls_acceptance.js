// Author: dishanhai
// Run in the disposable Forge engineering world used by guixu_dual_horizon_acceptance.js.
var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
var Machine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
var Guixu = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine')
var Pos = Java.loadClass('net.minecraft.core.BlockPos')
var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
var Face = Java.loadClass('net.minecraft.core.Direction')
var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
var site = new Pos(1313, 190, 1129)
var clickSite = new Hit(new Vec(1314, 190.5, 1129.5), Face.EAST, site, false)
var stage = 0, due = 0, deadline = 0, menu, panel, initial, sample, failure, radiusStep

function field(object, name) {
    var member = object.getClass().getDeclaredField(name)
    member.setAccessible(true)
    return member.get(object)
}

function click(x, y) {
    menu.mouseClicked(x, y, 0)
    menu.mouseReleased(x, y, 0)
}

function sampleHost(game) {
    sample = null
    var server = game.getSingleplayerServer()
    server.execute(() => {
        try {
            var host = Machine.getMachine(server.overworld(), site)
            sample = [host.isHostLensEnabled(), host.isHostArMaskEnabled(), host.isHostFxEnabled(),
                host.isHostLegacyBlackHole(), host.isHostWhiteHole(), host.isHostOuterStarsEnabled(),
                host.isHostNebulaEnabled(), host.getHostBlackHoleRadiusTenths()]
        } catch (error) {
            failure = String(error)
        }
    })
}

ClientEvents.tick(() => {
    var game = Minecraft.getInstance(), now = Date.now()
    if (stage === 99 || !game.player || now < due) return
    try {
        if (failure) throw new Error(failure)
        switch (stage) {
        case 0:
            game.player.connection.sendCommand('tp @s 1316.5 190 1129.5 90 0')
            deadline = now + 30000
            break
        case 1:
            if (!game.screen || !game.screen.getMenu) {
                if (now > deadline) throw new Error('Guixu menu did not open')
                game.gameMode.useItemOn(game.player, Hand.MAIN_HAND, clickSite)
                due = now + 700
                return
            }
            menu = game.screen
            var workbench = menu.getMenu().getModularUI().mainGroup.widgets.get(0)
            var tabs = workbench.getConfiguratorPanel().getTabs()
            for (var tab of tabs) {
                if (String(field(tab, 'configurator').getClass().getSimpleName()) !== 'RenderPanelConfigurator') continue
                var button = field(tab, 'button')
                click(button.getPositionX() + 8, button.getPositionY() + 8)
                panel = field(tab, 'view').widgets.get(0)
                break
            }
            if (!panel) throw new Error('render panel is missing')
            sampleHost(game)
            break
        case 2:
            if (!sample || !panel.isVisible()) throw new Error('render panel did not open or server read did not finish')
            initial = sample
            var x = panel.getPositionX(), y = panel.getPositionY()
            for (var row of [113, 133, 153]) {
                click(x + 30, y + row)
                click(x + 110, y + row)
            }
            radiusStep = initial[7] >= Guixu.HOST_HOLE_RADIUS_TENTHS_MAX ? -1 : 1
            click(x + (radiusStep > 0 ? 138 : 72), y + 93)
            break
        case 3:
            sampleHost(game)
            break
        case 4:
            if (!sample) throw new Error('server read did not finish')
            for (var index of [0, 1, 2, 5, 6]) {
                if (sample[index] === initial[index]) throw new Error('toggle did not reach server at index ' + index)
            }
            if (sample[3] === initial[3] && sample[4] === initial[4]) throw new Error('hole style did not reach server')
            if (sample[7] !== initial[7] + radiusStep) throw new Error('radius step did not reach server')
            console.info('[GUIXU-RENDER-CONTROLS] PASS six toggles and radius step reached server')
            stage = 99
            game.stop()
            return
        }
        stage++
        due = now + 1800
    } catch (error) {
        console.error('[GUIXU-RENDER-CONTROLS] FAIL ' + error)
        stage = 99
        game.stop()
    }
})
