var MC = Java.loadClass('net.minecraft.client.Minecraft')
var Shot = Java.loadClass('net.minecraft.client.Screenshot')
var Projection = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGlassArText')
var Geometry = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.hostfx.HostFxGeometry')
var Meta = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
var Pos = Java.loadClass('net.minecraft.core.BlockPos')
var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
var Jade = Java.loadClass('snownee.jade.JadeClient')
var JadeTick = Java.loadClass('snownee.jade.overlay.WailaTickHandler')
var Id = Java.loadClass('net.minecraft.resources.ResourceLocation')
var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
var Int = Java.loadClass('java.lang.Integer')
var Text = Java.loadClass('net.minecraft.network.chat.Component')
var ForgeGui = Java.loadClass('net.minecraftforge.client.ForgeHooksClient')
var site = new Pos(1313,190,1129)
var stage = 0, due = 0, armed = false, started = Date.now(), terminal, deadline
var frames = [[1920,1080,2], [2560,1440,3], [2560,1600,2], [3840,2160,3], [2560,1080,2], [720,560,2]]
var locales = [['zh_tw','開啟機器終端'], ['en_us','Open terminal']]
var frameIndex = 0, localeIndex = 0, originalLocale, originalWidth, originalHeight, originalScale, reload

function axes(facing) {
    switch (String(facing)) {
        case 'east': return [1, 0, 90]
        case 'west': return [-1, 0, -90]
        case 'south': return [0, 1, 180]
        case 'north': return [0, -1, 0]
        default: throw new Error('Unexpected controller facing ' + facing)
    }
}

function move(game, host, distance, localZ) {
    var front = host.getFrontFacing()
    var center = Geometry.ringCenterInControllerFrame(front)
    var direction = axes(front)
    var xDir = direction[0], zDir = direction[1]
    var relativeX = (distance >= 0 ? 64.62 : 63.38) + distance
    var x = site.getX() + center[0] + .5 + relativeX * xDir - localZ * zDir
    var y = site.getY() + center[1] + .5 + 12.5 - 1.62
    var z = site.getZ() + center[2] + .5 + relativeX * zDir + localZ * xDir
    var yaw = distance >= 0 ? direction[2] : (direction[2] + 180) % 360
    game.player.connection.sendCommand('tp @s '+x+' '+y+' '+z+' '+yaw+' 0')
    console.info('[GUIXU-INDUSTRIAL] CAMERA front=' + front + ' distance=' + distance + ' at=' + x + ',' + y + ',' + z + ' yaw=' + yaw)
}

function verifyJade(detailed) {
    var panel = JadeTick.instance().tooltipRenderer.getTooltip()
    if (panel.get(new Id('gt_shanhai','guixu_energy_telemetry')).isEmpty())
        throw new Error('the Guixu data provider is missing')
    if (!panel.get(new Id('gt_shanhai','primordial_omega_engine_info')).isEmpty())
        throw new Error('the core is still reported as a Primordial Omega Engine')
    if (!panel.get(new Id('gtceu','multiblock_structure')).isEmpty())
        throw new Error('the native structure row duplicates the Guixu row')
    if (!detailed && !panel.get(new Id('gtlcore','recipe_multiplier_provider')).isEmpty())
        throw new Error('recipe multipliers are visible in the compact Jade summary')
    console.info('[GUIXU-INDUSTRIAL] PASS Jade ' + (detailed ? 'details' : 'default') + ' provider coordination')
}

function capture(game, name) {
    Shot.grab(game.gameDirectory, 'industrial-v2-' + name + '.png', game.getMainRenderTarget(), () => {})
    var samples = []
    for (var nanos of game.getFrameTimer().getLog()) if (nanos > 0) samples.push(Number(nanos) / 1000000)
    samples.sort((a,b) => a-b)
    var count = samples.length
    var mean = count ? samples.reduce((a,b) => a+b,0) / count : 0
    var p99 = count ? samples[Math.floor((count - 1) * .99)] : 0
    var slowest = samples.slice(count - Math.max(1, Math.ceil(count * .01)))
    var low = count ? 1000 * slowest.length / slowest.reduce((a,b) => a+b,0) : 0
    console.info('[GUIXU-INDUSTRIAL] SHOT ' + name + ' ' + game.getWindow().getWidth() + 'x' + game.getWindow().getHeight()
        + ' lines=' + Projection.linesDrawn() + ' frames=' + count + ' meanFrameMs=' + mean.toFixed(3)
        + ' p99FrameMs=' + p99.toFixed(3) + ' low1Fps=' + low.toFixed(2) + ' ' + Projection.stats())
}

function click(screen,x,y) {
    screen.mouseClicked(x,y,0)
    screen.mouseReleased(x,y,0)
}

function resize(game, w, h, scale) {
    var window = game.getWindow()
    GLFW.glfwRestoreWindow(window.getWindow())
    game.options.guiScale().set(Int.valueOf(String(scale)))
    window.setWindowed(w, h)
    GLFW.glfwSetWindowSize(window.getWindow(), w, h)
    game.resizeDisplay()
    if (game.screen) game.screen.resize(game, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}

function inspectWindow(game) {
    if (!game.screen || !game.screen.getMenu || game.screen.getMenu().slots.size() !== 41)
        throw new Error('resizing or reloading lost the original machine menu')
    var window = game.getWindow()
    var root = game.screen.getMenu().getModularUI().mainGroup.widgets.get(0)
    var bounds = [root.getPositionX(),root.getPositionY(),root.getSizeWidth(),root.getSizeHeight()]
    var width = window.getGuiScaledWidth(), height = window.getGuiScaledHeight()
    if (bounds[0] < 0 || bounds[1] < 0 || bounds[0]+bounds[2] > width || bounds[1]+bounds[3] > height)
        throw new Error('menu bounds ' + bounds + ' exceed GUI ' + width + 'x' + height)
}

ClientEvents.tick(() => {
    var game = MC.getInstance()
    var now = Date.now()
    if (stage >= 20) return
    if (!game.player) {
        if (now - started > 180000) { stage = 99; console.error('[GUIXU-INDUSTRIAL] world timeout'); game.stop() }
        return
    }
    if (!armed) { armed = true; due = now + 6500; deadline = now + 65000 }
    if (stage < 7 && game.screen) game.setScreen(null)
    if (now < due) return
    try {
        var host = Meta.getMachine(game.level, site)
        if (!host) {
            if (now < deadline) return
            throw new Error('fixture controller unavailable')
        }
        var wait = 3000
        switch (stage++) {
        case 0:
            game.player.connection.sendCommand('gamemode spectator @s')
            move(game,host,4,6.5)
            wait = 6000
            break
        case 1:
            capture(game, 'near')
            move(game,host,11,0.5)
            wait = 6000
            break
        case 2:
            capture(game, 'middle')
            move(game,host,-20,0.5)
            wait = 6000
            break
        case 3:
            capture(game, 'far')
            game.player.connection.sendCommand('gamemode creative @s')
            var f = host.getFrontFacing()
            var direction = axes(f)
            var yaw = direction[2]
            game.player.connection.sendCommand('tp @s ' + (1313.5 + 2*direction[0]) + ' 190 ' + (1129.5 + 2*direction[1]) + ' ' + yaw + ' 24')
            wait = 5000
            break
        case 4:
            capture(game, 'jade')
            verifyJade(false)
            Jade.showDetails.setDown(true)
            break
        case 5:
            capture(game, 'jade-details')
            verifyJade(true)
            Jade.showDetails.setDown(false)
            break
        case 6:
            deadline = now + 12000
            var face = host.getFrontFacing()
            game.gameMode.useItemOn(game.player, Hand.MAIN_HAND, new Hit(Vec.atCenterOf(site), face, site,false))
            break
        case 7:
            if (!game.screen || !game.screen.getMenu) {
                if (now > deadline) throw new Error('controller terminal did not open')
                var tf = host.getFrontFacing()
                game.gameMode.useItemOn(game.player, Hand.MAIN_HAND, new Hit(Vec.atCenterOf(site), tf, site,false))
                stage--
                wait = 750
                break
            }
            terminal = game.screen
            capture(game,'terminal')
            var shell = terminal.getMenu().getModularUI().mainGroup.widgets.get(0)
            var page = shell.getPageContainer().widgets.get(0)
            console.info('[GUIXU-INDUSTRIAL] MENU slots=' + terminal.getMenu().slots.size())
            click(terminal, page.getPositionX() + Math.floor((page.getSizeWidth()+4)/10)-2,
                page.getPositionY()+page.getSizeHeight()-9)
            break
        case 8:
            capture(game,'topology')
            if (String(Projection.stats()).indexOf('LOD=') >= 0 && game.screen && game.screen !== terminal) {
                click(game.screen, game.getWindow().getGuiScaledWidth()/2,12)
                var query = 'slot-12'
                for (var i=0; i<query.length; i++) game.screen.charTyped(query.charAt(i),0)
                var focused = game.screen.getFocused()
                if (!focused || String(focused.getValue()) !== query) throw new Error('topology search did not get keyboard input')
                console.info('[GUIXU-INDUSTRIAL] PASS topology search accepts keyboard input')
            }
            break
        case 9:
            capture(game, 'topology-search')
            ForgeGui.popGuiLayer(game)
            if (game.screen !== terminal) throw new Error('return from topology lost the parent workbench')
            originalLocale = String(game.getLanguageManager().getSelected())
            originalWidth = game.getWindow().getWidth()
            originalHeight = game.getWindow().getHeight()
            originalScale = Number(game.options.guiScale().get())
            resize(game, frames[0][0], frames[0][1], frames[0][2])
            break
        case 10:
            verifyFrame(game)
            frameIndex++
            if (frameIndex < frames.length) {
                var next = frames[frameIndex]
                resize(game, next[0], next[1], next[2])
                stage--
            } else {
                game.getLanguageManager().setSelected(locales[0][0])
                reload = game.reloadResourcePacks()
                deadline = now + 300000
            }
            break
        case 11:
            if (!reload.isDone() && now < deadline) { stage--; wait = 800; break }
            if (!reload.isDone()) throw new Error('resource reload did not finish within five minutes')
            if (reload.isCompletedExceptionally()) throw new Error('resource reload returned an exception')
            inspectWindow(game)
            var locale = locales[localeIndex]
            var title = Text.translatable('gt_shanhai.guixu.archive.industrial.control.terminal').getString()
            if (String(title) !== locale[1]) throw new Error('did not load the expected ' + locale[0] + ' translation')
            capture(game, 'narrow-' + locale[0])
            console.info('[GUIXU-INDUSTRIAL] PASS resource reload and narrow menu in ' + locale[0])
            localeIndex++
            game.getLanguageManager().setSelected(localeIndex < locales.length ? locales[localeIndex][0] : originalLocale)
            reload = game.reloadResourcePacks()
            deadline = now + 300000
            if (localeIndex < locales.length) stage--
            break
        case 12:
            if (!reload.isDone() && now < deadline) { stage--; wait = 800; break }
            if (!reload.isDone() || reload.isCompletedExceptionally()) throw new Error('could not restore fixture locale')
            resize(game, originalWidth, originalHeight, originalScale)
            console.info('[GUIXU-INDUSTRIAL] COMPLETE window and language matrix')
            stage = 20
            game.stop()
            break
        }
        due = now + wait
    } catch(e) {
        console.error('[GUIXU-INDUSTRIAL] FAILED stage=' + stage + ' ' + e)
        stage = 99
        game.stop()
    }
})

function verifyFrame(game) {
    inspectWindow(game)
    var target = frames[frameIndex]
    var window = game.getWindow()
    var name = target[0] + 'x' + target[1] + '-scale-' + target[2]
    var actual = window.getWidth() + 'x' + window.getHeight()
    console.info('[GUIXU-INDUSTRIAL] ' + (actual === target[0] + 'x' + target[1] ? 'PASS' : 'OBSERVED')
        + ' requested=' + name + ' actual=' + actual + ' guiScale=' + window.getGuiScale())
    capture(game, 'window-' + name)
}
