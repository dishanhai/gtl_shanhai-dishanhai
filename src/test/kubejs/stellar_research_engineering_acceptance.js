// Copy only to the client_scripts directory of the disposable SHDT-TierRoundTrip test instance.
var stcMc = Java.loadClass('net.minecraft.client.Minecraft')
var stcPos = Java.loadClass('net.minecraft.core.BlockPos')
var stcVec = Java.loadClass('net.minecraft.world.phys.Vec3')
var stcFace = Java.loadClass('net.minecraft.core.Direction')
var stcHand = Java.loadClass('net.minecraft.world.InteractionHand')
var stcHit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
var stcBoolean = Java.loadClass('java.lang.Boolean')
var stcOverlay = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay')
var stcShot = Java.loadClass('net.minecraft.client.Screenshot')
var stcGlfw = Java.loadClass('org.lwjgl.glfw.GLFW')
var stcConfig = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var stcQuality = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$ResearchQuality')
var stcProfile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
var stcStep = 0, stcNext = 0, stcTries = 0, stcWorkspace, stcCanvas

function stcField(object, name) {
    var field = object.getClass().getDeclaredField(name)
    field.setAccessible(true)
    return field.get(object)
}

function stcCheck(condition, message) {
    if (!condition) throw new Error(message)
    console.info('[STC] PASS ' + message)
}

function stcFind(id) {
    for (var button of stcField(stcWorkspace, 'buttons')) {
        if (String(stcField(button, 'id')) === id) return button
    }
    return null
}

function stcClick(id) {
    var button = stcFind(id)
    stcCheck(button != null && String(stcField(button, 'active')) === 'true', 'visible and actionable ' + id)
    var area = stcField(button, 'area')
    var x = area.getCx(), y = area.getCy()
    stcWorkspace.pointer(Math.round(x), Math.round(y))
    stcWorkspace.press(x, y, 0)
    stcWorkspace.release(x, y, 0)
}

function stcResize(client, width, height, scale) {
    var window = client.getWindow()
    stcGlfw.glfwSetWindowAttrib(window.getWindow(), 131077, 0)
    window.setWindowed(width, height)
    client.resizeDisplay()
    window.setGuiScale(scale)
    client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}

function stcSetQuality(target) {
    for (var i = 0; i < 6 && String(stcQuality.current()) !== target; i++) stcQuality.current().cycle()
    stcCheck(String(stcQuality.current()) === target, 'research quality ' + target)
}

function stcSample(client, name) {
    var timer = client.getFrameTimer()
    var data = timer.getLog()
    var end = timer.getLogEnd()
    var frames = []
    for (var i = 1; i <= 100; i++) {
        var sample = Number(data[(end + data.length - i) % data.length]) / 1e6
        if (sample > 0) frames.push(sample)
    }
    frames.sort((a, b) => a - b)
    if (frames.length) console.info('[STC] FRAME ' + name + ' n=' + frames.length +
        ' median=' + frames[Math.ceil(frames.length * .5) - 1] + ' p95=' + frames[Math.ceil(frames.length * .95) - 1] +
        ' p99=' + frames[Math.ceil(frames.length * .99) - 1])
    stcShot.grab(client.gameDirectory, 'stc-' + name + '.png', client.getMainRenderTarget(), () => {})
}


function stcKey(key, modifiers) { stcWorkspace.key(key, 0, modifiers || 0) }
function stcArea(name) { return stcField(stcWorkspace, name) }
function stcClickAt(x, y, button) {
    stcWorkspace.pointer(Math.round(x), Math.round(y))
    stcWorkspace.press(x, y, button || 0)
    stcWorkspace.release(x, y, button || 0)
}
function stcBounds(client) {
    var screen = client.screen
    for (var button of stcField(stcWorkspace, 'buttons')) {
        var area = stcField(button, 'area')
        if (area.getLeft() < 0 || area.getTop() < 0 || area.getRight() > screen.width || area.getBottom() > screen.height)
            throw new Error('Control outside the screen: ' + stcField(button, 'id'))
    }
    var action = stcFind('execution_options')
    if (action != null) {
        var footer = stcArea('engineeringLayout').getFooter()
        if (stcField(action, 'area').getTop() < footer.getTop()) throw new Error('Footer action overlaps content')
    }
    stcCheck(true, 'bounded controls ' + client.getWindow().getWidth() + 'x' + client.getWindow().getHeight() +
        ', logical ' + screen.width + 'x' + screen.height)
}
function stcPose() { return stcArea('sheetCamera').getPose() }
function stcEqualPose(a, b) {
    return Math.abs(a.getX() - b.getX()) < .001 && Math.abs(a.getY() - b.getY()) < .001 &&
        Math.abs(a.getScale() - b.getScale()) < .001
}

function stcCheckCompactArrow(client) {
    var shot = stcShot.takeScreenshot(client.getMainRenderTarget())
    try {
        var button = stcFind('desk_next')
        stcCheck(button != null, 'compact navigation exposes next section')
        var area = stcField(button, 'area')
        var sx = shot.getWidth() / client.screen.width
        var sy = shot.getHeight() / client.screen.height
        var pixels = 0
        for (var x = Math.ceil((area.getLeft() + 4) * sx); x < (area.getRight() - 3) * sx; x++) {
            for (var y = Math.ceil((area.getTop() + 3) * sy); y < (area.getBottom() - 3) * sy; y++) {
                var pixel = shot.getPixelRGBA(x, y)
                if (((pixel >>> 16) & 255) >= 126 && ((pixel >>> 8) & 255) >= 103) pixels++
            }
        }
        stcCheck(pixels > 8, 'compact navigation arrow survives the drawing scissor')
    } finally {
        shot.close()
    }
}

var stcBefore, stcPaused, stcPart
ClientEvents.tick(() => {
    var client = stcMc.getInstance()
    if (!client.level || !client.player || stcStep >= 99) return
    var now = Date.now()
    if (!stcNext) stcNext = now + 5000
    if (now < stcNext) return
    try {
        var screen = client.screen
        var delay = 1000
        if (stcStep === 0) {
            if (screen != null) screen.onClose()
            var target = new stcPos(602, 204, 514)
            var hit = new stcHit(new stcVec(603, 204.5, 514.5), stcFace.EAST, target, false)
            client.gameMode.useItemOn(client.player, stcHand.MAIN_HAND, hit)
        } else if (stcStep === 1) {
            stcCheck(screen != null && screen.getMenu, 'opened original machine container')
            var view = null
            for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
            }
            stcCheck(view != null, 'found Star Lifter terminal')
            var entry = view.getClass().getDeclaredMethod('openResearchWorkspace', stcBoolean.TYPE)
            entry.setAccessible(true)
            if (String(entry.invoke(view, stcBoolean.FALSE)) !== 'true' && !stcOverlay.isActive(screen)) {
                if (++stcTries > 8) throw new Error('research entry remained unavailable')
                stcNext = now + 1200
                return
            }
            stcWorkspace = stcField(view, 'researchWorkspace')
            stcCanvas = stcField(stcWorkspace, 'canvas')
            stcResize(client, 1280, 720, 2)
            stcSetQuality('ULTRA')
            for (var i = 0; i < 8 && Number(stcConfig.researchMotion()) !== 1; i++) stcConfig.cycleResearchMotion()
            stcCheck(Number(stcConfig.researchMotion()) === 1, 'research motion factor 1')
            delay = 4200
        } else if (stcStep === 2) {
            stcCheck(stcOverlay.isActive(screen) && stcCanvas.getGraph().getNodes().size() === 67, 'synchronized research graph')
            stcCanvas.focus('basic_parallel')
        } else if (stcStep === 3) {
            stcClick('document')
        } else if (stcStep === 4) {
            stcBounds(client)
            stcSample(client, '1280-overview')
            stcClick('detail_schematic')
        } else if (stcStep === 5) {
            var view = stcArea('schematicView')
            stcCheck(view != null, 'dedicated engineering viewport')
            var plate = view.plate(stcArea('sheetCamera'))
            var box = view.getViewport()
            stcCheck(plate.getLeft() > box.getLeft() && plate.getRight() < box.getRight() &&
                plate.getTop() > box.getTop() && plate.getBottom() < box.getBottom(), 'entire plate fits on initial entry')
            stcSample(client, '1280-schematic-fit')
            stcClick('sheet_part_matrix_2')
            stcProfile.mark('stc.control.begin')
            delay = 11000
        } else if (stcStep === 6) {
            stcProfile.mark('stc.control.end')
            stcSample(client, 'control-current')
            stcPart = stcArea('selectedPart')
            stcCheck(String(stcPart.getModule()) === 'MATRIX', 'module hit updates the inspector')
            var v = stcArea('sheetViewport')
            stcWorkspace.scroll(v.getCx() + 23, v.getCy() - 12, 2)
        } else if (stcStep === 7) {
            stcBefore = stcPose()
            stcCheck(stcBefore.getScale() > 1.05, 'pointer zoom changes magnification')
            stcClick('sheet_fullscreen')
        } else if (stcStep === 8) {
            stcBounds(client)
            stcCheck(stcEqualPose(stcBefore, stcPose()) && stcArea('selectedPart').equals(stcPart), 'fullscreen retains pose and module')
            stcSample(client, 'immersive')
            stcClick('sheet_fullscreen')
        } else if (stcStep === 9) {
            stcCheck(stcEqualPose(stcBefore, stcPose()), 'docking retains engineering pose')
            stcClick('sheet_fit')
            stcClick('detail_simulation')
        } else if (stcStep === 10) {
            stcClick('sheet_play')
        } else if (stcStep === 11) {
            stcClick('sheet_pause')
            stcPaused = +stcArea('simulation').getTime()
            stcCheck(stcPaused > 0, 'simulation advanced before pause')
        } else if (stcStep === 12) {
            stcCheck(+stcArea('simulation').getTime() === stcPaused, 'paused timeline retains exact state')
            stcClick('sheet_step')
            stcCheck(+stcArea('simulation').getTime() > stcPaused, 'single-step advances to next stage')
            var track = stcArea('timelineTrack')
            stcClickAt(track.getLeft() + track.getWidth() * .8, track.getCy())
            stcCheck(+stcArea('simulation').getTime() >= 3, 'timeline accepts pointer seek')
            stcSample(client, 'simulation')
            stcClick('sheet_live')
        } else if (stcStep === 13) {
            stcCheck(String(stcArea('simulationLive')) === 'true' && stcArea('timelineTrack') == null,
                'machine telemetry omits demonstration controls')
            stcSample(client, 'live')
            stcClick('detail_schematic')
            stcResize(client, 1920, 1080, 3)
        } else if (stcStep === 14) {
            stcBounds(client)
            stcSample(client, '1920-ga3')
            stcResize(client, 2560, 1440, 4)
        } else if (stcStep === 15) {
            stcBounds(client)
            stcSample(client, '2560-ga4')
            stcResize(client, 3840, 2160, 4)
        } else if (stcStep === 16) {
            stcBounds(client)
            stcSample(client, '3840-ga4')
            stcResize(client, 1900, 640, 2)
        } else if (stcStep === 17) {
            stcBounds(client)
            stcSample(client, 'ultrawide')
            stcResize(client, 900, 620, 4)
        } else if (stcStep === 18) {
            stcBounds(client)
            stcCheckCompactArrow(client)
            stcSample(client, 'narrow-ga4')
            if (stcArea('engineeringLayout').getInspector() == null) stcClick('desk_inspector')
        } else if (stcStep === 19) {
            stcCheck(stcArea('engineeringLayout').getFloatingInspector(), 'narrow inspector uses an independent overlay')
            var bounds = stcArea('engineeringLayout').getInspector()
            stcWorkspace.scroll(bounds.getCx(), bounds.getCy(), -2)
            stcBounds(client)
            stcSample(client, 'narrow-inspector')
            stcClick('desk_inspector')
            stcResize(client, 1600, 960, 2)
            stcCanvas.focus('energy_coupling')
        } else if (stcStep === 20) {
            stcCheck(stcCanvas.selection().getStatus() === 'available', 'isolated ledger can afford one research action')
            stcClick('research_1_energy_coupling')
        } else if (stcStep === 21) {
            stcCheck(stcCanvas.level('energy_coupling') === 1, 'server acknowledged research completion')
            stcCheck(stcCanvas.selection().getStatus() === 'complete' && stcFind('research_1_energy_coupling') == null,
                'completed research is presented as a status')
            stcCanvas.focus('stellar_extraction')
        } else if (stcStep === 22) {
            stcCheck(stcCanvas.selection().getStatus() === 'points', 'real SRP deficit')
            stcCheck(String(stcField(stcFind('research_1_stellar_extraction'), 'active')) === 'false',
                'unaffordable research cannot execute')
            stcClick('queue_one_stellar_extraction')
        } else if (stcStep === 23) {
            stcCheck(stcCanvas.selection().getQueue() === 1, 'server acknowledged queue addition')
            stcClick('remove_stellar_extraction')
        } else if (stcStep === 24) {
            stcCheck(stcCanvas.selection().getQueue() === 0, 'server acknowledged queue cancellation')
            stcCanvas.focus('energy_coupling')
        } else if (stcStep === 25) {
            stcKey(258)
            stcCheck(stcArea('focused') != null, 'keyboard Tab reaches an actionable control')
            stcSetQuality('LOW')
            for (var i = 0; i < 5 && Number(stcConfig.researchMotion()) !== 0; i++) stcConfig.cycleResearchMotion()
            stcCheck(Number(stcConfig.researchMotion()) === 0, 'reduced motion enabled')
            stcSample(client, 'reduced')
        } else if (stcStep === 26) {
            var view = stcArea('sheetViewport')
            var x = view.getLeft() + 7, y = view.getTop() + 7
            stcWorkspace.press(x, y, 1)
            stcWorkspace.drag(view.getCx(), view.getCy(), 1, view.getCx() - x, view.getCy() - y)
            stcWorkspace.release(view.getCx(), view.getCy(), 1)
            stcCheck(stcPose().getScale() >= 1.5, 'drag selection focuses the boxed area')
            stcClick('sheet_fit')
            stcClick('sheet_settings')
        } else if (stcStep === 27) {
            stcClick('sheet_layer_circuits')
        } else if (stcStep === 28) {
            stcCheck((+stcArea('diagramLayers') & 4) === 0, 'transmission geometry hides independently')
            stcSample(client, 'layer-filter')
            stcClick('sheet_layer_circuits')
            stcClick('sheet_settings')
        } else if (stcStep === 29) {
            stcClick('detail_history')
        } else if (stcStep === 30) {
            stcClick('technology_knowledge')
        } else if (stcStep === 31) {
            stcCheck(String(screen.getClass().getSimpleName()) === 'StellarEngineeringArchive', 'UKN opens from the workbench')
            var method = null
            for (var candidate of screen.getClass().getDeclaredMethods()) {
                if (String(candidate.getName()).startsWith('guideView') && candidate.getParameterCount() === 1 &&
                    String(candidate.getParameterTypes()[0].getName()) === 'java.lang.String') method = candidate
            }
            stcCheck(method != null, 'located the existing UKN research link')
            method.setAccessible(true)
            var link = method.invoke(screen, 'research')
            stcCheck(link != null, 'UKN provides a return link to the active machine')
            link.invoke()
        } else if (stcStep === 32) {
            stcCheck(stcOverlay.isActive(screen) && stcCanvas.getSelected() === 'energy_coupling',
                'UKN returns to the same technology and live terminal')
            stcClick('desk_back')
        } else if (stcStep === 33) {
            stcCheck(stcArea('engineeringLayout') == null && stcOverlay.isActive(screen), 'minimize restores active native research tree')
            stcClick('back')
        } else {
            stcCheck(!stcOverlay.isActive(screen), 'closed workspace returns to native terminal')
            console.info('[STC] COMPLETE')
            stcStep = 99
            client.stop()
            return
        }
        stcTries = 0
        stcStep++
        stcNext = now + delay
    } catch (error) {
        console.error('[STC] FAIL step=' + stcStep + ' ' + error)
        stcShot.grab(client.gameDirectory, 'stc-failure.png', client.getMainRenderTarget(), () => {})
        stcStep = 99
        client.stop()
    }
})
