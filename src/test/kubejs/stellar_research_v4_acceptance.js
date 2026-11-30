// Copy only to the client_scripts directory of the disposable SHDT-TierRoundTrip test instance.
var v4Mc = Java.loadClass('net.minecraft.client.Minecraft')
var v4Pos = Java.loadClass('net.minecraft.core.BlockPos')
var v4Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
var v4Face = Java.loadClass('net.minecraft.core.Direction')
var v4Hand = Java.loadClass('net.minecraft.world.InteractionHand')
var v4Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
var v4Boolean = Java.loadClass('java.lang.Boolean')
var v4Overlay = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay')
var v4Shot = Java.loadClass('net.minecraft.client.Screenshot')
var v4Glfw = Java.loadClass('org.lwjgl.glfw.GLFW')
var v4Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var v4Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$ResearchQuality')
var v4Step = 0, v4Next = 0, v4Tries = 0, v4Workspace, v4Canvas

function v4Field(object, name) {
    var field = object.getClass().getDeclaredField(name)
    field.setAccessible(true)
    return field.get(object)
}

function v4Check(condition, message) {
    if (!condition) throw new Error(message)
    console.info('[RESEARCH-V4] PASS ' + message)
}

function v4Find(id) {
    for (var button of v4Field(v4Workspace, 'buttons')) {
        if (String(v4Field(button, 'id')) === id) return button
    }
    return null
}

function v4Click(id) {
    var button = v4Find(id)
    v4Check(button != null && String(v4Field(button, 'active')) === 'true', 'visible and actionable ' + id)
    var area = v4Field(button, 'area')
    var x = area.getCx(), y = area.getCy()
    v4Workspace.pointer(Math.round(x), Math.round(y))
    v4Workspace.press(x, y, 0)
    v4Workspace.release(x, y, 0)
}

function v4Resize(client, width, height, scale) {
    var window = client.getWindow()
    v4Glfw.glfwSetWindowAttrib(window.getWindow(), 131077, 0)
    window.setWindowed(width, height)
    client.resizeDisplay()
    window.setGuiScale(scale)
    client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}

function v4SetQuality(target) {
    for (var i = 0; i < 6 && String(v4Quality.current()) !== target; i++) v4Quality.current().cycle()
    v4Check(String(v4Quality.current()) === target, 'research quality ' + target)
}

function v4Sample(client, name) {
    var timer = client.getFrameTimer()
    var data = timer.getLog()
    var end = timer.getLogEnd()
    var frames = []
    for (var i = 1; i <= 100; i++) {
        var sample = Number(data[(end + data.length - i) % data.length]) / 1e6
        if (sample > 0) frames.push(sample)
    }
    frames.sort((a, b) => a - b)
    if (frames.length) console.info('[RESEARCH-V4] FRAME ' + name + ' n=' + frames.length +
        ' median=' + frames[Math.ceil(frames.length * .5) - 1] + ' p99=' + frames[Math.ceil(frames.length * .99) - 1])
    v4Shot.grab(client.gameDirectory, 'v4-' + name + '.png', client.getMainRenderTarget(), () => {})
}

ClientEvents.tick(() => {
    var client = v4Mc.getInstance()
    if (!client.level || !client.player || v4Step >= 99) return
    var now = Date.now()
    if (!v4Next) v4Next = now + 4000
    if (now < v4Next) return
    try {
        var screen = client.screen
        var delay = 1700
        if (v4Step === 0) {
            if (screen != null) screen.onClose()
            var target = new v4Pos(602, 204, 514)
            var hit = new v4Hit(new v4Vec(603, 204.5, 514.5), v4Face.EAST, target, false)
            client.gameMode.useItemOn(client.player, v4Hand.MAIN_HAND, hit)
        } else if (v4Step === 1) {
            v4Check(screen != null && screen.getMenu, 'opened original machine container')
            var menu = screen.getMenu().getModularUI()
            var view = null
            for (var widget of menu.getFlatWidgetCollection()) {
                if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
            }
            v4Check(view != null, 'found the real Star Lifter terminal')
            var entry = view.getClass().getDeclaredMethod('openResearchWorkspace', v4Boolean.TYPE)
            entry.setAccessible(true)
            if (String(entry.invoke(view, v4Boolean.FALSE)) !== 'true' && !v4Overlay.isActive(screen)) {
                if (++v4Tries > 6) throw new Error('research entry remained unavailable')
                v4Next = now + 1200
                return
            }
            v4Workspace = v4Field(view, 'researchWorkspace')
            v4Canvas = v4Field(v4Workspace, 'canvas')
            v4Resize(client, 1600, 960, 2)
            v4SetQuality('ULTRA')
            delay = 4000
        } else if (v4Step === 2) {
            v4Check(v4Overlay.isActive(screen) && v4Canvas.getGraph().getNodes().size() > 50, 'research workspace with synchronized graph')
            v4Canvas.focus('energy_coupling')
        } else if (v4Step === 3) {
            v4Check(v4Canvas.getSelected() === 'energy_coupling', 'selected energy coupling')
            v4Sample(client, 'wide-overview')
            v4Click('research_1_energy_coupling')
        } else if (v4Step === 4) {
            v4Check(v4Canvas.level('energy_coupling') === 1, 'authoritative research completion delivered to the workspace')
            v4Canvas.focus('stellar_extraction')
        } else if (v4Step === 5) {
            v4Check(v4Canvas.selection().getStatus() === 'points', 'resources insufficient after spending the five available points')
            v4Check(String(v4Field(v4Find('research_1_stellar_extraction'), 'active')) === 'false', 'unaffordable research cannot execute')
            v4Click('queue_one_stellar_extraction')
        } else if (v4Step === 6) {
            v4Check(v4Canvas.selection().getQueue() === 1, 'authoritative queue addition')
            v4Click('remove_stellar_extraction')
        } else if (v4Step === 7) {
            v4Check(v4Canvas.selection().getQueue() === 0, 'authoritative queue cancellation')
            for (var id of ['basic_parallel', 'energy_coupling', 'ring_synchronization', 'stellar_core_matrix']) v4Canvas.focus(id)
        } else if (v4Step === 8) {
            v4Check(v4Canvas.getSelected() === 'stellar_core_matrix', 'rapid node selection keeps the final research identity')
            v4Click('detail_conditions')
        } else if (v4Step === 9) {
            v4Sample(client, 'wide-conditions')
            var body = v4Field(v4Workspace, 'detailBody')
            v4Workspace.scroll(body.getCx(), body.getCy(), -4)
        } else if (v4Step === 10) {
            if (v4Find('condition_tech_basic_parallel') == null) {
                var body = v4Field(v4Workspace, 'detailBody')
                v4Workspace.scroll(body.getCx(), body.getCy(), -4)
                if (++v4Tries > 10) throw new Error('prerequisite card did not scroll into view')
                v4Next = now + 900
                return
            }
            v4Click('condition_tech_basic_parallel')
            v4Check(v4Canvas.getSelected() === 'basic_parallel' && v4Canvas.getVisualPath().contains('stellar_core_matrix'),
                'prerequisite selection focuses the graph and keeps the connecting route')
            v4Click('detail_more')
        } else if (v4Step === 11) {
            v4Click('detail_schematic')
        } else if (v4Step === 12) {
            v4Click('sheet_fullscreen')
        } else if (v4Step === 13) {
            v4Check(String(v4Field(v4Workspace, 'sheetFullscreen')) === 'true', 'engineering drawing expands to full screen')
            var frame = v4Field(v4Workspace, 'sheetViewport')
            v4Check(frame != null, 'full-screen engineering drawing is visible')
            v4Workspace.scroll(frame.getCx(), frame.getCy(), 2)
        } else if (v4Step === 14) {
            v4Sample(client, 'schematic')
            v4Workspace.key(256, 0, 0)
            v4Resize(client, 900, 620, 4)
        } else if (v4Step === 15) {
            if (v4Find('inspector_close') == null) {
                v4Click('details')
                v4Next = now + 1000
                return
            }
            v4Check(v4Field(v4Workspace, 'detailBody') != null, 'compact GUI Scale 4 keeps an independent body')
            v4Sample(client, 'compact-scale4')
            v4Click('inspector_close')
        } else if (v4Step === 16) {
            v4Check(v4Find('inspector_close') == null, 'inspector collapses while the graph stays open')
            v4Click('details')
        } else if (v4Step === 17) {
            v4Check(v4Find('inspector_close') != null, 'inspector reopens at GUI Scale 4')
            v4SetQuality('MEDIUM')
        } else if (v4Step === 18) {
            v4Sample(client, 'compact-balanced')
            v4SetQuality('LOW')
        } else if (v4Step === 19) {
            v4Sample(client, 'compact-low')
            for (var i = 0; i < 5 && Number(v4Config.researchMotion()) !== 0; i++) v4Config.cycleResearchMotion()
            v4Check(Number(v4Config.researchMotion()) === 0, 'reduced research motion')
        } else if (v4Step === 20) {
            v4Workspace.key(266, 0, 0)
            v4Check(v4Overlay.isActive(screen) && v4Field(v4Workspace, 'detailBody') != null, 'reduced mode keeps the inspector operable')
            v4Sample(client, 'compact-reduced')
        } else {
            console.info('[RESEARCH-V4] COMPLETE')
            v4Step = 99
            client.stop()
            return
        }
        v4Tries = 0
        v4Step++
        v4Next = now + delay
    } catch (error) {
        console.error('[RESEARCH-V4] FAIL step=' + v4Step + ' ' + error)
        v4Shot.grab(client.gameDirectory, 'v4-failure.png', client.getMainRenderTarget(), () => {})
        v4Step = 99
        client.stop()
    }
})
