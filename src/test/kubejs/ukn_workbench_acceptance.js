// Author: dishanhai
// Isolated Forge fixture. The starting world must contain the VNext acceptance document.
var MC = Java.loadClass('net.minecraft.client.Minecraft')
var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var Layout = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeLayout')
var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
var Set = Java.loadClass('java.util.HashSet')
var List = Java.loadClass('java.util.ArrayList')
var base = false
var stage = 0, after = 0, archive, picker, list, results, count

function field(value, name) {
    var f = value.getClass().getDeclaredField(name)
    f.setAccessible(true)
    return f.get(value)
}
function check(value, label) {
    if (!value) throw new Error(label)
    console.info('[UKN-WORKBENCH] PASS ' + label)
}
function click(screen, x, y) {
    return screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0)
}
function widget(screen, suffix) {
    for (var w of screen.children()) {
        var message = w.getMessage && w.getMessage()
        var key = message && message.getContents().getKey && message.getContents().getKey()
        if (key && String(key).endsWith(suffix) && w.visible && w.active) return w
    }
    throw new Error('missing widget ' + suffix)
}
function tap(screen, suffix) {
    var w = widget(screen, suffix)
    return click(screen, w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2)
}
function action(screen, pane, matches) {
    for (var block of field(pane, 'blocks')) for (var entry of field(block, 'actions')) {
        if (!matches(String(field(entry, 'id')))) continue
        var y = Number(field(block, 'top')) + Number(field(entry, 'top')) + Number(field(entry, 'height')) / 2
        pane.jump(Math.max(0, y - pane.getHeight() / 2))
        return click(screen, pane.getContentLeft() + Number(field(block, 'left')) +
            Number(field(entry, 'left')) + Number(field(entry, 'width')) / 2, pane.getY() + y - Math.round(pane.getOffset() -
            Number(field(pane, 'pageOffset'))))
    }
    return false
}
function resize(client, w, h, scale) {
    var window = client.getWindow()
    GLFW.glfwSetWindowAttrib(window.getWindow(), 131077, 0)
    window.setWindowed(w, h)
    GLFW.glfwSetWindowSize(window.getWindow(), w, h)
    client.resizeDisplay()
    window.setGuiScale(scale)
    if (client.screen) client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}
function shot(client, name) {
    Screenshot.grab(client.gameDirectory, 'ukn-workbench-' + name + '.png', client.getMainRenderTarget(), () => {})
}
function conditions(state) {
    return new Set(field(field(picker, state), 'conditions')).size()
}
function report(client, label) {
    var frames = Array.from(client.getFrameTimer().getLog(), v => Number(v) / 1e6).filter(v => v > 0)
    frames.sort((a, b) => a - b)
    var quantiles = [.5, .95, .99].map(p => frames[Math.ceil(frames.length * p) - 1].toFixed(2))
    console.info('[UKN-WORKBENCH] ' + label + ' n=' + frames.length + ' P50/P95/P99=' + quantiles.join('/'))
    for (var line of Profile.report()) console.info('[UKN-WORKBENCH] ' + line)
}
function department(id) {
    return id.startsWith('Facet[') && id.includes('dimension=department')
}

ClientEvents.tick(() => {
    var client = MC.getInstance(), now = Date.now()
    if (!client.player || stage === 99) return
    if (!after) after = now + 1500
    if (after > now) return
    var delay = 350
    try {
        switch (stage) {
        case 0:
            if (client.screen) client.screen.onClose()
            Config.setKnowledgeLayout(Layout.STANDARD)
            Config.setKnowledgeUiScale(100)
            Config.setKnowledgeMotionSpeed(100)
            Config.setKnowledgePane(Layout.STANDARD, false, 154)
            resize(client, 1280, 720, 2)
            check(Commands.runCommand('ukn gt_shanhai:vnext_acceptance'), 'open document through /ukn')
            delay = 7500
            break
        case 1:
            archive = client.screen
            check(Commands.runCommand('ukn profile start'), 'start profile')
            delay = 8500
            break
        case 2:
            report(client, 'steady reading')
            check(action(archive, field(archive, 'index'), id => id === 'facets'), 'open filter overlay')
            picker = client.screen
            list = field(picker, 'list')
            delay = 450
            break
        case 3:
            check(action(picker, list, department), 'toggle a real department')
            if (!base) {
                results = field(picker, 'results')
                count = field(field(picker, 'preview'), 'matches').size()
                check(count > 0 && conditions('draft') === 1 && conditions('applied') === 0, 'draft preview leaves applied selection unchanged')
                check(results.getX() > list.getX() && results.getY() === list.getY(), 'desktop layout has two independent columns')
            }
            delay = 8500
            break
        case 4:
            report(client, 'steady filter')
            shot(client, base ? 'baseline' : 'desktop')
            if (base) {
                picker.onClose()
                stage = 12
                break
            }
            resize(client, 960, 540, 3)
            delay = 600
            break
        case 5:
            check(field(picker, 'list') === list && field(picker, 'results') === results, 'GUI scale change retains pane instances')
            check(results.getX() === list.getX() && results.getY() === list.getY() &&
                list.visible && !results.visible, 'compact tabs reserve the whole viewport for one pane')
            check(field(field(picker, 'preview'), 'matches').size() === count, 'resize preserves preview results')
            check(tap(picker, 'facet.results_tab') && results.visible && !list.visible, 'compact result tab reveals real records')
            delay = 400
            stage = 19
            break
        case 20:
            shot(client, 'compact')
            check(tap(picker, 'facet.conditions_tab') && list.visible && !results.visible, 'compact filters tab restores controls')
            check(tap(picker, 'facet.restore') && conditions('draft') === 0, 'restore applied snapshot')
            check(action(picker, list, department), 'reselect after restoring')
            check(tap(picker, 'facet.cancel') && client.screen === archive, 'cancel returns to the original reader')
            check(new Set(field(field(archive, 'guide'), 'filters')).size() === 0, 'cancel leaves official filters unchanged')
            resize(client, 1280, 720, 2)
            delay = 600
            stage = 5
            break
        case 6:
            check(action(archive, field(archive, 'index'), id => id === 'facets'), 'reopen filter overlay')
            picker = client.screen
            check(action(picker, field(picker, 'list'), department), 'queue department again')
            check(tap(picker, 'facet.apply_count'), 'apply draft')
            check(new Set(field(field(archive, 'guide'), 'filters')).size() === 1, 'applied state reaches archive index')
            var nav = field(archive, 'nav')
            check(tap(archive, 'civilization.tab'), 'switch to civilization')
            check(field(archive, 'nav') === nav, 'navigation widget collection survives switch')
            delay = 650
            break
        case 7:
            check(action(archive, field(archive, 'index'), id => id.includes('02_eras.json')), 'open civilization eras')
            delay = 650
            break
        case 8:
            shot(client, 'eras')
            check(action(archive, field(archive, 'main'), id => id === 'diagram-era_fantasia'), 'timeline node jumps to era content')
            delay = 450
            break
        case 9:
            archive.onClose()
            check(Commands.runCommand('ukn gt_shanhai:star_lifter#magnetic-coupling'), 'open the real Star Lifter blueprint section')
            delay = 1100
            break
        case 10:
            archive = client.screen
            var body = field(archive, 'main')
            var vectorId = null
            for (var block of field(body, 'blocks')) for (var entry of field(block, 'actions')) {
                var label = String(field(entry, 'label').getString())
                if (label.includes('Magnetic coupling ·') || label.includes('磁耦合示意')) vectorId = field(entry, 'id')
            }
            check(vectorId !== null, 'locate the embedded magnetic coupling diagram')
            // Keep the SVG and its open control in the viewport together.
            check(action(archive, body, id => id === String(vectorId)), 'open the SVG full screen from its document rectangle')
            check(field(client.screen, 'origin') != null, 'fullscreen receives the rendered vector source rectangle')
            delay = 1500
            break
        case 11:
            shot(client, 'coupling')
            check(client.screen !== archive, 'vector layer owns input in full screen')
            check(Number(field(client.screen, 'reveal').rawProgress()) >= .99, 'fullscreen vector animation reaches its destination')
            client.screen.onClose()
            delay = 700
            break
        case 12:
            check(client.screen === archive, 'reverse SVG transition restores the same reader')
            archive.onClose()
            check(Commands.runCommand('ukn gt_shanhai:vnext_acceptance'), 'return to the rich-text fixture')
            delay = 1200
            stage = 13
            break
        case 14:
            archive = client.screen
            var main = field(archive, 'main')
            var points = {}
            for (var block of field(main, 'blocks')) for (var area of field(block, 'text')) {
                var content = field(area, 'content'), string = String(content.text())
                var head = string.startsWith('跨段选择') ? 'from' : string.startsWith('第二段') ? 'to' : null
                if (head === null) continue
                var line = new List(content.layout().lines()).get(0)
                var fragment = new List(line.fragments()).get(0), box = fragment.bounds()
                var scale = Number(field(area, 'scale'))
                points[head] = [
                    main.getContentLeft() + Number(field(block, 'left')) + Number(field(area, 'left')) + (box.x() + 1) * scale,
                    main.getY() + Number(field(block, 'top')) + Number(field(area, 'top')) -
                        Math.round(main.getOffset() - Number(field(main, 'pageOffset'))) + (box.y() + 4) * scale
                ]
            }
            check(points.from && points.to, 'find real text runs in the reader')
            check(archive.mouseClicked(points.from[0], points.from[1], 0), 'start rich-text selection')
            check(archive.mouseDragged(points.to[0], points.to[1], 0, points.to[0] - points.from[0], points.to[1] - points.from[1]),
                'drag selection across two paragraphs')
            archive.mouseReleased(points.to[0], points.to[1], 0)
            check(String(main.selectedText()).includes('Emoji 👩‍💻'), 'selection keeps the original grapheme clusters')
            delay = 650
            break
        case 15:
            check(field(field(archive, 'selectionToolbar'), 'bounds') != null, 'floating selection toolbar has a place in the reading viewport')
            shot(client, 'selection')
            stage = 12
            break
        case 13:
            check(Commands.runCommand('ukn profile stop'), 'stop profile')
            console.info('[UKN-WORKBENCH] COMPLETE')
            stage = 99
            client.stop()
            return
        }
        stage++
        after = now + delay
    } catch (error) {
        console.error('[UKN-WORKBENCH] FAIL stage=' + stage + ' ' + error)
        shot(client, 'failed-' + stage)
        stage = 99
        client.stop()
    }
})
