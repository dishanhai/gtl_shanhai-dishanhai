// Author: dishanhai
// Run in an isolated Forge client with the Star Harvester dossier available.
var candidate = true
var Game = Java.loadClass('net.minecraft.client.Minecraft')
var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var Shots = Java.loadClass('net.minecraft.client.Screenshot')
var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
var Settings = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var Layouts = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeLayout')
var Motion = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeMotion')
var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
var Pos = Java.loadClass('net.minecraft.core.BlockPos')
var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
var Direction = Java.loadClass('net.minecraft.core.Direction')
var phase = -1, next = 0, archive, motionStart, motionFrame = 0
var openingStart = 0, openingFrame = 0, openingShot = 0
var drawer, slider, scaleBefore, position, camera, modelMenu
var viewport = 0, layout = 0
var fullscreenStep = 0
var rapidSwitch = 0
var sizes = [[1920, 1080, 2], [2560, 1440, 3], [3840, 2160, 4], [820, 600, 2], [960, 540, 3]]
var modes = ['focus', 'engineering', 'immersive', 'compact', 'split', 'standard']

function read(value, name) {
    var field = value.getClass().getDeclaredField(name)
    field.setAccessible(true)
    return field.get(value)
}
function call(value, name) {
    for (var method of value.getClass().getDeclaredMethods()) {
        if (String(method.getName()) === name && method.getParameterCount() === 0) {
            method.setAccessible(true)
            return method.invoke(value)
        }
    }
    throw new Error('missing method ' + name)
}
function click(screen, x, y) {
    return screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0)
}
function tap(screen, widget) {
    return click(screen, widget.getX() + widget.getWidth() / 2, widget.getY() + widget.getHeight() / 2)
}
function tapPage(page) {
    check(tap(archive, read(archive, 'nav').get(page)) && read(archive, 'page').ordinal() === page, 'open module ' + page)
}
function widget(screen, key) {
    for (var child of screen.children()) {
        var value = child.getMessage && child.getMessage().getContents()
        if (value && value.getKey && String(value.getKey()) === key && child.visible && child.active) return child
    }
    throw new Error('missing widget ' + key)
}
function paneAction(screen, pane, key) {
    for (var block of read(pane, 'blocks')) for (var action of read(block, 'actions')) {
        if (String(read(action, 'id')) !== key) continue
        var y = Number(read(block, 'top')) + Number(read(action, 'top')) + Number(read(action, 'height')) / 2
        pane.jump(Math.max(0, y - pane.getHeight() / 2))
        return click(screen, pane.getContentLeft() + Number(read(block, 'left')) + Number(read(action, 'left')) +
            Number(read(action, 'width')) / 2, pane.getY() + y - Math.round(pane.getOffset() - Number(read(pane, 'pageOffset'))))
    }
    return false
}
function log(message) { console.info('[UKN-V2] ' + message) }
function check(ok, message) {
    if (!ok) throw new Error(message)
    log('PASS ' + message)
}
function shot(client, name) { Shots.grab(client.gameDirectory, name + '.png', client.getMainRenderTarget(), () => {}) }
function resize(client, spec) {
    var win = client.getWindow()
    GLFW.glfwSetWindowAttrib(win.getWindow(), 131077, 0)
    win.setWindowed(spec[0], spec[1])
    GLFW.glfwSetWindowSize(win.getWindow(), spec[0], spec[1])
    client.resizeDisplay()
    win.setGuiScale(spec[2])
    if (client.screen) client.screen.resize(client, win.getGuiScaledWidth(), win.getGuiScaledHeight())
}
function profile() {
    for (var sample of Profile.report()) log('PROFILE ' + sample)
}
function finish(client) {
    log('COMPLETE')
    phase = 99
    client.stop()
}

ClientEvents.tick(() => {
    var client = Game.getInstance(), now = Date.now()
    if (!client.player || phase === 99) return
    if (!next) next = now + 2300
    if (candidate && phase === 0 && openingStart && now - openingStart <= 940 && now - openingShot >= 65) {
        if (client.screen && String(client.screen.getClass().getName()).endsWith('StellarEngineeringArchive')) {
            shot(client, 'opening-' + ('0' + openingFrame++).slice(-2))
            openingShot = now
        }
    }
    if (now < next) return
    var delay = 350
    try {
        if (phase === -1) {
            Settings.setKnowledgeLayout(Layouts.STANDARD)
            Settings.setKnowledgeUiScale(100)
            if (candidate) {
                Settings.setNexusAccounts(Java.loadClass('java.util.Collections').emptyList())
                openingStart = now
            }
            check(Commands.runCommand('ukn gt_shanhai:star_lifter'), 'open Star Harvester dossier through /ukn')
            delay = 6500
        } else if (phase < 5) {
            if (!archive) archive = client.screen
            if (phase === 0) Profile.start()
            check(read(archive, 'page').ordinal() === phase, 'expected module ' + phase)
            var win = client.getWindow()
            shot(client, 'module-' + phase)
            log('captured module ' + phase + ' at ' + win.getWidth() + 'x' + win.getHeight() + ' GUI ' + win.getGuiScale())
            if (phase < 4) tapPage(phase + 1)
            delay = 2800
        } else if (phase === 5) {
            for (var i = 0; i < 30; i++) {
                var index = i % 5, w = read(archive, 'nav').get(index)
                if (!tap(archive, w) || read(archive, 'page').ordinal() !== index) throw new Error('switch ' + i)
            }
            log('PASS 30 consecutive module switches')
            profile()
            Profile.stop()
            if (!candidate) { finish(client); return }
        } else if (phase === 6) {
            tapPage(0)
            resize(client, sizes[viewport])
            delay = 750
        } else if (phase === 7) {
            var window = client.getWindow(), spec = sizes[viewport]
            check(read(archive, 'nav').get(4).getX() < archive.width, 'navigation stays inside resized viewport')
            log('viewport requested=' + spec.join('x') + ' actual=' + window.getWidth() + 'x' + window.getHeight() +
                ' gui=' + window.getGuiScale())
            shot(client, 'viewport-' + spec.join('-'))
            viewport++
            if (viewport < sizes.length) phase = 5
            else resize(client, [1920, 1080, 2])
        } else if (phase === 8) {
            check(tap(archive, widget(archive, 'gt_shanhai.engineering.workbench.settings')), 'open display settings')
            drawer = client.screen
        } else if (phase === 9) {
            if (layout < modes.length) {
                var mode = modes[layout++]
                check(paneAction(drawer, read(drawer, 'pane'), 'layout:' + mode) &&
                    String(Settings.knowledgeLayout().name()).toLowerCase() === mode, 'workspace mode ' + mode)
                shot(client, 'layout-' + mode)
                phase = 8
            } else if (fullscreenStep < 2) {
                fullscreenStep++
                check(paneAction(drawer, read(drawer, 'pane'), 'fullscreen'), 'toggle workspace fullscreen through settings')
                check(String(Settings.knowledgeLayout().name()) === 'STANDARD', 'fullscreen preserves workspace mode')
                phase = 8
                delay = 650
            } else {
                shot(client, 'settings')
                scaleBefore = Settings.knowledgeUiScale()
                check(paneAction(drawer, read(drawer, 'pane'), 'scale'), 'open native interface scale slider')
                slider = read(client.screen, 'slider')
                delay = 300
            }
        } else if (phase === 10) {
            var sx = slider.getX() + slider.getWidth() - 5, sy = slider.getY() + slider.getHeight() / 2
            check(client.screen.mouseClicked(sx, sy, 0) && Settings.knowledgeUiScale() > scaleBefore, 'slider previews interface scale')
            check(client.screen.keyPressed(256, 0, 0) && Settings.knowledgeUiScale() === scaleBefore, 'Escape cancels slider drag')
            check(click(client.screen, sx, sy) && Settings.knowledgeUiScale() > scaleBefore, 'slider release commits interface scale')
            shot(client, 'settings-slider')
            client.screen.onClose()
        } else if (phase === 11) {
            check(paneAction(drawer, read(drawer, 'pane'), 'reset') && Settings.knowledgeUiScale() === 100, 'restore display defaults')
            drawer.onClose()
            delay = 520
        } else if (phase === 12) {
            check(client.screen === archive, 'settings Escape returns to archive')
            var main = read(archive, 'main')
            main.jump(320)
            position = main.getOffset()
            check(position > 0, 'long document scrolls')
            check(tap(archive, widget(archive, 'gt_shanhai.ukn.search')), 'open command search')
            client.screen.charTyped('#', 0)
            for (var c of 'products') client.screen.charTyped(c, 0)
            delay = 540
        } else if (phase === 13) {
            check(read(archive, 'commandSearch'), 'global search is active')
            shot(client, 'command-search')
            check(archive.keyPressed(264, 0, 0), 'Down selects a real catalog result')
            check(archive.keyPressed(257, 0, 0) && read(archive, 'page').ordinal() === 2, 'Enter opens a product result')
            delay = 550
        } else if (phase === 14) {
            var projection = read(archive, 'projection')
            check(projection.isController() && !projection.isBlueprint(), 'engineering document blueprint mode does not leak into the product viewport')
            var x = projection.getX() + projection.getWidth() / 2, y = projection.getY() + projection.getHeight() / 2
            camera = read(projection, 'camera')
            var yaw = Number(call(camera, 'yaw')), zoom = Number(call(camera, 'targetZoom'))
            var wheel = archive.mouseScrolled(x, y, zoom > 3 ? -1 : 1)
            check(wheel && Number(call(camera, 'targetZoom')) !== zoom, 'real viewport zoom changes target')
            check(archive.mouseClicked(x, y, 0) && archive.mouseDragged(x + 38, y + 11, 0, 38, 11) &&
                archive.mouseReleased(x + 38, y + 11, 0), 'model drag reaches camera')
            check(Number(call(camera, 'yaw')) !== yaw, 'real viewport rotates')
            check(archive.keyPressed(70, 0, 0) && read(archive, 'projectionFullscreen'), 'model enters its own fullscreen viewport')
            delay = 450
        } else if (phase === 15) {
            shot(client, 'model-fullscreen')
            check(archive.keyPressed(256, 0, 0) && !read(archive, 'projectionFullscreen'), 'Escape restores product workspace')
            delay = 480
        } else if (phase === 16) {
            check(tap(archive, widget(archive, 'gt_shanhai.ukn.projection.tools')), 'open actual model tools')
            modelMenu = client.screen
        } else if (phase === 17) {
            var projection = read(archive, 'projection')
            var ringBefore = projection.selectedRing()
            check(tap(modelMenu, widget(modelMenu, 'gt_shanhai.engineering.workbench.rings')) &&
                projection.selectedRing() !== ringBefore, 'select a registered model ring')
        } else if (phase === 18) {
            tapPage(0)
            var tab = read(archive, 'nav').get(0)
            check(!tab.isMouseOver(tab.getX(), tab.getY()) &&
                tab.isMouseOver(tab.getX() + tab.getWidth() / 2, tab.getY() + tab.getHeight() / 2),
                'round tab corners share drawing and hit geometry')
            check(Math.abs(read(archive, 'main').getOffset() - position) < 2, 'returning from product restores document scroll')
            check(Commands.runCommand('ukn gt_shanhai:star_lifter#magnetic-coupling'), 'open real chapter deep link')
            delay = 520
        } else if (phase === 19) {
            check(tap(archive, widget(archive, 'gt_shanhai.ukn.selector.history')), 'open reading history menu')
            delay = 430
        } else if (phase === 20) {
            shot(client, 'reading-history')
            check(tap(client.screen, widget(client.screen, 'gt_shanhai.ukn.navigation.back')), 'navigate Back in reading history')
            check(Math.abs(read(archive, 'main').getOffset() - position) < 2, 'reading Back restores scroll location')
            check(tap(archive, widget(archive, 'gt_shanhai.ukn.selector.favorites')), 'open archive favorites')
            delay = 430
        } else if (phase === 21) {
            shot(client, 'favorites')
            if (read(archive, 'compactIndex')) {
                check(archive.keyPressed(256, 0, 0), 'Escape closes compact archive favorites')
            } else {
                check(tap(archive, widget(archive, 'gt_shanhai.ukn.selector.favorites')), 'return to navigation from docked favorites')
            }
            tapPage(3)
            check(read(archive, 'sync') === null, 'public entry is disconnected from controller telemetry')
            delay = 450
        } else if (phase === 22) {
            shot(client, 'records-disconnected')
            tapPage(1)
            delay = 500
        } else if (phase === 23) {
            var group = read(archive, 'main')
            check(paneAction(archive, group, 'group-view-PREREQUISITES'), 'switch group to authored prerequisites')
            check(paneAction(archive, group, 'group-view-PRODUCTS'), 'switch group to catalog ownership')
            check(paneAction(archive, group, 'stellar_engineering'), 'select registered department')
            shot(client, 'group-detail')
            tapPage(0)
            motionStart = now
            delay = 40
        } else if (phase === 24) {
            shot(client, 'motion-' + ('0' + motionFrame).slice(-2))
            motionFrame++
            if (now - motionStart < 380) { phase = 23; delay = 45 }
        } else if (phase === 25) {
            tapPage((rapidSwitch + 1) % 5)
            rapidSwitch++
            if (rapidSwitch < 30) { phase = 24; delay = 45 }
            else log('PASS 30 switches with rendered transitions in between')
        } else if (phase === 26) {
            tapPage(4)
            archive.onClose()
            check(Commands.runCommand('ukn gt_shanhai:star_lifter'), 'reopen while closing')
            delay = 800
        } else if (phase === 27) {
            archive = client.screen
            check(String(read(read(archive, 'nexus'), 'state').name()) === 'INTERACTIVE', 'reopened archive reaches interactive state')
            Settings.setKnowledgeMotion(Motion.REDUCED)
            archive.onClose()
            delay = 450
        } else if (phase === 28) {
            check(Commands.runCommand('ukn gt_shanhai:star_lifter'), 'open with reduced motion')
            delay = 500
        } else if (phase === 29) {
            archive = client.screen
            check(String(read(read(archive, 'nexus'), 'access').name()) === 'REDUCED_MOTION', 'reduced motion affects actual opening')
            shot(client, 'reduced-motion')
            archive.onClose()
            delay = 450
        } else if (phase === 30) {
            client.player.connection.sendCommand('tp @s 605 205 514')
            delay = 2400
        } else if (phase === 31) {
            var target = new Pos(602, 204, 514)
            if (client.level.getBlockState(target).isAir()) {
                log('SKIP connected records: fixture has no controller at the verified test coordinates')
                finish(client)
                return
            }
            client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
                new Hit(new Vec(603, 204.5, 514.5), Direction.EAST, target, false))
            delay = 2800
        } else if (phase === 32) {
            var terminal = client.screen && client.screen.getMenu && client.screen.getMenu().getModularUI()
            var view = null
            if (terminal) for (var node of terminal.getFlatWidgetCollection()) {
                if (String(node.getClass().getName()).endsWith('StarLifterTerminalView')) view = node
            }
            if (!view) {
                log('SKIP connected records: fixture did not open the Star Harvester terminal')
                finish(client)
                return
            }
            call(view, 'openEventLog')
            delay = 650
        } else if (phase === 33) {
            archive = client.screen
            check(read(archive, 'page').ordinal() === 3 && read(archive, 'sync') !== null, 'connected event log uses the live controller')
            check(read(archive, 'telemetry').getReady(), 'real controller telemetry finished synchronizing')
            check(paneAction(archive, read(archive, 'index'), 'record-range:1200'), 'filter connected records by world ticks')
            log('connected event count=' + read(archive, 'events').size())
            shot(client, 'records-connected')
            finish(client)
            return
        }
        phase++
        next = now + delay
    } catch (error) {
        console.error('[UKN-V2] FAIL phase=' + phase + ' ' + error)
        phase = 99
        client.stop()
    }
})
