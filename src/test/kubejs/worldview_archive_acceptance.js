// Author: dishanhai
// Run against a disposable Forge world with the three localized worldview archives installed.
var WorldviewClient = Java.loadClass('net.minecraft.client.Minecraft')
var WorldviewCommands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var WorldviewScreenshot = Java.loadClass('net.minecraft.client.Screenshot')
var WorldviewProfile = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
var WorldviewGuideResources = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.GuideResources')
var WorldviewGuideId = Java.loadClass('com.dishanhai.uge.GuideId')
var WorldviewConfig = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var WorldviewMotion = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeMotion')
var WorldviewGlfw = Java.loadClass('org.lwjgl.glfw.GLFW')
var WorldviewList = Java.loadClass('java.util.ArrayList')
var worldviewObservatory = Java.loadClass('java.lang.Boolean').getBoolean('gtsh.worldview.observatory')
var worldviewRequirePingFang = Java.loadClass('java.lang.Boolean').getBoolean('gtsh.worldview.requirePingFang')
var WorldviewTypography = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.KnowledgeTypography')
var WorldviewComponent = Java.loadClass('net.minecraft.network.chat.Component')
var WorldviewStyle = Java.loadClass('net.minecraft.network.chat.Style')

var worldviewStage = 0
var worldviewAfter = 0
var worldviewDeadline = 0
var worldviewReadyAt = 0
var worldviewOpenedAt = 0
var worldviewPin = null
var worldviewCosmologyRequested = false
var worldviewNarrowResizeAttempts = 0
var worldviewNarrowResizeAt = 0

function worldviewField(owner, name) {
    var field = owner.getClass().getDeclaredField(name)
    field.setAccessible(true)
    return field.get(owner)
}

function worldviewComponentWidth(font, text) {
    for (var method of WorldviewClient.getInstance().font.getClass().getMethods()) {
        var parameters = method.getParameterTypes()
        if (parameters.length === 1 && String(parameters[0].getName()) === 'net.minecraft.network.chat.FormattedText' &&
            String(method.getReturnType().getName()) === 'int') {
            return Number(method.invoke(font, [text]))
        }
    }
    throw new Error('Missing Font.width(FormattedText)')
}

function worldviewCheck(condition, label) {
    if (!condition) throw new Error(label)
    console.info('[WORLDVIEW-UKN] PASS ' + label)
}

function worldviewOpen(document) {
    worldviewOpenedAt = Date.now()
    worldviewDeadline = worldviewOpenedAt + 20000
    worldviewReadyAt = 0
    worldviewCheck(WorldviewCommands.runCommand('ukn gt_shanhai:' + document), 'open ' + document)
}

function worldviewGraph(screen, id, now) {
    if (now > worldviewDeadline) throw new Error('graph did not open: ' + id)
    if (screen == null || String(screen.getClass().getSimpleName()) !== 'KnowledgeGraphScreen') return false
    var graph = worldviewField(screen, 'state').getGraph()
    if (String(graph.getId()) !== id || worldviewField(screen, 'geometry') == null) return false
    if (!worldviewReadyAt) {
        worldviewReadyAt = now
        console.info('[WORLDVIEW-UKN] ' + id + ' nodeCount=' + graph.getNodes().size() + ' firstReadyMs=' + (now - worldviewOpenedAt))
    }
    return now >= worldviewReadyAt + 500
}

function worldviewShot(client, name) {
    WorldviewScreenshot.grab(client.gameDirectory, 'worldview-' + name + '.png', client.getMainRenderTarget(), () => {})
}

function worldviewCheckFit(screen, label) {
    var bounds = worldviewField(screen, 'geometry').getRouting().bounds()
    var view = worldviewField(screen, 'state').getCamera().world(worldviewField(screen, 'view'))
    worldviewCheck(view.contains(bounds.left(), bounds.top()) && view.contains(bounds.right(), bounds.bottom()), label)
}

function worldviewResize(client, width, height, guiScale) {
    var window = client.getWindow()
    WorldviewGlfw.glfwSetWindowAttrib(window.getWindow(), 131077, 0)
    window.setWindowed(width, height)
    WorldviewGlfw.glfwSetWindowSize(window.getWindow(), width, height)
    window.setWidth(width)
    window.setHeight(height)
    client.resizeDisplay()
    window.setGuiScale(guiScale)
    if (client.screen) client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}

function worldviewSelect(screen, node) {
    screen.keyPressed(70, 0, 2)
    for (var i = 0; i < node.length; i++) screen.charTyped(node.charAt(i), 0)
    screen.keyPressed(257, 0, 0)
    var state = worldviewField(screen, 'state')
    var selected = state.getSelected()
    worldviewCheck(selected >= 0 && String(new WorldviewList(state.getGraph().getNodes()).get(selected).getId()) === node,
        'keyboard locates ' + node)
}

function worldviewClick(screen, control) {
    var x = control.getX() + control.getWidth() / 2
    var y = control.getY() + control.getHeight() / 2
    screen.mouseClicked(x, y, 0)
    screen.mouseReleased(x, y, 0)
}

ClientEvents.tick(() => {
    var client = WorldviewClient.getInstance(), now = Date.now(), screen = client.screen
    if (!client.player || worldviewStage === 99) return
    if (!worldviewAfter) worldviewAfter = now + 1500
    if (now < worldviewAfter) return
    var delay = 550
    try {
        switch (worldviewStage) {
        case 0:
            if (screen) screen.onClose()
            WorldviewConfig.knowledgeGraphZooms(new WorldviewList())
            worldviewResize(client, 1440, 900, 2)
            worldviewOpen('star_lifter#stellar_operation')
            break
        case 1:
            if (!worldviewGraph(screen, 'stellar_operation', now)) return
            WorldviewProfile.start()
            delay = 2500
            break
        case 2:
            for (var baseline of WorldviewProfile.report()) console.info('[WORLDVIEW-UKN] reference ' + baseline)
            WorldviewProfile.stop()
            screen.onClose()
            client.screen.onClose()
            worldviewOpen('worldview_index#overview')
            break
        case 3:
            worldviewCheck(String(worldviewField(screen, 'readingEntry')) === 'gt_shanhai:worldview_index#overview', 'archive index opens')
            for (var diagram of ['worldlines', 'cosmology']) {
                var svg = new WorldviewGuideId('gt_shanhai', 'guide/shared/blueprints/worldview/' + diagram + '.svg')
                var scene = WorldviewGuideResources.INSTANCE['vector$gt_shanhai'](svg)
                worldviewCheck(scene != null && scene.diagnostics().isEmpty(), diagram + ' SVG loads without diagnostics')
            }
            var typography = WorldviewTypography
            var face = typography.getFontId()
            if (worldviewRequirePingFang) {
                worldviewCheck(String(face) === 'sh_better_ui:system_pingfang', 'archive selects SHBUI PingFang SC')
            }
            var sample = WorldviewComponent.literal('寰宇联合集团档案 · 正反宇宙桥门')
            var styled = sample.copy().setStyle(WorldviewStyle.EMPTY.withFont(face))
            worldviewCheck(worldviewComponentWidth(typography.font, sample) === worldviewComponentWidth(client.font, styled),
                'archive measures default text with the selected SHBUI face')
            worldviewShot(client, 'archive-wide')
            var toolbarSearch = worldviewField(screen, 'search')
            worldviewClick(screen, toolbarSearch)
            screen.charTyped('a', 0)
            worldviewCheck(worldviewField(screen, 'commandSearch'), 'typing in toolbar opens global search')
            screen.keyPressed(256, 0, 0)
            worldviewCheck(!worldviewField(screen, 'commandSearch') &&
                screen.getFocused() === worldviewField(screen, 'search'), 'cancelling search restores toolbar focus')
            screen.onClose()
            worldviewOpen('worldview_index#worldline_map')
            break
        case 4:
            if (!worldviewGraph(screen, 'worldline_map', now)) return
            worldviewCheck(worldviewField(screen, 'state').getGraph().getNodes().size() === 15, 'all 15 worldline nodes loaded')
            worldviewCheckFit(screen, 'first worldline view fits all branches')
            var titles = worldviewField(worldviewField(screen, 'scene'), 'titleOpacity')
            worldviewCheck(Number(titles[1]) >= .7, 'wide overview shows non-landmark worldline labels')
            worldviewShot(client, 'worldlines-wide')
            WorldviewProfile.start()
            delay = 2500
            break
        case 5:
            for (var sample of WorldviewProfile.report()) console.info('[WORLDVIEW-UKN] worldlines ' + sample)
            WorldviewProfile.stop()
            worldviewSelect(screen, 'bridge_and_gate')
            break
        case 6:
            worldviewShot(client, 'worldlines-bridge-and-gate')
            var view = worldviewField(screen, 'view'), camera = worldviewField(screen, 'state').getCamera()
            worldviewPin = camera.world(-12, -8)
            screen.mouseScrolled(view.center().x() - 12, view.center().y() - 8, 1)
            delay = 1000
            break
        case 7:
            var zoomCamera = worldviewField(screen, 'state').getCamera()
            var pin = zoomCamera.world(-12, -8)
            worldviewCheck(Math.abs(Number(pin.x()) - Number(worldviewPin.x())) < .1 &&
                Math.abs(Number(pin.y()) - Number(worldviewPin.y())) < .1, 'pointer-anchored zoom')
            var viewport = worldviewField(screen, 'view')
            var pointerX = Number(viewport.center().x()), pointerY = Number(viewport.center().y())
            var before = zoomCamera.pose()
            screen.mouseClicked(pointerX, pointerY, 0)
            screen.mouseDragged(pointerX + 18, pointerY + 9, 0, 18, 9)
            screen.keyPressed(256, 0, 0)
            worldviewCheck(Math.abs(Number(zoomCamera.pose().x()) - Number(before.x())) < .01 &&
                Math.abs(Number(zoomCamera.pose().y()) - Number(before.y())) < .01, 'Escape restores the camera after a drag')
            worldviewClick(screen, worldviewField(screen, 'openLink'))
            break
        case 8:
            worldviewCheck(String(worldviewField(screen, 'readingEntry')) === 'gt_shanhai:worldview_bridge_and_gate#overview',
                'worldline node opens the corresponding archive')
            screen.onClose()
            worldviewDeadline = now + 10000
            break
        case 9:
            if (!worldviewCosmologyRequested) {
                if (screen != null) {
                    if (now > worldviewDeadline) throw new Error('archive did not finish closing before the next command')
                    return
                }
                if (now < worldviewNarrowResizeAt) return
                var window = client.getWindow()
                if (window.getWidth() !== 960 || window.getHeight() !== 540 || window.getGuiScaledWidth() !== 320) {
                    if (worldviewNarrowResizeAttempts === 2) throw new Error('narrow viewport did not settle at 960x540, GUI Scale 3')
                    worldviewResize(client, 960, 540, 3)
                    worldviewNarrowResizeAttempts++
                    worldviewNarrowResizeAt = now + 500
                    return
                }
                WorldviewConfig.setKnowledgeMotion(WorldviewMotion.REDUCED)
                WorldviewConfig.setKnowledgeTextScale(125)
                worldviewOpen('worldview_index#cosmology_map')
                worldviewCosmologyRequested = true
                return
            }
            if (!worldviewGraph(screen, 'cosmology_map', now)) return
            worldviewCheck(worldviewField(screen, 'state').getGraph().getNodes().size() === 12, 'all 12 cosmology nodes loaded')
            worldviewCheckFit(screen, 'first narrow cosmology view fits both universes')
            worldviewCheck(client.getMainRenderTarget().width === 960 && client.getMainRenderTarget().height === 540 &&
                client.getWindow().getGuiScaledWidth() === 320, 'narrow framebuffer is 960x540 at GUI Scale 3')
            worldviewShot(client, 'cosmology-narrow')
            var landscape = worldviewField(screen, 'view')
            worldviewCheck(landscape.top() === 47, 'narrow graph leaves one toolbar row')
            worldviewCheck(worldviewField(screen, 'mapArea') === null, 'narrow overview keeps the canvas clear of the minimap')
            worldviewSelect(screen, 'positive_center')
            break
        case 10:
            worldviewShot(client, 'cosmology-focus')
            var inspector = worldviewField(screen, 'inspectorFocus')
            worldviewClick(screen, inspector)
            worldviewCheck(screen.getFocused() === inspector, 'narrow graph inspector takes keyboard focus')
            screen.keyPressed(269, 0, 0)
            var maximumScroll = Number(worldviewField(screen, 'maxInspectorScroll'))
            worldviewCheck(maximumScroll > 0 && Number(worldviewField(screen, 'inspectorScroll')) === maximumScroll,
                'End scrolls the inspector to the last row')
            screen.keyPressed(268, 0, 0)
            worldviewCheck(Number(worldviewField(screen, 'inspectorScroll')) === 0, 'Home restores the first inspector row')
            screen.keyPressed(70, 0, 0)
            worldviewCheck(worldviewField(screen, 'state').getFull(), 'keyboard opens the full graph workspace')
            break
        case 11:
            worldviewShot(client, 'cosmology-fullscreen')
            screen.keyPressed(70, 0, 0)
            screen.keyPressed(256, 0, 0)
            worldviewCheck(client.screen !== screen, 'reduced motion returns without an exit animation')
            break
        case 12:
            if (client.screen != null && String(client.screen.getClass().getSimpleName()) === 'KnowledgeGraphScreen') {
                if (now > worldviewDeadline) throw new Error('Escape did not return from cosmology map')
                return
            }
            worldviewCheck(String(worldviewField(client.screen, 'readingEntry')) === 'gt_shanhai:worldview_index#cosmology_map',
                'Escape returns to the archive at the graph anchor')
            worldviewShot(client, 'archive-narrow-font125')
            if (worldviewObservatory) {
                client.screen.onClose()
                client.getConnection().sendCommand('shpersonnel')
                worldviewDeadline = now + 20000
                break
            }
            worldviewStage = 15
            break
        case 13:
            if (now > worldviewDeadline) throw new Error('employee terminal did not open')
            if (screen == null || String(screen.getClass().getSimpleName()) !== 'PersonnelScreen') return
            worldviewClick(screen, worldviewField(screen, 'observationEntry'))
            worldviewCheck(worldviewField(screen, 'observing'), 'employee terminal opens the observatory')
            break
        case 14:
            worldviewShot(client, 'observatory')
            worldviewClick(screen, worldviewField(screen, 'observationHistory'))
            break
        case 15:
            worldviewCheck(String(worldviewField(screen, 'readingEntry')) === 'gt_shanhai:worldview_index#overview',
                'observatory history opens the worldview index')
            screen.onClose()
            worldviewDeadline = now + 10000
            break
        case 16:
            if (worldviewObservatory) {
                if (now > worldviewDeadline) throw new Error('archive did not return to the employee terminal')
                if (screen == null || String(screen.getClass().getSimpleName()) !== 'PersonnelScreen') return
                worldviewCheck(worldviewField(client.screen, 'observing') &&
                    client.screen.getFocused() === worldviewField(client.screen, 'observationHistory'),
                    'observatory restores focus after archive close')
            }
            console.info('[WORLDVIEW-UKN] COMPLETE')
            worldviewStage = 99
            client.stop()
            return
        }
        worldviewStage++
        worldviewAfter = now + delay
    } catch (error) {
        console.error('[WORLDVIEW-UKN] FAIL stage=' + worldviewStage + ' ' + error)
        worldviewShot(client, 'failed-' + worldviewStage)
        worldviewStage = 99
        client.stop()
    }
})
