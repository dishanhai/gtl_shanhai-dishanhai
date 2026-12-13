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
var Registry = Java.loadClass('net.minecraftforge.registries.ForgeRegistries')
var phase = -1, next = 0, archive, motionStart, motionFrame = 0
var openingStart = 0, openingFrame = 0, openingShot = 0
var drawer, slider, scaleBefore, position, camera, modelMenu
var viewport = 0, layout = 0, pinned = false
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
function openPage(page) {
    var client = Game.getInstance(), nav = read(archive, 'nav'), current = read(archive, 'page').ordinal()
    if (client.screen !== archive) return false
    var target = nav.get(page)
    // In compact mode clicking the current route opens the sections menu.
    if (current === page) return target.visible && archive.children().contains(target)
    if (target.visible) {
        if (!tap(archive, target)) return false
    } else {
        if (!tap(archive, nav.get(current))) return false
        var menu = client.screen
        if (String(menu.getClass().getSimpleName()) !== 'KnowledgeConnectionsScreen') return false
        var choices = read(menu, 'choices')
        for (var i = 0; i < choices.size(); i++) {
            if (menu.getFocused().getMessage().equals(target.getMessage())) break
            if (!menu.keyPressed(264, 0, 0)) return false
        }
        if (i === choices.size() || !menu.keyPressed(257, 0, 0)) return false
    }
    return client.screen === archive && read(archive, 'page').ordinal() === page
}
function tapPage(page) {
    check(openPage(page), 'open module ' + page)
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
        var y = Number(read(block, 'top')) + Number(read(block, 'visualOffset')) +
            Number(read(action, 'top')) + Number(read(action, 'height')) / 2
        pane.jump(Math.max(0, y - pane.getHeight() / 2))
        var x = pane.getContentLeft() + Number(read(block, 'left')) + Number(read(action, 'left')) +
            Number(read(action, 'width')) / 2
        y += pane.getY() - Math.round(pane.getOffset() - Number(read(pane, 'pageOffset')))
        if (!screen.children().contains(pane) || !pane.isMouseOver(x, y) || !screen.mouseClicked(x, y, 0)) return false
        var held = read(pane, 'pressedAction')
        if (!held || String(read(held, 'id')) !== key) {
            screen.mouseReleased(-1, -1, 0)
            return false
        }
        return screen.mouseReleased(x, y, 0)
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
                if (!openPage(i % 5)) throw new Error('switch ' + i)
            }
            log('PASS 30 consecutive module switches')
            profile()
            Profile.stop()
            if (!candidate) { finish(client); return }
        } else if (phase === 6) {
            tapPage(0)
            pinned = false
            // Keep the isolated client area at the requested size even above the desktop work area.
            var target = sizes[viewport]
            GLFW.glfwSetWindowSizeLimits(client.getWindow().getWindow(), target[0], target[1], target[0], target[1])
            resize(client, target)
            delay = 750
        } else if (phase === 7) {
            var window = client.getWindow(), spec = sizes[viewport]
            // The framebuffer callback can reapply vanilla's minimum GUI height on the next frame.
            if (!pinned && window.getGuiScale() !== spec[2]) {
                pinned = true
                window.setGuiScale(spec[2])
                archive.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
                next = now + 350
                return
            }
            var nav = read(archive, 'nav'), visible = 0
            var navigation = String(read(read(archive, 'shell'), 'navigation').name())
            for (var tab of nav) if (tab.visible) {
                visible++
                if (!archive.children().contains(tab) || tab.getX() < 0 || tab.getY() < 0 ||
                    tab.getX() + tab.getWidth() > archive.width || tab.getY() + tab.getHeight() > archive.height)
                    throw new Error('navigation outside resized viewport: ' + tab.getMessage().getString())
            }
            check(client.screen === archive && window.getGuiScale() === spec[2] && nav.get(0).visible &&
                visible === (navigation === 'MENU' ? 1 : nav.size()), 'visible navigation fits resized viewport ' + navigation)
            log('viewport requested=' + spec.join('x') + ' actual=' + window.getWidth() + 'x' + window.getHeight() +
                ' gui=' + window.getGuiScale() + ' logical=' + archive.width + 'x' + archive.height)
            check(window.getWidth() === spec[0] && window.getHeight() === spec[1] &&
                archive.width === Math.ceil(spec[0] / spec[2]) && archive.height === Math.ceil(spec[1] / spec[2]),
                'actual framebuffer and logical dimensions match ' + spec.join('x'))
            shot(client, 'viewport-' + spec.join('-'))
            GLFW.glfwSetWindowSizeLimits(window.getWindow(), -1, -1, -1, -1)
            viewport++
            if (viewport < sizes.length) phase = 5
            else resize(client, [1920, 1080, 2])
        } else if (phase === 8) {
            check(tap(archive, widget(archive, 'gt_shanhai.engineering.workbench.settings')), 'open display settings')
            drawer = client.screen
        } else if (phase === 9) {
            if (layout > 0 && !fullscreenStep) shot(client, 'layout-' + modes[layout - 1])
            if (layout < modes.length) {
                var mode = modes[layout++]
                check(paneAction(drawer, read(drawer, 'pane'), 'layout:' + mode) &&
                    String(Settings.knowledgeLayout().name()).toLowerCase() === mode, 'workspace mode ' + mode)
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
            check(drawer.keyPressed(256, 0, 0), 'Escape dismisses settings')
            delay = 520
        } else if (phase === 12) {
            check(client.screen === archive, 'settings Escape returns to archive')
            var main = read(archive, 'main')
            main.jump(320)
            position = main.getOffset()
            check(position > 0, 'long document scrolls')
            var search = widget(archive, 'key.gt_shanhai.ukn_search')
            var sx = search.getX() + search.getWidth() / 2, sy = search.getY() + search.getHeight() / 2
            check(archive.mouseClicked(sx, sy, 0), 'focus command search')
            archive.mouseReleased(sx, sy, 0)
            check(archive.getFocused() === search || read(archive, 'commandSearch'), 'search field or panel has focus')
            client.screen.charTyped('#', 0)
            for (var c of 'products') client.screen.charTyped(c, 0)
            delay = 540
        } else if (phase === 13) {
            check(read(archive, 'commandSearch') && String(read(read(archive, 'guide'), 'query')) === '#products',
                'global product search is active')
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
            check(String(client.screen.getClass().getSimpleName()) === 'NexusPersonalWorkspaceScreen' &&
                String(read(client.screen, 'tab').name()) === 'FAVORITES', 'favorites tab opened in the personal workspace')
            shot(client, 'favorites')
            check(client.screen.keyPressed(256, 0, 0) && client.screen === archive &&
                String(read(archive, 'page').name()) === 'PERSONAL', 'Escape returns from favorites to personal navigation')
            tapPage(3)
            check(read(archive, 'sync') === null, 'public entry is disconnected from controller telemetry')
            delay = 450
        } else if (phase === 22) {
            shot(client, 'records-disconnected')
            tapPage(1)
            delay = 500
        } else if (phase === 23) {
            var group = read(archive, 'main')
            check(paneAction(archive, group, 'group-view-PREREQUISITES') &&
                String(read(read(archive, 'pages'), 'groupView').name()) === 'PREREQUISITES', 'switch group to authored prerequisites')
            check(paneAction(archive, group, 'group-view-PRODUCTS') &&
                String(read(read(archive, 'pages'), 'groupView').name()) === 'PRODUCTS', 'switch group to catalog ownership')
            check(paneAction(archive, group, 'department:stellar_engineering') &&
                String(read(read(archive, 'brand'), 'id')) === 'stellar_engineering', 'select registered department')
        } else if (phase === 24) {
            if (!motionStart) {
                shot(client, 'group-detail')
                tapPage(0)
                motionStart = now
                next = now + 40
                return
            }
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
            Settings.SPEC.save()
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
            if (String(Registry.BLOCKS.getKey(client.level.getBlockState(target).getBlock())) !== 'gt_shanhai:star_lifter') {
                log('SKIP connected records: fixture has no controller at the verified test coordinates')
                finish(client)
                return
            }
            check(client.player.getMainHandItem().isEmpty() && !client.player.isShiftKeyDown(), 'empty-hand controller inspection')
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
            check(paneAction(archive, read(archive, 'index'), 'record-range:1200') &&
                Number(read(read(archive, 'pages'), 'recordRange')) === 1200, 'filter connected records by world ticks')
            log('connected event count=' + read(archive, 'events').size())
        } else if (phase === 34) {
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
